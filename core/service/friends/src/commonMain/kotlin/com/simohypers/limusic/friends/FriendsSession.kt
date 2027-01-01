package com.simohypers.limusic.friends

import com.simohypers.limusic.common.Connectivity
import com.simohypers.limusic.ktorext.getEngine
import com.simohypers.limusic.logger.Logger
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.timeout
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.http.HttpMethod
import io.ktor.http.isSuccess
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.io.File
import kotlin.random.Random

private const val TAG = "Friends"

private const val PING = 45_000L

/** Two missed pongs plus slack. */
private const val SILENCE = 110_000L

/** How long a socket gets to answer a ping after the phone changed networks. */
private const val NETWORK_CHANGE_LIMIT = 10_000L

/** The socket stays this long after the app left the screen and the music stopped. */
private const val CLOSE_AFTER = 30_000L

private const val ANSWER_LIMIT = 15_000L

/** How often the server is told again what was switched off, while it does not take it. */
private const val TELL_AGAIN = 5 * 60_000L

/** How long somebody is asked whether the user can listen along. */
internal const val KNOCK_LASTS = 5 * 60_000L

/** What a request failed with: a code from the server, `offline`, or `internal`. `unheard` is an off that holds here only. */
class FriendsError(
    val code: String,
) : Exception(code)

/** Who this phone is signed in as. A credential: never logged, never shown but on request. */
@Serializable
private class Account(
    /** None once the server ended the sign-in. What is left is the way back. */
    val key: String? = null,
    /** A device signed in with another's code has none until it asks for a new one. */
    val recovery: String? = null,
    /** Out of a backup, so the key is another device's too ([FriendsSession.ownKey]). */
    val copied: Boolean = false,
    /** Made here, and the user has not looked at the recovery code since ([FriendsView.keepCode]). */
    val unread: Boolean = false,
)

private inline fun <reified T> read(raw: String?): T? =
    raw?.takeIf { it.isNotBlank() }?.let { runCatching { wire.decodeFromString<T>(it) }.getOrNull() }

/**
 * What to keep of the account in a [backup] and the one that is [here]. One that signs in to nothing never
 * takes the place of ours: its key is the only way in.
 */
fun restoredAccount(
    backup: String,
    here: String,
): String {
    val theirs = read<Account>(backup)
    return when {
        here.isNotBlank() && (backup.isBlank() || theirs != null && theirs.key == null) -> here
        // Ours as it was then: its recovery code may have been replaced since.
        theirs?.key != null && theirs.key == read<Account>(here)?.key -> here
        // Without the code there is no other key to be had.
        theirs?.key == null || theirs.recovery == null -> backup
        else -> wire.encodeToString(Account(theirs.key, theirs.recovery, copied = true, unread = theirs.unread))
    }
}

/** Where the account is kept: a blank one is none. */
interface AccountStore {
    suspend fun read(): String?

    suspend fun write(account: String)
}

/** Listen Together, as far as friends need it. What fails throws a [FriendsError]. */
interface Rooms {
    val inRoom: Boolean

    /** The invite to the room this phone is in. Without one it opens a room as [name]. */
    suspend fun open(name: String): String

    /** Goes into the room of [invite] as [name]. */
    suspend fun join(
        invite: String,
        name: String,
    )

    /** Whether [invite] is on a server the user uses anyway: another one is theirs to agree to. */
    suspend fun knows(invite: String): Boolean

    /** Who comes into this phone's room by one of [names] was invited, and is not asked about. */
    fun expect(names: List<String>)
}

/** The list as it last was. Without anybody's songs: what friends play is on no disk, theirs or ours. */
@Serializable
private data class Cache(
    /** Whose list it is ([Account.key]'s hash): a restored backup can bring another profile. */
    val owner: Int,
    val me: Me,
    val friends: List<Friend>,
    val items: List<Item>,
    val seen: Long,
    val unheard: Set<String> = emptySet(),
)

/** Something about what friends see that can be [off]. A friend's goes by their id. */
private class Switch<T>(
    val name: String,
    val off: T,
    val of: (FriendsView) -> T?,
    val set: (FriendsView, T) -> FriendsView,
    val tell: suspend (T) -> Unit,
) {
    fun isOff(v: FriendsView) = of(v) == off

    fun turnedOff(v: FriendsView) = set(v, off)
}

