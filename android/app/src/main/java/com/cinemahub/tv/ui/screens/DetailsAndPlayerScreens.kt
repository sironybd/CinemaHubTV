package com.cinemahub.tv.ui.screens

import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import com.cinemahub.tv.data.EpgSnapshot
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaText
import kotlinx.coroutines.delay

/**
 * 4-button stepped player controller:
 * - downStep == 0 (Full Screen):
 *     Left / Right  -> switch prev/next channel across all categories (loops cleanly)
 *     Up            -> does nothing
 *     Down / OK     -> opens Step 1 (Menu only)
 * - downStep == 1 (Menu Only):
 *     Left / Right  -> move focus across menu buttons (Pause, Favorite, Not Favorite, Exit)
 *     Up            -> hide everything back to Full Screen (0)
 *     Down          -> Step 2 (Recent strip anchored around running channel)
 * - downStep == 2 (Recent Strip):
 *     Running channel is shown with previous channels on its LEFT and next recent channels on its RIGHT.
 *     Right         -> switches to next channel on the right; old running channel moves to LEFT.
 *     Left          -> switches to previous channel on the left.
 *     Up            -> back to Step 1
 *     Down          -> Step 3 (Current Category strip)
 * - downStep == 3 (Category Strip):
 *     Left          -> previous channel in same category (STOPS at first channel of the category)
 *     Right         -> next channel in same category (past the last channel, continues to NEXT category)
 *     Up            -> back to Step 2
 *     Down          -> Step 4 (All Channels strip)
 * - downStep == 4 (All Channels Strip):
 *     Left / Right  -> move across all channels grouped by category (loops cleanly)
 *     Up            -> back to Step 3
 *     Down          -> stays on Step 4
 */
