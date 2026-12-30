package com.lolacam

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt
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

/** The order is also the number [Optics] knows each lens by. */
enum class Lens(val label: String) {
    Normal("Normal"), Fisheye("Fisheye"), Toy("Toy"), Fringe("Fringe");

    fun next(): Lens = entries[(ordinal + 1) % entries.size]
}

/** The order is also the number [Optics] knows each era by. Print is drawn by [Processor] instead. */
enum class Era(val label: String) {
    Film("Film"), Digicam("Digicam"), Tape("Tape"), Print("Print");

    fun next(): Era = entries[(ordinal + 1) % entries.size]
}

data class EditParams(
    val filter: FilmFilter = Filters.all.first(),
    val filterStrength: Float = 1f,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val warmth: Float = 0f,
    val fade: Float = 0f,
    val grain: Float = 0.3f,
    val vignette: Float = 0f,
    val dust: Float = 0f,
    val dustSeed: Int = 1,
    val leakStyle: LeakStyle = LeakStyle.Off,
    val leakStrength: Float = 0.6f,
    val burn: Float = 0f,
    val halation: Float = 0f,
    val glow: Float = 0f,
    val party: Float = 0f,
    val sparkle: Float = 0f,
    val lens: Lens = Lens.Normal,
    val era: Era = Era.Film,
    val frame: FrameStyle = FrameStyle.None,
    val frameColor: FrameColor = FrameColor.Cream,
    val stamp: Boolean = false,
    val stampFormat: StampFormat = StampFormat.ShortYearFirst,
    val takenAt: Long = System.currentTimeMillis(),
    val crop: CropRatio = CropRatio.Original,
    val rotationQuarterTurns: Int = 0,
) {
    /** The same crop and rotation with every look effect removed, used for press-and-hold compare. */
    fun withoutLook() = EditParams(grain = 0f, takenAt = takenAt, crop = crop, rotationQuarterTurns = rotationQuarterTurns)

    /** Takes over the look of [other]; crop, rotation, date and this shot's own specks stay. */
    fun withLookOf(other: EditParams) = other.copy(
        dustSeed = dustSeed,
        frameColor = frameColor,
        stamp = stamp,
        stampFormat = stampFormat,
        takenAt = takenAt,
        crop = crop,
        rotationQuarterTurns = rotationQuarterTurns,
    )

    /** True when something needs the [Optics] shader; plain film colors do not. */
    val needsOptics: Boolean
        get() = lens != Lens.Normal || era == Era.Digicam || era == Era.Tape || halation > 0f || glow > 0f || party > 0f
}

/** Where the picture sits inside its frame, in pixels. */
data class FrameLayout(
    val width: Int,
    val height: Int,
    val photoLeft: Int,
    val photoTop: Int,
    val photoWidth: Int,
    val photoHeight: Int,
)

/**
 * The single definition of the look. The saved photo, the live preview and the video export
 * all draw these layers in this order with these blend modes, so they match.
 */
object Processor {
    private const val STAMP_ORANGE = 0xFFFF8A1F.toInt()
    private const val FILM_BAND_COLOR = 0xFF141110.toInt()
    private const val SPROCKET_COLOR = 0xFFF4EFE4.toInt()
    private const val REFERENCE_SIDE = 1400f
    private const val BURN_TILE = 96

    val noiseTile: Bitmap by lazy {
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
        val photo = (if (params.needsOptics) PhotoOptics.render(base, params) else null) ?: colored(base, params)
        val canvas = Canvas(photo)

        if (params.sparkle > 0f) Sparkle.draw(canvas, photo.width, photo.height, Sparkle.find(photo), params.sparkle)
        drawLeak(canvas, photo.width, photo.height, params.leakStyle, params.leakStrength, BlendMode.SCREEN)
        drawBurn(canvas, photo.width, photo.height, params.burn, params.dustSeed, BlendMode.SCREEN)
        drawCover(canvas, photo.width, photo.height, params)
        if (params.grain > 0f) {
            val paint = grainPaint(params.grain, grainScale(photo.width, photo.height), phase = 0)
            canvas.drawRect(0f, 0f, photo.width.toFloat(), photo.height.toFloat(), paint)
        }
        if (params.stamp) drawStamp(canvas, photo.width, photo.height, params.takenAt, params.stampFormat)

        if (params.frame == FrameStyle.None) return photo
        val layout = frameLayout(photo.width, photo.height, params.frame)
        val framed = Bitmap.createBitmap(layout.width, layout.height, Bitmap.Config.ARGB_8888)
        Canvas(framed).apply {
            drawBitmap(photo, layout.photoLeft.toFloat(), layout.photoTop.toFloat(), null)
            drawFrame(this, layout, params)
        }
        return framed
    }

