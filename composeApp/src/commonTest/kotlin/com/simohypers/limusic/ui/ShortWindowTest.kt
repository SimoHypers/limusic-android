package com.simohypers.limusic.ui

import com.simohypers.limusic.ui.screen.player.isShortWindow
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShortWindowTest {
    @Test
    fun anUprightPhoneKeepsItsCoverAtLargeFonts() {
        // #163: a Galaxy S24 Ultra, 891dp tall, at 1.5x.
        assertFalse(isShortWindow(891, 1.5f))
        assertFalse(isShortWindow(891, 2f))
        assertFalse(isShortWindow(760, 2f))
        assertFalse(isShortWindow(640, 1f))
    }

    @Test
    fun aPhoneOnItsSideIsShortAtAnyFont() {
        // #13
        assertTrue(isShortWindow(384, 1.3f))
        assertTrue(isShortWindow(430, 0.85f))
    }
}
