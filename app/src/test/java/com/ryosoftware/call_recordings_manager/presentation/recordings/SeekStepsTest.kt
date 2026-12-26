package com.ryosoftware.call_recordings_manager.presentation.recordings

import org.junit.Assert.assertEquals
import org.junit.Test

class SeekStepsTest {

    @Test
    fun `short recordings have one step per second`() {
        assertEquals(0, seekStep(999, 8_000))
        assertEquals(1, seekStep(1_000, 8_000))
        assertEquals(7, seekStep(7_999, 8_000))
    }

    @Test
    fun `long recordings have twenty steps`() {
        val duration = 600_000L

        assertEquals(0, seekStep(29_999, duration))
        assertEquals(1, seekStep(30_000, duration))
        assertEquals(19, seekStep(duration - 1, duration))
    }

    @Test
    fun `the start and the end of the bar are the first and last steps`() {
        assertEquals(0, seekStep(0, 75_000))
        assertEquals(20, seekStep(75_000, 75_000))
    }

    @Test
    fun `an unknown duration is safe`() {
        assertEquals(0, seekStep(0, 0))
    }
}
