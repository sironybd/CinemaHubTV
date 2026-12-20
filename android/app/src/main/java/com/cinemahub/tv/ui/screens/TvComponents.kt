package com.cinemahub.tv.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import coil.compose.AsyncImage
import com.cinemahub.tv.data.*
import com.cinemahub.tv.ui.theme.*

@Composable
fun MediaArtwork(
    item: MediaItem,
    modifier: Modifier = Modifier
) {
    val remoteUrl = item.backdropUrl ?: item.posterUrl
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                listOf(
                    Color(item.accentColor).copy(alpha = 0.45f),
                    CinemaSurface,
                    CinemaBlack
                )
            )
        )
    ) {
        when {
            item.artResId != null -> {
                Image(
                    painter = painterResource(id = item.artResId),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            !remoteUrl.isNullOrBlank() -> {
                AsyncImage(
                    model = remoteUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = item.language.shortName,
                        color = CinemaText.copy(alpha = 0.78f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = item.title,
                        color = CinemaText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun CinemaMediaCard(
    item: MediaItem,
    progress: WatchProgress? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "cardScale"
    )
    val pct = if (progress != null && progress.durationMs > 0L) {
        (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0.05f, 1f)
    } else 0f

    val bestSource = item.sources.firstOrNull { it.reachable } ?: item.sources.firstOrNull()
    val mirrorCount = item.sources.count { it.reachable }

    Column(
        modifier = modifier
            .width(248.dp)
            .scale(scale)
    ) {
        Surface(
            onClick = onClick,
            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = CinemaSurface,
                focusedContainerColor = CinemaSurfaceVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .border(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = if (focused) CinemaText else Color.White.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(12.dp)
                )
                .onFocusChanged { focused = it.isFocused }
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                MediaArtwork(item = item, modifier = Modifier.fillMaxSize())
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                            )
                        )
                )

                // Resume play badge
                if (progress != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.75f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Resume",
                            tint = CinemaText,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Bottom-right duration / seasons label (YouTube TV style)
                val badge = if (item.type == MediaType.SERIES) {
                    "${item.seasons.size.coerceAtLeast(1)}S"
                } else {
                    formatRuntime(item.runtimeMinutes)
                }
                if (badge.isNotBlank()) {
                    Text(
                        text = badge,
                        color = CinemaText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 8.dp, bottom = if (progress != null) 10.dp else 8.dp)
                            .background(Color.Black.copy(alpha = 0.82f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }

                // Bottom red progress bar
                if (progress != null && pct > 0f) {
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
                                .fillMaxWidth(pct)
                                .background(CinemaRed)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(7.dp))
        Text(
            text = item.title,
            color = if (focused) Color.White else CinemaText,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val subLine = buildString {
            append("${item.language.shortName} · ${item.year}")
            if (progress != null) {
                append(" · Resume ${formatTimeMs(progress.positionMs)}")
            } else if (bestSource != null) {
                append(" · ${bestSource.serverName}")
            }
            if (mirrorCount > 1) append(" · $mirrorCount mirrors")
        }
        Text(
            text = subLine,
            color = CinemaMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LiveChannelCard(
    channel: LiveChannel,
    indexNumber: Int? = null,
    isFavorite: Boolean = false,
    modifier: Modifier = Modifier,
    onPlay: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.04f else 1f,
        animationSpec = tween(durationMillis = 120),
        label = "chScale"
    )

    Surface(
        onClick = onPlay,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = CinemaSurface,
            focusedContainerColor = CinemaSurfaceVariant
        ),
        modifier = modifier
            .height(68.dp)
            .scale(scale)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) CinemaText else Color.White.copy(alpha = 0.08f),
                shape = RoundedCornerShape(10.dp)
            )
            .onFocusChanged { focused = it.isFocused }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Channel Logo Tile
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(channel.accentColor)),
                contentAlignment = Alignment.Center
            ) {
                if (!channel.logoUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = channel.logoUrl,
                        contentDescription = channel.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = channel.logoText,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (indexNumber != null) "$indexNumber. ${channel.name}" else channel.name,
                    color = CinemaText,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${channel.category} · LIVE",
                    color = CinemaMuted,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (onToggleFavorite != null) {
                Icon(
                    imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                    contentDescription = "Favorite",
                    tint = if (isFavorite) CinemaRed else CinemaMuted,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvFilterChip(
    label: String,
    selected: Boolean,
    accentSelected: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        selected && accentSelected -> CinemaRed
        selected -> CinemaText
        else -> CinemaSurfaceVariant
    }
    val fg = when {
        selected && accentSelected -> Color.White
        selected -> CinemaBlack
        else -> CinemaText.copy(alpha = 0.85f)
    }

    Button(
        onClick = onClick,
        shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ButtonDefaults.colors(
            containerColor = bg,
            contentColor = fg,
            focusedContainerColor = if (selected && accentSelected) CinemaRed else CinemaText,
            focusedContentColor = if (selected && accentSelected) Color.White else CinemaBlack
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
        modifier = Modifier
            .height(34.dp)
            .border(
                width = if (focused) 2.dp else 0.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
