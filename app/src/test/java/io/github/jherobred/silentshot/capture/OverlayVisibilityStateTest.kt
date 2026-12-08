package io.github.jherobred.silentshot.capture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayVisibilityStateTest {

    @Test
    fun visibleOnlyWhenEnabledUnlockedAndIdle() {
        assertTrue(OverlayVisibilityState().shouldShowOverlay)
        assertTrue(
            OverlayVisibilityState(
                userEnabled = true,
                isKeyguardLocked = false,
                isCapturing = false
            ).shouldShowOverlay
        )

        assertFalse(
            OverlayVisibilityState(
                userEnabled = false,
                isKeyguardLocked = false,
                isCapturing = false
            ).shouldShowOverlay
        )
        assertFalse(
            OverlayVisibilityState(
                userEnabled = true,
                isKeyguardLocked = true,
                isCapturing = false
            ).shouldShowOverlay
        )
        assertFalse(
            OverlayVisibilityState(
                userEnabled = true,
                isKeyguardLocked = false,
                isCapturing = true
            ).shouldShowOverlay
        )
        assertFalse(
            OverlayVisibilityState(
                userEnabled = false,
                isKeyguardLocked = true,
                isCapturing = false
            ).shouldShowOverlay
        )
        assertFalse(
            OverlayVisibilityState(
                userEnabled = false,
                isKeyguardLocked = false,
                isCapturing = true
            ).shouldShowOverlay
        )
        assertFalse(
            OverlayVisibilityState(
                userEnabled = true,
                isKeyguardLocked = true,
                isCapturing = true
            ).shouldShowOverlay
        )
        assertFalse(
            OverlayVisibilityState(
                userEnabled = false,
                isKeyguardLocked = true,
                isCapturing = true
            ).shouldShowOverlay
        )
    }
}
