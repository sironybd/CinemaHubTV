package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.cinemahub.tv.data.ChannelStatus
import com.cinemahub.tv.data.EpgProgram
import com.cinemahub.tv.data.IptvChannel
import com.cinemahub.tv.data.IptvPlaylist
import com.cinemahub.tv.data.PlaylistScope
import com.cinemahub.tv.data.ScanProgress
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaSurface
import com.cinemahub.tv.ui.theme.CinemaText

@Composable
private fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0E0E13))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
            .clickable {
                focusRequester.requestFocus()
                keyboardController?.show()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (value.isEmpty()) {
            Text(text = placeholder, color = Color(0xFF7B7B88), fontSize = 13.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = CinemaText, fontSize = 13.sp),
            cursorBrush = SolidColor(Color.White),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboardController?.hide()
                    onImeAction?.invoke()
                },
                onDone = {
                    keyboardController?.hide()
                    onImeAction?.invoke()
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
        )
    }
}

@Composable
fun PlaylistsIptvScreen(
    scope: PlaylistScope,
    playlists: List<IptvPlaylist>,
    channels: List<IptvChannel>,
    hiddenChannels: List<IptvChannel> = emptyList(),
    favoriteIds: Set<String>,
    scanProgress: ScanProgress,
    onAddUrl: (name: String, url: String, epgUrl: String) -> Unit,
    onPickFile: () -> Unit,
    onUpdatePlaylist: (id: String, name: String, url: String, epgUrl: String) -> Unit,
    onTogglePlaylistEnabled: (id: String, enabled: Boolean) -> Unit,
    onDeletePlaylist: (id: String) -> Unit,
    onScanAll: () -> Unit,
    onScanOne: (String) -> Unit,
    onCancelScan: () -> Unit,
    onRetestChannel: (IptvChannel) -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onUnhideChannel: (String) -> Unit = {}
) {
    val isInc = scope == PlaylistScope.INCOGNITO
    val accent = if (isInc) IncognitoAccent else CinemaRed

    var showAddForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }
    var newEpg by remember { mutableStateOf("") }

    var editingId by remember { mutableStateOf<String?>(null) }
    var editName by remember { mutableStateOf("") }
    var editUrl by remember { mutableStateOf("") }
    var editEpg by remember { mutableStateOf("") }

    var statusFilter by remember { mutableStateOf("offline") } // "offline", "working", "hidden"

    val offlineChannels = remember(channels) { channels.filter { it.status != ChannelStatus.WORKING } }
    val workingChannels = remember(channels) { channels.filter { it.status == ChannelStatus.WORKING } }
    val shownChannels = when (statusFilter) {
        "working" -> workingChannels
        "hidden" -> hiddenChannels
        else -> offlineChannels
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = if (isInc) "Incognito Playlists" else "Playlists",
                        color = CinemaText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isInc) {
                            "Private M3U links & files stay isolated inside Incognito mode."
                        } else {
                            "Edit M3U links or import local files. Non-working channels stay here, off Home."
                        },
                        color = CinemaMuted,
                        fontSize = 12.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvActionButton(label = "Add Link", primary = true, accent = accent, onClick = { showAddForm = !showAddForm })
                    TvActionButton(label = "Import File", onClick = onPickFile)
                    if (scanProgress.active) {
                        TvActionButton(label = "Stop", onClick = onCancelScan)
                    } else {
                        TvActionButton(label = "Scan All", onClick = onScanAll)
                    }
                }
            }
        }

        if (scanProgress.active) {
            item {
                ScanProgressBanner(
                    label = scanProgress.label,
                    checked = scanProgress.checked,
                    total = scanProgress.total,
                    accent = accent,
                    onCancel = onCancelScan
                )
            }
        }

        if (showAddForm) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isInc) IncognitoSurface else CinemaSurface)
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(text = "Add M3U Playlist Link", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvTextField(value = newName, onValueChange = { newName = it }, placeholder = "Playlist name", modifier = Modifier.weight(1f))
                        TvTextField(value = newEpg, onValueChange = { newEpg = it }, placeholder = "EPG XML URL (optional)", modifier = Modifier.weight(1f))
                    }
                    TvTextField(value = newUrl, onValueChange = { newUrl = it }, placeholder = "https://.../playlist.m3u")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvActionButton(
                            label = "Save & Scan",
                            primary = true,
                            accent = accent,
                            onClick = {
                                if (newUrl.isNotBlank()) {
                                    onAddUrl(newName.ifBlank { "Custom Playlist" }, newUrl.trim(), newEpg.trim())
                                    newName = ""
                                    newUrl = ""
                                    newEpg = ""
                                    showAddForm = false
                                }
                            }
                        )
                        TvActionButton(label = "Cancel", onClick = { showAddForm = false })
                    }
                }
            }
        }

        if (playlists.isEmpty()) {
            item {
                EmptyNoticeCard(
                    title = "No playlists added yet",
                    message = "Add an M3U link or import a local .m3u / .m3u8 file to start scanning."
                )
            }
        } else {
            items(playlists, key = { it.id }) { pl ->
                val isEditing = editingId == pl.id
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isInc) IncognitoSurface else CinemaSurface)
                        .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isEditing) {
                        TvTextField(value = editName, onValueChange = { editName = it }, placeholder = "Playlist name")
                        if (pl.sourceType == "url") {
                            TvTextField(value = editUrl, onValueChange = { editUrl = it }, placeholder = "M3U URL")
                        }
                        TvTextField(value = editEpg, onValueChange = { editEpg = it }, placeholder = "EPG URL (optional)")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvActionButton(
                                label = "Save",
                                primary = true,
                                accent = accent,
                                onClick = {
                                    onUpdatePlaylist(pl.id, editName, editUrl, editEpg)
                                    editingId = null
                                }
                            )
                            TvActionButton(label = "Cancel", onClick = { editingId = null })
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "${pl.name} · ${if (pl.sourceType == "file") "File" else "URL"}" +
                                        if (!pl.enabled) " · Disabled" else "",
                                    color = CinemaText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = pl.fileName ?: pl.url,
                                    color = CinemaMuted,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pl.workingCount} working · ${pl.offlineCount} offline · ${pl.channelCount} total" +
                                        if (pl.epgUrl != null || pl.detectedEpgUrls.isNotEmpty()) " · EPG linked" else "",
                                    color = Color(0xFFC8C8D2),
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                if (pl.lastError != null) {
                                    Text(text = pl.lastError, color = Color(0xFFFCA5A5), fontSize = 11.sp)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                TvActionButton(
                                    label = if (pl.enabled) "On" else "Off",
                                    onClick = { onTogglePlaylistEnabled(pl.id, !pl.enabled) }
                                )
                                if (pl.sourceType == "url") {
                                    TvActionButton(label = "Scan", onClick = { onScanOne(pl.id) })
                                }
                                TvActionButton(
                                    label = "Edit",
                                    onClick = {
                                        editingId = pl.id
                                        editName = pl.name
                                        editUrl = pl.url
                                        editEpg = pl.epgUrl ?: ""
                                    }
                                )
                                TvActionButton(label = "Delete", onClick = { onDeletePlaylist(pl.id) })
                            }
                        }
                    }
                }
            }
        }

        // Inspector tabs for Non-working vs Working channels
        item {
            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvFilterChip(
                    label = "Non-working (${offlineChannels.size})",
                    selected = statusFilter == "offline",
                    onClick = { statusFilter = "offline" },
                    accent = if (isInc) IncognitoAccent else CinemaText
                )
                TvFilterChip(
                    label = "Working (${workingChannels.size})",
                    selected = statusFilter == "working",
                    onClick = { statusFilter = "working" },
                    accent = if (isInc) IncognitoAccent else CinemaText
                )
                TvFilterChip(
                    label = "Hidden (${hiddenChannels.size})",
                    selected = statusFilter == "hidden",
                    onClick = { statusFilter = "hidden" },
                    accent = if (isInc) IncognitoAccent else CinemaText
                )
            }
        }

        items(shownChannels.take(100), key = { "${statusFilter}_${it.id}" }) { ch ->
            val isFav = favoriteIds.contains(ch.id)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (isInc) IncognitoSurface else CinemaSurface)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(text = ch.name, color = CinemaText, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = "${ch.playlistName} · ${ch.category}" + (if (ch.statusReason != null) " · ${ch.statusReason}" else ""),
                        color = CinemaMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (statusFilter == "hidden") {
                        TvActionButton(label = "Restore", primary = true, accent = accent, onClick = { onUnhideChannel(ch.id) })
                    } else {
                        TvActionButton(label = if (isFav) "★" else "☆", onClick = { onToggleFavorite(ch.id) })
                        TvActionButton(label = "Retest", onClick = { onRetestChannel(ch) })
                        TvActionButton(label = "Play", primary = ch.status == ChannelStatus.WORKING, accent = accent, onClick = { onWatchChannel(ch) })
                    }
                }
            }
        }
    }
}

