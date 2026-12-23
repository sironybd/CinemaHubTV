package com.cinemahub.tv.ui.screens

import android.view.KeyEvent
import androidx.annotation.OptIn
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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
    var showOverlay by remember { mutableStateOf(true) }
    var showRelatedShelf by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    var relatedLimit by remember(currentChannel.id) { mutableIntStateOf(10) }
    var playerError by remember { mutableStateOf<String?>(null) }

    val accent = if (incognito) IncognitoAccent else CinemaRed
    val epg = CatalogData.findEpgSnapshot(currentChannel, epgMap)
    val isFav = favoriteIds.contains(currentChannel.id)

    val relatedItems = remember(currentChannel, queue) {
        CatalogData.rankRelatedChannels(currentChannel, queue)
    }

    val exoPlayer = remember {
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        ExoPlayer.Builder(context, renderersFactory).build().apply {
            playWhenReady = true
        }
    }

    fun playChannel(channel: IptvChannel) {
        currentChannel = channel
        playerError = null
        showOverlay = true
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

    LaunchedEffect(showOverlay, showQueue, showRelatedShelf) {
        if (showOverlay && !showQueue && !showRelatedShelf) {
            delay(4500)
            showOverlay = false
        }
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playerError = "Stream could not be played (${error.errorCodeName}). Press Down for related channels."
                showOverlay = true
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
            .focusable()
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_BACK -> {
                            when {
                                showRelatedShelf -> showRelatedShelf = false
                                showQueue -> showQueue = false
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
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            // YouTube-style: press Down to open related channels shelf
                            if (!showRelatedShelf && !showQueue) {
                                showRelatedShelf = true
                                showOverlay = true
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            if (showRelatedShelf) {
                                showRelatedShelf = false
                                true
                            } else if (!showQueue) {
                                switchChannel(-1)
                                true
                            } else false
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            if (!showQueue && !showRelatedShelf) {
                                showOverlay = !showOverlay
                                false
                            } else false
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            if (!showQueue && !showRelatedShelf) {
                                showQueue = true
                                showOverlay = true
                                true
                            } else false
                        }
                        else -> false
                    }
                } else false
            }
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (playerError != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xDD111116))
                    .padding(24.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(text = playerError!!, color = CinemaText, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvActionButton(label = "Retry", primary = true, accent = accent, onClick = { playChannel(currentChannel) })
                        TvActionButton(label = "Related", onClick = { showRelatedShelf = true })
                        TvActionButton(label = "Close", onClick = onClose)
                    }
                }
            }
        }

        // Bottom info bar + YouTube-style Press-Down Related Channels Shelf
        if (showOverlay || showRelatedShelf) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            if (showRelatedShelf) listOf(Color.Transparent, Color(0xCC000000), Color(0xF508080B))
                            else listOf(Color.Transparent, Color(0xE6000000))
                        )
                    )
                    .padding(horizontal = 24.dp, vertical = 18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentChannel.name,
                                color = CinemaText,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${currentChannel.playlistName} · ${currentChannel.category}" +
                                    if (!showRelatedShelf) " · Press Down for related" else "",
                                color = CinemaMuted,
                                fontSize = 12.sp
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvActionButton(
                                label = if (isFav) "★ Favorited" else "☆ Favorite",
                                onClick = { onToggleFavorite(currentChannel.id) }
                            )
                            TvActionButton(
                                label = "Not Favorite",
                                onClick = {
                                    val hiddenId = currentChannel.id
                                    val remaining = queue.filterNot { it.id == hiddenId }
                                    onHideChannel(hiddenId)
                                    if (remaining.isNotEmpty()) {
                                        playChannel(remaining.first())
                                    } else {
                                        onClose()
                                    }
                                }
                            )
                            TvActionButton(
                                label = if (showRelatedShelf) "Hide Related" else "Related",
                                onClick = { showRelatedShelf = !showRelatedShelf }
                            )
                            TvActionButton(
                                label = if (showQueue) "Hide Queue" else "Up Next",
                                onClick = {
                                    showRelatedShelf = false
                                    showQueue = !showQueue
                                }
                            )
                            TvActionButton(label = "Back", onClick = onClose)
                        }
                    }

                    if (epg != null) {
                        Text(
                            text = "Now: ${epg.now.title} · ${CatalogData.formatTimeRange(epg.now.startMs, epg.now.stopMs)}",
                            color = CinemaText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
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

                    // Related Channels horizontal shelf (Same name -> Same category -> More channels, with Load More)
                    if (showRelatedShelf && relatedItems.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Related Channels",
                                color = CinemaText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Showing ${minOf(relatedLimit, relatedItems.size)} of ${relatedItems.size} · Press Up to hide",
                                color = CinemaMuted,
                                fontSize = 11.sp
                            )
                        }

                        LazyRow(
                            contentPadding = PaddingValues(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(relatedItems.take(relatedLimit), key = { it.first.id }) { (ch, reason) ->
                                RelatedMiniCard(
                                    channel = ch,
                                    reason = reason,
                                    epg = CatalogData.findEpgSnapshot(ch, epgMap),
                                    accent = accent,
                                    onClick = {
                                        showRelatedShelf = false
                                        playChannel(ch)
                                    }
                                )
                            }

                            if (relatedItems.size > relatedLimit) {
                                item(key = "load_more_related") {
                                    var focused by remember { mutableStateOf(false) }
                                    Box(
                                        modifier = Modifier
                                            .width(148.dp)
                                            .aspectRatio(16f / 9f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (focused) Color(0xFF33333F) else Color(0xFF1A1A22))
                                            .border(
                                                width = if (focused) 2.dp else 1.dp,
                                                color = if (focused) Color.White else Color.White.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .onFocusChanged { focused = it.isFocused }
                                            .focusable()
                                            .clickable { relatedLimit += 10 },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = "Load More",
                                                color = CinemaText,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold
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
        }

        // Right-side Up Next channel drawer
        if (showQueue) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(290.dp)
                    .background(Color(0xEE0D0D12))
                    .border(1.dp, Color.White.copy(alpha = 0.1f))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "Up Next", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    TvActionButton(label = "Close", onClick = { showQueue = false })
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(queue.take(60), key = { it.id }) { ch ->
                        val active = ch.id == currentChannel.id
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f))
                                .clickable { playChannel(ch) }
                                .padding(10.dp)
                        ) {
                            Text(
                                text = ch.name,
                                color = CinemaText,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${ch.playlistName} · ${ch.category}",
                                color = CinemaMuted,
                                fontSize = 11.sp,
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

@Composable
private fun RelatedMiniCard(
    channel: IptvChannel,
    reason: String,
    epg: com.cinemahub.tv.data.EpgSnapshot?,
    accent: Color,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val seedColor = remember(channel.name) { Color(CatalogData.colorFor(channel.name)) }

    Column(modifier = Modifier.width(178.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.radialGradient(listOf(seedColor.copy(alpha = 0.4f), Color(0xFF121217))))
                .border(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp)
                )
                .onFocusChanged { focused = it.isFocused }
                .focusable()
                .clickable(onClick = onClick)
        ) {
            if (!channel.logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel.logoUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.65f)
                        .fillMaxHeight(0.6f)
                )
            } else {
                Text(
                    text = CatalogData.initialsFor(channel.name),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.78f))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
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
            color = CinemaText,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp)
        )
        Text(
            text = channel.category + (if (channel.latencyMs != null) " · ${channel.latencyMs}ms" else ""),
            color = CinemaMuted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
