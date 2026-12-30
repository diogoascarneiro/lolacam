package com.lolacam

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The app's line icons, on a 24 x 24 grid. */
object LolaIcons {
    val Flash = lineIcon("M13 3 5 14h6l-1 7 8-11h-6z")
    val Timer = lineIcon(circle(12f, 13f, 8f) + "M12 9v4l2.5 2M9.5 2.5h5")
    val Grid = lineIcon("M4 4h16v16h-16zM9.3 4v16M14.7 4v16M4 9.3h16M4 14.7h16")
    val Level = lineIcon("M3 12h4M17 12h4" + circle(12f, 12f, 4f))
    val Settings = lineIcon("M4 7h9.4M18.600 7h1.400M4 17h1.400M10.600 17h9.400" + circle(16f, 7f, 2.6f) + circle(8f, 17f, 2.6f))
    val Flip = lineIcon("M4 11a8 8 0 0 1 14-4l2 2M20 13a8 8 0 0 1-14 4l-2-2M20 4v5h-5M4 20v-5h5")
    val Back = lineIcon("M14 5l-7 7 7 7")
    val Up = lineIcon("M6 15l6-6 6 6")
    val Check = lineIcon("M5 12.500l4.500 4.500L19 7.500")
    val Add = lineIcon("M12 5v14M5 12h14")
    val Edit = lineIcon("M4 20l1-4.500L16 4.500l3.500 3.500L8.500 19zM13.500 7l3.500 3.500")
    val Share = lineIcon("M12 15V4M8 7.500L12 3.500l4 4M5 12v8h14v-8")
    val Delete = lineIcon("M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13M10 11v5M14 11v5")
    val Rotate = lineIcon("M19 12a7 7 0 1 1-2.500-5.400L19 9M19 4v5h-5")
    val Vignette = lineIcon("M4 4h16v16h-16z" + circle(12f, 12f, 5.5f))
    val Dust = lineIcon("M5 18c3-1 3-5 6-6M15 5l1 6" + circle(6f, 7f, 0.8f) + circle(18f, 17f, 0.8f) + circle(13f, 18f, 0.8f))
    val Leak = lineIcon(circle(5f, 12f, 3f) + "M11 12h9M10 7.500l7-4M10 16.500l7 4")
    val Frame = lineIcon("M4 3h16v18h-16zM7 6h10v9h-10z")
    val Date = lineIcon("M4 5h16v15h-16zM4 10h16M8 3v4M16 3v4")
    val Film = lineIcon("M4 6h10v14h-10zM7 6V3.500h4V6M14 9h6v9h-6")
    val Effects = lineIcon("M12 4v6M12 14v6M4 12h6M14 12h6")
    val Crop = lineIcon("M7 3v14h14M3 7h14v14")
    val Bookmark = lineIcon("M7 4h10v16l-5-4-5 4z")
    val Sun = lineIcon(circle(12f, 12f, 4f) + "M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.4 1.4M17 17l1.4 1.4M5.6 18.4l1.4-1.4M17 7l1.4-1.4")
    val Burn = lineIcon("M12 3c1 4 6 6 6 11a6 6 0 0 1-12 0c0-2 1-3.500 2-4.500 0 2 1 3 2 3C10 9 10 6 12 3z")
    val Halation = lineIcon(circle(12f, 12f, 3f) + circle(12f, 12f, 8.5f))
    val Glow = lineIcon("M4 9c2-2 4-2 6 0s4 2 6 0 3-2 4-1M4 14c2-2 4-2 6 0s4 2 6 0 3-2 4-1M4 19c2-2 4-2 6 0s4 2 6 0 3-2 4-1")
    val Party = lineIcon("M4 20l4-11 7 7zM14 4v3M20 10h-3M18.500 5.500l-2.500 2.500")
    val Sparkle = lineIcon("M12 3c.6 5 3.500 8.400 8.500 9-5 .6-7.900 4-8.500 9-.6-5-3.500-8.400-8.500-9 5-.6 7.900-4 8.500-9z")
    val Lens = lineIcon(circle(12f, 12f, 8.5f) + "M8 12a4 4 0 0 1 4-4")
    val Era = lineIcon("M3 6h18v12h-18z" + circle(8.5f, 12f, 2f) + circle(15.5f, 12f, 2f))
    val Surprise = lineIcon("M4 4h16v16h-16z" + circle(8.5f, 8.5f, 0.8f) + circle(15.5f, 15.5f, 0.8f) + circle(12f, 12f, 0.8f))
    val Pair = lineIcon("M3 5h11v11h-11zM10 16v3h11v-11h-7")
    val Adjust = lineIcon(circle(12f, 12f, 8.5f) + "M12 3.500v17M12 8h6.500M12 12h8.500M12 16h6.500")
    val Grain = solidIcon(
        circle(6f, 7f, 1.4f) + circle(12f, 5f, 1f) + circle(17f, 8f, 1.5f) + circle(9f, 12f, 1.5f) +
            circle(15f, 13f, 1f) + circle(6f, 17f, 1f) + circle(12f, 18f, 1.5f) + circle(18f, 17.5f, 1.2f),
    )
}

private fun circle(cx: Float, cy: Float, r: Float) = "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"

private fun builder() = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)

private fun lineIcon(path: String): ImageVector = builder().addPath(
    pathData = addPathNodes(path),
    stroke = SolidColor(Color.White),
    strokeLineWidth = 1.7f,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
).build()

private fun solidIcon(path: String): ImageVector = builder().addPath(addPathNodes(path), fill = SolidColor(Color.White)).build()
