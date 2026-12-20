package com.cinemahub.tv

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.cinemahub.tv.data.MediaServerClient
import com.cinemahub.tv.data.PreferencesRepository
import com.cinemahub.tv.ui.screens.CinemaHubApp
import com.cinemahub.tv.ui.theme.CinemaHubTheme

/**
 * CinemaHub Android TV Entry Point (optimized for physical Xiaomi TV Box remote).
 * Home, Netflix, Prime Video, YouTube, Apps, and Volume +/- are never intercepted.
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

    private fun launchVoiceSearch(onResult: (String) -> Unit) {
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
