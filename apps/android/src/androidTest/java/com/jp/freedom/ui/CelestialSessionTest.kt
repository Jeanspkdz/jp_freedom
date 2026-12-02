package com.jp.freedom.ui

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jp.freedom.domain.*
import com.jp.freedom.tasks.domain.Task
import java.io.File
import java.time.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CelestialSessionTest {
    @get:Rule val compose=createComposeRule()

    @Test fun configurationRequiresConfirmationAndTransitionsToTheRealSessionState() {
        var starts=0
        var startedDuration:Duration?=null
        var chosen:AllowedAppsList?=null
        val list=AllowedAppsList(id="writing",name="Writing tools",packageNames=setOf("one.app","two.app"))
        val task=Task(id="outline",title="Write an outline",focusAreaId="writing")
        val now=Instant.parse("2026-11-24T15:00:00Z")
        compose.setContent {
            var active by remember {mutableStateOf<StudyTimerSession?>(null)}
            FocusTheme {StudyTimerScreen(active,null,listOf(FocusArea("writing","Writing")),listOf(task),false,AllowedAppsList.ESSENTIALS,
                onBack={},onStart={duration,apps,area,linkedTasks->starts++;startedDuration=duration;chosen=apps
                    assertEquals("writing",area);assertEquals(listOf(task),linkedTasks)
                    val linked=linkedTasks.single()
                    active=StudyTimerSession.start(linked.title,duration,apps,now).copy(taskId=linked.id,focusAreaId=area)
                },onCreateTask={true},onOpenAllowedAppsLists={},onStop={},onResumeSession={},onOpenFocusAreaSettings={},onReview={_,_->},onEndBreak={},
                clock={now},allowedAppsLists=listOf(list),accessibilityEnabled=true,
            )}
        }
        capture("session-preparation")
        compose.onNodeWithText("Allowed apps").performScrollTo().performClick()
        compose.onNodeWithText("Writing tools").performClick()
        compose.onNodeWithText("Focus area").performScrollTo().performClick()
        compose.onNodeWithText("Writing").performClick()
        compose.onNodeWithText("Choose tasks").performScrollTo().performClick()
        compose.onNodeWithText(task.title).performClick()
        compose.onNodeWithText("1h 30m").performScrollTo().performClick()
        compose.onNodeWithTag("start-focus-session").performClick()
        compose.onNodeWithText("Ready for liftoff?").assertIsDisplayed()
        assertEquals(0,starts)
        capture("session-confirmation")
        compose.onNodeWithText("Not yet").performClick()
        assertEquals(0,starts)
        compose.onNodeWithTag("start-focus-session").performClick()
        compose.onNodeWithTag("confirm-focus-session").performClick()
        compose.onNodeWithText("TIME REMAINING").assertIsDisplayed()
        compose.runOnIdle {assertEquals(1,starts);assertEquals(Duration.ofMinutes(90),startedDuration);assertEquals(list,chosen)}
        capture("session-active")
    }

    @Test fun customDurationValidatesBoundsAndAdaptsTheOrbitRange() {
        compose.setContent {FocusTheme {fixture()}}
        compose.onNodeWithText("Custom duration").performScrollTo().performClick()
        compose.onNodeWithText("Minutes").performTextClearance()
        compose.onNodeWithText("Minutes").performTextInput("721")
        compose.onNodeWithTag("set-session-duration").assertIsNotEnabled()
        compose.onNodeWithText("Minutes").performTextClearance()
        compose.onNodeWithText("Minutes").performTextInput("360")
        compose.onNodeWithTag("set-session-duration").performClick()
        compose.onNodeWithTag("celestial-duration-dial").performScrollTo()
        capture("session-custom-orbit")
        val dial=compose.onNodeWithTag("celestial-duration-dial")
        val rangeInfo=dial.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(360f,rangeInfo.current)
        assertEquals(360f,rangeInfo.range.endInclusive)
    }

    @Test fun orbitalDraggingAndAccessibleAdjustmentShareTheSelectedDuration() {
        compose.setContent {FocusTheme {fixture()}}
        val dial=compose.onNodeWithTag("celestial-duration-dial")
        dial.performScrollTo().performTouchInput {
            down(center+androidx.compose.ui.geometry.Offset(width*.364f,0f))
            moveTo(center+androidx.compose.ui.geometry.Offset(0f,height*.364f),250)
            up()
        }
        assertEquals(60f,dial.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current)
        dial.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) {it(120f)}
        dial.performTouchInput {
            down(center+androidx.compose.ui.geometry.Offset(-width*.012f,-height*.364f))
            moveTo(center+androidx.compose.ui.geometry.Offset(width*.012f,-height*.364f),250)
            up()
        }
        assertEquals(120f,dial.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current)
    }

    @Test fun confirmationCannotSubmitTwiceWhileWaitingForStartup() {
        var starts=0
        compose.setContent {FocusTheme {fixture(onStart={starts++})}}
        selectRequiredTask()
        compose.onNodeWithTag("start-focus-session").performClick()
        compose.onNodeWithTag("confirm-focus-session").performClick()
        compose.onNodeWithTag("confirm-focus-session").assertIsNotEnabled()
        compose.runOnIdle {assertEquals(1,starts)}
    }

    @Test fun compactLayoutKeepsStartAndConfirmationReachable() {
        compose.setContent {FocusTheme {fixture()}}
        compose.onNodeWithTag("start-focus-session").assertIsDisplayed()
        capture("session-compact-top")
        compose.onNodeWithText("Focus area").performScrollTo().assertIsDisplayed()
        selectRequiredTask()
        capture("session-compact-configuration")
        compose.onNodeWithTag("start-focus-session").performClick()
        compose.onNodeWithTag("confirm-focus-session").assertIsDisplayed()
        compose.onNodeWithText("Not yet").assertIsDisplayed()
        capture("session-compact-confirmation")
    }

    @Test fun longActiveCountdownRemainsReadableWithScaledText() {
        val now=Instant.parse("2026-11-24T15:00:00Z")
        val active=StudyTimerSession.start("Read",Duration.ofHours(12),AllowedAppsList.ESSENTIALS,now)
        compose.setContent {FocusTheme {
            StudyTimerScreen(active,null,emptyList(),emptyList(),false,AllowedAppsList.ESSENTIALS,{}, {_,_,_,_->},{true},{},{},{},{},{_,_->},onEndBreak={},clock={now})
        }}
        compose.onNodeWithText("12:00:00").assertIsDisplayed()
        compose.onNodeWithText("TIME REMAINING").assertIsDisplayed()
        capture("session-compact-active")
    }

    @Composable private fun fixture(onStart:()->Unit={}) {
        var starting by remember { mutableStateOf(false) }
        StudyTimerScreen(null,null,listOf(FocusArea("math","Mathematics")),listOf(Task(id="reading",title="Read a chapter",focusAreaId="math")),false,AllowedAppsList.ESSENTIALS,{}, {_,_,_,_->onStart();starting=true},{true},{},{},{},{},{_,_->},onEndBreak={},startInProgress=starting)
    }

    private fun selectRequiredTask() {
        compose.onAllNodesWithText("Focus area").onLast().performScrollTo().performClick()
        compose.onNodeWithText("Mathematics").performClick()
        compose.onNodeWithText("Choose tasks").performScrollTo().performClick()
        compose.onNodeWithText("Read a chapter").performClick()
        compose.onNodeWithText("Done selecting tasks").performClick()
    }

    private fun capture(name:String) {
        compose.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        android.os.SystemClock.sleep(400)
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"session-qa").apply {mkdirs()}
        val bitmap=instrumentation.uiAutomation.takeScreenshot()
        File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        bitmap.recycle()
    }
}
