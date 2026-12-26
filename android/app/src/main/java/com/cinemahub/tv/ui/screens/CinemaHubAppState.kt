package com.cinemahub.tv.ui.screens

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.cinemahub.tv.data.BackupFileEntry
import com.cinemahub.tv.data.BackupFolderOption
import com.cinemahub.tv.data.BackupStorage
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.ChannelStatus
import com.cinemahub.tv.data.CrashReport
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.data.IptvPlaylist
import com.cinemahub.tv.data.NavSection
import com.cinemahub.tv.data.PlaylistScope
import com.cinemahub.tv.data.ScanProgress
import kotlinx.coroutines.Job

@Stable
internal class ScopeCatalogState(initialPlaylists: List<IptvPlaylist>) {
    var playlists by mutableStateOf(initialPlaylists)
    var channels by mutableStateOf<List<IptvChannel>>(emptyList())
    var favoriteIds by mutableStateOf<Set<String>>(emptySet())
    var favoriteSnapshots by mutableStateOf<Map<String, IptvChannel>>(emptyMap())
    var recentIds by mutableStateOf<List<String>>(emptyList())
    var watchCounts by mutableStateOf<Map<String, Int>>(emptyMap())
    var channelSyncOffsets by mutableStateOf<Map<String, Int>>(emptyMap())
    var hiddenIds by mutableStateOf<Set<String>>(emptySet())
    var hiddenSnapshots by mutableStateOf<Map<String, IptvChannel>>(emptyMap())
    var epgMap by mutableStateOf<Map<String, List<EpgProgram>>>(emptyMap())
    var scanProgress by mutableStateOf(ScanProgress())
    var scanJob: Job? = null
}

@Stable
internal class CinemaHubUiState(initialCrashReport: CrashReport?) {
    var latestCrashReport by mutableStateOf(initialCrashReport)
    var showCrashDialog by mutableStateOf(initialCrashReport != null)

    var nav by mutableStateOf(NavSection.HOME)
    var selectedCategory by mutableStateOf("All")
    var searchQuery by mutableStateOf("")
    var scanMode by mutableStateOf("first_time")
    var scanIntervalDays by mutableIntStateOf(7)
    var lastScanAt by mutableLongStateOf(0L)
    var thumbnailSize by mutableStateOf("medium")
    var maxLatencyMs by mutableIntStateOf(0)
    var playerStep2Mode by mutableStateOf("recent")
    var playerStep3Mode by mutableStateOf("category")
    var playerStep4Mode by mutableStateOf("all")
    var playerControlsTimeoutSeconds by mutableIntStateOf(10)
    var showHomeFavorites by mutableStateOf(true)
    var showHomeFrequent by mutableStateOf(true)
    var showHomeRecent by mutableStateOf(true)
    var showHomeCategories by mutableStateOf(true)
    var customBrandRowsEnabled by mutableStateOf(true)
    var disabledBrandGroups by mutableStateOf<Set<String>>(emptySet())
    var errorSkipSeconds by mutableIntStateOf(3)
    var showSkipNowButton by mutableStateOf(true)
    var showStayHereButton by mutableStateOf(true)
    var bootLoaded by mutableStateOf(false)

    var selectedLanguages by mutableStateOf(CatalogData.DEFAULT_SELECTED_LANGUAGES)
    var disabledCategories by mutableStateOf<Set<String>>(emptySet())
    var sidebarPinned by mutableStateOf<List<String>>(emptyList())

    var sidebarExpanded by mutableStateOf(false)
    var sidebarMoreOpen by mutableStateOf(false)
    var sidebarFocusGuard by mutableStateOf(false)
    var sidebarFocusArmed by mutableStateOf(false)
    var contentEntryFocusTick by mutableIntStateOf(0)
    var lastScanEndedAt by mutableLongStateOf(0L)
    var activeSidebarFilter by mutableStateOf<Triple<String, String, String>?>(null)
    var focusedSidebarKey by mutableStateOf("nav:home")
    var nowTick by mutableLongStateOf(System.currentTimeMillis())

