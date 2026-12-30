package com.lolacam

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight

/** Neutral grays, so nothing around the picture changes how its colors look. */
val Ink = Color(0xFF131313)
val Panel = Color(0xFF272726)
val Track = Color(0xFF3A3938)
val Paper = Color(0xFFEDEDEB)
val Dim = Color(0xFF9C9A96)
val Amber = Color(0xFFE8B04A)
val RecordRed = Color(0xFFE0483A)
val LevelGreen = Color(0xFF6FE07A)

@OptIn(ExperimentalTextApi::class)
private fun hanken(weight: FontWeight) = Font(
    R.font.hanken_grotesk,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

private val Hanken = FontFamily(hanken(FontWeight.Normal), hanken(FontWeight.Medium), hanken(FontWeight.SemiBold))

private fun TextStyle.inHanken() = copy(fontFamily = Hanken)

private val LolaTypography = Typography().run {
    copy(
        headlineSmall = headlineSmall.inHanken(),
        titleMedium = titleMedium.inHanken(),
        bodyLarge = bodyLarge.inHanken(),
        bodyMedium = bodyMedium.inHanken(),
        bodySmall = bodySmall.inHanken(),
        labelLarge = labelLarge.inHanken(),
        labelMedium = labelMedium.inHanken(),
        labelSmall = labelSmall.inHanken(),
    )
}

@Composable
fun LolaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Amber,
            onPrimary = Ink,
            background = Ink,
            onBackground = Paper,
            surface = Ink,
            onSurface = Paper,
            surfaceVariant = Panel,
            onSurfaceVariant = Paper,
            surfaceContainerHigh = Panel,
            surfaceContainerHighest = Panel,
            outline = Dim,
            outlineVariant = Track,
            secondaryContainer = Amber,
            onSecondaryContainer = Ink,
        ),
        typography = LolaTypography,
        content = content,
    )
}
