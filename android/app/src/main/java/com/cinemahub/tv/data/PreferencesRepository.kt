package com.cinemahub.tv.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.cinemaStore by preferencesDataStore(name = "cinemahub_prefs_v2")

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val LANG_ORDER = stringPreferencesKey("language_order")
        val SUBTITLE_LANG = stringPreferencesKey("subtitle_lang")
        val AUTO_NEXT = booleanPreferencesKey("auto_next_episode")
        val MY_LIST = stringSetPreferencesKey("my_list_ids")
        val FAVORITE_CHANNELS = stringSetPreferencesKey("fav_channel_ids")
        val CUSTOM_SERVERS = stringPreferencesKey("custom_servers_json")
        val IMPORTED_CHANNELS = stringPreferencesKey("imported_channels_json")
    }

    val preferences: Flow<UserPreferences> = context.cinemaStore.data.map { prefs ->
        val orderRaw = prefs[Keys.LANG_ORDER] ?: "hi,bn,en,zh"
        val order = orderRaw.split(",")
            .mapNotNull { code -> ContentLanguage.entries.find { it.code == code } }
            .ifEmpty { ContentLanguage.defaultPriority }
        UserPreferences(
            languageOrder = order,
            defaultSubtitleLang = prefs[Keys.SUBTITLE_LANG] ?: "en",
            autoNextEpisode = prefs[Keys.AUTO_NEXT] ?: true
        )
    }

    val myList: Flow<Set<String>> = context.cinemaStore.data.map { prefs ->
        prefs[Keys.MY_LIST] ?: setOf("midnight-monsoon", "orbital-horizon", "blade-of-mist")
    }

    val favoriteChannels: Flow<Set<String>> = context.cinemaStore.data.map { prefs ->
        prefs[Keys.FAVORITE_CHANNELS] ?: setOf("bd_1", "bd_2", "bd_23")
    }

    val watchProgressMap: Flow<Map<String, WatchProgress>> = context.cinemaStore.data.map { prefs ->
        val result = mutableMapOf<String, WatchProgress>()
        prefs.asMap().forEach { (key, value) ->
            if (key.name.startsWith("pos_") && value is String) {
                val mediaId = key.name.removePrefix("pos_")
                val parts = value.split(":")
                if (parts.size >= 3) {
                    val pos = parts[0].toLongOrNull() ?: 0L
                    val dur = parts[1].toLongOrNull() ?: 0L
                    val updated = parts[2].toLongOrNull() ?: 0L
                    val epId = parts.getOrNull(3)?.takeIf { it.isNotBlank() }
                    result[mediaId] = WatchProgress(mediaId, epId, pos, dur, updated)
                }
            }
        }
        result.ifEmpty { CatalogData.initialWatchProgress }
    }

    val customServers: Flow<List<ServerConfig>> = context.cinemaStore.data.map { prefs ->
        val raw = prefs[Keys.CUSTOM_SERVERS] ?: return@map emptyList()
        runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val proto = ServerProtocol.entries.find { it.name == o.optString("protocol") }
                        ?: ServerProtocol.HTTP_DIR
                    add(
                        ServerConfig(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            protocol = proto,
                            baseUrl = o.getString("baseUrl"),
                            apiKey = o.optString("apiKey", ""),
                            enabled = o.optBoolean("enabled", true),
                            status = ServerStatus.UNTESTED,
                            isCustom = true
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    val importedChannels: Flow<List<LiveChannel>> = context.cinemaStore.data.map { prefs ->
        val raw = prefs[Keys.IMPORTED_CHANNELS] ?: return@map emptyList()
        runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val lang = ContentLanguage.entries.find { it.code == o.optString("language") }
                        ?: ContentLanguage.ENGLISH
                    add(
                        LiveChannel(
                            id = o.getString("id"),
                            name = o.getString("name"),
                            category = o.optString("category", "General"),
                            language = lang,
                            logoText = o.optString("logoText", "TV"),
                            logoUrl = o.optString("logoUrl").takeIf { it.isNotBlank() },
                            accentColor = o.optLong("accentColor", 0xFFDC2626L),
                            streamUrl = o.getString("streamUrl"),
                            serverId = o.optString("serverId", "custom-m3u"),
                            isBangladeshFeatured = o.optBoolean("isBangladeshFeatured", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun savePreferences(updated: UserPreferences) {
        context.cinemaStore.edit { prefs ->
            prefs[Keys.LANG_ORDER] = updated.languageOrder.joinToString(",") { it.code }
            prefs[Keys.SUBTITLE_LANG] = updated.defaultSubtitleLang
            prefs[Keys.AUTO_NEXT] = updated.autoNextEpisode
        }
    }

    suspend fun toggleMyList(mediaId: String) {
        context.cinemaStore.edit { prefs ->
            val current = (prefs[Keys.MY_LIST] ?: setOf("midnight-monsoon", "orbital-horizon", "blade-of-mist")).toMutableSet()
            if (!current.add(mediaId)) current.remove(mediaId)
            prefs[Keys.MY_LIST] = current
        }
    }

    suspend fun toggleFavoriteChannel(channelId: String) {
        context.cinemaStore.edit { prefs ->
            val current = (prefs[Keys.FAVORITE_CHANNELS] ?: setOf("bd_1", "bd_2", "bd_23")).toMutableSet()
            if (!current.add(channelId)) current.remove(channelId)
            prefs[Keys.FAVORITE_CHANNELS] = current
        }
    }

    suspend fun saveWatchPosition(mediaId: String, posMs: Long, durationMs: Long, episodeId: String? = null) {
        if (posMs < 1000L) return
        val key = stringPreferencesKey("pos_$mediaId")
        context.cinemaStore.edit { prefs ->
            prefs[key] = "$posMs:$durationMs:${System.currentTimeMillis()}:${episodeId.orEmpty()}"
        }
    }

    suspend fun saveCustomServers(servers: List<ServerConfig>) {
        val arr = JSONArray()
        servers.filter { it.isCustom }.forEach { s ->
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("protocol", s.protocol.name)
                    put("baseUrl", s.baseUrl)
                    put("apiKey", s.apiKey)
                    put("enabled", s.enabled)
                }
            )
        }
        context.cinemaStore.edit { prefs ->
            prefs[Keys.CUSTOM_SERVERS] = arr.toString()
        }
    }

    suspend fun saveImportedChannels(channels: List<LiveChannel>) {
        val arr = JSONArray()
        channels.take(300).forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("name", c.name)
                    put("category", c.category)
                    put("language", c.language.code)
                    put("logoText", c.logoText)
                    put("logoUrl", c.logoUrl.orEmpty())
                    put("accentColor", c.accentColor)
                    put("streamUrl", c.streamUrl)
                    put("serverId", c.serverId)
                    put("isBangladeshFeatured", c.isBangladeshFeatured)
                }
            )
        }
        context.cinemaStore.edit { prefs ->
            prefs[Keys.IMPORTED_CHANNELS] = arr.toString()
        }
    }

    suspend fun clearHistoryAndCache() {
        context.cinemaStore.edit { prefs ->
            prefs.asMap().keys.filter { it.name.startsWith("pos_") }.forEach { prefs.remove(it) }
            prefs.remove(Keys.IMPORTED_CHANNELS)
        }
        runCatching { context.cacheDir.deleteRecursively() }
    }
}
