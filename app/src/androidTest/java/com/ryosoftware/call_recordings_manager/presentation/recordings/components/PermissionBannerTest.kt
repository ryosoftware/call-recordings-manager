package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ryosoftware.call_recordings_manager.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PermissionBannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources

    @Test
    fun grantAndHideActions() {
        var grants = 0
        var hides = 0
        composeRule.setContent {
            PermissionBanner(
                message = resources.getString(R.string.permission_contacts_message),
                actionLabel = resources.getString(R.string.permission_grant),
                onAction = { grants++ },
                onHide = { hides++ },
            )
        }
        composeRule.onNodeWithText(resources.getString(R.string.permission_grant)).performClick()
        composeRule.onNodeWithContentDescription(resources.getString(R.string.permission_notice_hide)).performClick()
        assertEquals(1, grants)
        assertEquals(1, hides)
    }
}
