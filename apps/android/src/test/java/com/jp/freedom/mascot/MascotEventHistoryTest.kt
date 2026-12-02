package com.jp.freedom.mascot

import org.junit.Assert.*
import org.junit.Test

class MascotEventHistoryTest {
    @Test fun navigationAndRecreationCannotReplayTheSameAchievement() {
        val firstScreen = MascotEventHistory()
        assertTrue(firstScreen.claim("session-complete:abc"))
        assertFalse(firstScreen.claim("session-complete:abc"))
        val restoredScreen = MascotEventHistory(firstScreen.snapshot())
        assertFalse(restoredScreen.claim("session-complete:abc"))
        assertTrue(restoredScreen.claim("session-reviewed:abc"))
        assertTrue(restoredScreen.claim("session-complete:next-session"))
    }

    @Test fun historyIsBoundedAndRetainsTheLatestEvents() {
        val history = MascotEventHistory()
        repeat(300) { history.claim("session:$it") }
        assertEquals(128, history.snapshot().size)
        assertFalse(MascotEventHistory(history.snapshot()).claim("session:299"))
        assertFalse(MascotEventHistory(history.snapshot()).claim("session:172"))
    }
}
