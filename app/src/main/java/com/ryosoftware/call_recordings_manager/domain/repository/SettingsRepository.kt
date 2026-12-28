package com.ryosoftware.call_recordings_manager.domain.repository

import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.RecordingsView
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {

    /** Current settings; emits again whenever they change. */
    val settings: Flow<AppSettings>

    /** Choosing a different directory also turns the automatic deletion off. */
    suspend fun setDirectoryUri(uri: String)

    /**
     * Stores [config] as is. Callers must validate first (see SaveFileNamePatternUseCase). A
     * different one also turns the automatic deletion off.
     */
    suspend fun setFileNamePattern(config: FileNamePatternConfig)

    /** Stops showing the notice of [permission] in the recordings list, permanently. */
    suspend fun hidePermissionNotice(permission: AppPermission)

    /** Remembers, or forgets, that Android no longer shows the dialog of [permission]. */
    suspend fun setPermissionPermanentlyDenied(permission: AppPermission, denied: Boolean)

    suspend fun setHapticFeedback(enabled: Boolean)

    suspend fun setInitialView(view: RecordingsView)

    /** Age after which recordings are deleted automatically, or null to turn that off. */
    suspend fun setAutoDeleteDays(days: Int?)
}
