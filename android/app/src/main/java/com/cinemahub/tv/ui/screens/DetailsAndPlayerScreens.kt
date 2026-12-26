package com.cinemahub.tv.ui.screens

import android.content.Context
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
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
import com.cinemahub.tv.data.CrashDiagnostics
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.EpgSnapshot
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaText
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.ByteBuffer

private const val STRIP_WINDOW_RADIUS = 16

private const val MAX_AUDIO_DELAY_RING_BYTES = 1_536_000 // ~1.5 MB hard cap for low-RAM TV boxes

private fun safeProgressFraction(raw: Float): Float =
    if (raw.isFinite()) raw.coerceIn(0f, 1f) else 0f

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
    var activeUsesCustomAudioSink: Boolean = false
    var standby: ExoPlayer? = null
    var standbyAudioDelay: ChannelAudioDelayProcessor? = null
    var standbyUsesCustomAudioSink: Boolean = false
    var standbyListener: Player.Listener? = null
    var playerView: PlayerView? = null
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
 * Customizable 4-step down player controller optimized for Android TV 14 (2 GB RAM devices):
 * - True seamless load-first-then-switch zapping: the active channel keeps playing uninterrupted
 *   with audio & video until the on-demand muted standby ExoPlayer reaches STATE_READY, then swaps
 *   atomically with zero black screen (identical behavior in Main Profile and Separate Profile).
 * - Stock Media3 audio sink whenever a channel's sync offset is 0ms; attaches audio delay processor
 *   only when the user enables positive audio delay for a specific channel.
 * - Automatic configurable skip countdown on broken or timed-out streams, staying in the active list.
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
    val scope = rememberCoroutineScope()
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
    var isBuffering by remember { mutableStateOf(true) }
    var pendingChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var zapTargetChannel by remember { mutableStateOf<IptvChannel?>(null) }
    var playerError by remember { mutableStateOf<String?>(null) }
    var errorSkipCountdown by remember { mutableStateOf<Int?>(null) }
    var autoSkipCancelled by remember { mutableStateOf(false) }
    var lastSwitchDir by remember { mutableIntStateOf(1) }

    // Tracks which list (recent/frequent/favorite/category/all) triggered the current or last switch
    var lastSourceMode by remember { mutableStateOf("all") }
    var lastSourceCategory by remember(initialChannel.id) { mutableStateOf(initialChannel.category.trim().ifBlank { "Other" }) }
    var lastSourceStep by remember { mutableIntStateOf(0) }

    val rootFocus = remember { FocusRequester() }
    val firstControlFocus = remember { FocusRequester() }
    val syncAutoFocus = remember { FocusRequester() }
    val errorRetryFocus = remember { FocusRequester() }
    var rootLostFocusTick by remember { mutableIntStateOf(0) }
    val stripRowState = rememberLazyListState()

    val accent = if (incognito) IncognitoAccent else CinemaRed
    val epg = CatalogData.findEpgSnapshot(currentChannel, epgMap)
    val isFav = favoriteIds.contains(currentChannel.id)
    val currentSyncMs = (syncOffsets[currentChannel.id] ?: 0).coerceIn(-2000, 2000)

    fun showSyncToast(msg: String) {
        syncStatusMsg = msg
        syncStatusTick++
    }

    fun createExoPlayer(
        audioDelayProcessor: ChannelAudioDelayProcessor?,
        isStandby: Boolean = false
    ): ExoPlayer? {
        return runCatching {
            val loadControl = if (isStandby) {
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        2_000,   // minBufferMs (fast ready for seamless swap)
                        6_000,   // maxBufferMs (lean RAM footprint on 2 GB TV boxes)
                        1_000,   // bufferForPlaybackMs
                        1_800    // bufferForPlaybackAfterRebufferMs
                    )
                    .setTargetBufferBytes(4 * 1024 * 1024)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build()
            } else {
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        3_500,   // minBufferMs
                        12_000,  // maxBufferMs (lean footprint for 2 GB RAM Android TV boxes)
                        1_200,   // bufferForPlaybackMs
                        2_200    // bufferForPlaybackAfterRebufferMs
                    )
                    .setTargetBufferBytes(10 * 1024 * 1024)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .build()
            }
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()

            val renderersFactory = if (audioDelayProcessor != null) {
                object : DefaultRenderersFactory(context) {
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
            } else {
                // 100% stock Media3 audio pipeline for normal channels (syncMs <= 0)
                DefaultRenderersFactory(context)
                    .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)
                    .setEnableDecoderFallback(true)
            }

            ExoPlayer.Builder(context, renderersFactory)
                .setLoadControl(loadControl)
                // Standby MUST NOT steal audio focus while preloading behind the active live channel
                .setAudioAttributes(audioAttributes, !isStandby)
                .setHandleAudioBecomingNoisy(!isStandby)
                .build()
        }.recoverCatching {
            ExoPlayer.Builder(context).build()
        }.getOrNull()
    }

    fun buildMediaSource(channel: IptvChannel): MediaSource? = runCatching {
        val cleanUrl = channel.streamUrl.trim()
        if (cleanUrl.isBlank()) return null
        val headers = HashMap<String, String>()
        val cleanRef = channel.httpReferrer?.replace("\r", "")?.replace("\n", "")?.trim()
        if (!cleanRef.isNullOrBlank()) {
            headers["Referer"] = cleanRef
        }
        val cleanUa = channel.userAgent?.replace("\r", "")?.replace("\n", "")?.trim()
            ?.takeIf { it.isNotBlank() } ?: "IPTV/2.2 (Android TV)"
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(8_000)
            .setReadTimeoutMs(10_000)
            .setUserAgent(cleanUa)
        if (headers.isNotEmpty()) {
            httpFactory.setDefaultRequestProperties(headers)
        }
        DefaultMediaSourceFactory(httpFactory).createMediaSource(MediaItem.fromUri(cleanUrl))
    }.getOrNull()

    fun releasePlayerSafely(player: ExoPlayer?, listener: Player.Listener? = null) {
        if (player == null) return
        if (listener != null) runCatching { player.removeListener(listener) }
        runCatching { player.stop() }
        runCatching { player.clearVideoSurface() }
        runCatching { player.clearMediaItems() }
        runCatching { player.release() }
    }

    val playerHolder = remember { PlayerHolder() }
    var activePlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var transitionJob by remember { mutableStateOf<Job?>(null) }
    var zapDebounceJob by remember { mutableStateOf<Job?>(null) }
    var standbyTimeoutJob by remember { mutableStateOf<Job?>(null) }

    fun cancelStandby(clearPendingUi: Boolean = true) {
        standbyTimeoutJob?.cancel()
        standbyTimeoutJob = null
        val sb = playerHolder.standby
        val sbListener = playerHolder.standbyListener
        playerHolder.standby = null
        playerHolder.standbyListener = null
        playerHolder.standbyAudioDelay = null
        playerHolder.standbyUsesCustomAudioSink = false
        releasePlayerSafely(sb, sbListener)
        if (clearPendingUi) {
            pendingChannel = null
        }
    }

    fun ensurePlayerForDelay(delayMs: Int): ExoPlayer? {
        val clamped = delayMs.coerceIn(0, 2000)
        val needsCustomSink = clamped > 0
        val existing = playerHolder.active
        if (existing != null && playerHolder.activeUsesCustomAudioSink == needsCustomSink) {
            playerHolder.activeAudioDelay?.setDelayMs(clamped)
            return existing
        }
        // Always release the old player FIRST so Android TV 14 never holds 2 hardware decoders at once
        runCatching { playerHolder.playerView?.player = null }
        releasePlayerSafely(existing)
        playerHolder.active = null
        playerHolder.activeAudioDelay = null
        playerHolder.activeUsesCustomAudioSink = false

        val nextProcessor = if (needsCustomSink) {
            ChannelAudioDelayProcessor().apply { setDelayMs(clamped) }
        } else {
            null
        }
        val created = createExoPlayer(nextProcessor)?.apply {
            playWhenReady = true
        }
        playerHolder.active = created
        playerHolder.activeAudioDelay = if (created != null) nextProcessor else null
        playerHolder.activeUsesCustomAudioSink = created != null && nextProcessor != null
        activePlayer = created
        if (created != null) {
            runCatching { playerHolder.playerView?.player = created }
        }
        return created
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

    val activeStripChannels = remember(
        activeMode,
        recentStripChannels,
        frequentStripChannels,
        favoriteStripChannels,
        categoryChannels,
        orderedByCategory,
        currentChannel
    ) {
        val raw = when (activeMode) {
            "recent" -> if (recentStripChannels.isNotEmpty()) recentStripChannels else listOf(currentChannel)
            "frequent" -> if (frequentStripChannels.isNotEmpty()) frequentStripChannels else listOf(currentChannel)
            "favorite" -> if (favoriteStripChannels.isNotEmpty()) favoriteStripChannels else listOf(currentChannel)
            "category" -> if (categoryChannels.isNotEmpty()) categoryChannels else listOf(currentChannel)
            "all" -> if (orderedByCategory.isNotEmpty()) orderedByCategory else listOf(currentChannel)
            else -> emptyList()
        }
        raw.distinctBy { it.id }
    }

    val activeStripIdx = remember(activeStripChannels, currentChannel.id, activeMode, activeRecentIdx) {
        if (activeMode == "recent") activeRecentIdx.coerceIn(0, (activeStripChannels.size - 1).coerceAtLeast(0))
        else activeStripChannels.indexOfFirst { it.id == currentChannel.id }.coerceAtLeast(0)
    }

    // Centered sliding window (max 33 rendered cards), copied & deduplicated so LazyRow keys never collide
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
            start to activeStripChannels.subList(start, end).toList()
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
        sourceCategory: String = lastSourceCategory,
        deferParentNotify: Boolean = false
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
        if (deferParentNotify) {
            scope.launch {
                delay(250L)
                onChannelChanged(channel)
            }
        } else {
            onChannelChanged(channel)
        }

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
        sourceCategory: String = stripCategory,
        deferParentNotify: Boolean = false
    ) {
        zapDebounceJob?.cancel()
        zapDebounceJob = null
        zapTargetChannel = null
        cancelStandby(clearPendingUi = true)
        isBuffering = true
        applyChannelMetadata(
            channel,
            keepStep,
            showToastIfHidden,
            updateTapeFromJump,
            sourceMode,
            sourceCategory,
            deferParentNotify = deferParentNotify
        )
        val targetDelayMs = (syncOffsets[channel.id] ?: 0).coerceIn(0, 2000)
        val player = ensurePlayerForDelay(targetDelayMs)
        if (player == null) {
            isBuffering = false
            playerError = "Could not initialize video player on this TV."
            autoSkipCancelled = true
            if (downStep == 0) downStep = 1
            return
        }

        val source = buildMediaSource(channel)
        if (source == null) {
            isBuffering = false
            playerError = "Stream link could not be opened."
            autoSkipCancelled = false
            if (downStep == 0) downStep = 1
            return
        }

        val prepared = runCatching {
            if (player.playbackState != Player.STATE_IDLE || player.mediaItemCount > 0) {
                player.stop()
                player.clearMediaItems()
            }
            player.setMediaSource(source)
            player.prepare()
            player.volume = 1f
            player.playWhenReady = true
        }
        if (prepared.isFailure) {
            isBuffering = false
            playerError = "Stream could not be played."
            autoSkipCancelled = false
            if (downStep == 0) downStep = 1
        }
    }

    /**
     * Load-first-then-switch seamless channel transition:
     * Keeps the active channel playing live video & audio uninterrupted until the muted
     * standby ExoPlayer finishes buffering and hits STATE_READY, then swaps atomically
     * with zero black screen. Falls back cleanly to single-player switch only if the TV
     * hardware refuses a second decoder instance.
     */
    fun startSeamlessSwitch(
        channel: IptvChannel,
        keepStep: Int,
        showToastIfHidden: Boolean,
        updateTapeFromJump: Boolean,
        sourceMode: String,
        sourceCategory: String
    ) {
        if (channel.id == currentChannel.id && playerError == null) {
            cancelStandby(clearPendingUi = true)
            zapTargetChannel = null
            return
        }
        if (playerHolder.active == null || playerError != null) {
            playDirect(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory)
            return
        }

        val source = buildMediaSource(channel)
        if (source == null) {
            pendingChannel = null
            zapTargetChannel = null
            showSyncToast("Couldn't open ${channel.name} — staying on ${currentChannel.name}")
            return
        }

        cancelStandby(clearPendingUi = false)
        pendingChannel = channel
        if (showToastIfHidden && keepStep == 0) {
            zapToastVisible = true
            zapToastTick++
        }

        val targetDelayMs = (syncOffsets[channel.id] ?: 0).coerceIn(0, 2000)
        val needsCustomSink = targetDelayMs > 0
        val nextProcessor = if (needsCustomSink) {
            ChannelAudioDelayProcessor().apply { setDelayMs(targetDelayMs) }
        } else {
            null
        }
        val standby = createExoPlayer(nextProcessor, isStandby = true)
        if (standby == null) {
            playDirect(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory)
            return
        }

        var swapped = false
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (swapped || playerHolder.standby !== standby) return
                if (playbackState == Player.STATE_READY) {
                    swapped = true
                    standbyTimeoutJob?.cancel()
                    standbyTimeoutJob = null
                    runCatching { standby.removeListener(this) }

                    val oldActive = playerHolder.active
                    // Mute & pause old player at the exact instant the new stream is ready
                    runCatching {
                        oldActive?.volume = 0f
                        oldActive?.playWhenReady = false
                    }
                    // Atomic surface handoff on PlayerView (keepContentOnPlayerReset avoids any black flash)
                    runCatching {
                        standby.volume = 1f
                        standby.playWhenReady = true
                        playerHolder.playerView?.player = standby
                    }
                    playerHolder.active = standby
                    playerHolder.activeAudioDelay = nextProcessor
                    playerHolder.activeUsesCustomAudioSink = needsCustomSink
                    playerHolder.standby = null
                    playerHolder.standbyListener = null
                    playerHolder.standbyAudioDelay = null
                    playerHolder.standbyUsesCustomAudioSink = false

                    activePlayer = standby
                    isPlaying = true
                    isBuffering = false
                    pendingChannel = null
                    zapTargetChannel = null

                    applyChannelMetadata(
                        channel = channel,
                        keepStep = keepStep,
                        showToastIfHidden = showToastIfHidden,
                        updateTapeFromJump = updateTapeFromJump,
                        sourceMode = sourceMode,
                        sourceCategory = sourceCategory,
                        deferParentNotify = true
                    )
                    // Release previous player cleanly after handoff
                    releasePlayerSafely(oldActive)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (swapped || playerHolder.standby !== standby) return
                swapped = true
                standbyTimeoutJob?.cancel()
                standbyTimeoutJob = null
                cancelStandby(clearPendingUi = true)
                zapTargetChannel = null

                val code = error.errorCode
                val msg = error.message.orEmpty().lowercase()
                val isDecoderConflict =
                    code == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                        code == PlaybackException.ERROR_CODE_DECODING_FAILED ||
                        code == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                        msg.contains("decoder") ||
                        msg.contains("codec")

                if (isDecoderConflict) {
                    // Device hardware allows only one decoder at a time: switch cleanly via single player
                    playDirect(
                        channel,
                        keepStep = keepStep,
                        showToastIfHidden = showToastIfHidden,
                        updateTapeFromJump = updateTapeFromJump,
                        sourceMode = sourceMode,
                        sourceCategory = sourceCategory,
                        deferParentNotify = true
                    )
                } else {
                    // Broken stream: keep current live channel playing uninterrupted
                    zapToastVisible = false
                    showSyncToast("Couldn't load ${channel.name} — staying on ${currentChannel.name}")
                }
            }
        }

        playerHolder.standby = standby
        playerHolder.standbyAudioDelay = nextProcessor
        playerHolder.standbyUsesCustomAudioSink = needsCustomSink
        playerHolder.standbyListener = listener

        val started = runCatching {
            standby.volume = 0f
            standby.addListener(listener)
            standby.setMediaSource(source)
            standby.prepare()
            standby.playWhenReady = true
        }
        if (started.isFailure) {
            cancelStandby(clearPendingUi = true)
            zapTargetChannel = null
            playDirect(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory)
            return
        }

        standbyTimeoutJob = scope.launch {
            delay(10_000L)
            if (!swapped && playerHolder.standby === standby) {
                swapped = true
                cancelStandby(clearPendingUi = true)
                zapTargetChannel = null
                zapToastVisible = false
                showSyncToast("Timed out loading ${channel.name} — staying on ${currentChannel.name}")
            }
        }
    }

    fun applySyncOffsetForCurrentChannel(nextOffsetMs: Int, toastMessage: String) {
        val clamped = nextOffsetMs.coerceIn(-2000, 2000)
        val prevNeedsCustom = playerHolder.activeUsesCustomAudioSink
        val nextNeedsCustom = clamped > 0
        onSetSyncOffset(currentChannel.id, clamped)
        if (prevNeedsCustom != nextNeedsCustom) {
            val player = ensurePlayerForDelay(clamped.coerceAtLeast(0))
            val source = buildMediaSource(currentChannel)
            if (player != null && source != null) {
                isBuffering = true
                runCatching {
                    player.stop()
                    player.clearMediaItems()
                    player.setMediaSource(source)
                    player.prepare()
                    player.volume = 1f
                    player.playWhenReady = true
                }
            }
        } else {
            playerHolder.activeAudioDelay?.setDelayMs(clamped.coerceAtLeast(0))
        }
        showSyncToast(toastMessage)
        interactionTick++
    }

    fun switchToChannel(
        channel: IptvChannel,
        keepStep: Int = downStep,
        showToastIfHidden: Boolean = false,
        updateTapeFromJump: Boolean = true,
        direction: Int = 1,
        sourceMode: String = if (keepStep >= 2 && activeMode != "none") activeMode else "all",
        sourceCategory: String = stripCategory,
        debounce: Boolean = true
    ) {
        val dir = if (direction < 0) -1 else 1
        lastSwitchDir = dir
        errorSkipCountdown = null
        autoSkipCancelled = false

        if (playerError != null || playerHolder.active == null) {
            playDirect(channel, keepStep, showToastIfHidden, updateTapeFromJump, sourceMode, sourceCategory)
            return
        }

        if (channel.id == currentChannel.id) {
            zapDebounceJob?.cancel()
            zapDebounceJob = null
            cancelStandby(clearPendingUi = true)
            zapTargetChannel = null
            return
        }

        zapTargetChannel = channel
        if (showToastIfHidden && keepStep == 0) {
            zapToastVisible = true
            zapToastTick++
        }

        zapDebounceJob?.cancel()
        if (debounce) {
            zapDebounceJob = scope.launch {
                delay(220L)
                startSeamlessSwitch(
                    channel = channel,
                    keepStep = keepStep,
                    showToastIfHidden = showToastIfHidden,
                    updateTapeFromJump = updateTapeFromJump,
                    sourceMode = sourceMode,
                    sourceCategory = sourceCategory
                )
            }
        } else {
            startSeamlessSwitch(
                channel = channel,
                keepStep = keepStep,
                showToastIfHidden = showToastIfHidden,
                updateTapeFromJump = updateTapeFromJump,
                sourceMode = sourceMode,
                sourceCategory = sourceCategory
            )
        }
    }

    fun zapAll(delta: Int, keepStep: Int, showToast: Boolean = false) {
        if (orderedByCategory.isEmpty()) return
        val dir = if (delta < 0) -1 else 1
        val anchorId = zapTargetChannel?.id ?: pendingChannel?.id ?: currentChannel.id
        val idx = orderedByCategory.indexOfFirst { it.id == anchorId }
        val base = if (idx == -1) activeAllIdx else idx
        val nextIdx = (base + delta + orderedByCategory.size) % orderedByCategory.size
        val target = orderedByCategory.getOrNull(nextIdx) ?: return
        switchToChannel(
            target,
            keepStep = keepStep,
            showToastIfHidden = showToast,
            updateTapeFromJump = true,
            direction = dir,
            sourceMode = "all",
            sourceCategory = CatalogData.effectiveCategory(target, displayCategoryMap, brandByChannelId),
            debounce = true
        )
    }

    fun stepInActiveStrip(delta: Int) {
        val dir = if (delta < 0) -1 else 1
        val anchor = zapTargetChannel ?: pendingChannel ?: currentChannel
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
                if (target.id != currentChannel.id) {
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
        CrashDiagnostics.recordAction("Open channel ${initialChannel.name}")
        withFrameNanos { }
        runCatching { rootFocus.requestFocus() }
        playDirect(
            initialChannel,
            keepStep = 0,
            showToastIfHidden = true,
            updateTapeFromJump = false,
            sourceMode = "all",
            sourceCategory = CatalogData.effectiveCategory(initialChannel, displayCategoryMap, brandByChannelId),
            deferParentNotify = true
        )
    }

    // Safety timeout so unresponsive streams trigger the error card + auto-skip countdown
    LaunchedEffect(currentChannel.id, isBuffering, playerError) {
        if (!isBuffering || playerError != null) return@LaunchedEffect
        delay(12_000L)
        if (isBuffering && playerError == null) {
            isBuffering = false
            playerError = "Timed out loading stream."
            autoSkipCancelled = false
            if (downStep == 0) downStep = 1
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

    // Move focus to sibling leaf rootFocus BEFORE unmounting Step 1 buttons and serialize rapid presses
    fun transitionStep(nextStep: Int) {
        runCatching {
            transitionJob?.cancel()
            transitionJob = null
            if (nextStep == downStep) return
            CrashDiagnostics.recordAction("Player step $downStep->$nextStep (${currentChannel.name})")
            if (modeForStep(nextStep) == "category") {
                stripCategory = CatalogData.effectiveCategory(currentChannel, displayCategoryMap, brandByChannelId)
            }
            if (downStep == 1 && nextStep != 1) {
                syncPanelOpen = false
                transitionJob = scope.launch {
                    runCatching { rootFocus.requestFocus() }
                    withFrameNanos { }
                    downStep = nextStep
                }
            } else {
                downStep = nextStep
            }
        }.onFailure { err ->
            CrashDiagnostics.recordCaughtDiagnostic("transitionStep", err)
        }
    }

    // Ensure downStep stays within currently enabled steps if Settings changed
    LaunchedEffect(safeStep3Mode, safeStep4Mode) {
        val steps = computeEnabledStepNumbers(safeStep3Mode, safeStep4Mode)
        if (downStep > 0 && !steps.contains(downStep)) {
            transitionStep(steps.lastOrNull() ?: 0)
        }
    }

    // Safe deferred focus management across steps and error cards (sibling leaf rootFocus avoids parent-child conflicts)
    LaunchedEffect(downStep, playerError, rootLostFocusTick) {
        withFrameNanos { }
        withFrameNanos { }
        when {
            playerError != null && downStep != 1 -> {
                delay(24)
                runCatching { errorRetryFocus.requestFocus() }
            }
            downStep == 1 -> {
                delay(28)
                runCatching { firstControlFocus.requestFocus() }
            }
            else -> {
                runCatching { rootFocus.requestFocus() }
            }
        }
    }

    // Guard Android system Back press inside fullscreen player even if focus is temporarily shifting
    BackHandler {
        when {
            syncPanelOpen -> {
                syncPanelOpen = false
                interactionTick++
                scope.launch {
                    withFrameNanos { }
                    runCatching { firstControlFocus.requestFocus() }
                }
            }
            downStep > 0 -> transitionStep(0)
            else -> onClose()
        }
    }

    // Snap strip cleanly to the active channel without competing animations during rapid D-pad input
    LaunchedEffect(downStep, activeMode, stripCategory, localActiveIdx, windowedStripChannels.size) {
        if (downStep >= 2 && windowedStripChannels.isNotEmpty()) {
            withFrameNanos { }
            val scrollTarget = (localActiveIdx - 2).coerceIn(0, windowedStripChannels.lastIndex)
            runCatching { stripRowState.scrollToItem(scrollTarget) }
        }
    }

    // Auto-hide overlays smoothly while playing using user-selected duration (at least 15s while tuning sync)
    LaunchedEffect(downStep, interactionTick, isPlaying, playerError, controlsTimeoutSeconds, syncPanelOpen) {
        if (playerError != null || !isPlaying || downStep == 0) return@LaunchedEffect
        val baseMs = controlsTimeoutSeconds.coerceIn(5, 120) * 1000L
        val timeoutMs = if (syncPanelOpen) maxOf(baseMs, 15_000L) else baseMs
        delay(timeoutMs)
        transitionStep(0)
    }

    // Keep active audio processor offset synchronized when switching channels
    LaunchedEffect(currentChannel.id, currentSyncMs, activePlayer) {
        playerHolder.activeAudioDelay?.setDelayMs(currentSyncMs.coerceAtLeast(0))
    }

    // Manage focus cleanly when opening or closing the Sync panel
    LaunchedEffect(downStep, syncPanelOpen) {
        if (downStep != 1) {
            if (syncPanelOpen) syncPanelOpen = false
        } else if (syncPanelOpen) {
            withFrameNanos { }
            withFrameNanos { }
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
        isPlaying = player.playWhenReady
        isBuffering = player.playbackState == Player.STATE_BUFFERING
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                if (playerHolder.active !== player) return
                isPlaying = playing
                if (playing) isBuffering = false
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playerHolder.active !== player) return
                when (playbackState) {
                    Player.STATE_BUFFERING -> if (playerError == null) isBuffering = true
                    Player.STATE_READY -> isBuffering = false
                    Player.STATE_ENDED -> isBuffering = false
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (playerHolder.active !== player) return
                isBuffering = false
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

    // Release transition/debounce/timeout jobs, standby player, PlayerView surface, then active player
    DisposableEffect(Unit) {
        onDispose {
            transitionJob?.cancel()
            transitionJob = null
            zapDebounceJob?.cancel()
            zapDebounceJob = null
            cancelStandby(clearPendingUi = false)
            runCatching { playerHolder.playerView?.player = null }
            playerHolder.playerView = null
            releasePlayerSafely(playerHolder.active)
            playerHolder.active = null
            playerHolder.activeAudioDelay = null
            playerHolder.activeUsesCustomAudioSink = false
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                runCatching {
                    val native = keyEvent.nativeKeyEvent
                    val code = native.keyCode

                    // Consume matching ACTION_UP events when player navigation owns the key so Android TV View fallback never fires
                    if (native.action == KeyEvent.ACTION_UP) {
                        return@onPreviewKeyEvent when (code) {
                            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP -> !syncPanelOpen
                            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> downStep != 1
                            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> true
                            else -> false
                        }
                    }
                    if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                    CrashDiagnostics.recordAction("Player key=$code step=$downStep ch=${currentChannel.name}")
                    if (downStep > 0) interactionTick++

                    when (code) {
                        KeyEvent.KEYCODE_BACK -> {
                            when {
                                syncPanelOpen -> {
                                    syncPanelOpen = false
                                    interactionTick++
                                    scope.launch {
                                        withFrameNanos { }
                                        runCatching { firstControlFocus.requestFocus() }
                                    }
                                    true
                                }
                                downStep > 0 -> {
                                    transitionStep(0)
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
                            if (downStep == 0) transitionStep(1)
                            interactionTick++
                            true
                        }
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            when (downStep) {
                                0 -> true
                                1 -> {
                                    transitionStep(0)
                                    true
                                }
                                else -> {
                                    val steps = computeEnabledStepNumbers(currentStep3Mode, currentStep4Mode)
                                    val pos = steps.indexOf(downStep)
                                    transitionStep(if (pos > 0) steps[pos - 1] else 0)
                                    true
                                }
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (syncPanelOpen) return@onPreviewKeyEvent false
                            zapToastVisible = false
                            val steps = computeEnabledStepNumbers(currentStep3Mode, currentStep4Mode)
                            if (downStep == 0) {
                                transitionStep(1)
                            } else {
                                val pos = steps.indexOf(downStep)
                                val nextStep = if (pos >= 0 && pos < steps.lastIndex) steps[pos + 1] else downStep
                                transitionStep(nextStep)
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
                                    transitionStep(1)
                                    true
                                }
                                1 -> false
                                else -> {
                                    transitionStep(0)
                                    true
                                }
                            }
                        }
                        else -> false
                    }
                }.getOrElse { err ->
                    CrashDiagnostics.recordCaughtDiagnostic("PlayerKeyEvent", err)
                    true
                }
            }
    ) {
        // Dedicated 1dp sibling leaf focus anchor so rootFocus is NEVER an ancestor of Step 1 or Error buttons
        Box(
            modifier = Modifier
                .size(1.dp)
                .align(Alignment.TopStart)
                .focusRequester(rootFocus)
                .focusProperties { canFocus = (downStep != 1 && playerError == null) }
                .onFocusChanged { state ->
                    if (!state.hasFocus && downStep != 1 && playerError == null) {
                        rootLostFocusTick++
                    }
                }
                .focusable()
        )

        // Video surface binds to the single active ExoPlayer and blocks Compose/View D-pad focus stealing
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = activePlayer
                    useController = false
                    keepScreenOn = true
                    setKeepContentOnPlayerReset(true)
                    setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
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
            modifier = Modifier
                .fillMaxSize()
                .focusProperties { canFocus = false }
        )

        // Corner channel toast (also shows seamless preload status while keeping current channel live)
        val loadingTarget = pendingChannel ?: zapTargetChannel
        if ((zapToastVisible || loadingTarget != null) && downStep == 0 && playerError == null) {
            val isPreloading = loadingTarget != null && loadingTarget.id != currentChannel.id
            PlayerZapToastOverlay(
                channelName = if (isPreloading) loadingTarget!!.name else currentChannel.name,
                subtitle = if (isPreloading) {
                    "Loading next channel…"
                } else {
                    "$currentEffectiveCategory · ${inCategoryIdx + 1}/${currentCategoryChannels.size.coerceAtLeast(1)} · All ${activeAllIdx + 1}/${orderedByCategory.size}"
                },
                accent = accent,
                isLoading = isPreloading,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(24.dp)
            )
        }

        // Lightweight directional buffering indicator (also displays next channel name while preloading seamlessly)
        if ((isBuffering || (loadingTarget != null && loadingTarget.id != currentChannel.id)) && playerError == null) {
            val targetName = loadingTarget?.takeIf { it.id != currentChannel.id }?.name ?: currentChannel.name
            PlayerBufferingOverlay(
                channelName = targetName,
                switchDir = lastSwitchDir,
                modifier = Modifier
                    .align(if (lastSwitchDir >= 0) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 24.dp)
            )
        }

        // Subtle inline notice (sync feedback or seamless-switch error keeping live channel playing)
        if (!syncStatusMsg.isNullOrBlank() && downStep == 0 && playerError == null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xDC111118))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = syncStatusMsg ?: "",
                    color = CinemaText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Error card with configurable auto-skip countdown + overlay button visibility
        val errText = playerError
        if (errText != null) {
            PlayerErrorOverlay(
                errorText = errText,
                errorListLabel = errorListLabel,
                nextTargetName = errorSkipTarget?.name,
                countdownSec = errorSkipCountdown,
                errorSkipSeconds = errorSkipSeconds,
                autoSkipCancelled = autoSkipCancelled,
                showStayHereButton = showStayHereButton,
                showSkipNowButton = showSkipNowButton,
                accent = accent,
                retryFocusRequester = errorRetryFocus,
                onStayHere = {
                    autoSkipCancelled = true
                    errorSkipCountdown = null
                },
                onRetry = {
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
                },
                onSkipNext = {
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
                },
                onClose = onClose,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Stepped Bottom Overlay — modular composables & solid translucent backdrop avoid gradient list allocations and giant-function Compose compiler pressure
        if (downStep > 0) {
            val step1Meta = "${currentChannel.playlistName} · $currentEffectiveCategory" +
                if (epg != null) " · ${epg.now.title} (${CatalogData.formatTimeRange(epg.now.startMs, epg.now.stopMs)})"
                else " · Up: hide · Down: ${modeTitle(modeForStep(2))}"

            val stripTitle = when (activeMode) {
                "recent" -> "Recent Channels"
                "frequent" -> "Most Frequently Watched"
                "favorite" -> "Favorite Channels"
                "category" -> "Category · $stripCategory"
                "all" -> "All Channels · $currentEffectiveCategory (${inCategoryIdx + 1}/${currentCategoryChannels.size.coerceAtLeast(1)})"
                else -> ""
            }
            val stripMeta = when (activeMode) {
                "recent" -> "${activeStripIdx + 1}/${activeStripChannels.size} · ← prev · → next"
                "category" -> "${activeStripIdx + 1}/${activeStripChannels.size} · ${if (categoryNames.size > 1) "← prev cat · → next cat" else "← prev · → next"}"
                else -> "${activeStripIdx + 1}/${activeStripChannels.size} · ← / → switch"
            }

            PlayerBottomOverlay(
                downStep = downStep,
                syncPanelOpen = syncPanelOpen,
                currentChannel = currentChannel,
                currentSyncMs = currentSyncMs,
                syncStatusMsg = syncStatusMsg,
                syncAutoFocus = syncAutoFocus,
                firstControlFocus = firstControlFocus,
                isPlaying = isPlaying,
                isFav = isFav,
                epgProgress = epg?.progressFraction,
                step1Meta = step1Meta,
                activeMode = activeMode,
                stripTitle = stripTitle,
                stripMeta = stripMeta,
                windowedStripChannels = windowedStripChannels,
                windowStart = windowStart,
                activeStripIdx = activeStripIdx,
                activeStripLastIndex = activeStripChannels.lastIndex,
                watchCounts = watchCounts,
                favoriteIds = favoriteIds,
                epgMap = epgMap,
                displayCategoryMap = displayCategoryMap,
                brandByChannelId = brandByChannelId,
                stripRowState = stripRowState,
                safeStep2Mode = safeStep2Mode,
                safeStep3Mode = safeStep3Mode,
                safeStep4Mode = safeStep4Mode,
                accent = accent,
                onAutoSyncReset = {
                    applySyncOffsetForCurrentChannel(0, "Auto-synced live stream. Fine-tune if still off.")
                    runCatching {
                        activePlayer?.let { p ->
                            p.seekToDefaultPosition()
                            p.prepare()
                            p.playWhenReady = true
                        }
                    }
                },
                onAdjustSync = { delta ->
                    val next = (currentSyncMs + delta).coerceIn(-2000, 2000)
                    val msg = when {
                        next > 0 -> "Audio delayed +${next}ms for this channel."
                        next == 0 -> "Reset sync to 0ms for this channel."
                        else -> "Saved ${next}ms for this channel. On live TV, try Auto Sync or Audio +ms."
                    }
                    applySyncOffsetForCurrentChannel(next, msg)
                },
                onResetSync = {
                    applySyncOffsetForCurrentChannel(0, "Reset sync to 0ms for this channel.")
                },
                onDoneSync = {
                    syncPanelOpen = false
                    interactionTick++
                    scope.launch {
                        withFrameNanos { }
                        runCatching { firstControlFocus.requestFocus() }
                    }
                },
                onTogglePlay = {
                    activePlayer?.let { it.playWhenReady = !it.playWhenReady }
                    interactionTick++
                },
                onToggleSyncPanel = {
                    syncPanelOpen = !syncPanelOpen
                    interactionTick++
                },
                onToggleFavorite = {
                    onToggleFavorite(currentChannel.id)
                    interactionTick++
                },
                onHideChannel = { hideCurrentAndGoNext() },
                onClose = onClose,
                onSelectStripChannel = { ch, globalIdx ->
                    val clickDir = if (globalIdx < activeStripIdx) -1 else 1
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
                },
                onSelectStep = { stepNum ->
                    transitionStep(stepNum)
                    interactionTick++
                },
                modifier = Modifier.align(Alignment.BottomStart)
            )
        }
    }
}

@Composable
private fun PlayerZapToastOverlay(
    channelName: String,
    subtitle: String,
    accent: Color,
    isLoading: Boolean = false,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xDD0E0E14))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        if (isLoading) {
            LoadingCircleSpinner(
                size = 15.dp,
                color = accent,
                trackColor = Color.White.copy(alpha = 0.22f)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
        }
        Column {
            Text(
                text = channelName,
                color = CinemaText,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = CinemaMuted,
                fontSize = 11.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun PlayerBufferingOverlay(
    channelName: String,
    switchDir: Int,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0x660A0A12))
                .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                LoadingCircleSpinner(size = 40.dp, color = Color.White, trackColor = Color.White.copy(alpha = 0.24f))
                Text(
                    text = if (switchDir >= 0) "→" else "←",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = channelName,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Loading…",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 10.sp
            )
        }
    }
}

@Composable
private fun PlayerErrorOverlay(
    errorText: String,
    errorListLabel: String,
    nextTargetName: String?,
    countdownSec: Int?,
    errorSkipSeconds: Int,
    autoSkipCancelled: Boolean,
    showStayHereButton: Boolean,
    showSkipNowButton: Boolean,
    accent: Color,
    retryFocusRequester: FocusRequester,
    onStayHere: () -> Unit,
    onRetry: () -> Unit,
    onSkipNext: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeErrorMax = errorSkipSeconds.coerceAtLeast(1).toFloat()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x99101016))
            .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
            .padding(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = errorText, color = CinemaText, fontSize = 14.sp)
            if (countdownSec != null && !autoSkipCancelled && errorSkipSeconds > 0 && nextTargetName != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.width(300.dp)
                ) {
                    Text(
                        text = "Next in $errorListLabel: $nextTargetName in ${countdownSec}s...",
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
                                .fillMaxWidth((countdownSec / safeErrorMax).coerceIn(0f, 1f))
                                .background(accent)
                        )
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showStayHereButton && countdownSec != null && !autoSkipCancelled && nextTargetName != null) {
                    TvActionButton(label = "Stay here (${countdownSec}s)", onClick = onStayHere)
                }
                TvActionButton(
                    label = "Retry",
                    primary = true,
                    accent = accent,
                    modifier = Modifier.focusRequester(retryFocusRequester),
                    onClick = onRetry
                )
                if (showSkipNowButton) {
                    TvActionButton(label = "Next in $errorListLabel", onClick = onSkipNext)
                }
                TvActionButton(label = "Close", onClick = onClose)
            }
        }
    }
}

