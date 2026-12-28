package com.ryosoftware.call_recordings_manager.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import com.ryosoftware.call_recordings_manager.domain.repository.LastAccessRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** [LastAccessRepository] backed by Preferences DataStore, in the same file as the settings. */
@Singleton
class DataStoreLastAccessRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val clock: Clock,
) : LastAccessRepository {

    private val since = MutableStateFlow<Instant?>(null)
    override val newSince: StateFlow<Instant?> = since.asStateFlow()

    /** Keeps opening and leaving in the order they happen (the mutex is fair). */
    private val mutex = Mutex()

    /** Kept in memory so that a quick return does not depend on the write having finished. */
    private var lastAccess: Instant? = null

    override suspend fun onAppOpened() {
        // Taken before waiting: the moment of the call is what counts.
        val now = clock.instant()
        mutex.withLock {
            val reference = lastAccess ?: stored() ?: now
            lastAccess = reference
            since.value = reference
        }
    }

    override suspend fun onAppLeft() {
        val now = clock.instant()
        mutex.withLock {
            lastAccess = now
            try {
                dataStore.edit { it[LAST_ACCESS] = now.toEpochMilli() }
            } catch (_: IOException) {
                // Not worth a crash: at worst, more recordings than due are marked next time.
            }
        }
    }

    private suspend fun stored(): Instant? = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { preferences -> preferences[LAST_ACCESS]?.let(Instant::ofEpochMilli) }
        .first()

    private companion object {
        val LAST_ACCESS = longPreferencesKey("last_access")
    }
}
