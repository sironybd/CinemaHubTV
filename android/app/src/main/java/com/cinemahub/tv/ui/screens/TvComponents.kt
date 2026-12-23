package com.cinemahub.tv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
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
    accent: Color = CinemaRed
) {
    var focused by remember { mutableStateOf(false) }
    val bg by animateColorAsState(
        targetValue = when {
            primary && focused -> accent.copy(alpha = 0.92f)
            primary -> accent
            focused -> Color(0xFF33333D)
            else -> CinemaSurfaceVariant
        },
        label = "btn_bg"
    )
    val borderColor = if (focused) Color.White else Color.Transparent

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, borderColor.copy(alpha = if (focused) 1f else 0f), RoundedCornerShape(8.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = CinemaText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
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
    val bg = when {
        selected -> accent
        focused -> Color(0xFF2E2E38)
        else -> Color(0xFF1A1A22)
    }
    val fg = if (selected) Color(0xFF0A0A0C) else CinemaText

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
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
    modifier: Modifier = Modifier
) {
    var thumbFocused by remember { mutableStateOf(false) }
    var favFocused by remember { mutableStateOf(false) }
    var removeFocused by remember { mutableStateOf(false) }

    val seedColor = remember(channel.name, channel.category) {
        Color(CatalogData.colorFor("${channel.name}:${channel.category}"))
    }
    val initials = remember(channel.name) { CatalogData.initialsFor(channel.name) }
    val accentColor = if (incognito) IncognitoAccent else CinemaRed
    val cornerRadius = if (small) 8.dp else 10.dp

    Column(modifier = modifier.fillMaxWidth()) {
        // 16:9 Thumbnail with live schedule overlay directly inside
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
                    width = if (thumbFocused) 2.5.dp else 1.dp,
                    color = if (thumbFocused) Color.White else Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(cornerRadius)
                )
                .onFocusChanged { thumbFocused = it.isFocused }
                .focusable()
                .clickable(onClick = onWatch)
        ) {
            if (!channel.logoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = channel.logoUrl,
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
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = if (small) 18.sp else 24.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // LIVE badge positioned cleanly above EPG overlay if present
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

        // Bottom YouTube-style metadata row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = if (small) 5.dp else 8.dp, start = 2.dp, end = 2.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(if (small) 6.dp else 8.dp)
        ) {
            if (!small) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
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
                    color = CinemaText,
                    fontSize = if (small) 12.sp else 14.sp,
                    fontWeight = FontWeight.SemiBold,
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

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onRemove != null) {
                    Box(
                        modifier = Modifier
                            .size(if (small) 24.dp else 28.dp)
                            .clip(CircleShape)
                            .background(if (removeFocused) Color(0x55DC2626) else Color.Transparent)
                            .border(
                                width = if (removeFocused) 1.5.dp else 0.dp,
                                color = if (removeFocused) Color.White else Color.Transparent,
                                shape = CircleShape
                            )
                            .onFocusChanged { removeFocused = it.isFocused }
                            .focusable()
                            .clickable(onClick = onRemove),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Remove from list",
                            tint = if (removeFocused) Color.White else Color(0xFF7B7B88),
                            modifier = Modifier.size(if (small) 13.dp else 15.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(if (small) 24.dp else 28.dp)
                        .clip(CircleShape)
                        .background(if (favFocused) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                        .border(
                            width = if (favFocused) 1.5.dp else 0.dp,
                            color = if (favFocused) Color.White else Color.Transparent,
                            shape = CircleShape
                        )
                        .onFocusChanged { favFocused = it.isFocused }
                        .focusable()
                        .clickable(onClick = onToggleFavorite),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = if (isFavorite) "Remove favorite" else "Favorite",
                        tint = if (isFavorite) Color(0xFFFBBF24) else Color(0xFF7B7B88),
                        modifier = Modifier.size(if (small) 13.dp else 15.dp)
                    )
                }
            }
        }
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
