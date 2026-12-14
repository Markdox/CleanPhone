package com.cleanphone.app.scanner

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.cleanphone.app.model.DuplicatePhotoGroup
import com.cleanphone.app.model.PhotoItem
import com.cleanphone.app.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

class DuplicatePhotoScanner(private val context: Context) {

    data class RawPhoto(
        val id: Long,
        val uri: Uri,
        val name: String,
        val path: String,
        val sizeBytes: Long,
        val dateModifiedMillis: Long,
        val width: Int,
        val height: Int
    )

    suspend fun scan(
        onProgress: (scanned: Int, total: Int) -> Unit = { _, _ -> }
    ): List<DuplicatePhotoGroup> = withContext(Dispatchers.IO) {
        val rawPhotos = queryAllImages()
        val rootPath = Environment.getExternalStorageDirectory().absolutePath

        // Raggruppa prima per dimensione: solo file con stessa dimensione possono essere duplicati esatti
        val sizeCandidates = rawPhotos
            .filter { it.sizeBytes > 0L }
            .groupBy { it.sizeBytes }
            .values
            .filter { it.size > 1 }
            .flatten()

        val total = sizeCandidates.size
        if (total == 0) {
            onProgress(0, 0)
            return@withContext emptyList()
        }

        val hashedItems = mutableListOf<PhotoItem>()
        sizeCandidates.forEachIndexed { index, raw ->
            val hash = computeSha256(raw.uri, raw.path)
            if (hash != null) {
                val parentPath = File(raw.path).parent ?: ""
                hashedItems.add(
                    PhotoItem(
                        id = raw.id,
                        uri = raw.uri,
                        name = raw.name,
                        absolutePath = raw.path,
                        folderPath = FormatUtils.toDisplayStoragePath(parentPath, rootPath),
                        sizeBytes = raw.sizeBytes,
                        dateModifiedMillis = raw.dateModifiedMillis,
                        width = raw.width,
                        height = raw.height,
                        hash = hash
                    )
                )
            }
            if (index % 10 == 0 || index == total - 1) {
                onProgress(index + 1, total)
            }
        }

        hashedItems
            .groupBy { "${it.sizeBytes}_${it.hash}" }
            .values
            .filter { it.size > 1 }
            .map { group ->
                val sorted = group.sortedBy { it.dateModifiedMillis }
                DuplicatePhotoGroup(
                    hash = sorted.first().hash,
                    fileSizeBytes = sorted.first().sizeBytes,
                    items = sorted
                )
            }
            .sortedByDescending { it.reclaimableBytes }
    }

    private fun queryAllImages(): List<RawPhoto> {
        val result = mutableListOf<RawPhoto>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT
        )

        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            "${MediaStore.Images.Media.DATE_MODIFIED} ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: "Immagine"
                val path = cursor.getString(dataCol) ?: continue
                val size = cursor.getLong(sizeCol)
                val dateSec = cursor.getLong(dateCol)
                val width = cursor.getInt(widthCol)
                val height = cursor.getInt(heightCol)

                val uri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    id
                )

                result.add(
                    RawPhoto(
                        id = id,
                        uri = uri,
                        name = name,
                        path = path,
                        sizeBytes = size,
                        dateModifiedMillis = dateSec * 1000L,
                        width = width,
                        height = height
                    )
                )
            }
        }
        return result
    }

    private fun computeSha256(uri: Uri, fallbackPath: String): String? {
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val stream = context.contentResolver.openInputStream(uri)
                ?: File(fallbackPath).takeIf { it.exists() }?.inputStream()
                ?: return null

            stream.use { input ->
                val buffer = ByteArray(64 * 1024)
                var read = input.read(buffer)
                while (read != -1) {
                    digest.update(buffer, 0, read)
                    read = input.read(buffer)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }
}
