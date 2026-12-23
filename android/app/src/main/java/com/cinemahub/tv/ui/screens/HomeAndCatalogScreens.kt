package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.cinemahub.tv.data.CatalogData
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.data.ScanProgress
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaText

@Composable
fun HomeIptvScreen(
    workingChannels: List<IptvChannel>,
    favoriteChannels: List<IptvChannel>,
    recentChannels: List<IptvChannel>,
    frequentChannels: List<IptvChannel>,
    watchCounts: Map<String, Int>,
    favoriteIds: Set<String>,
    hiddenCount: Int,
    filteredByLatencyCount: Int,
    filteredByLanguageCount: Int,
    maxLatencyMs: Int,
    thumbnailSize: String,
    epgMap: Map<String, List<EpgProgram>>,
    selectedCategory: String,
    scanProgress: ScanProgress,
    nowTick: Long,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    onVoiceSearch: () -> Unit = {},
    onSelectCategory: (String) -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit = {},
    onRemoveRecent: (String) -> Unit,
    onRemoveFrequent: (String) -> Unit,
    onCancelScan: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenPlaylists: () -> Unit,
    onOpenSettings: () -> Unit,
    onRescanAll: () -> Unit
) {
    val isSmall = thumbnailSize == "small"
    val colCount = if (isSmall) 4 else 3
    val favCap = colCount * 2 // Maximum 2 rows on Home
    val recentCap = colCount   // Maximum 1 row on Home
    val pageSize = if (isSmall) 24 else 18

    var visibleLimit by remember(selectedCategory, maxLatencyMs, isSmall, searchQuery) {
        mutableIntStateOf(pageSize)
    }
    var menuTarget by remember { mutableStateOf<Pair<IptvChannel, String>?>(null) }

    LaunchedEffect(pageSize) {
        if (visibleLimit < pageSize) visibleLimit = pageSize
    }

    val categories = remember(workingChannels) {
        val counts = LinkedHashMap<String, Int>()
        for (ch in workingChannels) {
            counts[ch.category] = (counts[ch.category] ?: 0) + 1
        }
        val top = counts.entries.sortedByDescending { it.value }.take(16).map { it.key }
        listOf("All") + top
    }

    val trimmedQuery = searchQuery.trim().lowercase()
    val filtered = remember(workingChannels, selectedCategory, trimmedQuery) {
        val byCat = if (selectedCategory == "All") workingChannels
        else workingChannels.filter { it.category == selectedCategory }
        if (trimmedQuery.isEmpty()) byCat
        else byCat.filter {
            it.name.lowercase().contains(trimmedQuery) ||
                it.category.lowercase().contains(trimmedQuery) ||
                it.playlistName.lowercase().contains(trimmedQuery)
        }
    }

    val spacing = if (isSmall) 12.dp else 16.dp

    Box(modifier = Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(colCount),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        item(span = { GridItemSpan(colCount) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // YouTube-style top bar with Search + Voice directly on the Main page
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "IPTV",
                            color = CinemaText,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val subtitle = buildString {
                            append("${workingChannels.size} live")
                            if (maxLatencyMs > 0) append(" · ≤${maxLatencyMs}ms")
                        }
                        Text(
                            text = subtitle,
                            color = CinemaMuted,
                            fontSize = 11.sp
                        )
                    }

                    TvTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = "Search live channels...",
                        imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                        modifier = Modifier.weight(1f)
                    )

                    if (searchQuery.isNotEmpty()) {
                        TvActionButton(label = "Clear", onClick = { onSearchQueryChange("") })
                    }
                    TvActionButton(label = "Voice", primary = true, onClick = onVoiceSearch)
                    TvActionButton(label = "Scan", onClick = onRescanAll)
                    TvActionButton(label = "Playlists", onClick = onOpenPlaylists)
                }

                if (scanProgress.active) {
                    ScanProgressBanner(
                        label = scanProgress.label,
                        checked = scanProgress.checked,
                        total = scanProgress.total,
                        onCancel = onCancelScan
                    )
                }

                if (categories.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { cat ->
                            TvFilterChip(
                                label = cat,
                                selected = cat == selectedCategory,
                                onClick = { onSelectCategory(cat) }
                            )
                        }
                    }
                }
            }
        }

        // Cross-playlist Favorites capped strictly to maximum 2 rows (hidden during active search)
        if (trimmedQuery.isEmpty() && favoriteChannels.isNotEmpty() && selectedCategory == "All") {
            item(span = { GridItemSpan(colCount) }) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Favorites",
                        color = CinemaText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (favoriteChannels.size > favCap) {
                        TvActionButton(label = "View All (${favoriteChannels.size})", onClick = onOpenFavorites)
                    }
                }
            }
            items(favoriteChannels.take(favCap), key = { "fav_${it.id}" }) { ch ->
                val epg = remember(ch.id, epgMap, nowTick) { CatalogData.findEpgSnapshot(ch, epgMap, nowTick) }
                YouTubeChannelCard(
                    channel = ch,
                    isFavorite = true,
                    epg = epg,
                    small = isSmall,
                    onWatch = { onWatchChannel(ch) },
                    onToggleFavorite = { onToggleFavorite(ch.id) },
                    onLongPress = { menuTarget = ch to "fav" }
                )
            }
        }

        // Recently watched capped strictly to maximum 1 row
        if (trimmedQuery.isEmpty() && recentChannels.isNotEmpty() && selectedCategory == "All") {
            item(span = { GridItemSpan(colCount) }) {
                Text(
                    text = "Recently Watched · Hold OK for options",
                    color = CinemaText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(recentChannels.take(recentCap), key = { "rec_${it.id}" }) { ch ->
                val epg = remember(ch.id, epgMap, nowTick) { CatalogData.findEpgSnapshot(ch, epgMap, nowTick) }
                YouTubeChannelCard(
                    channel = ch,
                    isFavorite = favoriteIds.contains(ch.id),
                    epg = epg,
                    small = isSmall,
                    onWatch = { onWatchChannel(ch) },
                    onToggleFavorite = { onToggleFavorite(ch.id) },
                    onLongPress = { menuTarget = ch to "recent" }
                )
            }
        }

        // Frequently watched capped strictly to maximum 1 row
        if (trimmedQuery.isEmpty() && frequentChannels.isNotEmpty() && selectedCategory == "All") {
            item(span = { GridItemSpan(colCount) }) {
                Text(
                    text = "Frequently Watched · Hold OK for options",
                    color = CinemaText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(frequentChannels.take(recentCap), key = { "freq_${it.id}" }) { ch ->
                val count = watchCounts[ch.id] ?: 0
                val epg = remember(ch.id, epgMap, nowTick) { CatalogData.findEpgSnapshot(ch, epgMap, nowTick) }
                YouTubeChannelCard(
                    channel = ch,
                    isFavorite = favoriteIds.contains(ch.id),
                    epg = epg,
                    small = isSmall,
                    subtitleExtra = if (count > 0) "${count}× watched" else null,
                    onWatch = { onWatchChannel(ch) },
                    onToggleFavorite = { onToggleFavorite(ch.id) },
                    onLongPress = { menuTarget = ch to "frequent" }
                )
            }
        }

        item(span = { GridItemSpan(colCount) }) {
            val sectionTitle = when {
                trimmedQuery.isNotEmpty() -> "Search Results (${filtered.size})"
                selectedCategory == "All" -> "Working Live Channels"
                else -> selectedCategory
            }
            val metaSuffix = buildString {
                if (trimmedQuery.isEmpty() && filteredByLanguageCount > 0) append(" · $filteredByLanguageCount filtered by language")
                if (trimmedQuery.isEmpty() && filteredByLatencyCount > 0) append(" · $filteredByLatencyCount slower hidden")
                if (trimmedQuery.isEmpty() && hiddenCount > 0) append(" · $hiddenCount offline")
            }
            Text(
                text = sectionTitle + metaSuffix,
                color = CinemaText,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (filtered.isEmpty()) {
            item(span = { GridItemSpan(colCount) }) {
                EmptyNoticeCard(
                    title = when {
                        trimmedQuery.isNotEmpty() -> "No live channels match \"$searchQuery\""
                        scanProgress.active -> "Scanning playlists for live channels..."
                        filteredByLatencyCount > 0 -> "No channels meet your latency limit"
                        else -> "No working channels ready yet"
                    },
                    message = when {
                        trimmedQuery.isNotEmpty() -> "Try searching inside Playlists to also find offline or hidden channels."
                        scanProgress.active -> "Fastest working channels appear here first. Live show schedules appear directly on each thumbnail."
                        filteredByLatencyCount > 0 -> "Adjust your channel latency limit in Settings to display more working channels."
                        else -> "Scan your playlists or open Playlists to inspect offline streams."
                    },
                    actionLabel = when {
                        trimmedQuery.isNotEmpty() -> "Open Playlists"
                        scanProgress.active -> null
                        filteredByLatencyCount > 0 -> "Open Settings"
                        else -> "Scan playlists"
                    },
                    onAction = when {
                        trimmedQuery.isNotEmpty() -> onOpenPlaylists
                        scanProgress.active -> null
                        filteredByLatencyCount > 0 -> onOpenSettings
                        else -> onRescanAll
                    }
                )
            }
        } else {
            items(filtered.take(visibleLimit), key = { it.id }) { ch ->
                val epg = remember(ch.id, epgMap, nowTick) { CatalogData.findEpgSnapshot(ch, epgMap, nowTick) }
                YouTubeChannelCard(
                    channel = ch,
                    isFavorite = favoriteIds.contains(ch.id),
                    epg = epg,
                    small = isSmall,
                    onWatch = { onWatchChannel(ch) },
                    onToggleFavorite = { onToggleFavorite(ch.id) },
                    onLongPress = { menuTarget = ch to "working" }
                )
            }

            if (filtered.size > visibleLimit) {
                item(span = { GridItemSpan(colCount) }) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        TvActionButton(
                            label = "Show More (${filtered.size - visibleLimit} left)",
                            onClick = { visibleLimit += pageSize }
                        )
                    }
                }
            }
        }
    }

    menuTarget?.let { (ch, source) ->
        ChannelActionDialog(
            channel = ch,
            isFavorite = favoriteIds.contains(ch.id),
            onPlay = { onWatchChannel(ch) },
            onToggleFavorite = { onToggleFavorite(ch.id) },
            onRemoveRecent = if (source == "recent") ({ onRemoveRecent(ch.id) }) else null,
            onRemoveFrequent = if (source == "frequent") ({ onRemoveFrequent(ch.id) }) else null,
            onHide = { onHideChannel(ch.id) },
            onDismiss = { menuTarget = null }
        )
    }
    }
}

@Composable
fun FavoritesIptvScreen(
    favoriteChannels: List<IptvChannel>,
    thumbnailSize: String,
    epgMap: Map<String, List<EpgProgram>>,
    nowTick: Long,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onHideChannel: (String) -> Unit = {}
) {
    val isSmall = thumbnailSize == "small"
    val colCount = if (isSmall) 4 else 3
    val spacing = if (isSmall) 12.dp else 16.dp
    var menuTarget by remember { mutableStateOf<IptvChannel?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(colCount),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        item(span = { GridItemSpan(colCount) }) {
            Column {
                Text(
                    text = "Favorites",
                    color = CinemaText,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Starred channels from any standard playlist. Hold OK on any channel to manage it.",
                    color = CinemaMuted,
                    fontSize = 12.sp
                )
            }
        }
        if (favoriteChannels.isEmpty()) {
            item(span = { GridItemSpan(colCount) }) {
                EmptyNoticeCard(
                    title = "No favorites yet",
                    message = "Hold OK on any channel on Home to add it to Favorites."
                )
            }
        } else {
            items(favoriteChannels, key = { it.id }) { ch ->
                YouTubeChannelCard(
                    channel = ch,
                    isFavorite = true,
                    epg = CatalogData.findEpgSnapshot(ch, epgMap, nowTick),
                    small = isSmall,
                    onWatch = { onWatchChannel(ch) },
                    onToggleFavorite = { onToggleFavorite(ch.id) },
                    onLongPress = { menuTarget = ch }
                )
            }
        }
    }

    menuTarget?.let { ch ->
        ChannelActionDialog(
            channel = ch,
            isFavorite = true,
            onPlay = { onWatchChannel(ch) },
            onToggleFavorite = { onToggleFavorite(ch.id) },
            onHide = { onHideChannel(ch.id) },
            onDismiss = { menuTarget = null }
        )
    }
    }
}
