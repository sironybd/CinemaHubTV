package com.cinemahub.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.TimeUnit
import kotlin.system.measureTimeMillis

data class ServerScanResult(
    val server: ServerConfig,
    val mediaItems: List<MediaItem> = emptyList(),
    val channels: List<LiveChannel> = emptyList()
)

/**
 * Multi-connector media server discovery engine inspired by shamim0183/janala:
 * - Fast parallel probing with HEAD -> GET Range fallback (fixes BDIX/Nginx servers blocking HEAD)
 * - Auto-detection for h5ai, Apache/Nginx Autoindex, Jellyfin, Emby, Flussonic, M3U/IPTV, HLS, and CMS portals
 * - Safe text-only regex parsing (no HTML/JS execution) with bounded memory limits for Android TV boxes
 * - Cross-server deduplication and lowest-latency mirror selection
 */
class MediaServerClient {
    private val probeHttp = OkHttpClient.Builder()
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(3500, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()

    private val scanHttp = OkHttpClient.Builder()
        .connectTimeout(4000, TimeUnit.MILLISECONDS)
        .readTimeout(7000, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()

    private val ua = "CinemaHub-AndroidTV/2.0"

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    suspend fun probeAllServersParallel(
        servers: List<ServerConfig>,
        onServerUpdated: (ServerConfig) -> Unit = {}
    ): List<ServerConfig> = coroutineScope {
        servers.map { srv ->
            async(Dispatchers.IO) {
                val updated = probeServer(srv)
                withContext(Dispatchers.Main) { onServerUpdated(updated) }
                updated
            }
        }.awaitAll()
    }

    suspend fun probeServer(server: ServerConfig): ServerConfig = withContext(Dispatchers.IO) {
        val base = server.baseUrl.trim()
        if (!isHttpUrl(base)) {
            return@withContext server.copy(
                status = ServerStatus.UNAVAILABLE,
                latencyMs = null,
                statusNote = "Invalid URL scheme"
            )
        }

        return@withContext try {
            var code = 0
            var contentType = ""
            var snippet = ""
            val elapsed = measureTimeMillis {
                val headReq = Request.Builder().url(base).header("User-Agent", ua).head().build()
                val headRes = runCatching { probeHttp.newCall(headReq).execute() }.getOrNull()
                if (headRes != null) {
                    headRes.use {
                        code = it.code
                        contentType = it.header("Content-Type").orEmpty()
                    }
                }
                // Many BDIX/Nginx/h5ai servers reject HEAD (403/405/501) or fail HEAD probe
                if (code == 0 || code == 403 || code == 405 || code == 501 ||
                    server.protocol in listOf(ServerProtocol.BDIX_HTTP, ServerProtocol.HTTP_DIR, ServerProtocol.JELLYFIN, ServerProtocol.EMBY, ServerProtocol.M3U_IPTV)
                ) {
                    val getReq = Request.Builder()
                        .url(base)
                        .header("User-Agent", ua)
                        .header("Range", "bytes=0-4095")
                        .get()
                        .build()
                    probeHttp.newCall(getReq).execute().use { res ->
                        code = res.code
                        contentType = res.header("Content-Type").orEmpty()
                        snippet = res.body?.source()?.let { src ->
                            runCatching {
                                src.request(4096)
                                src.buffer.clone().readUtf8(minOf(src.buffer.size, 4096L))
                            }.getOrDefault("")
                        }.orEmpty()
                    }
                }
            }

            if (code !in 200..399) {
                return@withContext server.copy(
                    status = ServerStatus.UNAVAILABLE,
                    latencyMs = null,
                    statusNote = "HTTP $code (unreachable on this network)"
                )
            }

            val detected = detectConnector(base, contentType, snippet, server.protocol)
            server.copy(
                status = ServerStatus.AVAILABLE,
                latencyMs = elapsed,
                detectedConnector = detected,
                statusNote = "Online · ${detected.label} · ${elapsed}ms"
            )
        } catch (e: Exception) {
            server.copy(
                status = ServerStatus.UNAVAILABLE,
                latencyMs = null,
                statusNote = "Offline or restricted to local ISP"
            )
        }
    }

    private fun detectConnector(
        url: String,
        contentType: String,
        bodySnippet: String,
        hint: ServerProtocol
    ): ConnectorType {
        val lowerUrl = url.lowercase()
        val lowerCt = contentType.lowercase()
        val lowerBody = bodySnippet.lowercase()

        return when {
            lowerBody.startsWith("#extm3u") && lowerUrl.contains(".m3u8") && !lowerBody.contains("#extinf") -> ConnectorType.HLS
            lowerBody.startsWith("#extm3u") || lowerUrl.endsWith(".m3u") || (lowerUrl.contains("playlist") && lowerBody.contains("#extinf")) -> ConnectorType.M3U_IPTV
            lowerUrl.endsWith(".m3u8") || lowerCt.contains("mpegurl") -> ConnectorType.HLS
            lowerUrl.endsWith(".mp4") || lowerUrl.endsWith(".mkv") || lowerUrl.endsWith(".webm") -> ConnectorType.DIRECT_FILE
            hint == ServerProtocol.JELLYFIN || lowerBody.contains("jellyfin") -> ConnectorType.JELLYFIN
            hint == ServerProtocol.EMBY || lowerBody.contains("emby") -> ConnectorType.EMBY
            hint == ServerProtocol.FLUSSONIC || lowerBody.contains("flussonic") || lowerUrl.contains("/streamer/") -> ConnectorType.FLUSSONIC
            lowerBody.contains("_h5ai") || lowerBody.contains("h5ai") -> ConnectorType.H5AI
            lowerBody.contains("index of /") || lowerBody.contains("parent directory") -> ConnectorType.AUTOINDEX
            lowerBody.contains("circleftp") || lowerBody.contains("roarzone") || lowerBody.contains("flixhub") || lowerBody.contains("cineplex") -> ConnectorType.CMS_PORTAL
            else -> when (hint) {
                ServerProtocol.HLS -> ConnectorType.HLS
                ServerProtocol.M3U_IPTV -> ConnectorType.M3U_IPTV
                ServerProtocol.BDIX_HTTP, ServerProtocol.HTTP_DIR, ServerProtocol.NAS -> ConnectorType.AUTOINDEX
                else -> ConnectorType.UNKNOWN
            }
        }
    }

    /**
     * Scans a reachable server using the right Janala-style connector.
     */
    suspend fun scanServer(server: ServerConfig): ServerScanResult = withContext(Dispatchers.IO) {
        val probed = if (server.status != ServerStatus.AVAILABLE) probeServer(server) else server
        if (probed.status != ServerStatus.AVAILABLE) {
            return@withContext ServerScanResult(probed)
        }

        val connector = probed.detectedConnector
        return@withContext try {
            when {
                connector == ConnectorType.M3U_IPTV || probed.protocol == ServerProtocol.M3U_IPTV -> {
                    if (probed.baseUrl.lowercase().endsWith(".m3u8") && !probed.baseUrl.lowercase().contains("playlist")) {
                        ServerScanResult(probed)
                    } else {
                        val channels = fetchM3uPlaylist(probed.baseUrl, probed.id)
                        ServerScanResult(
                            server = probed.copy(
                                discoveredChannels = channels.size,
                                statusNote = "Online · ${channels.size} Live TV channels"
                            ),
                            channels = channels
                        )
                    }
                }
                connector == ConnectorType.JELLYFIN || connector == ConnectorType.EMBY ||
                    probed.protocol == ServerProtocol.JELLYFIN || probed.protocol == ServerProtocol.EMBY -> {
                    val items = scanJellyfinOrEmby(probed)
                    ServerScanResult(
                        server = probed.copy(
                            discoveredMovies = items.size,
                            statusNote = if (items.isNotEmpty()) "Online · ${items.size} titles synced"
                            else "Online · Add API key in Settings to list library"
                        ),
                        mediaItems = items
                    )
                }
                connector == ConnectorType.FLUSSONIC || probed.protocol == ServerProtocol.FLUSSONIC -> {
                    val channels = scanFlussonic(probed)
                    ServerScanResult(
                        server = probed.copy(
                            discoveredChannels = channels.size,
                            statusNote = "Online · ${channels.size} live streams"
                        ),
                        channels = channels
                    )
                }
                connector == ConnectorType.H5AI || connector == ConnectorType.AUTOINDEX ||
                    connector == ConnectorType.CMS_PORTAL || probed.protocol == ServerProtocol.BDIX_HTTP ||
                    probed.protocol == ServerProtocol.HTTP_DIR || probed.protocol == ServerProtocol.NAS -> {
                    val items = scanHttpDirectory(probed, maxDepth = 1, maxItems = 80)
                    ServerScanResult(
                        server = probed.copy(
                            discoveredMovies = items.size,
                            statusNote = if (items.isNotEmpty()) "Online · ${connector.label} · ${items.size} titles"
                            else probed.statusNote
                        ),
                        mediaItems = items
                    )
                }
                else -> ServerScanResult(probed)
            }
        } catch (e: Exception) {
            ServerScanResult(probed)
        }
    }

    suspend fun fetchM3uPlaylist(url: String, serverId: String): List<LiveChannel> = withContext(Dispatchers.IO) {
        if (!isHttpUrl(url)) return@withContext emptyList()
        val req = Request.Builder().url(url).header("User-Agent", ua).get().build()
        val body = runCatching {
            scanHttp.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use ""
                res.body?.string()?.take(600_000).orEmpty()
            }
        }.getOrDefault("")
        if (body.isBlank()) return@withContext emptyList()
        parseM3uText(body, serverId)
    }

    fun parseM3uText(raw: String, serverId: String): List<LiveChannel> {
        val channels = mutableListOf<LiveChannel>()
        val palette = listOf(0xFFB91C1CL, 0xFF0369A1L, 0xFF15803DL, 0xFF7C3AEDL, 0xFFD97706L, 0xFF0F766EL, 0xFFBE123CL)
        val groupRx = Regex("group-title=\"([^\"]*)\"", RegexOption.IGNORE_CASE)
        val logoRx = Regex("tvg-logo=\"([^\"]*)\"", RegexOption.IGNORE_CASE)

        var pendingName = ""
        var pendingGroup = "General"
        var pendingLogo: String? = null

        raw.lineSequence().forEach { rawLine ->
            if (channels.size >= 250) return@forEach
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                pendingGroup = groupRx.find(line)?.groupValues?.getOrNull(1)?.trim().orEmpty().ifEmpty { "General" }
                pendingLogo = logoRx.find(line)?.groupValues?.getOrNull(1)?.trim()?.takeIf { isHttpUrl(it) }
                pendingName = line.substringAfterLast(",").trim()
            } else if (isHttpUrl(line)) {
                val name = pendingName.ifEmpty { "Channel ${channels.size + 1}" }.take(64)
                val lang = detectLanguage("$name $pendingGroup")
                val isBd = lang == ContentLanguage.BANGLA ||
                    Regex("bangladesh|somoy|jamuna|ekattor|independent|btv|ntv|rtv|atn|tsports|t sports|gtv|maasranga|boishakhi|channel i|banglavision", RegexOption.IGNORE_CASE)
                        .containsMatchIn(name)
                val initials = name.replace(Regex("[()]+"), "").trim().split(Regex("\\s+"))
                    .let { if (it.size >= 2) "${it[0].first()}${it[1].first()}" else it[0].take(2) }.uppercase()
                channels += LiveChannel(
                    id = "${serverId}_${channels.size}_${name.hashCode()}",
                    name = name,
                    category = pendingGroup.take(32),
                    language = lang,
                    logoText = initials,
                    logoUrl = pendingLogo,
                    accentColor = palette[channels.size % palette.size],
                    streamUrl = line,
                    serverId = serverId,
                    isBangladeshFeatured = isBd
                )
                pendingName = ""
                pendingGroup = "General"
                pendingLogo = null
            }
        }
        return channels
    }