    var backupStatusMsg by mutableStateOf<String?>(null)
    var backupErrorMsg by mutableStateOf<String?>(null)
    var backupFolder by mutableStateOf<BackupFolderOption>(BackupStorage.defaultFolderOption())
    var showBackupFolderPicker by mutableStateOf(false)
    var showBackupFileChooser by mutableStateOf(false)
    var availableBackupFiles by mutableStateOf<List<BackupFileEntry>>(emptyList())
    var backExitPromptAt by mutableLongStateOf(0L)

    // Separate catalog states keep Main Profile and Profile 2 strictly isolated
    val std = ScopeCatalogState(CatalogData.defaultPlaylists)
    val inc = ScopeCatalogState(emptyList())

    var incPinHash by mutableStateOf<String?>(null)
    var incUnlocked by mutableStateOf(false)
    var profile2Enabled by mutableStateOf(false)
    var profile2Name by mutableStateOf("Profile 2")
    var profile2AutoDeleteDays by mutableIntStateOf(0)
    var profile2LastUsedAt by mutableLongStateOf(0L)

    var activeWatch by mutableStateOf<Pair<IptvChannel, PlaylistScope>?>(null)

    fun scopeState(targetScope: PlaylistScope): ScopeCatalogState =
        if (targetScope == PlaylistScope.INCOGNITO) inc else std

    fun snapshotForBackup(
        stdFavorites: List<IptvChannel>,
        stdHidden: List<IptvChannel>,
        incFavorites: List<IptvChannel>,
        incHidden: List<IptvChannel>
    ): BackupAppSnapshot = BackupAppSnapshot(
        playlists = std.playlists,
        channels = std.channels,
        favoriteIds = std.favoriteIds,
        favorites = stdFavorites,
        favoriteSnapshots = std.favoriteSnapshots,
        hiddenIds = std.hiddenIds,
        hidden = stdHidden,
        hiddenSnapshots = std.hiddenSnapshots,
        recentIds = std.recentIds,
        watchCounts = std.watchCounts,
        channelSyncOffsets = std.channelSyncOffsets,
        lastScanAt = lastScanAt,
        selectedLanguages = selectedLanguages,
        disabledCategories = disabledCategories,
        disabledBrandGroups = disabledBrandGroups,
        sidebarPinned = sidebarPinned,
        scanMode = scanMode,
        scanIntervalDays = scanIntervalDays,
        thumbnailSize = thumbnailSize,
        maxLatencyMs = maxLatencyMs,
        playerStep2Mode = playerStep2Mode,
        playerStep3Mode = playerStep3Mode,
        playerStep4Mode = playerStep4Mode,
        playerControlsTimeoutSeconds = playerControlsTimeoutSeconds,
        showHomeFavorites = showHomeFavorites,
        showHomeFrequent = showHomeFrequent,
        showHomeRecent = showHomeRecent,
        showHomeCategories = showHomeCategories,
        customBrandRowsEnabled = customBrandRowsEnabled,
        errorSkipSeconds = errorSkipSeconds,
        showSkipNowButton = showSkipNowButton,
        showStayHereButton = showStayHereButton,
        profile2Enabled = profile2Enabled,
        profile2Name = profile2Name,
        profile2AutoDeleteDays = profile2AutoDeleteDays,
        profile2LastUsedAt = profile2LastUsedAt,
        incPinHash = incPinHash,
        incPlaylists = inc.playlists,
        incChannels = inc.channels,
        incFavoriteIds = inc.favoriteIds,
        incFavorites = incFavorites,
        incFavoriteSnapshots = inc.favoriteSnapshots,
        incHiddenIds = inc.hiddenIds,
        incHidden = incHidden,
        incHiddenSnapshots = inc.hiddenSnapshots,
        incWatchCounts = inc.watchCounts,
        incRecentIds = inc.recentIds,
        incChannelSyncOffsets = inc.channelSyncOffsets
    )

