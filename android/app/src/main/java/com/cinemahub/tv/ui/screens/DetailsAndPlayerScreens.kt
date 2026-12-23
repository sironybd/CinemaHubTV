package com.cinemahub.tv.ui.screens

import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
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
import coil.request.ImageRequest
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.EpgSnapshot
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaText
import kotlinx.coroutines.delay

private const val STRIP_WINDOW_RADIUS = 16

private fun modeTitle(mode: String): String = when (mode) {
    "menu" -> "Menu"
    "recent" -> "Recent"
    "frequent" -> "Frequent"
    "favorite" -> "Favorites"
    "category" -> "Category"
    "all" -> "All"
    else -> "Off"
}

/**
 * Customizable 4-step down player controller:
 * - downStep == 0 (Full Screen):
 *     Left / Right -> switch prev/next channel across all categories (loops cleanly)
 *     Up           -> does nothing
 *     Down / OK    -> opens Step 1 (Menu only)
 * - Step 1 is ALWAYS fixed to Menu (Pause/Play, Favorite with star icon, Not Favorite with eye-off icon, Exit).
 * - Step 2 is user-configured ("recent" | "frequent" | "favorite").
 * - Step 3 is optional ("none" | "recent" | "frequent" | "favorite" | "category" | "all").
 * - Step 4 is optional ("none" | "recent" | "frequent" | "favorite" | "category" | "all").
 * - Hiding a channel ("Not Favorite") switches to the NEXT channel in the list (never jumps back to start).
 */
