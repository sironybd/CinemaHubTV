package com.cinemahub.tv.ui.screens

import android.app.Activity
import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.cinemahub.tv.R
import com.cinemahub.tv.data.BackupFolderOption
import com.cinemahub.tv.data.BackupStorage
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.ChannelStatus
import com.cinemahub.tv.data.CrashDiagnostics
import com.cinemahub.tv.data.CrashReport
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.data.MediaServerClient
import com.cinemahub.tv.data.NavSection
import com.cinemahub.tv.data.PlaylistScope
import com.cinemahub.tv.data.PreferencesRepository
import com.cinemahub.tv.ui.theme.CinemaBlack
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRail
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun rememberDerivedCatalogs(state: CinemaHubUiState): DerivedCatalogs {
    val std = state.std
    val inc = state.inc

    val hiddenStreamUrls = remember(std.channels, std.hiddenIds, std.hiddenSnapshots) {
        buildHiddenStreamUrlSet(std.channels, std.hiddenIds, std.hiddenSnapshots)
    }
    val visibleStandardChannels = remember(std.channels, std.hiddenIds, hiddenStreamUrls) {
        std.channels.filterNot {
            std.hiddenIds.contains(it.id) || hiddenStreamUrls.contains(CatalogData.normalizeStreamUrl(it.streamUrl))
        }
    }
    val allWorkingUnfiltered = remember(visibleStandardChannels) {
        visibleStandardChannels
            .filter { it.status == ChannelStatus.WORKING }
            .sortedBy { it.latencyMs ?: 99999L }
    }
    val catalogPoolForSettings = remember(allWorkingUnfiltered, visibleStandardChannels) {
        allWorkingUnfiltered.ifEmpty { visibleStandardChannels }
    }
    val baseLanguages = remember(catalogPoolForSettings) {
        CatalogData.getAvailableLanguages(catalogPoolForSettings)
    }
    val baseCategories = remember(catalogPoolForSettings) {
        CatalogData.getAvailableCategories(catalogPoolForSettings)
    }
    val categoryFilteredCatalog = remember(catalogPoolForSettings, state.disabledCategories) {
        catalogPoolForSettings.filter { channelMatchesCat(it, state.disabledCategories) }
    }
    val availableLanguages = remember(baseLanguages, categoryFilteredCatalog) {
        val counts = HashMap<String, Int>()
        for (ch in categoryFilteredCatalog) {
            val lang = CatalogData.inferChannelLanguage(ch)
            counts[lang] = (counts[lang] ?: 0) + 1
        }
        baseLanguages.map { (name, _) -> name to (counts[name] ?: 0) }
    }
    val languageFilteredCatalog = remember(catalogPoolForSettings, state.selectedLanguages) {
        catalogPoolForSettings.filter { channelMatchesLang(it, state.selectedLanguages) }
    }
    val availableCategories = remember(baseCategories, languageFilteredCatalog) {
        val counts = HashMap<String, Int>()
        for (ch in languageFilteredCatalog) {
            val key = ch.category.trim().lowercase().ifBlank { "other" }
            counts[key] = (counts[key] ?: 0) + 1
        }
        baseCategories.map { (name, _) ->
            val key = name.trim().lowercase().ifBlank { "other" }
            name to (counts[key] ?: 0)
        }
    }
    val otherLanguageBreakdown = remember(categoryFilteredCatalog) {
        val otherOnly = categoryFilteredCatalog.filter { CatalogData.inferChannelLanguage(it) == "Other" }
        CatalogData.getAvailableCategories(otherOnly).take(6)
    }
    val langFilteredWorking = remember(allWorkingUnfiltered, state.selectedLanguages) {
        allWorkingUnfiltered.filter { channelMatchesLang(it, state.selectedLanguages) }
    }
    val filteredByLanguageCount = (allWorkingUnfiltered.size - langFilteredWorking.size).coerceAtLeast(0)
    val workingChannels = remember(langFilteredWorking, state.disabledCategories) {
        langFilteredWorking.filter { channelMatchesCat(it, state.disabledCategories) }
    }
    val latencyFilteredWorking = remember(workingChannels, state.maxLatencyMs) {
        if (state.maxLatencyMs <= 0) workingChannels
        else workingChannels.filter { it.latencyMs == null || it.latencyMs <= state.maxLatencyMs }
    }
    val filteredByLatencyCount = (workingChannels.size - latencyFilteredWorking.size).coerceAtLeast(0)
    val detectedBrandGroups = remember(latencyFilteredWorking) {
        CatalogData.detectBrandGroups(latencyFilteredWorking)
    }
    val activeBrandGroups = remember(detectedBrandGroups, state.customBrandRowsEnabled, state.disabledBrandGroups) {
        if (!state.customBrandRowsEnabled) emptyList()
        else detectedBrandGroups.filterNot { state.disabledBrandGroups.contains(it.key.lowercase()) }
    }
    val settingsBrandGroups = remember(catalogPoolForSettings) {
        CatalogData.detectBrandGroups(catalogPoolForSettings)
    }
    val sidebarBrandGroups = remember(settingsBrandGroups, latencyFilteredWorking) {
        val byBrand = HashMap<String, MutableList<IptvChannel>>()
        for (ch in latencyFilteredWorking) {
            val key = CatalogData.extractBrandKey(ch.name)?.lowercase() ?: continue
            byBrand.getOrPut(key) { ArrayList() }.add(ch)
        }
        settingsBrandGroups.map { g ->
            CatalogData.BrandGroup(
                key = g.key,
                name = g.name,
                channels = byBrand[g.key.lowercase()] ?: emptyList()
            )
        }
    }
    val sidebarCategories = remember(availableCategories, latencyFilteredWorking) {
        val counts = HashMap<String, Int>()
        for (ch in latencyFilteredWorking) {
            val key = ch.category.trim().lowercase().ifBlank { "other" }
            counts[key] = (counts[key] ?: 0) + 1
        }
        availableCategories.map { (name, _) ->
            val key = name.trim().lowercase().ifBlank { "other" }
            name to (counts[key] ?: 0)
        }
    }
    val pinnedSidebarItems = remember(state.sidebarPinned, detectedBrandGroups, settingsBrandGroups, baseCategories) {
        buildPinnedSidebarItems(state.sidebarPinned, detectedBrandGroups, settingsBrandGroups, baseCategories)
    }
    val offlineCount = (visibleStandardChannels.size - allWorkingUnfiltered.size).coerceAtLeast(0)
    val hiddenChannels = remember(std.channels, std.hiddenIds, std.hiddenSnapshots, hiddenStreamUrls) {
        buildHiddenChannelList(std.channels, std.hiddenIds, std.hiddenSnapshots, hiddenStreamUrls)
    }
    val favoriteChannels = remember(visibleStandardChannels, std.favoriteIds, std.favoriteSnapshots, std.hiddenIds, hiddenStreamUrls) {
        buildFavoriteChannelList(visibleStandardChannels, std.favoriteIds, std.favoriteSnapshots, std.hiddenIds, hiddenStreamUrls)
    }
    val workingById = remember(workingChannels) { workingChannels.associateBy { it.id } }
    val recentWorking = remember(workingById, std.recentIds) {
        std.recentIds.distinct().mapNotNull { workingById[it] }
    }
    val frequentWorking = remember(workingById, std.watchCounts) {
        std.watchCounts.entries
            .filter { it.value > 0 && workingById.containsKey(it.key) }
            .sortedByDescending { it.value }
            .mapNotNull { workingById[it.key] }
            .distinctBy { it.id }
    }

    val incHiddenStreamUrls = remember(inc.channels, inc.hiddenIds, inc.hiddenSnapshots) {
        buildHiddenStreamUrlSet(inc.channels, inc.hiddenIds, inc.hiddenSnapshots)
    }
    val incVisibleChannels = remember(inc.channels, inc.hiddenIds, incHiddenStreamUrls) {
        inc.channels.filterNot {
            inc.hiddenIds.contains(it.id) || incHiddenStreamUrls.contains(CatalogData.normalizeStreamUrl(it.streamUrl))
        }
    }
    val incWorkingChannels = remember(incVisibleChannels) {
        // Keep playlist/category order identical to Main Profile for seamless switching parity
        incVisibleChannels.filter { it.status == ChannelStatus.WORKING }
    }
    val incDetectedBrandGroups = remember(incWorkingChannels) {
        CatalogData.detectBrandGroups(incWorkingChannels)
    }
    val incHiddenChannels = remember(inc.channels, inc.hiddenIds, inc.hiddenSnapshots, incHiddenStreamUrls) {
        buildHiddenChannelList(inc.channels, inc.hiddenIds, inc.hiddenSnapshots, incHiddenStreamUrls)
    }
    val incFavoriteChannels = remember(incVisibleChannels, inc.favoriteIds, inc.favoriteSnapshots, inc.hiddenIds, incHiddenStreamUrls) {
        buildFavoriteChannelList(incVisibleChannels, inc.favoriteIds, inc.favoriteSnapshots, inc.hiddenIds, incHiddenStreamUrls)
    }
    val enabledStdPlaylistIds = remember(std.playlists) {
        std.playlists.filter { it.enabled }.mapTo(HashSet()) { it.id }
    }
    val enabledStdTotalCount = remember(visibleStandardChannels, enabledStdPlaylistIds) {
        visibleStandardChannels.count { enabledStdPlaylistIds.contains(it.playlistId) }
    }
    val untestedStdCount = remember(visibleStandardChannels, enabledStdPlaylistIds) {
        visibleStandardChannels.count {
            enabledStdPlaylistIds.contains(it.playlistId) && it.status == ChannelStatus.UNTESTED
        }
    }
    val enabledIncPlaylistIds = remember(inc.playlists) {
        inc.playlists.filter { it.enabled }.mapTo(HashSet()) { it.id }
    }
    val enabledIncTotalCount = remember(incVisibleChannels, enabledIncPlaylistIds) {
        incVisibleChannels.count { enabledIncPlaylistIds.contains(it.playlistId) }
    }
    val untestedIncCount = remember(incVisibleChannels, enabledIncPlaylistIds) {
        incVisibleChannels.count {
            enabledIncPlaylistIds.contains(it.playlistId) && it.status == ChannelStatus.UNTESTED
        }
    }

    return DerivedCatalogs(
        visibleStandardChannels = visibleStandardChannels,
        baseCategories = baseCategories,
        availableLanguages = availableLanguages,
        availableCategories = availableCategories,
        otherLanguageBreakdown = otherLanguageBreakdown,
        workingChannels = workingChannels,
        latencyFilteredWorking = latencyFilteredWorking,
        filteredByLanguageCount = filteredByLanguageCount,
        filteredByLatencyCount = filteredByLatencyCount,
        detectedBrandGroups = detectedBrandGroups,
        activeBrandGroups = activeBrandGroups,
        sidebarBrandGroups = sidebarBrandGroups,
        sidebarCategories = sidebarCategories,
        pinnedSidebarItems = pinnedSidebarItems,
        offlineCount = offlineCount,
        hiddenChannels = hiddenChannels,
        favoriteChannels = favoriteChannels,
        recentWorking = recentWorking,
        frequentWorking = frequentWorking,
        incVisibleChannels = incVisibleChannels,
        incWorkingChannels = incWorkingChannels,
        incDetectedBrandGroups = incDetectedBrandGroups,
        incHiddenChannels = incHiddenChannels,
        incFavoriteChannels = incFavoriteChannels,
        enabledStdTotalCount = enabledStdTotalCount,
        untestedStdCount = untestedStdCount,
        enabledIncTotalCount = enabledIncTotalCount,
        untestedIncCount = untestedIncCount
    )
}

