package com.cinemahub.tv.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.cinemahub.tv.data.CatalogData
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
internal fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    singleLine: Boolean = true,
    imeAction: ImeAction = ImeAction.Done,
    focusRequester: FocusRequester = remember { FocusRequester() },
    accent: Color = CinemaRed,
    requireClickToActivate: Boolean = true,
    onImeAction: (() -> Unit)? = null
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val editFocusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    var isEditing by remember { mutableStateOf(!requireClickToActivate) }
    var sawEditFocus by remember { mutableStateOf(false) }
    var restoreFocusOnExit by remember { mutableStateOf(false) }

    LaunchedEffect(isEditing) {
        if (!requireClickToActivate) return@LaunchedEffect
        if (isEditing) {
            sawEditFocus = false
            kotlinx.coroutines.delay(30)
            runCatching { editFocusRequester.requestFocus() }
            keyboardController?.show()
        } else {
            keyboardController?.hide()
            if (restoreFocusOnExit) {
                restoreFocusOnExit = false
                kotlinx.coroutines.delay(30)
                runCatching { focusRequester.requestFocus() }
            }
        }
    }

    val activeHighlight = focused || isEditing
    val scale by animateFloatAsState(
        targetValue = if (activeHighlight) 1.015f else 1f,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "field_scale"
    )
    val bgColor by animateColorAsState(
        targetValue = if (isEditing) Color(0xFF282834) else if (focused) Color(0xFF22222D) else Color(0xFF101016),
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "field_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isEditing -> Color.White
            focused -> Color(0xFFF1F1F1)
            else -> Color.White.copy(alpha = 0.20f)
        },
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "field_border"
    )
    val haloColor by animateColorAsState(
        targetValue = if (isEditing) accent.copy(alpha = 0.42f) else if (focused) Color.White.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(durationMillis = 150, easing = FastOutSlowInEasing),
        label = "field_halo"
    )

    if (requireClickToActivate && !isEditing) {
        // Inactive focusable display box: moving D-pad focus here highlights it without opening the keyboard
        val displayText = when {
            value.isEmpty() -> placeholder
            password -> "•".repeat(value.length)
            else -> value
        }
        Box(
            modifier = modifier
                .zIndex(if (focused) 3f else 0f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .clickable { isEditing = true }
                .clip(RoundedCornerShape(10.dp))
                .background(haloColor)
                .padding(2.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(bgColor)
                .border(
                    width = if (focused) 2.dp else 1.2.dp,
                    color = borderColor,
                    shape = RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = displayText,
                color = if (value.isEmpty()) {
                    if (focused) Color(0xFFE4E4EE) else Color(0xFF8C8C9A)
                } else {
                    if (focused) Color.White else CinemaText
                },
                fontSize = 13.5.sp,
                fontWeight = if (focused) FontWeight.Medium else FontWeight.Normal,
                maxLines = if (singleLine) 1 else 4,
                overflow = TextOverflow.Ellipsis
            )
        }
    } else {
        // Active input field: mounted only after the user explicitly clicks / presses OK
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            maxLines = if (singleLine) 1 else 5,
            textStyle = TextStyle(
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            cursorBrush = SolidColor(Color.White),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(imeAction = if (singleLine) imeAction else ImeAction.Default),
            keyboardActions = KeyboardActions(
                onSearch = {
                    keyboardController?.hide()
                    if (requireClickToActivate) {
                        restoreFocusOnExit = true
                        isEditing = false
                    }
                    onImeAction?.invoke()
                },
                onDone = {
                    keyboardController?.hide()
                    if (requireClickToActivate) {
                        restoreFocusOnExit = true
                        isEditing = false
                    }
                    onImeAction?.invoke()
                }
            ),
            modifier = modifier
                .zIndex(3f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .focusRequester(if (requireClickToActivate) editFocusRequester else focusRequester)
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (requireClickToActivate) {
                        if (state.isFocused) {
                            sawEditFocus = true
                        } else if (sawEditFocus) {
                            keyboardController?.hide()
                            isEditing = false
                        }
                    }
                }
                .onPreviewKeyEvent { keyEvent ->
                    val native = keyEvent.nativeKeyEvent
                    if (requireClickToActivate && native.action == KeyEvent.ACTION_DOWN) {
                        if (native.keyCode == KeyEvent.KEYCODE_BACK) {
                            keyboardController?.hide()
                            restoreFocusOnExit = true
                            isEditing = false
                            return@onPreviewKeyEvent true
                        }
                        if (native.keyCode == KeyEvent.KEYCODE_DPAD_UP || native.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                            keyboardController?.hide()
                            restoreFocusOnExit = false
                            isEditing = false
                            return@onPreviewKeyEvent false
                        }
                        if (native.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || native.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                            return@onPreviewKeyEvent false
                        }
                    }
                    false
                },
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(haloColor)
                        .padding(2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(bgColor)
                        .border(
                            width = 2.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = Color(0xFFD6D6E2),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    innerTextField()
                }
            }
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
    untestedEnabledCount: Int = 0,
    enabledTotalCount: Int = 0,
    entryFocusTick: Int = 0,
    onAddUrl: (name: String, url: String, epgUrl: String) -> Unit,
    onPickFile: () -> Unit,
    onUpdatePlaylist: (id: String, name: String, url: String, epgUrl: String) -> Unit,
    onTogglePlaylistEnabled: (id: String, enabled: Boolean) -> Unit,
    onDeletePlaylist: (id: String) -> Unit,
    onScanAll: () -> Unit,
    onContinueNext500: () -> Unit = onScanAll,
    onScanAllRemaining: () -> Unit = onScanAll,
    onScanOne: (String) -> Unit,
    onCancelScan: () -> Unit,
    onRetestChannel: (IptvChannel) -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onUnhideChannel: (String) -> Unit = {},
    profileLabel: String = "Profile 2",
    embeddedInProfile: Boolean = false,
    onLockSidebarFocus: (Boolean) -> Unit = {}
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

    var statusFilter by remember { mutableStateOf("offline") } // "all", "offline", "untested", "working", "hidden"
    var searchQuery by remember { mutableStateOf("") }

    val offlineChannels = remember(channels) { channels.filter { it.status == ChannelStatus.OFFLINE || it.status == ChannelStatus.RESTRICTED } }
    val untestedChannels = remember(channels) { channels.filter { it.status == ChannelStatus.UNTESTED } }
    val nonWorkingChannels = remember(channels) { channels.filter { it.status != ChannelStatus.WORKING } }
    val workingChannels = remember(channels) { channels.filter { it.status == ChannelStatus.WORKING } }
    val hiddenIdSet = remember(hiddenChannels) { hiddenChannels.map { it.id }.toSet() }
    val allCombinedChannels = remember(channels, hiddenChannels) {
        val seen = LinkedHashMap<String, IptvChannel>(channels.size + hiddenChannels.size)
        for (c in channels) seen[c.id] = c
        for (c in hiddenChannels) seen.putIfAbsent(c.id, c)
        seen.values.toList()
    }
    val trimmedQuery = searchQuery.trim().lowercase()
    val shownChannels = remember(statusFilter, trimmedQuery, nonWorkingChannels, untestedChannels, workingChannels, hiddenChannels, allCombinedChannels) {
        if (trimmedQuery.isNotEmpty()) {
            allCombinedChannels.filter {
                it.name.lowercase().contains(trimmedQuery) ||
                    it.category.lowercase().contains(trimmedQuery) ||
                    it.playlistName.lowercase().contains(trimmedQuery) ||
                    (it.statusReason?.lowercase()?.contains(trimmedQuery) == true)
            }
        } else {
            when (statusFilter) {
                "all" -> allCombinedChannels
                "working" -> workingChannels
                "untested" -> untestedChannels
                "hidden" -> hiddenChannels
                else -> nonWorkingChannels
            }
        }
    }

    val addLinkFocus = remember { FocusRequester() }
    val scanPrimaryFocus = remember { FocusRequester() }
    val stopScanFocus = remember { FocusRequester() }
    val searchFieldFocus = remember { FocusRequester() }
    val hiddenTabFocus = remember { FocusRequester() }
    val nonWorkingTabFocus = remember { FocusRequester() }
    val editBtnRequesters = remember { HashMap<String, FocusRequester>() }
    val restoreBtnRequesters = remember { HashMap<String, FocusRequester>() }
    val retestBtnRequesters = remember { HashMap<String, FocusRequester>() }
    var pendingFocusRequester by remember { mutableStateOf<FocusRequester?>(null) }
    var focusTick by remember { mutableStateOf(0) }
    var wasScanning by remember { mutableStateOf(scanProgress.active) }
    var scanActionInitiated by remember { mutableStateOf(false) }
    var scanStopFocused by remember { mutableStateOf(false) }

    fun requestSoon(target: FocusRequester?) {
        val chosen = target ?: addLinkFocus
        runCatching { chosen.requestFocus() }
        pendingFocusRequester = chosen
        focusTick++
    }

    LaunchedEffect(entryFocusTick) {
        if (entryFocusTick > 0) {
            androidx.compose.runtime.withFrameNanos { }
            runCatching { addLinkFocus.requestFocus() }
        }
    }

    LaunchedEffect(focusTick) {
        if (focusTick == 0) return@LaunchedEffect
        val target = pendingFocusRequester
        pendingFocusRequester = null
        kotlinx.coroutines.delay(32)
        if (target != null) {
            val ok = runCatching { target.requestFocus() }.isSuccess
            if (!ok) runCatching { addLinkFocus.requestFocus() }
        } else {
            runCatching { addLinkFocus.requestFocus() }
        }
    }

    LaunchedEffect(scanProgress.active) {
        if (!wasScanning && scanProgress.active && scanActionInitiated) {
            scanActionInitiated = false
            onLockSidebarFocus(true)
            androidx.compose.runtime.withFrameNanos { }
            kotlinx.coroutines.delay(24)
            runCatching { stopScanFocus.requestFocus() }
            kotlinx.coroutines.delay(140)
            onLockSidebarFocus(false)
        } else if (wasScanning && !scanProgress.active && (scanStopFocused || scanActionInitiated)) {
            scanStopFocused = false
            scanActionInitiated = false
            onLockSidebarFocus(true)
            androidx.compose.runtime.withFrameNanos { }
            kotlinx.coroutines.delay(24)
            val ok = runCatching { scanPrimaryFocus.requestFocus() }.isSuccess
            if (!ok) runCatching { addLinkFocus.requestFocus() }
            kotlinx.coroutines.delay(180)
            onLockSidebarFocus(false)
        }
        wasScanning = scanProgress.active
        if (!scanProgress.active) {
            scanStopFocused = false
            scanActionInitiated = false
        }
    }

    val hasEnabledPlaylists = playlists.any { it.enabled }
    val scannedEnabledCount = (enabledTotalCount - untestedEnabledCount).coerceAtLeast(0)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 24.dp,
            end = 28.dp,
            top = if (embeddedInProfile) 8.dp else 18.dp,
            bottom = 28.dp
        ),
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
                        text = if (isInc) "$profileLabel Playlists" else "Playlists",
                        color = CinemaText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isInc) {
                            "M3U links & files here stay isolated inside $profileLabel."
                        } else {
                            "Edit M3U links or import local files. Fast 500-channel batch scan keeps setup quick."
                        },
                        color = CinemaMuted,
                        fontSize = 12.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvActionButton(
                        label = "Add Link",
                        primary = true,
                        accent = accent,
                        onClick = { showAddForm = !showAddForm },
                        modifier = Modifier.focusRequester(addLinkFocus)
                    )
                    TvActionButton(label = "Import Files", onClick = onPickFile)
                }
            }
        }

        // Fast 500-channel batch scan bar directly inside Playlists tab
        if (hasEnabledPlaylists || scanProgress.active) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isInc) IncognitoSurface else CinemaSurface)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = when {
                                    scanProgress.active -> scanProgress.label
                                    untestedEnabledCount > 0 -> "Scanned $scannedEnabledCount of $enabledTotalCount channels · $untestedEnabledCount remaining"
                                    enabledTotalCount > 0 -> "All $enabledTotalCount enabled channels checked · ${workingChannels.size} working"
                                    else -> "Ready for fast playlist scan (500 channels max per batch)"
                                },
                                color = CinemaText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    scanProgress.active -> "Checked ${scanProgress.checked} / ${scanProgress.total} in current batch (${scanProgress.workingFound} live)"
                                    untestedEnabledCount > 0 -> "Continue with the next 500 unscanned channels or scan all remaining at once."
                                    else -> "Scan reloads playlists and checks up to 500 channels first, or Scan All checks every channel."
                                },
                                color = CinemaMuted,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (scanProgress.active) {
                                TvActionButton(
                                    label = "Stop Scan",
                                    primary = true,
                                    accent = accent,
                                    onClick = {
                                        scanStopFocused = true
                                        onLockSidebarFocus(true)
                                        onCancelScan()
                                    },
                                    modifier = Modifier
                                        .focusRequester(stopScanFocus)
                                        .onFocusChanged { if (it.hasFocus) scanStopFocused = true }
                                )
                            } else if (untestedEnabledCount > 0) {
                                val nextBatch = minOf(500, untestedEnabledCount)
                                TvActionButton(
                                    label = "Continue Next $nextBatch",
                                    primary = true,
                                    accent = accent,
                                    onClick = {
                                        scanActionInitiated = true
                                        onContinueNext500()
                                    },
                                    modifier = Modifier.focusRequester(scanPrimaryFocus)
                                )
                                TvActionButton(
                                    label = "Scan All ($untestedEnabledCount)",
                                    onClick = {
                                        scanActionInitiated = true
                                        onScanAllRemaining()
                                    }
                                )
                                TvActionButton(
                                    label = "Rescan 500",
                                    onClick = {
                                        scanActionInitiated = true
                                        onScanAll()
                                    }
                                )
                            } else {
                                TvActionButton(
                                    label = "Scan 500",
                                    primary = true,
                                    accent = accent,
                                    onClick = {
                                        scanActionInitiated = true
                                        onScanAll()
                                    },
                                    modifier = Modifier.focusRequester(scanPrimaryFocus)
                                )
                                TvActionButton(
                                    label = "Scan All",
                                    onClick = {
                                        scanActionInitiated = true
                                        onScanAllRemaining()
                                    }
                                )
                            }
                        }
                    }

                    if (scanProgress.active) {
                        val pct = if (scanProgress.total > 0) {
                            (scanProgress.checked.toFloat() / scanProgress.total.toFloat()).coerceIn(0.03f, 1f)
                        } else {
                            0.08f
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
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
            }
        }

        if (showAddForm) {
            item {
                val detectedLinks = remember(newUrl, newName) {
                    CatalogData.extractPlaylistLinks(newUrl, newName)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isInc) IncognitoSurface else CinemaSurface)
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Add M3U Playlist Links",
                            color = CinemaText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (newUrl.isNotBlank()) {
                            Text(
                                text = if (detectedLinks.isNotEmpty()) {
                                    "Detected ${detectedLinks.size} link${if (detectedLinks.size == 1) "" else "s"}"
                                } else {
                                    "No valid http/https links detected yet"
                                },
                                color = if (detectedLinks.isNotEmpty()) Color(0xFF6EE7B7) else Color(0xFFFCD34D),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TvTextField(value = newName, onValueChange = { newName = it }, placeholder = "Playlist name (optional)", modifier = Modifier.weight(1f))
                        TvTextField(value = newEpg, onValueChange = { newEpg = it }, placeholder = "EPG XML URL (optional)", modifier = Modifier.weight(1f))
                    }
                    TvTextField(
                        value = newUrl,
                        onValueChange = { newUrl = it },
                        placeholder = "Paste 1 or more M3U links (one per line or separated by spaces)",
                        singleLine = false
                    )
                    Text(
                        text = "Paste multiple http:// or https:// links at once — scans up to 500 channels first for speed.",
                        color = CinemaMuted,
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvActionButton(
                            label = if (detectedLinks.size > 1) "Save & Scan (${detectedLinks.size})" else "Save & Scan",
                            primary = true,
                            accent = accent,
                            onClick = {
                                if (detectedLinks.isNotEmpty()) {
                                    scanActionInitiated = true
                                    onAddUrl(newName.trim(), newUrl, newEpg.trim())
                                    newName = ""
                                    newUrl = ""
                                    newEpg = ""
                                    showAddForm = false
                                    requestSoon(addLinkFocus)
                                }
                            }
                        )
                        TvActionButton(
                            label = "Cancel",
                            onClick = {
                                showAddForm = false
                                requestSoon(addLinkFocus)
                            }
                        )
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
                val plUntested = (pl.channelCount - pl.workingCount - pl.offlineCount - pl.restrictedCount).coerceAtLeast(0)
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
                                    requestSoon(editBtnRequesters[pl.id] ?: addLinkFocus)
                                }
                            )
                            TvActionButton(
                                label = "Cancel",
                                onClick = {
                                    editingId = null
                                    requestSoon(editBtnRequesters[pl.id] ?: addLinkFocus)
                                }
                            )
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
                                    text = buildString {
                                        append("${pl.workingCount} working · ${pl.offlineCount} offline")
                                        if (plUntested > 0) append(" · $plUntested unscanned")
                                        append(" · ${pl.channelCount} total")
                                        if (pl.epgUrl != null || pl.detectedEpgUrls.isNotEmpty()) append(" · EPG linked")
                                    },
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
                                    TvActionButton(
                                        label = "Scan 500",
                                        onClick = {
                                            scanActionInitiated = true
                                            onScanOne(pl.id)
                                        }
                                    )
                                }
                                TvActionButton(
                                    label = "Edit",
                                    onClick = {
                                        editingId = pl.id
                                        editName = pl.name
                                        editUrl = pl.url
                                        editEpg = pl.epgUrl ?: ""
                                    },
                                    modifier = Modifier.focusRequester(editBtnRequesters.getOrPut(pl.id) { FocusRequester() })
                                )
                                TvActionButton(
                                    label = "Delete",
                                    onClick = {
                                        val idx = playlists.indexOfFirst { it.id == pl.id }
                                        val neighbor = playlists.getOrNull(idx + 1) ?: playlists.getOrNull(idx - 1)
                                        onDeletePlaylist(pl.id)
                                        requestSoon(neighbor?.let { editBtnRequesters[it.id] } ?: addLinkFocus)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Search bar inside Playlists — finds online, offline, unscanned, and hidden channels
        item {
            Column(
                modifier = Modifier.padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = "Search all channels (online, offline, unscanned, hidden)...",
                        imeAction = ImeAction.Search,
                        focusRequester = searchFieldFocus,
                        modifier = Modifier.weight(1f)
                    )
                    if (searchQuery.isNotEmpty()) {
                        TvActionButton(
                            label = "Clear",
                            onClick = {
                                searchQuery = ""
                                requestSoon(searchFieldFocus)
                            }
                        )
                    }
                }
                if (trimmedQuery.isNotEmpty()) {
                    Text(
                        text = "Searching all channels · ${shownChannels.size} found",
                        color = CinemaMuted,
                        fontSize = 11.sp
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TvFilterChip(
                        label = "All (${allCombinedChannels.size})",
                        selected = trimmedQuery.isEmpty() && statusFilter == "all",
                        onClick = {
                            searchQuery = ""
                            statusFilter = "all"
                        },
                        accent = if (isInc) IncognitoAccent else CinemaText
                    )
                    TvFilterChip(
                        label = "Non-working (${nonWorkingChannels.size})",
                        selected = trimmedQuery.isEmpty() && statusFilter == "offline",
                        onClick = {
                            searchQuery = ""
                            statusFilter = "offline"
                        },
                        accent = if (isInc) IncognitoAccent else CinemaText,
                        modifier = Modifier.focusRequester(nonWorkingTabFocus)
                    )
                    if (untestedChannels.isNotEmpty()) {
                        TvFilterChip(
                            label = "Unscanned (${untestedChannels.size})",
                            selected = trimmedQuery.isEmpty() && statusFilter == "untested",
                            onClick = {
                                searchQuery = ""
                                statusFilter = "untested"
                            },
                            accent = if (isInc) IncognitoAccent else CinemaText
                        )
                    }
                    TvFilterChip(
                        label = "Working (${workingChannels.size})",
                        selected = trimmedQuery.isEmpty() && statusFilter == "working",
                        onClick = {
                            searchQuery = ""
                            statusFilter = "working"
                        },
                        accent = if (isInc) IncognitoAccent else CinemaText
                    )
                    TvFilterChip(
                        label = "Hidden (${hiddenChannels.size})",
                        selected = trimmedQuery.isEmpty() && statusFilter == "hidden",
                        onClick = {
                            searchQuery = ""
                            statusFilter = "hidden"
                        },
                        accent = if (isInc) IncognitoAccent else CinemaText,
                        modifier = Modifier.focusRequester(hiddenTabFocus)
                    )
                }
            }
        }

        if (shownChannels.isEmpty()) {
            item {
                Text(
                    text = if (trimmedQuery.isNotEmpty()) "No channels matched \"$searchQuery\"." else "No channels in this list yet.",
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        } else {
            val cappedRows = shownChannels.distinctBy { it.id }.take(120)
            items(cappedRows, key = { "${if (trimmedQuery.isNotEmpty()) "q" else statusFilter}_${it.id}" }) { ch ->
                val isFav = favoriteIds.contains(ch.id)
                val isHidden = hiddenIdSet.contains(ch.id)
                val statusLabel = when {
                    isHidden -> "HIDDEN"
                    ch.status == ChannelStatus.WORKING -> "LIVE"
                    ch.status == ChannelStatus.UNTESTED -> "UNSCANNED"
                    else -> "OFFLINE"
                }
                val statusColor = when {
                    isHidden -> Color(0xFFF59E0B)
                    ch.status == ChannelStatus.WORKING -> Color(0xFF10B981)
                    ch.status == ChannelStatus.UNTESTED -> Color(0xFF475569)
                    else -> Color(0xFF6B7280)
                }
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = ch.name,
                                color = CinemaText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Text(
                                text = statusLabel,
                                color = Color.White,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(statusColor.copy(alpha = 0.85f))
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = "${ch.playlistName} · ${ch.category}" + (if (ch.statusReason != null) " · ${ch.statusReason}" else ""),
                            color = CinemaMuted,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (isHidden) {
                            TvActionButton(
                                label = "Restore",
                                primary = true,
                                accent = accent,
                                onClick = {
                                    val idx = cappedRows.indexOfFirst { it.id == ch.id }
                                    val neighbor = cappedRows.getOrNull(idx + 1) ?: cappedRows.getOrNull(idx - 1)
                                    onUnhideChannel(ch.id)
                                    requestSoon(neighbor?.let { restoreBtnRequesters[it.id] } ?: hiddenTabFocus)
                                },
                                modifier = Modifier.focusRequester(restoreBtnRequesters.getOrPut(ch.id) { FocusRequester() })
                            )
                            TvActionButton(label = "Play", onClick = { onWatchChannel(ch) })
                        } else {
                            TvActionButton(label = if (isFav) "★" else "☆", onClick = { onToggleFavorite(ch.id) })
                            TvActionButton(
                                label = "Retest",
                                onClick = {
                                    val idx = cappedRows.indexOfFirst { it.id == ch.id }
                                    val neighbor = cappedRows.getOrNull(idx + 1) ?: cappedRows.getOrNull(idx - 1)
                                    onRetestChannel(ch)
                                    requestSoon(neighbor?.let { retestBtnRequesters[it.id] } ?: nonWorkingTabFocus)
                                },
                                modifier = Modifier.focusRequester(retestBtnRequesters.getOrPut(ch.id) { FocusRequester() })
                            )
                            TvActionButton(label = "Play", primary = ch.status == ChannelStatus.WORKING, accent = accent, onClick = { onWatchChannel(ch) })
                        }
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
    entryFocusTick: Int = 0,
    onQueryChange: (String) -> Unit,
    onVoiceSearch: () -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit
) {
    val isSmall = thumbnailSize == "small"
    val isLarge = thumbnailSize == "large"
    val colCount = when {
        isSmall -> 4
        isLarge -> 2
        else -> 3
    }
    val spacing = when {
        isSmall -> 12.dp
        isLarge -> 20.dp
        else -> 16.dp
    }
    val searchFieldFocus = remember { FocusRequester() }
    LaunchedEffect(entryFocusTick) {
        if (entryFocusTick > 0) {
            androidx.compose.runtime.withFrameNanos { }
            runCatching { searchFieldFocus.requestFocus() }
        }
    }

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
        contentPadding = PaddingValues(start = 24.dp, end = 28.dp, top = 18.dp, bottom = 28.dp),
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
                        focusRequester = searchFieldFocus,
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

        items(results.distinctBy { it.id }.take(60), key = { it.id }) { ch ->
            val epg = remember(ch.id, epgMap, nowTick) {
                com.cinemahub.tv.data.CatalogData.findEpgSnapshot(ch, epgMap, nowTick)
            }
            YouTubeChannelCard(
                channel = ch,
                isFavorite = favoriteIds.contains(ch.id),
                epg = epg,
                small = isSmall,
                size = thumbnailSize,
                onWatch = { onWatchChannel(ch) },
                onToggleFavorite = { onToggleFavorite(ch.id) },
                onLongPress = { onToggleFavorite(ch.id) }
            )
        }
    }
}

@Composable
fun IncognitoWorkspaceScreen(
    profileName: String,
    autoDeleteDays: Int,
    lastUsedAt: Long,
    playlists: List<IptvPlaylist>,
    channels: List<IptvChannel>,
    workingChannels: List<IptvChannel>,
    favoriteChannels: List<IptvChannel>,
    hiddenChannels: List<IptvChannel> = emptyList(),
    favoriteIds: Set<String>,
    thumbnailSize: String,
    epgMap: Map<String, List<EpgProgram>>,
    scanProgress: ScanProgress,
    untestedEnabledCount: Int = 0,
    enabledTotalCount: Int = 0,
    nowTick: Long,
    pinSet: Boolean,
    unlocked: Boolean,
    onUnlock: (String) -> Boolean,
    onSetPin: (String?) -> Unit,
    onLock: () -> Unit,
    onExit: () -> Unit,
    onClearAll: () -> Unit,
    onRenameProfile: (String) -> Unit,
    onSetAutoDeleteDays: (Int) -> Unit,
    onDeleteProfile: () -> Unit,
    onAddUrl: (name: String, url: String, epgUrl: String) -> Unit,
    onPickFile: () -> Unit,
    onUpdatePlaylist: (id: String, name: String, url: String, epgUrl: String) -> Unit,
    onTogglePlaylistEnabled: (id: String, enabled: Boolean) -> Unit,
    onDeletePlaylist: (id: String) -> Unit,
    onScanAll: () -> Unit,
    onContinueNext500: () -> Unit = onScanAll,
    onScanAllRemaining: () -> Unit = onScanAll,
    onScanOne: (String) -> Unit,
    onCancelScan: () -> Unit,
    onRetestChannel: (IptvChannel) -> Unit,
    onWatchChannel: (IptvChannel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onUnhideChannel: (String) -> Unit = {},
    onLockSidebarFocus: (Boolean) -> Unit = {}
) {
    var tab by remember { mutableStateOf("home") } // "home", "favorites", "playlists", "settings"
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var renameInput by remember(profileName) { mutableStateOf(profileName) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val autoDeleteOptions = listOf(0 to "Off", 7 to "7d", 14 to "14d", 30 to "30d", 60 to "60d", 90 to "90d")
    val daysRemaining = if (autoDeleteDays > 0 && lastUsedAt > 0L) {
        val leftMs = (lastUsedAt + autoDeleteDays * 86_400_000L) - nowTick
        kotlin.math.ceil(leftMs.toDouble() / 86_400_000.0).toInt().coerceAtLeast(0)
    } else null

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
                Text(text = "$profileName Locked", color = CinemaText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(text = "Enter your PIN to open this separate profile.", color = CinemaMuted, fontSize = 12.sp)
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

    val favChipFocus = remember { FocusRequester() }
    val incCardRequesters = remember { HashMap<String, FocusRequester>() }
    var incPendingRestoreId by remember { mutableStateOf<String?>(null) }
    var incRestoreTick by remember { mutableStateOf(0) }
    var incWasScanning by remember { mutableStateOf(scanProgress.active) }
    var incStopFocused by remember { mutableStateOf(false) }

    LaunchedEffect(incRestoreTick) {
        if (incRestoreTick == 0) return@LaunchedEffect
        val targetId = incPendingRestoreId
        incPendingRestoreId = null
        onLockSidebarFocus(true)
        kotlinx.coroutines.delay(32)
        val req = if (targetId != null) incCardRequesters[targetId] else null
        val ok = req != null && runCatching { req.requestFocus() }.isSuccess
        if (!ok) {
            runCatching { favChipFocus.requestFocus() }
        }
        kotlinx.coroutines.delay(120)
        onLockSidebarFocus(false)
    }

    LaunchedEffect(scanProgress.active) {
        if (incWasScanning && !scanProgress.active && incStopFocused) {
            incStopFocused = false
            onLockSidebarFocus(true)
            androidx.compose.runtime.withFrameNanos { }
            kotlinx.coroutines.delay(24)
            runCatching { favChipFocus.requestFocus() }
            kotlinx.coroutines.delay(180)
            onLockSidebarFocus(false)
        }
        incWasScanning = scanProgress.active
        if (!scanProgress.active) incStopFocused = false
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IncognitoCanvas)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 28.dp, top = 14.dp, bottom = 6.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(IncognitoSurface)
                .border(1.dp, IncognitoAccent.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = profileName,
                        color = CinemaText,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(IncognitoAccent.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Separate",
                            color = Color(0xFFA5B4FC),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                Text(
                    text = "Kept apart from Home & search" +
                        (if (daysRemaining != null) " · Auto-deletes in ${daysRemaining}d" else ""),
                    color = CinemaMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TvFilterChip(
                    label = "Working (${workingChannels.size})",
                    selected = tab == "home",
                    onClick = { tab = "home" },
                    accent = IncognitoAccent
                )
                TvFilterChip(
                    label = "Favorites (${favoriteChannels.size})",
                    selected = tab == "favorites",
                    onClick = { tab = "favorites" },
                    accent = IncognitoAccent,
                    modifier = Modifier.focusRequester(favChipFocus)
                )
                TvFilterChip(
                    label = "Playlists (${playlists.size})",
                    selected = tab == "playlists",
                    onClick = { tab = "playlists" },
                    accent = IncognitoAccent
                )
                TvFilterChip(
                    label = "Profile Settings",
                    selected = tab == "settings",
                    onClick = { tab = "settings" },
                    accent = IncognitoAccent
                )
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(20.dp)
                        .background(Color.White.copy(alpha = 0.15f))
                )
                if (pinSet) {
                    TvActionButton(label = "Lock", compact = true, onClick = onLock)
                }
                TvActionButton(
                    label = "Switch to Main",
                    primary = true,
                    compact = true,
                    accent = IncognitoAccent,
                    onClick = onExit
                )
            }
        }

        if (scanProgress.active && tab != "playlists") {
            Box(modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
                ScanProgressBanner(
                    label = scanProgress.label,
                    checked = scanProgress.checked,
                    total = scanProgress.total,
                    accent = IncognitoAccent,
                    onCancel = {
                        incStopFocused = true
                        onLockSidebarFocus(true)
                        onCancelScan()
                    },
                    onCancelFocusChanged = { incStopFocused = it }
                )
            }
        }

        val incIsSmall = thumbnailSize == "small"
        val incIsLarge = thumbnailSize == "large"
        val incCols = when {
            incIsSmall -> 4
            incIsLarge -> 2
            else -> 3
        }
        val incGap = when {
            incIsSmall -> 12.dp
            incIsLarge -> 20.dp
            else -> 16.dp
        }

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
                                title = "No working channels in $profileName",
                                message = "Add an M3U link or import file inside $profileName Playlists.",
                                actionLabel = "Open Playlists",
                                onAction = { tab = "playlists" }
                            )
                        }
                    } else {
                        items(workingChannels.distinctBy { it.id }.take(48), key = { it.id }) { ch ->
                            val epg = remember(ch.id, epgMap, nowTick) {
                                com.cinemahub.tv.data.CatalogData.findEpgSnapshot(ch, epgMap, nowTick)
                            }
                            YouTubeChannelCard(
                                channel = ch,
                                isFavorite = favoriteIds.contains(ch.id),
                                epg = epg,
                                small = incIsSmall,
                                size = thumbnailSize,
                                incognito = true,
                                onWatch = { onWatchChannel(ch) },
                                onToggleFavorite = { onToggleFavorite(ch.id) },
                                onLongPress = { onToggleFavorite(ch.id) }
                            )
                        }
                    }
                }
            }
            "favorites" -> {
                val incFavIdsSnapshot = favoriteChannels.map { it.id }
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
                                title = "No favorites in $profileName yet",
                                message = "Hold OK on channels inside $profileName to pin them here."
                            )
                        }
                    } else {
                        items(favoriteChannels.distinctBy { it.id }, key = { it.id }) { ch ->
                            val epg = remember(ch.id, epgMap, nowTick) {
                                com.cinemahub.tv.data.CatalogData.findEpgSnapshot(ch, epgMap, nowTick)
                            }
                            val req = incCardRequesters.getOrPut(ch.id) { FocusRequester() }
                            YouTubeChannelCard(
                                channel = ch,
                                isFavorite = true,
                                epg = epg,
                                small = incIsSmall,
                                size = thumbnailSize,
                                incognito = true,
                                onWatch = { onWatchChannel(ch) },
                                onToggleFavorite = {
                                    onLockSidebarFocus(true)
                                    val idx = incFavIdsSnapshot.indexOf(ch.id)
                                    val neighbor = incFavIdsSnapshot.getOrNull(idx + 1) ?: incFavIdsSnapshot.getOrNull(idx - 1)
                                    onToggleFavorite(ch.id)
                                    incPendingRestoreId = neighbor
                                    incRestoreTick++
                                },
                                onLongPress = {
                                    onLockSidebarFocus(true)
                                    val idx = incFavIdsSnapshot.indexOf(ch.id)
                                    val neighbor = incFavIdsSnapshot.getOrNull(idx + 1) ?: incFavIdsSnapshot.getOrNull(idx - 1)
                                    onToggleFavorite(ch.id)
                                    incPendingRestoreId = neighbor
                                    incRestoreTick++
                                },
                                modifier = Modifier.focusRequester(req)
                            )
                        }
                    }
                }
            }
            "playlists" -> {
                PlaylistsIptvScreen(
                    scope = PlaylistScope.INCOGNITO,
                    profileLabel = profileName,
                    embeddedInProfile = true,
                    playlists = playlists,
                    channels = channels,
                    hiddenChannels = hiddenChannels,
                    favoriteIds = favoriteIds,
                    scanProgress = scanProgress,
                    untestedEnabledCount = untestedEnabledCount,
                    enabledTotalCount = enabledTotalCount,
                    onAddUrl = onAddUrl,
                    onPickFile = onPickFile,
                    onUpdatePlaylist = onUpdatePlaylist,
                    onTogglePlaylistEnabled = onTogglePlaylistEnabled,
                    onDeletePlaylist = onDeletePlaylist,
                    onScanAll = onScanAll,
                    onContinueNext500 = onContinueNext500,
                    onScanAllRemaining = onScanAllRemaining,
                    onScanOne = onScanOne,
                    onCancelScan = onCancelScan,
                    onRetestChannel = onRetestChannel,
                    onWatchChannel = onWatchChannel,
                    onToggleFavorite = onToggleFavorite,
                    onUnhideChannel = onUnhideChannel,
                    onLockSidebarFocus = onLockSidebarFocus
                )
            }
            "settings" -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(IncognitoSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = "Profile Name", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                TvTextField(
                                    value = renameInput,
                                    onValueChange = { renameInput = it },
                                    placeholder = "Profile 2",
                                    modifier = Modifier.weight(1f)
                                )
                                TvActionButton(
                                    label = "Save Name",
                                    primary = true,
                                    accent = IncognitoAccent,
                                    onClick = {
                                        if (renameInput.trim().isNotEmpty()) onRenameProfile(renameInput.trim())
                                    }
                                )
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(IncognitoSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(16.dp),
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
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(IncognitoSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = "Auto-delete if unused", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Automatically removes $profileName and all its data if not opened for the chosen number of days.",
                                color = CinemaMuted,
                                fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                autoDeleteOptions.forEach { (days, label) ->
                                    TvActionButton(
                                        label = label,
                                        primary = autoDeleteDays == days,
                                        accent = IncognitoAccent,
                                        onClick = { onSetAutoDeleteDays(days) }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(IncognitoSurface)
                                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(text = "Clear or Delete Profile", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "Clear erases playlists and favorites; Delete removes $profileName completely from the sidebar.",
                                color = CinemaMuted,
                                fontSize = 12.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (confirmClear) {
                                    TvActionButton(
                                        label = "Confirm Clear",
                                        primary = true,
                                        accent = Color(0xFFD97706),
                                        onClick = {
                                            confirmClear = false
                                            onClearAll()
                                        }
                                    )
                                    TvActionButton(label = "Cancel", onClick = { confirmClear = false })
                                } else {
                                    TvActionButton(label = "Clear Data", onClick = { confirmClear = true })
                                }

                                if (confirmDelete) {
                                    TvActionButton(
                                        label = "Confirm Delete",
                                        primary = true,
                                        accent = Color(0xFFDC2626),
                                        onClick = {
                                            confirmDelete = false
                                            onDeleteProfile()
                                        }
                                    )
                                    TvActionButton(label = "Cancel", onClick = { confirmDelete = false })
                                } else {
                                    TvActionButton(
                                        label = "Delete $profileName",
                                        primary = true,
                                        accent = Color(0xFFDC2626),
                                        onClick = { confirmDelete = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
