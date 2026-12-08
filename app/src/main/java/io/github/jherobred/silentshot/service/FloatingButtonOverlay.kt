package io.github.jherobred.silentshot.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.ImageView
import io.github.jherobred.silentshot.R
import io.github.jherobred.silentshot.capture.IntPoint
import io.github.jherobred.silentshot.capture.OverlayPosition
import kotlin.math.roundToInt

/**
 * Manages the draggable, silent floating shutter button in an accessibility overlay window.
 */
class FloatingButtonOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val initialPosition: IntPoint?,
    private val onPositionCommitted: (IntPoint) -> Unit,
    private val onTap: () -> Unit,
) {
    private val buttonSizePx: Int = dpToPx(BUTTON_SIZE_DP)
    private val edgeMarginPx: Int = dpToPx(EDGE_MARGIN_DP)
    private val touchSlopPx: Int = ViewConfiguration.get(context).scaledTouchSlop
    private var anchorPosition: IntPoint = initialPosition ?: run {
        val bounds = windowManager.currentWindowMetrics.bounds
        OverlayPosition.defaultPosition(
            viewportWidth = bounds.width(),
            viewportHeight = bounds.height(),
            buttonWidth = buttonSizePx,
            buttonHeight = buttonSizePx,
            edgeMarginPx = edgeMarginPx,
        )
    }

    @SuppressLint("RtlHardcoded")
    private val params: WindowManager.LayoutParams = WindowManager.LayoutParams(
        buttonSizePx,
        buttonSizePx,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        fitInsetsTypes = 0
        val bounds = windowManager.currentWindowMetrics.bounds
        val start = OverlayPosition.clamp(
            x = anchorPosition.x,
            y = anchorPosition.y,
            viewportWidth = bounds.width(),
            viewportHeight = bounds.height(),
            buttonWidth = buttonSizePx,
            buttonHeight = buttonSizePx,
        )
        x = start.x
        y = start.y
    }

    private var overlayView: ShutterImageButton? = null
    private var isAttached: Boolean = false
    private var isVisible: Boolean = true

    fun attach() {
        if (isAttached) {
            return
        }
        val button = ShutterImageButton(context).apply {
            setBackgroundResource(R.drawable.floating_button_bg)
            setImageResource(R.drawable.ic_shutter_button)
            scaleType = ImageView.ScaleType.CENTER
            setPadding(0, 0, 0, 0)
            isFocusable = false
            isSoundEffectsEnabled = false
            isHapticFeedbackEnabled = false
            contentDescription = context.getString(R.string.shutter_button_content_description)
            visibility = if (isVisible) View.VISIBLE else View.INVISIBLE
            setOnClickListener { onTap() }
            setOnTouchListener(createDragOrTapTouchListener())
        }
        overlayView = button
        windowManager.addView(button, params)
        isAttached = true
    }

    fun detach() {
        val view = overlayView ?: return
        overlayView = null
        val wasAttached = isAttached
        isAttached = false
        view.setOnTouchListener(null)
        view.setOnClickListener(null)
        if (wasAttached) {
            try {
                windowManager.removeViewImmediate(view)
            } catch (_: IllegalArgumentException) {
                // Window token may already be removed by the system when accessibility is revoked.
            }
        }
    }

    fun setVisible(visible: Boolean) {
        isVisible = visible
        overlayView?.visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }

    fun clampToCurrentViewport() {
        val bounds = windowManager.currentWindowMetrics.bounds
        val clamped = OverlayPosition.clamp(
            x = anchorPosition.x,
            y = anchorPosition.y,
            viewportWidth = bounds.width(),
            viewportHeight = bounds.height(),
            buttonWidth = buttonSizePx,
            buttonHeight = buttonSizePx,
        )
        if (clamped.x != params.x || clamped.y != params.y) {
            params.x = clamped.x
            params.y = clamped.y
            val view = overlayView
            if (isAttached && view != null) {
                windowManager.updateViewLayout(view, params)
            }
        }
    }

    private fun createDragOrTapTouchListener(): View.OnTouchListener {
        return object : View.OnTouchListener {
            private var downRawX = 0f
            private var downRawY = 0f
            private var startWindowX = 0
            private var startWindowY = 0
            private var isDragging = false

            override fun onTouch(view: View, event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downRawX = event.rawX
                        downRawY = event.rawY
                        startWindowX = params.x
                        startWindowY = params.y
                        isDragging = false
                        return true
                    }

                    MotionEvent.ACTION_MOVE -> {
                        val dx = event.rawX - downRawX
                        val dy = event.rawY - downRawY
                        if (!isDragging && OverlayPosition.isDrag(dx, dy, touchSlopPx)) {
                            isDragging = true
                        }
                        if (isDragging) {
                            val bounds = windowManager.currentWindowMetrics.bounds
                            val clamped = OverlayPosition.clamp(
                                x = (startWindowX + dx).roundToInt(),
                                y = (startWindowY + dy).roundToInt(),
                                viewportWidth = bounds.width(),
                                viewportHeight = bounds.height(),
                                buttonWidth = buttonSizePx,
                                buttonHeight = buttonSizePx,
                            )
                            if (clamped.x != params.x || clamped.y != params.y) {
                                params.x = clamped.x
                                params.y = clamped.y
                                if (isAttached) {
                                    windowManager.updateViewLayout(view, params)
                                }
                            }
                        }
                        return true
                    }

                    MotionEvent.ACTION_UP -> {
                        if (isDragging) {
                            isDragging = false
                            val committed = IntPoint(params.x, params.y)
                            anchorPosition = committed
                            onPositionCommitted(committed)
                        } else {
                            view.performClick()
                        }
                        return true
                    }

                    MotionEvent.ACTION_CANCEL -> {
                        if (isDragging) {
                            isDragging = false
                            val committed = IntPoint(params.x, params.y)
                            anchorPosition = committed
                            onPositionCommitted(committed)
                        }
                        return true
                    }
                }
                return false
            }
        }
    }

    private fun dpToPx(dp: Float): Int {
        return (dp * context.resources.displayMetrics.density).roundToInt()
    }

    private class ShutterImageButton(context: Context) : ImageButton(context) {
        override fun performClick(): Boolean = super.performClick()
    }

    private companion object {
        const val BUTTON_SIZE_DP = 56f
        const val EDGE_MARGIN_DP = 16f
    }
}
