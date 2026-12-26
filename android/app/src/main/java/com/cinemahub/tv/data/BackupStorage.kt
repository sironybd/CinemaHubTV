package com.cinemahub.tv.data

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupFolderOption(
    val id: String,
    val label: String,
    val path: String,
    val relativePath: String,
    val subtitle: String,
    val survivesUninstall: Boolean,
    val kind: String // "mediastore_downloads", "mediastore_documents", "directory", "app_storage"
)

data class BackupFileEntry(
    val id: String,
    val name: String,
    val locationLabel: String,
    val fullPath: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val uriString: String? = null,
    val survivesUninstall: Boolean = true
)

data class BackupWriteResult(
    val success: Boolean,
    val fileName: String,
    val locationLabel: String,
    val displayPath: String,
    val survivesUninstall: Boolean,
    val message: String
)

/**
 * 100% in-app backup & restore storage helper for Android TV.
 * Never launches system file manager / DocumentsUI intents (which are missing on Android TV boxes).
 * Uses MediaStore (Downloads / Documents) on Android 10-14 so backups survive app uninstall
 * with ZERO special permissions required, plus supports direct folder/USB browsing when accessible.
 */
object BackupStorage {
    const val DEFAULT_FOLDER_ID = "ms_downloads"
    private const val BACKUP_PREFIX = "iptv-data-backup"
    private const val MAX_BACKUP_READ_BYTES = 25 * 1024 * 1024

    fun defaultFolderOption(): BackupFolderOption = BackupFolderOption(
        id = DEFAULT_FOLDER_ID,
        label = "Downloads",
        path = "/storage/emulated/0/Download",
        relativePath = Environment.DIRECTORY_DOWNLOADS,
        subtitle = "Default TV Downloads folder · Survives uninstall",
        survivesUninstall = true,
        kind = "mediastore_downloads"
    )

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun openAllFilesAccessSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val specific = runCatching {
                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (specific) return true

            val general = runCatching {
                val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (general) return true
        }
        return runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun buildBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd-HHmm", Locale.US).format(Date())
        return "$BACKUP_PREFIX-$stamp.json"
    }

    fun findUsbDrives(): List<File> {
        val storageRoot = File("/storage")
        if (!storageRoot.exists() || !storageRoot.isDirectory) return emptyList()
        return runCatching {
            storageRoot.listFiles()?.filter { dir ->
                dir.isDirectory &&
                    dir.name != "emulated" &&
                    dir.name != "self" &&
                    dir.canRead()
            }.orEmpty().sortedBy { it.name.lowercase() }
        }.getOrDefault(emptyList())
    }

    fun listRootFolders(context: Context): List<BackupFolderOption> {
        val out = ArrayList<BackupFolderOption>()
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        val downloadPath = downloadDir?.absolutePath ?: "/storage/emulated/0/Download"
        val docsPath = docsDir?.absolutePath ?: "/storage/emulated/0/Documents"

        // 1. Default Downloads (MediaStore on Android 10+, no file manager or permission needed)
        out.add(
            BackupFolderOption(
                id = DEFAULT_FOLDER_ID,
                label = "Downloads (Default)",
                path = downloadPath,
                relativePath = Environment.DIRECTORY_DOWNLOADS,
                subtitle = "Survives uninstall · Works on Android TV 14",
                survivesUninstall = true,
                kind = "mediastore_downloads"
            )
        )

        // 2. Downloads/IPTV-Backups subfolder (tidy & survives uninstall via MediaStore)
        out.add(
            BackupFolderOption(
                id = "ms_downloads_sub",
                label = "Downloads / IPTV-Backups",
                path = "$downloadPath/IPTV-Backups",
                relativePath = "${Environment.DIRECTORY_DOWNLOADS}/IPTV-Backups",
                subtitle = "Dedicated backup folder · Survives uninstall",
                survivesUninstall = true,
                kind = "mediastore_downloads"
            )
        )

        // 3. Documents (MediaStore on Android 10+)
        out.add(
            BackupFolderOption(
                id = "ms_documents",
                label = "Documents",
                path = docsPath,
                relativePath = Environment.DIRECTORY_DOCUMENTS,
                subtitle = "TV Documents folder · Survives uninstall",
                survivesUninstall = true,
                kind = "mediastore_documents"
            )
        )

        // 4. Documents/IPTV-Backups subfolder
        out.add(
            BackupFolderOption(
                id = "ms_documents_sub",
                label = "Documents / IPTV-Backups",
                path = "$docsPath/IPTV-Backups",
                relativePath = "${Environment.DIRECTORY_DOCUMENTS}/IPTV-Backups",
                subtitle = "Dedicated backup folder · Survives uninstall",
                survivesUninstall = true,
                kind = "mediastore_documents"
            )
        )

        // 5. Connected USB drives
        for (usb in findUsbDrives()) {
            out.add(
                BackupFolderOption(
                    id = "usb_${usb.name}",
                    label = "USB Drive (${usb.name})",
                    path = usb.absolutePath,
                    relativePath = usb.absolutePath,
                    subtitle = "External USB storage · Survives uninstall",
                    survivesUninstall = true,
                    kind = "directory"
                )
            )
        }

        // 6. Private App Storage fallback (always writable, deleted on uninstall)
        val appDir = context.getExternalFilesDir(null) ?: context.filesDir
        out.add(
            BackupFolderOption(
                id = "app_storage",
                label = "App Private Storage",
                path = appDir.absolutePath,
                relativePath = appDir.absolutePath,
                subtitle = "Warning: Deleted if you uninstall the app",
                survivesUninstall = false,
                kind = "app_storage"
            )
        )
        return out
    }

