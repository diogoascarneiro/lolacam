package com.lolacam

import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.hypot

/** Little stars on the brightest points of a picture. */
object Sparkle {
    /** A bright point, placed from 0 to 1 across and down the picture. */
    data class Point(val x: Float, val y: Float, val power: Float)

    private const val MAX_POINTS = 8
    private const val MIN_DISTANCE = 0.13f
    private const val MIN_BRIGHTNESS = 0.72f
    private const val MIN_CONTRAST = 0.07f
    private const val AROUND = 5
    private const val SCAN_SIDE = 96

    /** Looks for spots that are bright and also brighter than what surrounds them, so a white wall gets none. */
    fun find(picture: Bitmap): List<Point> {
        val small = picture.shrunk(SCAN_SIDE)
        val width = small.width
        val height = small.height
        val pixels = IntArray(width * height).also { small.getPixels(it, 0, width, 0, 0, width, height) }
        val light = FloatArray(pixels.size) { maxOf(Color.red(pixels[it]), Color.green(pixels[it]), Color.blue(pixels[it])) / 255f }

        val candidates = mutableListOf<Point>()
        for (y in 0 until height) for (x in 0 until width) {
            val here = light[y * width + x]
            if (here < MIN_BRIGHTNESS) continue
            val contrast = here - meanAround(light, width, height, x, y)
            if (contrast > MIN_CONTRAST) candidates += Point((x + 0.5f) / width, (y + 0.5f) / height, contrast)
        }
        val chosen = mutableListOf<Point>()
        for (point in candidates.sortedByDescending { it.power }) {
            if (chosen.none { hypot(it.x - point.x, it.y - point.y) < MIN_DISTANCE }) chosen += point
            if (chosen.size == MAX_POINTS) break
        }
        return chosen
    }

    private fun meanAround(light: FloatArray, width: Int, height: Int, x: Int, y: Int): Float {
        var sum = 0f
        var count = 0
        for (ny in (y - AROUND).coerceAtLeast(0)..(y + AROUND).coerceAtMost(height - 1)) {
            for (nx in (x - AROUND).coerceAtLeast(0)..(x + AROUND).coerceAtMost(width - 1)) {
                sum += light[ny * width + nx]
                count++
            }
        }
        return sum / count
    }

    fun draw(canvas: Canvas, width: Int, height: Int, points: List<Point>, amount: Float) {
        val shortSide = minOf(width, height)
        points.forEachIndexed { index, point ->
            val size = shortSide * (if (index % 3 == 0) 0.13f else 0.075f) * (0.4f + amount * 0.9f)
            drawStar(canvas, point.x * width, point.y * height, size, amount)
        }
    }

    private fun drawStar(canvas: Canvas, x: Float, y: Float, size: Float, amount: Float) {
        val warmWhite = Color.argb((130 + 125 * amount).toInt().coerceAtMost(255), 255, 246, 226)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            blendMode = BlendMode.SCREEN
            shader = RadialGradient(x, y, size * 0.45f, warmWhite, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(x, y, size * 0.45f, glow)
        val thickness = size * 0.035f
        for ((dx, dy) in listOf(1f to 0f, 0f to 1f)) {
            val ray = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                blendMode = BlendMode.SCREEN
                shader = LinearGradient(
                    x - dx * size, y - dy * size, x + dx * size, y + dy * size,
                    intArrayOf(Color.TRANSPARENT, warmWhite, Color.TRANSPARENT), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP,
                )
            }
            val path = Path().apply {
                moveTo(x - dx * size, y - dy * size)
                lineTo(x + dy * thickness, y + dx * thickness)
                lineTo(x + dx * size, y + dy * size)
                lineTo(x - dy * thickness, y - dx * thickness)
                close()
            }
            canvas.drawPath(path, ray)
        }
    }
}
