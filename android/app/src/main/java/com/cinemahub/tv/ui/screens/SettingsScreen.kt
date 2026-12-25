package com.cinemahub.tv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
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
    playerControlsTimeoutSeconds: Int = 10,
    showHomeFavorites: Boolean,
    showHomeFrequent: Boolean,
    showHomeRecent: Boolean,
    showHomeCategories: Boolean,
    customBrandRowsEnabled: Boolean,
    brandGroups: List<CatalogData.BrandGroup>,
    disabledBrandGroups: Set<String>,
    errorSkipSeconds: Int,
    showSkipNowButton: Boolean,
    showStayHereButton: Boolean,
    availableLanguages: List<Pair<String, Int>>,
    selectedLanguages: Set<String>,
    otherLanguageBreakdown: List<Pair<String, Int>> = emptyList(),
    availableCategories: List<Pair<String, Int>> = emptyList(),
    disabledCategories: Set<String> = emptySet(),
    sidebarPinned: List<String> = emptyList(),
    sidebarBrandGroups: List<CatalogData.BrandGroup> = brandGroups,
    sidebarCategories: List<Pair<String, Int>> = availableCategories,
    playlistsCount: Int = 0,
    hiddenChannelsCount: Int,
    favoriteChannelsCount: Int = 0,
    backupStatusMsg: String? = null,
    backupErrorMsg: String? = null,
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
    onSelectPlayerControlsTimeoutSeconds: (Int) -> Unit = {},
    onToggleHomeFavorites: () -> Unit,
    onToggleHomeFrequent: () -> Unit,
    onToggleHomeRecent: () -> Unit,
    onToggleHomeCategories: () -> Unit,
    onToggleCustomBrandRows: () -> Unit,
    onToggleBrandGroup: (String) -> Unit,
    onEnableAllBrandGroups: () -> Unit,
    onSelectErrorSkipSeconds: (Int) -> Unit,
    onToggleShowSkipNowButton: () -> Unit,
    onToggleShowStayHereButton: () -> Unit,
    onToggleLanguage: (String) -> Unit,
    onClearLanguages: () -> Unit,
    onTurnAllLanguagesOff: () -> Unit = {},
    onToggleCategory: (String) -> Unit = {},
    onEnableAllCategories: () -> Unit = {},
    onDisableAllCategories: () -> Unit = {},
    onToggleSidebarPinned: (String) -> Unit = {},
    onClearSidebarPinned: () -> Unit = {},
    onRestoreAllHidden: () -> Unit,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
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
        "recent" to "Recent",
        "frequent" to "Most Frequent",
        "favorite" to "Favorites",
        "category" to "Category",
        "all" to "All Channels",
        "none" to "Off (Skip)"
    )
    fun stepLabel(value: String): String =
        (step2Options + optionalStepOptions).firstOrNull { it.first == value }?.second ?: "Off (Skip)"
    val skipDelayOptions = listOf(0, 1, 2, 3, 5, 8, 10)
    val controlsTimeoutOptions = listOf(5, 8, 10, 15, 20, 30, 45, 60)
    val allLangsFocus = remember { FocusRequester() }
    val profileActionFocus = remember { FocusRequester() }
    var pendingFocus by remember { mutableStateOf<FocusRequester?>(null) }
    var focusTick by remember { mutableStateOf(0) }

    LaunchedEffect(focusTick) {
        if (focusTick == 0) return@LaunchedEffect
        val target = pendingFocus
        pendingFocus = null
        kotlinx.coroutines.delay(70)
        if (target != null) runCatching { target.requestFocus() }
    }

    // No nested focusGroup() wrappers inside FlowRows so D-pad Up/Down moves naturally top-to-bottom.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 28.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "Settings",
                color = CinemaText,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Customize Home rows, custom brand shelves, player controls, error auto-skip, and playlist scanning.",
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Thumbnail Size option
        SettingCard {
            Text(text = "Thumbnail size", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Small shows 4 cards per row, Medium shows 3, and Large shows 2 big cards per row.",
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvActionButton(
                    label = "Small",
                    primary = thumbnailSize == "small",
                    compact = true,
                    onClick = { onSelectThumbnailSize("small") }
                )
                TvActionButton(
                    label = "Medium",
                    primary = thumbnailSize != "small" && thumbnailSize != "large",
                    compact = true,
                    onClick = { onSelectThumbnailSize("medium") }
                )
                TvActionButton(
                    label = "Large",
                    primary = thumbnailSize == "large",
                    compact = true,
                    onClick = { onSelectThumbnailSize("large") }
                )
            }
        }

        // Home screen rows ON/OFF
        SettingCard {
            Text(text = "Home screen rows", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Turn Home screen horizontal shelves on or off. Rows show up to 20 channels and load 10 more as you scroll right.",
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvActionButton(
                    label = "Favorites: ${if (showHomeFavorites) "ON" else "OFF"}",
                    primary = showHomeFavorites,
                    compact = true,
                    onClick = onToggleHomeFavorites
                )
                TvActionButton(
                    label = "Frequently Watched: ${if (showHomeFrequent) "ON" else "OFF"}",
                    primary = showHomeFrequent,
                    compact = true,
                    onClick = onToggleHomeFrequent
                )
                TvActionButton(
                    label = "Recently Watched: ${if (showHomeRecent) "ON" else "OFF"}",
                    primary = showHomeRecent,
                    compact = true,
                    onClick = onToggleHomeRecent
                )
                TvActionButton(
                    label = "Category Rows: ${if (showHomeCategories) "ON" else "OFF"}",
                    primary = showHomeCategories,
                    compact = true,
                    onClick = onToggleHomeCategories
                )
            }
        }

        // Custom brand categories (> 5 channels sharing the same leading name)
        SettingCard {
            Text(
                text = "Custom brand categories (> 5 channels)",
                color = CinemaText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Automatically groups channels with the same leading brand name (e.g. Sony Sab, Sony Mix, Colors HD) into their own Home shelf. Toggle individual brands on or off below.",
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvActionButton(
                    label = "Brand Rows: ${if (customBrandRowsEnabled) "ON" else "OFF"}",
                    primary = customBrandRowsEnabled,
                    compact = true,
                    onClick = onToggleCustomBrandRows
                )
                if (customBrandRowsEnabled && disabledBrandGroups.isNotEmpty()) {
                    TvActionButton(
                        label = "Turn All ON",
                        compact = true,
                        onClick = onEnableAllBrandGroups
                    )
                }
            }
            if (customBrandRowsEnabled) {
                if (brandGroups.isEmpty()) {
                    Text(
                        text = "Scan playlists first to detect brand groups with more than 5 matching channels.",
                        color = CinemaMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Text(
                        text = "Detected brands (${brandGroups.size}):",
                        color = CinemaMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        brandGroups.forEach { group ->
                            val enabled = !disabledBrandGroups.contains(group.key)
                            TvActionButton(
                                label = "${group.name} (${group.channels.size}): ${if (enabled) "ON" else "OFF"}",
                                primary = enabled,
                                compact = true,
                                onClick = { onToggleBrandGroup(group.key) }
                            )
                        }
                    }
                }
            }
        }

        // Max Latency filter option
        SettingCard {
            Text(text = "Channel latency filter", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Working channels are sorted fastest-first. Limit latency to keep only the best-responding streams on Home.",
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                latencyOptions.forEach { (value, label) ->
                    TvActionButton(
                        label = label,
                        primary = maxLatencyMs == value,
                        compact = true,
                        onClick = { onSelectMaxLatency(value) }
                    )
                }
            }
        }

        // Player Down 4-Step Control Settings
        SettingCard {
            Text(
                text = "Player Down-button controls (4 steps)",
                color = CinemaText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Step 1 is fixed to Menu. Choose Step 2, and optionally enable or skip Step 3 and Step 4.",
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
            val activeParts = mutableListOf("Menu", stepLabel(playerStep2Mode))
            if (playerStep3Mode != "none") activeParts.add(stepLabel(playerStep3Mode))
            if (playerStep4Mode != "none") activeParts.add(stepLabel(playerStep4Mode))
            val activeFlowText = activeParts.joinToString(" → ")
            Text(
                text = "Active order: $activeFlowText",
                color = Color(0xFFFFB4B8),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.fillMaxWidth()
            )
            Text(text = "Step 1: Menu (Fixed)", color = CinemaText, fontSize = 12.sp, fontWeight = FontWeight.Medium)

            Text(text = "Step 2: ${stepLabel(playerStep2Mode)}", color = CinemaMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                step2Options.forEach { (value, label) ->
                    TvActionButton(
                        label = label,
                        primary = playerStep2Mode == value,
                        compact = true,
                        onClick = { onSelectPlayerStep2Mode(value) }
                    )
                }
            }

            Text(text = "Step 3 (optional): ${stepLabel(playerStep3Mode)}", color = CinemaMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                optionalStepOptions.forEach { (value, label) ->
                    TvActionButton(
                        label = label,
                        primary = playerStep3Mode == value,
                        compact = true,
                        onClick = { onSelectPlayerStep3Mode(value) }
                    )
                }
            }

            Text(text = "Step 4 (optional): ${stepLabel(playerStep4Mode)}", color = CinemaMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                optionalStepOptions.forEach { (value, label) ->
                    TvActionButton(
                        label = label,
                        primary = playerStep4Mode == value,
                        compact = true,
                        onClick = { onSelectPlayerStep4Mode(value) }
                    )
                }
            }

            Text(
                text = "Controls active duration: ${playerControlsTimeoutSeconds}s",
                color = CinemaMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                controlsTimeoutOptions.forEach { sec ->
                    TvActionButton(
                        label = "${sec}s",
                        primary = playerControlsTimeoutSeconds == sec,
                        compact = true,
                        onClick = { onSelectPlayerControlsTimeoutSeconds(sec) }
                    )
                }
            }
        }

        // Stream Error Auto-Skip Delay & Overlay Buttons
        SettingCard {
            Text(
                text = "Stream error auto-skip",
                color = CinemaText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Choose how long to wait before skipping an unavailable channel, and which buttons appear on the transparent error card.",
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
            Text(text = "Skip delay:", color = CinemaMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                skipDelayOptions.forEach { sec ->
                    TvActionButton(
                        label = if (sec == 0) "Off" else "${sec}s",
                        primary = errorSkipSeconds == sec,
                        compact = true,
                        onClick = { onSelectErrorSkipSeconds(sec) }
                    )
                }
            }
            Text(text = "Overlay buttons:", color = CinemaMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvActionButton(
                    label = if (showSkipNowButton) "Skip now: ON" else "Skip now: OFF",
                    primary = showSkipNowButton,
                    compact = true,
                    onClick = onToggleShowSkipNowButton
                )
                TvActionButton(
                    label = if (showStayHereButton) "Stay here: ON" else "Stay here: OFF",
                    primary = showStayHereButton,
                    compact = true,
                    onClick = onToggleShowStayHereButton
                )
            }
        }

        // Dynamic Language Filter (fixed multi-column grid; counts reflect active Categories)
        SettingCard {
            val isAllLangs = selectedLanguages.contains(CatalogData.ALL_LANGUAGES_SENTINEL)
            val displaySelectedLangs = selectedLanguages.filterNot { it == CatalogData.ALL_LANGUAGES_SENTINEL }.sorted()
            val activeLangSummary = when {
                isAllLangs -> "All Languages"
                displaySelectedLangs.isEmpty() -> "None (All OFF)"
                else -> displaySelectedLangs.joinToString(", ")
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(text = "Languages", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "Active: $activeLangSummary · Default: Bangla, Hindi. Counts update based on enabled categories.",
                        color = CinemaMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvActionButton(
                        label = "All Languages",
                        primary = isAllLangs,
                        compact = true,
                        onClick = onClearLanguages,
                        modifier = Modifier.focusRequester(allLangsFocus)
                    )
                    TvActionButton(
                        label = "Turn All OFF",
                        compact = true,
                        translucent = selectedLanguages.isEmpty(),
                        onClick = onTurnAllLanguagesOff
                    )
                }
            }
            val languageOptions = if (availableLanguages.isEmpty()) {
                CatalogData.DEFAULT_SELECTED_LANGUAGES.sorted().map { it to 0 }
            } else {
                availableLanguages
            }
            if (availableLanguages.isEmpty()) {
                Text(
                    text = "Scan playlists to detect all channel languages. Your defaults are already selected below:",
                    color = CinemaMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            FixedSettingGrid(items = languageOptions) { (lang, count) ->
                val enabled = !isAllLangs && selectedLanguages.contains(lang)
                FixedSettingTile(
                    title = lang,
                    subtitle = if (availableLanguages.isNotEmpty()) "$count ch" else "Default",
                    statusText = if (enabled) "ON" else "OFF",
                    active = enabled,
                    onClick = { onToggleLanguage(lang) }
                )
            }
            if (otherLanguageBreakdown.isNotEmpty()) {
                val breakdownText = otherLanguageBreakdown.joinToString(", ") { "${it.first} (${it.second})" }
                Text(
                    text = "Inside Other: $breakdownText — turn any category on or off below.",
                    color = CinemaMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Categories & Small Areas filter (fixed multi-column grid; counts reflect active Languages)
        SettingCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Categories & areas (${availableCategories.size})",
                        color = CinemaText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Every playlist category and small area stays fixed in place. Counts update live when you change Languages above.",
                        color = CinemaMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (availableCategories.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TvActionButton(
                            label = if (disabledCategories.isNotEmpty()) "Turn All ON (${disabledCategories.size} off)" else "Turn All ON",
                            compact = true,
                            translucent = disabledCategories.isEmpty(),
                            onClick = onEnableAllCategories
                        )
                        TvActionButton(
                            label = "Turn All OFF",
                            compact = true,
                            onClick = onDisableAllCategories
                        )
                    }
                }
            }
            if (availableCategories.isEmpty()) {
                Text(
                    text = "Scan playlists to detect all categories and regional areas.",
                    color = CinemaMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                FixedSettingGrid(items = availableCategories) { (catName, count) ->
                    val key = catName.trim().lowercase().ifBlank { "other" }
                    val enabled = !disabledCategories.contains(key)
                    FixedSettingTile(
                        title = catName,
                        subtitle = "$count ch",
                        statusText = if (enabled) "ON" else "OFF",
                        active = enabled,
                        onClick = { onToggleCategory(catName) }
                    )
                }
            }
        }

        // Sidebar Brand & Category Shortcuts (fixed multi-column grid + live available counts)
        SettingCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "Sidebar brand & category shortcuts (${sidebarPinned.size} pinned)",
                        color = CinemaText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Choose which brands or categories appear in the left sidebar. Up to 5 show directly; extra items move inside \"More\". Counts reflect available filtered channels.",
                        color = CinemaMuted,
                        fontSize = 12.sp,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (sidebarBrandGroups.isNotEmpty() || sidebarCategories.isNotEmpty()) {
                    TvActionButton(
                        label = "Clear all (${sidebarPinned.size})",
                        compact = true,
                        translucent = sidebarPinned.isEmpty(),
                        onClick = onClearSidebarPinned
                    )
                }
            }
            if (sidebarBrandGroups.isEmpty() && sidebarCategories.isEmpty()) {
                Text(
                    text = "Scan playlists first to pick brands and categories for your sidebar.",
                    color = CinemaMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                if (sidebarBrandGroups.isNotEmpty()) {
                    Text(
                        text = "Brands (${sidebarBrandGroups.size}):",
                        color = CinemaMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FixedSettingGrid(items = sidebarBrandGroups) { group ->
                        val token = "brand:${group.key}"
                        val pinned = sidebarPinned.contains(token)
                        FixedSettingTile(
                            title = group.name,
                            subtitle = "${group.channels.size} ch",
                            statusText = if (pinned) "PINNED" else "PIN",
                            active = pinned,
                            onClick = { onToggleSidebarPinned(token) }
                        )
                    }
                }
                if (sidebarCategories.isNotEmpty()) {
                    Text(
                        text = "Categories (${sidebarCategories.size}):",
                        color = CinemaMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    FixedSettingGrid(items = sidebarCategories) { (catName, count) ->
                        val key = catName.trim().lowercase().ifBlank { "other" }
                        val token = "cat:$key"
                        val pinned = sidebarPinned.contains(token)
                        FixedSettingTile(
                            title = catName,
                            subtitle = "$count ch",
                            statusText = if (pinned) "PINNED" else "PIN",
                            active = pinned,
                            onClick = { onToggleSidebarPinned(token) }
                        )
                    }
                }
            }
        }

        if (hiddenChannelsCount > 0) {
            SettingRowCard(
                title = "Hidden channels",
                subtitle = "$hiddenChannelsCount channel(s) hidden from Home, Search, Favorites, and watch lists.",
                actionLabel = "Restore All",
                onAction = {
                    onRestoreAllHidden()
                    pendingFocus = allLangsFocus
                    focusTick++
                }
            )
        }

        // Optional Separate 2nd Profile
        SettingCard {
            Text(text = "Separate profile (optional)", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Create a 2nd profile with your own name and separate playlists, favorites, and watch lists. Hidden from the sidebar until created.",
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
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
                        compact = true,
                        accent = IncognitoAccent,
                        onClick = {
                            onCreateProfile2(newProfileName.trim().ifBlank { "Profile 2" })
                            newProfileName = ""
                            pendingFocus = profileActionFocus
                            focusTick++
                        },
                        modifier = Modifier.focusRequester(profileActionFocus)
                    )
                }
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvActionButton(
                        label = "Open $profile2Name",
                        primary = true,
                        compact = true,
                        accent = IncognitoAccent,
                        onClick = onOpenProfile2,
                        modifier = Modifier.focusRequester(profileActionFocus)
                    )
                    if (confirmDeleteProfile) {
                        TvActionButton(
                            label = "Confirm Delete",
                            primary = true,
                            compact = true,
                            accent = Color(0xFFDC2626),
                            onClick = {
                                confirmDeleteProfile = false
                                onDeleteProfile2()
                                pendingFocus = profileActionFocus
                                focusTick++
                            }
                        )
                        TvActionButton(
                            label = "Cancel",
                            compact = true,
                            onClick = {
                                confirmDeleteProfile = false
                                pendingFocus = profileActionFocus
                                focusTick++
                            }
                        )
                    } else {
                        TvActionButton(label = "Delete Profile", compact = true, onClick = { confirmDeleteProfile = true })
                    }
                }
                Text(text = "Auto-delete if unused for:", color = CinemaMuted, fontSize = 11.sp)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    autoDeleteOptions.forEach { (days, label) ->
                        TvActionButton(
                            label = label,
                            primary = profile2AutoDeleteDays == days,
                            compact = true,
                            accent = IncognitoAccent,
                            onClick = { onSetProfile2AutoDeleteDays(days) }
                        )
                    }
                }
            }
        }

        // Channel scan schedule
        SettingCard {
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

            Text(text = "Channel scan schedule", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Choose when playlists verify live channels. $scanStatusText",
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvActionButton(
                    label = if (isScanning) "Scanning..." else "Re-scan now",
                    primary = true,
                    compact = true,
                    onClick = onRescanAll
                )
                TvActionButton(
                    label = "First time only",
                    primary = scanMode == "first_time",
                    compact = true,
                    onClick = { onSelectScanMode("first_time") }
                )
                TvActionButton(
                    label = "Every launch",
                    primary = scanMode == "on_launch",
                    compact = true,
                    onClick = { onSelectScanMode("on_launch") }
                )
                TvActionButton(
                    label = "Every ${scanIntervalDays}d",
                    primary = scanMode == "every_n_days",
                    compact = true,
                    onClick = { onSelectScanMode("every_n_days") }
                )
            }

            if (scanMode == "every_n_days") {
                Text(text = "Choose interval (days):", color = CinemaMuted, fontSize = 11.sp)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1, 2, 3, 7, 14, 30).forEach { d ->
                        TvActionButton(
                            label = "${d}d",
                            primary = scanIntervalDays == d,
                            compact = true,
                            onClick = { onSetScanIntervalDays(d) }
                        )
                    }
                    TvActionButton(
                        label = "-1d",
                        compact = true,
                        onClick = { onSetScanIntervalDays((scanIntervalDays - 1).coerceAtLeast(1)) }
                    )
                    TvActionButton(
                        label = "+1d",
                        compact = true,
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

        SettingCard {
            val extraProfileText = if (profile2Enabled) ", and $profile2Name data" else ""
            Text(
                text = "Backup & Restore Data",
                color = CinemaText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Export playlists ($playlistsCount), channels, favorites ($favoriteChannelsCount), hidden ($hiddenChannelsCount), settings$extraProfileText into one file (`iptv-data-backup-...`) so you can restore everything anytime.",
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth()
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvActionButton(
                    label = "Export Data ($playlistsCount pl · $favoriteChannelsCount fav)",
                    primary = true,
                    compact = true,
                    onClick = onExportBackup
                )
                TvActionButton(
                    label = "Import Data",
                    compact = true,
                    onClick = onImportBackup
                )
            }
            if (!backupStatusMsg.isNullOrBlank()) {
                Text(
                    text = backupStatusMsg,
                    color = Color(0xFF4ADE80),
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (!backupErrorMsg.isNullOrBlank()) {
                Text(
                    text = backupErrorMsg,
                    color = Color(0xFFFCA5A5),
                    fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        SettingRowCard(
            title = "Restore default 3 playlists",
            subtitle = "Resets to BDIX IPTV, Mrgify BDIX IPTV, and Rokon IPTV and rescans.",
            actionLabel = "Reset Defaults",
            onAction = onResetDefaultPlaylists
        )

        SettingCard {
            Text(text = "Google TV Remote & Voice Tips", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(text = "Press Left to expand the navigation rail; press Right or Back to collapse it.", color = CinemaMuted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
            Text(text = "Search uses your TV's default on-screen keyboard and Google TV voice search.", color = CinemaMuted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
            Text(text = "Full screen: Left / Right switches channels in your active list; Down steps through Menu, Step 2, Step 3, and Step 4.", color = CinemaMuted, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
        }

        SettingCard {
            Text(text = "About & Developer", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(text = "Credit: Shahidul Islam", color = CinemaMuted, fontSize = 12.sp)
            Text(text = "Contact: sirony15@gmail.com", color = CinemaText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun SettingCard(
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CinemaSurface)
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(10.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        content()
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
            .clip(RoundedCornerShape(10.dp))
            .background(CinemaSurface)
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(10.dp))
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 14.dp)) {
            Text(text = title, color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = subtitle,
                color = CinemaMuted,
                fontSize = 12.sp,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
            )
        }
        TvActionButton(label = actionLabel, primary = primary, compact = true, onClick = onAction)
    }
}

@Composable
private fun <T> FixedSettingGrid(
    items: List<T>,
    content: @Composable (T) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val cols = when {
            maxWidth >= 980.dp -> 4
            maxWidth >= 560.dp -> 3
            else -> 2
        }
        val rows = items.chunked(cols)
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { item ->
                        Box(modifier = Modifier.weight(1f)) {
                            content(item)
                        }
                    }
                    repeat(cols - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun FixedSettingTile(
    title: String,
    subtitle: String,
    statusText: String,
    active: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.02f else 1f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "grid_tile_scale"
    )
    val bg by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF1F1F1)
            active -> Color(0xFF271619)
            else -> Color(0xFF1C1C23)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "grid_tile_bg"
    )
    val titleColor by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFF0F0F0F)
            active -> Color.White
            else -> Color(0xFFD6D6E2)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "grid_tile_fg"
    )
    val subColor by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFF3F3F46)
            active -> Color.White.copy(alpha = 0.80f)
            else -> Color(0xFF9E9EAA)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "grid_tile_sub"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            focused -> Color.White
            active -> CinemaRed.copy(alpha = 0.72f)
            else -> Color.White.copy(alpha = 0.10f)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "grid_tile_border"
    )
    val badgeBg = when {
        focused -> Color(0xFF111116)
        active -> CinemaRed
        else -> Color(0xFF2C2C36)
    }
    val badgeFg = when {
        focused || active -> Color.White
        else -> Color(0xFF9E9EAA)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = subColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .width(64.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(badgeBg)
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = statusText,
                color = badgeFg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}
