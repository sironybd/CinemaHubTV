package com.cinemahub.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.system.measureTimeMillis

/**
 * Checks connectivity for all configured servers directly on the TV Box network.
 * Only servers returning HTTP 200..399 are marked AVAILABLE and shown in the catalog.
 */
class MediaServerClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun probeServer(server: ServerConfig): ServerConfig = withContext(Dispatchers.IO) {
        if (!server.baseUrl.startsWith("http://") && !server.baseUrl.startsWith("https://")) {
            return@withContext server.copy(status = ServerStatus.UNAVAILABLE, latencyMs = null)
        }
        return@withContext try {
            var code = 0
            val elapsed = measureTimeMillis {
                val req = Request.Builder().url(server.baseUrl).head().build()
                http.newCall(req).execute().use { code = it.code }
            }
            val status = if (code in 200..399) ServerStatus.AVAILABLE else ServerStatus.UNAVAILABLE
            server.copy(status = status, latencyMs = elapsed)
        } catch (e: Exception) {
            server.copy(status = ServerStatus.UNAVAILABLE, latencyMs = null)
        }
    }

    fun normalizeTitle(raw: String): String =
        raw.lowercase()
            .replace(Regex("""\b(19|20)\d{2}\b"""), "")
            .replace(Regex("""\b(1080p|720p|4k|uhd|hdr|bluray|web-dl)\b"""), "")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()

    fun mergePlayableCatalog(items: List<MediaItem>, servers: List<ServerConfig>): List<MediaItem> {
        val statusMap = servers.associateBy { it.id }
        return items
            .groupBy { "${it.type.name}:${normalizeTitle(it.title)}" }
            .values
            .mapNotNull { group ->
                val primary = group.maxByOrNull { it.rating } ?: group.first()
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
