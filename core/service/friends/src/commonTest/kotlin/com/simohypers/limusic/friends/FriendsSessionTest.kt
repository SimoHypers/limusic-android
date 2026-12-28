package com.simohypers.limusic.friends

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.ServerSocket
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class Memory(
    var account: String? = null,
) : AccountStore {
    override suspend fun read() = account

    override suspend fun write(account: String) {
        this.account = account
    }
}

class FriendsSessionTest {
    private val scopes = mutableListOf<CoroutineScope>()
    private val dirs = mutableListOf<File>()

    /** Added to every session's clock. */
    @Volatile
    private var skipped = 0L

    @AfterTest
    fun end() {
        scopes.forEach { it.cancel() }
        dirs.forEach { it.deleteRecursively() }
    }

    private fun dir() = Files.createTempDirectory("friends").toFile().also { dirs += it }

    private fun session(
        store: Memory,
        dir: File = dir(),
        server: String = "http://127.0.0.1:9",
    ): FriendsSession {
        val scope = CoroutineScope(Dispatchers.IO).also { scopes += it }
        return FriendsSession(server, "android/test", "test", store, dir, { System.nanoTime() / 1_000_000 + skipped }, HttpClient(CIO), scope)
    }

    private suspend fun until(
        what: String,
        f: () -> Boolean,
    ) {
        repeat(200) {
            if (f()) return
            delay(25)
        }
        error("never: $what")
    }

    private val song = Played(FriendTrack("AAAAAAAAAAA", "T", "A"), 1)

    private fun item(
        id: String,
        at: Long,
        kind: ItemKind = ItemKind.Song,
        track: String? = "BBBBBBBBBBB",
    ) = Item(id, "m", kind, track?.let { FriendTrack(it, "T", "A") }, at = at)

    private fun state(vararg items: Item) =
        ServerMessage.State(
            Me("s", "Sam", sharing = true),
            listOf(Friend("l", "leo", last = song, status = Status.On, note = "hey"), Friend("m", "Maya", now = song)),
            items.toList(),
        )

    /** The list as it was is there before the server answers, and holds nobody's songs. */
    @Test
    fun theCacheHasFriendsAndNoSongs() =
        runBlocking {
            val (store, dir) = Memory("""{"key":"k"}""") to dir()
            val s = session(store, dir)
            until("signed in") { s.view.value.signedIn }
            s.onMessage(state(), "k")
            s.onMessage(ServerMessage.Arrived(item("i", 5)), "k")
            assertEquals(1, s.view.value.unseen)
            assertEquals(listOf("m"), s.view.value.listening)
            s.markSeen()
            assertEquals(0, s.view.value.unseen)
            val file = File(dir, "list.json")
            until("written") { file.exists() && "\"seen\":5" in file.readText() }
            assertFalse("AAAAAAAAAAA" in file.readText())
            assertFalse("hey" in file.readText())

            val again = session(store, dir)
            until("signed in again") { again.view.value.signedIn }
            val v = again.view.value
            assertTrue(v.phase == Phase.Connecting || v.phase == Phase.Offline)
            assertEquals(Triple(2, 1, 0), Triple(v.friends.size, v.items.size, v.unseen))
            assertTrue(v.friends.all { it.status == Status.Off && it.note.isEmpty() })
            // Someone who is removed takes what they sent along.
            again.onMessage(ServerMessage.FriendGone("m"), "k")
            assertEquals(emptyList(), again.view.value.items)

            // A restored backup brought another profile: the list is not theirs.
            store.account = """{"key":"other"}"""
            val other = session(store, dir)
            until("the other profile") { other.view.value.signedIn }
            assertEquals(emptyList(), other.view.value.friends)
        }

    @Test
    fun aNewerItemTakesTheOldOnesPlace() =
        runBlocking {
            val s = session(Memory("""{"key":"k"}"""))
            until("signed in") { s.view.value.signedIn }
            s.onMessage(state(item("1", 1)), "k")
            s.onMessage(ServerMessage.Arrived(item("2", 2)), "k")
            s.onMessage(ServerMessage.Arrived(item("3", 3, track = "CCCCCCCCCCC")), "k")
            s.onMessage(ServerMessage.Arrived(item("4", 4, ItemKind.Knock, null)), "k")
            s.onMessage(ServerMessage.Arrived(item("5", 5, ItemKind.Unknown, null)), "k")
            assertEquals(listOf("4", "3", "2"), s.view.value.items.map { it.id })
            // Put away with the server out of reach: its next list does not bring it back.
            s.dismiss("3")
            assertEquals(listOf("4", "2"), s.view.value.items.map { it.id })
            s.onMessage(state(item("2", 2), item("3", 3, track = "CCCCCCCCCCC")), "k")
            assertEquals(listOf("2"), s.view.value.items.map { it.id })
        }

