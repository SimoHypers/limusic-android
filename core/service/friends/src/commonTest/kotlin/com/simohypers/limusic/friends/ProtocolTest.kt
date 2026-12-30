package com.simohypers.limusic.friends

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Real lines from a local friends server, 2026-12-29. */
class ProtocolTest {
    private fun read(line: String) = wire.decodeFromString<ServerMessage>(line)

    private fun says(
        line: String,
        m: ClientMessage,
    ) = assertEquals(Json.parseToJsonElement(line), Json.parseToJsonElement(wire.encodeToString(m)))

    private val cover = "https://lh3.googleusercontent.com/y=w226"
    private val song = FriendTrack("dQw4w9WgXcQ", "A song", "Someone", cover)

    @Test
    fun whatTheServerSays() {
        val state =
            read(
                """{"type":"state","me":{"id":"bbK6G1DXYmdDrvVP","name":"Leo","face":{"tint":5,"cover":"https://lh3.googleusercontent.com/x=w226"},"sharing":true,"status":"on"},"friends":[{"id":"Q_fh6JAMKpls8cfQ","name":"Maya","face":{"tint":3},"shows":true,"status":"on"}],"items":[]}""",
            )
        assertEquals(
            ServerMessage.State(
                Me("bbK6G1DXYmdDrvVP", "Leo", Face(5, "https://lh3.googleusercontent.com/x=w226"), sharing = true),
                listOf(Friend("Q_fh6JAMKpls8cfQ", "Maya", Face(3), shows = true, status = Status.On)),
                emptyList(),
            ),
            state,
        )
        val friend =
            read(
                """{"type":"friend","friend":{"id":"Q_fh6JAMKpls8cfQ","name":"Maya","face":{"tint":3},"shows":true,"status":"dnd","note":"exam week","last":{"track":{"id":"dQw4w9WgXcQ","title":"A song","artist":"Someone","thumbnail":"https://lh3.googleusercontent.com/y=w226","duration_ms":0},"at":1798496635}}}""",
            )
        assertEquals(
            ServerMessage.Changed(
                Friend("Q_fh6JAMKpls8cfQ", "Maya", Face(3), true, Status.Dnd, "exam week", last = Played(song, 1798496635)),
            ),
            friend,
        )
        assertEquals(ServerMessage.FriendGone("bbK6G1DXYmdDrvVP"), read("""{"type":"friend_gone","id":"bbK6G1DXYmdDrvVP"}"""))
        assertEquals(
            ServerMessage.Presence("bbK6G1DXYmdDrvVP", Status.Idle),
            read("""{"type":"presence","id":"bbK6G1DXYmdDrvVP","status":"idle"}"""),
        )
        assertEquals(
            ServerMessage.Playing("Q_fh6JAMKpls8cfQ", now = Played(song, 1798496634)),
            read(
                """{"type":"playing","id":"Q_fh6JAMKpls8cfQ","now":{"track":{"id":"dQw4w9WgXcQ","title":"A song","artist":"Someone","thumbnail":"https://lh3.googleusercontent.com/y=w226","duration_ms":0},"at":1798496634}}""",
            ),
        )
        assertEquals(
            ServerMessage.Playing("Q_fh6JAMKpls8cfQ", last = Played(song.copy(thumbnail = null), 1798496635)),
            read(
                """{"type":"playing","id":"Q_fh6JAMKpls8cfQ","last":{"track":{"id":"dQw4w9WgXcQ","title":"A song","artist":"Someone","duration_ms":0},"at":1798496635}}""",
            ),
        )
        assertEquals(ServerMessage.Playing("Q_fh6JAMKpls8cfQ"), read("""{"type":"playing","id":"Q_fh6JAMKpls8cfQ"}"""))
        assertEquals(
            ServerMessage.Mine(Me("Q_fh6JAMKpls8cfQ", "Maya", Face(3), true, Status.Dnd, "exam week")),
            read("""{"type":"me","me":{"id":"Q_fh6JAMKpls8cfQ","name":"Maya","face":{"tint":3},"sharing":true,"status":"dnd","note":"exam week"}}"""),
        )
        assertEquals(ServerMessage.ItemGone("c4qlWsSu91Sk6faQ"), read("""{"type":"item_gone","id":"c4qlWsSu91Sk6faQ"}"""))
        assertEquals(ServerMessage.Pong, read("""{"type":"pong"}"""))
        assertEquals(ServerMessage.Bye("signed_out"), read("""{"type":"bye","reason":"signed_out","retry_after_s":0}"""))
    }

