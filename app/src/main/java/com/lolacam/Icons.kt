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
