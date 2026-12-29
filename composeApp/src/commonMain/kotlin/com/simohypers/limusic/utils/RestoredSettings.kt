package com.simohypers.limusic.utils

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.simohypers.limusic.friends.FriendsSession
import com.simohypers.limusic.friends.isSignedOut
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import java.io.File

/**
 * Before a backup's settings [file] takes the place of this phone's: one without a Friends profile
 * keeps the [here] one. Its key is the only way in, where every other account can be signed in to again.
 */
internal suspend fun keepFriendsKey(
    file: File,
    here: String?,
) {
    if (here.isNullOrBlank()) return
    val job = Job()
    val key = stringPreferencesKey(FriendsSession.SETTING)
    try {
        PreferenceDataStoreFactory
            .create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
            .edit { if (it[key].isNullOrBlank() || isSignedOut(it[key].orEmpty())) it[key] = here }
    } finally {
        job.cancelAndJoin()
    }
}
