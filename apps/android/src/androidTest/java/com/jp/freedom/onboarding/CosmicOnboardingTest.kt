package com.jp.freedom.onboarding

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jp.freedom.data.FocusRepository
import com.jp.freedom.domain.FocusSettings
import com.jp.freedom.enforcement.DailyReviewReminder
import com.jp.freedom.ui.FocusTheme
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalTime

@RunWith(AndroidJUnit4::class)
class CosmicOnboardingTest {
    @get:Rule val compose = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val repository by lazy { FocusRepository(context) }
    private lateinit var originalSettings: FocusSettings
    private lateinit var originalAreas: List<com.jp.freedom.domain.FocusArea>
    private lateinit var originalTime: LocalTime
    private var originalComplete = false

    @Before fun prepare() {
        originalSettings = repository.settings()
        originalAreas = repository.focusAreas()
        originalTime = DailyReviewReminder.time(context)
        originalComplete = context.getSharedPreferences("onboarding", 0).getBoolean("complete", false)
        repository.saveSettings(originalSettings.copy(studyHoursTargetMinutes = 30))
        repository.saveFocusAreas(emptyList())
        DailyReviewReminder.saveTime(context, LocalTime.of(21, 0))
    }
    @After fun restore() {
        repository.saveSettings(originalSettings)
        repository.saveFocusAreas(originalAreas)
        DailyReviewReminder.saveTime(context, originalTime)
        context.getSharedPreferences("onboarding", 0).edit().putBoolean("complete", originalComplete).commit()
    }
    private fun click(text: String) = compose.onNodeWithText(text).performClick()
    @Test fun rejectedAreaRemovalExplainsOwnershipAndDoesNotCompleteOnboarding() {
        val directory = File(context.cacheDir, "onboarding-owned-area-test").apply { mkdirs() }
        val isolated = object : android.content.ContextWrapper(context) {
            override fun getApplicationContext(): android.content.Context = this
            override fun getDatabasePath(name: String): File = File(directory, name)
            override fun openOrCreateDatabase(name: String, mode: Int, factory: android.database.sqlite.SQLiteDatabase.CursorFactory?): android.database.sqlite.SQLiteDatabase =
                android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name), factory)
        }
        val databaseFile = isolated.getDatabasePath("jp-freedom.db")
        databaseFile.delete()
        try {
            val ownedRepository = FocusRepository(isolated)
            val area = com.jp.freedom.domain.FocusArea("owned", "Owned area")
            ownedRepository.saveFocusAreas(listOf(area))
            assertEquals(com.jp.freedom.tasks.domain.TaskSaveResult.Saved,
                ownedRepository.saveTask(com.jp.freedom.tasks.domain.Task(title = "Keep task", focusAreaId = area.id)))
            var completed = false
            compose.setContent { FocusTheme { OnboardingScreen(ownedRepository, true, {}, { completed = true }) } }
            click("Get started")
            click("Continue")
            compose.onNodeWithContentDescription("Remove Owned area").performScrollTo().performClick()
            click("Continue")
            click("Continue")
            click("Start first session")
            compose.onNodeWithText("Move tasks to another focus area before removing this one.").assertIsDisplayed()
            compose.runOnIdle { assertFalse(completed) }
            assertEquals(listOf(area), ownedRepository.focusAreas())
        } finally { databaseFile.delete() }
    }
    private fun capture(name: String) {
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("tally.").performScrollTo()
        compose.waitForIdle()
        val file = File(context.getExternalFilesDir(null), "cosmic-$name.png")
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot().let { bitmap ->
            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
    @Test fun configurationValidatesPersistsAndOpensPreparation() {
        var destination: Boolean? = null
        compose.setContent { FocusTheme { OnboardingScreen(repository, true, {}, { destination = it }) } }
        capture("welcome")
        click("Get started")
        compose.onNodeWithContentDescription("Decrease daily target").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Increase daily target").performClick()
        capture("target")
        click("Continue")
        compose.onNode(hasSetTextAction()).performTextInput("  Coding  ")
        compose.onNodeWithContentDescription("Add focus area").performClick()
        compose.onNode(hasSetTextAction()).performTextInput("coding")
        compose.onNodeWithContentDescription("Add focus area").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextClearance()
        compose.onNode(hasSetTextAction()).performTextInput("English")
        compose.onNodeWithContentDescription("Add focus area").performClick()
        compose.onNodeWithContentDescription("Add focus area").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("Math")
        compose.onNodeWithContentDescription("Add focus area").performClick()
        capture("areas")
        click("Continue")
        capture("rhythm")
        // Back preserves the duration and the identities of created areas.
        compose.onNodeWithContentDescription("Previous step").performScrollTo().performClick()
        compose.onNodeWithText("3 categories added").assertExists()
        click("Continue")
        click("Continue")
        compose.onNodeWithText("Coding · English · Math").assertExists()
        capture("ready")
        click("Start first session")
        compose.waitUntil(10_000) { destination != null }
        assertEquals(true, destination)
        assertEquals(60, repository.settings().studyHoursTargetMinutes)
        assertEquals(listOf("Coding", "English", "Math"), repository.focusAreas().map { it.name })
        assertEquals(LocalTime.of(21, 0), DailyReviewReminder.time(context))
        assertTrue(context.getSharedPreferences("onboarding", 0).getBoolean("complete", false))
        assertNull(repository.activeStudySession())
    }

    @Test fun sixteenHourTargetPersistsAndFooterStaysAtBottom() {
        repository.saveSettings(originalSettings.copy(studyHoursTargetMinutes = 720))
        var completed = false
        compose.setContent { FocusTheme { OnboardingScreen(repository, true, {}, { completed = true }) } }
        click("Get started")
        repeat(8) { compose.onNodeWithContentDescription("Increase daily target").performClick() }
        compose.onNodeWithText("12-24h").assertExists()
        capture("16-hours")
        click("Continue")
        click("Continue")
        click("Continue")
        val actionBounds = compose.onNodeWithText("Start first session").fetchSemanticsNode().boundsInRoot
        val screenBounds = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("Footer should stay near the bottom", screenBounds.bottom - actionBounds.bottom < screenBounds.height * .12f)
        compose.onNodeWithText("16h").assertExists()
        capture("footer")
        click("Start first session")
        compose.waitUntil(10_000) { completed }
        assertEquals(960, FocusRepository(context).settings().studyHoursTargetMinutes)
    }

    @Test fun homeCompletionAllowsEmptyAreasAndNativeTimeSelection() {
        var destination: Boolean? = null
        compose.setContent { FocusTheme { OnboardingScreen(repository, true, {}, { destination = it }) } }
        click("Get started")
        click("Continue")
        click("Continue")
        compose.onNodeWithText("DAILY REVIEW REMINDER").performScrollTo().performClick()
        compose.onNodeWithTag("daily-review-hour-picker").assertExists().performTouchInput { swipeUp(durationMillis = 300) }
        compose.onNodeWithText("Confirm").performClick()
        click("Continue")
        compose.onNodeWithText("No areas yet").assertExists()
        click("Start first session")
        compose.waitUntil(10_000) { destination != null }
        assertEquals(true, destination)
        assertTrue(repository.focusAreas().isEmpty())
        assertNotEquals(LocalTime.of(21, 0), DailyReviewReminder.time(context))
    }
}
