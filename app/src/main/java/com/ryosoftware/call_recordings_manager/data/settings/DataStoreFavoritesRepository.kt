package com.ryosoftware.call_recordings_manager.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.ryosoftware.call_recordings_manager.domain.repository.FavoritesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject

/** File names of the favorites; also read by the automatic deletion, which never deletes them. */
internal val FAVORITE_RECORDINGS_KEY = stringSetPreferencesKey("favorite_recordings")

/** [FavoritesRepository] backed by Preferences DataStore, in the same file as the settings. */
class DataStoreFavoritesRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : FavoritesRepository {

    override val favorites: Flow<Set<String>> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it[FAVORITE_RECORDINGS_KEY].orEmpty() }
        // Changes of other settings must not regroup the list.
        .distinctUntilChanged()

    override suspend fun setFavorite(fileName: String, favorite: Boolean) {
        dataStore.edit {
            val current = it[FAVORITE_RECORDINGS_KEY].orEmpty()
            it[FAVORITE_RECORDINGS_KEY] = if (favorite) current + fileName else current - fileName
        }
    }

    override suspend fun remove(fileNames: Collection<String>) {
        dataStore.edit { it[FAVORITE_RECORDINGS_KEY] = it[FAVORITE_RECORDINGS_KEY].orEmpty() - fileNames.toSet() }
    }
}
