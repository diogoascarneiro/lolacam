package com.lolacam

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.random.Random

enum class FrameStyle(val label: String) { None("None"), Polaroid("Polaroid"), Film35("35mm") }

enum class FrameColor(val label: String, val color: Int) {
    Cream("Cream", 0xFFF4EFE4.toInt()),
    White("White", 0xFFFFFFFF.toInt()),
    Black("Black", 0xFF141110.toInt()),
    Sage("Sage", 0xFFC9D1B5.toInt()),
}

enum class StampFormat(val label: String, val pattern: String) {
    ShortYearFirst("'26 12 15", "''yy MM dd"),
    DayFirst("15 12 '26", "dd MM ''yy"),
    MonthFirst("12 15 '26", "MM dd ''yy"),
    Dotted("2026.12.15", "yyyy.MM.dd"),
}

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
    val vignette: Float = 0f,
    val dust: Float = 0f,
    val dustSeed: Int = 1,
    val leakStyle: LeakStyle = LeakStyle.Off,
    val leakStrength: Float = 0.6f,
    val frame: FrameStyle = FrameStyle.None,
    val frameColor: FrameColor = FrameColor.Cream,
    val stamp: Boolean = false,
    val stampFormat: StampFormat = StampFormat.ShortYearFirst,
    val takenAt: Long = System.currentTimeMillis(),
    val crop: CropRatio = CropRatio.Original,
    val rotationQuarterTurns: Int = 0,
) {
    /** The same crop and rotation with every look effect removed, used for press-and-hold compare. */
    fun withoutLook() = copy(
        filter = Filters.all.first(),
        grain = 0f,
        vignette = 0f,
        dust = 0f,
        leakStyle = LeakStyle.Off,
        frame = FrameStyle.None,
        stamp = false,
    )
}

object Processor {
    private const val STAMP_ORANGE = 0xFFFF8A1F.toInt()
    private const val FILM_BAND_COLOR = 0xFF141110.toInt()
    private const val SPROCKET_COLOR = 0xFFF4EFE4.toInt()

