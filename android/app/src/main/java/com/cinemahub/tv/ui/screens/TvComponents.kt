package com.cinemahub.tv.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalContext
import coil.request.ImageRequest
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.ChannelStatus
import com.cinemahub.tv.data.EpgSnapshot
import com.cinemahub.tv.data.IptvChannel
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.cinemahub.tv.data.CrashReport
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaSurface
import com.cinemahub.tv.ui.theme.CinemaSurfaceVariant
import com.cinemahub.tv.ui.theme.CinemaText

val IncognitoAccent = Color(0xFF818CF8)
val IncognitoSurface = Color(0xFF13131B)
val IncognitoCanvas = Color(0xFF0B0B12)

@Composable
fun TvActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    compact: Boolean = false,
    translucent: Boolean = false,
    accent: Color = CinemaRed,
    iconTint: Color? = null,
    leadingIcon: (@Composable (Color) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.03f else 1f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "btn_scale"
    )
    // Crisp YouTube TV flat-matte style: solid white pill with dark ink on focus, zero layout shift
    val bg by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF5F5F8)
            primary -> accent
            translucent -> Color.White.copy(alpha = 0.14f)
            else -> Color(0xFF252530)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "btn_bg"
    )
    val fg by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFF0E0E12)
            primary -> Color.White
            else -> Color(0xFFEEEEF5)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "btn_fg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            focused -> Color.White
            primary -> Color.Transparent
            else -> Color.White.copy(alpha = 0.10f)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "btn_border"
    )

    val hPad = if (compact) 14.dp else 18.dp
    val vPad = if (compact) 7.dp else 9.dp
    val fontSize = if (compact) 12.sp else 13.sp

    Box(
        modifier = modifier
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(
                width = 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(999.dp)
            )
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = hPad, vertical = vPad),
        contentAlignment = Alignment.Center
    ) {
        if (leadingIcon != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                leadingIcon(if (focused) Color(0xFF0F0F0F) else (iconTint ?: fg))
                Text(
                    text = label,
                    color = fg,
                    fontSize = fontSize,
                    fontWeight = if (primary || focused) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        } else {
            Text(
                text = label,
                color = fg,
                fontSize = fontSize,
                fontWeight = if (primary || focused) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
fun TvFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    accent: Color = CinemaText,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.03f else 1f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "chip_scale"
    )
    val bg by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF5F5F8)
            selected -> accent
            else -> Color(0xFF22222C)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (focused || selected) Color(0xFF0E0E12) else CinemaText,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "chip_fg"
    )

    Box(
        modifier = modifier
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(
                width = 1.dp,
                color = if (focused) Color.White else if (selected) Color.Transparent else Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(999.dp)
            )
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * Clean YouTube-TV style channel card.
 * No cluttering favorite/remove buttons on the thumbnail — holding OK / Enter
 * (or pressing Menu) opens the sleek action menu with Favorite, Remove, and Hide options.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun YouTubeChannelCard(
    channel: IptvChannel,
    isFavorite: Boolean,
    epg: EpgSnapshot?,
    small: Boolean = false,
    size: String = if (small) "small" else "medium",
    incognito: Boolean = false,
    subtitleExtra: String? = null,
    onRemove: (() -> Unit)? = null,
    onWatch: () -> Unit,
    onToggleFavorite: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var cardFocused by remember { mutableStateOf(false) }
    var longPressTriggered by remember { mutableStateOf(false) }

    val resolvedSize = if (size == "small" || small) "small" else if (size == "large") "large" else "medium"
    val isSmall = resolvedSize == "small"
    val isLarge = resolvedSize == "large"

    val seedColor = remember(channel.name, channel.category) {
        Color(CatalogData.colorFor("${channel.name}:${channel.category}"))
    }
    val initials = remember(channel.name) { CatalogData.initialsFor(channel.name) }
    val accentColor = if (incognito) IncognitoAccent else CinemaRed
    val cornerRadius = when {
        isSmall -> 10.dp
        isLarge -> 14.dp
        else -> 12.dp
    }

    val scale by animateFloatAsState(
        targetValue = if (cardFocused) 1.03f else 1f,
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "card_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (cardFocused) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        label = "card_border"
    )
    val logoRequest = remember(channel.logoUrl, resolvedSize) {
        if (channel.logoUrl.isNullOrBlank()) null
        else ImageRequest.Builder(context)
            .data(channel.logoUrl)
            .size(
                when {
                    isSmall -> 220
                    isLarge -> 420
                    else -> 320
                },
                when {
                    isSmall -> 124
                    isLarge -> 236
                    else -> 180
                }
            )
            .crossfade(false)
            .build()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .zIndex(if (cardFocused) 3f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged { cardFocused = it.hasFocus }
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                val isOk = native.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    native.keyCode == KeyEvent.KEYCODE_ENTER
                if (native.keyCode == KeyEvent.KEYCODE_MENU && native.action == KeyEvent.ACTION_DOWN) {
                    if (onLongPress != null) {
                        onLongPress()
                        return@onPreviewKeyEvent true
                    }
                }
                if (isOk && onLongPress != null) {
                    if (native.action == KeyEvent.ACTION_DOWN && (native.isLongPress || native.repeatCount >= 1)) {
                        if (!longPressTriggered) {
                            longPressTriggered = true
                            onLongPress()
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (native.action == KeyEvent.ACTION_DOWN && longPressTriggered) {
                        return@onPreviewKeyEvent true
                    }
                    if (native.action == KeyEvent.ACTION_UP && longPressTriggered) {
                        longPressTriggered = false
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
            .combinedClickable(
                onClick = onWatch,
                onLongClick = onLongPress
            )
    ) {
        // 16:9 Thumbnail with crisp YouTube TV white focus border (zero layout shift) & live schedule overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(cornerRadius))
                .background(
                    Brush.radialGradient(
                        colors = listOf(seedColor.copy(alpha = 0.40f), Color(0xFF141418))
                    )
                )
                .border(
                    width = if (cardFocused) 2.5.dp else 1.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(cornerRadius)
                )
        ) {
                if (logoRequest != null) {
                    AsyncImage(
                        model = logoRequest,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.68f)
                            .fillMaxHeight(0.62f)
                    )
                } else {
                    Text(
                        text = initials,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = when {
                            isSmall -> 18.sp
                            isLarge -> 28.sp
                            else -> 24.sp
                        },
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }

                // Subtle favorite indicator dot/star inside top-left ONLY when favorited (not a clickable button)
                if (isFavorite) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "★",
                            color = Color(0xFFFBBF24),
                            fontSize = if (isSmall) 9.sp else 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // LIVE badge
                val tagText = when (channel.status) {
                    ChannelStatus.WORKING -> "LIVE"
                    ChannelStatus.RESTRICTED -> "LAN"
                    ChannelStatus.OFFLINE -> "OFF"
                    ChannelStatus.UNTESTED -> "TV"
                }
                val tagBg = when (channel.status) {
                    ChannelStatus.WORKING -> accentColor
                    ChannelStatus.RESTRICTED -> Color(0xFFD97706)
                    else -> Color.Black.copy(alpha = 0.78f)
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(tagBg)
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = tagText,
                        color = Color.White,
                        fontSize = when {
                            isSmall -> 8.sp
                            isLarge -> 10.sp
                            else -> 9.sp
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                // Live running show & time range displayed directly on the thumbnail when real XMLTV data exists
                if (epg != null) {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color.Transparent, Color(0xDD000000))
                                )
                            )
                            .padding(start = 7.dp, end = 7.dp, top = 12.dp, bottom = 5.dp)
                    ) {
                        Text(
                            text = "${epg.now.title} · ${CatalogData.formatTimeRange(epg.now.startMs, epg.now.stopMs)}",
                            color = Color.White,
                            fontSize = when {
                                isSmall -> 9.sp
                                isLarge -> 11.sp
                                else -> 10.sp
                            },
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 3.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.25f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(if (epg.progressFraction.isFinite()) epg.progressFraction.coerceIn(0f, 1f) else 0f)
                                    .background(accentColor)
                            )
                        }
                }
            }
        }

        // Bottom YouTube-style metadata row (clean — no extra buttons)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    top = when {
                        isSmall -> 5.dp
                        isLarge -> 10.dp
                        else -> 8.dp
                    },
                    start = 3.dp,
                    end = 3.dp
                ),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(if (isSmall) 6.dp else if (isLarge) 10.dp else 8.dp)
        ) {
            if (!isSmall) {
                Box(
                    modifier = Modifier
                        .size(if (isLarge) 32.dp else 28.dp)
                        .clip(CircleShape)
                        .background(seedColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        color = Color.White,
                        fontSize = if (isLarge) 11.sp else 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = if (cardFocused) Color.White else CinemaText,
                    fontSize = when {
                        isSmall -> 12.sp
                        isLarge -> 15.5.sp
                        else -> 14.sp
                    },
                    fontWeight = if (cardFocused) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildString {
                    append(channel.playlistName)
                    append(" · ")
                    append(channel.category)
                    if (channel.latencyMs != null && channel.status == ChannelStatus.WORKING) {
                        append(" · ${channel.latencyMs}ms")
                    }
                    if (!subtitleExtra.isNullOrBlank()) {
                        append(" · $subtitleExtra")
                    }
                }
                Text(
                    text = meta,
                    color = CinemaMuted,
                    fontSize = when {
                        isSmall -> 10.sp
                        isLarge -> 12.sp
                        else -> 11.sp
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Long-press OK action sheet for any channel card.
 */
@Composable
fun ChannelActionDialog(
    channel: IptvChannel,
    isFavorite: Boolean,
    accent: Color = CinemaRed,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemoveRecent: (() -> Unit)? = null,
    onRemoveFrequent: (() -> Unit)? = null,
    onHide: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    // Guard against the trailing ACTION_UP / repeat ACTION_DOWN from the long-press OK that opened this dialog
    var acceptClicks by remember(channel.id) { mutableStateOf(false) }
    var sawFreshDown by remember(channel.id) { mutableStateOf(false) }

    LaunchedEffect(channel.id) {
        kotlinx.coroutines.delay(90)
        runCatching { firstFocus.requestFocus() }
        kotlinx.coroutines.delay(320)
        acceptClicks = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(50f)
            .background(Color(0x38000000))
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                val isOk = native.keyCode == KeyEvent.KEYCODE_DPAD_CENTER ||
                    native.keyCode == KeyEvent.KEYCODE_ENTER
                if (native.action == KeyEvent.ACTION_DOWN && native.keyCode == KeyEvent.KEYCODE_BACK) {
                    onDismiss()
                    return@onPreviewKeyEvent true
                }
                if (isOk) {
                    // Wait until any leftover hold repeat/release finishes and the user presses OK fresh
                    if (native.action == KeyEvent.ACTION_DOWN) {
                        if (native.repeatCount == 0 && acceptClicks) {
                            sawFreshDown = true
                            return@onPreviewKeyEvent false
                        }
                        return@onPreviewKeyEvent true
                    }
                    if (native.action == KeyEvent.ACTION_UP) {
                        if (!acceptClicks || !sawFreshDown) {
                            return@onPreviewKeyEvent true
                        }
                        sawFreshDown = false
                        return@onPreviewKeyEvent false
                    }
                }
                false
            }
            .focusProperties { canFocus = false }
            .clickable(onClick = { if (acceptClicks) onDismiss() }),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(360.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0x85191414))
                .border(1.5.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                .clickable(enabled = false, onClick = {})
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = channel.name,
                    color = CinemaText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${channel.playlistName} · ${channel.category}",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            TvActionButton(
                label = "Play Now",
                primary = true,
                accent = accent,
                onClick = {
                    if (!acceptClicks) return@TvActionButton
                    onPlay()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().focusRequester(firstFocus)
            )
            TvActionButton(
                label = if (isFavorite) "Remove from Favorites" else "Move to Favorites",
                translucent = true,
                iconTint = if (isFavorite) Color(0xFFFBBF24) else Color.White,
                leadingIcon = { tint -> StarVectorIcon(filled = isFavorite, color = tint) },
                onClick = {
                    if (!acceptClicks) return@TvActionButton
                    onToggleFavorite()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            )
            if (onRemoveRecent != null) {
                TvActionButton(
                    label = "Remove from Recently Watched",
                    translucent = true,
                    onClick = {
                        if (!acceptClicks) return@TvActionButton
                        onRemoveRecent()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (onRemoveFrequent != null) {
                TvActionButton(
                    label = "Remove from Frequently Watched",
                    translucent = true,
                    onClick = {
                        if (!acceptClicks) return@TvActionButton
                        onRemoveFrequent()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (onHide != null) {
                TvActionButton(
                    label = "Hide Channel",
                    translucent = true,
                    leadingIcon = { tint -> EyeOffVectorIcon(color = tint) },
                    onClick = {
                        if (!acceptClicks) return@TvActionButton
                        onHide()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            TvActionButton(
                label = "Cancel",
                translucent = true,
                onClick = { if (acceptClicks) onDismiss() },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun StarVectorIcon(
    filled: Boolean,
    color: Color,
    modifier: Modifier = Modifier.size(15.dp)
) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val cx = w / 2f
        val cy = h / 2f
        val outerR = minOf(w, h) * 0.48f
        val innerR = outerR * 0.44f
        val path = androidx.compose.ui.graphics.Path()
        for (i in 0 until 10) {
            val angle = Math.toRadians((-90 + i * 36).toDouble())
            val r = if (i % 2 == 0) outerR else innerR
            val x = cx + (r * kotlin.math.cos(angle)).toFloat()
            val y = cy + (r * kotlin.math.sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        if (filled) {
            drawPath(path = path, color = color)
        } else {
            drawPath(
                path = path,
                color = color,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.8.dp.toPx())
            )
        }
    }
}

@Composable
fun EyeOffVectorIcon(
    color: Color,
    modifier: Modifier = Modifier.size(15.dp)
) {
    androidx.compose.foundation.Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val stroke = 1.7.dp.toPx()
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            quadraticTo(w * 0.50f, h * 0.14f, w * 0.92f, h * 0.50f)
            quadraticTo(w * 0.50f, h * 0.86f, w * 0.08f, h * 0.50f)
            close()
        }
        drawPath(
            path = path,
            color = color,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = stroke,
                cap = androidx.compose.ui.graphics.StrokeCap.Round
            )
        )
        drawCircle(
            color = color,
            radius = minOf(w, h) * 0.14f,
            center = androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.50f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke)
        )
        drawLine(
            color = color,
            start = androidx.compose.ui.geometry.Offset(w * 0.18f, h * 0.18f),
            end = androidx.compose.ui.geometry.Offset(w * 0.82f, h * 0.82f),
            strokeWidth = stroke,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
}

@Composable
fun ScanProgressBanner(
    label: String,
    checked: Int,
    total: Int,
    accent: Color = CinemaRed,
    onCancel: () -> Unit,
    onCancelFocusChanged: (Boolean) -> Unit = {}
) {
    val pct = if (total > 0) (checked.toFloat() / total.toFloat()).coerceIn(0.03f, 1f) else 0.08f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CinemaSurface)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, color = CinemaText, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$checked / $total",
                    color = CinemaMuted,
                    fontSize = 12.sp
                )
                TvActionButton(
                    label = "Stop",
                    onClick = onCancel,
                    modifier = Modifier.onFocusChanged { onCancelFocusChanged(it.hasFocus) }
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.12f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(if (pct.isFinite()) pct.coerceIn(0f, 1f) else 0.08f)
                    .background(accent)
            )
        }
    }
}

@Composable
fun EmptyNoticeCard(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(CinemaSurface)
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text = title, color = CinemaText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(text = message, color = CinemaMuted, fontSize = 13.sp)
        if (actionLabel != null && onAction != null) {
            Box(modifier = Modifier.width(4.dp).height(4.dp))
            TvActionButton(label = actionLabel, primary = true, onClick = onAction)
        }
    }
}

@Composable
fun CrashReportDialog(
    report: CrashReport,
    onClearLog: () -> Unit,
    onDismiss: () -> Unit
) {
    val dismissFocus = remember { FocusRequester() }
    var showTrace by remember { mutableStateOf(false) }

    LaunchedEffect(report.timestamp, report.code) {
        kotlinx.coroutines.delay(90)
        runCatching { dismissFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(70f)
            .background(Color(0xB8000000))
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action == KeyEvent.ACTION_DOWN && native.keyCode == KeyEvent.KEYCODE_BACK) {
                    onDismiss()
                    return@onPreviewKeyEvent true
                }
                false
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(620.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF15151E))
                .border(1.5.dp, Color(0x66EF4444), RoundedCornerShape(16.dp))
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFDC2626))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "CRASH CODE: ${report.code}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (report.timestamp.isNotBlank()) {
                    Text(
                        text = report.timestamp,
                        color = CinemaMuted,
                        fontSize = 11.sp
                    )
                }
            }

            Text(
                text = "Previous App Crash Detected",
                color = CinemaText,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = report.summary,
                color = Color(0xFFFDE68A),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0D0D14))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (report.lastAction.isNotBlank()) {
                    Text(
                        text = "Last action: ${report.lastAction}",
                        color = Color(0xFFBAE6FD),
                        fontSize = 11.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (report.exceptionLine.isNotBlank()) {
                    Text(
                        text = "Error: ${report.exceptionLine}",
                        color = Color(0xFFFCA5A5),
                        fontSize = 11.5.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (report.appFrame.isNotBlank()) {
                    Text(
                        text = "Location: ${report.appFrame}",
                        color = CinemaMuted,
                        fontSize = 10.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (showTrace) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF09090D))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(8.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        text = report.fullTrace,
                        color = Color(0xFFD1D5DB),
                        fontSize = 10.sp
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TvActionButton(
                    label = "Dismiss",
                    primary = true,
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(dismissFocus)
                )
                TvActionButton(
                    label = if (showTrace) "Hide Technical Trace" else "Show Technical Trace",
                    translucent = true,
                    onClick = { showTrace = !showTrace }
                )
                TvActionButton(
                    label = "Clear Log",
                    translucent = true,
                    onClick = onClearLog
                )
            }
        }
    }
}
