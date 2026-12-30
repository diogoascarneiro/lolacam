package com.lolacam

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import kotlin.random.Random

/** How many shots make one photo. */
enum class PairMode(val label: String, val badge: String?) {
    Single("One shot per photo", null),
    Double("Double exposure", "2×"),
    Half("Half frame", "½"),
    ;

    fun next(): PairMode = entries[(ordinal + 1) % entries.size]
}

/** A whole camera in one tap: film, lens, light and frame together. */
class FilmCamera(val name: String, private val look: EditParams, val pair: PairMode = PairMode.Single) {
    fun applyTo(params: EditParams) = params.withLookOf(look).copy(stamp = look.stamp)
}

object FilmCameras {
    private fun look(film: String, grain: Float = 0.3f) = EditParams(filter = Filters.byName(film), grain = grain)

    val all = listOf(
        FilmCamera("Party", look("Fuji C").copy(party = 0.9f, stamp = true)),
        FilmCamera("Toy", look("Lomo", 0.35f).copy(lens = Lens.Toy, leakStyle = LeakStyle.Warm, leakStrength = 0.45f)),
        FilmCamera("Cinema", look("800T", 0.25f).copy(halation = 0.8f, vignette = 0.25f)),
        FilmCamera("Fisheye", look("Ektar").copy(lens = Lens.Fisheye)),
        FilmCamera("Instant", look("Instant", 0.2f).copy(glow = 0.4f, vignette = 0.3f, frame = FrameStyle.Polaroid)),
        FilmCamera("Digicam", look("Original", 0f).copy(era = Era.Digicam, party = 0.3f, stamp = true)),
        FilmCamera("Camcorder", look("Faded", 0.1f).copy(era = Era.Tape)),
        FilmCamera("Half", look("Gold 200", 0.35f), PairMode.Half),
        FilmCamera("Ghost", look("Portra", 0.25f).copy(glow = 0.25f), PairMode.Double),
        FilmCamera("Attic", look("Sepia", 0.25f).copy(era = Era.Print, vignette = 0.4f, dust = 0.4f)),
        FilmCamera("Roll end", look("Kodachrome", 0.35f).copy(burn = 0.8f)),
        FilmCamera("Starlight", look("Portra", 0.15f).copy(sparkle = 0.8f, glow = 0.6f)),
    )
}

/** Leaks, dust and burns by chance, so no two shots are alike. The rest of the look stays as chosen. */
fun EditParams.surprised(random: Random = Random.Default): EditParams {
    val leaks = random.nextFloat() < 0.6f
    return copy(
        leakStyle = if (leaks) LeakStyle.entries.drop(1).random(random) else LeakStyle.Off,
        leakStrength = 0.3f + random.nextFloat() * 0.5f,
        burn = if (random.nextFloat() < 0.25f) 0.4f + random.nextFloat() * 0.6f else 0f,
        dust = if (random.nextFloat() < 0.7f) 0.15f + random.nextFloat() * 0.5f else 0f,
        dustSeed = random.nextInt(),
    )
}

/** Makes one picture out of two, before any look is added. */
object PairedShots {
    private const val HALF_FRAME_GAP = 0.033f

    fun combine(first: Bitmap, second: Bitmap, mode: PairMode): Bitmap {
        val result = Bitmap.createBitmap(first.width, first.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val width = result.width.toFloat()
        val height = result.height.toFloat()
        if (mode == PairMode.Half) {
            canvas.drawColor(Color.rgb(13, 11, 10))
            val half = width * (1f - HALF_FRAME_GAP) / 2f
            canvas.drawFilling(first, RectF(0f, 0f, half, height), Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.drawFilling(second, RectF(width - half, 0f, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            val whole = RectF(0f, 0f, width, height)
            canvas.drawFilling(first, whole, exposure(gain = 0.8f, offset = 0f))
            // Only the brighter parts of the second shot reach the film, so the first one stays readable.
            canvas.drawFilling(second, whole, exposure(gain = 1.1f, offset = -55f).apply { blendMode = BlendMode.SCREEN })
        }
        return result
    }

    private fun exposure(gain: Float, offset: Float) = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(
            ColorMatrix(
                floatArrayOf(
                    gain, 0f, 0f, 0f, offset,
                    0f, gain, 0f, 0f, offset,
                    0f, 0f, gain, 0f, offset,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
    }

    /** Fills [area] with the middle of [picture], cutting off what does not fit. */
    private fun Canvas.drawFilling(picture: Bitmap, area: RectF, paint: Paint) {
        val scale = minOf(picture.width / area.width(), picture.height / area.height())
        val cutWidth = (area.width() * scale).toInt()
        val cutHeight = (area.height() * scale).toInt()
        val left = (picture.width - cutWidth) / 2
        val top = (picture.height - cutHeight) / 2
        drawBitmap(picture, Rect(left, top, left + cutWidth, top + cutHeight), area, paint)
    }
}
