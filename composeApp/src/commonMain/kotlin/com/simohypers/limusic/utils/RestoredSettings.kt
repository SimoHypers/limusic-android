package com.simohypers.limusic.utils

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.simohypers.limusic.friends.FriendsSession
import com.simohypers.limusic.friends.restoredAccount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import java.io.File

/**
 * Before a backup's settings [file] takes the place of this phone's: what stays of the Friends profile
 * that is [here] ([restoredAccount]). Every other account can be signed in to again.
 */
internal suspend fun keepFriendsKey(
    file: File,
    here: String?,
) {
    val job = Job()
    val key = stringPreferencesKey(FriendsSession.SETTING)
    try {
        PreferenceDataStoreFactory
            .create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
            .edit { settings ->
                restoredAccount(settings[key].orEmpty(), here.orEmpty()).takeIf { it.isNotBlank() }?.let { settings[key] = it }
            }
    } finally {
        job.cancelAndJoin()
    }
}
