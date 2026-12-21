package com.amiral.monajat

import com.amiral.monajat.scheduler.AlarmVolume
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VolumeTest {
    @Test
    fun gainCurveEndpointsAndMonotonic() {
        assertEquals(0f, AlarmVolume.gain(0), 0f)
        assertEquals(1f, AlarmVolume.gain(100), 0f)
        assertEquals(0.25f, AlarmVolume.gain(50), 1e-6f)
        var prev = -1f
        for (p in 0..100) {
            val g = AlarmVolume.gain(p)
            assertTrue(g >= prev)
            prev = g
        }
    }

    @Test
    fun outOfRangeIsClamped() {
        assertEquals(0f, AlarmVolume.gain(-20), 0f)
        assertEquals(1f, AlarmVolume.gain(250), 0f)
    }
}
