package com.cinemahub.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

val CinemaBlack = Color(0xFF0E0E12)
val CinemaRail = Color(0xFF121218)
val CinemaSurface = Color(0xFF18181F)
val CinemaSurfaceVariant = Color(0xFF23232D)
val CinemaRed = Color(0xFFE50914)
val CinemaText = Color(0xFFF5F5F8)
val CinemaMuted = Color(0xFFA8A8B8)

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