@Composable
fun SearchIptvScreen(
    query: String,
    workingChannels: List<IptvChannel>,
    favoriteIds: Set<String>,
    thumbnailSize: String,
    epgMap: Map<String, List<EpgProgram>>,
    nowTick: Long,
    onQueryChange: (String) -> Unit,
    onVoiceSearch: () -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    val isSmall = thumbnailSize == "small"
    val colCount = if (isSmall) 4 else 3
    val spacing = if (isSmall) 12.dp else 16.dp

    val results = remember(query, workingChannels) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) workingChannels.take(36)
        else workingChannels.filter {
            it.name.lowercase().contains(q) ||
                it.category.lowercase().contains(q) ||
                it.playlistName.lowercase().contains(q)
        }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(colCount),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        item(span = { GridItemSpan(colCount) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(text = "Search Working Channels", color = CinemaText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = "Press OK to type with your TV keyboard...",
                        imeAction = ImeAction.Search,
                        modifier = Modifier.weight(1f)
                    )
                    TvActionButton(label = "Voice Search", primary = true, onClick = onVoiceSearch)
                }
                Text(
                    text = "${results.size} matching channels · Uses Google TV voice search & default keyboard",
                    color = CinemaMuted,
                    fontSize = 12.sp
                )
            }
        }

        items(results.take(60), key = { it.id }) { ch ->
            YouTubeChannelCard(
                channel = ch,
                isFavorite = favoriteIds.contains(ch.id),
                epg = com.cinemahub.tv.data.CatalogData.findEpgSnapshot(ch, epgMap, nowTick),
                small = isSmall,
                onWatch = { onWatchChannel(ch) },
                onToggleFavorite = { onToggleFavorite(ch.id) }
            )
        }
    }
}

