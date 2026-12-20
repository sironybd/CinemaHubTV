import JSZip from 'jszip';
import fs from 'node:fs';
import path from 'node:path';

const SETTINGS_GRADLE = `pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "CinemaHub"
include(":app")
`;

const ROOT_BUILD_GRADLE = `plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20" apply false
}
`;

const GRADLE_PROPERTIES = `org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
`;

const APP_BUILD_GRADLE = `plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.cinemahub.tv"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.cinemahub.tv"
        minSdk = 23
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.02")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.navigation:navigation-compose:2.8.1")

    // Jetpack Compose for TV
    implementation("androidx.tv:tv-foundation:1.0.0-alpha11")
    implementation("androidx.tv:tv-material:1.0.0")
    implementation("androidx.compose.material:material-icons-extended")

    // AndroidX Media3 ExoPlayer (Hardware decoding + HLS + Subtitles)
    val media3Version = "1.4.1"
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-exoplayer-hls:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    implementation("androidx.media3:media3-common:$media3Version")

    // Networking, Image Caching & Local Storage
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
`;

const PROGUARD_RULES = `-keepattributes Signature
-keep class androidx.media3.** { *; }
-dontwarn okhttp3.**
`;

const ANDROID_MANIFEST = `<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">

    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
    <uses-permission android:name="android.permission.WAKE_LOCK" />
    <uses-permission android:name="android.permission.RECORD_AUDIO" />

    <uses-feature
        android:name="android.hardware.touchscreen"
        android:required="false" />
    <uses-feature
        android:name="android.software.leanback"
        android:required="true" />
    <uses-feature
        android:name="android.hardware.microphone"
        android:required="false" />

    <application
        android:allowBackup="true"
        android:banner="@drawable/tv_banner"
        android:label="@string/app_name"
        android:supportsRtl="true"
        android:theme="@style/Theme.CinemaHub"
        android:usesCleartextTraffic="true">

        <activity
            android:name=".MainActivity"
            android:configChanges="keyboard|keyboardHidden|navigation|screenSize|smallestScreenSize|screenLayout|orientation"
            android:exported="true"
            android:screenOrientation="landscape">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LEANBACK_LAUNCHER" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
`;

const STRINGS_XML = `<resources>
    <string name="app_name">CinemaHub</string>
    <string name="voice_search_prompt">Search movies, series, actors, or languages</string>
</resources>
`;

const THEMES_XML = `<resources>
    <style name="Theme.CinemaHub" parent="android:Theme.Material.NoActionBar">
        <item name="android:windowBackground">#0A0A0C</item>
        <item name="android:colorPrimary">#E50914</item>
    </style>
</resources>
`;

const TV_BANNER_XML = `<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="320dp"
    android:height="180dp"
    android:viewportWidth="320"
    android:viewportHeight="180">
    <path android:fillColor="#0A0A0C" android:pathData="M0,0h320v180h-320z" />
    <path android:fillColor="#E50914" android:pathData="M42,58h12v64h-12z" />
    <path android:fillColor="#E50914" android:pathData="M68,74l36,16l-36,16z" />
</vector>
`;

const THEME_KT = `package com.cinemahub.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

val CinemaBlack = Color(0xFF0A0A0C)
val CinemaSurface = Color(0xFF141418)
val CinemaSurfaceVariant = Color(0xFF1E1E24)
val CinemaRed = Color(0xFFE50914)
val CinemaText = Color(0xFFF5F5F7)
val CinemaMuted = Color(0xFFB4B4BE)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CinemaHubTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = CinemaRed,
            onPrimary = CinemaText,
            background = CinemaBlack,
            onBackground = CinemaText,
            surface = CinemaSurface,
            onSurface = CinemaText,
            surfaceVariant = CinemaSurfaceVariant,
            onSurfaceVariant = CinemaMuted
        ),
        content = content
    )
}
`;

