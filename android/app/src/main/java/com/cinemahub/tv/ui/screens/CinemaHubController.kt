package com.cinemahub.tv.ui.screens

import android.content.Context
import com.cinemahub.tv.data.BackupStorage
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.ChannelStatus
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.data.IptvPlaylist
import com.cinemahub.tv.data.MediaServerClient
import com.cinemahub.tv.data.NavSection
import com.cinemahub.tv.data.PlaylistScope
import com.cinemahub.tv.data.PreferencesRepository
import com.cinemahub.tv.data.ScanProgress
import com.cinemahub.tv.data.isSafeHttpUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val MAX_SCAN_BATCH_SIZE = 500

internal fun fetchEpgForScope(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    serverClient: MediaServerClient,
    targetScope: PlaylistScope,
    targetPlaylists: List<IptvPlaylist>
) {
    val urls = targetPlaylists
        .filter { it.enabled }
        .flatMap { listOfNotNull(it.epgUrl) + it.detectedEpgUrls }
        .filter { isSafeHttpUrl(it) }
        .distinct()
        .take(3)
    if (urls.isEmpty()) return

    val target = state.scopeState(targetScope)
    scope.launch {
        for (url in urls) {
            val parsed = serverClient.fetchEpg(url)
            if (parsed.isNotEmpty()) {
                val next = HashMap(target.epgMap)
                parsed.forEach { (k, v) -> next[k] = v }
                target.epgMap = next
            }
        }
    }
}

