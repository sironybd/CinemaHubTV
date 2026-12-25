package com.cinemahub.tv.ui.screens

import android.app.ActivityManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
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
import java.nio.ByteBuffer

private const val STRIP_WINDOW_RADIUS = 16

private const val MAX_AUDIO_DELAY_RING_BYTES = 1_536_000 // ~1.5 MB hard cap for low-RAM TV boxes

private fun canSafelyPreload(context: Context): Boolean = runCatching {
    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
    val memInfo = ActivityManager.MemoryInfo()
    am.getMemoryInfo(memInfo)
    if (memInfo.lowMemory) return false
    val availMb = memInfo.availMem / (1024L * 1024L)
    val runtime = Runtime.getRuntime()
    val freeHeapMb = (runtime.maxMemory() - (runtime.totalMemory() - runtime.freeMemory())) / (1024L * 1024L)
    availMb >= 180L && freeHeapMb >= 40L
}.getOrDefault(false)

@OptIn(UnstableApi::class)
private class ChannelAudioDelayProcessor : BaseAudioProcessor() {
    @Volatile
    private var delayMs: Int = 0
    private var sampleRate: Int = 0
    private var bytesPerFrame: Int = 0
    private var ring: ByteArray = ByteArray(0)
    private var writePos: Int = 0

