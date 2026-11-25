package com.jp.freedom.focus.ui

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.PI

class OrbitalDurationTest {
    @Test fun durationMatchesClockwiseQuarterTurns() {
        assertEquals(30,orbitMinutes((PI/2).toFloat(),120))
        assertEquals(60,orbitMinutes(PI.toFloat(),120))
        assertEquals(90,orbitMinutes((PI*1.5).toFloat(),120))
        assertEquals(120,orbitMinutes((PI*2).toFloat(),120))
    }
    @Test fun crossingTwelveClampsToTheNearbyEndRatherThanWrapping() {
        assertEquals((2*PI).toFloat(),boundedOrbitAngle(6.2f,.05f,6.2f),.001f)
        assertEquals(0f,boundedOrbitAngle(.05f,6.2f,.05f),.001f)
        assertTrue(boundedOrbitAngle(.05f,.02f,(2*PI).toFloat())>6f)
    }
    @Test fun customRangesContinueToRepresentTheirActualDuration() {
        assertEquals(120,orbitRange(1))
        assertEquals(120,orbitRange(120))
        assertEquals(240,orbitRange(121))
        assertEquals(360,orbitRange(360))
        assertEquals(720,orbitRange(MAX_SESSION_MINUTES))
        assertEquals(180,orbitMinutes(PI.toFloat(),360))
    }
}
