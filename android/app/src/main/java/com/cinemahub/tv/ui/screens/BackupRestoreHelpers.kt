package com.cinemahub.tv.ui.screens

import android.content.Context
import com.cinemahub.tv.data.BackupFileEntry
import com.cinemahub.tv.data.BackupFolderOption
import com.cinemahub.tv.data.BackupStorage
import com.cinemahub.tv.data.BackupWriteResult
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.ChannelStatus
import com.cinemahub.tv.data.FullBackupData
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.data.IptvPlaylist
import com.cinemahub.tv.data.PlaylistScope
import com.cinemahub.tv.data.PreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class BackupAppSnapshot(
    val playlists: List<IptvPlaylist>,
    val channels: List<IptvChannel>,
    val favoriteIds: Set<String>,
    val favorites: List<IptvChannel>,
    val favoriteSnapshots: Map<String, IptvChannel>,
    val hiddenIds: Set<String>,
    val hidden: List<IptvChannel>,
    val hiddenSnapshots: Map<String, IptvChannel>,
    val recentIds: List<String>,
    val watchCounts: Map<String, Int>,
    val channelSyncOffsets: Map<String, Int>,
    val lastScanAt: Long,
    val selectedLanguages: Set<String>,
    val disabledCategories: Set<String>,
    val disabledBrandGroups: Set<String>,
    val sidebarPinned: List<String>,
    val scanMode: String,
    val scanIntervalDays: Int,
    val thumbnailSize: String,
    val maxLatencyMs: Int,
    val playerStep2Mode: String,
    val playerStep3Mode: String,
    val playerStep4Mode: String,
    val playerControlsTimeoutSeconds: Int,
    val showHomeFavorites: Boolean,
    val showHomeFrequent: Boolean,
    val showHomeRecent: Boolean,
    val showHomeCategories: Boolean,
    val customBrandRowsEnabled: Boolean,
    val errorSkipSeconds: Int,
    val showSkipNowButton: Boolean,
    val showStayHereButton: Boolean,
    val profile2Enabled: Boolean,
    val profile2Name: String,
    val profile2AutoDeleteDays: Int,
    val profile2LastUsedAt: Long,
    val incPinHash: String?,
    val incPlaylists: List<IptvPlaylist>,
    val incChannels: List<IptvChannel>,
    val incFavoriteIds: Set<String>,
    val incFavorites: List<IptvChannel>,
    val incFavoriteSnapshots: Map<String, IptvChannel>,
    val incHiddenIds: Set<String>,
    val incHidden: List<IptvChannel>,
    val incHiddenSnapshots: Map<String, IptvChannel>,
    val incWatchCounts: Map<String, Int>,
    val incRecentIds: List<String>,
    val incChannelSyncOffsets: Map<String, Int>
)

internal data class RestoredBackupOutcome(
    val next: BackupAppSnapshot,
    val restoredProfile2: Boolean,
    val summaryMessage: String
)

internal suspend fun exportFullAppBackup(
    context: Context,
    prefsRepo: PreferencesRepository,
    folder: BackupFolderOption,
    snapshot: BackupAppSnapshot
): BackupWriteResult {
    val json = withContext(Dispatchers.Default) {
        prefsRepo.buildFullBackupJson(
            playlists = snapshot.playlists,
            channels = snapshot.channels,
            favoriteIds = snapshot.favoriteIds,
            favorites = snapshot.favorites,
            hidden = snapshot.hidden,
            recentIds = snapshot.recentIds,
            watchCounts = snapshot.watchCounts,
            lastScanAt = snapshot.lastScanAt,
            selectedLanguages = snapshot.selectedLanguages,
            disabledCategories = snapshot.disabledCategories,
            disabledBrandGroups = snapshot.disabledBrandGroups,
            sidebarPinned = snapshot.sidebarPinned,
            scanMode = snapshot.scanMode,
            scanIntervalDays = snapshot.scanIntervalDays,
            thumbnailSize = snapshot.thumbnailSize,
            maxLatencyMs = snapshot.maxLatencyMs,
            playerStep2Mode = snapshot.playerStep2Mode,
            playerStep3Mode = snapshot.playerStep3Mode,
            playerStep4Mode = snapshot.playerStep4Mode,
            playerControlsTimeoutSeconds = snapshot.playerControlsTimeoutSeconds,
            showHomeFavorites = snapshot.showHomeFavorites,
            showHomeFrequent = snapshot.showHomeFrequent,
            showHomeRecent = snapshot.showHomeRecent,
            showHomeCategories = snapshot.showHomeCategories,
            customBrandRowsEnabled = snapshot.customBrandRowsEnabled,
            errorSkipSeconds = snapshot.errorSkipSeconds,
            showSkipNowButton = snapshot.showSkipNowButton,
            showStayHereButton = snapshot.showStayHereButton,
            profile2Enabled = snapshot.profile2Enabled,
            profile2Name = snapshot.profile2Name,
            profile2AutoDeleteDays = snapshot.profile2AutoDeleteDays,
            profile2LastUsedAt = snapshot.profile2LastUsedAt,
            incPinHash = snapshot.incPinHash,
            incPlaylists = snapshot.incPlaylists,
            incChannels = snapshot.incChannels,
            incFavoriteIds = snapshot.incFavoriteIds,
            incFavorites = snapshot.incFavorites,
            incHidden = snapshot.incHidden,
            incWatchCounts = snapshot.incWatchCounts,
            channelSyncOffsets = snapshot.channelSyncOffsets,
            incChannelSyncOffsets = snapshot.incChannelSyncOffsets,
            incRecentIds = snapshot.incRecentIds
        )
    }
    return withContext(Dispatchers.IO) {
        BackupStorage.exportBackup(context, json, folder)
    }
}

