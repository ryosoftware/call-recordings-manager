package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import android.text.format.Formatter
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.model.CallType
import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.model.PhoneCall
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.presentation.common.LocalHapticsEnabled
import com.ryosoftware.call_recordings_manager.testing.FakeHapticFeedback
import com.ryosoftware.call_recordings_manager.testing.SPANISH
import com.ryosoftware.call_recordings_manager.testing.WithLocale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class RecordingItemTest {

    private companion object {
        const val SIZE = 1_234_567L
    }

    @get:Rule
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private val recording = Recording(
        id = "1",
        uri = "content://tree/document/1",
        fileName = "CallRecord_20261216-181652_684523524.m4a",
        mimeType = "audio/mp4",
        startDateTime = LocalDateTime.of(2026, 12, 16, 18, 16, 52),
        phoneNumber = "684523524",
        audioDuration = Duration.ofSeconds(75),
    )

    private val call = PhoneCall("684523524", Instant.EPOCH, Duration.ofMinutes(2), CallType.INCOMING)

    @Test
    fun withContactAndCallTheDescriptionIncludesNameAndCallType() {
        composeRule.setContent {
            WithLocale(SPANISH) {
                RecordingItem(recording.copy(contact = ContactInfo("Anna Puig", null), call = call), durationsPending = false)
            }
        }
        composeRule.onNodeWithContentDescription("Grabación de Anna Puig, llamada entrante, a las", substring = true)
            .assertIsDisplayed()
        composeRule.onNodeWithContentDescription("duración 1 minuto y 15 segundos", substring = true).assertIsDisplayed()
    }

    @Test
    fun durationIsShownWithSymbolsAndDescribedInWordsInSpanish() {
        val cases = mapOf(
            0L to ("0\u00A0s" to "0 segundos"),
            1L to ("1\u00A0s" to "1 segundo"),
            3L to ("3\u00A0s" to "3 segundos"),
            60L to ("1\u00A0min" to "1 minuto"),
            243L to ("4\u00A0min 3\u00A0s" to "4 minutos y 3 segundos"),
            3600L to ("1\u00A0h" to "1 hora"),
            3902L to ("1\u00A0h 5\u00A0min 2\u00A0s" to "1 hora, 5 minutos y 2 segundos"),
            7203L to ("2\u00A0h 3\u00A0s" to "2 horas y 3 segundos"),
            3661L to ("1\u00A0h 1\u00A0min 1\u00A0s" to "1 hora, 1 minuto y 1 segundo"),
        )
        var seconds by mutableStateOf(0L)
        composeRule.setContent {
            WithLocale(SPANISH) {
                RecordingItem(recording.copy(audioDuration = Duration.ofSeconds(seconds)), durationsPending = false)
            }
        }
        for ((value, texts) in cases) {
            val (symbols, words) = texts
            seconds = value
            composeRule.onNodeWithContentDescription("duración $words", substring = true).assertIsDisplayed()
            composeRule.onNode(textEndsWith(" · $symbols"), useUnmergedTree = true).assertExists()
        }
    }

    @Test
    fun durationIsShownWithSymbolsAndDescribedInWordsInEnglish() {
        val cases = mapOf(
            1L to ("1\u00A0s" to "1 second"),
            243L to ("4\u00A0min 3\u00A0s" to "4 minutes and 3 seconds"),
            7203L to ("2\u00A0h 3\u00A0s" to "2 hours and 3 seconds"),
            3661L to ("1\u00A0h 1\u00A0min 1\u00A0s" to "1 hour, 1 minute and 1 second"),
        )
        var seconds by mutableStateOf(0L)
        composeRule.setContent {
            WithLocale(Locale.ENGLISH) {
                RecordingItem(recording.copy(audioDuration = Duration.ofSeconds(seconds)), durationsPending = false)
            }
        }
        for ((value, texts) in cases) {
            val (symbols, words) = texts
            seconds = value
            composeRule.onNodeWithContentDescription("duration $words", substring = true).assertIsDisplayed()
            composeRule.onNode(textEndsWith(" · $symbols"), useUnmergedTree = true).assertExists()
        }
    }

    /** The visible line starts with the time, whose format depends on the locale. */
    private fun textEndsWith(suffix: String) = SemanticsMatcher("text ends with '$suffix'") { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text.endsWith(suffix) } == true
    }

    @Test
    fun withoutContactOrCallTheNumberIsTheTitleAndNoCallTypeIsGiven() {
        composeRule.setContent { WithLocale(SPANISH) { RecordingItem(recording, durationsPending = false) } }
        composeRule.onNodeWithContentDescription("Grabación de 684523524, a las", substring = true).assertIsDisplayed()
    }

    @Test
    fun missingDurationIsDescribedAsPendingOrUnknown() {
        composeRule.setContent { RecordingItem(recording.copy(audioDuration = null), durationsPending = true) }
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_duration_pending), substring = true)
            .assertIsDisplayed()
    }

    @Test
    fun theLoadedCardSaysWhetherItIsPlaying() {
        var isLoaded by mutableStateOf(false)
        var isPlaying by mutableStateOf(false)
        composeRule.setContent {
            RecordingItem(recording, durationsPending = false, isPlaying = isPlaying, isLoaded = isLoaded)
        }
        val card = composeRule.onNodeWithContentDescription("684523524", substring = true)
        card.assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))

        isLoaded = true
        isPlaying = true
        card.assert(hasState(resources.getString(R.string.recording_state_playing)))

        isPlaying = false
        card.assert(hasState(resources.getString(R.string.recording_state_loaded)))
    }

    private fun hasState(description: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, description)

    @Test
    fun fileTypeAndSizeAreShownOnlyWhileExpanded() {
        var expanded by mutableStateOf(false)
        composeRule.setContent {
            RecordingItem(recording.copy(sizeBytes = SIZE), durationsPending = false, expanded = expanded)
        }
        val line = "M4A · ${formattedSize()}"
        composeRule.onNodeWithContentDescription("M4A", substring = true, useUnmergedTree = true).assertDoesNotExist()

        expanded = true
        composeRule.onNodeWithContentDescription(line, useUnmergedTree = true).assertIsDisplayed()
        // Also part of what is announced for the card.
        composeRule.onNodeWithContentDescription(line).assertIsDisplayed()

        expanded = false
        composeRule.onNodeWithContentDescription("M4A", substring = true, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun theFileLineShowsOnlyWhatIsKnown() {
        var shown by mutableStateOf(recording)
        composeRule.setContent { RecordingItem(shown, durationsPending = false, expanded = true) }
        composeRule.onNodeWithContentDescription("M4A", useUnmergedTree = true).assertIsDisplayed()

        shown = recording.copy(fileName = "call", sizeBytes = SIZE)
        composeRule.onNodeWithContentDescription(formattedSize(), useUnmergedTree = true).assertIsDisplayed()

        shown = recording.copy(fileName = "call")
        composeRule.onNodeWithContentDescription("M4A", substring = true, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(formattedSize(), substring = true, useUnmergedTree = true)
            .assertDoesNotExist()
    }

    private fun formattedSize() =
        Formatter.formatShortFileSize(InstrumentationRegistry.getInstrumentation().targetContext, SIZE)

    @Test
    fun playButtonStartsPlaybackAndBecomesPauseWhilePlaying() {
        var plays = 0
        composeRule.setContent { RecordingItem(recording, durationsPending = false, expanded = true, onPlay = { plays++ }) }
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_play, "684523524")).performClick()
        assertEquals(1, plays)
    }

    @Test
    fun pauseButtonIsShownWhilePlaying() {
        composeRule.setContent { RecordingItem(recording, durationsPending = false, isPlaying = true, expanded = true) }
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_pause, "684523524"))
            .assertIsDisplayed()
    }

    @Test
    fun actionBarOffersShareAndDelete() {
        var shares = 0
        var deletes = 0
        composeRule.setContent {
            RecordingItem(
                recording,
                durationsPending = false,
                expanded = true,
                onShare = { shares++ },
                onDelete = { deletes++ },
            )
        }

        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_share, "684523524"))
            .performClick()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_delete, "684523524"))
            .performClick()

        assertEquals(1, shares)
        assertEquals(1, deletes)
    }

    @Test
    fun theStarReflectsTheFavoriteStateAndCallsBack() {
        var favorite by mutableStateOf(false)
        composeRule.setContent {
            RecordingItem(
                recording,
                durationsPending = false,
                expanded = true,
                isFavorite = favorite,
                onToggleFavorite = { favorite = !favorite },
            )
        }
        val star = composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_favorite))
        star.assertIsOff()

        star.performClick()

        star.assertIsOn()
        composeRule.runOnIdle { assertEquals(true, favorite) }
    }

    @Test
    fun aCardThatIsNotFavoriteHasNoStarWhileFolded() {
        composeRule.setContent { RecordingItem(recording, durationsPending = false) }
        listOf(R.string.recording_favorite, R.string.recording_unfavorite).forEach {
            composeRule.onNodeWithContentDescription(resources.getString(it), useUnmergedTree = true)
                .assertDoesNotExist()
        }
    }

    @Test
    fun theStarOfAFoldedFavoriteRemovesItWithoutOpeningTheCard() {
        var favoriteToggles = 0
        var actionToggles = 0
        composeRule.setContent {
            RecordingItem(
                recording,
                durationsPending = false,
                isFavorite = true,
                onToggleFavorite = { favoriteToggles++ },
                onToggleActions = { actionToggles++ },
            )
        }

        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_unfavorite)).performClick()

        composeRule.runOnIdle {
            assertEquals(1, favoriteToggles)
            assertEquals(0, actionToggles)
        }
    }

    @Test
    fun whileSelectingTheStarOfAFavoriteIsNotAButton() {
        composeRule.setContent {
            RecordingItem(recording, durationsPending = false, isFavorite = true, selecting = true)
        }
        composeRule.onNodeWithContentDescription(
            resources.getString(R.string.recording_unfavorite),
            useUnmergedTree = true,
        ).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(
            resources.getString(R.string.recording_favorite),
            useUnmergedTree = true,
        ).assertIsDisplayed()
    }

    @Test
    fun theCommentIsShownFoldedAndExpanded() {
        var expanded by mutableStateOf(false)
        composeRule.setContent {
            RecordingItem(recording, durationsPending = false, expanded = expanded, comment = "Call back")
        }
        val description = resources.getString(R.string.comment_description, "Call back")
        composeRule.onNodeWithContentDescription(description, useUnmergedTree = true).assertIsDisplayed()
        // Also part of what is announced for the card.
        composeRule.onNodeWithContentDescription(description).assertIsDisplayed()

        expanded = true
        composeRule.onNodeWithContentDescription(description, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun aRecordingWithoutCommentShowsNone() {
        composeRule.setContent { RecordingItem(recording, durationsPending = false, expanded = true) }
        composeRule.onNodeWithContentDescription(
            resources.getString(R.string.comment_description, ""),
            substring = true,
            useUnmergedTree = true,
        ).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_add_comment))
            .assertIsDisplayed()
    }

    @Test
    fun theCommentButtonCallsBackWithoutTogglingTheCard() {
        var edits = 0
        var toggles = 0
        composeRule.setContent {
            RecordingItem(
                recording,
                durationsPending = false,
                expanded = true,
                comment = "Call back",
                onEditComment = { edits++ },
                onToggleActions = { toggles++ },
            )
        }

        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_edit_comment)).performClick()

        composeRule.runOnIdle {
            assertEquals(1, edits)
            assertEquals(0, toggles)
        }
    }

    @Test
    fun onlyANewRecordingIsLabelledAndDescribedAsSuch() {
        var isNew by mutableStateOf(false)
        composeRule.setContent {
            WithLocale(SPANISH) { RecordingItem(recording, durationsPending = false, isNew = isNew) }
        }
        composeRule.onNodeWithContentDescription("Nueva", useUnmergedTree = true).assertDoesNotExist()

        isNew = true
        composeRule.onNodeWithContentDescription("Nueva", useUnmergedTree = true).assertIsDisplayed()
        // Also part of what is announced for the card.
        composeRule.onNodeWithContentDescription("Nueva").assertIsDisplayed()
    }

    @Test
    fun callButtonCallsWhenTheBarIsShown() {
        var calls = 0
        composeRule.setContent { RecordingItem(recording, durationsPending = false, expanded = true, onCall = { calls++ }) }
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_call, "684523524")).performClick()
        assertEquals(1, calls)
    }

    @Test
    fun callButtonIsNotShownWhenCallsAreNotPossible() {
        composeRule.setContent { RecordingItem(recording, durationsPending = false, expanded = true, onCall = null) }
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_call, "684523524"))
            .assertDoesNotExist()
    }

    @Test
    fun showCallerButtonShowsTheCallerRecordings() {
        var shown = 0
        composeRule.setContent {
            RecordingItem(recording, durationsPending = false, expanded = true, onShowCaller = { shown++ })
        }
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_show_caller, "684523524"))
            .performClick()
        assertEquals(1, shown)
    }

    @Test
    fun showCallerButtonIsNotShownWithoutAnAction() {
        composeRule.setContent {
            RecordingItem(recording, durationsPending = false, expanded = true, onShowCaller = null)
        }
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_show_caller, "684523524"))
            .assertDoesNotExist()
    }

    @Test
    fun tappingTheCardShowsTheActionsWithoutStartingPlayback() {
        var expanded by mutableStateOf(false)
        var toggles = 0
        var plays = 0
        composeRule.setContent {
            RecordingItem(
                recording,
                durationsPending = false,
                onPlay = { plays++ },
                expanded = expanded,
                onToggleActions = {
                    toggles++
                    expanded = !expanded
                },
            )
        }
        val play = resources.getString(R.string.recording_play, "684523524")
        composeRule.onNodeWithContentDescription(play).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_share, "684523524"))
            .assertDoesNotExist()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_delete, "684523524"))
            .assertDoesNotExist()

        composeRule.onNodeWithContentDescription("684523524", substring = true).performClick()

        composeRule.onNodeWithContentDescription(play).assertIsDisplayed()
        assertEquals(1, toggles)
        assertEquals(0, plays)
    }

    @Test
    fun tappingTheCardAndABarButtonTickOnceEach() {
        val haptics = FakeHapticFeedback()
        var expanded by mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                RecordingItem(
                    recording,
                    durationsPending = false,
                    expanded = expanded,
                    onToggleActions = { expanded = !expanded },
                )
            }
        }

        composeRule.onNodeWithContentDescription("684523524", substring = true).performClick()
        composeRule.runOnIdle { assertEquals(listOf(HapticFeedbackType.ContextClick), haptics.performed) }

        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_share, "684523524"))
            .performClick()
        composeRule.runOnIdle { assertEquals(List(2) { HapticFeedbackType.ContextClick }, haptics.performed) }
    }

    @Test
    fun withHapticsOffTheCardAndTheBarButtonsDoNotTick() {
        val haptics = FakeHapticFeedback()
        var expanded by mutableStateOf(false)
        composeRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics, LocalHapticsEnabled provides false) {
                RecordingItem(
                    recording,
                    durationsPending = false,
                    expanded = expanded,
                    onToggleActions = { expanded = !expanded },
                )
            }
        }

        composeRule.onNodeWithContentDescription("684523524", substring = true).performClick()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.recording_share, "684523524"))
            .performClick()
        composeRule.runOnIdle { assertEquals(emptyList<HapticFeedbackType>(), haptics.performed) }
    }

    @Test
    fun longPressingTheCardSelectsItAndTicksOnce() {
        val haptics = FakeHapticFeedback()
        var selections = 0
        var toggles = 0
        composeRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                RecordingItem(
                    recording,
                    durationsPending = false,
                    onToggleActions = { toggles++ },
                    onToggleSelection = { selections++ },
                )
            }
        }

        composeRule.onNodeWithContentDescription("684523524", substring = true).performTouchInput { longClick() }

        composeRule.runOnIdle {
            assertEquals(1, selections)
            assertEquals(0, toggles)
            assertEquals(listOf(HapticFeedbackType.ContextClick), haptics.performed)
        }
    }

    @Test
    fun whileSelectingATapTogglesTheCheckboxAndThereIsNoActionBar() {
        var selected by mutableStateOf(false)
        composeRule.setContent {
            RecordingItem(
                recording,
                durationsPending = false,
                expanded = true,
                selecting = true,
                selected = selected,
                onToggleSelection = { selected = !selected },
            )
        }
        val card = composeRule.onNodeWithContentDescription("684523524", substring = true)
        card.assertIsOff()

        card.performClick()

        card.assertIsOn()
        listOf(R.string.recording_play, R.string.recording_share, R.string.recording_delete).forEach {
            composeRule.onNodeWithContentDescription(resources.getString(it, "684523524")).assertDoesNotExist()
        }
    }
}
