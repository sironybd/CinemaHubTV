package com.cinemahub.tv.data

enum class MediaType { MOVIE, SERIES }

enum class ContentLanguage(val code: String, val displayName: String) {
    HINDI("hi", "Hindi"),
    BANGLA("bn", "Bangla"),
    ENGLISH("en", "English"),
    CHINESE("zh", "Chinese (Mandarin)");

    companion object {
        val defaultPriority = listOf(HINDI, BANGLA, ENGLISH, CHINESE)
    }
}

enum class ServerProtocol { BDIX_HTTP, HTTP_DIR, HLS, JELLYFIN, EMBY, M3U_IPTV, NAS }

enum class ServerStatus { AVAILABLE, UNAVAILABLE, UNTESTED }

data class MediaSource(
    val id: String,
    val serverId: String,
    val serverName: String,
    val streamUrl: String,
    val quality: String = "1080p",
    val reachable: Boolean = true,
    val latencyMs: Long = 0L
)

data class MediaItem(
    val id: String,
    val title: String,
    val type: MediaType,
    val language: ContentLanguage,
    val genres: List<String>,
    val year: Int,
    val rating: Double,
    val runtimeMinutes: Int,
    val synopsis: String,
    val sources: List<MediaSource> = emptyList(),
    val popularityScore: Int = 0
)

data class LiveChannel(
    val id: String,
    val name: String,
    val category: String,
    val language: ContentLanguage,
    val streamUrl: String,
    val serverId: String,
    val isBangladeshFeatured: Boolean = true
)

data class ServerConfig(
    val id: String,
    val name: String,
    val protocol: ServerProtocol,
    val baseUrl: String,
    val enabled: Boolean = true,
    val status: ServerStatus = ServerStatus.UNTESTED,
    val latencyMs: Long? = null
)

data class UserPreferences(
    val languageOrder: List<ContentLanguage> = ContentLanguage.defaultPriority,
    val defaultSubtitleLang: String = "en",
    val autoNextEpisode: Boolean = true
)