private data class DerivedCatalogs(
    val visibleStandardChannels: List<IptvChannel>,
    val baseCategories: List<Pair<String, Int>>,
    val availableLanguages: List<Pair<String, Int>>,
    val availableCategories: List<Pair<String, Int>>,
    val otherLanguageBreakdown: List<Pair<String, Int>>,
    val workingChannels: List<IptvChannel>,
    val latencyFilteredWorking: List<IptvChannel>,
    val filteredByLanguageCount: Int,
    val filteredByLatencyCount: Int,
    val detectedBrandGroups: List<CatalogData.BrandGroup>,
    val activeBrandGroups: List<CatalogData.BrandGroup>,
    val sidebarBrandGroups: List<CatalogData.BrandGroup>,
    val sidebarCategories: List<Pair<String, Int>>,
    val pinnedSidebarItems: List<Triple<String, String, String>>,
    val offlineCount: Int,
    val hiddenChannels: List<IptvChannel>,
    val favoriteChannels: List<IptvChannel>,
    val recentWorking: List<IptvChannel>,
    val frequentWorking: List<IptvChannel>,
    val incVisibleChannels: List<IptvChannel>,
    val incWorkingChannels: List<IptvChannel>,
    val incDetectedBrandGroups: List<CatalogData.BrandGroup>,
    val incHiddenChannels: List<IptvChannel>,
    val incFavoriteChannels: List<IptvChannel>,
    val enabledStdTotalCount: Int,
    val untestedStdCount: Int,
    val enabledIncTotalCount: Int,
    val untestedIncCount: Int
)

