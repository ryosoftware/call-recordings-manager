package com.ryosoftware.call_recordings_manager.presentation.recordings.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ryosoftware.call_recordings_manager.testing.FakeHapticFeedback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FastScrollerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val listState = LazyListState()

    // The text of the bubble is hidden from semantics, so the requests for it are recorded.
    private var labelledItem: Int? = null

    private val haptics = FakeHapticFeedback()

    @Test
    fun thumbShowsOnScrollAndDragsToTheEnd() {
        setList(items = 100)
        scroller().assertDoesNotExist()

        composeRule.mainClock.autoAdvance = false
        list().performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(500)
        scroller().assertExists()
        assertNull(labelledItem)

        scroller().performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 200f)) }
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.runOnUiThread {
            assertNotNull(labelledItem)
            assertFalse(listState.canScrollForward)
        }

        scroller().performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(3_000)
        scroller().assertDoesNotExist()
    }

    @Test
    fun dragTicksOnlyWhenTheLabelChanges() {
        setList(items = 100)

        composeRule.mainClock.autoAdvance = false
        list().performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(500)
        // Stops the fling in the middle of a "day", so that rounding cannot move to another one.
        composeRule.runOnUiThread { listState.requestScrollToItem(25) }
        composeRule.mainClock.advanceTimeBy(100)

        scroller().performTouchInput { down(center) }
        composeRule.mainClock.advanceTimeBy(500)
        // Too short to leave the day.
        scroller().performTouchInput { moveBy(Offset(0f, 2f)) }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.runOnUiThread { assertEquals(emptyList<HapticFeedbackType>(), haptics.performed) }

        scroller().performTouchInput { repeat(10) { moveBy(Offset(0f, 200f)) } }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.runOnUiThread {
            assertTrue(haptics.performed.isNotEmpty())
            assertTrue(haptics.performed.all { it == HapticFeedbackType.ContextClick })
        }
        scroller().performTouchInput { up() }
    }

    @Test
    fun shortListNeverShowsTheThumb() {
        setList(items = 10)

        composeRule.mainClock.autoAdvance = false
        list().performTouchInput { swipeUp() }
        composeRule.mainClock.advanceTimeBy(500)
        scroller().assertDoesNotExist()
    }

    private fun list() = composeRule.onNodeWithTag("list")

    private fun scroller() = composeRule.onNodeWithTag("fast_scroller")

    /** Items of 100 dp in a 500 dp high list: five per screen. Ten items share a label, as a day. */
    private fun setList(items: Int) {
        composeRule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                Box(Modifier.size(width = 300.dp, height = 500.dp)) {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize().testTag("list")) {
                        items(items) { Box(Modifier.fillMaxWidth().height(100.dp)) }
                    }
                    FastScroller(listState, Modifier.align(Alignment.CenterEnd)) { index ->
                        labelledItem = index
                        "Day ${index / 10}"
                    }
                }
            }
        }
    }
}