    /** What a socket of a profile that is gone still brings is not about the one here now. */
    @Test
    fun anotherProfilesSocketChangesNothing() =
        runBlocking {
            val s = session(Memory("""{"key":"new"}"""))
            until("signed in") { s.view.value.signedIn }
            s.onMessage(state(item("1", 1)), "old")
            assertEquals(emptyList(), s.view.value.friends)
        }

    /** Signed out while a request is on its way: what comes back is not written into the next profile. */
    @Test
    fun anAnswerForAProfileThatLeftIsDropped() =
        runBlocking {
            ServerSocket(0).use { server ->
                val store = Memory("""{"key":"old"}""")
                val s = session(store, server = "http://127.0.0.1:${server.localPort}")
                until("signed in") { s.view.value.signedIn }

                fun answer(
                    status: String,
                    body: String,
                ) = async(Dispatchers.IO) {
                    server.accept().also {
                        val seen = StringBuilder()
                        val from = it.getInputStream()
                        while (!seen.endsWith("\r\n\r\n")) seen.append(from.read().toChar())
                    } to "HTTP/1.1 $status\r\ncontent-length: ${body.length}\r\nconnection: close\r\n\r\n$body"
                }
                val late = answer("200 OK", """{"recovery":"OLD"}""")
                val asked = async(Dispatchers.IO) { runCatching { s.newRecovery() } }
                val (held, words) = late.await()
                val deleted = answer("204 No Content", "")
                val delete = async(Dispatchers.IO) { s.delete() }
                deleted.await().let { (c, w) -> c.use { it.getOutputStream().write(w.toByteArray()) } }
                delete.await()
                held.use { it.getOutputStream().write(words.toByteArray()) }
                assertEquals("signed_out", (asked.await().exceptionOrNull() as FriendsError).code)
                assertNull(s.recovery())
                assertEquals("", store.account)
            }
        }

    @Test
    fun aNewSongKeepsAFriendsPlace() {
        fun on(vararg at: Pair<String, Long>) = at.map { (id, t) -> Friend(id, id, now = song.copy(at = t)) }
        val first = inOrder(emptyList(), on("leo" to 1, "maya" to 2))
        assertEquals(listOf("maya", "leo"), first)
        // Leo's next song moves nothing, Noor comes in front, Maya stops.
        val next = inOrder(first, on("leo" to 5, "maya" to 2, "noor" to 4))
        assertEquals(listOf("noor", "maya", "leo"), next)
        assertEquals(listOf("noor", "leo"), inOrder(next, on("leo" to 5, "noor" to 4)))
    }

    @Test
    fun aFaceForWhoIsHereAndWhoLeftSomething() {
        val friends =
            listOf(
                Friend("ava", "Ava", status = Status.Idle),
                Friend("leo", "Leo", status = Status.On, now = song),
                Friend("sam", "Sam"),
                Friend("tom", "Tom"),
            )
        val items =
            listOf(
                Item("1", "sam", ItemKind.Song, song.track, at = 5),
                Item("2", "tom", ItemKind.Friend, at = 6),
                Item("3", "leo", ItemKind.Knock, at = 7),
            )
        val v = FriendsView(friends = friends, items = items, listening = inOrder(emptyList(), friends))
        // A new friend waits for nothing.
        assertEquals(listOf("leo", "ava", "sam"), v.faces().map { it.id })
        assertEquals(listOf("1", "3"), v.waiting.map { it.id })
        // Played: no bell and no face for it.
        val played = v.copy(items = items.drop(1))
        assertEquals(listOf("leo", "ava"), played.faces().map { it.id })
        assertTrue(played.wants("leo") && !played.wants("sam"))
    }

