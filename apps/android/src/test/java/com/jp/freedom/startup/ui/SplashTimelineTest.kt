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
}
