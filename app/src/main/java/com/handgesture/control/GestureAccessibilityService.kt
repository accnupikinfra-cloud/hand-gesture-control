package com.handgesture.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs
import kotlin.math.min

/**
 * Performs the actions on the phone: finger swipes, two-finger pinch, and system
 * buttons (Back, Home, Recents, Lock). It never reads screen content.
 */
class GestureAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: GestureAccessibilityService? = null

        private const val PAN_GAIN = 2.0f
    }

    private val main = Handler(Looper.getMainLooper())

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    private fun screenSize(): Pair<Int, Int> {
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val m = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(m)
        return m.widthPixels to m.heightPixels
    }

    private fun dispatch(vararg strokes: GestureDescription.StrokeDescription) {
        try {
            val b = GestureDescription.Builder()
            strokes.forEach { b.addStroke(it) }
            dispatchGesture(b.build(), null, null)
        } catch (_: Exception) {
        }
    }

    /** Finger swipe through the middle of the screen. dirX/dirY = finger direction. */
    fun swipe(dirX: Int, dirY: Int) {
        main.post {
            val (w, h) = screenSize()
            val cx = w / 2f
            val cy = h / 2f
            val lenX = w * 0.6f
            val lenY = h * 0.4f
            val p = Path().apply {
                moveTo(cx - dirX * lenX / 2, cy - dirY * lenY / 2)
                lineTo(cx + dirX * lenX / 2, cy + dirY * lenY / 2)
            }
            dispatch(GestureDescription.StrokeDescription(p, 0, 180))
        }
    }

    /** Two-finger pinch at the screen centre. */
    fun zoom(zoomIn: Boolean) {
        main.post {
            val (w, h) = screenSize()
            val cx = w / 2f
            val cy = h / 2f
            val near = min(w, h) * 0.06f
            val far = min(w, h) * 0.28f
            val from = if (zoomIn) near else far
            val to = if (zoomIn) far else near
            val left = Path().apply {
                moveTo(cx - from, cy)
                lineTo(cx - to, cy)
            }
            val right = Path().apply {
                moveTo(cx + from, cy)
                lineTo(cx + to, cy)
            }
            dispatch(
                GestureDescription.StrokeDescription(left, 0, 260),
                GestureDescription.StrokeDescription(right, 0, 260)
            )
        }
    }

    /** Slow one-finger drag (moves a zoomed picture). dxFrac/dyFrac = hand movement in the camera frame. */
    fun pan(dxFrac: Float, dyFrac: Float) {
        main.post {
            val (w, h) = screenSize()
            val dx = (dxFrac * w * PAN_GAIN).coerceIn(-w * 0.4f, w * 0.4f)
            val dy = (dyFrac * h * PAN_GAIN).coerceIn(-h * 0.4f, h * 0.4f)
            if (abs(dx) >= 4f || abs(dy) >= 4f) {
                val cx = w / 2f
                val cy = h / 2f
                val p = Path().apply {
                    moveTo(cx, cy)
                    lineTo(cx + dx, cy + dy)
                }
                dispatch(GestureDescription.StrokeDescription(p, 0, 250))
            }
        }
    }

    fun back() {
        main.post { performGlobalAction(GLOBAL_ACTION_BACK) }
    }

    fun home() {
        main.post { performGlobalAction(GLOBAL_ACTION_HOME) }
    }

    fun recents() {
        main.post { performGlobalAction(GLOBAL_ACTION_RECENTS) }
    }

    fun lockScreen() {
        main.post {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }
        }
    }
}
