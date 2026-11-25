package com.jp.freedom.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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


    @Test fun confirmationActionsStayAtBottomWhenDetailsScroll() {
        var page by mutableIntStateOf(0)
        compose.setContent { MaterialTheme {
            Box(Modifier.fillMaxWidth().height(550.dp).testTag("detail-viewport")) {
                when(page) {
                    0 -> DurationPreference(240,30,1440,30,listOf(30,60,120,180,240,360),false) {}
                    1 -> DurationPreference(15,1,60,1,listOf(5,10,15,20,30,60),true) {}
                    2 -> ReminderPreferences("21:00",false,{}) {}
                    3 -> WebsitePreferences((1..20).map {"site$it.test"},false) {}
                    4 -> FocusAreaPreferences(emptyList()) {}
                    5 -> SyncPreferences(com.jp.freedom.sync.SyncConfiguration("https://example.test",true),com.jp.freedom.data.SyncStatus.UP_TO_DATE,1,null,{_,_->},{},{emptyList()},{},null)
                }
            }
        } }
        for(index in 0..5) {
            compose.runOnIdle {page=index}
            val footer=compose.onNodeWithTag("preference-bottom-actions")
            footer.assertIsDisplayed()
            val before=footer.fetchSemanticsNode().boundsInRoot
            val viewport=compose.onNodeWithTag("detail-viewport").fetchSemanticsNode().boundsInRoot
            assertEquals(viewport.bottom,before.bottom,1f)
            compose.onNode(hasScrollAction()).performTouchInput {swipeUp()}
            assertEquals(before,footer.fetchSemanticsNode().boundsInRoot)
        }
    }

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