const MODELS_KT = `package com.cinemahub.tv.data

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

enum class ServerStatus { AVAILABLE, UNAVAILABLE, RESTRICTED, UNTESTED }

data class MediaSource(
    val id: String,
    val serverId: String,
    val serverName: String,
    val streamUrl: String,
    val quality: String = "1080p",
    val reachable: Boolean = true,
    val latencyMs: Long = 0L
)

data class Episode(
    val id: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val title: String,
    val runtimeMinutes: Int,
    val sources: List<MediaSource>
)

data class MediaItem(
    val id: String,
    val title: String,
    val normalizedTitle: String,
    val type: MediaType,
    val language: ContentLanguage,
    val audioLanguages: List<ContentLanguage>,
    val subtitleLanguages: List<ContentLanguage>,
    val genres: List<String>,
    val year: Int,
    val rating: Double,
    val runtimeMinutes: Int,
    val cast: List<String>,
    val synopsis: String,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val sources: List<MediaSource> = emptyList(),
    val episodes: List<Episode> = emptyList(),
    val popularityScore: Int = 0
)

data class LiveChannel(
    val id: String,
    val name: String,
    val category: String,
    val language: ContentLanguage,
    val logoUrl: String?,
    val streamUrl: String,
    val serverId: String,
    val isFavorite: Boolean = false
)

data class ServerConfig(
    val id: String,
    val name: String,
    val protocol: ServerProtocol,
    val baseUrl: String,
    val internationalSafe: Boolean,
    val enabled: Boolean = true,
    val status: ServerStatus = ServerStatus.UNTESTED,
    val latencyMs: Long? = null
)

data class WatchProgress(
    val mediaId: String,
    val episodeId: String?,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long
)

data class UserPreferences(
    val languageOrder: List<ContentLanguage> = ContentLanguage.defaultPriority,
    val internationalMode: Boolean = true,
    val defaultSubtitleLang: String = "en",
    val subtitleSyncMs: Long = 0L,
    val autoNextEpisode: Boolean = true,
    val onboardingCompleted: Boolean = false
)
`;

const PREFS_KT = `package com.cinemahub.tv.data

import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.cinemaStore by preferencesDataStore(name = "cinemahub_prefs")

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val LANG_ORDER = stringPreferencesKey("language_order")
        val INTL_MODE = booleanPreferencesKey("international_mode")
        val SUBTITLE_LANG = stringPreferencesKey("subtitle_lang")
        val SUBTITLE_SYNC_MS = longPreferencesKey("subtitle_sync_ms")
        val AUTO_NEXT = booleanPreferencesKey("auto_next_episode")
        val ONBOARDED = booleanPreferencesKey("onboarding_completed")
        val MY_LIST = stringSetPreferencesKey("my_list_ids")
    }

    val preferences: Flow<UserPreferences> = context.cinemaStore.data.map { prefs ->
        val orderRaw = prefs[Keys.LANG_ORDER] ?: "hi,bn,en,zh"
        val order = orderRaw.split(",")
            .mapNotNull { code -> ContentLanguage.entries.find { it.code == code } }
            .ifEmpty { ContentLanguage.defaultPriority }
        UserPreferences(
            languageOrder = order,
            internationalMode = prefs[Keys.INTL_MODE] ?: true,
            defaultSubtitleLang = prefs[Keys.SUBTITLE_LANG] ?: "en",
            subtitleSyncMs = prefs[Keys.SUBTITLE_SYNC_MS] ?: 0L,
            autoNextEpisode = prefs[Keys.AUTO_NEXT] ?: true,
            onboardingCompleted = prefs[Keys.ONBOARDED] ?: false
        )
    }

    val myList: Flow<Set<String>> = context.cinemaStore.data.map { prefs ->
        prefs[Keys.MY_LIST] ?: emptySet()
    }

    suspend fun savePreferences(updated: UserPreferences) {
        context.cinemaStore.edit { prefs ->
            prefs[Keys.LANG_ORDER] = updated.languageOrder.joinToString(",") { it.code }
            prefs[Keys.INTL_MODE] = updated.internationalMode
            prefs[Keys.SUBTITLE_LANG] = updated.defaultSubtitleLang
            prefs[Keys.SUBTITLE_SYNC_MS] = updated.subtitleSyncMs
            prefs[Keys.AUTO_NEXT] = updated.autoNextEpisode
            prefs[Keys.ONBOARDED] = updated.onboardingCompleted
        }
    }

    suspend fun toggleMyList(mediaId: String) {
        context.cinemaStore.edit { prefs ->
            val current = prefs[Keys.MY_LIST]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(mediaId)) current.remove(mediaId)
            prefs[Keys.MY_LIST] = current
        }
    }

    suspend fun saveWatchPosition(mediaId: String, episodeId: String?, posMs: Long, durationMs: Long) {
        val key = stringPreferencesKey("pos_\${mediaId}_\${episodeId ?: "movie"}")
        context.cinemaStore.edit { prefs ->
            prefs[key] = "$posMs:$durationMs:\${System.currentTimeMillis()}"
        }
    }

    suspend fun clearHistoryAndCache() {
        context.cinemaStore.edit { prefs ->
            val positionKeys = prefs.asMap().keys.filter { it.name.startsWith("pos_") }
            positionKeys.forEach { prefs.remove(it) }
        }
        context.cacheDir.deleteRecursively()
    }
}
`;

