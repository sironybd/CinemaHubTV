package com.cinemahub.tv.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private val Context.iptvDataStore by preferencesDataStore(name = "cinemahub_iptv_prefs")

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
    }

    suspend fun loadAutoScan(): Boolean =
        context.iptvDataStore.data.map { it[Keys.autoScan] ?: true }.first()

    suspend fun saveAutoScan(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.autoScan] = enabled }
    }

    suspend fun loadScanMode(): String =
        context.iptvDataStore.data.map { it[Keys.scanMode] }.first()
            ?.takeIf { it == "first_time" || it == "on_launch" || it == "every_n_days" }
            ?: "first_time"

    suspend fun saveScanMode(mode: String) {
        val clean = if (mode == "on_launch" || mode == "every_n_days") mode else "first_time"
        context.iptvDataStore.edit { it[Keys.scanMode] = clean }
    }

    suspend fun loadScanIntervalDays(): Int =
        context.iptvDataStore.data.map { it[Keys.scanIntervalDays] ?: 7 }.first().coerceIn(1, 365)

    suspend fun saveScanIntervalDays(days: Int) {
        context.iptvDataStore.edit { it[Keys.scanIntervalDays] = days.coerceIn(1, 365) }
    }

    suspend fun loadLastScanAt(): Long =
        context.iptvDataStore.data.map { it[Keys.lastScanAt] }.first()?.toLongOrNull() ?: 0L

    suspend fun saveLastScanAt(ms: Long) {
        context.iptvDataStore.edit { it[Keys.lastScanAt] = ms.toString() }
    }

    suspend fun saveCachedChannels(
        scope: PlaylistScope,
        channels: List<IptvChannel>,
        favoriteIds: Set<String> = emptySet()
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
            }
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
                if (!file.exists()) return@runCatching emptyMap()
                decodeChannels(file.readText(), scope).associateBy { it.id }
            }.getOrDefault(emptyMap())
        }

    suspend fun loadCachedChannels(scope: PlaylistScope): List<IptvChannel> =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(context.filesDir, "iptv_${scope.name.lowercase()}_channels_cache.json")
                if (!file.exists()) return@runCatching emptyList()
                decodeChannels(file.readText(), scope)
            }.getOrDefault(emptyList())
        }

    suspend fun loadThumbnailSize(): String {
        val raw = context.iptvDataStore.data.map { it[Keys.thumbnailSize] ?: "medium" }.first()
        return if (raw == "small" || raw == "large") raw else "medium"
    }

    suspend fun saveThumbnailSize(size: String) {
        val clean = if (size == "small" || size == "large") size else "medium"
        context.iptvDataStore.edit { it[Keys.thumbnailSize] = clean }
    }

    suspend fun loadMaxLatencyMs(): Int =
        context.iptvDataStore.data.map { it[Keys.maxLatencyMs] ?: 0 }.first()

    suspend fun saveMaxLatencyMs(ms: Int) {
        context.iptvDataStore.edit { it[Keys.maxLatencyMs] = ms }
    }

    suspend fun loadPlayerStep2Mode(): String =
        context.iptvDataStore.data.map { it[Keys.playerStep2Mode] }.first()
            ?.takeIf { it == "recent" || it == "frequent" || it == "favorite" }
            ?: "recent"

    suspend fun savePlayerStep2Mode(mode: String) {
        val clean = if (mode == "frequent" || mode == "favorite") mode else "recent"
        context.iptvDataStore.edit { it[Keys.playerStep2Mode] = clean }
    }

    suspend fun loadPlayerStep3Mode(): String =
        context.iptvDataStore.data.map { it[Keys.playerStep3Mode] }.first()
            ?.takeIf { it in setOf("none", "recent", "frequent", "favorite", "category", "all") }
            ?: "category"

    suspend fun savePlayerStep3Mode(mode: String) {
        val clean = if (mode in setOf("none", "recent", "frequent", "favorite", "category", "all")) mode else "category"
        context.iptvDataStore.edit { it[Keys.playerStep3Mode] = clean }
    }

    suspend fun loadPlayerStep4Mode(): String =
        context.iptvDataStore.data.map { it[Keys.playerStep4Mode] }.first()
            ?.takeIf { it in setOf("none", "recent", "frequent", "favorite", "category", "all") }
            ?: "all"

    suspend fun savePlayerStep4Mode(mode: String) {
        val clean = if (mode in setOf("none", "recent", "frequent", "favorite", "category", "all")) mode else "all"
        context.iptvDataStore.edit { it[Keys.playerStep4Mode] = clean }
    }

    suspend fun loadPlayerControlsTimeoutSeconds(): Int {
        val raw = context.iptvDataStore.data.map { it[Keys.playerControlsTimeoutSeconds] ?: 10 }.first()
        return if (raw in setOf(5, 8, 10, 15, 20, 30, 45, 60)) raw else 10
    }

    suspend fun savePlayerControlsTimeoutSeconds(seconds: Int) {
        val clean = if (seconds in setOf(5, 8, 10, 15, 20, 30, 45, 60)) seconds else 10
        context.iptvDataStore.edit { it[Keys.playerControlsTimeoutSeconds] = clean }
    }

    suspend fun loadShowHomeFavorites(): Boolean =
        context.iptvDataStore.data.map { it[Keys.showHomeFavorites] ?: true }.first()

    suspend fun saveShowHomeFavorites(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showHomeFavorites] = enabled }
    }

    suspend fun loadShowHomeFrequent(): Boolean =
        context.iptvDataStore.data.map { it[Keys.showHomeFrequent] ?: true }.first()

    suspend fun saveShowHomeFrequent(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showHomeFrequent] = enabled }
    }

    suspend fun loadShowHomeRecent(): Boolean =
        context.iptvDataStore.data.map { it[Keys.showHomeRecent] ?: true }.first()

    suspend fun saveShowHomeRecent(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showHomeRecent] = enabled }
    }

    suspend fun loadShowHomeCategories(): Boolean =
        context.iptvDataStore.data.map { it[Keys.showHomeCategories] ?: true }.first()

    suspend fun saveShowHomeCategories(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showHomeCategories] = enabled }
    }

    suspend fun loadCustomBrandRowsEnabled(): Boolean =
        context.iptvDataStore.data.map { it[Keys.customBrandRowsEnabled] ?: true }.first()

    suspend fun saveCustomBrandRowsEnabled(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.customBrandRowsEnabled] = enabled }
    }

    suspend fun loadDisabledBrandGroups(): Set<String> {
        val raw = context.iptvDataStore.data.map { it[Keys.disabledBrandGroups] }.first() ?: return emptySet()
        return decodeStringList(raw).map { it.lowercase() }.toSet()
    }

    suspend fun saveDisabledBrandGroups(keys: Set<String>) {
        context.iptvDataStore.edit { it[Keys.disabledBrandGroups] = encodeStringList(keys.map { k -> k.lowercase() }) }
    }

    suspend fun loadDisabledCategories(): Set<String> {
        val raw = context.iptvDataStore.data.map { it[Keys.disabledCategories] }.first() ?: return emptySet()
        return decodeStringList(raw).map { it.lowercase() }.toSet()
    }

    suspend fun saveDisabledCategories(keys: Set<String>) {
        context.iptvDataStore.edit { it[Keys.disabledCategories] = encodeStringList(keys.map { k -> k.lowercase() }) }
    }

    suspend fun loadSidebarPinned(): List<String> {
        val raw = context.iptvDataStore.data.map { it[Keys.sidebarPinned] }.first() ?: return emptyList()
        return decodeStringList(raw).distinct()
    }

    suspend fun saveSidebarPinned(items: List<String>) {
        context.iptvDataStore.edit { it[Keys.sidebarPinned] = encodeStringList(items.distinct()) }
    }

    suspend fun loadErrorSkipSeconds(): Int {
        val raw = context.iptvDataStore.data.map { it[Keys.errorSkipSeconds] ?: 3 }.first()
        return if (raw in setOf(0, 1, 2, 3, 5, 8, 10)) raw else 3
    }

    suspend fun saveErrorSkipSeconds(seconds: Int) {
        val clean = if (seconds in setOf(0, 1, 2, 3, 5, 8, 10)) seconds else 3
        context.iptvDataStore.edit { it[Keys.errorSkipSeconds] = clean }
    }

    suspend fun loadShowSkipNowButton(): Boolean =
        context.iptvDataStore.data.map { it[Keys.showSkipNowButton] ?: true }.first()

    suspend fun saveShowSkipNowButton(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showSkipNowButton] = enabled }
    }

    suspend fun loadShowStayHereButton(): Boolean =
        context.iptvDataStore.data.map { it[Keys.showStayHereButton] ?: true }.first()

    suspend fun saveShowStayHereButton(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.showStayHereButton] = enabled }
    }

    suspend fun loadPlaylists(scope: PlaylistScope): List<IptvPlaylist> {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incPlaylists else Keys.playlists
        val raw = context.iptvDataStore.data.map { it[key] }.first()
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
        val raw = context.iptvDataStore.data.map { it[key] }.first() ?: return emptySet()
        return decodeStringList(raw).toSet()
    }

    suspend fun saveFavorites(scope: PlaylistScope, favs: Set<String>) {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incFavorites else Keys.favorites
        context.iptvDataStore.edit { it[key] = encodeStringList(favs.toList()) }
    }

    suspend fun loadRecent(scope: PlaylistScope): List<String> {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incRecent else Keys.recent
        val raw = context.iptvDataStore.data.map { it[key] }.first() ?: return emptyList()
        return decodeStringList(raw)
    }

    suspend fun saveRecent(scope: PlaylistScope, recent: List<String>) {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incRecent else Keys.recent
        context.iptvDataStore.edit { it[key] = encodeStringList(recent.take(40)) }
    }

    suspend fun loadWatchCounts(scope: PlaylistScope): Map<String, Int> {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incWatchCounts else Keys.watchCounts
        val raw = context.iptvDataStore.data.map { it[key] }.first() ?: return emptyMap()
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

    suspend fun loadHiddenIds(scope: PlaylistScope): Set<String> {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incHiddenIds else Keys.hiddenIds
        val raw = context.iptvDataStore.data.map { it[key] }.first() ?: return emptySet()
        return decodeStringList(raw).toSet()
    }

    suspend fun saveHiddenIds(scope: PlaylistScope, ids: Set<String>) {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incHiddenIds else Keys.hiddenIds
        context.iptvDataStore.edit { it[key] = encodeStringList(ids.toList()) }
    }

    suspend fun loadSelectedLanguages(): Set<String> {
        val prefs = context.iptvDataStore.data.first()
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
        val raw = context.iptvDataStore.data.map { it[key] }.first() ?: return emptyList()
        return decodeChannels(raw, scope)
    }

    suspend fun saveFileChannels(scope: PlaylistScope, channels: List<IptvChannel>) {
        val key = if (scope == PlaylistScope.INCOGNITO) Keys.incFileChannels else Keys.stdFileChannels
        // Only persist file-imported channels so DataStore remains tiny and fast
        context.iptvDataStore.edit { it[key] = encodeChannels(channels.take(1200)) }
    }

    suspend fun loadIncognitoPinHash(): String? =
        context.iptvDataStore.data.map { it[Keys.incPinHash] }.first()?.ifBlank { null }

    suspend fun saveIncognitoPinHash(hash: String?) {
        context.iptvDataStore.edit {
            if (hash.isNullOrBlank()) it.remove(Keys.incPinHash)
            else it[Keys.incPinHash] = hash
        }
    }

    suspend fun loadProfile2Enabled(): Boolean {
        val explicit = context.iptvDataStore.data.map { it[Keys.profile2Enabled] }.first()
        if (explicit != null) return explicit
        val raw = context.iptvDataStore.data.map { it[Keys.incPlaylists] }.first()
        return !raw.isNullOrBlank() && raw != "[]"
    }

    suspend fun saveProfile2Enabled(enabled: Boolean) {
        context.iptvDataStore.edit { it[Keys.profile2Enabled] = enabled }
    }

    suspend fun loadProfile2Name(): String =
        context.iptvDataStore.data.map { it[Keys.profile2Name] }.first()?.ifBlank { "Profile 2" } ?: "Profile 2"

    suspend fun saveProfile2Name(name: String) {
        context.iptvDataStore.edit { it[Keys.profile2Name] = name.trim().ifBlank { "Profile 2" } }
    }

    suspend fun loadProfile2AutoDeleteDays(): Int =
        context.iptvDataStore.data.map { it[Keys.profile2AutoDeleteDays] ?: 0 }.first()

    suspend fun saveProfile2AutoDeleteDays(days: Int) {
        context.iptvDataStore.edit { it[Keys.profile2AutoDeleteDays] = days }
    }

    suspend fun loadProfile2LastUsedAt(): Long =
        context.iptvDataStore.data.map { it[Keys.profile2LastUsedAt] }.first()?.toLongOrNull() ?: 0L

    suspend fun saveProfile2LastUsedAt(ms: Long) {
        context.iptvDataStore.edit { it[Keys.profile2LastUsedAt] = ms.toString() }
    }

    suspend fun clearIncognitoAll() {
        context.iptvDataStore.edit {
            it.remove(Keys.incPlaylists)
            it.remove(Keys.incFavorites)
            it.remove(Keys.incRecent)
            it.remove(Keys.incWatchCounts)
            it.remove(Keys.incHiddenIds)
            it.remove(Keys.incPinHash)
            it.remove(Keys.incFileChannels)
        }
        runCatching {
            File(context.filesDir, "iptv_incognito_favorite_snapshots.json").delete()
        }
    }

    suspend fun deleteProfile2All() {
        context.iptvDataStore.edit {
            it.remove(Keys.incPlaylists)
            it.remove(Keys.incFavorites)
            it.remove(Keys.incRecent)
            it.remove(Keys.incWatchCounts)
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

    private fun encodePlaylists(list: List<IptvPlaylist>): String {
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
        return arr.toString()
    }

    private fun decodePlaylists(raw: String, scope: PlaylistScope): List<IptvPlaylist> = runCatching {
        val arr = JSONArray(raw)
        val out = ArrayList<IptvPlaylist>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            val name = obj.optString("name")
            if (id.isBlank() || name.isBlank()) continue
            val epgArr = obj.optJSONArray("detectedEpgUrls")
            val detected = ArrayList<String>()
            if (epgArr != null) {
                for (j in 0 until epgArr.length()) {
                    val u = epgArr.optString(j)
                    if (u.isNotBlank()) detected.add(u)
                }
            }
            out.add(
                IptvPlaylist(
                    id = id,
                    name = name,
                    url = obj.optString("url"),
                    sourceType = obj.optString("sourceType", "url"),
                    fileName = obj.optString("fileName").ifBlank { null },
                    scope = scope,
                    enabled = obj.optBoolean("enabled", true),
                    epgUrl = obj.optString("epgUrl").ifBlank { null },
                    detectedEpgUrls = detected,
                    isDefault = obj.optBoolean("isDefault", false)
                )
            )
        }
        out
    }.getOrDefault(emptyList())

    private fun encodeChannels(list: List<IptvChannel>, includeStatus: Boolean = false): String {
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
        return arr.toString()
    }

    private fun decodeChannels(raw: String, scope: PlaylistScope): List<IptvChannel> = runCatching {
        val arr = JSONArray(raw)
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
        out
    }.getOrDefault(emptyList())
}
