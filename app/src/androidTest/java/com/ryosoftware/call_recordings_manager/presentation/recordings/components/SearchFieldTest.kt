package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
class SearchFieldTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Test
    fun typingUpdatesTheQueryAndClearEmptiesIt() {
        var query by mutableStateOf("")
        composeRule.setContent { SearchField(query = query, onQueryChange = { query = it }) }
        val clear = resources.getString(R.string.search_clear)

        composeRule.onNodeWithContentDescription(clear).assertDoesNotExist()
        composeRule.onNodeWithText(resources.getString(R.string.search_placeholder)).performTextInput("684 52")
        assertEquals("684 52", query)

        composeRule.onNodeWithContentDescription(clear).performClick()
        assertEquals("", query)
        composeRule.onNodeWithContentDescription(clear).assertDoesNotExist()
    }
}
