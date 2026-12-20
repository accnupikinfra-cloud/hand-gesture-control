package com.handgesture.control

import kotlin.math.hypot

enum class Pose { PALM, FIST, PEACE, PAN, ROCK, ZOOM, POINT, NONE }

/** A landmark in pixel coordinates of the (already mirrored, upright) frame. */
class Pt(val x: Float, val y: Float)

/** What one camera frame tells us: pose, palm centre (0..1 of frame) and thumb-index pinch ratio. */
class HandSample(val pose: Pose, val cx: Float, val cy: Float, val pinch: Float)

/** Same finger logic as the Windows script, ported to Kotlin. */
object HandPose {
    private const val THUMB_OUT = 0.55f
    private val TIPS = intArrayOf(8, 12, 16, 20)
    private val PIPS = intArrayOf(6, 10, 14, 18)

    private fun dist(a: Pt, b: Pt) = hypot(a.x - b.x, a.y - b.y)

    fun sample(p: List<Pt>, w: Float, h: Float): HandSample {
        val handSize = dist(p[0], p[9]).coerceAtLeast(1f)
        // [index, middle, ring, pinky] extended?  (hand must be upright in the frame)
        val up = BooleanArray(4) { p[TIPS[it]].y < p[PIPS[it]].y }
        val thumbOut = dist(p[4], p[5]) > THUMB_OUT * handSize

        val pose = when {
            up.all { it } -> Pose.PALM
            up.none { it } -> Pose.FIST
            up[0] && up[1] && !up[2] && !up[3] -> Pose.PEACE
            up[0] && up[1] && up[2] && !up[3] -> Pose.PAN
            up[0] && !up[1] && !up[2] && up[3] -> Pose.ROCK
            up[0] && !up[1] && !up[2] && !up[3] -> if (thumbOut) Pose.ZOOM else Pose.POINT
            else -> Pose.NONE
        }
        return HandSample(pose, p[9].x / w, p[9].y / h, dist(p[4], p[8]) / handSize)
    }
}