private fun mergeBackupScopeLists(
    impFavs: List<IptvChannel>,
    impHid: List<IptvChannel>,
    baseChannels: List<IptvChannel>,
    baseHidIds: Set<String>,
    baseHidSnaps: Map<String, IptvChannel>,
    baseFavIds: Set<String>,
    baseFavSnaps: Map<String, IptvChannel>,
    targetScope: PlaylistScope
): Pair<Pair<Set<String>, Map<String, IptvChannel>>, Pair<Set<String>, Map<String, IptvChannel>>> {
    val byId = baseChannels.associateBy { it.id }
    val byUrl = HashMap<String, IptvChannel>().apply {
        for (ch in baseChannels) {
            val n = CatalogData.normalizeStreamUrl(ch.streamUrl)
            if (!containsKey(n)) put(n, ch)
        }
    }
    val newHidIds = HashSet<String>(baseHidIds)
    val newHidSnaps = HashMap(baseHidSnaps)
    val impHidUrls = HashSet<String>()
    for (rawCh in impHid) {
        val norm = CatalogData.normalizeStreamUrl(rawCh.streamUrl)
        val matched = byId[rawCh.id] ?: byUrl[norm]
        val rId = matched?.id ?: rawCh.id
        val snap = matched ?: rawCh.copy(scope = targetScope)
        newHidIds.add(rId)
        newHidSnaps[rId] = snap
        if (norm.isNotEmpty()) impHidUrls.add(norm)
    }
    val newFavIds = HashSet<String>(baseFavIds)
    val newFavSnaps = HashMap(baseFavSnaps)
    for (rawCh in impFavs) {
        val norm = CatalogData.normalizeStreamUrl(rawCh.streamUrl)
        if (newHidIds.contains(rawCh.id) || impHidUrls.contains(norm)) continue
        val matched = byId[rawCh.id] ?: byUrl[norm]
        val rId = matched?.id ?: rawCh.id
        if (newHidIds.contains(rId)) continue
        val snap = matched ?: rawCh.copy(
            scope = targetScope,
            status = if (
                rawCh.status == ChannelStatus.OFFLINE ||
                rawCh.status == ChannelStatus.RESTRICTED ||
                rawCh.status == ChannelStatus.UNTESTED
            ) rawCh.status else ChannelStatus.WORKING
        )
        newFavIds.add(rId)
        newFavSnaps[rId] = snap
    }
    val finalFavIds = newFavIds - newHidIds
    val finalFavSnaps = newFavSnaps.filterKeys { !newHidIds.contains(it) }
    return (newHidIds to newHidSnaps) to (finalFavIds to finalFavSnaps)
}

