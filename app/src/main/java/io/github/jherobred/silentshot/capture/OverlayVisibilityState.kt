package io.github.jherobred.silentshot.capture

/**
 * Visibility state controlling whether the floating shutter overlay should be shown.
 */
data class OverlayVisibilityState(
    val userEnabled: Boolean = true,
    val isKeyguardLocked: Boolean = false,
    val isCapturing: Boolean = false
) {
    val shouldShowOverlay: Boolean
        get() = userEnabled && !isKeyguardLocked && !isCapturing
}