@Composable
private fun PlayerBottomOverlay(
    downStep: Int,
    syncPanelOpen: Boolean,
    currentChannel: IptvChannel,
    currentSyncMs: Int,
    syncStatusMsg: String?,
    syncAutoFocus: FocusRequester,
    firstControlFocus: FocusRequester,
    isPlaying: Boolean,
    isFav: Boolean,
    epgProgress: Float?,
    step1Meta: String,
    activeMode: String,
    stripTitle: String,
    stripMeta: String,
    windowedStripChannels: List<IptvChannel>,
    windowStart: Int,
    activeStripIdx: Int,
    activeStripLastIndex: Int,
    watchCounts: Map<String, Int>,
    favoriteIds: Set<String>,
    epgMap: Map<String, List<EpgProgram>>,
    displayCategoryMap: Map<String, String>,
    brandByChannelId: Map<String, String>,
    stripRowState: androidx.compose.foundation.lazy.LazyListState,
    safeStep2Mode: String,
    safeStep3Mode: String,
    safeStep4Mode: String,
    accent: Color,
    onAutoSyncReset: () -> Unit,
    onAdjustSync: (Int) -> Unit,
    onResetSync: () -> Unit,
    onDoneSync: () -> Unit,
    onTogglePlay: () -> Unit,
    onToggleSyncPanel: () -> Unit,
    onToggleFavorite: () -> Unit,
    onHideChannel: () -> Unit,
    onClose: () -> Unit,
    onSelectStripChannel: (IptvChannel, Int) -> Unit,
    onSelectStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(0xD207070B))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color.White.copy(alpha = 0.08f))
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (downStep == 1) {
                if (syncPanelOpen) {
                    PlayerSyncPanel(
                        channelName = currentChannel.name,
                        currentSyncMs = currentSyncMs,
                        syncStatusMsg = syncStatusMsg,
                        accent = accent,
                        syncAutoFocus = syncAutoFocus,
                        onAutoSyncReset = onAutoSyncReset,
                        onAdjustSync = onAdjustSync,
                        onResetSync = onResetSync,
                        onDone = onDoneSync
                    )
                }

                PlayerStep1MenuBar(
                    channelName = currentChannel.name,
                    metaText = step1Meta,
                    isPlaying = isPlaying,
                    isFav = isFav,
                    syncPanelOpen = syncPanelOpen,
                    currentSyncMs = currentSyncMs,
                    epgProgress = epgProgress,
                    accent = accent,
                    firstControlFocus = firstControlFocus,
                    onTogglePlay = onTogglePlay,
                    onToggleSyncPanel = onToggleSyncPanel,
                    onToggleFavorite = onToggleFavorite,
                    onHideChannel = onHideChannel,
                    onClose = onClose
                )
            }

            if (downStep >= 2 && activeMode != "none") {
                PlayerDynamicStripSection(
                    title = stripTitle,
                    meta = stripMeta,
                    windowedStripChannels = windowedStripChannels,
                    windowStart = windowStart,
                    activeStripIdx = activeStripIdx,
                    activeStripLastIndex = activeStripLastIndex,
                    activeMode = activeMode,
                    currentChannelId = currentChannel.id,
                    watchCounts = watchCounts,
                    favoriteIds = favoriteIds,
                    epgMap = epgMap,
                    displayCategoryMap = displayCategoryMap,
                    brandByChannelId = brandByChannelId,
                    stripRowState = stripRowState,
                    accent = accent,
                    onSelectChannel = onSelectStripChannel
                )
            }

            PlayerStepIndicatorBar(
                downStep = downStep,
                step2Mode = safeStep2Mode,
                step3Mode = safeStep3Mode,
                step4Mode = safeStep4Mode,
                accent = accent,
                onSelectStep = { stepNum, _ -> onSelectStep(stepNum) }
            )
        }
    }
}

