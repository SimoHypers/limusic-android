package com.simohypers.limusic.data.listentogether

import com.simohypers.limusic.domain.data.player.PlayerConstants
import com.simohypers.limusic.domain.mediaservice.handler.RepeatState
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayerRepeatTest {
    /** What the other device's repeat button shows is what this phone's player does with the song it takes over. */
    @Test
    fun theOtherDevicesRepeatIsThePlayersOwn() {
        assertEquals(PlayerConstants.REPEAT_MODE_ONE, playerRepeat(RepeatState.One.wire()))
        assertEquals(PlayerConstants.REPEAT_MODE_ALL, playerRepeat(RepeatState.All.wire()))
        assertEquals(PlayerConstants.REPEAT_MODE_OFF, playerRepeat(RepeatState.None.wire()))
    }
}