internal fun startChannelScan(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    targetScope: PlaylistScope,
    onlyIds: Set<String>? = null,
    maxProbeCount: Int? = MAX_SCAN_BATCH_SIZE,
    continueUntestedOnly: Boolean = false
) {
    val target = state.scopeState(targetScope)
    target.scanJob?.cancel()

    target.scanJob = scope.launch {
        val sourcePls = target.playlists
        val existingChs = target.channels
        val targets = sourcePls.filter { it.enabled && (onlyIds == null || onlyIds.contains(it.id)) }
        if (targets.isEmpty()) return@launch

        val activeFavs = target.favoriteIds
        val activeSnapshots = target.favoriteSnapshots
        val recentSet = if (targetScope == PlaylistScope.INCOGNITO) emptySet() else target.recentIds.toHashSet()
        var updatedPls = sourcePls
        val targetIds = targets.mapTo(HashSet()) { it.id }
        var merged: List<IptvChannel>
        val probePoolIds: Set<String>

        if (!continueUntestedOnly) {
            target.scanProgress = ScanProgress(active = true, label = "Loading ${targets.size} playlist(s)...", checked = 0, total = targets.size)

            val replacedIds = HashSet<String>()
            val loadedList = ArrayList<IptvChannel>()

            for ((idx, pl) in targets.withIndex()) {
                if (pl.sourceType == "file") {
                    replacedIds.add(pl.id)
                    loadedList.addAll(existingChs.filter { it.playlistId == pl.id })
                } else {
                    runCatching { serverClient.fetchAndParsePlaylist(pl) }
                        .onSuccess { res ->
                            replacedIds.add(pl.id)
                            loadedList.addAll(res.channels)
                            updatedPls = updatedPls.map { item ->
                                if (item.id == pl.id) item.copy(
                                    detectedEpgUrls = if (res.epgUrls.isNotEmpty()) res.epgUrls else item.detectedEpgUrls,
                                    lastScannedAt = System.currentTimeMillis(),
                                    lastError = null
                                ) else item
                            }
                        }
                        .onFailure { err ->
                            updatedPls = updatedPls.map { item ->
                                if (item.id == pl.id) item.copy(
                                    lastScannedAt = System.currentTimeMillis(),
                                    lastError = err.message ?: "Failed to load"
                                ) else item
                            }
                        }
                }
                target.scanProgress = ScanProgress(active = true, label = "Loading playlists...", checked = idx + 1, total = targets.size)
            }

            val baseMerged = existingChs.filterNot { replacedIds.contains(it.playlistId) } + loadedList
            val presentIds = baseMerged.mapTo(HashSet()) { it.id }
            val preservedFavs = ArrayList<IptvChannel>()
            for (favId in activeFavs) {
                if (presentIds.contains(favId)) continue
                val kept = existingChs.firstOrNull { it.id == favId } ?: activeSnapshots[favId]
                if (kept != null) {
                    preservedFavs.add(kept)
                    presentIds.add(favId)
                }
            }
            merged = withContext(Dispatchers.Default) {
                CatalogData.dedupeChannels(baseMerged + preservedFavs, activeFavs).first
            }
            target.channels = merged
            target.playlists = recomputePlaylistCounts(updatedPls, merged)
            prefsRepo.savePlaylists(targetScope, target.playlists)

            fetchEpgForScope(state, scope, serverClient, targetScope, updatedPls)
            probePoolIds = replacedIds
        } else {
            merged = existingChs
            probePoolIds = targetIds
        }

        val rawCandidates = merged.filter { ch ->
            probePoolIds.contains(ch.playlistId) && (!continueUntestedOnly || ch.status == ChannelStatus.UNTESTED)
        }
        val prioritizedCandidates = rawCandidates.sortedByDescending { ch ->
            activeFavs.contains(ch.id) || recentSet.contains(ch.id)
        }
        val seenProbeUrls = HashSet<String>()
        val uniqueCandidates = ArrayList<IptvChannel>(prioritizedCandidates.size)
        for (ch in prioritizedCandidates) {
            if (seenProbeUrls.add(ch.streamUrl)) {
                uniqueCandidates.add(ch)
            }
        }
        val toProbe = if (maxProbeCount != null && maxProbeCount > 0) {
            uniqueCandidates.take(maxProbeCount)
        } else {
            uniqueCandidates
        }
        val totalUnique = toProbe.size
        val remainingAfterBatch = (uniqueCandidates.size - totalUnique).coerceAtLeast(0)
        if (totalUnique == 0) {
            target.scanProgress = ScanProgress()
            return@launch
        }

        var checked = 0
        var workingFound = 0
        var lastSavedWorking = 0
        var lastEmitChecked = 0
        var lastEmitAt = 0L
        var emittedFirst = false
        val results = HashMap<String, Pair<ChannelStatus, Pair<Long?, String?>>>()

        val initLabel = if (remainingAfterBatch > 0) {
            "Checking $totalUnique streams ($remainingAfterBatch more queued)..."
        } else {
            "Checking $totalUnique streams..."
        }
        target.scanProgress = ScanProgress(active = true, label = initLabel, checked = 0, total = totalUnique)

        try {
            serverClient.probeChannelsBatch(toProbe, concurrency = 16) { res ->
                results[res.url] = res.status to (res.latencyMs to res.reason)
                checked++
                if (res.status == ChannelStatus.WORKING) workingFound++

                val now = System.currentTimeMillis()
                val isWatching = state.activeWatch != null
                val shouldEmitFirst = !emittedFirst && (workingFound >= 8 || checked >= 12)
                val shouldEmitBatch = if (isWatching) {
                    (checked - lastEmitChecked >= 60) || (now - lastEmitAt >= 2_500L)
                } else {
                    (checked - lastEmitChecked >= 24) || (now - lastEmitAt >= 550L)
                }
                if (shouldEmitFirst || shouldEmitBatch || checked == totalUnique) {
                    emittedFirst = true
                    lastEmitChecked = checked
                    lastEmitAt = now
                    val resultsSnap = HashMap(results)
                    val baseList = merged
                    val curPls = withContext(Dispatchers.Main) { target.playlists }
                    val (deduped, removed, updatedPlsNext) = withContext(Dispatchers.Default) {
                        val updated = baseList.map { ch ->
                            val r = resultsSnap[ch.streamUrl]
                            if (r != null) ch.copy(
                                status = r.first,
                                latencyMs = r.second.first,
                                statusReason = r.second.second,
                                lastCheckedAt = now
                            ) else ch
                        }
                        val (u, rem) = CatalogData.dedupeChannels(updated, activeFavs)
                        Triple(u, rem, recomputePlaylistCounts(curPls, u))
                    }
                    merged = deduped
                    val label = buildString {
                        append("Checking streams… $workingFound working")
                        if (remainingAfterBatch > 0) append(" · $remainingAfterBatch queued")
                        if (removed > 0) append(" · $removed duplicates removed")
                    }
                    val progNext = ScanProgress(
                        active = true,
                        label = label,
                        checked = checked,
                        total = totalUnique,
                        workingFound = workingFound
                    )
                    val shouldSave = !isWatching && workingFound > 0 && (lastSavedWorking == 0 || workingFound - lastSavedWorking >= 60)
                    if (shouldSave) lastSavedWorking = workingFound
                    withContext(Dispatchers.Main) {
                        target.channels = deduped
                        target.playlists = updatedPlsNext
                        target.scanProgress = progNext
                        if (shouldSave) {
                            val latestF = target.favoriteIds
                            val latestR = if (targetScope == PlaylistScope.INCOGNITO) emptyList() else target.recentIds
                            scope.launch {
                                prefsRepo.saveCachedChannels(targetScope, deduped, latestF, latestR)
                            }
                        }
                    }
                }
            }
        } finally {
            state.lastScanEndedAt = System.currentTimeMillis()
            if (merged.isNotEmpty()) {
                val latestF = target.favoriteIds
                val latestR = if (targetScope == PlaylistScope.INCOGNITO) emptyList() else target.recentIds
                withContext(NonCancellable) {
                    runCatching { prefsRepo.saveCachedChannels(targetScope, merged, latestF, latestR) }
                    if (targetScope == PlaylistScope.STANDARD && onlyIds == null && merged.any { it.status == ChannelStatus.WORKING }) {
                        val now = System.currentTimeMillis()
                        state.lastScanAt = now
                        runCatching { prefsRepo.saveLastScanAt(now) }
                    }
                }
            }
            target.scanProgress = ScanProgress()
        }

        val latestFavs = target.favoriteIds
        val updatedSnaps = HashMap(target.favoriteSnapshots)
        var snapsChanged = false
        for (ch in merged) {
            if (latestFavs.contains(ch.id)) {
                updatedSnaps[ch.id] = ch
                snapsChanged = true
            }
        }
        if (snapsChanged) {
            target.favoriteSnapshots = updatedSnaps
            runCatching { prefsRepo.saveFavoriteSnapshots(targetScope, updatedSnaps) }
        }
    }
}

