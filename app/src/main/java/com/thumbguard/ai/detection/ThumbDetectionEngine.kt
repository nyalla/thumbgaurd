package com.thumbguard.ai.detection

import kotlin.math.hypot

data class DetectionConfig(
    val threshold: Float = 0.16f,
    val dwellMs: Long = 2000L,
    val graceMs: Long = 350L,
    val usePixels: Boolean = true // false = raw normalized x/y
)

data class Point(val x: Float, val y: Float) {
    fun distanceTo(o: Point): Float = hypot(x - o.x, y - o.y)
}

data class Status(
    val near: Boolean,
    val heldMs: Long,
    val newEvent: Boolean,
    val active: Boolean,
    val progress: Float
)

class ThumbDetectionEngine(config: DetectionConfig = DetectionConfig()) {
    var config: DetectionConfig = config
        private set

    private var nearSince: Long? = null
    private var lastNearMs: Long? = null
    private var active = false

    fun setThreshold(threshold: Float) {
        config = config.copy(threshold = threshold.coerceIn(0.05f, 0.50f))
    }

    fun normalizedDistance(
        thumb: Point,
        upper: Point,
        lower: Point,
        left: Point,
        right: Point
    ): Float? {
        val width = left.distanceTo(right)
        if (width <= 0f) return null
        val mouth = Point((upper.x + lower.x) / 2f, (upper.y + lower.y) / 2f)
        return thumb.distanceTo(mouth) / width
    }

    /**
     * Updates the dwell state machine for the current frame.
     * [distance] is null when the face or hand is not detected.
     * Brief drops shorter than [DetectionConfig.graceMs] keep the timer alive
     * so landmark flicker near the mouth does not reset or double-count an episode.
     */
    fun update(distance: Float?, nowMs: Long): Status {
        val rawNear = distance != null && distance < config.threshold
        var newEvent = false
        val effectiveNear: Boolean
        val held: Long

        if (rawNear) {
            val since = nearSince ?: nowMs.also { nearSince = it }
            lastNearMs = nowMs
            held = (nowMs - since).coerceAtLeast(0L)
            effectiveNear = true
            if (!active && held >= config.dwellMs) {
                active = true
                newEvent = true
            }
        } else {
            val since = nearSince
            val last = lastNearMs
            val withinGrace = since != null && last != null &&
                config.graceMs > 0L && (nowMs - last) < config.graceMs
            if (withinGrace && since != null) {
                held = (nowMs - since).coerceAtLeast(0L)
                effectiveNear = true
            } else {
                nearSince = null
                lastNearMs = null
                active = false
                held = 0L
                effectiveNear = false
            }
        }

        val progress = if (config.dwellMs <= 0L) {
            if (effectiveNear) 1f else 0f
        } else {
            (held.toFloat() / config.dwellMs.toFloat()).coerceIn(0f, 1f)
        }
        return Status(
            near = effectiveNear,
            heldMs = held,
            newEvent = newEvent,
            active = active,
            progress = progress
        )
    }

    fun reset() {
        nearSince = null
        lastNearMs = null
        active = false
    }
}
