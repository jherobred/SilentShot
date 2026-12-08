package io.github.jherobred.silentshot.service

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Choreographer
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import io.github.jherobred.silentshot.capture.CaptureCoordinator
import io.github.jherobred.silentshot.capture.CaptureErrorMapper
import io.github.jherobred.silentshot.capture.CaptureScheduler
import io.github.jherobred.silentshot.capture.MediaStoreScreenshotSaver
import io.github.jherobred.silentshot.data.AppStateStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Accessibility service hosting the floating shutter button and capturing displays via takeScreenshot.
 */
class SilentShotAccessibilityService : AccessibilityService() {

    private var overlay: FloatingButtonOverlay? = null
    private var coordinator: CaptureCoordinator? = null
    private var scheduler: MainThreadCaptureScheduler? = null
    private var serviceScope: CoroutineScope? = null
    private var screenStateReceiver: BroadcastReceiver? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        tearDown(markDisconnected = false)

        val appContext = applicationContext
        AppStateStore.init(appContext)
        AppStateStore.setServiceConnected(true)

        val windowManager = getSystemService(WindowManager::class.java)
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        val powerManager = getSystemService(PowerManager::class.java)
        val saver = MediaStoreScreenshotSaver(appContext)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        serviceScope = scope

        val mainScheduler = MainThreadCaptureScheduler(Handler(Looper.getMainLooper()))
        scheduler = mainScheduler

        val floatingOverlay = FloatingButtonOverlay(
            context = this,
            windowManager = windowManager,
            initialPosition = AppStateStore.loadOverlayPosition(appContext),
            onPositionCommitted = { point ->
                AppStateStore.saveOverlayPosition(appContext, point)
            },
            onTap = {
                coordinator?.onTriggerPressed()
            },
        )
        overlay = floatingOverlay

        val captureCoordinator = CaptureCoordinator(
            scheduler = mainScheduler,
            onVisibilityChanged = { visible ->
                floatingOverlay.setVisible(visible)
            },
            requestPlatformCapture = { onResult ->
                performDefaultDisplayCapture(saver, onResult)
            },
            onDiagnostic = { epochMillis, errorMessage ->
                if (errorMessage != null) {
                    AppStateStore.recordCaptureResult(appContext, epochMillis, errorMessage)
                }
            },
        )
        coordinator = captureCoordinator

        captureCoordinator.setUserEnabled(AppStateStore.state.value.floatingButtonEnabled)
        captureCoordinator.setKeyguardLocked(
            keyguardManager.isKeyguardLocked || !powerManager.isInteractive
        )
        floatingOverlay.setVisible(captureCoordinator.visibilityState.shouldShowOverlay)
        floatingOverlay.attach()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val activeCoordinator = coordinator ?: return
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> activeCoordinator.setKeyguardLocked(true)
                    Intent.ACTION_USER_PRESENT -> activeCoordinator.setKeyguardLocked(false)
                    Intent.ACTION_SCREEN_ON -> {
                        activeCoordinator.setKeyguardLocked(keyguardManager.isKeyguardLocked)
                    }
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        screenStateReceiver = receiver

        scope.launch {
            AppStateStore.state
                .map { it.floatingButtonEnabled }
                .distinctUntilChanged()
                .collect { enabled ->
                    captureCoordinator.setUserEnabled(enabled)
                }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Window content inspection is disabled; nothing to handle.
    }

    override fun onInterrupt() {
        // No spoken or haptic feedback channels are used.
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlay?.clampToCurrentViewport()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        tearDown(markDisconnected = true)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        tearDown(markDisconnected = true)
        super.onDestroy()
    }

    private fun performDefaultDisplayCapture(
        saver: MediaStoreScreenshotSaver,
        onResult: (Result<Unit>) -> Boolean,
    ) {
        try {
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(result: ScreenshotResult) {
                        val accepted = onResult(Result.success(Unit))
                        if (!accepted) {
                            result.hardwareBuffer.close()
                            return
                        }
                        val activeScope = serviceScope
                        if (activeScope == null || !activeScope.isActive) {
                            result.hardwareBuffer.close()
                            return
                        }
                        activeScope.launch {
                            val saveRes = saver.save(result.hardwareBuffer, result.colorSpace)
                            saveRes.onSuccess {
                                AppStateStore.recordCaptureResult(
                                    applicationContext,
                                    System.currentTimeMillis(),
                                    null,
                                )
                            }
                            saveRes.onFailure { err ->
                                AppStateStore.recordCaptureResult(
                                    applicationContext,
                                    System.currentTimeMillis(),
                                    err.message ?: "Failed to save screenshot",
                                )
                            }
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        onResult(
                            Result.failure(
                                IllegalStateException(CaptureErrorMapper.describe(errorCode))
                            )
                        )
                    }
                },
            )
        } catch (t: Throwable) {
            onResult(Result.failure(t))
        }
    }

    private fun tearDown(markDisconnected: Boolean) {
        coordinator?.cancel()
        coordinator = null

        scheduler?.dispose()
        scheduler = null

        serviceScope?.cancel()
        serviceScope = null

        screenStateReceiver?.let { receiver ->
            runCatching { unregisterReceiver(receiver) }
        }
        screenStateReceiver = null

        overlay?.detach()
        overlay = null

        if (markDisconnected) {
            AppStateStore.setServiceConnected(false)
        }
    }

    private class MainThreadCaptureScheduler(
        private val handler: Handler,
    ) : CaptureScheduler {
        private val choreographer: Choreographer = Choreographer.getInstance()
        private val pendingFrameCallbacks = mutableSetOf<Choreographer.FrameCallback>()
        private var disposed = false

        override fun scheduleAfterSettle(action: () -> Unit) {
            if (disposed) {
                return
            }
            val startUptimeMs = SystemClock.uptimeMillis()
            postFrame {
                if (disposed) {
                    return@postFrame
                }
                postFrame {
                    if (disposed) {
                        return@postFrame
                    }
                    val elapsedMs = SystemClock.uptimeMillis() - startUptimeMs
                    val remainingMs = MIN_SETTLE_MS - elapsedMs
                    if (remainingMs <= 0L) {
                        action()
                    } else {
                        handler.postDelayed(
                            {
                                if (!disposed) {
                                    action()
                                }
                            },
                            remainingMs,
                        )
                    }
                }
            }
        }

        override fun scheduleTimeout(delayMs: Long, action: () -> Unit): () -> Unit {
            if (disposed) {
                return {}
            }
            val runnable = Runnable {
                if (!disposed) {
                    action()
                }
            }
            handler.postDelayed(runnable, delayMs)
            return { handler.removeCallbacks(runnable) }
        }

        fun dispose() {
            disposed = true
            pendingFrameCallbacks.forEach { choreographer.removeFrameCallback(it) }
            pendingFrameCallbacks.clear()
            handler.removeCallbacksAndMessages(null)
        }

        private fun postFrame(onFrame: () -> Unit) {
            lateinit var callback: Choreographer.FrameCallback
            callback = Choreographer.FrameCallback {
                pendingFrameCallbacks.remove(callback)
                onFrame()
            }
            pendingFrameCallbacks.add(callback)
            choreographer.postFrameCallback(callback)
        }

        private companion object {
            const val MIN_SETTLE_MS = 50L
        }
    }
}