internal fun cancelActiveChannelScan(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope
) {
    state.lastScanEndedAt = System.currentTimeMillis()
    state.sidebarFocusGuard = true
    val target = state.scopeState(targetScope)
    target.scanJob?.cancel()
    target.scanProgress = ScanProgress()
    if (target.channels.isNotEmpty()) {
        val chSnap = target.channels
        val favSnap = target.favoriteIds
        val recSnap = if (targetScope == PlaylistScope.INCOGNITO) emptyList() else target.recentIds
        scope.launch {
            prefsRepo.saveCachedChannels(targetScope, chSnap, favSnap, recSnap)
        }
    }
    scope.launch {
        delay(240)
        state.sidebarFocusGuard = false
    }
}

internal fun handleAddPlaylistUrls(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    targetScope: PlaylistScope,
    name: String,
    rawUrlsText: String,
    epgUrl: String
) {
    val extracted = CatalogData.extractPlaylistLinks(rawUrlsText, name)
    if (extracted.isEmpty()) return
    val target = state.scopeState(targetScope)
    val existingUrls = target.playlists
        .filter { it.sourceType == "url" && it.url.isNotBlank() }
        .mapTo(HashSet()) { CatalogData.normalizeStreamUrl(it.url) }
    val cleanEpg = epgUrl.trim().ifBlank { null }?.takeIf { isSafeHttpUrl(it) }
    val now = System.currentTimeMillis()
    val newPlaylists = ArrayList<IptvPlaylist>()
    for ((label, link) in extracted) {
        val norm = CatalogData.normalizeStreamUrl(link)
        if (!existingUrls.add(norm)) continue
        val idx = newPlaylists.size
        newPlaylists.add(
            IptvPlaylist(
                id = "pl-${targetScope.name.lowercase()}-$now-$idx",
                name = label.ifBlank { "Custom Playlist ${idx + 1}" },
                url = link,
                sourceType = "url",
                scope = targetScope,
                enabled = true,
                epgUrl = cleanEpg
            )
        )
    }
    if (newPlaylists.isEmpty()) return
    val addedIds = newPlaylists.mapTo(HashSet()) { it.id }
    scope.launch {
        target.playlists = newPlaylists + target.playlists
        prefsRepo.savePlaylists(targetScope, target.playlists)
        startChannelScan(state, scope, prefsRepo, serverClient, targetScope, onlyIds = addedIds)
    }
}

