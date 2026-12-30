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
import java.util.Date
import java.util.Locale

data class SavedMedia(val uri: Uri, val isVideo: Boolean, val addedAt: Long, val durationMs: Long)

object Storage {
    private const val MAX_IMPORT_SIDE = 2560
    private const val EXIF_DATE_PATTERN = "yyyy:MM:dd HH:mm:ss"

    /** Writes over [existing] when given, otherwise adds a new photo. Returns where it is, or null if it failed. */
    fun savePhoto(context: Context, bitmap: Bitmap, takenAt: Long, existing: Uri?): Uri? {
        val file = File.createTempFile("lolacam_photo", ".jpg", context.cacheDir)
        try {
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            val date = SimpleDateFormat(EXIF_DATE_PATTERN, Locale.US).format(Date(takenAt))
            ExifInterface(file.path).apply {
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, date)
                setAttribute(ExifInterface.TAG_DATETIME, date)
                saveAttributes()
            }
            if (existing != null) return existing.takeIf { copyInto(context, file, it) }

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "lolacam_${System.currentTimeMillis()}.jpg")
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/lolacam")
                put(MediaStore.Images.Media.DATE_TAKEN, takenAt)
            }
            return addToGallery(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values, file)
        } finally {
            file.delete()
        }
    }

    fun saveVideoToGallery(context: Context, file: File): Boolean {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "lolacam_${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/lolacam")
        }
        return addToGallery(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values, file) != null
    }

    /** The entry stays hidden until its file is complete, and is removed if the copy fails. */
    private fun addToGallery(context: Context, collection: Uri, values: ContentValues, file: File): Uri? {
        val resolver = context.contentResolver
        values.put(MediaStore.MediaColumns.IS_PENDING, 1)
        val uri = resolver.insert(collection, values) ?: return null
        if (!copyInto(context, file, uri)) {
            resolver.delete(uri, null, null)
            return null
        }
        resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return uri
    }

    private fun copyInto(context: Context, file: File, uri: Uri): Boolean = runCatching {
        val output = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
        output.use { file.inputStream().use { input -> input.copyTo(it) } }
    }.isSuccess

    /** The photo's own capture time when it has one, so an imported shot gets its real date stamp. */
    fun takenAt(context: Context, uri: Uri): Long {
        val fallback = System.currentTimeMillis()
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val raw = ExifInterface(stream).getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: return@use fallback
                SimpleDateFormat(EXIF_DATE_PATTERN, Locale.US).parse(raw)?.time ?: fallback
            } ?: fallback
        }.getOrDefault(fallback)
    }

    /** Photos and videos lolacam saved, newest first. No permission is needed to see the app's own files. */
    fun listSaved(context: Context): List<SavedMedia> =
        (query(context, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, "Pictures/lolacam/", isVideo = false) +
            query(context, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, "Movies/lolacam/", isVideo = true))
            .sortedByDescending { it.addedAt }

    fun delete(context: Context, item: SavedMedia): Boolean {
        val deleted = runCatching { context.contentResolver.delete(item.uri, null, null) > 0 }.getOrDefault(false)
        if (deleted && !item.isVideo) Originals.delete(context, item.uri)
        return deleted
    }

    private fun query(context: Context, collection: Uri, folder: String, isVideo: Boolean): List<SavedMedia> {
        val columns = listOfNotNull(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DATE_ADDED,
            MediaStore.MediaColumns.DURATION.takeIf { isVideo },
        ).toTypedArray()
        val items = mutableListOf<SavedMedia>()
        context.contentResolver.query(
            collection,
            columns,
            "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
            arrayOf(folder),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                items += SavedMedia(
                    uri = ContentUris.withAppendedId(collection, cursor.getLong(0)),
                    isVideo = isVideo,
                    addedAt = cursor.getLong(1),
                    durationMs = if (isVideo) cursor.getLong(2) else 0L,
                )
            }
        }
        return items
    }

    fun loadFromUri(context: Context, uri: Uri, maxSide: Int = MAX_IMPORT_SIDE): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > maxSide) {
                val scale = maxSide.toFloat() / longest
                decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
            }
        }
    }
}