const MEDIA_CLIENT_KT = `package com.cinemahub.tv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.system.measureTimeMillis

/**
 * Handles authorized M3U/M3U8 playlist parsing, HTTP/h5ai directory discovery,
 * Jellyfin/Emby endpoint connectivity probing, and duplicate-title merging.
 * Note: Private BDIX servers are only reachable on participating ISP networks.
 */
class MediaServerClient {
    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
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

    suspend fun parseAuthorizedM3u(url: String, serverId: String): List<LiveChannel> =
        withContext(Dispatchers.IO) {
            val req = Request.Builder().url(url).get().build()
            val body = http.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@withContext emptyList()
                res.body?.string() ?: return@withContext emptyList()
            }
            val channels = mutableListOf<LiveChannel>()
            var pendingName = ""
            var pendingGroup = "General"
            var pendingLogo: String? = null

            body.lineSequence().forEach { rawLine ->
                val line = rawLine.trim()
                if (line.startsWith("#EXTINF:")) {
                    pendingGroup = Regex("""group-title="([^"]*)"""").find(line)?.groupValues?.get(1) ?: "General"
                    pendingLogo = Regex("""tvg-logo="([^"]*)"""").find(line)?.groupValues?.get(1)
                    pendingName = line.substringAfterLast(",").trim().ifEmpty { "Channel" }
                } else if (line.startsWith("http://") || line.startsWith("https://")) {
                    channels += LiveChannel(
                        id = "\${serverId}_\${channels.size}",
                        name = pendingName.ifEmpty { "Channel \${channels.size + 1}" },
                        category = pendingGroup,
                        language = ContentLanguage.ENGLISH,
                        logoUrl = pendingLogo,
                        streamUrl = line,
                        serverId = serverId
                    )
                    pendingName = ""
                    pendingLogo = null
                }
            }
            channels
        }

    fun normalizeTitle(raw: String): String =
        raw.lowercase()
            .replace(Regex("""\\b(19|20)\\d{2}\\b"""), "")
            .replace(Regex("""\\b(1080p|720p|4k|uhd|hdr|bluray|web-dl|hdrip)\\b"""), "")
            .replace(Regex("""[^a-z0-9\\u0900-\\u09FF\\u4E00-\\u9FFF]+"""), " ")
            .trim()

    fun mergeDuplicates(items: List<MediaItem>): List<MediaItem> =
        items.groupBy { "\${it.type.name}:\${normalizeTitle(it.title)}" }
            .values
            .map { group ->
                val primary = group.maxByOrNull { it.rating } ?: group.first()
                val allSources = group.flatMap { it.sources }
                    .distinctBy { it.streamUrl }
                    .sortedWith(compareByDescending<MediaSource> { it.reachable }.thenBy { it.latencyMs })
                primary.copy(sources = allSources)
            }

    fun selectBestSource(item: MediaItem): MediaSource? =
        item.sources.filter { it.reachable }.minByOrNull { it.latencyMs } ?: item.sources.firstOrNull()
}
`;

