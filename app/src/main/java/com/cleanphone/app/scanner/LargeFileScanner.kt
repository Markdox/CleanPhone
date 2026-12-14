package com.cleanphone.app.scanner

import android.content.ContentUris
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import com.cleanphone.app.model.LargeFileCategory
import com.cleanphone.app.model.LargeFileItem
import com.cleanphone.app.util.FormatUtils
import com.cleanphone.app.util.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class LargeFileScanner(private val context: Context) {

    suspend fun scan(minSizeBytes: Long): List<LargeFileItem> = withContext(Dispatchers.IO) {
        val rootDir = Environment.getExternalStorageDirectory()
        val rootPath = rootDir.absolutePath

        val items = if (PermissionHelper.hasAllFilesAccess()) {
            scanFileSystem(rootDir, rootPath, minSizeBytes)
        } else {
            scanViaMediaStore(rootPath, minSizeBytes)
        }

        items.sortedByDescending { it.sizeBytes }
    }

    private fun scanFileSystem(
        rootDir: File,
        rootPath: String,
        minSizeBytes: Long
    ): List<LargeFileItem> {
        val results = mutableListOf<LargeFileItem>()
        val stack = ArrayDeque<File>()
        stack.add(rootDir)

        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val children = current.listFiles() ?: continue
            for (child in children) {
                if (child.isDirectory) {
                    // Evita cartelle di sistema nascoste o ricorsioni inutili
                    if (child.name == ".thumbnails") continue
                    stack.add(child)
                } else if (child.length() >= minSizeBytes) {
                    results.add(buildLargeFileItem(child, rootPath))
                }
            }
        }
        return results
    }

    private fun scanViaMediaStore(
        rootPath: String,
        minSizeBytes: Long
    ): List<LargeFileItem> {
        val results = mutableListOf<LargeFileItem>()
        val uri = MediaStore.Files.getContentUri("external")
        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.DATA,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED
        )
        val selection = "${MediaStore.Files.FileColumns.SIZE} >= ?"
        val selectionArgs = arrayOf(minSizeBytes.toString())

        context.contentResolver.query(
            uri,
            projection,
            selection,
            selectionArgs,
            "${MediaStore.Files.FileColumns.SIZE} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val path = cursor.getString(dataCol) ?: continue
                val file = File(path)
                if (file.exists() && file.length() >= minSizeBytes) {
                    val item = buildLargeFileItem(file, rootPath)
                    results.add(
                        item.copy(mediaUri = ContentUris.withAppendedId(uri, id))
                    )
                }
            }
        }
        return results
    }

    private fun buildLargeFileItem(file: File, rootPath: String): LargeFileItem {
        val ext = file.extension.lowercase(Locale.ROOT)
        val parentPath = file.parent ?: ""
        val displayLocation = FormatUtils.toDisplayStoragePath(parentPath, rootPath)
        val (category, contextDesc) = classifyFile(file.name, ext, parentPath, rootPath)

        return LargeFileItem(
            name = file.name,
            absolutePath = file.absolutePath,
            folderPath = parentPath,
            displayLocation = displayLocation,
            sizeBytes = file.length(),
            lastModifiedMillis = file.lastModified(),
            extension = ext,
            category = category,
            contextDescription = contextDesc
        )
    }

    private fun classifyFile(
        name: String,
        ext: String,
        parentPath: String,
        rootPath: String
    ): Pair<LargeFileCategory, String> {
        val relPath = parentPath.removePrefix(rootPath).lowercase(Locale.ROOT)

        val originHint = when {
            "whatsapp" in relPath -> "Proveniente da WhatsApp"
            "telegram" in relPath -> "Scaricato o ricevuto su Telegram"
            "dcim/camera" in relPath -> "Registrato dalla fotocamera"
            "dcim/screen" in relPath || "screenshots" in relPath -> "Registrazione schermo"
            "download" in relPath -> "Scaricato nella cartella Download"
            "android/obb" in relPath -> "File dati aggiuntivi (OBB) di un'app o gioco"
            "android/data" in relPath -> "File interno di un'app"
            "movies" in relPath -> "Salvato nella cartella Film/Video"
            "music" in relPath -> "Salvato nella cartella Musica"
            "documents" in relPath -> "Salvato nella cartella Documenti"
            else -> "Salvato in memoria"
        }

        return when (ext) {
            "mp4", "mkv", "mov", "avi", "webm", "3gp" ->
                LargeFileCategory.VIDEO to "Video ($originHint)"

            "apk", "xapk", "apkm", "aab" ->
                LargeFileCategory.APK to "Pacchetto installazione app Android ($originHint) — spesso eliminabile dopo l'installazione"

            "zip", "rar", "7z", "tar", "gz", "xz" ->
                LargeFileCategory.ARCHIVE to "Archivio compresso ($originHint)"

            "pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "epub" ->
                LargeFileCategory.DOCUMENT to "Documento / eBook ($originHint)"

            "iso", "img", "bin", "bak", "backup", "db", "sqlite" ->
                LargeFileCategory.BACKUP_OR_IMAGE to "Backup, database o immagine disco ($originHint)"

            "mp3", "wav", "flac", "aac", "m4a", "ogg" ->
                LargeFileCategory.AUDIO to "File audio ($originHint)"

            "obb" ->
                LargeFileCategory.APP_DATA to "Risorsa pesante di un gioco o app ($originHint)"

            else -> {
                val extra = if (name.contains("backup", ignoreCase = true)) {
                    "Probabile file di backup ($originHint)"
                } else {
                    "File generico .${ext.ifEmpty { "senza estensione" }} ($originHint)"
                }
                LargeFileCategory.OTHER to extra
            }
        }
    }
}
