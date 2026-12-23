package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaSurface
import com.cinemahub.tv.ui.theme.CinemaText

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    autoScanOnLaunch: Boolean,
    thumbnailSize: String,
    maxLatencyMs: Int,
    availableLanguages: List<Pair<String, Int>>,
    selectedLanguages: Set<String>,
    hiddenChannelsCount: Int,
    onToggleAutoScan: (Boolean) -> Unit,
    onSelectThumbnailSize: (String) -> Unit,
    onSelectMaxLatency: (Int) -> Unit,
    onToggleLanguage: (String) -> Unit,
    onClearLanguages: () -> Unit,
    onRestoreAllHidden: () -> Unit,
    onRefreshEpg: () -> Unit,
    onRescanAll: () -> Unit,
    onResetDefaultPlaylists: () -> Unit
) {
    val latencyOptions = listOf(
        0 to "Any",
        800 to "≤ 800ms",
        400 to "≤ 400ms",
        200 to "≤ 200ms"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Settings",
            color = CinemaText,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Customize thumbnail size, stream latency limit, auto-scanning, and program guide updates.",
            color = CinemaMuted,
            fontSize = 12.sp
        )

        // Thumbnail Size option
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                Text(text = "Thumbnail size", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Medium shows 3 cards per row; Small shows 4 compact cards per row.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvActionButton(
                    label = "Medium",
                    primary = thumbnailSize != "small",
                    onClick = { onSelectThumbnailSize("medium") }
                )
                TvActionButton(
                    label = "Small",
                    primary = thumbnailSize == "small",
                    onClick = { onSelectThumbnailSize("small") }
                )
            }
        }

        // Max Latency filter option
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = "Channel latency filter", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Working channels are sorted fastest-first. Limit latency to keep only the best-quality streams on Home.",
                color = CinemaMuted,
                fontSize = 12.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                latencyOptions.forEach { (value, label) ->
                    TvActionButton(
                        label = label,
                        primary = maxLatencyMs == value,
                        onClick = { onSelectMaxLatency(value) }
                    )
                }
            }
        }

        // Dynamic Language Filter
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = "Languages", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Choose languages detected from your playlists. Unselected languages will be hidden on Home, Search, and watch lists.",
                color = CinemaMuted,
                fontSize = 12.sp
            )
            if (availableLanguages.isEmpty()) {
                Text(
                    text = "Scan playlists first to detect available channel languages.",
                    color = CinemaMuted,
                    fontSize = 11.sp
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = "All Languages",
                        primary = selectedLanguages.isEmpty(),
                        onClick = onClearLanguages
                    )
                    availableLanguages.forEach { (lang, count) ->
                        TvActionButton(
                            label = "$lang · $count",
                            primary = selectedLanguages.contains(lang),
                            onClick = { onToggleLanguage(lang) }
                        )
                    }
                }
            }
        }

        if (hiddenChannelsCount > 0) {
            SettingRowCard(
                title = "Hidden channels (Not favorite)",
                subtitle = "$hiddenChannelsCount channel(s) hidden from Home, Search, Favorites, and watch lists.",
                actionLabel = "Restore All",
                onAction = onRestoreAllHidden
            )
        }

        SettingRowCard(
            title = "Auto-scan playlists on launch",
            subtitle = "Verify streams at startup so only working channels show on the Home page.",
            actionLabel = if (autoScanOnLaunch) "Enabled" else "Disabled",
            primary = autoScanOnLaunch,
            onAction = { onToggleAutoScan(!autoScanOnLaunch) }
        )

        SettingRowCard(
            title = "Scan all enabled playlists",
            subtitle = "Re-fetch M3U links and test live channel availability.",
            actionLabel = "Scan Now",
            onAction = onRescanAll
        )

        SettingRowCard(
            title = "Refresh program guide (EPG)",
            subtitle = "Updates the running show and time range displayed directly on channel thumbnails.",
            actionLabel = "Refresh EPG",
            onAction = onRefreshEpg
        )

        SettingRowCard(
            title = "Restore default 3 playlists",
            subtitle = "Resets to BDIX IPTV, Mrgify BDIX IPTV, and Rokon IPTV and rescans.",
            actionLabel = "Reset Defaults",
            onAction = onResetDefaultPlaylists
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = "Google TV Remote & Voice Tips", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(text = "Search uses your TV's default on-screen keyboard and Google TV voice search.", color = CinemaMuted, fontSize = 12.sp)
            Text(text = "D-Pad Up / Down while watching switches to previous / next live channel.", color = CinemaMuted, fontSize = 12.sp)
            Text(text = "D-Pad Right opens the Up Next channel queue; OK toggles info & live schedule.", color = CinemaMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun SettingRowCard(
    title: String,
    subtitle: String,
    actionLabel: String,
    primary: Boolean = false,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CinemaSurface)
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(text = title, color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = CinemaMuted, fontSize = 12.sp, modifier = Modifier.padding(top = 2.dp))
        }
        TvActionButton(label = actionLabel, primary = primary, onClick = onAction)
    }
}
