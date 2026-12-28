package com.simohypers.limusic.domain.data.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UnreachableStreamsTest {
    // One silent song is that song's server, two in a row are the network.
    @Test
    fun theSecondSilentSongInARowIsAnOutage() {
        UnreachableStreams.audioServerAnswered()
        UnreachableStreams.markSilent("a")
        UnreachableStreams.markSilent("a")
        assertTrue(UnreachableStreams.isOnlySilent("a"), "asked again, it is still one song")
        UnreachableStreams.markSilent("b")
        assertFalse(UnreachableStreams.isOnlySilent("b"))
        UnreachableStreams.markSilent("a")
        assertFalse(UnreachableStreams.isOnlySilent("a"), "pressing play in an outage must not start skipping again")

        UnreachableStreams.audioServerAnswered()
        assertFalse(UnreachableStreams.isSilent("a"))
        UnreachableStreams.markSilent("b")
        assertTrue(UnreachableStreams.isOnlySilent("b"))
    }

    // Offline is not silence: the player waits for the network instead of skipping.
    @Test
    fun aLookupThatDiedOnTheNetworkIsNotSilent() {
        UnreachableStreams.audioServerAnswered()
        UnreachableStreams.markSilent("a")
        UnreachableStreams.mark("a")
        assertTrue("a" in UnreachableStreams)
        assertFalse(UnreachableStreams.isSilent("a"))
        UnreachableStreams.clear("a")
        assertFalse("a" in UnreachableStreams)
    }
}
