package io.github.jherobred.silentshot.capture

/**
 * Integer screen coordinate in pixels for floating overlay positioning.
 */
data class IntPoint(val x: Int, val y: Int)

/**
 * Pure geometry helpers for placing, clamping, and classifying drags on the shutter overlay.
 */
object OverlayPosition {
    fun defaultPosition(
        viewportWidth: Int,
        viewportHeight: Int,
        buttonWidth: Int,
        buttonHeight: Int,
        edgeMarginPx: Int
    ): IntPoint {
        val desiredX = viewportWidth - buttonWidth - edgeMarginPx
        val desiredY = (viewportHeight - buttonHeight) / 2
        return clamp(
            x = desiredX,
            y = desiredY,
            viewportWidth = viewportWidth,
            viewportHeight = viewportHeight,
            buttonWidth = buttonWidth,
            buttonHeight = buttonHeight
        )
    }

    fun clamp(
        x: Int,
        y: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        buttonWidth: Int,
        buttonHeight: Int
    ): IntPoint {
        val maxX = maxOf(0, viewportWidth - buttonWidth)
        val maxY = maxOf(0, viewportHeight - buttonHeight)
        return IntPoint(
            x = x.coerceIn(0, maxX),
            y = y.coerceIn(0, maxY)
        )
    }

    fun isDrag(deltaX: Float, deltaY: Float, touchSlopPx: Int): Boolean {
        val slop = touchSlopPx.coerceAtLeast(0).toDouble()
        val distanceSq = deltaX.toDouble() * deltaX + deltaY.toDouble() * deltaY
        return distanceSq > slop * slop
    }
}
