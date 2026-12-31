package com.thumbguard.ai

import com.thumbguard.ai.detection.DetectionConfig
import com.thumbguard.ai.detection.Point
import com.thumbguard.ai.detection.ThumbDetectionEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbDetectionEngineTest {
    private fun events(
        config: DetectionConfig = DetectionConfig(),
        distances: (Long) -> Float?
    ): Int {
        val engine = ThumbDetectionEngine(config)
        return (0L..6000L step 100).count { engine.update(distances(it), it).newEvent }
    }

    @Test fun holdingFiresOnce() = assertEquals(1, events { 0.05f })
    @Test fun shortTouchIgnored() = assertEquals(0, events { if (it < 1900) 0.05f else 0.5f })
    @Test fun thresholdIsExclusive() = assertEquals(0, events { 0.16f })
    @Test fun missingHandIgnored() = assertEquals(0, events { null })
    @Test fun briefMissedFrameKeepsTimer() = assertEquals(1, events { if (it == 3000L) null else 0.05f })
    @Test fun longMissedFrameRestartsTimer() = assertEquals(2, events { if (it in 2500L..3000L) null else 0.05f })
    @Test fun zeroGraceResetsImmediately() = assertEquals(
        2,
        events(DetectionConfig(graceMs = 0L)) { if (it == 3000L) null else 0.05f }
    )
    @Test fun secondEpisodeFires() = assertEquals(2, events { if (it in 2500L..3500L) 0.5f else 0.05f })

    @Test fun progressTracksDwellAndResets() {
        val engine = ThumbDetectionEngine(DetectionConfig(dwellMs = 2000L, graceMs = 200L))
        assertEquals(0f, engine.update(0.05f, 0L).progress, 0.001f)
        assertEquals(0.5f, engine.update(0.05f, 1000L).progress, 0.001f)
        val triggered = engine.update(0.05f, 2000L)
        assertTrue(triggered.active)
        assertTrue(triggered.newEvent)
        assertEquals(1f, triggered.progress, 0.001f)
        val reset = engine.update(null, 2500L)
        assertFalse(reset.active)
        assertFalse(reset.near)
        assertEquals(0f, reset.progress, 0.001f)
    }

    @Test fun normalizedDistanceUsesFaceWidth() {
        val engine = ThumbDetectionEngine()
        val d = engine.normalizedDistance(
            thumb = Point(110f, 100f),
            upper = Point(100f, 95f),
            lower = Point(100f, 105f),
            left = Point(50f, 100f),
            right = Point(150f, 100f)
        )
        assertEquals(0.10f, d!!, 0.0001f)
    }

    @Test fun normalizedDistanceZeroWidthReturnsNull() {
        val engine = ThumbDetectionEngine()
        val d = engine.normalizedDistance(
            thumb = Point(100f, 100f),
            upper = Point(100f, 95f),
            lower = Point(100f, 105f),
            left = Point(100f, 100f),
            right = Point(100f, 100f)
        )
        assertNull(d)
    }

    @Test fun setThresholdUpdatesBehavior() {
        val engine = ThumbDetectionEngine(DetectionConfig(threshold = 0.10f, dwellMs = 1000L))
        assertFalse(engine.update(0.15f, 0L).near)
        engine.setThreshold(0.20f)
        assertTrue(engine.update(0.15f, 100L).near)
        assertTrue(engine.update(0.15f, 1100L).newEvent)
    }
}
