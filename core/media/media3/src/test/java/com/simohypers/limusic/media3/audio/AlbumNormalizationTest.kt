package com.simohypers.limusic.media3.audio

import com.simohypers.limusic.domain.data.player.TrackLoudness
import com.simohypers.limusic.domain.data.player.albumEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class AlbumNormalizationTest {
    private val known = mutableMapOf<String, TrackLoudness.Entry>()
    private val album = AlbumNormalization { known[it] }

    private fun entry(loudnessDb: Float) = TrackLoudness.Entry(loudnessDb = loudnessDb)

    @Test
    fun aTrackOutsideTheAlbumHasNoAlbumEntry() {
        known["a"] = entry(2f)
        album.setAlbum(setOf("b"))
        assertNull(album.entryFor("a"))
    }

    @Test
    fun withEveryTrackKnownTheAlbumLoudnessIsLocked() {
        known["a"] = entry(-3f)
        known["b"] = entry(-3f)
        album.setAlbum(setOf("a", "b"))
        val locked = album.entryFor("b")!!
        assertEquals(-3f, locked.loudnessDb!!, 0.001f)
        known["a"] = entry(5f)
        assertSame(locked, album.entryFor("a"))
    }

    @Test
    fun aTrackWithNoLoudnessStillCountsAsKnown() {
        known["a"] = entry(-3f)
        known["b"] = TrackLoudness.Entry()
        known["c"] = entry(5f)
        album.setAlbum(setOf("a", "b", "c"))
        assertEquals(albumEntry(listOf(entry(-3f), entry(5f))), album.entryFor("a"))
    }

    @Test
    fun anAlbumKnownByItsSecondTrackLocksThere() {
        known["a"] = entry(4f)
        album.setAlbum(setOf("a", "b", "c"))
        assertEquals(entry(4f), album.entryFor("a"))
        assertEquals(entry(4f), album.entryFor("a"))
        known["b"] = entry(-6f)
        known["c"] = entry(-6f)
        val locked = albumEntry(listOf(entry(4f), entry(-6f), entry(-6f)))
        assertEquals(locked, album.entryFor("b"))
        known["c"] = entry(0f)
        assertEquals(locked, album.entryFor("c"))
        assertEquals(locked, album.entryFor("a"))
    }

    @Test
    fun anAlbumStillMissingTracksAtItsSecondAnchorsOnTheFirst() {
        known["a"] = entry(4f)
        album.setAlbum(setOf("a", "b", "c"))
        assertEquals(entry(4f), album.entryFor("a"))
        known["b"] = entry(-6f)
        assertEquals(entry(4f), album.entryFor("b"))
        known["c"] = entry(-6f)
        assertEquals(entry(4f), album.entryFor("c"))
    }

    @Test
    fun aNewAlbumDropsTheLock() {
        known["a"] = entry(4f)
        album.setAlbum(setOf("a", "b"))
        assertEquals(entry(4f), album.entryFor("a"))
        known["b"] = entry(4f)
        album.setAlbum(setOf("a", "b"))
        known["a"] = entry(-2f)
        known["b"] = entry(-2f)
        assertEquals(-2f, album.entryFor("b")!!.loudnessDb!!, 0.001f)
    }

    @Test
    fun theSameAlbumAfterAShuffleKeepsTheLock() {
        known["a"] = entry(4f)
        known["b"] = entry(4f)
        val ids = setOf("a", "b")
        album.setAlbum(ids)
        assertEquals(entry(4f), album.entryFor("a"))
        album.setAlbum(emptySet())
        assertNull(album.entryFor("b"))
        known["a"] = entry(-2f)
        known["b"] = entry(-2f)
        album.setAlbum(ids)
        assertEquals(entry(4f), album.entryFor("b"))
    }

    @Test
    fun aFirstTrackWithUnknownLoudnessLocksNothing() {
        known["b"] = entry(1f)
        album.setAlbum(setOf("a", "b"))
        assertNull(album.entryFor("a"))
        assertEquals(entry(1f), album.entryFor("b"))
    }
}