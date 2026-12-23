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
    accent: Color = CinemaRed,
    iconTint: Color? = null,
    leadingIcon: (@Composable (Color) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.035f else 1f,
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "btn_scale"
    )
    val bg by animateColorAsState(
        targetValue = when {
            primary && focused -> accent
            primary -> accent.copy(alpha = 0.88f)
            focused -> Color(0xFF353542)
            else -> CinemaSurfaceVariant
        },
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "btn_bg"
    )
    val glowBorder by animateColorAsState(
        targetValue = when {
            focused && primary -> Color.White.copy(alpha = 0.94f)
            focused -> Color.White.copy(alpha = 0.86f)
            primary -> Color.White.copy(alpha = 0.42f)
            else -> Color.White.copy(alpha = 0.08f)
        },
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "btn_border"
    )
    val outerHalo by animateColorAsState(
        targetValue = when {
            focused && primary -> accent.copy(alpha = 0.42f)
            focused -> Color.White.copy(alpha = 0.20f)
            primary -> accent.copy(alpha = 0.20f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "btn_halo"
    )

    Box(
        modifier = modifier
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .background(outerHalo)
            .padding(if (focused || primary) 2.dp else 0.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .border(
                width = if (focused) 1.8.dp else if (primary) 1.2.dp else 1.dp,
                color = glowBorder,
                shape = RoundedCornerShape(9.dp)
            )
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        if (leadingIcon != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                leadingIcon(iconTint ?: Color.White)
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = if (primary || focused) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        } else {
            Text(
                text = label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = if (primary || focused) FontWeight.Bold else FontWeight.SemiBold,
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
    accent: Color = CinemaText
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.035f else 1f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "chip_scale"
    )
    val bg by animateColorAsState(
        targetValue = when {
            selected -> accent
            focused -> Color(0xFF31313D)
            else -> Color(0xFF1A1A22)
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "chip_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) Color(0xFF0A0A0C) else CinemaText,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "chip_fg"
    )
    val halo by animateColorAsState(
        targetValue = when {
            focused -> Color.White.copy(alpha = 0.22f)
            selected -> accent.copy(alpha = 0.18f)
            else -> Color.Transparent
        },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "chip_halo"
    )

    Box(
        modifier = Modifier
            .zIndex(if (focused) 2f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(11.dp))
            .background(halo)
            .padding(if (focused || selected) 2.dp else 0.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(
                width = if (focused) 1.8.dp else 1.dp,
                color = when {
                    focused -> Color.White.copy(alpha = 0.9f)
                    selected -> Color.White.copy(alpha = 0.5f)
                    else -> Color.White.copy(alpha = 0.08f)
                },
                shape = RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.hasFocus }
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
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

    val seedColor = remember(channel.name, channel.category) {
        Color(CatalogData.colorFor("${channel.name}:${channel.category}"))
    }
    val initials = remember(channel.name) { CatalogData.initialsFor(channel.name) }
    val accentColor = if (incognito) IncognitoAccent else CinemaRed
    val cornerRadius = if (small) 10.dp else 12.dp

    val scale by animateFloatAsState(
        targetValue = if (cardFocused) 1.03f else 1f,
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "card_scale"
    )
    val borderColor by animateColorAsState(
        targetValue = if (cardFocused) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.08f),
        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
        label = "card_border"
    )
    val logoRequest = remember(channel.logoUrl, small) {
        if (channel.logoUrl.isNullOrBlank()) null
        else ImageRequest.Builder(context)
            .data(channel.logoUrl)
            .size(if (small) 220 else 320, if (small) 124 else 180)
            .crossfade(160)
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
        // 16:9 Thumbnail with soft focus halo & live schedule overlay directly inside
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(cornerRadius + 2.dp))
                .background(if (cardFocused) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                .padding(if (cardFocused) 2.dp else 0.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(cornerRadius))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(seedColor.copy(alpha = 0.42f), Color(0xFF111116))
                        )
                    )
                    .border(
                        width = if (cardFocused) 2.dp else 1.dp,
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
                        fontSize = if (small) 18.sp else 24.sp,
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
                            fontSize = if (small) 9.sp else 10.sp,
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
                        fontSize = if (small) 8.sp else 9.sp,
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
                            fontSize = if (small) 9.sp else 10.sp,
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
                                    .fillMaxWidth(epg.progressFraction)
                                    .background(accentColor)
                            )
                        }
                    }
                }
            }
        }

        // Bottom YouTube-style metadata row (clean — no extra buttons)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (small) 5.dp else 8.dp, start = 3.dp, end = 3.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(if (small) 6.dp else 8.dp)
        ) {
            if (!small) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(seedColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = if (cardFocused) Color.White else CinemaText,
                    fontSize = if (small) 12.sp else 14.sp,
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
                    fontSize = if (small) 10.sp else 11.sp,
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
            .background(Color(0xB8000000))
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
            .clickable(onClick = { if (acceptClicks) onDismiss() }),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(360.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF16161E))
                .border(1.5.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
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
                    onDismiss()
                    onPlay()
                },
                modifier = Modifier.fillMaxWidth().focusRequester(firstFocus)
            )
            TvActionButton(
                label = if (isFavorite) "Remove from Favorites" else "Move to Favorites",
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
                    label = "Not Favorite (Hide Channel)",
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
        val stroke = 1.7.dp.toPx()
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.08f, h * 0.50f)
            quadraticBezierTo(w * 0.50f, h * 0.14f, w * 0.92f, h * 0.50f)
            quadraticBezierTo(w * 0.50f, h * 0.86f, w * 0.08f, h * 0.50f)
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
    onCancel: () -> Unit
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
                TvActionButton(label = "Stop", onClick = onCancel)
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
                    .fillMaxWidth(pct)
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
