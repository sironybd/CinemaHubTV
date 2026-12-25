package com.cinemahub.tv.data

import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

data class ProbeResult(
    val url: String,
    val status: ChannelStatus,
    val latencyMs: Long?,
    val reason: String? = null
)

class MediaServerClient {
    private val probeDispatcher = Dispatcher().apply {
        maxRequests = 24
        maxRequestsPerHost = 8
    }

    private val playlistHttpClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(4, 30, TimeUnit.SECONDS))
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val probeHttpClient = OkHttpClient.Builder()
        .dispatcher(probeDispatcher)
        .connectionPool(ConnectionPool(20, 30, TimeUnit.SECONDS))
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(2500, TimeUnit.MILLISECONDS)
        .readTimeout(3000, TimeUnit.MILLISECONDS)
        .callTimeout(4500, TimeUnit.MILLISECONDS)
        .build()

    private val epgClient = OkHttpClient.Builder()
        .connectionPool(ConnectionPool(2, 30, TimeUnit.SECONDS))
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    private val attrRegex = Regex("([a-zA-Z0-9_-]+)\\s*=\\s*\"([^\"]*)\"")

    suspend fun fetchAndParsePlaylist(playlist: IptvPlaylist): ParsedM3uResult =
        withContext(Dispatchers.IO) {
            require(isSafeHttpUrl(playlist.url)) { "Invalid playlist link" }
            val req = Request.Builder()
                .url(playlist.url)
                .header("User-Agent", "IPTV/2.2 (Android TV)")
                .build()
            val bodyText = playlistHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IllegalStateException("HTTP ${res.code}")
                }
                val bytes = res.body?.byteStream()?.use { stream -> readBounded(stream, 5 * 1024 * 1024) }
                    ?: throw IllegalStateException("Empty response")
                String(bytes, Charsets.UTF_8)
            }
            parseM3uText(bodyText, playlist)
        }

    fun parseM3uText(rawText: String, playlist: IptvPlaylist): ParsedM3uResult {
        val cleaned = if (rawText.startsWith("\uFEFF")) rawText.substring(1) else rawText
        val lines = cleaned.split('\n')

        val channels = ArrayList<IptvChannel>()
        val epgUrls = LinkedHashSet<String>()
        val seenUrls = HashSet<String>()

        var pendingName = ""
        var pendingCategory = "General"
        var pendingLogo: String? = null
        var pendingTvgId: String? = null
        var pendingTvgName: String? = null
        var pendingLang: String? = null
        var pendingCountry: String? = null
        var pendingReferrer: String? = null
        var pendingUserAgent: String? = null
        var hasExtInf = false

        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue

            if (line.startsWith("#EXTM3U", ignoreCase = true)) {
                for (match in attrRegex.findAll(line)) {
                    val key = match.groupValues[1].lowercase(Locale.US)
                    val value = match.groupValues[2].trim()
                    if (key == "url-tvg" || key == "x-tvg-url" || key == "tvg-url") {
                        value.split(',').forEach { part ->
                            val candidate = part.trim()
                            if (isSafeHttpUrl(candidate)) epgUrls.add(candidate)
                        }
                    }
                }
                continue
            }

            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                hasExtInf = true
                pendingCategory = "General"
                pendingLogo = null
                pendingTvgId = null
                pendingTvgName = null
                pendingLang = null
                pendingCountry = null
                pendingReferrer = null
                pendingUserAgent = null

                val attrs = HashMap<String, String>()
                for (match in attrRegex.findAll(line)) {
                    attrs[match.groupValues[1].lowercase(Locale.US)] = match.groupValues[2].trim()
                }
                pendingTvgId = attrs["tvg-id"]?.ifBlank { null }
                pendingTvgName = attrs["tvg-name"]?.ifBlank { null }
                pendingLogo = attrs["tvg-logo"]?.takeIf { isSafeHttpUrl(it) }
                pendingCategory = attrs["group-title"]?.ifBlank { "General" } ?: "General"
                pendingLang = attrs["tvg-language"]?.ifBlank { null }
                pendingCountry = attrs["tvg-country"]?.ifBlank { null }

                val commaIdx = findTitleComma(line)
                val titlePart = if (commaIdx >= 0) line.substring(commaIdx + 1).trim() else ""
                pendingName = titlePart.ifBlank { pendingTvgName ?: "Live Channel" }
                continue
            }

            if (line.startsWith("#EXTVLCOPT:", ignoreCase = true)) {
                val opt = line.substringAfter(':', "").trim()
                when {
                    opt.startsWith("http-referrer=", ignoreCase = true) -> {
                        val ref = opt.substringAfter('=', "").trim()
                        if (isSafeHttpUrl(ref)) pendingReferrer = ref
                    }
                    opt.startsWith("http-user-agent=", ignoreCase = true) -> {
                        pendingUserAgent = opt.substringAfter('=', "").trim().ifBlank { null }
                    }
                }
                continue
            }

            if (line.startsWith("#")) continue

            if (!isSafeHttpUrl(line)) {
                hasExtInf = false
                continue
            }

            if (!seenUrls.add(line)) {
                hasExtInf = false
                continue
            }

            val finalName = if (hasExtInf && pendingName.isNotBlank()) pendingName else "Channel ${channels.size + 1}"
            channels.add(
                IptvChannel(
                    id = CatalogData.makeChannelId(playlist.id, line, finalName),
                    playlistId = playlist.id,
                    playlistName = playlist.name,
                    scope = playlist.scope,
                    name = finalName,
                    category = pendingCategory,
                    logoUrl = pendingLogo,
                    tvgId = pendingTvgId,
                    tvgName = pendingTvgName,
                    language = pendingLang,
                    country = pendingCountry,
                    streamUrl = line,
                    httpReferrer = pendingReferrer,
                    userAgent = pendingUserAgent,
                    status = ChannelStatus.UNTESTED
                )
            )
            hasExtInf = false
            pendingReferrer = null
            pendingUserAgent = null
            if (channels.size >= 3000) break
        }

        return ParsedM3uResult(channels = channels, epgUrls = epgUrls.toList())
    }

    private fun findTitleComma(line: String): Int {
        var inQuotes = false
        for (i in line.indices) {
            val ch = line[i]
            if (ch == '"') inQuotes = !inQuotes
            else if (ch == ',' && !inQuotes) return i
        }
        return line.lastIndexOf(',')
    }

    suspend fun probeChannelsBatch(
        channels: List<IptvChannel>,
        concurrency: Int = 16,
        onResult: suspend (ProbeResult) -> Unit
    ) = withContext(Dispatchers.IO) {
        val semaphore = Semaphore(concurrency)
        val callbackMutex = Mutex()
        val uniqueByUrl = LinkedHashMap<String, IptvChannel>()
        for (ch in channels) {
            if (!uniqueByUrl.containsKey(ch.streamUrl)) {
                uniqueByUrl[ch.streamUrl] = ch
            }
        }

        coroutineScope {
            uniqueByUrl.values.map { ch ->
                async {
                    semaphore.withPermit {
                        val res = probeSingleUrl(ch.streamUrl, ch.httpReferrer, ch.userAgent)
                        callbackMutex.withLock {
                            onResult(res)
                        }
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun probeSingleUrl(
        url: String,
        httpReferrer: String? = null,
        userAgent: String? = null
    ): ProbeResult = withContext(Dispatchers.IO) {
        if (!isSafeHttpUrl(url)) {
            return@withContext ProbeResult(url, ChannelStatus.OFFLINE, null, "Invalid link")
        }
        val startedAt = System.currentTimeMillis()
        val ua = userAgent ?: "IPTV/2.2 (Android TV)"
        val safeRef = httpReferrer?.takeIf { isSafeHttpUrl(it) }

        // Single fast Range GET avoids HEAD rejections and prevents double connect-timeouts on dead hosts
        val getOutcome = runCatching {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", ua)
                .header("Range", "bytes=0-511")
                .apply { if (safeRef != null) header("Referer", safeRef) }
                .build()
            probeHttpClient.newCall(req).execute().use { res ->
                val ms = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                val contentType = (res.header("Content-Type") ?: "").lowercase(Locale.US)
                val looksHtml = contentType.contains("text/html")
                when {
                    res.code in 200..299 && !looksHtml -> ProbeResult(url, ChannelStatus.WORKING, ms)
                    res.code == 416 || res.code == 405 -> null // retry lightweight HEAD below since host is reachable
                    res.code == 401 || res.code == 403 -> ProbeResult(url, ChannelStatus.OFFLINE, ms, "HTTP ${res.code}")
                    else -> ProbeResult(url, ChannelStatus.OFFLINE, null, "HTTP ${res.code}")
                }
            }
        }.getOrElse { err ->
            return@withContext ProbeResult(url, ChannelStatus.OFFLINE, null, err.javaClass.simpleName)
        }

        if (getOutcome != null) return@withContext getOutcome

        runCatching {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", ua)
                .apply { if (safeRef != null) header("Referer", safeRef) }
                .build()
            probeHttpClient.newCall(req).execute().use { res ->
                val ms = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
                val contentType = (res.header("Content-Type") ?: "").lowercase(Locale.US)
                val looksHtml = contentType.contains("text/html")
                if (res.code in 200..399 && !looksHtml) {
                    ProbeResult(url, ChannelStatus.WORKING, ms)
                } else {
                    ProbeResult(url, ChannelStatus.OFFLINE, null, "HTTP ${res.code}")
                }
            }
        }.getOrElse { err ->
            ProbeResult(url, ChannelStatus.OFFLINE, null, err.javaClass.simpleName)
        }
    }

    /**
     * Streams XMLTV (.xml or .xml.gz) and keeps only programmes overlapping [now - 2h, now + 8h]
     * so memory stays very small on Xiaomi TV Box / Android TV devices.
     */
    suspend fun fetchEpg(epgUrl: String): Map<String, List<EpgProgram>> = withContext(Dispatchers.IO) {
        if (!isSafeHttpUrl(epgUrl)) return@withContext emptyMap()
        val nowMs = System.currentTimeMillis()
        val windowStart = nowMs - 2L * 3600_000L
        val windowEnd = nowMs + 8L * 3600_000L

        val result = HashMap<String, MutableList<EpgProgram>>()
        val displayNames = HashMap<String, MutableList<String>>()

        runCatching {
            val req = Request.Builder()
                .url(epgUrl)
                .header("User-Agent", "IPTV/2.2 (Android TV)")
                .build()
            epgClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@use
                val rawStream = res.body?.byteStream() ?: return@use
                val isGzip = epgUrl.lowercase(Locale.US).contains(".gz") ||
                    (res.header("Content-Type") ?: "").lowercase(Locale.US).contains("gzip")
                val input: InputStream = if (isGzip) GZIPInputStream(rawStream) else rawStream

                input.use { xmlStream ->
                    val parser = Xml.newPullParser()
                    parser.setInput(xmlStream, "UTF-8")

                    var eventType = parser.eventType
                    var currentChannelId = ""
                    var progChannelId = ""
                    var progStart = 0L
                    var progStop = 0L
                    var progTitle = ""
                    var progDesc = ""
                    var activeTag = ""
                    var keptCount = 0

                    while (eventType != XmlPullParser.END_DOCUMENT && keptCount < 12000) {
                        when (eventType) {
                            XmlPullParser.START_TAG -> {
                                activeTag = parser.name ?: ""
                                if (activeTag == "channel") {
                                    currentChannelId = parser.getAttributeValue(null, "id") ?: ""
                                } else if (activeTag == "programme") {
                                    progChannelId = parser.getAttributeValue(null, "channel") ?: ""
                                    progStart = parseXmltvTime(parser.getAttributeValue(null, "start"))
                                    progStop = parseXmltvTime(parser.getAttributeValue(null, "stop"))
                                    progTitle = ""
                                    progDesc = ""
                                }
                            }
                            XmlPullParser.TEXT -> {
                                val txt = parser.text?.trim() ?: ""
                                if (txt.isNotEmpty()) {
                                    when (activeTag) {
                                        "display-name" -> if (currentChannelId.isNotBlank()) {
                                            val list = displayNames.getOrPut(currentChannelId) { ArrayList(2) }
                                            if (list.size < 3) list.add(txt)
                                        }
                                        "title" -> if (progTitle.isEmpty()) progTitle = txt
                                        "desc" -> if (progDesc.isEmpty()) progDesc = txt
                                    }
                                }
                            }
                            XmlPullParser.END_TAG -> {
                                val endTag = parser.name ?: ""
                                if (endTag == "programme" && progChannelId.isNotBlank() && progTitle.isNotBlank()) {
                                    if (progStop > windowStart && progStart < windowEnd && progStop > progStart) {
                                        val entry = EpgProgram(
                                            title = progTitle.take(120),
                                            desc = progDesc.take(240).ifBlank { null },
                                            startMs = progStart,
                                            stopMs = progStop
                                        )
                                        val keys = HashSet<String>(4)
                                        keys.add(progChannelId.lowercase(Locale.US))
                                        keys.add(CatalogData.normalizeEpgKey(progChannelId))
                                        displayNames[progChannelId]?.forEach { dn ->
                                            keys.add(CatalogData.normalizeEpgKey(dn))
                                        }
                                        for (k in keys) {
                                            if (k.isNotBlank()) {
                                                val list = result.getOrPut(k) { ArrayList(4) }
                                                if (list.size < 10) list.add(entry)
                                            }
                                        }
                                        keptCount++
                                    }
                                    progChannelId = ""
                                } else if (endTag == "channel") {
                                    currentChannelId = ""
                                }
                                activeTag = ""
                            }
                        }
                        eventType = parser.next()
                    }
                }
            }
        }

        for (list in result.values) {
            list.sortBy { it.startMs }
        }
        result
    }

    private fun parseXmltvTime(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val trimmed = raw.trim()
        val withTz = trimmed.length >= 19
        return runCatching {
            val pattern = if (withTz) "yyyyMMddHHmmss Z" else "yyyyMMddHHmmss"
            val sample = if (withTz) trimmed.take(20) else trimmed.take(14)
            val sdf = SimpleDateFormat(pattern, Locale.US)
            if (!withTz) sdf.timeZone = TimeZone.getTimeZone("UTC")
            sdf.parse(sample)?.time ?: 0L
        }.getOrDefault(0L)
    }

    private fun readBounded(stream: InputStream, maxBytes: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) throw IllegalStateException("Playlist file exceeds 5 MB limit")
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
