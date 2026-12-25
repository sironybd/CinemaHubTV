package com.cinemahub.tv.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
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
    onPickPlaylistFile: ((List<Pair<String, String>>) -> Unit) -> Unit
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
    var sidebarExpanded by remember { mutableStateOf(false) }
    var sidebarMoreOpen by remember { mutableStateOf(false) }
    var sidebarFocusGuard by remember { mutableStateOf(false) }
    var activeSidebarFilter by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    var nowTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val focusManager = LocalFocusManager.current
    val sixthPinnedFocus = remember { FocusRequester() }

    // Standard IPTV state
    var playlists by remember { mutableStateOf<List<IptvPlaylist>>(CatalogData.defaultPlaylists) }
    var channels by remember { mutableStateOf<List<IptvChannel>>(emptyList()) }
    var favoriteIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var favoriteSnapshots by remember { mutableStateOf<Map<String, IptvChannel>>(emptyMap()) }
    var recentIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var watchCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var hiddenIds by remember { mutableStateOf<Set<String>>(emptySet()) }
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

    fun startScan(targetScope: PlaylistScope, onlyIds: Set<String>? = null) {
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

            setProg(ScanProgress(active = true, label = "Loading ${targets.size} playlist(s)...", checked = 0, total = targets.size))

            val replacedIds = HashSet<String>()
            val loadedList = ArrayList<IptvChannel>()
            var updatedPls = sourcePls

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

            val activeFavs = if (targetScope == PlaylistScope.INCOGNITO) incFavoriteIds else favoriteIds
            val activeSnapshots = if (targetScope == PlaylistScope.INCOGNITO) incFavoriteSnapshots else favoriteSnapshots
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
            var merged = CatalogData.dedupeChannels(baseMerged + preservedFavs, activeFavs).first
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

            // Sync refreshed metadata into saved favorite snapshots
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
                prefsRepo.saveFavoriteSnapshots(targetScope, updatedSnaps)
            }

            if (targetScope == PlaylistScope.STANDARD) {
                prefsRepo.saveCachedChannels(PlaylistScope.STANDARD, merged, latestFavs)
                if (onlyIds == null) {
                    val now = System.currentTimeMillis()
                    lastScanAt = now
                    prefsRepo.saveLastScanAt(now)
                }
            }

            setProg(ScanProgress())
        }

        if (targetScope == PlaylistScope.INCOGNITO) incScanJob = job else stdScanJob = job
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
                incHiddenIds = incHiddenIds + channelId
                incFavoriteIds = incFavoriteIds - channelId
                incFavoriteSnapshots = incFavoriteSnapshots - channelId
                incWatchCounts = incWatchCounts - channelId
                prefsRepo.saveHiddenIds(PlaylistScope.INCOGNITO, incHiddenIds)
                prefsRepo.saveFavorites(PlaylistScope.INCOGNITO, incFavoriteIds)
                prefsRepo.saveFavoriteSnapshots(PlaylistScope.INCOGNITO, incFavoriteSnapshots)
                prefsRepo.saveWatchCounts(PlaylistScope.INCOGNITO, incWatchCounts)
            } else {
                hiddenIds = hiddenIds + channelId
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
        incFavoriteSnapshots = emptyMap()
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
        playerControlsTimeoutSeconds = prefsRepo.loadPlayerControlsTimeoutSeconds()
        showHomeFavorites = prefsRepo.loadShowHomeFavorites()
        showHomeFrequent = prefsRepo.loadShowHomeFrequent()
        showHomeRecent = prefsRepo.loadShowHomeRecent()
        showHomeCategories = prefsRepo.loadShowHomeCategories()
        customBrandRowsEnabled = prefsRepo.loadCustomBrandRowsEnabled()
        disabledBrandGroups = prefsRepo.loadDisabledBrandGroups()
        errorSkipSeconds = prefsRepo.loadErrorSkipSeconds()
        showSkipNowButton = prefsRepo.loadShowSkipNowButton()
        showStayHereButton = prefsRepo.loadShowStayHereButton()
        playlists = prefsRepo.loadPlaylists(PlaylistScope.STANDARD)
        favoriteIds = prefsRepo.loadFavorites(PlaylistScope.STANDARD)
        favoriteSnapshots = prefsRepo.loadFavoriteSnapshots(PlaylistScope.STANDARD)
        recentIds = prefsRepo.loadRecent(PlaylistScope.STANDARD)
        watchCounts = prefsRepo.loadWatchCounts(PlaylistScope.STANDARD)
        hiddenIds = prefsRepo.loadHiddenIds(PlaylistScope.STANDARD)
        selectedLanguages = prefsRepo.loadSelectedLanguages()
        disabledCategories = prefsRepo.loadDisabledCategories()
        sidebarPinned = prefsRepo.loadSidebarPinned()

        val cachedStd = prefsRepo.loadCachedChannels(PlaylistScope.STANDARD)
        val savedStdFiles = prefsRepo.loadFileChannels(PlaylistScope.STANDARD)
        if (cachedStd.isNotEmpty()) {
            channels = cachedStd
            playlists = recomputeCounts(playlists, cachedStd)
        } else if (savedStdFiles.isNotEmpty()) {
            channels = savedStdFiles
            playlists = recomputeCounts(playlists, savedStdFiles)
        }
        // Backfill missing favorite snapshots from loaded channels once at startup
        if (favoriteIds.isNotEmpty() && channels.isNotEmpty()) {
            val nextSnaps = HashMap(favoriteSnapshots)
            var changed = false
            for (ch in channels) {
                if (favoriteIds.contains(ch.id) && !nextSnaps.containsKey(ch.id)) {
                    nextSnaps[ch.id] = ch
                    changed = true
                }
            }
            if (changed) {
                favoriteSnapshots = nextSnaps
                prefsRepo.saveFavoriteSnapshots(PlaylistScope.STANDARD, nextSnaps)
            }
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
            incFavoriteSnapshots = prefsRepo.loadFavoriteSnapshots(PlaylistScope.INCOGNITO)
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
        baseLanguages
            .map { (name, _) -> name to (counts[name] ?: 0) }
            .sortedWith { a, b ->
                when {
                    a.first == "Other" -> 1
                    b.first == "Other" -> -1
                    b.second != a.second -> b.second.compareTo(a.second)
                    else -> a.first.compareTo(b.first, ignoreCase = true)
                }
            }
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
        baseCategories
            .map { (name, _) ->
                val key = name.trim().lowercase().ifBlank { "other" }
                name to (counts[key] ?: 0)
            }
            .sortedWith { a, b ->
                when {
                    a.first.equals("Other", ignoreCase = true) -> 1
                    b.first.equals("Other", ignoreCase = true) -> -1
                    b.second != a.second -> b.second.compareTo(a.second)
                    else -> a.first.compareTo(b.first, ignoreCase = true)
                }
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
    val hiddenChannels = remember(channels, hiddenIds) { channels.filter { hiddenIds.contains(it.id) } }
    val favoriteChannels = remember(visibleStandardChannels, favoriteIds, favoriteSnapshots, hiddenIds) {
        val byId = visibleStandardChannels.associateBy { it.id }
        val out = ArrayList<IptvChannel>(favoriteIds.size)
        val seen = HashSet<String>()
        for (id in favoriteIds) {
            if (hiddenIds.contains(id) || !seen.add(id)) continue
            val ch = byId[id] ?: favoriteSnapshots[id]
            if (ch != null) out.add(ch)
        }
        out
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
    val incFavoriteChannels = remember(incVisibleChannels, incFavoriteIds, incFavoriteSnapshots, incHiddenIds) {
        val byId = incVisibleChannels.associateBy { it.id }
        val out = ArrayList<IptvChannel>(incFavoriteIds.size)
        val seen = HashSet<String>()
        for (id in incFavoriteIds) {
            if (incHiddenIds.contains(id) || !seen.add(id)) continue
            val ch = byId[id] ?: incFavoriteSnapshots[id]
            if (ch != null) out.add(ch)
        }
        out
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
            brandGroups = if (wScope == PlaylistScope.INCOGNITO) emptyList() else activeBrandGroups,
            recentIds = if (wScope == PlaylistScope.INCOGNITO) emptyList() else recentIds,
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

    val collapsedRailWidth = 64.dp
    val railWidth by animateDpAsState(
        targetValue = if (sidebarExpanded) 220.dp else collapsedRailWidth,
        animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
        label = "rail_width"
    )
    val scrimAlpha by animateFloatAsState(
        targetValue = if (sidebarExpanded) 0.56f else 0f,
        animationSpec = tween(durationMillis = 170, easing = FastOutSlowInEasing),
        label = "rail_scrim"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (inIncognito) IncognitoCanvas else CinemaBlack)
    ) {
        // Main content pane sits in a fixed 64dp-offset slot and clips cleanly so thumbnails never go behind the rail
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = collapsedRailWidth)
                .clipToBounds()
                .focusGroup()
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
                    nowTick = nowTick,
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
                        scope.launch { prefsRepo.savePlaylists(PlaylistScope.STANDARD, playlists) }
                    },
                    onScanAll = { startScan(PlaylistScope.STANDARD) },
                    onScanOne = { startScan(PlaylistScope.STANDARD, onlyIds = setOf(it)) },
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
                    },
                    onClearAll = {
                        incPlaylists = emptyList()
                        incChannels = emptyList()
                        incFavoriteIds = emptySet()
                        incFavoriteSnapshots = emptyMap()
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
                        scope.launch { prefsRepo.savePlaylists(PlaylistScope.INCOGNITO, incPlaylists) }
                    },
                    onScanAll = { startScan(PlaylistScope.INCOGNITO) },
                    onScanOne = { startScan(PlaylistScope.INCOGNITO, onlyIds = setOf(it)) },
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
                        sidebarExpanded = false
                        focusManager.moveFocus(FocusDirection.Right)
                    }
            )
        }

        // YouTube TV-style overlay left rail: collapses to 64dp icons, expands over content to 220dp when focused
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(railWidth)
                .fillMaxHeight()
                .zIndex(20f)
                .background(if (inIncognito) Color(0xFF0E0E17) else CinemaRail)
                .focusProperties { canFocus = !sidebarFocusGuard }
                .onFocusChanged {
                    sidebarExpanded = it.hasFocus
                    if (!it.hasFocus) sidebarMoreOpen = false
                }
                .onPreviewKeyEvent { keyEvent ->
                    val native = keyEvent.nativeKeyEvent
                    if (sidebarExpanded && native.action == KeyEvent.ACTION_DOWN) {
                        if (native.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                            sidebarExpanded = false
                            focusManager.moveFocus(FocusDirection.Right)
                            return@onPreviewKeyEvent true
                        }
                        if (native.keyCode == KeyEvent.KEYCODE_BACK) {
                            if (sidebarMoreOpen) {
                                sidebarMoreOpen = false
                            } else {
                                sidebarExpanded = false
                                focusManager.moveFocus(FocusDirection.Right)
                            }
                            return@onPreviewKeyEvent true
                        }
                    }
                    false
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (sidebarExpanded) 10.dp else 8.dp, vertical = 14.dp),
                horizontalAlignment = if (sidebarExpanded) Alignment.Start else Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = if (sidebarExpanded) 8.dp else 0.dp, vertical = 6.dp),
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
                    expanded = sidebarExpanded
                ) {
                    activeSidebarFilter = null
                    sidebarMoreOpen = false
                    nav = NavSection.HOME
                    sidebarExpanded = false
                    focusManager.moveFocus(FocusDirection.Right)
                }
                SidebarNavItem(label = "Favorites", icon = Icons.Filled.Star, selected = nav == NavSection.FAVORITES, expanded = sidebarExpanded) {
                    sidebarMoreOpen = false
                    nav = NavSection.FAVORITES
                    sidebarExpanded = false
                    focusManager.moveFocus(FocusDirection.Right)
                }
                SidebarNavItem(label = "Playlists", icon = Icons.Filled.List, selected = nav == NavSection.PLAYLISTS, expanded = sidebarExpanded) {
                    sidebarMoreOpen = false
                    nav = NavSection.PLAYLISTS
                    sidebarExpanded = false
                    focusManager.moveFocus(FocusDirection.Right)
                }
                SidebarNavItem(label = "Search", icon = Icons.Filled.Search, selected = nav == NavSection.SEARCH, expanded = sidebarExpanded) {
                    sidebarMoreOpen = false
                    nav = NavSection.SEARCH
                    sidebarExpanded = false
                    focusManager.moveFocus(FocusDirection.Right)
                }

                if (pinnedSidebarItems.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp, horizontal = if (sidebarExpanded) 8.dp else 4.dp)
                            .height(1.dp)
                            .background(Color.White.copy(alpha = 0.1f))
                    )
                    pinnedSidebarItems.take(5).forEach { (type, key, label) ->
                        val isActiveShortcut = nav == NavSection.HOME &&
                            activeSidebarFilter?.first == type &&
                            activeSidebarFilter?.second == key
                        SidebarShortcutItem(
                            label = label,
                            selected = isActiveShortcut,
                            expanded = sidebarExpanded,
                            onClick = {
                                activeSidebarFilter = Triple(type, key, label)
                                sidebarMoreOpen = false
                                nav = NavSection.HOME
                                sidebarExpanded = false
                                focusManager.moveFocus(FocusDirection.Right)
                            }
                        )
                    }
                    if (pinnedSidebarItems.size > 5) {
                        SidebarNavItem(
                            label = if (sidebarMoreOpen) "Show less" else "More (${pinnedSidebarItems.size - 5})",
                            icon = if (sidebarMoreOpen) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                            selected = sidebarMoreOpen,
                            expanded = sidebarExpanded
                        ) {
                            val next = !sidebarMoreOpen
                            sidebarMoreOpen = next
                            if (next) {
                                scope.launch {
                                    delay(30)
                                    runCatching { sixthPinnedFocus.requestFocus() }
                                }
                            }
                        }

                        if (sidebarExpanded && sidebarMoreOpen) {
                            pinnedSidebarItems.drop(5).forEachIndexed { idx, (type, key, label) ->
                                val isActiveShortcut = nav == NavSection.HOME &&
                                    activeSidebarFilter?.first == type &&
                                    activeSidebarFilter?.second == key
                                SidebarShortcutItem(
                                    label = label,
                                    selected = isActiveShortcut,
                                    expanded = true,
                                    modifier = if (idx == 0) Modifier.focusRequester(sixthPinnedFocus) else Modifier,
                                    onClick = {
                                        activeSidebarFilter = Triple(type, key, label)
                                        sidebarMoreOpen = false
                                        nav = NavSection.HOME
                                        sidebarExpanded = false
                                        focusManager.moveFocus(FocusDirection.Right)
                                    }
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp, horizontal = if (sidebarExpanded) 8.dp else 4.dp)
                        .height(1.dp)
                        .background(Color.White.copy(alpha = 0.1f))
                )

                if (profile2Enabled) {
                    SidebarNavItem(
                        label = profile2Name,
                        icon = Icons.Filled.Person,
                        selected = nav == NavSection.INCOGNITO,
                        expanded = sidebarExpanded,
                        activeTint = IncognitoAccent
                    ) {
                        sidebarMoreOpen = false
                        touchProfile2Used()
                        nav = NavSection.INCOGNITO
                        sidebarExpanded = false
                        focusManager.moveFocus(FocusDirection.Right)
                    }
                }

                SidebarNavItem(label = "Settings", icon = Icons.Filled.Settings, selected = nav == NavSection.SETTINGS, expanded = sidebarExpanded) {
                    sidebarMoreOpen = false
                    nav = NavSection.SETTINGS
                    sidebarExpanded = false
                    focusManager.moveFocus(FocusDirection.Right)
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
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = if (expanded) 10.dp else 0.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.spacedBy(12.dp) else Arrangement.Center
    ) {
        if (expanded && selected) {
            Box(
                modifier = Modifier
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
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = if (expanded) 10.dp else 0.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (expanded) Arrangement.spacedBy(12.dp) else Arrangement.Center
    ) {
        if (expanded && selected) {
            Box(
                modifier = Modifier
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
