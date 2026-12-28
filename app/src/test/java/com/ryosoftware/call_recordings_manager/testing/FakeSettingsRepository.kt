package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.RecordingsView
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {

    private val state = MutableStateFlow(initial)

    override val settings: StateFlow<AppSettings> = state

    val current: AppSettings get() = state.value

    override suspend fun setDirectoryUri(uri: String) = state.update {
        it.copy(directoryUri = uri, autoDeleteDays = it.autoDeleteDays.takeIf { _ -> it.directoryUri == uri })
    }

    override suspend fun setAutoDeleteDays(days: Int?) = state.update { it.copy(autoDeleteDays = days) }

    override suspend fun setHapticFeedback(enabled: Boolean) = state.update { it.copy(hapticFeedback = enabled) }

    override suspend fun setInitialView(view: RecordingsView) = state.update { it.copy(initialView = view) }

    override suspend fun setFileNamePattern(config: FileNamePatternConfig) = state.update {
        it.copy(fileNamePattern = config, autoDeleteDays = it.autoDeleteDays.takeIf { _ -> it.fileNamePattern == config })
    }

    override suspend fun hidePermissionNotice(permission: AppPermission) =
        state.update { it.copy(hiddenPermissionNotices = it.hiddenPermissionNotices + permission) }

    override suspend fun setPermissionPermanentlyDenied(permission: AppPermission, denied: Boolean) =
        state.update {
            val current = it.permanentlyDeniedPermissions
            it.copy(permanentlyDeniedPermissions = if (denied) current + permission else current - permission)
        }
}