    fun listSubfolders(dirPath: String): List<BackupFolderOption> {
        val dir = File(dirPath)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return emptyList()
        return runCatching {
            dir.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() }
                ?.take(60)
                ?.map { sub ->
                    BackupFolderOption(
                        id = "dir_${sub.absolutePath.hashCode()}",
                        label = sub.name,
                        path = sub.absolutePath,
                        relativePath = sub.absolutePath,
                        subtitle = sub.absolutePath,
                        survivesUninstall = !sub.absolutePath.contains("/Android/data/"),
                        kind = "directory"
                    )
                }.orEmpty()
        }.getOrDefault(emptyList())
    }

    fun createSubfolder(parentPath: String, name: String): BackupFolderOption? {
        val clean = name.trim().replace(Regex("[/\\\\:*?\"<>|]"), "")
        if (clean.isBlank()) return null
        val target = File(parentPath, clean)
        val created = runCatching { target.exists() || target.mkdirs() }.getOrDefault(false)
        if (!created) return null
        return BackupFolderOption(
            id = "dir_${target.absolutePath.hashCode()}",
            label = clean,
            path = target.absolutePath,
            relativePath = target.absolutePath,
            subtitle = target.absolutePath,
            survivesUninstall = !target.absolutePath.contains("/Android/data/"),
            kind = "directory"
        )
    }

    fun resolveFolder(context: Context, savedId: String?, savedPath: String?, savedLabel: String?): BackupFolderOption {
        val roots = listRootFolders(context)
        if (!savedId.isNullOrBlank()) {
            roots.firstOrNull { it.id == savedId }?.let { return it }
        }
        if (!savedPath.isNullOrBlank()) {
            roots.firstOrNull { it.path == savedPath }?.let { return it }
            val dir = File(savedPath)
            val survives = !savedPath.contains("/Android/data/")
            return BackupFolderOption(
                id = savedId?.ifBlank { "dir_${savedPath.hashCode()}" } ?: "dir_${savedPath.hashCode()}",
                label = savedLabel?.ifBlank { dir.name.ifBlank { "Custom Folder" } } ?: dir.name.ifBlank { "Custom Folder" },
                path = savedPath,
                relativePath = savedPath,
                subtitle = if (survives) "Custom folder · Survives uninstall" else "App folder · Deleted on uninstall",
                survivesUninstall = survives,
                kind = if (savedPath.contains("/Android/data/")) "app_storage" else "directory"
            )
        }
        return roots.firstOrNull() ?: defaultFolderOption()
    }

    fun exportBackup(
        context: Context,
        json: String,
        folder: BackupFolderOption
    ): BackupWriteResult {
        val fileName = buildBackupFileName()
        val bytes = json.toByteArray(Charsets.UTF_8)

        // 1. MediaStore Downloads (Android 10-14, ZERO permissions needed, survives uninstall!)
        if (folder.kind == "mediastore_downloads" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val saved = saveViaMediaStore(
                context = context,
                collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                relativePath = folder.relativePath,
                fileName = fileName,
                bytes = bytes
            )
            if (saved) {
                return BackupWriteResult(
                    success = true,
                    fileName = fileName,
                    locationLabel = folder.label,
                    displayPath = "${folder.path}/$fileName",
                    survivesUninstall = true,
                    message = "Saved $fileName to ${folder.label} (survives uninstall)."
                )
            }
        }

        // 2. MediaStore Documents (Android 10-14)
        if (folder.kind == "mediastore_documents" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val saved = saveViaMediaStore(
                context = context,
                collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                relativePath = folder.relativePath,
                fileName = fileName,
                bytes = bytes
            )
            if (saved) {
                return BackupWriteResult(
                    success = true,
                    fileName = fileName,
                    locationLabel = folder.label,
                    displayPath = "${folder.path}/$fileName",
                    survivesUninstall = true,
                    message = "Saved $fileName to ${folder.label} (survives uninstall)."
                )
            }
        }

        // 3. Direct POSIX write (custom folder, USB drive, Android 9 or older, or app storage)
        val directResult = runCatching {
            val dir = File(folder.path)
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            outFile.outputStream().use { stream ->
                stream.write(bytes)
                stream.flush()
            }
            outFile
        }
        val written = directResult.getOrNull()
        if (written != null) {
            val survives = folder.survivesUninstall
            return BackupWriteResult(
                success = true,
                fileName = fileName,
                locationLabel = folder.label,
                displayPath = written.absolutePath,
                survivesUninstall = survives,
                message = if (survives) {
                    "Saved $fileName to ${folder.label} (survives uninstall)."
                } else {
                    "Saved $fileName to App Private Storage (will be deleted if app is uninstalled)."
                }
            )
        }

        // 4. Honest failure message when a restricted folder was chosen without All Files Access
        val needsPerm = folder.kind == "directory" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !hasAllFilesAccess()
        return BackupWriteResult(
            success = false,
            fileName = fileName,
            locationLabel = folder.label,
            displayPath = "${folder.path}/$fileName",
            survivesUninstall = folder.survivesUninstall,
            message = if (needsPerm) {
                "Cannot write to ${folder.label}. Choose Downloads (Default) or tap Allow All Files Access in Choose Folder."
            } else {
                "Could not write backup to ${folder.label}. Try selecting Downloads (Default)."
            }
        )
    }

    private fun saveViaMediaStore(
        context: Context,
        collection: Uri,
        relativePath: String,
        fileName: String,
        bytes: ByteArray
    ): Boolean {
        val normRel = if (relativePath.endsWith("/")) relativePath else "$relativePath/"
        return runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/json")
                put(MediaStore.MediaColumns.RELATIVE_PATH, normRel)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: return false
            val wrote = runCatching {
                resolver.openOutputStream(uri, "w")?.use { stream ->
                    stream.write(bytes)
                    stream.flush()
                } ?: error("Null output stream")
            }.isSuccess

            if (wrote) {
                val doneValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                runCatching { resolver.update(uri, doneValues, null, null) }
                true
            } else {
                runCatching { resolver.delete(uri, null, null) }
                false
            }
        }.getOrDefault(false)
    }

    fun listAvailableBackupFiles(
        context: Context,
        preferredFolder: BackupFolderOption?
    ): List<BackupFileEntry> {
        val entries = ArrayList<BackupFileEntry>()
        val seenKeys = HashSet<String>()

        fun addUnique(entry: BackupFileEntry) {
            val key = "${entry.name.lowercase()}|${entry.sizeBytes}|${entry.fullPath.lowercase()}"
            if (seenKeys.add(key)) {
                entries.add(entry)
            }
        }

        // 1. MediaStore Downloads (finds all .json backup files in Download & subfolders!)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            queryMediaStoreJsonFiles(
                context = context,
                collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                defaultLabel = "Downloads"
            ).forEach(::addUnique)

            queryMediaStoreJsonFiles(
                context = context,
                collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                defaultLabel = "Documents",
                onlyDocumentsOrDownloads = true
            ).forEach(::addUnique)
        }

        // 2. Scan preferred folder directly
        if (preferredFolder != null) {
            scanDirectoryForJson(
                dir = File(preferredFolder.path),
                locationLabel = preferredFolder.label,
                survives = preferredFolder.survivesUninstall
            ).forEach(::addUnique)
        }

        // 3. Scan public Downloads / Documents & IPTV-Backups subfolders directly
        val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (dl != null) {
            scanDirectoryForJson(dl, "Downloads", true).forEach(::addUnique)
            scanDirectoryForJson(File(dl, "IPTV-Backups"), "Downloads / IPTV-Backups", true).forEach(::addUnique)
        }
        val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        if (docs != null) {
            scanDirectoryForJson(docs, "Documents", true).forEach(::addUnique)
            scanDirectoryForJson(File(docs, "IPTV-Backups"), "Documents / IPTV-Backups", true).forEach(::addUnique)
        }

        // 4. Scan connected USB drives (root + 1 subfolder level)
        for (usb in findUsbDrives()) {
            scanDirectoryForJson(usb, "USB (${usb.name})", true).forEach(::addUnique)
            runCatching {
                usb.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") && it.canRead() }?.take(12)?.forEach { sub ->
                    scanDirectoryForJson(sub, "USB (${usb.name}) / ${sub.name}", true).forEach(::addUnique)
                }
            }
        }

        // 5. Scan private app storage
        context.getExternalFilesDir(null)?.let {
            scanDirectoryForJson(it, "App Private Storage", false).forEach(::addUnique)
        }
        scanDirectoryForJson(context.filesDir, "App Internal Storage", false)
            .filter { it.name.contains("backup", ignoreCase = true) }
            .forEach(::addUnique)

        // Prioritize iptv-data-backup*.json first, then newest modified date
        return entries.sortedWith(
            compareByDescending<BackupFileEntry> { it.name.startsWith(BACKUP_PREFIX, ignoreCase = true) }
                .thenByDescending { it.modifiedAt }
        )
    }

    private fun queryMediaStoreJsonFiles(
        context: Context,
        collection: Uri,
        defaultLabel: String,
        onlyDocumentsOrDownloads: Boolean = false
    ): List<BackupFileEntry> {
        val out = ArrayList<BackupFileEntry>()
        runCatching {
            val projection = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
                MediaStore.MediaColumns.RELATIVE_PATH
            )
            val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("%.json")
            val sort = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            context.contentResolver.query(collection, projection, selection, args, sort)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val relCol = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: continue
                    val rel = if (relCol >= 0) (cursor.getString(relCol) ?: "") else ""
                    if (onlyDocumentsOrDownloads) {
                        val lower = rel.lowercase()
                        if (!lower.startsWith("documents") && !lower.startsWith("download")) continue
                    }
                    val size = if (sizeCol >= 0) cursor.getLong(sizeCol) else 0L
                    val modSec = if (modCol >= 0) cursor.getLong(modCol) else 0L
                    val uri = ContentUris.withAppendedId(collection, id)
                    val label = rel.trimEnd('/').ifBlank { defaultLabel }
                    out.add(
                        BackupFileEntry(
                            id = "ms_${id}_${name.hashCode()}",
                            name = name,
                            locationLabel = label,
                            fullPath = "/storage/emulated/0/$label/$name",
                            sizeBytes = size,
                            modifiedAt = modSec * 1000L,
                            uriString = uri.toString(),
                            survivesUninstall = true
                        )
                    )
                }
            }
        }
        return out
    }

    private fun scanDirectoryForJson(
        dir: File,
        locationLabel: String,
        survives: Boolean
    ): List<BackupFileEntry> {
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return emptyList()
        return runCatching {
            dir.listFiles()
                ?.filter {
                    it.isFile &&
                        it.canRead() &&
                        it.name.endsWith(".json", ignoreCase = true) &&
                        it.length() in 1L..MAX_BACKUP_READ_BYTES.toLong()
                }
                ?.map { file ->
                    BackupFileEntry(
                        id = "file_${file.absolutePath.hashCode()}",
                        name = file.name,
                        locationLabel = locationLabel,
                        fullPath = file.absolutePath,
                        sizeBytes = file.length(),
                        modifiedAt = file.lastModified(),
                        uriString = null,
                        survivesUninstall = survives
                    )
                }.orEmpty()
        }.getOrDefault(emptyList())
    }

    fun readBackupFile(context: Context, entry: BackupFileEntry): String? {
        if (!entry.uriString.isNullOrBlank()) {
            val fromUri = runCatching {
                val uri = Uri.parse(entry.uriString)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val bytes = stream.readBytes()
                    if (bytes.isEmpty() || bytes.size > MAX_BACKUP_READ_BYTES) return@use null
                    String(bytes, Charsets.UTF_8)
                }
            }.getOrNull()
            if (!fromUri.isNullOrBlank()) return fromUri
        }

        val file = File(entry.fullPath)
        if (file.exists() && file.canRead() && file.length() in 1L..MAX_BACKUP_READ_BYTES.toLong()) {
            return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
        }
        return null
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        val kb = bytes / 1024.0
        return if (kb < 1024.0) {
            String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
        } else {
            String.format(Locale.US, "%.2f MB", kb / 1024.0)
        }
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "Unknown date"
        return SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US).format(Date(millis))
    }
}
