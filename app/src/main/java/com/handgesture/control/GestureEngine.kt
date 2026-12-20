package com.handgesture.control

import kotlin.math.abs
import kotlin.math.hypot

/** What the engine can ask the phone to do. */
interface GestureActions {
    /** Swipe the screen. dirX/dirY are -1, 0 or 1 (finger direction). */
    fun swipe(dirX: Int, dirY: Int)
    fun zoom(zoomIn: Boolean)
    /** Drag by a movement given as a fraction of the camera frame. */
    fun pan(dxFrac: Float, dyFrac: Float)
    fun back()
    fun home()
    fun recents()
    fun lockScreen()
}

/** Tuning values - change these to make gestures easier or harder to trigger. */
object Cfg {
    const val SWIPE_X = 0.28f          // palm swipe left/right: fraction of frame width
    const val SWIPE_Y = 0.22f          // palm swipe up/down: fraction of frame height
    const val SWIPE_WINDOW_MS = 500L   // the swipe must happen within this time
    const val COOLDOWN_MS = 1000L      // pause after a swipe / hold action

    const val HOLD_FIST_MS = 1200L     // fist -> Home
    const val HOLD_PEACE_MS = 1000L    // peace sign -> Recent apps
    const val HOLD_POINT_MS = 1000L    // point -> Back
    const val HOLD_ROCK_MS = 2000L     // rock sign -> Lock screen

    const val ZOOM_STEP = 0.12f        // pinch change needed for one zoom step
    const val ZOOM_COOLDOWN_MS = 350L

    const val PAN_STEP = 0.05f         // hand movement (fraction of frame) per drag step
    const val PAN_COOLDOWN_MS = 150L
}

class GestureEngine(private val act: GestureActions) {

    private class Pos(val t: Long, val x: Float, val y: Float)

    private val hist = ArrayDeque<Pos>()
    private var lastAction = 0L
    private var lastZoom = 0L
    private var lastPan = 0L
    private var zoomRef: Float? = null
    private var panAnchor: Pos? = null
    private var holdPose: Pose? = null
    private var holdStart = 0L
    private var holdFired = false

    @Volatile
    var status: String = "-"
        private set

    fun update(s: HandSample?, now: Long) {
        if (s == null) {
            hist.clear()
            zoomRef = null
            panAnchor = null
            holdPose = null
            holdFired = false
            return
        }

        hist.addLast(Pos(now, s.cx, s.cy))
        while (hist.isNotEmpty() && now - hist.first().t > Cfg.SWIPE_WINDOW_MS) hist.removeFirst()
        val cooled = now - lastAction > Cfg.COOLDOWN_MS

        // ---- palm swipe: left / right / up / down ----
        if (s.pose == Pose.PALM && cooled && hist.size >= 3) {
            val dx = hist.last().x - hist.first().x
            val dy = hist.last().y - hist.first().y
            if (abs(dx) > Cfg.SWIPE_X && abs(dx) > 2 * abs(dy)) {
                val d = if (dx > 0) 1 else -1
                act.swipe(d, 0)
                status = if (d > 0) "swipe right" else "swipe left"
                lastAction = now
                hist.clear()
            } else if (abs(dy) > Cfg.SWIPE_Y && abs(dy) > 2 * abs(dx)) {
                val d = if (dy > 0) 1 else -1
                act.swipe(0, d)
                status = if (d > 0) "swipe down" else "swipe up"
                lastAction = now
                hist.clear()
            }
        }

        // ---- pinch zoom ("L" shape: thumb + index out) ----
        if (s.pose == Pose.ZOOM) {
            val ref = zoomRef
            if (ref == null) {
                zoomRef = s.pinch
            } else if (now - lastZoom > Cfg.ZOOM_COOLDOWN_MS) {
                if (s.pinch - ref > Cfg.ZOOM_STEP) {
                    act.zoom(true)
                    status = "zoom in"
                    zoomRef = s.pinch
                    lastZoom = now
                } else if (ref - s.pinch > Cfg.ZOOM_STEP) {
                    act.zoom(false)
                    status = "zoom out"
                    zoomRef = s.pinch
                    lastZoom = now
                }
            }
        } else {
            zoomRef = null
        }

        // ---- drag / pan (index + middle + ring up) ----
        if (s.pose == Pose.PAN) {
            val a = panAnchor
            if (a == null) {
                panAnchor = Pos(now, s.cx, s.cy)
            } else {
                val dx = s.cx - a.x
                val dy = s.cy - a.y
                if (hypot(dx, dy) > Cfg.PAN_STEP && now - lastPan > Cfg.PAN_COOLDOWN_MS) {
                    act.pan(dx, dy)
                    status = "drag"
                    panAnchor = Pos(now, s.cx, s.cy)
                    lastPan = now
                }
            }
        } else {
            panAnchor = null
        }

        // ---- hold gestures: fist, peace, point, rock ----
        val need = when (s.pose) {
            Pose.FIST -> Cfg.HOLD_FIST_MS
            Pose.PEACE -> Cfg.HOLD_PEACE_MS
            Pose.POINT -> Cfg.HOLD_POINT_MS
            Pose.ROCK -> Cfg.HOLD_ROCK_MS
            else -> 0L
        }
        if (need > 0) {
            if (holdPose != s.pose) {
                holdPose = s.pose
                holdStart = now
                holdFired = false
            }
            if (!holdFired && cooled && now - holdStart >= need) {
                when (s.pose) {
                    Pose.FIST -> { act.home(); status = "home" }
                    Pose.PEACE -> { act.recents(); status = "recent apps" }
                    Pose.POINT -> { act.back(); status = "back" }
                    Pose.ROCK -> { act.lockScreen(); status = "lock screen" }
                    else -> {}
                }
                holdFired = true
                lastAction = now
            }
        } else {
            holdPose = null
            holdFired = false
        }
    }
}
