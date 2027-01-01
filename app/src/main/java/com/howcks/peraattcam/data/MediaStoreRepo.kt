package com.howcks.peraattcam.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.howcks.peraattcam.lut.CubeLut
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

data class MediaItem(
    val uri: Uri,
    val displayName: String,
    val dateAdded: Long,
    val size: Long,
    val isVideo: Boolean
)

/** Persists captures to the public MediaStore under Pictures/PeraattCam and Movies/PeraattCam. */
class MediaStoreRepo(private val context: Context) {
    private val resolver = context.contentResolver

    fun saveJpeg(
        jpeg: ByteArray,
        prefix: String,
        lut: CubeLut? = null
    ): Uri? {
        val bytes = if (lut != null) applyLut(jpeg, lut) else jpeg
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(System.currentTimeMillis())
        val safePrefix = prefix.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(24)
            .ifEmpty { "PCAM" }
        val name = "${safePrefix}_$stamp.jpg"

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PeraattCam")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: throw IllegalStateException("Could not open output stream")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull().also {
            if (it == null) runCatching { resolver.delete(uri, null, null) }
        }
    }

    fun saveVideoFromCache(cacheFile: File, prefix: String): Uri? {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(System.currentTimeMillis())
        val safePrefix = prefix.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(24)
            .ifEmpty { "PCAM" }
        val name = "${safePrefix}_$stamp.mp4"
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/PeraattCam")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)?.use { out -> cacheFile.inputStream().use { it.copyTo(out) } }
                ?: throw IllegalStateException("Could not open output stream")
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            cacheFile.delete()
            uri
        }.getOrNull().also {
            if (it == null) runCatching { resolver.delete(uri, null, null) }
        }
    }

    fun listMedia(): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.RELATIVE_PATH
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?"
        val args = arrayOf("%/PeraattCam%")
        val sort = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

        listOf(MediaStore.Images.Media.EXTERNAL_CONTENT_URI to false,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI to true).forEach { (collection, isVideo) ->
            resolver.query(collection, projection, selection, args, sort)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(MediaStore.MediaColumns._ID)
                val nameIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val sizeIdx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                if (idIdx >= 0 && nameIdx >= 0) {
                    while (cursor.moveToNext()) {
                        result.add(
                            MediaItem(
                                uri = Uri.withAppendedPath(collection, cursor.getString(idIdx)),
                                displayName = cursor.getString(nameIdx) ?: "",
                                dateAdded = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L,
                                size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L,
                                isVideo = isVideo
                            )
                        )
                    }
                }
            }
        }
        return result.sortedByDescending { it.dateAdded }
    }

    fun delete(item: MediaItem): Boolean =
        runCatching { resolver.delete(item.uri, null, null) > 0 }.getOrDefault(false)

    private fun applyLut(jpeg: ByteArray, lut: CubeLut): ByteArray {
        val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size) ?: return jpeg
        val mapped = lut.apply(bitmap)
        val out = ByteArrayOutputStream()
        mapped.compress(Bitmap.CompressFormat.JPEG, 95, out)
        bitmap.recycle()
        if (mapped != bitmap) mapped.recycle()
        return out.toByteArray()
    }
}
