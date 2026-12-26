package com.ryosoftware.call_recordings_manager.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.ryosoftware.call_recordings_manager.presentation.recordings.RecordingsScreen
import com.ryosoftware.call_recordings_manager.presentation.settings.SettingsScreen

@Composable
fun AppNavHost() {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = RecordingsRoute) {
        composable<RecordingsRoute> {
            RecordingsScreen(onOpenSettings = { navController.navigate(SettingsRoute) })
        }
        composable<SettingsRoute> {
            SettingsScreen(onNavigateUp = { navController.navigateUp() })
        }
    }
}
