package com.cinemahub.tv.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cinemaStore by preferencesDataStore(name = "cinemahub_prefs")

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val LANG_ORDER = stringPreferencesKey("language_order")
        val SUBTITLE_LANG = stringPreferencesKey("subtitle_lang")
        val AUTO_NEXT = booleanPreferencesKey("auto_next_episode")
        val MY_LIST = stringSetPreferencesKey("my_list_ids")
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
        prefs[Keys.MY_LIST] ?: setOf("midnight-monsoon", "orbital-horizon")
    }

    suspend fun toggleMyList(mediaId: String) {
        context.cinemaStore.edit { prefs ->
            val current = prefs[Keys.MY_LIST]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(mediaId)) current.remove(mediaId)
            prefs[Keys.MY_LIST] = current
        }
    }

    suspend fun saveWatchPosition(mediaId: String, posMs: Long, durationMs: Long) {
        val key = stringPreferencesKey("pos_$mediaId")
        context.cinemaStore.edit { prefs ->
            prefs[key] = "$posMs:$durationMs:${System.currentTimeMillis()}"
        }
    }

    suspend fun clearHistoryAndCache() {
        context.cinemaStore.edit { prefs ->
            prefs.asMap().keys.filter { it.name.startsWith("pos_") }.forEach { prefs.remove(it) }
        }
        context.cacheDir.deleteRecursively()
    }
}