@Composable
private fun PlayerSyncPanel(
    channelName: String,
    currentSyncMs: Int,
    syncStatusMsg: String?,
    accent: Color,
    syncAutoFocus: FocusRequester,
    onAutoSyncReset: () -> Unit,
    onAdjustSync: (Int) -> Unit,
    onResetSync: () -> Unit,
    onDone: () -> Unit
) {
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
                    text = "Audio / Video Sync · $channelName",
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
                .horizontalScroll(rememberScrollState())
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvActionButton(
                label = "Auto Sync",
                primary = true,
                accent = accent,
                modifier = Modifier.focusRequester(syncAutoFocus),
                onClick = onAutoSyncReset
            )
            TvActionButton(label = "Video +200ms", onClick = { onAdjustSync(-200) })
            TvActionButton(label = "Video +50ms", onClick = { onAdjustSync(-50) })
            TvActionButton(label = "Reset 0ms", onClick = onResetSync)
            TvActionButton(label = "Audio +50ms", onClick = { onAdjustSync(50) })
            TvActionButton(label = "Audio +200ms", onClick = { onAdjustSync(200) })
            TvActionButton(label = "Done", onClick = onDone)
        }
    }
}

@Composable
private fun PlayerStep1MenuBar(
    channelName: String,
    metaText: String,
    isPlaying: Boolean,
    isFav: Boolean,
    syncPanelOpen: Boolean,
    currentSyncMs: Int,
    epgProgress: Float?,
    accent: Color,
    firstControlFocus: FocusRequester,
    onTogglePlay: () -> Unit,
    onToggleSyncPanel: () -> Unit,
    onToggleFavorite: () -> Unit,
    onHideChannel: () -> Unit,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = channelName,
                color = CinemaText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = metaText,
                color = CinemaMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TvActionButton(
                label = if (isPlaying) "Pause" else "Play",
                primary = true,
                compact = true,
                accent = accent,
                onClick = onTogglePlay,
                modifier = Modifier.focusRequester(firstControlFocus)
            )
            TvActionButton(
                label = when {
                    currentSyncMs == 0 -> "Sync"
                    currentSyncMs > 0 -> "Aud +${currentSyncMs}ms"
                    else -> "Vid +${kotlin.math.abs(currentSyncMs)}ms"
                },
                primary = syncPanelOpen || currentSyncMs != 0,
                compact = true,
                accent = accent,
                onClick = onToggleSyncPanel
            )
            TvActionButton(
                label = if (isFav) "Favorited" else "Favorite",
                primary = isFav,
                compact = true,
                accent = Color(0xFFD97706),
                iconTint = if (isFav) Color(0xFFFDE68A) else Color.White,
                leadingIcon = { tint -> StarVectorIcon(filled = isFav, color = tint) },
                onClick = onToggleFavorite
            )
            TvActionButton(
                label = "Hide Channel",
                compact = true,
                leadingIcon = { tint -> EyeOffVectorIcon(color = tint) },
                onClick = onHideChannel
            )
            TvActionButton(label = "Exit", compact = true, onClick = onClose)
        }
    }

    if (epgProgress != null) {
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
                    .fillMaxWidth(safeProgressFraction(epgProgress))
                    .background(accent)
            )
        }
    }
}