@Composable
fun CinemaHubApp(
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    initialCrashReport: CrashReport? = null,
    onClearCrashReport: () -> Unit = {},
    onVoiceSearch: ((String) -> Unit) -> Unit,
    onPickPlaylistFile: ((List<Pair<String, String>>) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val state = remember { CinemaHubUiState(initialCrashReport) }
    val sidebarRequesters = remember { HashMap<String, FocusRequester>() }
    val sidebarScrollState = rememberScrollState()

    LaunchedEffect(state.backExitPromptAt) {
        if (state.backExitPromptAt > 0L) {
            delay(2500)
            state.backExitPromptAt = 0L
        }
    }

    LaunchedEffect(Unit) {
        runProgressiveAppBoot(state, scope, prefsRepo, serverClient, context)
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            state.nowTick = System.currentTimeMillis()
            if (state.profile2Enabled &&
                state.profile2AutoDeleteDays > 0 &&
                state.profile2LastUsedAt > 0L &&
                (state.nowTick - state.profile2LastUsedAt) >= state.profile2AutoDeleteDays * 86_400_000L
            ) {
                deleteProfile2Data(state, scope, prefsRepo)
            }
        }
    }

    LaunchedEffect(state.nav) {
        state.sidebarFocusGuard = false
        state.sidebarFocusArmed = false
        state.sidebarExpanded = false
        state.sidebarMoreOpen = false
        CrashDiagnostics.recordAction("Nav=${state.nav.name}")
    }

    LaunchedEffect(state.activeWatch) {
        if (state.activeWatch == null) {
            state.sidebarFocusGuard = false
            state.sidebarFocusArmed = false
            state.sidebarExpanded = false
            state.sidebarMoreOpen = false
            state.contentEntryFocusTick++
            CrashDiagnostics.recordAction("Home/Menu active")
            state.latestCrashReport = CrashDiagnostics.loadLatestReport(context.filesDir)
        } else {
            CrashDiagnostics.recordAction("Watch=${state.activeWatch?.first?.name}")
        }
    }

    val derived = rememberDerivedCatalogs(state)
    val watchTarget = state.activeWatch
    if (watchTarget != null) {
        CinemaHubPlayerRoute(
            watchTarget = watchTarget,
            state = state,
            derived = derived,
            scope = scope,
            prefsRepo = prefsRepo
        )
        return
    }

    fun exitSidebarToContent(waitForLayout: Boolean, ensureContentFocus: Boolean = false) {
        state.sidebarMoreOpen = false
        state.sidebarExpanded = false
        state.sidebarFocusArmed = false
        if (ensureContentFocus) state.contentEntryFocusTick++
        if (waitForLayout) {
            scope.launch {
                withFrameNanos { }
                withFrameNanos { }
                val moved = runCatching { focusManager.moveFocus(FocusDirection.Right) }.getOrDefault(false)
                if (!moved && ensureContentFocus) state.contentEntryFocusTick++
            }
        } else {
            val moved = runCatching { focusManager.moveFocus(FocusDirection.Right) }.getOrDefault(false)
            if (!moved) {
                scope.launch {
                    withFrameNanos { }
                    val retryMoved = runCatching { focusManager.moveFocus(FocusDirection.Right) }.getOrDefault(false)
                    if (!retryMoved) state.contentEntryFocusTick++
                }
            }
        }
    }

    fun activeSidebarNavKey(): String = when {
        state.nav == NavSection.HOME && state.activeSidebarFilter != null ->
            "pin:${state.activeSidebarFilter!!.first}:${state.activeSidebarFilter!!.second}"
        state.nav == NavSection.HOME -> "nav:home"
        state.nav == NavSection.FAVORITES -> "nav:favorites"
        state.nav == NavSection.PLAYLISTS -> "nav:playlists"
        state.nav == NavSection.SEARCH -> "nav:search"
        state.nav == NavSection.INCOGNITO -> "nav:profile2"
        state.nav == NavSection.SETTINGS -> "nav:settings"
        else -> "nav:home"
    }

    fun openSidebar() {
        if (state.sidebarFocusGuard) return
        val targetKey = activeSidebarNavKey()
        state.focusedSidebarKey = targetKey
        state.sidebarFocusArmed = true
        state.sidebarExpanded = true
        scope.launch {
            withFrameNanos { }
            val ok = runCatching { sidebarRequesters[targetKey]?.requestFocus() }.getOrNull() != null
            if (!ok) runCatching { sidebarRequesters["nav:home"]?.requestFocus() }
        }
    }

    BackHandler(enabled = state.activeWatch == null && !state.sidebarFocusGuard) {
        when {
            state.sidebarExpanded -> {
                if (state.sidebarMoreOpen) state.sidebarMoreOpen = false
                else exitSidebarToContent(waitForLayout = false)
            }
            state.nav == NavSection.HOME && state.activeSidebarFilter != null -> state.activeSidebarFilter = null
            state.nav == NavSection.HOME && state.searchQuery.isNotBlank() -> state.searchQuery = ""
            state.nav != NavSection.HOME -> {
                state.nav = NavSection.HOME
                state.contentEntryFocusTick++
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - state.backExitPromptAt <= 2500L) {
                    state.backExitPromptAt = 0L
                    (context as? Activity)?.finish()
                } else {
                    state.backExitPromptAt = now
                }
            }
        }
    }

    val inIncognito = state.nav == NavSection.INCOGNITO
    val collapsedRailWidth = 64.dp
    val railWidth by animateDpAsState(
        targetValue = if (state.sidebarExpanded) 220.dp else collapsedRailWidth,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "rail_width"
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (state.sidebarExpanded) 0.56f else 0f,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "rail_scrim"
    )

    LaunchedEffect(state.sidebarExpanded) {
        if (!state.sidebarExpanded) state.sidebarMoreOpen = false
    }

    val sidebarEntries = remember(derived.pinnedSidebarItems, state.sidebarMoreOpen, state.sidebarExpanded, state.profile2Enabled) {
        buildList {
            add("nav:home")
            add("nav:favorites")
            add("nav:playlists")
            add("nav:search")
            derived.pinnedSidebarItems.take(5).forEach { (type, key, _) -> add("pin:$type:$key") }
            if (derived.pinnedSidebarItems.size > 5) {
                add("action:more")
                if (state.sidebarExpanded && state.sidebarMoreOpen) {
                    derived.pinnedSidebarItems.drop(5).forEach { (type, key, _) -> add("pin:$type:$key") }
                }
            }
            if (state.profile2Enabled) add("nav:profile2")
            add("nav:settings")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (inIncognito) IncognitoCanvas else CinemaBlack)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = collapsedRailWidth)
                .clipToBounds()
                .focusGroup()
                .onKeyEvent { keyEvent ->
                    val native = keyEvent.nativeKeyEvent
                    if (native.action == KeyEvent.ACTION_DOWN &&
                        native.keyCode == KeyEvent.KEYCODE_DPAD_LEFT &&
                        !state.sidebarExpanded &&
                        !state.sidebarFocusGuard
                    ) {
                        val movedInsideContent = runCatching { focusManager.moveFocus(FocusDirection.Left) }.getOrDefault(false)
                        if (!movedInsideContent) openSidebar()
                        true
                    } else {
                        false
                    }
                }
        ) {
            CinemaHubNavHost(
                state = state,
                derived = derived,
                scope = scope,
                context = context,
                prefsRepo = prefsRepo,
                serverClient = serverClient,
                onClearCrashReport = onClearCrashReport,
                onVoiceSearch = onVoiceSearch,
                onPickPlaylistFile = onPickPlaylistFile
            )
        }

        if (scrimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = collapsedRailWidth)
                    .zIndex(10f)
                    .focusProperties { canFocus = false }
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(enabled = state.sidebarExpanded) {
                        exitSidebarToContent(waitForLayout = false)
                    }
            )
        }

        SidebarRailOverlay(
            nav = state.nav,
            inIncognito = inIncognito,
            activeSidebarFilter = state.activeSidebarFilter,
            pinnedSidebarItems = derived.pinnedSidebarItems,
            profile2Enabled = state.profile2Enabled,
            profile2Name = state.profile2Name,
            railWidth = railWidth,
            sidebarExpanded = state.sidebarExpanded,
            sidebarMoreOpen = state.sidebarMoreOpen,
            sidebarFocusGuard = state.sidebarFocusGuard,
            sidebarFocusArmed = state.sidebarFocusArmed,
            lastScanEndedAt = state.lastScanEndedAt,
            focusedSidebarKey = state.focusedSidebarKey,
            sidebarEntries = sidebarEntries,
            sidebarRequesters = sidebarRequesters,
            sidebarScrollState = sidebarScrollState,
            onFocusedKeyChange = { state.focusedSidebarKey = it },
            onSidebarExpandedChange = { state.sidebarExpanded = it },
            onSidebarMoreOpenChange = { state.sidebarMoreOpen = it },
            onSidebarFocusArmedChange = { state.sidebarFocusArmed = it },
            onOpenSidebar = { openSidebar() },
            onExitSidebarToContent = { wait, ensure -> exitSidebarToContent(waitForLayout = wait, ensureContentFocus = ensure) },
            onSelectNav = { target ->
                if (target == NavSection.HOME) state.activeSidebarFilter = null
                if (target == NavSection.INCOGNITO) touchProfile2LastUsed(state, scope, prefsRepo)
                state.nav = target
                exitSidebarToContent(waitForLayout = true, ensureContentFocus = true)
            },
            onSelectShortcut = { type, key, label ->
                state.activeSidebarFilter = Triple(type, key, label)
                state.nav = NavSection.HOME
                exitSidebarToContent(waitForLayout = true, ensureContentFocus = true)
            },
            modifier = Modifier.align(Alignment.CenterStart)
        )

        CinemaHubDialogsHost(
            state = state,
            derived = derived,
            scope = scope,
            context = context,
            prefsRepo = prefsRepo,
            onClearCrashReport = onClearCrashReport,
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Composable
private fun CinemaHubPlayerRoute(
    watchTarget: Pair<IptvChannel, PlaylistScope>,
    state: CinemaHubUiState,
    derived: DerivedCatalogs,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository
) {
    val (ch, wScope) = watchTarget
    val target = state.scopeState(wScope)
    val queue = if (wScope == PlaylistScope.INCOGNITO) {
        val base = derived.incWorkingChannels.ifEmpty { derived.incVisibleChannels }
        if (base.any { it.id == ch.id }) base else listOf(ch) + base
    } else {
        val base = derived.latencyFilteredWorking.ifEmpty { derived.workingChannels.ifEmpty { derived.visibleStandardChannels } }
        if (base.any { it.id == ch.id }) base else listOf(ch) + base
    }
    IptvPlayerScreen(
        initialChannel = ch,
        queue = queue,
        brandGroups = if (wScope == PlaylistScope.INCOGNITO) derived.incDetectedBrandGroups else derived.activeBrandGroups,
        recentIds = target.recentIds,
        watchCounts = target.watchCounts,
        favoriteIds = target.favoriteIds,
        step2Mode = state.playerStep2Mode,
        step3Mode = state.playerStep3Mode,
        step4Mode = state.playerStep4Mode,
        controlsTimeoutSeconds = state.playerControlsTimeoutSeconds,
        errorSkipSeconds = state.errorSkipSeconds,
        showSkipNowButton = state.showSkipNowButton,
        showStayHereButton = state.showStayHereButton,
        epgMap = target.epgMap,
        syncOffsets = target.channelSyncOffsets,
        onSetSyncOffset = { chId, offsetMs ->
            val clamped = offsetMs.coerceIn(-2000, 2000)
            val next = HashMap(target.channelSyncOffsets)
            if (clamped == 0) next.remove(chId) else next[chId] = clamped
            target.channelSyncOffsets = next
            scope.launch(Dispatchers.IO) { runCatching { prefsRepo.saveChannelSyncOffsets(wScope, next) } }
        },
        incognito = wScope == PlaylistScope.INCOGNITO,
        onToggleFavorite = { toggleFavoriteChannel(state, scope, prefsRepo, wScope, it) },
        onHideChannel = { hideScopeChannel(state, scope, prefsRepo, wScope, it) },
        onChannelChanged = { next ->
            val updatedRecent = (listOf(next.id) + target.recentIds.filter { it != next.id }).take(CatalogData.MAX_RECENT_DISPLAY)
            target.recentIds = updatedRecent
            val updatedCounts = HashMap(target.watchCounts)
            updatedCounts[next.id] = (updatedCounts[next.id] ?: 0) + 1
            target.watchCounts = updatedCounts
            scope.launch(Dispatchers.IO) {
                runCatching { prefsRepo.saveRecent(wScope, updatedRecent) }
                runCatching { prefsRepo.saveWatchCounts(wScope, updatedCounts) }
            }
        },
        onClose = { state.activeWatch = null }
    )
}

@Composable
private fun CinemaHubNavHost(
    state: CinemaHubUiState,
    derived: DerivedCatalogs,
    scope: CoroutineScope,
    context: Context,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    onClearCrashReport: () -> Unit,
    onVoiceSearch: ((String) -> Unit) -> Unit,
    onPickPlaylistFile: ((List<Pair<String, String>>) -> Unit) -> Unit
) {
    when (state.nav) {
        NavSection.HOME -> HomeIptvScreen(
            workingChannels = derived.latencyFilteredWorking,
            favoriteChannels = derived.favoriteChannels,
            recentChannels = derived.recentWorking,
            frequentChannels = derived.frequentWorking,
            brandGroups = derived.detectedBrandGroups,
            watchCounts = state.std.watchCounts,
            favoriteIds = state.std.favoriteIds,
            hiddenCount = derived.offlineCount,
            filteredByLatencyCount = derived.filteredByLatencyCount,
            filteredByLanguageCount = derived.filteredByLanguageCount,
            maxLatencyMs = state.maxLatencyMs,
            thumbnailSize = state.thumbnailSize,
            epgMap = state.std.epgMap,
            selectedCategory = state.selectedCategory,
            scanProgress = state.std.scanProgress,
            isLoadingInitial = !state.bootLoaded,
            nowTick = state.nowTick,
            entryFocusTick = if (state.nav == NavSection.HOME) state.contentEntryFocusTick else 0,
            showFavoritesRow = state.showHomeFavorites,
            showFrequentRow = state.showHomeFrequent,
            showRecentRow = state.showHomeRecent,
            showCategoryRows = state.showHomeCategories,
            customBrandRowsEnabled = state.customBrandRowsEnabled,
            disabledBrandGroups = state.disabledBrandGroups,
            activeFilterType = state.activeSidebarFilter?.first,
            activeFilterKey = state.activeSidebarFilter?.second,
            activeFilterLabel = state.activeSidebarFilter?.third,
            onClearSidebarFilter = { state.activeSidebarFilter = null },
            onLockSidebarFocus = { state.sidebarFocusGuard = it },
            searchQuery = state.searchQuery,
            onSearchQueryChange = { state.searchQuery = it },
            onVoiceSearch = { onVoiceSearch { spoken -> state.searchQuery = spoken } },
            onSelectCategory = { state.selectedCategory = it },
            onWatchChannel = { state.activeWatch = it to PlaylistScope.STANDARD },
            onToggleFavorite = { toggleFavoriteChannel(state, scope, prefsRepo, PlaylistScope.STANDARD, it) },
            onHideChannel = { hideScopeChannel(state, scope, prefsRepo, PlaylistScope.STANDARD, it) },
            onRemoveRecent = { id ->
                val next = state.std.recentIds.filterNot { it == id }
                state.std.recentIds = next
                scope.launch { prefsRepo.saveRecent(PlaylistScope.STANDARD, next) }
            },
            onRemoveFrequent = { id ->
                val next = state.std.watchCounts - id
                state.std.watchCounts = next
                scope.launch { prefsRepo.saveWatchCounts(PlaylistScope.STANDARD, next) }
            },
            onCancelScan = { cancelActiveChannelScan(state, scope, prefsRepo, PlaylistScope.STANDARD) },
            onOpenFavorites = {
                state.nav = NavSection.FAVORITES
                state.contentEntryFocusTick++
            },
            onOpenPlaylists = {
                state.nav = NavSection.PLAYLISTS
                state.contentEntryFocusTick++
            },
            onOpenSettings = {
                state.nav = NavSection.SETTINGS
                state.contentEntryFocusTick++
            },
            onRescanAll = { startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.STANDARD) }
        )

        NavSection.FAVORITES -> FavoritesIptvScreen(
            favoriteChannels = derived.favoriteChannels,
            thumbnailSize = state.thumbnailSize,
            epgMap = state.std.epgMap,
            nowTick = state.nowTick,
            entryFocusTick = if (state.nav == NavSection.FAVORITES) state.contentEntryFocusTick else 0,
            onLockSidebarFocus = { state.sidebarFocusGuard = it },
            onWatchChannel = { state.activeWatch = it to PlaylistScope.STANDARD },
            onToggleFavorite = { toggleFavoriteChannel(state, scope, prefsRepo, PlaylistScope.STANDARD, it) },
            onHideChannel = { hideScopeChannel(state, scope, prefsRepo, PlaylistScope.STANDARD, it) }
        )

        NavSection.PLAYLISTS -> CinemaHubPlaylistsRoute(
            state = state,
            derived = derived,
            scope = scope,
            prefsRepo = prefsRepo,
            serverClient = serverClient,
            onPickPlaylistFile = onPickPlaylistFile
        )

        NavSection.SEARCH -> SearchIptvScreen(
            query = state.searchQuery,
            workingChannels = derived.latencyFilteredWorking,
            favoriteIds = state.std.favoriteIds,
            thumbnailSize = state.thumbnailSize,
            epgMap = state.std.epgMap,
            nowTick = state.nowTick,
            entryFocusTick = if (state.nav == NavSection.SEARCH) state.contentEntryFocusTick else 0,
            onQueryChange = { state.searchQuery = it },
            onVoiceSearch = { onVoiceSearch { spoken -> state.searchQuery = spoken } },
            onWatchChannel = { state.activeWatch = it to PlaylistScope.STANDARD },
            onToggleFavorite = { toggleFavoriteChannel(state, scope, prefsRepo, PlaylistScope.STANDARD, it) }
        )

        NavSection.INCOGNITO -> if (state.profile2Enabled) {
            CinemaHubIncognitoRoute(
                state = state,
                derived = derived,
                scope = scope,
                prefsRepo = prefsRepo,
                serverClient = serverClient,
                onPickPlaylistFile = onPickPlaylistFile
            )
        }

        NavSection.SETTINGS -> CinemaHubSettingsRoute(
            state = state,
            derived = derived,
            scope = scope,
            context = context,
            prefsRepo = prefsRepo,
            serverClient = serverClient,
            onClearCrashReport = onClearCrashReport
        )
    }
}

