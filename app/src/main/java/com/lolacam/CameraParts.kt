package com.lolacam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** The three dots under Lola on the app icon. */
val InstantRed = Color(0xFFD4513B)
val InstantYellow = Color(0xFFE0A63A)
val InstantBlue = Color(0xFF2476C2)

private val InstantRedShade = Color(0xFFA93A27)
private val LeatherBase = Color(0xFF24565A)
private val LeatherPit = Color(0xFF1B474A)
private val LeatherGrain = Color(0xFF2E666A)

fun AppTheme.lastShotShape(): Shape = when (this) {
    AppTheme.Darkroom -> RoundedCornerShape(10.dp)
    AppTheme.Instant -> CircleShape
    AppTheme.FilmBox -> RoundedCornerShape(4.dp)
}

fun AppTheme.lastShotEdge(): Modifier = when (this) {
    AppTheme.Darkroom -> Modifier
    AppTheme.Instant -> Modifier.border(4.dp, InstantYellow, CircleShape).padding(4.dp)
    AppTheme.FilmBox -> Modifier.border(3.dp, onGround, RoundedCornerShape(5.dp)).padding(3.dp)
}

/** A red plastic button for photos. Video turns it cream with a red light, so the modes are easy to tell apart. */
@Composable
fun InstantShutter(mode: CaptureMode, isRecording: Boolean) {
    val isVideo = mode == CaptureMode.Video
    Box(Modifier.fillMaxSize().padding(5.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(if (isVideo) Track else InstantRedShade, CircleShape))
        Box(Modifier.fillMaxSize().padding(bottom = 4.dp).background(if (isVideo) PrintPaper else InstantRed, CircleShape))
        if (isVideo) {
            Box(Modifier.size(if (isRecording) 24.dp else 28.dp).background(InstantRed, if (isRecording) RoundedCornerShape(5.dp) else CircleShape))
        }
    }
}

/** How many shots are in the library, like the frame counter on a film camera. */
@Composable
fun ShotCounter(count: Int) {
    Text(
        "$count",
        color = Accent,
        fontFamily = BoxLettering,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        modifier = Modifier.background(Panel, RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 2.dp),
    )
}

/** Fine pebbled leather, drawn once as a small tile and repeated. */
fun Modifier.leather(): Modifier = drawWithCache {
    val side = 6.dp.toPx().roundToInt().coerceAtLeast(4)
    val tile = ImageBitmap(side, side)
    val radius = side * 0.17f
    CanvasDrawScope().draw(this, layoutDirection, Canvas(tile), Size(side.toFloat(), side.toFloat())) {
        drawRect(LeatherBase)
        drawCircle(LeatherPit, radius, Offset(side * 0.25f, side * 0.25f))
        drawCircle(LeatherGrain, radius, Offset(side * 0.75f, side * 0.75f))
    }
    val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    onDrawBehind { drawRect(brush) }
}