    fun setDelayMs(ms: Int) {
        delayMs = ms.coerceIn(0, 2000)
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        // Safely bypass non-PCM-16BIT or unusual formats instead of throwing UnhandledAudioFormatException
        if (
            inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount !in 1..8 ||
            inputAudioFormat.sampleRate !in 8000..192000
        ) {
            sampleRate = 0
            bytesPerFrame = 0
            ring = ByteArray(0)
            writePos = 0
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val frameBytes = inputAudioFormat.bytesPerFrame.takeIf { it in 1..64 } ?: (inputAudioFormat.channelCount * 2)
        if (frameBytes !in 1..64) {
            sampleRate = 0
            bytesPerFrame = 0
            ring = ByteArray(0)
            writePos = 0
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate
        bytesPerFrame = frameBytes
        ring = ByteArray(0)
        writePos = 0
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val activeDelayMs = delayMs
        val curSampleRate = sampleRate
        val curFrameBytes = bytesPerFrame
        if (activeDelayMs <= 0 || curSampleRate <= 0 || curFrameBytes <= 0) {
            if (ring.isNotEmpty()) {
                ring = ByteArray(0)
                writePos = 0
            }
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        try {
            val targetFrames = ((curSampleRate.toLong() * activeDelayMs.toLong()) / 1000L).coerceAtLeast(1L)
            val rawBytes = (targetFrames * curFrameBytes.toLong()).coerceIn(
                curFrameBytes.toLong(),
                MAX_AUDIO_DELAY_RING_BYTES.toLong()
            ).toInt()
            val targetBytes = (rawBytes / curFrameBytes) * curFrameBytes
            if (targetBytes < curFrameBytes) {
                val out = replaceOutputBuffer(remaining)
                out.put(inputBuffer)
                out.flip()
                return
            }

            if (ring.size != targetBytes) {
                val next = ByteArray(targetBytes)
                if (ring.isNotEmpty() && writePos in 0 until ring.size) {
                    val keep = minOf(ring.size, targetBytes)
                    val alignedKeep = (keep / curFrameBytes) * curFrameBytes
                    if (alignedKeep > 0) {
                        val skip = ring.size - alignedKeep
                        val src = (writePos + skip) % ring.size
                        val firstPart = minOf(alignedKeep, ring.size - src)
                        val dstStart = targetBytes - alignedKeep
                        System.arraycopy(ring, src, next, dstStart, firstPart)
                        if (alignedKeep > firstPart) {
                            System.arraycopy(ring, 0, next, dstStart + firstPart, alignedKeep - firstPart)
                        }
                    }
                }
                ring = next
                writePos = 0
            }

            val out = replaceOutputBuffer(remaining)
            val ringSize = ring.size
            if (ringSize <= 0) {
                out.put(inputBuffer)
                out.flip()
                return
            }
            if (writePos !in 0 until ringSize) writePos = 0

            var left = remaining
            while (left > 0) {
                val space = ringSize - writePos
                val chunk = minOf(left, space)
                out.put(ring, writePos, chunk)
                inputBuffer.get(ring, writePos, chunk)
                writePos += chunk
                if (writePos >= ringSize) writePos = 0
                left -= chunk
            }
            out.flip()
        } catch (_: Throwable) {
            // Fall back to direct passthrough on OOM or any buffer error so playback never crashes
            ring = ByteArray(0)
            writePos = 0
            if (inputBuffer.hasRemaining()) {
                val out = replaceOutputBuffer(inputBuffer.remaining())
                out.put(inputBuffer)
                out.flip()
            }
        }
    }

    override fun onFlush() {
        if (ring.isNotEmpty()) ring.fill(0)
        writePos = 0
    }

    override fun onReset() {
        ring = ByteArray(0)
        writePos = 0
        sampleRate = 0
        bytesPerFrame = 0
    }
}

private class PlayerHolder {
    var active: ExoPlayer? = null
    var activeAudioDelay: ChannelAudioDelayProcessor? = null
    var preload: ExoPlayer? = null
    var preloadAudioDelay: ChannelAudioDelayProcessor? = null
    var preloadListener: Player.Listener? = null
    var playerView: PlayerView? = null
    var token: Int = 0
}

private val VALID_REQUIRED_STEP_MODES = setOf("recent", "frequent", "favorite", "category", "all")
private val VALID_OPTIONAL_STEP_MODES = setOf("none", "recent", "frequent", "favorite", "category", "all")

private fun sanitizeRequiredStepMode(mode: String, fallback: String): String =
    if (mode in VALID_REQUIRED_STEP_MODES) mode else fallback

private fun sanitizeOptionalStepMode(mode: String, fallback: String): String =
    if (mode in VALID_OPTIONAL_STEP_MODES) mode else fallback

private fun computeEnabledStepNumbers(step3Mode: String, step4Mode: String): IntArray {
    val has3 = step3Mode != "none"
    val has4 = step4Mode != "none"
    return when {
        has3 && has4 -> intArrayOf(1, 2, 3, 4)
        has3 -> intArrayOf(1, 2, 3)
        has4 -> intArrayOf(1, 2, 4)
        else -> intArrayOf(1, 2)
    }
}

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
 * Customizable 4-step down player controller with seamless background channel preloading
 * and automatic 3-second skip countdown on broken streams:
 * - While Channel A keeps playing, switching to Channel X preloads X silently first and
 *   shows a loading circle on the right side (moving right/next) or left side (moving left/prev).
 * - If a stream fails to play, a 3-second countdown automatically advances to the next channel
 *   with a Cancel button so the user can stay and retry.
 */
@OptIn(UnstableApi::class)
@Composable
fun IptvPlayerScreen(
    initialChannel: IptvChannel,
    queue: List<IptvChannel>,
    brandGroups: List<CatalogData.BrandGroup> = emptyList(),
    recentIds: List<String> = emptyList(),
    watchCounts: Map<String, Int> = emptyMap(),
    favoriteIds: Set<String>,
    step2Mode: String = "recent",
    step3Mode: String = "category",
    step4Mode: String = "all",
    controlsTimeoutSeconds: Int = 10,
    errorSkipSeconds: Int = 3,
    showSkipNowButton: Boolean = true,
    showStayHereButton: Boolean = true,
    epgMap: Map<String, List<EpgProgram>>,
    syncOffsets: Map<String, Int> = emptyMap(),
    onSetSyncOffset: (String, Int) -> Unit = { _, _ -> },
    incognito: Boolean,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit,
    onChannelChanged: (IptvChannel) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var currentChannel by remember(initialChannel.id) { mutableStateOf(initialChannel) }
    var downStep by remember { mutableIntStateOf(0) } // 0=hidden, 1=menu, 2..4=configured strips
    var syncPanelOpen by remember { mutableStateOf(false) }
    var syncStatusMsg by remember { mutableStateOf<String?>(null) }
    var syncStatusTick by remember { mutableIntStateOf(0) }
    var stripCategory by remember(initialChannel.id) { mutableStateOf(initialChannel.category.trim().ifBlank { "Other" }) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var zapToastVisible by remember { mutableStateOf(false) }
    var zapToastTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var hasRenderedOnce by remember { mutableStateOf(false) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var errorSkipCountdown by remember { mutableStateOf<Int?>(null) }
    var autoSkipCancelled by remember { mutableStateOf(false) }
    var lastSwitchDir by remember { mutableIntStateOf(1) }

    // Background preload state (Channel A stays visible while Channel X loads)
    var pendingChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var pendingDirection by remember { mutableIntStateOf(1) } // -1=left, +1=right
    var pendingError by remember { mutableStateOf<String?>(null) }
    var pendingCountdown by remember { mutableIntStateOf(0) }
    var pendingHasCountdown by remember { mutableStateOf(false) }
    var pendingKeepStep by remember { mutableIntStateOf(0) }
    var pendingShowToast by remember { mutableStateOf(false) }
    var pendingUpdateTape by remember { mutableStateOf(true) }
    var pendingTokenState by remember { mutableIntStateOf(0) }
    var pendingSourceMode by remember { mutableStateOf("all") }
    var pendingSourceCategory by remember(initialChannel.id) { mutableStateOf(initialChannel.category.trim().ifBlank { "Other" }) }

    // Tracks which list (recent/frequent/favorite/category/all) triggered the current or last switch
    var lastSourceMode by remember { mutableStateOf("all") }
    var lastSourceCategory by remember(initialChannel.id) { mutableStateOf(initialChannel.category.trim().ifBlank { "Other" }) }
    var lastSourceStep by remember { mutableIntStateOf(0) }

    val rootFocus = remember { FocusRequester() }
    val firstControlFocus = remember { FocusRequester() }
    val syncAutoFocus = remember { FocusRequester() }
    val stripRowState = rememberLazyListState()

    val accent = if (incognito) IncognitoAccent else CinemaRed
    val epg = CatalogData.findEpgSnapshot(currentChannel, epgMap)
    val isFav = favoriteIds.contains(currentChannel.id)
    val currentSyncMs = (syncOffsets[currentChannel.id] ?: 0).coerceIn(-2000, 2000)

    fun showSyncToast(msg: String) {
        syncStatusMsg = msg
        syncStatusTick++
    }

    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    fun createExoPlayer(audioDelayProcessor: ChannelAudioDelayProcessor): ExoPlayer? {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                4_000,   // minBufferMs
                15_000,  // maxBufferMs (much leaner than default 50s for TV boxes)
                1_500,   // bufferForPlaybackMs
                2_500    // bufferForPlaybackAfterRebufferMs
            )
            .setTargetBufferBytes(12 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        return runCatching {
            val renderersFactory = object : DefaultRenderersFactory(context) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean
                ): AudioSink? {
                    return try {
                        DefaultAudioSink.Builder(context)
                            .setEnableFloatOutput(enableFloatOutput)
                            .setAudioProcessors(arrayOf<AudioProcessor>(audioDelayProcessor))
                            .build()
                    } catch (_: Throwable) {
                        super.buildAudioSink(context, enableFloatOutput, enableAudioTrackPlaybackParams)
                    }
                }
            }.setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                .setEnableDecoderFallback(true)

            ExoPlayer.Builder(context, renderersFactory)
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .build()
        }.recoverCatching {
            // Secondary fallback with default ExoPlayer renderers if custom sink fails on vendor TV firmware
            ExoPlayer.Builder(context)
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttributes, true)
                .setHandleAudioBecomingNoisy(true)
                .build()
        }.getOrNull()
    }

    fun buildMediaSource(channel: IptvChannel): MediaSource? = runCatching {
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
        DefaultMediaSourceFactory(httpFactory).createMediaSource(MediaItem.fromUri(channel.streamUrl))
    }.getOrNull()

    fun releasePlayerSafely(player: ExoPlayer?, listener: Player.Listener? = null) {
        if (player == null) return
        if (listener != null) runCatching { player.removeListener(listener) }
        runCatching { player.stop() }
        runCatching { player.clearMediaItems() }
        runCatching { player.release() }
    }

    val playerHolder = remember { PlayerHolder() }
    var activePlayer by remember {
        val initProcessor = ChannelAudioDelayProcessor().apply {
            setDelayMs((syncOffsets[initialChannel.id] ?: 0).coerceIn(0, 2000))
        }
        val created = createExoPlayer(initProcessor)?.apply {
            playWhenReady = true
        }
        playerHolder.active = created
        playerHolder.activeAudioDelay = if (created != null) initProcessor else null
        mutableStateOf<ExoPlayer?>(created)
    }

    fun releasePreloadPlayer() {
        playerHolder.token++
        val p = playerHolder.preload
        val l = playerHolder.preloadListener
        playerHolder.preload = null
        playerHolder.preloadAudioDelay = null
        playerHolder.preloadListener = null
        releasePlayerSafely(p, l)
    }

    fun clearPendingSwitch() {
        releasePreloadPlayer()
        pendingChannel = null
        pendingError = null
        pendingHasCountdown = false
        pendingCountdown = 0
    }

    val safeStep2Mode = sanitizeRequiredStepMode(step2Mode, "recent")
    val safeStep3Mode = sanitizeOptionalStepMode(step3Mode, "category")
    val safeStep4Mode = sanitizeOptionalStepMode(step4Mode, "all")
    val currentStep2Mode by rememberUpdatedState(safeStep2Mode)
    val currentStep3Mode by rememberUpdatedState(safeStep3Mode)
    val currentStep4Mode by rememberUpdatedState(safeStep4Mode)

    fun modeForStep(step: Int): String = when (step) {
        1 -> "menu"
        2 -> currentStep2Mode
        3 -> currentStep3Mode
        4 -> currentStep4Mode
        else -> "none"
    }

    val activeMode = modeForStep(downStep)

    val (orderedDisplayCats, displayCategoryMap, brandByChannelId) = remember(queue, brandGroups) {
        CatalogData.buildDisplayCategories(queue, brandGroups)
    }

    // Group queue contiguously by effective category (enabled Brand Groups + categories >10 channels, else "Other")
    val groupedByCategory = remember(queue, orderedDisplayCats, displayCategoryMap, brandByChannelId) {
        val map = LinkedHashMap<String, MutableList<IptvChannel>>()
        for (cat in orderedDisplayCats) map[cat] = mutableListOf()
        for (ch in queue) {
            val cat = CatalogData.effectiveCategory(ch, displayCategoryMap, brandByChannelId)
            map.getOrPut(cat) { mutableListOf() }.add(ch)
        }
        map.filterValues { it.isNotEmpty() }.toMap(LinkedHashMap())
    }
    val categoryNames = remember(groupedByCategory) { groupedByCategory.keys.toList() }
    val orderedByCategory = remember(groupedByCategory) { groupedByCategory.values.flatten() }
    val channelById = remember(orderedByCategory) { orderedByCategory.associateBy { it.id } }
    val currentEffectiveCategory = CatalogData.effectiveCategory(currentChannel, displayCategoryMap, brandByChannelId)
    val currentCategoryChannels = groupedByCategory[currentEffectiveCategory].orEmpty()
    val inCategoryIdx = currentCategoryChannels.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)

    // Session tape for "recent" mode: strictly capped to 10 recently watched channels (no full-catalog padding)
    var sessionTape by remember(initialChannel.id) {
        val ordered = LinkedHashSet<String>()
        ordered.add(initialChannel.id)
        for (id in recentIds) {
            if (ordered.size >= CatalogData.MAX_RECENT_DISPLAY) break
            if (channelById.containsKey(id)) ordered.add(id)
        }
        mutableStateOf(ordered.toList())
    }
    var sessionIdx by remember(initialChannel.id) { mutableIntStateOf(0) }

    val recentStripChannels = remember(sessionTape, channelById) {
        sessionTape.mapNotNull { channelById[it] }.take(CatalogData.MAX_RECENT_DISPLAY)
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
        else listOf(currentChannel) + frequentBaseChannels
    }

    val favoriteBaseChannels = remember(orderedByCategory, favoriteIds) {
        orderedByCategory.filter { favoriteIds.contains(it.id) }
    }
    val favoriteStripChannels = remember(favoriteBaseChannels, currentChannel.id) {
        if (favoriteBaseChannels.any { it.id == currentChannel.id }) favoriteBaseChannels
        else listOf(currentChannel) + favoriteBaseChannels
    }

    val categoryChannels = remember(groupedByCategory, stripCategory) {
        groupedByCategory[stripCategory] ?: listOf(currentChannel)
    }

    val activeStripChannels = when (activeMode) {
        "recent" -> if (recentStripChannels.isNotEmpty()) recentStripChannels else listOf(currentChannel)
        "frequent" -> if (frequentStripChannels.isNotEmpty()) frequentStripChannels else listOf(currentChannel)
        "favorite" -> if (favoriteStripChannels.isNotEmpty()) favoriteStripChannels else listOf(currentChannel)
        "category" -> if (categoryChannels.isNotEmpty()) categoryChannels else listOf(currentChannel)
        "all" -> if (orderedByCategory.isNotEmpty()) orderedByCategory else listOf(currentChannel)
        else -> emptyList()
    }

    val activeStripIdx = remember(activeStripChannels, currentChannel.id, activeMode, activeRecentIdx) {
        if (activeMode == "recent") activeRecentIdx.coerceIn(0, (activeStripChannels.size - 1).coerceAtLeast(0))
        else activeStripChannels.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
    }

    // Centered sliding window (max 33 rendered cards) computed atomically so mode changes can never throw
    val windowSize = STRIP_WINDOW_RADIUS * 2 + 1
    val (windowStart, windowedStripChannels) = remember(activeStripChannels, activeStripIdx, activeMode) {
        val total = activeStripChannels.size
        if (total == 0) {
            0 to emptyList()
        } else if (total <= windowSize) {
            0 to activeStripChannels
        } else {
            val safeIdx = activeStripIdx.coerceIn(0, total - 1)
            val start = (safeIdx - STRIP_WINDOW_RADIUS).coerceIn(0, total - windowSize)
            val end = (start + windowSize).coerceAtMost(total)
            start to activeStripChannels.subList(start, end)
        }
    }
    val localActiveIdx = (activeStripIdx - windowStart).coerceIn(0, (windowedStripChannels.size - 1).coerceAtLeast(0))

    val activeAllIdx = remember(orderedByCategory, currentChannel.id) {
        orderedByCategory.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
    }

    fun listLabelFor(mode: String, catName: String): String = when (mode) {
        "recent" -> "Recent"
        "frequent" -> "Frequent"
        "favorite" -> "Favorites"
        "category" -> catName.ifBlank { "Category" }
        else -> "All"
    }

    fun resolveErrorContext(): Triple<String, String, Int> {
        return if (downStep >= 2 && activeMode != "none") {
            Triple(activeMode, stripCategory, downStep)
        } else {
            Triple(lastSourceMode, lastSourceCategory, lastSourceStep)
        }
    }

    fun getNextInMode(
        from: IptvChannel,
        dir: Int,
        mode: String,
        catName: String
    ): Triple<IptvChannel, String, Boolean>? {
        val step = if (dir < 0) -1 else 1
        return when (mode) {
            "recent" -> {
                if (recentStripChannels.size <= 1) return null
                val idx = recentStripChannels.indexOfFirst { it.id == from.id }
                val base = if (idx >= 0) idx else activeRecentIdx
                val nextIdx = (base + step + recentStripChannels.size) % recentStripChannels.size
                val target = recentStripChannels.getOrNull(nextIdx) ?: return null
                Triple(target, catName, true)
            }
            "frequent" -> {
                if (frequentStripChannels.size <= 1) return null
                val idx = frequentStripChannels.indexOfFirst { it.id == from.id }
                val base = if (idx >= 0) idx else 0
                val nextIdx = (base + step + frequentStripChannels.size) % frequentStripChannels.size
                val target = frequentStripChannels.getOrNull(nextIdx) ?: return null
                Triple(target, catName, false)
            }
            "favorite" -> {
                if (favoriteStripChannels.size <= 1) return null
                val idx = favoriteStripChannels.indexOfFirst { it.id == from.id }
                val base = if (idx >= 0) idx else 0
                val nextIdx = (base + step + favoriteStripChannels.size) % favoriteStripChannels.size
                val target = favoriteStripChannels.getOrNull(nextIdx) ?: return null
                Triple(target, catName, false)
            }
            "category" -> {
                val catList = groupedByCategory[catName].orEmpty()
                if (catList.isNotEmpty()) {
                    val idx = catList.indexOfFirst { it.id == from.id }
                    if (idx >= 0) {
                        val nextIdx = idx + step
                        if (nextIdx in catList.indices) {
                            return Triple(catList[nextIdx], catName, false)
                        }
                        if (categoryNames.size > 1) {
                            val catPos = categoryNames.indexOf(catName).coerceAtLeast(0)
                            val nextCat = categoryNames[(catPos + step + categoryNames.size) % categoryNames.size]
                            val nextCatList = groupedByCategory[nextCat].orEmpty()
                            val target = if (step > 0) nextCatList.firstOrNull() else nextCatList.lastOrNull()
                            if (target != null) return Triple(target, nextCat, false)
                        }
                        if (catList.size > 1) {
                            val wrapped = (idx + step + catList.size) % catList.size
                            return Triple(catList[wrapped], catName, false)
                        }
                        return null
                    }
                }
                if (orderedByCategory.size <= 1) return null
                val idx = orderedByCategory.indexOfFirst { it.id == from.id }
                val base = if (idx >= 0) idx else activeAllIdx
                val nextIdx = (base + step + orderedByCategory.size) % orderedByCategory.size
                val target = orderedByCategory.getOrNull(nextIdx) ?: return null
                Triple(target, CatalogData.effectiveCategory(target, displayCategoryMap, brandByChannelId), false)
            }
            else -> {
                if (orderedByCategory.size <= 1) return null
                val idx = orderedByCategory.indexOfFirst { it.id == from.id }
                val base = if (idx >= 0) idx else activeAllIdx
                val nextIdx = (base + step + orderedByCategory.size) % orderedByCategory.size
                val target = orderedByCategory.getOrNull(nextIdx) ?: return null
                Triple(target, CatalogData.effectiveCategory(target, displayCategoryMap, brandByChannelId), false)
            }
        }
    }

    val errorCtx = resolveErrorContext()
    val errorListLabel = listLabelFor(errorCtx.first, errorCtx.second)
    val errorSkipTarget = remember(
        errorCtx,
        currentChannel.id,
        lastSwitchDir,
        recentStripChannels,
        frequentStripChannels,
        favoriteStripChannels,
        groupedByCategory,
        categoryNames,
        orderedByCategory
    ) {
        getNextInMode(currentChannel, lastSwitchDir, errorCtx.first, errorCtx.second)?.first
    }

    fun applyChannelMetadata(
        channel: IptvChannel,
        keepStep: Int,
        showToastIfHidden: Boolean,
        updateTapeFromJump: Boolean,
        sourceMode: String = lastSourceMode,
        sourceCategory: String = lastSourceCategory
    ) {
        val previousId = currentChannel.id
        currentChannel = channel
        val resolvedCat = if (sourceMode == "category" && sourceCategory.isNotBlank()) {
            sourceCategory
        } else if (modeForStep(keepStep) != "category") {
            CatalogData.effectiveCategory(channel, displayCategoryMap, brandByChannelId)
        } else {
            stripCategory
        }
        stripCategory = resolvedCat
        lastSourceMode = sourceMode
        lastSourceCategory = resolvedCat
        lastSourceStep = keepStep
        playerError = null
        errorSkipCountdown = null
        autoSkipCancelled = false
        downStep = keepStep
        onChannelChanged(channel)

        if (!updateTapeFromJump) {
            val tapeIdx = sessionTape.indexOf(channel.id)
            if (tapeIdx >= 0) sessionIdx = tapeIdx
        } else if (previousId != channel.id) {
            val curList = sessionTape.toMutableList()
            val prevPos = curList.indexOf(previousId)
            val insertAt = if (prevPos >= 0) prevPos + 1 else 0
            val existingNew = curList.indexOf(channel.id)
            var nextIdx: Int
            if (existingNew >= 0) {
                curList.removeAt(existingNew)
                val adjustedInsert = if (existingNew < insertAt) insertAt - 1 else insertAt
                nextIdx = adjustedInsert.coerceIn(0, curList.size)
                curList.add(nextIdx, channel.id)
            } else {
                nextIdx = insertAt.coerceIn(0, curList.size)
                curList.add(nextIdx, channel.id)
            }
            // Keep Recent strictly capped to 10 channels while preserving the active channel
            while (curList.size > CatalogData.MAX_RECENT_DISPLAY) {
                val removeIdx = if (nextIdx >= curList.lastIndex) 0 else curList.lastIndex
                curList.removeAt(removeIdx)
                if (removeIdx < nextIdx) nextIdx--
            }
            sessionIdx = nextIdx.coerceIn(0, curList.lastIndex)
            sessionTape = curList
        }

        if (showToastIfHidden && keepStep == 0) {
            zapToastVisible = true
            zapToastTick++
        } else if (keepStep > 0) {
            zapToastVisible = false
            interactionTick++
        }
    }

    fun playDirect(
        channel: IptvChannel,
        keepStep: Int = downStep,
        showToastIfHidden: Boolean = false,
        updateTapeFromJump: Boolean = true,
        sourceMode: String = if (keepStep >= 2 && activeMode != "none") activeMode else lastSourceMode,
        sourceCategory: String = stripCategory
    ) {
        clearPendingSwitch()
        hasRenderedOnce = false
        applyChannelMetadata(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory)
        var player = playerHolder.active ?: activePlayer
        if (player == null) {
            val freshProcessor = ChannelAudioDelayProcessor().apply {
                setDelayMs((syncOffsets[channel.id] ?: 0).coerceIn(0, 2000))
            }
            player = createExoPlayer(freshProcessor)
            if (player == null) {
                playerError = "Could not initialize video player on this TV."
                autoSkipCancelled = true
                if (downStep == 0) downStep = 1
                return
            }
            playerHolder.active = player
            playerHolder.activeAudioDelay = freshProcessor
            activePlayer = player
        } else {
            playerHolder.activeAudioDelay?.setDelayMs((syncOffsets[channel.id] ?: 0).coerceIn(0, 2000))
        }

        val source = buildMediaSource(channel)
        if (source == null) {
            playerError = "Stream link could not be opened."
            autoSkipCancelled = false
            if (downStep == 0) downStep = 1
            return
        }

        val prepared = runCatching {
            player.stop()
            player.clearMediaItems()
            player.setMediaSource(source)
            player.prepare()
            player.volume = 1f
            player.playWhenReady = true
        }
        if (prepared.isFailure) {
            playerError = "Stream could not be played."
            autoSkipCancelled = false
            if (downStep == 0) downStep = 1
        }
    }

    fun switchToChannel(
        channel: IptvChannel,
        keepStep: Int = downStep,
        showToastIfHidden: Boolean = false,
        updateTapeFromJump: Boolean = true,
        direction: Int = 1,
        sourceMode: String = if (keepStep >= 2 && activeMode != "none") activeMode else "all",
        sourceCategory: String = stripCategory
    ) {
        val dir = if (direction < 0) -1 else 1
        lastSwitchDir = dir
        errorSkipCountdown = null
        autoSkipCancelled = false

        val canPreload = playerError == null &&
            hasRenderedOnce &&
            channel.id != currentChannel.id &&
            activePlayer != null &&
            canSafelyPreload(context)
        if (!canPreload) {
            playDirect(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory)
            return
        }

        // Keep Channel A running smoothly while Channel X loads muted in a temporary standby player
        releasePreloadPlayer()
        val myToken = ++playerHolder.token
        pendingTokenState = myToken
        pendingChannel = channel
        pendingDirection = dir
        pendingError = null
        pendingHasCountdown = false
        pendingCountdown = 0
        pendingKeepStep = keepStep
        pendingShowToast = showToastIfHidden
        pendingUpdateTape = updateTapeFromJump
        pendingSourceMode = sourceMode
        pendingSourceCategory = sourceCategory
        lastSourceMode = sourceMode
        lastSourceCategory = sourceCategory
        lastSourceStep = keepStep
        if (keepStep > 0) interactionTick++

        val candidateSource = buildMediaSource(channel)
        if (candidateSource == null) {
            pendingError = "Unavailable (INVALID_URL)"
            if (errorSkipSeconds > 0) {
                pendingCountdown = errorSkipSeconds
                pendingHasCountdown = true
            }
            return
        }

        val candidateAudioDelay = ChannelAudioDelayProcessor().apply {
            setDelayMs((syncOffsets[channel.id] ?: 0).coerceIn(0, 2000))
        }
        val candidate = createExoPlayer(candidateAudioDelay)
        if (candidate == null) {
            playDirect(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory)
            return
        }

        candidate.volume = 0f
        candidate.playWhenReady = true

        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playerHolder.token != myToken) return
                if (playbackState == Player.STATE_READY) {
                    val oldActive = playerHolder.active
                    runCatching { candidate.removeListener(this) }
                    runCatching { candidate.volume = 1f }
                    playerHolder.preload = null
                    playerHolder.preloadListener = null
                    playerHolder.active = candidate
                    playerHolder.activeAudioDelay = candidateAudioDelay
                    playerHolder.preloadAudioDelay = null
                    activePlayer = candidate
                    runCatching { playerHolder.playerView?.player = candidate }
                    if (oldActive != null && oldActive !== candidate) {
                        // Release old player after surface swap and listener dispatch return to avoid native codec crashes
                        mainHandler.post { releasePlayerSafely(oldActive) }
                    }
                    hasRenderedOnce = true
                    isPlaying = true
                    pendingChannel = null
                    pendingError = null
                    pendingHasCountdown = false
                    pendingCountdown = 0
                    applyChannelMetadata(
                        channel,
                        pendingKeepStep,
                        pendingShowToast,
                        pendingUpdateTape,
                        pendingSourceMode,
                        pendingSourceCategory
                    )
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (playerHolder.token != myToken) return
                val isDecoderConflict = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
                releasePreloadPlayer()
                if (isDecoderConflict) {
                    // Single-decoder TV box fallback: release Channel A and load X directly
                    mainHandler.post {
                        playDirect(
                            channel,
                            pendingKeepStep,
                            pendingShowToast,
                            pendingUpdateTape,
                            pendingSourceMode,
                            pendingSourceCategory
                        )
                    }
                } else {
                    pendingError = "Unavailable (${error.errorCodeName})"
                    if (errorSkipSeconds > 0) {
                        pendingCountdown = errorSkipSeconds
                        pendingHasCountdown = true
                    } else {
                        pendingCountdown = 0
                        pendingHasCountdown = false
                    }
                }
            }
        }

