package com.simohypers.limusic.viewModel

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YouTubeJarTest {
    @Test
    fun sapisidIsReadFromEitherName() {
        assertEquals("abc/def", sapisid("PREF=x; SAPISID=abc/def; SID=1"))
        assertEquals("xyz", sapisid("__Secure-3PAPISID=xyz;PREF=x"))
    }

    @Test
    fun sapisidPrefersThePlainCookie() {
        assertEquals("plain", sapisid("__Secure-3PAPISID=secure; SAPISID=plain"))
    }

    @Test
    fun aJarWithoutSapisidIsNotSignedIn() {
        assertNull(sapisid("PREF=x; VISITOR_INFO1_LIVE=y"))
        assertNull(sapisid("SAPISID="))
        assertNull(sapisid(""))
        assertNull(sapisid(null))
        // A name that merely ends in SAPISID is another cookie.
        assertNull(sapisid("XSAPISID=nope"))
    }

    @Test
    fun aReorderedJarIsTheSameJar() {
        assertTrue(sameJar("A=1; B=2", "B=2;A=1"))
        assertFalse(sameJar("A=1; B=2", "A=1; B=3"))
    }

    @Test
    fun aClearedJarIsNoSession() {
        val current = "SAPISID=a; __Secure-3PAPISID=a; __Secure-3PSIDTS=old"
        // What YouTube leaves of a dead session: the account's id is still there, the session isn't.
        val cleared = "__Secure-3PAPISID=a; __Secure-3PSID=x; __Secure-3PSIDTS=new"
        assertEquals(sapisid(current), sapisid(cleared))
        assertFalse(holdsSession(cleared))
        assertFalse(isFresher(cleared, current))
        assertFalse(holdsSession("SAPISID=; __Secure-3PAPISID=a"))
        assertFalse(holdsSession(""))
    }

    @Test
    fun onlyTheSameAccountsNewCookiesAreFresher() {
        val current = "SAPISID=a; __Secure-3PAPISID=a; __Secure-3PSIDTS=old"
        assertTrue(isFresher("__Secure-3PSIDTS=new; SAPISID=a; __Secure-3PAPISID=a", current))
        assertFalse(isFresher("__Secure-3PSIDTS=old; SAPISID=a; __Secure-3PAPISID=a", current))
        assertFalse(isFresher("SAPISID=b; __Secure-3PAPISID=b; __Secure-3PSIDTS=new", current))
        // A saved jar that was cleared before this check comes back once the web view is signed in.
        assertTrue(isFresher(current, "__Secure-3PAPISID=a; __Secure-3PSIDTS=new"))
    }
}
