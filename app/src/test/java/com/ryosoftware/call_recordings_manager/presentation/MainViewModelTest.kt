package com.ryosoftware.call_recordings_manager.presentation

import app.cash.turbine.test
import com.ryosoftware.call_recordings_manager.testing.FakeSettingsRepository
import com.ryosoftware.call_recordings_manager.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MainViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `haptic feedback is on by default and follows the setting`() = runTest {
        val settings = FakeSettingsRepository()

        MainViewModel(settings).hapticFeedback.test {
            assertEquals(true, awaitItem())
            settings.setHapticFeedback(false)
            assertEquals(false, awaitItem())
        }
    }
}
