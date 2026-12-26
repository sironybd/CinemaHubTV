package com.cinemahub.tv.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

private const val MAX_CACHE_FILE_BYTES = 10L * 1024L * 1024L

private val Context.iptvDataStore by preferencesDataStore(
    name = "cinemahub_iptv_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

data class StartupData(
    val scanMode: String,
    val scanIntervalDays: Int,
    val lastScanAt: Long,
    val thumbnailSize: String,
    val maxLatencyMs: Int,
    val playerStep2Mode: String,
    val playerStep3Mode: String,
    val playerStep4Mode: String,
    val playerControlsTimeoutSeconds: Int,
    val showHomeFavorites: Boolean,
    val showHomeFrequent: Boolean,
    val showHomeRecent: Boolean,
    val showHomeCategories: Boolean,
    val customBrandRowsEnabled: Boolean,
    val disabledBrandGroups: Set<String>,
    val disabledCategories: Set<String>,
    val sidebarPinned: List<String>,
    val errorSkipSeconds: Int,
    val showSkipNowButton: Boolean,
    val showStayHereButton: Boolean,
    val playlists: List<IptvPlaylist>,
    val favoriteIds: Set<String>,
    val favoriteSnapshots: Map<String, IptvChannel>,
    val recentIds: List<String>,
    val watchCounts: Map<String, Int>,
    val channelSyncOffsets: Map<String, Int>,
    val hiddenIds: Set<String>,
    val hiddenSnapshots: Map<String, IptvChannel>,
    val selectedLanguages: Set<String>,
    val cachedStdChannels: List<IptvChannel>,
    val fileStdChannels: List<IptvChannel>,
    val profile2Enabled: Boolean,
    val profile2Name: String,
    val profile2AutoDeleteDays: Int,
    val profile2LastUsedAt: Long,
    val incPlaylists: List<IptvPlaylist>,
    val incFavoriteIds: Set<String>,
    val incFavoriteSnapshots: Map<String, IptvChannel>,
    val incHiddenIds: Set<String>,
    val incHiddenSnapshots: Map<String, IptvChannel>,
    val incWatchCounts: Map<String, Int>,
    val incChannelSyncOffsets: Map<String, Int>,
    val incPinHash: String?,
    val incRecentIds: List<String> = emptyList(),
    val backupFolderId: String? = null,
    val backupFolderPath: String? = null,
    val backupFolderLabel: String? = null,
    val cachedIncChannels: List<IptvChannel>,
    val fileIncChannels: List<IptvChannel>
)

data class FastBootData(
    val scanMode: String,
    val scanIntervalDays: Int,
    val lastScanAt: Long,
    val thumbnailSize: String,
    val maxLatencyMs: Int,
    val playerStep2Mode: String,
    val playerStep3Mode: String,
    val playerStep4Mode: String,
    val playerControlsTimeoutSeconds: Int,
    val showHomeFavorites: Boolean,
    val showHomeFrequent: Boolean,
    val showHomeRecent: Boolean,
    val showHomeCategories: Boolean,
    val customBrandRowsEnabled: Boolean,
    val disabledBrandGroups: Set<String>,
    val disabledCategories: Set<String>,
    val sidebarPinned: List<String>,
    val errorSkipSeconds: Int,
    val showSkipNowButton: Boolean,
    val showStayHereButton: Boolean,
    val playlists: List<IptvPlaylist>,
    val favoriteIds: Set<String>,
    val favoriteSnapshots: Map<String, IptvChannel>,
    val recentIds: List<String>,
    val watchCounts: Map<String, Int>,
    val channelSyncOffsets: Map<String, Int>,
    val hiddenIds: Set<String>,
    val hiddenSnapshots: Map<String, IptvChannel>,
    val selectedLanguages: Set<String>,
    val homePreviewChannels: List<IptvChannel>,
    val profile2Enabled: Boolean,
    val profile2Name: String,
    val profile2AutoDeleteDays: Int,
    val profile2LastUsedAt: Long,
    val incPlaylists: List<IptvPlaylist>,
    val incFavoriteIds: Set<String>,
    val incFavoriteSnapshots: Map<String, IptvChannel>,
    val incHiddenIds: Set<String>,
    val incHiddenSnapshots: Map<String, IptvChannel>,
    val incWatchCounts: Map<String, Int>,
    val incChannelSyncOffsets: Map<String, Int>,
    val incPinHash: String?,
    val incRecentIds: List<String> = emptyList(),
    val backupFolderId: String? = null,
    val backupFolderPath: String? = null,
    val backupFolderLabel: String? = null
)

data class FullBackupSettings(
    val selectedLanguages: Set<String>?,
    val disabledCategories: Set<String>?,
    val disabledBrandGroups: Set<String>?,
    val sidebarPinned: List<String>?,
    val scanMode: String?,
    val scanIntervalDays: Int?,
    val thumbnailSize: String?,
    val maxLatencyMs: Int?,
    val playerStep2Mode: String?,
    val playerStep3Mode: String?,
    val playerStep4Mode: String?,
    val playerControlsTimeoutSeconds: Int?,
    val showHomeFavorites: Boolean?,
    val showHomeFrequent: Boolean?,
    val showHomeRecent: Boolean?,
    val showHomeCategories: Boolean?,
    val customBrandRowsEnabled: Boolean?,
    val errorSkipSeconds: Int?,
    val showSkipNowButton: Boolean?,
    val showStayHereButton: Boolean?
)

data class FullBackupProfile2(
    val enabled: Boolean,
    val name: String,
    val autoDeleteDays: Int,
    val lastUsedAt: Long,
    val pinHash: String?,
    val playlists: List<IptvPlaylist>,
    val channels: List<IptvChannel>,
    val favorites: List<IptvChannel>,
    val hidden: List<IptvChannel>,
    val watchCounts: Map<String, Int>,
    val channelSyncOffsets: Map<String, Int>? = null,
    val recentIds: List<String>? = null
)

data class FullBackupData(
    val isFullBackup: Boolean,
    val playlists: List<IptvPlaylist>,
    val channels: List<IptvChannel>,
    val favorites: List<IptvChannel>,
    val hidden: List<IptvChannel>,
    val recentIds: List<String>?,
    val watchCounts: Map<String, Int>?,
    val channelSyncOffsets: Map<String, Int>? = null,
    val lastScanAt: Long?,
    val settings: FullBackupSettings?,
    val profile2: FullBackupProfile2?
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val playlists = stringPreferencesKey("std_playlists_json")
        val favorites = stringPreferencesKey("std_favorites_json")
        val recent = stringPreferencesKey("std_recent_json")
        val watchCounts = stringPreferencesKey("std_watch_counts_json")
        val hiddenIds = stringPreferencesKey("std_hidden_ids_json")
        val selectedLanguages = stringPreferencesKey("std_selected_languages_json")
        val languagesConfigured = booleanPreferencesKey("std_selected_languages_configured_v1")
        val languagesSentinelV2 = booleanPreferencesKey("std_selected_languages_sentinel_v2")
        val autoScan = booleanPreferencesKey("auto_scan_launch")
        val scanMode = stringPreferencesKey("scan_mode")
        val scanIntervalDays = intPreferencesKey("scan_interval_days")
        val lastScanAt = stringPreferencesKey("last_scan_at")
        val thumbnailSize = stringPreferencesKey("thumbnail_size")
        val maxLatencyMs = intPreferencesKey("max_latency_ms")
        val playerStep2Mode = stringPreferencesKey("player_step2_mode")
        val playerStep3Mode = stringPreferencesKey("player_step3_mode")
        val playerStep4Mode = stringPreferencesKey("player_step4_mode")
        val playerControlsTimeoutSeconds = intPreferencesKey("player_controls_timeout_sec")
        val showHomeFavorites = booleanPreferencesKey("show_home_favorites")
        val showHomeFrequent = booleanPreferencesKey("show_home_frequent")
        val showHomeRecent = booleanPreferencesKey("show_home_recent")
        val showHomeCategories = booleanPreferencesKey("show_home_categories")
        val customBrandRowsEnabled = booleanPreferencesKey("custom_brand_rows_enabled")
        val disabledBrandGroups = stringPreferencesKey("disabled_brand_groups_json")
        val disabledCategories = stringPreferencesKey("disabled_categories_json")
        val sidebarPinned = stringPreferencesKey("sidebar_pinned_json")
        val errorSkipSeconds = intPreferencesKey("error_skip_seconds")
        val showSkipNowButton = booleanPreferencesKey("show_skip_now_button")
        val showStayHereButton = booleanPreferencesKey("show_stay_here_button")

        val incPlaylists = stringPreferencesKey("inc_playlists_json")
        val incFavorites = stringPreferencesKey("inc_favorites_json")
        val incRecent = stringPreferencesKey("inc_recent_json")
        val incWatchCounts = stringPreferencesKey("inc_watch_counts_json")
        val incHiddenIds = stringPreferencesKey("inc_hidden_ids_json")
        val incPinHash = stringPreferencesKey("inc_pin_hash")
        val incFileChannels = stringPreferencesKey("inc_file_channels_json")
        val stdFileChannels = stringPreferencesKey("std_file_channels_json")
        val profile2Enabled = booleanPreferencesKey("profile2_enabled")
        val profile2Name = stringPreferencesKey("profile2_name")
        val profile2AutoDeleteDays = intPreferencesKey("profile2_autodelete_days")
        val profile2LastUsedAt = stringPreferencesKey("profile2_last_used_at")
        val channelSyncOffsets = stringPreferencesKey("std_channel_sync_offsets_json")
        val incChannelSyncOffsets = stringPreferencesKey("inc_channel_sync_offsets_json")
        val backupFolderId = stringPreferencesKey("backup_folder_id")
        val backupFolderPath = stringPreferencesKey("backup_folder_path")
        val backupFolderLabel = stringPreferencesKey("backup_folder_label")
    }

    private fun safePrefsFlow(): Flow<Preferences> =
        context.iptvDataStore.data.catch { err ->
            if (err is IOException) emit(emptyPreferences())
            else emit(emptyPreferences())
        }

    private fun readFileSafely(file: File): String? {
        if (!file.exists() || !file.isFile) return null
        val len = file.length()
        if (len <= 0L || len > MAX_CACHE_FILE_BYTES) {
            if (len > MAX_CACHE_FILE_BYTES) runCatching { file.delete() }
            return null
        }
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    suspend fun loadAutoScan(): Boolean =
        safePrefsFlow().map { it[Keys.autoScan] ?: true }.first()

    suspend fun saveAutoScan(enabled: Boolean) {
        runCatching { context.iptvDataStore.edit { it[Keys.autoScan] = enabled } }
    }

    suspend fun loadScanMode(): String =
        safePrefsFlow().map { it[Keys.scanMode] }.first()
            ?.takeIf { it == "first_time" || it == "on_launch" || it == "every_n_days" }
            ?: "first_time"

    suspend fun saveScanMode(mode: String) {
        val clean = if (mode == "on_launch" || mode == "every_n_days") mode else "first_time"
        context.iptvDataStore.edit { it[Keys.scanMode] = clean }
    }

    suspend fun loadScanIntervalDays(): Int =
        safePrefsFlow().map { it[Keys.scanIntervalDays] ?: 7 }.first().coerceIn(1, 365)

    suspend fun saveScanIntervalDays(days: Int) {
        context.iptvDataStore.edit { it[Keys.scanIntervalDays] = days.coerceIn(1, 365) }
    }

    suspend fun loadLastScanAt(): Long =
        safePrefsFlow().map { it[Keys.lastScanAt] }.first()?.toLongOrNull() ?: 0L

    suspend fun saveLastScanAt(ms: Long) {
        context.iptvDataStore.edit { it[Keys.lastScanAt] = ms.toString() }
    }

    suspend fun saveCachedChannels(
        scope: PlaylistScope,
        channels: List<IptvChannel>,
        favoriteIds: Set<String> = emptySet(),
        recentIds: List<String> = emptyList()
    ) {
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.filesDir, "iptv_${scope.name.lowercase()}_channels_cache.json")
                // Keep favorited channels first, then working channels, so cached Home & Favorites survive restarts
                val ordered = channels.sortedWith(
                    compareBy<IptvChannel>(
                        { if (favoriteIds.contains(it.id)) 0 else 1 },
                        { if (it.status == ChannelStatus.WORKING) 0 else 1 }
                    )
                ).take(4000)
                file.writeText(encodeChannels(ordered, includeStatus = true))

                // Save a tiny instant-boot preview for Home so the first frame paints immediately on launch
                if (scope == PlaylistScope.STANDARD) {
                    val recentSet = recentIds.take(24).toSet()
                    val preview = channels.sortedWith(
                        compareBy<IptvChannel>(
                            { if (favoriteIds.contains(it.id)) 0 else if (recentSet.contains(it.id)) 1 else 2 },
                            { if (it.status == ChannelStatus.WORKING) 0 else 1 },
                            { it.latencyMs ?: Long.MAX_VALUE }
                        )
                    ).filter {
                        favoriteIds.contains(it.id) || recentSet.contains(it.id) || it.status == ChannelStatus.WORKING
                    }.take(120)
                    val previewFile = File(context.filesDir, "iptv_standard_home_preview.json")
                    previewFile.writeText(encodeChannels(preview, includeStatus = true))
                }
            }
        }
    }

    suspend fun loadHomePreviewChannels(): List<IptvChannel> = withContext(Dispatchers.IO) {
        runCatching {
            val file = File(context.filesDir, "iptv_standard_home_preview.json")
            val text = readFileSafely(file) ?: return@runCatching emptyList()
            decodeChannels(text, PlaylistScope.STANDARD)
        }.getOrDefault(emptyList())
    }

    suspend fun loadFastBootData(): FastBootData = withContext(Dispatchers.IO) {
        coroutineScope {
            val previewDef = async { loadHomePreviewChannels() }
            val favSnapStdDef = async { loadFavoriteSnapshots(PlaylistScope.STANDARD) }
            val favSnapIncDef = async { loadFavoriteSnapshots(PlaylistScope.INCOGNITO) }
            val hidSnapStdDef = async { loadHiddenSnapshots(PlaylistScope.STANDARD) }
            val hidSnapIncDef = async { loadHiddenSnapshots(PlaylistScope.INCOGNITO) }

            val prefs = safePrefsFlow().first()

            val rawScanMode = prefs[Keys.scanMode]
            val scanModeVal = if (rawScanMode == "first_time" || rawScanMode == "on_launch" || rawScanMode == "every_n_days") rawScanMode else "first_time"
            val scanIntervalVal = (prefs[Keys.scanIntervalDays] ?: 7).coerceIn(1, 365)
            val lastScanVal = prefs[Keys.lastScanAt]?.toLongOrNull() ?: 0L
            val rawThumb = prefs[Keys.thumbnailSize] ?: "medium"
            val thumbVal = if (rawThumb == "small" || rawThumb == "large") rawThumb else "medium"
            val maxLatVal = prefs[Keys.maxLatencyMs] ?: 0
            val rawStep2 = prefs[Keys.playerStep2Mode]
            val step2Val = if (rawStep2 == "recent" || rawStep2 == "frequent" || rawStep2 == "favorite") rawStep2 else "recent"
            val validOptionalSteps = setOf("none", "recent", "frequent", "favorite", "category", "all")
            val step3Val = prefs[Keys.playerStep3Mode]?.takeIf { it in validOptionalSteps } ?: "category"
            val step4Val = prefs[Keys.playerStep4Mode]?.takeIf { it in validOptionalSteps } ?: "all"
            val rawTimeout = prefs[Keys.playerControlsTimeoutSeconds] ?: 10
            val timeoutVal = if (rawTimeout in setOf(5, 8, 10, 15, 20, 30, 45, 60)) rawTimeout else 10
            val rawErrSkip = prefs[Keys.errorSkipSeconds] ?: 3
            val errSkipVal = if (rawErrSkip in setOf(0, 1, 2, 3, 5, 8, 10)) rawErrSkip else 3

            val disabledBrandsVal = prefs[Keys.disabledBrandGroups]?.let { decodeStringList(it).map { s -> s.lowercase() }.toSet() } ?: emptySet()
            val disabledCatsVal = prefs[Keys.disabledCategories]?.let { decodeStringList(it).map { s -> s.lowercase() }.toSet() } ?: emptySet()
            val pinnedVal = prefs[Keys.sidebarPinned]?.let { decodeStringList(it).distinct() } ?: emptyList()

            val stdPlsRaw = prefs[Keys.playlists]
            val stdPlaylistsVal = if (stdPlsRaw.isNullOrBlank()) {
                CatalogData.defaultPlaylists
            } else {
                decodePlaylists(stdPlsRaw, PlaylistScope.STANDARD).ifEmpty { CatalogData.defaultPlaylists }
            }
            val stdFavsVal = prefs[Keys.favorites]?.let { decodeStringList(it).toSet() } ?: emptySet()
            val stdRecentVal = prefs[Keys.recent]?.let { decodeStringList(it) } ?: emptyList()
            val stdCountsVal = prefs[Keys.watchCounts]?.let { decodeWatchCounts(it) } ?: emptyMap()
            val stdSyncVal = prefs[Keys.channelSyncOffsets]?.let { decodeSyncOffsets(it) } ?: emptyMap()
            val stdHiddenVal = prefs[Keys.hiddenIds]?.let { decodeStringList(it).toSet() } ?: emptySet()

            val langsConfigured = prefs[Keys.languagesConfigured] ?: false
            val langsV2 = prefs[Keys.languagesSentinelV2] ?: false
            val langsRaw = prefs[Keys.selectedLanguages]
            val langsVal = if (!langsConfigured || langsRaw == null) {
                CatalogData.DEFAULT_SELECTED_LANGUAGES
            } else {
                val decoded = decodeStringList(langsRaw).toSet()
                if (!langsV2 && decoded.isEmpty()) setOf(CatalogData.ALL_LANGUAGES_SENTINEL) else decoded
            }

            val incPlsRaw = prefs[Keys.incPlaylists]
            val incPlaylistsVal = if (incPlsRaw.isNullOrBlank()) emptyList() else decodePlaylists(incPlsRaw, PlaylistScope.INCOGNITO)
            val explicitP2 = prefs[Keys.profile2Enabled]
            val p2EnabledVal = explicitP2 ?: (!incPlsRaw.isNullOrBlank() && incPlsRaw != "[]")
            val p2NameVal = prefs[Keys.profile2Name]?.ifBlank { "Profile 2" } ?: "Profile 2"
            val p2AutoDelVal = prefs[Keys.profile2AutoDeleteDays] ?: 0
            val p2LastUsedVal = prefs[Keys.profile2LastUsedAt]?.toLongOrNull() ?: 0L

            val incFavsVal = prefs[Keys.incFavorites]?.let { decodeStringList(it).toSet() } ?: emptySet()
            val incHiddenVal = prefs[Keys.incHiddenIds]?.let { decodeStringList(it).toSet() } ?: emptySet()
            val incCountsVal = prefs[Keys.incWatchCounts]?.let { decodeWatchCounts(it) } ?: emptyMap()
            val incSyncVal = prefs[Keys.incChannelSyncOffsets]?.let { decodeSyncOffsets(it) } ?: emptyMap()
            val incPinVal = prefs[Keys.incPinHash]?.ifBlank { null }
            val incRecentVal = prefs[Keys.incRecent]?.let { decodeStringList(it) } ?: emptyList()

            FastBootData(
                scanMode = scanModeVal,
                scanIntervalDays = scanIntervalVal,
                lastScanAt = lastScanVal,
                thumbnailSize = thumbVal,
                maxLatencyMs = maxLatVal,
                playerStep2Mode = step2Val,
                playerStep3Mode = step3Val,
                playerStep4Mode = step4Val,
                playerControlsTimeoutSeconds = timeoutVal,
                showHomeFavorites = prefs[Keys.showHomeFavorites] ?: true,
                showHomeFrequent = prefs[Keys.showHomeFrequent] ?: true,
                showHomeRecent = prefs[Keys.showHomeRecent] ?: true,
                showHomeCategories = prefs[Keys.showHomeCategories] ?: true,
                customBrandRowsEnabled = prefs[Keys.customBrandRowsEnabled] ?: true,
                disabledBrandGroups = disabledBrandsVal,
                disabledCategories = disabledCatsVal,
                sidebarPinned = pinnedVal,
                errorSkipSeconds = errSkipVal,
                showSkipNowButton = prefs[Keys.showSkipNowButton] ?: true,
                showStayHereButton = prefs[Keys.showStayHereButton] ?: true,
                playlists = stdPlaylistsVal,
                favoriteIds = stdFavsVal,
                favoriteSnapshots = favSnapStdDef.await(),
                recentIds = stdRecentVal,
                watchCounts = stdCountsVal,
                channelSyncOffsets = stdSyncVal,
                hiddenIds = stdHiddenVal,
                hiddenSnapshots = hidSnapStdDef.await(),
                selectedLanguages = langsVal,
                homePreviewChannels = previewDef.await(),
                profile2Enabled = p2EnabledVal,
                profile2Name = p2NameVal,
                profile2AutoDeleteDays = p2AutoDelVal,
                profile2LastUsedAt = p2LastUsedVal,
                incPlaylists = incPlaylistsVal,
                incFavoriteIds = incFavsVal,
                incFavoriteSnapshots = favSnapIncDef.await(),
                incHiddenIds = incHiddenVal,
                incHiddenSnapshots = hidSnapIncDef.await(),
                incWatchCounts = incCountsVal,
                incChannelSyncOffsets = incSyncVal,
                incPinHash = incPinVal,
                incRecentIds = incRecentVal,
                backupFolderId = prefs[Keys.backupFolderId]?.ifBlank { null },
                backupFolderPath = prefs[Keys.backupFolderPath]?.ifBlank { null },
                backupFolderLabel = prefs[Keys.backupFolderLabel]?.ifBlank { null }
            )
        }
    }

    suspend fun loadAllStartupData(): StartupData = withContext(Dispatchers.IO) {
        coroutineScope {
            val cachedStdDef = async { loadCachedChannels(PlaylistScope.STANDARD) }
            val cachedIncDef = async { loadCachedChannels(PlaylistScope.INCOGNITO) }
            val favSnapStdDef = async { loadFavoriteSnapshots(PlaylistScope.STANDARD) }
            val favSnapIncDef = async { loadFavoriteSnapshots(PlaylistScope.INCOGNITO) }
            val hidSnapStdDef = async { loadHiddenSnapshots(PlaylistScope.STANDARD) }
            val hidSnapIncDef = async { loadHiddenSnapshots(PlaylistScope.INCOGNITO) }

            val prefs = safePrefsFlow().first()

            val rawScanMode = prefs[Keys.scanMode]
            val scanModeVal = if (rawScanMode == "first_time" || rawScanMode == "on_launch" || rawScanMode == "every_n_days") rawScanMode else "first_time"
            val scanIntervalVal = (prefs[Keys.scanIntervalDays] ?: 7).coerceIn(1, 365)
            val lastScanVal = prefs[Keys.lastScanAt]?.toLongOrNull() ?: 0L
            val rawThumb = prefs[Keys.thumbnailSize] ?: "medium"
            val thumbVal = if (rawThumb == "small" || rawThumb == "large") rawThumb else "medium"
            val maxLatVal = prefs[Keys.maxLatencyMs] ?: 0
            val rawStep2 = prefs[Keys.playerStep2Mode]
            val step2Val = if (rawStep2 == "recent" || rawStep2 == "frequent" || rawStep2 == "favorite") rawStep2 else "recent"
            val validOptionalSteps = setOf("none", "recent", "frequent", "favorite", "category", "all")
            val step3Val = prefs[Keys.playerStep3Mode]?.takeIf { it in validOptionalSteps } ?: "category"
            val step4Val = prefs[Keys.playerStep4Mode]?.takeIf { it in validOptionalSteps } ?: "all"
            val rawTimeout = prefs[Keys.playerControlsTimeoutSeconds] ?: 10
            val timeoutVal = if (rawTimeout in setOf(5, 8, 10, 15, 20, 30, 45, 60)) rawTimeout else 10
            val rawErrSkip = prefs[Keys.errorSkipSeconds] ?: 3
            val errSkipVal = if (rawErrSkip in setOf(0, 1, 2, 3, 5, 8, 10)) rawErrSkip else 3

            val disabledBrandsVal = prefs[Keys.disabledBrandGroups]?.let { decodeStringList(it).map { s -> s.lowercase() }.toSet() } ?: emptySet()
            val disabledCatsVal = prefs[Keys.disabledCategories]?.let { decodeStringList(it).map { s -> s.lowercase() }.toSet() } ?: emptySet()
            val pinnedVal = prefs[Keys.sidebarPinned]?.let { decodeStringList(it).distinct() } ?: emptyList()

            val stdPlsRaw = prefs[Keys.playlists]
            val stdPlaylistsVal = if (stdPlsRaw.isNullOrBlank()) {
                CatalogData.defaultPlaylists
            } else {
                decodePlaylists(stdPlsRaw, PlaylistScope.STANDARD).ifEmpty { CatalogData.defaultPlaylists }
            }
            val stdFavsVal = prefs[Keys.favorites]?.let { decodeStringList(it).toSet() } ?: emptySet()
            val stdRecentVal = prefs[Keys.recent]?.let { decodeStringList(it) } ?: emptyList()
            val stdCountsVal = prefs[Keys.watchCounts]?.let { decodeWatchCounts(it) } ?: emptyMap()
            val stdSyncVal = prefs[Keys.channelSyncOffsets]?.let { decodeSyncOffsets(it) } ?: emptyMap()
            val stdHiddenVal = prefs[Keys.hiddenIds]?.let { decodeStringList(it).toSet() } ?: emptySet()

            val langsConfigured = prefs[Keys.languagesConfigured] ?: false
            val langsV2 = prefs[Keys.languagesSentinelV2] ?: false
            val langsRaw = prefs[Keys.selectedLanguages]
            val langsVal = if (!langsConfigured || langsRaw == null) {
                CatalogData.DEFAULT_SELECTED_LANGUAGES
            } else {
                val decoded = decodeStringList(langsRaw).toSet()
                if (!langsV2 && decoded.isEmpty()) setOf(CatalogData.ALL_LANGUAGES_SENTINEL) else decoded
            }

            val stdFileChs = prefs[Keys.stdFileChannels]?.let { decodeChannels(it, PlaylistScope.STANDARD) } ?: emptyList()
            val incFileChs = prefs[Keys.incFileChannels]?.let { decodeChannels(it, PlaylistScope.INCOGNITO) } ?: emptyList()

            val incPlsRaw = prefs[Keys.incPlaylists]
            val incPlaylistsVal = if (incPlsRaw.isNullOrBlank()) emptyList() else decodePlaylists(incPlsRaw, PlaylistScope.INCOGNITO)
            val explicitP2 = prefs[Keys.profile2Enabled]
            val p2EnabledVal = explicitP2 ?: (!incPlsRaw.isNullOrBlank() && incPlsRaw != "[]")
            val p2NameVal = prefs[Keys.profile2Name]?.ifBlank { "Profile 2" } ?: "Profile 2"
            val p2AutoDelVal = prefs[Keys.profile2AutoDeleteDays] ?: 0
            val p2LastUsedVal = prefs[Keys.profile2LastUsedAt]?.toLongOrNull() ?: 0L

            val incFavsVal = prefs[Keys.incFavorites]?.let { decodeStringList(it).toSet() } ?: emptySet()
            val incHiddenVal = prefs[Keys.incHiddenIds]?.let { decodeStringList(it).toSet() } ?: emptySet()
            val incCountsVal = prefs[Keys.incWatchCounts]?.let { decodeWatchCounts(it) } ?: emptyMap()
            val incSyncVal = prefs[Keys.incChannelSyncOffsets]?.let { decodeSyncOffsets(it) } ?: emptyMap()
            val incPinVal = prefs[Keys.incPinHash]?.ifBlank { null }
            val incRecentVal = prefs[Keys.incRecent]?.let { decodeStringList(it) } ?: emptyList()

            StartupData(
                scanMode = scanModeVal,
                scanIntervalDays = scanIntervalVal,
                lastScanAt = lastScanVal,
                thumbnailSize = thumbVal,
                maxLatencyMs = maxLatVal,
                playerStep2Mode = step2Val,
                playerStep3Mode = step3Val,
                playerStep4Mode = step4Val,
                playerControlsTimeoutSeconds = timeoutVal,
                showHomeFavorites = prefs[Keys.showHomeFavorites] ?: true,
                showHomeFrequent = prefs[Keys.showHomeFrequent] ?: true,
                showHomeRecent = prefs[Keys.showHomeRecent] ?: true,
                showHomeCategories = prefs[Keys.showHomeCategories] ?: true,
                customBrandRowsEnabled = prefs[Keys.customBrandRowsEnabled] ?: true,
                disabledBrandGroups = disabledBrandsVal,
                disabledCategories = disabledCatsVal,
                sidebarPinned = pinnedVal,
                errorSkipSeconds = errSkipVal,
                showSkipNowButton = prefs[Keys.showSkipNowButton] ?: true,
                showStayHereButton = prefs[Keys.showStayHereButton] ?: true,
                playlists = stdPlaylistsVal,
                favoriteIds = stdFavsVal,
                favoriteSnapshots = favSnapStdDef.await(),
                recentIds = stdRecentVal,
                watchCounts = stdCountsVal,
                channelSyncOffsets = stdSyncVal,
                hiddenIds = stdHiddenVal,
                hiddenSnapshots = hidSnapStdDef.await(),
                selectedLanguages = langsVal,
                cachedStdChannels = cachedStdDef.await(),
                fileStdChannels = stdFileChs,
                profile2Enabled = p2EnabledVal,
                profile2Name = p2NameVal,
                profile2AutoDeleteDays = p2AutoDelVal,
                profile2LastUsedAt = p2LastUsedVal,
                incPlaylists = incPlaylistsVal,
                incFavoriteIds = incFavsVal,
                incFavoriteSnapshots = favSnapIncDef.await(),
                incHiddenIds = incHiddenVal,
                incHiddenSnapshots = hidSnapIncDef.await(),
                incWatchCounts = incCountsVal,
                incChannelSyncOffsets = incSyncVal,
                incPinHash = incPinVal,
                incRecentIds = incRecentVal,
                backupFolderId = prefs[Keys.backupFolderId]?.ifBlank { null },
                backupFolderPath = prefs[Keys.backupFolderPath]?.ifBlank { null },
                backupFolderLabel = prefs[Keys.backupFolderLabel]?.ifBlank { null },
                cachedIncChannels = cachedIncDef.await(),
                fileIncChannels = incFileChs
            )
        }
    }

    suspend fun saveFavoriteSnapshots(scope: PlaylistScope, snapshots: Map<String, IptvChannel>) {
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.filesDir, "iptv_${scope.name.lowercase()}_favorite_snapshots.json")
                file.writeText(encodeChannels(snapshots.values.toList(), includeStatus = true))
            }
        }
    }

    suspend fun loadFavoriteSnapshots(scope: PlaylistScope): Map<String, IptvChannel> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.filesDir, "iptv_${scope.name.lowercase()}_favorite_snapshots.json")
                val text = readFileSafely(file) ?: return@runCatching emptyMap()
                decodeChannels(text, scope).associateBy { it.id }
            }.getOrDefault(emptyMap())
        }

    suspend fun saveHiddenSnapshots(scope: PlaylistScope, snapshots: Map<String, IptvChannel>) {
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.filesDir, "iptv_${scope.name.lowercase()}_hidden_snapshots.json")
                file.writeText(encodeChannels(snapshots.values.toList(), includeStatus = true))
            }
        }
    }

    suspend fun loadHiddenSnapshots(scope: PlaylistScope): Map<String, IptvChannel> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.filesDir, "iptv_${scope.name.lowercase()}_hidden_snapshots.json")
                val text = readFileSafely(file) ?: return@runCatching emptyMap()
                decodeChannels(text, scope).associateBy { it.id }
            }.getOrDefault(emptyMap())
        }

    fun buildBackupJson(favorites: List<IptvChannel>, hidden: List<IptvChannel>): String {
        val obj = JSONObject()
        obj.put("app", "IPTV")
        obj.put("version", 1)
        obj.put("exportedAt", System.currentTimeMillis())
        obj.put("favorites", encodeChannelsJsonArray(favorites, includeStatus = true))
        obj.put("hidden", encodeChannelsJsonArray(hidden, includeStatus = true))
        return obj.toString(2)
    }

    fun buildFullBackupJson(
        playlists: List<IptvPlaylist>,
        channels: List<IptvChannel>,
        favoriteIds: Set<String>,
        favorites: List<IptvChannel>,
        hidden: List<IptvChannel>,
        recentIds: List<String>,
        watchCounts: Map<String, Int>,
        lastScanAt: Long,
        selectedLanguages: Set<String>,
        disabledCategories: Set<String>,
        disabledBrandGroups: Set<String>,
        sidebarPinned: List<String>,
        scanMode: String,
        scanIntervalDays: Int,
        thumbnailSize: String,
        maxLatencyMs: Int,
        playerStep2Mode: String,
        playerStep3Mode: String,
        playerStep4Mode: String,
        playerControlsTimeoutSeconds: Int,
        showHomeFavorites: Boolean,
        showHomeFrequent: Boolean,
        showHomeRecent: Boolean,
        showHomeCategories: Boolean,
        customBrandRowsEnabled: Boolean,
        errorSkipSeconds: Int,
        showSkipNowButton: Boolean,
        showStayHereButton: Boolean,
        profile2Enabled: Boolean,
        profile2Name: String,
        profile2AutoDeleteDays: Int,
        profile2LastUsedAt: Long,
        incPinHash: String?,
        incPlaylists: List<IptvPlaylist>,
        incChannels: List<IptvChannel>,
        incFavoriteIds: Set<String>,
        incFavorites: List<IptvChannel>,
        incHidden: List<IptvChannel>,
        incWatchCounts: Map<String, Int>,
        channelSyncOffsets: Map<String, Int> = emptyMap(),
        incChannelSyncOffsets: Map<String, Int> = emptyMap(),
        incRecentIds: List<String> = emptyList()
    ): String {
        val obj = JSONObject()
        obj.put("app", "IPTV")
        obj.put("version", 3)
        obj.put("exportedAt", System.currentTimeMillis())

        // Export complete scan list for main profile (all channels with status, latencyMs, statusReason, lastCheckedAt)
        val stdBackupChannels = if (channels.size <= 20000) {
            channels
        } else {
            val (tested, untested) = channels.partition { it.status != ChannelStatus.UNTESTED || favoriteIds.contains(it.id) }
            (tested + untested).take(20000)
        }

        obj.put("playlists", encodePlaylistsJsonArray(playlists))
        obj.put("channels", encodeChannelsJsonArray(stdBackupChannels, includeStatus = true))
        obj.put("favorites", encodeChannelsJsonArray(favorites, includeStatus = true))
        obj.put("hidden", encodeChannelsJsonArray(hidden, includeStatus = true))
        obj.put("recentIds", JSONArray(recentIds))
        obj.put("watchCounts", JSONObject().apply {
            watchCounts.forEach { (k, v) -> if (v > 0) put(k, v) }
        })
        obj.put("channelSyncOffsets", JSONObject().apply {
            channelSyncOffsets.forEach { (k, v) ->
                val clamped = v.coerceIn(-2000, 2000)
                if (clamped != 0) put(k, clamped)
            }
        })
        obj.put("lastScanAt", lastScanAt)

        val settingsObj = JSONObject().apply {
            put("selectedLanguages", JSONArray(selectedLanguages.toList()))
            put("disabledCategories", JSONArray(disabledCategories.toList()))
            put("disabledBrandGroups", JSONArray(disabledBrandGroups.toList()))
            put("sidebarPinned", JSONArray(sidebarPinned))
            put("scanMode", scanMode)
            put("scanIntervalDays", scanIntervalDays)
            put("thumbnailSize", thumbnailSize)
            put("maxLatencyMs", maxLatencyMs)
            put("playerStep2Mode", playerStep2Mode)
            put("playerStep3Mode", playerStep3Mode)
            put("playerStep4Mode", playerStep4Mode)
            put("playerControlsTimeoutSeconds", playerControlsTimeoutSeconds)
            put("showHomeFavorites", showHomeFavorites)
            put("showHomeFrequent", showHomeFrequent)
            put("showHomeRecent", showHomeRecent)
            put("showHomeCategories", showHomeCategories)
            put("customBrandRowsEnabled", customBrandRowsEnabled)
            put("errorSkipSeconds", errorSkipSeconds)
            put("showSkipNowButton", showSkipNowButton)
            put("showStayHereButton", showStayHereButton)
        }
        obj.put("settings", settingsObj)

        // Export complete separate profile scan list (all channels with status, latencyMs, statusReason, lastCheckedAt)
        val incBackupChannels = if (incChannels.size <= 10000) {
            incChannels
        } else {
            val (tested, untested) = incChannels.partition { it.status != ChannelStatus.UNTESTED || incFavoriteIds.contains(it.id) }
            (tested + untested).take(10000)
        }

        val p2Obj = JSONObject().apply {
            put("enabled", profile2Enabled)
            put("name", profile2Name)
            put("autoDeleteDays", profile2AutoDeleteDays)
            put("lastUsedAt", profile2LastUsedAt)
            if (!incPinHash.isNullOrBlank()) put("pinHash", incPinHash)
            put("playlists", encodePlaylistsJsonArray(incPlaylists))
            put("channels", encodeChannelsJsonArray(incBackupChannels, includeStatus = true))
            put("favorites", encodeChannelsJsonArray(incFavorites, includeStatus = true))
            put("hidden", encodeChannelsJsonArray(incHidden, includeStatus = true))
            if (incRecentIds.isNotEmpty()) put("recentIds", JSONArray(incRecentIds))
            put("watchCounts", JSONObject().apply {
                incWatchCounts.forEach { (k, v) -> if (v > 0) put(k, v) }
            })
            put("channelSyncOffsets", JSONObject().apply {
                incChannelSyncOffsets.forEach { (k, v) ->
                    val clamped = v.coerceIn(-2000, 2000)
                    if (clamped != 0) put(k, clamped)
                }
            })
        }
        obj.put("profile2", p2Obj)

        return obj.toString(2)
    }

    fun parseFullBackupJson(rawJson: String): FullBackupData? = runCatching {
        val obj = JSONObject(rawJson)
        val playlistsArr = obj.optJSONArray("playlists")
        val playlists = if (playlistsArr != null) decodePlaylistsJsonArray(playlistsArr, PlaylistScope.STANDARD) else emptyList()
        val channelsArr = obj.optJSONArray("channels")
        val channels = if (channelsArr != null) decodeChannelsJsonArray(channelsArr, PlaylistScope.STANDARD) else emptyList()
        val favs = decodeChannelsJsonArray(obj.optJSONArray("favorites") ?: JSONArray(), PlaylistScope.STANDARD)
        val hid = decodeChannelsJsonArray(obj.optJSONArray("hidden") ?: JSONArray(), PlaylistScope.STANDARD)

        val recentArr = obj.optJSONArray("recentIds")
        val recentList = if (recentArr != null) {
            ArrayList<String>(recentArr.length()).apply {
                for (i in 0 until recentArr.length()) {
                    val v = recentArr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        } else null

        val wcObj = obj.optJSONObject("watchCounts")
        val wcMap = if (wcObj != null) {
            HashMap<String, Int>().apply {
                val keys = wcObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = wcObj.optInt(k, 0)
                    if (v > 0) put(k, v)
                }
            }
        } else null

        val syncObj = obj.optJSONObject("channelSyncOffsets")
        val syncMap = if (syncObj != null) {
            HashMap<String, Int>().apply {
                val keys = syncObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = syncObj.optInt(k, 0).coerceIn(-2000, 2000)
                    if (v != 0) put(k, v)
                }
            }
        } else null

        val lastScan = if (obj.has("lastScanAt") && !obj.isNull("lastScanAt")) obj.optLong("lastScanAt", 0L) else null

        val sObj = obj.optJSONObject("settings")
        val parsedSettings = if (sObj != null) {
            fun strList(key: String): List<String>? {
                val arr = sObj.optJSONArray(key) ?: return null
                return ArrayList<String>(arr.length()).apply {
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i)
                        if (s.isNotBlank()) add(s)
                    }
                }
            }
            FullBackupSettings(
                selectedLanguages = strList("selectedLanguages")?.toSet(),
                disabledCategories = strList("disabledCategories")?.map { it.trim().lowercase() }?.toSet(),
                disabledBrandGroups = strList("disabledBrandGroups")?.map { it.trim().lowercase() }?.toSet(),
                sidebarPinned = strList("sidebarPinned")?.distinct(),
                scanMode = if (sObj.has("scanMode")) sObj.optString("scanMode").ifBlank { null } else null,
                scanIntervalDays = if (sObj.has("scanIntervalDays")) sObj.optInt("scanIntervalDays", 7) else null,
                thumbnailSize = if (sObj.has("thumbnailSize")) sObj.optString("thumbnailSize").ifBlank { null } else null,
                maxLatencyMs = if (sObj.has("maxLatencyMs")) sObj.optInt("maxLatencyMs", 0) else null,
                playerStep2Mode = if (sObj.has("playerStep2Mode")) sObj.optString("playerStep2Mode").ifBlank { null } else null,
                playerStep3Mode = if (sObj.has("playerStep3Mode")) sObj.optString("playerStep3Mode").ifBlank { null } else null,
                playerStep4Mode = if (sObj.has("playerStep4Mode")) sObj.optString("playerStep4Mode").ifBlank { null } else null,
                playerControlsTimeoutSeconds = if (sObj.has("playerControlsTimeoutSeconds")) sObj.optInt("playerControlsTimeoutSeconds", 10) else null,
                showHomeFavorites = if (sObj.has("showHomeFavorites")) sObj.optBoolean("showHomeFavorites", true) else null,
                showHomeFrequent = if (sObj.has("showHomeFrequent")) sObj.optBoolean("showHomeFrequent", true) else null,
                showHomeRecent = if (sObj.has("showHomeRecent")) sObj.optBoolean("showHomeRecent", true) else null,
                showHomeCategories = if (sObj.has("showHomeCategories")) sObj.optBoolean("showHomeCategories", true) else null,
                customBrandRowsEnabled = if (sObj.has("customBrandRowsEnabled")) sObj.optBoolean("customBrandRowsEnabled", true) else null,
                errorSkipSeconds = if (sObj.has("errorSkipSeconds")) sObj.optInt("errorSkipSeconds", 3) else null,
                showSkipNowButton = if (sObj.has("showSkipNowButton")) sObj.optBoolean("showSkipNowButton", true) else null,
                showStayHereButton = if (sObj.has("showStayHereButton")) sObj.optBoolean("showStayHereButton", true) else null
            )
        } else null

        val p2Obj = obj.optJSONObject("profile2")
        val parsedP2 = if (p2Obj != null) {
            val p2Pls = decodePlaylistsJsonArray(p2Obj.optJSONArray("playlists") ?: JSONArray(), PlaylistScope.INCOGNITO)
            val p2Chs = decodeChannelsJsonArray(p2Obj.optJSONArray("channels") ?: JSONArray(), PlaylistScope.INCOGNITO)
            val p2Favs = decodeChannelsJsonArray(p2Obj.optJSONArray("favorites") ?: JSONArray(), PlaylistScope.INCOGNITO)
            val p2Hid = decodeChannelsJsonArray(p2Obj.optJSONArray("hidden") ?: JSONArray(), PlaylistScope.INCOGNITO)
            val p2WcObj = p2Obj.optJSONObject("watchCounts")
            val p2Wc = HashMap<String, Int>().apply {
                if (p2WcObj != null) {
                    val keys = p2WcObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = p2WcObj.optInt(k, 0)
                        if (v > 0) put(k, v)
                    }
                }
            }
            val p2SyncObj = p2Obj.optJSONObject("channelSyncOffsets")
            val p2Sync = if (p2SyncObj != null) {
                HashMap<String, Int>().apply {
                    val keys = p2SyncObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = p2SyncObj.optInt(k, 0).coerceIn(-2000, 2000)
                        if (v != 0) put(k, v)
                    }
                }
            } else null
            val p2Recent = p2Obj.optJSONArray("recentIds")?.let { arr ->
                ArrayList<String>(arr.length()).apply {
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i)
                        if (v.isNotBlank()) add(v)
                    }
                }
            }
            FullBackupProfile2(
                enabled = p2Obj.optBoolean("enabled", p2Pls.isNotEmpty()) || p2Pls.isNotEmpty(),
                name = p2Obj.optString("name", "Profile 2").ifBlank { "Profile 2" },
                autoDeleteDays = p2Obj.optInt("autoDeleteDays", 0),
                lastUsedAt = p2Obj.optLong("lastUsedAt", System.currentTimeMillis()),
                pinHash = p2Obj.optString("pinHash").ifBlank { null },
                playlists = p2Pls,
                channels = p2Chs,
                favorites = p2Favs,
                hidden = p2Hid,
                watchCounts = p2Wc,
                channelSyncOffsets = p2Sync,
                recentIds = p2Recent
            )
        } else null

        val isFull = playlists.isNotEmpty() || channels.isNotEmpty() || parsedSettings != null || parsedP2 != null
        FullBackupData(
            isFullBackup = isFull,
            playlists = playlists,
            channels = channels,
            favorites = favs,
            hidden = hid,
            recentIds = recentList,
            watchCounts = wcMap,
            channelSyncOffsets = syncMap,
            lastScanAt = lastScan,
            settings = parsedSettings,
            profile2 = parsedP2
        )
    }.getOrNull()

    fun parseBackupJson(rawJson: String, targetScope: PlaylistScope): Pair<List<IptvChannel>, List<IptvChannel>>? =
        runCatching {
            val obj = JSONObject(rawJson)
            val favArr = obj.optJSONArray("favorites") ?: JSONArray()
            val hidArr = obj.optJSONArray("hidden") ?: JSONArray()
            val favs = decodeChannelsJsonArray(favArr, targetScope)
            val hid = decodeChannelsJsonArray(hidArr, targetScope)
            favs to hid
        }.getOrNull()

    suspend fun loadCachedChannels(scope: PlaylistScope): List<IptvChannel> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.filesDir, "iptv_${scope.name.lowercase()}_channels_cache.json")
                val text = readFileSafely(file) ?: return@runCatching emptyList()
                decodeChannels(text, scope)
            }.getOrDefault(emptyList())
        }

    suspend fun loadThumbnailSize(): String {
        val raw = safePrefsFlow().map { it[Keys.thumbnailSize] ?: "medium" }.first()
        return if (raw == "small" || raw == "large") raw else "medium"
    }

    suspend fun saveThumbnailSize(size: String) {
        val clean = if (size == "small" || size == "large") size else "medium"
        context.iptvDataStore.edit { it[Keys.thumbnailSize] = clean }
    }

    suspend fun loadMaxLatencyMs(): Int =
        safePrefsFlow().map { it[Keys.maxLatencyMs] ?: 0 }.first()

    suspend fun saveMaxLatencyMs(ms: Int) {
        context.iptvDataStore.edit { it[Keys.maxLatencyMs] = ms }
    }

    suspend fun loadPlayerStep2Mode(): String =
        safePrefsFlow().map { it[Keys.playerStep2Mode] }.first()
            ?.takeIf { it == "recent" || it == "frequent" || it == "favorite" }
            ?: "recent"

    suspend fun savePlayerStep2Mode(mode: String) {
        val clean = if (mode == "frequent" || mode == "favorite") mode else "recent"
        context.iptvDataStore.edit { it[Keys.playerStep2Mode] = clean }
    }

    suspend fun loadPlayerStep3Mode(): String =
        safePrefsFlow().map { it[Keys.playerStep3Mode] }.first()
            ?.takeIf { it in setOf("none", "recent", "frequent", "favorite", "category", "all") }
            ?: "category"

    suspend fun savePlayerStep3Mode(mode: String) {
        val clean = if (mode in setOf("none", "recent", "frequent", "favorite", "category", "all")) mode else "category"
        context.iptvDataStore.edit { it[Keys.playerStep3Mode] = clean }
    }

    suspend fun loadPlayerStep4Mode(): String =
        safePrefsFlow().map { it[Keys.playerStep4Mode] }.first()
            ?.takeIf { it in setOf("none", "recent", "frequent", "favorite", "category", "all") }
            ?: "all"

    suspend fun savePlayerStep4Mode(mode: String) {
        val clean = if (mode in setOf("none", "recent", "frequent", "favorite", "category", "all")) mode else "all"
        context.iptvDataStore.edit { it[Keys.playerStep4Mode] = clean }
    }

    suspend fun loadPlayerControlsTimeoutSeconds(): Int {
        val raw = safePrefsFlow().map { it[Keys.playerControlsTimeoutSeconds] ?: 10 }.first()
        return if (raw in setOf(5, 8, 10, 15, 20, 30, 45, 60)) raw else 10
    }

    suspend fun savePlayerControlsTimeoutSeconds(seconds: Int) {
        val clean = if (seconds in setOf(5, 8, 10, 15, 20, 30, 45, 60)) seconds else 10
        context.iptvDataStore.edit { it[Keys.playerControlsTimeoutSeconds] = clean }
    }

    suspend fun loadShowHomeFavorites(): Boolean =
        safePrefsFlow().map { it[Keys.showHomeFavorites] ?: true }.first()

    suspend fun saveShowHomeFavorites(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showHomeFavorites] = enabled }
    }

    suspend fun loadShowHomeFrequent(): Boolean =
        safePrefsFlow().map { it[Keys.showHomeFrequent] ?: true }.first()

    suspend fun saveShowHomeFrequent(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showHomeFrequent] = enabled }
    }

    suspend fun loadShowHomeRecent(): Boolean =
        safePrefsFlow().map { it[Keys.showHomeRecent] ?: true }.first()

    suspend fun saveShowHomeRecent(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showHomeRecent] = enabled }
    }

    suspend fun loadShowHomeCategories(): Boolean =
        safePrefsFlow().map { it[Keys.showHomeCategories] ?: true }.first()

    suspend fun saveShowHomeCategories(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showHomeCategories] = enabled }
    }

    suspend fun loadCustomBrandRowsEnabled(): Boolean =
        safePrefsFlow().map { it[Keys.customBrandRowsEnabled] ?: true }.first()

    suspend fun saveCustomBrandRowsEnabled(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.customBrandRowsEnabled] = enabled }
    }

    suspend fun loadDisabledBrandGroups(): Set<String> {
        val raw = safePrefsFlow().map { it[Keys.disabledBrandGroups] }.first() ?: return emptySet()
        return decodeStringList(raw).map { it.lowercase() }.toSet()
    }

    suspend fun saveDisabledBrandGroups(keys: Set<String>) {
        context.iptvDataStore.edit { it[Keys.disabledBrandGroups] = encodeStringList(keys.map { k -> k.lowercase() }) }
    }

    suspend fun loadDisabledCategories(): Set<String> {
        val raw = safePrefsFlow().map { it[Keys.disabledCategories] }.first() ?: return emptySet()
        return decodeStringList(raw).map { it.lowercase() }.toSet()
    }

    suspend fun saveDisabledCategories(keys: Set<String>) {
        context.iptvDataStore.edit { it[Keys.disabledCategories] = encodeStringList(keys.map { k -> k.lowercase() }) }
    }

    suspend fun loadSidebarPinned(): List<String> {
        val raw = safePrefsFlow().map { it[Keys.sidebarPinned] }.first() ?: return emptyList()
        return decodeStringList(raw).distinct()
    }

    suspend fun saveSidebarPinned(items: List<String>) {
        context.iptvDataStore.edit { it[Keys.sidebarPinned] = encodeStringList(items.distinct()) }
    }

    suspend fun loadErrorSkipSeconds(): Int {
        val raw = safePrefsFlow().map { it[Keys.errorSkipSeconds] ?: 3 }.first()
        return if (raw in setOf(0, 1, 2, 3, 5, 8, 10)) raw else 3
    }

    suspend fun saveErrorSkipSeconds(seconds: Int) {
        val clean = if (seconds in setOf(0, 1, 2, 3, 5, 8, 10)) seconds else 3
        context.iptvDataStore.edit { it[Keys.errorSkipSeconds] = clean }
    }

    suspend fun loadShowSkipNowButton(): Boolean =
        safePrefsFlow().map { it[Keys.showSkipNowButton] ?: true }.first()

    suspend fun saveShowSkipNowButton(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showSkipNowButton] = enabled }
    }

    suspend fun loadShowStayHereButton(): Boolean =
        safePrefsFlow().map { it[Keys.showStayHereButton] ?: true }.first()

    suspend fun saveShowStayHereButton(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showStayHereButton] = enabled }
    }

    suspend fun loadPlaylists(scope: PlaylistScope): List<IptvPlaylist> {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incPlaylists else Keys.playlists
        val raw = safePrefsFlow().map { it[key] }.first()
        if (raw.isNullOrBlank()) {
            return if (scope == PlaylistScope.STANDARD) CatalogData.defaultPlaylists else emptyList()
        }
        return decodePlaylists(raw, scope).ifEmpty {
            if (scope == PlaylistScope.STANDARD) CatalogData.defaultPlaylists else emptyList()
        }
    }

    suspend fun savePlaylists(scope: PlaylistScope, list: List<IptvPlaylist>) {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incPlaylists else Keys.playlists
        context.iptvDataStore.edit { it[key] = encodePlaylists(list) }
    }

    suspend fun loadFavorites(scope: PlaylistScope): Set<String> {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incFavorites else Keys.favorites
        val raw = safePrefsFlow().map { it[key] }.first() ?: return emptySet()
        return decodeStringList(raw).toSet()
    }

    suspend fun saveFavorites(scope: PlaylistScope, favs: Set<String>) {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incFavorites else Keys.favorites
        context.iptvDataStore.edit { it[key] = encodeStringList(favs.toList()) }
    }

    suspend fun loadRecent(scope: PlaylistScope): List<String> {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incRecent else Keys.recent
        val raw = safePrefsFlow().map { it[key] }.first() ?: return emptyList()
        return decodeStringList(raw)
    }

    suspend fun saveRecent(scope: PlaylistScope, recent: List<String>) {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incRecent else Keys.recent
        context.iptvDataStore.edit { it[key] = encodeStringList(recent.take(40)) }
    }

    suspend fun saveBackupFolder(id: String, path: String, label: String) {
        context.iptvDataStore.edit {
            it[Keys.backupFolderId] = id
            it[Keys.backupFolderPath] = path
            it[Keys.backupFolderLabel] = label
        }
    }

    suspend fun loadWatchCounts(scope: PlaylistScope): Map<String, Int> {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incWatchCounts else Keys.watchCounts
        val raw = safePrefsFlow().map { it[key] }.first() ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val out = HashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optInt(k, 0)
                if (v > 0) out[k] = v
            }
            out
        }.getOrDefault(emptyMap())
    }

    suspend fun saveWatchCounts(scope: PlaylistScope, counts: Map<String, Int>) {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incWatchCounts else Keys.watchCounts
        val obj = JSONObject()
        counts.entries.sortedByDescending { it.value }.take(200).forEach { (k, v) ->
            if (v > 0) obj.put(k, v)
        }
        context.iptvDataStore.edit { it[key] = obj.toString() }
    }

    suspend fun saveChannelSyncOffsets(scope: PlaylistScope, offsets: Map<String, Int>) {
        runCatching {
            val key = if (scope == PlaylistScope.INCOGNITO) Keys.incChannelSyncOffsets else Keys.channelSyncOffsets
            val obj = JSONObject()
            offsets.forEach { (k, v) ->
                val clamped = v.coerceIn(-2000, 2000)
                if (k.isNotBlank() && clamped != 0) obj.put(k, clamped)
            }
            context.iptvDataStore.edit { it[key] = obj.toString() }
        }
    }

    suspend fun loadHiddenIds(scope: PlaylistScope): Set<String> {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incHiddenIds else Keys.hiddenIds
        val raw = safePrefsFlow().map { it[key] }.first() ?: return emptySet()
        return decodeStringList(raw).toSet()
    }

    suspend fun saveHiddenIds(scope: PlaylistScope, ids: Set<String>) {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incHiddenIds else Keys.hiddenIds
        context.iptvDataStore.edit { it[key] = encodeStringList(ids.toList()) }
    }

    suspend fun loadSelectedLanguages(): Set<String> {
        val prefs = safePrefsFlow().first()
        val configured = prefs[Keys.languagesConfigured] ?: false
        val v2 = prefs[Keys.languagesSentinelV2] ?: false
        val raw = prefs[Keys.selectedLanguages]
        if (!configured || raw == null) return CatalogData.DEFAULT_SELECTED_LANGUAGES
        val decoded = decodeStringList(raw).toSet()
        if (!v2 && decoded.isEmpty()) return setOf(CatalogData.ALL_LANGUAGES_SENTINEL)
        return decoded
    }

    suspend fun saveSelectedLanguages(langs: Set<String>) {
        context.iptvDataStore.edit {
            it[Keys.selectedLanguages] = encodeStringList(langs.toList())
            it[Keys.languagesConfigured] = true
            it[Keys.languagesSentinelV2] = true
        }
    }

    suspend fun loadFileChannels(scope: PlaylistScope): List<IptvChannel> {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incFileChannels else Keys.stdFileChannels
        val raw = safePrefsFlow().map { it[key] }.first() ?: return emptyList()
        return decodeChannels(raw, scope)
    }

    suspend fun saveFileChannels(scope: PlaylistScope, channels: List<IptvChannel>) {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incFileChannels else Keys.stdFileChannels
        // Only persist file-imported channels so DataStore remains tiny and fast
        context.iptvDataStore.edit { it[key] = encodeChannels(channels.take(1200)) }
    }

    suspend fun loadIncognitoPinHash(): String? =
        safePrefsFlow().map { it[Keys.incPinHash] }.first()?.ifBlank { null }

    suspend fun saveIncognitoPinHash(hash: String?) {
        context.iptvDataStore.edit {
            if (hash.isNullOrBlank()) it.remove(Keys.incPinHash)
            else it[Keys.incPinHash] = hash
        }
    }

    suspend fun loadProfile2Enabled(): Boolean {
        val explicit = safePrefsFlow().map { it[Keys.profile2Enabled] }.first()
        if (explicit != null) return explicit
        val raw = safePrefsFlow().map { it[Keys.incPlaylists] }.first()
        return !raw.isNullOrBlank() && raw != "[]"
    }

    suspend fun saveProfile2Enabled(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.profile2Enabled] = enabled }
    }

    suspend fun loadProfile2Name(): String =
        safePrefsFlow().map { it[Keys.profile2Name] }.first()?.ifBlank { "Profile 2" } ?: "Profile 2"

    suspend fun saveProfile2Name(name: String) {
        context.iptvDataStore.edit { it[Keys.profile2Name] = name.trim().ifBlank { "Profile 2" } }
    }

    suspend fun loadProfile2AutoDeleteDays(): Int =
        safePrefsFlow().map { it[Keys.profile2AutoDeleteDays] ?: 0 }.first()

    suspend fun saveProfile2AutoDeleteDays(days: Int) {
        context.iptvDataStore.edit { it[Keys.profile2AutoDeleteDays] = days }
    }

    suspend fun loadProfile2LastUsedAt(): Long =
        safePrefsFlow().map { it[Keys.profile2LastUsedAt] }.first()?.toLongOrNull() ?: 0L

    suspend fun saveProfile2LastUsedAt(ms: Long) {
        context.iptvDataStore.edit { it[Keys.profile2LastUsedAt] = ms.toString() }
    }

    suspend fun clearIncognitoAll() {
        context.iptvDataStore.edit {
            it.remove(Keys.incPlaylists)
            it.remove(Keys.incFavorites)
            it.remove(Keys.incRecent)
            it.remove(Keys.incWatchCounts)
            it.remove(Keys.incChannelSyncOffsets)
            it.remove(Keys.incHiddenIds)
            it.remove(Keys.incPinHash)
            it.remove(Keys.incFileChannels)
        }
        runCatching {
            File(context.filesDir, "iptv_incognito_favorite_snapshots.json").delete()
            File(context.filesDir, "iptv_incognito_hidden_snapshots.json").delete()
        }
    }

    suspend fun deleteProfile2All() {
        context.iptvDataStore.edit {
            it.remove(Keys.incPlaylists)
            it.remove(Keys.incFavorites)
            it.remove(Keys.incRecent)
            it.remove(Keys.incWatchCounts)
            it.remove(Keys.incChannelSyncOffsets)
            it.remove(Keys.incHiddenIds)
            it.remove(Keys.incPinHash)
            it.remove(Keys.incFileChannels)
            it[Keys.profile2Enabled] = false
            it.remove(Keys.profile2Name)
            it[Keys.profile2AutoDeleteDays] = 0
            it.remove(Keys.profile2LastUsedAt)
        }
        runCatching {
            File(context.filesDir, "iptv_incognito_channels_cache.json").delete()
            File(context.filesDir, "iptv_incognito_favorite_snapshots.json").delete()
            File(context.filesDir, "iptv_incognito_hidden_snapshots.json").delete()
        }
    }

    private fun encodeStringList(list: List<String>): String {
        val arr = JSONArray()
        for (item in list) arr.put(item)
        return arr.toString()
    }

    private fun decodeStringList(raw: String): List<String> = runCatching {
        val arr = JSONArray(raw)
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val v = arr.optString(i)
            if (v.isNotBlank()) out.add(v)
        }
        out
    }.getOrDefault(emptyList())

    private fun encodePlaylistsJsonArray(list: List<IptvPlaylist>): JSONArray {
        val arr = JSONArray()
        for (p in list) {
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("url", p.url)
            obj.put("sourceType", p.sourceType)
            if (p.fileName != null) obj.put("fileName", p.fileName)
            obj.put("enabled", p.enabled)
            if (p.epgUrl != null) obj.put("epgUrl", p.epgUrl)
            val epgArr = JSONArray()
            for (u in p.detectedEpgUrls) epgArr.put(u)
            obj.put("detectedEpgUrls", epgArr)
            obj.put("isDefault", p.isDefault)
            arr.put(obj)
        }
        return arr
    }

    private fun encodePlaylists(list: List<IptvPlaylist>): String =
        encodePlaylistsJsonArray(list).toString()

    private fun decodePlaylists(raw: String, scope: PlaylistScope): List<IptvPlaylist> = runCatching {
        decodePlaylistsJsonArray(JSONArray(raw), scope)
    }.getOrDefault(emptyList())

    private fun decodePlaylistsJsonArray(arr: JSONArray, scope: PlaylistScope): List<IptvPlaylist> {
        val out = ArrayList<IptvPlaylist>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            val name = obj.optString("name")
            if (id.isBlank() || name.isBlank()) continue
            val sourceType = if (obj.optString("sourceType") == "file") "file" else "url"
            val url = obj.optString("url")
            if (sourceType == "url" && !isSafeHttpUrl(url)) continue
            val epgArr = obj.optJSONArray("detectedEpgUrls")
            val detected = ArrayList<String>()
            if (epgArr != null) {
                for (j in 0 until epgArr.length()) {
                    val u = epgArr.optString(j)
                    if (u.isNotBlank() && isSafeHttpUrl(u)) detected.add(u)
                }
            }
            val cleanEpg = obj.optString("epgUrl").ifBlank { null }?.takeIf { isSafeHttpUrl(it) }
            out.add(
                IptvPlaylist(
                    id = id,
                    name = name,
                    url = if (sourceType == "file") "" else url,
                    sourceType = sourceType,
                    fileName = obj.optString("fileName").ifBlank { null },
                    scope = scope,
                    enabled = obj.optBoolean("enabled", true),
                    epgUrl = cleanEpg,
                    detectedEpgUrls = detected,
                    isDefault = obj.optBoolean("isDefault", false)
                )
            )
        }
        return out
    }

    private fun decodeWatchCounts(raw: String): Map<String, Int> = runCatching {
        val obj = JSONObject(raw)
        val out = HashMap<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optInt(k, 0)
            if (v > 0) out[k] = v
        }
        out
    }.getOrDefault(emptyMap())

    private fun decodeSyncOffsets(raw: String): Map<String, Int> = runCatching {
        val obj = JSONObject(raw)
        val out = HashMap<String, Int>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optInt(k, 0).coerceIn(-2000, 2000)
            if (k.isNotBlank() && v != 0) out[k] = v
        }
        out
    }.getOrDefault(emptyMap())

    private fun encodeChannelsJsonArray(list: List<IptvChannel>, includeStatus: Boolean = false): JSONArray {
        val arr = JSONArray()
        for (c in list) {
            val obj = JSONObject()
            obj.put("id", c.id)
            obj.put("playlistId", c.playlistId)
            obj.put("playlistName", c.playlistName)
            obj.put("name", c.name)
            obj.put("category", c.category)
            if (c.logoUrl != null) obj.put("logoUrl", c.logoUrl)
            if (c.tvgId != null) obj.put("tvgId", c.tvgId)
            if (c.tvgName != null) obj.put("tvgName", c.tvgName)
            if (c.language != null) obj.put("language", c.language)
            if (c.country != null) obj.put("country", c.country)
            obj.put("streamUrl", c.streamUrl)
            if (c.httpReferrer != null) obj.put("httpReferrer", c.httpReferrer)
            if (c.userAgent != null) obj.put("userAgent", c.userAgent)
            if (includeStatus) {
                obj.put("status", c.status.name)
                if (c.latencyMs != null) obj.put("latencyMs", c.latencyMs)
                if (c.statusReason != null) obj.put("statusReason", c.statusReason)
                if (c.lastCheckedAt > 0L) obj.put("lastCheckedAt", c.lastCheckedAt)
            }
            arr.put(obj)
        }
        return arr
    }

    private fun encodeChannels(list: List<IptvChannel>, includeStatus: Boolean = false): String =
        encodeChannelsJsonArray(list, includeStatus).toString()

    private fun decodeChannels(raw: String, scope: PlaylistScope): List<IptvChannel> = runCatching {
        decodeChannelsJsonArray(JSONArray(raw), scope)
    }.getOrDefault(emptyList())

    private fun decodeChannelsJsonArray(arr: JSONArray, scope: PlaylistScope): List<IptvChannel> {
        val out = ArrayList<IptvChannel>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val streamUrl = obj.optString("streamUrl")
            if (!isSafeHttpUrl(streamUrl)) continue
            val statusStr = obj.optString("status")
            val status = ChannelStatus.entries.firstOrNull { it.name == statusStr } ?: ChannelStatus.UNTESTED
            val latency = if (obj.has("latencyMs") && !obj.isNull("latencyMs")) obj.optLong("latencyMs") else null
            val lastChecked = if (obj.has("lastCheckedAt") && !obj.isNull("lastCheckedAt")) obj.optLong("lastCheckedAt", 0L) else 0L
            out.add(
                IptvChannel(
                    id = obj.optString("id"),
                    playlistId = obj.optString("playlistId"),
                    playlistName = obj.optString("playlistName"),
                    scope = scope,
                    name = obj.optString("name"),
                    category = obj.optString("category", "General"),
                    logoUrl = obj.optString("logoUrl").ifBlank { null },
                    tvgId = obj.optString("tvgId").ifBlank { null },
                    tvgName = obj.optString("tvgName").ifBlank { null },
                    language = obj.optString("language").ifBlank { null },
                    country = obj.optString("country").ifBlank { null },
                    streamUrl = streamUrl,
                    httpReferrer = obj.optString("httpReferrer").ifBlank { null },
                    userAgent = obj.optString("userAgent").ifBlank { null },
                    status = status,
                    latencyMs = latency,
                    statusReason = obj.optString("statusReason").ifBlank { null },
                    lastCheckedAt = lastChecked
                )
            )
        }
        return out
    }
}
