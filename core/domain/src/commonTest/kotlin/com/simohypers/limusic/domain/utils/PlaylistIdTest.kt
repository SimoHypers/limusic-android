package com.simohypers.limusic.domain.utils

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlaylistIdTest {
    /** The playlist page waits for the last page of every list this says no to. */
    @Test
    fun onlyListsWithoutAnEndAreRadios() {
        listOf("RDTMAK5uy_x", "RDATx", "RDEMx", "RDAMVMx").forEach { assertTrue(it.isRadioPlaylistId(), it) }
        listOf("RDCLAK5uy_x", "PLx", "OLAK5uy_x", "LM").forEach { assertFalse(it.isRadioPlaylistId(), it) }
    }
}
