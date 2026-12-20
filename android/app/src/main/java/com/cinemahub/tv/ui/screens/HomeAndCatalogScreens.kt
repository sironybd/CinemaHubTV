package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import com.cinemahub.tv.data.*
import com.cinemahub.tv.ui.theme.*

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HomeScreen(
    catalog: List<MediaItem>,
    channels: List<LiveChannel>,
    myList: Set<String>,
    favoriteChannels: Set<String>,
    progressMap: Map<String, WatchProgress>,
    languageOrder: List<ContentLanguage>,
    reachableServerCount: Int,
    totalServerCount: Int,
    isCheckingServers: Boolean,
    onSelectMedia: (MediaItem) -> Unit,
    onQuickPlay: (MediaItem) -> Unit,
    onToggleMyList: (String) -> Unit,
    onPlayChannel: (LiveChannel) -> Unit,
    onOpenLiveTab: () -> Unit,
    onOpenGenreSearch: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    var activeChip by remember { mutableStateOf("All") }

    val chipFiltered = remember(catalog, activeChip) {
        when (activeChip) {
            "All" -> catalog
            "Hindi" -> catalog.filter { it.language == ContentLanguage.HINDI }
            "Bangla" -> catalog.filter { it.language == ContentLanguage.BANGLA }
            "English" -> catalog.filter { it.language == ContentLanguage.ENGLISH }
            "Chinese" -> catalog.filter { it.language == ContentLanguage.CHINESE }
            "Movies" -> catalog.filter { it.type == MediaType.MOVIE }
            "Series" -> catalog.filter { it.type == MediaType.SERIES }
            else -> catalog.filter { it.genres.any { g -> g.equals(activeChip, ignoreCase = true) } }
        }
    }

    val featured = remember(chipFiltered, catalog) {
        chipFiltered.firstOrNull { it.featured } ?: chipFiltered.firstOrNull() ?: catalog.firstOrNull()
    }
    val continueItems = remember(chipFiltered, progressMap) {
        progressMap.values.sortedByDescending { it.updatedAt }
            .mapNotNull { p -> chipFiltered.firstOrNull { it.id == p.mediaId } }
    }
    val trendingMovies = remember(chipFiltered) {
        chipFiltered.filter { it.type == MediaType.MOVIE }.sortedByDescending { it.popularityScore }
    }
    val trendingSeries = remember(chipFiltered) {
        chipFiltered.filter { it.type == MediaType.SERIES }.sortedByDescending { it.popularityScore }
    }
    val mostWatchedMovies = remember(chipFiltered) {
        chipFiltered.filter { it.type == MediaType.MOVIE }.sortedByDescending { it.watchCount }
    }
    val mostWatchedSeries = remember(chipFiltered) {
        chipFiltered.filter { it.type == MediaType.SERIES }.sortedByDescending { it.watchCount }
    }
    val recentlyAdded = remember(chipFiltered) {
        chipFiltered.sortedByDescending { it.addedAt }
    }
    val bdChannels = remember(channels) {
        channels.filter { it.isBangladeshFeatured }
    }
    val savedItems = remember(catalog, myList) {
        catalog.filter { it.id in myList }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        // 1. YouTube TV Top Filter Chip Strip
        item(key = "chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(CatalogData.homeChips, key = { it }) { chip ->
                        TvFilterChip(
                            label = chip,
                            selected = activeChip == chip,
                            onClick = { activeChip = chip }
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Surface(
                    onClick = onOpenSettings,
                    shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ClickableSurfaceDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = if (isCheckingServers) "Checking servers..." else "$reachableServerCount/$totalServerCount active",
                        color = if (isCheckingServers) CinemaText else CinemaMuted,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // 2. Widescreen Hero Banner
        if (featured != null) {
            item(key = "hero_${featured.id}") {
                HeroBanner(
                    item = featured,
                    inMyList = featured.id in myList,
                    onPlay = { onQuickPlay(featured) },
                    onDetails = { onSelectMedia(featured) },
                    onToggleMyList = { onToggleMyList(featured.id) }
                )
            }
        }

        // 3. Section 1: Continue Watching
        if (continueItems.isNotEmpty()) {
            item(key = "row_continue") {
                MediaHorizontalRow(
                    title = "Continue Watching",
                    items = continueItems,
                    progressMap = progressMap,
                    onClick = onQuickPlay
                )
            }
        }

        // 4. Section 2: Trending Movies
        if (trendingMovies.isNotEmpty()) {
            item(key = "row_tm") {
                MediaHorizontalRow("Trending Movies", trendingMovies, emptyMap(), onSelectMedia)
            }
        }

        // 5. Section 3: Trending TV Series
        if (trendingSeries.isNotEmpty()) {
            item(key = "row_ts") {
                MediaHorizontalRow("Trending TV Series", trendingSeries, emptyMap(), onSelectMedia)
            }
        }

        // 6. Section 4: Live TV — Bangladesh Top Picks
        if (bdChannels.isNotEmpty()) {
            item(key = "row_live") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                        Text(
                            text = "Live TV — Bangladesh Top Picks",
                            color = CinemaText,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${bdChannels.size} popular Bangladeshi channels first",
                            color = CinemaMuted,
                            fontSize = 11.5.sp
                        )
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(bdChannels.take(14), key = { it.id }) { ch ->
                            LiveChannelCard(
                                channel = ch,
                                isFavorite = ch.id in favoriteChannels,
                                modifier = Modifier.width(214.dp),
                                onPlay = { onPlayChannel(ch) }
                            )
                        }
                        item(key = "view_all_bd") {
                            Surface(
                                onClick = onOpenLiveTab,
                                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                                colors = ClickableSurfaceDefaults.colors(
                                    containerColor = CinemaSurfaceVariant,
                                    focusedContainerColor = CinemaText
                                ),
                                modifier = Modifier
                                    .width(172.dp)
                                    .height(68.dp)
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                    Text(
                                        text = "View All 50 BD →",
                                        color = CinemaText,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Section 5: Most Watched Movies
        if (mostWatchedMovies.isNotEmpty()) {
            item(key = "row_mwm") {
                MediaHorizontalRow("Most Watched Movies", mostWatchedMovies, emptyMap(), onSelectMedia)
            }
        }

        // 8. Section 6: Most Watched Series
        if (mostWatchedSeries.isNotEmpty()) {
            item(key = "row_mws") {
                MediaHorizontalRow("Most Watched Series", mostWatchedSeries, emptyMap(), onSelectMedia)
            }
        }

        // 9. Section 7: Recently Added
        if (recentlyAdded.isNotEmpty()) {
            item(key = "row_recent") {
                MediaHorizontalRow("Recently Added", recentlyAdded, emptyMap(), onSelectMedia)
            }
        }

        // 10. Section 8: Recommended for You
        if (chipFiltered.isNotEmpty()) {
            item(key = "row_rec") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                        Text(
                            text = "Recommended for You",
                            color = CinemaText,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Language priority: ${languageOrder.joinToString(" → ") { it.shortName }}",
                            color = CinemaMuted,
                            fontSize = 11.5.sp
                        )
                    }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(chipFiltered, key = { "rec_${it.id}" }) { item ->
                            CinemaMediaCard(item = item, onClick = { onSelectMedia(item) })
                        }
                    }
                }
            }
        }

        // 11. Section 9: Browse by Genre
        item(key = "row_genres") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Browse by Genre",
                    color = CinemaText,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 24.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(CatalogData.allGenres, key = { it }) { genre ->
                        var focused by remember { mutableStateOf(false) }
                        Surface(
                            onClick = { onOpenGenreSearch(genre) },
                            shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
                            colors = ClickableSurfaceDefaults.colors(
                                containerColor = CinemaSurface,
                                focusedContainerColor = CinemaSurfaceVariant
                            ),
                            modifier = Modifier
                                .size(width = 160.dp, height = 70.dp)
                                .border(
                                    width = if (focused) 2.dp else 1.dp,
                                    color = if (focused) CinemaText else Color.White.copy(alpha = 0.1f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .onFocusChanged { focused = it.isFocused }
                        ) {
                            Box(modifier = Modifier.fillMaxSize().padding(14.dp), contentAlignment = Alignment.BottomStart) {
                                Text(genre, color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        // 12. Section 10: My List
        if (savedItems.isNotEmpty()) {
            item(key = "row_mylist") {
                MediaHorizontalRow("My List", savedItems, emptyMap(), onSelectMedia)
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun HeroBanner(
    item: MediaItem,
    inMyList: Boolean,
    onPlay: () -> Unit,
    onDetails: () -> Unit,
    onToggleMyList: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .height(264.dp)
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
    ) {
        MediaArtwork(item = item, modifier = Modifier.fillMaxSize())
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xE60A0A0C), Color(0x990A0A0C), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xEE0A0A0C))
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 26.dp, vertical = 22.dp)
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${item.language.displayName} · ${item.year} · ${formatRuntime(item.runtimeMinutes)} · Rating ${"%.1f".format(item.rating)}",
                color = CinemaText.copy(alpha = 0.85f),
                fontSize = 11.5.sp
            )
            Text(
                text = item.title,
                color = CinemaText,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.synopsis,
                color = Color(0xFFD4D4D8),
                fontSize = 12.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPlay,
                    shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ButtonDefaults.colors(
                        containerColor = CinemaRed,
                        contentColor = Color.White,
                        focusedContainerColor = Color(0xFFFF1F2B),
                        focusedContentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play Now", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = onDetails,
                    shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ButtonDefaults.colors(
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = CinemaText,
                        focusedContainerColor = CinemaText,
                        focusedContentColor = CinemaBlack
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Filled.Info, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Details", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                Button(
                    onClick = onToggleMyList,
                    shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ButtonDefaults.colors(
                        containerColor = Color.Black.copy(alpha = 0.55f),
                        contentColor = CinemaText,
                        focusedContainerColor = CinemaText,
                        focusedContentColor = CinemaBlack
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(
                        if (inMyList) Icons.Filled.Check else Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (inMyList) "Saved" else "My List", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun MediaHorizontalRow(
    title: String,
    items: List<MediaItem>,
    progressMap: Map<String, WatchProgress>,
    onClick: (MediaItem) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            color = CinemaText,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 24.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(items, key = { "${title}_${it.id}" }) { item ->
                CinemaMediaCard(
                    item = item,
                    progress = progressMap[item.id],
                    onClick = { onClick(item) }
                )
            }
        }
    }
}

@Composable
fun LanguageRowsScreen(
    title: String,
    subtitle: String,
    items: List<MediaItem>,
    languageOrder: List<ContentLanguage>,
    onSelect: (MediaItem) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        item(key = "hdr") {
            Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                Text(title, color = CinemaText, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = CinemaMuted, fontSize = 12.5.sp)
            }
        }
        languageOrder.forEach { lang ->
            val group = items.filter { it.language == lang }
            if (group.isNotEmpty()) {
                item(key = "lang_${lang.code}") {
                    MediaHorizontalRow("${lang.displayName} (${group.size})", group, emptyMap(), onSelect)
                }
            }
        }
    }
}

@Composable
fun MyListScreen(
    items: List<MediaItem>,
    onSelect: (MediaItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("My List", color = CinemaText, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        Text("Your saved playable movies and TV series.", color = CinemaMuted, fontSize = 12.5.sp)
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CinemaSurface, RoundedCornerShape(12.dp))
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Nothing saved yet. Add movies or series from Home or Details.", color = CinemaMuted, fontSize = 14.sp)
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 228.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                items(items, key = { it.id }) { item ->
                    CinemaMediaCard(item = item, modifier = Modifier.fillMaxWidth(), onClick = { onSelect(item) })
                }
            }
        }
    }
}