    @Test
    fun whatFriendsSend() {
        fun item(line: String) = assertIs<ServerMessage.Arrived>(read(line)).item
        assertEquals(
            Item("c4qlWsSu91Sk6faQ", "Q_fh6JAMKpls8cfQ", ItemKind.Song, song.copy(thumbnail = null), at = 1798496637),
            item(
                """{"type":"item","item":{"id":"c4qlWsSu91Sk6faQ","from":"Q_fh6JAMKpls8cfQ","kind":"song","track":{"id":"dQw4w9WgXcQ","title":"A song","artist":"Someone","duration_ms":0},"at":1798496637}}""",
            ),
        )
        assertEquals(
            Item("EMV-LW3Cwbm4VCtf", "bbK6G1DXYmdDrvVP", ItemKind.Knock, at = 1798496639),
            item("""{"type":"item","item":{"id":"EMV-LW3Cwbm4VCtf","from":"bbK6G1DXYmdDrvVP","kind":"knock","at":1798496639}}"""),
        )
        assertEquals(
            Item("_Z-CZkFbzHkVLjLx", "Q_fh6JAMKpls8cfQ", ItemKind.Room, invite = "K7QX2MAB", at = 1798496640),
            item("""{"type":"item","item":{"id":"_Z-CZkFbzHkVLjLx","from":"Q_fh6JAMKpls8cfQ","kind":"room","invite":"K7QX2MAB","at":1798496640}}"""),
        )
        assertEquals(
            Item("WxfDO6O3x8mVunBw", "bbK6G1DXYmdDrvVP", ItemKind.Friend, at = 1798496631),
            item("""{"type":"item","item":{"id":"WxfDO6O3x8mVunBw","from":"bbK6G1DXYmdDrvVP","kind":"friend","at":1798496631}}"""),
        )
    }

    @Test
    fun whatThisPhoneSays() {
        says("""{"type":"hello","v":1,"key":"<key>","app":"android/1.4.0","idle":false}""", ClientMessage.Hello(1, "<key>", "android/1.4.0", false))
        says(
            """{"type":"song","track":{"id":"dQw4w9WgXcQ","title":"A song","artist":"Someone","thumbnail":"https://lh3.googleusercontent.com/y=w226","duration_ms":0}}""",
            ClientMessage.Song(song),
        )
        says("""{"type":"stopped","forget":false}""", ClientMessage.Stopped(false))
        says("""{"type":"idle","on":true}""", ClientMessage.Idle(true))
        says("""{"type":"dismiss","id":"c4qlWsSu91Sk6faQ"}""", ClientMessage.Dismiss("c4qlWsSu91Sk6faQ"))
        says("""{"type":"ping"}""", ClientMessage.Ping)
    }

    @Test
    fun whatAnOlderAppDoesNotKnowIsSkipped() {
        assertEquals(ServerMessage.Unknown, read("""{"type":"poke","id":"x"}"""))
        val item = wire.decodeFromString<Item>("""{"id":"a","from":"b","kind":"playlist","at":1,"x":2}""")
        assertEquals(ItemKind.Unknown, item.kind)
    }

    /** The first message is all there is to start from: what cannot be read in it is left out, no more. */
    @Test
    fun oneEntryThatCannotBeReadIsLeftOut() {
        val state =
            assertIs<ServerMessage.State>(
                read(
                    """{"type":"state","me":{"id":"s","name":"Sam"},"friends":[{"id":"l","name":"Leo"},{"id":"x"},7,{"id":"m","name":"Maya","now":{"at":1}},{"id":"n","name":"Noor"}],"items":[{"id":"1","from":"l","kind":"song","at":"soon"},{"id":"2","from":"l","kind":"knock","at":2}]}""",
                ),
            )
        assertEquals(listOf("l", "n"), state.friends.map { it.id })
        assertEquals(listOf("2"), state.items.map { it.id })
    }