@Composable
fun IncognitoWorkspaceScreen(
    playlists: List<IptvPlaylist>,
    channels: List<IptvChannel>,
    workingChannels: List<IptvChannel>,
    favoriteChannels: List<IptvChannel>,
    hiddenChannels: List<IptvChannel> = emptyList(),
    favoriteIds: Set<String>,
    thumbnailSize: String,
    epgMap: Map<String, List<EpgProgram>>,
    scanProgress: ScanProgress,
    nowTick: Long,
    pinSet: Boolean,
    unlocked: Boolean,
    onUnlock: (String) -> Boolean,
    onSetPin: (String?) -> Unit,
    onLock: () -> Unit,
    onExit: () -> Unit,
    onClearAll: () -> Unit,
    onAddUrl: (name: String, url: String, epgUrl: String) -> Unit,
    onPickFile: () -> Unit,
    onUpdatePlaylist: (id: String, name: String, url: String, epgUrl: String) -> Unit,
    onTogglePlaylistEnabled: (id: String, enabled: Boolean) -> Unit,
    onDeletePlaylist: (id: String) -> Unit,
    onScanAll: () -> Unit,
    onScanOne: (String) -> Unit,
    onCancelScan: () -> Unit,
    onRetestChannel: (IptvChannel) -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onUnhideChannel: (String) -> Unit = {}
) {
    var tab by remember { mutableStateOf("home") } // "home", "favorites", "playlists", "security"
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }

    if (pinSet && !unlocked) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(IncognitoCanvas)
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.55f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(IncognitoSurface)
                    .border(1.dp, IncognitoAccent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(text = "Incognito Mode Locked", color = CinemaText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(text = "Enter your PIN to view private playlists and channels.", color = CinemaMuted, fontSize = 12.sp)
                TvTextField(value = pinInput, onValueChange = { pinInput = it }, placeholder = "Enter PIN", password = true)
                if (pinError.isNotEmpty()) {
                    Text(text = pinError, color = Color(0xFFFCA5A5), fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvActionButton(
                        label = "Unlock",
                        primary = true,
                        accent = IncognitoAccent,
                        onClick = {
                            if (!onUnlock(pinInput)) {
                                pinError = "Incorrect PIN."
                                pinInput = ""
                            } else {
                                pinError = ""
                                pinInput = ""
                            }
                        }
                    )
                    TvActionButton(label = "Back", onClick = onExit)
                }
            }
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IncognitoCanvas)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 14.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(IncognitoSurface)
                .border(1.dp, IncognitoAccent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(text = "Incognito Mode", color = CinemaText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(text = "Isolated private section · Never appears on Home or normal Favorites", color = CinemaMuted, fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pinSet) {
                    TvActionButton(label = "Lock", onClick = onLock)
                }
                TvActionButton(label = "Exit Incognito", primary = true, accent = IncognitoAccent, onClick = onExit)
            }
        }

        Row(
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TvFilterChip(label = "Working (${workingChannels.size})", selected = tab == "home", onClick = { tab = "home" }, accent = IncognitoAccent)
            TvFilterChip(label = "Favorites (${favoriteChannels.size})", selected = tab == "favorites", onClick = { tab = "favorites" }, accent = IncognitoAccent)
            TvFilterChip(label = "Playlists (${playlists.size})", selected = tab == "playlists", onClick = { tab = "playlists" }, accent = IncognitoAccent)
            TvFilterChip(label = "PIN & Clear", selected = tab == "security", onClick = { tab = "security" }, accent = IncognitoAccent)
        }

        val incIsSmall = thumbnailSize == "small"
        val incCols = if (incIsSmall) 4 else 3
        val incGap = if (incIsSmall) 12.dp else 16.dp

        when (tab) {
            "home" -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(incCols),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(incGap),
                    verticalArrangement = Arrangement.spacedBy(incGap)
                ) {
                    if (workingChannels.isEmpty()) {
                        item(span = { GridItemSpan(incCols) }) {
                            EmptyNoticeCard(
                                title = "No working Incognito channels",
                                message = "Add a private M3U link or import a file inside Incognito Playlists.",
                                actionLabel = "Open Playlists",
                                onAction = { tab = "playlists" }
                            )
                        }
                    } else {
                        items(workingChannels.take(48), key = { it.id }) { ch ->
                            YouTubeChannelCard(
                                channel = ch,
                                isFavorite = favoriteIds.contains(ch.id),
                                epg = com.cinemahub.tv.data.CatalogData.findEpgSnapshot(ch, epgMap, nowTick),
                                small = incIsSmall,
                                incognito = true,
                                onWatch = { onWatchChannel(ch) },
                                onToggleFavorite = { onToggleFavorite(ch.id) }
                            )
                        }
                    }
                }
            }
            "favorites" -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(incCols),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(incGap),
                    verticalArrangement = Arrangement.spacedBy(incGap)
                ) {
                    if (favoriteChannels.isEmpty()) {
                        item(span = { GridItemSpan(incCols) }) {
                            EmptyNoticeCard(
                                title = "No Incognito favorites yet",
                                message = "Star private channels inside Incognito to pin them here."
                            )
                        }
                    } else {
                        items(favoriteChannels, key = { it.id }) { ch ->
                            YouTubeChannelCard(
                                channel = ch,
                                isFavorite = true,
                                epg = com.cinemahub.tv.data.CatalogData.findEpgSnapshot(ch, epgMap, nowTick),
                                small = incIsSmall,
                                incognito = true,
                                onWatch = { onWatchChannel(ch) },
                                onToggleFavorite = { onToggleFavorite(ch.id) }
                            )
                        }
                    }
                }
            }
            "playlists" -> {
                PlaylistsIptvScreen(
                    scope = PlaylistScope.INCOGNITO,
                    playlists = playlists,
                    channels = channels,
                    hiddenChannels = hiddenChannels,
                    favoriteIds = favoriteIds,
                    scanProgress = scanProgress,
                    onAddUrl = onAddUrl,
                    onPickFile = onPickFile,
                    onUpdatePlaylist = onUpdatePlaylist,
                    onTogglePlaylistEnabled = onTogglePlaylistEnabled,
                    onDeletePlaylist = onDeletePlaylist,
                    onScanAll = onScanAll,
                    onScanOne = onScanOne,
                    onCancelScan = onCancelScan,
                    onRetestChannel = onRetestChannel,
                    onWatchChannel = onWatchChannel,
                    onToggleFavorite = onToggleFavorite,
                    onUnhideChannel = onUnhideChannel
                )
            }
            "security" -> {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(IncognitoSurface)
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(text = "Optional PIN Lock", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        TvTextField(value = newPin, onValueChange = { newPin = it }, placeholder = "Enter 4+ digit PIN", password = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvActionButton(
                                label = if (pinSet) "Update PIN" else "Set PIN",
                                primary = true,
                                accent = IncognitoAccent,
                                onClick = {
                                    if (newPin.trim().length >= 4) {
                                        onSetPin(newPin.trim())
                                        newPin = ""
                                    }
                                }
                            )
                            if (pinSet) {
                                TvActionButton(label = "Remove PIN", onClick = { onSetPin(null) })
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(IncognitoSurface)
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(text = "Clear Incognito Data", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(text = "Deletes all private playlists, favorites, and PIN from this TV.", color = CinemaMuted, fontSize = 12.sp)
                        TvActionButton(label = "Erase Incognito Data", primary = true, accent = Color(0xFFDC2626), onClick = onClearAll)
                    }
                }
            }
        }
    }
}
