package com.ryosoftware.call_recordings_manager.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import com.ryosoftware.call_recordings_manager.domain.repository.AutoDeletionRepository
import kotlinx.coroutines.flow.first
import java.io.IOException
import javax.inject.Inject

/** [AutoDeletionRepository] backed by Preferences DataStore, in the same file as the settings. */
class DataStoreAutoDeletionRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : AutoDeletionRepository {

    /**
     * Favorites and comments from a single read. Unlike the flows of their repositories, a failure
     * does not give an empty set: that would leave them all unprotected.
     */
    override suspend fun protectedFileNames(): Set<String>? {
        val preferences = read() ?: return null
        return buildSet {
            addAll(preferences[FAVORITE_RECORDINGS_KEY].orEmpty())
            preferences.asMap().keys
                .filter { it.name.startsWith(COMMENT_KEY_PREFIX) }
                .forEach { add(it.name.removePrefix(COMMENT_KEY_PREFIX)) }
        }
    }

    override suspend fun deletedCount(): Int = read()?.get(DELETED_COUNT) ?: 0

    override suspend fun addDeleted(count: Int) {
        dataStore.edit { it[DELETED_COUNT] = (it[DELETED_COUNT] ?: 0) + count }
    }

    override suspend fun discountDeleted(count: Int) {
        try {
            dataStore.edit { it[DELETED_COUNT] = ((it[DELETED_COUNT] ?: 0) - count).coerceAtLeast(0) }
        } catch (_: IOException) {
            // Not worth a crash: at worst the message is shown again.
        }
    }

    private suspend fun read(): Preferences? = try {
        dataStore.data.first()
    } catch (_: IOException) {
        null
    }

    private companion object {
        val DELETED_COUNT = intPreferencesKey("auto_deleted_count")
    }
}
