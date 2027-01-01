package com.simohypers.limusic.domain.manager

import com.simohypers.limusic.domain.manager.DataStoreManager.Values.FALSE
import com.simohypers.limusic.domain.manager.DataStoreManager.Values.TRUE
import kotlin.test.Test
import kotlin.test.assertEquals

class KeepsUpdatedTest {
    @Test
    fun the_playlists_own_switch_wins_over_keep_library_downloaded() {
        // own switch to (library on, library off)
        mapOf(
            null to (true to false),
            "" to (true to false),
            TRUE to (true to true),
            FALSE to (false to false),
        ).forEach { (own, expected) ->
            assertEquals(expected, keepsUpdated(own, TRUE) to keepsUpdated(own, FALSE), "own: $own")
        }
    }
}
