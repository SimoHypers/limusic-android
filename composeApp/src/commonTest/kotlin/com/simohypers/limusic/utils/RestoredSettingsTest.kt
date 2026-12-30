package com.simohypers.limusic.utils

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.simohypers.limusic.friends.FriendsSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class RestoredSettingsTest {
    private val friends = stringPreferencesKey(FriendsSession.SETTING)
    private val other = stringPreferencesKey("other")

    /** What a restore of a backup holding [backup] leaves on a phone whose own key is [here]. */
    private fun restored(
        backup: String?,
        here: String?,
    ): String? =
        runBlocking {
            val dir = Files.createTempDirectory("restore").toFile()
            val file = File(dir, "restored.preferences_pb")

            suspend fun <T> open(use: suspend (androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>) -> T): T {
                val job = Job()
                return use(PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }).also { job.cancelAndJoin() }
            }
            open { store ->
                store.edit {
                    it[other] = "kept"
                    if (backup != null) it[friends] = backup
                }
            }
            keepFriendsKey(file, here)
            open { it.data.first() }.let {
                dir.deleteRecursively()
                assertEquals("kept", it[other])
                it[friends]
            }
        }

    @Test
    fun aRestoreNeverLosesTheOnlyKey() {
        assertEquals("ours", restored(backup = null, here = "ours"))
        assertEquals("ours", restored(backup = "", here = "ours"))
        assertEquals("theirs", restored(backup = "theirs", here = "ours"))
        assertEquals("theirs", restored(backup = "theirs", here = null))
        assertEquals(null, restored(backup = null, here = ""))
        // A backup made while signed out only knows a way back.
        assertEquals("ours", restored(backup = """{"recovery":"CODE"}""", here = "ours"))
        assertEquals("""{"key":"k"}""", restored(backup = """{"key":"k"}""", here = "ours"))
        // Another phone's sign-in is marked as that, our own is not.
        val made = """{"key":"k","recovery":"CODE"}"""
        assertEquals("""{"key":"k","recovery":"CODE","copied":true}""", restored(backup = made, here = null))
        assertEquals(made, restored(backup = made, here = made))
    }
}
