package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import com.cinemahub.tv.R
import com.cinemahub.tv.data.*
import com.cinemahub.tv.ui.theme.*

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun LiveTvScreen(
    channels: List<LiveChannel>,
    favoriteIds: Set<String>,
    onPlayChannel: (LiveChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenM3uSettings: () -> Unit
) {
    var showMore by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }

    val scoped = remember(channels, showMore) {
        channels.filter { it.isBangladeshFeatured == !showMore }
    }
    val bdCount = remember(channels) { channels.count { it.isBangladeshFeatured } }
    val moreCount = remember(channels) { channels.count { !it.isBangladeshFeatured } }

    val categories = remember(scoped) {
        listOf("All", "Favorites") + scoped.map { it.category }.distinct()
    }
    val filtered = remember(scoped, selectedCategory, favoriteIds) {
        when (selectedCategory) {
            "All" -> scoped
            "Favorites" -> scoped.filter { it.id in favoriteIds }
            else -> scoped.filter { it.category == selectedCategory }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (!showMore) "Live TV — Top $bdCount Bangladesh" else "More Live Channels",
                    color = CinemaText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (!showMore) "Press Up / Down or CH+ / CH- while watching to surf channels."
                    else "International and extra imported channels.",
                    color = CinemaMuted,
                    fontSize = 12.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TvFilterChip(
                    label = "Bangladesh ($bdCount)",
                    selected = !showMore,
                    onClick = { showMore = false; selectedCategory = "All" }
                )
                TvFilterChip(
                    label = "More Channels ($moreCount)",
                    selected = showMore,
                    onClick = { showMore = true; selectedCategory = "All" }
                )
                Button(
                    onClick = onOpenM3uSettings,
                    shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ButtonDefaults.colors(
                        containerColor = CinemaSurfaceVariant,
                        contentColor = CinemaText,
                        focusedContainerColor = CinemaText,
                        focusedContentColor = CinemaBlack
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Import M3U", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories, key = { it }) { cat ->
                TvFilterChip(
                    label = cat,
                    selected = selectedCategory == cat,
                    accentSelected = true,
                    onClick = { selectedCategory = cat }
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CinemaSurface, RoundedCornerShape(12.dp))
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("No channels match this filter.", color = CinemaMuted, fontSize = 14.sp)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 216.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(filtered, key = { _, ch -> ch.id }) { idx, ch ->
                    LiveChannelCard(
                        channel = ch,
                        indexNumber = if (!showMore) idx + 1 else null,
                        isFavorite = ch.id in favoriteIds,
                        modifier = Modifier.fillMaxWidth(),
                        onPlay = { onPlayChannel(ch) },
                        onToggleFavorite = { onToggleFavorite(ch.id) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvSearchScreen(
    catalog: List<MediaItem>,
    channels: List<LiveChannel>,
    languageOrder: List<ContentLanguage>,
    initialGenre: String = "All",
    onVoiceSearch: ((String) -> Unit) -> Unit,
    onSelectMedia: (MediaItem) -> Unit,
    onPlayChannel: (LiveChannel) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedLang by remember { mutableStateOf<ContentLanguage?>(null) }
    var selectedGenre by remember(initialGenre) { mutableStateOf(initialGenre) }

    val keyRows = listOf(
        listOf("A", "B", "C", "D", "E", "F"),
        listOf("G", "H", "I", "J", "K", "L"),
        listOf("M", "N", "O", "P", "Q", "R"),
        listOf("S", "T", "U", "V", "W", "X"),
        listOf("Y", "Z", "0", "1", "2", "3"),
        listOf("4", "5", "6", "7", "8", "9")
    )
    val quickPicks = listOf("Hindi", "Bangla", "Somoy TV", "Jamuna TV", "Thriller", "Sci-Fi", "Sintel")

    val matchingMedia = remember(catalog, query, selectedLang, selectedGenre) {
        val q = query.trim().lowercase()
        catalog.filter { item ->
            if (selectedLang != null && item.language != selectedLang) return@filter false
            if (selectedGenre != "All" && item.genres.none { it.equals(selectedGenre, ignoreCase = true) }) return@filter false
            if (q.isEmpty()) true
            else {
                val hay = (listOf(item.title, item.language.displayName) + item.genres + item.cast +
                    item.sources.map { it.serverName }).joinToString(" ").lowercase()
                hay.contains(q)
            }
        }
    }

    val matchingChannels = remember(channels, query, selectedLang, selectedGenre) {
        val q = query.trim().lowercase()
        if (q.isEmpty() && selectedGenre != "All") emptyList()
        else channels.filter { ch ->
            if (selectedLang != null && ch.language != selectedLang) return@filter false
            if (q.isEmpty()) ch.isBangladeshFeatured
            else "${ch.name} ${ch.category} ${ch.language.displayName}".lowercase().contains(q)
        }.take(8)
    }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // Left Column: YouTube TV On-Screen D-pad Keyboard + Voice Search
        Column(
            modifier = Modifier.width(308.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Search input + mic button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CinemaSurface, RoundedCornerShape(10.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Search movies, channels...", color = Color(0xFF71717A), fontSize = 13.sp)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = CinemaText, fontSize = 13.5.sp),
                        cursorBrush = SolidColor(CinemaRed),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Surface(
                    onClick = { onVoiceSearch { query = it } },
                    shape = ClickableSurfaceDefaults.shape(CircleShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = CinemaRed,
                        focusedContainerColor = Color(0xFFFF1F2B)
                    ),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_mic),
                            contentDescription = "Voice search",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Key grid container
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CinemaSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                keyRows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        row.forEach { key ->
                            Button(
                                onClick = { query += key.lowercase() },
                                shape = ButtonDefaults.shape(RoundedCornerShape(6.dp)),
                                colors = ButtonDefaults.colors(
                                    containerColor = CinemaSurfaceVariant,
                                    contentColor = CinemaText,
                                    focusedContainerColor = CinemaText,
                                    focusedContentColor = CinemaBlack
                                ),
                                contentPadding = PaddingValues(0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(38.dp)
                            ) {
                                Text(key, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Button(
                        onClick = { query += " " },
                        shape = ButtonDefaults.shape(RoundedCornerShape(6.dp)),
                        colors = ButtonDefaults.colors(
                            containerColor = CinemaSurfaceVariant,
                            contentColor = CinemaText,
                            focusedContainerColor = CinemaText,
                            focusedContentColor = CinemaBlack
                        ),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) { Text("Space", fontSize = 11.5.sp) }
                    Button(
                        onClick = { if (query.isNotEmpty()) query = query.dropLast(1) },
                        shape = ButtonDefaults.shape(RoundedCornerShape(6.dp)),
                        colors = ButtonDefaults.colors(
                            containerColor = CinemaSurfaceVariant,
                            contentColor = CinemaText,
                            focusedContainerColor = CinemaText,
                            focusedContentColor = CinemaBlack
                        ),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) { Text("Delete", fontSize = 11.5.sp) }
                    Button(
                        onClick = { query = ""; selectedGenre = "All"; selectedLang = null },
                        shape = ButtonDefaults.shape(RoundedCornerShape(6.dp)),
                        colors = ButtonDefaults.colors(
                            containerColor = CinemaSurfaceVariant,
                            contentColor = CinemaMuted,
                            focusedContainerColor = CinemaText,
                            focusedContentColor = CinemaBlack
                        ),
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.weight(1f).height(38.dp)
                    ) { Text("Clear", fontSize = 11.5.sp) }
                }
            }

            Text("Quick Searches", color = CinemaMuted, fontSize = 11.5.sp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(quickPicks, key = { it }) { chip ->
                    TvFilterChip(
                        label = chip,
                        selected = query.equals(chip, ignoreCase = true),
                        onClick = { query = chip }
                    )
                }
            }
        }

        // Right Column: Filters + Live Playable Results
        Column(
            modifier = Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    TvFilterChip(label = "All", selected = selectedLang == null, onClick = { selectedLang = null })
                }
                items(languageOrder, key = { it.code }) { lang ->
                    TvFilterChip(
                        label = lang.shortName,
                        selected = selectedLang == lang,
                        onClick = { selectedLang = lang }
                    )
                }
                if (selectedGenre != "All") {
                    item {
                        TvFilterChip(
                            label = "$selectedGenre ×",
                            selected = true,
                            accentSelected = true,
                            onClick = { selectedGenre = "All" }
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if (matchingMedia.isEmpty() && matchingChannels.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CinemaSurface, RoundedCornerShape(12.dp))
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No playable matches on your network.", color = CinemaMuted, fontSize = 14.sp)
                        }
                    }
                } else {
                    if (matchingMedia.isNotEmpty()) {
                        item {
                            Text(
                                "Movies & Series (${matchingMedia.size})",
                                color = CinemaText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        item {
                            val rows = matchingMedia.chunked(2)
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                rows.forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        pair.forEach { item ->
                                            CinemaMediaCard(
                                                item = item,
                                                modifier = Modifier.weight(1f),
                                                onClick = { onSelectMedia(item) }
                                            )
                                        }
                                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                    if (matchingChannels.isNotEmpty()) {
                        item {
                            Text(
                                "Live TV Channels (${matchingChannels.size})",
                                color = CinemaText,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        item {
                            val rows = matchingChannels.chunked(2)
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                rows.forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        pair.forEach { ch ->
                                            LiveChannelCard(
                                                channel = ch,
                                                modifier = Modifier.weight(1f),
                                                onPlay = { onPlayChannel(ch) }
                                            )
                                        }
                                        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
