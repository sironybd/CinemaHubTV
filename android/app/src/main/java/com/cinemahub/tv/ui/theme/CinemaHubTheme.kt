package com.cinemahub.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

val CinemaBlack = Color(0xFF0A0A0C)
val CinemaRail = Color(0xFF111116)
val CinemaSurface = Color(0xFF141418)
val CinemaSurfaceVariant = Color(0xFF1F1F26)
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
