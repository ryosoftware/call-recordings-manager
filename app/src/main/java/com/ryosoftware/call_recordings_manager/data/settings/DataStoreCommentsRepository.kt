package com.ryosoftware.call_recordings_manager.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ryosoftware.call_recordings_manager.domain.repository.CommentsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject

/**
 * Start of the key of each comment, followed by the file name; also read by the automatic deletion,
 * which never deletes commented recordings.
 */
internal const val COMMENT_KEY_PREFIX = "comment:"

/**
 * [CommentsRepository] backed by Preferences DataStore, in the same file as the settings: one
 * entry per comment, told apart from the rest by the prefix of its key.
 */
class DataStoreCommentsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : CommentsRepository {

    override val comments: Flow<Map<String, String>> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { preferences ->
            buildMap {
                preferences.asMap().forEach { (key, value) ->
                    if (key.name.startsWith(COMMENT_KEY_PREFIX)) {
                        put(key.name.removePrefix(COMMENT_KEY_PREFIX), value as String)
                    }
                }
            }
        }
        // Changes of other settings must not be published as changes of the comments.
        .distinctUntilChanged()

    override suspend fun setComment(fileName: String, comment: String) {
        val trimmed = comment.trim()
        dataStore.edit {
            if (trimmed.isEmpty()) it.remove(key(fileName)) else it[key(fileName)] = trimmed
        }
    }

    override suspend fun remove(fileNames: Collection<String>) {
        dataStore.edit { preferences -> fileNames.forEach { preferences.remove(key(it)) } }
    }

    private fun key(fileName: String) = stringPreferencesKey(COMMENT_KEY_PREFIX + fileName)
}
