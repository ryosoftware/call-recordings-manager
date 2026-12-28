package com.ryosoftware.call_recordings_manager.presentation.settings

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.RecordingsView
import com.ryosoftware.call_recordings_manager.presentation.common.withHaptic
import com.ryosoftware.call_recordings_manager.presentation.settings.components.AutoDeleteDialog
import com.ryosoftware.call_recordings_manager.presentation.settings.components.AutoDeleteSection
import com.ryosoftware.call_recordings_manager.presentation.settings.components.DirectorySection
import com.ryosoftware.call_recordings_manager.presentation.settings.components.FileNamePatternSection
import com.ryosoftware.call_recordings_manager.presentation.settings.components.HapticFeedbackSection
import com.ryosoftware.call_recordings_manager.presentation.settings.components.InitialViewSection
import com.ryosoftware.call_recordings_manager.presentation.settings.components.PermissionsSection
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    onNavigateUp: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val pickerUnavailableText = stringResource(R.string.settings_directory_picker_unavailable)

    // Permissions may have been changed or the folder removed while away from the screen.
    LifecycleResumeEffect(Unit) {
        viewModel.refreshDirectory()
        viewModel.refreshPermissions()
        onPauseOrDispose { }
    }

    val directoryPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.onDirectorySelected(it.toString()) }
    }

    state.message?.let { message ->
        val text = stringResource(message.textRes())
        LaunchedEffect(message) {
            snackbarHostState.showSnackbar(text)
            viewModel.onMessageShown()
        }
    }

    SettingsContent(
        state = state,
        patternInput = viewModel.patternInput,
        snackbarHostState = snackbarHostState,
        onNavigateUp = onNavigateUp,
        onPickDirectory = {
            try {
                directoryPicker.launch(state.pickerInitialUri?.toUri())
            } catch (_: ActivityNotFoundException) {
                scope.launch { snackbarHostState.showSnackbar(pickerUnavailableText) }
            }
        },
        onRestoreDefaultFormat = viewModel::onRestoreDefaultFormat,
        onRegexChange = viewModel::onRegexChange,
        onDateFormatChange = viewModel::onDateFormatChange,
        onTimeFormatChange = viewModel::onTimeFormatChange,
        onSavePattern = viewModel::onSavePattern,
        onPermissionResult = viewModel::refreshPermissions,
        onPermissionDenialChange = viewModel::onPermissionDenialChange,
        onHapticFeedbackChange = viewModel::onHapticFeedbackChange,
        onInitialViewChange = viewModel::onInitialViewChange,
        onSetUpAutoDelete = viewModel::onSetUpAutoDelete,
        onDisableAutoDelete = viewModel::onDisableAutoDelete,
    )

    state.autoDeleteDialog?.let { dialog ->
        AutoDeleteDialog(
            currentDays = dialog.currentDays,
            preview = dialog.preview,
            onConfirm = viewModel::onConfirmAutoDelete,
            onCancel = viewModel::onCancelAutoDelete,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsContent(
    state: SettingsUiState,
    patternInput: FileNamePatternConfig?,
    snackbarHostState: SnackbarHostState,
    onNavigateUp: () -> Unit,
    onPickDirectory: () -> Unit,
    onRestoreDefaultFormat: () -> Unit,
    onRegexChange: (String) -> Unit,
    onDateFormatChange: (String) -> Unit,
    onTimeFormatChange: (String) -> Unit,
    onSavePattern: () -> Unit,
    onPermissionResult: () -> Unit,
    onPermissionDenialChange: (AppPermission, Boolean) -> Unit,
    onHapticFeedbackChange: (Boolean) -> Unit,
    onInitialViewChange: (RecordingsView) -> Unit,
    onSetUpAutoDelete: () -> Unit,
    onDisableAutoDelete: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = withHaptic(onNavigateUp)) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                // Readable line length on tablets / landscape.
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                DirectorySection(state = state.directory, onPickDirectory = onPickDirectory)
                state.autoDelete?.let { autoDelete ->
                    HorizontalDivider()
                    AutoDeleteSection(
                        days = autoDelete.days,
                        onSetUp = onSetUpAutoDelete,
                        onDisable = onDisableAutoDelete,
                    )
                }
                HorizontalDivider()

                val pattern = state.pattern
                if (pattern == null || patternInput == null) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                } else {
                    FileNamePatternSection(
                        state = pattern,
                        input = patternInput,
                        onRestoreDefaultFormat = onRestoreDefaultFormat,
                        onRegexChange = onRegexChange,
                        onDateFormatChange = onDateFormatChange,
                        onTimeFormatChange = onTimeFormatChange,
                        onSave = onSavePattern,
                    )
                }
                state.initialView?.let { view ->
                    HorizontalDivider()
                    InitialViewSection(selected = view, onViewChange = onInitialViewChange)
                }
                state.hapticFeedback?.let { enabled ->
                    HorizontalDivider()
                    HapticFeedbackSection(enabled = enabled, onEnabledChange = onHapticFeedbackChange)
                }
                HorizontalDivider()
                PermissionsSection(
                    permissions = state.permissions,
                    onPermissionResult = onPermissionResult,
                    onPermissionDenialChange = onPermissionDenialChange,
                )
            }
        }
    }
}

private fun SettingsMessage.textRes(): Int = when (this) {
    SettingsMessage.PATTERN_SAVED -> R.string.settings_message_pattern_saved
    SettingsMessage.DIRECTORY_SAVED -> R.string.settings_message_directory_saved
    SettingsMessage.DIRECTORY_ACCESS_FAILED -> R.string.settings_message_directory_failed
}
