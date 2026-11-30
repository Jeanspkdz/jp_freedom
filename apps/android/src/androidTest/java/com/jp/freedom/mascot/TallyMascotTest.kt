package com.jp.freedom.mascot

import androidx.compose.runtime.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TallyMascotTest {
    @get:Rule val compose = createComposeRule()

    @Test fun reducedMotionStillExposesEveryExpressionAndAcceptsGreetings() {
        var mood by mutableStateOf(MascotMood.FOCUSED)
        compose.setContent { TallyMascot(mood=mood,reducedMotion=true) }
        val mascot=compose.onNodeWithTag("tally-mascot")
        for(value in MascotMood.entries) {
            compose.runOnIdle {mood=value}
            mascot.assertIsDisplayed().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,value.description))
        }
        compose.runOnIdle {mood=MascotMood.CURIOUS}
        mascot.performClick()
        mascot.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"wave"))
    }

    @Test fun sleepingCompanionDoesNotWakeFromAnAccidentalTap() {
        compose.setContent { TallyMascot(mood=MascotMood.SLEEPING,reducedMotion=true) }
        compose.onNodeWithTag("tally-mascot").assertIsNotEnabled().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"sleeping"))
    }

    @Test fun completedSessionCelebratesOnceAcrossScreenRemovalAndReturn() {
        var visible by mutableStateOf(true)
        val event="test-complete:${UUID.randomUUID()}"
        compose.mainClock.autoAdvance=false
        compose.setContent { if(visible) TallyMascot(mood=MascotMood.HAPPY,reaction=MascotReaction.CELEBRATE,eventKey=event) }
        compose.mainClock.advanceTimeBy(160)
        compose.onNodeWithTag("tally-mascot").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"celebrate"))
        compose.mainClock.advanceTimeBy(2500)
        compose.onNodeWithTag("tally-mascot").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"happy"))
        compose.runOnIdle {visible=false}
        compose.mainClock.advanceTimeByFrame()
        compose.runOnIdle {visible=true}
        compose.mainClock.advanceTimeBy(160)
        compose.onNodeWithTag("tally-mascot").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"happy"))
    }
}