@Composable
private fun CinemaHubPlaylistsRoute(
    state: CinemaHubUiState,
    derived: DerivedCatalogs,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    onPickPlaylistFile: ((List<Pair<String, String>>) -> Unit) -> Unit
) {
    PlaylistsIptvScreen(
        scope = PlaylistScope.STANDARD,
        playlists = state.std.playlists,
        channels = derived.visibleStandardChannels,
        hiddenChannels = derived.hiddenChannels,
        favoriteIds = state.std.favoriteIds,
        scanProgress = state.std.scanProgress,
        untestedEnabledCount = derived.untestedStdCount,
        enabledTotalCount = derived.enabledStdTotalCount,
        entryFocusTick = if (state.nav == NavSection.PLAYLISTS) state.contentEntryFocusTick else 0,
        onAddUrl = { name, url, epg -> handleAddPlaylistUrls(state, scope, prefsRepo, serverClient, PlaylistScope.STANDARD, name, url, epg) },
        onPickFile = {
            onPickPlaylistFile { files ->
                handleImportPlaylistFiles(state, scope, prefsRepo, serverClient, PlaylistScope.STANDARD, files)
            }
        },
        onUpdatePlaylist = { id, name, url, epg ->
            state.std.playlists = state.std.playlists.map {
                if (it.id == id) it.copy(
                    name = name.ifBlank { it.name },
                    url = if (it.sourceType == "url") url.trim() else it.url,
                    epgUrl = epg.trim().ifBlank { null }
                ) else it
            }
            scope.launch { prefsRepo.savePlaylists(PlaylistScope.STANDARD, state.std.playlists) }
        },
        onTogglePlaylistEnabled = { id, enabled ->
            state.std.playlists = state.std.playlists.map { if (it.id == id) it.copy(enabled = enabled) else it }
            scope.launch { prefsRepo.savePlaylists(PlaylistScope.STANDARD, state.std.playlists) }
        },
        onDeletePlaylist = { id ->
            state.std.playlists = state.std.playlists.filterNot { it.id == id }
            state.std.channels = state.std.channels.filterNot { it.playlistId == id }
            val plsSnap = state.std.playlists
            val chSnap = state.std.channels
            val favSnap = state.std.favoriteIds
            scope.launch {
                prefsRepo.savePlaylists(PlaylistScope.STANDARD, plsSnap)
                prefsRepo.saveCachedChannels(PlaylistScope.STANDARD, chSnap, favSnap)
            }
        },
        onScanAll = { startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.STANDARD, maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = false) },
        onContinueNext500 = { startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.STANDARD, maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = true) },
        onScanAllRemaining = {
            startChannelScan(
                state,
                scope,
                prefsRepo,
                serverClient,
                PlaylistScope.STANDARD,
                maxProbeCount = null,
                continueUntestedOnly = derived.untestedStdCount > 0
            )
        },
        onScanOne = { startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.STANDARD, onlyIds = setOf(it), maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = false) },
        onCancelScan = { cancelActiveChannelScan(state, scope, prefsRepo, PlaylistScope.STANDARD) },
        onRetestChannel = { ch ->
            scope.launch {
                val r = serverClient.probeSingleUrl(ch.streamUrl, ch.httpReferrer, ch.userAgent)
                state.std.channels = state.std.channels.map {
                    if (it.id == ch.id) it.copy(status = r.status, latencyMs = r.latencyMs, statusReason = r.reason) else it
                }
                state.std.playlists = recomputePlaylistCounts(state.std.playlists, state.std.channels)
                prefsRepo.saveCachedChannels(PlaylistScope.STANDARD, state.std.channels, state.std.favoriteIds)
            }
        },
        onWatchChannel = { state.activeWatch = it to PlaylistScope.STANDARD },
        onToggleFavorite = { toggleFavoriteChannel(state, scope, prefsRepo, PlaylistScope.STANDARD, it) },
        onUnhideChannel = { unhideScopeChannel(state, scope, prefsRepo, PlaylistScope.STANDARD, it) },
        onLockSidebarFocus = { state.sidebarFocusGuard = it }
    )
}

