package com.ryosoftware.call_recordings_manager.presentation.recordings

import com.ryosoftware.call_recordings_manager.domain.grouping.CallerGroup
import com.ryosoftware.call_recordings_manager.domain.grouping.RecordingDayGroup
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class BackActionTest {

    private val recording = Recording(
        id = "1",
        uri = "content://tree/document/1",
        fileName = "1.m4a",
        mimeType = "audio/mp4",
        startDateTime = LocalDateTime.of(2026, 12, 16, 9, 0),
        phoneNumber = "1",
    )

    private val list = RecordingsUiState.Content(
        groups = listOf(RecordingDayGroup(recording.startDateTime.toLocalDate(), listOf(recording))),
        durationsPending = false,
    )

    private val callerList = list.copy(
        caller = CallerGroup(contact = null, numbers = listOf("1"), recordings = listOf(recording)),
    )

    private val player = PlayerUiState(
        recording = recording,
        isPlaying = true,
        positionMillis = 0,
        durationMillis = null,
        error = null,
    )

    @Test
    fun `with everything open, each press undoes one thing in order`() {
        var state = RecordingsScreenState(content = callerList, player = player, selectedIds = setOf("1"))
        assertEquals(BackAction.CLEAR_SELECTION, state.backAction("1"))

        state = state.copy(selectedIds = emptySet())
        assertEquals(BackAction.CLOSE_PLAYER, state.backAction("1"))

        state = state.copy(player = null)
        assertEquals(BackAction.HIDE_ACTIONS, state.backAction("1"))
        assertEquals(BackAction.CLOSE_CALLER, state.backAction(null))
    }

    @Test
    fun `each thing open on its own is undone`() {
        val plain = RecordingsScreenState(content = list)

        assertEquals(BackAction.CLEAR_SELECTION, plain.copy(selectedIds = setOf("1")).backAction(null))
        assertEquals(BackAction.HIDE_ACTIONS, plain.backAction("1"))
        assertEquals(BackAction.CLOSE_PLAYER, plain.copy(player = player).backAction(null))
        assertEquals(BackAction.CLOSE_CALLER, RecordingsScreenState(content = callerList).backAction(null))
    }

    @Test
    fun `an action bar whose card is not listed is not hidden`() {
        val state = RecordingsScreenState(content = list.copy(groups = emptyList()))

        assertNull(state.backAction("1"))
        assertEquals(BackAction.CLOSE_PLAYER, state.copy(player = player).backAction("1"))
        assertNull(RecordingsScreenState(content = RecordingsUiState.Callers(emptyList())).backAction("1"))
    }

    @Test
    fun `with nothing to undo back is left to the system`() {
        assertNull(RecordingsScreenState(content = list).backAction(null))
        assertNull(RecordingsScreenState().backAction(null))
    }
}