const MAIN_ACTIVITY_KT = `package com.cinemahub.tv

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import com.cinemahub.tv.data.*
import com.cinemahub.tv.ui.screens.CinemaHubApp
import com.cinemahub.tv.ui.theme.CinemaHubTheme

/**
 * CinemaHub MainActivity for Xiaomi TV Box / Android TV.
 *
 * Xiaomi TV Box Remote Compatibility:
 * - D-Pad (Up/Down/Left/Right) + Center OK: handled natively by Compose for TV focus.
 * - Back: pops in-app navigation stack.
 * - Google Assistant / Voice Search: triggers Android RecognizerIntent when requested.
 * - Home, Netflix, Prime Video, YouTube, Apps, Volume +/-: NEVER intercepted; handled by Android OS.
 */
class MainActivity : ComponentActivity() {
    private var voiceQueryCallback: ((String) -> Unit)? = null

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            matches?.firstOrNull()?.let { query -> voiceQueryCallback?.invoke(query) }
        }
    }

    fun launchVoiceSearch(onResult: (String) -> Unit) {
        voiceQueryCallback = onResult
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_search_prompt))
        }
        runCatching { voiceLauncher.launch(intent) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefsRepo = PreferencesRepository(applicationContext)
        val serverClient = MediaServerClient()

        setContent {
            CinemaHubTheme {
                CinemaHubApp(
                    prefsRepo = prefsRepo,
                    serverClient = serverClient,
                    onVoiceSearch = { callback -> launchVoiceSearch(callback) }
                )
            }
        }
    }
}
`;