@Composable
private fun CinemaHubIncognitoRoute(
    state: CinemaHubUiState,
    derived: DerivedCatalogs,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    onPickPlaylistFile: ((List<Pair<String, String>>) -> Unit) -> Unit
) {
    IncognitoWorkspaceScreen(
        profileName = state.profile2Name,
        autoDeleteDays = state.profile2AutoDeleteDays,
        lastUsedAt = state.profile2LastUsedAt,
        playlists = state.inc.playlists,
        channels = derived.incVisibleChannels,
        workingChannels = derived.incWorkingChannels,
        favoriteChannels = derived.incFavoriteChannels,
        hiddenChannels = derived.incHiddenChannels,
        favoriteIds = state.inc.favoriteIds,
        thumbnailSize = state.thumbnailSize,
        epgMap = state.inc.epgMap,
        scanProgress = state.inc.scanProgress,
        untestedEnabledCount = derived.untestedIncCount,
        enabledTotalCount = derived.enabledIncTotalCount,
        nowTick = state.nowTick,
        pinSet = !state.incPinHash.isNullOrBlank(),
        unlocked = state.incUnlocked,
        onLockSidebarFocus = { state.sidebarFocusGuard = it },
        onUnlock = { entered ->
            val ok = state.incPinHash == CatalogData.sha256Hex(entered.trim())
            if (ok) {
                state.incUnlocked = true
                touchProfile2LastUsed(state, scope, prefsRepo)
            }
            ok
        },
        onSetPin = { newPin ->
            val hash = if (newPin.isNullOrBlank()) null else CatalogData.sha256Hex(newPin.trim())
            state.incPinHash = hash
            state.incUnlocked = true
            scope.launch { prefsRepo.saveIncognitoPinHash(hash) }
        },
        onLock = { state.incUnlocked = false },
        onExit = {
            state.incUnlocked = false
            state.nav = NavSection.HOME
            state.contentEntryFocusTick++
        },
        onClearAll = {
            state.inc.playlists = emptyList()
            state.inc.channels = emptyList()
            state.inc.favoriteIds = emptySet()
            state.inc.favoriteSnapshots = emptyMap()
            state.inc.hiddenIds = emptySet()
            state.inc.hiddenSnapshots = emptyMap()
            state.inc.watchCounts = emptyMap()
            state.inc.channelSyncOffsets = emptyMap()
            state.inc.epgMap = emptyMap()
            state.incPinHash = null
            state.incUnlocked = false
            scope.launch { prefsRepo.clearIncognitoAll() }
        },
        onRenameProfile = { nextName ->
            state.profile2Name = nextName
            scope.launch { prefsRepo.saveProfile2Name(nextName) }
        },
        onSetAutoDeleteDays = { days ->
            state.profile2AutoDeleteDays = days
            scope.launch { prefsRepo.saveProfile2AutoDeleteDays(days) }
        },
        onDeleteProfile = { deleteProfile2Data(state, scope, prefsRepo) },
        onAddUrl = { name, url, epg -> handleAddPlaylistUrls(state, scope, prefsRepo, serverClient, PlaylistScope.INCOGNITO, name, url, epg) },
        onPickFile = {
            onPickPlaylistFile { files ->
                handleImportPlaylistFiles(state, scope, prefsRepo, serverClient, PlaylistScope.INCOGNITO, files)
            }
        },
        onUpdatePlaylist = { id, name, url, epg ->
            state.inc.playlists = state.inc.playlists.map {
                if (it.id == id) it.copy(
                    name = name.ifBlank { it.name },
                    url = if (it.sourceType == "url") url.trim() else it.url,
                    epgUrl = epg.trim().ifBlank { null }
                ) else it
            }
            scope.launch { prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, state.inc.playlists) }
        },
        onTogglePlaylistEnabled = { id, enabled ->
            state.inc.playlists = state.inc.playlists.map { if (it.id == id) it.copy(enabled = enabled) else it }
            scope.launch { prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, state.inc.playlists) }
        },
        onDeletePlaylist = { id ->
            state.inc.playlists = state.inc.playlists.filterNot { it.id == id }
            state.inc.channels = state.inc.channels.filterNot { it.playlistId == id }
            val plsSnap = state.inc.playlists
            val chSnap = state.inc.channels
            val favSnap = state.inc.favoriteIds
            scope.launch {
                prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, plsSnap)
                prefsRepo.saveCachedChannels(PlaylistScope.INCOGNITO, chSnap, favSnap)
            }
        },
        onScanAll = { startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.INCOGNITO, maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = false) },
        onContinueNext500 = { startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.INCOGNITO, maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = true) },
        onScanAllRemaining = {
            startChannelScan(
                state,
                scope,
                prefsRepo,
                serverClient,
                PlaylistScope.INCOGNITO,
                maxProbeCount = null,
                continueUntestedOnly = derived.untestedIncCount > 0
            )
        },
        onScanOne = { startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.INCOGNITO, onlyIds = setOf(it), maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = false) },
        onCancelScan = { cancelActiveChannelScan(state, scope, prefsRepo, PlaylistScope.INCOGNITO) },
        onRetestChannel = { ch ->
            scope.launch {
                val r = serverClient.probeSingleUrl(ch.streamUrl, ch.httpReferrer, ch.userAgent)
                state.inc.channels = state.inc.channels.map {
                    if (it.id == ch.id) it.copy(status = r.status, latencyMs = r.latencyMs, statusReason = r.reason) else it
                }
                state.inc.playlists = recomputePlaylistCounts(state.inc.playlists, state.inc.channels)
                prefsRepo.saveCachedChannels(PlaylistScope.INCOGNITO, state.inc.channels, state.inc.favoriteIds)
            }
        },
        onWatchChannel = {
            touchProfile2LastUsed(state, scope, prefsRepo)
            state.activeWatch = it to PlaylistScope.INCOGNITO
        },
        onToggleFavorite = { toggleFavoriteChannel(state, scope, prefsRepo, PlaylistScope.INCOGNITO, it) },
        onUnhideChannel = { unhideScopeChannel(state, scope, prefsRepo, PlaylistScope.INCOGNITO, it) }
    )
}

