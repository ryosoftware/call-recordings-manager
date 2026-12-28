package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ryosoftware.call_recordings_manager.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CommentDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Test
    fun saveReturnsTheTextTypedAfterTheStoredOne() {
        val saved = mutableListOf<String>()
        composeRule.setContent {
            CommentDialog(comment = "Call", onSave = { saved += it }, onDelete = {}, onCancel = {})
        }

        // The cursor starts at the end.
        composeRule.onNode(hasSetTextAction()).performTextInput(" back")
        composeRule.onNodeWithText(resources.getString(R.string.action_save)).performClick()

        composeRule.runOnIdle { assertEquals(listOf("Call back"), saved) }
    }

    @Test
    fun withoutAStoredCommentThereIsNoDeleteButton() {
        composeRule.setContent { CommentDialog(comment = null, onSave = {}, onDelete = {}, onCancel = {}) }
        composeRule.onNodeWithText(resources.getString(R.string.action_delete)).assertDoesNotExist()
    }

    @Test
    fun aStoredCommentCanBeDeleted() {
        var deletes = 0
        composeRule.setContent {
            CommentDialog(comment = "Call back", onSave = {}, onDelete = { deletes++ }, onCancel = {})
        }

        composeRule.onNodeWithText(resources.getString(R.string.action_delete)).performClick()

        composeRule.runOnIdle { assertEquals(1, deletes) }
    }
}
