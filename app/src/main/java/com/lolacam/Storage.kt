package com.lolacam

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.media.ExifInterface
import android.net.Uri
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

data class SavedMedia(val uri: Uri, val isVideo: Boolean, val addedAt: Long)

object Storage {
    private const val MAX_IMPORT_SIDE = 2560

    fun saveToGallery(context: Context, bitmap: Bitmap): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "lolacam_${System.currentTimeMillis()}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/lolacam")
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: return false
        context.contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            ?: return false
        return true
    }

    fun saveVideoToGallery(context: Context, file: File): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "lolacam_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/lolacam")
        }
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return false
        context.contentResolver.openOutputStream(uri)?.use { output -> file.inputStream().use { it.copyTo(output) } }
            ?: return false
        return true
    }

    /** The photo's own capture time when it has one, so an imported shot gets its real date stamp. */
    fun takenAt(context: Context, uri: Uri): Long {
        val fallback = System.currentTimeMillis()
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val raw = ExifInterface(stream).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: return@use fallback
                SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).parse(raw)?.time ?: fallback
            } ?: fallback
        }.getOrDefault(fallback)
    }

    /** Photos and videos lolacam saved, newest first. No permission is needed to see the app's own files. */
    fun listSaved(context: Context): List<SavedMedia> =
        (query(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "Pictures/lolacam/", isVideo = false) +
            query(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "Movies/lolacam/", isVideo = true))
            .sortedByDescending { it.addedAt }

    fun delete(context: Context, item: SavedMedia): Boolean =
        runCatching { context.contentResolver.delete(item.uri, null, null) > 0 }.getOrDefault(false)

    private fun query(context: Context, collection: Uri, folder: String, isVideo: Boolean): List<SavedMedia> {
        val columns = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED)
        val items = mutableListOf<SavedMedia>()
        context.contentResolver.query(
            collection,
            columns,
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
            arrayOf(folder),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                items += SavedMedia(ContentUris.withAppendedId(collection, cursor.getLong(0)), isVideo, cursor.getLong(1))
            }
        }
        return items
    }

    fun loadFromUri(context: Context, uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > MAX_IMPORT_SIDE) {
                val scale = MAX_IMPORT_SIDE.toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
        }
    }
}