internal fun handleImportPlaylistFiles(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    targetScope: PlaylistScope,
    files: List<Pair<String, String>>
) {
    if (files.isEmpty()) return
    val now = System.currentTimeMillis()
    val addedPlaylists = ArrayList<IptvPlaylist>()
    val addedChannels = ArrayList<IptvChannel>()
    val addedIds = HashSet<String>()

    for ((idx, pair) in files.withIndex()) {
        val (fileName, content) = pair
        val plId = "pl-${targetScope.name.lowercase()}-file-$now-$idx"
        val basePl = IptvPlaylist(
            id = plId,
            name = fileName.replace(Regex("\\.(m3u8?|txt)$", RegexOption.IGNORE_CASE), "").ifBlank { "Imported Playlist" },
            url = "",
            sourceType = "file",
            fileName = fileName,
            scope = targetScope,
            enabled = true
        )
        val parsed = serverClient.parseM3uText(content, basePl)
        if (parsed.channels.isEmpty()) continue
        addedPlaylists.add(basePl.copy(detectedEpgUrls = parsed.epgUrls, channelCount = parsed.channels.size))
        addedChannels.addAll(parsed.channels)
        addedIds.add(plId)
    }
    if (addedPlaylists.isEmpty()) return

    val target = state.scopeState(targetScope)
    scope.launch {
        target.playlists = addedPlaylists + target.playlists
        target.channels = target.channels + addedChannels
        prefsRepo.savePlaylists(targetScope, target.playlists)
        prefsRepo.saveFileChannels(targetScope, target.channels.filter { ch ->
            target.playlists.any { it.id == ch.playlistId && it.sourceType == "file" }
        })
        startChannelScan(state, scope, prefsRepo, serverClient, targetScope, onlyIds = addedIds)
    }
}

internal fun toggleFavoriteChannel(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    channelId: String
) {
    val target = state.scopeState(targetScope)
    scope.launch {
        val removing = target.favoriteIds.contains(channelId)
        target.favoriteIds = if (removing) target.favoriteIds - channelId else target.favoriteIds + channelId
        val nextSnaps = if (removing) {
            target.favoriteSnapshots - channelId
        } else {
            val ch = target.channels.firstOrNull { it.id == channelId }
            if (ch != null) target.favoriteSnapshots + (channelId to ch) else target.favoriteSnapshots
        }
        target.favoriteSnapshots = nextSnaps
        prefsRepo.saveFavorites(targetScope, target.favoriteIds)
        prefsRepo.saveFavoriteSnapshots(targetScope, nextSnaps)
    }
}

internal fun hideScopeChannel(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    channelId: String
) {
    val target = state.scopeState(targetScope)
    scope.launch {
        val targetCh = target.channels.firstOrNull { it.id == channelId } ?: target.favoriteSnapshots[channelId]
        target.hiddenIds = target.hiddenIds + channelId
        if (targetCh != null) {
            target.hiddenSnapshots = target.hiddenSnapshots + (channelId to targetCh)
            prefsRepo.saveHiddenSnapshots(targetScope, target.hiddenSnapshots)
        }
        target.favoriteIds = target.favoriteIds - channelId
        target.favoriteSnapshots = target.favoriteSnapshots - channelId
        target.watchCounts = target.watchCounts - channelId
        prefsRepo.saveHiddenIds(targetScope, target.hiddenIds)
        prefsRepo.saveFavorites(targetScope, target.favoriteIds)
        prefsRepo.saveFavoriteSnapshots(targetScope, target.favoriteSnapshots)
        if (targetScope == PlaylistScope.STANDARD) {
            target.recentIds = target.recentIds.filterNot { it == channelId }
            prefsRepo.saveRecent(PlaylistScope.STANDARD, target.recentIds)
        }
        prefsRepo.saveWatchCounts(targetScope, target.watchCounts)
    }
}

internal fun unhideScopeChannel(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope,
    channelId: String
) {
    val target = state.scopeState(targetScope)
    scope.launch {
        val item = target.channels.firstOrNull { it.id == channelId } ?: target.hiddenSnapshots[channelId]
        val normUrl = item?.streamUrl?.let { CatalogData.normalizeStreamUrl(it) }.orEmpty()
        val matchIds = HashSet<String>().apply {
            add(channelId)
            if (normUrl.isNotEmpty()) {
                target.channels.forEach { if (CatalogData.normalizeStreamUrl(it.streamUrl) == normUrl) add(it.id) }
                target.hiddenSnapshots.forEach { (id, snap) -> if (CatalogData.normalizeStreamUrl(snap.streamUrl) == normUrl) add(id) }
            }
        }
        target.hiddenIds = target.hiddenIds - matchIds
        target.hiddenSnapshots = target.hiddenSnapshots.filterKeys { !matchIds.contains(it) }
        prefsRepo.saveHiddenIds(targetScope, target.hiddenIds)
        prefsRepo.saveHiddenSnapshots(targetScope, target.hiddenSnapshots)
    }
}

