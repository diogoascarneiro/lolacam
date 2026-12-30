package com.lolacam

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ZoomBoxTest {
    @get:Rule
    val rule = createComposeRule()

    private lateinit var picture: LayoutCoordinates
    private var startWidth = 0f
    private var wasHeld = false

    @Before
    fun showPicture() {
        rule.setContent {
            ZoomBox(Modifier.size(300.dp).testTag("box"), onHold = { if (it) wasHeld = true }) {
                Box(Modifier.fillMaxSize().onGloballyPositioned { picture = it })
            }
        }
        startWidth = pictureBounds().width
    }

    @Test
    fun spreadingTwoFingersZoomsIn() {
        touch { spread() }
        assertTrue("zoom was ${zoom()}", zoom() > 1.5f)
        assertFalse("a pinch must not count as holding", wasHeld)
    }

    @Test
    fun pinchingBackStopsAtFullPicture() {
        touch { spread() }
        touch { pinch(centerLeft, center - Offset(20f, 0f), centerRight, center + Offset(20f, 0f)) }
        assertEquals(1f, zoom(), 0.01f)
    }

    @Test
    fun doubleTapZoomsInAndOut() {
        touch { doubleClick() }
        assertTrue("zoom was ${zoom()}", zoom() > 2f)
        rule.mainClock.advanceTimeBy(1000)
        touch { doubleClick() }
        assertEquals(1f, zoom(), 0.01f)
    }

    @Test
    fun draggingMovesTheZoomedPictureButKeepsTheBoxFilled() {
        touch { doubleClick() }
        val before = pictureBounds()
        touch { swipeLeft() }
        touch { swipeLeft() }
        val after = pictureBounds()
        assertTrue("picture did not move", after.left < before.left)
        assertTrue("empty space on the right", after.right >= startWidth - 1f)
    }

    private fun touch(gesture: TouchInjectionScope.() -> Unit) {
        rule.onNodeWithTag("box").performTouchInput(gesture)
        rule.waitForIdle()
    }

    private fun TouchInjectionScope.spread() =
        pinch(center - Offset(40f, 0f), center - Offset(200f, 0f), center + Offset(40f, 0f), center + Offset(200f, 0f))

    private fun zoom() = pictureBounds().width / startWidth

    /** Unclipped, so the parts outside the box count too. */
    private fun pictureBounds(): Rect = rule.runOnIdle { picture.findRootCoordinates().localBoundingBoxOf(picture, clipBounds = false) }
}
