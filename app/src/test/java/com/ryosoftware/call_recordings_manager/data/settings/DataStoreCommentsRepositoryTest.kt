package com.ryosoftware.call_recordings_manager.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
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

class DataStoreCommentsRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** Each instance gets its own scope so it can be closed, as when the app process ends. */
    private fun TestScope.openDataStore(file: File): Pair<DataStore<Preferences>, Job> {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
            produceFile = { file },
        )
        return dataStore to job
    }

    private fun TestScope.openRepository(file: File): Pair<DataStoreCommentsRepository, Job> {
        val (dataStore, job) = openDataStore(file)
        return DataStoreCommentsRepository(dataStore) to job
    }

    @Test
    fun `there are no comments by default`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "empty.preferences_pb"))

        assertEquals(emptyMap<String, String>(), repository.comments.first())
        job.cancelAndJoin()
    }

    @Test
    fun `a comment is read back after a restart`() = runTest {
        val file = File(folder.root, "set.preferences_pb")

        val (first, firstJob) = openRepository(file)
        first.setComment("a.m4a", "Call back")
        firstJob.cancelAndJoin()

        val (reloaded, reloadedJob) = openRepository(file)
        assertEquals(mapOf("a.m4a" to "Call back"), reloaded.comments.first())
        reloadedJob.cancelAndJoin()
    }

    @Test
    fun `a new comment replaces the previous one`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "replace.preferences_pb"))
        repository.setComment("a.m4a", "Old")

        repository.setComment("a.m4a", "New")

        assertEquals(mapOf("a.m4a" to "New"), repository.comments.first())
        job.cancelAndJoin()
    }

    @Test
    fun `comments are trimmed, keeping their inner line breaks`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "trim.preferences_pb"))

        repository.setComment("a.m4a", "  \nFirst\nSecond \n ")

        assertEquals(mapOf("a.m4a" to "First\nSecond"), repository.comments.first())
        job.cancelAndJoin()
    }

    @Test
    fun `a blank comment removes the stored one`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "blank.preferences_pb"))
        repository.setComment("a.m4a", "Call back")

        repository.setComment("a.m4a", "  \n ")

        assertEquals(emptyMap<String, String>(), repository.comments.first())
        job.cancelAndJoin()
    }

    @Test
    fun `several comments are removed at once, ignoring those that are not`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "several.preferences_pb"))
        listOf("a.m4a", "b.m4a", "c.m4a").forEach { repository.setComment(it, it) }

        repository.remove(listOf("a.m4a", "c.m4a", "other.m4a"))

        assertEquals(mapOf("b.m4a" to "b.m4a"), repository.comments.first())
        job.cancelAndJoin()
    }

    @Test
    fun `other settings are neither read as comments nor changed`() = runTest {
        val (dataStore, job) = openDataStore(File(folder.root, "other.preferences_pb"))
        val favorites = DataStoreFavoritesRepository(dataStore)
        val repository = DataStoreCommentsRepository(dataStore)
        favorites.setFavorite("a.m4a", true)

        repository.setComment("a.m4a", "Call back")
        assertEquals(mapOf("a.m4a" to "Call back"), repository.comments.first())
        repository.remove(listOf("a.m4a"))

        assertEquals(setOf("a.m4a"), favorites.favorites.first())
        job.cancelAndJoin()
    }
}
