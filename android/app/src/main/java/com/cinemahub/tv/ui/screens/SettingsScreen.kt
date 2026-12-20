package com.cinemahub.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.*
import com.cinemahub.tv.data.*
import com.cinemahub.tv.ui.theme.*

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SettingsScreen(
    servers: List<ServerConfig>,
    prefs: UserPreferences,
    isChecking: Boolean,
    discoveredMovieCount: Int,
    discoveredChannelCount: Int,
    onRecheckAndScanAll: () -> Unit,
    onAddCustomServer: (ServerConfig) -> Unit,
    onRemoveServer: (String) -> Unit,
    onUpdatePrefs: (UserPreferences) -> Unit,
    onClearCache: () -> Unit
) {
    var showAddForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newUrl by remember { mutableStateOf("") }
    var newApiKey by remember { mutableStateOf("") }
    var newProtocol by remember { mutableStateOf(ServerProtocol.M3U_IPTV) }
    var formHint by remember { mutableStateOf<String?>(null) }

    val availableCount = servers.count { it.status == ServerStatus.AVAILABLE }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Servers & Settings", color = CinemaText, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = "Unified International Mode · App UI: English · $availableCount/${servers.size} servers active · $discoveredMovieCount synced titles · $discoveredChannelCount imported channels",
                    color = CinemaMuted,
                    fontSize = 12.sp
                )
            }
        }

        // Actions Row
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onRecheckAndScanAll,
                    shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ButtonDefaults.colors(
                        containerColor = CinemaRed, contentColor = Color.White,
                        focusedContainerColor = Color(0xFFFF1F2B), focusedContentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isChecking) "Scanning..." else "Check & Scan All Servers", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { showAddForm = !showAddForm; formHint = null },
                    shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ButtonDefaults.colors(
                        containerColor = CinemaSurfaceVariant, contentColor = CinemaText,
                        focusedContainerColor = CinemaText, focusedContentColor = CinemaBlack
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Server / M3U", fontSize = 12.5.sp)
                }
                Button(
                    onClick = onClearCache,
                    shape = ButtonDefaults.shape(RoundedCornerShape(8.dp)),
                    colors = ButtonDefaults.colors(
                        containerColor = CinemaSurfaceVariant, contentColor = CinemaMuted,
                        focusedContainerColor = CinemaText, focusedContentColor = CinemaBlack
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text("Clear History & Cache", fontSize = 12.5.sp)
                }
            }
        }

        // Add Custom Server / M3U / Jellyfin / Emby / h5ai Form
        if (showAddForm) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CinemaSurface, RoundedCornerShape(12.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Add Authorized Server or Playlist (Janala-style Auto-Detection)", color = CinemaText, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("Supports h5ai, Apache/Nginx Autoindex, Jellyfin, Emby, Flussonic Live TV, M3U/M3U8, and personal NAS.", color = CinemaMuted, fontSize = 11.5.sp)

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ServerProtocol.entries, key = { it.name }) { proto ->
                            TvFilterChip(
                                label = proto.label,
                                selected = newProtocol == proto,
                                accentSelected = true,
                                onClick = { newProtocol = proto }
                            )
                        }
                    }

                    SettingsTextField("Server name (e.g., Home Jellyfin or BD IPTV)", newName) { newName = it }
                    SettingsTextField("URL (http:// or https://...)", newUrl) { newUrl = it }
                    if (newProtocol == ServerProtocol.JELLYFIN || newProtocol == ServerProtocol.EMBY) {
                        SettingsTextField("API Key (optional, saved only on device)", newApiKey) { newApiKey = it }
                    }

                    formHint?.let { Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp) }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                val trimmedUrl = newUrl.trim()
                                if (!trimmedUrl.startsWith("http://", true) && !trimmedUrl.startsWith("https://", true)) {
                                    formHint = "Please enter a valid http:// or https:// URL."
                                } else {
                                    val srv = ServerConfig(
                                        id = "custom_${System.currentTimeMillis()}",
                                        name = newName.trim().ifEmpty { newProtocol.label },
                                        protocol = newProtocol,
                                        baseUrl = trimmedUrl,
                                        apiKey = newApiKey.trim(),
                                        status = ServerStatus.UNTESTED,
                                        statusNote = "Checking & scanning...",
                                        isCustom = true
                                    )
                                    onAddCustomServer(srv)
                                    newName = ""; newUrl = ""; newApiKey = ""; showAddForm = false; formHint = null
                                }
                            },
                            colors = ButtonDefaults.colors(containerColor = CinemaRed, contentColor = Color.White)
                        ) { Text("Save, Test & Scan", fontSize = 12.5.sp) }
                        TvFilterChip("Cancel", false) { showAddForm = false; formHint = null }
                    }
                }
            }
        }

        // Language & Playback Preferences
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CinemaSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Content Language Priority (Tap to move first)", color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Current order: ${prefs.languageOrder.joinToString(" → ") { it.displayName }}",
                    color = CinemaMuted,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    prefs.languageOrder.forEachIndexed { idx, lang ->
                        TvFilterChip(
                            label = "${idx + 1}. ${lang.shortName}",
                            selected = idx == 0,
                            onClick = {
                                val next = listOf(lang) + prefs.languageOrder.filter { it != lang }
                                onUpdatePrefs(prefs.copy(languageOrder = next))
                            }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Default Subtitles:", color = CinemaMuted, fontSize = 12.sp)
                    listOf("en" to "English", "hi" to "Hindi", "bn" to "Bangla", "zh" to "Chinese", "off" to "Off").forEach { (code, label) ->
                        TvFilterChip(
                            label = label,
                            selected = prefs.defaultSubtitleLang == code,
                            accentSelected = true,
                            onClick = { onUpdatePrefs(prefs.copy(defaultSubtitleLang = code)) }
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    TvFilterChip(
                        label = if (prefs.autoNextEpisode) "Auto-Next: ON" else "Auto-Next: OFF",
                        selected = prefs.autoNextEpisode,
                        onClick = { onUpdatePrefs(prefs.copy(autoNextEpisode = !prefs.autoNextEpisode)) }
                    )
                }
            }
        }

        // Registered Servers Table
        item {
            Text("Configured Servers (${servers.size})", color = CinemaText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
        items(servers, key = { it.id }) { srv ->
            val statusColor = when (srv.status) {
                ServerStatus.AVAILABLE -> Color(0xFF4ADE80)
                ServerStatus.CHECKING -> Color(0xFFFACC15)
                ServerStatus.UNAVAILABLE -> Color(0xFFF87171)
                ServerStatus.UNTESTED -> CinemaMuted
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CinemaSurface, RoundedCornerShape(10.dp))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(srv.name, color = CinemaText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = srv.detectedConnector.label,
                            color = CinemaMuted,
                            fontSize = 10.sp,
                            modifier = Modifier
                                .background(CinemaSurfaceVariant, RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(srv.baseUrl, color = Color(0xFF71717A), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(srv.statusNote, color = CinemaMuted, fontSize = 11.sp)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = buildString {
                            append(srv.status.name)
                            srv.latencyMs?.let { append(" · ${it}ms") }
                        },
                        color = statusColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (srv.isCustom) {
                        Button(
                            onClick = { onRemoveServer(srv.id) },
                            colors = ButtonDefaults.colors(containerColor = CinemaSurfaceVariant, contentColor = CinemaMuted),
                            contentPadding = PaddingValues(8.dp),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTextField(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(CinemaBlack, RoundedCornerShape(8.dp))
            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (value.isEmpty()) {
            Text(placeholder, color = Color(0xFF71717A), fontSize = 12.5.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = CinemaText, fontSize = 13.sp),
            cursorBrush = SolidColor(CinemaRed),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