        playerHolder.preload = candidate
        playerHolder.preloadAudioDelay = candidateAudioDelay
        playerHolder.preloadListener = listener
        val started = runCatching {
            candidate.addListener(listener)
            candidate.setMediaSource(candidateSource)
            candidate.prepare()
        }
        if (started.isFailure) {
            releasePreloadPlayer()
            playDirect(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory)
        }
    }

    fun zapAll(delta: Int, keepStep: Int, showToast: Boolean = false) {
        if (orderedByCategory.isEmpty()) return
        val dir = if (delta < 0) -1 else 1
        val anchor = pendingChannel ?: currentChannel
        val idx = orderedByCategory.indexOfFirst { it.id == anchor.id }
        val base = if (idx == -1) activeAllIdx else idx
        val nextIdx = (base + delta + orderedByCategory.size) % orderedByCategory.size
        val target = orderedByCategory.getOrNull(nextIdx) ?: return
        if (target.id != currentChannel.id || pendingChannel != null) {
            switchToChannel(
                target,
                keepStep = keepStep,
                showToastIfHidden = showToast,
                updateTapeFromJump = true,
                direction = dir,
                sourceMode = "all",
                sourceCategory = CatalogData.effectiveCategory(target, displayCategoryMap, brandByChannelId)
            )
        }
    }

    fun stepInActiveStrip(delta: Int) {
        val dir = if (delta < 0) -1 else 1
        val anchor = pendingChannel ?: currentChannel
        when (activeMode) {
            "recent" -> {
                if (recentStripChannels.isEmpty()) return
                val baseIdx = recentStripChannels.indexOfFirst { it.id == anchor.id }.let { if (it >= 0) it else activeRecentIdx }
                val targetIdx = baseIdx + delta
                if (targetIdx !in recentStripChannels.indices) return
                sessionIdx = targetIdx
                switchToChannel(
                    recentStripChannels[targetIdx],
                    keepStep = downStep,
                    showToastIfHidden = false,
                    updateTapeFromJump = false,
                    direction = dir,
                    sourceMode = "recent",
                    sourceCategory = stripCategory
                )
            }
            "category" -> {
                if (categoryChannels.isEmpty()) return
                val baseIdx = categoryChannels.indexOfFirst { it.id == anchor.id }.let { if (it >= 0) it else activeStripIdx }
                if (delta < 0) {
                    if (baseIdx <= 0) {
                        if (categoryNames.size > 1) {
                            val catPos = categoryNames.indexOf(stripCategory).coerceAtLeast(0)
                            val prevCat = categoryNames[(catPos - 1 + categoryNames.size) % categoryNames.size]
                            val prevTarget = groupedByCategory[prevCat]?.lastOrNull() ?: return
                            stripCategory = prevCat
                            switchToChannel(
                                prevTarget,
                                keepStep = downStep,
                                showToastIfHidden = false,
                                updateTapeFromJump = true,
                                direction = -1,
                                sourceMode = "category",
                                sourceCategory = prevCat
                            )
                        }
                        return
                    }
                    switchToChannel(
                        categoryChannels[baseIdx - 1],
                        keepStep = downStep,
                        showToastIfHidden = false,
                        updateTapeFromJump = true,
                        direction = -1,
                        sourceMode = "category",
                        sourceCategory = stripCategory
                    )
                } else {
                    val targetIdx = baseIdx + 1
                    if (targetIdx <= categoryChannels.lastIndex) {
                        switchToChannel(
                            categoryChannels[targetIdx],
                            keepStep = downStep,
                            showToastIfHidden = false,
                            updateTapeFromJump = true,
                            direction = 1,
                            sourceMode = "category",
                            sourceCategory = stripCategory
                        )
                    } else if (categoryNames.size > 1) {
                        val catPos = categoryNames.indexOf(stripCategory).coerceAtLeast(0)
                        val nextCat = categoryNames[(catPos + 1) % categoryNames.size]
                        val nextTarget = groupedByCategory[nextCat]?.firstOrNull() ?: return
                        stripCategory = nextCat
                        switchToChannel(
                            nextTarget,
                            keepStep = downStep,
                            showToastIfHidden = false,
                            updateTapeFromJump = true,
                            direction = 1,
                            sourceMode = "category",
                            sourceCategory = nextCat
                        )
                    }
                }
            }
            "frequent", "favorite", "all" -> {
                if (activeStripChannels.size <= 1) return
                val baseIdx = activeStripChannels.indexOfFirst { it.id == anchor.id }.let { if (it >= 0) it else activeStripIdx }
                val nextIdx = (baseIdx + delta + activeStripChannels.size) % activeStripChannels.size
                val target = activeStripChannels.getOrNull(nextIdx) ?: return
                if (target.id != currentChannel.id || pendingChannel != null) {
                    switchToChannel(
                        target,
                        keepStep = downStep,
                        showToastIfHidden = false,
                        updateTapeFromJump = true,
                        direction = dir,
                        sourceMode = activeMode,
                        sourceCategory = stripCategory
                    )
                }
            }
        }
    }

    fun hideCurrentAndGoNext() {
        val hiddenId = currentChannel.id
        val curIdx = orderedByCategory.indexOfFirst { it.id == hiddenId }
        val nextCandidate = if (curIdx >= 0 && orderedByCategory.size > 1) {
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
            playDirect(nextCandidate, keepStep = 0, showToastIfHidden = true, updateTapeFromJump = true)
        } else {
            onClose()
        }
    }

    LaunchedEffect(initialChannel.id) {
        playDirect(
            initialChannel,
            keepStep = 0,
            showToastIfHidden = true,
            updateTapeFromJump = false,
            sourceMode = "all",
            sourceCategory = CatalogData.effectiveCategory(initialChannel, displayCategoryMap, brandByChannelId)
        )
    }

    // Safety timeout for background preload so unresponsive streams trigger the 3s error countdown
    LaunchedEffect(pendingTokenState) {
        if (pendingTokenState == 0) return@LaunchedEffect
        val token = pendingTokenState
        delay(9_000L)
        if (playerHolder.token == token && pendingChannel != null && pendingError == null) {
            releasePreloadPlayer()
            pendingError = "Timed out loading stream"
            if (errorSkipSeconds > 0) {
                pendingCountdown = errorSkipSeconds
                pendingHasCountdown = true
            } else {
                pendingCountdown = 0
                pendingHasCountdown = false
            }
        }
    }

    // 3-second countdown when a preloaded channel fails (stays in the same active list!)
    LaunchedEffect(pendingChannel?.id, pendingError, pendingHasCountdown, pendingCountdown, pendingSourceMode, pendingSourceCategory) {
        val failed = pendingChannel ?: return@LaunchedEffect
        val err = pendingError ?: return@LaunchedEffect
        if (!pendingHasCountdown || err.isBlank()) return@LaunchedEffect
        val count = pendingCountdown
        if (count <= 0) {
            var nextInfo = getNextInMode(failed, pendingDirection, pendingSourceMode, pendingSourceCategory)
            if (nextInfo != null && nextInfo.first.id == currentChannel.id) {
                nextInfo = getNextInMode(nextInfo.first, pendingDirection, pendingSourceMode, nextInfo.second)
            }
            if (nextInfo != null && nextInfo.first.id != currentChannel.id && nextInfo.first.id != failed.id) {
                val (nextTarget, nextCat, fromTape) = nextInfo
                if (fromTape) {
                    val idx = recentStripChannels.indexOfFirst { it.id == nextTarget.id }
                    if (idx >= 0) sessionIdx = idx
                }
                if (pendingSourceMode == "category") {
                    stripCategory = nextCat
                }
                switchToChannel(
                    nextTarget,
                    keepStep = pendingKeepStep,
                    showToastIfHidden = pendingShowToast,
                    updateTapeFromJump = !fromTape,
                    direction = pendingDirection,
                    sourceMode = pendingSourceMode,
                    sourceCategory = nextCat
                )
            } else {
                clearPendingSwitch()
            }
            return@LaunchedEffect
        }
        delay(1_000L)
        if (pendingChannel?.id == failed.id && pendingError != null && pendingHasCountdown && pendingCountdown == count) {
            pendingCountdown = count - 1
        }
    }

    // Configurable countdown when the active stream fails to play (stays in the same active list & keeps menu open!)
    LaunchedEffect(playerError, autoSkipCancelled, errorSkipSeconds, currentChannel.id, activeMode, stripCategory, lastSourceMode, lastSourceCategory, lastSourceStep) {
        if (playerError == null || autoSkipCancelled || errorSkipSeconds <= 0) {
            errorSkipCountdown = null
            return@LaunchedEffect
        }
        val ctx = resolveErrorContext()
        if (getNextInMode(currentChannel, lastSwitchDir, ctx.first, ctx.second) == null) {
            errorSkipCountdown = null
            return@LaunchedEffect
        }
        for (sec in errorSkipSeconds downTo 1) {
            errorSkipCountdown = sec
            delay(1_000L)
        }
        errorSkipCountdown = null
        val freshCtx = resolveErrorContext()
        val nextInfo = getNextInMode(currentChannel, lastSwitchDir, freshCtx.first, freshCtx.second)
        if (nextInfo != null) {
            val (target, nextCat, fromTape) = nextInfo
            if (fromTape) {
                val idx = recentStripChannels.indexOfFirst { it.id == target.id }
                if (idx >= 0) sessionIdx = idx
            }
            playDirect(
                target,
                keepStep = freshCtx.third,
                showToastIfHidden = freshCtx.third == 0,
                updateTapeFromJump = !fromTape,
                sourceMode = freshCtx.first,
                sourceCategory = nextCat
            )
        }
    }

    // Keep root focus active on launch so the first Down/Left/Right key press always works immediately
    LaunchedEffect(Unit) {
        runCatching { rootFocus.requestFocus() }
        delay(80)
        if (downStep != 1) runCatching { rootFocus.requestFocus() }
    }

    // Ensure downStep stays within currently enabled steps if Settings changed
    LaunchedEffect(safeStep3Mode, safeStep4Mode) {
        val steps = computeEnabledStepNumbers(safeStep3Mode, safeStep4Mode)
        if (downStep > 0 && !steps.contains(downStep)) {
            downStep = steps.lastOrNull() ?: 0
        }
    }

    // Focus management across steps (immediate + post-composition fallback so focus never drops)
    LaunchedEffect(downStep) {
        if (downStep == 1) {
            delay(50)
            runCatching { firstControlFocus.requestFocus() }
        } else {
            runCatching { rootFocus.requestFocus() }
            delay(60)
            if (downStep != 1) runCatching { rootFocus.requestFocus() }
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

    // Auto-hide overlays smoothly while playing using user-selected duration (at least 15s while tuning sync)
    LaunchedEffect(downStep, interactionTick, isPlaying, playerError, controlsTimeoutSeconds, syncPanelOpen) {
        if (playerError != null || !isPlaying || downStep == 0) return@LaunchedEffect
        val baseMs = controlsTimeoutSeconds.coerceIn(5, 120) * 1000L
        val timeoutMs = if (syncPanelOpen) maxOf(baseMs, 15_000L) else baseMs
        delay(timeoutMs)
        downStep = 0
        runCatching { rootFocus.requestFocus() }
    }

    // Keep active audio processor offset synchronized with the current channel's saved value
    LaunchedEffect(currentChannel.id, currentSyncMs, activePlayer) {
        playerHolder.activeAudioDelay?.setDelayMs(currentSyncMs.coerceAtLeast(0))
    }

    // Manage focus cleanly when opening or closing the Sync panel
    LaunchedEffect(downStep, syncPanelOpen) {
        if (downStep != 1) {
            if (syncPanelOpen) syncPanelOpen = false
        } else if (syncPanelOpen) {
            delay(50)
            runCatching { syncAutoFocus.requestFocus() }
        }
    }

    // Auto-clear sync feedback toast
    LaunchedEffect(syncStatusTick) {
        if (syncStatusTick == 0) return@LaunchedEffect
        delay(2_600L)
        syncStatusMsg = null
    }

    // Brief corner toast when zapping channels in full screen
    LaunchedEffect(zapToastTick) {
        if (zapToastTick == 0) return@LaunchedEffect
        delay(2_400L)
        zapToastVisible = false
    }

    // Attach listener to whichever ExoPlayer is currently active
    DisposableEffect(activePlayer) {
        val player = activePlayer ?: return@DisposableEffect onDispose { }
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (playing) hasRenderedOnce = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    hasRenderedOnce = true
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playerError = "Stream could not be played (${error.errorCodeName})."
                autoSkipCancelled = false
                if (downStep == 0) downStep = 1
            }
        }
        player.addListener(listener)
        onDispose {
            runCatching { player.removeListener(listener) }
        }
    }

    // Release PlayerView surface first, then both active and preload players on leaving the screen
    DisposableEffect(Unit) {
        onDispose {
            runCatching { playerHolder.playerView?.player = null }
            playerHolder.playerView = null
            releasePreloadPlayer()
            releasePlayerSafely(playerHolder.active)
            playerHolder.active = null
            playerHolder.activeAudioDelay = null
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
                        when {
                            syncPanelOpen -> {
                                syncPanelOpen = false
                                interactionTick++
                                true
                            }
                            pendingChannel != null -> {
                                clearPendingSwitch()
                                true
                            }
                            downStep > 0 -> {
                                downStep = 0
                                true
                            }
                            else -> {
                                onClose()
                                true
                            }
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
                        activePlayer?.let { it.playWhenReady = !it.playWhenReady }
                        if (downStep == 0) downStep = 1
                        interactionTick++
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        when (downStep) {
                            0 -> true
                            1 -> {
                                runCatching { rootFocus.requestFocus() }
                                downStep = 0
                                if (pendingChannel != null) pendingKeepStep = 0
                                true
                            }
                            else -> {
                                val steps = computeEnabledStepNumbers(currentStep3Mode, currentStep4Mode)
                                val pos = steps.indexOf(downStep)
                                val nextStep = if (pos > 0) steps[pos - 1] else 0
                                if (nextStep != 1) runCatching { rootFocus.requestFocus() }
                                downStep = nextStep
                                if (pendingChannel != null) pendingKeepStep = nextStep
                                true
                            }
                        }
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        zapToastVisible = false
                        val steps = computeEnabledStepNumbers(currentStep3Mode, currentStep4Mode)
                        if (downStep == 0) {
                            downStep = 1
                            if (pendingChannel != null) pendingKeepStep = 1
                        } else {
                            val pos = steps.indexOf(downStep)
                            val nextStep = if (pos >= 0 && pos < steps.lastIndex) steps[pos + 1] else downStep
                            if (nextStep != downStep) {
                                // Grab rootFocus BEFORE Step 1 exits composition so D-pad events never drop
                                runCatching { rootFocus.requestFocus() }
                                if (modeForStep(nextStep) == "category") {
                                    stripCategory = CatalogData.effectiveCategory(currentChannel, displayCategoryMap, brandByChannelId)
                                }
                                downStep = nextStep
                                if (pendingChannel != null) pendingKeepStep = nextStep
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
                            1 -> false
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
                            1 -> false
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
                            1 -> false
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
        // Video surface automatically swaps cleanly when activePlayer flips to the preloaded player
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = activePlayer
                    useController = false
                    keepScreenOn = true
                    isFocusable = false
                    isFocusableInTouchMode = false
                    playerHolder.playerView = this
                }
            },
            update = { view ->
                playerHolder.playerView = view
                if (view.player !== activePlayer) {
                    view.player = activePlayer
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
                        text = "$currentEffectiveCategory · ${inCategoryIdx + 1}/${currentCategoryChannels.size.coerceAtLeast(1)} · All ${activeAllIdx + 1}/${orderedByCategory.size}",
                        color = CinemaMuted,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }
        }

        // Directional loading circle (or failed preload 3s countdown) on LEFT or RIGHT edge
        val pChannel = pendingChannel
        if (pChannel != null) {
            val sideAlignment = if (pendingDirection >= 0) Alignment.CenterEnd else Alignment.CenterStart
            Box(
                modifier = Modifier
                    .align(sideAlignment)
                    .padding(horizontal = 24.dp)
            ) {
                if (pendingError == null) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x520A0A12))
                            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            LoadingCircleSpinner(size = 42.dp, color = Color.White, trackColor = Color.White.copy(alpha = 0.25f))
                            Text(
                                text = if (pendingDirection >= 0) "→" else "←",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = pChannel.name,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Loading next...",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 10.sp
                        )
                    }
                } else {
                    val count = if (pendingHasCountdown) pendingCountdown else errorSkipSeconds
                    val pendingListLabel = listLabelFor(pendingSourceMode, pendingSourceCategory)
                    val safeMax = errorSkipSeconds.coerceAtLeast(1).toFloat()
                    Column(
                        modifier = Modifier
                            .width(248.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0x5C0A0A12))
                            .border(1.dp, accent.copy(alpha = 0.62f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = pChannel.name,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (errorSkipSeconds > 0 && pendingHasCountdown) {
                                "Unavailable · Next in $pendingListLabel in ${count}s..."
                            } else {
                                "Unavailable · Auto-skip off"
                            },
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 11.sp
                        )
                        if (errorSkipSeconds > 0 && pendingHasCountdown) {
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
                                        .fillMaxWidth((count / safeMax).coerceIn(0f, 1f))
                                        .background(accent)
                                )
                            }
                        }
                        if (showSkipNowButton || showStayHereButton) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (showSkipNowButton) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(accent.copy(alpha = 0.82f))
                                            .clickable {
                                                var nextInfo = getNextInMode(pChannel, pendingDirection, pendingSourceMode, pendingSourceCategory)
                                                if (nextInfo != null && nextInfo.first.id == currentChannel.id) {
                                                    nextInfo = getNextInMode(nextInfo.first, pendingDirection, pendingSourceMode, nextInfo.second)
                                                }
                                                if (nextInfo != null && nextInfo.first.id != currentChannel.id) {
                                                    val (nextTarget, nextCat, fromTape) = nextInfo
                                                    if (fromTape) {
                                                        val idx = recentStripChannels.indexOfFirst { it.id == nextTarget.id }
                                                        if (idx >= 0) sessionIdx = idx
                                                    }
                                                    if (pendingSourceMode == "category") stripCategory = nextCat
                                                    switchToChannel(
                                                        nextTarget,
                                                        keepStep = pendingKeepStep,
                                                        showToastIfHidden = pendingShowToast,
                                                        updateTapeFromJump = !fromTape,
                                                        direction = pendingDirection,
                                                        sourceMode = pendingSourceMode,
                                                        sourceCategory = nextCat
                                                    )
                                                } else {
                                                    clearPendingSwitch()
                                                }
                                            }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Skip now",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (showStayHereButton) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color.White.copy(alpha = 0.18f))
                                            .clickable { clearPendingSwitch() }
                                            .padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Stay here",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Press Back to stay here",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }
        }

        // Error card with configurable auto-skip countdown + overlay button visibility
        val errText = playerError
        if (errText != null) {
            val sec = errorSkipCountdown
            val safeErrorMax = errorSkipSeconds.coerceAtLeast(1).toFloat()
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x99101016))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                    .padding(24.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(text = errText, color = CinemaText, fontSize = 14.sp)
                    if (sec != null && !autoSkipCancelled && errorSkipSeconds > 0 && errorSkipTarget != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.width(300.dp)
                        ) {
                            Text(
                                text = "Next in $errorListLabel: ${errorSkipTarget.name} in ${sec}s...",
                                color = Color(0xFFFFB4B8),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color.White.copy(alpha = 0.22f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth((sec / safeErrorMax).coerceIn(0f, 1f))
                                        .background(accent)
                                )
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showStayHereButton && sec != null && !autoSkipCancelled && errorSkipTarget != null) {
                            TvActionButton(
                                label = "Stay here (${sec}s)",
                                onClick = {
                                    autoSkipCancelled = true
                                    errorSkipCountdown = null
                                }
                            )
                        }
                        TvActionButton(
                            label = "Retry",
                            primary = true,
                            accent = accent,
                            onClick = {
                                autoSkipCancelled = true
                                errorSkipCountdown = null
                                val ctx = resolveErrorContext()
                                playDirect(
                                    currentChannel,
                                    keepStep = ctx.third,
                                    showToastIfHidden = ctx.third == 0,
                                    updateTapeFromJump = false,
                                    sourceMode = ctx.first,
                                    sourceCategory = ctx.second
                                )
                            }
                        )
                        if (showSkipNowButton) {
                            TvActionButton(
                                label = "Next in $errorListLabel",
                                onClick = {
                                    autoSkipCancelled = true
                                    errorSkipCountdown = null
                                    val ctx = resolveErrorContext()
                                    val nextInfo = getNextInMode(currentChannel, 1, ctx.first, ctx.second)
                                    if (nextInfo != null) {
                                        val (target, nextCat, fromTape) = nextInfo
                                        if (fromTape) {
                                            val idx = recentStripChannels.indexOfFirst { it.id == target.id }
                                            if (idx >= 0) sessionIdx = idx
                                        }
                                        playDirect(
                                            target,
                                            keepStep = ctx.third,
                                            showToastIfHidden = ctx.third == 0,
                                            updateTapeFromJump = !fromTape,
                                            sourceMode = ctx.first,
                                            sourceCategory = nextCat
                                        )
                                    } else {
                                        zapAll(1, keepStep = ctx.third, showToast = ctx.third == 0)
                                    }
                                }
                            )
                        }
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
                            colors = listOf(Color(0x00000000), Color(0x8A07070B), Color(0xC807070B))
                        )
                    )
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Step 1: Fixed Menu Bar
                if (downStep == 1) {
                    if (syncPanelOpen) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xD80D0D14))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Audio / Video Sync · ${currentChannel.name}",
                                        color = CinemaText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = syncStatusMsg ?: if (currentSyncMs < 0) {
                                            "Saved for this channel. On live streams without DVR, try Auto Sync or Audio +ms."
                                        } else {
                                            "This channel only · Audio too early: Audio +ms · Audio late: Video +ms"
                                        },
                                        color = CinemaMuted,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(
                                            when {
                                                currentSyncMs > 0 -> Color(0x33F59E0B)
                                                currentSyncMs < 0 -> Color(0x3338BDF8)
                                                else -> Color.White.copy(alpha = 0.10f)
                                            }
                                        )
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = when {
                                            currentSyncMs == 0 -> "Synced (0ms)"
                                            currentSyncMs > 0 -> "Audio +${currentSyncMs}ms"
                                            else -> "Video +${kotlin.math.abs(currentSyncMs)}ms"
                                        },
                                        color = when {
                                            currentSyncMs > 0 -> Color(0xFFFCD34D)
                                            currentSyncMs < 0 -> Color(0xFF7DD3FC)
                                            else -> Color.White
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TvActionButton(
                                    label = "Auto Sync",
                                    primary = true,
                                    accent = accent,
                                    modifier = Modifier.focusRequester(syncAutoFocus),
                                    onClick = {
                                        onSetSyncOffset(currentChannel.id, 0)
                                        playerHolder.activeAudioDelay?.setDelayMs(0)
                                        runCatching {
                                            activePlayer?.let { p ->
                                                p.seekToDefaultPosition()
                                                p.prepare()
                                                p.playWhenReady = true
                                            }
                                        }
                                        showSyncToast("Auto-synced live stream. Fine-tune if still off.")
                                        interactionTick++
                                    }
                                )
                                TvActionButton(
                                    label = "Video +200ms",
                                    onClick = {
                                        val next = (currentSyncMs - 200).coerceIn(-2000, 2000)
                                        onSetSyncOffset(currentChannel.id, next)
                                        playerHolder.activeAudioDelay?.setDelayMs(next.coerceAtLeast(0))
                                        showSyncToast(
                                            when {
                                                next > 0 -> "Audio delayed +${next}ms for this channel."
                                                next == 0 -> "Reset sync to 0ms for this channel."
                                                else -> "Saved ${next}ms for this channel. On live TV, try Auto Sync or Audio +ms."
                                            }
                                        )
                                        interactionTick++
                                    }
                                )
                                TvActionButton(
                                    label = "Video +50ms",
                                    onClick = {
                                        val next = (currentSyncMs - 50).coerceIn(-2000, 2000)
                                        onSetSyncOffset(currentChannel.id, next)
                                        playerHolder.activeAudioDelay?.setDelayMs(next.coerceAtLeast(0))
                                        showSyncToast(
                                            when {
                                                next > 0 -> "Audio delayed +${next}ms for this channel."
                                                next == 0 -> "Reset sync to 0ms for this channel."
                                                else -> "Saved ${next}ms for this channel. On live TV, try Auto Sync or Audio +ms."
                                            }
                                        )
                                        interactionTick++
                                    }
                                )
                                TvActionButton(
                                    label = "Reset 0ms",
                                    onClick = {
                                        onSetSyncOffset(currentChannel.id, 0)
                                        playerHolder.activeAudioDelay?.setDelayMs(0)
                                        showSyncToast("Reset sync to 0ms for this channel.")
                                        interactionTick++
                                    }
                                )
                                TvActionButton(
                                    label = "Audio +50ms",
                                    onClick = {
                                        val next = (currentSyncMs + 50).coerceIn(-2000, 2000)
                                        onSetSyncOffset(currentChannel.id, next)
                                        playerHolder.activeAudioDelay?.setDelayMs(next.coerceAtLeast(0))
                                        showSyncToast(
                                            when {
                                                next > 0 -> "Audio delayed +${next}ms for this channel."
                                                next == 0 -> "Reset sync to 0ms for this channel."
                                                else -> "Saved ${next}ms for this channel."
                                            }
                                        )
                                        interactionTick++
                                    }
                                )
                                TvActionButton(
                                    label = "Audio +200ms",
                                    onClick = {
                                        val next = (currentSyncMs + 200).coerceIn(-2000, 2000)
                                        onSetSyncOffset(currentChannel.id, next)
                                        playerHolder.activeAudioDelay?.setDelayMs(next.coerceAtLeast(0))
                                        showSyncToast(
                                            when {
                                                next > 0 -> "Audio delayed +${next}ms for this channel."
                                                next == 0 -> "Reset sync to 0ms for this channel."
                                                else -> "Saved ${next}ms for this channel."
                                            }
                                        )
                                        interactionTick++
                                    }
                                )
                                TvActionButton(
                                    label = "Done",
                                    onClick = {
                                        syncPanelOpen = false
                                        interactionTick++
                                        runCatching { firstControlFocus.requestFocus() }
                                    }
                                )
                            }
                        }
                    }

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
                                text = "${currentChannel.playlistName} · $currentEffectiveCategory" +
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
                                    activePlayer?.let { it.playWhenReady = !it.playWhenReady }
                                    interactionTick++
                                },
                                modifier = Modifier.focusRequester(firstControlFocus)
                            )
                            TvActionButton(
                                label = when {
                                    currentSyncMs == 0 -> "Sync"
                                    currentSyncMs > 0 -> "Aud +${currentSyncMs}ms"
                                    else -> "Vid +${kotlin.math.abs(currentSyncMs)}ms"
                                },
                                primary = syncPanelOpen || currentSyncMs != 0,
                                accent = accent,
                                onClick = {
                                    syncPanelOpen = !syncPanelOpen
                                    interactionTick++
                                }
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
                                label = "Hide Channel",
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

                // Steps 2, 3, 4: Dynamic Horizontal Channel Strip
                if (downStep >= 2 && activeMode != "none") {
                    val headerTitle = when (activeMode) {
                        "recent" -> "Recent Channels"
                        "frequent" -> "Most Frequently Watched"
                        "favorite" -> "Favorite Channels"
                        "category" -> "Category · $stripCategory"
                        "all" -> "All Channels · $currentEffectiveCategory (${inCategoryIdx + 1}/${currentCategoryChannels.size.coerceAtLeast(1)})"
                        else -> ""
                    }
                    val hintMeta = when (activeMode) {
                        "recent" -> "${activeStripIdx + 1}/${activeStripChannels.size} · ← prev · → next"
                        "category" -> "${activeStripIdx + 1}/${activeStripChannels.size} · ${if (categoryNames.size > 1) "← prev cat · → next cat" else "← prev · → next"}"
                        else -> "${activeStripIdx + 1}/${activeStripChannels.size} · ← / → switch"
                    }
                    StripHeader(title = headerTitle, meta = hintMeta, accent = accent)

                    LazyRow(
                        state = stripRowState,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        itemsIndexed(windowedStripChannels.distinctBy { it.id }, key = { _, ch -> "s${downStep}_${activeMode}_${ch.id}" }) { localIdx, ch ->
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
                                "all" -> if (isRunning) "PLAYING" else CatalogData.effectiveCategory(ch, displayCategoryMap, brandByChannelId)
                                else -> null
                            }
                            val chEpg = remember(ch.id, epgMap) { CatalogData.findEpgSnapshot(ch, epgMap) }
                            val clickDir = if (globalIdx < activeStripIdx) -1 else 1
                            StripChannelCard(
                                channel = ch,
                                isRunning = isRunning,
                                badge = badge,
                                epg = chEpg,
                                accent = accent,
                                onClick = {
                                    if (activeMode == "recent") {
                                        sessionIdx = globalIdx
                                        switchToChannel(
                                            ch,
                                            keepStep = downStep,
                                            showToastIfHidden = false,
                                            updateTapeFromJump = false,
                                            direction = clickDir,
                                            sourceMode = "recent",
                                            sourceCategory = stripCategory
                                        )
                                    } else {
                                        switchToChannel(
                                            ch,
                                            keepStep = downStep,
                                            showToastIfHidden = false,
                                            updateTapeFromJump = true,
                                            direction = clickDir,
                                            sourceMode = activeMode,
                                            sourceCategory = if (activeMode == "all") {
                                                CatalogData.effectiveCategory(ch, displayCategoryMap, brandByChannelId)
                                            } else {
                                                stripCategory
                                            }
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                // Explicit step indicator bar (literal 1..4 so no list/register corruption can ever occur)
                PlayerStepIndicatorBar(
                    downStep = downStep,
                    step2Mode = safeStep2Mode,
                    step3Mode = safeStep3Mode,
                    step4Mode = safeStep4Mode,
                    accent = accent,
                    onSelectStep = { stepNum, mode ->
                        if (mode == "category") {
                            stripCategory = CatalogData.effectiveCategory(currentChannel, displayCategoryMap, brandByChannelId)
                        }
                        if (stepNum != 1) runCatching { rootFocus.requestFocus() }
                        downStep = stepNum
                        if (pendingChannel != null) pendingKeepStep = stepNum
                        interactionTick++
                    }
                )
            }
        }
    }
}

@Composable
private fun PlayerStepIndicatorBar(
    downStep: Int,
    step2Mode: String,
    step3Mode: String,
    step4Mode: String,
    accent: Color,
    onSelectStep: (Int, String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        StepIndicatorDot(
            label = "1 · Menu",
            active = downStep == 1,
            accent = accent,
            onClick = { onSelectStep(1, "menu") }
        )
        StepIndicatorDot(
            label = "2 · ${modeTitle(step2Mode)}",
            active = downStep == 2,
            accent = accent,
            onClick = { onSelectStep(2, step2Mode) }
        )
        if (step3Mode != "none") {
            StepIndicatorDot(
                label = "3 · ${modeTitle(step3Mode)}",
                active = downStep == 3,
                accent = accent,
                onClick = { onSelectStep(3, step3Mode) }
            )
        }
        if (step4Mode != "none") {
            StepIndicatorDot(
                label = "4 · ${modeTitle(step4Mode)}",
                active = downStep == 4,
                accent = accent,
                onClick = { onSelectStep(4, step4Mode) }
            )
        }
    }
}

@Composable
private fun StepIndicatorDot(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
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

@Composable
private fun LoadingCircleSpinner(
    size: Dp = 40.dp,
    strokeWidth: Dp = 3.dp,
    color: Color = Color.White,
    trackColor: Color = Color.White.copy(alpha = 0.2f)
) {
    val transition = rememberInfiniteTransition(label = "preload_spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 820, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "preload_angle"
    )
    Canvas(modifier = Modifier.size(size)) {
        val strokePx = strokeWidth.toPx()
        drawCircle(
            color = trackColor,
            style = Stroke(width = strokePx)
        )
        drawArc(
            color = color,
            startAngle = angle,
            sweepAngle = 95f,
            useCenter = false,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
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
