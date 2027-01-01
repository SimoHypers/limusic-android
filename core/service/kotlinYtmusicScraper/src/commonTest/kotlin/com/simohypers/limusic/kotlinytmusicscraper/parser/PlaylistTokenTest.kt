package com.simohypers.limusic.kotlinytmusicscraper.parser

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The tokens are desktop's (crates/innertube/src/ctoken.rs), from a public playlist on 2026-10-24. */
class PlaylistTokenTest {
    /** Page 1's token: the next page starts at 103. */
    private val sample =
        "4qmFsgKHARIkVkxQTDVkRHg2ODFUNGJSN1pGMUl1V3pPdjFvbWxSYkU3UGlKGjplaDVRVkRwRFIyTnBSVVJCTTFGVlJrWlNWVlV3VWxWRmVFNXJSa1JSZWtXU0FRTUl1Z1R3QVFBJTNEmgIiUEw1ZER4NjgxVDRiUjdaRjFJdVd6T3Yxb21sUmJFN1BpSg%3D%3D"

    /** The one YouTube answered with the last 46 rows of the 492. */
    @Test
    fun aTokenPointsAnywhereInThePlaylist() {
        assertEquals(
            "4qmFsgJlEiRWTFBMNWREeDY4MVQ0YlI3WkYxSXVXek92MW9tbFJiRTdQaUoaGGVnZFFWRHBEVEc5RWtnRURDTG9FOEFFQZoCIlBMNWREeDY4MVQ0YlI3WkYxSXVXek92MW9tbFJiRTdQaUo%3D",
            playlistTokenAt(sample, 442),
        )
    }

    @Test
    fun rowsThePageAlreadyHasAreNotAskedFor() {
        assertNull(playlistTokenAt(sample, 102))
    }

    @Test
    fun otherShapesAreLeftAlone() {
        // A watch queue's token, a cut one, a radio's page, nothing.
        assertNull(playlistTokenAt("CBkSMhILZFF3NHc5V2dYY1E", 200))
        assertNull(playlistTokenAt(sample.take(60), 200))
        assertNull(playlistTokenAt("fixture-token-3", 200))
        assertNull(playlistTokenAt("", 200))
    }
}