    @Test
    fun aStatusFromANewerAppReadsAsOnline() {
        assertEquals(Status.On, wire.decodeFromString<Status>("\"brb\""))
        assertEquals(Status.On, wire.decodeFromString<Me>("""{"id":"a","name":"b"}""").status)
        assertEquals(Status.Off, wire.decodeFromString<Friend>("""{"id":"a","name":"b"}""").status)
        assertEquals("""{"status":"off"}""", wire.encodeToString(Profile(status = Status.Off)))
    }

    @Test
    fun aCoverOnlyFromGoogle() {
        fun cover(url: String) = wire.decodeFromString<Face>("""{"tint":3,"cover":"$url"}""").cover
        assertNotNull(cover("https://lh3.googleusercontent.com/a"))
        assertNotNull(cover("https://yt3.ggpht.com/a"))
        assertNotNull(cover("https://i.ytimg.com/vi/x/hq.jpg"))
        for (url in listOf(
            "https://example.com/a.png",
            "http://i.ytimg.com/a",
            "file:///etc/passwd",
            "https://googleusercontent.com.evil.example/a",
            "https://evilytimg.com/a",
            "https://a@i.ytimg.com/a",
            "https://evil.example?.ytimg.com/a",
            "https://i.ytimg.com",
            "https://ytimg.com/a",
            "https://.ytimg.com/a",
            "https://a.b.googleusercontent.com/a",
            "https://a.googleusercontent.com/a",
            "https://s2.googleusercontent.com/a",
        )) {
            assertNull(cover(url), url)
        }
        val track = wire.decodeFromString<FriendTrack>("""{"id":"a","title":"b","artist":"c","thumbnail":"https://example.com/a.png"}""")
        assertNull(track.thumbnail)
    }

    @Test
    fun names() {
        assertEquals("Maya B", cleanName("  Maya   B "))
        assertEquals("مايا", cleanName("مايا"))
        assertNull(cleanName(""))
        assertNull(cleanName(" \n "))
        assertNull(cleanName("a\u202eb"))
        assertNull(cleanName("\u200b"))
        assertNull(cleanName("\u200d\u200c"))
        assertNotNull(cleanName("علی\u200cرضا"))
        assertNull(cleanName("x".repeat(25)))
        assertEquals("名".repeat(24), cleanName("名".repeat(24)))
        // 24 of them, though each is two chars here.
        assertNotNull(cleanName("😭".repeat(24)))
    }

    @Test
    fun notes() {
        assertEquals("exam week 😭", cleanNote("  exam week 😭 "))
        assertEquals("", cleanNote(" "))
        assertNull(cleanNote("x".repeat(81)))
        assertNull(cleanNote("a\u202eb"))
    }

    @Test
    fun codesAsPeopleTypeThem() {
        assertEquals("K7QM2XPT9A", cleanCode(" k7qm2-xpt9a "))
        assertEquals("0111", cleanCode("o1il"))
    }

    @Test
    fun aFriendLinkInEveryForm() {
        for (link in listOf(
            "https://limusic.app/friend/#K7QM2XPT9A",
            " https://limusic.app/friend#K7QM2-XPT9A ",
            "http://limusic.app/friend/#k7qm2xpt9a",
            "limusic://friend/K7QM2XPT9A",
            "limusic://friend/K7QM2XPT9A/",
        )) {
            assertEquals("K7QM2XPT9A", codeInLink(link), link)
        }
        for (link in listOf(
            "https://limusic.app/friend/",
            "https://limusic.app/listen/#K7QM2XPT9A",
            "https://limusic.app.evil.example/friend/#K7QM2XPT9A",
            "limusic://friend/K7QM",
            "K7QM2XPT9A",
        )) {
            assertNull(codeInLink(link), link)
        }
        assertEquals("K7QM2XPT9A", codeInLink(friendLink("K7QM2XPT9A")))
    }

    @Test
    fun onlySongsOthersCanPlay() {
        assertTrue(isYouTubeId("dQw4w9WgXcQ"))
        assertFalse(isYouTubeId("LOCAL:12345"))
        assertFalse(isYouTubeId("dQw4w9WgXc"))
    }
}
