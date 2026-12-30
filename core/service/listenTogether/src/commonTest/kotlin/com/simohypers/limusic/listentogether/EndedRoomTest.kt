package com.simohypers.limusic.listentogether

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EndedRoomTest {
    @Test
    fun aSessionTheServerForgotEndsTheRoom() {
        assertTrue(endsSession(inRoom = true, "session_expired"))
        // A refusal leaves the room as it is.
        assertFalse(endsSession(inRoom = true, "not_host"))
    }

    @Test
    fun anErrorBeforeARoomIsEnteredMeansItWillNotBe() {
        assertTrue(endsSession(inRoom = false, "room_not_found"))
    }
}