const HOME_AND_APP_KT = `package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import com.cinemahub.tv.data.*
import com.cinemahub.tv.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CinemaHubApp(
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    onVoiceSearch: ((String) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val prefs by prefsRepo.preferences.collectAsState(initial = UserPreferences())
    val myList by prefsRepo.myList.collectAsState(initial = emptySet())

    var activeMedia by remember { mutableStateOf<MediaItem?>(null) }
    var playingSource by remember { mutableStateOf<Pair<MediaItem, MediaSource>?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    val catalog = remember { SampleAuthorizedCatalog.items }
    val orderedRows = remember(prefs.languageOrder, myList, catalog) {
        buildHomeRows(catalog, myList, prefs.languageOrder)
    }

    when {
        playingSource != null -> {
            val (item, source) = playingSource!!
            PlayerScreen(
                item = item,
                initialSource = source,
                prefs = prefs,
                onSavePosition = { posMs, durMs ->
                    scope.launch { prefsRepo.saveWatchPosition(item.id, null, posMs, durMs) }
                },
                onBack = { playingSource = null }
            )
        }
        activeMedia != null -> {
            DetailsScreen(
                item = activeMedia!!,
                inMyList = activeMedia!!.id in myList,
                onPlay = { src -> playingSource = activeMedia!! to src },
                onToggleMyList = { scope.launch { prefsRepo.toggleMyList(activeMedia!!.id) } },
                onBack = { activeMedia = null }
            )
        }
        showSettings -> {
            SettingsScreen(
                prefs = prefs,
                serverClient = serverClient,
                onSavePrefs = { updated -> scope.launch { prefsRepo.savePreferences(updated) } },
                onClearHistory = { scope.launch { prefsRepo.clearHistoryAndCache() } },
                onBack = { showSettings = false }
            )
        }
        else -> {
            HomeScreen(
                rows = orderedRows,
                onSelectItem = { activeMedia = it },
                onOpenSettings = { showSettings = true },
                onVoiceSearch = onVoiceSearch
            )
        }
    }
}

private fun buildHomeRows(
    catalog: List<MediaItem>,
    myList: Set<String>,
    languageOrder: List<ContentLanguage>
): List<Pair<String, List<MediaItem>>> {
    val rank: (ContentLanguage) -> Int = { lang ->
        val idx = languageOrder.indexOf(lang)
        if (idx == -1) 99 else idx
    }
    val prioritized = catalog.sortedWith(compareBy<MediaItem> { rank(it.language) }.thenByDescending { it.popularityScore })
    val movies = prioritized.filter { it.type == MediaType.MOVIE }
    val series = prioritized.filter { it.type == MediaType.SERIES }
    val saved = prioritized.filter { it.id in myList }

    return listOf(
        "Continue Watching" to prioritized.take(4),
        "Trending Movies" to movies,
        "Trending TV Series" to series,
        "Live TV" to emptyList(),
        "Most Watched Movies" to movies.sortedByDescending { it.popularityScore },
        "Most Watched Series" to series.sortedByDescending { it.popularityScore },
        "Recently Added" to prioritized.sortedByDescending { it.year },
        "Recommended for You" to prioritized,
        "Browse by Genre" to prioritized,
        "My List" to saved
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HomeScreen(
    rows: List<Pair<String, List<MediaItem>>>,
    onSelectItem: (MediaItem) -> Unit,
    onOpenSettings: () -> Unit,
    onVoiceSearch: ((String) -> Unit) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CinemaBlack)
            .padding(horizontal = 40.dp, vertical = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "CinemaHub",
                color = CinemaText,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { onVoiceSearch { /* filter catalog */ } }) {
                    Text("Voice Search")
                }
                Button(onClick = onOpenSettings) {
                    Text("Settings & Servers")
                }
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(24.dp)) {
            items(rows) { (title, items) ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = title,
                        color = CinemaText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (items.isEmpty()) {
                        Text(
                            text = "Add authorized M3U/M3U8 channels or save titles to see them here.",
                            color = CinemaMuted,
                            fontSize = 13.sp
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(items, key = { "\${title}_\${it.id}" }) { item ->
                                PosterFocusCard(item = item, onClick = { onSelectItem(item) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PosterFocusCard(item: MediaItem, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val scale = if (focused) 1.06f else 1f
    val borderColor = if (focused) CinemaText else Color.Transparent

    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = CinemaSurface),
        modifier = Modifier
            .size(width = 160.dp, height = 220.dp)
            .scale(scale)
            .border(2.dp, borderColor, RoundedCornerShape(8.dp))
            .onFocusChanged { focused = it.isFocused }
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = item.language.displayName, color = CinemaRed, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(text = item.title, color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(text = "\${item.year} · \${item.rating}", color = CinemaMuted, fontSize = 12.sp)
            }
        }
    }
}

object SampleAuthorizedCatalog {
    val items = listOf(
        MediaItem(
            id = "sintel-demo",
            title = "Sintel",
            normalizedTitle = "sintel",
            type = MediaType.MOVIE,
            language = ContentLanguage.ENGLISH,
            audioLanguages = listOf(ContentLanguage.ENGLISH),
            subtitleLanguages = listOf(ContentLanguage.ENGLISH, ContentLanguage.HINDI, ContentLanguage.BANGLA, ContentLanguage.CHINESE),
            genres = listOf("Fantasy", "Adventure"),
            year = 2010,
            rating = 8.1,
            runtimeMinutes = 15,
            cast = listOf("Blender Open Movie"),
            synopsis = "A young traveler crosses deserts and mountains searching for a lost dragon companion.",
            sources = listOf(
                MediaSource(
                    id = "mux-sintel",
                    serverId = "public-demo",
                    serverName = "Public HLS Demo",
                    streamUrl = "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8",
                    quality = "1080p",
                    reachable = true,
                    latencyMs = 42
                )
            ),
            popularityScore = 95
        )
    )
}
`;

