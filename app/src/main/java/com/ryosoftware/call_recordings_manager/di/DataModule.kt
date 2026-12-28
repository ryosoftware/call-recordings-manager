package com.ryosoftware.call_recordings_manager.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import com.ryosoftware.call_recordings_manager.data.background.JobSchedulerAutoDeletionScheduler
import com.ryosoftware.call_recordings_manager.data.contacts.CachingContactRepository
import com.ryosoftware.call_recordings_manager.data.contacts.ContactLookup
import com.ryosoftware.call_recordings_manager.data.contacts.ContactsProviderLookup
import com.ryosoftware.call_recordings_manager.data.permission.AndroidPermissionRepository
import com.ryosoftware.call_recordings_manager.data.phone.AndroidCallLogRepository
import com.ryosoftware.call_recordings_manager.data.phone.DeviceRegion
import com.ryosoftware.call_recordings_manager.data.phone.LibPhoneNumberMatcher
import com.ryosoftware.call_recordings_manager.data.settings.DataStoreAutoDeletionRepository
import com.ryosoftware.call_recordings_manager.data.settings.DataStoreCommentsRepository
import com.ryosoftware.call_recordings_manager.data.settings.DataStoreFavoritesRepository
import com.ryosoftware.call_recordings_manager.data.settings.DataStoreLastAccessRepository
import com.ryosoftware.call_recordings_manager.data.settings.DataStoreSettingsRepository
import com.ryosoftware.call_recordings_manager.data.storage.AudioDurationReader
import com.ryosoftware.call_recordings_manager.data.storage.CachedAudioDurationRepository
import com.ryosoftware.call_recordings_manager.data.storage.DurationCacheStore
import com.ryosoftware.call_recordings_manager.data.storage.MediaMetadataDurationReader
import com.ryosoftware.call_recordings_manager.data.storage.SafRecordingFileRepository
import com.ryosoftware.call_recordings_manager.domain.matching.PhoneNumberMatcher
import com.ryosoftware.call_recordings_manager.domain.repository.AudioDurationRepository
import com.ryosoftware.call_recordings_manager.domain.repository.AutoDeletionRepository
import com.ryosoftware.call_recordings_manager.domain.repository.AutoDeletionScheduler
import com.ryosoftware.call_recordings_manager.domain.repository.CallLogRepository
import com.ryosoftware.call_recordings_manager.domain.repository.CommentsRepository
import com.ryosoftware.call_recordings_manager.domain.repository.ContactRepository
import com.ryosoftware.call_recordings_manager.domain.repository.FavoritesRepository
import com.ryosoftware.call_recordings_manager.domain.repository.LastAccessRepository
import com.ryosoftware.call_recordings_manager.domain.repository.PermissionRepository
import com.ryosoftware.call_recordings_manager.domain.repository.RecordingFileRepository
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import com.ryosoftware.call_recordings_manager.domain.repository.TimeZoneProvider
import java.io.File
import java.time.Clock
import java.time.ZoneId
import javax.inject.Singleton
import kotlin.time.TimeSource

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    abstract fun bindSettingsRepository(impl: DataStoreSettingsRepository): SettingsRepository

    @Binds
    abstract fun bindFavoritesRepository(impl: DataStoreFavoritesRepository): FavoritesRepository

    @Binds
    abstract fun bindCommentsRepository(impl: DataStoreCommentsRepository): CommentsRepository

    @Binds
    abstract fun bindLastAccessRepository(impl: DataStoreLastAccessRepository): LastAccessRepository

    @Binds
    abstract fun bindAutoDeletionRepository(impl: DataStoreAutoDeletionRepository): AutoDeletionRepository

    @Binds
    abstract fun bindAutoDeletionScheduler(impl: JobSchedulerAutoDeletionScheduler): AutoDeletionScheduler

    @Binds
    abstract fun bindRecordingFileRepository(impl: SafRecordingFileRepository): RecordingFileRepository

    @Binds
    abstract fun bindAudioDurationRepository(impl: CachedAudioDurationRepository): AudioDurationRepository

    @Binds
    abstract fun bindAudioDurationReader(impl: MediaMetadataDurationReader): AudioDurationReader

    @Binds
    abstract fun bindContactRepository(impl: CachingContactRepository): ContactRepository

    @Binds
    abstract fun bindContactLookup(impl: ContactsProviderLookup): ContactLookup

    @Binds
    abstract fun bindPermissionRepository(impl: AndroidPermissionRepository): PermissionRepository

    @Binds
    abstract fun bindCallLogRepository(impl: AndroidCallLogRepository): CallLogRepository

    companion object {
        /** Numbers are compared with the region of the device (SIM, network, locale). */
        @Provides
        fun providePhoneNumberMatcher(region: DeviceRegion): PhoneNumberMatcher = LibPhoneNumberMatcher(region::current)

        /** Read on each load, so a change of time zone is picked up. */
        @Provides
        fun provideTimeZoneProvider(): TimeZoneProvider = TimeZoneProvider { ZoneId.systemDefault() }

        /** Monotonic, to measure elapsed time regardless of clock changes. */
        @Provides
        fun provideTimeSource(): TimeSource = TimeSource.Monotonic

        /** Wall-clock time, to compare with the modification times of the files. */
        @Provides
        fun provideClock(): Clock = Clock.systemUTC()

        /** DataStore requires a single instance per file in the process. */
        @Provides
        @Singleton
        fun provideSettingsDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("settings") })

        /** Regenerable data, hence the cache directory: if the system clears it, durations are read again. */
        @Provides
        fun provideDurationCacheStore(@ApplicationContext context: Context): DurationCacheStore =
            DurationCacheStore(File(context.cacheDir, "audio_durations.json"))
    }
}
