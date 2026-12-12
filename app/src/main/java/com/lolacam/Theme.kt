package com.lolacam

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Amber = Color(0xFFE8B04A)
val Cream = Color(0xFFF1E3C8)
val Ink = Color(0xFF141110)
val Panel = Color(0xFF2A2420)
val LevelGreen = Color(0xFF6FE07A)

@Composable
fun LolaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Amber,
            onPrimary = Ink,
            background = Ink,
            onBackground = Cream,
            surface = Ink,
            onSurface = Cream,
            surfaceVariant = Panel,
            onSurfaceVariant = Cream,
            secondaryContainer = Amber,
            onSecondaryContainer = Ink,
        ),
        content = content,
    )
}
