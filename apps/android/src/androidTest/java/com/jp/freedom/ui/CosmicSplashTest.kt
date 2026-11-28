package com.jp.freedom.ui

import android.graphics.Bitmap
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jp.freedom.startup.ui.*
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CosmicSplashTest {
    @get:Rule val compose=createComposeRule()

    @Test fun completedEmblemRetainsItsPlanetaryOutline() {
        compose.setContent {FocusTheme {
            AnimatedPlanetaryEmblem({4.5f},{0f},Modifier.size(142.dp).background(Color(0xFF060817)).testTag("isolated-emblem"),false)
        }}
        val pixels=compose.onNodeWithTag("isolated-emblem").captureToImage().toPixelMap()
        fun light(x:Float,y:Float):Float {
            val color=pixels[(x/142f*pixels.width).toInt(),(y/142f*pixels.height).toInt()]
            return (color.red+color.green+color.blue)/3
        }
        assertTrue("The lower planetary outline must remain visible after its tracing completes",light(71f,105f)-light(71f,111f)>.2f)
    }

    @Test fun readinessDoesNotInterruptTheLaunchSequence() {
        compose.mainClock.autoAdvance=false
        var ready by mutableStateOf(false)
        var initialized=false
        compose.setContent {FocusTheme {
            CosmicSplashHost(ready,true,SplashTimeline.Production,reducedMotion=false) {
                SideEffect {initialized=true}
                Text("Recovered active session")
            }
        }}
        compose.mainClock.advanceTimeBy(64)
        compose.runOnIdle {assertTrue(initialized)}
        compose.waitUntil(30000) {
            compose.mainClock.advanceTimeByFrame()
            (compose.onNodeWithContentDescription("Tally is opening").fetchSemanticsNode().config.getOrNull(SplashReferenceSeconds) ?: 0f)>0f
        }
        val animationStartedAt=compose.mainClock.currentTime
        compose.onNodeWithText("Recovered active session").assertDoesNotExist()
        compose.runOnIdle {ready=true}
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Tally is opening").assertIsDisplayed()
        compose.onNodeWithText("Recovered active session").assertDoesNotExist()
        compose.mainClock.advanceTimeBy(2300)
        compose.onNodeWithContentDescription("Tally is opening").assertIsDisplayed()
        assertEquals(4.5f,compose.onNodeWithContentDescription("Tally is opening").fetchSemanticsNode().config[SplashReferenceSeconds],.001f)
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Recovered active session").assertIsDisplayed()
        compose.onNodeWithContentDescription("Tally is opening").assertDoesNotExist()
        assertTrue(compose.mainClock.currentTime-animationStartedAt<4500)
    }

    @Test fun disabledEntranceDoesNotMaskAnExistingDestination() {
        compose.setContent {FocusTheme {CosmicSplashHost(false,false) {Text("Onboarding destination")}}}
        compose.onNodeWithText("Onboarding destination").assertIsDisplayed()
        compose.onNodeWithContentDescription("Tally is opening").assertDoesNotExist()
    }

    @Test fun nativeSurfaceMustBeRemovedBeforeTheMasterClockStarts() {
        compose.mainClock.autoAdvance=false
        var nativeRemoved by mutableStateOf(false)
        compose.setContent {FocusTheme {
            CosmicSplashHost(true,true,reducedMotion=false,canAnimate=nativeRemoved) {Text("Home destination")}
        }}
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(0f,compose.onNodeWithContentDescription("Tally is opening").fetchSemanticsNode().config[SplashReferenceSeconds],.001f)
        compose.runOnIdle {nativeRemoved=true}
        compose.waitUntil(30000) {
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithContentDescription("Tally is opening").fetchSemanticsNode().config[SplashReferenceSeconds]>0f
        }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Tally is opening").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(2500)
        compose.onNodeWithContentDescription("Tally is opening").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithText("Home destination").assertIsDisplayed()
    }

    @Test fun completedEntranceWaitsForInitializationWithoutReplaying() {
        compose.mainClock.autoAdvance=false
        var ready by mutableStateOf(false)
        compose.setContent {FocusTheme {CosmicSplashHost(ready,true,reducedMotion=false) {Text("Restored session")}}}
        compose.mainClock.advanceTimeByFrame()
        compose.waitUntil(30000) {
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithContentDescription("Tally is opening").fetchSemanticsNode().config[SplashReferenceSeconds]>0f
        }
        compose.mainClock.advanceTimeBy(2500)
        compose.onNodeWithContentDescription("Tally is opening").assertIsDisplayed()
        assertEquals(4.5f,compose.onNodeWithContentDescription("Tally is opening").fetchSemanticsNode().config[SplashReferenceSeconds],.001f)
        compose.mainClock.advanceTimeBy(1000)
        assertEquals(4.5f,compose.onNodeWithContentDescription("Tally is opening").fetchSemanticsNode().config[SplashReferenceSeconds],.001f)
        compose.runOnIdle {ready=true}
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Restored session").assertIsDisplayed()
    }

    @Test fun reducedMotionStillNavigatesAsSoonAsInitializationCompletes() {
        var ready by mutableStateOf(false)
        compose.setContent {FocusTheme {CosmicSplashHost(ready,true,reducedMotion=true) {Text("Home destination")}}}
        compose.onNodeWithText("Home destination").assertDoesNotExist()
        compose.runOnIdle {ready=true}
        compose.onNodeWithText("Home destination").assertIsDisplayed()
    }

    @Test fun cinematicPhasesBuildTheCompleteComposition() {
        var seconds by mutableFloatStateOf(0f)
        compose.setContent {FocusTheme {CosmicSplashScene(elapsedSeconds={seconds},lightweight=false)}}
        awaitTextures()
        listOf(.15f to "splash-darkness",.35f to "splash-awakening",1.75f to "splash-convergence",2.95f to "splash-emblem",3.4f to "splash-decoration",4.5f to "splash-final").forEach {(time,name)->
            compose.runOnIdle {seconds=time}
            capture(name)
        }
        compose.onNodeWithText("MAKE SPACE FOR FOCUS").assertIsDisplayed()
        compose.onNodeWithText("YOUR TIME. YOUR UNIVERSE.").assertIsDisplayed()
    }

    @Test fun compactReducedSceneKeepsBothBrandMessagesVisible() {
        compose.setContent {FocusTheme {CosmicSplashScene(elapsedSeconds={4.5f},reducedMotion=true,lightweight=true)}}
        awaitTextures()
        compose.onNodeWithText("MAKE SPACE FOR FOCUS").assertIsDisplayed()
        compose.onNodeWithText("YOUR TIME. YOUR UNIVERSE.").assertIsDisplayed()
        capture("splash-compact-reduced")
    }

    private fun awaitTextures() {
        compose.waitUntil(20000) {
            compose.onAllNodesWithTag("cosmic-splash-scene").fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SplashTexturesReady)==true
        }
    }

    private fun capture(name:String) {
        compose.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        android.os.SystemClock.sleep(300)
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"splash-qa").apply {mkdirs()}
        val bitmap=instrumentation.uiAutomation.takeScreenshot()
        File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        bitmap.recycle()
    }
}