    fun applyRestoredBackup(out: RestoredBackupOutcome) {
        val n = out.next
        std.channels = n.channels
        std.playlists = n.playlists
        std.hiddenIds = n.hiddenIds
        std.hiddenSnapshots = n.hiddenSnapshots
        std.favoriteIds = n.favoriteIds
        std.favoriteSnapshots = n.favoriteSnapshots
        std.recentIds = n.recentIds
        std.watchCounts = n.watchCounts
        std.channelSyncOffsets = n.channelSyncOffsets
        lastScanAt = n.lastScanAt
        selectedLanguages = n.selectedLanguages
        disabledCategories = n.disabledCategories
        disabledBrandGroups = n.disabledBrandGroups
        sidebarPinned = n.sidebarPinned
        scanMode = n.scanMode
        scanIntervalDays = n.scanIntervalDays
        thumbnailSize = n.thumbnailSize
        maxLatencyMs = n.maxLatencyMs
        playerStep2Mode = n.playerStep2Mode
        playerStep3Mode = n.playerStep3Mode
        playerStep4Mode = n.playerStep4Mode
        playerControlsTimeoutSeconds = n.playerControlsTimeoutSeconds
        showHomeFavorites = n.showHomeFavorites
        showHomeFrequent = n.showHomeFrequent
        showHomeRecent = n.showHomeRecent
        showHomeCategories = n.showHomeCategories
        customBrandRowsEnabled = n.customBrandRowsEnabled
        errorSkipSeconds = n.errorSkipSeconds
        showSkipNowButton = n.showSkipNowButton
        showStayHereButton = n.showStayHereButton
        if (out.restoredProfile2) {
            profile2Enabled = n.profile2Enabled
            profile2Name = n.profile2Name
            profile2AutoDeleteDays = n.profile2AutoDeleteDays
            profile2LastUsedAt = n.profile2LastUsedAt
            incPinHash = n.incPinHash
            inc.channels = n.incChannels
            inc.playlists = n.incPlaylists
            inc.hiddenIds = n.incHiddenIds
            inc.hiddenSnapshots = n.incHiddenSnapshots
            inc.favoriteIds = n.incFavoriteIds
            inc.favoriteSnapshots = n.incFavoriteSnapshots
            inc.watchCounts = n.incWatchCounts
            inc.recentIds = n.incRecentIds
            inc.channelSyncOffsets = n.incChannelSyncOffsets
        }
        backupErrorMsg = null
        backupStatusMsg = out.summaryMessage
    }
}

internal fun recomputePlaylistCounts(
    pls: List<IptvPlaylist>,
    chs: List<IptvChannel>
): List<IptvPlaylist> {
    val counts = HashMap<String, IntArray>()
    for (c in chs) {
        val arr = counts.getOrPut(c.playlistId) { IntArray(4) }
        arr[0]++
        when (c.status) {
            ChannelStatus.WORKING -> arr[1]++
            ChannelStatus.OFFLINE -> arr[2]++
            ChannelStatus.RESTRICTED -> arr[3]++
            ChannelStatus.UNTESTED -> Unit
        }
    }
    return pls.map { p ->
        val arr = counts[p.id] ?: IntArray(4)
        p.copy(
            channelCount = arr[0],
            workingCount = arr[1],
            offlineCount = arr[2],
            restrictedCount = arr[3]
        )
    }
}

internal fun channelMatchesLang(ch: IptvChannel, langs: Set<String>): Boolean {
    if (langs.contains(CatalogData.ALL_LANGUAGES_SENTINEL)) return true
    if (langs.isEmpty()) return false
    return langs.contains(CatalogData.inferChannelLanguage(ch))
}

internal fun channelMatchesCat(ch: IptvChannel, disabledCats: Set<String>): Boolean {
    if (disabledCats.isEmpty()) return true
    val key = ch.category.trim().lowercase().ifBlank { "other" }
    return !disabledCats.contains(key)
}