internal suspend fun restoreFullAppBackup(
    context: Context,
    prefsRepo: PreferencesRepository,
    entry: BackupFileEntry,
    current: BackupAppSnapshot,
    recomputeCounts: (List<IptvPlaylist>, List<IptvChannel>) -> List<IptvPlaylist>
): Result<RestoredBackupOutcome> {
    val raw = withContext(Dispatchers.IO) {
        BackupStorage.readBackupFile(context, entry)
    }
    if (raw.isNullOrBlank()) {
        return Result.failure(IllegalStateException("Could not read ${entry.name}."))
    }
    val parsed: FullBackupData = withContext(Dispatchers.Default) {
        prefsRepo.parseFullBackupJson(raw)
    } ?: return Result.failure(IllegalStateException("${entry.name} is not a valid IPTV backup JSON file."))

    if (!parsed.isFullBackup && parsed.favorites.isEmpty() && parsed.hidden.isEmpty()) {
        return Result.failure(IllegalStateException("${entry.name} has no valid playlists, settings, or channel data."))
    }

    val nextChannels = if (parsed.channels.isNotEmpty()) parsed.channels else current.channels
    val nextPlaylists = when {
        parsed.playlists.isNotEmpty() -> recomputeCounts(parsed.playlists, nextChannels)
        parsed.channels.isNotEmpty() -> recomputeCounts(current.playlists, nextChannels)
        else -> current.playlists
    }

    val (hidPair, favPair) = mergeBackupScopeLists(
        impFavs = parsed.favorites,
        impHid = parsed.hidden,
        baseChannels = nextChannels,
        baseHidIds = current.hiddenIds,
        baseHidSnaps = current.hiddenSnapshots,
        baseFavIds = current.favoriteIds,
        baseFavSnaps = current.favoriteSnapshots,
        targetScope = PlaylistScope.STANDARD
    )

    val nextRecentIds = parsed.recentIds?.take(CatalogData.MAX_RECENT_DISPLAY) ?: current.recentIds
    val nextWatchCounts = parsed.watchCounts ?: current.watchCounts
    val nextSyncOffsets = parsed.channelSyncOffsets ?: current.channelSyncOffsets
    val importedLastScan = parsed.lastScanAt ?: 0L
    val nextLastScanAt = when {
        importedLastScan > 0L -> importedLastScan
        nextChannels.any { it.status == ChannelStatus.WORKING } -> System.currentTimeMillis()
        else -> current.lastScanAt
    }

    val s = parsed.settings
    val nextLangs = s?.selectedLanguages ?: current.selectedLanguages
    val nextDisabledCats = s?.disabledCategories ?: current.disabledCategories
    val nextDisabledBrands = s?.disabledBrandGroups ?: current.disabledBrandGroups
    val nextPinned = s?.sidebarPinned ?: current.sidebarPinned
    val nextScanMode = s?.scanMode?.takeIf { it in setOf("first_time", "on_launch", "every_n_days") } ?: current.scanMode
    val nextScanDays = s?.scanIntervalDays?.coerceIn(1, 365) ?: current.scanIntervalDays
    val nextThumbSize = s?.thumbnailSize?.takeIf { it in setOf("small", "medium", "large") } ?: current.thumbnailSize
    val nextMaxLatency = s?.maxLatencyMs?.takeIf { it in setOf(0, 200, 400, 800) } ?: current.maxLatencyMs
    val nextStep2 = s?.playerStep2Mode?.takeIf { it in setOf("recent", "frequent", "favorite") } ?: current.playerStep2Mode
    val nextStep3 = s?.playerStep3Mode?.takeIf { it in setOf("none", "recent", "frequent", "favorite", "category", "all") } ?: current.playerStep3Mode
    val nextStep4 = s?.playerStep4Mode?.takeIf { it in setOf("none", "recent", "frequent", "favorite", "category", "all") } ?: current.playerStep4Mode
    val nextTimeout = s?.playerControlsTimeoutSeconds?.takeIf { it in setOf(5, 8, 10, 15, 20, 30, 45, 60) } ?: current.playerControlsTimeoutSeconds
    val nextShowFav = s?.showHomeFavorites ?: current.showHomeFavorites
    val nextShowFreq = s?.showHomeFrequent ?: current.showHomeFrequent
    val nextShowRec = s?.showHomeRecent ?: current.showHomeRecent
    val nextShowCats = s?.showHomeCategories ?: current.showHomeCategories
    val nextBrandRows = s?.customBrandRowsEnabled ?: current.customBrandRowsEnabled
    val nextErrSkip = s?.errorSkipSeconds?.takeIf { it in setOf(0, 1, 2, 3, 5, 8, 10) } ?: current.errorSkipSeconds
    val nextShowSkip = s?.showSkipNowButton ?: current.showSkipNowButton
    val nextShowStay = s?.showStayHereButton ?: current.showStayHereButton

    var restoredProfile2 = false
    var nextP2Enabled = current.profile2Enabled
    var nextP2Name = current.profile2Name
    var nextP2AutoDelete = current.profile2AutoDeleteDays
    var nextP2LastUsed = current.profile2LastUsedAt
    var nextIncPinHash = current.incPinHash
    var nextIncChannels = current.incChannels
    var nextIncPlaylists = current.incPlaylists
    var nextIncHidIds = current.incHiddenIds
    var nextIncHidSnaps = current.incHiddenSnapshots
    var nextIncFavIds = current.incFavoriteIds
    var nextIncFavSnaps = current.incFavoriteSnapshots
    var nextIncWatchCounts = current.incWatchCounts
    var nextIncRecentIds = current.incRecentIds
    var nextIncSyncOffsets = current.incChannelSyncOffsets

    val p2 = parsed.profile2
    if (p2 != null && (p2.enabled || p2.playlists.isNotEmpty() || p2.channels.isNotEmpty())) {
        restoredProfile2 = true
        nextP2Enabled = p2.enabled
        nextP2Name = p2.name
        nextP2AutoDelete = p2.autoDeleteDays
        nextP2LastUsed = if (p2.lastUsedAt > 0L) p2.lastUsedAt else System.currentTimeMillis()
        nextIncPinHash = p2.pinHash
        nextIncChannels = if (p2.channels.isNotEmpty()) p2.channels else current.incChannels
        if (p2.playlists.isNotEmpty()) {
            nextIncPlaylists = recomputeCounts(p2.playlists, nextIncChannels)
        }
        val (incHidPair, incFavPair) = mergeBackupScopeLists(
            impFavs = p2.favorites,
            impHid = p2.hidden,
            baseChannels = nextIncChannels,
            baseHidIds = emptySet(),
            baseHidSnaps = emptyMap(),
            baseFavIds = emptySet(),
            baseFavSnaps = emptyMap(),
            targetScope = PlaylistScope.INCOGNITO
        )
        nextIncHidIds = incHidPair.first
        nextIncHidSnaps = incHidPair.second
        nextIncFavIds = incFavPair.first
        nextIncFavSnaps = incFavPair.second
        nextIncWatchCounts = p2.watchCounts
        p2.recentIds?.let { nextIncRecentIds = it.take(CatalogData.MAX_RECENT_DISPLAY) }
        p2.channelSyncOffsets?.let { nextIncSyncOffsets = it }
    }

    withContext(Dispatchers.IO) {
        prefsRepo.savePlaylists(PlaylistScope.STANDARD, nextPlaylists)
        prefsRepo.saveCachedChannels(PlaylistScope.STANDARD, nextChannels, favPair.first)
        prefsRepo.saveFileChannels(
            PlaylistScope.STANDARD,
            nextChannels.filter { ch -> nextPlaylists.any { it.id == ch.playlistId && it.sourceType == "file" } }
        )
        prefsRepo.saveHiddenIds(PlaylistScope.STANDARD, hidPair.first)
        prefsRepo.saveHiddenSnapshots(PlaylistScope.STANDARD, hidPair.second)
        prefsRepo.saveFavorites(PlaylistScope.STANDARD, favPair.first)
        prefsRepo.saveFavoriteSnapshots(PlaylistScope.STANDARD, favPair.second)
        prefsRepo.saveRecent(PlaylistScope.STANDARD, nextRecentIds)
        prefsRepo.saveWatchCounts(PlaylistScope.STANDARD, nextWatchCounts)
        prefsRepo.saveChannelSyncOffsets(PlaylistScope.STANDARD, nextSyncOffsets)
        if (nextLastScanAt > 0L) prefsRepo.saveLastScanAt(nextLastScanAt)

        prefsRepo.saveSelectedLanguages(nextLangs)
        prefsRepo.saveDisabledCategories(nextDisabledCats)
        prefsRepo.saveDisabledBrandGroups(nextDisabledBrands)
        prefsRepo.saveSidebarPinned(nextPinned)
        prefsRepo.saveScanMode(nextScanMode)
        prefsRepo.saveScanIntervalDays(nextScanDays)
        prefsRepo.saveThumbnailSize(nextThumbSize)
        prefsRepo.saveMaxLatencyMs(nextMaxLatency)
        prefsRepo.savePlayerStep2Mode(nextStep2)
        prefsRepo.savePlayerStep3Mode(nextStep3)
        prefsRepo.savePlayerStep4Mode(nextStep4)
        prefsRepo.savePlayerControlsTimeoutSeconds(nextTimeout)
        prefsRepo.saveShowHomeFavorites(nextShowFav)
        prefsRepo.saveShowHomeFrequent(nextShowFreq)
        prefsRepo.saveShowHomeRecent(nextShowRec)
        prefsRepo.saveShowHomeCategories(nextShowCats)
        prefsRepo.saveCustomBrandRowsEnabled(nextBrandRows)
        prefsRepo.saveErrorSkipSeconds(nextErrSkip)
        prefsRepo.saveShowSkipNowButton(nextShowSkip)
        prefsRepo.saveShowStayHereButton(nextShowStay)

        if (restoredProfile2) {
            prefsRepo.saveProfile2Enabled(nextP2Enabled)
            prefsRepo.saveProfile2Name(nextP2Name)
            prefsRepo.saveProfile2AutoDeleteDays(nextP2AutoDelete)
            prefsRepo.saveProfile2LastUsedAt(nextP2LastUsed)
            prefsRepo.saveIncognitoPinHash(nextIncPinHash)
            prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, nextIncPlaylists)
            prefsRepo.saveCachedChannels(PlaylistScope.INCOGNITO, nextIncChannels, nextIncFavIds)
            prefsRepo.saveFileChannels(
                PlaylistScope.INCOGNITO,
                nextIncChannels.filter { ch -> nextIncPlaylists.any { it.id == ch.playlistId && it.sourceType == "file" } }
            )
            prefsRepo.saveHiddenIds(PlaylistScope.INCOGNITO, nextIncHidIds)
            prefsRepo.saveHiddenSnapshots(PlaylistScope.INCOGNITO, nextIncHidSnaps)
            prefsRepo.saveFavorites(PlaylistScope.INCOGNITO, nextIncFavIds)
            prefsRepo.saveFavoriteSnapshots(PlaylistScope.INCOGNITO, nextIncFavSnaps)
            prefsRepo.saveWatchCounts(PlaylistScope.INCOGNITO, nextIncWatchCounts)
            prefsRepo.saveRecent(PlaylistScope.INCOGNITO, nextIncRecentIds)
            prefsRepo.saveChannelSyncOffsets(PlaylistScope.INCOGNITO, nextIncSyncOffsets)
        }
    }

    val nextSnapshot = BackupAppSnapshot(
        playlists = nextPlaylists,
        channels = nextChannels,
        favoriteIds = favPair.first,
        favorites = current.favorites,
        favoriteSnapshots = favPair.second,
        hiddenIds = hidPair.first,
        hidden = current.hidden,
        hiddenSnapshots = hidPair.second,
        recentIds = nextRecentIds,
        watchCounts = nextWatchCounts,
        channelSyncOffsets = nextSyncOffsets,
        lastScanAt = nextLastScanAt,
        selectedLanguages = nextLangs,
        disabledCategories = nextDisabledCats,
        disabledBrandGroups = nextDisabledBrands,
        sidebarPinned = nextPinned,
        scanMode = nextScanMode,
        scanIntervalDays = nextScanDays,
        thumbnailSize = nextThumbSize,
        maxLatencyMs = nextMaxLatency,
        playerStep2Mode = nextStep2,
        playerStep3Mode = nextStep3,
        playerStep4Mode = nextStep4,
        playerControlsTimeoutSeconds = nextTimeout,
        showHomeFavorites = nextShowFav,
        showHomeFrequent = nextShowFreq,
        showHomeRecent = nextShowRec,
        showHomeCategories = nextShowCats,
        customBrandRowsEnabled = nextBrandRows,
        errorSkipSeconds = nextErrSkip,
        showSkipNowButton = nextShowSkip,
        showStayHereButton = nextShowStay,
        profile2Enabled = nextP2Enabled,
        profile2Name = nextP2Name,
        profile2AutoDeleteDays = nextP2AutoDelete,
        profile2LastUsedAt = nextP2LastUsed,
        incPinHash = nextIncPinHash,
        incPlaylists = nextIncPlaylists,
        incChannels = nextIncChannels,
        incFavoriteIds = nextIncFavIds,
        incFavorites = current.incFavorites,
        incFavoriteSnapshots = nextIncFavSnaps,
        incHiddenIds = nextIncHidIds,
        incHidden = current.incHidden,
        incHiddenSnapshots = nextIncHidSnaps,
        incWatchCounts = nextIncWatchCounts,
        incRecentIds = nextIncRecentIds,
        incChannelSyncOffsets = nextIncSyncOffsets
    )

    val parts = ArrayList<String>()
    if (parsed.playlists.isNotEmpty()) parts.add("${parsed.playlists.size} playlist(s)")
    if (parsed.channels.isNotEmpty()) parts.add("${parsed.channels.size} channel(s)")
    parts.add("${parsed.favorites.size} favorite(s)")
    parts.add("${parsed.hidden.size} hidden")
    if (parsed.settings != null) parts.add("settings")
    if (restoredProfile2) parts.add("$nextP2Name (${nextIncChannels.size} ch)")

    return Result.success(
        RestoredBackupOutcome(
            next = nextSnapshot,
            restoredProfile2 = restoredProfile2,
            summaryMessage = "Restored ${entry.name}: ${parts.joinToString(", ")}."
        )
    )
}