/**
 * Friends: what they play right now, and songs sent to each other. The same server and the same
 * profiles as Limusic desktop's, whose `crates/core/src/friends.rs` this follows.
 *
 * Everything goes through our own server, and nothing here ever asks YouTube for anything. No
 * profile, no connection. What friends hear about is decided here, not on the server ([Presence]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FriendsSession(
    server: String,
    private val version: String,
    userAgent: String,
    private val store: AccountStore,
    private val rooms: Rooms,
    /** For the list and the pictures. No backup takes it. */
    private val dir: File,
    /** Monotonic ms that go on in deep sleep. */
    private val now: () -> Long,
    /** Whether a picture from the server is as small as it has to be. No other is kept. */
    private val isSmall: (ByteArray) -> Boolean,
    client: HttpClient = HttpClient(getEngine()),
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val server = server.ifBlank { DEFAULT_SERVER }.trimEnd('/')
    private val http =
        client.config {
            install(UserAgent) { agent = userAgent }
            install(WebSockets)
            install(HttpTimeout)
        }

    // Guarded by `lock`, as everything down to the channels is. `_view` is written only by `change`.
    private val lock = Any()
    private val account = MutableStateFlow<Account?>(null)
    private val presence = Presence()

    /** Dismissed since the start: an answer already on its way must not bring them back. */
    private val gone = mutableSetOf<String>()

    /** Dismissals the server still has to hear of. */
    private val unsaid = ArrayDeque<String>()
    private var seen = 0L

    /** The [Switch]es that are off here without the server having said yes. Laid over whatever it says. */
    private var unheard = emptySet<String>()

    /** One change of a [Switch] is told at a time, so that the last one counts. */
    private val telling = Mutex()

    /** Grows with every profile that comes or goes. */
    private var profile = 0

    /** One profile comes or goes at a time, stored and in memory alike. */
    private val signing = Mutex()

    private val _view = MutableStateFlow(FriendsView())
    val view: StateFlow<FriendsView> = _view.asStateFlow()

    private val _arrivals = MutableSharedFlow<Item>(extraBufferCapacity = 16)

    /** Each thing a friend sends, as it comes. What waited already is only in [view]. */
    val arrivals: SharedFlow<Item> = _arrivals.asSharedFlow()

    private val _unanswered = MutableSharedFlow<Friend>(extraBufferCapacity = 4)

    /** Who was asked with [knock] and did not say anything. */
    val unanswered: SharedFlow<Friend> = _unanswered.asSharedFlow()

    /** Something [Presence] may want to say, or a dismissal. */
    private val changed = Channel<Unit>(Channel.CONFLATED)
    private val retry = Channel<Unit>(Channel.CONFLATED)
    private val unsaved = Channel<Unit>(Channel.CONFLATED)
    private val photosWanted = Channel<Unit>(Channel.CONFLATED)

    private val inFront = MutableStateFlow(false)
    private val playing = MutableStateFlow(false)

    // Above `init`, whose coroutine needs them.
    private val sharing =
        Switch("sharing", off = false, { it.me.sharing }, { v, on -> v.copy(me = v.me.copy(sharing = on)) }) { update(Profile(sharing = it)) }

    private val status =
        Switch("status", off = Status.Off, { it.me.status }, { v, s -> v.copy(me = v.me.copy(status = s)) }) { update(Profile(status = it)) }

    init {
        scope.launch {
            load()
            launch { for (x in unsaved) save() }
            launch { for (x in photosWanted) fetchPhotos() }
            val wanted =
                combine(inFront, playing) { front, plays -> front || plays }.distinctUntilChanged().transformLatest {
                    if (!it) delay(CLOSE_AFTER)
                    emit(it)
                }
            combine(account, wanted) { a, open -> a?.key.takeIf { open } }.distinctUntilChanged().collectLatest { key ->
                when {
                    key != null -> run(key)
                    // Closed for a while: nobody can say who is there until the server does.
                    else -> change { if (it.phase == Phase.On) it.copy(phase = Phase.Connecting).unreached() else it }
                }
            }
        }
    }

    private suspend fun load() {
        val stored = read<Account>(store.read()) ?: return
        if (stored.key == null) {
            return change {
                if (account.value != null) return@change it
                account.value = stored
                signedOut(stored)
            }
        }
        val cache = read<Cache>(runCatching { File(dir, CACHE).readText() }.getOrNull())?.takeIf { it.owner == stored.key.hashCode() }
        change {
            // Somebody was quicker and signed in.
            if (account.value != null) return@change it
            account.value = stored
            seen = cache?.seen ?: 0
            unheard = cache?.unheard.orEmpty()
            it.copy(
                phase = Phase.Connecting,
                me = cache?.me ?: Me(),
                friends = cache?.friends.orEmpty(),
                items = cache?.items.orEmpty(),
                photos = File(dir, PHOTOS).list().orEmpty().map { name -> name.removeSuffix(".jpg") }.toSet(),
            )
        }
    }

    /** What is shown when the server ended the sign-in, with the way back if this phone knows it. */
    private fun signedOut(left: Account?) = FriendsView(signedOut = true, canReturn = left?.recovery != null)

    /**
     * Change what is shown. [keep] writes it down for the next start too. With [of], the key of the
     * socket or the request it comes from, nothing happens once another profile is here.
     */
    private fun change(
        keep: Boolean = false,
        of: String? = null,
        f: (FriendsView) -> FriendsView,
    ) {
        synchronized(lock) {
            if (of != null && account.value?.key != of) return
            val said = f(_view.value)
            // Somebody who is no friend any more has no switch.
            unheard = unheard.filter { switch(it).of(said) != null }.toSet()
            val v = unheard.fold(said) { v, name -> switch(name).turnedOff(v) }
            val items = v.items.filter { it.kind != ItemKind.Unknown && it.id !in gone }.sortedByDescending { it.at }
            val shares = v.me.sharing && v.friends.isNotEmpty()
            presence.open(shares && v.me.status != Status.Off, keep = shares)
            presence.hold(unheard.isNotEmpty())
            _view.value =
                v.copy(
                    items = items,
                    unseen = items.count { it.at > seen },
                    listening = inOrder(v.listening, v.friends),
                    keepCode = account.value?.unread == true && v.friends.isNotEmpty(),
                )
        }
        changed.trySend(Unit)
        if (keep) unsaved.trySend(Unit)
    }

    /** Writes the list down, or takes it away with the profile. */
    private fun save() {
        val cache =
            synchronized(lock) {
                val v = _view.value
                account.value?.key?.let { Cache(it.hashCode(), v.me, v.friends.map(Friend::atRest), v.items, seen, unheard) }
            }
        runCatching {
            if (cache == null) {
                dir.deleteRecursively()
            } else {
                dir.mkdirs()
                val fresh = File(dir, "$CACHE.new")
                fresh.writeText(wire.encodeToString(cache))
                fresh.renameTo(File(dir, CACHE))
            }
        }
    }

    // --- What plays here ------------------------------------------------------------------------

    /** The song on this phone's own player, or null for one friends never hear about. */
    fun song(track: FriendTrack?) = tell { presence.song(track?.takeIf { isYouTubeId(it.id) }, now()) }

    fun playing(on: Boolean) {
        playing.value = on
        tell { presence.playing(on, now()) }
    }

    /** Somebody is at the app. Called as often as they touch it. */
    fun used() {
        val back =
            synchronized(lock) {
                presence.used(now())
                presence.idle
            }
        if (back) changed.trySend(Unit)
    }

    /** The app is on the screen: with music, what the socket is open for. */
    fun setForeground(on: Boolean) {
        if (on) used()
        inFront.value = on
    }

    private fun tell(f: () -> Unit) {
        synchronized(lock, f)
        changed.trySend(Unit)
    }

    // --- The socket -----------------------------------------------------------------------------

    /** The user asks for a try right now instead of waiting the pause out. */
    fun retry() {
        retry.trySend(Unit)
    }

    private sealed interface End {
        data object Dropped : End

        data object SignedOut : End

        data object Update : End

        data class Full(
            val seconds: Long,
        ) : End
    }

    /** Stays connected as [key] until it is cancelled or signed out. */
    private suspend fun run(key: String) {
        var fails = 0
        while (true) {
            ownKey(key)
            val (end, worked) = connection(key)
            fails = if (worked) 0 else fails + 1
            var wait = pauseBefore(fails, Random.nextDouble())
            when (end) {
                End.SignedOut -> return forget(key, signedOut = true)
                End.Update -> return change(of = key) { it.copy(phase = Phase.Update).unreached() }
                is End.Full -> {
                    wait = (end.seconds * 1000 * (0.5 + Random.nextDouble())).toLong()
                    change(of = key) { it.copy(phase = Phase.Full).unreached() }
                }
                // A blink of the network is not worth a word.
                End.Dropped -> if (fails > 0) change(of = key) { it.copy(phase = Phase.Offline).unreached() }
            }
            pause(wait)
        }
    }

    /** Waits [ms], or until the user asks for a try or a network is back. Without one it does not try at all. */
    private suspend fun pause(ms: Long) =
        coroutineScope {
            val waited =
                launch {
                    delay(ms)
                    Connectivity.state.first { it.hasNetwork }
                }
            val network = launch { Connectivity.reconnects().first() }
            select {
                waited.onJoin {}
                network.onJoin {}
                retry.onReceive {}
            }
            coroutineContext.cancelChildren()
        }

    /**
     * A backup carries the key of the phone it was made on. Two phones on one key are one to the server,
     * and signing out on the old one would end this one too: ask for a key of our own first. Out of reach,
     * the copied one works for now and this is asked again at the next connection.
     */
    private suspend fun ownKey(key: String) {
        val code = account.value?.takeIf { it.key == key && it.copied }?.recovery ?: return
        val own =
            try {
                get<SignedIn>(HttpMethod.Post, "/v1/recover", json(Code(code, DEVICE))).key
            } catch (e: FriendsError) {
                // The code is an old one: the copied key is what there is.
                if (e.code == "gone") key else return
            }
        // Nothing else of it is new. `run` starts again with the new key.
        changeAccount(key) { Account(own, it.recovery, unread = it.unread) }
    }

    /** Changes the account [key] signs in to. False when it is gone by the time its turn comes. */
    private suspend fun changeAccount(
        key: String,
        change: (Account) -> Account,
    ): Boolean =
        withContext(NonCancellable) {
            signing.withLock {
                val next = account.value?.takeIf { it.key == key }?.let(change) ?: return@withLock false
                store.write(json(next))
                account.value = next
                true
            }
        }

    /** One socket, until it ends. Whether it ever got as far as `state` comes with how it ended. */
    private suspend fun connection(key: String): Pair<End, Boolean> {
        var worked = false
        val end =
            try {
                val ws = http.webSocketSession(server.replaceFirst("http", "ws") + "/ws")
                try {
                    talk(ws, key) { worked = true }
                } finally {
                    withContext(NonCancellable) {
                        withTimeoutOrNull(2_000) { runCatching { if (worked) goodbye(ws, key) } }
                        withTimeoutOrNull(2_000) { runCatching { ws.close() } }
                        ws.cancel()
                    }
                }
            } catch (e: Exception) {
                // Ours, when the socket is no longer wanted. A dead one throws cancellations too.
                currentCoroutineContext().ensureActive()
                Logger.d(TAG, "no connection: ${e::class.simpleName}")
                End.Dropped
            }
        return end to worked
    }

    /** The socket closes with nothing playing here: friends need not wait for the server to notice. */
    private suspend fun goodbye(
        ws: DefaultClientWebSocketSession,
        key: String,
    ) {
        val said = synchronized(lock) { presence.said != null && account.value?.key == key }
        if (said) ws.say(ClientMessage.Stopped(forget = false))
    }

    private suspend fun DefaultClientWebSocketSession.say(m: ClientMessage) = send(Frame.Text(wire.encodeToString(m)))

    private suspend fun talk(
        ws: DefaultClientWebSocketSession,
        key: String,
        works: () -> Unit,
    ): End =
        coroutineScope {
            ws.say(ClientMessage.Hello(VERSION, key, version, synchronized(lock) { presence.idle }))
            var heard = now()
            launch {
                while (true) {
                    delay(PING)
                    if (now() - heard > SILENCE) break
                    ws.say(ClientMessage.Ping)
                }
                ws.cancel()
            }
            launch {
                // The socket is likely on the network that is gone.
                Connectivity.reconnects().collect {
                    val asked = now()
                    ws.say(ClientMessage.Ping)
                    delay(NETWORK_CHANGE_LIMIT)
                    if (heard < asked) ws.cancel()
                }
            }
            var end: End = End.Dropped
            var worked = false
            for (frame in ws.incoming) {
                heard = now()
                val m = read<ServerMessage>((frame as? Frame.Text)?.readText()) ?: continue
                if (m is ServerMessage.Bye) {
                    end =
                        when (m.reason) {
                            "signed_out" -> End.SignedOut
                            "update" -> End.Update
                            "full" -> End.Full(m.retryAfterS.coerceIn(30, 3600))
                            else -> End.Dropped
                        }
                    break
                }
                onMessage(m, key)
                // Nothing is said before the server's first word.
                if (m is ServerMessage.State && !worked) {
                    worked = true
                    works()
                    launch { speak(ws) }
                    launch {
                        while (true) {
                            tellAgain()
                            delay(TELL_AGAIN)
                        }
                    }
                }
            }
            coroutineContext.cancelChildren()
            end
        }

    private suspend fun speak(ws: DefaultClientWebSocketSession) {
        while (true) {
            val (say, wait) =
                synchronized(lock) {
                    unsaid.removeFirstOrNull()?.let { Presence.Step(ClientMessage.Dismiss(it), 0) } ?: presence.step(now())
                }
            if (say != null) ws.say(say) else withTimeoutOrNull(wait ?: Long.MAX_VALUE) { changed.receive() }
        }
    }

    internal fun onMessage(
        m: ServerMessage,
        key: String,
    ) {
        when (m) {
            is ServerMessage.State -> {
                // A yes that came while the phone was away counts like one that comes now.
                var answers = emptyList<Item>()
                change(keep = true, of = key) {
                    answers = m.items.filter { i -> it.awaits(i) && i.id !in gone && it.items.none { old -> old.id == i.id } }
                    presence.connected()
                    // What was put away while the server was out of reach.
                    unsaid.clear()
                    unsaid += m.items.map { i -> i.id }.filter { id -> id in gone }
                    it.copy(phase = Phase.On, signedOut = false, me = m.me, friends = m.friends, items = m.items, asked = it.asked - answers.map { i -> i.from }.toSet())
                }
                answers.forEach(::follow)
                photosWanted.trySend(Unit)
            }
            is ServerMessage.Mine -> {
                change(keep = true, of = key) { it.copy(me = m.me) }
                photosWanted.trySend(Unit)
            }
            is ServerMessage.Changed -> {
                change(keep = true, of = key) { it.with(m.friend) }
                photosWanted.trySend(Unit)
            }
            is ServerMessage.FriendGone -> change(keep = true, of = key) { it.without(m.id) }
            is ServerMessage.Presence -> change(of = key) { it.map(m.id) { f -> f.copy(status = m.status, note = m.note) } }
            is ServerMessage.Playing -> change(of = key) { it.map(m.id) { f -> f.copy(now = m.now, last = m.last) } }
            is ServerMessage.Arrived -> if (m.item.kind != ItemKind.Unknown) arrived(m.item, key)
            is ServerMessage.ItemGone -> change(keep = true, of = key) { it.copy(items = it.items.filter { i -> i.id != m.id }) }
            is ServerMessage.Bye, ServerMessage.Pong, ServerMessage.Unknown -> {}
        }
    }

    private fun arrived(
        item: Item,
        key: String,
    ) {
        // Not for a profile that is gone, and not when it was put away already.
        var fresh = false
        var awaited = false
        change(keep = true, of = key) {
            fresh = item.id !in gone
            awaited = it.awaits(item)
            it.copy(
                items =
                    it.items.filterNot { i ->
                        i.id == item.id || (i.from == item.from && i.kind == item.kind && i.track?.id == item.track?.id)
                    } + item,
                asked = if (item.kind == ItemKind.Room) it.asked - item.from else it.asked,
            )
        }
        when {
            !fresh -> {}
            awaited -> follow(item)
            else -> _arrivals.tryEmit(item)
        }
    }

    private fun FriendsView.awaits(item: Item) = item.kind == ItemKind.Room && (asked[item.from] ?: 0) > now()

    /** The answer to a knock opens by itself: the user asked for it. What stands in the way is told. */
    private fun follow(answer: Item) {
        scope.launch { if (!runCatching { join(answer) }.getOrDefault(false)) _arrivals.tryEmit(answer) }
    }

    // --- The server's answers -------------------------------------------------------------------

    private suspend fun ask(
        method: HttpMethod,
        path: String,
        body: Any? = null,
    ): ByteArray {
        val key = account.value?.key
        val (status, answer) =
            try {
                val r =
                    http.request(server + path) {
                        this.method = method
                        timeout { requestTimeoutMillis = ANSWER_LIMIT }
                        if (key != null) bearerAuth(key)
                        if (body != null) setBody(body)
                    }
                r.status to r.bodyAsBytes()
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                // Only its kind: the message can hold the address, and that a code.
                Logger.d(TAG, "no answer: ${e::class.simpleName}")
                throw FriendsError("offline")
            }
        if (status.isSuccess()) return answer
        val problem = read<Problem>(answer.decodeToString())?.error
        // Cloudflare answers for a server that is down, and not in our words.
        val away = status.value in 502..504 || status.value in 520..530
        throw FriendsError(problem ?: if (away) "offline" else "internal")
    }

    private suspend inline fun <reified T> get(
        method: HttpMethod,
        path: String,
        body: Any? = null,
    ): T {
        val was = synchronized(lock) { profile }
        val answer = read<T>(ask(method, path, body).decodeToString())
        // About a profile that was signed out meanwhile: none of it belongs in the one here now.
        if (synchronized(lock) { profile } != was) throw FriendsError("signed_out")
        return answer ?: throw FriendsError("internal")
    }

    private inline fun <reified T> json(body: T) = wire.encodeToString(body)

    // --- The profile ----------------------------------------------------------------------------

    private suspend fun signIn(
        s: SignedIn,
        recovery: String? = null,
    ) {
        // The server gives a code out only with a new profile.
        val fresh = Account(s.key, s.recovery ?: recovery, unread = s.recovery != null)
        // The key is shown once: whoever asked may be gone, the profile is there.
        withContext(NonCancellable) {
            signing.withLock {
                store.write(json(fresh))
                become(fresh, FriendsView(phase = Phase.Connecting, me = s.me))
            }
        }
    }

    private fun become(
        next: Account?,
        shows: FriendsView,
    ) = change(keep = true) {
        profile++
        seen = 0
        gone.clear()
        unsaid.clear()
        unheard = emptySet()
        File(dir, PHOTOS).deleteRecursively()
        account.value = next
        shows
    }

    /** Makes a profile. */
    suspend fun create(
        name: String,
        face: Face,
        sharing: Boolean,
    ) = signIn(get(HttpMethod.Post, "/v1/people", json(Profile(name = name, face = face, sharing = sharing, device = DEVICE))))

    /** Back into a profile with its recovery code. */
    suspend fun recover(code: String) = signIn(get(HttpMethod.Post, "/v1/recover", json(Code(code, DEVICE))), recovery = cleanCode(code))

    /** Back in after the server ended the sign-in ([FriendsView.canReturn]). */
    suspend fun signInAgain() = recover(recovery() ?: throw FriendsError("gone"))

    /** Into the profile of another device, with the code it shows. */
    suspend fun claim(code: String) = signIn(get(HttpMethod.Post, "/v1/devices/claim", json(Code(code, DEVICE))))

    private suspend fun update(p: Profile) {
        val key = account.value?.key
        val me: Me = get(HttpMethod.Patch, "/v1/me", json(p))
        change(keep = true, of = key) { it.copy(me = me) }
    }

    suspend fun setName(name: String) = update(Profile(name = name))

    /** A colour or a cover; either takes a picture away. */
    suspend fun setFace(face: Face) = update(Profile(face = face))

    /** A picture of their own: a square JPEG of [PHOTO_MAX_BYTES] at most. */
    suspend fun setPhoto(jpeg: ByteArray) {
        val key = account.value?.key
        val was = synchronized(lock) { profile }
        val me: Me = get(HttpMethod.Put, "/v1/me/photo", jpeg)
        me.face.photo?.let { keepPhoto(it, jpeg, was) }
        change(keep = true, of = key) { it.copy(me = me) }
        // Takes the one before it away.
        photosWanted.trySend(Unit)
    }

    private fun shows(id: String) =
        Switch(id, off = false, { it.friend(id)?.shows }, { v, on -> v.map(id) { f -> f.copy(shows = on) } }) {
            ask(HttpMethod.Patch, "/v1/friends/$id", json(Shows(it)))
        }

    private fun switch(name: String): Switch<*> =
        when (name) {
            sharing.name -> sharing
            status.name -> status
            else -> shows(name)
        }

    /** Shown at once. Off stays off whether the server answers or not: what leaves is decided here. Only an on goes back. */
    private suspend fun <T> Switch<T>.turn(to: T) {
        val key = account.value?.key
        val was = of(view.value)
        change(keep = true, of = key) {
            unheard = if (to == off) unheard + name else unheard - name
            set(it, to)
        }
        arrive(to, was, key)
    }

    private suspend fun <T> Switch<T>.arrive(
        to: T,
        was: T?,
        key: String?,
    ) = telling.withLock {
        // Turned once more while this one waited.
        if (of(view.value) != to) return@withLock
        try {
            tell(to)
            if (to == off) {
                change(keep = true, of = key) {
                    unheard -= name
                    it
                }
            }
        } catch (e: Exception) {
            change(keep = true, of = key) {
                val v = if (was != null && of(it) == to && to != off) set(it, was) else it
                // Also when an on went back: it may have arrived with only its answer lost.
                if (isOff(v)) unheard += name
                v
            }
            throw if (to == off && e is FriendsError) FriendsError("unheard") else e
        }
    }

    /** What was switched off while the server did not take it. */
    private suspend fun tellAgain() {
        val key = account.value?.key
        for (name in synchronized(lock) { unheard }) {
            try {
                switch(name).stayOff(key)
            } catch (e: FriendsError) {
                Logger.d(TAG, "still off here only: ${e.code}")
            }
        }
    }

    private suspend fun <T> Switch<T>.stayOff(key: String?) = arrive(off, off, key)

    /** Whether friends see what plays here. */
    suspend fun setSharing(on: Boolean) = sharing.turn(on)

    /** How friends see the user. [Status.Off] is invisible: no song leaves this phone either. */
    suspend fun setStatus(to: Status) = status.turn(to)

    /** The line next to the status; an empty one takes it away. */
    suspend fun setNote(raw: String) {
        val note = cleanNote(raw) ?: throw FriendsError("bad_name")
        val key = account.value?.key
        val was = view.value.me.note
        change(keep = true, of = key) { it.copy(me = it.me.copy(note = note)) }
        try {
            update(Profile(note = note))
        } catch (e: Exception) {
            change(keep = true, of = key) { it.copy(me = it.me.copy(note = was)) }
            throw e
        }
    }

    /** The code that brings this profile back, if this device knows it. A credential. */
    fun recovery(): String? = account.value?.recovery

    /** A new recovery code; the old one stops working. */
    suspend fun newRecovery(): String {
        val key = account.value?.key
        val code = get<Recovery>(HttpMethod.Post, "/v1/me/recovery").recovery
        if (key == null || !changeAccount(key) { Account(key, code, it.copied) }) throw FriendsError("signed_out")
        // The reminder to keep the old one goes with it.
        change { it }
        return code
    }

    /** The user looked at the recovery code, or wants no more reminding of it. */
    suspend fun codeRead() {
        val key = account.value?.takeIf { it.unread }?.key ?: return
        changeAccount(key) { Account(key, it.recovery, it.copied) }
        change { it }
    }

    suspend fun devices(): List<Device> = get(HttpMethod.Get, "/v1/me/devices")

    /** Signs another device out. The recovery code on it would still work: with [newCode] it does not. */
    suspend fun endDevice(
        id: String,
        newCode: Boolean = false,
    ) {
        if (newCode) newRecovery()
        ask(HttpMethod.Delete, "/v1/me/devices/$id")
    }

    /** A code that signs another device in, good for two minutes. */
    suspend fun deviceCode(): String = get<Code>(HttpMethod.Post, "/v1/devices/code").code

    /**
     * Signs this device out. The profile stays, for the others and for the recovery code. It happens here
     * whether the server answers or not: false when it did not, and still lists this device.
     */
    suspend fun signOut(): Boolean {
        val key = account.value?.key
        val told =
            try {
                // Signed out already: only the way back is left to let go of.
                if (key != null) devices().find { it.here }?.let { endDevice(it.id) }
                true
            } catch (e: FriendsError) {
                e.code == "signed_out"
            }
        forget(key, signedOut = false)
        return told
    }

    /** Deletes the profile, for everyone and for good. */
    suspend fun delete() {
        val key = account.value?.key
        ask(HttpMethod.Delete, "/v1/me")
        forget(key, signedOut = false)
    }

    /**
     * Lets go of the profile [key] signs in to, unless another one is here already. The recovery code
     * goes only when the user leaves: a sign-in that ended elsewhere, or by mistake, is not their word.
     */
    private suspend fun forget(
        key: String?,
        signedOut: Boolean,
    ) = withContext(NonCancellable) {
        signing.withLock {
            if (account.value == null || account.value?.key != key) return@withLock
            val left = account.value?.recovery?.takeIf { signedOut }?.let { Account(recovery = it) }
            store.write(left?.let { json(it) }.orEmpty())
            become(left, if (signedOut) signedOut(left) else FriendsView())
        }
    }

    // --- Friends --------------------------------------------------------------------------------

    /** The user's own link, or a [fresh] one in its place. */
    suspend fun link(fresh: Boolean = false): Link = get(HttpMethod.Post, if (fresh) "/v1/link/new" else "/v1/link")

    /** Who a code is from. Works without a profile too. */
    suspend fun look(code: String): LinkOwner = get(HttpMethod.Get, "/v1/links/${cleanCode(code)}")

    suspend fun add(code: String): Friend {
        val key = account.value?.key
        val f: Friend = get(HttpMethod.Post, "/v1/links/${cleanCode(code)}/open")
        change(keep = true, of = key) { it.with(f) }
        photosWanted.trySend(Unit)
        return f
    }

    suspend fun remove(id: String) {
        val key = account.value?.key
        ask(HttpMethod.Delete, "/v1/friends/$id")
        change(keep = true, of = key) { it.without(id) }
    }

    /** Whether this one friend sees what plays here. */
    suspend fun setShows(
        id: String,
        on: Boolean,
    ) = shows(id).turn(on)

    suspend fun block(id: String) {
        val key = account.value?.key
        ask(HttpMethod.Post, "/v1/blocks", json(Id(id)))
        change(keep = true, of = key) { it.without(id) }
    }

    suspend fun blocked(): List<Blocked> = get(HttpMethod.Get, "/v1/blocks")

    suspend fun unblock(id: String) {
        ask(HttpMethod.Delete, "/v1/blocks/$id")
    }

    suspend fun report(id: String) {
        ask(HttpMethod.Post, "/v1/reports", json(Id(id)))
    }

    // --- Sending --------------------------------------------------------------------------------

    /** Sends a song to friends. What comes back takes it back ([unsend]). */
    suspend fun sendSong(
        to: List<String>,
        track: FriendTrack,
    ): List<String> = get<Sent>(HttpMethod.Post, "/v1/send", json(Send(to, ItemKind.Song, track = track))).ids

    suspend fun unsend(ids: List<String>) {
        ask(HttpMethod.Post, "/v1/unsend", json(Sent(ids)))
    }

    // --- Listening together ---------------------------------------------------------------------

    /**
     * Asks a friend whether the user can listen along. Their app opens a room on a yes, and this one
     * goes in by itself ([follow]).
     */
    suspend fun knock(id: String) {
        if (rooms.inRoom) throw FriendsError("in_room")
        val until = now() + KNOCK_LASTS
        change { it.copy(asked = it.asked + (id to until)) }
        try {
            get<Sent>(HttpMethod.Post, "/v1/send", json(Send(listOf(id), ItemKind.Knock)))
        } catch (e: Exception) {
            stopAsking(id)
            throw e
        }
        scope.launch {
            delay(KNOCK_LASTS)
            val v = view.value
            if (v.asked[id] != until) return@launch
            stopAsking(id)
            v.friend(id)?.let { _unanswered.tryEmit(it) }
        }
    }

    /** Changed their mind: a room that still opens is an invite like any other. */
    fun stopAsking(id: String) = change { it.copy(asked = it.asked - id) }

    /** Calls friends into the room this phone is in, or into a new one. They come in without being asked about. */
    suspend fun invite(to: List<String>) {
        val v = view.value
        val invite = rooms.open(v.me.name)
        rooms.expect(to.mapNotNull { v.friend(it)?.name })
        get<Sent>(HttpMethod.Post, "/v1/send", json(Send(to, ItemKind.Room, invite = invite)))
    }

    /** Says yes to a knock. */
    suspend fun letIn(knock: Item) {
        invite(listOf(knock.from))
        dismiss(knock.id)
    }

    /** Whether [join] may take the user along without asking about the server. */
    suspend fun knows(room: Item): Boolean = room.invite?.let { rooms.knows(it) } == true

    /** Goes into the room a friend called the user into. False when [knows] says no. */
    suspend fun join(room: Item): Boolean {
        val invite = room.invite ?: throw FriendsError("room_gone")
        if (rooms.inRoom) throw FriendsError("in_room")
        if (!rooms.knows(invite)) return false
        rooms.join(invite, view.value.me.name)
        dismiss(room.id)
        return true
    }

    /** Done with it, here and on every other device. */
    fun dismiss(id: String) =
        change(keep = true) {
            gone += id
            unsaid += id
            it
        }

    /** The user looked at what waits. */
    fun markSeen() =
        change(keep = true) {
            seen = maxOf(seen, it.items.maxOfOrNull { i -> i.at } ?: 0)
            it
        }

    // --- Pictures -------------------------------------------------------------------------------

    /** Where a face's picture is on this phone, or null until it has arrived ([FriendsView.photos]). */
    fun photo(face: Face): File? = face.photo?.takeIf { it in view.value.photos }?.let(::photoFile)

    /** The id becomes a file name. */
    private fun photoFile(id: String): File? =
        File(dir, "$PHOTOS/$id.jpg").takeIf { id.length in 1..64 && id.all { c -> c.isPlain() || c == '-' || c == '_' } }

    private fun wantedPhotos(v: FriendsView) = (v.friends.map { it.face } + v.me.face).mapNotNull { it.photo }.filter { photoFile(it) != null }.toSet()

    /** Brings in the pictures that are missing and drops the ones nobody has any more. */
    private suspend fun fetchPhotos() {
        val tried = mutableSetOf<String>()
        while (true) {
            val v = view.value
            val was = synchronized(lock) { profile }
            val id = wantedPhotos(v).find { it !in v.photos && tried.add(it) } ?: break
            val jpeg = runCatching { ask(HttpMethod.Get, "/v1/photos/$id") }.getOrNull() ?: continue
            if (isSmall(jpeg)) keepPhoto(id, jpeg, was)
        }
        change { v ->
            val wanted = wantedPhotos(v)
            (v.photos - wanted).forEach { photoFile(it)?.delete() }
            v.copy(photos = v.photos intersect wanted)
        }
    }

    private fun keepPhoto(
        id: String,
        jpeg: ByteArray,
        of: Int,
    ) = change { v ->
        val file = photoFile(id)
        // Written once: somebody may be reading it, and what an id stands for never changes.
        if (file == null || profile != of || id in v.photos) return@change v
        val written =
            runCatching {
                file.parentFile?.mkdirs()
                file.writeBytes(jpeg)
            }
        if (written.isSuccess) v.copy(photos = v.photos + id) else v
    }

    companion object {
        const val DEFAULT_SERVER = "https://friends.limusic.app"

        /** The app's setting that holds the [AccountStore]'s string. */
        const val SETTING = "friends"

        /** What this device is called in the list of the user's own: never its name, which is often somebody's. */
        private const val DEVICE = "Android"
        private const val CACHE = "list.json"
        private const val PHOTOS = "photos"
    }
}

private fun FriendsView.map(
    id: String,
    f: (Friend) -> Friend,
) = copy(friends = friends.map { if (it.id == id) f(it) else it })

private fun FriendsView.with(f: Friend) = copy(friends = (friends.filter { it.id != f.id } + f).sortedWith(compareBy({ it.name.lowercase() }, { it.id })))

/** Whoever is gone takes what they sent along. */
private fun FriendsView.without(id: String) =
    copy(friends = friends.filter { it.id != id }, items = items.filter { it.from != id }, asked = asked - id)

/** Out of reach for longer than a blink: nobody can say who is there and what they play. */
private fun FriendsView.unreached() = copy(friends = friends.map { it.atRest().copy(last = it.last) })