@Composable
private fun CinemaHubSettingsRoute(
    state: CinemaHubUiState,
    derived: DerivedCatalogs,
    scope: CoroutineScope,
    context: Context,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    onClearCrashReport: () -> Unit
) {
    SettingsScreen(
        scanMode = state.scanMode,
        scanIntervalDays = state.scanIntervalDays,
        lastScanAt = state.lastScanAt,
        isScanning = state.std.scanProgress.active,
        thumbnailSize = state.thumbnailSize,
        maxLatencyMs = state.maxLatencyMs,
        playerStep2Mode = state.playerStep2Mode,
        playerStep3Mode = state.playerStep3Mode,
        playerStep4Mode = state.playerStep4Mode,
        playerControlsTimeoutSeconds = state.playerControlsTimeoutSeconds,
        showHomeFavorites = state.showHomeFavorites,
        showHomeFrequent = state.showHomeFrequent,
        showHomeRecent = state.showHomeRecent,
        showHomeCategories = state.showHomeCategories,
        customBrandRowsEnabled = state.customBrandRowsEnabled,
        brandGroups = derived.detectedBrandGroups,
        disabledBrandGroups = state.disabledBrandGroups,
        errorSkipSeconds = state.errorSkipSeconds,
        showSkipNowButton = state.showSkipNowButton,
        showStayHereButton = state.showStayHereButton,
        availableLanguages = derived.availableLanguages,
        selectedLanguages = state.selectedLanguages,
        otherLanguageBreakdown = derived.otherLanguageBreakdown,
        availableCategories = derived.availableCategories,
        disabledCategories = state.disabledCategories,
        sidebarPinned = state.sidebarPinned,
        sidebarBrandGroups = derived.sidebarBrandGroups,
        sidebarCategories = derived.sidebarCategories,
        playlistsCount = state.std.playlists.size,
        channelsCount = state.std.channels.size,
        scannedChannelsCount = state.std.channels.count { it.status != ChannelStatus.UNTESTED },
        workingChannelsCount = derived.workingChannels.size,
        hiddenChannelsCount = derived.hiddenChannels.size,
        favoriteChannelsCount = derived.favoriteChannels.size,
        backupFolderLabel = state.backupFolder.label,
        backupFolderPath = state.backupFolder.path,
        backupFolderSurvivesUninstall = state.backupFolder.survivesUninstall,
        backupStatusMsg = state.backupStatusMsg,
        backupErrorMsg = state.backupErrorMsg,
        profile2Enabled = state.profile2Enabled,
        profile2Name = state.profile2Name,
        profile2AutoDeleteDays = state.profile2AutoDeleteDays,
        profile2PlaylistsCount = state.inc.playlists.size,
        profile2ChannelsCount = state.inc.channels.size,
        profile2FavoritesCount = derived.incFavoriteChannels.size,
        onSelectScanMode = { mode ->
            state.scanMode = mode
            scope.launch { prefsRepo.saveScanMode(mode) }
        },
        onSetScanIntervalDays = { days ->
            val clamped = days.coerceIn(1, 365)
            state.scanIntervalDays = clamped
            scope.launch { prefsRepo.saveScanIntervalDays(clamped) }
        },
        onSelectThumbnailSize = { size ->
            state.thumbnailSize = size
            scope.launch { prefsRepo.saveThumbnailSize(size) }
        },
        onSelectMaxLatency = { ms ->
            state.maxLatencyMs = ms
            scope.launch { prefsRepo.saveMaxLatencyMs(ms) }
        },
        onSelectPlayerStep2Mode = { mode ->
            state.playerStep2Mode = mode
            scope.launch { prefsRepo.savePlayerStep2Mode(mode) }
        },
        onSelectPlayerStep3Mode = { mode ->
            state.playerStep3Mode = mode
            scope.launch { prefsRepo.savePlayerStep3Mode(mode) }
        },
        onSelectPlayerStep4Mode = { mode ->
            state.playerStep4Mode = mode
            scope.launch { prefsRepo.savePlayerStep4Mode(mode) }
        },
        onSelectPlayerControlsTimeoutSeconds = { sec ->
            state.playerControlsTimeoutSeconds = sec
            scope.launch { prefsRepo.savePlayerControlsTimeoutSeconds(sec) }
        },
        onToggleHomeFavorites = {
            val next = !state.showHomeFavorites
            state.showHomeFavorites = next
            scope.launch { prefsRepo.saveShowHomeFavorites(next) }
        },
        onToggleHomeFrequent = {
            val next = !state.showHomeFrequent
            state.showHomeFrequent = next
            scope.launch { prefsRepo.saveShowHomeFrequent(next) }
        },
        onToggleHomeRecent = {
            val next = !state.showHomeRecent
            state.showHomeRecent = next
            scope.launch { prefsRepo.saveShowHomeRecent(next) }
        },
        onToggleHomeCategories = {
            val next = !state.showHomeCategories
            state.showHomeCategories = next
            scope.launch { prefsRepo.saveShowHomeCategories(next) }
        },
        onToggleCustomBrandRows = {
            val next = !state.customBrandRowsEnabled
            state.customBrandRowsEnabled = next
            scope.launch { prefsRepo.saveCustomBrandRowsEnabled(next) }
        },
        onToggleBrandGroup = { key ->
            val lower = key.lowercase()
            val next = if (state.disabledBrandGroups.contains(lower)) state.disabledBrandGroups - lower else state.disabledBrandGroups + lower
            state.disabledBrandGroups = next
            scope.launch { prefsRepo.saveDisabledBrandGroups(next) }
        },
        onEnableAllBrandGroups = {
            state.disabledBrandGroups = emptySet()
            scope.launch { prefsRepo.saveDisabledBrandGroups(emptySet()) }
        },
        onSelectErrorSkipSeconds = { sec ->
            state.errorSkipSeconds = sec
            scope.launch { prefsRepo.saveErrorSkipSeconds(sec) }
        },
        onToggleShowSkipNowButton = {
            val next = !state.showSkipNowButton
            state.showSkipNowButton = next
            scope.launch { prefsRepo.saveShowSkipNowButton(next) }
        },
        onToggleShowStayHereButton = {
            val next = !state.showStayHereButton
            state.showStayHereButton = next
            scope.launch { prefsRepo.saveShowStayHereButton(next) }
        },
        onToggleLanguage = { lang ->
            val next = when {
                state.selectedLanguages.contains(CatalogData.ALL_LANGUAGES_SENTINEL) -> setOf(lang)
                state.selectedLanguages.contains(lang) -> state.selectedLanguages - lang
                else -> state.selectedLanguages + lang
            }
            state.selectedLanguages = next
            scope.launch { prefsRepo.saveSelectedLanguages(next) }
        },
        onClearLanguages = {
            val next = setOf(CatalogData.ALL_LANGUAGES_SENTINEL)
            state.selectedLanguages = next
            scope.launch { prefsRepo.saveSelectedLanguages(next) }
        },
        onTurnAllLanguagesOff = {
            state.selectedLanguages = emptySet()
            scope.launch { prefsRepo.saveSelectedLanguages(emptySet()) }
        },
        onToggleCategory = { catName ->
            val key = catName.trim().lowercase().ifBlank { "other" }
            val next = if (state.disabledCategories.contains(key)) state.disabledCategories - key else state.disabledCategories + key
            state.disabledCategories = next
            scope.launch { prefsRepo.saveDisabledCategories(next) }
        },
        onEnableAllCategories = {
            state.disabledCategories = emptySet()
            scope.launch { prefsRepo.saveDisabledCategories(emptySet()) }
        },
        onDisableAllCategories = {
            val allKeys = derived.baseCategories.mapTo(HashSet()) { (catName, _) ->
                catName.trim().lowercase().ifBlank { "other" }
            }
            state.disabledCategories = allKeys
            scope.launch { prefsRepo.saveDisabledCategories(allKeys) }
        },
        onToggleSidebarPinned = { token ->
            val next = if (state.sidebarPinned.contains(token)) {
                state.sidebarPinned.filterNot { it == token }
            } else {
                state.sidebarPinned + token
            }
            state.sidebarPinned = next
            scope.launch { prefsRepo.saveSidebarPinned(next) }
        },
        onClearSidebarPinned = {
            state.sidebarPinned = emptyList()
            state.activeSidebarFilter = null
            scope.launch { prefsRepo.saveSidebarPinned(emptyList()) }
        },
        onRestoreAllHidden = { restoreAllHiddenChannels(state, scope, prefsRepo, PlaylistScope.STANDARD) },
        onChooseBackupFolder = {
            state.sidebarFocusGuard = true
            state.showBackupFolderPicker = true
        },
        onExportBackup = {
            val folderSnap = state.backupFolder
            val snap = state.snapshotForBackup(
                stdFavorites = derived.favoriteChannels,
                stdHidden = derived.hiddenChannels,
                incFavorites = derived.incFavoriteChannels,
                incHidden = derived.incHiddenChannels
            )
            state.backupErrorMsg = null
            state.backupStatusMsg = "Saving backup to ${folderSnap.label}…"
            scope.launch {
                val result = exportFullAppBackup(context, prefsRepo, folderSnap, snap)
                if (result.success) {
                    state.backupErrorMsg = null
                    val p2Text = if (snap.profile2Enabled || snap.incChannels.isNotEmpty()) {
                        ", plus ${snap.profile2Name} (${snap.incPlaylists.size} playlist(s), ${snap.incChannels.size} channel(s))"
                    } else ""
                    state.backupStatusMsg = "Exported ${snap.playlists.size} playlist(s), ${snap.channels.size} channel(s), ${snap.favorites.size} favorite(s), ${snap.hidden.size} hidden$p2Text. ${result.message}"
                } else {
                    state.backupStatusMsg = null
                    state.backupErrorMsg = result.message
                }
            }
        },
        onImportBackup = {
            state.backupErrorMsg = null
            state.backupStatusMsg = "Scanning TV storage for backup files…"
            scope.launch {
                val found = withContext(Dispatchers.IO) {
                    BackupStorage.listAvailableBackupFiles(context, state.backupFolder)
                }
                state.availableBackupFiles = found
                state.backupStatusMsg = null
                state.sidebarFocusGuard = true
                state.showBackupFileChooser = true
            }
        },
        onCreateProfile2 = { chosenName ->
            val clean = chosenName.trim().ifBlank { "Profile 2" }
            state.profile2Name = clean
            state.profile2Enabled = true
            state.incUnlocked = true
            touchProfile2LastUsed(state, scope, prefsRepo)
            scope.launch {
                prefsRepo.saveProfile2Name(clean)
                prefsRepo.saveProfile2Enabled(true)
            }
        },
        onOpenProfile2 = {
            touchProfile2LastUsed(state, scope, prefsRepo)
            state.nav = NavSection.INCOGNITO
            state.contentEntryFocusTick++
        },
        onSetProfile2AutoDeleteDays = { days ->
            state.profile2AutoDeleteDays = days
            scope.launch { prefsRepo.saveProfile2AutoDeleteDays(days) }
        },
        onDeleteProfile2 = { deleteProfile2Data(state, scope, prefsRepo) },
        onRefreshEpg = { fetchEpgForScope(state, scope, serverClient, PlaylistScope.STANDARD, state.std.playlists) },
        onRescanAll = { startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.STANDARD) },
        onResetDefaultPlaylists = {
            state.std.playlists = CatalogData.defaultPlaylists
            state.std.channels = emptyList()
            state.std.epgMap = emptyMap()
            scope.launch { prefsRepo.savePlaylists(PlaylistScope.STANDARD, state.std.playlists) }
            startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.STANDARD)
        },
        lastCrashReport = state.latestCrashReport,
        onViewCrashReport = { state.showCrashDialog = true },
        onClearCrashReport = {
            onClearCrashReport()
            state.latestCrashReport = null
            state.showCrashDialog = false
        },
        entryFocusTick = if (state.nav == NavSection.SETTINGS) state.contentEntryFocusTick else 0
    )
}

