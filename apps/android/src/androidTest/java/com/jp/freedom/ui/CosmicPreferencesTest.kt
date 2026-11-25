package com.jp.freedom.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jp.freedom.preferences.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CosmicPreferencesTest {
    @get:Rule val compose = createComposeRule()

    @Test fun goalAllowsFullDayAndOnlySavesExplicitly() {
        var saved: Int? = null
        compose.setContent { MaterialTheme { Column {
            DurationPreference(240,30,1440,30,listOf(30,60,120,180,240,360),false) {saved=it}
        } } }
        val slider = compose.onNode(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.SetProgress))
        slider.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) {it(960f)}
        compose.onNodeWithText("16h").assertIsDisplayed()
        assertNull(saved)
        slider.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) {it(1440f)}
        compose.onNodeWithText("Save changes").performClick()
        compose.runOnIdle {assertEquals(1440,saved)}
    }

    @Test fun historyRequiresConfirmationAndCancelPreservesData() {
        var clears=0
        compose.setContent { MaterialTheme { Column { HistoryPreferences(3) {clears++} } } }
        compose.onNodeWithText("Clear history").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle {assertEquals(0,clears)}
        compose.onNodeWithText("Clear history").performClick()
        compose.onNodeWithText("Clear history permanently").performClick()
        compose.runOnIdle {assertEquals(1,clears)}
    }

    @Test fun activeSessionLocksRemovalButAllowsWebsiteAddition() {
        var saved: List<String>?=null
        compose.setContent { MaterialTheme { Column { WebsitePreferences(listOf("example.com"),true) {saved=it} } } }
        compose.onNodeWithContentDescription("Remove example.com").assertIsNotEnabled()
        compose.onNodeWithText("Domain").performTextInput("focus.test")
        compose.onNodeWithText("Add website").performClick()
        compose.runOnIdle {assertEquals(listOf("example.com","focus.test"),saved)}
    }
}
