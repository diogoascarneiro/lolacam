package com.lolacam

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.toSize

private const val MAX_ZOOM = 8f
private const val DOUBLE_TAP_ZOOM = 2.5f

/**
 * Pinch to zoom, drag to move, double tap to zoom in or back out. Starts over when [resetKey] changes.
 * [onHold] hears true while a finger rests on the picture.
 */
@Composable
fun ZoomBox(modifier: Modifier = Modifier, resetKey: Any? = Unit, onHold: (Boolean) -> Unit = {}, content: @Composable () -> Unit) {
    var zoom by remember(resetKey) { mutableFloatStateOf(1f) }
    var shift by remember(resetKey) { mutableStateOf(Offset.Zero) }
    val hold by rememberUpdatedState(onHold)

    /** Zooms around [focus], so the spot under the fingers stays under them. */
    fun PointerInputScope.moveTo(target: Float, focus: Offset, drag: Offset = Offset.Zero) {
        val area = size.toSize()
        val fromCenter = focus - area.toRect().center
        val newZoom = target.coerceIn(1f, MAX_ZOOM)
        val moved = (shift - fromCenter) * (newZoom / zoom) + fromCenter + drag
        val limitX = area.width * (newZoom - 1f) / 2f
        val limitY = area.height * (newZoom - 1f) / 2f
        zoom = newZoom
        shift = Offset(moved.x.coerceIn(-limitX, limitX), moved.y.coerceIn(-limitY, limitY))
    }

    Box(
        modifier
            .clipToBounds()
            .pointerInput(resetKey) { detectTransformGestures { focus, drag, change, _ -> moveTo(zoom * change, focus, drag) } }
            .pointerInput(resetKey) {
                detectTapGestures(
                    onDoubleTap = { moveTo(if (zoom > 1f) 1f else DOUBLE_TAP_ZOOM, it) },
                    onLongPress = { hold(true) },
                    onPress = {
                        tryAwaitRelease()
                        hold(false)
                    },
                )
            },
    ) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                translationX = shift.x
                translationY = shift.y
            },
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}
