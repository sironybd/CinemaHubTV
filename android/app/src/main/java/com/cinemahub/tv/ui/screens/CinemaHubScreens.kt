package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import com.cinemahub.tv.R
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.ChannelStatus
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CinemaHubApp(
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    onVoiceSearch: ((String) -> Unit) -> Unit,
    onPickPlaylistFile: ((fileName: String, content: String) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()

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
    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }

    // Standard IPTV state
    var playlists by remember { mutableStateOf<List<IptvPlaylist>>(CatalogData.defaultPlaylists) }
    var channels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var favoriteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var recentIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var watchCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var hiddenIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedLanguages by remember { mutableStateOf<Set<String>>(emptySet()) }
    var epgMap by remember { mutableStateOf<Map<String, List<EpgProgram>>>(emptyMap()) }
    var scanProgress by remember { mutableStateOf(ScanProgress()) }
    var stdScanJob by remember { mutableStateOf<Job?>(null) }

    // Completely isolated Incognito state
    var incPlaylists by remember { mutableStateOf<List<IptvPlaylist>>(emptyList()) }
    var incChannels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var incFavoriteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var incHiddenIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var incWatchCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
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

    fun startScan(targetScope: PlaylistScope, onlyId: String? = null) {
        val existingJob = if (targetScope == PlaylistScope.INCOGNITO) incScanJob else stdScanJob
        existingJob?.cancel()

        val job = scope.launch {
            val sourcePls = if (targetScope == PlaylistScope.INCOGNITO) incPlaylists else playlists
            val existingChs = if (targetScope == PlaylistScope.INCOGNITO) incChannels else channels
            val targets = sourcePls.filter { it.enabled && (onlyId == null || it.id == onlyId) }
            if (targets.isEmpty()) return@launch

            val setProg: (ScanProgress) -> Unit = { p ->
                if (targetScope == PlaylistScope.INCOGNITO) incScanProgress = p else scanProgress = p
            }

            setProg(ScanProgress(active = true, label = "Loading ${targets.size} playlist(s)...", checked = 0, total = targets.size))

            val replacedIds = HashSet<String>()
            val loadedList = ArrayList<IptvChannel>()
            var updatedPls = sourcePls

            for ((idx, pl) in targets.withIndex()) {
                replacedIds.add(pl.id)
                if (pl.sourceType == "file") {
                    loadedList.addAll(existingChs.filter { it.playlistId == pl.id })
                } else {
                    runCatching { serverClient.fetchAndParsePlaylist(pl) }
                        .onSuccess { res ->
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
                setProg(ScanProgress(active = true, label = "Loading playlists...", checked = idx + 1, total = targets.size))
            }

            val activeFavs = if (targetScope == PlaylistScope.INCOGNITO) incFavoriteIds else favoriteIds
            var merged = CatalogData.dedupeChannels(
                existingChs.filterNot { replacedIds.contains(it.playlistId) } + loadedList,
                activeFavs
            ).first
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

            val toProbe = merged.filter { replacedIds.contains(it.playlistId) }
            val totalUnique = toProbe.map { it.streamUrl }.distinct().size
            var checked = 0
            var workingFound = 0
            val results = HashMap<String, Pair<ChannelStatus, Pair<Long?, String?>>>()

            setProg(ScanProgress(active = true, label = "Checking streams...", checked = 0, total = totalUnique))

            serverClient.probeChannelsBatch(toProbe, concurrency = 14) { res ->
                results[res.url] = res.status to (res.latencyMs to res.reason)
                checked++
                if (res.status == ChannelStatus.WORKING) workingFound++

                // Update UI in small chunks and remove duplicates keeping the fastest working copy
                if (checked % 6 == 0 || checked == totalUnique) {
                    val now = System.currentTimeMillis()
                    val updated = merged.map { ch ->
                        val r = results[ch.streamUrl]
                        if (r != null) ch.copy(
                            status = r.first,
                            latencyMs = r.second.first,
                            statusReason = r.second.second,
                            lastCheckedAt = now
                        ) else ch
                    }
                    val (deduped, removed) = CatalogData.dedupeChannels(updated, activeFavs)
                    merged = deduped
                    if (targetScope == PlaylistScope.INCOGNITO) {
                        incChannels = merged
                        incPlaylists = recomputeCounts(incPlaylists, merged)
                    } else {
                        channels = merged
                        playlists = recomputeCounts(playlists, merged)
                    }
                    val label = if (removed > 0) {
                        "Checking streams… $workingFound working · $removed duplicates removed"
                    } else {
                        "Checking streams… $workingFound working"
                    }
                    setProg(
                        ScanProgress(
                            active = true,
                            label = label,
                            checked = checked,
                            total = totalUnique,
                            workingFound = workingFound
                        )
                    )
                }
            }

            if (targetScope == PlaylistScope.STANDARD) {
                prefsRepo.saveCachedChannels(PlaylistScope.STANDARD, merged)
                if (onlyId == null) {
                    val now = System.currentTimeMillis()
                    lastScanAt = now
                    prefsRepo.saveLastScanAt(now)
                }
            }

            setProg(ScanProgress())
        }

        if (targetScope == PlaylistScope.INCOGNITO) incScanJob = job else stdScanJob = job
    }

    fun handleAddUrl(targetScope: PlaylistScope, name: String, url: String, epgUrl: String) {
        if (!isSafeHttpUrl(url)) return
        val newPl = IptvPlaylist(
            id = "pl-${targetScope.name.lowercase()}-${System.currentTimeMillis()}",
            name = name,
            url = url,
            sourceType = "url",
            scope = targetScope,
            enabled = true,
            epgUrl = epgUrl.ifBlank { null }?.takeIf { isSafeHttpUrl(it) }
        )
        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                incPlaylists = listOf(newPl) + incPlaylists
                prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, incPlaylists)
            } else {
                playlists = listOf(newPl) + playlists
                prefsRepo.savePlaylists(PlaylistScope.STANDARD, playlists)
            }
            startScan(targetScope, onlyId = newPl.id)
        }
    }

    fun handleImportFile(targetScope: PlaylistScope, fileName: String, content: String) {
        val plId = "pl-${targetScope.name.lowercase()}-file-${System.currentTimeMillis()}"
        val newPl = IptvPlaylist(
            id = plId,
            name = fileName.replace(Regex("\\.(m3u8?|txt)$", RegexOption.IGNORE_CASE), "").ifBlank { "Imported Playlist" },
            url = "",
            sourceType = "file",
            fileName = fileName,
            scope = targetScope,
            enabled = true
        )
        val parsed = serverClient.parseM3uText(content, newPl)
        if (parsed.channels.isEmpty()) return
        val plWithEpg = newPl.copy(detectedEpgUrls = parsed.epgUrls, channelCount = parsed.channels.size)

        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                incPlaylists = listOf(plWithEpg) + incPlaylists
                incChannels = incChannels + parsed.channels
                prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, incPlaylists)
                prefsRepo.saveFileChannels(PlaylistScope.INCOGNITO, incChannels.filter { ch ->
                    incPlaylists.any { it.id == ch.playlistId && it.sourceType == "file" }
                })
            } else {
                playlists = listOf(plWithEpg) + playlists
                channels = channels + parsed.channels
                prefsRepo.savePlaylists(PlaylistScope.STANDARD, playlists)
                prefsRepo.saveFileChannels(PlaylistScope.STANDARD, channels.filter { ch ->
                    playlists.any { it.id == ch.playlistId && it.sourceType == "file" }
                })
            }
            startScan(targetScope, onlyId = plId)
        }
    }

    fun toggleFav(targetScope: PlaylistScope, channelId: String) {
        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                incFavoriteIds = if (incFavoriteIds.contains(channelId)) incFavoriteIds - channelId else incFavoriteIds + channelId
                prefsRepo.saveFavorites(PlaylistScope.INCOGNITO, incFavoriteIds)
            } else {
                favoriteIds = if (favoriteIds.contains(channelId)) favoriteIds - channelId else favoriteIds + channelId
                prefsRepo.saveFavorites(PlaylistScope.STANDARD, favoriteIds)
            }
        }
    }

    fun hideChannel(targetScope: PlaylistScope, channelId: String) {
        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                incHiddenIds = incHiddenIds + channelId
                incFavoriteIds = incFavoriteIds - channelId
                incWatchCounts = incWatchCounts - channelId
                prefsRepo.saveHiddenIds(PlaylistScope.INCOGNITO, incHiddenIds)
                prefsRepo.saveFavorites(PlaylistScope.INCOGNITO, incFavoriteIds)
                prefsRepo.saveWatchCounts(PlaylistScope.INCOGNITO, incWatchCounts)
            } else {
                hiddenIds = hiddenIds + channelId
                favoriteIds = favoriteIds - channelId
                recentIds = recentIds.filterNot { it == channelId }
                watchCounts = watchCounts - channelId
                prefsRepo.saveHiddenIds(PlaylistScope.STANDARD, hiddenIds)
                prefsRepo.saveFavorites(PlaylistScope.STANDARD, favoriteIds)
                prefsRepo.saveRecent(PlaylistScope.STANDARD, recentIds)
                prefsRepo.saveWatchCounts(PlaylistScope.STANDARD, watchCounts)
            }
        }
    }

    fun unhideChannel(targetScope: PlaylistScope, channelId: String) {
        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                incHiddenIds = incHiddenIds - channelId
                prefsRepo.saveHiddenIds(PlaylistScope.INCOGNITO, incHiddenIds)
            } else {
                hiddenIds = hiddenIds - channelId
                prefsRepo.saveHiddenIds(PlaylistScope.STANDARD, hiddenIds)
            }
        }
    }

    fun restoreAllHidden(targetScope: PlaylistScope) {
        scope.launch {
            if (targetScope == PlaylistScope.INCOGNITO) {
                incHiddenIds = emptySet()
                prefsRepo.saveHiddenIds(PlaylistScope.INCOGNITO, emptySet())
            } else {
                hiddenIds = emptySet()
                prefsRepo.saveHiddenIds(PlaylistScope.STANDARD, emptySet())
            }
        }
    }

    fun deleteProfile2() {
        incPlaylists = emptyList()
        incChannels = emptyList()
        incFavoriteIds = emptySet()
        incHiddenIds = emptySet()
        incWatchCounts = emptyMap()
        incEpgMap = emptyMap()
        incPinHash = null
        incUnlocked = false
        profile2Enabled = false
        profile2Name = "Profile 2"
        profile2AutoDeleteDays = 0
        profile2LastUsedAt = 0L
        if (nav == NavSection.INCOGNITO) nav = NavSection.HOME
        scope.launch { prefsRepo.deleteProfile2All() }
    }

    fun touchProfile2Used() {
        val now = System.currentTimeMillis()
        profile2LastUsedAt = now
        scope.launch { prefsRepo.saveProfile2LastUsedAt(now) }
    }

    // Boot load & scheduled auto-scan (default: first time only; every launch reuses saved channels)
    LaunchedEffect(Unit) {
        scanMode = prefsRepo.loadScanMode()
        scanIntervalDays = prefsRepo.loadScanIntervalDays()
        lastScanAt = prefsRepo.loadLastScanAt()
        thumbnailSize = prefsRepo.loadThumbnailSize()
        maxLatencyMs = prefsRepo.loadMaxLatencyMs()
        playerStep2Mode = prefsRepo.loadPlayerStep2Mode()
        playerStep3Mode = prefsRepo.loadPlayerStep3Mode()
        playerStep4Mode = prefsRepo.loadPlayerStep4Mode()
        playlists = prefsRepo.loadPlaylists(PlaylistScope.STANDARD)
        favoriteIds = prefsRepo.loadFavorites(PlaylistScope.STANDARD)
        recentIds = prefsRepo.loadRecent(PlaylistScope.STANDARD)
        watchCounts = prefsRepo.loadWatchCounts(PlaylistScope.STANDARD)
        hiddenIds = prefsRepo.loadHiddenIds(PlaylistScope.STANDARD)
        selectedLanguages = prefsRepo.loadSelectedLanguages()

        val cachedStd = prefsRepo.loadCachedChannels(PlaylistScope.STANDARD)
        val savedStdFiles = prefsRepo.loadFileChannels(PlaylistScope.STANDARD)
        if (cachedStd.isNotEmpty()) {
            channels = cachedStd
            playlists = recomputeCounts(playlists, cachedStd)
        } else if (savedStdFiles.isNotEmpty()) {
            channels = savedStdFiles
            playlists = recomputeCounts(playlists, savedStdFiles)
        }

        profile2Enabled = prefsRepo.loadProfile2Enabled()
        profile2Name = prefsRepo.loadProfile2Name()
        profile2AutoDeleteDays = prefsRepo.loadProfile2AutoDeleteDays()
        profile2LastUsedAt = prefsRepo.loadProfile2LastUsedAt()

        val expired = profile2Enabled &&
            profile2AutoDeleteDays > 0 &&
            profile2LastUsedAt > 0L &&
            (System.currentTimeMillis() - profile2LastUsedAt) >= profile2AutoDeleteDays * 86_400_000L

        if (expired) {
            deleteProfile2()
        } else {
            incPlaylists = prefsRepo.loadPlaylists(PlaylistScope.INCOGNITO)
            incFavoriteIds = prefsRepo.loadFavorites(PlaylistScope.INCOGNITO)
            incHiddenIds = prefsRepo.loadHiddenIds(PlaylistScope.INCOGNITO)
            incWatchCounts = prefsRepo.loadWatchCounts(PlaylistScope.INCOGNITO)
            incPinHash = prefsRepo.loadIncognitoPinHash()
            val savedIncFiles = prefsRepo.loadFileChannels(PlaylistScope.INCOGNITO)
            if (savedIncFiles.isNotEmpty()) incChannels = savedIncFiles
        }

        val hasWorkingData = channels.any { it.status == ChannelStatus.WORKING }
        if (hasWorkingData && lastScanAt == 0L) {
            val now = System.currentTimeMillis()
            lastScanAt = now
            prefsRepo.saveLastScanAt(now)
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

    val visibleStandardChannels = remember(channels, hiddenIds) {
        channels.filterNot { hiddenIds.contains(it.id) }
    }
    val allWorkingUnfiltered = remember(visibleStandardChannels) {
        visibleStandardChannels
            .filter { it.status == ChannelStatus.WORKING }
            .sortedBy { it.latencyMs ?: 99999L }
    }
    val availableLanguages = remember(allWorkingUnfiltered, visibleStandardChannels) {
        val pool = allWorkingUnfiltered.ifEmpty { visibleStandardChannels }
        CatalogData.getAvailableLanguages(pool)
    }
    val workingChannels = remember(allWorkingUnfiltered, selectedLanguages) {
        if (selectedLanguages.isEmpty()) allWorkingUnfiltered
        else allWorkingUnfiltered.filter { selectedLanguages.contains(CatalogData.inferChannelLanguage(it)) }
    }
    val filteredByLanguageCount = (allWorkingUnfiltered.size - workingChannels.size).coerceAtLeast(0)
    val latencyFilteredWorking = remember(workingChannels, maxLatencyMs) {
        if (maxLatencyMs <= 0) workingChannels
        else workingChannels.filter { it.latencyMs == null || it.latencyMs <= maxLatencyMs }
    }
    val filteredByLatencyCount = (workingChannels.size - latencyFilteredWorking.size).coerceAtLeast(0)
    val offlineCount = (visibleStandardChannels.size - allWorkingUnfiltered.size).coerceAtLeast(0)
    val hiddenChannels = remember(channels, hiddenIds) { channels.filter { hiddenIds.contains(it.id) } }
    val favoriteChannels = remember(visibleStandardChannels, favoriteIds) {
        visibleStandardChannels.filter { favoriteIds.contains(it.id) }
    }
    val workingById = remember(workingChannels) { workingChannels.associateBy { it.id } }
    val recentWorking = remember(workingById, recentIds) {
        recentIds.mapNotNull { workingById[it] }
    }
    val frequentWorking = remember(workingById, watchCounts) {
        watchCounts.entries
            .filter { it.value > 0 && workingById.containsKey(it.key) }
            .sortedByDescending { it.value }
            .mapNotNull { workingById[it.key] }
    }

    val incVisibleChannels = remember(incChannels, incHiddenIds) {
        incChannels.filterNot { incHiddenIds.contains(it.id) }
    }
    val incWorkingChannels = remember(incVisibleChannels) {
        incVisibleChannels
            .filter { it.status == ChannelStatus.WORKING }
            .sortedBy { it.latencyMs ?: 99999L }
    }
    val incHiddenChannels = remember(incChannels, incHiddenIds) {
        incChannels.filter { incHiddenIds.contains(it.id) }
    }
    val incFavoriteChannels = remember(incVisibleChannels, incFavoriteIds) {
        incVisibleChannels.filter { incFavoriteIds.contains(it.id) }
    }

    val watchTarget = activeWatch
    if (watchTarget != null) {
        val (ch, wScope) = watchTarget
        val queue = if (wScope == PlaylistScope.INCOGNITO) {
            incWorkingChannels.ifEmpty { incVisibleChannels }
        } else {
            latencyFilteredWorking.ifEmpty { workingChannels.ifEmpty { visibleStandardChannels } }
        }
        IptvPlayerScreen(
            initialChannel = ch,
            queue = queue,
            recentIds = if (wScope == PlaylistScope.INCOGNITO) emptyList() else recentIds,
            watchCounts = if (wScope == PlaylistScope.INCOGNITO) incWatchCounts else watchCounts,
            favoriteIds = if (wScope == PlaylistScope.INCOGNITO) incFavoriteIds else favoriteIds,
            step2Mode = playerStep2Mode,
            step3Mode = playerStep3Mode,
            step4Mode = playerStep4Mode,
            epgMap = if (wScope == PlaylistScope.INCOGNITO) incEpgMap else epgMap,
            incognito = wScope == PlaylistScope.INCOGNITO,
            onToggleFavorite = { toggleFav(wScope, it) },
            onHideChannel = { hideChannel(wScope, it) },
            onChannelChanged = { next ->
                if (wScope == PlaylistScope.STANDARD) {
                    val updatedRecent = (listOf(next.id) + recentIds.filter { it != next.id }).take(40)
                    recentIds = updatedRecent
                    val updatedCounts = HashMap(watchCounts)
                    updatedCounts[next.id] = (updatedCounts[next.id] ?: 0) + 1
                    watchCounts = updatedCounts
                    scope.launch {
                        prefsRepo.saveRecent(PlaylistScope.STANDARD, updatedRecent)
                        prefsRepo.saveWatchCounts(PlaylistScope.STANDARD, updatedCounts)
                    }
                } else {
                    val updatedCounts = HashMap(incWatchCounts)
                    updatedCounts[next.id] = (updatedCounts[next.id] ?: 0) + 1
                    incWatchCounts = updatedCounts
                    scope.launch { prefsRepo.saveWatchCounts(PlaylistScope.INCOGNITO, updatedCounts) }
                }
            },
            onClose = { activeWatch = null }
        )
        return
    }

    val inIncognito = nav == NavSection.INCOGNITO

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(if (inIncognito) IncognitoCanvas else CinemaBlack)
    ) {
        // YouTube-style left navigation rail optimized for Xiaomi TV Box D-pad
        Column(
            modifier = Modifier
                .width(188.dp)
                .fillMaxHeight()
                .background(if (inIncognito) Color(0xFF0E0E17) else CinemaRail)
                .padding(horizontal = 10.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                Text(text = "IPTV", color = CinemaText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(modifier = Modifier.height(6.dp))

            SidebarNavItem(label = "Home", icon = Icons.Filled.Home, selected = nav == NavSection.HOME) { nav = NavSection.HOME }
            SidebarNavItem(label = "Favorites", icon = Icons.Filled.Star, selected = nav == NavSection.FAVORITES) { nav = NavSection.FAVORITES }
            SidebarNavItem(label = "Playlists", icon = Icons.Filled.List, selected = nav == NavSection.PLAYLISTS) { nav = NavSection.PLAYLISTS }
            SidebarNavItem(label = "Search", icon = Icons.Filled.Search, selected = nav == NavSection.SEARCH) { nav = NavSection.SEARCH }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp, horizontal = 8.dp)
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.1f))
            )

            if (profile2Enabled) {
                SidebarNavItem(
                    label = profile2Name,
                    icon = Icons.Filled.Person,
                    selected = nav == NavSection.INCOGNITO,
                    activeTint = IncognitoAccent
                ) {
                    touchProfile2Used()
                    nav = NavSection.INCOGNITO
                }
            }

            SidebarNavItem(label = "Settings", icon = Icons.Filled.Settings, selected = nav == NavSection.SETTINGS) { nav = NavSection.SETTINGS }
        }

        // Main content pane
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            when (nav) {
                NavSection.HOME -> HomeIptvScreen(
                    workingChannels = latencyFilteredWorking,
                    favoriteChannels = favoriteChannels,
                    recentChannels = recentWorking,
                    frequentChannels = frequentWorking,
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
                    nowTick = nowTick,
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
                    onCancelScan = {
                        stdScanJob?.cancel()
                        scanProgress = ScanProgress()
                    },
                    onOpenFavorites = { nav = NavSection.FAVORITES },
                    onOpenPlaylists = { nav = NavSection.PLAYLISTS },
                    onOpenSettings = { nav = NavSection.SETTINGS },
                    onRescanAll = { startScan(PlaylistScope.STANDARD) }
                )

                NavSection.FAVORITES -> FavoritesIptvScreen(
                    favoriteChannels = favoriteChannels,
                    thumbnailSize = thumbnailSize,
                    epgMap = epgMap,
                    nowTick = nowTick,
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
                    onAddUrl = { name, url, epg -> handleAddUrl(PlaylistScope.STANDARD, name, url, epg) },
                    onPickFile = {
                        onPickPlaylistFile { fileName, content ->
                            handleImportFile(PlaylistScope.STANDARD, fileName, content)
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
                        scope.launch { prefsRepo.savePlaylists(PlaylistScope.STANDARD, playlists) }
                    },
                    onScanAll = { startScan(PlaylistScope.STANDARD) },
                    onScanOne = { startScan(PlaylistScope.STANDARD, onlyId = it) },
                    onCancelScan = {
                        stdScanJob?.cancel()
                        scanProgress = ScanProgress()
                    },
                    onRetestChannel = { ch ->
                        scope.launch {
                            val r = serverClient.probeSingleUrl(ch.streamUrl, ch.httpReferrer, ch.userAgent)
                            channels = channels.map {
                                if (it.id == ch.id) it.copy(status = r.status, latencyMs = r.latencyMs, statusReason = r.reason) else it
                            }
                            playlists = recomputeCounts(playlists, channels)
                        }
                    },
                    onWatchChannel = { activeWatch = it to PlaylistScope.STANDARD },
                    onToggleFavorite = { toggleFav(PlaylistScope.STANDARD, it) },
                    onUnhideChannel = { unhideChannel(PlaylistScope.STANDARD, it) }
                )

                NavSection.SEARCH -> SearchIptvScreen(
                    query = searchQuery,
                    workingChannels = latencyFilteredWorking,
                    favoriteIds = favoriteIds,
                    thumbnailSize = thumbnailSize,
                    epgMap = epgMap,
                    nowTick = nowTick,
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
                    nowTick = nowTick,
                    pinSet = !incPinHash.isNullOrBlank(),
                    unlocked = incUnlocked,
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
                    },
                    onClearAll = {
                        incPlaylists = emptyList()
                        incChannels = emptyList()
                        incFavoriteIds = emptySet()
                        incHiddenIds = emptySet()
                        incWatchCounts = emptyMap()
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
                        onPickPlaylistFile { fileName, content ->
                            handleImportFile(PlaylistScope.INCOGNITO, fileName, content)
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
                        scope.launch { prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, incPlaylists) }
                    },
                    onScanAll = { startScan(PlaylistScope.INCOGNITO) },
                    onScanOne = { startScan(PlaylistScope.INCOGNITO, onlyId = it) },
                    onCancelScan = {
                        incScanJob?.cancel()
                        incScanProgress = ScanProgress()
                    },
                    onRetestChannel = { ch ->
                        scope.launch {
                            val r = serverClient.probeSingleUrl(ch.streamUrl, ch.httpReferrer, ch.userAgent)
                            incChannels = incChannels.map {
                                if (it.id == ch.id) it.copy(status = r.status, latencyMs = r.latencyMs, statusReason = r.reason) else it
                            }
                            incPlaylists = recomputeCounts(incPlaylists, incChannels)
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
                    availableLanguages = availableLanguages,
                    selectedLanguages = selectedLanguages,
                    hiddenChannelsCount = hiddenChannels.size,
                    profile2Enabled = profile2Enabled,
                    profile2Name = profile2Name,
                    profile2AutoDeleteDays = profile2AutoDeleteDays,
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
                    onToggleLanguage = { lang ->
                        val next = if (selectedLanguages.contains(lang)) selectedLanguages - lang else selectedLanguages + lang
                        selectedLanguages = next
                        scope.launch { prefsRepo.saveSelectedLanguages(next) }
                    },
                    onClearLanguages = {
                        selectedLanguages = emptySet()
                        scope.launch { prefsRepo.saveSelectedLanguages(emptySet()) }
                    },
                    onRestoreAllHidden = { restoreAllHidden(PlaylistScope.STANDARD) },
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
    activeTint: Color = CinemaRed,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (focused) 1.02f else 1f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 180, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "nav_scale"
    )
    val bg by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            selected && focused -> activeTint.copy(alpha = 0.26f)
            selected -> activeTint.copy(alpha = 0.18f)
            focused -> Color.White.copy(alpha = 0.10f)
            else -> Color.Transparent
        },
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 180, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "nav_bg"
    )
    val borderColor by androidx.compose.animation.animateColorAsState(
        targetValue = when {
            focused -> Color.White.copy(alpha = 0.88f)
            selected -> activeTint.copy(alpha = 0.65f)
            else -> Color.Transparent
        },
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 180, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "nav_border"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) activeTint.copy(alpha = 0.16f) else if (focused) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .padding(if (selected || focused) 1.5.dp else 0.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(
                width = if (focused) 2.dp else if (selected) 1.2.dp else 0.dp,
                color = borderColor,
                shape = RoundedCornerShape(9.dp)
            )
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .clip(CircleShape)
                    .background(activeTint)
            )
        }
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected || focused) Color.White else CinemaMuted,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            color = if (selected || focused) Color.White else CinemaMuted,
            fontSize = 13.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
