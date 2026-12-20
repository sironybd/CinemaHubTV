package com.cinemahub.tv.ui.screens

import android.content.Intent
import android.net.Uri
import android.view.KeyEvent as AndroidKeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.tv.material3.*
import com.cinemahub.tv.R
import com.cinemahub.tv.data.*
import com.cinemahub.tv.ui.theme.*
import kotlinx.coroutines.delay

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun DetailsScreen(
    item: MediaItem,
    inMyList: Boolean,
    progress: WatchProgress?,
    onPlay: (MediaSource, EpisodeItem?, EpisodeItem?) -> Unit,
    onToggleMyList: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    var selectedSourceIdx by remember(item.id) { mutableStateOf(0) }
    var selectedSeasonIdx by remember(item.id) { mutableStateOf(0) }
    val activeSource = item.sources.getOrNull(selectedSourceIdx) ?: item.sources.firstOrNull()
    val seasons = item.seasons
    val activeSeason = seasons.getOrNull(selectedSeasonIdx)
    val allEpisodes = remember(seasons) { seasons.flatMap { it.episodes } }

    Box(modifier = Modifier.fillMaxSize().background(CinemaBlack)) {
        // Full-bleed background art
        MediaArtwork(item = item, modifier = Modifier.fillMaxSize())
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    listOf(Color(0xF50A0A0C), Color(0xCC0A0A0C), Color(0x800A0A0C))
                )
            )
        )
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0x990A0A0C), Color(0xEE0A0A0C)))
            )
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 42.dp),
            contentPadding = PaddingValues(vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text(
                    text = "${item.type.name} · ${item.language.displayName} · ${item.year} · ${formatRuntime(item.runtimeMinutes)} · Rating ${"%.1f".format(item.rating)}",
                    color = CinemaText.copy(alpha = 0.8f),
                    fontSize = 12.5.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.title,
                    color = CinemaText,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = item.synopsis,
                    color = Color(0xFFD4D4D8),
                    fontSize = 14.5.sp,
                    lineHeight = 22.sp,
                    modifier = Modifier.widthIn(max = 680.dp)
                )
                if (item.genres.isNotEmpty() || item.cast.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = buildString {
                            if (item.genres.isNotEmpty()) append("Genres: ${item.genres.joinToString(", ")}")
                            if (item.cast.isNotEmpty()) {
                                if (isNotEmpty()) append("  ·  ")
                                append("Cast: ${item.cast.joinToString(", ")}")
                            }
                        },
                        color = CinemaMuted,
                        fontSize = 12.sp
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Audio: ${item.audioLanguages.joinToString(", ") { it.shortName }}  ·  Subtitles: ${item.subtitleLanguages.joinToString(", ") { it.shortName }}",
                    color = CinemaMuted,
                    fontSize = 12.sp
                )
            }

            // Action Buttons
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (activeSource != null) {
                        Button(
                            onClick = {
                                val ep = allEpisodes.firstOrNull()
                                val nextEp = allEpisodes.getOrNull(1)
                                onPlay(activeSource, ep, nextEp)
                            },
                            shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                            colors = ButtonDefaults.colors(
                                containerColor = CinemaRed,
                                contentColor = Color.White,
                                focusedContainerColor = Color(0xFFFF1F2B),
                                focusedContentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 12.dp)
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            val label = if (progress != null && progress.positionMs > 5_000L) {
                                "Resume ${formatTimeMs(progress.positionMs)} (${activeSource.quality})"
                            } else {
                                "Play (${activeSource.quality})"
                            }
                            Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        onClick = onToggleMyList,
                        shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                        colors = ButtonDefaults.colors(
                            containerColor = CinemaSurfaceVariant,
                            contentColor = CinemaText,
                            focusedContainerColor = CinemaText,
                            focusedContentColor = CinemaBlack
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                    ) {
                        Icon(
                            if (inMyList) Icons.Filled.Check else Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (inMyList) "In My List" else "Add to My List", fontSize = 13.sp)
                    }
                    Button(
                        onClick = onBack,
                        shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                        colors = ButtonDefaults.colors(
                            containerColor = CinemaSurfaceVariant,
                            contentColor = CinemaText,
                            focusedContainerColor = CinemaText,
                            focusedContentColor = CinemaBlack
                        ),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)
                    ) { Text("Back", fontSize = 13.sp) }
                }
            }

            // Duplicate Mirror / Source Selector
            if (item.sources.size > 1) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Available Mirrors (${item.sources.size} reachable — fastest auto-selected)",
                            color = CinemaText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(item.sources.size) { idx ->
                                val src = item.sources[idx]
                                TvFilterChip(
                                    label = "${src.serverName} · ${src.quality} · ${src.latencyMs}ms",
                                    selected = idx == selectedSourceIdx,
                                    onClick = { selectedSourceIdx = idx }
                                )
                            }
                        }
                    }
                }
            }

            // TV Series Seasons & Episodes
            if (seasons.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(seasons.size) { idx ->
                                TvFilterChip(
                                    label = seasons[idx].title,
                                    selected = idx == selectedSeasonIdx,
                                    accentSelected = true,
                                    onClick = { selectedSeasonIdx = idx }
                                )
                            }
                        }
                        activeSeason?.episodes?.forEach { ep ->
                            val epSource = ep.sources.firstOrNull { it.reachable } ?: activeSource ?: return@forEach
                            val flatIdx = allEpisodes.indexOfFirst { it.id == ep.id }
                            val nextEp = allEpisodes.getOrNull(flatIdx + 1)
                            Surface(
                                onClick = { onPlay(epSource, ep, nextEp) },
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = CinemaSurface.copy(alpha = 0.9f),
                                    focusedContainerColor = CinemaSurfaceVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 760.dp)
                                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Text(
                                        text = "E${ep.episodeNumber}",
                                        color = CinemaRed,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.width(34.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${ep.title}  ·  ${ep.runtimeMinutes}m",
                                            color = CinemaText,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = ep.synopsis,
                                            color = CinemaMuted,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Filled.PlayArrow,
                                        contentDescription = "Play episode",
                                        tint = CinemaText,
                                        modifier = Modifier.size(22.dp)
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

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PlayerScreen(
    request: PlaybackRequest,
    prefs: UserPreferences,
    allChannels: List<LiveChannel>,
    onSavePosition: (String, Long, Long, String?) -> Unit,
    onSwitchRequest: (PlaybackRequest) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val rootFocus = remember { FocusRequester() }
    var activeSourceIdx by remember(request.mediaId, request.streamUrl) { mutableStateOf(0) }
    val currentUrl = request.sources.getOrNull(activeSourceIdx)?.streamUrl ?: request.streamUrl
    val currentSourceName = request.sources.getOrNull(activeSourceIdx)?.serverName ?: "Live TV"

    var showHud by remember { mutableStateOf(true) }
    var hudTick by remember { mutableStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableStateOf(request.startPositionMs) }
    var durationMs by remember { mutableStateOf(0L) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var subLang by remember { mutableStateOf(prefs.defaultSubtitleLang) }
    var channelBanner by remember(request.liveChannel?.id) { mutableStateOf(request.liveChannel != null) }

    val exoPlayer = remember(currentUrl) {
        val factory = DefaultRenderersFactory(context).setEnableDecoderFallback(true)
        ExoPlayer.Builder(context, factory).build().apply {
            setMediaItem(ExoMediaItem.fromUri(Uri.parse(currentUrl)))
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setPreferredAudioLanguage(prefs.languageOrder.firstOrNull()?.code)
                .setPreferredTextLanguage(if (subLang == "off") null else subLang)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subLang == "off")
                .build()
            if (request.liveChannel == null && request.startPositionMs > 5_000L) {
                seekTo(request.startPositionMs)
            }
            prepare()
            playWhenReady = true
        }
    }

    val bumpHud = {
        showHud = true
        hudTick += 1
    }

    val switchChannel = { delta: Int ->
        val cur = request.liveChannel
        if (cur != null) {
            val pool = allChannels.filter { it.isBangladeshFeatured == cur.isBangladeshFeatured }.ifEmpty { allChannels }
            val idx = pool.indexOfFirst { it.id == cur.id }
            if (idx >= 0) {
                val next = pool[(idx + delta + pool.size) % pool.size]
                onSwitchRequest(
                    PlaybackRequest(
                        title = next.name,
                        mediaId = "live_${next.id}",
                        streamUrl = next.streamUrl,
                        liveChannel = next
                    )
                )
            }
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                    errorMsg = null
                } else if (playbackState == Player.STATE_ENDED && prefs.autoNextEpisode && request.nextEpisode != null) {
                    val next = request.nextEpisode
                    val src = next.sources.firstOrNull() ?: return
                    onSwitchRequest(
                        PlaybackRequest(
                            title = "${request.parentMedia?.title ?: request.title} — E${next.episodeNumber} ${next.title}",
                            mediaId = request.mediaId,
                            streamUrl = src.streamUrl,
                            sources = next.sources,
                            episode = next,
                            parentMedia = request.parentMedia
                        )
                    )
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                if (activeSourceIdx + 1 < request.sources.size) {
                    activeSourceIdx += 1
                    errorMsg = "Mirror failed — switching to backup..."
                } else {
                    errorMsg = error.localizedMessage ?: "Unable to play stream on this network."
                    showHud = true
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            if (request.liveChannel == null) {
                onSavePosition(request.mediaId, exoPlayer.currentPosition, exoPlayer.duration.coerceAtLeast(0L), request.episode?.id)
            }
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(Unit) { runCatching { rootFocus.requestFocus() } }

    LaunchedEffect(exoPlayer) {
        while (true) {
            currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            if (request.liveChannel == null && currentPosMs > 5_000L && (currentPosMs / 1000L) % 5L == 0L) {
                onSavePosition(request.mediaId, currentPosMs, durationMs, request.episode?.id)
            }
            delay(1000)
        }
    }

    LaunchedEffect(hudTick, isPlaying) {
        if (showHud && isPlaying && errorMsg == null) {
            delay(4500)
            showHud = false
        }
    }

    LaunchedEffect(request.liveChannel?.id) {
        if (channelBanner) {
            delay(3200)
            channelBanner = false
        }
    }

    BackHandler {
        if (showHud && isPlaying && errorMsg == null) {
            showHud = false
        } else {
            onBack()
        }
    }

    val cycleSubtitles = {
        val options = listOf("en", "hi", "bn", "zh", "off")
        val next = options[(options.indexOf(subLang) + 1) % options.size]
        subLang = next
        exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters.buildUpon()
            .setPreferredTextLanguage(if (next == "off") null else next)
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, next == "off")
            .build()
        bumpHud()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CinemaBlack)
            .focusRequester(rootFocus)
            .focusable()
            .onPreviewKeyEvent { ev ->
                if (ev.nativeKeyEvent.action != AndroidKeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (ev.nativeKeyEvent.keyCode) {
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                        bumpHud(); true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PLAY -> {
                        exoPlayer.play(); bumpHud(); true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        exoPlayer.pause(); bumpHud(); true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_REWIND -> {
                        if (request.liveChannel == null) exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                        bumpHud(); true
                    }
                    AndroidKeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        if (request.liveChannel == null) exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                        bumpHud(); true
                    }
                    AndroidKeyEvent.KEYCODE_CHANNEL_UP -> {
                        if (request.liveChannel != null) { switchChannel(-1); true } else false
                    }
                    AndroidKeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        if (request.liveChannel != null) { switchChannel(1); true } else false
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                        if (!showHud && request.liveChannel != null) { switchChannel(-1); true }
                        else if (!showHud) { bumpHud(); true } else false
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (!showHud && request.liveChannel != null) { switchChannel(1); true }
                        else if (!showHud) { bumpHud(); true } else false
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (!showHud && request.liveChannel == null) {
                            exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                            bumpHud(); true
                        } else false
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (!showHud && request.liveChannel == null) {
                            exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                            bumpHud(); true
                        } else false
                    }
                    AndroidKeyEvent.KEYCODE_DPAD_CENTER, AndroidKeyEvent.KEYCODE_ENTER -> {
                        if (!showHud) {
                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            bumpHud(); true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = false
                    keepScreenOn = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            }
        )

        // Buffering pill
        if (isBuffering && errorMsg == null) {
            Text(
                text = "Buffering...",
                color = CinemaText,
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        // Live TV channel-zap banner
        AnimatedVisibility(
            visible = channelBanner && !showHud && request.liveChannel != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomStart).padding(32.dp)
        ) {
            request.liveChannel?.let { ch ->
                Row(
                    modifier = Modifier
                        .background(Color(0xE60E0E12), RoundedCornerShape(12.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color(ch.accentColor), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(ch.logoText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Column {
                        Text(ch.name, color = CinemaText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("${ch.category} · LIVE · Use Up/Down to change channel", color = CinemaMuted, fontSize = 11.5.sp)
                    }
                }
            }
        }

        // Sleek Auto-Hiding TV HUD Overlay
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(Color(0xCC000000), Color.Transparent, Color(0xE6000000))
                    )
                )
            ) {
                // Top Bar
                Column(
                    modifier = Modifier.align(Alignment.TopStart).padding(28.dp)
                ) {
                    Text(request.title, color = CinemaText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (request.liveChannel != null) "LIVE · ${request.liveChannel.category} · Up/Down changes channel"
                        else "Source: $currentSourceName · Subtitles: ${subLang.uppercase()}",
                        color = CinemaMuted,
                        fontSize = 12.sp
                    )
                }

                // Bottom Controls
                Column(
                    modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    errorMsg?.let { msg ->
                        Text(msg, color = Color(0xFFFCA5A5), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }

                    // Timeline Progress Bar (VOD)
                    if (request.liveChannel == null && durationMs > 0L) {
                        val frac = (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .background(Color.White.copy(alpha = 0.25f), RoundedCornerShape(3.dp))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(frac)
                                        .background(CinemaRed, RoundedCornerShape(3.dp))
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(formatTimeMs(currentPosMs), color = CinemaText, fontSize = 11.5.sp)
                                Text(formatTimeMs(durationMs), color = CinemaMuted, fontSize = 11.5.sp)
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                bumpHud()
                            },
                            shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                            colors = ButtonDefaults.colors(
                                containerColor = CinemaRed, contentColor = Color.White,
                                focusedContainerColor = Color(0xFFFF1F2B), focusedContentColor = Color.White
                            )
                        ) {
                            if (isPlaying) {
                                Icon(painter = painterResource(id = R.drawable.ic_pause), contentDescription = "Pause", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Pause", fontSize = 12.5.sp)
                            } else {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Play", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play", fontSize = 12.5.sp)
                            }
                        }

                        if (request.liveChannel == null) {
                            TvFilterChip("-10s", false) {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                bumpHud()
                            }
                            TvFilterChip("+10s", false) {
                                exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L)
                                bumpHud()
                            }
                            TvFilterChip("Subs: ${subLang.uppercase()}", false) { cycleSubtitles() }
                        } else {
                            TvFilterChip("Prev Ch", false) { switchChannel(-1) }
                            TvFilterChip("Next Ch", false) { switchChannel(1) }
                        }

                        if (request.sources.size > 1) {
                            TvFilterChip("Mirror ${activeSourceIdx + 1}/${request.sources.size}", false) {
                                activeSourceIdx = (activeSourceIdx + 1) % request.sources.size
                                bumpHud()
                            }
                        }

                        if (errorMsg != null) {
                            Button(onClick = { errorMsg = null; exoPlayer.prepare(); exoPlayer.play() }) {
                                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Retry", fontSize = 12.sp)
                            }
                        }

                        TvFilterChip("External Player", false) {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(Uri.parse(currentUrl), "video/*")
                            }
                            runCatching { context.startActivity(intent) }
                        }

                        TvFilterChip("Exit", false) { onBack() }
                    }
                }
            }
        }
    }
}
