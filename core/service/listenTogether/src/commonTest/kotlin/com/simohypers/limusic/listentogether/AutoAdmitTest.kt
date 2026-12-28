package com.simohypers.limusic.listentogether

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AutoAdmitTest {
    private val host = ListenTogetherState(roomCode = "ABCD1234", isHost = true)

    @Test
    fun autoAdmitApprovesInsteadOfListing() {
        assertEquals(JoinAnswer.APPROVE, joinAnswer(host, "a", autoAdmit = true))

        // Off, the request waits for a tap, and a re-sent one is not listed twice.
        assertEquals(JoinAnswer.ASK, joinAnswer(host, "a", autoAdmit = false))
        val listed = host.copy(joinRequests = listOf(PendingJoin("a", "Ann")))
        assertEquals(JoinAnswer.KNOWN, joinAnswer(listed, "a", autoAdmit = false))
    }

    @Test
    fun aGuestNeverApproves() {
        val guest = ListenTogetherState(roomCode = "ABCD1234", isHost = false, joinRequests = listOf(PendingJoin("a", "Ann")))
        assertNotEquals(JoinAnswer.APPROVE, joinAnswer(guest, "b", autoAdmit = true))
        assertTrue(toAdmit(guest, on = true).isEmpty())
    }

    @Test
    fun someoneInvitedByNameComesInOnce() {
        val names = InvitedNames()
        names.add("ABCD1234", listOf("Maya"), now = 0)
        assertTrue(names.take("ABCD1234", "Maya", now = 1))
        assertFalse(names.take("ABCD1234", "Maya", now = 2), "the name is used up")
        names.add("ABCD1234", listOf("Leo"), now = 0)
        assertFalse(names.take("ABCD1234", "Leo", now = InvitedNames.INVITED_FOR_MS + 1), "the invite ran out")
        names.add("ABCD1234", listOf("Noor"), now = 0)
        assertFalse(names.take("WXYZ5678", "Noor", now = 1), "that was another room")
    }

    @Test
    fun turningItOnLetsInWhoIsWaiting() {
        val waiting = host.copy(joinRequests = listOf(PendingJoin("a", "Ann"), PendingJoin("b", "Bob")))
        assertEquals(listOf("a", "b"), toAdmit(waiting, on = true))
        assertTrue(toAdmit(waiting, on = false).isEmpty())
    }
}
