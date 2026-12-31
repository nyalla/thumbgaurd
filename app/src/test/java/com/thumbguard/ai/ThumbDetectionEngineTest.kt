package com.thumbguard.ai

import com.thumbguard.ai.detection.ThumbDetectionEngine
import org.junit.Assert.assertEquals
import org.junit.Test

class ThumbDetectionEngineTest {
    private fun events(distances: (Long) -> Float?): Int {
        val engine = ThumbDetectionEngine()
        return (0L..6000L step 100).count { engine.update(distances(it), it).newEvent }
    }

    @Test fun holdingFiresOnce() = assertEquals(1, events { 0.05f })
    @Test fun shortTouchIgnored() = assertEquals(0, events { if (it < 1900) 0.05f else 0.5f })
    @Test fun thresholdIsExclusive() = assertEquals(0, events { 0.10f })
    @Test fun missingHandIgnored() = assertEquals(0, events { null })
    @Test fun missedFrameRestartsTimer() = assertEquals(2, events { if (it == 3000L) null else 0.05f })
    @Test fun secondEpisodeFires() = assertEquals(2, events { if (it in 2500L..3200L) 0.5f else 0.05f })
}
