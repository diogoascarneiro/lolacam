package com.lolacam

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import org.json.JSONObject
import java.io.File

/**
 * The clean photo and look settings behind each saved shot, so editing starts from the original.
 * Kept out of cloud backup: full-size photos would push the settings over the backup size limit.
 */
object Originals {
    fun save(context: Context, shot: Uri, photo: Bitmap, params: EditParams) {
        val picture = pictureFile(context, shot)
        if (!picture.exists()) {
            val partial = File(picture.path + ".part")
            partial.outputStream().use { photo.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            partial.renameTo(picture)
        }
        paramsFile(context, shot).writeText(params.toJson().toString())
    }

    fun load(context: Context, shot: Uri): Pair<Bitmap, EditParams>? {
        val picture = pictureFile(context, shot)
        val settings = paramsFile(context, shot)
        if (!picture.exists() || !settings.exists()) return null
        return runCatching {
            Storage.loadFromUri(context, Uri.fromFile(picture), maxSide = Int.MAX_VALUE) to editParamsFromJson(JSONObject(settings.readText()))
        }.getOrNull()
    }

    /** The film a saved shot was taken with, or null when that is not known. */
    fun filmName(context: Context, shot: Uri): String? =
        runCatching { JSONObject(paramsFile(context, shot).readText()).getString("filter") }.getOrNull()

    fun delete(context: Context, shot: Uri) {
        pictureFile(context, shot).delete()
        paramsFile(context, shot).delete()
    }

    private fun folder(context: Context) = File(context.noBackupFilesDir, "originals").apply { mkdirs() }
    private fun pictureFile(context: Context, shot: Uri) = File(folder(context), "${ContentUris.parseId(shot)}.jpg")
    private fun paramsFile(context: Context, shot: Uri) = File(folder(context), "${ContentUris.parseId(shot)}.json")
}

fun EditParams.toJson(): JSONObject = lookToJson()
    .put("frameColor", frameColor.name)
    .put("dustSeed", dustSeed)
    .put("stamp", stamp)
    .put("stampFormat", stampFormat.name)
    .put("takenAt", takenAt)
    .put("crop", crop.name)
    .put("rotation", rotationQuarterTurns)

fun editParamsFromJson(json: JSONObject): EditParams = lookFromJson(json).copy(
    frameColor = enumOrDefault(json.optString("frameColor"), FrameColor.Cream),
    dustSeed = json.optInt("dustSeed", 1),
    stamp = json.optBoolean("stamp"),
    stampFormat = enumOrDefault(json.optString("stampFormat"), StampFormat.ShortYearFirst),
    takenAt = json.optLong("takenAt", System.currentTimeMillis()),
    crop = enumOrDefault(json.optString("crop"), CropRatio.Original),
    rotationQuarterTurns = json.optInt("rotation"),
)
