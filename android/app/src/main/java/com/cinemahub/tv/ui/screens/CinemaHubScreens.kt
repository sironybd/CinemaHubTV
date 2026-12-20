package com.cinemahub.tv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import com.cinemahub.tv.R
import com.cinemahub.tv.data.*
import com.cinemahub.tv.ui.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

enum class TvTab(val label: String, val iconVec: ImageVector? = null, val iconRes: Int? = null) {
    SEARCH("Search", iconVec = Icons.Filled.Search),
    HOME("Home", iconVec = Icons.Filled.Home),
    LIVE("Live TV", iconRes = R.drawable.ic_live_tv),
    MOVIES("Movies", iconRes = R.drawable.ic_movie),
    SERIES("Series", iconRes = R.drawable.ic_series),
    MY_LIST("My List", iconRes = R.drawable.ic_bookmark),
    SETTINGS("Settings", iconVec = Icons.Filled.Settings)
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CinemaHubApp(
    prefsRepo: PreferencesRepository,
    serverClient: MediaServerClient,
    onVoiceSearch: ((String) -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val prefs by prefsRepo.preferences.collectAsState(initial = UserPreferences())
    val myList by prefsRepo.myList.collectAsState(initial = setOf("midnight-monsoon", "orbital-horizon", "blade-of-mist"))
    val favoriteChannels by prefsRepo.favoriteChannels.collectAsState(initial = setOf("bd_1", "bd_2", "bd_23"))
    val progressMap by prefsRepo.watchProgressMap.collectAsState(initial = CatalogData.initialWatchProgress)

    var activeTab by remember { mutableStateOf(TvTab.HOME) }
    var searchSeedGenre by remember { mutableStateOf("All") }
    var servers by remember { mutableStateOf(CatalogData.defaultServers) }
    var discoveredMedia by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var importedChannels by remember { mutableStateOf<List<LiveChannel>>(emptyList()) }
    var isCheckingServers by remember { mutableStateOf(false) }

    var selectedMedia by remember { mutableStateOf<MediaItem?>(null) }
    var playbackRequest by remember { mutableStateOf<PlaybackRequest?>(null) }
    var railFocused by remember { mutableStateOf(false) }

    val runParallelProbeAndScan: (List<ServerConfig>, Boolean) -> Unit = { targetList, scanDiscovered ->
        scope.launch {
            isCheckingServers = true
            // Fast parallel probe — streams updates immediately to UI as each server replies
            val probed = serverClient.probeAllServersParallel(targetList) { updated ->
                servers = servers.map { if (it.id == updated.id) updated else it }
            }
            servers = probed

            if (scanDiscovered) {
                val scannable = probed.filter {
                    it.status == ServerStatus.AVAILABLE &&
                        (it.isCustom || it.protocol in listOf(ServerProtocol.BDIX_HTTP, ServerProtocol.JELLYFIN, ServerProtocol.EMBY, ServerProtocol.FLUSSONIC))
                }
                if (scannable.isNotEmpty()) {
                    val scanResults = coroutineScope {
                        scannable.map { srv -> async { serverClient.scanServer(srv) } }.awaitAll()
                    }
                    val newMedia = scanResults.flatMap { it.mediaItems }
                    val newChannels = scanResults.flatMap { it.channels }
                    if (newMedia.isNotEmpty()) discoveredMedia = newMedia
                    if (newChannels.isNotEmpty()) {
                        importedChannels = (importedChannels + newChannels).distinctBy { it.streamUrl }
                        prefsRepo.saveImportedChannels(importedChannels)
                    }
                    val updatedMap = scanResults.associateBy { it.server.id }
                    servers = servers.map { updatedMap[it.id]?.server ?: it }
                }
            }
            isCheckingServers = false
        }
    }

    // Load saved custom servers & imported M3U channels once, then probe all in parallel
    LaunchedEffect(Unit) {
        val savedCustom = runCatching { prefsRepo.customServers.first() }.getOrDefault(emptyList())
        val savedChannels = runCatching { prefsRepo.importedChannels.first() }.getOrDefault(emptyList())
        importedChannels = savedChannels
        val mergedServers = (CatalogData.defaultServers + savedCustom).distinctBy { it.id }
        servers = mergedServers
        runParallelProbeAndScan(mergedServers, true)
    }

    // Merge built-in catalog + Janala-discovered media, strictly keeping ONLY reachable sources
    val playableCatalog = remember(servers, discoveredMedia, prefs.languageOrder) {
        val rank: (ContentLanguage) -> Int = { lang ->
            val i = prefs.languageOrder.indexOf(lang)
            if (i == -1) 99 else i
        }
        serverClient.mergePlayableCatalog(CatalogData.catalog + discoveredMedia, servers)
            .sortedWith(compareBy<MediaItem> { rank(it.language) }.thenByDescending { it.popularityScore })
    }

    val allChannels = remember(importedChannels) {
        (CatalogData.liveChannels + importedChannels).distinctBy { "${it.name}:${it.streamUrl}" }
    }

    val reachableCount = remember(servers) { servers.count { it.enabled && it.status == ServerStatus.AVAILABLE } }

    val startQuickPlay: (MediaItem) -> Unit = { item ->
        val src = item.sources.firstOrNull { it.reachable } ?: item.sources.firstOrNull()
        if (src != null) {
            val savedPos = progressMap[item.id]?.positionMs ?: 0L
            playbackRequest = PlaybackRequest(
                title = item.title,
                mediaId = item.id,
                streamUrl = src.streamUrl,
                sources = item.sources,
                parentMedia = item,
                startPositionMs = savedPos
            )
        }
    }

    val playChannel: (LiveChannel) -> Unit = { ch ->
        playbackRequest = PlaybackRequest(
            title = ch.name,
            mediaId = "live_${ch.id}",
            streamUrl = ch.streamUrl,
            liveChannel = ch
        )
    }

    // Back button pops overlay or returns to Home rail
    BackHandler(enabled = playbackRequest == null && selectedMedia == null && activeTab != TvTab.HOME) {
        activeTab = TvTab.HOME
    }

    when {
        playbackRequest != null -> {
            PlayerScreen(
                request = playbackRequest!!,
                prefs = prefs,
                allChannels = allChannels,
                onSavePosition = { id, pos, dur, epId ->
                    scope.launch { prefsRepo.saveWatchPosition(id, pos, dur, epId) }
                },
                onSwitchRequest = { next -> playbackRequest = next },
                onBack = { playbackRequest = null }
            )
        }
        selectedMedia != null -> {
            DetailsScreen(
                item = selectedMedia!!,
                inMyList = selectedMedia!!.id in myList,
                progress = progressMap[selectedMedia!!.id],
                onPlay = { src, ep, nextEp ->
                    val title = if (ep != null) "${selectedMedia!!.title} — E${ep.episodeNumber} ${ep.title}" else selectedMedia!!.title
                    val startMs = progressMap[selectedMedia!!.id]?.positionMs ?: 0L
                    playbackRequest = PlaybackRequest(
                        title = title,
                        mediaId = selectedMedia!!.id,
                        streamUrl = src.streamUrl,
                        sources = if (ep != null) ep.sources else selectedMedia!!.sources,
                        episode = ep,
                        nextEpisode = nextEp,
                        parentMedia = selectedMedia,
                        startPositionMs = if (ep == null) startMs else 0L
                    )
                },
                onToggleMyList = { scope.launch { prefsRepo.toggleMyList(selectedMedia!!.id) } },
                onBack = { selectedMedia = null }
            )
        }
        else -> {
            val railWidth by animateDpAsState(
                targetValue = if (railFocused) 186.dp else 72.dp,
                animationSpec = tween(durationMillis = 150),
                label = "railWidth"
            )

            Row(modifier = Modifier.fillMaxSize().background(CinemaBlack)) {
                // YouTube TV Collapsible Icon Navigation Rail (expands smoothly on D-pad focus)
                Column(
                    modifier = Modifier
                        .width(railWidth)
                        .fillMaxHeight()
                        .background(CinemaRail)
                        .border(width = 1.dp, color = Color.White.copy(alpha = 0.06f))
                        .padding(horizontal = 10.dp, vertical = 18.dp)
                        .onFocusChanged { railFocused = it.hasFocus },
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // CinemaHub Mark
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(CinemaRed, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("C", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        if (railFocused) {
                            Text(
                                text = "CinemaHub",
                                color = CinemaText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    TvTab.entries.forEach { tab ->
                        val isActive = activeTab == tab
                        var itemFocused by remember { mutableStateOf(false) }
                        Surface(
                            onClick = {
                                if (tab == TvTab.SEARCH) searchSeedGenre = "All"
                                activeTab = tab
                            },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = if (isActive) Color.White.copy(alpha = 0.14f) else Color.Transparent,
                                focusedContainerColor = Color.White.copy(alpha = 0.22f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .border(
                                    width = if (itemFocused) 2.dp else 0.dp,
                                    color = if (itemFocused) Color.White else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .onFocusChanged { itemFocused = it.isFocused }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize().padding(horizontal = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                val tint = if (isActive) CinemaRed else if (itemFocused) Color.White else CinemaMuted
                                when {
                                    tab.iconVec != null -> Icon(tab.iconVec, contentDescription = tab.label, tint = tint, modifier = Modifier.size(22.dp))
                                    tab.iconRes != null -> Icon(painterResource(id = tab.iconRes), contentDescription = tab.label, tint = tint, modifier = Modifier.size(22.dp))
                                }
                                if (railFocused) {
                                    Text(
                                        text = tab.label,
                                        color = if (isActive || itemFocused) Color.White else CinemaMuted,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }

                // Active Content Area
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (activeTab) {
                        TvTab.HOME -> HomeScreen(
                            catalog = playableCatalog,
                            channels = allChannels,
                            myList = myList,
                            favoriteChannels = favoriteChannels,
                            progressMap = progressMap,
                            languageOrder = prefs.languageOrder,
                            reachableServerCount = reachableCount,
                            totalServerCount = servers.size,
                            isCheckingServers = isCheckingServers,
                            onSelectMedia = { selectedMedia = it },
                            onQuickPlay = startQuickPlay,
                            onToggleMyList = { id -> scope.launch { prefsRepo.toggleMyList(id) } },
                            onPlayChannel = playChannel,
                            onOpenLiveTab = { activeTab = TvTab.LIVE },
                            onOpenGenreSearch = { genre -> searchSeedGenre = genre; activeTab = TvTab.SEARCH },
                            onOpenSettings = { activeTab = TvTab.SETTINGS }
                        )
                        TvTab.MOVIES -> LanguageRowsScreen(
                            title = "Movies by Language",
                            subtitle = "Showing only movies playable on your current network.",
                            items = playableCatalog.filter { it.type == MediaType.MOVIE },
                            languageOrder = prefs.languageOrder,
                            onSelect = { selectedMedia = it }
                        )
                        TvTab.SERIES -> LanguageRowsScreen(
                            title = "TV Series by Language",
                            subtitle = "Showing only series playable on your current network.",
                            items = playableCatalog.filter { it.type == MediaType.SERIES },
                            languageOrder = prefs.languageOrder,
                            onSelect = { selectedMedia = it }
                        )
                        TvTab.MY_LIST -> MyListScreen(
                            items = playableCatalog.filter { it.id in myList },
                            onSelect = { selectedMedia = it }
                        )
                        TvTab.LIVE -> LiveTvScreen(
                            channels = allChannels,
                            favoriteIds = favoriteChannels,
                            onPlayChannel = playChannel,
                            onToggleFavorite = { id -> scope.launch { prefsRepo.toggleFavoriteChannel(id) } },
                            onOpenM3uSettings = { activeTab = TvTab.SETTINGS }
                        )
                        TvTab.SEARCH -> TvSearchScreen(
                            catalog = playableCatalog,
                            channels = allChannels,
                            languageOrder = prefs.languageOrder,
                            initialGenre = searchSeedGenre,
                            onVoiceSearch = onVoiceSearch,
                            onSelectMedia = { selectedMedia = it },
                            onPlayChannel = playChannel
                        )
                        TvTab.SETTINGS -> SettingsScreen(
                            servers = servers,
                            prefs = prefs,
                            isChecking = isCheckingServers,
                            discoveredMovieCount = discoveredMedia.size,
                            discoveredChannelCount = importedChannels.size,
                            onRecheckAndScanAll = { runParallelProbeAndScan(servers, true) },
                            onAddCustomServer = { srv ->
                                val nextList = servers + srv
                                servers = nextList
                                scope.launch {
                                    prefsRepo.saveCustomServers(nextList)
                                    val result = serverClient.scanServer(srv)
                                    servers = servers.map { if (it.id == srv.id) result.server else it }
                                    if (result.mediaItems.isNotEmpty()) {
                                        discoveredMedia = (discoveredMedia + result.mediaItems).distinctBy { it.id }
                                    }
                                    if (result.channels.isNotEmpty()) {
                                        importedChannels = (importedChannels + result.channels).distinctBy { it.streamUrl }
                                        prefsRepo.saveImportedChannels(importedChannels)
                                    }
                                }
                            },
                            onRemoveServer = { id ->
                                val nextList = servers.filterNot { it.id == id }
                                servers = nextList
                                discoveredMedia = discoveredMedia.filterNot { m -> m.sources.all { it.serverId == id } }
                                scope.launch { prefsRepo.saveCustomServers(nextList) }
                            },
                            onUpdatePrefs = { updated -> scope.launch { prefsRepo.savePreferences(updated) } },
                            onClearCache = {
                                importedChannels = emptyList()
                                discoveredMedia = emptyList()
                                scope.launch { prefsRepo.clearHistoryAndCache() }
                            }
                        )
                    }
                }
            }
        }
    }
}