internal fun buildHiddenStreamUrlSet(
    channels: List<IptvChannel>,
    hiddenIds: Set<String>,
    hiddenSnapshots: Map<String, IptvChannel>
): HashSet<String> {
    val urls = HashSet<String>()
    for (id in hiddenIds) {
        hiddenSnapshots[id]?.streamUrl?.let { urls.add(CatalogData.normalizeStreamUrl(it)) }
    }
    for (ch in channels) {
        if (hiddenIds.contains(ch.id)) urls.add(CatalogData.normalizeStreamUrl(ch.streamUrl))
    }
    return urls
}

internal fun buildHiddenChannelList(
    channels: List<IptvChannel>,
    hiddenIds: Set<String>,
    hiddenSnapshots: Map<String, IptvChannel>,
    hiddenStreamUrls: Set<String>
): List<IptvChannel> {
    val out = ArrayList<IptvChannel>()
    val seenIds = HashSet<String>()
    val seenUrls = HashSet<String>()
    for (ch in channels) {
        val norm = CatalogData.normalizeStreamUrl(ch.streamUrl)
        if (hiddenIds.contains(ch.id) || hiddenStreamUrls.contains(norm)) {
            seenIds.add(ch.id)
            if (norm.isNotEmpty()) seenUrls.add(norm)
            out.add(ch)
        }
    }
    for (id in hiddenIds) {
        if (seenIds.contains(id)) continue
        val snap = hiddenSnapshots[id] ?: continue
        val norm = CatalogData.normalizeStreamUrl(snap.streamUrl)
        if (norm.isNotEmpty() && seenUrls.contains(norm)) continue
        seenIds.add(id)
        if (norm.isNotEmpty()) seenUrls.add(norm)
        out.add(snap)
    }
    return out
}

internal fun buildFavoriteChannelList(
    visibleChannels: List<IptvChannel>,
    favoriteIds: Set<String>,
    favoriteSnapshots: Map<String, IptvChannel>,
    hiddenIds: Set<String>,
    hiddenStreamUrls: Set<String>
): List<IptvChannel> {
    val byId = visibleChannels.associateBy { it.id }
    val out = ArrayList<IptvChannel>(favoriteIds.size)
    val seen = HashSet<String>()
    for (id in favoriteIds) {
        if (hiddenIds.contains(id) || !seen.add(id)) continue
        val ch = byId[id] ?: favoriteSnapshots[id]
        if (ch != null && !hiddenStreamUrls.contains(CatalogData.normalizeStreamUrl(ch.streamUrl))) {
            out.add(ch)
        }
    }
    return out
}

internal fun buildPinnedSidebarItems(
    sidebarPinned: List<String>,
    detectedBrandGroups: List<CatalogData.BrandGroup>,
    settingsBrandGroups: List<CatalogData.BrandGroup>,
    baseCategories: List<Pair<String, Int>>
): List<Triple<String, String, String>> {
    val brandNameByKey = HashMap<String, String>()
    for (g in settingsBrandGroups) brandNameByKey[g.key.lowercase()] = g.name
    for (g in detectedBrandGroups) brandNameByKey[g.key.lowercase()] = g.name
    val catNameByKey = HashMap<String, String>()
    for ((cName, _) in baseCategories) {
        catNameByKey[cName.trim().lowercase().ifBlank { "other" }] = cName
    }
    val out = ArrayList<Triple<String, String, String>>(sidebarPinned.size)
    for (token in sidebarPinned) {
        if (token.startsWith("brand:")) {
            val key = token.removePrefix("brand:").lowercase()
            val label = brandNameByKey[key] ?: key.replaceFirstChar { it.uppercase() }
            out.add(Triple("brand", key, label))
        } else if (token.startsWith("cat:")) {
            val key = token.removePrefix("cat:").trim().lowercase().ifBlank { "other" }
            val label = catNameByKey[key] ?: key.replaceFirstChar { it.uppercase() }
            out.add(Triple("cat", key, label))
        }
    }
    return out
}
