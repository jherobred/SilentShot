package io.github.jherobred.silentshot.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureCoordinatorTest {

    private class FakeCaptureScheduler : CaptureScheduler {
        data class ScheduledTimeout(
            val delayMs: Long,
            val action: () -> Unit,
            var cancelled: Boolean = false
        )

        val settleActions = mutableListOf<() -> Unit>()
        val timeouts = mutableListOf<ScheduledTimeout>()

        override fun scheduleAfterSettle(action: () -> Unit) {
            settleActions.add(action)
        }

        override fun scheduleTimeout(delayMs: Long, action: () -> Unit): () -> Unit {
            val timeout = ScheduledTimeout(delayMs = delayMs, action = action)
            timeouts.add(timeout)
            return { timeout.cancelled = true }
        }

        fun runNextSettle() {
            require(settleActions.isNotEmpty()) { "No pending settle action" }
            settleActions.removeAt(0).invoke()
        }

        fun runLatestTimeout() {
            require(timeouts.isNotEmpty()) { "No scheduled timeout" }
            val latest = timeouts.last()
            if (!latest.cancelled) {
                latest.action()
            }
        }
    }

    @Test
    fun hidesOverlayWaitsForSettleCapturesAndRestoresImmediately() {
        val scheduler = FakeCaptureScheduler()
        val visibilityEvents = mutableListOf<Boolean>()
        val diagnostics = mutableListOf<Pair<Long, String?>>()
        var platformCaptureCount = 0
        var pendingCallback: ((Result<Unit>) -> Boolean)? = null
        var now = 1_000L

        val coordinator = CaptureCoordinator(
            scheduler = scheduler,
            onVisibilityChanged = { visibilityEvents.add(it) },
            requestPlatformCapture = { onResult ->
                platformCaptureCount++
                pendingCallback = onResult
            },
            onDiagnostic = { epochMillis, error -> diagnostics.add(epochMillis to error) },
            clockMillis = { now }
        )

        assertEquals(
            OverlayVisibilityState(userEnabled = true, isKeyguardLocked = false, isCapturing = false),
            coordinator.visibilityState
        )
        assertTrue(coordinator.visibilityState.shouldShowOverlay)

        assertTrue(coordinator.onTriggerPressed())

        assertTrue(coordinator.visibilityState.isCapturing)
        assertFalse(coordinator.visibilityState.shouldShowOverlay)
        assertEquals(listOf(false), visibilityEvents)
        assertEquals(0, platformCaptureCount)
        assertEquals(1, scheduler.settleActions.size)
        assertEquals(1, scheduler.timeouts.size)
        assertEquals(3_000L, scheduler.timeouts.single().delayMs)
        assertFalse(scheduler.timeouts.single().cancelled)

        scheduler.runNextSettle()
        assertEquals(1, platformCaptureCount)
        assertTrue(coordinator.visibilityState.isCapturing)

        now = 1_250L
        assertTrue(pendingCallback!!.invoke(Result.success(Unit)))

        assertFalse(coordinator.visibilityState.isCapturing)
        assertTrue(coordinator.visibilityState.shouldShowOverlay)
        assertEquals(listOf(false, true), visibilityEvents)
        assertTrue(scheduler.timeouts.single().cancelled)
        assertEquals(listOf(1_250L to null), diagnostics)
    }

    @Test
    fun restoresOverlayOnFailureAndRecordsDiagnostic() {
        val scheduler = FakeCaptureScheduler()
        val visibilityEvents = mutableListOf<Boolean>()
        val diagnostics = mutableListOf<Pair<Long, String?>>()
        var pendingCallback: ((Result<Unit>) -> Boolean)? = null
        val now = 2_500L

        val coordinator = CaptureCoordinator(
            scheduler = scheduler,
            onVisibilityChanged = { visibilityEvents.add(it) },
            requestPlatformCapture = { onResult -> pendingCallback = onResult },
            onDiagnostic = { epochMillis, error -> diagnostics.add(epochMillis to error) },
            clockMillis = { now }
        )

        assertTrue(coordinator.onTriggerPressed())
        scheduler.runNextSettle()

        assertTrue(pendingCallback!!.invoke(Result.failure(IllegalStateException("Accessibility capture failed"))))

        assertFalse(coordinator.visibilityState.isCapturing)
        assertTrue(coordinator.visibilityState.shouldShowOverlay)
        assertEquals(listOf(false, true), visibilityEvents)
        assertTrue(scheduler.timeouts.single().cancelled)
        assertEquals(listOf(2_500L to "Accessibility capture failed"), diagnostics)
    }

    @Test
    fun ignoresConcurrentAndLockedTaps() {
        val scheduler = FakeCaptureScheduler()
        val visibilityEvents = mutableListOf<Boolean>()
        val diagnostics = mutableListOf<Pair<Long, String?>>()
        var platformCaptureCount = 0
        var pendingCallback: ((Result<Unit>) -> Boolean)? = null

        val coordinator = CaptureCoordinator(
            scheduler = scheduler,
            onVisibilityChanged = { visibilityEvents.add(it) },
            requestPlatformCapture = { onResult ->
                platformCaptureCount++
                pendingCallback = onResult
            },
            onDiagnostic = { epochMillis, error -> diagnostics.add(epochMillis to error) }
        )

        coordinator.setUserEnabled(false)
        assertEquals(listOf(false), visibilityEvents)
        assertFalse(coordinator.onTriggerPressed())
        assertEquals(0, scheduler.settleActions.size)

        coordinator.setUserEnabled(false)
        assertEquals(listOf(false), visibilityEvents)

        coordinator.setUserEnabled(true)
        assertEquals(listOf(false, true), visibilityEvents)

        coordinator.setKeyguardLocked(true)
        assertEquals(listOf(false, true, false), visibilityEvents)
        assertFalse(coordinator.onTriggerPressed())
        assertEquals(0, scheduler.settleActions.size)

        coordinator.setKeyguardLocked(false)
        assertEquals(listOf(false, true, false, true), visibilityEvents)

        assertTrue(coordinator.onTriggerPressed())
        assertFalse(coordinator.onTriggerPressed())
        assertEquals(1, scheduler.settleActions.size)
        assertEquals(1, scheduler.timeouts.size)

        scheduler.runNextSettle()
        assertFalse(coordinator.onTriggerPressed())
        assertEquals(1, platformCaptureCount)

        assertTrue(pendingCallback!!.invoke(Result.success(Unit)))
        assertEquals(listOf(false, true, false, true, false, true), visibilityEvents)
        assertEquals(1, diagnostics.size)
        assertNull(diagnostics.single().second)
    }

    @Test
    fun screenLockMidCaptureKeepsOverlayHiddenUntilUnlock() {
        val scheduler = FakeCaptureScheduler()
        val visibilityEvents = mutableListOf<Boolean>()
        val diagnostics = mutableListOf<Pair<Long, String?>>()
        var pendingCallback: ((Result<Unit>) -> Boolean)? = null

        val coordinator = CaptureCoordinator(
            scheduler = scheduler,
            onVisibilityChanged = { visibilityEvents.add(it) },
            requestPlatformCapture = { onResult -> pendingCallback = onResult },
            onDiagnostic = { epochMillis, error -> diagnostics.add(epochMillis to error) },
            clockMillis = { 3_000L }
        )

        assertTrue(coordinator.onTriggerPressed())
        assertEquals(listOf(false), visibilityEvents)

        scheduler.runNextSettle()
        coordinator.setKeyguardLocked(true)
        assertEquals(listOf(false), visibilityEvents)

        assertTrue(pendingCallback!!.invoke(Result.success(Unit)))
        assertFalse(coordinator.visibilityState.isCapturing)
        assertTrue(coordinator.visibilityState.isKeyguardLocked)
        assertFalse(coordinator.visibilityState.shouldShowOverlay)
        assertEquals(listOf(false), visibilityEvents)
        assertEquals(listOf(3_000L to null), diagnostics)

        coordinator.setKeyguardLocked(false)
        assertTrue(coordinator.visibilityState.shouldShowOverlay)
        assertEquals(listOf(false, true), visibilityEvents)
    }

    @Test
    fun timeoutRestoresVisibilityAndIgnoresLateCallback() {
        val scheduler = FakeCaptureScheduler()
        val visibilityEvents = mutableListOf<Boolean>()
        val diagnostics = mutableListOf<Pair<Long, String?>>()
        var pendingCallback: ((Result<Unit>) -> Boolean)? = null
        var now = 4_000L

        val coordinator = CaptureCoordinator(
            scheduler = scheduler,
            onVisibilityChanged = { visibilityEvents.add(it) },
            requestPlatformCapture = { onResult -> pendingCallback = onResult },
            onDiagnostic = { epochMillis, error -> diagnostics.add(epochMillis to error) },
            clockMillis = { now }
        )

        assertTrue(coordinator.onTriggerPressed())
        scheduler.runNextSettle()

        now = 7_000L
        scheduler.runLatestTimeout()

        assertFalse(coordinator.visibilityState.isCapturing)
        assertTrue(coordinator.visibilityState.shouldShowOverlay)
        assertEquals(listOf(false, true), visibilityEvents)
        assertEquals(listOf(7_000L to "Screenshot timed out"), diagnostics)

        now = 8_000L
        assertFalse(pendingCallback!!.invoke(Result.success(Unit)))
        assertEquals(listOf(false, true), visibilityEvents)
        assertEquals(listOf(7_000L to "Screenshot timed out"), diagnostics)
    }

    @Test
    fun cancelStopsInFlightCaptureAndIgnoresLateCallbacks() {
        val scheduler = FakeCaptureScheduler()
        val visibilityEvents = mutableListOf<Boolean>()
        val diagnostics = mutableListOf<Pair<Long, String?>>()
        var platformCaptureCount = 0
        var pendingCallback: ((Result<Unit>) -> Boolean)? = null

        val coordinator = CaptureCoordinator(
            scheduler = scheduler,
            onVisibilityChanged = { visibilityEvents.add(it) },
            requestPlatformCapture = { onResult ->
                platformCaptureCount++
                pendingCallback = onResult
            },
            onDiagnostic = { epochMillis, error -> diagnostics.add(epochMillis to error) }
        )

        // Cancel before settle runs: settle action should become a no-op and timeout is cancelled.
        assertTrue(coordinator.onTriggerPressed())
        assertEquals(listOf(false), visibilityEvents)

        coordinator.cancel()
        assertFalse(coordinator.visibilityState.isCapturing)
        assertTrue(coordinator.visibilityState.shouldShowOverlay)
        assertEquals(listOf(false, true), visibilityEvents)
        assertTrue(scheduler.timeouts.single().cancelled)
        assertTrue(diagnostics.isEmpty())

        scheduler.runNextSettle()
        assertEquals(0, platformCaptureCount)

        // Cancel after platform capture was requested: late callback must be ignored.
        assertTrue(coordinator.onTriggerPressed())
        assertEquals(listOf(false, true, false), visibilityEvents)
        scheduler.runNextSettle()
        assertEquals(1, platformCaptureCount)

        coordinator.cancel()
        assertFalse(coordinator.visibilityState.isCapturing)
        assertTrue(coordinator.visibilityState.shouldShowOverlay)
        assertEquals(listOf(false, true, false, true), visibilityEvents)
        assertTrue(scheduler.timeouts.last().cancelled)
        assertTrue(diagnostics.isEmpty())

        assertFalse(pendingCallback!!.invoke(Result.failure(RuntimeException("late error"))))
        assertEquals(listOf(false, true, false, true), visibilityEvents)
        assertTrue(diagnostics.isEmpty())
    }

    @Test
    fun emitsExceptionSimpleClassNameWhenFailureMessageIsNull() {
        val scheduler = FakeCaptureScheduler()
        val diagnostics = mutableListOf<Pair<Long, String?>>()
        var pendingCallback: ((Result<Unit>) -> Boolean)? = null

        val coordinator = CaptureCoordinator(
            scheduler = scheduler,
            onVisibilityChanged = {},
            requestPlatformCapture = { onResult -> pendingCallback = onResult },
            onDiagnostic = { epochMillis, error -> diagnostics.add(epochMillis to error) },
            clockMillis = { 9_000L }
        )

        assertTrue(coordinator.onTriggerPressed())
        scheduler.runNextSettle()

        assertTrue(pendingCallback!!.invoke(Result.failure(IllegalStateException())))
        assertFalse(coordinator.visibilityState.isCapturing)
        assertEquals(listOf(9_000L to "IllegalStateException"), diagnostics)
    }

    @Test
    fun reentrantCancelInvokesTimeoutCancellationOnlyOnce() {
        var cancelCalls = 0
        lateinit var coordinator: CaptureCoordinator
        val reentrantScheduler = object : CaptureScheduler {
            override fun scheduleAfterSettle(action: () -> Unit) = Unit

            override fun scheduleTimeout(delayMs: Long, action: () -> Unit): () -> Unit = {
                cancelCalls++
                coordinator.cancel()
            }
        }

        coordinator = CaptureCoordinator(
            scheduler = reentrantScheduler,
            onVisibilityChanged = {},
            requestPlatformCapture = {},
            onDiagnostic = { _, _ -> }
        )

        assertTrue(coordinator.onTriggerPressed())
        coordinator.cancel()
        assertEquals(1, cancelCalls)
        assertFalse(coordinator.visibilityState.isCapturing)
    }
}