    private fun scanFlussonic(server: ServerConfig): List<LiveChannel> {
        val base = server.baseUrl.trimEnd('/')
        val playlistUrl = if (base.endsWith(".m3u8") || base.endsWith(".m3u")) base else "$base/playlist.m3u8"
        val req = Request.Builder().url(playlistUrl).header("User-Agent", ua).get().build()
        val body = runCatching {
            scanHttp.newCall(req).execute().use { if (it.isSuccessful) it.body?.string()?.take(300_000).orEmpty() else "" }
        }.getOrDefault("")
        if (body.contains("#EXTINF", ignoreCase = true)) {
            return parseM3uText(body, server.id)
        }
        // Fallback: Flussonic v3 JSON stream list
        val apiUrl = "$base/streamer/api/v3/streams"
        val apiReq = Request.Builder().url(apiUrl).header("User-Agent", ua).get().build()
        val json = runCatching {
            scanHttp.newCall(apiReq).execute().use { if (it.isSuccessful) it.body?.string()?.take(300_000).orEmpty() else "" }
        }.getOrDefault("")
        if (json.isBlank()) return emptyList()
        return runCatching {
            val streams = JSONObject(json).optJSONArray("streams") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until minOf(streams.length(), 100)) {
                    val name = streams.getJSONObject(i).optString("name")
                    if (name.isNotBlank()) {
                        add(
                            LiveChannel(
                                id = "${server.id}_fl_$i",
                                name = name.replace('_', ' ').replace('-', ' '),
                                category = "Live TV",
                                language = detectLanguage(name),
                                logoText = name.take(2).uppercase(),
                                accentColor = 0xFF0369A1L,
                                streamUrl = "$base/$name/index.m3u8",
                                serverId = server.id,
                                isBangladeshFeatured = detectLanguage(name) == ContentLanguage.BANGLA
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun scanJellyfinOrEmby(server: ServerConfig): List<MediaItem> {
        val base = server.baseUrl.trimEnd('/')
        val params = "Recursive=true&IncludeItemTypes=Movie,Series&Limit=100&Fields=Overview,Genres,ProductionYear,CommunityRating,RunTimeTicks"
        val apiUrl = if (server.apiKey.isNotBlank()) {
            "$base/Items?$params&api_key=${server.apiKey.trim()}"
        } else {
            "$base/Items?$params"
        }
        val reqBuilder = Request.Builder().url(apiUrl).header("User-Agent", ua)
        if (server.apiKey.isNotBlank()) {
            reqBuilder.header("X-Emby-Token", server.apiKey.trim())
        }
        val json = runCatching {
            scanHttp.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) "" else res.body?.string()?.take(600_000).orEmpty()
            }
        }.getOrDefault("")
        if (json.isBlank()) return emptyList()

        return runCatching {
            val items: JSONArray = JSONObject(json).optJSONArray("Items") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until items.length()) {
                    val o = items.getJSONObject(i)
                    val id = o.optString("Id")
                    val name = o.optString("Name")
                    if (id.isNotBlank() && name.isNotBlank()) {
                        val isSeries = o.optString("Type").equals("Series", ignoreCase = true)
                        val year = o.optInt("ProductionYear", 2025)
                        val rating = o.optDouble("CommunityRating", 8.0)
                        val ticks = o.optLong("RunTimeTicks", 0L)
                        val mins = if (ticks > 0) ((ticks / 600_000_000L).toInt()).coerceAtLeast(1) else if (isSeries) 45 else 110
                        val genresArr = o.optJSONArray("Genres")
                        val genres = buildList {
                            if (genresArr != null) {
                                for (g in 0 until genresArr.length()) add(genresArr.optString(g))
                            }
                        }
                        val tokenSuffix = if (server.apiKey.isNotBlank()) "&api_key=${server.apiKey.trim()}" else ""
                        val streamUrl = "$base/Videos/$id/stream?static=true$tokenSuffix"
                        val posterUrl = "$base/Items/$id/Images/Primary"
                        val backdropUrl = "$base/Items/$id/Images/Backdrop"
                        val lang = detectLanguage("$name ${genres.joinToString(" ")}")

                        add(
                            MediaItem(
                                id = "${server.id}_$id",
                                title = name,
                                type = if (isSeries) MediaType.SERIES else MediaType.MOVIE,
                                language = lang,
                                genres = genres.ifEmpty { listOf("Movie") },
                                year = year,
                                rating = rating,
                                runtimeMinutes = mins,
                                synopsis = o.optString("Overview", "Streaming from ${server.name}."),
                                posterUrl = posterUrl,
                                backdropUrl = backdropUrl,
                                sources = listOf(
                                    MediaSource(
                                        id = "${server.id}_src_$id",
                                        serverId = server.id,
                                        serverName = server.name,
                                        streamUrl = streamUrl,
                                        quality = "1080p",
                                        reachable = true,
                                        latencyMs = server.latencyMs ?: 50L
                                    )
                                ),
                                popularityScore = (rating * 10).toInt(),
                                addedAt = "$year-01-01"
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Safe regex-only HTML directory scraper supporting Apache Autoindex, Nginx, h5ai, and BDIX portals.
     */
    private fun scanHttpDirectory(
        server: ServerConfig,
        maxDepth: Int,
        maxItems: Int
    ): List<MediaItem> {
        val results = mutableListOf<MediaItem>()
        val visited = mutableSetOf<String>()
        val queue = ArrayDeque<Pair<String, Int>>()
        queue.add(server.baseUrl to 0)

        val anchorRx = Regex("""href\s*=\s*["']([^"'#?]+)["']""", RegexOption.IGNORE_CASE)
        val videoExtRx = Regex("""\.(mp4|mkv|webm|m3u8|avi)$""", RegexOption.IGNORE_CASE)
        val yearRx = Regex("""\b(19|20)\d{2}\b""")
        val skipDirs = Regex("""(parent|sort|css|js|img|image|images|thumb|static|assets|_h5ai|fonts)""", RegexOption.IGNORE_CASE)
        val mediaDirs = Regex("""(movie|film|hindi|bollywood|bangla|bengali|english|hollywood|chinese|mandarin|series|tv|show|anime|drama|4k|1080|720|202\d)""", RegexOption.IGNORE_CASE)

        while (queue.isNotEmpty() && results.size < maxItems) {
            val (currentUrl, depth) = queue.removeFirst()
            if (!visited.add(currentUrl) || !isHttpUrl(currentUrl)) continue

            val html = runCatching {
                val req = Request.Builder().url(currentUrl).header("User-Agent", ua).get().build()
                scanHttp.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) "" else res.body?.string()?.take(350_000).orEmpty()
                }
            }.getOrDefault("")
            if (html.isBlank()) continue

            val baseUri = runCatching { URI(currentUrl) }.getOrNull() ?: continue
            val matches = anchorRx.findAll(html).toList()

            for (m in matches) {
                if (results.size >= maxItems) break
                val rawHref = m.groupValues[1].trim()
                if (rawHref.isEmpty() || rawHref == "/" || rawHref == "../" || rawHref.startsWith("javascript:", true)) continue

                val resolved = runCatching { baseUri.resolve(rawHref).toString() }.getOrNull() ?: continue
                if (!isHttpUrl(resolved)) continue

                val segment = rawHref.trimEnd('/').substringAfterLast('/')
                val decoded = runCatching { URLDecoder.decode(segment, "UTF-8") }.getOrDefault(segment)

                if (videoExtRx.containsMatchIn(rawHref)) {
                    val cleanTitle = decoded
                        .replace(videoExtRx, "")
                        .replace(Regex("""[._]+"""), " ")
                        .replace(Regex("""\b(1080p|720p|480p|4k|uhd|hdr|bluray|web-dl|webrip|hdrip|x264|x265|hevc|aac)\b""", RegexOption.IGNORE_CASE), "")
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                    if (cleanTitle.length < 2) continue

                    val year = yearRx.find(decoded)?.value?.toIntOrNull() ?: 2025
                    val quality = when {
                        decoded.contains("4k", true) || decoded.contains("2160", true) -> "4K"
                        decoded.contains("1080", true) -> "1080p"
                        decoded.contains("720", true) -> "720p"
                        else -> "HD"
                    }
                    val isSeries = Regex("""S\d{1,2}E\d{1,2}|\bepisode\b|\bep\s*\d+""", RegexOption.IGNORE_CASE).containsMatchIn(decoded)
                    val lang = detectLanguage("$decoded $currentUrl")

                    results += MediaItem(
                        id = "${server.id}_${resolved.hashCode()}",
                        title = cleanTitle.take(60),
                        type = if (isSeries) MediaType.SERIES else MediaType.MOVIE,
                        language = lang,
                        genres = listOf(if (isSeries) "Series" else "Movie"),
                        year = year,
                        rating = 7.8,
                        runtimeMinutes = if (isSeries) 45 else 120,
                        synopsis = "Discovered directly from ${server.name} (${server.detectedConnector.label}).",
                        sources = listOf(
                            MediaSource(
                                id = "${server.id}_src_${resolved.hashCode()}",
                                serverId = server.id,
                                serverName = server.name,
                                streamUrl = resolved,
                                quality = quality,
                                reachable = true,
                                latencyMs = server.latencyMs ?: 60L
                            )
                        ),
                        popularityScore = 76,
                        addedAt = "$year-06-01"
                    )
                } else if (depth < maxDepth && rawHref.endsWith("/") && !skipDirs.containsMatchIn(decoded)) {
                    if (queue.size < 12 && (depth == 0 || mediaDirs.containsMatchIn(decoded))) {
                        queue.add(resolved to (depth + 1))
                    }
                }
            }
        }
        return results
    }

    private fun detectLanguage(text: String): ContentLanguage {
        val lower = text.lowercase()
        return when {
            Regex("hindi|bollywood|india|desi|colors|zee|sony|star plus|aaj tak").containsMatchIn(lower) -> ContentLanguage.HINDI
            Regex("bangla|bengali|bangladesh|dhaka|somoy|jamuna|atn|ekattor|ntv|rtv|btv|maasranga|boishakhi").containsMatchIn(lower) -> ContentLanguage.BANGLA
            Regex("chinese|mandarin|cctv|china|phoenix|taiwan|hong kong|cgtn|c-drama").containsMatchIn(lower) -> ContentLanguage.CHINESE
            else -> ContentLanguage.ENGLISH
        }
    }

    fun normalizeTitle(raw: String): String =
        raw.lowercase()
            .replace(Regex("""\b(19|20)\d{2}\b"""), "")
            .replace(Regex("""\b(1080p|720p|4k|uhd|hdr|bluray|web-dl|hdrip)\b"""), "")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()

    fun mergePlayableCatalog(items: List<MediaItem>, servers: List<ServerConfig>): List<MediaItem> {
        val statusMap = servers.associateBy { it.id }
        return items
            .groupBy { "${it.type.name}:${normalizeTitle(it.title)}" }
            .values
            .mapNotNull { group ->
                val primary = group.firstOrNull { it.artResId != null || !it.backdropUrl.isNullOrBlank() || !it.posterUrl.isNullOrBlank() }
                    ?: group.maxByOrNull { it.rating } ?: group.first()
                val reachableSources = group.flatMap { it.sources }
                    .distinctBy { it.streamUrl }
                    .map { src ->
                        val srv = statusMap[src.serverId]
                        val ok = srv == null || (srv.enabled && srv.status == ServerStatus.AVAILABLE)
                        src.copy(reachable = ok, latencyMs = srv?.latencyMs ?: src.latencyMs)
                    }
                    .filter { it.reachable }
                    .sortedBy { it.latencyMs }
                if (reachableSources.isEmpty()) null else primary.copy(sources = reachableSources)
            }
    }
}
