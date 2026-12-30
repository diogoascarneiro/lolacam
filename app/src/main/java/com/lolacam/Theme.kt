package com.lolacam

import androidx.annotation.FontRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

enum class AppTheme(
    val label: String,
    val ground: Color,
    val onGround: Color,
    val muted: Color,
    val panel: Color,
    val track: Color,
    val accent: Color,
    val onAccent: Color,
    val isLight: Boolean,
    @FontRes val font: Int,
) {
    /** Neutral grays, so nothing around the picture changes how its colors look. */
    Darkroom(
        label = "Darkroom",
        ground = Color(0xFF131313),
        onGround = Color(0xFFEDEDEB),
        muted = Color(0xFF9C9A96),
        panel = Color(0xFF272726),
        track = Color(0xFF3A3938),
        accent = Color(0xFFE8B04A),
        onAccent = Color(0xFF131313),
        isLight = false,
        font = R.font.hanken_grotesk,
    ),

    /** The app icon as a camera: cream plastic, with its three dots as the main buttons. */
    Instant(
        label = "Instant",
        ground = Color(0xFFEFE2C6),
        onGround = Color(0xFF2A2422),
        muted = Color(0xFF6A5D50),
        panel = Color(0xFFDCCBA6),
        track = Color(0xFFCDBB95),
        accent = Color(0xFF1F5F64),
        onAccent = Color(0xFFFFFFFF),
        isLight = true,
        font = R.font.gabarito,
    ),

    /** The back of a film camera: teal leather, with the film box flap in a metal holder. */
    FilmBox(
        label = "Film box",
        ground = Color(0xFF143437),
        onGround = Color(0xFFF3E7CC),
        muted = Color(0xFFA9C4C0),
        panel = Color(0xFF0E282B),
        track = Color(0xFF2D5D61),
        accent = Color(0xFFFFCB66),
        onAccent = Color(0xFF221A08),
        isLight = false,
        font = R.font.hanken_grotesk,
    ),
}

/** The theme in use. [AppSettings] loads and changes it. */
object ActiveTheme {
    var current by mutableStateOf(AppTheme.Darkroom)
}

val Ground: Color get() = ActiveTheme.current.ground
val OnGround: Color get() = ActiveTheme.current.onGround
val Muted: Color get() = ActiveTheme.current.muted
val Panel: Color get() = ActiveTheme.current.panel
val Track: Color get() = ActiveTheme.current.track
val Accent: Color get() = ActiveTheme.current.accent

/** Marks drawn over the camera picture keep the same colors in every theme. */
val FocusAmber = Color(0xFFE8B04A)
val RecordRed = Color(0xFFE0483A)
val LevelGreen = Color(0xFF6FE07A)

val PrintPaper = Color(0xFFFFFAF0)
val BoxLettering = FontFamily(Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold))

@OptIn(ExperimentalTextApi::class)
private fun variableFamily(@FontRes font: Int) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map {
        Font(font, weight = it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight)))
    },
)

private fun typography(@FontRes font: Int): Typography {
    val family = variableFamily(font)
    fun TextStyle.themed() = copy(fontFamily = family)
    return Typography().run {
        copy(
            headlineSmall = headlineSmall.themed(),
            titleMedium = titleMedium.themed(),
            bodyLarge = bodyLarge.themed(),
            bodyMedium = bodyMedium.themed(),
            bodySmall = bodySmall.themed(),
            labelLarge = labelLarge.themed(),
            labelMedium = labelMedium.themed(),
            labelSmall = labelSmall.themed(),
        )
    }
}

@Composable
fun LolaTheme(content: @Composable () -> Unit) {
    val theme = ActiveTheme.current
    val base = if (theme.isLight) lightColorScheme() else darkColorScheme()
    MaterialTheme(
        colorScheme = base.copy(
            primary = theme.accent,
            onPrimary = theme.onAccent,
            background = theme.ground,
            onBackground = theme.onGround,
            surface = theme.ground,
            onSurface = theme.onGround,
            surfaceVariant = theme.panel,
            onSurfaceVariant = theme.onGround,
            surfaceContainerHigh = theme.panel,
            surfaceContainerHighest = theme.panel,
            outline = theme.muted,
            outlineVariant = theme.track,
            secondaryContainer = theme.accent,
            onSecondaryContainer = theme.onAccent,
        ),
        typography = remember(theme) { typography(theme.font) },
        content = content,
    )
}
