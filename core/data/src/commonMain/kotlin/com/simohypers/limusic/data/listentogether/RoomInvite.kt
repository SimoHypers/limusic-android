package com.simohypers.limusic.data.listentogether

import com.simohypers.limusic.domain.data.model.listentogether.RoomConnection
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.repository.ListenTogetherRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/** What a guest has to be sent: the bare code on the default server, else `CODE@host`. */
fun makeInvite(
    server: String,
    code: String,
): String {
    if (server.isEmpty()) return code
    val full = server.removePrefix("wss://")
    // Left out only when it is the whole path: [parseInvite] adds it to a bare host alone.
    val host = full.removeSuffix("/ws")
    return code + "@" + if ('/' in host.substringAfter("://")) full else host
}

/** (server, code) from an invite; server is empty for a bare code. Desktop's parser. */
fun parseInvite(raw: String): Pair<String, String>? {
    val s = raw.trim()
    if (s.isEmpty()) return null
    val at = s.lastIndexOf('@')
    if (at < 0) return "" to s.uppercase()
    var server = s.substring(at + 1)
    if (!server.startsWith("wss://") && !server.startsWith("ws://")) server = "wss://$server"
    if ('/' !in server.substringAfter("://")) server += "/ws"
    return server to s.substring(0, at).uppercase()
}

/** The server an invite joins, stored the way the saved one is (empty for the default); null if it is no invite. */
fun serverOf(invite: String): String? = parseInvite(invite)?.first?.let(::storedServer)

/** The default is stored as empty, so typing it in by hand still mints bare invites. */
fun storedServer(url: String): String = url.trim().let { if (it == ListenTogetherPrefs.DEFAULT_SERVER_URL) "" else it }

/** The saved server, or empty for the default. */
suspend fun DataStoreManager.roomServer(): String = getString(ListenTogetherPrefs.SERVER_URL).first().orEmpty()

/** Connects, which Start and Join do first, to [server] (null: the saved one). False when it cannot be reached. */
suspend fun ListenTogetherRepository.reach(
    server: String?,
    dataStore: DataStoreManager,
): Boolean {
    if (server != null && server != dataStore.roomServer()) {
        dataStore.putString(ListenTogetherPrefs.SERVER_URL, server)
        disconnect()
    }
    if (room.value.isConnected) return true
    connect()
    return withTimeoutOrNull(15.seconds) { room.first { it.isConnected || it.connection is RoomConnection.Failed } }?.isConnected == true
}
