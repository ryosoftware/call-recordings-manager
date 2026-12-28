package com.ryosoftware.call_recordings_manager.presentation.recordings

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.ryosoftware.call_recordings_manager.domain.grouping.RecordingDayGroup
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.model.DeleteResult
import com.ryosoftware.call_recordings_manager.domain.model.FileListing
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.domain.model.RecordingsView
import com.ryosoftware.call_recordings_manager.domain.usecase.AutoDeleteRecordingsUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.DeleteRecordingUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.ObserveDirectoryChangesUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.ObserveRecordingsUseCase
import com.ryosoftware.call_recordings_manager.domain.usecase.RecordingsInUse
import com.ryosoftware.call_recordings_manager.player.PlaybackError
import com.ryosoftware.call_recordings_manager.testing.FakeAudioDurationRepository
import com.ryosoftware.call_recordings_manager.testing.FakeAudioPlayer
import com.ryosoftware.call_recordings_manager.testing.FakeAutoDeletionRepository
import com.ryosoftware.call_recordings_manager.testing.FakeCallLogRepository
import com.ryosoftware.call_recordings_manager.testing.FakeCommentsRepository
import com.ryosoftware.call_recordings_manager.testing.FakeContactRepository
import com.ryosoftware.call_recordings_manager.testing.FakeFavoritesRepository
import com.ryosoftware.call_recordings_manager.testing.FakeLastAccessRepository
import com.ryosoftware.call_recordings_manager.testing.FakePermissionRepository
import com.ryosoftware.call_recordings_manager.testing.FakeRecordingFileRepository
import com.ryosoftware.call_recordings_manager.testing.FakeSettingsRepository
import com.ryosoftware.call_recordings_manager.testing.MainDispatcherRule
import com.ryosoftware.call_recordings_manager.testing.audioFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.time.TimeSource

class RecordingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val settings = FakeSettingsRepository(AppSettings(directoryUri = "content://tree"))
    private val files = FakeRecordingFileRepository()
    private val durations = FakeAudioDurationRepository()
    private val permissions = FakePermissionRepository()
    private val contacts = FakeContactRepository()
    private val callLog = FakeCallLogRepository()
    private val player = FakeAudioPlayer()
    private val favorites = FakeFavoritesRepository()
    private val comments = FakeCommentsRepository()
    private val lastAccess = FakeLastAccessRepository()
    private val autoDeletion = FakeAutoDeletionRepository()
    private val inUse = RecordingsInUse()

    private fun viewModel(
        defaultDispatcher: CoroutineDispatcher = mainDispatcherRule.testDispatcher,
    ) = RecordingsViewModel(
        ObserveRecordingsUseCase(settings, files, durations, permissions, contacts, callLog, { a, b -> a == b }, { ZONE }, TimeSource.Monotonic),
        settings,
        player,
        DeleteRecordingUseCase(settings, files),
        ObserveDirectoryChangesUseCase(settings, files),
        defaultDispatcher,
        { a, b -> a == b },
        favorites,
        comments,
        lastAccess,
        AutoDeleteRecordingsUseCase(
            settings,
            files,
            autoDeletion,
            DeleteRecordingUseCase(settings, files),
            inUse,
            { ZONE },
            Clock.fixed(Instant.parse("2026-12-28T12:00:00Z"), ZONE),
        ),
        autoDeletion,
        inUse,
    )

    private fun file(name: String) = audioFile(name).also { durations.known[it.id] = Duration.ofSeconds(10) }

    private fun recording(id: String) = Recording(
        id = id,
        uri = "content://tree/document/$id",
        fileName = "$id.m4a",
        mimeType = "audio/mp4",
        startDateTime = LocalDateTime.of(2026, 12, 16, 9, 0),
        phoneNumber = id,
    )

    /** First state after loading; the state flow only runs while it has subscribers. */
    private suspend fun RecordingsViewModel.loadedContent(): RecordingsUiState {
        var content: RecordingsUiState = RecordingsUiState.Loading
        uiState.test {
            while (content == RecordingsUiState.Loading) content = awaitItem().content
            cancelAndIgnoreRemainingEvents()
        }
        return content
    }

    @Test
    fun `recordings are grouped by day, newest first`() = runTest {
        files.listing = FileListing.Files(
            listOf(
                file("CallRecord_20261215-100000_1.m4a"),
                file("CallRecord_20261216-090000_2.m4a"),
                file("CallRecord_20261216-200000_3.m4a"),
            ),
        )

        val content = viewModel().loadedContent() as RecordingsUiState.Content

        assertEquals(listOf(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 15)), content.groups.map { it.date })
        assertEquals(listOf("3", "2"), content.groups[0].recordings.map { it.phoneNumber })
        assertEquals(listOf(2, 1), content.groups.map { it.count })
    }

    @Test
    fun `only one recording has its actions shown, and toggling it again hides them`() = runTest {
        val first = recording("1")
        val second = recording("2")
        val viewModel = viewModel()
        assertNull(viewModel.expandedRecordingId)

        viewModel.onToggleActions(first)
        assertEquals("1", viewModel.expandedRecordingId)

        viewModel.onToggleActions(second)
        assertEquals("2", viewModel.expandedRecordingId)

        viewModel.onToggleActions(second)
        assertNull(viewModel.expandedRecordingId)
    }

    @Test
    fun `hiding the actions closes the shown bar`() = runTest {
        val viewModel = viewModel()
        viewModel.onToggleActions(recording("1"))

        viewModel.onHideActions()

        assertNull(viewModel.expandedRecordingId)
    }

    @Test
    fun `search shows only the matches, keeping their days and counting only them`() = runTest {
        files.listing = FileListing.Files(
            listOf(
                file("CallRecord_20261215-100000_684523524.m4a"),
                file("CallRecord_20261216-090000_600111222.m4a"),
                file("CallRecord_20261216-200000_684523524.m4a"),
            ),
        )
        contacts.contacts["600111222"] = ContactInfo("Marta Soler", photoUri = null)
        val viewModel = viewModel()

        viewModel.uiState.test {
            suspend fun awaitGroups(): List<RecordingDayGroup> {
                while (true) {
                    val content = awaitItem().content
                    if (content is RecordingsUiState.Content && content.groups.flatMap { it.recordings }.none { it.phoneNumber == "600111222" && it.contact == null }) {
                        return content.groups
                    }
                }
            }
            assertEquals(listOf(2, 1), awaitGroups().map { it.count })

            viewModel.onSearchQueryChange("684 523")
            assertEquals("684 523", viewModel.searchQuery)
            val byNumber = awaitGroups()
            assertEquals(listOf(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 15)), byNumber.map { it.date })
            assertEquals(listOf(1, 1), byNumber.map { it.count })

            viewModel.onSearchQueryChange("marta")
            val byName = awaitGroups()
            assertEquals(listOf("600111222"), byName.flatMap { it.recordings }.map { it.phoneNumber })

            viewModel.onSearchQueryChange("nobody")
            assertEquals(emptyList<RecordingDayGroup>(), awaitGroups())

            viewModel.onSearchQueryChange("")
            assertEquals(listOf(2, 1), awaitGroups().map { it.count })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `notices of missing permissions are shown unless hidden`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        assertEquals(emptySet<AppPermission>(), (viewModel().loadedContent() as RecordingsUiState.Content).permissionNotices)

        permissions.granted -= AppPermission.CONTACTS
        val viewModel = viewModel()
        viewModel.uiState.test {
            var state = awaitItem()
            while (state.content !is RecordingsUiState.Content) state = awaitItem()
            assertEquals(setOf(AppPermission.CONTACTS), (state.content as RecordingsUiState.Content).permissionNotices)
            val listCalls = files.listCalls

            viewModel.hidePermissionNotice(AppPermission.CONTACTS)
            assertEquals(emptySet<AppPermission>(), (awaitItem().content as RecordingsUiState.Content).permissionNotices)
            assertEquals(listCalls, files.listCalls) // hiding does not reload the recordings
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(setOf(AppPermission.CONTACTS), settings.current.hiddenPermissionNotices)
    }

    @Test
    fun `permanent denials are stored and published without reloading`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            awaitItem()
            val listCalls = files.listCalls

            viewModel.onPermissionDenialChange(AppPermission.CONTACTS, true)
            assertEquals(setOf(AppPermission.CONTACTS), expectMostRecentItem().permanentlyDeniedPermissions)

            viewModel.onPermissionDenialChange(AppPermission.CONTACTS, false)
            assertEquals(emptySet<AppPermission>(), expectMostRecentItem().permanentlyDeniedPermissions)
            assertEquals(listCalls, files.listCalls)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `directory without recordings is shown as empty`() = runTest {
        files.listing = FileListing.Files(listOf(audioFile("other.m4a")))

        assertEquals(RecordingsUiState.Empty, viewModel().loadedContent())
    }

    @Test
    fun `manual refresh shows the indicator until the new list arrives`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        val viewModel = viewModel()

        viewModel.uiState.test {
            assertEquals(1, (awaitItem().content as RecordingsUiState.Content).groups.single().count)

            files.listing = FileListing.Files(
                listOf(file("CallRecord_20261216-090000_2.m4a"), file("CallRecord_20261216-100000_3.m4a")),
            )
            viewModel.refresh()

            var state = awaitItem()
            while (state.isRefreshing) state = awaitItem()
            assertEquals(2, (state.content as RecordingsUiState.Content).groups.single().count)
            assertFalse(state.isRefreshing)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `coming back after a while keeps the list while it reloads`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        val viewModel = viewModel()
        viewModel.loadedContent()
        advanceTimeBy(STOP_TIMEOUT_MILLIS + 1)

        val gate = CompletableDeferred<Unit>()
        files.listGate = gate
        viewModel.uiState.test {
            assertTrue(expectMostRecentItem().content is RecordingsUiState.Content)
            assertEquals(2, files.listCalls) // the upstream was restarted, not just resubscribed
            gate.complete(Unit)
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(viewModel.uiState.value.content is RecordingsUiState.Content)
    }

    @Test
    fun `a refresh interrupted by leaving the screen still ends on return`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        val viewModel = viewModel()
        viewModel.loadedContent()
        advanceTimeBy(STOP_TIMEOUT_MILLIS + 1)

        val gate = CompletableDeferred<Unit>()
        viewModel.uiState.test {
            awaitItem()
            files.listGate = gate
            viewModel.refresh()
            assertTrue(expectMostRecentItem().isRefreshing)
            cancelAndIgnoreRemainingEvents()
        }
        advanceTimeBy(STOP_TIMEOUT_MILLIS + 1)
        gate.complete(Unit)

        viewModel.uiState.test {
            val state = expectMostRecentItem()
            assertFalse(state.isRefreshing)
            assertTrue(state.content is RecordingsUiState.Content)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `partial updates that arrive faster than they are grouped are skipped`() = runTest {
        // Three batches of contacts: four lists, the last three produced while the first one is
        // still waiting to be grouped.
        files.listing = FileListing.Files(
            List(60) { file("CallRecord_20261216-1000${it.toString().padStart(2, '0')}_$it.m4a") },
        )
        repeat(60) { contacts.contacts["$it"] = ContactInfo("Contact $it", photoUri = null) }
        // Unlike an unconfined one, this dispatcher leaves the grouping waiting while lists arrive.
        val viewModel = viewModel(StandardTestDispatcher(testScheduler))

        viewModel.uiState.test {
            val shown = mutableListOf<RecordingsUiState.Content>()
            while (shown.lastOrNull()?.groups?.single()?.recordings?.all { it.contact != null } != true) {
                (awaitItem().content as? RecordingsUiState.Content)?.let(shown::add)
            }
            expectNoEvents()
            assertEquals(2, shown.size) // the first list and the complete one
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a change in the directory reloads quietly and keeps the search`() = runTest {
        val kept = "CallRecord_20261216-090000_600.m4a"
        files.listing = FileListing.Files(listOf(file(kept)))
        val viewModel = viewModel()

        viewModel.uiState.test {
            loadedRecordings(this)
            viewModel.onSearchQueryChange("600")
            val observation = launch { viewModel.reloadOnDirectoryChanges() }
            runCurrent()

            val gate = CompletableDeferred<Unit>()
            files.listGate = gate
            files.listing = FileListing.Files(
                listOf(file(kept), file("CallRecord_20261216-100000_600.m4a"), file("CallRecord_20261216-110000_7.m4a")),
            )
            files.notifyChange("content://tree")
            advanceTimeBy(1_001)

            // While reloading: no indicator and the previous list still shown.
            assertEquals(2, files.listCalls)
            assertFalse(viewModel.uiState.value.isRefreshing)
            assertEquals(1, (viewModel.uiState.value.content as RecordingsUiState.Content).groups.single().count)

            gate.complete(Unit)
            var state = expectMostRecentItem()
            while ((state.content as RecordingsUiState.Content).groups.single().count != 2) {
                state = awaitItem()
                assertFalse(state.isRefreshing)
            }
            assertEquals("600", viewModel.searchQuery)

            observation.cancel()
            runCurrent()
            files.notifyChange("content://tree")
            advanceTimeBy(1_001)
            assertEquals(2, files.listCalls)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `resuming reloads, except for the first resume`() = runTest {
        val viewModel = viewModel()
        viewModel.uiState.test {
            awaitItem()
            val callsAfterStart = files.listCalls

            viewModel.onResume()
            assertEquals(callsAfterStart, files.listCalls)

            viewModel.onResume()
            assertEquals(callsAfterStart + 1, files.listCalls)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `play opens the panel, the item button toggles pause and resume, close unloads it`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recording = loadedRecordings(this).single()

            viewModel.onPlayRecording(recording)
            val player = expectMostRecentItem().player!!
            assertEquals(recording, player.recording)
            assertTrue(player.isPlaying)
            assertEquals(3_000L, player.durationMillis)
            assertEquals(listOf(recording.uri), this@RecordingsViewModelTest.player.played)

            viewModel.onPlayRecording(recording) // same item: pause
            assertFalse(expectMostRecentItem().player!!.isPlaying)
            viewModel.onPlayPause() // panel: resume
            assertTrue(expectMostRecentItem().player!!.isPlaying)
            assertEquals(1, this@RecordingsViewModelTest.player.played.size)

            viewModel.onSeek(1_500)
            assertEquals(1_500L, expectMostRecentItem().player!!.positionMillis)

            viewModel.onClosePlayer()
            assertNull(expectMostRecentItem().player)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `play on another item switches recording`() = runTest {
        files.listing = FileListing.Files(
            listOf(file("CallRecord_20261216-090000_2.m4a"), file("CallRecord_20261216-100000_3.m4a")),
        )
        val viewModel = viewModel()
        viewModel.uiState.test {
            val (newest, oldest) = loadedRecordings(this)
            viewModel.onPlayRecording(oldest)
            viewModel.onPlayRecording(newest)
            val player = expectMostRecentItem().player!!
            assertEquals(newest.id, player.recording.id)
            assertTrue(player.isPlaying)
            assertEquals(listOf(oldest.uri, newest.uri), this@RecordingsViewModelTest.player.played)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the panel keeps its recording when it disappears from the list`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recording = loadedRecordings(this).single()
            viewModel.onPlayRecording(recording)

            files.listing = FileListing.Files(listOf(file("CallRecord_20261216-100000_3.m4a")))
            viewModel.refresh()

            fun RecordingsScreenState.listedNumbers() =
                (content as RecordingsUiState.Content).groups.flatMap { it.recordings }.map { it.phoneNumber }
            var state = awaitItem()
            while (state.listedNumbers() != listOf("3") || state.isRefreshing) state = awaitItem()
            assertEquals(recording, state.player!!.recording)
            assertTrue(state.player!!.isPlaying)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the panel gets a contact that arrives later, even if the search hides its recording`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        val viewModel = viewModel()
        viewModel.uiState.test {
            viewModel.onPlayRecording(loadedRecordings(this).single())
            viewModel.onSearchQueryChange("999")

            val marta = ContactInfo("Marta", photoUri = null)
            contacts.contacts["2"] = marta
            viewModel.refresh()

            var state = awaitItem()
            while (state.player?.recording?.contact == null) state = awaitItem()
            assertEquals(marta, state.player!!.recording.contact)
            assertEquals(emptyList<RecordingDayGroup>(), (state.content as RecordingsUiState.Content).groups)
            assertTrue(state.player!!.isPlaying)
            assertEquals(1, this@RecordingsViewModelTest.player.played.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a reload without contacts does not remove the name from the panel`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        val marta = ContactInfo("Marta", photoUri = null)
        contacts.contacts["2"] = marta
        val viewModel = viewModel()
        viewModel.uiState.test {
            val named = awaitList { it.groups.single().recordings.single().contact != null }
            viewModel.onPlayRecording(named.groups.single().recordings.single())

            contacts.contacts.clear()
            viewModel.refresh()

            fun RecordingsScreenState.listedContact() =
                (content as RecordingsUiState.Content).groups.single().recordings.single().contact
            var state = awaitItem()
            while (state.listedContact() != null || state.isRefreshing) state = awaitItem()
            assertEquals(marta, state.player!!.recording.contact)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `stopping the screen pauses playback`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        val viewModel = viewModel()
        viewModel.uiState.test {
            viewModel.onPlayRecording(loadedRecordings(this).single())
            viewModel.onStop()
            val player = expectMostRecentItem().player!!
            assertFalse(player.isPlaying)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a file that no longer exists shows the error and reloads the list`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        val viewModel = viewModel()
        viewModel.uiState.test {
            viewModel.onPlayRecording(loadedRecordings(this).single())
            val listCalls = files.listCalls
            files.listing = FileListing.Files(emptyList())

            player.fail(PlaybackError.FILE_NOT_FOUND)

            val state = expectMostRecentItem()
            assertEquals(PlaybackError.FILE_NOT_FOUND, state.player!!.error)
            assertEquals(listCalls + 1, files.listCalls)
            assertEquals(RecordingsUiState.Empty, state.content)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `delete asks for confirmation, then deletes, reports it and reloads`() = runTest {
        files.listing = FileListing.Files(
            listOf(file("CallRecord_20261216-090000_2.m4a"), file("CallRecord_20261216-100000_3.m4a")),
        )
        val viewModel = viewModel()
        viewModel.uiState.test {
            val (newest, _) = loadedRecordings(this)

            viewModel.onRequestDelete(newest)
            assertEquals(listOf(newest), expectMostRecentItem().pendingDeletion)
            viewModel.onCancelDelete()
            assertTrue(expectMostRecentItem().pendingDeletion.isEmpty())
            assertTrue(files.deleteRequests.isEmpty())

            viewModel.onPlayRecording(newest)
            viewModel.onRequestDelete(newest)
            viewModel.onConfirmDelete()
            val state = expectMostRecentItem()
            assertEquals(listOf(newest.uri), files.deleteRequests.map { it.second })
            assertEquals(DeletionMessage.DELETED, state.message)
            assertTrue(state.pendingDeletion.isEmpty())
            assertNull(state.player) // the deleted recording was playing: player closed
            assertEquals(1, (state.content as RecordingsUiState.Content).groups.single().count)

            viewModel.onMessageShown()
            assertNull(expectMostRecentItem().message)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `delete errors are reported`() = runTest {
        files.listing = FileListing.Files(listOf(file("CallRecord_20261216-090000_2.m4a")))
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recording = loadedRecordings(this).single()
            files.deleteResults[recording.uri] = DeleteResult.NO_PERMISSION
            viewModel.onRequestDelete(recording)
            viewModel.onConfirmDelete()
            assertEquals(DeletionMessage.DELETE_NO_PERMISSION, expectMostRecentItem().message)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `long press selects and folds the open bar, unselecting the last one leaves the mode`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val (first, second) = loadedRecordings(this)
            viewModel.onToggleActions(first)

            viewModel.onToggleSelection(first)
            assertNull(viewModel.expandedRecordingId)
            assertEquals(setOf(first.id), expectMostRecentItem().selectedIds)

            viewModel.onToggleSelection(second)
            assertEquals(setOf(first.id, second.id), expectMostRecentItem().selectedIds)

            viewModel.onToggleSelection(first)
            viewModel.onToggleSelection(second)
            assertFalse(expectMostRecentItem().isSelecting)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `clearing the selection leaves the mode`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            viewModel.onToggleSelection(loadedRecordings(this).first())
            assertTrue(expectMostRecentItem().isSelecting)

            viewModel.onClearSelection()

            assertFalse(expectMostRecentItem().isSelecting)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cancelling the deletion of the selection keeps it and deletes nothing`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val (newest, middle, oldest) = loadedRecordings(this)
            viewModel.onToggleSelection(oldest)
            viewModel.onToggleSelection(newest)

            viewModel.onRequestDeleteSelected()
            // In list order, not in that of selection.
            assertEquals(listOf(newest, oldest), expectMostRecentItem().pendingDeletion)
            viewModel.onCancelDelete()

            val state = expectMostRecentItem()
            assertTrue(state.pendingDeletion.isEmpty())
            assertEquals(setOf(newest.id, oldest.id), state.selectedIds)
            assertFalse(middle.id in state.selectedIds)
            assertTrue(files.deleteRequests.isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `confirming deletes the selection, closes its player, reports it and reloads`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val (newest, _, oldest) = loadedRecordings(this)
            viewModel.onPlayRecording(oldest)
            viewModel.onToggleSelection(newest)
            viewModel.onToggleSelection(oldest)
            viewModel.onRequestDeleteSelected()
            val listCalls = files.listCalls

            viewModel.onConfirmDelete()

            val state = expectMostRecentItem()
            assertEquals(listOf(newest.uri, oldest.uri), files.deleteRequests.map { it.second })
            assertEquals(BatchDeletion(deleted = 2, failed = 0), state.message)
            assertFalse(state.isSelecting)
            assertNull(state.player)
            assertEquals(listCalls + 1, files.listCalls)
            assertEquals(1, (state.content as RecordingsUiState.Content).groups.single().count)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleting several counts the missing ones as gone and reports the failures`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recordings = loadedRecordings(this)
            files.deleteResults[recordings[1].uri] = DeleteResult.NOT_FOUND
            files.deleteResults[recordings[2].uri] = DeleteResult.FAILED
            recordings.forEach(viewModel::onToggleSelection)
            viewModel.onRequestDeleteSelected()

            viewModel.onConfirmDelete()

            assertEquals(BatchDeletion(deleted = 2, failed = 1), expectMostRecentItem().message)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a selected recording that disappears on reload is no longer selected`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val (newest, _, oldest) = loadedRecordings(this)
            viewModel.onToggleSelection(newest)
            viewModel.onToggleSelection(oldest)

            suspend fun reload(listing: FileListing, count: Int): RecordingsScreenState {
                files.listing = listing
                viewModel.refresh()
                var state = awaitItem()
                while (state.isRefreshing || (state.content as RecordingsUiState.Content).groups.single().count != count) {
                    state = awaitItem()
                }
                return state
            }
            val withoutOldest = FileListing.Files(threeFiles().files.filter { it.id != oldest.id })
            assertEquals(setOf(newest.id), reload(withoutOldest, count = 2).selectedIds)
            // Back again, but not selected.
            assertEquals(setOf(newest.id), reload(threeFiles(), count = 3).selectedIds)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the initial view comes from the settings, and changing them later does not switch`() = runTest {
        files.listing = threeFiles()
        settings.setInitialView(RecordingsView.BY_CALLER)
        val viewModel = viewModel()
        viewModel.uiState.test {
            assertEquals(3, awaitCallers().callers.size)

            settings.setInitialView(RecordingsView.ALL)
            viewModel.refresh()

            assertTrue(expectMostRecentItem().content is RecordingsUiState.Callers)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `switching goes from all the recordings to the callers and back`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            loadedRecordings(this)

            viewModel.onSwitchView()
            assertEquals(listOf("3", "2", "1"), awaitCallers().callers.map { it.number })

            viewModel.onSwitchView()
            val content = awaitList { it.caller == null }
            assertEquals(3, content.groups.single().count)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `switching view stores it as the initial view`() = runTest {
        files.listing = threeFiles()
        val first = viewModel()
        first.uiState.test {
            loadedRecordings(this)

            first.onSwitchView()
            awaitCallers()
            assertEquals(RecordingsView.BY_CALLER, settings.current.initialView)
            cancelAndIgnoreRemainingEvents()
        }

        // A new ViewModel starts where the previous one was left.
        val second = viewModel()
        second.uiState.test {
            awaitCallers()

            second.onSwitchView()
            awaitList { it.caller == null }
            assertEquals(RecordingsView.ALL, settings.current.initialView)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `opening and closing a caller does not change the initial view`() = runTest {
        files.listing = threeFiles()
        settings.setInitialView(RecordingsView.BY_CALLER)
        val viewModel = viewModel()
        viewModel.uiState.test {
            val caller = awaitCallers().callers.first()
            // Differs from what is shown, so that storing the shown view would be noticed.
            settings.setInitialView(RecordingsView.ALL)

            viewModel.onOpenCaller(caller)
            awaitList { it.caller != null }
            viewModel.onCloseCaller()
            awaitCallers()

            assertEquals(RecordingsView.ALL, settings.current.initialView)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an open caller shows all its recordings, and closing it keeps the search`() = runTest {
        files.listing = FileListing.Files(
            listOf(
                file("CallRecord_20261216-090000_600111222.m4a"),
                file("CallRecord_20261216-100000_930000000.m4a"),
                file("CallRecord_20261216-110000_7.m4a"),
            ),
        )
        contacts.contacts["600111222"] = ContactInfo("Marta", photoUri = null)
        contacts.contacts["930000000"] = ContactInfo("Marta", photoUri = null)
        settings.setInitialView(RecordingsView.BY_CALLER)
        val viewModel = viewModel()
        viewModel.uiState.test {
            awaitCallers { it.callers.size == 2 }

            // Matches only one of the contact's numbers.
            viewModel.onSearchQueryChange("600111")
            val marta = awaitCallers { it.callers.size == 1 }.callers.single()
            assertEquals(2, marta.count)

            viewModel.onOpenCaller(marta)
            val open = awaitList { it.caller != null }
            assertEquals(2, open.groups.single().count)
            assertEquals(emptySet<AppPermission>(), open.permissionNotices)

            viewModel.onCloseCaller()
            assertEquals(1, awaitCallers().callers.size)
            assertEquals("600111", viewModel.searchQuery)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an open caller survives its contact arriving late`() = runTest {
        files.listing = FileListing.Files(
            listOf(file("CallRecord_20261216-090000_600.m4a"), file("CallRecord_20261216-100000_700.m4a")),
        )
        settings.setInitialView(RecordingsView.BY_CALLER)
        val viewModel = viewModel()
        viewModel.uiState.test {
            val older = awaitCallers { it.callers.size == 2 }.callers.last()
            viewModel.onOpenCaller(older)
            awaitList { it.caller != null }

            contacts.contacts["600"] = ContactInfo("Marta", photoUri = null)
            contacts.contacts["700"] = ContactInfo("Marta", photoUri = null)
            viewModel.refresh()

            val merged = awaitList { it.caller?.contact != null }
            assertEquals(2, merged.caller!!.count)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleting the last recording of the open caller returns to the callers`() = runTest {
        files.listing = threeFiles()
        settings.setInitialView(RecordingsView.BY_CALLER)
        val viewModel = viewModel()
        viewModel.uiState.test {
            viewModel.onOpenCaller(awaitCallers().callers.first())
            val recording = awaitList { it.caller != null }.groups.single().recordings.single()

            viewModel.onRequestDelete(recording)
            viewModel.onConfirmDelete()

            assertEquals(listOf("2", "1"), awaitCallers().callers.map { it.number })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `opening the caller of a recording shows all its recordings, and closing returns to the list`() = runTest {
        files.listing = FileListing.Files(
            listOf(
                file("CallRecord_20261216-090000_600111222.m4a"),
                file("CallRecord_20261216-100000_930000000.m4a"),
                file("CallRecord_20261216-110000_7.m4a"),
            ),
        )
        contacts.contacts["600111222"] = ContactInfo("Marta", photoUri = null)
        contacts.contacts["930000000"] = ContactInfo("Marta", photoUri = null)
        val viewModel = viewModel()
        fun RecordingsUiState.Content.recordings() = groups.flatMap { it.recordings }
        viewModel.uiState.test {
            awaitList { content -> content.recordings().count { it.contact != null } == 2 }
            // Differs from what is shown, so that storing the shown view would be noticed.
            settings.setInitialView(RecordingsView.BY_CALLER)

            // Matches only one of the contact's numbers.
            viewModel.onSearchQueryChange("600111")
            val found = awaitList { it.recordings().size == 1 }.recordings().single()

            viewModel.onOpenCallerOf(found)
            val open = awaitList { it.caller != null }
            assertEquals(listOf("930000000", "600111222"), open.recordings().map { it.phoneNumber })

            viewModel.onCloseCaller()
            val back = awaitList { it.caller == null }
            assertEquals(listOf("600111222"), back.recordings().map { it.phoneNumber })
            assertEquals("600111", viewModel.searchQuery)
            assertEquals(RecordingsView.BY_CALLER, settings.current.initialView)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleting the last recording of a caller opened from all the recordings returns to them`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            viewModel.onOpenCallerOf(loadedRecordings(this).first())
            val recording = awaitList { it.caller != null }.groups.single().recordings.single()

            viewModel.onRequestDelete(recording)
            viewModel.onConfirmDelete()

            val all = awaitList { it.caller == null && it.groups.single().count == 2 }
            assertEquals(listOf("2", "1"), all.groups.single().recordings.map { it.phoneNumber })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `switching, opening and closing a caller clear the selection and the open bar`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val first = loadedRecordings(this).first()
            viewModel.onToggleSelection(first)
            viewModel.onSwitchView()
            val callers = awaitCallers()
            assertFalse(viewModel.uiState.value.isSelecting)

            viewModel.onToggleActions(first)
            viewModel.onOpenCaller(callers.callers.first())
            assertNull(viewModel.expandedRecordingId)

            awaitList { it.caller != null }
            viewModel.onToggleSelection(first)
            assertTrue(expectMostRecentItem().isSelecting)
            viewModel.onCloseCaller()
            assertFalse(expectMostRecentItem().isSelecting)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `switching view does not touch playback`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            viewModel.onPlayRecording(loadedRecordings(this).first())

            viewModel.onSwitchView()

            assertTrue(expectMostRecentItem().player!!.isPlaying)
            assertEquals(1, this@RecordingsViewModelTest.player.played.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `manual refresh ends in the callers view`() = runTest {
        files.listing = threeFiles()
        settings.setInitialView(RecordingsView.BY_CALLER)
        val viewModel = viewModel()
        viewModel.uiState.test {
            awaitCallers()
            val gate = CompletableDeferred<Unit>()
            files.listGate = gate

            viewModel.refresh()
            assertTrue(expectMostRecentItem().isRefreshing)
            gate.complete(Unit)

            assertFalse(expectMostRecentItem().isRefreshing)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `notices are shown with the callers until hidden`() = runTest {
        files.listing = threeFiles()
        permissions.granted -= AppPermission.CONTACTS
        settings.setInitialView(RecordingsView.BY_CALLER)
        val viewModel = viewModel()
        viewModel.uiState.test {
            assertEquals(setOf(AppPermission.CONTACTS), awaitCallers().permissionNotices)

            viewModel.hidePermissionNotice(AppPermission.CONTACTS)

            awaitCallers { it.permissionNotices.isEmpty() }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `marking and unmarking a favorite is stored and published`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recording = loadedRecordings(this).first()

            viewModel.onToggleFavorite(recording)
            val marked = expectMostRecentItem()
            assertEquals(setOf(recording.fileName), marked.favorites)
            assertEquals(setOf(recording.fileName), favorites.current)
            // Everything is still listed.
            assertEquals(3, (marked.content as RecordingsUiState.Content).groups.single().count)

            viewModel.onToggleFavorite(recording)
            assertEquals(emptySet<String>(), expectMostRecentItem().favorites)
            assertEquals(emptySet<String>(), favorites.current)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the favorites filter is off at start, even if a previous ViewModel had it on`() = runTest {
        files.listing = threeFiles()
        val first = viewModel()
        first.uiState.test {
            loadedRecordings(this)
            assertFalse(first.uiState.value.favoritesOnly)
            first.onToggleFavoritesOnly()
            assertTrue(expectMostRecentItem().favoritesOnly)
            cancelAndIgnoreRemainingEvents()
        }

        val second = viewModel()
        second.uiState.test {
            assertEquals(3, loadedRecordings(this).size)
            assertFalse(second.uiState.value.favoritesOnly)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the favorites filter lists only favorites, leaving out other days, and combines with the search`() = runTest {
        files.listing = FileListing.Files(
            listOf(
                file("CallRecord_20261215-100000_684.m4a"),
                file("CallRecord_20261216-090000_600.m4a"),
                file("CallRecord_20261217-090000_700.m4a"),
            ),
        )
        favorites.setFavorite("CallRecord_20261215-100000_684.m4a", true)
        favorites.setFavorite("CallRecord_20261216-090000_600.m4a", true)
        val viewModel = viewModel()
        viewModel.uiState.test {
            loadedRecordings(this)

            viewModel.onToggleFavoritesOnly()
            val filtered = awaitList { it.favoritesOnly }
            assertEquals(listOf(LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 15)), filtered.groups.map { it.date })

            viewModel.onSearchQueryChange("684")
            val found = awaitList { it.groups.size == 1 }
            assertEquals(listOf("684"), found.groups.single().recordings.map { it.phoneNumber })

            // A match that is not a favorite is not listed.
            viewModel.onSearchQueryChange("700")
            assertTrue(awaitList { it.groups.isEmpty() }.favoritesOnly)

            viewModel.onSearchQueryChange("")
            viewModel.onToggleFavoritesOnly()
            assertEquals(3, awaitList { !it.favoritesOnly && it.groups.size == 3 }.groups.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `unmarking with the filter on removes the recording from the list`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val (newest, middle) = loadedRecordings(this)
            viewModel.onToggleFavorite(newest)
            viewModel.onToggleFavorite(middle)
            viewModel.onToggleFavoritesOnly()
            awaitList { it.favoritesOnly && it.groups.single().count == 2 }

            viewModel.onToggleFavorite(newest)

            val content = awaitList { it.groups.single().count == 1 }
            assertEquals(listOf(middle.id), content.groups.single().recordings.map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `with the filter on, callers and open callers hold only favorites`() = runTest {
        files.listing = FileListing.Files(
            listOf(
                file("CallRecord_20261216-090000_600.m4a"),
                file("CallRecord_20261216-100000_700.m4a"),
                file("CallRecord_20261216-110000_600.m4a"),
                file("CallRecord_20261216-120000_800.m4a"),
            ),
        )
        favorites.setFavorite("CallRecord_20261216-090000_600.m4a", true)
        favorites.setFavorite("CallRecord_20261216-100000_700.m4a", true)
        settings.setInitialView(RecordingsView.BY_CALLER)
        val viewModel = viewModel()
        viewModel.uiState.test {
            assertEquals(3, awaitCallers().callers.size)

            viewModel.onToggleFavoritesOnly()
            val callers = awaitCallers { it.favoritesOnly }.callers
            // Ordered by the latest favorite, and counting only the favorites.
            assertEquals(listOf("700", "600"), callers.map { it.number })
            assertEquals(listOf(1, 1), callers.map { it.count })

            viewModel.onOpenCaller(callers.last())
            val open = awaitList { it.caller != null }
            assertEquals(
                listOf("CallRecord_20261216-090000_600.m4a"),
                open.groups.single().recordings.map { it.fileName },
            )

            // Without favorites left, the caller stays open.
            viewModel.onToggleFavorite(open.groups.single().recordings.single())
            val empty = awaitList { it.groups.isEmpty() }
            assertEquals("600", empty.caller!!.number)

            viewModel.onToggleFavoritesOnly()
            assertEquals(2, awaitList { !it.favoritesOnly }.groups.single().count)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleting a recording removes its favorite, unless the deletion fails`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recordings = loadedRecordings(this)
            recordings.forEach(viewModel::onToggleFavorite)
            files.deleteResults[recordings[1].uri] = DeleteResult.NOT_FOUND
            files.deleteResults[recordings[2].uri] = DeleteResult.FAILED
            recordings.forEach(viewModel::onToggleSelection)
            viewModel.onRequestDeleteSelected()

            viewModel.onConfirmDelete()

            assertEquals(setOf(recordings[2].fileName), favorites.current)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a comment is edited, saved and published`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recording = loadedRecordings(this).first()

            viewModel.onEditComment(recording)
            assertEquals(recording, expectMostRecentItem().editingComment)

            viewModel.onSaveComment("  Call back  ")
            val state = expectMostRecentItem()
            assertNull(state.editingComment)
            assertEquals(mapOf(recording.fileName to "Call back"), state.comments)
            assertEquals(state.comments, comments.current)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `cancelling the comment dialog changes nothing`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recording = loadedRecordings(this).first()
            comments.setComment(recording.fileName, "Kept")
            viewModel.onEditComment(recording)

            viewModel.onCancelComment()

            val state = expectMostRecentItem()
            assertNull(state.editingComment)
            assertEquals(mapOf(recording.fileName to "Kept"), state.comments)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleting the comment removes it and closes the dialog`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recording = loadedRecordings(this).first()
            comments.setComment(recording.fileName, "Old")
            viewModel.onEditComment(recording)

            viewModel.onDeleteComment()

            val state = expectMostRecentItem()
            assertNull(state.editingComment)
            assertEquals(emptyMap<String, String>(), state.comments)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleting a recording removes its comment, unless the deletion fails`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recordings = loadedRecordings(this)
            recordings.forEach { comments.setComment(it.fileName, "Note") }
            files.deleteResults[recordings[1].uri] = DeleteResult.NOT_FOUND
            files.deleteResults[recordings[2].uri] = DeleteResult.FAILED
            recordings.forEach(viewModel::onToggleSelection)
            viewModel.onRequestDeleteSelected()

            viewModel.onConfirmDelete()

            assertEquals(setOf(recordings[2].fileName), comments.current.keys)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the search finds a recording by its comment, and follows changes of it`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        fun RecordingsUiState.Content.ids() = groups.flatMap { it.recordings }.map { it.id }
        viewModel.uiState.test {
            val recording = loadedRecordings(this)[1]
            comments.setComment(recording.fileName, "Pending invoice")

            viewModel.onSearchQueryChange("invoice")
            assertEquals(listOf(recording.id), awaitList { it.ids().size == 1 }.ids())

            comments.setComment(recording.fileName, "Paid")
            assertEquals(emptyList<String>(), awaitList { it.ids().isEmpty() }.ids())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a caller with a recording whose comment matches the search is listed`() = runTest {
        files.listing = threeFiles()
        comments.setComment("CallRecord_20261216-090000_1.m4a", "Pending invoice")
        settings.setInitialView(RecordingsView.BY_CALLER)
        val viewModel = viewModel()
        viewModel.uiState.test {
            awaitCallers { it.callers.size == 3 }

            viewModel.onSearchQueryChange("invoice")

            assertEquals(listOf("1"), awaitCallers { it.callers.size == 1 }.callers.map { it.number })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the reference for new recordings is published, also when it changes`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            loadedRecordings(this)
            assertNull(viewModel.uiState.value.newSince)

            val reference = Instant.parse("2026-12-20T10:00:00Z")
            lastAccess.newSince.value = reference

            assertEquals(reference, expectMostRecentItem().newSince)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `entering adds what is deleted now to what was deleted before, and discounts it once shown`() = runTest {
        // The files of the fake are dated 2023; with these names they are far older than a day.
        files.listing = threeFiles()
        settings.setAutoDeleteDays(1)
        autoDeletion.count = 2
        val viewModel = viewModel()

        viewModel.uiState.test {
            assertEquals(AutoDeletion(5), expectMostRecentItem().message)

            viewModel.onMessageShown()

            assertNull(expectMostRecentItem().message)
            assertEquals(0, autoDeletion.count)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the automatic deletion message does not replace another one`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val recording = loadedRecordings(this).first()
            viewModel.onRequestDelete(recording)
            viewModel.onConfirmDelete()
            autoDeletion.count = 2
            viewModel.onResume()
            viewModel.onResume()

            assertEquals(DeletionMessage.DELETED, expectMostRecentItem().message)
            assertEquals(2, autoDeletion.count)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the loaded recording and the one being commented are in use`() = runTest {
        files.listing = threeFiles()
        val viewModel = viewModel()
        viewModel.uiState.test {
            val (newest, middle) = loadedRecordings(this)

            viewModel.onPlayRecording(newest)
            viewModel.onEditComment(middle)
            assertTrue(newest.id in inUse)
            assertTrue(middle.id in inUse)

            viewModel.onSaveComment("Note")
            viewModel.onClosePlayer()
            assertFalse(newest.id in inUse)
            assertFalse(middle.id in inUse)
            cancelAndIgnoreRemainingEvents()
        }
    }

    /** Next list of callers that satisfies [condition]. */
    private suspend fun ReceiveTurbine<RecordingsScreenState>.awaitCallers(
        condition: (RecordingsUiState.Callers) -> Boolean = { true },
    ): RecordingsUiState.Callers {
        while (true) {
            val content = awaitItem().content
            if (content is RecordingsUiState.Callers && condition(content)) return content
        }
    }

    /** Next list of recordings that satisfies [condition]. */
    private suspend fun ReceiveTurbine<RecordingsScreenState>.awaitList(
        condition: (RecordingsUiState.Content) -> Boolean,
    ): RecordingsUiState.Content {
        while (true) {
            val content = awaitItem().content
            if (content is RecordingsUiState.Content && condition(content)) return content
        }
    }

    private fun threeFiles() = FileListing.Files(
        listOf(
            file("CallRecord_20261216-090000_1.m4a"),
            file("CallRecord_20261216-100000_2.m4a"),
            file("CallRecord_20261216-110000_3.m4a"),
        ),
    )

    /** Recordings of the first loaded list, newest first, consuming the states until then. */
    private suspend fun loadedRecordings(turbine: ReceiveTurbine<RecordingsScreenState>): List<Recording> {
        var state = turbine.awaitItem()
        while (state.content !is RecordingsUiState.Content) state = turbine.awaitItem()
        return (state.content as RecordingsUiState.Content).groups.flatMap { it.recordings }
    }

    private companion object {
        /** Longer than the `WhileSubscribed` timeout of the screen state. */
        const val STOP_TIMEOUT_MILLIS = 5_000L

        val ZONE: ZoneId = ZoneId.of("Europe/Madrid")
    }
}
