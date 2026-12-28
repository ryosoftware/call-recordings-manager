package com.ryosoftware.call_recordings_manager.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class DataStoreAutoDeletionRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.openDataStore(file: File): Pair<DataStore<Preferences>, Job> {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
            produceFile = { file },
        )
        return dataStore to job
    }

    @Test
    fun `favorites and commented recordings are protected`() = runTest {
        val (dataStore, job) = openDataStore(File(folder.root, "protected.preferences_pb"))
        val repository = DataStoreAutoDeletionRepository(dataStore)
        assertEquals(emptySet<String>(), repository.protectedFileNames())

        DataStoreFavoritesRepository(dataStore).setFavorite("a.m4a", true)
        DataStoreCommentsRepository(dataStore).setComment("b.m4a", "Call back")

        assertEquals(setOf("a.m4a", "b.m4a"), repository.protectedFileNames())
        job.cancelAndJoin()
    }

    @Test
    fun `unreadable preferences give no protected names rather than none`() = runTest {
        val unreadable = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException() }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                throw IOException()
        }
        val repository = DataStoreAutoDeletionRepository(unreadable)

        assertNull(repository.protectedFileNames())
        assertEquals(0, repository.deletedCount())
        repository.discountDeleted(1)
    }

    @Test
    fun `deletions add up and discounting keeps those made later`() = runTest {
        val file = File(folder.root, "count.preferences_pb")
        val (first, firstJob) = openDataStore(file)
        DataStoreAutoDeletionRepository(first).addDeleted(2)
        DataStoreAutoDeletionRepository(first).addDeleted(3)
        firstJob.cancelAndJoin()

        val (reloaded, reloadedJob) = openDataStore(file)
        val repository = DataStoreAutoDeletionRepository(reloaded)
        val shown = repository.deletedCount()
        assertEquals(5, shown)

        repository.addDeleted(1)
        repository.discountDeleted(shown)
        assertEquals(1, repository.deletedCount())

        repository.discountDeleted(10)
        assertEquals(0, repository.deletedCount())
        reloadedJob.cancelAndJoin()
    }
}
