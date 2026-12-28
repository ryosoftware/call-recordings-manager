package com.ryosoftware.call_recordings_manager.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class DataStoreLastAccessRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** Moved by hand. */
    private class FakeClock(var now: Instant) : Clock() {
        override fun instant(): Instant = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
    }

    private val clock = FakeClock(FIRST)

    /** Each instance gets its own scope so it can be closed, as when the app process ends. */
    private fun TestScope.openRepository(file: File): Pair<DataStoreLastAccessRepository, Job> {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
            produceFile = { file },
        )
        return DataStoreLastAccessRepository(dataStore, clock) to job
    }

    @Test
    fun `the first time, what is new starts when the app is opened`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "first.preferences_pb"))
        assertNull(repository.newSince.value)

        repository.onAppOpened()

        assertEquals(FIRST, repository.newSince.value)
        job.cancelAndJoin()
    }

    @Test
    fun `reopening after leaving counts from the moment of leaving`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "reopen.preferences_pb"))
        repository.onAppOpened()
        clock.now = SECOND
        repository.onAppLeft()
        clock.now = THIRD

        repository.onAppOpened()

        assertEquals(SECOND, repository.newSince.value)
        job.cancelAndJoin()
    }

    @Test
    fun `opening again without leaving changes nothing`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "idempotent.preferences_pb"))
        repository.onAppOpened()
        clock.now = SECOND

        repository.onAppOpened()

        assertEquals(FIRST, repository.newSince.value)
        job.cancelAndJoin()
    }

    @Test
    fun `leaving does not change what is new`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "leaving.preferences_pb"))
        repository.onAppOpened()
        clock.now = SECOND

        repository.onAppLeft()

        assertEquals(FIRST, repository.newSince.value)
        job.cancelAndJoin()
    }

    @Test
    fun `the moment of leaving is read back after a restart`() = runTest {
        val file = File(folder.root, "restart.preferences_pb")
        val (first, firstJob) = openRepository(file)
        first.onAppOpened()
        clock.now = SECOND
        first.onAppLeft()
        firstJob.cancelAndJoin()
        clock.now = THIRD

        val (reloaded, reloadedJob) = openRepository(file)
        reloaded.onAppOpened()

        assertEquals(SECOND, reloaded.newSince.value)
        reloadedJob.cancelAndJoin()
    }

    private companion object {
        val FIRST: Instant = Instant.parse("2026-12-20T10:00:00Z")
        val SECOND: Instant = Instant.parse("2026-12-20T11:00:00Z")
        val THIRD: Instant = Instant.parse("2026-12-20T12:00:00Z")
    }
}
