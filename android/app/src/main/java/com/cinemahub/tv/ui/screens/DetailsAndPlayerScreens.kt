package com.cinemahub.tv.ui.screens

import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaText
import kotlinx.coroutines.delay

private enum class LeftDrawerMode { NONE, CHANNELS, CATEGORIES }

@OptIn(UnstableApi::class)
@Composable
fun IptvPlayerScreen(
    initialChannel: IptvChannel,
    queue: List<IptvChannel>,
    favoriteIds: Set<String>,
    epgMap: Map<String, List<EpgProgram>>,
    incognito: Boolean,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit,
    onChannelChanged: (IptvChannel) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var currentChannel by remember(initialChannel) { mutableStateOf(initialChannel) }
    var showBottomOverlay by remember { mutableStateOf(false) }
    var leftDrawerMode by remember { mutableStateOf(LeftDrawerMode.NONE) }
    var drawerCategory by remember(initialChannel) { mutableStateOf(initialChannel.category) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var controlsRowFocused by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var relatedLimit by remember(currentChannel.id) { mutableIntStateOf(20) }
    var playerError by remember { mutableStateOf<String?>(null) }

    val rootFocus = remember { FocusRequester() }
    val firstControlFocus = remember { FocusRequester() }
    val firstDrawerFocus = remember { FocusRequester() }

    val accent = if (incognito) IncognitoAccent else CinemaRed
    val epg = CatalogData.findEpgSnapshot(currentChannel, epgMap)
    val isFav = favoriteIds.contains(currentChannel.id)

    val relatedItems = remember(currentChannel, queue) {
        CatalogData.rankRelatedChannels(currentChannel, queue)
    }

    val categoryList = remember(queue) {
        val counts = LinkedHashMap<String, Int>()
        for (ch in queue) {
            counts[ch.category] = (counts[ch.category] ?: 0) + 1
        }
        val sorted = counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
        listOf("All" to queue.size) + sorted
    }

    val drawerChannels = remember(queue, drawerCategory) {
        if (drawerCategory == "All") queue
        else queue.filter { it.category == drawerCategory }
    }

    val exoPlayer = remember {
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        ExoPlayer.Builder(context, renderersFactory).build().apply {
            playWhenReady = true
        }
    }

    fun hideAllOverlays() {
        showBottomOverlay = false
        leftDrawerMode = LeftDrawerMode.NONE
        runCatching { rootFocus.requestFocus() }
    }

    fun playChannel(channel: IptvChannel) {
        currentChannel = channel
        drawerCategory = channel.category
        playerError = null
        // Brief clean start: auto-hides after 4s
        showBottomOverlay = false
        leftDrawerMode = LeftDrawerMode.NONE
        onChannelChanged(channel)

        val headers = HashMap<String, String>()
        if (!channel.httpReferrer.isNullOrBlank()) {
            headers["Referer"] = channel.httpReferrer
        }
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(10_000)
            .setUserAgent(channel.userAgent ?: "IPTV/2.2 (Android TV)")
        if (headers.isNotEmpty()) {
            httpFactory.setDefaultRequestProperties(headers)
        }
        val mediaSource = DefaultMediaSourceFactory(httpFactory)
            .createMediaSource(MediaItem.fromUri(channel.streamUrl))
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        runCatching { rootFocus.requestFocus() }
    }

    fun switchChannel(delta: Int) {
        if (queue.isEmpty()) return
        val idx = queue.indexOfFirst { it.id == currentChannel.id }
        val nextIdx = if (idx == -1) 0 else (idx + delta + queue.size) % queue.size
        val target = queue.getOrNull(nextIdx)
        if (target != null) playChannel(target)
    }

    LaunchedEffect(initialChannel.id) {
        playChannel(initialChannel)
    }

    // Request focus nicely when overlays open or close
    LaunchedEffect(showBottomOverlay, leftDrawerMode) {
        delay(60)
        when {
            leftDrawerMode != LeftDrawerMode.NONE -> runCatching { firstDrawerFocus.requestFocus() }
            showBottomOverlay -> runCatching { firstControlFocus.requestFocus() }
            else -> runCatching { rootFocus.requestFocus() }
        }
    }

    // Auto-hide controls & menus smoothly while video is playing
    LaunchedEffect(showBottomOverlay, leftDrawerMode, interactionTick, isPlaying, playerError) {
        if (playerError != null || !isPlaying) return@LaunchedEffect
        if (showBottomOverlay) {
            delay(5_000)
            showBottomOverlay = false
            runCatching { rootFocus.requestFocus() }
        } else if (leftDrawerMode != LeftDrawerMode.NONE) {
            delay(10_000)
            leftDrawerMode = LeftDrawerMode.NONE
            runCatching { rootFocus.requestFocus() }
        }
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = "Stream could not be played (${error.errorCodeName}). Press Down for related channels."
                showBottomOverlay = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    val code = keyEvent.nativeKeyEvent.keyCode
                    if (showBottomOverlay || leftDrawerMode != LeftDrawerMode.NONE) {
                        interactionTick++
                    }
                    when (code) {
                        KeyEvent.KEYCODE_BACK -> {
                            when {
                                leftDrawerMode == LeftDrawerMode.CATEGORIES -> {
                                    leftDrawerMode = LeftDrawerMode.NONE
                                    runCatching { rootFocus.requestFocus() }
                                }
                                leftDrawerMode == LeftDrawerMode.CHANNELS -> {
                                    leftDrawerMode = LeftDrawerMode.NONE
                                    runCatching { rootFocus.requestFocus() }
                                }
                                showBottomOverlay -> hideAllOverlays()
                                else -> onClose()
                            }
                            true
                        }
                        KeyEvent.KEYCODE_CHANNEL_UP -> {
                            switchChannel(-1)
                            true
                        }
                        KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                            switchChannel(1)
                            true
                        }
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            exoPlayer.playWhenReady = !exoPlayer.playWhenReady
                            showBottomOverlay = true
                            interactionTick++
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            when {
                                // Inside Left Drawer vertical list: let D-pad Up scroll the list
                                leftDrawerMode != LeftDrawerMode.NONE -> false
                                // When bottom overlay controls row is focused (or no overlay), UP hides everything!
                                showBottomOverlay && controlsRowFocused -> {
                                    hideAllOverlays()
                                    true
                                }
                                // When overlay is hidden, UP does NOTHING (never changes channel!)
                                !showBottomOverlay -> true
                                // Inside 2-row related grid, let D-pad Up step up to row 1 then to controls row
                                else -> false
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            when {
                                leftDrawerMode != LeftDrawerMode.NONE -> false
                                !showBottomOverlay -> {
                                    showBottomOverlay = true
                                    interactionTick++
                                    true
                                }
                                else -> false
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT -> {
                            when {
                                leftDrawerMode == LeftDrawerMode.NONE && !showBottomOverlay -> {
                                    drawerCategory = currentChannel.category
                                    leftDrawerMode = LeftDrawerMode.CHANNELS
                                    interactionTick++
                                    true
                                }
                                leftDrawerMode == LeftDrawerMode.CHANNELS -> {
                                    // 2nd Left press: drill up to All > Categories list
                                    leftDrawerMode = LeftDrawerMode.CATEGORIES
                                    interactionTick++
                                    true
                                }
                                leftDrawerMode == LeftDrawerMode.CATEGORIES -> true
                                else -> false
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            when {
                                leftDrawerMode == LeftDrawerMode.CHANNELS -> {
                                    leftDrawerMode = LeftDrawerMode.NONE
                                    runCatching { rootFocus.requestFocus() }
                                    true
                                }
                                leftDrawerMode == LeftDrawerMode.CATEGORIES -> {
                                    leftDrawerMode = LeftDrawerMode.CHANNELS
                                    interactionTick++
                                    true
                                }
                                else -> false
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                            if (!showBottomOverlay && leftDrawerMode == LeftDrawerMode.NONE) {
                                showBottomOverlay = true
                                interactionTick++
                                true
                            } else false
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        // Non-focusable video surface so D-pad events always reach our player controller
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    isFocusable = false
                    isFocusableInTouchMode = false
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Error card
        if (playerError != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xEE111116))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(text = playerError!!, color = CinemaText, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvActionButton(label = "Retry", primary = true, accent = accent, onClick = { playChannel(currentChannel) })
                        TvActionButton(label = "Related", onClick = { showBottomOverlay = true })
                        TvActionButton(label = "Close", onClick = onClose)
                    }
                }
            }
        }

        // Bottom YouTube-TV Overlay: Controls + 2-Row Related Channels (MAX HALF OF SCREEN)
        AnimatedVisibility(
            visible = showBottomOverlay,
            enter = slideInVertically(tween(190)) { it } + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .fillMaxHeight(0.50f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x00000000), Color(0xD907070A), Color(0xF807070A))
                        )
                    )
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                // Top controls & channel info row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { controlsRowFocused = it.hasFocus },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = currentChannel.name,
                            color = CinemaText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${currentChannel.playlistName} · ${currentChannel.category}" +
                                if (epg != null) " · ${epg.now.title} (${CatalogData.formatTimeRange(epg.now.startMs, epg.now.stopMs)})"
                                else " · Up: hide · Left: categories",
                            color = CinemaMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvActionButton(
                            label = if (isPlaying) "Pause" else "Play",
                            primary = true,
                            accent = accent,
                            onClick = {
                                exoPlayer.playWhenReady = !exoPlayer.playWhenReady
                                interactionTick++
                            },
                            modifier = Modifier.focusRequester(firstControlFocus)
                        )
                        TvActionButton(
                            label = if (isFav) "★ Favorited" else "☆ Favorite",
                            primary = isFav,
                            accent = Color(0xFFD97706),
                            onClick = {
                                onToggleFavorite(currentChannel.id)
                                interactionTick++
                            }
                        )
                        TvActionButton(
                            label = "Not Favorite",
                            onClick = {
                                val hiddenId = currentChannel.id
                                val remaining = queue.filterNot { it.id == hiddenId }
                                onHideChannel(hiddenId)
                                if (remaining.isNotEmpty()) playChannel(remaining.first())
                                else onClose()
                            }
                        )
                        TvActionButton(
                            label = "Categories",
                            onClick = {
                                showBottomOverlay = false
                                drawerCategory = currentChannel.category
                                leftDrawerMode = LeftDrawerMode.CHANNELS
                                interactionTick++
                            }
                        )
                        TvActionButton(label = "Hide", onClick = { hideAllOverlays() })
                        TvActionButton(label = "Exit", onClick = onClose)
                    }
                }

                if (epg != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color.White.copy(alpha = 0.24f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(epg.progressFraction)
                                .background(accent)
                        )
                    }
                }

                // 2-Row Related Channels (Same name -> Same category -> More channels, with Load More)
                if (relatedItems.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Related Channels",
                            color = CinemaText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Showing ${minOf(relatedLimit, relatedItems.size)} of ${relatedItems.size} · Press Up to hide",
                            color = CinemaMuted,
                            fontSize = 10.sp
                        )
                    }

                    LazyHorizontalGrid(
                        rows = GridCells.Fixed(2),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = true),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(relatedItems.take(relatedLimit), key = { it.first.id }) { (ch, reason) ->
                            RelatedMiniCard(
                                channel = ch,
                                reason = reason,
                                epg = CatalogData.findEpgSnapshot(ch, epgMap),
                                accent = accent,
                                onClick = { playChannel(ch) }
                            )
                        }

                        if (relatedItems.size > relatedLimit) {
                            item(key = "load_more_related") {
                                var focused by remember { mutableStateOf(false) }
                                Box(
                                    modifier = Modifier
                                        .width(136.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (focused) Color(0xFF333340) else Color(0xFF1A1A22))
                                        .border(
                                            width = if (focused) 2.dp else 1.dp,
                                            color = if (focused) Color.White else Color.White.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .onFocusChanged { focused = it.isFocused }
                                        .focusable()
                                        .clickable {
                                            relatedLimit += 16
                                            interactionTick++
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "Load More",
                                            color = CinemaText,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${relatedItems.size - relatedLimit} left",
                                            color = CinemaMuted,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Left-side Category > Channel List Drawer (1st Left: same category list, 2nd Left: All > Categories list)
        AnimatedVisibility(
            visible = leftDrawerMode != LeftDrawerMode.NONE,
            enter = slideInHorizontally(tween(190)) { -it } + fadeIn(tween(180)),
            exit = slideOutHorizontally(tween(180)) { -it } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .width(310.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xF00B0B11))
                    .border(1.dp, Color.White.copy(alpha = 0.14f))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Breadcrumb header: All > Category > Channel list
                val breadcrumb = if (leftDrawerMode == LeftDrawerMode.CATEGORIES) {
                    "All > Categories"
                } else {
                    "All > $drawerCategory > Channel list"
                }
                Text(
                    text = breadcrumb,
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (leftDrawerMode == LeftDrawerMode.CATEGORIES) "All Categories" else drawerCategory,
                        color = CinemaText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = if (leftDrawerMode == LeftDrawerMode.CHANNELS) "← All · → Hide" else "→ Back",
                        color = CinemaMuted,
                        fontSize = 10.sp
                    )
                }

                if (leftDrawerMode == LeftDrawerMode.CATEGORIES) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(categoryList.size, key = { categoryList[it].first }) { idx ->
                            val (catName, count) = categoryList[idx]
                            val isCurrent = catName == drawerCategory
                            var focused by remember { mutableStateOf(false) }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (idx == 0) Modifier.focusRequester(firstDrawerFocus) else Modifier)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            focused -> Color(0xFF313140)
                                            isCurrent -> accent.copy(alpha = 0.24f)
                                            else -> Color.White.copy(alpha = 0.05f)
                                        }
                                    )
                                    .border(
                                        width = if (focused) 2.dp else if (isCurrent) 1.dp else 0.dp,
                                        color = if (focused) Color.White else if (isCurrent) accent.copy(alpha = 0.65f) else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .onFocusChanged { focused = it.isFocused }
                                    .focusable()
                                    .clickable {
                                        drawerCategory = catName
                                        leftDrawerMode = LeftDrawerMode.CHANNELS
                                        interactionTick++
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (catName == "All") "All Channels" else catName,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (isCurrent || focused) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$count",
                                    color = CinemaMuted,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(drawerChannels.size, key = { drawerChannels[it].id }) { idx ->
                            val ch = drawerChannels[idx]
                            val isActive = ch.id == currentChannel.id
                            var focused by remember { mutableStateOf(false) }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (idx == 0) Modifier.focusRequester(firstDrawerFocus) else Modifier)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when {
                                            focused -> Color(0xFF313140)
                                            isActive -> accent.copy(alpha = 0.28f)
                                            else -> Color.White.copy(alpha = 0.04f)
                                        }
                                    )
                                    .border(
                                        width = if (focused) 2.dp else if (isActive) 1.dp else 0.dp,
                                        color = if (focused) Color.White else if (isActive) accent.copy(alpha = 0.7f) else Color.Transparent,
                                        shape = RoundedCornerShape(8.dp)
                                    )
                                    .onFocusChanged { focused = it.isFocused }
                                    .focusable()
                                    .clickable { playChannel(ch) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = ch.name,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (isActive || focused) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append(ch.playlistName)
                                        if (ch.latencyMs != null) append(" · ${ch.latencyMs}ms")
                                        if (isActive) append(" · Playing")
                                    },
                                    color = if (isActive) Color.White.copy(alpha = 0.85f) else CinemaMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RelatedMiniCard(
    channel: IptvChannel,
    reason: String,
    epg: com.cinemahub.tv.data.EpgSnapshot?,
    accent: Color,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "rel_scale"
    )
    val seedColor = remember(channel.name) { Color(CatalogData.colorFor(channel.name)) }

    Column(
        modifier = Modifier
            .width(152.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.radialGradient(listOf(seedColor.copy(alpha = 0.42f), Color(0xFF121217))))
                .border(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                )
        ) {
            if (!channel.logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel.logoUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.65f)
                        .fillMaxHeight(0.62f)
                )
            } else {
                Text(
                    text = CatalogData.initialsFor(channel.name),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            ) {
                Text(text = reason, color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Medium)
            }

            if (epg != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color.White.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(epg.progressFraction)
                            .background(accent)
                    )
                }
            }
        }
        Text(
            text = channel.name,
            color = if (focused) Color.White else CinemaText,
            fontSize = 11.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 3.dp)
        )
    }
}
