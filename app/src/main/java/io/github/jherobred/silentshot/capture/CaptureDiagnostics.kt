package io.github.jherobred.silentshot.capture

/**
 * Maps AccessibilityService screenshot error codes to concise user-facing descriptions.
 */
object CaptureErrorMapper {
    fun describe(errorCode: Int): String = when (errorCode) {
        1 -> "Internal screenshot error"
        2 -> "Accessibility screenshot permission missing"
        3 -> "Screenshot cooldown active, wait a moment"
        4 -> "Display unavailable for capture"
        5 -> "Window unavailable for capture"
        6 -> "Blocked by secure screen (FLAG_SECURE)"
        else -> "Screenshot failed (code $errorCode)"
    }
}
