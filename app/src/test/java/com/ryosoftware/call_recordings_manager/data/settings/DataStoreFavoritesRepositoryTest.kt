package com.ryosoftware.call_recordings_manager.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreFavoritesRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** Each instance gets its own scope so it can be closed, as when the app process ends. */
    private fun TestScope.openRepository(file: File): Pair<DataStoreFavoritesRepository, Job> {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
            produceFile = { file },
        )
        return DataStoreFavoritesRepository(dataStore) to job
    }

    @Test
    fun `there are no favorites by default`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "empty.preferences_pb"))

        assertEquals(emptySet<String>(), repository.favorites.first())
        job.cancelAndJoin()
    }

    @Test
    fun `an added favorite is read back after a restart`() = runTest {
        val file = File(folder.root, "add.preferences_pb")

        val (first, firstJob) = openRepository(file)
        first.setFavorite("a.m4a", true)
        firstJob.cancelAndJoin()

        val (reloaded, reloadedJob) = openRepository(file)
        assertEquals(setOf("a.m4a"), reloaded.favorites.first())
        reloadedJob.cancelAndJoin()
    }

    @Test
    fun `an unmarked favorite is removed`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "unmark.preferences_pb"))
        repository.setFavorite("a.m4a", true)

        repository.setFavorite("a.m4a", false)

        assertEquals(emptySet<String>(), repository.favorites.first())
        job.cancelAndJoin()
    }

    @Test
    fun `several favorites are removed at once, ignoring those that are not`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "several.preferences_pb"))
        listOf("a.m4a", "b.m4a", "c.m4a").forEach { repository.setFavorite(it, true) }

        repository.remove(listOf("a.m4a", "c.m4a", "other.m4a"))

        assertEquals(setOf("b.m4a"), repository.favorites.first())
        job.cancelAndJoin()
    }
}