@Composable
private fun PlayerDynamicStripSection(
    title: String,
    meta: String,
    windowedStripChannels: List<IptvChannel>,
    windowStart: Int,
    activeStripIdx: Int,
    activeStripLastIndex: Int,
    activeMode: String,
    currentChannelId: String,
    watchCounts: Map<String, Int>,
    favoriteIds: Set<String>,
    epgMap: Map<String, List<EpgProgram>>,
    displayCategoryMap: Map<String, String>,
    brandByChannelId: Map<String, String>,
    stripRowState: androidx.compose.foundation.lazy.LazyListState,
    accent: Color,
    onSelectChannel: (IptvChannel, Int) -> Unit
) {
    StripHeader(title = title, meta = meta, accent = accent)

    LazyRow(
        state = stripRowState,
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .focusProperties { canFocus = false }
    ) {
        itemsIndexed(windowedStripChannels, key = { _, ch -> ch.id }) { localIdx, ch ->
            val globalIdx = windowStart + localIdx
            val isRunning = ch.id == currentChannelId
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
                    globalIdx == activeStripLastIndex -> "LAST"
                    else -> null
                }
                "all" -> if (isRunning) "PLAYING" else CatalogData.effectiveCategory(ch, displayCategoryMap, brandByChannelId)
                else -> null
            }
            val chEpg = remember(ch.id, epgMap) { CatalogData.findEpgSnapshot(ch, epgMap) }
            StripChannelCard(
                channel = ch,
                isRunning = isRunning,
                badge = badge,
                epg = chEpg,
                accent = accent,
                onClick = { onSelectChannel(ch, globalIdx) }
            )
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
            .pointerInput(onClick) { detectTapGestures { onClick() } }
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
    val seedColor = remember(channel.name) { Color(CatalogData.colorFor(channel.name)) }
    val logoRequest = remember(channel.logoUrl, context) {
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
            .pointerInput(onClick) { detectTapGestures { onClick() } }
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
                            .fillMaxWidth(safeProgressFraction(epg.progressFraction))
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
