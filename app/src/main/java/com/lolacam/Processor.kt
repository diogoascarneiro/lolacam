package com.lolacam

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.BitmapShader
import kotlin.random.Random

enum class FrameStyle(val label: String) { None("None"), Polaroid("Polaroid"), Film35("35mm") }

enum class LeakStyle(val label: String, val color: Int, val cx: Float, val cy: Float) {
    Off("Off", Color.TRANSPARENT, 0f, 0f),
    Warm("Warm", Color.rgb(255, 110, 40), 0f, 0.25f),
    Red("Red", Color.rgb(230, 40, 50), 1f, 0.7f),
    Amber("Amber", Color.rgb(255, 190, 60), 0.5f, 0f),
}

enum class CropRatio(val label: String, val ratio: Float?) {
    Original("Original", null),
    Square("1:1", 1f),
    Landscape("4:3", 4f / 3f),
    Portrait("3:4", 3f / 4f),
}

data class EditParams(
    val filter: FilmFilter = Filters.all.first(),
    val filterStrength: Float = 1f,
    val grain: Float = 0.3f,
    val leakStyle: LeakStyle = LeakStyle.Off,
    val leakStrength: Float = 0.6f,
    val frame: FrameStyle = FrameStyle.None,
    val crop: CropRatio = CropRatio.Original,
    val rotationQuarterTurns: Int = 0,
)

object Processor {
    private const val CREAM = 0xFFF4EFE4.toInt()

    private val noiseTile: Bitmap by lazy {
        val size = 256
        val random = Random(7)
        val pixels = IntArray(size * size) {
            val v = random.nextInt(256)
            Color.rgb(v, v, v)
        }
        Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    fun render(source: Bitmap, params: EditParams): Bitmap {
        val base = cropAndRotate(source, params)
        val out = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val colorPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(params.filter.matrix(params.filterStrength))
        }
        canvas.drawBitmap(base, 0f, 0f, colorPaint)

        drawLeak(canvas, out.width, out.height, params)
        drawGrain(canvas, out.width, out.height, params.grain)

        return when (params.frame) {
            FrameStyle.None -> out
            FrameStyle.Polaroid -> polaroid(out)
            FrameStyle.Film35 -> film35(out)
        }
    }

    private fun cropAndRotate(source: Bitmap, params: EditParams): Bitmap {
        val matrix = Matrix().apply { postRotate(params.rotationQuarterTurns * 90f) }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        val ratio = params.crop.ratio ?: return rotated

        var cropWidth = rotated.width
        var cropHeight = (cropWidth / ratio).toInt()
        if (cropHeight > rotated.height) {
            cropHeight = rotated.height
            cropWidth = (cropHeight * ratio).toInt()
        }
        val x = (rotated.width - cropWidth) / 2
        val y = (rotated.height - cropHeight) / 2
        return Bitmap.createBitmap(rotated, x, y, cropWidth, cropHeight)
    }

    private fun drawLeak(canvas: Canvas, width: Int, height: Int, params: EditParams) {
        if (params.leakStyle == LeakStyle.Off || params.leakStrength <= 0f) return
        val style = params.leakStyle
        val alpha = (params.leakStrength * 220).toInt().coerceIn(0, 255)
        val radius = maxOf(width, height) * 0.8f
        val paint = Paint().apply {
            shader = RadialGradient(
                style.cx * width,
                style.cy * height,
                radius,
                Color.argb(alpha, Color.red(style.color), Color.green(style.color), Color.blue(style.color)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN)
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    private fun drawGrain(canvas: Canvas, width: Int, height: Int, amount: Float) {
        if (amount <= 0f) return
        val shader = BitmapShader(noiseTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val scale = (maxOf(width, height) / 1400f).coerceAtLeast(1f)
        shader.setLocalMatrix(Matrix().apply { setScale(scale, scale) })
        val paint = Paint().apply {
            this.shader = shader
            alpha = (amount * 200).toInt().coerceIn(0, 255)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.OVERLAY)
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    private fun polaroid(photo: Bitmap): Bitmap {
        val side = (photo.width * 0.06f).toInt()
        val bottom = (photo.width * 0.22f).toInt()
        val out = Bitmap.createBitmap(photo.width + side * 2, photo.height + side + bottom, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(CREAM)
        canvas.drawBitmap(photo, side.toFloat(), side.toFloat(), null)
        return out
    }

    private fun film35(photo: Bitmap): Bitmap {
        val band = (minOf(photo.width, photo.height) * 0.12f).toInt()
        val out = Bitmap.createBitmap(photo.width, photo.height + band * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(Color.rgb(20, 17, 16))
        canvas.drawBitmap(photo, 0f, band.toFloat(), null)

        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = CREAM }
        val holeWidth = band * 0.5f
        val holeHeight = band * 0.36f
        val step = band * 0.9f
        var x = step / 2f
        while (x + holeWidth < out.width) {
            val topY = (band - holeHeight) / 2f
            val bottomY = band + photo.height + topY
            canvas.drawRoundRect(RectF(x, topY, x + holeWidth, topY + holeHeight), 4f, 4f, holePaint)
            canvas.drawRoundRect(RectF(x, bottomY, x + holeWidth, bottomY + holeHeight), 4f, 4f, holePaint)
            x += step
        }
        return out
    }
}
