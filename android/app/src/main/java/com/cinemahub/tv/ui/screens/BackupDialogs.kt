package com.cinemahub.tv.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.tv.material3.Text
import com.cinemahub.tv.data.BackupFileEntry
import com.cinemahub.tv.data.BackupFolderOption
import com.cinemahub.tv.data.BackupStorage
import com.cinemahub.tv.ui.theme.CinemaMuted
import com.cinemahub.tv.ui.theme.CinemaRed
import com.cinemahub.tv.ui.theme.CinemaText

/**
 * Native Google TV in-app Folder Picker Dialog (100% D-pad remote friendly).
 * Zero external file manager required.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupFolderPickerDialog(
    currentFolder: BackupFolderOption,
    rootFolders: List<BackupFolderOption>,
    hasAllFilesAccess: Boolean,
    onLoadSubfolders: (String) -> List<BackupFolderOption>,
    onCreateBackupSubfolder: (String) -> BackupFolderOption?,
    onSelectFolder: (BackupFolderOption) -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onDismiss: () -> Unit
) {
    var browsingPath by remember { mutableStateOf<String?>(null) }
    var browsingLabel by remember { mutableStateOf("") }
    var subfolders by remember { mutableStateOf<List<BackupFolderOption>>(emptyList()) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    val firstItemFocus = remember { FocusRequester() }

    LaunchedEffect(browsingPath) {
        kotlinx.coroutines.delay(70)
        runCatching { firstItemFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(75f)
            .background(Color(0xC8050508))
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action == KeyEvent.ACTION_DOWN && native.keyCode == KeyEvent.KEYCODE_BACK) {
                    if (browsingPath != null) {
                        browsingPath = null
                        subfolders = emptyList()
                        statusNotice = null
                    } else {
                        onDismiss()
                    }
                    return@onPreviewKeyEvent true
                }
                false
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .width(680.dp)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF16161D))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (browsingPath == null) "Choose Backup Folder" else "Browse: $browsingLabel",
                    color = CinemaText,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (browsingPath == null) {
                        "Downloads is selected by default and survives app uninstall. No file manager app needed."
                    } else {
                        browsingPath ?: ""
                    },
                    color = CinemaMuted,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (browsingPath == null) {
                    rootFolders.forEachIndexed { idx, folder ->
                        val isSelected = folder.id == currentFolder.id || folder.path == currentFolder.path
                        val badge = when {
                            isSelected -> "SELECTED"
                            folder.survivesUninstall -> "SAFE"
                            else -> "TEMP"
                        }
                        val badgeColor = when {
                            isSelected -> CinemaRed
                            folder.survivesUninstall -> Color(0xFF15803D)
                            else -> Color(0xFFB45309)
                        }
                        DialogChoiceRow(
                            title = folder.label,
                            subtitle = "${folder.subtitle}  ·  ${folder.path}",
                            badge = badge,
                            badgeColor = badgeColor,
                            selected = isSelected,
                            focusRequester = if (idx == 0) firstItemFocus else null,
                            onClick = { onSelectFolder(folder) }
                        )
                    }
                } else {
                    val activePath = browsingPath ?: ""
                    DialogChoiceRow(
                        title = "Use this folder",
                        subtitle = activePath,
                        badge = "SAVE HERE",
                        badgeColor = CinemaRed,
                        selected = currentFolder.path == activePath,
                        focusRequester = firstItemFocus,
                        onClick = {
                            onSelectFolder(
                                BackupFolderOption(
                                    id = "dir_${activePath.hashCode()}",
                                    label = browsingLabel.ifBlank { "Custom Folder" },
                                    path = activePath,
                                    relativePath = activePath,
                                    subtitle = "Custom folder · Survives uninstall",
                                    survivesUninstall = !activePath.contains("/Android/data/"),
                                    kind = "directory"
                                )
                            )
                        }
                    )
                    if (subfolders.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1D1D26))
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "No subfolders found here. You can save directly here or create IPTV-Backups.",
                                color = CinemaMuted,
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        subfolders.forEach { sub ->
                            DialogChoiceRow(
                                title = "Folder: ${sub.label}",
                                subtitle = sub.path,
                                badge = "OPEN",
                                badgeColor = Color(0xFF334155),
                                selected = sub.path == currentFolder.path,
                                onClick = {
                                    browsingPath = sub.path
                                    browsingLabel = sub.label
                                    subfolders = onLoadSubfolders(sub.path)
                                    statusNotice = null
                                }
                            )
                        }
                    }
                }
            }

            if (!statusNotice.isNullOrBlank()) {
                Text(
                    text = statusNotice ?: "",
                    color = Color(0xFF4ADE80),
                    fontSize = 12.sp
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (browsingPath == null) {
                    val browseTarget = rootFolders.firstOrNull { it.id == "ms_downloads" } ?: currentFolder
                    TvActionButton(
                        label = "Browse Subfolders",
                        compact = true,
                        onClick = {
                            browsingPath = browseTarget.path
                            browsingLabel = browseTarget.label
                            subfolders = onLoadSubfolders(browseTarget.path)
                            statusNotice = null
                        }
                    )
                    if (!hasAllFilesAccess) {
                        TvActionButton(
                            label = "Allow All Files Access",
                            compact = true,
                            onClick = onRequestAllFilesAccess
                        )
                    }
                } else {
                    TvActionButton(
                        label = "← Back to Locations",
                        compact = true,
                        onClick = {
                            browsingPath = null
                            subfolders = emptyList()
                            statusNotice = null
                        }
                    )
                    TvActionButton(
                        label = "+ Create IPTV-Backups",
                        compact = true,
                        onClick = {
                            val activePath = browsingPath ?: return@TvActionButton
                            val created = onCreateBackupSubfolder(activePath)
                            if (created != null) {
                                subfolders = onLoadSubfolders(activePath)
                                statusNotice = "Created ${created.label} folder."
                            } else {
                                statusNotice = "Could not create subfolder here."
                            }
                        }
                    )
                }
                TvActionButton(
                    label = "Close",
                    compact = true,
                    onClick = onDismiss
                )
            }
        }
    }
}

/**
 * Native Google TV in-app Backup File Chooser Dialog for Restore (100% D-pad remote friendly).
 * Lists every detected .json backup file across Downloads, Documents, USB drives, and App Storage.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupFileChooserDialog(
    files: List<BackupFileEntry>,
    onRefresh: () -> Unit,
    onChooseFile: (BackupFileEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(files.size) {
        kotlinx.coroutines.delay(70)
        runCatching { firstFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(75f)
            .background(Color(0xC8050508))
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
                .width(700.dp)
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF16161D))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Restore from Backup File",
                    color = CinemaText,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Select any backup file found on your TV Downloads, Documents, USB drive, or App Storage.",
                    color = CinemaMuted,
                    fontSize = 12.sp
                )
            }

            if (files.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF1D1D26))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "No backup files found yet",
                        color = CinemaText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Press Export Data first to save a backup in Downloads, or place an iptv-data-backup-*.json file in your TV Downloads folder or USB drive.",
                        color = CinemaMuted,
                        fontSize = 12.sp
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    files.forEachIndexed { idx, entry ->
                        val sizeText = BackupStorage.formatSize(entry.sizeBytes)
                        val dateText = BackupStorage.formatDate(entry.modifiedAt)
                        DialogChoiceRow(
                            title = entry.name,
                            subtitle = "${entry.locationLabel}  ·  $sizeText  ·  $dateText",
                            badge = if (entry.survivesUninstall) "RESTORE" else "APP",
                            badgeColor = if (entry.survivesUninstall) Color(0xFF15803D) else Color(0xFFB45309),
                            selected = idx == 0,
                            focusRequester = if (idx == 0) firstFocus else null,
                            onClick = { onChooseFile(entry) }
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvActionButton(
                    label = "Refresh List",
                    compact = true,
                    onClick = onRefresh,
                    modifier = if (files.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier
                )
                TvActionButton(
                    label = "Close",
                    compact = true,
                    onClick = onDismiss
                )
            }
        }
    }
}

@Composable
private fun DialogChoiceRow(
    title: String,
    subtitle: String,
    badge: String,
    badgeColor: Color,
    selected: Boolean,
    focusRequester: FocusRequester? = null,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.015f else 1f,
        animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "dlg_row_scale"
    )
    val bg by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF3F4F6)
            selected -> Color(0xFF26181B)
            else -> Color(0xFF1E1E28)
        },
        animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "dlg_row_bg"
    )
    val titleColor = if (focused) Color(0xFF0F0F14) else CinemaText
    val subColor = if (focused) Color(0xFF3F3F46) else CinemaMuted
    val borderColor = if (focused) Color.White else if (selected) CinemaRed.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.08f)

    val baseMod = Modifier
        .fillMaxWidth()
        .zIndex(if (focused) 2f else 0f)
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clip(RoundedCornerShape(12.dp))
        .background(bg)
        .border(1.dp, borderColor, RoundedCornerShape(12.dp))
        .onFocusChanged { focused = it.hasFocus }
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp)

    Row(
        modifier = if (focusRequester != null) baseMod.focusRequester(focusRequester) else baseMod,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = titleColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = subColor,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(if (focused) Color(0xFF111118) else badgeColor)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badge,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}
