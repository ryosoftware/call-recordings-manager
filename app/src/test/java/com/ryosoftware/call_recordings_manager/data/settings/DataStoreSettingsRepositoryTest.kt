package com.ryosoftware.call_recordings_manager.data.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.RecordingsView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DataStoreSettingsRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** Each instance gets its own scope so it can be closed, as when the app process ends. */
    private fun TestScope.openRepository(file: File): Pair<DataStoreSettingsRepository, Job> {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
            produceFile = { file },
        )
        return DataStoreSettingsRepository(dataStore) to job
    }

    @Test
    fun `defaults are returned when nothing is stored`() = runTest {
        val (repository, job) = openRepository(File(folder.root, "empty.preferences_pb"))

        assertEquals(AppSettings(directoryUri = null, fileNamePattern = FileNamePatternConfig.DEFAULT), repository.settings.first())
        job.cancelAndJoin()
    }

    @Test
    fun `haptic feedback is on by default and the choice is read back after a restart`() = runTest {
        val file = File(folder.root, "haptics.preferences_pb")

        val (first, firstJob) = openRepository(file)
        assertTrue(first.settings.first().hapticFeedback)
        first.setHapticFeedback(false)
        firstJob.cancelAndJoin()

        val (reloaded, reloadedJob) = openRepository(file)
        assertFalse(reloaded.settings.first().hapticFeedback)
        reloaded.setHapticFeedback(true)
        assertTrue(reloaded.settings.first().hapticFeedback)
        reloadedJob.cancelAndJoin()
    }

    @Test
    fun `the initial view is the full list by default and the choice is read back after a restart`() = runTest {
        val file = File(folder.root, "view.preferences_pb")

        val (first, firstJob) = openRepository(file)
        assertEquals(RecordingsView.ALL, first.settings.first().initialView)
        first.setInitialView(RecordingsView.BY_CALLER)
        firstJob.cancelAndJoin()

        val (reloaded, reloadedJob) = openRepository(file)
        assertEquals(RecordingsView.BY_CALLER, reloaded.settings.first().initialView)
        reloadedJob.cancelAndJoin()
    }

    @Test
    fun `an unknown initial view gives the full list`() = runTest {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
            produceFile = { File(folder.root, "unknown.preferences_pb") },
        )
        dataStore.edit { it[stringPreferencesKey("initial_view")] = "BY_SOMETHING_ELSE" }

        assertEquals(RecordingsView.ALL, DataStoreSettingsRepository(dataStore).settings.first().initialView)
        job.cancelAndJoin()
    }

    @Test
    fun `permanent denials are stored, cleared and read back after a restart`() = runTest {
        val file = File(folder.root, "denials.preferences_pb")

        val (first, firstJob) = openRepository(file)
        first.setPermissionPermanentlyDenied(AppPermission.CONTACTS, true)
        first.setPermissionPermanentlyDenied(AppPermission.CALL_LOG, true)
        first.setPermissionPermanentlyDenied(AppPermission.CONTACTS, false)
        firstJob.cancelAndJoin()

        val (reloaded, reloadedJob) = openRepository(file)
        assertEquals(setOf(AppPermission.CALL_LOG), reloaded.settings.first().permanentlyDeniedPermissions)
        reloaded.setPermissionPermanentlyDenied(AppPermission.CALL_LOG, false)
        assertEquals(emptySet<AppPermission>(), reloaded.settings.first().permanentlyDeniedPermissions)
        reloadedJob.cancelAndJoin()
    }

    @Test
    fun `stored values are read back after a restart`() = runTest {
        val file = File(folder.root, "settings.preferences_pb")
        val pattern = FileNamePatternConfig("""^(?<phone>\d+)_(?<date>\d{8})_(?<time>\d{4})$""", "yyyyMMdd", "HHmm")

        val (first, firstJob) = openRepository(file)
        first.setDirectoryUri("content://tree/recordings")
        first.setFileNamePattern(pattern)
        first.hidePermissionNotice(AppPermission.CONTACTS)
        firstJob.cancelAndJoin()

        val (reloaded, reloadedJob) = openRepository(file)
        assertEquals(
            AppSettings("content://tree/recordings", pattern, hiddenPermissionNotices = setOf(AppPermission.CONTACTS)),
            reloaded.settings.first(),
        )
        reloadedJob.cancelAndJoin()
    }

    @Test
    fun `keys of the removed template editor are ignored`() = runTest {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler) + job),
            produceFile = { File(folder.root, "old.preferences_pb") },
        )
        dataStore.edit {
            it[stringPreferencesKey("pattern_regex")] = "custom"
            it[stringPreferencesKey("pattern_date_format")] = "ddMMyyyy"
            it[stringPreferencesKey("pattern_time_format")] = "HHmm"
            it[stringPreferencesKey("template_text")] = "[date]"
            it[stringPreferencesKey("template_date_format")] = "MMddyyyy"
            it[stringPreferencesKey("template_time_format")] = ""
        }

        assertEquals(
            AppSettings(fileNamePattern = FileNamePatternConfig("custom", "ddMMyyyy", "HHmm")),
            DataStoreSettingsRepository(dataStore).settings.first(),
        )
        job.cancelAndJoin()
    }
}