    /**
     * Two phones and a real server on this machine; skipped without one:
     * `LIMUSIC_FRIENDS_SERVER=http://127.0.0.1:8082 ./gradlew :friends:testAndroidHostTest`.
     */
    @Test
    fun twoPhonesAndAServer() =
        runBlocking {
            val server = System.getenv("LIMUSIC_FRIENDS_SERVER") ?: return@runBlocking
            check(server.startsWith("http://127.0.0.1:")) { "never the live one" }
            val sam = session(Memory(), server = server)
            val maya = session(Memory(), server = server)
            sam.setForeground(true)
            maya.setForeground(true)
            sam.create("Sam", Face(2), sharing = true)
            maya.create("Maya", Face(), sharing = true)
            val code = sam.link().code
            assertEquals("Sam", maya.look(code).name)
            assertEquals("Sam", maya.add(code).name)
            assertEquals("already", assertFailsWith<FriendsError> { maya.add(code) }.code)
            until("both on") {
                val (s, m) = sam.view.value to maya.view.value
                s.phase == Phase.On && s.friends.size == 1 && s.unseen == 1 && m.phase == Phase.On && m.friends.firstOrNull()?.status == Status.On
            }
            val samId = maya.view.value.friends[0].id

            sam.song(FriendTrack("AAAAAAAAAAA", "T", "A"))
            sam.playing(true)
            skipped += COUNTS
            sam.playing(true)
            until("Maya sees the song") { maya.view.value.friends[0].now?.track?.id == "AAAAAAAAAAA" }
            sam.setSharing(false)
            until("and nothing with sharing off") { maya.view.value.friends[0].let { it.now == null && it.last == null } }
            sam.setSharing(true)
            until("and the song again") { maya.view.value.friends[0].now != null }
            sam.song(null)

            // A picture of their own, as small as a JPEG gets; the next one takes its place.
            for (side in 1..2) {
                val jpeg = byteArrayOf(-1, -40, -1, -32, 0, 4, 1, 1, -1, -64, 0, 11, 8, 0, side.toByte(), 0, side.toByte(), 1, 0, 0, 0, -1, -39)
                sam.setPhoto(jpeg)
                assertTrue(sam.photo(sam.view.value.me.face)!!.readBytes().contentEquals(jpeg))
                until("Maya has the picture") {
                    maya.view.value.friends[0].face.let { it.photo == sam.view.value.me.face.photo && maya.photo(it)?.readBytes()?.contentEquals(jpeg) == true }
                }
            }
            until("and only the new one") { maya.view.value.photos.size == 1 }
            sam.setFace(Face(3))
            until("a colour takes it away") { maya.view.value.friends[0].face == Face(3) }

            sam.setNote(" exam  week ")
            sam.setStatus(Status.Dnd)
            until("a status and its line") { maya.view.value.friends[0].let { it.status == Status.Dnd && it.note == "exam week" } }
            sam.setStatus(Status.Off)
            until("invisible") { maya.view.value.friends[0].status == Status.Off }

            val ids = maya.sendSong(listOf(samId), FriendTrack("BBBBBBBBBBB", "T", "A"))
            until("a song arrives") { sam.view.value.waiting.size == 1 }
            maya.unsend(ids)
            until("and is taken back") { sam.view.value.waiting.isEmpty() }
            sam.dismiss(sam.view.value.items[0].id)
            assertEquals(emptyList(), sam.view.value.items)

            // A second device of Sam's, which then signs itself out.
            val (kept, tablet) = Memory().let { it to session(it, server = server) }
            tablet.setForeground(true)
            tablet.claim(sam.deviceCode())
            until("the tablet knows Maya") { tablet.view.value.friends.size == 1 }
            assertEquals(listOf("Android", "Android"), sam.devices().map { it.name })
            tablet.signOut()
            assertEquals(Phase.Off to 1, tablet.view.value.phase to sam.devices().size)
            assertEquals("", kept.account)
            tablet.recover(sam.recovery()!!)
            assertEquals("Sam", tablet.view.value.me.name)
            until("the tablet is on") { tablet.view.value.phase == Phase.On }

            sam.delete()
            until("gone everywhere") {
                maya.view.value.friends.isEmpty() && tablet.view.value.let { it.phase == Phase.Off && it.signedOut }
            }
            maya.delete()
        }
}
