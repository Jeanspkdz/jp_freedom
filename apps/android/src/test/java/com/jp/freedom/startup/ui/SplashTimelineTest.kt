package com.jp.freedom.startup.ui

import org.junit.Assert.*
import org.junit.Test

class SplashTimelineTest {
    @Test fun referencePhasesClampWithoutAReset() {
        assertEquals(0f,splashPhase(.5f,1.1f,1.35f),.001f)
        assertEquals(1f,splashPhase(4.5f,1.1f,1.35f),.001f)
        assertEquals(0f,splashSmooth(-1f),.001f)
        assertEquals(1f,splashSmooth(2f),.001f)
        assertTrue(splashSmooth(.6f)>splashSmooth(.4f))
    }
    @Test fun productionAndCinematicUseOneConfigurableMasterDuration() {
        assertEquals(2300,SplashTimeline.Production.durationMillis)
        assertEquals(4500,SplashTimeline.Cinematic.durationMillis)
    }

    @Test fun satelliteRemainsOnTheInclinedOrbitThroughoutItsJourney() {
        val rotation = -SplashVisualConfiguration.OrbitRotation * kotlin.math.PI / 180
        for(step in 0..40) {
            val point = splashSatellitePosition(1.3f + step / 40f * 1.9f)
            val x = point.x - 71f
            val y = point.y - 71f
            val localX = x * kotlin.math.cos(rotation) - y * kotlin.math.sin(rotation)
            val localY = x * kotlin.math.sin(rotation) + y * kotlin.math.cos(rotation)
            val ellipse = localX * localX / (63 * 63) + localY * localY / (21 * 21)
            assertEquals(1.0, ellipse, .0001)
        }
        val final = splashSatellitePosition(4.5f)
        assertTrue(final.x > 71f && final.y < 71f)
        assertEquals(final, splashSatellitePosition(9f))
    }

    @Test fun cubicRevealReachesEndpointsWithoutOvershoot() {
        assertEquals(0f, splashEaseOut(-1f), .0001f)
        assertEquals(.875f, splashEaseOut(.5f), .0001f)
        assertEquals(1f, splashEaseOut(2f), .0001f)
    }
}
