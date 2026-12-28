package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ryosoftware.call_recordings_manager.domain.grouping.CallerGroup
import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.testing.SPANISH
import com.ryosoftware.call_recordings_manager.testing.WithLocale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(AndroidJUnit4::class)
class CallerItemTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 26)

    private fun recording(id: String, number: String) = Recording(
        id = id,
        uri = "content://tree/document/$id",
        fileName = "$id.m4a",
        mimeType = "audio/mp4",
        startDateTime = LocalDateTime.of(2026, 12, 16, 18, 16, 52),
        phoneNumber = number,
    )

    private fun caller(contact: ContactInfo?, vararg numbers: String) = CallerGroup(
        contact = contact,
        numbers = numbers.toList(),
        recordings = numbers.mapIndexed { index, number -> recording("$index", number) },
    )

    private fun show(caller: CallerGroup, onClick: () -> Unit = {}) {
        composeRule.setContent {
            WithLocale(SPANISH) { CallerItem(caller, today, onClick) }
        }
    }

    @Test
    fun aContactShowsItsNameNumbersAndCount() {
        show(caller(ContactInfo("Anna Puig", null), "684523524", "930000000"))

        composeRule.onNodeWithText("Anna Puig").assertIsDisplayed()
        composeRule.onNodeWithText("684523524, 930000000").assertIsDisplayed()
        composeRule.onNodeWithText("Última: ", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("2 grabaciones").assertIsDisplayed()
    }

    @Test
    fun aNumberWithoutContactIsShownOnce() {
        show(caller(null, "684523524"))

        composeRule.onNodeWithText("684523524").assertIsDisplayed()
        composeRule.onNodeWithText("1 grabación").assertIsDisplayed()
    }

    @Test
    fun newRecordingsAreCountedOnlyWhenThereAreSome() {
        var newCount by mutableStateOf(0)
        composeRule.setContent {
            WithLocale(SPANISH) {
                CallerItem(caller(null, "684523524", "930000000"), today, onClick = {}, newCount = newCount)
            }
        }
        composeRule.onNodeWithText("nueva", substring = true).assertDoesNotExist()

        newCount = 1
        composeRule.onNodeWithText("2 grabaciones · 1 nueva").assertIsDisplayed()

        newCount = 2
        composeRule.onNodeWithText("2 grabaciones · 2 nuevas").assertIsDisplayed()
    }

    @Test
    fun tappingItOpensIt() {
        var clicks = 0
        show(caller(null, "684523524")) { clicks++ }

        composeRule.onNodeWithText("684523524").performClick()

        assertEquals(1, clicks)
    }
}
