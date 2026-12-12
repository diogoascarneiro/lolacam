package com.lolacam

import android.graphics.ColorMatrix

class FilmFilter(
    val name: String,
    private val saturation: Float = 1f,
    private val contrast: Float = 1f,
    private val red: Float = 1f,
    private val green: Float = 1f,
    private val blue: Float = 1f,
    private val lift: Float = 0f,
) {
    fun matrix(strength: Float): ColorMatrix {
        val full = ColorMatrix().apply { setSaturation(saturation) }
        val offset = (1f - contrast) * 128f + lift
        full.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast * red, 0f, 0f, 0f, offset,
                    0f, contrast * green, 0f, 0f, offset,
                    0f, 0f, contrast * blue, 0f, offset,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
        val identity = ColorMatrix().array
        val blended = FloatArray(20) { identity[it] + (full.array[it] - identity[it]) * strength }
        return ColorMatrix(blended)
    }
}

object Filters {
    val all = listOf(
        FilmFilter("Original"),
        FilmFilter("Gold 200", saturation = 1.1f, contrast = 1.1f, red = 1.08f, blue = 0.88f, lift = 6f),
        FilmFilter("Fuji C", saturation = 1.15f, contrast = 1.05f, red = 0.95f, green = 1.05f, blue = 1.08f),
        FilmFilter("Portra", saturation = 0.9f, contrast = 0.95f, red = 1.05f, blue = 0.95f, lift = 10f),
        FilmFilter("Cine", saturation = 0.8f, contrast = 1.2f, red = 0.95f, blue = 1.1f),
        FilmFilter("Faded", saturation = 0.7f, contrast = 0.85f, lift = 25f),
        FilmFilter("B&W", saturation = 0f, contrast = 1.25f),
    )
}
