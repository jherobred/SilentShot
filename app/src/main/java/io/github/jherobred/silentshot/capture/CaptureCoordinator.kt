package io.github.jherobred.silentshot.capture

/**
 * Schedules compositor-settle delays and safety timeouts for [CaptureCoordinator].
 */
interface CaptureScheduler {
    fun scheduleAfterSettle(action: () -> Unit)
    fun scheduleTimeout(delayMs: Long, action: () -> Unit): () -> Unit
}

/**
 * State machine coordinating silent screenshot capture:
 * hides the overlay, waits for compositor settle, invokes capture,
 * and restores visibility on completion, timeout, or cancellation.
 */
class CaptureCoordinator(
    private val scheduler: CaptureScheduler,
    private val onVisibilityChanged: (Boolean) -> Unit,
    private val requestPlatformCapture: (onResult: (Result<Unit>) -> Boolean) -> Unit,
    private val onDiagnostic: (epochMillis: Long, errorMessage: String?) -> Unit,
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val timeoutMs: Long = 3_000L,
) {
    var visibilityState: OverlayVisibilityState = OverlayVisibilityState()
        private set

    private var activeCaptureToken: Long = 0L
    private var activeTimeoutCancel: (() -> Unit)? = null

    fun setUserEnabled(enabled: Boolean) {
        updateState { it.copy(userEnabled = enabled) }
    }

    fun setKeyguardLocked(locked: Boolean) {
        updateState { it.copy(isKeyguardLocked = locked) }
    }

    fun onTriggerPressed(): Boolean {
        if (!visibilityState.userEnabled || visibilityState.isKeyguardLocked || visibilityState.isCapturing) {
            return false
        }

        val token = ++activeCaptureToken
        updateState { it.copy(isCapturing = true) }

        val cancelTimeout = scheduler.scheduleTimeout(timeoutMs) {
            handleTimeout(token)
        }
        if (token == activeCaptureToken && visibilityState.isCapturing) {
            activeTimeoutCancel = cancelTimeout
        } else {
            cancelTimeout()
            return true
        }

        scheduler.scheduleAfterSettle {
            handleAfterSettle(token)
        }
        return true
    }

    fun cancel() {
        activeCaptureToken++
        clearActiveTimeout()
        if (visibilityState.isCapturing) {
            updateState { it.copy(isCapturing = false) }
        }
    }

    private fun handleAfterSettle(token: Long) {
        if (token != activeCaptureToken || !visibilityState.isCapturing) {
            return
        }
        requestPlatformCapture { result ->
            handleCaptureResult(token, result)
        }
    }

    private fun handleCaptureResult(token: Long, result: Result<Unit>): Boolean {
        if (token != activeCaptureToken || !visibilityState.isCapturing) {
            return false
        }
        activeCaptureToken++
        clearActiveTimeout()
        updateState { it.copy(isCapturing = false) }
        val errorMessage = if (result.isFailure) {
            result.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName } ?: "Screenshot failed"
        } else {
            null
        }
        onDiagnostic(clockMillis(), errorMessage)
        return true
    }

    private fun handleTimeout(token: Long) {
        if (token != activeCaptureToken || !visibilityState.isCapturing) {
            return
        }
        activeCaptureToken++
        activeTimeoutCancel = null
        updateState { it.copy(isCapturing = false) }
        onDiagnostic(clockMillis(), TIMEOUT_MESSAGE)
    }

    private fun clearActiveTimeout() {
        val cancel = activeTimeoutCancel
        activeTimeoutCancel = null
        cancel?.invoke()
    }

    private inline fun updateState(transform: (OverlayVisibilityState) -> OverlayVisibilityState) {
        val previouslyVisible = visibilityState.shouldShowOverlay
        val nextState = transform(visibilityState)
        visibilityState = nextState
        if (nextState.shouldShowOverlay != previouslyVisible) {
            onVisibilityChanged(nextState.shouldShowOverlay)
        }
    }

    private companion object {
        const val TIMEOUT_MESSAGE = "Screenshot timed out"
    }
}
