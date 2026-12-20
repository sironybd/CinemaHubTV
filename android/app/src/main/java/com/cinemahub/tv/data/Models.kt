package com.cinemahub.tv.data

import androidx.annotation.DrawableRes

enum class MediaType { MOVIE, SERIES }

enum class ContentLanguage(val code: String, val displayName: String, val shortName: String) {
    HINDI("hi", "Hindi", "Hindi"),
    BANGLA("bn", "Bangla", "Bangla"),
    ENGLISH("en", "English", "English"),
    CHINESE("zh", "Chinese (Mandarin)", "Chinese");

    companion object {
        val defaultPriority = listOf(HINDI, BANGLA, ENGLISH, CHINESE)
    }
}

enum class ServerProtocol(val label: String) {
    BDIX_HTTP("BDIX / FTP HTTP"),
    HTTP_DIR("HTTP Directory"),
    HLS("Adaptive HLS"),
    JELLYFIN("Jellyfin"),
    EMBY("Emby"),
    FLUSSONIC("Flussonic Live"),
    M3U_IPTV("M3U / IPTV"),
    NAS("Personal NAS")
}

/**
 * Connector types inspired by shamim0183/janala auto-discovery architecture.
 */
enum class ConnectorType(val label: String) {
    UNKNOWN("Auto"),
    H5AI("h5ai"),
    AUTOINDEX("Autoindex"),
    JELLYFIN("Jellyfin"),
    EMBY("Emby"),
    FLUSSONIC("Flussonic"),
    M3U_IPTV("M3U"),
    HLS("HLS"),
    CMS_PORTAL("CMS Portal"),
    DIRECT_FILE("Direct")
}

enum class ServerStatus { AVAILABLE, UNAVAILABLE, CHECKING, UNTESTED }

data class MediaSource(
    val id: String,
    val serverId: String,
    val serverName: String,
    val streamUrl: String,
    val quality: String = "1080p",
    val reachable: Boolean = true,
    val latencyMs: Long = 0L
)

data class EpisodeItem(
    val id: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val runtimeMinutes: Int,
    val synopsis: String,
    val sources: List<MediaSource>
)

data class SeasonGroup(
    val seasonNumber: Int,
    val title: String,
    val episodes: List<EpisodeItem>
)

data class MediaItem(
    val id: String,
    val title: String,
    val type: MediaType,
    val language: ContentLanguage,
    val audioLanguages: List<ContentLanguage> = listOf(language),
    val subtitleLanguages: List<ContentLanguage> = ContentLanguage.defaultPriority,
    val genres: List<String> = emptyList(),
    val year: Int = 2025,
    val rating: Double = 8.0,
    val runtimeMinutes: Int = 110,
    val cast: List<String> = emptyList(),
    val synopsis: String = "",
    @DrawableRes val artResId: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val accentColor: Long = 0xFFE50914L,
    val sources: List<MediaSource> = emptyList(),
    val seasons: List<SeasonGroup> = emptyList(),
    val popularityScore: Int = 0,
    val watchCount: Int = 0,
    val addedAt: String = "2026-12-01",
    val featured: Boolean = false
)

data class LiveChannel(
    val id: String,
    val name: String,
    val category: String,
    val language: ContentLanguage,
    val logoText: String = name.take(2).uppercase(),
    val logoUrl: String? = null,
    val accentColor: Long = 0xFFDC2626L,
    val streamUrl: String,
    val serverId: String,
    val isBangladeshFeatured: Boolean = true
)

data class ServerConfig(
    val id: String,
    val name: String,
    val protocol: ServerProtocol,
    val baseUrl: String,
    val apiKey: String = "",
    val enabled: Boolean = true,
    val status: ServerStatus = ServerStatus.UNTESTED,
    val detectedConnector: ConnectorType = ConnectorType.UNKNOWN,
    val latencyMs: Long? = null,
    val discoveredMovies: Int = 0,
    val discoveredChannels: Int = 0,
    val statusNote: String = "Auto-checked on launch",
    val isCustom: Boolean = false
)

data class WatchProgress(
    val mediaId: String,
    val episodeId: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAt: Long = 0L
)

data class UserPreferences(
    val languageOrder: List<ContentLanguage> = ContentLanguage.defaultPriority,
    val defaultSubtitleLang: String = "en",
    val autoNextEpisode: Boolean = true
)

data class PlaybackRequest(
    val title: String,
    val mediaId: String,
    val streamUrl: String,
    val subtitleText: String = "",
    val sources: List<MediaSource> = emptyList(),
    val liveChannel: LiveChannel? = null,
    val episode: EpisodeItem? = null,
    val nextEpisode: EpisodeItem? = null,
    val parentMedia: MediaItem? = null,
    val startPositionMs: Long = 0L
)

fun formatRuntime(minutes: Int): String {
    if (minutes <= 0) return ""
    if (minutes < 60) return "${minutes}m"
    val h = minutes / 60
    val m = minutes % 60
    return if (m > 0) "${h}h ${m}m" else "${h}h"
}

fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
