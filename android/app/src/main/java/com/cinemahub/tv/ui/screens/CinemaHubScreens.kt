package com.cinemahub.tv.ui.screens

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.*
import com.cinemahub.tv.data.*
import com.cinemahub.tv.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class TvTab(val label: String) {
    SEARCH("Search"),
    HOME("Home"),
    LIVE("Live TV"),
    MOVIES("Movies"),
    SERIES("Series"),
    MY_LIST("My List"),
    SETTINGS("Settings")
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
    val myList by prefsRepo.myList.collectAsState(initial = emptySet())

    var activeTab by remember { mutableStateOf(TvTab.HOME) }
    var servers by remember { mutableStateOf(CatalogData.defaultServers) }
    var selectedMedia by remember { mutableStateOf<MediaItem?>(null) }
    var playingStream by remember { mutableStateOf<Pair<String, String>?>(null) }

    // Automatically check all configured servers on launch
    LaunchedEffect(Unit) {
        val checked = servers.map { srv ->
            if (srv.status == ServerStatus.UNTESTED) serverClient.probeServer(srv) else srv
        }
        servers = checked
    }

    val playableCatalog = remember(servers, prefs.languageOrder) {
        val rank: (ContentLanguage) -> Int = { lang ->
            val i = prefs.languageOrder.indexOf(lang)
            if (i == -1) 99 else i
        }
        serverClient.mergePlayableCatalog(CatalogData.catalog, servers)
            .sortedWith(compareBy<MediaItem> { rank(it.language) }.thenByDescending { it.popularityScore })
    }

    when {
        playingStream != null -> {
            val (title, url) = playingStream!!
            PlayerScreen(
                title = title,
                streamUrl = url,
                onSavePosition = { pos, dur ->
                    scope.launch { prefsRepo.saveWatchPosition(title, pos, dur) }
                },
                onBack = { playingStream = null }
            )
        }
        selectedMedia != null -> {
            DetailsScreen(
                item = selectedMedia!!,
                inMyList = selectedMedia!!.id in myList,
                onPlay = { src -> playingStream = selectedMedia!!.title to src.streamUrl },
                onToggleMyList = { scope.launch { prefsRepo.toggleMyList(selectedMedia!!.id) } },
                onBack = { selectedMedia = null }
            )
        }
        else -> {
            Row(modifier = Modifier.fillMaxSize().background(CinemaBlack)) {
                // YouTube TV-style Left Navigation Rail
                Column(
                    modifier = Modifier
                        .width(168.dp)
                        .fillMaxHeight()
                        .background(CinemaRail)
                        .padding(horizontal = 12.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "CinemaHub",
                        color = CinemaRed,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                    )
                    TvTab.entries.forEach { tab ->
                        val isActive = activeTab == tab
                        Button(
                            onClick = { activeTab = tab },
                            colors = ButtonDefaults.colors(
                                containerColor = if (isActive) CinemaSurfaceVariant else Color.Transparent,
                                contentColor = if (isActive) CinemaText else CinemaMuted
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(tab.label, fontSize = 14.sp)
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight().padding(24.dp)) {
                    when (activeTab) {
                        TvTab.HOME -> HomeRows(playableCatalog, myList) { selectedMedia = it }
                        TvTab.MOVIES -> GridCatalog("Movies", playableCatalog.filter { it.type == MediaType.MOVIE }) { selectedMedia = it }
                        TvTab.SERIES -> GridCatalog("TV Series", playableCatalog.filter { it.type == MediaType.SERIES }) { selectedMedia = it }
                        TvTab.MY_LIST -> GridCatalog("My List", playableCatalog.filter { it.id in myList }) { selectedMedia = it }
                        TvTab.LIVE -> LiveTvGrid { ch -> playingStream = ch.name to ch.streamUrl }
                        TvTab.SEARCH -> TvSearchView(playableCatalog, onVoiceSearch) { selectedMedia = it }
                        TvTab.SETTINGS -> SettingsPanel(
                            servers = servers,
                            languageOrder = prefs.languageOrder,
                            onRecheck = {
                                scope.launch {
                                    servers = servers.map { serverClient.probeServer(it) }
                                }
                            },
                            onClearCache = {
                                scope.launch { prefsRepo.clearHistoryAndCache() }
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HomeRows(
    catalog: List<MediaItem>,
    myList: Set<String>,
    onSelect: (MediaItem) -> Unit
) {
    val movies = catalog.filter { it.type == MediaType.MOVIE }
    val series = catalog.filter { it.type == MediaType.SERIES }
    val saved = catalog.filter { it.id in myList }
    val sections = listOf(
        "Continue Watching" to catalog.take(4),
        "Trending Movies" to movies,
        "Trending TV Series" to series,
        "Most Watched Movies" to movies.sortedByDescending { it.popularityScore },
        "Most Watched Series" to series.sortedByDescending { it.popularityScore },
        "Recently Added" to catalog.sortedByDescending { it.year },
        "Recommended for You" to catalog,
        "My List" to saved
    )

    LazyColumn(verticalArrangement = Arrangement.spacedBy(22.dp)) {
        items(sections) { (title, items) ->
            if (items.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(title, color = CinemaText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(items, key = { "${title}_${it.id}" }) { item ->
                            TvMediaCard(item = item, onClick = { onSelect(item) })
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun GridCatalog(title: String, items: List<MediaItem>, onSelect: (MediaItem) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(title, color = CinemaText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        LazyVerticalGrid(
            columns = GridCells.Adaptive(210.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(items, key = { it.id }) { item ->
                TvMediaCard(item = item, onClick = { onSelect(item) })
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvMediaCard(item: MediaItem, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(containerColor = CinemaSurface),
        modifier = Modifier
            .size(width = 216.dp, height = 132.dp)
            .scale(if (focused) 1.05f else 1f)
            .border(2.dp, if (focused) CinemaText else Color.Transparent, RoundedCornerShape(10.dp))
            .onFocusChanged { focused = it.isFocused }
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(item.language.displayName, color = CinemaRed, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Column {
                Text(item.title, color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${item.year} · ${item.runtimeMinutes}m · ${item.rating}", color = CinemaMuted, fontSize = 11.sp)
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LiveTvGrid(onPlay: (LiveChannel) -> Unit) {
    var showMore by remember { mutableStateOf(false) }
    val list = remember(showMore) {
        CatalogData.liveChannels.filter { it.isBangladeshFeatured == !showMore }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (!showMore) "Live TV — Top 50 Bangladesh" else "More Live Channels",
                color = CinemaText, fontSize = 22.sp, fontWeight = FontWeight.Bold
            )
            Button(onClick = { showMore = false }) { Text("Bangladesh (50)") }
            Button(onClick = { showMore = true }) { Text("More Channels") }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(190.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(list, key = { it.id }) { ch ->
                var focused by remember { mutableStateOf(false) }
                Surface(
                    onClick = { onPlay(ch) },
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ClickableSurfaceDefaults.colors(containerColor = CinemaSurface),
                    modifier = Modifier
                        .height(74.dp)
                        .border(2.dp, if (focused) CinemaText else Color.Transparent, RoundedCornerShape(8.dp))
                        .onFocusChanged { focused = it.isFocused }
                ) {
                    Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.Center) {
                        Text(ch.name, color = CinemaText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${ch.category} · LIVE", color = CinemaMuted, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TvSearchView(
    catalog: List<MediaItem>,
    onVoiceSearch: ((String) -> Unit) -> Unit,
    onSelect: (MediaItem) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val keys = listOf(
        listOf("A", "B", "C", "D", "E", "F"),
        listOf("G", "H", "I", "J", "K", "L"),
        listOf("M", "N", "O", "P", "Q", "R"),
        listOf("S", "T", "U", "V", "W", "X"),
        listOf("Y", "Z", " ", "DEL", "CLR", "MIC")
    )
    val results = remember(query, catalog) {
        if (query.isBlank()) catalog
        else catalog.filter { it.title.contains(query, true) || it.language.displayName.contains(query, true) }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        Column(modifier = Modifier.width(290.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (query.isEmpty()) "Type to search..." else query, color = CinemaText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
            keys.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { key ->
                        Button(onClick = {
                            when (key) {
                                "DEL" -> if (query.isNotEmpty()) query = query.dropLast(1)
                                "CLR" -> query = ""
                                "MIC" -> onVoiceSearch { query = it }
                                else -> query += key.lowercase()
                            }
                        }) {
                            Text(key, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(200.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(results, key = { it.id }) { item ->
                TvMediaCard(item = item, onClick = { onSelect(item) })
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun DetailsScreen(
    item: MediaItem,
    inMyList: Boolean,
    onPlay: (MediaSource) -> Unit,
    onToggleMyList: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier.fillMaxSize().background(CinemaBlack).padding(48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(item.title, color = CinemaText, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        Text("${item.year} · ${item.language.displayName} · ${item.runtimeMinutes}m · ${item.rating}", color = CinemaMuted, fontSize = 14.sp)
        Text(item.synopsis, color = CinemaText, fontSize = 16.sp, modifier = Modifier.widthIn(max = 680.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            item.sources.firstOrNull()?.let { src ->
                Button(onClick = { onPlay(src) }) { Text("Play (${src.quality})") }
            }
            Button(onClick = onToggleMyList) { Text(if (inMyList) "Remove from My List" else "Add to My List") }
            Button(onClick = onBack) { Text("Back") }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PlayerScreen(
    title: String,
    streamUrl: String,
    onSavePosition: (Long, Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val exoPlayer = remember(streamUrl) {
        val factory = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, factory).build().apply {
            setMediaItem(ExoMediaItem.fromUri(Uri.parse(streamUrl)))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                errorMsg = error.localizedMessage ?: "Stream playback error."
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            onSavePosition(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer) {
        while (true) {
            delay(5000)
            onSavePosition(exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L))
        }
    }

    BackHandler { onBack() }

    Box(modifier = Modifier.fillMaxSize().background(CinemaBlack)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            }
        )
        errorMsg?.let { msg ->
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp).background(CinemaSurface).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$title: $msg", color = CinemaText, fontSize = 13.sp)
                Button(onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(Uri.parse(streamUrl), "video/*")
                    }
                    runCatching { context.startActivity(intent) }
                }) {
                    Text("Open External Player")
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SettingsPanel(
    servers: List<ServerConfig>,
    languageOrder: List<ContentLanguage>,
    onRecheck: () -> Unit,
    onClearCache: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Settings & Server Diagnostics", color = CinemaText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("International Mode (Unified) · App UI: English · Priority: ${languageOrder.joinToString(" → ") { it.displayName }}", color = CinemaMuted, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = onRecheck) { Text("Re-Check All Servers") }
            Button(onClick = onClearCache) { Text("Clear Cache & History") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(servers, key = { it.id }) { srv ->
                Row(
                    modifier = Modifier.fillMaxWidth().background(CinemaSurface, RoundedCornerShape(8.dp)).padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${srv.name} (${srv.protocol})", color = CinemaText, fontSize = 14.sp)
                    Text(
                        "${srv.status.name} ${srv.latencyMs?.let { "${it}ms" } ?: ""}",
                        color = if (srv.status == ServerStatus.AVAILABLE) Color(0xFF4ADE80) else CinemaMuted,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
