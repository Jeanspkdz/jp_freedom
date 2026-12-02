package com.jp.freedom.mascot

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jp.freedom.domain.*
import com.jp.freedom.enforcement.BlockedReason
import com.jp.freedom.ui.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.*
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class MascotPlacementTest {
    @get:Rule val compose = createComposeRule()
    private val now = Instant.parse("2026-11-29T15:00:00Z")
    private val session = StudyTimerSession.start("Read a chapter", Duration.ofMinutes(30), AllowedAppsList.ESSENTIALS, now)
        .copy(id="placement-${UUID.randomUUID()}")

    @Test fun companionIsAbsentFromHomePreparationConfirmationActiveTimerAndDailyReview() {
        var page by mutableStateOf("home")
        compose.setContent { FocusTheme { when(page) {
            "home" -> HomeScreen(LocalDate.of(2026,11,29), false, emptyList(), null, null,
                FocusSettings(), true, {}, {}, {}, {}, {}, {})
            "preparation" -> timer()
            "active" -> timer(session)
            "review" -> DailyReviewScreen(DailyReview(LocalDate.of(2026,11,29),emptyList(),0,180,emptyList()),{},{_,_->})
        } } }
        compose.onAllNodesWithTag("tally-mascot").assertCountEquals(0)
        compose.runOnIdle {page="preparation"}
        compose.onAllNodesWithTag("tally-mascot").assertCountEquals(0)
        compose.onAllNodesWithText("Focus area").onLast().performScrollTo().performClick()
        compose.onNodeWithText("Mathematics").performClick()
        compose.onNodeWithText("Choose tasks").performScrollTo().performClick()
        compose.onNodeWithText("Read a chapter").performClick()
        compose.onNodeWithText("Done selecting tasks").performClick()
        compose.onNodeWithTag("start-focus-session").performClick()
        compose.onNodeWithTag("confirm-focus-session").assertIsDisplayed()
        compose.onAllNodesWithTag("tally-mascot").assertCountEquals(0)
        compose.runOnIdle {page="active"}
        compose.onAllNodesWithTag("tally-mascot").assertCountEquals(0)
        compose.runOnIdle {page="review"}
        compose.onAllNodesWithTag("tally-mascot").assertCountEquals(0)
        compose.onNodeWithContentDescription("Ver resumen diario").assertIsDisplayed()
        // The read-only recap has a perpetual CTA pulse. Freeze only this scene's clock.
        compose.mainClock.autoAdvance=false
        compose.onNodeWithContentDescription("Ver resumen diario").performClick()
        repeat(4) {compose.mainClock.advanceTimeBy(1000);compose.waitForIdle()}
        compose.onNodeWithText("No timer sessions recorded.").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithTag("tally-mascot").assertCountEquals(0)
    }

    @Test fun companionAppearsOnlyInBlockingCompletionRestOfferAndActiveRest() {
        var page by mutableStateOf("blocked")
        compose.setContent { FocusTheme { when(page) {
            "blocked" -> BlockedScreen(BlockedReason.FOCUS_BLOCK,{},{},{})
            "setup" -> BlockedScreen(BlockedReason.SITE_FILTER_SETUP,{},{},{})
            "complete" -> timer(pending=session.copy(state=StudySessionState.PENDING_REVIEW,actualMillis=1_800_000))
            "offer" -> timer(pending=session.copy(state=StudySessionState.REST_OFFERED,breakDurationMillis=300_000))
            "rest" -> timer(session.copy(state=StudySessionState.BREAKING,breakStartedAt=now,breakDurationMillis=300_000))
        } } }
        for(destination in listOf("blocked","setup","complete","offer","rest")) {
            compose.runOnIdle {page=destination}
            val heading=when(destination) {
                "blocked" -> "App blocked during focus time"
                "setup" -> "Website filter needs setup"
                "complete" -> "Session complete"
                "offer" -> "Review saved"
                else -> "Take a break"
            }
            // La ruta de seguimiento usa una transición: esperar su contenido
            // evita consultar el árbol durante la sustitución de la composición.
            compose.waitUntil(10_000) { runCatching { compose.onAllNodesWithText(heading).fetchSemanticsNodes().isNotEmpty() }.getOrDefault(false) }
            compose.onNodeWithText(heading).assertIsDisplayed()
            compose.onAllNodesWithTag("tally-mascot").assertCountEquals(1)
            compose.onNodeWithTag("tally-mascot").assertIsDisplayed()
            capture(destination)
        }
        compose.onNodeWithText("End rest").assertIsDisplayed()
        compose.onNodeWithText("Break remaining").assertIsDisplayed()
    }

    @Composable private fun timer(active: StudyTimerSession? = null, pending: StudyTimerSession? = null) {
        StudyTimerScreen(active,pending,listOf(FocusArea("math","Mathematics")),listOf(com.jp.freedom.tasks.domain.Task(id="reading",title="Read a chapter",focusAreaId="math")),false,AllowedAppsList.ESSENTIALS,
            onBack={},onStart={_,_,_,_->},onCreateTask={true},onOpenAllowedAppsLists={},onStop={},
            onResumeSession={},onOpenFocusAreaSettings={},onReview={_,_->},onStartRest={},onSkipRest={},onEndBreak={},clock={now})
    }

    private fun capture(name: String) {
        compose.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        android.os.SystemClock.sleep(250)
        val context=instrumentation.targetContext
        val directory=File(context.getExternalFilesDir(null),"mascot-qa").apply {mkdirs()}
        val bitmap=compose.onRoot().captureToImage().asAndroidBitmap()
        File(directory,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
    }
}
