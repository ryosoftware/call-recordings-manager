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
import com.ryosoftware.call_recordings_manager.presentation.MainViewModel
import com.ryosoftware.call_recordings_manager.presentation.common.LocalHapticsEnabled
import com.ryosoftware.call_recordings_manager.presentation.navigation.AppNavHost
import com.ryosoftware.call_recordings_manager.presentation.theme.CallRecordingsTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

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