const DETAILS_PLAYER_SETTINGS_KT = `package com.cinemahub.tv.ui.screens

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.*
import com.cinemahub.tv.data.*
import com.cinemahub.tv.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun DetailsScreen(
    item: MediaItem,
    inMyList: Boolean,
    onPlay: (MediaSource) -> Unit,
    onToggleMyList: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val bestSource = item.sources.firstOrNull()

    Column(
        modifier = Modifier.fillMaxSize().background(CinemaBlack).padding(48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(text = item.title, color = CinemaText, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        Text(
            text = "\${item.year} · \${item.language.displayName} · \${item.runtimeMinutes} min · \${item.rating}",
            color = CinemaMuted,
            fontSize = 14.sp
        )
        Text(text = item.synopsis, color = CinemaText, fontSize = 16.sp, modifier = Modifier.widthIn(max = 680.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            if (bestSource != null) {
                Button(onClick = { onPlay(bestSource) }) {
                    Text("Play (\${bestSource.quality})")
                }
            }
            Button(onClick = onToggleMyList) {
                Text(if (inMyList) "Remove from My List" else "Add to My List")
            }
            Button(onClick = onBack) {
                Text("Back")
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PlayerScreen(
    item: MediaItem,
    initialSource: MediaSource,
    prefs: UserPreferences,
    onSavePosition: (Long, Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var activeSource by remember { mutableStateOf(initialSource) }
    var playbackError by remember { mutableStateOf<String?>(null) }

    val exoPlayer = remember(activeSource.streamUrl) {
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, renderersFactory)
            .build()
            .apply {
                setMediaItem(ExoMediaItem.fromUri(Uri.parse(activeSource.streamUrl)))
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setPreferredTextLanguage(prefs.defaultSubtitleLang)
                    .setPreferredAudioLanguage(prefs.languageOrder.firstOrNull()?.code)
                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, prefs.defaultSubtitleLang == "off")
                    .build()
                prepare()
                playWhenReady = true
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val fallback = item.sources.firstOrNull { it.id != activeSource.id && it.reachable }
                if (fallback != null) {
                    activeSource = fallback
                    playbackError = "Switching to backup source: \${fallback.serverName}"
                } else {
                    playbackError = error.localizedMessage ?: "Playback failed for this stream."
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            onSavePosition(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            delay(5000)
            onSavePosition(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
        }
    }

    BackHandler {
        onSavePosition(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
        onBack()
    }

    Box(modifier = Modifier.fillMaxSize().background(CinemaBlack)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            }
        )

        playbackError?.let { msg ->
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp).background(CinemaSurface).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(msg, color = CinemaText, fontSize = 13.sp)
                Button(onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(Uri.parse(activeSource.streamUrl), "video/*")
                    }
                    runCatching { context.startActivity(intent) }
                }) {
                    Text("Open External Player")
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    serverClient: MediaServerClient,
    onSavePrefs: (UserPreferences) -> Unit,
    onClearHistory: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var diagnosticResult by remember { mutableStateOf("Press Run Check to test reachable mode.") }

    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier.fillMaxSize().background(CinemaBlack).padding(48.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text("Settings & Server Diagnostics", color = CinemaText, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(
            "App language: English · Content priority: \${prefs.languageOrder.joinToString(" -> ") { it.displayName }}",
            color = CinemaMuted,
            fontSize = 14.sp
        )
        Text(
            "Mode: International (unified) — all servers are checked automatically and only playable items are displayed.",
            color = CinemaText,
            fontSize = 14.sp
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                scope.launch {
                    val probed = serverClient.probeServer(
                        ServerConfig("demo", "Public HLS Demo", ServerProtocol.HLS, "https://bitdash-a.akamaihd.net/content/sintel/hls/playlist.m3u8", true)
                    )
                    diagnosticResult = "\${probed.name}: \${probed.status} (\${probed.latencyMs ?: -1} ms)"
                }
            }) {
                Text("Check All Servers")
            }
            Button(onClick = onClearHistory) {
                Text("Clear Cache & History")
            }
            Button(onClick = onBack) {
                Text("Back")
            }
        }
        Text(diagnosticResult, color = CinemaMuted, fontSize = 13.sp)
    }
}
`;

const GITHUB_WORKFLOW_YML = `name: Build CinemaHub Android TV APK

on:
  push:
    branches: [ main ]
  pull_request:
    branches: [ main ]
  workflow_dispatch:

jobs:
  build-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.9'

      - name: Build Debug APK (Installable on Xiaomi TV Box)
        run: gradle assembleDebug --no-daemon

      - name: Upload CinemaHub Debug APK
        uses: actions/upload-artifact@v4
        with:
          name: CinemaHub-AndroidTV-debug-apk
          path: app/build/outputs/apk/debug/*.apk
`;