@Composable
private fun CinemaHubDialogsHost(
    state: CinemaHubUiState,
    derived: DerivedCatalogs,
    scope: CoroutineScope,
    context: Context,
    prefsRepo: PreferencesRepository,
    onClearCrashReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (state.backExitPromptAt > 0L) {
        Box(
            modifier = modifier
                .padding(bottom = 26.dp)
                .zIndex(60f)
                .clip(RoundedCornerShape(999.dp))
                .background(Color.Black.copy(alpha = 0.78f))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                .padding(horizontal = 18.dp, vertical = 9.dp)
        ) {
            Text(
                text = "Press Back again to exit",
                color = CinemaText,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }

    val activeReport = state.latestCrashReport
    if (state.showCrashDialog && activeReport != null) {
        CrashReportDialog(
            report = activeReport,
            onClearLog = {
                onClearCrashReport()
                state.latestCrashReport = null
                state.showCrashDialog = false
            },
            onDismiss = { state.showCrashDialog = false }
        )
    }

    if (state.showBackupFolderPicker) {
        BackupFolderPickerHost(
            context = context,
            currentFolder = state.backupFolder,
            onSelectFolder = { chosen ->
                state.backupFolder = chosen
                state.showBackupFolderPicker = false
                state.sidebarFocusGuard = false
                state.backupErrorMsg = null
                state.backupStatusMsg = "Backup folder set to ${chosen.label}" +
                    if (chosen.survivesUninstall) " (survives uninstall)." else " (warning: deleted on uninstall)."
                scope.launch { prefsRepo.saveBackupFolder(chosen.id, chosen.path, chosen.label) }
            },
            onDismiss = {
                state.showBackupFolderPicker = false
                state.sidebarFocusGuard = false
            }
        )
    }

    if (state.showBackupFileChooser) {
        BackupFileChooserDialog(
            files = state.availableBackupFiles,
            onRefresh = {
                scope.launch {
                    state.availableBackupFiles = withContext(Dispatchers.IO) {
                        BackupStorage.listAvailableBackupFiles(context, state.backupFolder)
                    }
                }
            },
            onChooseFile = { entry ->
                state.showBackupFileChooser = false
                state.sidebarFocusGuard = false
                state.backupErrorMsg = null
                state.backupStatusMsg = "Restoring ${entry.name}…"
                val curSnap = state.snapshotForBackup(
                    stdFavorites = derived.favoriteChannels,
                    stdHidden = derived.hiddenChannels,
                    incFavorites = derived.incFavoriteChannels,
                    incHidden = derived.incHiddenChannels
                )
                scope.launch {
                    val res = restoreFullAppBackup(context, prefsRepo, entry, curSnap, ::recomputePlaylistCounts)
                    res.onSuccess { out ->
                        state.applyRestoredBackup(out)
                    }.onFailure { err ->
                        state.backupStatusMsg = null
                        state.backupErrorMsg = err.message ?: "Could not restore ${entry.name}."
                    }
                }
            },
            onDismiss = {
                state.showBackupFileChooser = false
                state.sidebarFocusGuard = false
            }
        )
    }
}

@Composable
private fun BackupFolderPickerHost(
    context: Context,
    currentFolder: BackupFolderOption,
    onSelectFolder: (BackupFolderOption) -> Unit,
    onDismiss: () -> Unit
) {
    val rootFolders = remember { BackupStorage.listRootFolders(context) }
    BackupFolderPickerDialog(
        currentFolder = currentFolder,
        rootFolders = rootFolders,
        hasAllFilesAccess = BackupStorage.hasAllFilesAccess(),
        onLoadSubfolders = { path -> BackupStorage.listSubfolders(path) },
        onCreateBackupSubfolder = { parent -> BackupStorage.createSubfolder(parent, "IPTV-Backups") },
        onSelectFolder = onSelectFolder,
        onRequestAllFilesAccess = { BackupStorage.openAllFilesAccessSettings(context) },
        onDismiss = onDismiss
    )
}

@Composable
private fun SidebarRailOverlay(
    nav: NavSection,
    inIncognito: Boolean,
    activeSidebarFilter: Triple<String, String, String>?,
    pinnedSidebarItems: List<Triple<String, String, String>>,
    profile2Enabled: Boolean,
    profile2Name: String,
    railWidth: Dp,
    sidebarExpanded: Boolean,
    sidebarMoreOpen: Boolean,
    sidebarFocusGuard: Boolean,
    sidebarFocusArmed: Boolean,
    lastScanEndedAt: Long,
    focusedSidebarKey: String,
    sidebarEntries: List<String>,
    sidebarRequesters: HashMap<String, FocusRequester>,
    sidebarScrollState: ScrollState,
    onFocusedKeyChange: (String) -> Unit,
    onSidebarExpandedChange: (Boolean) -> Unit,
    onSidebarMoreOpenChange: (Boolean) -> Unit,
    onSidebarFocusArmedChange: (Boolean) -> Unit,
    onOpenSidebar: () -> Unit,
    onExitSidebarToContent: (Boolean, Boolean) -> Unit,
    onSelectNav: (NavSection) -> Unit,
    onSelectShortcut: (String, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    fun sidebarReq(entryKey: String): FocusRequester =
        sidebarRequesters.getOrPut(entryKey) { FocusRequester() }
    fun sidebarItemMod(entryKey: String): Modifier {
        val idx = sidebarEntries.indexOf(entryKey)
        val prevReq = if (idx > 0) sidebarReq(sidebarEntries[idx - 1]) else null
        val nextReq = if (idx >= 0 && idx < sidebarEntries.lastIndex) sidebarReq(sidebarEntries[idx + 1]) else null
        return Modifier
            .focusRequester(sidebarReq(entryKey))
            .focusProperties {
                canFocus = !sidebarFocusGuard && (sidebarFocusArmed || sidebarExpanded)
                if (prevReq != null) up = prevReq
                if (nextReq != null) down = nextReq
            }
            .onFocusChanged { state ->
                if (state.hasFocus) {
                    onFocusedKeyChange(entryKey)
                }
            }
    }

    Box(
        modifier = modifier
            .width(railWidth)
            .fillMaxHeight()
            .zIndex(20f)
            .clipToBounds()
            .background(if (inIncognito) Color(0xFF0E0E17) else CinemaRail)
            .pointerInput(sidebarExpanded, sidebarFocusGuard) {
                detectTapGestures {
                    if (!sidebarExpanded && !sidebarFocusGuard) {
                        onOpenSidebar()
                    }
                }
            }
            .focusProperties { canFocus = !sidebarFocusGuard && (sidebarFocusArmed || sidebarExpanded) }
            .focusGroup()
            .onFocusChanged {
                if (it.hasFocus) {
                    if (!sidebarFocusArmed || sidebarFocusGuard || (lastScanEndedAt > 0L && (System.currentTimeMillis() - lastScanEndedAt) < 450L)) {
                        onExitSidebarToContent(false, false)
                        return@onFocusChanged
                    }
                    onSidebarExpandedChange(true)
                } else {
                    onSidebarExpandedChange(false)
                    onSidebarMoreOpenChange(false)
                    onSidebarFocusArmedChange(false)
                }
            }
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (native.keyCode) {
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (sidebarEntries.isEmpty()) return@onPreviewKeyEvent false
                        val curIdx = sidebarEntries.indexOf(focusedSidebarKey).takeIf { it >= 0 } ?: 0
                        val nextIdx = (curIdx + 1).coerceAtMost(sidebarEntries.lastIndex)
                        val targetKey = sidebarEntries[nextIdx]
                        onFocusedKeyChange(targetKey)
                        scope.launch {
                            withFrameNanos { }
                            runCatching { sidebarReq(targetKey).requestFocus() }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (sidebarEntries.isEmpty()) return@onPreviewKeyEvent false
                        val curIdx = sidebarEntries.indexOf(focusedSidebarKey).takeIf { it >= 0 } ?: 0
                        val prevIdx = (curIdx - 1).coerceAtLeast(0)
                        val targetKey = sidebarEntries[prevIdx]
                        onFocusedKeyChange(targetKey)
                        scope.launch {
                            withFrameNanos { }
                            runCatching { sidebarReq(targetKey).requestFocus() }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> true
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        onExitSidebarToContent(false, false)
                        true
                    }
                    KeyEvent.KEYCODE_BACK -> {
                        if (sidebarMoreOpen) {
                            onSidebarMoreOpenChange(false)
                            onFocusedKeyChange("action:more")
                            scope.launch {
                                withFrameNanos { }
                                runCatching { sidebarReq("action:more").requestFocus() }
                            }
                        } else {
                            onExitSidebarToContent(false, false)
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(sidebarScrollState)
                .padding(horizontal = 10.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (inIncognito) IncognitoAccent else CinemaRed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_tv_logo),
                        contentDescription = "IPTV",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                if (sidebarExpanded) {
                    Text(
                        text = "IPTV",
                        color = CinemaText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            SidebarNavItem(
                label = "Home",
                icon = Icons.Filled.Home,
                selected = nav == NavSection.HOME && activeSidebarFilter == null,
                expanded = sidebarExpanded,
                modifier = sidebarItemMod("nav:home")
            ) { onSelectNav(NavSection.HOME) }
            SidebarNavItem(
                label = "Favorites",
                icon = Icons.Filled.Star,
                selected = nav == NavSection.FAVORITES,
                expanded = sidebarExpanded,
                modifier = sidebarItemMod("nav:favorites")
            ) { onSelectNav(NavSection.FAVORITES) }
            SidebarNavItem(
                label = "Playlists",
                icon = Icons.Filled.List,
                selected = nav == NavSection.PLAYLISTS,
                expanded = sidebarExpanded,
                modifier = sidebarItemMod("nav:playlists")
            ) { onSelectNav(NavSection.PLAYLISTS) }
            SidebarNavItem(
                label = "Search",
                icon = Icons.Filled.Search,
                selected = nav == NavSection.SEARCH,
                expanded = sidebarExpanded,
                modifier = sidebarItemMod("nav:search")
            ) { onSelectNav(NavSection.SEARCH) }

            if (pinnedSidebarItems.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp, horizontal = 8.dp)
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.1f))
                )
                pinnedSidebarItems.take(5).forEach { (type, key, label) ->
                    val entryKey = "pin:$type:$key"
                    val isActiveShortcut = nav == NavSection.HOME &&
                        activeSidebarFilter?.first == type &&
                        activeSidebarFilter?.second == key
                    SidebarShortcutItem(
                        label = label,
                        selected = isActiveShortcut,
                        expanded = sidebarExpanded,
                        modifier = sidebarItemMod(entryKey),
                        onClick = { onSelectShortcut(type, key, label) }
                    )
                }
                if (pinnedSidebarItems.size > 5) {
                    SidebarNavItem(
                        label = if (sidebarMoreOpen) "Show less" else "More (${pinnedSidebarItems.size - 5})",
                        icon = if (sidebarMoreOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                        selected = sidebarMoreOpen,
                        expanded = sidebarExpanded,
                        modifier = sidebarItemMod("action:more")
                    ) {
                        val next = !sidebarMoreOpen
                        onSidebarMoreOpenChange(next)
                        if (next) {
                            val firstExtra = pinnedSidebarItems.getOrNull(5)
                            if (firstExtra != null) {
                                val extraKey = "pin:${firstExtra.first}:${firstExtra.second}"
                                scope.launch {
                                    withFrameNanos { }
                                    delay(24)
                                    onFocusedKeyChange(extraKey)
                                    runCatching { sidebarReq(extraKey).requestFocus() }
                                }
                            }
                        }
                    }

                    if (sidebarExpanded && sidebarMoreOpen) {
                        pinnedSidebarItems.drop(5).forEach { (type, key, label) ->
                            val entryKey = "pin:$type:$key"
                            val isActiveShortcut = nav == NavSection.HOME &&
                                activeSidebarFilter?.first == type &&
                                activeSidebarFilter?.second == key
                            SidebarShortcutItem(
                                label = label,
                                selected = isActiveShortcut,
                                expanded = true,
                                modifier = sidebarItemMod(entryKey),
                                onClick = { onSelectShortcut(type, key, label) }
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp, horizontal = 8.dp)
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.1f))
            )

            if (profile2Enabled) {
                SidebarNavItem(
                    label = profile2Name,
                    icon = Icons.Filled.Person,
                    selected = nav == NavSection.INCOGNITO,
                    expanded = sidebarExpanded,
                    activeTint = IncognitoAccent,
                    modifier = sidebarItemMod("nav:profile2")
                ) { onSelectNav(NavSection.INCOGNITO) }
            }

            SidebarNavItem(
                label = "Settings",
                icon = Icons.Filled.Settings,
                selected = nav == NavSection.SETTINGS,
                expanded = sidebarExpanded,
                modifier = sidebarItemMod("nav:settings")
            ) { onSelectNav(NavSection.SETTINGS) }
        }

        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(1.dp)
                .fillMaxHeight()
                .background(Color.White.copy(alpha = if (sidebarExpanded) 0.16f else 0.08f))
        )
    }
}

@Composable
private fun SidebarNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    expanded: Boolean,
    activeTint: Color = CinemaRed,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF1F1F1)
            selected -> Color(0xFF23232B)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "nav_bg"
    )
    val contentTint by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFF0F0F0F)
            selected -> Color.White
            else -> CinemaMuted
        },
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "nav_fg"
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.width(28.dp).fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(3.dp)
                        .height(16.dp)
                        .clip(CircleShape)
                        .background(if (focused) Color(0xFF0F0F0F) else activeTint)
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentTint,
                modifier = Modifier.size(18.dp)
            )
        }
        if (expanded) {
            Text(
                text = label,
                color = contentTint,
                fontSize = 13.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SidebarShortcutItem(
    label: String,
    selected: Boolean,
    expanded: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF1F1F1)
            selected -> Color(0xFF23232B)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "shortcut_bg"
    )
    val contentTint by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFF0F0F0F)
            selected -> Color.White
            else -> CinemaMuted
        },
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "shortcut_fg"
    )
    val monogram = remember(label) { CatalogData.initialsFor(label) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.width(28.dp).fillMaxHeight(),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .width(3.dp)
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(if (focused) Color(0xFF0F0F0F) else CinemaRed)
                )
            }
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when {
                            focused -> Color(0xFF0F0F0F).copy(alpha = 0.12f)
                            selected -> CinemaRed.copy(alpha = 0.25f)
                            else -> Color.White.copy(alpha = 0.08f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = monogram,
                    color = contentTint,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        if (expanded) {
            Text(
                text = label,
                color = contentTint,
                fontSize = 12.5.sp,
                fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
