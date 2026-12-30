package com.simohypers.limusic.media3.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** #185: swiping the computer's player off the phone paused the computer. */
class LinkPlayerScreenTest {
    @Test
    fun aSwipeHidesThePlayerAndTheMusicPlaysOn() {
        val screen = LinkPlayerScreen()
        screen.swiped()
        assertFalse(screen.stopsMusic())
        assertTrue(screen.hidden)

        // Opened again, or play pressed.
        screen.show()
        assertFalse(screen.hidden)
    }

    @Test
    fun aStopButtonStillStopsTheMusic() {
        val screen = LinkPlayerScreen()
        assertTrue(screen.stopsMusic())
        assertFalse(screen.hidden)

        // The swipe is spent on its own Stop: the next one is a button again.
        screen.swiped()
        screen.stopsMusic()
        assertTrue(screen.stopsMusic())
    }
}
