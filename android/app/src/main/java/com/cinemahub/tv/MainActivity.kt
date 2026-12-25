package com.cinemahub.tv

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.cinemahub.tv.data.MediaServerClient
import com.cinemahub.tv.data.PreferencesRepository
import com.cinemahub.tv.ui.screens.CinemaHubApp
import com.cinemahub.tv.ui.theme.CinemaHubTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * CinemaHub IPTV Android TV Entry Point (optimized for physical Xiaomi TV Box remote).
 */
class MainActivity : ComponentActivity() {
    private var voiceQueryCallback: ((String) -> Unit)? = null
    private var filePickedCallback: ((List<Pair<String, String>>) -> Unit)? = null
    private var pendingBackupJson: String? = null
    private var backupExportCallback: ((Boolean, String) -> Unit)? = null
    private var backupImportCallback: ((String?) -> Unit)? = null

    private val voiceLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            matches?.firstOrNull()?.let { query -> voiceQueryCallback?.invoke(query) }
        }
    }

    private val documentLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@registerForActivityResult
        runCatching {
            val files = uris.mapNotNull { uri ->
                runCatching {
                    val name = resolveFileName(uri) ?: "playlist.m3u"
                    val text = contentResolver.openInputStream(uri)?.use { stream ->
                        val bytes = stream.readBytes()
                        if (bytes.size > 5 * 1024 * 1024) return@use null
                        String(bytes, Charsets.UTF_8)
                    } ?: return@runCatching null
                    name to text
                }.getOrNull()
            }
            if (files.isNotEmpty()) {
                filePickedCallback?.invoke(files)
            }
        }
    }

    private val backupExportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        val json = pendingBackupJson
        pendingBackupJson = null
        if (uri == null || json == null) return@registerForActivityResult
        val saved = runCatching {
            contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(json.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Cannot open output stream")
        }
        if (saved.isSuccess) {
            backupExportCallback?.invoke(true, "Saved backup file successfully.")
        } else {
            backupExportCallback?.invoke(false, "Could not save backup file.")
        }
    }

    private val backupImportLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        val text = runCatching {
            contentResolver.openInputStream(uri)?.use { stream ->
                val bytes = stream.readBytes()
                if (bytes.size > 5 * 1024 * 1024) return@use null
                String(bytes, Charsets.UTF_8)
            }
        }.getOrNull()
        backupImportCallback?.invoke(text)
    }

    private fun localFallbackBackupFile(): File =
        File(getExternalFilesDir(null) ?: filesDir, "iptv-data-backup.json")

    private fun resolveFileName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun launchVoiceSearch(onResult: (String) -> Unit) {
        voiceQueryCallback = onResult
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, getString(R.string.voice_search_prompt))
        }
        runCatching { voiceLauncher.launch(intent) }
    }

    private fun launchPlaylistFilePicker(onPicked: (List<Pair<String, String>>) -> Unit) {
        filePickedCallback = onPicked
        runCatching {
            documentLauncher.launch(arrayOf("*/*"))
        }
    }

    private fun launchBackupExport(json: String, onDone: (Boolean, String) -> Unit) {
        pendingBackupJson = json
        backupExportCallback = onDone
        val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val launched = runCatching {
            backupExportLauncher.launch("iptv-data-backup-$dateStamp.json")
        }
        if (launched.isFailure) {
            pendingBackupJson = null
            val fallback = localFallbackBackupFile()
            val wrote = runCatching { fallback.writeText(json, Charsets.UTF_8) }
            if (wrote.isSuccess) {
                onDone(true, "Saved backup to ${fallback.absolutePath}")
            } else {
                onDone(false, "Could not open file picker or write local backup.")
            }
        }
    }

    private fun launchBackupImport(onLoaded: (String?) -> Unit) {
        backupImportCallback = onLoaded
        val launched = runCatching {
            backupImportLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
        }
        if (launched.isFailure) {
            val fallback = localFallbackBackupFile()
            if (fallback.exists()) {
                onLoaded(runCatching { fallback.readText(Charsets.UTF_8) }.getOrNull())
            } else {
                onLoaded(null)
            }
        }
    }

    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val logFile = File(filesDir, "last_crash.txt")
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                val body = buildString {
                    appendLine("Time: $timestamp")
                    appendLine("Thread: ${thread.name}")
                    appendLine(throwable.stackTraceToString().take(8000))
                }
                logFile.writeText(body, Charsets.UTF_8)
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun configureCoilImageLoader() {
        runCatching {
            val loader = ImageLoader.Builder(applicationContext)
                .memoryCache {
                    MemoryCache.Builder(applicationContext)
                        .maxSizePercent(0.15)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(cacheDir, "coil_logo_cache"))
                        .maxSizeBytes(24L * 1024L * 1024L)
                        .build()
                }
                .allowRgb565(true)
                .respectCacheHeaders(false)
                .crossfade(false)
                .build()
            Coil.setImageLoader(loader)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installCrashLogger()
        configureCoilImageLoader()
        val prefsRepo = PreferencesRepository(applicationContext)
        val serverClient = MediaServerClient()

        setContent {
            CinemaHubTheme {
                CinemaHubApp(
                    prefsRepo = prefsRepo,
                    serverClient = serverClient,
                    onVoiceSearch = { callback -> launchVoiceSearch(callback) },
                    onPickPlaylistFile = { callback -> launchPlaylistFilePicker(callback) },
                    onExportBackupFile = { json, onDone -> launchBackupExport(json, onDone) },
                    onImportBackupFile = { onLoaded -> launchBackupImport(onLoaded) }
                )
            }
        }
    }
}
