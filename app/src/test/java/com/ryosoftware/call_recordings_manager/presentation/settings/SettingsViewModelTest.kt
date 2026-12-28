package com.ryosoftware.call_recordings_manager.presentation.settings

import app.cash.turbine.test
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.domain.model.FileListing
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.RecordingsView
import com.ryosoftware.call_recordings_manager.domain.parser.PatternError
import com.ryosoftware.call_recordings_manager.domain.usecase.AutoDeleteRecordingsUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.ChangeRecordingDirectoryUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.DeleteRecordingUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.RecordingsInUse
import com.ryosoftware.call_recordings_manager.domain.usecase.SaveFileNamePatternUseCase
import com.ryosoftware.call_recordings_manager.testing.FakeAutoDeletionRepository
import com.ryosoftware.call_recordings_manager.testing.audioFile
import com.ryosoftware.call_recordings_manager.testing.FakePermissionRepository
import com.ryosoftware.call_recordings_manager.testing.FakeRecordingFileRepository
import com.ryosoftware.call_recordings_manager.testing.FakeSettingsRepository
import com.ryosoftware.call_recordings_manager.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val files = FakeRecordingFileRepository()
    private val permissions = FakePermissionRepository()

    private fun viewModel(settings: FakeSettingsRepository) = SettingsViewModel(
        settingsRepository = settings,
        fileRepository = files,
        permissionRepository = permissions,
        changeRecordingDirectory = ChangeRecordingDirectoryUseCase(settings, files),
        saveFileNamePattern = SaveFileNamePatternUseCase(settings),
        defaultDispatcher = mainDispatcherRule.testDispatcher,
        autoDeleteRecordings = AutoDeleteRecordingsUseCase(
            settings,
            files,
            FakeAutoDeletionRepository(),
            DeleteRecordingUseCase(settings, files),
            RecordingsInUse(),
            { ZoneOffset.UTC },
            Clock.fixed(Instant.parse("2026-12-28T12:00:00Z"), ZoneOffset.UTC),
        ),
    )

    private fun oldRecording() {
        files.listing = FileListing.Files(listOf(audioFile("CallRecord_20261001-100000_1.m4a")))
    }

    @Test
    fun `turning automatic deletion on asks first, and cancelling stores nothing`() = runTest {
        oldRecording()
        val settings = FakeSettingsRepository(AppSettings(directoryUri = "content://dir"))
        val viewModel = viewModel(settings)
        viewModel.loaded()

        viewModel.onSetUpAutoDelete()
        val dialog = viewModel.loaded().autoDeleteDialog!!

        assertNull(dialog.currentDays)
        assertEquals(1, (dialog.preview as AutoDeletionPreviewState.Loaded).preview.count(30))
        viewModel.onCancelAutoDelete()
        assertNull(viewModel.loaded().autoDeleteDialog)
        assertNull(settings.current.autoDeleteDays)
        assertTrue(files.deleteRequests.isEmpty())
    }

    @Test
    fun `confirming stores the days, closes the dialog and deletes, and turning off is immediate`() = runTest {
        oldRecording()
        val settings = FakeSettingsRepository(AppSettings(directoryUri = "content://dir"))
        val viewModel = viewModel(settings)
        viewModel.loaded()
        viewModel.onSetUpAutoDelete()

        viewModel.onConfirmAutoDelete(30)

        val state = viewModel.loaded()
        assertNull(state.autoDeleteDialog)
        assertEquals(30, state.autoDelete!!.days)
        assertEquals(30, settings.current.autoDeleteDays)
        assertEquals(1, files.deleteRequests.size)

        viewModel.onDisableAutoDelete()
        assertNull(settings.current.autoDeleteDays)
    }

    @Test
    fun `without a readable preview nothing can be confirmed`() = runTest {
        files.listing = FileListing.ReadError
        val settings = FakeSettingsRepository(AppSettings(directoryUri = "content://dir"))
        val viewModel = viewModel(settings)
        viewModel.loaded()
        viewModel.onSetUpAutoDelete()

        viewModel.onConfirmAutoDelete(30)

        assertEquals(AutoDeletionPreviewState.Unreadable, viewModel.loaded().autoDeleteDialog!!.preview)
        assertNull(settings.current.autoDeleteDays)
    }

    @Test
    fun `the preview of a closed dialog is ignored`() = runTest {
        val gate = CompletableDeferred<Unit>()
        files.listGate = gate
        val viewModel = viewModel(FakeSettingsRepository(AppSettings(directoryUri = "content://dir")))
        viewModel.loaded()

        viewModel.onSetUpAutoDelete()
        viewModel.onCancelAutoDelete()
        gate.complete(Unit)

        assertNull(viewModel.loaded().autoDeleteDialog)
    }

    /** Latest fully loaded state. */
    private suspend fun SettingsViewModel.loaded(): SettingsUiState {
        var state = uiState.value
        uiState.test {
            state = awaitItem()
            while (state.pattern == null || state.directory == DirectoryUiState.Loading) state = awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
        return state
    }

    @Test
    fun `without directory the picker opens at the default location`() = runTest {
        val state = viewModel(FakeSettingsRepository()).loaded()

        assertEquals(DirectoryUiState.NotSelected, state.directory)
        assertEquals(files.defaultDirectoryUri, state.pickerInitialUri)
    }

    @Test
    fun `configured directory is shown with its status`() = runTest {
        files.statuses["content://dir"] = DirectoryStatus.NO_PERMISSION
        val state = viewModel(FakeSettingsRepository(AppSettings(directoryUri = "content://dir"))).loaded()

        val directory = (state.directory as DirectoryUiState.Selected).directory
        assertEquals(DirectoryStatus.NO_PERMISSION, directory.status)
        assertEquals("content://dir", state.pickerInitialUri)
    }

    @Test
    fun `editor starts with the stored pattern and no changes`() = runTest {
        val pattern = viewModel(FakeSettingsRepository()).loaded().pattern!!

        assertEquals(FileNamePatternConfig.DEFAULT, pattern.draft)
        assertFalse(pattern.hasUnsavedChanges)
        assertFalse(pattern.canSave)
        assertNull(pattern.validationError)
    }

    @Test
    fun `invalid edit shows the error, cannot be saved and keeps the stored pattern`() = runTest {
        val settings = FakeSettingsRepository()
        val viewModel = viewModel(settings)
        viewModel.loaded()

        viewModel.onRegexChange("^CallRecord_(?<date>\\d{8})$")
        viewModel.onSavePattern()
        val pattern = viewModel.loaded().pattern!!

        assertEquals(PatternError.MissingGroups(setOf("time", "phone")), pattern.validationError)
        assertTrue(pattern.hasUnsavedChanges)
        assertFalse(pattern.canSave)
        assertEquals(FileNamePatternConfig.DEFAULT, settings.current.fileNamePattern)
    }

    @Test
    fun `fixing an invalid expression clears the error`() = runTest {
        val viewModel = viewModel(FakeSettingsRepository())
        viewModel.loaded()

        viewModel.onRegexChange("(")
        val invalid = viewModel.loaded().pattern!!
        assertTrue(invalid.validationError is PatternError.InvalidRegex)
        assertFalse(invalid.canSave)

        viewModel.onRegexChange(handWritten.regex)
        val fixed = viewModel.loaded().pattern!!
        assertNull(fixed.validationError)
        assertTrue(fixed.canSave)
    }

    @Test
    fun `valid edit can be saved and is persisted`() = runTest {
        val settings = FakeSettingsRepository()
        val viewModel = viewModel(settings)
        viewModel.loaded()

        viewModel.onDateFormatChange("uuuuMMdd")
        assertTrue(viewModel.loaded().pattern!!.canSave)

        viewModel.onSavePattern()
        val state = viewModel.loaded()

        assertEquals("uuuuMMdd", settings.current.fileNamePattern.dateFormat)
        assertFalse(state.pattern!!.hasUnsavedChanges)
        assertEquals(SettingsMessage.PATTERN_SAVED, state.message)

        viewModel.onMessageShown()
        assertNull(viewModel.loaded().message)
    }

    @Test
    fun `text field contents update synchronously on each keystroke`() = runTest {
        val viewModel = viewModel(FakeSettingsRepository())
        viewModel.loaded()

        viewModel.onRegexChange("a")
        assertEquals("a", viewModel.patternInput?.regex)
        viewModel.onRegexChange("ab")
        assertEquals("ab", viewModel.patternInput?.regex)
    }

    @Test
    fun `selecting a directory stores it and reports success`() = runTest {
        val settings = FakeSettingsRepository()
        val viewModel = viewModel(settings)
        viewModel.loaded()

        viewModel.onDirectorySelected("content://picked")
        val state = viewModel.loaded()

        assertEquals("content://picked", settings.current.directoryUri)
        assertEquals("content://picked", (state.directory as DirectoryUiState.Selected).directory.uri)
        assertEquals(SettingsMessage.DIRECTORY_SAVED, state.message)
    }

    @Test
    fun `directory whose access cannot be kept is not adopted`() = runTest {
        val settings = FakeSettingsRepository()
        files.refusedUris += "content://picked"
        val viewModel = viewModel(settings)
        viewModel.loaded()

        viewModel.onDirectorySelected("content://picked")
        val state = viewModel.loaded()

        assertNull(settings.current.directoryUri)
        assertEquals(DirectoryUiState.NotSelected, state.directory)
        assertEquals(SettingsMessage.DIRECTORY_ACCESS_FAILED, state.message)
    }

    @Test
    fun `permissions show whether they are granted and are re-checked on refresh`() = runTest {
        permissions.granted -= AppPermission.CONTACTS
        val viewModel = viewModel(FakeSettingsRepository())
        assertEquals(
            listOf(
                PermissionUiState(AppPermission.CONTACTS, false),
                PermissionUiState(AppPermission.CALL_LOG, true),
                PermissionUiState(AppPermission.CALL_PHONE, true),
            ),
            viewModel.loaded().permissions,
        )

        viewModel.uiState.test {
            skipItems(1)
            permissions.granted += AppPermission.CONTACTS
            viewModel.refreshPermissions()
            assertEquals(PermissionUiState(AppPermission.CONTACTS, true), awaitItem().permissions.first())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `haptic feedback is shown and its change is stored`() = runTest {
        val settings = FakeSettingsRepository()
        val viewModel = viewModel(settings)
        assertEquals(true, viewModel.loaded().hapticFeedback)

        viewModel.onHapticFeedbackChange(false)

        assertFalse(settings.current.hapticFeedback)
        assertEquals(false, viewModel.loaded().hapticFeedback)
    }

    @Test
    fun `the initial view is shown and its change is stored`() = runTest {
        val settings = FakeSettingsRepository()
        val viewModel = viewModel(settings)
        assertEquals(RecordingsView.ALL, viewModel.loaded().initialView)

        viewModel.onInitialViewChange(RecordingsView.BY_CALLER)

        assertEquals(RecordingsView.BY_CALLER, settings.current.initialView)
        assertEquals(RecordingsView.BY_CALLER, viewModel.loaded().initialView)
    }

    private val handWritten=FileNamePatternConfig.DEFAULT.copy(regex = """(?<phone>\d+)_(?<date>\d+)_(?<time>\d+)""")

    @Test
    fun `the example follows the draft`() = runTest {
        val viewModel = viewModel(FakeSettingsRepository())
        assertEquals("CallRecord_20261216-181652_684523524.m4a", viewModel.loaded().pattern!!.exampleFileName)

        viewModel.onRegexChange(handWritten.regex)
        assertEquals("684523524_20261216_181652.m4a", viewModel.loaded().pattern!!.exampleFileName)
    }

    @Test
    fun `an invalid draft has an error and no example`() = runTest {
        val viewModel = viewModel(FakeSettingsRepository())
        viewModel.loaded()

        viewModel.onRegexChange("(")
        val pattern = viewModel.loaded().pattern!!

        assertTrue(pattern.validationError is PatternError.InvalidRegex)
        assertNull(pattern.exampleFileName)
    }

    @Test
    fun `a format that does not fit the expression has no example but can be saved`() = runTest {
        val viewModel = viewModel(FakeSettingsRepository())
        viewModel.loaded()

        viewModel.onDateFormatChange("yyyy-MM-dd")
        val pattern = viewModel.loaded().pattern!!

        assertNull(pattern.validationError)
        assertNull(pattern.exampleFileName)
        assertTrue(pattern.canSave)
    }

    @Test
    fun `a stored pattern is loaded as it is`() = runTest {
        val viewModel = viewModel(FakeSettingsRepository(AppSettings(fileNamePattern = handWritten)))
        val pattern = viewModel.loaded().pattern!!

        assertEquals(handWritten, viewModel.patternInput)
        assertFalse(pattern.hasUnsavedChanges)
        assertFalse(pattern.isDefault)
    }

    @Test
    fun `restoring the initial format only changes the drafts`() = runTest {
        val settings = FakeSettingsRepository(AppSettings(fileNamePattern = handWritten))
        val viewModel = viewModel(settings)
        viewModel.loaded()

        viewModel.onRestoreDefaultFormat()
        val pattern = viewModel.loaded().pattern!!

        assertEquals(FileNamePatternConfig.DEFAULT, viewModel.patternInput)
        assertTrue(pattern.isDefault)
        assertTrue(pattern.canSave)
        assertEquals(handWritten, settings.current.fileNamePattern)
    }

    @Test
    fun `invalid stored values are shown as they are and cannot be saved`() = runTest {
        val stored = AppSettings(fileNamePattern = FileNamePatternConfig("", "x", "y"))
        val viewModel = viewModel(FakeSettingsRepository(stored))
        val pattern = viewModel.loaded().pattern!!

        assertEquals(PatternError.EmptyRegex, pattern.validationError)
        assertFalse(pattern.canSave)
    }
}
