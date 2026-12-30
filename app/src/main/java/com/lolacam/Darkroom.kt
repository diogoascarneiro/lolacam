package com.lolacam

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import android.widget.Toast
import androidx.camera.core.ImageProxy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

/** Develops and saves shots. It outlives the screens, so moving around the app never drops one. */
object Darkroom {
    /** Full-size bitmaps are large, so only this many photos may wait at once. */
    private const val MAX_PHOTOS_IN_PROGRESS = 2

    private val scope = MainScope()
    private val onePhotoAtATime = Mutex()

    private var photosInProgress by mutableIntStateOf(0)
    val canTakePhoto: Boolean get() = photosInProgress < MAX_PHOTOS_IN_PROGRESS

    /** 0 to 1 while a clip is being developed, null otherwise. */
    var videoProgress by mutableStateOf<Float?>(null)
        private set

    /** Goes up whenever the saved shots change, so lists and thumbnails know to reload. */
    var revision by mutableIntStateOf(0)
        private set

    fun libraryChanged() {
        revision++
    }

    fun developPhoto(context: Context, image: ImageProxy, mirror: Boolean, params: EditParams) {
        develop(context) {
            val shot = image.use { it.toBitmap().upright(it.imageInfo.rotationDegrees, mirror) }
            onePhotoAtATime.withLock { savePhoto(it, shot, params, existing = null) != null }
        }
    }

    /** The first half of a double exposure or half frame, waiting for the second. */
    var firstOfPair by mutableStateOf<Bitmap?>(null)
        private set

    /** Keeps the first shot, then joins the second one to it and saves them as a single photo. */
    fun addToPair(context: Context, image: ImageProxy, mirror: Boolean, mode: PairMode, params: EditParams) {
        develop(context) {
            val shot = image.use { it.toBitmap().upright(it.imageInfo.rotationDegrees, mirror) }
            onePhotoAtATime.withLock {
                val first = firstOfPair
                if (first == null) {
                    firstOfPair = shot
                    true
                } else {
                    val saved = savePhoto(it, PairedShots.combine(first, shot, mode), params, existing = null) != null
                    if (saved) firstOfPair = null
                    saved
                }
            }
        }
    }

    /** The user changed their mind about a second shot, so the first one is saved by itself. */
    fun saveLoneShot(context: Context, params: EditParams) {
        val shot = firstOfPair ?: return
        firstOfPair = null
        develop(context) { onePhotoAtATime.withLock { savePhoto(it, shot, params, existing = null) != null } }
    }

    private fun develop(context: Context, work: suspend (Context) -> Boolean) {
        val app = context.applicationContext
        photosInProgress++
        scope.launch {
            val done = runCatching { withContext(Dispatchers.Default) { work(app) } }
                .onFailure { Log.e("lolacam", "Photo save failed", it) }
                .getOrDefault(false)
            photosInProgress--
            if (!done) Toast.makeText(app, "Could not save the photo", Toast.LENGTH_LONG).show()
        }
    }

    /** Saves [photo] with its look, and keeps the clean original so the look can be changed later. */
    suspend fun savePhoto(context: Context, photo: Bitmap, params: EditParams, existing: Uri?): Uri? {
        val saved = withContext(Dispatchers.Default) {
            val uri = Storage.savePhoto(context, Processor.render(photo, params), params.takenAt, existing)
            if (uri != null) {
                runCatching { Originals.save(context, uri, photo, params) }.onFailure { Log.e("lolacam", "Original not kept", it) }
            }
            uri
        }
        if (saved != null) withContext(Dispatchers.Main) { libraryChanged() }
        return saved
    }

    /** Where to record. Clips stay here until they are saved, so one left behind can be finished later. */
    fun newRecording(context: Context, params: EditParams): File {
        val raw = File(recordings(context), "${System.currentTimeMillis()}.mp4")
        lookFile(raw).writeText(params.toJson().toString())
        return raw
    }

    fun discardRecording(raw: File) {
        raw.delete()
        lookFile(raw).delete()
    }

    fun developVideo(context: Context, raw: File, params: EditParams) {
        val app = context.applicationContext
        videoProgress = 0f
        scope.launch { finishVideo(app, raw, params) }
    }

    /** Finishes clips from a run that Android or the user closed before they were saved. */
    fun finishLeftoverVideos(context: Context) {
        val app = context.applicationContext
        if (videoProgress != null) return
        scope.launch {
            val leftovers = withContext(Dispatchers.IO) {
                VideoProcessor.deleteHalfDoneFiles(app)
                recordings(app).listFiles { file -> file.extension == "mp4" }.orEmpty().sorted()
            }
            leftovers.forEach { raw ->
                val params = runCatching { editParamsFromJson(JSONObject(lookFile(raw).readText())) }.getOrNull()
                // Closed while still recording: Android never finished the file, so it cannot be played.
                if (params == null || !withContext(Dispatchers.IO) { VideoProcessor.isPlayable(raw) }) {
                    discardRecording(raw)
                } else {
                    videoProgress = 0f
                    finishVideo(app, raw, params)
                }
            }
        }
    }

    private fun recordings(context: Context) = File(context.noBackupFilesDir, "recordings").apply { mkdirs() }

    private fun lookFile(raw: File) = File(raw.path + ".json")

    private suspend fun finishVideo(app: Context, raw: File, params: EditParams) {
        val rendered = runCatching { VideoProcessor.render(app, raw, params) { videoProgress = it } }
            .onFailure { Log.e("lolacam", "Video render failed", it) }
            .getOrNull()
        val saved = withContext(Dispatchers.IO) {
            runCatching { Storage.saveVideoToGallery(app, rendered ?: raw) }.getOrDefault(false)
        }
        rendered?.delete()
        if (saved) discardRecording(raw)
        videoProgress = null
        libraryChanged()
        val message = when {
            !saved -> "Could not save the video"
            rendered == null -> "Video saved without the look"
            else -> "Video saved"
        }
        Toast.makeText(app, message, Toast.LENGTH_LONG).show()
    }
}

private fun Bitmap.upright(degrees: Int, mirror: Boolean): Bitmap {
    if (degrees == 0 && !mirror) return this
    val matrix = Matrix().apply {
        postRotate(degrees.toFloat())
        if (mirror) postScale(-1f, 1f)
    }
    return Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
}