internal fun restoreAllHiddenChannels(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    targetScope: PlaylistScope
) {
    val target = state.scopeState(targetScope)
    scope.launch {
        target.hiddenIds = emptySet()
        target.hiddenSnapshots = emptyMap()
        prefsRepo.saveHiddenIds(targetScope, emptySet())
        prefsRepo.saveHiddenSnapshots(targetScope, emptyMap())
    }
}

internal fun deleteProfile2Data(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository
) {
    state.inc.playlists = emptyList()
    state.inc.channels = emptyList()
    state.inc.favoriteIds = emptySet()
    state.inc.favoriteSnapshots = emptyMap()
    state.inc.hiddenIds = emptySet()
    state.inc.hiddenSnapshots = emptyMap()
    state.inc.watchCounts = emptyMap()
    state.inc.recentIds = emptyList()
    state.inc.channelSyncOffsets = emptyMap()
    state.inc.epgMap = emptyMap()
    state.incPinHash = null
    state.incUnlocked = false
    state.profile2Enabled = false
    state.profile2Name = "Profile 2"
    state.profile2AutoDeleteDays = 0
    state.profile2LastUsedAt = 0L
    if (state.nav == NavSection.INCOGNITO) {
        state.nav = NavSection.HOME
        state.contentEntryFocusTick++
    }
    scope.launch { prefsRepo.deleteProfile2All() }
}

internal fun touchProfile2LastUsed(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository
) {
    val now = System.currentTimeMillis()
    state.profile2LastUsedAt = now
    scope.launch { prefsRepo.saveProfile2LastUsedAt(now) }
}

