package com.jp.freedom.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jp.freedom.domain.DailyReview
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DailyReviewWithoutBlocksTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun reviewShowsRecordedSessionsWithoutPlannedBlocks() {
        val date = LocalDate.of(2026, 11, 18)
        compose.setContent {
            FocusTheme {
                DailyReviewScreen(
                    review = DailyReview(
                        date = date,
                        sessions = emptyList(),
                        actualMinutes = 0,
                        targetMinutes = 180,
                        focusAreaMinutes = emptyList(),
                    ),
                    onBack = {},
                    onResolveImportConflict = { _, _ -> },
                )
            }
        }

        compose.onNodeWithContentDescription("Ver resumen diario").performClick()
        compose.mainClock.autoAdvance = false
        repeat(4) { compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle() }
        compose.onAllNodesWithText("Timer sessions").assertCountEquals(2)
        compose.onNodeWithText("Planned blocks").assertDoesNotExist()
    }
}
