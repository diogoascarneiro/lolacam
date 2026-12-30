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
    private val redLift: Float = 0f,
    private val greenLift: Float = 0f,
    private val blueLift: Float = 0f,
) {
    fun matrix(strength: Float): ColorMatrix {
        val full = ColorMatrix().apply { setSaturation(saturation) }
        val offset = (1f - contrast) * 128f + lift
        full.postConcat(
            ColorMatrix(
                floatArrayOf(
                    contrast * red, 0f, 0f, 0f, offset + redLift,
                    0f, contrast * green, 0f, 0f, offset + greenLift,
                    0f, 0f, contrast * blue, 0f, offset + blueLift,
                    0f, 0f, 0f, 1f, 0f,
                ),
            ),
        )
        val identity = ColorMatrix().array
        val blended = FloatArray(20) { identity[it] + (full.array[it] - identity[it]) * strength }
        return ColorMatrix(blended)
    }
}

/** Same color math for GL shaders: the offset rides in the alpha column. */
fun ColorMatrix.toColumnMajor4x4(): FloatArray {
    val m = array
    val rowMajor = floatArrayOf(
        m[0], m[1], m[2], m[4] / 255f,
        m[5], m[6], m[7], m[9] / 255f,
        m[10], m[11], m[12], m[14] / 255f,
        0f, 0f, 0f, 1f,
    )
    val columnMajor = FloatArray(16)
    for (row in 0 until 4) for (col in 0 until 4) columnMajor[col * 4 + row] = rowMajor[row * 4 + col]
    return columnMajor
}

/** The film's colors with the brightness, contrast, warmth and fade sliders on top. */
fun EditParams.colorMatrix(): ColorMatrix {
    val colors = filter.matrix(filterStrength)
    if (brightness == 0f && contrast == 0f && warmth == 0f && fade == 0f) return colors
    val gain = (1f + contrast * 0.5f) * (1f - fade * 0.25f)
    val offset = 128f * (1f - (1f + contrast * 0.5f)) * (1f - fade * 0.25f) + brightness * 70f + fade * 45f
    colors.postConcat(
        ColorMatrix(
            floatArrayOf(
                gain * (1f + warmth * 0.15f), 0f, 0f, 0f, offset,
                0f, gain, 0f, 0f, offset,
                0f, 0f, gain * (1f - warmth * 0.15f), 0f, offset,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
    return colors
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
        FilmFilter("Ektar", saturation = 1.35f, contrast = 1.15f, red = 1.05f, lift = 2f),
        FilmFilter("Velvia", saturation = 1.55f, contrast = 1.2f, green = 1.03f, blue = 1.04f, lift = -4f),
        FilmFilter("Kodachrome", saturation = 1.25f, contrast = 1.2f, red = 1.1f, green = 0.98f, blue = 0.93f, lift = 2f),
        FilmFilter("800T", saturation = 1.05f, contrast = 1.1f, red = 1.04f, blue = 1.1f, lift = -2f, blueLift = 10f),
        FilmFilter("Lomo", saturation = 1.3f, contrast = 1.3f, green = 1.05f, lift = -10f),
        FilmFilter("Cross", saturation = 1.3f, contrast = 1.15f, red = 0.92f, green = 1.08f, blue = 0.9f, redLift = -6f, blueLift = 18f),
        FilmFilter("Instant", saturation = 0.95f, contrast = 0.9f, red = 1.04f, blue = 0.92f, lift = 18f, greenLift = 3f),
        FilmFilter("Sepia", saturation = 0f, contrast = 1.05f, red = 1.2f, blue = 0.72f, lift = 12f),
        FilmFilter("Tri-X", saturation = 0f, contrast = 1.4f, lift = -6f),
        FilmFilter("HP5", saturation = 0f, contrast = 1.05f, lift = 8f),
    )

    val default: FilmFilter get() = all[1]

    fun byName(name: String?): FilmFilter = all.firstOrNull { it.name == name } ?: default
}
