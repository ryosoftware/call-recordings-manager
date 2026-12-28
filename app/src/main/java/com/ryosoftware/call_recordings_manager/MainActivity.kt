package com.ryosoftware.call_recordings_manager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import com.ryosoftware.call_recordings_manager.di.ApplicationScope
import com.ryosoftware.call_recordings_manager.domain.repository.LastAccessRepository
import com.ryosoftware.call_recordings_manager.presentation.MainViewModel
import com.ryosoftware.call_recordings_manager.presentation.common.LocalHapticsEnabled
import com.ryosoftware.call_recordings_manager.presentation.navigation.AppNavHost
import com.ryosoftware.call_recordings_manager.presentation.theme.CallRecordingsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    @Inject
    lateinit var lastAccessRepository: LastAccessRepository

    // Not lifecycleScope: the write on leaving must survive the activity being destroyed.
    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    // Opening and leaving are those of the activity, which holds every screen: a screen of the
    // app is also stopped when navigating to another one.
    override fun onStart() {
        super.onStart()
        applicationScope.launch { lastAccessRepository.onAppOpened() }
    }

    override fun onStop() {
        super.onStop()
        // A rotation is not leaving.
        if (!isChangingConfigurations) applicationScope.launch { lastAccessRepository.onAppLeft() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            CallRecordingsTheme {
                val hapticFeedback by viewModel.hapticFeedback.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalHapticsEnabled provides hapticFeedback) {
                    AppNavHost()
                }
            }
        }
    }
}
