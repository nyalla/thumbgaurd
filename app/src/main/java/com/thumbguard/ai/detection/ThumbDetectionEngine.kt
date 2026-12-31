package com.thumbguard.ai.detection

import kotlin.math.hypot

data class DetectionConfig(
    val threshold: Float = 0.10f,
    val dwellMs: Long = 2000,
    val usePixels: Boolean = true // false = raw normalized x/y
)

data class Point(val x: Float, val y: Float) {
    fun distanceTo(o: Point) = hypot(x - o.x, y - o.y)
}

data class Status(val near: Boolean, val heldMs: Long, val newEvent: Boolean, val active: Boolean)

class ThumbDetectionEngine(private val config: DetectionConfig = DetectionConfig()) {
    private var nearSince: Long? = null
    private var active = false

    fun normalizedDistance(thumb: Point, upper: Point, lower: Point, left: Point, right: Point): Float? {
        val width = left.distanceTo(right)
        if (width <= 0f) return null
        val mouth = Point((upper.x + lower.x) / 2, (upper.y + lower.y) / 2)
        return thumb.distanceTo(mouth) / width
    }

    /** distance is null when the face or hand is missing. */
    fun update(distance: Float?, nowMs: Long): Status {
        val near = distance != null && distance < config.threshold
        var newEvent = false
        var held = 0L
        if (near) {
            val since = nearSince ?: nowMs.also { nearSince = it }
            held = nowMs - since
            if (!active && held >= config.dwellMs) {
                active = true
                newEvent = true
            }
        } else {
            nearSince = null
            active = false // same as Python: reset at once
        }
        return Status(near, held, newEvent, active)
    }
}
