package com.simohypers.limusic.friends

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64
import java.util.Collections
import kotlin.concurrent.thread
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
    /** While there is one, a write waits for it. */
    var slow: CompletableDeferred<Unit>? = null

    @Volatile
    var writing = false

    override suspend fun read() = account

    override suspend fun write(account: String) {
        writing = true
        slow?.await()
        writing = false
        this.account = account
    }
}

/** Listen Together without a server: what was asked of it. */
private class FakeRooms(
    private val here: String = "",
) : Rooms {
    override var inRoom = false
    val joined = mutableListOf<Pair<String, String>>()
    val expected = mutableListOf<String>()

    override suspend fun open(name: String) = "ABCD2345".also { inRoom = true }

    override suspend fun join(
        invite: String,
        name: String,
    ) {
        joined += invite to name
        inRoom = true
    }

    override suspend fun knows(invite: String) = invite.substringAfter('@', "").let { it.isEmpty() || it == here }

    override fun expect(names: List<String>) {
        expected += names
    }
}

/**
 * A friends server of a few lines. A socket gets [says] after its hello and stays open; everything else
 * is [answered] as status and body, asked with the method, the path and the body.
 */
private class FakeServer(
    private val says: () -> List<String> = { emptyList() },
    private val answered: (String) -> Pair<Int, String>,
) : AutoCloseable {
    private val server = ServerSocket(0)
    val url = "http://127.0.0.1:${server.localPort}"
    val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())

    init {
        thread(isDaemon = true) {
            while (true) {
                val c = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { c.use(::serve) } }
            }
        }
    }

    private fun serve(c: Socket) {
        val from = c.getInputStream()
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) head.append(from.read().also { if (it < 0) return }.toChar())
        val lines = head.lines()

        fun header(name: String) = lines.find { it.startsWith("$name:", ignoreCase = true) }?.substringAfter(':')?.trim()
        val (method, path) = lines[0].split(' ')
        val to = c.getOutputStream()
        if (path == "/ws") {
            val proof = MessageDigest.getInstance("SHA-1").digest((header("sec-websocket-key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())
            to.write("HTTP/1.1 101 Switching Protocols\r\nupgrade: websocket\r\nconnection: upgrade\r\nsec-websocket-accept: ${Base64.getEncoder().encodeToString(proof)}\r\n\r\n".toByteArray())
            from.read()
            for (text in says().map { it.toByteArray() }) to.write(byteArrayOf(-127, 126, (text.size shr 8).toByte(), text.size.toByte()) + text)
            while (from.read() >= 0) Unit
            return
        }
        val body = String(from.readNBytes(header("content-length")?.toInt() ?: 0))
        asked += "$method $path $body".trim()
        val (status, answer) = answered("$method $path $body".trim())
        to.write("HTTP/1.1 $status x\r\ncontent-length: ${answer.toByteArray().size}\r\nconnection: close\r\n\r\n$answer".toByteArray())
    }

    override fun close() = server.close()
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
        rooms: Rooms = FakeRooms(),
    ): FriendsSession {
        val scope = CoroutineScope(Dispatchers.IO).also { scopes += it }
        // Android's own look at a picture is not there in a test.
        val isSmall = { jpeg: ByteArray -> jpeg.decodeToString() != "huge" }
        return FriendsSession(server, "android/test", "test", store, rooms, dir, { System.nanoTime() / 1_000_000 + skipped }, isSmall, HttpClient(CIO), scope)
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
                s.onMessage(state(), "old")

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
                val refused = answer("500 Internal Server Error", "")
                val hidden = async(Dispatchers.IO) { runCatching { s.setSharing(false) } }
                val (heldToo, no) = refused.await()
                val deleted = answer("204 No Content", "")
                val delete = async(Dispatchers.IO) { s.delete() }
                deleted.await().let { (c, w) -> c.use { it.getOutputStream().write(w.toByteArray()) } }
                delete.await()
                held.use { it.getOutputStream().write(words.toByteArray()) }
                assertEquals("signed_out", (asked.await().exceptionOrNull() as FriendsError).code)
                assertNull(s.recovery())
                assertEquals("", store.account)
                // Nor is what was shown at once put back into it.
                heldToo.use { it.getOutputStream().write(no.toByteArray()) }
                assertTrue(hidden.await().isFailure)
                assertEquals(Me(), s.view.value.me)
            }
        }

    /** The server ends a sign-in, by mistake or from another device: the way back stays, until the user leaves. */
    @Test
    fun signedOutKeepsTheWayBack() =
        runBlocking {
            val bye = """{"type":"bye","reason":"signed_out","retry_after_s":0}"""
            var found = false
            val server =
                FakeServer({ listOf(bye) }) {
                    if (found) 200 to """{"key":"new","me":{"id":"s","name":"Sam"}}""" else 404 to """{"error":"gone"}"""
                }
            server.use {
                val store = Memory("""{"key":"old","recovery":"K7QM"}""")
                val s = session(store, server = server.url)
                s.setForeground(true)
                until("signed out") { s.view.value.signedOut }
                assertTrue(s.view.value.canReturn && !s.view.value.signedIn)
                assertEquals("""{"recovery":"K7QM"}""", store.account)

                // The same after a start of the app, and a no from the server takes nothing away.
                val again = session(store, server = server.url)
                until("still knows the way back") { again.view.value.canReturn }
                assertEquals("gone", assertFailsWith<FriendsError> { again.signInAgain() }.code)
                assertTrue(again.view.value.canReturn)
                found = true
                again.signInAgain()
                assertEquals("Sam", again.view.value.me.name)
                assertEquals("""{"key":"new","recovery":"K7QM"}""", store.account)
                assertTrue("K7QM" in server.asked.last())

                // Signing out is the user's own word, also when the server was quicker.
                s.signOut()
                assertEquals("" to FriendsView(), store.account to s.view.value)
            }
        }

    /** Without a code there is no way back to offer. */
    @Test
    fun signedOutWithoutACode() =
        runBlocking {
            FakeServer({ listOf("""{"type":"bye","reason":"signed_out"}""") }) { 500 to "" }.use { server ->
                val store = Memory("""{"key":"old"}""")
                val s = session(store, server = server.url)
                s.setForeground(true)
                until("signed out") { s.view.value.signedOut }
                assertFalse(s.view.value.canReturn)
                assertEquals("", store.account)
            }
        }

    /** Signing out is never refused: without the server it happens here, and says so. */
    @Test
    fun signingOutNeedsNoServer() =
        runBlocking {
            val store = Memory("""{"key":"k","recovery":"K7QM"}""")
            val s = session(store)
            until("signed in") { s.view.value.signedIn }
            assertFalse(s.signOut())
            assertEquals("" to FriendsView(), store.account to s.view.value)
        }

    /** The key in a backup is another phone's: this one asks for its own before it goes in, once. */
    @Test
    fun aRestoredBackupGetsItsOwnKey() =
        runBlocking {
            val backup = """{"key":"old","recovery":"K7QM"}"""
            assertEquals(backup, restoredAccount(backup, backup))
            val newer = backup.replace("K7QM", "NEWR")
            assertEquals(newer, restoredAccount(backup, newer), "our own, with the code it has by now")
            var there = false
            val state = """{"type":"state","me":{"id":"s","name":"Sam"},"friends":[],"items":[]}"""
            val server =
                FakeServer({ listOf(state) }) { if (there) 200 to """{"key":"own","me":{"id":"s","name":"Sam"}}""" else 503 to "" }
            server.use {
                val store = Memory(restoredAccount(backup, ""))
                // Not reached: the copied key works for now.
                val s = session(store, server = server.url)
                s.setForeground(true)
                until("in with the copied key") { s.view.value.phase == Phase.On }
                assertTrue("copied" in store.account!!)

                there = true
                val again = session(store, server = server.url)
                again.setForeground(true)
                until("a key of its own") { store.account == """{"key":"own","recovery":"K7QM"}""" }
                until("in with it") { again.view.value.phase == Phase.On }
                assertEquals(2, server.asked.size)
            }
        }

    /** Looking at the old recovery code while the new one is still being written down does not bring the old one back. */
    @Test
    fun aNewCodeStaysTheNewOne() =
        runBlocking {
            FakeServer { 200 to """{"recovery":"NEW"}""" }.use { server ->
                val store = Memory("""{"key":"k","recovery":"OLD","unread":true}""")
                val s = session(store, server = server.url)
                until("signed in") { s.view.value.signedIn }
                val slow = CompletableDeferred<Unit>().also { store.slow = it }
                val asked = async(Dispatchers.IO) { s.newRecovery() }
                until("being written") { store.writing }
                val read = async(Dispatchers.IO) { s.codeRead() }
                delay(50)
                slow.complete(Unit)
                asked.await()
                read.await()
                assertEquals("NEW" to """{"key":"k","recovery":"NEW"}""", s.recovery() to store.account)
            }
        }

    /** Signed out while a restored profile gets its own key: that ends the try, and the next profile still goes in. */
    @Test
    fun aKeyForAProfileThatLeftIsNoHarm() =
        runBlocking {
            val state = """{"type":"state","me":{"id":"s","name":"Sam"},"friends":[],"items":[]}"""
            val given = CompletableDeferred<Unit>()
            val server =
                FakeServer({ listOf(state) }) {
                    when {
                        !given.isCompleted && "K7QM" in it -> {
                            runBlocking { given.await() }
                            200 to """{"key":"own","me":{"id":"s","name":"Sam"}}"""
                        }
                        "K7QM" in it -> 200 to """{"key":"next","me":{"id":"s","name":"Sam"}}"""
                        else -> 500 to ""
                    }
                }
            server.use {
                val store = Memory("""{"key":"old","recovery":"K7QM","copied":true}""")
                val s = session(store, server = server.url)
                s.setForeground(true)
                until("asked for a key") { server.asked.isNotEmpty() }
                val slow = CompletableDeferred<Unit>().also { store.slow = it }
                val out = async(Dispatchers.IO) { s.signOut() }
                until("signing out") { store.writing }
                given.complete(Unit)
                delay(200)
                slow.complete(Unit)
                out.await()
                assertFalse(s.view.value.signedIn)
                s.recover("K7QM")
                until("in with the next one") { s.view.value.phase == Phase.On }
            }
        }

    /** Off holds with a server that does not take it, over a restart too, and is told again. Only an on goes back. */
    @Test
    fun offStaysOff() =
        runBlocking {
            var takes = false
            var sharing = true
            var status = "on"
            val state = """{"type":"state","me":{"id":"s","name":"Sam","sharing":true},"friends":[{"id":"l","name":"Leo","shows":true}],"items":[]}"""
            val server =
                FakeServer({ listOf(state) }) {
                    if (takes && "sharing" in it) sharing = "true" in it
                    if (takes && "status" in it) status = if ("off" in it) "off" else "on"
                    when {
                        !takes -> 500 to ""
                        "/v1/friends/" in it -> 204 to ""
                        else -> 200 to """{"id":"s","name":"Sam","sharing":$sharing,"status":"$status"}"""
                    }
                }
            server.use {
                val (store, dir) = Memory("""{"key":"k"}""") to dir()
                val s = session(store, dir, server.url)
                until("signed in") { s.view.value.signedIn }
                s.onMessage(state(), "k")
                s.onMessage(ServerMessage.Changed(Friend("l", "leo", shows = true)), "k")
                assertEquals("unheard", assertFailsWith<FriendsError> { s.setSharing(false) }.code)
                assertEquals("unheard", assertFailsWith<FriendsError> { s.setStatus(Status.Off) }.code)
                assertEquals("unheard", assertFailsWith<FriendsError> { s.setShows("l", false) }.code)

                fun kept() = runCatching { File(dir, "list.json").readText() }.getOrDefault("").substringAfter("unheard", "")

                fun off(v: FriendsView) = listOf(!v.me.sharing, v.me.status == Status.Off, v.friend("l")?.shows == false)
                val all = listOf(true, true, true)
                assertEquals(all, off(s.view.value))
                assertFailsWith<FriendsError> { s.setSharing(true) }
                assertEquals(all, off(s.view.value), "an on that failed goes back")
                until("written down") { listOf("status", "sharing", "\"l\"").all { it in kept() } }

                // After a start the server still says on.
                server.asked.clear()
                takes = true
                val again = session(store, dir, server.url)
                again.setForeground(true)
                until("told again") { server.asked.size == 3 }
                assertEquals(setOf("""PATCH /v1/me {"sharing":false}""", """PATCH /v1/me {"status":"off"}""", """PATCH /v1/friends/l {"shows":false}"""), server.asked.toSet())
                assertEquals(all, off(again.view.value))

                // It knows now: what it says from here on counts, as from the user's computer.
                until("heard") { kept().isEmpty() }
                again.onMessage(ServerMessage.Mine(Me("s", "Sam", sharing = true)), "k")
                assertTrue(again.view.value.me.sharing)
            }
        }

    /** A picture is measured before it is kept, and the others come all the same. */
    @Test
    fun aHugePictureIsNotKept() =
        runBlocking {
            FakeServer { 200 to if ("/one" in it) "huge" else "small" }.use { server ->
                val s = session(Memory("""{"key":"k"}"""), server = server.url)
                until("signed in") { s.view.value.signedIn }
                val friends = listOf(Friend("l", "Leo", Face(photo = "one")), Friend("m", "Maya", Face(photo = "two")))
                s.onMessage(state().copy(friends = friends), "k")
                until("Maya's is here") { s.photo(friends[1].face) != null }
                assertEquals(2, server.asked.size)
                assertNull(s.photo(friends[0].face))
            }
        }

    /** Only the room the user asked for is gone into by itself, and only on a server they use. */
    @Test
    fun onlyTheRoomOneAskedForOpensByItself() =
        runBlocking {
            ServerSocket(0).use { server ->
                val yes = "HTTP/1.1 202 Accepted\r\ncontent-length: 13\r\nconnection: close\r\n\r\n{\"ids\":[\"x\"]}"
                launch(Dispatchers.IO) {
                    while (true) {
                        val c = runCatching { server.accept() }.getOrNull() ?: break
                        c.use {
                            val from = it.getInputStream().bufferedReader()
                            var length = 0
                            while (true) {
                                val line = from.readLine()
                                if (line.isNullOrEmpty()) break
                                if (line.startsWith("content-length:", ignoreCase = true)) length = line.substringAfter(':').trim().toInt()
                            }
                            repeat(length) { from.read() }
                            it.getOutputStream().write(yes.toByteArray())
                        }
                    }
                }
                val rooms = FakeRooms(here = "my.server")
                val s = session(Memory("""{"key":"k"}"""), server = "http://127.0.0.1:${server.localPort}", rooms = rooms)
                until("signed in") { s.view.value.signedIn }
                s.onMessage(state(), "k")
                val told = Collections.synchronizedList(mutableListOf<String>())
                val listening = launch(Dispatchers.IO) { s.arrivals.collect { told += it.id } }
                delay(100)

                fun room(
                    id: String,
                    from: String,
                    invite: String,
                ) = s.onMessage(ServerMessage.Arrived(Item(id, from, ItemKind.Room, invite = invite, at = 1)), "k")

                room("1", "l", "ROOM1111")
                until("told of a room nobody asked for") { told == listOf("1") }

                s.knock("l")
                assertEquals(setOf("l"), s.view.value.asked.keys)
                room("2", "m", "ROOM2222")
                until("somebody else's is only told") { told == listOf("1", "2") }
                room("3", "l", "ROOM3333@else.where")
                until("as is one on another server") { told == listOf("1", "2", "3") }
                assertEquals(emptyList(), rooms.joined)

                s.knock("l")
                skipped += KNOCK_LASTS + 1
                room("4", "l", "ROOM4444")
                until("and one that comes too late") { told == listOf("1", "2", "3", "4") }

                s.knock("l")
                room("5", "l", "ROOM5555@my.server")
                until("this one opens") { rooms.joined == listOf("ROOM5555@my.server" to "Sam") }
                until("and waits no longer") { s.view.value.items.none { it.id == "5" } }
                rooms.inRoom = false

                s.knock("l")
                s.onMessage(state().copy(items = listOf(Item("7", "l", ItemKind.Room, invite = "ROOM7777", at = 2))), "k")
                until("so does one from while the phone was away") { rooms.joined.last().first == "ROOM7777" }
                assertEquals(4, told.size)
                assertEquals("in_room", assertFailsWith<FriendsError> { s.knock("l") }.code)

                s.letIn(Item("6", "m", ItemKind.Knock, at = 1))
                assertEquals(listOf("Maya"), rooms.expected)

                rooms.inRoom = false
                room("8", "l", "ROOM8888")
                until("told of one more") { told.last() == "8" }
                s.dismiss("8")
                s.knock("l")
                s.onMessage(state().copy(items = listOf(Item("8", "l", ItemKind.Room, invite = "ROOM8888", at = 3))), "k")
                s.onMessage(ServerMessage.Arrived(item("9", 4)), "old")
                delay(200)
                assertEquals("ROOM7777", rooms.joined.last().first, "one that was put away stays shut")
                assertEquals("8", told.last(), "nobody hears of another profile's")
                listening.cancel()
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
            val samsRooms = FakeRooms()
            val sam = session(Memory(), server = server, rooms = samsRooms)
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

            // Sam asks to listen along, Maya lets him in, and his phone goes there by itself.
            sam.knock(maya.view.value.me.id)
            until("Maya is asked") { maya.view.value.waiting.any { it.kind == ItemKind.Knock } }
            maya.letIn(maya.view.value.waiting.first { it.kind == ItemKind.Knock })
            until("Sam is in") { samsRooms.joined == listOf("ABCD2345" to "Sam") }
            until("and nothing waits") { sam.view.value.waiting.isEmpty() && maya.view.value.waiting.isEmpty() }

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