internal suspend fun runProgressiveAppBoot(
    state: CinemaHubUiState,
    scope: CoroutineScope,
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    context: Context
) {
    val boot = runCatching { prefsRepo.loadFastBootData() }.getOrNull()
    if (boot == null) {
        state.bootLoaded = true
        return
    }
    state.scanMode = boot.scanMode
    state.scanIntervalDays = boot.scanIntervalDays
    state.lastScanAt = boot.lastScanAt
    state.thumbnailSize = boot.thumbnailSize
    state.maxLatencyMs = boot.maxLatencyMs
    state.playerStep2Mode = boot.playerStep2Mode
    state.playerStep3Mode = boot.playerStep3Mode
    state.playerStep4Mode = boot.playerStep4Mode
    state.playerControlsTimeoutSeconds = boot.playerControlsTimeoutSeconds
    state.showHomeFavorites = boot.showHomeFavorites
    state.showHomeFrequent = boot.showHomeFrequent
    state.showHomeRecent = boot.showHomeRecent
    state.showHomeCategories = boot.showHomeCategories
    state.customBrandRowsEnabled = boot.customBrandRowsEnabled
    state.disabledBrandGroups = boot.disabledBrandGroups
    state.disabledCategories = boot.disabledCategories
    state.sidebarPinned = boot.sidebarPinned
    state.errorSkipSeconds = boot.errorSkipSeconds
    state.showSkipNowButton = boot.showSkipNowButton
    state.showStayHereButton = boot.showStayHereButton

    state.std.playlists = boot.playlists
    state.std.favoriteIds = boot.favoriteIds
    state.std.favoriteSnapshots = boot.favoriteSnapshots
    state.std.recentIds = boot.recentIds
    state.std.watchCounts = boot.watchCounts
    state.std.channelSyncOffsets = boot.channelSyncOffsets
    state.std.hiddenIds = boot.hiddenIds
    state.std.hiddenSnapshots = boot.hiddenSnapshots
    state.selectedLanguages = boot.selectedLanguages

    val fastPreview = if (boot.homePreviewChannels.isNotEmpty()) {
        boot.homePreviewChannels
    } else {
        boot.favoriteSnapshots.values.toList()
    }
    if (fastPreview.isNotEmpty()) {
        state.std.channels = fastPreview
        state.std.playlists = recomputePlaylistCounts(boot.playlists, fastPreview)
    }

    state.profile2Enabled = boot.profile2Enabled
    state.profile2Name = boot.profile2Name
    state.profile2AutoDeleteDays = boot.profile2AutoDeleteDays
    state.profile2LastUsedAt = boot.profile2LastUsedAt

    val expired = state.profile2Enabled &&
        state.profile2AutoDeleteDays > 0 &&
        state.profile2LastUsedAt > 0L &&
        (System.currentTimeMillis() - state.profile2LastUsedAt) >= state.profile2AutoDeleteDays * 86_400_000L

    state.backupFolder = BackupStorage.resolveFolder(
        context = context,
        savedId = boot.backupFolderId,
        savedPath = boot.backupFolderPath,
        savedLabel = boot.backupFolderLabel
    )

    if (expired) {
        deleteProfile2Data(state, scope, prefsRepo)
    } else {
        state.inc.playlists = boot.incPlaylists
        state.inc.favoriteIds = boot.incFavoriteIds
        state.inc.favoriteSnapshots = boot.incFavoriteSnapshots
        state.inc.hiddenIds = boot.incHiddenIds
        state.inc.hiddenSnapshots = boot.incHiddenSnapshots
        state.inc.watchCounts = boot.incWatchCounts
        state.inc.recentIds = boot.incRecentIds
        state.inc.channelSyncOffsets = boot.incChannelSyncOffsets
        state.incPinHash = boot.incPinHash
    }

    state.bootLoaded = true

    val fullStd = runCatching {
        val fullStdCached = prefsRepo.loadCachedChannels(PlaylistScope.STANDARD)
        fullStdCached.ifEmpty { prefsRepo.loadFileChannels(PlaylistScope.STANDARD) }
    }.getOrDefault(emptyList())
    if (fullStd.isNotEmpty() && !state.std.scanProgress.active) {
        val updatedPls = withContext(Dispatchers.Default) {
            recomputePlaylistCounts(boot.playlists, fullStd)
        }
        state.std.channels = fullStd
        state.std.playlists = updatedPls
    }

    if (state.std.channels.isNotEmpty()) {
        if (state.std.favoriteIds.isNotEmpty()) {
            val nextFavSnaps = HashMap(state.std.favoriteSnapshots)
            var favChanged = false
            for (ch in state.std.channels) {
                if (state.std.favoriteIds.contains(ch.id) && !nextFavSnaps.containsKey(ch.id)) {
                    nextFavSnaps[ch.id] = ch
                    favChanged = true
                }
            }
            if (favChanged) {
                state.std.favoriteSnapshots = nextFavSnaps
                runCatching { prefsRepo.saveFavoriteSnapshots(PlaylistScope.STANDARD, nextFavSnaps) }
            }
        }
        if (state.std.hiddenIds.isNotEmpty()) {
            val nextHidSnaps = HashMap(state.std.hiddenSnapshots)
            var hidChanged = false
            for (ch in state.std.channels) {
                if (state.std.hiddenIds.contains(ch.id) && !nextHidSnaps.containsKey(ch.id)) {
                    nextHidSnaps[ch.id] = ch
                    hidChanged = true
                }
            }
            if (hidChanged) {
                state.std.hiddenSnapshots = nextHidSnaps
                runCatching { prefsRepo.saveHiddenSnapshots(PlaylistScope.STANDARD, nextHidSnaps) }
            }
        }
    }

    val hasWorkingData = state.std.channels.any { it.status == ChannelStatus.WORKING }
    if (hasWorkingData && state.lastScanAt == 0L) {
        val now = System.currentTimeMillis()
        state.lastScanAt = now
        runCatching { prefsRepo.saveLastScanAt(now) }
    }

    val intervalMs = state.scanIntervalDays.coerceAtLeast(1) * 86_400_000L
    val shouldScan = state.std.playlists.any { it.enabled } && (
        state.scanMode == "on_launch" ||
            (state.scanMode == "first_time" && state.lastScanAt == 0L && !hasWorkingData) ||
            (state.scanMode == "every_n_days" && (state.lastScanAt == 0L || (System.currentTimeMillis() - state.lastScanAt) >= intervalMs))
        )
    if (shouldScan) {
        startChannelScan(state, scope, prefsRepo, serverClient, PlaylistScope.STANDARD)
    }

    if (!expired && (boot.profile2Enabled || boot.incPlaylists.isNotEmpty())) {
        scope.launch(Dispatchers.IO) {
            val fullInc = runCatching {
                val incCached = prefsRepo.loadCachedChannels(PlaylistScope.INCOGNITO)
                incCached.ifEmpty { prefsRepo.loadFileChannels(PlaylistScope.INCOGNITO) }
            }.getOrDefault(emptyList())
            if (fullInc.isNotEmpty()) {
                val incPlsUpdated = recomputePlaylistCounts(boot.incPlaylists, fullInc)
                withContext(Dispatchers.Main) {
                    if (!state.inc.scanProgress.active && state.inc.channels.isEmpty()) {
                        state.inc.channels = fullInc
                        state.inc.playlists = incPlsUpdated
                    }
                }
            }
        }
    }
}
