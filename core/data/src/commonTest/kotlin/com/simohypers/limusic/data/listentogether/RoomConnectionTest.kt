package com.simohypers.limusic.data.listentogether

import com.simohypers.limusic.domain.data.model.listentogether.RoomConnection
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.listentogether.ListenTogetherClient
import com.simohypers.limusic.listentogether.ListenTogetherSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals

class RoomConnectionTest {
    /** `reach` reads the connection right after these: an old "failed" would end a second try at once. */
    @Test
    fun connectingAndDisconnectingShowAtOnce() {
        val client = ListenTogetherClient(userAgent = "test", serverUrl = { "ws://127.0.0.1:9/ws" }, elapsedRealtime = { 0 })
        val settings =
            Proxy.newProxyInstance(javaClass.classLoader, arrayOf(DataStoreManager::class.java)) { _, _, _ -> error("not asked for") } as DataStoreManager
        // Nothing runs in this scope, so what shows did not wait for it.
        val room = ListenTogetherRepositoryImpl(ListenTogetherSession(client), settings, CoroutineScope(Job().apply { cancel() }))
        room.connect()
        assertEquals(RoomConnection.Connecting, room.room.value.connection)
        room.disconnect()
        assertEquals(RoomConnection.Disconnected, room.room.value.connection)
        client.release()
    }
}