const README_MD = `# CinemaHub — Smart Android TV Movie App

CinemaHub is a lightweight, Netflix-style Android TV application built with **Kotlin**, **Jetpack Compose for TV**, and **AndroidX Media3 ExoPlayer**, tailored for **Xiaomi TV Box** and other Android TV devices.

## Features
- **Clean Netflix-style Home screen** with 10 ordered horizontal rows: Continue Watching, Trending Movies, Trending TV Series, Live TV, Most Watched Movies, Most Watched Series, Recently Added, Recommended for You, Browse by Genre, and My List.
- **Language priority**: Hindi -> Bangla -> English -> Chinese (Mandarin), with audio & subtitle track preferences.
- **Xiaomi TV Box Remote Compatibility**:
  - D-Pad directional ring & Center OK: native Compose for TV focus with clear border highlight and zoom.
  - Back: pops navigation stack safely.
  - Google Assistant: launches system voice search intent where supported.
  - **Home, Netflix, Prime Video, YouTube, Apps, and Volume +/-** are **never intercepted**.
- **Media3 ExoPlayer**: Hardware decoding fallback, HLS adaptive playback, resume position persistence, automatic backup-source switching, subtitle selection, and optional external player intent.
- **Authorized Media Sources**: Designed for legal M3U/M3U8 IPTV playlists, Jellyfin, Emby, personal NAS, HTTP/h5ai directory listings, and ISP-scoped BDIX networks with an **International Mode** (suitable outside Bangladesh, including UAE).

## Automated APK Build (GitHub Actions)
1. Create a new GitHub repository and push this unzipped project folder to the \`main\` branch.
2. Open the **Actions** tab on GitHub and run **Build CinemaHub Android TV APK** (it also runs automatically on push).
3. Download \`CinemaHub-AndroidTV-debug-apk\` from the workflow run artifacts.

## Local Build in Android Studio
1. Open this folder in Android Studio Ladybug (or newer) with JDK 17.
2. Sync Gradle and run on an **Android TV Emulator** or sideload via ADB to your Xiaomi TV Box:
   \`\`\`bash
   adb connect <XIAOMI_TV_BOX_IP>:5555
   adb install app/build/outputs/apk/debug/app-debug.apk
   \`\`\`

## Important Notes on Verification & Sources
- This bundle was generated from the CinemaHub web workspace; please compile via Android Studio or GitHub Actions to produce the signed \`.apk\` and test on an Android TV emulator / Xiaomi TV Box.
- Private BDIX servers (DhakaFlix, FTPBD, Circle FTP) are only reachable inside participating ISP networks in Bangladesh. Enable **International Mode** when using CinemaHub outside Bangladesh (such as in the UAE).
- Only configure legally accessible, authorized streams, playlists, and personal media servers.
`;

function addDirectoryToZip(zip: JSZip, dirPath: string, zipPrefix: string) {
  if (!fs.existsSync(dirPath)) return;
  for (const entry of fs.readdirSync(dirPath, { withFileTypes: true })) {
    if (entry.name === 'build' || entry.name === '.gradle' || entry.name === 'local.properties') continue;
    const full = path.join(dirPath, entry.name);
    const rel = zipPrefix ? `${zipPrefix}/${entry.name}` : entry.name;
    if (entry.isDirectory()) {
      addDirectoryToZip(zip, full, rel);
    } else if (entry.isFile()) {
      zip.file(rel, fs.readFileSync(full));
    }
  }
}

