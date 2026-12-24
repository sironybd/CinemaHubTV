package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
    scanMode: String,
    scanIntervalDays: Int,
    lastScanAt: Long,
    isScanning: Boolean,
    thumbnailSize: String,
    maxLatencyMs: Int,
    playerStep2Mode: String,
    playerStep3Mode: String,
    playerStep4Mode: String,
    showHomeFavorites: Boolean,
    showHomeFrequent: Boolean,
    showHomeRecent: Boolean,
    showHomeCategories: Boolean,
    errorSkipSeconds: Int,
    showSkipNowButton: Boolean,
    showStayHereButton: Boolean,
    availableLanguages: List<Pair<String, Int>>,
    selectedLanguages: Set<String>,
    hiddenChannelsCount: Int,
    profile2Enabled: Boolean,
    profile2Name: String,
    profile2AutoDeleteDays: Int,
    onSelectScanMode: (String) -> Unit,
    onSetScanIntervalDays: (Int) -> Unit,
    onSelectThumbnailSize: (String) -> Unit,
    onSelectMaxLatency: (Int) -> Unit,
    onSelectPlayerStep2Mode: (String) -> Unit,
    onSelectPlayerStep3Mode: (String) -> Unit,
    onSelectPlayerStep4Mode: (String) -> Unit,
    onToggleHomeFavorites: () -> Unit,
    onToggleHomeFrequent: () -> Unit,
    onToggleHomeRecent: () -> Unit,
    onToggleHomeCategories: () -> Unit,
    onSelectErrorSkipSeconds: (Int) -> Unit,
    onToggleShowSkipNowButton: () -> Unit,
    onToggleShowStayHereButton: () -> Unit,
    onToggleLanguage: (String) -> Unit,
    onClearLanguages: () -> Unit,
    onRestoreAllHidden: () -> Unit,
    onCreateProfile2: (String) -> Unit,
    onOpenProfile2: () -> Unit,
    onSetProfile2AutoDeleteDays: (Int) -> Unit,
    onDeleteProfile2: () -> Unit,
    onRefreshEpg: () -> Unit,
    onRescanAll: () -> Unit,
    onResetDefaultPlaylists: () -> Unit
) {
    var newProfileName by remember { mutableStateOf("") }
    var confirmDeleteProfile by remember { mutableStateOf(false) }

    val autoDeleteOptions = listOf(
        0 to "Off",
        7 to "7d",
        14 to "14d",
        30 to "30d",
        60 to "60d",
        90 to "90d"
    )
    val latencyOptions = listOf(
        0 to "Any",
        800 to "≤ 800ms",
        400 to "≤ 400ms",
        200 to "≤ 200ms"
    )
    val step2Options = listOf(
        "recent" to "Recently Watched",
        "frequent" to "Most Frequent",
        "favorite" to "Favorites"
    )
    val optionalStepOptions = listOf(
        "none" to "Off (Skip)",
        "recent" to "Recent",
        "frequent" to "Most Frequent",
        "favorite" to "Favorites",
        "category" to "Category",
        "all" to "All Channels"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Settings",
                color = CinemaText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "● Active",
                color = Color(0xFFFF6B72),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x33E50914))
                    .border(1.dp, Color(0x99E50914), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.focusGroup()) {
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

        // Home screen rows ON/OFF
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = "Home screen rows", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Turn Home screen horizontal shelves on or off. Each row starts with up to 20 channels and loads 10 more as you scroll right.",
                color = CinemaMuted,
                fontSize = 12.sp
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.focusGroup()
            ) {
                TvActionButton(
                    label = "Favorites: ${if (showHomeFavorites) "ON" else "OFF"}",
                    primary = showHomeFavorites,
                    onClick = onToggleHomeFavorites
                )
                TvActionButton(
                    label = "Frequently Watched: ${if (showHomeFrequent) "ON" else "OFF"}",
                    primary = showHomeFrequent,
                    onClick = onToggleHomeFrequent
                )
                TvActionButton(
                    label = "Recently Watched: ${if (showHomeRecent) "ON" else "OFF"}",
                    primary = showHomeRecent,
                    onClick = onToggleHomeRecent
                )
                TvActionButton(
                    label = "Category Rows: ${if (showHomeCategories) "ON" else "OFF"}",
                    primary = showHomeCategories,
                    onClick = onToggleHomeCategories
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.focusGroup()) {
                latencyOptions.forEach { (value, label) ->
                    TvActionButton(
                        label = label,
                        primary = maxLatencyMs == value,
                        onClick = { onSelectMaxLatency(value) }
                    )
                }
            }
        }

        // Player Down 4-Step Control Settings
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Player Down-button controls (4 steps)",
                color = CinemaText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Step 1 is always Menu. Customize Step 2, and make Step 3 or Step 4 optional.",
                color = CinemaMuted,
                fontSize = 12.sp
            )

            Text(text = "Step 1: Menu (Fixed)", color = CinemaText, fontSize = 12.sp, fontWeight = FontWeight.Medium)

            Text(text = "Step 2:", color = CinemaMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.focusGroup()
            ) {
                step2Options.forEach { (value, label) ->
                    TvActionButton(
                        label = label,
                        primary = playerStep2Mode == value,
                        onClick = { onSelectPlayerStep2Mode(value) }
                    )
                }
            }

            Text(text = "Step 3 (optional):", color = CinemaMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.focusGroup()
            ) {
                optionalStepOptions.forEach { (value, label) ->
                    TvActionButton(
                        label = label,
                        primary = playerStep3Mode == value,
                        onClick = { onSelectPlayerStep3Mode(value) }
                    )
                }
            }

            Text(text = "Step 4 (optional):", color = CinemaMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.focusGroup()
            ) {
                optionalStepOptions.forEach { (value, label) ->
                    TvActionButton(
                        label = label,
                        primary = playerStep4Mode == value,
                        onClick = { onSelectPlayerStep4Mode(value) }
                    )
                }
            }
        }

        // Stream Error Auto-Skip Delay & Overlay Buttons
        val skipDelayOptions = listOf(0, 1, 2, 3, 5, 8, 10)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Stream error auto-skip",
                color = CinemaText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Choose how long to wait before skipping an unavailable channel, and which buttons appear on the transparent error card.",
                color = CinemaMuted,
                fontSize = 12.sp
            )
            Text(text = "Skip delay:", color = CinemaMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.focusGroup()
            ) {
                skipDelayOptions.forEach { sec ->
                    TvActionButton(
                        label = if (sec == 0) "Off" else "${sec}s",
                        primary = errorSkipSeconds == sec,
                        onClick = { onSelectErrorSkipSeconds(sec) }
                    )
                }
            }
            Text(text = "Overlay buttons:", color = CinemaMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.focusGroup()
            ) {
                TvActionButton(
                    label = if (showSkipNowButton) "\"Skip now\": On" else "\"Skip now\": Off",
                    primary = showSkipNowButton,
                    onClick = onToggleShowSkipNowButton
                )
                TvActionButton(
                    label = if (showStayHereButton) "\"Stay here\": On" else "\"Stay here\": Off",
                    primary = showStayHereButton,
                    onClick = onToggleShowStayHereButton
                )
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
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.focusGroup()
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

        // Optional Separate 2nd Profile
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = "Separate profile (optional)", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Create a 2nd profile with your own name and separate playlists, favorites, and watch lists. Hidden from the sidebar until created.",
                color = CinemaMuted,
                fontSize = 12.sp
            )
            if (!profile2Enabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvTextField(
                        value = newProfileName,
                        onValueChange = { newProfileName = it },
                        placeholder = "Profile name (e.g. Profile 2)",
                        modifier = Modifier.weight(1f)
                    )
                    TvActionButton(
                        label = "Create Profile",
                        primary = true,
                        accent = IncognitoAccent,
                        onClick = {
                            onCreateProfile2(newProfileName.trim().ifBlank { "Profile 2" })
                            newProfileName = ""
                        }
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = profile2Name, color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvActionButton(
                            label = "Open",
                            primary = true,
                            accent = IncognitoAccent,
                            onClick = onOpenProfile2
                        )
                        if (confirmDeleteProfile) {
                            TvActionButton(
                                label = "Confirm Delete",
                                primary = true,
                                accent = Color(0xFFDC2626),
                                onClick = {
                                    confirmDeleteProfile = false
                                    onDeleteProfile2()
                                }
                            )
                            TvActionButton(label = "Cancel", onClick = { confirmDeleteProfile = false })
                        } else {
                            TvActionButton(label = "Delete Profile", onClick = { confirmDeleteProfile = true })
                        }
                    }
                }
                Text(text = "Auto-delete if unused for:", color = CinemaMuted, fontSize = 11.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.focusGroup()
                ) {
                    autoDeleteOptions.forEach { (days, label) ->
                        TvActionButton(
                            label = label,
                            primary = profile2AutoDeleteDays == days,
                            accent = IncognitoAccent,
                            onClick = { onSetProfile2AutoDeleteDays(days) }
                        )
                    }
                }
            }
        }

        // Channel scan schedule
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val scanStatusText = if (lastScanAt > 0L) {
                val daysAgo = ((System.currentTimeMillis() - lastScanAt) / 86_400_000L).coerceAtLeast(0L)
                val agoText = if (daysAgo == 0L) "Today" else "${daysAgo}d ago"
                val extra = if (scanMode == "every_n_days") {
                    val leftMs = (lastScanAt + scanIntervalDays * 86_400_000L) - System.currentTimeMillis()
                    val leftDays = kotlin.math.ceil(leftMs.toDouble() / 86_400_000.0).toInt()
                    if (leftDays <= 0) " · Due on next launch" else " · Next scan in ${leftDays}d"
                } else ""
                "Last scanned: $agoText$extra"
            } else {
                "Not scanned yet"
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                    Text(text = "Channel scan schedule", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Choose when playlists verify live channels. $scanStatusText",
                        color = CinemaMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
                TvActionButton(
                    label = if (isScanning) "Scanning..." else "Re-scan now",
                    primary = true,
                    onClick = onRescanAll
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.focusGroup()
            ) {
                TvActionButton(
                    label = "First time only",
                    primary = scanMode == "first_time",
                    onClick = { onSelectScanMode("first_time") }
                )
                TvActionButton(
                    label = "Every launch",
                    primary = scanMode == "on_launch",
                    onClick = { onSelectScanMode("on_launch") }
                )
                TvActionButton(
                    label = "Every ${scanIntervalDays}d",
                    primary = scanMode == "every_n_days",
                    onClick = { onSelectScanMode("every_n_days") }
                )
            }

            if (scanMode == "every_n_days") {
                Text(text = "Choose interval (days):", color = CinemaMuted, fontSize = 11.sp)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.focusGroup()
                ) {
                    listOf(1, 2, 3, 7, 14, 30).forEach { d ->
                        TvActionButton(
                            label = "${d}d",
                            primary = scanIntervalDays == d,
                            onClick = { onSetScanIntervalDays(d) }
                        )
                    }
                    TvActionButton(
                        label = "-1d",
                        onClick = { onSetScanIntervalDays((scanIntervalDays - 1).coerceAtLeast(1)) }
                    )
                    TvActionButton(
                        label = "+1d",
                        onClick = { onSetScanIntervalDays((scanIntervalDays + 1).coerceAtMost(365)) }
                    )
                }
            }
        }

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
            Text(text = "Full screen: Left / Right switches channels across categories; Up does nothing.", color = CinemaMuted, fontSize = 12.sp)
            Text(text = "Down steps through your configured Menu, Step 2, Step 3, and Step 4 strips; Up steps back or hides.", color = CinemaMuted, fontSize = 12.sp)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(CinemaSurface)
                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(text = "About & Developer", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(text = "Credit: Shahidul Islam", color = CinemaMuted, fontSize = 12.sp)
            Text(text = "Contact: sirony15@gmail.com", color = CinemaText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