    private fun colored(base: Bitmap, params: EditParams): Bitmap {
        val photo = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(params.colorMatrix()) }
        Canvas(photo).drawBitmap(base, 0f, 0f, paint)
        return photo
    }

    fun frameLayout(photoWidth: Int, photoHeight: Int, frame: FrameStyle): FrameLayout {
        val shortSide = minOf(photoWidth, photoHeight)
        return when (frame) {
            FrameStyle.None -> FrameLayout(photoWidth, photoHeight, 0, 0, photoWidth, photoHeight)
            FrameStyle.Polaroid -> {
                val side = (shortSide * 0.06f).toInt()
                val bottom = (shortSide * 0.22f).toInt()
                FrameLayout(photoWidth + side * 2, photoHeight + side + bottom, side, side, photoWidth, photoHeight)
            }
            FrameStyle.Film35 -> {
                val band = (shortSide * 0.12f).toInt()
                FrameLayout(photoWidth, photoHeight + band * 2, 0, band, photoWidth, photoHeight)
            }
        }
    }

    /** Light leak and burnt film end on transparency; composite it with [BlendMode.SCREEN]. */
    fun leakLayer(width: Int, height: Int, params: EditParams): Bitmap = layer(width, height) {
        drawLeak(it, width, height, params.leakStyle, params.leakStrength, BlendMode.SRC_OVER)
        drawBurn(it, width, height, params.burn, params.dustSeed, BlendMode.SRC_OVER)
    }

    /** Vignette, old print and dust on transparency, composited normally. */
    fun coverLayer(width: Int, height: Int, params: EditParams): Bitmap = layer(width, height) { drawCover(it, width, height, params) }

    /** Stars for [points] on transparency; composite it with [BlendMode.SCREEN]. */
    fun sparkleLayer(width: Int, height: Int, points: List<Sparkle.Point>, amount: Float): Bitmap =
        layer(width, height) { Sparkle.draw(it, width, height, points, amount) }

    private fun drawCover(canvas: Canvas, width: Int, height: Int, params: EditParams) {
        drawVignette(canvas, width, height, params.vignette)
        if (params.era == Era.Print) drawOldPrint(canvas, width, height, params.dustSeed)
        drawDust(canvas, width, height, params.dust, params.dustSeed)
    }

    fun stampLayer(width: Int, height: Int, params: EditParams): Bitmap = layer(width, height) {
        if (params.stamp) drawStamp(it, width, height, params.takenAt, params.stampFormat)
    }

    /** The frame around a transparent hole where the picture shows. */
    fun frameLayer(layout: FrameLayout, params: EditParams): Bitmap =
        layer(layout.width, layout.height) { drawFrame(it, layout, params) }

    fun grainScale(width: Int, height: Int) = (maxOf(width, height) / REFERENCE_SIDE).coerceAtLeast(1f)

    fun grainAlpha(amount: Float) = (amount * 200).toInt().coerceIn(0, 255)

    /** Grain as an Overlay-blended noise fill; change [phase] to move it. */
    fun grainPaint(amount: Float, scale: Float, phase: Int): Paint {
        val shader = BitmapShader(noiseTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val random = Random(phase)
        shader.setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                if (phase != 0) postTranslate(random.nextInt(256).toFloat(), random.nextInt(256).toFloat())
            },
        )
        return Paint().apply {
            this.shader = shader
            alpha = grainAlpha(amount)
            blendMode = BlendMode.OVERLAY
        }
    }

    private inline fun layer(width: Int, height: Int, draw: (Canvas) -> Unit): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }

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

    private fun drawLeak(canvas: Canvas, width: Int, height: Int, style: LeakStyle, strength: Float, mode: BlendMode) {
        if (style == LeakStyle.Off || strength <= 0f) return
        val alpha = (strength * 220).toInt().coerceIn(0, 255)
        val paint = Paint().apply {
            shader = RadialGradient(
                style.cx * width,
                style.cy * height,
                maxOf(width, height) * 0.8f,
                Color.argb(alpha, Color.red(style.color), Color.green(style.color), Color.blue(style.color)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
            blendMode = mode
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }

    /** The orange and white burn from the end of a roll. [seed] picks the side it comes from and its shape. */
    private fun drawBurn(canvas: Canvas, width: Int, height: Int, amount: Float, seed: Int, mode: BlendMode) {
        if (amount <= 0f) return
        val random = Random(seed)
        val side = random.nextInt(3)
        val waves = List(4) { Triple(1.5f + random.nextFloat() * 6f, 1f + random.nextFloat() * 4f, random.nextFloat() * 6.28f) }
        val pixels = IntArray(BURN_TILE * BURN_TILE) { index ->
            val x = index % BURN_TILE / (BURN_TILE - 1f)
            val y = index / BURN_TILE / (BURN_TILE - 1f)
            val (along, across) = when (side) {
                0 -> y to x
                1 -> x to y
                else -> 1f - x to y
            }
            val wobble = waves.sumOf { (a, b, shift) -> kotlin.math.sin(across * a + along * b + shift).toDouble() }.toFloat() / 4f
            val heat = ((along - (1f - 0.5f * amount) + wobble * 0.14f) / 0.3f).coerceIn(0f, 1f).let { it * kotlin.math.sqrt(it) }
            val red = (heat * 1.9f).coerceIn(0f, 1f)
            val green = (heat * 1.25f - 0.12f).coerceIn(0f, 1f)
            val blue = (heat * 1.1f - 0.5f).coerceIn(0f, 1f)
            if (red == 0f) Color.TRANSPARENT else Color.argb((red * 255).toInt(), 255, (green / red * 255).toInt(), (blue / red * 255).toInt())
        }
        val tile = Bitmap.createBitmap(pixels, BURN_TILE, BURN_TILE, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { blendMode = mode }
        canvas.drawBitmap(tile, null, RectF(0f, 0f, width.toFloat(), height.toFloat()), paint)
    }

    /** Yellowed paper with some texture and a few creases. */
    private fun drawOldPrint(canvas: Canvas, width: Int, height: Int, seed: Int) {
        val random = Random(seed)
        val w = width.toFloat()
        val h = height.toFloat()
        val unit = minOf(w, h) / 540f
        canvas.drawColor(Color.argb(34, 236, 214, 170))
        val paper = Paint().apply {
            shader = BitmapShader(noiseTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
                setLocalMatrix(Matrix().apply { setScale(unit * 1.6f, unit * 1.6f) })
            }
            alpha = 26
        }
        canvas.drawRect(0f, 0f, w, h, paper)

        fun line(color: Int, thickness: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            strokeWidth = thickness * unit
            this.color = color
        }
        val shadow = line(Color.argb(46, 40, 26, 12), 5f)
        val crease = line(Color.argb(135, 255, 250, 238), 1.3f)
        repeat(3) { index ->
            val upright = index % 2 == 0
            val start = 0.2f + random.nextFloat() * 0.6f
            val path = Path()
            for (step in 0..6) {
                val along = step / 6f
                val across = start + (random.nextFloat() - 0.5f) * 0.05f
                val x = (if (upright) across else along) * w
                val y = (if (upright) along else across) * h
                if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.save()
            canvas.translate(2.5f * unit, 2.5f * unit)
            canvas.drawPath(path, shadow)
            canvas.restore()
            canvas.drawPath(path, crease)
        }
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
        val scale = (maxOf(width, height) / REFERENCE_SIDE).coerceAtLeast(0.5f)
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

    private fun drawFrame(canvas: Canvas, layout: FrameLayout, params: EditParams) {
        if (params.frame == FrameStyle.None) return
        val color = if (params.frame == FrameStyle.Polaroid) params.frameColor.color else FILM_BAND_COLOR
        val paint = Paint().apply { this.color = color }
        val width = layout.width.toFloat()
        val height = layout.height.toFloat()
        val left = layout.photoLeft.toFloat()
        val top = layout.photoTop.toFloat()
        val right = left + layout.photoWidth
        val bottom = top + layout.photoHeight
        canvas.drawRect(0f, 0f, width, top, paint)
        canvas.drawRect(0f, bottom, width, height, paint)
        canvas.drawRect(0f, top, left, bottom, paint)
        canvas.drawRect(right, top, width, bottom, paint)
        if (params.frame == FrameStyle.Film35) drawSprocketHoles(canvas, width, top, 0f, bottom)
    }

    private fun drawSprocketHoles(canvas: Canvas, width: Float, band: Float, topBandY: Float, bottomBandY: Float) {
        val holePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = SPROCKET_COLOR }
        val holeWidth = band * 0.5f
        val holeHeight = band * 0.36f
        val step = band * 0.9f
        val inset = (band - holeHeight) / 2f
        val corner = (band * 0.04f).roundToInt().toFloat()
        var x = step / 2f
        while (x + holeWidth < width) {
            canvas.drawRoundRect(RectF(x, topBandY + inset, x + holeWidth, topBandY + inset + holeHeight), corner, corner, holePaint)
            canvas.drawRoundRect(RectF(x, bottomBandY + inset, x + holeWidth, bottomBandY + inset + holeHeight), corner, corner, holePaint)
            x += step
        }
    }
}
