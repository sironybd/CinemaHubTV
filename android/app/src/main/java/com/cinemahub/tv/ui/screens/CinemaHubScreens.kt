package com.cinemahub.tv.ui.screens

import android.app.Activity
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.cinemahub.tv.R
import com.cinemahub.tv.data.BackupFileEntry
import com.cinemahub.tv.data.BackupFolderOption
import com.cinemahub.tv.data.BackupStorage
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.ChannelStatus
import com.cinemahub.tv.data.CrashDiagnostics
import com.cinemahub.tv.data.CrashReport
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.data.IptvPlaylist
import com.cinemahub.tv.data.MediaServerClient
import com.cinemahub.tv.data.NavSection
import com.cinemahub.tv.data.PlaylistScope
import com.cinemahub.tv.data.PreferencesRepository
import com.cinemahub.tv.data.ScanProgress
import com.cinemahub.tv.data.isSafeHttpUrl
import com.cinemahub.tv.ui.theme.CinemaBlack
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRail
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_SCAN_BATCH_SIZE = 500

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
    var latestCrashReport by remember { mutableStateOf(initialCrashReport) }
    var showCrashDialog by remember { mutableStateOf(initialCrashReport != null) }

    var nav by remember { mutableStateOf(NavSection.HOME) }
    var selectedCategory by remember { mutableStateOf("All") }
    var searchQuery by remember { mutableStateOf("") }
    var scanMode by remember { mutableStateOf("first_time") }
    var scanIntervalDays by remember { mutableStateOf(7) }
    var lastScanAt by remember { mutableLongStateOf(0L) }
    var thumbnailSize by remember { mutableStateOf("medium") }
    var maxLatencyMs by remember { mutableStateOf(0) }
    var playerStep2Mode by remember { mutableStateOf("recent") }
    var playerStep3Mode by remember { mutableStateOf("category") }
    var playerStep4Mode by remember { mutableStateOf("all") }
    var playerControlsTimeoutSeconds by remember { mutableStateOf(10) }
    var showHomeFavorites by remember { mutableStateOf(true) }
    var showHomeFrequent by remember { mutableStateOf(true) }
    var showHomeRecent by remember { mutableStateOf(true) }
    var showHomeCategories by remember { mutableStateOf(true) }
    var customBrandRowsEnabled by remember { mutableStateOf(true) }
    var disabledBrandGroups by remember { mutableStateOf<Set<String>>(emptySet()) }
    var errorSkipSeconds by remember { mutableStateOf(3) }
    var showSkipNowButton by remember { mutableStateOf(true) }
    var showStayHereButton by remember { mutableStateOf(true) }
    var bootLoaded by remember { mutableStateOf(false) }
    var sidebarExpanded by remember { mutableStateOf(false) }
    var sidebarMoreOpen by remember { mutableStateOf(false) }
    var sidebarFocusGuard by remember { mutableStateOf(false) }
    var sidebarFocusArmed by remember { mutableStateOf(false) }
    var contentEntryFocusTick by remember { mutableIntStateOf(0) }
    var lastScanEndedAt by remember { mutableLongStateOf(0L) }
    var activeSidebarFilter by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var backupStatusMsg by remember { mutableStateOf<String?>(null) }
    var backupErrorMsg by remember { mutableStateOf<String?>(null) }
    var backupFolder by remember { mutableStateOf<BackupFolderOption>(BackupStorage.defaultFolderOption()) }
    var showBackupFolderPicker by remember { mutableStateOf(false) }
    var showBackupFileChooser by remember { mutableStateOf(false) }
    var availableBackupFiles by remember { mutableStateOf<List<BackupFileEntry>>(emptyList()) }
    var backExitPromptAt by remember { mutableLongStateOf(0L) }
    val focusManager = LocalFocusManager.current
    val sidebarRequesters = remember { HashMap<String, FocusRequester>() }
    val sidebarScrollState = rememberScrollState()
    var focusedSidebarKey by remember { mutableStateOf("nav:home") }

    // Standard IPTV state
    var playlists by remember { mutableStateOf<List<IptvPlaylist>>(CatalogData.defaultPlaylists) }
    var channels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var favoriteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var favoriteSnapshots by remember { mutableStateOf<Map<String, IptvChannel>>(emptyMap()) }
    var recentIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var watchCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var channelSyncOffsets by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var hiddenIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var hiddenSnapshots by remember { mutableStateOf<Map<String, IptvChannel>>(emptyMap()) }
    var selectedLanguages by remember { mutableStateOf(CatalogData.DEFAULT_SELECTED_LANGUAGES) }
    var disabledCategories by remember { mutableStateOf<Set<String>>(emptySet()) }
    var sidebarPinned by remember { mutableStateOf<List<String>>(emptyList()) }
    var epgMap by remember { mutableStateOf<Map<String, List<EpgProgram>>>(emptyMap()) }
    var scanProgress by remember { mutableStateOf(ScanProgress()) }
    var stdScanJob by remember { mutableStateOf<Job?>(null) }

    // Completely isolated Incognito state
    var incPlaylists by remember { mutableStateOf<List<IptvPlaylist>>(emptyList()) }
    var incChannels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var incFavoriteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var incFavoriteSnapshots by remember { mutableStateOf<Map<String, IptvChannel>>(emptyMap()) }
    var incHiddenIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var incHiddenSnapshots by remember { mutableStateOf<Map<String, IptvChannel>>(emptyMap()) }
    var incWatchCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var incRecentIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var incChannelSyncOffsets by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var incEpgMap by remember { mutableStateOf<Map<String, List<EpgProgram>>>(emptyMap()) }
    var incScanProgress by remember { mutableStateOf(ScanProgress()) }
    var incPinHash by remember { mutableStateOf<String?>(null) }
    var incUnlocked by remember { mutableStateOf(false) }
    var incScanJob by remember { mutableStateOf<Job?>(null) }
    var profile2Enabled by remember { mutableStateOf(false) }
    var profile2Name by remember { mutableStateOf("Profile 2") }
    var profile2AutoDeleteDays by remember { mutableStateOf(0) }
    var profile2LastUsedAt by remember { mutableLongStateOf(0L) }

    var activeWatch by remember { mutableStateOf<Pair<IptvChannel, PlaylistScope>?>(null) }

    LaunchedEffect(backExitPromptAt) {
        if (backExitPromptAt > 0L) {
            delay(2500)
            backExitPromptAt = 0L
        }
    }

    fun recomputeCounts(pls: List<IptvPlaylist>, chs: List<IptvChannel>): List<IptvPlaylist> {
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

    fun fetchEpgFor(targetScope: PlaylistScope, targetPlaylists: List<IptvPlaylist>) {
        val urls = targetPlaylists
            .filter { it.enabled }
            .flatMap { listOfNotNull(it.epgUrl) + it.detectedEpgUrls }
            .filter { isSafeHttpUrl(it) }
            .distinct()
            .take(3)
        if (urls.isEmpty()) return

        scope.launch {
            for (url in urls) {
                val parsed = serverClient.fetchEpg(url)
                if (parsed.isNotEmpty()) {
                    if (targetScope == PlaylistScope.INCOGNITO) {
                        val next = HashMap(incEpgMap)
                        parsed.forEach { (k, v) -> next[k] = v }
                        incEpgMap = next
                    } else {
                        val next = HashMap(epgMap)
                        parsed.forEach { (k, v) -> next[k] = v }
                        epgMap = next
                    }
                }
            }
        }
    }

    fun startScan(
        targetScope: PlaylistScope,
        onlyIds: Set<String>? = null,
        maxProbeCount: Int? = MAX_SCAN_BATCH_SIZE,
        continueUntestedOnly: Boolean = false
    ) {
        val existingJob = if (targetScope == PlaylistScope.INCOGNITO) incScanJob else stdScanJob
        existingJob?.cancel()

        val job = scope.launch {
            val sourcePls = if (targetScope == PlaylistScope.INCOGNITO) incPlaylists else playlists
            val existingChs = if (targetScope == PlaylistScope.INCOGNITO) incChannels else channels
            val targets = sourcePls.filter { it.enabled && (onlyIds == null || onlyIds.contains(it.id)) }
            if (targets.isEmpty()) return@launch

            val setProg: (ScanProgress) -> Unit = { p ->
                if (targetScope == PlaylistScope.INCOGNITO) incScanProgress = p else scanProgress = p
            }

            val activeFavs = if (targetScope == PlaylistScope.INCOGNITO) incFavoriteIds else favoriteIds
            val activeSnapshots = if (targetScope == PlaylistScope.INCOGNITO) incFavoriteSnapshots else favoriteSnapshots
            val recentSet = if (targetScope == PlaylistScope.INCOGNITO) emptySet() else recentIds.toHashSet()
            var updatedPls = sourcePls
            val targetIds = targets.mapTo(HashSet()) { it.id }
            var merged: List<IptvChannel>
            val probePoolIds: Set<String>

            if (!continueUntestedOnly) {
                setProg(ScanProgress(active = true, label = "Loading ${targets.size} playlist(s)...", checked = 0, total = targets.size))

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
                                // Keep existing channels (including favorites) untouched when a playlist server is unreachable
                                updatedPls = updatedPls.map { item ->
                                    if (item.id == pl.id) item.copy(
                                        lastScannedAt = System.currentTimeMillis(),
                                        lastError = err.message ?: "Failed to load"
                                    ) else item
                                }
                            }
                    }
                    setProg(ScanProgress(active = true, label = "Loading playlists...", checked = idx + 1, total = targets.size))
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
                if (targetScope == PlaylistScope.INCOGNITO) {
                    incChannels = merged
                    incPlaylists = recomputeCounts(updatedPls, merged)
                    prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, incPlaylists)
                } else {
                    channels = merged
                    playlists = recomputeCounts(updatedPls, merged)
                    prefsRepo.savePlaylists(PlaylistScope.STANDARD, playlists)
                }

                // Start EPG fetch in background while probing streams
                fetchEpgFor(targetScope, updatedPls)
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
                setProg(ScanProgress())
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
            setProg(ScanProgress(active = true, label = initLabel, checked = 0, total = totalUnique))

            try {
                serverClient.probeChannelsBatch(toProbe, concurrency = 16) { res ->
                    results[res.url] = res.status to (res.latencyMs to res.reason)
                    checked++
                    if (res.status == ChannelStatus.WORKING) workingFound++

                    val now = System.currentTimeMillis()
                    val isWatching = activeWatch != null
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
                        val curPls = withContext(Dispatchers.Main) {
                            if (targetScope == PlaylistScope.INCOGNITO) incPlaylists else playlists
                        }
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
                            Triple(u, rem, recomputeCounts(curPls, u))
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
                            if (targetScope == PlaylistScope.INCOGNITO) {
                                incChannels = deduped
                                incPlaylists = updatedPlsNext
                            } else {
                                channels = deduped
                                playlists = updatedPlsNext
                            }
                            setProg(progNext)
                            if (shouldSave) {
                                val latestF = if (targetScope == PlaylistScope.INCOGNITO) incFavoriteIds else favoriteIds
                                val latestR = if (targetScope == PlaylistScope.INCOGNITO) emptyList() else recentIds
                                scope.launch {
                                    prefsRepo.saveCachedChannels(targetScope, deduped, latestF, latestR)
                                }
                            }
                        }
                    }
                }
            } finally {
                // Always persist partial/completed working channels without throwing CancellationException
                lastScanEndedAt = System.currentTimeMillis()
                if (merged.isNotEmpty()) {
                    val latestF = if (targetScope == PlaylistScope.INCOGNITO) incFavoriteIds else favoriteIds
                    val latestR = if (targetScope == PlaylistScope.INCOGNITO) emptyList() else recentIds
                    withContext(kotlinx.coroutines.NonCancellable) {
                        runCatching { prefsRepo.saveCachedChannels(targetScope, merged, latestF, latestR) }
                        if (targetScope == PlaylistScope.STANDARD && onlyIds == null && merged.any { it.status == ChannelStatus.WORKING }) {
                            val now = System.currentTimeMillis()
                            lastScanAt = now
                            runCatching { prefsRepo.saveLastScanAt(now) }
                        }
                    }
                }
                setProg(ScanProgress())
            }

            // Sync refreshed metadata into saved favorite & hidden snapshots
            val latestFavs = if (targetScope == PlaylistScope.INCOGNITO) incFavoriteIds else favoriteIds
            val currentSnaps = if (targetScope == PlaylistScope.INCOGNITO) incFavoriteSnapshots else favoriteSnapshots
            val updatedSnaps = HashMap(currentSnaps)
            var snapsChanged = false
            for (ch in merged) {
                if (latestFavs.contains(ch.id)) {
                    updatedSnaps[ch.id] = ch
                    snapsChanged = true
                }
            }
            if (snapsChanged) {
                if (targetScope == PlaylistScope.INCOGNITO) {
                    incFavoriteSnapshots = updatedSnaps
                } else {
                    favoriteSnapshots = updatedSnaps
                }
                runCatching { prefsRepo.saveFavoriteSnapshots(targetScope, updatedSnaps) }
            }
        }

        if (targetScope == PlaylistScope.INCOGNITO) incScanJob = job else stdScanJob = job
    }

    fun cancelActiveScan(targetScope: PlaylistScope) {
        lastScanEndedAt = System.currentTimeMillis()
        sidebarFocusGuard = true
        if (targetScope == PlaylistScope.INCOGNITO) {
            incScanJob?.cancel()
            incScanProgress = ScanProgress()
            if (incChannels.isNotEmpty()) {
                val chSnap = incChannels
                val favSnap = incFavoriteIds
                scope.launch { prefsRepo.saveCachedChannels(PlaylistScope.INCOGNITO, chSnap, favSnap) }
            }
        } else {
            stdScanJob?.cancel()
            scanProgress = ScanProgress()
            if (channels.isNotEmpty()) {
                val chSnap = channels
                val favSnap = favoriteIds
                val recSnap = recentIds
                scope.launch { prefsRepo.saveCachedChannels(PlaylistScope.STANDARD, chSnap, favSnap, recSnap) }
            }
        }
        scope.launch {
            delay(240)
            sidebarFocusGuard = false
        }
    }

    fun handleAddUrl(targetScope: PlaylistScope, name: String, rawUrlsText: String, epgUrl: String) {
        val extracted = CatalogData.extractPlaylistLinks(rawUrlsText, name)
        if (extracted.isEmpty()) return
        val existing = if (targetScope == PlaylistScope.INCOGNITO) incPlaylists else playlists
        val existingUrls = existing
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
            if (targetScope == PlaylistScope.INCOGNITO) {
                incPlaylists = newPlaylists + incPlaylists
                prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, incPlaylists)
            } else {
                playlists = newPlaylists + playlists
                prefsRepo.savePlaylists(PlaylistScope.STANDARD, playlists)
            }
            startScan(targetScope, onlyIds = addedIds)
        }
    }

    fun handleImportFiles(targetScope: PlaylistScope, files: List<Pair<String, String>>) {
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

        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                incPlaylists = addedPlaylists + incPlaylists
                incChannels = incChannels + addedChannels
                prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, incPlaylists)
                prefsRepo.saveFileChannels(PlaylistScope.INCOGNITO, incChannels.filter { ch ->
                    incPlaylists.any { it.id == ch.playlistId && it.sourceType == "file" }
                })
            } else {
                playlists = addedPlaylists + playlists
                channels = channels + addedChannels
                prefsRepo.savePlaylists(PlaylistScope.STANDARD, playlists)
                prefsRepo.saveFileChannels(PlaylistScope.STANDARD, channels.filter { ch ->
                    playlists.any { it.id == ch.playlistId && it.sourceType == "file" }
                })
            }
            startScan(targetScope, onlyIds = addedIds)
        }
    }

    fun toggleFav(targetScope: PlaylistScope, channelId: String) {
        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                val removing = incFavoriteIds.contains(channelId)
                incFavoriteIds = if (removing) incFavoriteIds - channelId else incFavoriteIds + channelId
                val nextSnaps = if (removing) {
                    incFavoriteSnapshots - channelId
                } else {
                    val ch = incChannels.firstOrNull { it.id == channelId }
                    if (ch != null) incFavoriteSnapshots + (channelId to ch) else incFavoriteSnapshots
                }
                incFavoriteSnapshots = nextSnaps
                prefsRepo.saveFavorites(PlaylistScope.INCOGNITO, incFavoriteIds)
                prefsRepo.saveFavoriteSnapshots(PlaylistScope.INCOGNITO, nextSnaps)
            } else {
                val removing = favoriteIds.contains(channelId)
                favoriteIds = if (removing) favoriteIds - channelId else favoriteIds + channelId
                val nextSnaps = if (removing) {
                    favoriteSnapshots - channelId
                } else {
                    val ch = channels.firstOrNull { it.id == channelId }
                    if (ch != null) favoriteSnapshots + (channelId to ch) else favoriteSnapshots
                }
                favoriteSnapshots = nextSnaps
                prefsRepo.saveFavorites(PlaylistScope.STANDARD, favoriteIds)
                prefsRepo.saveFavoriteSnapshots(PlaylistScope.STANDARD, nextSnaps)
            }
        }
    }

    fun hideChannel(targetScope: PlaylistScope, channelId: String) {
        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                val targetCh = incChannels.firstOrNull { it.id == channelId } ?: incFavoriteSnapshots[channelId]
                incHiddenIds = incHiddenIds + channelId
                if (targetCh != null) {
                    incHiddenSnapshots = incHiddenSnapshots + (channelId to targetCh)
                    prefsRepo.saveHiddenSnapshots(PlaylistScope.INCOGNITO, incHiddenSnapshots)
                }
                incFavoriteIds = incFavoriteIds - channelId
                incFavoriteSnapshots = incFavoriteSnapshots - channelId
                incWatchCounts = incWatchCounts - channelId
                prefsRepo.saveHiddenIds(PlaylistScope.INCOGNITO, incHiddenIds)
                prefsRepo.saveFavorites(PlaylistScope.INCOGNITO, incFavoriteIds)
                prefsRepo.saveFavoriteSnapshots(PlaylistScope.INCOGNITO, incFavoriteSnapshots)
                prefsRepo.saveWatchCounts(PlaylistScope.INCOGNITO, incWatchCounts)
            } else {
                val targetCh = channels.firstOrNull { it.id == channelId } ?: favoriteSnapshots[channelId]
                hiddenIds = hiddenIds + channelId
                if (targetCh != null) {
                    hiddenSnapshots = hiddenSnapshots + (channelId to targetCh)
                    prefsRepo.saveHiddenSnapshots(PlaylistScope.STANDARD, hiddenSnapshots)
                }
                favoriteIds = favoriteIds - channelId
                favoriteSnapshots = favoriteSnapshots - channelId
                recentIds = recentIds.filterNot { it == channelId }
                watchCounts = watchCounts - channelId
                prefsRepo.saveHiddenIds(PlaylistScope.STANDARD, hiddenIds)
                prefsRepo.saveFavorites(PlaylistScope.STANDARD, favoriteIds)
                prefsRepo.saveFavoriteSnapshots(PlaylistScope.STANDARD, favoriteSnapshots)
                prefsRepo.saveRecent(PlaylistScope.STANDARD, recentIds)
                prefsRepo.saveWatchCounts(PlaylistScope.STANDARD, watchCounts)
            }
        }
    }

    fun unhideChannel(targetScope: PlaylistScope, channelId: String) {
        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                val target = incChannels.firstOrNull { it.id == channelId } ?: incHiddenSnapshots[channelId]
                val normUrl = target?.streamUrl?.let { CatalogData.normalizeStreamUrl(it) }.orEmpty()
                val matchIds = HashSet<String>().apply {
                    add(channelId)
                    if (normUrl.isNotEmpty()) {
                        incChannels.forEach { if (CatalogData.normalizeStreamUrl(it.streamUrl) == normUrl) add(it.id) }
                        incHiddenSnapshots.forEach { (id, snap) -> if (CatalogData.normalizeStreamUrl(snap.streamUrl) == normUrl) add(id) }
                    }
                }
                incHiddenIds = incHiddenIds - matchIds
                incHiddenSnapshots = incHiddenSnapshots.filterKeys { !matchIds.contains(it) }
                prefsRepo.saveHiddenIds(PlaylistScope.INCOGNITO, incHiddenIds)
                prefsRepo.saveHiddenSnapshots(PlaylistScope.INCOGNITO, incHiddenSnapshots)
            } else {
                val target = channels.firstOrNull { it.id == channelId } ?: hiddenSnapshots[channelId]
                val normUrl = target?.streamUrl?.let { CatalogData.normalizeStreamUrl(it) }.orEmpty()
                val matchIds = HashSet<String>().apply {
                    add(channelId)
                    if (normUrl.isNotEmpty()) {
                        channels.forEach { if (CatalogData.normalizeStreamUrl(it.streamUrl) == normUrl) add(it.id) }
                        hiddenSnapshots.forEach { (id, snap) -> if (CatalogData.normalizeStreamUrl(snap.streamUrl) == normUrl) add(id) }
                    }
                }
                hiddenIds = hiddenIds - matchIds
                hiddenSnapshots = hiddenSnapshots.filterKeys { !matchIds.contains(it) }
                prefsRepo.saveHiddenIds(PlaylistScope.STANDARD, hiddenIds)
                prefsRepo.saveHiddenSnapshots(PlaylistScope.STANDARD, hiddenSnapshots)
            }
        }
    }

    fun restoreAllHidden(targetScope: PlaylistScope) {
        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                incHiddenIds = emptySet()
                incHiddenSnapshots = emptyMap()
                prefsRepo.saveHiddenIds(PlaylistScope.INCOGNITO, emptySet())
                prefsRepo.saveHiddenSnapshots(PlaylistScope.INCOGNITO, emptyMap())
            } else {
                hiddenIds = emptySet()
                hiddenSnapshots = emptyMap()
                prefsRepo.saveHiddenIds(PlaylistScope.STANDARD, emptySet())
                prefsRepo.saveHiddenSnapshots(PlaylistScope.STANDARD, emptyMap())
            }
        }
    }

    fun deleteProfile2() {
        incPlaylists = emptyList()
        incChannels = emptyList()
        incFavoriteIds = emptySet()
        incFavoriteSnapshots = emptyMap()
        incHiddenIds = emptySet()
        incHiddenSnapshots = emptyMap()
        incWatchCounts = emptyMap()
        incRecentIds = emptyList()
        incChannelSyncOffsets = emptyMap()
        incEpgMap = emptyMap()
        incPinHash = null
        incUnlocked = false
        profile2Enabled = false
        profile2Name = "Profile 2"
        profile2AutoDeleteDays = 0
        profile2LastUsedAt = 0L
        if (nav == NavSection.INCOGNITO) {
            nav = NavSection.HOME
            contentEntryFocusTick++
        }
        scope.launch { prefsRepo.deleteProfile2All() }
    }

    fun touchProfile2Used() {
        val now = System.currentTimeMillis()
        profile2LastUsedAt = now
        scope.launch { prefsRepo.saveProfile2LastUsedAt(now) }
    }

    // Home-first 3-phase progressive startup:
    // Phase 1 paints Home immediately from settings + compact preview/favorites
    // Phase 2 loads the full standard channel catalog in background
    // Phase 3 lazily loads Profile 2 data so it never slows down launch
    LaunchedEffect(Unit) {
        val boot = runCatching { prefsRepo.loadFastBootData() }.getOrNull()
        if (boot == null) {
            bootLoaded = true
            return@LaunchedEffect
        }
        scanMode = boot.scanMode
        scanIntervalDays = boot.scanIntervalDays
        lastScanAt = boot.lastScanAt
        thumbnailSize = boot.thumbnailSize
        maxLatencyMs = boot.maxLatencyMs
        playerStep2Mode = boot.playerStep2Mode
        playerStep3Mode = boot.playerStep3Mode
        playerStep4Mode = boot.playerStep4Mode
        playerControlsTimeoutSeconds = boot.playerControlsTimeoutSeconds
        showHomeFavorites = boot.showHomeFavorites
        showHomeFrequent = boot.showHomeFrequent
        showHomeRecent = boot.showHomeRecent
        showHomeCategories = boot.showHomeCategories
        customBrandRowsEnabled = boot.customBrandRowsEnabled
        disabledBrandGroups = boot.disabledBrandGroups
        disabledCategories = boot.disabledCategories
        sidebarPinned = boot.sidebarPinned
        errorSkipSeconds = boot.errorSkipSeconds
        showSkipNowButton = boot.showSkipNowButton
        showStayHereButton = boot.showStayHereButton

        playlists = boot.playlists
        favoriteIds = boot.favoriteIds
        favoriteSnapshots = boot.favoriteSnapshots
        recentIds = boot.recentIds
        watchCounts = boot.watchCounts
        channelSyncOffsets = boot.channelSyncOffsets
        hiddenIds = boot.hiddenIds
        hiddenSnapshots = boot.hiddenSnapshots
        selectedLanguages = boot.selectedLanguages

        // Immediate Home paint from compact preview (or saved favorite snapshots on first upgrade)
        val fastPreview = if (boot.homePreviewChannels.isNotEmpty()) {
            boot.homePreviewChannels
        } else {
            boot.favoriteSnapshots.values.toList()
        }
        if (fastPreview.isNotEmpty()) {
            channels = fastPreview
            playlists = recomputeCounts(boot.playlists, fastPreview)
        }

        profile2Enabled = boot.profile2Enabled
        profile2Name = boot.profile2Name
        profile2AutoDeleteDays = boot.profile2AutoDeleteDays
        profile2LastUsedAt = boot.profile2LastUsedAt

        val expired = profile2Enabled &&
            profile2AutoDeleteDays > 0 &&
            profile2LastUsedAt > 0L &&
            (System.currentTimeMillis() - profile2LastUsedAt) >= profile2AutoDeleteDays * 86_400_000L

        backupFolder = BackupStorage.resolveFolder(
            context = context,
            savedId = boot.backupFolderId,
            savedPath = boot.backupFolderPath,
            savedLabel = boot.backupFolderLabel
        )

        if (expired) {
            deleteProfile2()
        } else {
            incPlaylists = boot.incPlaylists
            incFavoriteIds = boot.incFavoriteIds
            incFavoriteSnapshots = boot.incFavoriteSnapshots
            incHiddenIds = boot.incHiddenIds
            incHiddenSnapshots = boot.incHiddenSnapshots
            incWatchCounts = boot.incWatchCounts
            incRecentIds = boot.incRecentIds
            incChannelSyncOffsets = boot.incChannelSyncOffsets
            incPinHash = boot.incPinHash
        }

        // Flip bootLoaded immediately so Home renders without waiting for 4,000-channel JSON parsing
        bootLoaded = true

        // Phase 2: Load full cached standard catalog & file playlists in background
        val fullStd = runCatching {
            val fullStdCached = prefsRepo.loadCachedChannels(PlaylistScope.STANDARD)
            fullStdCached.ifEmpty { prefsRepo.loadFileChannels(PlaylistScope.STANDARD) }
        }.getOrDefault(emptyList())
        if (fullStd.isNotEmpty() && !scanProgress.active) {
            val updatedPls = withContext(Dispatchers.Default) {
                recomputeCounts(boot.playlists, fullStd)
            }
            channels = fullStd
            playlists = updatedPls
        }

        // Backfill missing favorite or hidden snapshots from loaded catalog once
        if (channels.isNotEmpty()) {
            if (favoriteIds.isNotEmpty()) {
                val nextFavSnaps = HashMap(favoriteSnapshots)
                var favChanged = false
                for (ch in channels) {
                    if (favoriteIds.contains(ch.id) && !nextFavSnaps.containsKey(ch.id)) {
                        nextFavSnaps[ch.id] = ch
                        favChanged = true
                    }
                }
                if (favChanged) {
                    favoriteSnapshots = nextFavSnaps
                    runCatching { prefsRepo.saveFavoriteSnapshots(PlaylistScope.STANDARD, nextFavSnaps) }
                }
            }
            if (hiddenIds.isNotEmpty()) {
                val nextHidSnaps = HashMap(hiddenSnapshots)
                var hidChanged = false
                for (ch in channels) {
                    if (hiddenIds.contains(ch.id) && !nextHidSnaps.containsKey(ch.id)) {
                        nextHidSnaps[ch.id] = ch
                        hidChanged = true
                    }
                }
                if (hidChanged) {
                    hiddenSnapshots = nextHidSnaps
                    runCatching { prefsRepo.saveHiddenSnapshots(PlaylistScope.STANDARD, nextHidSnaps) }
                }
            }
        }

        val hasWorkingData = channels.any { it.status == ChannelStatus.WORKING }
        if (hasWorkingData && lastScanAt == 0L) {
            val now = System.currentTimeMillis()
            lastScanAt = now
            runCatching { prefsRepo.saveLastScanAt(now) }
        }

        val intervalMs = scanIntervalDays.coerceAtLeast(1) * 86_400_000L
        val shouldScan = playlists.any { it.enabled } && (
            scanMode == "on_launch" ||
            (scanMode == "first_time" && lastScanAt == 0L && !hasWorkingData) ||
            (scanMode == "every_n_days" && (lastScanAt == 0L || (System.currentTimeMillis() - lastScanAt) >= intervalMs))
        )
        if (shouldScan) {
            startScan(PlaylistScope.STANDARD)
        }

        // Phase 3: Lazily hydrate Profile 2 catalog in background so it's ready without slowing Home
        if (!expired && (boot.profile2Enabled || boot.incPlaylists.isNotEmpty())) {
            scope.launch(Dispatchers.IO) {
                val fullInc = runCatching {
                    val incCached = prefsRepo.loadCachedChannels(PlaylistScope.INCOGNITO)
                    incCached.ifEmpty { prefsRepo.loadFileChannels(PlaylistScope.INCOGNITO) }
                }.getOrDefault(emptyList())
                if (fullInc.isNotEmpty()) {
                    val incPlsUpdated = recomputeCounts(boot.incPlaylists, fullInc)
                    withContext(Dispatchers.Main) {
                        if (!incScanProgress.active && incChannels.isEmpty()) {
                            incChannels = fullInc
                            incPlaylists = incPlsUpdated
                        }
                    }
                }
            }
        }
    }

    // Periodic EPG clock tick + automatic inactivity expiry check
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000)
            nowTick = System.currentTimeMillis()
            if (profile2Enabled &&
                profile2AutoDeleteDays > 0 &&
                profile2LastUsedAt > 0L &&
                (nowTick - profile2LastUsedAt) >= profile2AutoDeleteDays * 86_400_000L
            ) {
                deleteProfile2()
            }
        }
    }

    val hiddenStreamUrls = remember(channels, hiddenIds, hiddenSnapshots) {
        val urls = HashSet<String>()
        for (id in hiddenIds) {
            hiddenSnapshots[id]?.streamUrl?.let { urls.add(CatalogData.normalizeStreamUrl(it)) }
        }
        for (ch in channels) {
            if (hiddenIds.contains(ch.id)) urls.add(CatalogData.normalizeStreamUrl(ch.streamUrl))
        }
        urls
    }
    val visibleStandardChannels = remember(channels, hiddenIds, hiddenStreamUrls) {
        channels.filterNot {
            hiddenIds.contains(it.id) || hiddenStreamUrls.contains(CatalogData.normalizeStreamUrl(it.streamUrl))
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

    fun matchesLang(ch: IptvChannel, langs: Set<String>): Boolean {
        if (langs.contains(CatalogData.ALL_LANGUAGES_SENTINEL)) return true
        if (langs.isEmpty()) return false
        return langs.contains(CatalogData.inferChannelLanguage(ch))
    }

    fun matchesCat(ch: IptvChannel, disabledCats: Set<String>): Boolean {
        if (disabledCats.isEmpty()) return true
        val key = ch.category.trim().lowercase().ifBlank { "other" }
        return !disabledCats.contains(key)
    }

    // Language counts dynamically reflect active Categories (drop to 0 when all categories are OFF)
    val categoryFilteredCatalog = remember(catalogPoolForSettings, disabledCategories) {
        catalogPoolForSettings.filter { matchesCat(it, disabledCategories) }
    }
    val availableLanguages = remember(baseLanguages, categoryFilteredCatalog) {
        val counts = HashMap<String, Int>()
        for (ch in categoryFilteredCatalog) {
            val lang = CatalogData.inferChannelLanguage(ch)
            counts[lang] = (counts[lang] ?: 0) + 1
        }
        baseLanguages.map { (name, _) -> name to (counts[name] ?: 0) }
    }

    // Category counts dynamically reflect active Languages (drop to 0 when all languages are OFF)
    val languageFilteredCatalog = remember(catalogPoolForSettings, selectedLanguages) {
        catalogPoolForSettings.filter { matchesLang(it, selectedLanguages) }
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
    val langFilteredWorking = remember(allWorkingUnfiltered, selectedLanguages) {
        allWorkingUnfiltered.filter { matchesLang(it, selectedLanguages) }
    }
    val filteredByLanguageCount = (allWorkingUnfiltered.size - langFilteredWorking.size).coerceAtLeast(0)
    val workingChannels = remember(langFilteredWorking, disabledCategories) {
        langFilteredWorking.filter { matchesCat(it, disabledCategories) }
    }
    val latencyFilteredWorking = remember(workingChannels, maxLatencyMs) {
        if (maxLatencyMs <= 0) workingChannels
        else workingChannels.filter { it.latencyMs == null || it.latencyMs <= maxLatencyMs }
    }
    val filteredByLatencyCount = (workingChannels.size - latencyFilteredWorking.size).coerceAtLeast(0)
    val detectedBrandGroups = remember(latencyFilteredWorking) {
        CatalogData.detectBrandGroups(latencyFilteredWorking)
    }
    val activeBrandGroups = remember(detectedBrandGroups, customBrandRowsEnabled, disabledBrandGroups) {
        if (!customBrandRowsEnabled) emptyList()
        else detectedBrandGroups.filterNot { disabledBrandGroups.contains(it.key.lowercase()) }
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
    val pinnedSidebarItems = remember(sidebarPinned, detectedBrandGroups, settingsBrandGroups, baseCategories) {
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
        out
    }
    val offlineCount = (visibleStandardChannels.size - allWorkingUnfiltered.size).coerceAtLeast(0)
    val hiddenChannels = remember(channels, hiddenIds, hiddenSnapshots, hiddenStreamUrls) {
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
        out
    }
    val favoriteChannels = remember(visibleStandardChannels, favoriteIds, favoriteSnapshots, hiddenIds, hiddenStreamUrls) {
        val byId = visibleStandardChannels.associateBy { it.id }
        val out = ArrayList<IptvChannel>(favoriteIds.size)
        val seen = HashSet<String>()
        for (id in favoriteIds) {
            if (hiddenIds.contains(id) || !seen.add(id)) continue
            val ch = byId[id] ?: favoriteSnapshots[id]
            if (ch != null && !hiddenStreamUrls.contains(CatalogData.normalizeStreamUrl(ch.streamUrl))) {
                out.add(ch)
            }
        }
        out
    }
    val workingById = remember(workingChannels) { workingChannels.associateBy { it.id } }
    val recentWorking = remember(workingById, recentIds) {
        recentIds.distinct().mapNotNull { workingById[it] }
    }
    val frequentWorking = remember(workingById, watchCounts) {
        watchCounts.entries
            .filter { it.value > 0 && workingById.containsKey(it.key) }
            .sortedByDescending { it.value }
            .mapNotNull { workingById[it.key] }
            .distinctBy { it.id }
    }

    val incHiddenStreamUrls = remember(incChannels, incHiddenIds, incHiddenSnapshots) {
        val urls = HashSet<String>()
        for (id in incHiddenIds) {
            incHiddenSnapshots[id]?.streamUrl?.let { urls.add(CatalogData.normalizeStreamUrl(it)) }
        }
        for (ch in incChannels) {
            if (incHiddenIds.contains(ch.id)) urls.add(CatalogData.normalizeStreamUrl(ch.streamUrl))
        }
        urls
    }
    val incVisibleChannels = remember(incChannels, incHiddenIds, incHiddenStreamUrls) {
        incChannels.filterNot {
            incHiddenIds.contains(it.id) || incHiddenStreamUrls.contains(CatalogData.normalizeStreamUrl(it.streamUrl))
        }
    }
    val incWorkingChannels = remember(incVisibleChannels) {
        // Keep playlist/category order identical to Main Profile for seamless switching parity
        incVisibleChannels.filter { it.status == ChannelStatus.WORKING }
    }
    val incDetectedBrandGroups = remember(incWorkingChannels) {
        CatalogData.detectBrandGroups(incWorkingChannels)
    }
    val incHiddenChannels = remember(incChannels, incHiddenIds, incHiddenSnapshots, incHiddenStreamUrls) {
        val out = ArrayList<IptvChannel>()
        val seenIds = HashSet<String>()
        val seenUrls = HashSet<String>()
        for (ch in incChannels) {
            val norm = CatalogData.normalizeStreamUrl(ch.streamUrl)
            if (incHiddenIds.contains(ch.id) || incHiddenStreamUrls.contains(norm)) {
                seenIds.add(ch.id)
                if (norm.isNotEmpty()) seenUrls.add(norm)
                out.add(ch)
            }
        }
        for (id in incHiddenIds) {
            if (seenIds.contains(id)) continue
            val snap = incHiddenSnapshots[id] ?: continue
            val norm = CatalogData.normalizeStreamUrl(snap.streamUrl)
            if (norm.isNotEmpty() && seenUrls.contains(norm)) continue
            seenIds.add(id)
            if (norm.isNotEmpty()) seenUrls.add(norm)
            out.add(snap)
        }
        out
    }
    val incFavoriteChannels = remember(incVisibleChannels, incFavoriteIds, incFavoriteSnapshots, incHiddenIds, incHiddenStreamUrls) {
        val byId = incVisibleChannels.associateBy { it.id }
        val out = ArrayList<IptvChannel>(incFavoriteIds.size)
        val seen = HashSet<String>()
        for (id in incFavoriteIds) {
            if (incHiddenIds.contains(id) || !seen.add(id)) continue
            val ch = byId[id] ?: incFavoriteSnapshots[id]
            if (ch != null && !incHiddenStreamUrls.contains(CatalogData.normalizeStreamUrl(ch.streamUrl))) {
                out.add(ch)
            }
        }
        out
    }
    val enabledStdPlaylistIds = remember(playlists) {
        playlists.filter { it.enabled }.mapTo(HashSet()) { it.id }
    }
    val enabledStdTotalCount = remember(visibleStandardChannels, enabledStdPlaylistIds) {
        visibleStandardChannels.count { enabledStdPlaylistIds.contains(it.playlistId) }
    }
    val untestedStdCount = remember(visibleStandardChannels, enabledStdPlaylistIds) {
        visibleStandardChannels.count {
            enabledStdPlaylistIds.contains(it.playlistId) && it.status == ChannelStatus.UNTESTED
        }
    }
    val enabledIncPlaylistIds = remember(incPlaylists) {
        incPlaylists.filter { it.enabled }.mapTo(HashSet()) { it.id }
    }
    val enabledIncTotalCount = remember(incVisibleChannels, enabledIncPlaylistIds) {
        incVisibleChannels.count { enabledIncPlaylistIds.contains(it.playlistId) }
    }
    val untestedIncCount = remember(incVisibleChannels, enabledIncPlaylistIds) {
        incVisibleChannels.count {
            enabledIncPlaylistIds.contains(it.playlistId) && it.status == ChannelStatus.UNTESTED
        }
    }

    LaunchedEffect(nav) {
        sidebarFocusGuard = false
        sidebarFocusArmed = false
        sidebarExpanded = false
        sidebarMoreOpen = false
        CrashDiagnostics.recordAction("Nav=${nav.name}")
    }

    LaunchedEffect(activeWatch) {
        if (activeWatch == null) {
            sidebarFocusGuard = false
            sidebarFocusArmed = false
            sidebarExpanded = false
            sidebarMoreOpen = false
            contentEntryFocusTick++
            CrashDiagnostics.recordAction("Home/Menu active")
            latestCrashReport = CrashDiagnostics.loadLatestReport(context.filesDir)
        } else {
            CrashDiagnostics.recordAction("Watch=${activeWatch?.first?.name}")
        }
    }

    val watchTarget = activeWatch
    if (watchTarget != null) {
        val (ch, wScope) = watchTarget
        val queue = if (wScope == PlaylistScope.INCOGNITO) {
            val base = incWorkingChannels.ifEmpty { incVisibleChannels }
            if (base.any { it.id == ch.id }) base else listOf(ch) + base
        } else {
            val base = latencyFilteredWorking.ifEmpty { workingChannels.ifEmpty { visibleStandardChannels } }
            if (base.any { it.id == ch.id }) base else listOf(ch) + base
        }
        IptvPlayerScreen(
            initialChannel = ch,
            queue = queue,
            brandGroups = if (wScope == PlaylistScope.INCOGNITO) incDetectedBrandGroups else activeBrandGroups,
            recentIds = if (wScope == PlaylistScope.INCOGNITO) incRecentIds else recentIds,
            watchCounts = if (wScope == PlaylistScope.INCOGNITO) incWatchCounts else watchCounts,
            favoriteIds = if (wScope == PlaylistScope.INCOGNITO) incFavoriteIds else favoriteIds,
            step2Mode = playerStep2Mode,
            step3Mode = playerStep3Mode,
            step4Mode = playerStep4Mode,
            controlsTimeoutSeconds = playerControlsTimeoutSeconds,
            errorSkipSeconds = errorSkipSeconds,
            showSkipNowButton = showSkipNowButton,
            showStayHereButton = showStayHereButton,
            epgMap = if (wScope == PlaylistScope.INCOGNITO) incEpgMap else epgMap,
            syncOffsets = if (wScope == PlaylistScope.INCOGNITO) incChannelSyncOffsets else channelSyncOffsets,
            onSetSyncOffset = { chId, offsetMs ->
                val clamped = offsetMs.coerceIn(-2000, 2000)
                if (wScope == PlaylistScope.INCOGNITO) {
                    val next = HashMap(incChannelSyncOffsets)
                    if (clamped == 0) next.remove(chId) else next[chId] = clamped
                    incChannelSyncOffsets = next
                    scope.launch(Dispatchers.IO) { runCatching { prefsRepo.saveChannelSyncOffsets(PlaylistScope.INCOGNITO, next) } }
                } else {
                    val next = HashMap(channelSyncOffsets)
                    if (clamped == 0) next.remove(chId) else next[chId] = clamped
                    channelSyncOffsets = next
                    scope.launch(Dispatchers.IO) { runCatching { prefsRepo.saveChannelSyncOffsets(PlaylistScope.STANDARD, next) } }
                }
            },
            incognito = wScope == PlaylistScope.INCOGNITO,
            onToggleFavorite = { toggleFav(wScope, it) },
            onHideChannel = { hideChannel(wScope, it) },
            onChannelChanged = { next ->
                if (wScope == PlaylistScope.STANDARD) {
                    val updatedRecent = (listOf(next.id) + recentIds.filter { it != next.id }).take(CatalogData.MAX_RECENT_DISPLAY)
                    recentIds = updatedRecent
                    val updatedCounts = HashMap(watchCounts)
                    updatedCounts[next.id] = (updatedCounts[next.id] ?: 0) + 1
                    watchCounts = updatedCounts
                    scope.launch(Dispatchers.IO) {
                        runCatching { prefsRepo.saveRecent(PlaylistScope.STANDARD, updatedRecent) }
                        runCatching { prefsRepo.saveWatchCounts(PlaylistScope.STANDARD, updatedCounts) }
                    }
                } else {
                    val updatedRecent = (listOf(next.id) + incRecentIds.filter { it != next.id }).take(CatalogData.MAX_RECENT_DISPLAY)
                    incRecentIds = updatedRecent
                    val updatedCounts = HashMap(incWatchCounts)
                    updatedCounts[next.id] = (updatedCounts[next.id] ?: 0) + 1
                    incWatchCounts = updatedCounts
                    scope.launch(Dispatchers.IO) {
                        runCatching { prefsRepo.saveRecent(PlaylistScope.INCOGNITO, updatedRecent) }
                        runCatching { prefsRepo.saveWatchCounts(PlaylistScope.INCOGNITO, updatedCounts) }
                    }
                }
            },
            onClose = { activeWatch = null }
        )
    } else {

    fun exitSidebarToContent(waitForLayout: Boolean, ensureContentFocus: Boolean = false) {
        sidebarMoreOpen = false
        sidebarExpanded = false
        sidebarFocusArmed = false
        if (ensureContentFocus) {
            contentEntryFocusTick++
        }
        if (waitForLayout) {
            scope.launch {
                androidx.compose.runtime.withFrameNanos { }
                androidx.compose.runtime.withFrameNanos { }
                val moved = runCatching { focusManager.moveFocus(FocusDirection.Right) }.getOrDefault(false)
                if (!moved && ensureContentFocus) {
                    contentEntryFocusTick++
                }
            }
        } else {
            val moved = runCatching { focusManager.moveFocus(FocusDirection.Right) }.getOrDefault(false)
            if (!moved) {
                scope.launch {
                    androidx.compose.runtime.withFrameNanos { }
                    val retryMoved = runCatching { focusManager.moveFocus(FocusDirection.Right) }.getOrDefault(false)
                    if (!retryMoved) {
                        contentEntryFocusTick++
                    }
                }
            }
        }
    }

    fun activeSidebarNavKey(): String = when {
        nav == NavSection.HOME && activeSidebarFilter != null ->
            "pin:${activeSidebarFilter!!.first}:${activeSidebarFilter!!.second}"
        nav == NavSection.HOME -> "nav:home"
        nav == NavSection.FAVORITES -> "nav:favorites"
        nav == NavSection.PLAYLISTS -> "nav:playlists"
        nav == NavSection.SEARCH -> "nav:search"
        nav == NavSection.INCOGNITO -> "nav:profile2"
        nav == NavSection.SETTINGS -> "nav:settings"
        else -> "nav:home"
    }

    fun openSidebar() {
        if (sidebarFocusGuard) return
        val targetKey = activeSidebarNavKey()
        focusedSidebarKey = targetKey
        sidebarFocusArmed = true
        sidebarExpanded = true
        scope.launch {
            androidx.compose.runtime.withFrameNanos { }
            val ok = runCatching { sidebarRequesters[targetKey]?.requestFocus() }.getOrNull() != null
            if (!ok) {
                runCatching { sidebarRequesters["nav:home"]?.requestFocus() }
            }
        }
    }

    BackHandler(enabled = activeWatch == null && !sidebarFocusGuard) {
        when {
            sidebarExpanded -> {
                if (sidebarMoreOpen) sidebarMoreOpen = false
                else exitSidebarToContent(waitForLayout = false)
            }
            nav == NavSection.HOME && activeSidebarFilter != null -> activeSidebarFilter = null
            nav == NavSection.HOME && searchQuery.isNotBlank() -> searchQuery = ""
            nav != NavSection.HOME -> {
                nav = NavSection.HOME
                contentEntryFocusTick++
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - backExitPromptAt <= 2500L) {
                    backExitPromptAt = 0L
                    (context as? Activity)?.finish()
                } else {
                    backExitPromptAt = now
                }
            }
        }
    }

    val inIncognito = nav == NavSection.INCOGNITO

    val collapsedRailWidth = 64.dp
    val railWidth by animateDpAsState(
        targetValue = if (sidebarExpanded) 220.dp else collapsedRailWidth,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "rail_width"
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (sidebarExpanded) 0.56f else 0f,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "rail_scrim"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (inIncognito) IncognitoCanvas else CinemaBlack)
    ) {
        // Main content pane sits in a fixed 64dp-offset slot; DPAD_LEFT only opens sidebar from true left edge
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
                        !sidebarExpanded &&
                        !sidebarFocusGuard
                    ) {
                        val movedInsideContent = runCatching { focusManager.moveFocus(FocusDirection.Left) }.getOrDefault(false)
                        if (!movedInsideContent) {
                            openSidebar()
                        }
                        true
                    } else {
                        false
                    }
                }
        ) {
            when (nav) {
                NavSection.HOME -> HomeIptvScreen(
                    workingChannels = latencyFilteredWorking,
                    favoriteChannels = favoriteChannels,
                    recentChannels = recentWorking,
                    frequentChannels = frequentWorking,
                    brandGroups = detectedBrandGroups,
                    watchCounts = watchCounts,
                    favoriteIds = favoriteIds,
                    hiddenCount = offlineCount,
                    filteredByLatencyCount = filteredByLatencyCount,
                    filteredByLanguageCount = filteredByLanguageCount,
                    maxLatencyMs = maxLatencyMs,
                    thumbnailSize = thumbnailSize,
                    epgMap = epgMap,
                    selectedCategory = selectedCategory,
                    scanProgress = scanProgress,
                    isLoadingInitial = !bootLoaded,
                    nowTick = nowTick,
                    entryFocusTick = if (nav == NavSection.HOME) contentEntryFocusTick else 0,
                    showFavoritesRow = showHomeFavorites,
                    showFrequentRow = showHomeFrequent,
                    showRecentRow = showHomeRecent,
                    showCategoryRows = showHomeCategories,
                    customBrandRowsEnabled = customBrandRowsEnabled,
                    disabledBrandGroups = disabledBrandGroups,
                    activeFilterType = activeSidebarFilter?.first,
                    activeFilterKey = activeSidebarFilter?.second,
                    activeFilterLabel = activeSidebarFilter?.third,
                    onClearSidebarFilter = { activeSidebarFilter = null },
                    onLockSidebarFocus = { sidebarFocusGuard = it },
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onVoiceSearch = {
                        onVoiceSearch { spoken -> searchQuery = spoken }
                    },
                    onSelectCategory = { selectedCategory = it },
                    onWatchChannel = { activeWatch = it to PlaylistScope.STANDARD },
                    onToggleFavorite = { toggleFav(PlaylistScope.STANDARD, it) },
                    onHideChannel = { hideChannel(PlaylistScope.STANDARD, it) },
                    onRemoveRecent = { id ->
                        val next = recentIds.filterNot { it == id }
                        recentIds = next
                        scope.launch { prefsRepo.saveRecent(PlaylistScope.STANDARD, next) }
                    },
                    onRemoveFrequent = { id ->
                        val next = watchCounts - id
                        watchCounts = next
                        scope.launch { prefsRepo.saveWatchCounts(PlaylistScope.STANDARD, next) }
                    },
                    onCancelScan = { cancelActiveScan(PlaylistScope.STANDARD) },
                    onOpenFavorites = {
                        nav = NavSection.FAVORITES
                        contentEntryFocusTick++
                    },
                    onOpenPlaylists = {
                        nav = NavSection.PLAYLISTS
                        contentEntryFocusTick++
                    },
                    onOpenSettings = {
                        nav = NavSection.SETTINGS
                        contentEntryFocusTick++
                    },
                    onRescanAll = { startScan(PlaylistScope.STANDARD) }
                )

                NavSection.FAVORITES -> FavoritesIptvScreen(
                    favoriteChannels = favoriteChannels,
                    thumbnailSize = thumbnailSize,
                    epgMap = epgMap,
                    nowTick = nowTick,
                    entryFocusTick = if (nav == NavSection.FAVORITES) contentEntryFocusTick else 0,
                    onLockSidebarFocus = { sidebarFocusGuard = it },
                    onWatchChannel = { activeWatch = it to PlaylistScope.STANDARD },
                    onToggleFavorite = { toggleFav(PlaylistScope.STANDARD, it) },
                    onHideChannel = { hideChannel(PlaylistScope.STANDARD, it) }
                )

                NavSection.PLAYLISTS -> PlaylistsIptvScreen(
                    scope = PlaylistScope.STANDARD,
                    playlists = playlists,
                    channels = visibleStandardChannels,
                    hiddenChannels = hiddenChannels,
                    favoriteIds = favoriteIds,
                    scanProgress = scanProgress,
                    untestedEnabledCount = untestedStdCount,
                    enabledTotalCount = enabledStdTotalCount,
                    entryFocusTick = if (nav == NavSection.PLAYLISTS) contentEntryFocusTick else 0,
                    onAddUrl = { name, url, epg -> handleAddUrl(PlaylistScope.STANDARD, name, url, epg) },
                    onPickFile = {
                        onPickPlaylistFile { files ->
                            handleImportFiles(PlaylistScope.STANDARD, files)
                        }
                    },
                    onUpdatePlaylist = { id, name, url, epg ->
                        playlists = playlists.map {
                            if (it.id == id) it.copy(
                                name = name.ifBlank { it.name },
                                url = if (it.sourceType == "url") url.trim() else it.url,
                                epgUrl = epg.trim().ifBlank { null }
                            ) else it
                        }
                        scope.launch { prefsRepo.savePlaylists(PlaylistScope.STANDARD, playlists) }
                    },
                    onTogglePlaylistEnabled = { id, enabled ->
                        playlists = playlists.map { if (it.id == id) it.copy(enabled = enabled) else it }
                        scope.launch { prefsRepo.savePlaylists(PlaylistScope.STANDARD, playlists) }
                    },
                    onDeletePlaylist = { id ->
                        playlists = playlists.filterNot { it.id == id }
                        channels = channels.filterNot { it.playlistId == id }
                        val plsSnap = playlists
                        val chSnap = channels
                        val favSnap = favoriteIds
                        scope.launch {
                            prefsRepo.savePlaylists(PlaylistScope.STANDARD, plsSnap)
                            prefsRepo.saveCachedChannels(PlaylistScope.STANDARD, chSnap, favSnap)
                        }
                    },
                    onScanAll = { startScan(PlaylistScope.STANDARD, maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = false) },
                    onContinueNext500 = { startScan(PlaylistScope.STANDARD, maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = true) },
                    onScanAllRemaining = {
                        if (untestedStdCount > 0) {
                            startScan(PlaylistScope.STANDARD, maxProbeCount = null, continueUntestedOnly = true)
                        } else {
                            startScan(PlaylistScope.STANDARD, maxProbeCount = null, continueUntestedOnly = false)
                        }
                    },
                    onScanOne = { startScan(PlaylistScope.STANDARD, onlyIds = setOf(it), maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = false) },
                    onCancelScan = { cancelActiveScan(PlaylistScope.STANDARD) },
                    onRetestChannel = { ch ->
                        scope.launch {
                            val r = serverClient.probeSingleUrl(ch.streamUrl, ch.httpReferrer, ch.userAgent)
                            channels = channels.map {
                                if (it.id == ch.id) it.copy(status = r.status, latencyMs = r.latencyMs, statusReason = r.reason) else it
                            }
                            playlists = recomputeCounts(playlists, channels)
                            prefsRepo.saveCachedChannels(PlaylistScope.STANDARD, channels, favoriteIds)
                        }
                    },
                    onWatchChannel = { activeWatch = it to PlaylistScope.STANDARD },
                    onToggleFavorite = { toggleFav(PlaylistScope.STANDARD, it) },
                    onUnhideChannel = { unhideChannel(PlaylistScope.STANDARD, it) },
                    onLockSidebarFocus = { sidebarFocusGuard = it }
                )

                NavSection.SEARCH -> SearchIptvScreen(
                    query = searchQuery,
                    workingChannels = latencyFilteredWorking,
                    favoriteIds = favoriteIds,
                    thumbnailSize = thumbnailSize,
                    epgMap = epgMap,
                    nowTick = nowTick,
                    entryFocusTick = if (nav == NavSection.SEARCH) contentEntryFocusTick else 0,
                    onQueryChange = { searchQuery = it },
                    onVoiceSearch = {
                        onVoiceSearch { spoken -> searchQuery = spoken }
                    },
                    onWatchChannel = { activeWatch = it to PlaylistScope.STANDARD },
                    onToggleFavorite = { toggleFav(PlaylistScope.STANDARD, it) }
                )

                NavSection.INCOGNITO -> if (profile2Enabled) IncognitoWorkspaceScreen(
                    profileName = profile2Name,
                    autoDeleteDays = profile2AutoDeleteDays,
                    lastUsedAt = profile2LastUsedAt,
                    playlists = incPlaylists,
                    channels = incVisibleChannels,
                    workingChannels = incWorkingChannels,
                    favoriteChannels = incFavoriteChannels,
                    hiddenChannels = incHiddenChannels,
                    favoriteIds = incFavoriteIds,
                    thumbnailSize = thumbnailSize,
                    epgMap = incEpgMap,
                    scanProgress = incScanProgress,
                    untestedEnabledCount = untestedIncCount,
                    enabledTotalCount = enabledIncTotalCount,
                    nowTick = nowTick,
                    pinSet = !incPinHash.isNullOrBlank(),
                    unlocked = incUnlocked,
                    onLockSidebarFocus = { sidebarFocusGuard = it },
                    onUnlock = { entered ->
                        val ok = incPinHash == CatalogData.sha256Hex(entered.trim())
                        if (ok) {
                            incUnlocked = true
                            touchProfile2Used()
                        }
                        ok
                    },
                    onSetPin = { newPin ->
                        val hash = if (newPin.isNullOrBlank()) null else CatalogData.sha256Hex(newPin.trim())
                        incPinHash = hash
                        incUnlocked = true
                        scope.launch { prefsRepo.saveIncognitoPinHash(hash) }
                    },
                    onLock = { incUnlocked = false },
                    onExit = {
                        incUnlocked = false
                        nav = NavSection.HOME
                        contentEntryFocusTick++
                    },
                    onClearAll = {
                        incPlaylists = emptyList()
                        incChannels = emptyList()
                        incFavoriteIds = emptySet()
                        incFavoriteSnapshots = emptyMap()
                        incHiddenIds = emptySet()
                        incHiddenSnapshots = emptyMap()
                        incWatchCounts = emptyMap()
                        incChannelSyncOffsets = emptyMap()
                        incEpgMap = emptyMap()
                        incPinHash = null
                        incUnlocked = false
                        scope.launch { prefsRepo.clearIncognitoAll() }
                    },
                    onRenameProfile = { nextName ->
                        profile2Name = nextName
                        scope.launch { prefsRepo.saveProfile2Name(nextName) }
                    },
                    onSetAutoDeleteDays = { days ->
                        profile2AutoDeleteDays = days
                        scope.launch { prefsRepo.saveProfile2AutoDeleteDays(days) }
                    },
                    onDeleteProfile = { deleteProfile2() },
                    onAddUrl = { name, url, epg -> handleAddUrl(PlaylistScope.INCOGNITO, name, url, epg) },
                    onPickFile = {
                        onPickPlaylistFile { files ->
                            handleImportFiles(PlaylistScope.INCOGNITO, files)
                        }
                    },
                    onUpdatePlaylist = { id, name, url, epg ->
                        incPlaylists = incPlaylists.map {
                            if (it.id == id) it.copy(
                                name = name.ifBlank { it.name },
                                url = if (it.sourceType == "url") url.trim() else it.url,
                                epgUrl = epg.trim().ifBlank { null }
                            ) else it
                        }
                        scope.launch { prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, incPlaylists) }
                    },
                    onTogglePlaylistEnabled = { id, enabled ->
                        incPlaylists = incPlaylists.map { if (it.id == id) it.copy(enabled = enabled) else it }
                        scope.launch { prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, incPlaylists) }
                    },
                    onDeletePlaylist = { id ->
                        incPlaylists = incPlaylists.filterNot { it.id == id }
                        incChannels = incChannels.filterNot { it.playlistId == id }
                        val plsSnap = incPlaylists
                        val chSnap = incChannels
                        val favSnap = incFavoriteIds
                        scope.launch {
                            prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, plsSnap)
                            prefsRepo.saveCachedChannels(PlaylistScope.INCOGNITO, chSnap, favSnap)
                        }
                    },
                    onScanAll = { startScan(PlaylistScope.INCOGNITO, maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = false) },
                    onContinueNext500 = { startScan(PlaylistScope.INCOGNITO, maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = true) },
                    onScanAllRemaining = {
                        if (untestedIncCount > 0) {
                            startScan(PlaylistScope.INCOGNITO, maxProbeCount = null, continueUntestedOnly = true)
                        } else {
                            startScan(PlaylistScope.INCOGNITO, maxProbeCount = null, continueUntestedOnly = false)
                        }
                    },
                    onScanOne = { startScan(PlaylistScope.INCOGNITO, onlyIds = setOf(it), maxProbeCount = MAX_SCAN_BATCH_SIZE, continueUntestedOnly = false) },
                    onCancelScan = { cancelActiveScan(PlaylistScope.INCOGNITO) },
                    onRetestChannel = { ch ->
                        scope.launch {
                            val r = serverClient.probeSingleUrl(ch.streamUrl, ch.httpReferrer, ch.userAgent)
                            incChannels = incChannels.map {
                                if (it.id == ch.id) it.copy(status = r.status, latencyMs = r.latencyMs, statusReason = r.reason) else it
                            }
                            incPlaylists = recomputeCounts(incPlaylists, incChannels)
                            prefsRepo.saveCachedChannels(PlaylistScope.INCOGNITO, incChannels, incFavoriteIds)
                        }
                    },
                    onWatchChannel = {
                        touchProfile2Used()
                        activeWatch = it to PlaylistScope.INCOGNITO
                    },
                    onToggleFavorite = { toggleFav(PlaylistScope.INCOGNITO, it) },
                    onUnhideChannel = { unhideChannel(PlaylistScope.INCOGNITO, it) }
                )

                NavSection.SETTINGS -> SettingsScreen(
                    scanMode = scanMode,
                    scanIntervalDays = scanIntervalDays,
                    lastScanAt = lastScanAt,
                    isScanning = scanProgress.active,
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
                    brandGroups = detectedBrandGroups,
                    disabledBrandGroups = disabledBrandGroups,
                    errorSkipSeconds = errorSkipSeconds,
                    showSkipNowButton = showSkipNowButton,
                    showStayHereButton = showStayHereButton,
                    availableLanguages = availableLanguages,
                    selectedLanguages = selectedLanguages,
                    otherLanguageBreakdown = otherLanguageBreakdown,
                    availableCategories = availableCategories,
                    disabledCategories = disabledCategories,
                    sidebarPinned = sidebarPinned,
                    sidebarBrandGroups = sidebarBrandGroups,
                    sidebarCategories = sidebarCategories,
                    playlistsCount = playlists.size,
                    channelsCount = channels.size,
                    scannedChannelsCount = channels.count { it.status != ChannelStatus.UNTESTED },
                    workingChannelsCount = workingChannels.size,
                    hiddenChannelsCount = hiddenChannels.size,
                    favoriteChannelsCount = favoriteChannels.size,
                    backupFolderLabel = backupFolder.label,
                    backupFolderPath = backupFolder.path,
                    backupFolderSurvivesUninstall = backupFolder.survivesUninstall,
                    backupStatusMsg = backupStatusMsg,
                    backupErrorMsg = backupErrorMsg,
                    profile2Enabled = profile2Enabled,
                    profile2Name = profile2Name,
                    profile2AutoDeleteDays = profile2AutoDeleteDays,
                    profile2PlaylistsCount = incPlaylists.size,
                    profile2ChannelsCount = incChannels.size,
                    profile2FavoritesCount = incFavoriteChannels.size,
                    onSelectScanMode = { mode ->
                        scanMode = mode
                        scope.launch { prefsRepo.saveScanMode(mode) }
                    },
                    onSetScanIntervalDays = { days ->
                        val clamped = days.coerceIn(1, 365)
                        scanIntervalDays = clamped
                        scope.launch { prefsRepo.saveScanIntervalDays(clamped) }
                    },
                    onSelectThumbnailSize = { size ->
                        thumbnailSize = size
                        scope.launch { prefsRepo.saveThumbnailSize(size) }
                    },
                    onSelectMaxLatency = { ms ->
                        maxLatencyMs = ms
                        scope.launch { prefsRepo.saveMaxLatencyMs(ms) }
                    },
                    onSelectPlayerStep2Mode = { mode ->
                        playerStep2Mode = mode
                        scope.launch { prefsRepo.savePlayerStep2Mode(mode) }
                    },
                    onSelectPlayerStep3Mode = { mode ->
                        playerStep3Mode = mode
                        scope.launch { prefsRepo.savePlayerStep3Mode(mode) }
                    },
                    onSelectPlayerStep4Mode = { mode ->
                        playerStep4Mode = mode
                        scope.launch { prefsRepo.savePlayerStep4Mode(mode) }
                    },
                    onSelectPlayerControlsTimeoutSeconds = { sec ->
                        playerControlsTimeoutSeconds = sec
                        scope.launch { prefsRepo.savePlayerControlsTimeoutSeconds(sec) }
                    },
                    onToggleHomeFavorites = {
                        val next = !showHomeFavorites
                        showHomeFavorites = next
                        scope.launch { prefsRepo.saveShowHomeFavorites(next) }
                    },
                    onToggleHomeFrequent = {
                        val next = !showHomeFrequent
                        showHomeFrequent = next
                        scope.launch { prefsRepo.saveShowHomeFrequent(next) }
                    },
                    onToggleHomeRecent = {
                        val next = !showHomeRecent
                        showHomeRecent = next
                        scope.launch { prefsRepo.saveShowHomeRecent(next) }
                    },
                    onToggleHomeCategories = {
                        val next = !showHomeCategories
                        showHomeCategories = next
                        scope.launch { prefsRepo.saveShowHomeCategories(next) }
                    },
                    onToggleCustomBrandRows = {
                        val next = !customBrandRowsEnabled
                        customBrandRowsEnabled = next
                        scope.launch { prefsRepo.saveCustomBrandRowsEnabled(next) }
                    },
                    onToggleBrandGroup = { key ->
                        val lower = key.lowercase()
                        val next = if (disabledBrandGroups.contains(lower)) disabledBrandGroups - lower else disabledBrandGroups + lower
                        disabledBrandGroups = next
                        scope.launch { prefsRepo.saveDisabledBrandGroups(next) }
                    },
                    onEnableAllBrandGroups = {
                        disabledBrandGroups = emptySet()
                        scope.launch { prefsRepo.saveDisabledBrandGroups(emptySet()) }
                    },
                    onSelectErrorSkipSeconds = { sec ->
                        errorSkipSeconds = sec
                        scope.launch { prefsRepo.saveErrorSkipSeconds(sec) }
                    },
                    onToggleShowSkipNowButton = {
                        val next = !showSkipNowButton
                        showSkipNowButton = next
                        scope.launch { prefsRepo.saveShowSkipNowButton(next) }
                    },
                    onToggleShowStayHereButton = {
                        val next = !showStayHereButton
                        showStayHereButton = next
                        scope.launch { prefsRepo.saveShowStayHereButton(next) }
                    },
                    onToggleLanguage = { lang ->
                        val next = when {
                            selectedLanguages.contains(CatalogData.ALL_LANGUAGES_SENTINEL) -> setOf(lang)
                            selectedLanguages.contains(lang) -> selectedLanguages - lang
                            else -> selectedLanguages + lang
                        }
                        selectedLanguages = next
                        scope.launch { prefsRepo.saveSelectedLanguages(next) }
                    },
                    onClearLanguages = {
                        val next = setOf(CatalogData.ALL_LANGUAGES_SENTINEL)
                        selectedLanguages = next
                        scope.launch { prefsRepo.saveSelectedLanguages(next) }
                    },
                    onTurnAllLanguagesOff = {
                        selectedLanguages = emptySet()
                        scope.launch { prefsRepo.saveSelectedLanguages(emptySet()) }
                    },
                    onToggleCategory = { catName ->
                        val key = catName.trim().lowercase().ifBlank { "other" }
                        val next = if (disabledCategories.contains(key)) disabledCategories - key else disabledCategories + key
                        disabledCategories = next
                        scope.launch { prefsRepo.saveDisabledCategories(next) }
                    },
                    onEnableAllCategories = {
                        disabledCategories = emptySet()
                        scope.launch { prefsRepo.saveDisabledCategories(emptySet()) }
                    },
                    onDisableAllCategories = {
                        val allKeys = baseCategories.mapTo(HashSet()) { (catName, _) ->
                            catName.trim().lowercase().ifBlank { "other" }
                        }
                        disabledCategories = allKeys
                        scope.launch { prefsRepo.saveDisabledCategories(allKeys) }
                    },
                    onToggleSidebarPinned = { token ->
                        val next = if (sidebarPinned.contains(token)) {
                            sidebarPinned.filterNot { it == token }
                        } else {
                            sidebarPinned + token
                        }
                        sidebarPinned = next
                        scope.launch { prefsRepo.saveSidebarPinned(next) }
                    },
                    onClearSidebarPinned = {
                        sidebarPinned = emptyList()
                        activeSidebarFilter = null
                        scope.launch { prefsRepo.saveSidebarPinned(emptyList()) }
                    },
                    onRestoreAllHidden = { restoreAllHidden(PlaylistScope.STANDARD) },
                    onChooseBackupFolder = {
                        sidebarFocusGuard = true
                        showBackupFolderPicker = true
                    },
                    onExportBackup = {
                        val playlistsSnap = playlists
                        val channelsSnap = channels
                        val favIdsSnap = favoriteIds
                        val favSnap = favoriteChannels
                        val hidSnap = hiddenChannels
                        val recentSnap = recentIds
                        val watchCountsSnap = watchCounts
                        val incPlaylistsSnap = incPlaylists
                        val incChannelsSnap = incChannels
                        val incFavIdsSnap = incFavoriteIds
                        val incFavSnap = incFavoriteChannels
                        val incHidSnap = incHiddenChannels
                        val incWatchCountsSnap = incWatchCounts
                        val incRecentSnap = incRecentIds
                        val stdSyncSnap = channelSyncOffsets
                        val incSyncSnap = incChannelSyncOffsets
                        val folderSnap = backupFolder
                        backupErrorMsg = null
                        backupStatusMsg = "Saving backup to ${folderSnap.label}…"
                        scope.launch {
                            val json = withContext(Dispatchers.Default) {
                                prefsRepo.buildFullBackupJson(
                                    playlists = playlistsSnap,
                                    channels = channelsSnap,
                                    favoriteIds = favIdsSnap,
                                    favorites = favSnap,
                                    hidden = hidSnap,
                                    recentIds = recentSnap,
                                    watchCounts = watchCountsSnap,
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
                                    incPlaylists = incPlaylistsSnap,
                                    incChannels = incChannelsSnap,
                                    incFavoriteIds = incFavIdsSnap,
                                    incFavorites = incFavSnap,
                                    incHidden = incHidSnap,
                                    incWatchCounts = incWatchCountsSnap,
                                    channelSyncOffsets = stdSyncSnap,
                                    incChannelSyncOffsets = incSyncSnap,
                                    incRecentIds = incRecentSnap
                                )
                            }
                            val result = withContext(Dispatchers.IO) {
                                BackupStorage.exportBackup(context, json, folderSnap)
                            }
                            if (result.success) {
                                backupErrorMsg = null
                                val p2Text = if (profile2Enabled || incChannelsSnap.isNotEmpty()) {
                                    ", plus $profile2Name (${incPlaylistsSnap.size} playlist(s), ${incChannelsSnap.size} channel(s))"
                                } else ""
                                backupStatusMsg = "Exported ${playlistsSnap.size} playlist(s), ${channelsSnap.size} channel(s), ${favSnap.size} favorite(s), ${hidSnap.size} hidden$p2Text. ${result.message}"
                            } else {
                                backupStatusMsg = null
                                backupErrorMsg = result.message
                            }
                        }
                    },
                    onImportBackup = {
                        backupErrorMsg = null
                        backupStatusMsg = "Scanning TV storage for backup files…"
                        scope.launch {
                            val found = withContext(Dispatchers.IO) {
                                BackupStorage.listAvailableBackupFiles(context, backupFolder)
                            }
                            availableBackupFiles = found
                            backupStatusMsg = null
                            sidebarFocusGuard = true
                            showBackupFileChooser = true
                        }
                    },
                    onCreateProfile2 = { chosenName ->
                        val clean = chosenName.trim().ifBlank { "Profile 2" }
                        profile2Name = clean
                        profile2Enabled = true
                        incUnlocked = true
                        touchProfile2Used()
                        scope.launch {
                            prefsRepo.saveProfile2Name(clean)
                            prefsRepo.saveProfile2Enabled(true)
                        }
                    },
                    onOpenProfile2 = {
                        touchProfile2Used()
                        nav = NavSection.INCOGNITO
                        contentEntryFocusTick++
                    },
                    onSetProfile2AutoDeleteDays = { days ->
                        profile2AutoDeleteDays = days
                        scope.launch { prefsRepo.saveProfile2AutoDeleteDays(days) }
                    },
                    onDeleteProfile2 = { deleteProfile2() },
                    onRefreshEpg = { fetchEpgFor(PlaylistScope.STANDARD, playlists) },
                    onRescanAll = { startScan(PlaylistScope.STANDARD) },
                    onResetDefaultPlaylists = {
                        playlists = CatalogData.defaultPlaylists
                        channels = emptyList()
                        epgMap = emptyMap()
                        scope.launch { prefsRepo.savePlaylists(PlaylistScope.STANDARD, playlists) }
                        startScan(PlaylistScope.STANDARD)
                    },
                    lastCrashReport = latestCrashReport,
                    onViewCrashReport = { showCrashDialog = true },
                    onClearCrashReport = {
                        onClearCrashReport()
                        latestCrashReport = null
                        showCrashDialog = false
                    },
                    entryFocusTick = if (nav == NavSection.SETTINGS) contentEntryFocusTick else 0
                )
            }
        }

        // Collapse expanded "More" overflow automatically whenever sidebar closes
        LaunchedEffect(sidebarExpanded) {
            if (!sidebarExpanded) sidebarMoreOpen = false
        }

        // Subtle scrim dims thumbnails behind the expanded menu (never reflows or pushes content sideways)
        if (scrimAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = collapsedRailWidth)
                    .zIndex(10f)
                    .focusProperties { canFocus = false }
                    .background(Color.Black.copy(alpha = scrimAlpha))
                    .clickable(enabled = sidebarExpanded) {
                        exitSidebarToContent(waitForLayout = false)
                    }
            )
        }

        // Build deterministic sidebar focus order so D-pad Up/Down never stalls on Android TV 14
        val sidebarEntries = remember(pinnedSidebarItems, sidebarMoreOpen, sidebarExpanded, profile2Enabled) {
            buildList {
                add("nav:home")
                add("nav:favorites")
                add("nav:playlists")
                add("nav:search")
                pinnedSidebarItems.take(5).forEach { (type, key, _) -> add("pin:$type:$key") }
                if (pinnedSidebarItems.size > 5) {
                    add("action:more")
                    if (sidebarExpanded && sidebarMoreOpen) {
                        pinnedSidebarItems.drop(5).forEach { (type, key, _) -> add("pin:$type:$key") }
                    }
                }
                if (profile2Enabled) add("nav:profile2")
                add("nav:settings")
            }
        }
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
                        focusedSidebarKey = entryKey
                    }
                }
        }

        // YouTube TV-style overlay left rail: strict opt-in focus so content updates/removals never activate it
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(railWidth)
                .fillMaxHeight()
                .zIndex(20f)
                .clipToBounds()
                .background(if (inIncognito) Color(0xFF0E0E17) else CinemaRail)
                .pointerInput(sidebarExpanded, sidebarFocusGuard) {
                    detectTapGestures {
                        if (!sidebarExpanded && !sidebarFocusGuard) {
                            openSidebar()
                        }
                    }
                }
                .focusProperties { canFocus = !sidebarFocusGuard && (sidebarFocusArmed || sidebarExpanded) }
                .focusGroup()
                .onFocusChanged {
                    if (it.hasFocus) {
                        if (!sidebarFocusArmed || sidebarFocusGuard || (lastScanEndedAt > 0L && (System.currentTimeMillis() - lastScanEndedAt) < 450L)) {
                            exitSidebarToContent(waitForLayout = false)
                            return@onFocusChanged
                        }
                        sidebarExpanded = true
                    } else {
                        sidebarExpanded = false
                        sidebarMoreOpen = false
                        sidebarFocusArmed = false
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
                            focusedSidebarKey = targetKey
                            scope.launch {
                                androidx.compose.runtime.withFrameNanos { }
                                runCatching { sidebarReq(targetKey).requestFocus() }
                            }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            if (sidebarEntries.isEmpty()) return@onPreviewKeyEvent false
                            val curIdx = sidebarEntries.indexOf(focusedSidebarKey).takeIf { it >= 0 } ?: 0
                            val prevIdx = (curIdx - 1).coerceAtLeast(0)
                            val targetKey = sidebarEntries[prevIdx]
                            focusedSidebarKey = targetKey
                            scope.launch {
                                androidx.compose.runtime.withFrameNanos { }
                                runCatching { sidebarReq(targetKey).requestFocus() }
                            }
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> true
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            exitSidebarToContent(waitForLayout = false)
                            true
                        }
                        KeyEvent.KEYCODE_BACK -> {
                            if (sidebarMoreOpen) {
                                sidebarMoreOpen = false
                                focusedSidebarKey = "action:more"
                                scope.launch {
                                    androidx.compose.runtime.withFrameNanos { }
                                    runCatching { sidebarReq("action:more").requestFocus() }
                                }
                            } else {
                                exitSidebarToContent(waitForLayout = false)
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
                ) {
                    activeSidebarFilter = null
                    nav = NavSection.HOME
                    exitSidebarToContent(waitForLayout = true, ensureContentFocus = true)
                }
                SidebarNavItem(
                    label = "Favorites",
                    icon = Icons.Filled.Star,
                    selected = nav == NavSection.FAVORITES,
                    expanded = sidebarExpanded,
                    modifier = sidebarItemMod("nav:favorites")
                ) {
                    nav = NavSection.FAVORITES
                    exitSidebarToContent(waitForLayout = true, ensureContentFocus = true)
                }
                SidebarNavItem(
                    label = "Playlists",
                    icon = Icons.Filled.List,
                    selected = nav == NavSection.PLAYLISTS,
                    expanded = sidebarExpanded,
                    modifier = sidebarItemMod("nav:playlists")
                ) {
                    nav = NavSection.PLAYLISTS
                    exitSidebarToContent(waitForLayout = true, ensureContentFocus = true)
                }
                SidebarNavItem(
                    label = "Search",
                    icon = Icons.Filled.Search,
                    selected = nav == NavSection.SEARCH,
                    expanded = sidebarExpanded,
                    modifier = sidebarItemMod("nav:search")
                ) {
                    nav = NavSection.SEARCH
                    exitSidebarToContent(waitForLayout = true, ensureContentFocus = true)
                }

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
                            onClick = {
                                activeSidebarFilter = Triple(type, key, label)
                                nav = NavSection.HOME
                                exitSidebarToContent(waitForLayout = true, ensureContentFocus = true)
                            }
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
                            sidebarMoreOpen = next
                            if (next) {
                                val firstExtra = pinnedSidebarItems.getOrNull(5)
                                if (firstExtra != null) {
                                    val extraKey = "pin:${firstExtra.first}:${firstExtra.second}"
                                    scope.launch {
                                        androidx.compose.runtime.withFrameNanos { }
                                        delay(24)
                                        focusedSidebarKey = extraKey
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
                                    onClick = {
                                        activeSidebarFilter = Triple(type, key, label)
                                        nav = NavSection.HOME
                                        exitSidebarToContent(waitForLayout = true, ensureContentFocus = true)
                                    }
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
                    ) {
                        touchProfile2Used()
                        nav = NavSection.INCOGNITO
                        exitSidebarToContent(waitForLayout = true, ensureContentFocus = true)
                    }
                }

                SidebarNavItem(
                    label = "Settings",
                    icon = Icons.Filled.Settings,
                    selected = nav == NavSection.SETTINGS,
                    expanded = sidebarExpanded,
                    modifier = sidebarItemMod("nav:settings")
                ) {
                    nav = NavSection.SETTINGS
                    exitSidebarToContent(waitForLayout = true, ensureContentFocus = true)
                }
            }

            // Crisp right-edge hairline divider separating rail from content
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = if (sidebarExpanded) 0.16f else 0.08f))
            )
        }

        if (backExitPromptAt > 0L) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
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

        val activeReport = latestCrashReport
        if (showCrashDialog && activeReport != null) {
            CrashReportDialog(
                report = activeReport,
                onClearLog = {
                    onClearCrashReport()
                    latestCrashReport = null
                    showCrashDialog = false
                },
                onDismiss = { showCrashDialog = false }
            )
        }

        if (showBackupFolderPicker) {
            val rootFolders = remember(showBackupFolderPicker) { BackupStorage.listRootFolders(context) }
            BackupFolderPickerDialog(
                currentFolder = backupFolder,
                rootFolders = rootFolders,
                hasAllFilesAccess = BackupStorage.hasAllFilesAccess(),
                onLoadSubfolders = { path -> BackupStorage.listSubfolders(path) },
                onCreateBackupSubfolder = { parent -> BackupStorage.createSubfolder(parent, "IPTV-Backups") },
                onSelectFolder = { chosen ->
                    backupFolder = chosen
                    showBackupFolderPicker = false
                    sidebarFocusGuard = false
                    backupErrorMsg = null
                    backupStatusMsg = "Backup folder set to ${chosen.label}" +
                        if (chosen.survivesUninstall) " (survives uninstall)." else " (warning: deleted on uninstall)."
                    scope.launch {
                        prefsRepo.saveBackupFolder(chosen.id, chosen.path, chosen.label)
                    }
                },
                onRequestAllFilesAccess = {
                    BackupStorage.openAllFilesAccessSettings(context)
                },
                onDismiss = {
                    showBackupFolderPicker = false
                    sidebarFocusGuard = false
                }
            )
        }

        if (showBackupFileChooser) {
            BackupFileChooserDialog(
                files = availableBackupFiles,
                onRefresh = {
                    scope.launch {
                        availableBackupFiles = withContext(Dispatchers.IO) {
                            BackupStorage.listAvailableBackupFiles(context, backupFolder)
                        }
                    }
                },
                onChooseFile = { entry ->
                    showBackupFileChooser = false
                    sidebarFocusGuard = false
                    backupErrorMsg = null
                    backupStatusMsg = "Restoring ${entry.name}…"
                    scope.launch {
                        val raw = withContext(Dispatchers.IO) {
                            BackupStorage.readBackupFile(context, entry)
                        }
                        if (raw.isNullOrBlank()) {
                            backupStatusMsg = null
                            backupErrorMsg = "Could not read ${entry.name}."
                            return@launch
                        }
                        val parsed = withContext(Dispatchers.Default) {
                            prefsRepo.parseFullBackupJson(raw)
                        }
                        if (parsed == null) {
                            backupStatusMsg = null
                            backupErrorMsg = "${entry.name} is not a valid IPTV backup JSON file."
                            return@launch
                        }
                        if (!parsed.isFullBackup && parsed.favorites.isEmpty() && parsed.hidden.isEmpty()) {
                            backupStatusMsg = null
                            backupErrorMsg = "${entry.name} has no valid playlists, settings, or channel data."
                            return@launch
                        }

                        fun mergeScopeLists(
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
                                    status = if (rawCh.status == ChannelStatus.OFFLINE || rawCh.status == ChannelStatus.RESTRICTED || rawCh.status == ChannelStatus.UNTESTED) rawCh.status else ChannelStatus.WORKING
                                )
                                newFavIds.add(rId)
                                newFavSnaps[rId] = snap
                            }
                            val finalFavIds = newFavIds - newHidIds
                            val finalFavSnaps = newFavSnaps.filterKeys { !newHidIds.contains(it) }
                            return (newHidIds to newHidSnaps) to (finalFavIds to finalFavSnaps)
                        }

                        var nextChannels = channels
                        if (parsed.channels.isNotEmpty()) {
                            nextChannels = parsed.channels
                            channels = parsed.channels
                        }
                        var nextPlaylists = playlists
                        if (parsed.playlists.isNotEmpty()) {
                            nextPlaylists = recomputeCounts(parsed.playlists, nextChannels)
                            playlists = nextPlaylists
                        } else if (parsed.channels.isNotEmpty()) {
                            nextPlaylists = recomputeCounts(playlists, nextChannels)
                            playlists = nextPlaylists
                        }

                        val (hidPair, favPair) = mergeScopeLists(
                            impFavs = parsed.favorites,
                            impHid = parsed.hidden,
                            baseChannels = nextChannels,
                            baseHidIds = hiddenIds,
                            baseHidSnaps = hiddenSnapshots,
                            baseFavIds = favoriteIds,
                            baseFavSnaps = favoriteSnapshots,
                            targetScope = PlaylistScope.STANDARD
                        )
                        hiddenIds = hidPair.first
                        hiddenSnapshots = hidPair.second
                        favoriteIds = favPair.first
                        favoriteSnapshots = favPair.second

                        parsed.recentIds?.let {
                            recentIds = it.take(CatalogData.MAX_RECENT_DISPLAY)
                        }
                        parsed.watchCounts?.let {
                            watchCounts = it
                        }
                        parsed.channelSyncOffsets?.let {
                            channelSyncOffsets = it
                        }
                        val importedLastScan = parsed.lastScanAt ?: 0L
                        if (importedLastScan > 0L) {
                            lastScanAt = importedLastScan
                        } else if (nextChannels.any { it.status == ChannelStatus.WORKING }) {
                            lastScanAt = System.currentTimeMillis()
                        }

                        parsed.settings?.let { s ->
                            s.selectedLanguages?.let { selectedLanguages = it }
                            s.disabledCategories?.let { disabledCategories = it }
                            s.disabledBrandGroups?.let { disabledBrandGroups = it }
                            s.sidebarPinned?.let { sidebarPinned = it }
                            s.scanMode?.takeIf { it in setOf("first_time", "on_launch", "every_n_days") }?.let { scanMode = it }
                            s.scanIntervalDays?.let { scanIntervalDays = it.coerceIn(1, 365) }
                            s.thumbnailSize?.takeIf { it in setOf("small", "medium", "large") }?.let { thumbnailSize = it }
                            s.maxLatencyMs?.takeIf { it in setOf(0, 200, 400, 800) }?.let { maxLatencyMs = it }
                            s.playerStep2Mode?.takeIf { it in setOf("recent", "frequent", "favorite") }?.let { playerStep2Mode = it }
                            s.playerStep3Mode?.takeIf { it in setOf("none", "recent", "frequent", "favorite", "category", "all") }?.let { playerStep3Mode = it }
                            s.playerStep4Mode?.takeIf { it in setOf("none", "recent", "frequent", "favorite", "category", "all") }?.let { playerStep4Mode = it }
                            s.playerControlsTimeoutSeconds?.takeIf { it in setOf(5, 8, 10, 15, 20, 30, 45, 60) }?.let { playerControlsTimeoutSeconds = it }
                            s.showHomeFavorites?.let { showHomeFavorites = it }
                            s.showHomeFrequent?.let { showHomeFrequent = it }
                            s.showHomeRecent?.let { showHomeRecent = it }
                            s.showHomeCategories?.let { showHomeCategories = it }
                            s.customBrandRowsEnabled?.let { customBrandRowsEnabled = it }
                            s.errorSkipSeconds?.takeIf { it in setOf(0, 1, 2, 3, 5, 8, 10) }?.let { errorSkipSeconds = it }
                            s.showSkipNowButton?.let { showSkipNowButton = it }
                            s.showStayHereButton?.let { showStayHereButton = it }
                        }

                        var restoredProfile2 = false
                        val p2 = parsed.profile2
                        if (p2 != null && (p2.enabled || p2.playlists.isNotEmpty() || p2.channels.isNotEmpty())) {
                            restoredProfile2 = true
                            profile2Enabled = p2.enabled
                            profile2Name = p2.name
                            profile2AutoDeleteDays = p2.autoDeleteDays
                            profile2LastUsedAt = if (p2.lastUsedAt > 0L) p2.lastUsedAt else System.currentTimeMillis()
                            incPinHash = p2.pinHash
                            val nextIncCh = if (p2.channels.isNotEmpty()) p2.channels else incChannels
                            if (p2.channels.isNotEmpty()) incChannels = p2.channels
                            if (p2.playlists.isNotEmpty()) {
                                incPlaylists = recomputeCounts(p2.playlists, nextIncCh)
                            }
                            val (incHidPair, incFavPair) = mergeScopeLists(
                                impFavs = p2.favorites,
                                impHid = p2.hidden,
                                baseChannels = nextIncCh,
                                baseHidIds = emptySet(),
                                baseHidSnaps = emptyMap(),
                                baseFavIds = emptySet(),
                                baseFavSnaps = emptyMap(),
                                targetScope = PlaylistScope.INCOGNITO
                            )
                            incHiddenIds = incHidPair.first
                            incHiddenSnapshots = incHidPair.second
                            incFavoriteIds = incFavPair.first
                            incFavoriteSnapshots = incFavPair.second
                            incWatchCounts = p2.watchCounts
                            p2.recentIds?.let { incRecentIds = it.take(CatalogData.MAX_RECENT_DISPLAY) }
                            p2.channelSyncOffsets?.let { incChannelSyncOffsets = it }
                        }

                        withContext(Dispatchers.IO) {
                            prefsRepo.savePlaylists(PlaylistScope.STANDARD, nextPlaylists)
                            prefsRepo.saveCachedChannels(PlaylistScope.STANDARD, nextChannels, favoriteIds)
                            prefsRepo.saveFileChannels(PlaylistScope.STANDARD, nextChannels.filter { ch ->
                                nextPlaylists.any { it.id == ch.playlistId && it.sourceType == "file" }
                            })
                            prefsRepo.saveHiddenIds(PlaylistScope.STANDARD, hiddenIds)
                            prefsRepo.saveHiddenSnapshots(PlaylistScope.STANDARD, hiddenSnapshots)
                            prefsRepo.saveFavorites(PlaylistScope.STANDARD, favoriteIds)
                            prefsRepo.saveFavoriteSnapshots(PlaylistScope.STANDARD, favoriteSnapshots)
                            prefsRepo.saveRecent(PlaylistScope.STANDARD, recentIds)
                            prefsRepo.saveWatchCounts(PlaylistScope.STANDARD, watchCounts)
                            prefsRepo.saveChannelSyncOffsets(PlaylistScope.STANDARD, channelSyncOffsets)
                            if (lastScanAt > 0L) prefsRepo.saveLastScanAt(lastScanAt)

                            prefsRepo.saveSelectedLanguages(selectedLanguages)
                            prefsRepo.saveDisabledCategories(disabledCategories)
                            prefsRepo.saveDisabledBrandGroups(disabledBrandGroups)
                            prefsRepo.saveSidebarPinned(sidebarPinned)
                            prefsRepo.saveScanMode(scanMode)
                            prefsRepo.saveScanIntervalDays(scanIntervalDays)
                            prefsRepo.saveThumbnailSize(thumbnailSize)
                            prefsRepo.saveMaxLatencyMs(maxLatencyMs)
                            prefsRepo.savePlayerStep2Mode(playerStep2Mode)
                            prefsRepo.savePlayerStep3Mode(playerStep3Mode)
                            prefsRepo.savePlayerStep4Mode(playerStep4Mode)
                            prefsRepo.savePlayerControlsTimeoutSeconds(playerControlsTimeoutSeconds)
                            prefsRepo.saveShowHomeFavorites(showHomeFavorites)
                            prefsRepo.saveShowHomeFrequent(showHomeFrequent)
                            prefsRepo.saveShowHomeRecent(showHomeRecent)
                            prefsRepo.saveShowHomeCategories(showHomeCategories)
                            prefsRepo.saveCustomBrandRowsEnabled(customBrandRowsEnabled)
                            prefsRepo.saveErrorSkipSeconds(errorSkipSeconds)
                            prefsRepo.saveShowSkipNowButton(showSkipNowButton)
                            prefsRepo.saveShowStayHereButton(showStayHereButton)

                            if (restoredProfile2) {
                                prefsRepo.saveProfile2Enabled(profile2Enabled)
                                prefsRepo.saveProfile2Name(profile2Name)
                                prefsRepo.saveProfile2AutoDeleteDays(profile2AutoDeleteDays)
                                prefsRepo.saveProfile2LastUsedAt(profile2LastUsedAt)
                                prefsRepo.saveIncognitoPinHash(incPinHash)
                                prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, incPlaylists)
                                prefsRepo.saveCachedChannels(PlaylistScope.INCOGNITO, incChannels, incFavoriteIds)
                                prefsRepo.saveFileChannels(PlaylistScope.INCOGNITO, incChannels.filter { ch ->
                                    incPlaylists.any { it.id == ch.playlistId && it.sourceType == "file" }
                                })
                                prefsRepo.saveHiddenIds(PlaylistScope.INCOGNITO, incHiddenIds)
                                prefsRepo.saveHiddenSnapshots(PlaylistScope.INCOGNITO, incHiddenSnapshots)
                                prefsRepo.saveFavorites(PlaylistScope.INCOGNITO, incFavoriteIds)
                                prefsRepo.saveFavoriteSnapshots(PlaylistScope.INCOGNITO, incFavoriteSnapshots)
                                prefsRepo.saveWatchCounts(PlaylistScope.INCOGNITO, incWatchCounts)
                                prefsRepo.saveRecent(PlaylistScope.INCOGNITO, incRecentIds)
                                prefsRepo.saveChannelSyncOffsets(PlaylistScope.INCOGNITO, incChannelSyncOffsets)
                            }
                        }

                        backupErrorMsg = null
                        val parts = ArrayList<String>()
                        if (parsed.playlists.isNotEmpty()) parts.add("${parsed.playlists.size} playlist(s)")
                        if (parsed.channels.isNotEmpty()) parts.add("${parsed.channels.size} channel(s)")
                        parts.add("${parsed.favorites.size} favorite(s)")
                        parts.add("${parsed.hidden.size} hidden")
                        if (parsed.settings != null) parts.add("settings")
                        if (restoredProfile2) parts.add("$profile2Name (${incChannels.size} ch)")
                        backupStatusMsg = "Restored ${entry.name}: ${parts.joinToString(", ")}."
                    }
                },
                onDismiss = {
                    showBackupFileChooser = false
                    sidebarFocusGuard = false
                }
            )
        }
    }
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
    val bg by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF1F1F1)
            selected -> Color(0xFF23232B)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "nav_bg"
    )
    val contentTint by androidx.compose.animation.animateColorAsState(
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
    val bg by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF1F1F1)
            selected -> Color(0xFF23232B)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "shortcut_bg"
    )
    val contentTint by androidx.compose.animation.animateColorAsState(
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