@OptIn(UnstableApi::class)
@Composable
fun IptvPlayerScreen(
    initialChannel: IptvChannel,
    queue: List<IptvChannel>,
    recentIds: List<String> = emptyList(),
    favoriteIds: Set<String>,
    epgMap: Map<String, List<EpgProgram>>,
    incognito: Boolean,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit,
    onChannelChanged: (IptvChannel) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var currentChannel by remember(initialChannel.id) { mutableStateOf(initialChannel) }
    var downStep by remember { mutableIntStateOf(0) } // 0=hidden, 1=menu, 2=recent, 3=category, 4=all
    var stripCategory by remember(initialChannel.id) { mutableStateOf(initialChannel.category) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var zapToastVisible by remember { mutableStateOf(false) }
    var zapToastTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }

    val rootFocus = remember { FocusRequester() }
    val firstControlFocus = remember { FocusRequester() }

    val recentRowState = rememberLazyListState()
    val categoryRowState = rememberLazyListState()
    val allRowState = rememberLazyListState()

    val accent = if (incognito) IncognitoAccent else CinemaRed
    val epg = CatalogData.findEpgSnapshot(currentChannel, epgMap)
    val isFav = favoriteIds.contains(currentChannel.id)

    // Group queue contiguously by category so zapping flows smoothly through each category
    val groupedByCategory = remember(queue) {
        val map = LinkedHashMap<String, MutableList<IptvChannel>>()
        for (ch in queue) {
            val cat = ch.category.ifBlank { "General" }
            map.getOrPut(cat) { mutableListOf() }.add(ch)
        }
        map
    }
    val categoryNames = remember(groupedByCategory) { groupedByCategory.keys.toList() }
    val orderedByCategory = remember(groupedByCategory) {
        groupedByCategory.values.flatten()
    }
    val channelById = remember(orderedByCategory) {
        orderedByCategory.associateBy { it.id }
    }

    // Session tape for Step 2: [left/older channels] -> [RUNNING CHANNEL] -> [next recent / upcoming]
    var sessionTape by remember(initialChannel.id) {
        val ordered = LinkedHashSet<String>()
        ordered.add(initialChannel.id)
        for (id in recentIds) {
            if (channelById.containsKey(id)) ordered.add(id)
        }
        for (ch in orderedByCategory) {
            ordered.add(ch.id)
        }
        mutableStateOf(ordered.toList())
    }
    var sessionIdx by remember(initialChannel.id) { mutableIntStateOf(0) }

    // Keep tape synced when queue updates (e.g., hiding a channel)
    val recentStripChannels = remember(sessionTape, channelById) {
        sessionTape.mapNotNull { channelById[it] }
    }
    val activeRecentIdx = remember(recentStripChannels, currentChannel.id, sessionIdx) {
        val idx = recentStripChannels.indexOfFirst { it.id == currentChannel.id }
        if (idx >= 0) idx else sessionIdx.coerceIn(0, (recentStripChannels.size - 1).coerceAtLeast(0))
    }

    val categoryChannels = remember(groupedByCategory, stripCategory, currentChannel) {
        groupedByCategory[stripCategory] ?: listOf(currentChannel)
    }
    val activeCategoryIdx = remember(categoryChannels, currentChannel.id) {
        categoryChannels.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
    }

    val activeAllIdx = remember(orderedByCategory, currentChannel.id) {
        orderedByCategory.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
    }

    val exoPlayer = remember {
        val renderersFactory = DefaultRenderersFactory(context)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
        ExoPlayer.Builder(context, renderersFactory).build().apply {
            playWhenReady = true
        }
    }

    fun playChannel(
        channel: IptvChannel,
        keepStep: Int = downStep,
        showToastIfHidden: Boolean = false,
        updateTapeFromJump: Boolean = true
    ) {
        val previousId = currentChannel.id
        currentChannel = channel
        stripCategory = channel.category.ifBlank { "General" }
        playerError = null
        downStep = keepStep
        onChannelChanged(channel)

        if (updateTapeFromJump && previousId != channel.id) {
            val curList = sessionTape.toMutableList()
            val prevPos = curList.indexOf(previousId)
            val insertAt = if (prevPos >= 0) prevPos + 1 else 0
            val existingNew = curList.indexOf(channel.id)
            if (existingNew >= 0) {
                curList.removeAt(existingNew)
                val adjustedInsert = if (existingNew < insertAt) insertAt - 1 else insertAt
                curList.add(adjustedInsert.coerceIn(0, curList.size), channel.id)
                sessionIdx = adjustedInsert.coerceIn(0, curList.lastIndex)
            } else {
                curList.add(insertAt.coerceIn(0, curList.size), channel.id)
                sessionIdx = insertAt.coerceIn(0, curList.lastIndex)
            }
            sessionTape = curList
        }

        if (showToastIfHidden && keepStep == 0) {
            zapToastVisible = true
            zapToastTick++
        } else if (keepStep > 0) {
            zapToastVisible = false
            interactionTick++
        }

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

    fun zapAll(delta: Int, keepStep: Int, showToast: Boolean = false) {
        if (orderedByCategory.isEmpty()) return
        val idx = orderedByCategory.indexOfFirst { it.id == currentChannel.id }
        val base = if (idx == -1) 0 else idx
        val nextIdx = (base + delta + orderedByCategory.size) % orderedByCategory.size
        val target = orderedByCategory.getOrNull(nextIdx) ?: return
        if (target.id != currentChannel.id) {
            playChannel(target, keepStep = keepStep, showToastIfHidden = showToast, updateTapeFromJump = true)
        }
    }

    fun stepRecent(delta: Int) {
        if (recentStripChannels.isEmpty()) return
        val targetIdx = activeRecentIdx + delta
        if (targetIdx !in recentStripChannels.indices) return
        val target = recentStripChannels[targetIdx]
        sessionIdx = targetIdx
        playChannel(target, keepStep = 2, showToastIfHidden = false, updateTapeFromJump = false)
    }

    fun stepCategory(delta: Int) {
        if (categoryChannels.isEmpty()) return
        val targetIdx = activeCategoryIdx + delta
        if (delta < 0) {
            // Stop cleanly at the FIRST channel of the current category (do not go before it)
            if (activeCategoryIdx <= 0) return
            val target = categoryChannels[activeCategoryIdx - 1]
            playChannel(target, keepStep = 3, showToastIfHidden = false, updateTapeFromJump = true)
        } else {
            if (targetIdx <= categoryChannels.lastIndex) {
                val target = categoryChannels[targetIdx]
                playChannel(target, keepStep = 3, showToastIfHidden = false, updateTapeFromJump = true)
            } else {
                // Past the last channel of current category -> continue to NEXT category
                if (categoryNames.size <= 1) return
                val catPos = categoryNames.indexOf(stripCategory).coerceAtLeast(0)
                val nextCat = categoryNames[(catPos + 1) % categoryNames.size]
                val nextList = groupedByCategory[nextCat].orEmpty()
                val nextTarget = nextList.firstOrNull() ?: return
                stripCategory = nextCat
                playChannel(nextTarget, keepStep = 3, showToastIfHidden = false, updateTapeFromJump = true)
            }
        }
    }

    LaunchedEffect(initialChannel.id) {
        playChannel(initialChannel, keepStep = 0, showToastIfHidden = true, updateTapeFromJump = false)
    }

    // Focus management: Menu (Step 1) focuses buttons; Fullscreen (0) & Strips (2..4) focus root for instant D-pad control
    LaunchedEffect(downStep) {
        delay(50)
        if (downStep == 1) {
            runCatching { firstControlFocus.requestFocus() }
        } else {
            runCatching { rootFocus.requestFocus() }
        }
    }

    // Auto-scroll horizontal strips smoothly so the currently running channel stays anchored cleanly
    LaunchedEffect(downStep, activeRecentIdx) {
        if (downStep == 2 && recentStripChannels.isNotEmpty()) {
            val scrollTarget = (activeRecentIdx - 1).coerceAtLeast(0)
            runCatching { recentRowState.animateScrollToItem(scrollTarget) }
        }
    }
    LaunchedEffect(downStep, activeCategoryIdx, stripCategory) {
        if (downStep == 3 && categoryChannels.isNotEmpty()) {
            val scrollTarget = (activeCategoryIdx - 1).coerceAtLeast(0)
            runCatching { categoryRowState.animateScrollToItem(scrollTarget) }
        }
    }
    LaunchedEffect(downStep, activeAllIdx) {
        if (downStep == 4 && orderedByCategory.isNotEmpty()) {
            val scrollTarget = (activeAllIdx - 1).coerceAtLeast(0)
            runCatching { allRowState.animateScrollToItem(scrollTarget) }
        }
    }

    // Auto-hide overlays smoothly while playing
    LaunchedEffect(downStep, interactionTick, isPlaying, playerError) {
        if (playerError != null || !isPlaying || downStep == 0) return@LaunchedEffect
        val timeoutMs = if (downStep == 1) 6_000L else 9_000L
        delay(timeoutMs)
        downStep = 0
        runCatching { rootFocus.requestFocus() }
    }

    // Brief corner toast when zapping channels in full screen
    LaunchedEffect(zapToastTick) {
        if (zapToastTick == 0) return@LaunchedEffect
        delay(2_400L)
        zapToastVisible = false
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = "Stream could not be played (${error.errorCodeName}). Press Right for next channel or Down for menu."
                downStep = 1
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
                if (keyEvent.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                val code = keyEvent.nativeKeyEvent.keyCode
                if (downStep > 0) interactionTick++

                when (code) {
                    KeyEvent.KEYCODE_BACK -> {
                        if (downStep > 0) {
                            downStep = 0
                            true
                        } else {
                            onClose()
                            true
                        }
                    }
                    KeyEvent.KEYCODE_CHANNEL_UP -> {
                        zapAll(-1, keepStep = downStep, showToast = downStep == 0)
                        true
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        zapAll(1, keepStep = downStep, showToast = downStep == 0)
                        true
                    }
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                        exoPlayer.playWhenReady = !exoPlayer.playWhenReady
                        if (downStep == 0) downStep = 1
                        interactionTick++
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        when (downStep) {
                            // Full screen: Up does NOTHING (never changes channel)
                            0 -> true
                            // Step 1 -> hide everything back to full screen
                            1 -> {
                                downStep = 0
                                true
                            }
                            // Step 4 -> 3 -> 2 -> 1
                            else -> {
                                downStep -= 1
                                true
                            }
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        when (downStep) {
                            0 -> {
                                zapToastVisible = false
                                downStep = 1
                            }
                            1 -> downStep = 2
                            2 -> {
                                stripCategory = currentChannel.category.ifBlank { "General" }
                                downStep = 3
                            }
                            3 -> downStep = 4
                            else -> interactionTick++
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        when (downStep) {
                            // Full screen: switch to previous channel (across categories, wraps around)
                            0 -> {
                                zapAll(-1, keepStep = 0, showToast = true)
                                true
                            }
                            // Step 1 (Menu): let D-pad Left move focus across the menu buttons
                            1 -> false
                            // Step 2 (Recent): move left to previous running channel
                            2 -> {
                                stepRecent(-1)
                                true
                            }
                            // Step 3 (Category): move left within category; STOPS at first channel
                            3 -> {
                                stepCategory(-1)
                                true
                            }
                            // Step 4 (All): move left across all channels
                            4 -> {
                                zapAll(-1, keepStep = 4, showToast = false)
                                true
                            }
                            else -> false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        when (downStep) {
                            // Full screen: switch to next channel (continues to next category, wraps around)
                            0 -> {
                                zapAll(1, keepStep = 0, showToast = true)
                                true
                            }
                            // Step 1 (Menu): let D-pad Right move focus across the menu buttons
                            1 -> false
                            // Step 2 (Recent): switch to next recent channel; running channel slides LEFT
                            2 -> {
                                stepRecent(1)
                                true
                            }
                            // Step 3 (Category): move right within category; past last channel -> NEXT category
                            3 -> {
                                stepCategory(1)
                                true
                            }
                            // Step 4 (All): move right across all channels
                            4 -> {
                                zapAll(1, keepStep = 4, showToast = false)
                                true
                            }
                            else -> false
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        when (downStep) {
                            0 -> {
                                zapToastVisible = false
                                downStep = 1
                                true
                            }
                            1 -> false // Let focused menu button click normally
                            else -> {
                                // Hide back to full screen cleanly when confirming current playing channel
                                downStep = 0
                                true
                            }
                        }
                    }
                    else -> false
                }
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

        // Minimal corner channel toast when zapping in full screen (downStep == 0)
        AnimatedVisibility(
            visible = zapToastVisible && downStep == 0 && playerError == null,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(24.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xD80A0A10))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Column {
                    Text(
                        text = currentChannel.name,
                        color = CinemaText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${currentChannel.category} · ${activeAllIdx + 1}/${orderedByCategory.size}",
                        color = CinemaMuted,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }
        }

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
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(text = playerError!!, color = CinemaText, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvActionButton(
                            label = "Retry",
                            primary = true,
                            accent = accent,
                            onClick = { playChannel(currentChannel, keepStep = 0) }
                        )
                        TvActionButton(
                            label = "Next Channel",
                            onClick = { zapAll(1, keepStep = 0) }
                        )
                        TvActionButton(label = "Close", onClick = onClose)
                    }
                }
            }
        }

        // Stepped Bottom Overlay (Step 1: Menu | Step 2: Recent | Step 3: Category | Step 4: All Channels)
        AnimatedVisibility(
            visible = downStep > 0,
            enter = slideInVertically(tween(180)) { it / 2 } + fadeIn(tween(160)),
            exit = slideOutVertically(tween(170)) { it / 2 } + fadeOut(tween(140)),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0x00000000), Color(0xDC07070B), Color(0xFA07070B))
                        )
                    )
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Step 1: Compact Menu Bar (always visible on Step 1; shows subtle info header on Steps 2–4)
                if (downStep == 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                    else " · Up: hide · Down: recent channels",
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
                                    if (remaining.isNotEmpty()) playChannel(remaining.first(), keepStep = 0)
                                    else onClose()
                                }
                            )
                            TvActionButton(label = "Exit", onClick = onClose)
                        }
                    }

                    if (epg != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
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
                }

                // Step 2: Recent Strip (Running channel anchored; next recent on RIGHT; switched channels move LEFT)
                if (downStep == 2) {
                    StripHeader(
                        title = "Recent Channels",
                        meta = "${activeRecentIdx + 1} / ${recentStripChannels.size} · ← prev · → next · ↑ menu · ↓ category",
                        accent = accent
                    )
                    LazyRow(
                        state = recentRowState,
                        contentPadding = PaddingValues(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(recentStripChannels, key = { _, ch -> "rec_${ch.id}" }) { idx, ch ->
                            val isRunning = ch.id == currentChannel.id
                            val badge = when {
                                isRunning -> "PLAYING"
                                idx < activeRecentIdx -> "LEFT"
                                else -> "NEXT"
                            }
                            StripChannelCard(
                                channel = ch,
                                isRunning = isRunning,
                                badge = badge,
                                epg = CatalogData.findEpgSnapshot(ch, epgMap),
                                accent = accent,
                                onClick = {
                                    sessionIdx = idx
                                    playChannel(ch, keepStep = 2, showToastIfHidden = false, updateTapeFromJump = false)
                                }
                            )
                        }
                    }
                }

                // Step 3: Category Strip (Stops at FIRST channel on Left; continues to NEXT category past Last on Right)
                if (downStep == 3) {
                    val atFirst = activeCategoryIdx == 0
                    val catHint = if (atFirst) "At first channel" else "← prev"
                    StripHeader(
                        title = "Category · $stripCategory",
                        meta = "${activeCategoryIdx + 1} / ${categoryChannels.size} · $catHint · → next / next category · ↑ recent · ↓ all",
                        accent = accent
                    )
                    LazyRow(
                        state = categoryRowState,
                        contentPadding = PaddingValues(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(categoryChannels, key = { _, ch -> "cat_${ch.id}" }) { idx, ch ->
                            val isRunning = ch.id == currentChannel.id
                            val badge = when {
                                isRunning -> "PLAYING"
                                idx == 0 -> "FIRST"
                                idx == categoryChannels.lastIndex -> "LAST"
                                else -> null
                            }
                            StripChannelCard(
                                channel = ch,
                                isRunning = isRunning,
                                badge = badge,
                                epg = CatalogData.findEpgSnapshot(ch, epgMap),
                                accent = accent,
                                onClick = {
                                    playChannel(ch, keepStep = 3, showToastIfHidden = false, updateTapeFromJump = true)
                                }
                            )
                        }
                    }
                }

                // Step 4: All Channels Strip (ordered across every category)
                if (downStep == 4) {
                    StripHeader(
                        title = "All Channels · ${currentChannel.category}",
                        meta = "${activeAllIdx + 1} / ${orderedByCategory.size} · ← / → switch · ↑ category",
                        accent = accent
                    )
                    LazyRow(
                        state = allRowState,
                        contentPadding = PaddingValues(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(orderedByCategory, key = { _, ch -> "all_${ch.id}" }) { _, ch ->
                            val isRunning = ch.id == currentChannel.id
                            StripChannelCard(
                                channel = ch,
                                isRunning = isRunning,
                                badge = if (isRunning) "PLAYING" else ch.category,
                                epg = CatalogData.findEpgSnapshot(ch, epgMap),
                                accent = accent,
                                onClick = {
                                    playChannel(ch, keepStep = 4, showToastIfHidden = false, updateTapeFromJump = true)
                                }
                            )
                        }
                    }
                }

                // Subtle 4-step indicator bar
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val labels = listOf("Menu", "Recent", "Category", "All")
                    labels.forEachIndexed { i, label ->
                        val stepNum = i + 1
                        val active = downStep == stepNum
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    if (stepNum == 3) stripCategory = currentChannel.category.ifBlank { "General" }
                                    downStep = stepNum
                                    interactionTick++
                                }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (active) 7.dp else 5.dp)
                                    .clip(CircleShape)
                                    .background(if (active) accent else Color.White.copy(alpha = 0.28f))
                            )
                            Text(
                                text = label,
                                color = if (active) Color.White else CinemaMuted,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StripHeader(
    title: String,
    meta: String,
    accent: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent)
            )
            Text(
                text = title,
                color = CinemaText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = meta,
            color = CinemaMuted,
            fontSize = 10.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StripChannelCard(
    channel: IptvChannel,
    isRunning: Boolean,
    badge: String?,
    epg: EpgSnapshot?,
    accent: Color,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isRunning) 1.07f else 0.96f,
        animationSpec = tween(durationMillis = 150),
        label = "strip_scale"
    )
    val seedColor = remember(channel.name) { Color(CatalogData.colorFor(channel.name)) }

    Column(
        modifier = Modifier
            .width(156.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (isRunning) 1f else 0.84f
            }
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Brush.radialGradient(listOf(seedColor.copy(alpha = 0.45f), Color(0xFF121218))))
                .border(
                    width = if (isRunning) 2.5.dp else 1.dp,
                    color = if (isRunning) Color.White else Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(9.dp)
                )
        ) {
            if (!channel.logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel.logoUrl,
                    contentDescription = channel.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth(0.64f)
                        .fillMaxHeight(0.60f)
                )
            } else {
                Text(
                    text = CatalogData.initialsFor(channel.name),
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            if (!badge.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isRunning) accent else Color.Black.copy(alpha = 0.78f))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badge,
                        color = Color.White,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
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
            color = if (isRunning) Color.White else CinemaText,
            fontSize = 11.sp,
            fontWeight = if (isRunning) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp, start = 2.dp, end = 2.dp)
        )
    }
}
