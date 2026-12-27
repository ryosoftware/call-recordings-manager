package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.player.PlaybackError
import com.ryosoftware.call_recordings_manager.presentation.recordings.PlayerUiState
import com.ryosoftware.call_recordings_manager.testing.FakeHapticFeedback
import com.ryosoftware.call_recordings_manager.testing.SPANISH
import com.ryosoftware.call_recordings_manager.testing.WithLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class PlayerPanelTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private val today = LocalDate.of(2026, 12, 26)

    private val state = PlayerUiState(
        recording = Recording(
            id = "1",
            uri = "content://tree/document/1",
            fileName = "CallRecord_20261216-181652_684523524.m4a",
            mimeType = "audio/mp4",
            startDateTime = LocalDateTime.of(2026, 12, 16, 18, 16, 52),
            phoneNumber = "684523524",
        ),
        isPlaying = true,
        positionMillis = 41_000,
        durationMillis = 75_000,
        error = null,
    )

    @Test
    fun controlsShowPositionAndDurationAndCallBack() {
        var toggles = 0
        var closes = 0
        composeRule.setContent { PlayerPanel(state, today, onPlayPause = { toggles++ }, onSeek = {}, onClose = { closes++ }, onOpenSettings = {}) }

        composeRule.onNodeWithContentDescription(resources.getString(R.string.player_position))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, resources.getString(R.string.player_position_state, "0:41", "1:15")))

        composeRule.onNodeWithContentDescription(resources.getString(R.string.player_pause)).performClick()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.player_close)).performClick()
        assertEquals(1, toggles)
        assertEquals(1, closes)
    }

    @Test
    fun withoutContactTheNumberIsShownOnceWithDateAndDuration() {
        composeRule.setContent { WithLocale(SPANISH) { PlayerPanel(state, today, {}, {}, {}, {}) } }

        composeRule.onAllNodesWithText("684523524", useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNodeWithText("16 dic", substring = true, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("· 1\u00A0min 15\u00A0s", substring = true, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("· 1 minuto y 15 segundos", substring = true).assertIsDisplayed()
    }

    @Test
    fun withContactTheNameAndTheNumberAreShown() {
        val recording = state.recording.copy(contact = ContactInfo("Anna Puig", photoUri = null))
        composeRule.setContent { PlayerPanel(state.copy(recording = recording), today, {}, {}, {}, {}) }

        composeRule.onNodeWithText("Anna Puig").assertIsDisplayed()
        composeRule.onNodeWithText("684523524").assertIsDisplayed()
    }

    @Test
    fun seekBarHasAFullSizeTouchTarget() {
        composeRule.setContent { PlayerPanel(state, today, {}, {}, {}, {}) }

        composeRule.onNodeWithContentDescription(resources.getString(R.string.player_position))
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun draggingTheSeekBarTicksButPlaybackAdvancingDoesNot() {
        val haptics = FakeHapticFeedback()
        var shown by mutableStateOf(state)
        composeRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) { PlayerPanel(shown, today, {}, {}, {}, {}) }
        }

        shown = state.copy(positionMillis = 60_000)
        composeRule.runOnIdle { assertEquals(emptyList<HapticFeedbackType>(), haptics.performed) }

        composeRule.onNodeWithContentDescription(resources.getString(R.string.player_position))
            .performTouchInput { swipeRight() }
        composeRule.runOnIdle {
            assertTrue(haptics.performed.isNotEmpty())
            assertTrue(haptics.performed.all { it == HapticFeedbackType.ContextClick })
        }
    }

    @Test
    fun errorReplacesTheControls() {
        composeRule.setContent {
            PlayerPanel(state.copy(isPlaying = false, error = PlaybackError.UNSUPPORTED_FORMAT), today, {}, {}, {}, {})
        }
        composeRule.onNodeWithText(resources.getString(R.string.player_error_unsupported)).assertIsDisplayed()
        composeRule.onNodeWithText("684523524").assertIsDisplayed()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.player_close)).assertIsDisplayed()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.player_position)).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.player_play)).assertDoesNotExist()
        composeRule.onNodeWithText(resources.getString(R.string.action_open_settings)).assertDoesNotExist()
    }

    @Test
    fun missingPermissionErrorOffersTheSettings() {
        var opened = 0
        composeRule.setContent {
            PlayerPanel(
                state.copy(isPlaying = false, error = PlaybackError.NO_PERMISSION),
                today,
                onPlayPause = {},
                onSeek = {},
                onClose = {},
                onOpenSettings = { opened++ },
            )
        }

        composeRule.onNodeWithText(resources.getString(R.string.player_error_no_permission)).assertIsDisplayed()
        composeRule.onNodeWithText(resources.getString(R.string.action_open_settings)).assertIsDisplayed().performClick()
        assertEquals(1, opened)
    }
}