@OptIn(UnstableApi::class)
@Composable
fun IptvPlayerScreen(
    initialChannel: IptvChannel,
    queue: List<IptvChannel>,
    recentIds: List<String> = emptyList(),
    watchCounts: Map<String, Int> = emptyMap(),
    favoriteIds: Set<String>,
    step2Mode: String = "recent",
    step3Mode: String = "category",
    step4Mode: String = "all",
    epgMap: Map<String, List<EpgProgram>>,
    incognito: Boolean,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit,
    onChannelChanged: (IptvChannel) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var currentChannel by remember(initialChannel.id) { mutableStateOf(initialChannel) }
    var downStep by remember { mutableIntStateOf(0) } // 0=hidden, 1=menu, 2..4=configured strips
    var stripCategory by remember(initialChannel.id) { mutableStateOf(initialChannel.category.ifBlank { "General" }) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var zapToastVisible by remember { mutableStateOf(false) }
    var zapToastTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var playerError by remember { mutableStateOf<String?>(null) }

    val rootFocus = remember { FocusRequester() }
    val firstControlFocus = remember { FocusRequester() }
    val stripRowState = rememberLazyListState()

    val accent = if (incognito) IncognitoAccent else CinemaRed
    val epg = CatalogData.findEpgSnapshot(currentChannel, epgMap)
    val isFav = favoriteIds.contains(currentChannel.id)

    val enabledSteps = remember(step3Mode, step4Mode) {
        buildList {
            add(1)
            add(2)
            if (step3Mode != "none") add(3)
            if (step4Mode != "none") add(4)
        }
    }

    fun modeForStep(step: Int): String = when (step) {
        1 -> "menu"
        2 -> step2Mode
        3 -> step3Mode
        4 -> step4Mode
        else -> "none"
    }

    val activeMode = modeForStep(downStep)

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
    val orderedByCategory = remember(groupedByCategory) { groupedByCategory.values.flatten() }
    val channelById = remember(orderedByCategory) { orderedByCategory.associateBy { it.id } }

    // Session tape for "recent" mode: [left/older] -> [RUNNING] -> [next recent / upcoming]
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

    val recentStripChannels = remember(sessionTape, channelById) {
        sessionTape.mapNotNull { channelById[it] }
    }
    val activeRecentIdx = remember(recentStripChannels, currentChannel.id, sessionIdx) {
        val idx = recentStripChannels.indexOfFirst { it.id == currentChannel.id }
        if (idx >= 0) idx else sessionIdx.coerceIn(0, (recentStripChannels.size - 1).coerceAtLeast(0))
    }

    // Stable base lists (do NOT depend on currentChannel so switching never reshuffles or stalls)
    val frequentBaseChannels = remember(orderedByCategory, watchCounts, channelById) {
        watchCounts.entries
            .filter { it.value > 0 && channelById.containsKey(it.key) }
            .sortedByDescending { it.value }
            .mapNotNull { channelById[it.key] }
    }
    val frequentStripChannels = remember(frequentBaseChannels, currentChannel.id) {
        if (frequentBaseChannels.any { it.id == currentChannel.id }) frequentBaseChannels
        else buildList(frequentBaseChannels.size + 1) {
            add(currentChannel)
            addAll(frequentBaseChannels)
        }
    }

    val favoriteBaseChannels = remember(orderedByCategory, favoriteIds) {
        orderedByCategory.filter { favoriteIds.contains(it.id) }
    }
    val favoriteStripChannels = remember(favoriteBaseChannels, currentChannel.id) {
        if (favoriteBaseChannels.any { it.id == currentChannel.id }) favoriteBaseChannels
        else buildList(favoriteBaseChannels.size + 1) {
            add(currentChannel)
            addAll(favoriteBaseChannels)
        }
    }

    val categoryChannels = remember(groupedByCategory, stripCategory) {
        groupedByCategory[stripCategory] ?: listOf(currentChannel)
    }

    val activeStripChannels = when (activeMode) {
        "recent" -> recentStripChannels
        "frequent" -> frequentStripChannels
        "favorite" -> favoriteStripChannels
        "category" -> categoryChannels
        "all" -> orderedByCategory
        else -> emptyList()
    }

    val activeStripIdx = remember(activeStripChannels, currentChannel.id, activeMode, activeRecentIdx) {
        if (activeMode == "recent") activeRecentIdx
        else activeStripChannels.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
    }

    // Centered sliding window (max 33 rendered cards) so Favorites & All Channels open instantaneously
    val windowSize = STRIP_WINDOW_RADIUS * 2 + 1
    val windowStart = remember(activeStripChannels.size, activeStripIdx, activeMode) {
        val total = activeStripChannels.size
        if (total <= windowSize) 0
        else (activeStripIdx - STRIP_WINDOW_RADIUS).coerceIn(0, total - windowSize)
    }
    val windowEnd = remember(activeStripChannels.size, windowStart) {
        (windowStart + windowSize).coerceAtMost(activeStripChannels.size)
    }
    val windowedStripChannels = remember(activeStripChannels, windowStart, windowEnd) {
        if (activeStripChannels.isEmpty()) emptyList()
        else activeStripChannels.subList(windowStart, windowEnd)
    }
    val localActiveIdx = (activeStripIdx - windowStart).coerceAtLeast(0)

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
        if (modeForStep(keepStep) != "category") {
            stripCategory = channel.category.ifBlank { "General" }
        }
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

    fun stepInActiveStrip(delta: Int) {
        when (activeMode) {
            "recent" -> {
                if (recentStripChannels.isEmpty()) return
                val targetIdx = activeRecentIdx + delta
                if (targetIdx !in recentStripChannels.indices) return
                sessionIdx = targetIdx
                playChannel(recentStripChannels[targetIdx], keepStep = downStep, showToastIfHidden = false, updateTapeFromJump = false)
            }
            "category" -> {
                if (categoryChannels.isEmpty()) return
                if (delta < 0) {
                    // Stop cleanly at FIRST channel of the current category
                    if (activeStripIdx <= 0) return
                    playChannel(categoryChannels[activeStripIdx - 1], keepStep = downStep, showToastIfHidden = false, updateTapeFromJump = true)
                } else {
                    val targetIdx = activeStripIdx + 1
                    if (targetIdx <= categoryChannels.lastIndex) {
                        playChannel(categoryChannels[targetIdx], keepStep = downStep, showToastIfHidden = false, updateTapeFromJump = true)
                    } else if (categoryNames.size > 1) {
                        // Continue seamlessly to NEXT category
                        val catPos = categoryNames.indexOf(stripCategory).coerceAtLeast(0)
                        val nextCat = categoryNames[(catPos + 1) % categoryNames.size]
                        val nextTarget = groupedByCategory[nextCat]?.firstOrNull() ?: return
                        stripCategory = nextCat
                        playChannel(nextTarget, keepStep = downStep, showToastIfHidden = false, updateTapeFromJump = true)
                    }
                }
            }
            "frequent", "favorite", "all" -> {
                if (activeStripChannels.size <= 1) return
                val nextIdx = (activeStripIdx + delta + activeStripChannels.size) % activeStripChannels.size
                val target = activeStripChannels.getOrNull(nextIdx) ?: return
                if (target.id != currentChannel.id) {
                    playChannel(target, keepStep = downStep, showToastIfHidden = false, updateTapeFromJump = true)
                }
            }
        }
    }

    fun hideCurrentAndGoNext() {
        val hiddenId = currentChannel.id
        val curIdx = orderedByCategory.indexOfFirst { it.id == hiddenId }
        val nextCandidate = if (curIdx >= 0 && orderedByCategory.size > 1) {
            // Walk forward from current position to pick the NEXT visible channel (never restart at index 0)
            var found: IptvChannel? = null
            for (offset in 1 until orderedByCategory.size) {
                val c = orderedByCategory[(curIdx + offset) % orderedByCategory.size]
                if (c.id != hiddenId) {
                    found = c
                    break
                }
            }
            found
        } else {
            orderedByCategory.firstOrNull { it.id != hiddenId }
        }
        onHideChannel(hiddenId)
        if (nextCandidate != null) {
            playChannel(nextCandidate, keepStep = 0, showToastIfHidden = true, updateTapeFromJump = true)
        } else {
            onClose()
        }
    }

    LaunchedEffect(initialChannel.id) {
        playChannel(initialChannel, keepStep = 0, showToastIfHidden = true, updateTapeFromJump = false)
    }

    // Focus management: Menu (Step 1) focuses Pause/Play button; Fullscreen (0) & Strips (2..4) focus root for instant D-pad control
    LaunchedEffect(downStep) {
        delay(50)
        if (downStep == 1) {
            runCatching { firstControlFocus.requestFocus() }
        } else {
            runCatching { rootFocus.requestFocus() }
        }
    }

    // Snap instantly when opening a strip or switching modes; gently glide only on single-step moves
    var prevScrollMode by remember { mutableStateOf("") }
    var prevScrollGlobalIdx by remember { mutableIntStateOf(-1) }
    LaunchedEffect(downStep, activeMode, stripCategory, activeStripIdx, localActiveIdx) {
        if (downStep >= 2 && windowedStripChannels.isNotEmpty()) {
            val scrollTarget = (localActiveIdx - 2).coerceIn(0, windowedStripChannels.lastIndex)
            val modeChanged = prevScrollMode != activeMode
            val jumpDistance = if (prevScrollGlobalIdx < 0) 999 else kotlin.math.abs(activeStripIdx - prevScrollGlobalIdx)
            runCatching {
                if (modeChanged || jumpDistance > 2) {
                    stripRowState.scrollToItem(scrollTarget)
                } else {
                    stripRowState.animateScrollToItem(scrollTarget)
                }
            }
            prevScrollMode = activeMode
            prevScrollGlobalIdx = activeStripIdx
        } else if (downStep < 2) {
            prevScrollMode = ""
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
                            0 -> true // Up does nothing in full screen
                            1 -> {
                                downStep = 0
                                true
                            }
                            else -> {
                                val pos = enabledSteps.indexOf(downStep)
                                downStep = if (pos > 0) enabledSteps[pos - 1] else 0
                                true
                            }
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        zapToastVisible = false
                        if (downStep == 0) {
                            downStep = 1
                        } else {
                            val pos = enabledSteps.indexOf(downStep)
                            if (pos >= 0 && pos < enabledSteps.lastIndex) {
                                val nextStep = enabledSteps[pos + 1]
                                if (modeForStep(nextStep) == "category") {
                                    stripCategory = currentChannel.category.ifBlank { "General" }
                                }
                                downStep = nextStep
                            }
                        }
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        when (downStep) {
                            0 -> {
                                zapAll(-1, keepStep = 0, showToast = true)
                                true
                            }
                            1 -> false // Navigate Menu buttons
                            else -> {
                                stepInActiveStrip(-1)
                                true
                            }
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        when (downStep) {
                            0 -> {
                                zapAll(1, keepStep = 0, showToast = true)
                                true
                            }
                            1 -> false // Navigate Menu buttons
                            else -> {
                                stepInActiveStrip(1)
                                true
                            }
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        when (downStep) {
                            0 -> {
                                zapToastVisible = false
                                downStep = 1
                                true
                            }
                            1 -> false // Click focused Menu button
                            else -> {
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

        // Minimal corner channel toast when zapping in full screen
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

        // Stepped Bottom Overlay
        AnimatedVisibility(
            visible = downStep > 0,
            enter = slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it / 2 } + fadeIn(tween(180, easing = FastOutSlowInEasing)),
            exit = slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { it / 2 } + fadeOut(tween(150, easing = FastOutSlowInEasing)),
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
                // Step 1: Fixed Menu Bar with Favorite (star icon) & Not Favorite (eye-off icon)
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
                                    else " · Up: hide · Down: ${modeTitle(modeForStep(2))}",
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
                                label = if (isFav) "Favorited" else "Favorite",
                                primary = isFav,
                                accent = Color(0xFFD97706),
                                iconTint = if (isFav) Color(0xFFFDE68A) else Color.White,
                                leadingIcon = { tint -> StarVectorIcon(filled = isFav, color = tint) },
                                onClick = {
                                    onToggleFavorite(currentChannel.id)
                                    interactionTick++
                                }
                            )
                            TvActionButton(
                                label = "Not Favorite",
                                leadingIcon = { tint -> EyeOffVectorIcon(color = tint) },
                                onClick = { hideCurrentAndGoNext() }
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

                // Steps 2, 3, 4: Dynamic Horizontal Channel Strip based on user's Settings choice
                if (downStep >= 2 && activeMode != "none") {
                    val headerTitle = when (activeMode) {
                        "recent" -> "Recent Channels"
                        "frequent" -> "Most Frequently Watched"
                        "favorite" -> "Favorite Channels"
                        "category" -> "Category · $stripCategory"
                        "all" -> "All Channels · ${currentChannel.category}"
                        else -> ""
                    }
                    val hintMeta = when (activeMode) {
                        "recent" -> "${activeStripIdx + 1}/${activeStripChannels.size} · ← prev · → next"
                        "category" -> "${activeStripIdx + 1}/${activeStripChannels.size} · ${if (activeStripIdx == 0) "At first" else "← prev"} · → next / next cat"
                        else -> "${activeStripIdx + 1}/${activeStripChannels.size} · ← / → switch"
                    }
                    StripHeader(title = headerTitle, meta = hintMeta, accent = accent)

                    LazyRow(
                        state = stripRowState,
                        contentPadding = PaddingValues(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(windowedStripChannels, key = { _, ch -> "${activeMode}_${ch.id}" }) { localIdx, ch ->
                            val globalIdx = windowStart + localIdx
                            val isRunning = ch.id == currentChannel.id
                            val badge = when (activeMode) {
                                "recent" -> if (isRunning) "PLAYING" else if (globalIdx < activeStripIdx) "LEFT" else "NEXT"
                                "frequent" -> {
                                    val cnt = watchCounts[ch.id] ?: 0
                                    if (isRunning) "PLAYING" else if (cnt > 0) "${cnt}x" else null
                                }
                                "favorite" -> if (isRunning) "PLAYING" else if (favoriteIds.contains(ch.id)) "★ FAV" else null
                                "category" -> when {
                                    isRunning -> "PLAYING"
                                    globalIdx == 0 -> "FIRST"
                                    globalIdx == activeStripChannels.lastIndex -> "LAST"
                                    else -> null
                                }
                                "all" -> if (isRunning) "PLAYING" else ch.category
                                else -> null
                            }
                            val chEpg = remember(ch.id, epgMap) { CatalogData.findEpgSnapshot(ch, epgMap) }
                            StripChannelCard(
                                channel = ch,
                                isRunning = isRunning,
                                badge = badge,
                                epg = chEpg,
                                accent = accent,
                                onClick = {
                                    if (activeMode == "recent") {
                                        sessionIdx = globalIdx
                                        playChannel(ch, keepStep = downStep, showToastIfHidden = false, updateTapeFromJump = false)
                                    } else {
                                        playChannel(ch, keepStep = downStep, showToastIfHidden = false, updateTapeFromJump = true)
                                    }
                                }
                            )
                        }
                    }
                }

                // Dynamic step indicator bar showing only enabled steps
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    enabledSteps.forEach { stepNum ->
                        val active = downStep == stepNum
                        val label = modeTitle(modeForStep(stepNum))
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .clickable {
                                    if (modeForStep(stepNum) == "category") {
                                        stripCategory = currentChannel.category.ifBlank { "General" }
                                    }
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
    val context = LocalContext.current
    val scale by animateFloatAsState(
        targetValue = if (isRunning) 1.04f else 0.97f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "strip_scale"
    )
    val seedColor = remember(channel.name) { Color(CatalogData.colorFor(channel.name)) }
    val logoRequest = remember(channel.logoUrl) {
        channel.logoUrl?.takeIf { it.isNotBlank() }?.let { url ->
            ImageRequest.Builder(context)
                .data(url)
                .size(160, 90)
                .crossfade(false)
                .build()
        }
    }

    Column(
        modifier = Modifier
            .width(156.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (isRunning) 1f else 0.86f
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
            if (logoRequest != null) {
                AsyncImage(
                    model = logoRequest,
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
