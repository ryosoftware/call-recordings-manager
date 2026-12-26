package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.testing.FakeRecordingFileRepository
import com.ryosoftware.call_recordings_manager.testing.FakeSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveDirectoryChangesUseCaseTest {

    private val settings = FakeSettingsRepository(AppSettings(directoryUri = FIRST))
    private val files = FakeRecordingFileRepository()

    /** Collects in the background and returns how many changes have been reported so far. */
    private fun TestScope.countChanges(
        settings: FakeSettingsRepository = this@ObserveDirectoryChangesUseCaseTest.settings,
    ): () -> Int {
        var count = 0
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            ObserveDirectoryChangesUseCase(settings, files)().collect { count++ }
        }
        return { count }
    }

    @Test
    fun `a burst of notifications is reported once, after a second of silence`() = runTest {
        val count = countChanges()
        assertEquals(0, count()) // nothing just for starting to observe

        repeat(3) {
            files.notifyChange(FIRST)
            advanceTimeBy(900)
        }
        assertEquals(0, count())
        advanceTimeBy(101)
        assertEquals(1, count())

        files.notifyChange(FIRST)
        advanceTimeBy(1_001)
        assertEquals(2, count())
    }

    @Test
    fun `choosing another directory moves the observation to it`() = runTest {
        val count = countChanges()
        files.notifyChange(FIRST) // still pending when the directory changes

        settings.setDirectoryUri(SECOND)

        assertFalse(files.isObserved(FIRST))
        assertTrue(files.isObserved(SECOND))
        advanceTimeBy(1_001)
        assertEquals(0, count())
        files.notifyChange(SECOND)
        advanceTimeBy(1_001)
        assertEquals(1, count())
    }

    @Test
    fun `without a directory nothing is observed`() = runTest {
        val count = countChanges(FakeSettingsRepository())

        advanceTimeBy(1_001)

        assertEquals(emptyList<String>(), files.observations)
        assertEquals(0, count())
    }

    @Test
    fun `other settings do not restart the observation`() = runTest {
        countChanges()

        settings.hidePermissionNotice(AppPermission.CONTACTS)
        settings.setPermissionPermanentlyDenied(AppPermission.CALL_LOG, true)

        assertEquals(listOf(FIRST), files.observations)
    }

    private companion object {
        const val FIRST = "content://first"
        const val SECOND = "content://second"
    }
}
