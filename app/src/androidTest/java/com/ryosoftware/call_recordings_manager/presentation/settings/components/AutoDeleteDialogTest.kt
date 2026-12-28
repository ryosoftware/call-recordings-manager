package com.ryosoftware.call_recordings_manager.presentation.settings.components

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.usecase.AutoDeletionPreview
import com.ryosoftware.call_recordings_manager.presentation.settings.AutoDeletionPreviewState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

/**
 * Texts are read from the resources in the device language: a dialog has its own window, which
 * WithLocale does not reach.
 */
@RunWith(AndroidJUnit4::class)
class AutoDeleteDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    private val now = Instant.parse("2026-12-28T12:00:00Z")

    /** One recording 100 days old and another 10 days old. */
    private val loaded = AutoDeletionPreviewState.Loaded(
        AutoDeletionPreview(listOf(now.minusSeconds(100 * DAY), now.minusSeconds(10 * DAY)), now),
    )

    private val confirmed = mutableListOf<Int>()

    private fun show(preview: AutoDeletionPreviewState, currentDays: Int? = null) {
        composeRule.setContent {
            AutoDeleteDialog(currentDays, preview, onConfirm = { confirmed += it }, onCancel = {})
        }
    }

    private fun willBeDeleted(count: Int) = resources.getQuantityString(R.plurals.auto_delete_preview, count, count)

    @Test
    fun theCountFollowsTheDaysTyped() {
        show(loaded)
        composeRule.onNodeWithText(willBeDeleted(1)).assertExists()

        composeRule.onNode(hasSetTextAction()).performTextReplacement("5")
        composeRule.onNodeWithText(willBeDeleted(2)).assertExists()

        composeRule.onNode(hasSetTextAction()).performTextReplacement("200")
        composeRule.onNodeWithText(resources.getString(R.string.auto_delete_preview_none)).assertExists()
        composeRule.onNodeWithText(resources.getString(R.string.auto_delete_turn_on)).performClick()

        composeRule.runOnIdle { assertEquals(listOf(200), confirmed) }
    }

    @Test
    fun zeroDaysCannotBeConfirmed() {
        show(loaded, currentDays = 30)

        composeRule.onNode(hasSetTextAction()).performTextReplacement("0")

        composeRule.onNodeWithText(resources.getString(R.string.action_save)).assertIsNotEnabled()
    }

    @Test
    fun nothingCanBeConfirmedWhileThePreviewLoads() {
        show(AutoDeletionPreviewState.Loading)

        composeRule.onNodeWithText(resources.getString(R.string.auto_delete_preview_loading)).assertExists()
        composeRule.onNodeWithText(resources.getString(R.string.auto_delete_turn_on)).assertIsNotEnabled()
    }

    private companion object {
        const val DAY = 86_400L
    }
}