    private val noiseTile: Bitmap by lazy {
        val size = 256
        val random = Random(7)
        val pixels = IntArray(size * size) {
            val v = random.nextInt(256)
            Color.rgb(v, v, v)
        }
        Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /** Black and white specks with random alpha, so normal blending adds grain without shifting brightness. */
    private val grainOverlayTile: Bitmap by lazy {
        val size = 256
        val random = Random(11)
        val pixels = IntArray(size * size) {
            val v = random.nextInt(256)
            val alpha = kotlin.math.abs(v - 128) * 2
            if (v > 128) Color.argb(alpha, 255, 255, 255) else Color.argb(alpha, 0, 0, 0)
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

        drawLeak(canvas, out.width, out.height, params.leakStyle, params.leakStrength)
        drawVignette(canvas, out.width, out.height, params.vignette)
        drawDust(canvas, out.width, out.height, params.dust, params.dustSeed)
        drawGrain(canvas, out.width, out.height, params.grain)
        if (params.stamp) drawStamp(canvas, out.width, out.height, params.takenAt, params.stampFormat)

        return when (params.frame) {
            FrameStyle.None -> out
            FrameStyle.Polaroid -> polaroid(out, params.frameColor.color)
            FrameStyle.Film35 -> film35(out)
        }
    }

    /**
     * Transparent layer holding every effect that does not need the photo's pixels:
     * leak, vignette, dust, grain and an inner frame. Drawn over the live preview and over video.
     */
    fun renderOverlay(width: Int, height: Int, params: EditParams, includeGrain: Boolean, grainPhase: Int = 0): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        drawLeak(canvas, width, height, params.leakStyle, params.leakStrength)
        drawVignette(canvas, width, height, params.vignette)
        drawDust(canvas, width, height, params.dust, params.dustSeed)
        if (includeGrain) drawGrainOverlay(canvas, width, height, params.grain, grainPhase)
        drawInnerFrame(canvas, width, height, params)
        return out
    }

    /** A paint that lays animated grain over the live preview; change [phase] to move the grain. */
    fun grainOverlayPaint(amount: Float, scale: Float, phase: Int): Paint {
        val shader = BitmapShader(grainOverlayTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val random = Random(phase)
        shader.setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                postTranslate(random.nextInt(256).toFloat(), random.nextInt(256).toFloat())
            },
        )
        return Paint().apply {
            this.shader = shader
            alpha = (amount * 255 * 0.8f).toInt().coerceIn(0, 255)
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

    private fun drawLeak(canvas: Canvas, width: Int, height: Int, style: LeakStyle, strength: Float) {
        if (style == LeakStyle.Off || strength <= 0f) return
        val alpha = (strength * 220).toInt().coerceIn(0, 255)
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

    private fun drawVignette(canvas: Canvas, width: Int, height: Int, amount: Float) {
        if (amount <= 0f) return
        val radius = hypot(width.toFloat(), height.toFloat()) / 2f
        val paint = Paint().apply {
            shader = RadialGradient(
                width / 2f,
                height / 2f,
                radius,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb((amount * 235).toInt().coerceIn(0, 255), 0, 0, 0)),
                floatArrayOf(0f, 0.4f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    private fun drawDust(canvas: Canvas, width: Int, height: Int, amount: Float, seed: Int) {
        if (amount <= 0f) return
        val random = Random(seed)
        val scale = (maxOf(width, height) / 1400f).coerceAtLeast(0.5f)
        val w = width.toFloat()
        val h = height.toFloat()

        val speck = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat((amount * 90).toInt()) {
            val light = random.nextFloat() < 0.7f
            speck.color = if (light) Color.argb(random.nextInt(110, 230), 255, 250, 240) else Color.argb(random.nextInt(70, 160), 10, 8, 6)
            canvas.drawCircle(random.nextFloat() * w, random.nextFloat() * h, random.nextFloat() * 2.2f * scale + 0.6f * scale, speck)
        }

        val hair = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            color = Color.argb(150, 255, 250, 240)
            strokeWidth = 0.9f * scale
        }
        val path = Path()
        repeat((amount * 10).toInt()) {
            val startX = random.nextFloat() * w
            val startY = random.nextFloat() * h
            val length = random.nextFloat() * 110f * scale + 20f * scale
            val angle = random.nextFloat() * 6.2832f
            val endX = startX + kotlin.math.cos(angle) * length
            val endY = startY + kotlin.math.sin(angle) * length
            val bend = (random.nextFloat() - 0.5f) * length * 0.6f
            path.reset()
            path.moveTo(startX, startY)
            path.quadTo((startX + endX) / 2f + bend, (startY + endY) / 2f - bend, endX, endY)
            canvas.drawPath(path, hair)
        }

        val scratch = Paint().apply {
            color = Color.argb(55, 255, 250, 240)
            strokeWidth = 1f * scale
        }
        repeat((amount * 3).toInt()) {
            val x = random.nextFloat() * w
            val top = random.nextFloat() * h * 0.5f
            canvas.drawLine(x, top, x + (random.nextFloat() - 0.5f) * 6f * scale, top + h * (0.3f + random.nextFloat() * 0.6f), scratch)
        }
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

    private fun drawGrainOverlay(canvas: Canvas, width: Int, height: Int, amount: Float, phase: Int) {
        if (amount <= 0f) return
        val scale = (maxOf(width, height) / 900f).coerceAtLeast(1f)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), grainOverlayPaint(amount, scale, phase))
    }

    private fun drawStamp(canvas: Canvas, width: Int, height: Int, takenAt: Long, format: StampFormat) {
        val text = SimpleDateFormat(format.pattern, Locale.US).format(Date(takenAt))
        val shortSide = minOf(width, height).toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = STAMP_ORANGE
            alpha = 235
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD_ITALIC)
            textSize = shortSide * 0.04f
            textAlign = Paint.Align.RIGHT
            setShadowLayer(shortSide * 0.012f, 0f, 0f, Color.argb(200, 255, 120, 20))
        }
        val margin = shortSide * 0.05f
        canvas.drawText(text, width - margin, height - margin, paint)
    }

    private fun drawInnerFrame(canvas: Canvas, width: Int, height: Int, params: EditParams) {
        val w = width.toFloat()
        val h = height.toFloat()
        when (params.frame) {
            FrameStyle.None -> Unit
            FrameStyle.Polaroid -> {
                val paint = Paint().apply { color = params.frameColor.color }
                val side = w * 0.06f
                val bottom = w * 0.16f
                canvas.drawRect(0f, 0f, w, side, paint)
                canvas.drawRect(0f, 0f, side, h, paint)
                canvas.drawRect(w - side, 0f, w, h, paint)
                canvas.drawRect(0f, h - bottom, w, h, paint)
            }
            FrameStyle.Film35 -> {
                val band = minOf(w, h) * 0.09f
                val paint = Paint().apply { color = FILM_BAND_COLOR }
                canvas.drawRect(0f, 0f, w, band, paint)
                canvas.drawRect(0f, h - band, w, h, paint)
                drawSprocketHoles(canvas, w, band, 0f, h - band)
            }
        }
    }

    private fun polaroid(photo: Bitmap, borderColor: Int): Bitmap {
        val side = (photo.width * 0.06f).toInt()
        val bottom = (photo.width * 0.22f).toInt()
        val out = Bitmap.createBitmap(photo.width + side * 2, photo.height + side + bottom, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(borderColor)
        canvas.drawBitmap(photo, side.toFloat(), side.toFloat(), null)
        return out
    }

    private fun film35(photo: Bitmap): Bitmap {
        val band = (minOf(photo.width, photo.height) * 0.12f).toInt()
        val out = Bitmap.createBitmap(photo.width, photo.height + band * 2, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(FILM_BAND_COLOR)
        canvas.drawBitmap(photo, 0f, band.toFloat(), null)
        drawSprocketHoles(canvas, out.width.toFloat(), band.toFloat(), 0f, (band + photo.height).toFloat())
        return out
    }

    private fun drawSprocketHoles(canvas: Canvas, width: Float, band: Float, topBandY: Float, bottomBandY: Float) {
        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SPROCKET_COLOR }
        val holeWidth = band * 0.5f
        val holeHeight = band * 0.36f
        val step = band * 0.9f
        val inset = (band - holeHeight) / 2f
        var x = step / 2f
        while (x + holeWidth < width) {
            canvas.drawRoundRect(RectF(x, topBandY + inset, x + holeWidth, topBandY + inset + holeHeight), 4f, 4f, holePaint)
            canvas.drawRoundRect(RectF(x, bottomBandY + inset, x + holeWidth, bottomBandY + inset + holeHeight), 4f, 4f, holePaint)
            x += step
        }
    }
}
