package com.ryosoftware.call_recordings_manager.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.ryosoftware.call_recordings_manager.domain.model.AUTO_DELETE_DAYS_RANGE
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.RecordingsView
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject

/** [SettingsRepository] backed by Preferences DataStore. Missing values fall back to defaults. */
class DataStoreSettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { it.toAppSettings() }
        .distinctUntilChanged()

    override suspend fun setDirectoryUri(uri: String) {
        dataStore.edit {
            // What would be deleted is no longer what the user confirmed.
            if (it[Keys.DIRECTORY_URI] != uri) it.remove(Keys.AUTO_DELETE_DAYS)
            it[Keys.DIRECTORY_URI] = uri
        }
    }

    override suspend fun setFileNamePattern(config: FileNamePatternConfig) {
        dataStore.edit {
            // What would be deleted is no longer what the user confirmed.
            if (it.toAppSettings().fileNamePattern != config) it.remove(Keys.AUTO_DELETE_DAYS)
            it[Keys.PATTERN_REGEX] = config.regex
            it[Keys.PATTERN_DATE_FORMAT] = config.dateFormat
            it[Keys.PATTERN_TIME_FORMAT] = config.timeFormat
        }
    }

    override suspend fun hidePermissionNotice(permission: AppPermission) {
        dataStore.edit {
            it[Keys.HIDDEN_PERMISSION_NOTICES] = it[Keys.HIDDEN_PERMISSION_NOTICES].orEmpty() + permission.name
        }
    }

    override suspend fun setPermissionPermanentlyDenied(permission: AppPermission, denied: Boolean) {
        dataStore.edit {
            val current = it[Keys.PERMANENTLY_DENIED_PERMISSIONS].orEmpty()
            it[Keys.PERMANENTLY_DENIED_PERMISSIONS] = if (denied) current + permission.name else current - permission.name
        }
    }

    override suspend fun setHapticFeedback(enabled: Boolean) {
        dataStore.edit { it[Keys.HAPTIC_FEEDBACK] = enabled }
    }

    override suspend fun setInitialView(view: RecordingsView) {
        dataStore.edit { it[Keys.INITIAL_VIEW] = view.name }
    }

    override suspend fun setAutoDeleteDays(days: Int?) {
        dataStore.edit {
            if (days == null) it.remove(Keys.AUTO_DELETE_DAYS) else it[Keys.AUTO_DELETE_DAYS] = days
        }
    }

    private fun Preferences.toAppSettings(): AppSettings {
        val default = FileNamePatternConfig.DEFAULT
        return AppSettings(
            directoryUri = this[Keys.DIRECTORY_URI],
            fileNamePattern = FileNamePatternConfig(
                regex = this[Keys.PATTERN_REGEX] ?: default.regex,
                dateFormat = this[Keys.PATTERN_DATE_FORMAT] ?: default.dateFormat,
                timeFormat = this[Keys.PATTERN_TIME_FORMAT] ?: default.timeFormat,
            ),
            hiddenPermissionNotices = this[Keys.HIDDEN_PERMISSION_NOTICES].toPermissions(),
            permanentlyDeniedPermissions = this[Keys.PERMANENTLY_DENIED_PERMISSIONS].toPermissions(),
            hapticFeedback = this[Keys.HAPTIC_FEEDBACK] ?: true,
            // Unknown names (e.g. from a newer version) fall back to the default.
            initialView = RecordingsView.entries.find { it.name == this[Keys.INITIAL_VIEW] } ?: RecordingsView.ALL,
            // A value out of range reads as off: nothing must be deleted because of it.
            autoDeleteDays = this[Keys.AUTO_DELETE_DAYS]?.takeIf { it in AUTO_DELETE_DAYS_RANGE },
        )
    }

    /** Permissions are stored by name; unknown names (e.g. from a newer version) are ignored. */
    private fun Set<String>?.toPermissions(): Set<AppPermission> =
        orEmpty().mapNotNullTo(mutableSetOf()) { name -> AppPermission.entries.find { it.name == name } }

    private object Keys {
        val DIRECTORY_URI = stringPreferencesKey("directory_uri")
        val PATTERN_REGEX = stringPreferencesKey("pattern_regex")
        val PATTERN_DATE_FORMAT = stringPreferencesKey("pattern_date_format")
        val PATTERN_TIME_FORMAT = stringPreferencesKey("pattern_time_format")
        val HIDDEN_PERMISSION_NOTICES = stringSetPreferencesKey("hidden_permission_notices")
        val PERMANENTLY_DENIED_PERMISSIONS = stringSetPreferencesKey("permanently_denied_permissions")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val INITIAL_VIEW = stringPreferencesKey("initial_view")
        val AUTO_DELETE_DAYS = intPreferencesKey("auto_delete_days")
    }
}
