package com.cleanphone.app.model

import android.net.Uri

data class PhotoItem(
    val id: Long,
    val uri: Uri,
    val name: String,
    val absolutePath: String,
    val folderPath: String,
    val sizeBytes: Long,
    val dateModifiedMillis: Long,
    val width: Int,
    val height: Int,
    val hash: String
)

data class DuplicatePhotoGroup(
    val hash: String,
    val fileSizeBytes: Long,
    val items: List<PhotoItem>
) {
    val reclaimableBytes: Long
        get() = if (items.size > 1) fileSizeBytes * (items.size - 1) else 0L
}

data class OrphanedAppFolder(
    val packageName: String,
    val probableAppName: String,
    val sourceLabel: String,
    val absolutePath: String,
    val displayPath: String,
    val sizeBytes: Long,
    val fileCount: Int,
    val lastModifiedMillis: Long
)

enum class LargeFileCategory(val label: String) {
    VIDEO("Video"),
    APK("Pacchetto app (APK)"),
    ARCHIVE("Archivio compresso"),
    DOCUMENT("Documento"),
    BACKUP_OR_IMAGE("Backup / Immagine disco"),
    AUDIO("Audio"),
    APP_DATA("Dati applicazione"),
    OTHER("Altro file")
}

data class LargeFileItem(
    val name: String,
    val absolutePath: String,
    val folderPath: String,
    val displayLocation: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val extension: String,
    val category: LargeFileCategory,
    val contextDescription: String,
    val mediaUri: Uri? = null
)

data class ScanSummary(
    val duplicateGroupsCount: Int = 0,
    val duplicateFilesCount: Int = 0,
    val duplicateReclaimableBytes: Long = 0L,
    val orphanedFoldersCount: Int = 0,
    val orphanedReclaimableBytes: Long = 0L,
    val largeFilesCount: Int = 0,
    val largeFilesTotalBytes: Long = 0L
) {
    val totalReclaimableBytes: Long
        get() = duplicateReclaimableBytes + orphanedReclaimableBytes
}
