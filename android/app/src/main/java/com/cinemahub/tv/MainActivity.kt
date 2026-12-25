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
import com.cinemahub.tv.data.MediaServerClient
import com.cinemahub.tv.data.PreferencesRepository
import com.cinemahub.tv.ui.screens.CinemaHubApp
import com.cinemahub.tv.ui.theme.CinemaHubTheme

/**
 * CinemaHub IPTV Android TV Entry Point (optimized for physical Xiaomi TV Box remote).
 */
class MainActivity : ComponentActivity() {
    private var voiceQueryCallback: ((String) -> Unit)? = null
    private var filePickedCallback: ((List<Pair<String, String>>) -> Unit)? = null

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefsRepo = PreferencesRepository(applicationContext)
        val serverClient = MediaServerClient()

        setContent {
            CinemaHubTheme {
                CinemaHubApp(
                    prefsRepo = prefsRepo,
                    serverClient = serverClient,
                    onVoiceSearch = { callback -> launchVoiceSearch(callback) },
                    onPickPlaylistFile = { callback -> launchPlaylistFilePicker(callback) }
                )
            }
        }
    }
}
