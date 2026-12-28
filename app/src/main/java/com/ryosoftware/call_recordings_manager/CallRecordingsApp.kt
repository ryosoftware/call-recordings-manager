package com.ryosoftware.call_recordings_manager

import android.app.Application
import com.ryosoftware.call_recordings_manager.di.ApplicationScope
import com.ryosoftware.call_recordings_manager.domain.repository.AutoDeletionScheduler
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class CallRecordingsApp : Application() {

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var autoDeletionScheduler: AutoDeletionScheduler

    @Inject
    @ApplicationScope
    lateinit var applicationScope: CoroutineScope

    override fun onCreate() {
        super.onCreate()
        // The background job exists only while the automatic deletion is on.
        applicationScope.launch {
            settingsRepository.settings
                .map { it.autoDeleteDays != null }
                .distinctUntilChanged()
                .collect { on -> if (on) autoDeletionScheduler.schedule() else autoDeletionScheduler.cancel() }
        }
    }
}