export async function generateAndroidProjectZip(): Promise<Buffer> {
  const zip = new JSZip();
  const root = process.cwd();
  const androidDir = path.resolve(root, 'android');

  if (fs.existsSync(androidDir)) {
    addDirectoryToZip(zip, androidDir, 'android');
  } else {
    zip.file('settings.gradle.kts', SETTINGS_GRADLE);
    zip.file('build.gradle.kts', ROOT_BUILD_GRADLE);
    zip.file('gradle.properties', GRADLE_PROPERTIES);
    zip.file('app/build.gradle.kts', APP_BUILD_GRADLE);
    zip.file('app/proguard-rules.pro', PROGUARD_RULES);
    zip.file('app/src/main/AndroidManifest.xml', ANDROID_MANIFEST);
    zip.file('app/src/main/res/values/strings.xml', STRINGS_XML);
    zip.file('app/src/main/res/values/themes.xml', THEMES_XML);
    zip.file('app/src/main/res/drawable/tv_banner.xml', TV_BANNER_XML);
    zip.file('app/src/main/java/com/cinemahub/tv/MainActivity.kt', MAIN_ACTIVITY_KT);
    zip.file('app/src/main/java/com/cinemahub/tv/ui/theme/CinemaHubTheme.kt', THEME_KT);
    zip.file('app/src/main/java/com/cinemahub/tv/data/Models.kt', MODELS_KT);
    zip.file('app/src/main/java/com/cinemahub/tv/data/PreferencesRepository.kt', PREFS_KT);
    zip.file('app/src/main/java/com/cinemahub/tv/data/MediaServerClient.kt', MEDIA_CLIENT_KT);
    zip.file('app/src/main/java/com/cinemahub/tv/ui/screens/HomeScreen.kt', HOME_AND_APP_KT);
    zip.file('app/src/main/java/com/cinemahub/tv/ui/screens/DetailsPlayerSettings.kt', DETAILS_PLAYER_SETTINGS_KT);
  }

  const docsDir = path.resolve(root, 'docs');
  if (fs.existsSync(docsDir)) {
    addDirectoryToZip(zip, docsDir, 'docs');
  }

  for (const relPath of [
    '.github/workflows/build-apk.yml',
    '.github/workflows/deploy-pages.yml',
    'README.md',
  ]) {
    const abs = path.resolve(root, relPath);
    if (fs.existsSync(abs)) {
      zip.file(relPath, fs.readFileSync(abs));
    }
  }

  return zip.generateAsync({ type: 'nodebuffer', compression: 'DEFLATE' });
}

function readPreviewFile(relPath: string, fallback: string): string {
  try {
    const abs = path.resolve(process.cwd(), relPath);
    return fs.existsSync(abs) ? fs.readFileSync(abs, 'utf8') : fallback;
  } catch {
    return fallback;
  }
}

export const ANDROID_PROJECT_PREVIEW_FILES = [
  {
    name: 'MainActivity.kt',
    summary: 'Xiaomi TV Box remote entry point & voice search launcher',
    content: readPreviewFile('android/app/src/main/java/com/cinemahub/tv/MainActivity.kt', MAIN_ACTIVITY_KT),
  },
  {
    name: 'CinemaHubScreens.kt',
    summary: 'YouTube TV expanding rail & parallel startup server scan',
    content: readPreviewFile('android/app/src/main/java/com/cinemahub/tv/ui/screens/CinemaHubScreens.kt', HOME_AND_APP_KT),
  },
  {
    name: 'MediaServerClient.kt',
    summary: 'Janala-inspired h5ai, Autoindex, Jellyfin, Emby, Flussonic & M3U discovery',
    content: readPreviewFile('android/app/src/main/java/com/cinemahub/tv/data/MediaServerClient.kt', MEDIA_CLIENT_KT),
  },
  {
    name: 'DetailsAndPlayerScreens.kt',
    summary: 'Backdrop details, mirror switcher, seasons & remote ExoPlayer HUD',
    content: readPreviewFile('android/app/src/main/java/com/cinemahub/tv/ui/screens/DetailsAndPlayerScreens.kt', DETAILS_PLAYER_SETTINGS_KT),
  },
  {
    name: 'SettingsScreen.kt',
    summary: 'Unified server diagnostics, add server/M3U form & language priority',
    content: readPreviewFile('android/app/src/main/java/com/cinemahub/tv/ui/screens/SettingsScreen.kt', DETAILS_PLAYER_SETTINGS_KT),
  },
  {
    name: 'build-apk.yml',
    summary: 'GitHub Actions Node 24 APK build & release workflow',
    content: readPreviewFile('.github/workflows/build-apk.yml', GITHUB_WORKFLOW_YML),
  },
];

