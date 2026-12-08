package io.github.jherobred.silentshot.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayPositionTest {

    @Test
    fun clampsOnRotationShrinkAndDegenerateViewport() {
        assertEquals(
            IntPoint(120, 240),
            OverlayPosition.clamp(
                x = 120,
                y = 240,
                viewportWidth = 1000,
                viewportHeight = 800,
                buttonWidth = 100,
                buttonHeight = 100
            )
        )

        assertEquals(
            IntPoint(0, 0),
            OverlayPosition.clamp(
                x = -45,
                y = -12,
                viewportWidth = 1000,
                viewportHeight = 800,
                buttonWidth = 100,
                buttonHeight = 100
            )
        )

        // Simulates rotation from wide landscape (x=2800) to narrower portrait (width=2032)
        assertEquals(
            IntPoint(1888, 1000),
            OverlayPosition.clamp(
                x = 2800,
                y = 1000,
                viewportWidth = 2032,
                viewportHeight = 3048,
                buttonWidth = 144,
                buttonHeight = 144
            )
        )

        // Degenerate viewport smaller than button must clamp to (0, 0) without throwing
        assertEquals(
            IntPoint(0, 0),
            OverlayPosition.clamp(
                x = 250,
                y = 180,
                viewportWidth = 80,
                viewportHeight = 60,
                buttonWidth = 144,
                buttonHeight = 144
            )
        )

        assertEquals(
            IntPoint(0, 0),
            OverlayPosition.clamp(
                x = 50,
                y = 50,
                viewportWidth = 0,
                viewportHeight = -20,
                buttonWidth = 144,
                buttonHeight = 144
            )
        )
    }

    @Test
    fun classifiesTapVsDragUsingTouchSlop() {
        assertFalse(OverlayPosition.isDrag(deltaX = 0f, deltaY = 0f, touchSlopPx = 8))
        assertFalse(OverlayPosition.isDrag(deltaX = 3f, deltaY = 4f, touchSlopPx = 8))
        // Exact boundary (6^2 + 8^2 == 10^2) is not strictly greater than touchSlop^2
        assertFalse(OverlayPosition.isDrag(deltaX = 6f, deltaY = 8f, touchSlopPx = 10))

        assertTrue(OverlayPosition.isDrag(deltaX = 6f, deltaY = 8.1f, touchSlopPx = 10))
        assertTrue(OverlayPosition.isDrag(deltaX = -9f, deltaY = 0f, touchSlopPx = 8))

        // Non-positive touchSlop: zero delta is not a drag, any movement is a drag
        assertFalse(OverlayPosition.isDrag(deltaX = 0f, deltaY = 0f, touchSlopPx = 0))
        assertTrue(OverlayPosition.isDrag(deltaX = 1f, deltaY = 0f, touchSlopPx = 0))
        assertFalse(OverlayPosition.isDrag(deltaX = 0f, deltaY = 0f, touchSlopPx = -10))
        assertTrue(OverlayPosition.isDrag(deltaX = 1f, deltaY = 0f, touchSlopPx = -10))
    }

    @Test
    fun placesDefaultPositionOnRightEdgeVerticallyCentered() {
        assertEquals(
            IntPoint(2872, 944),
            OverlayPosition.defaultPosition(
                viewportWidth = 3048,
                viewportHeight = 2032,
                buttonWidth = 144,
                buttonHeight = 144,
                edgeMarginPx = 32
            )
        )

        // When margin exceeds available horizontal space, position clamps safely to x = 0
        assertEquals(
            IntPoint(0, 128),
            OverlayPosition.defaultPosition(
                viewportWidth = 160,
                viewportHeight = 400,
                buttonWidth = 144,
                buttonHeight = 144,
                edgeMarginPx = 32
            )
        )

        // Degenerate viewport clamps cleanly to (0, 0)
        assertEquals(
            IntPoint(0, 0),
            OverlayPosition.defaultPosition(
                viewportWidth = 100,
                viewportHeight = 100,
                buttonWidth = 144,
                buttonHeight = 144,
                edgeMarginPx = 32
            )
        )
    }
}
