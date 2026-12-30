package com.lolacam

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntSize

private const val LAYER_SHORT_SIDE = 540
private const val LAYER_LONG_SIDE = 720
private const val GRAIN_REFERENCE_SIDE = 1400f

/**
 * The camera picture with the look on top, laid out and blended the way [Processor.render] will save it.
 * [camera] draws the live feed and [guides] sit above the effects without being saved.
 */
@Composable
fun LivePreview(
    look: EditParams,
    landscape: Boolean,
    grainPhase: Int,
    modifier: Modifier = Modifier,
    camera: @Composable () -> Unit,
    guides: @Composable BoxScope.() -> Unit,
) {
    val width = if (landscape) LAYER_LONG_SIDE else LAYER_SHORT_SIDE
    val height = if (landscape) LAYER_SHORT_SIDE else LAYER_LONG_SIDE
    val layout = Processor.frameLayout(width, height, look.frame)

    val leak = remember(width, look.leakStyle, look.leakStrength) { Processor.leakLayer(width, height, look).asImageBitmap() }
    val cover = remember(width, look.vignette, look.dust, look.dustSeed) { Processor.coverLayer(width, height, look).asImageBitmap() }
    val stamp = remember(width, look.stamp, look.stampFormat) { Processor.stampLayer(width, height, look).asImageBitmap() }
    val frame = remember(layout, look.frame, look.frameColor) { Processor.frameLayer(layout, look).asImageBitmap() }

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val unit = minOf(maxWidth / layout.width, maxHeight / layout.height)
        Box(Modifier.size(unit * layout.width, unit * layout.height)) {
            Box(
                Modifier
                    .offset(unit * layout.photoLeft, unit * layout.photoTop)
                    .size(unit * layout.photoWidth, unit * layout.photoHeight)
                    .clipToBounds(),
            ) {
                camera()
                // No graphics layer here: the blend modes have to mix with the camera pixels underneath.
                Canvas(Modifier.fillMaxSize()) {
                    drawLayer(leak, BlendMode.Screen)
                    drawLayer(cover)
                    if (look.grain > 0f) drawGrain(look.grain, grainPhase)
                    drawLayer(stamp)
                }
                guides()
            }
            Image(frame, contentDescription = null, contentScale = ContentScale.FillBounds, modifier = Modifier.fillMaxSize())
        }
    }
}

private fun DrawScope.drawLayer(bitmap: androidx.compose.ui.graphics.ImageBitmap, blendMode: BlendMode = BlendMode.SrcOver) {
    drawImage(bitmap, dstSize = IntSize(size.width.toInt(), size.height.toInt()), blendMode = blendMode)
}

private fun DrawScope.drawGrain(amount: Float, phase: Int) {
    val scale = maxOf(size.width, size.height) / GRAIN_REFERENCE_SIDE
    drawContext.canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, Processor.grainPaint(amount, scale, phase))
}
