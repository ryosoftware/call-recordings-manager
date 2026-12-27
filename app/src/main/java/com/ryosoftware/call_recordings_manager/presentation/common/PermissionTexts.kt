package com.ryosoftware.call_recordings_manager.presentation.common

import androidx.annotation.StringRes
import com.ryosoftware.call_recordings_manager.R
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission

/** Name of the permission, as shown in the settings. */
@get:StringRes
val AppPermission.titleRes: Int
    get() = when (this) {
        AppPermission.CONTACTS -> R.string.permission_contacts_title
        AppPermission.CALL_LOG -> R.string.permission_call_log_title
        AppPermission.CALL_PHONE -> R.string.permission_call_phone_title
    }

/** What the permission is used for, as shown in the settings. */
@get:StringRes
val AppPermission.purposeRes: Int
    get() = when (this) {
        AppPermission.CONTACTS -> R.string.permission_contacts_purpose
        AppPermission.CALL_LOG -> R.string.permission_call_log_purpose
        AppPermission.CALL_PHONE -> R.string.permission_call_phone_purpose
    }

/** Notice shown at the top of the recordings list while the permission is missing. */
@get:StringRes
val AppPermission.noticeRes: Int
    get() = when (this) {
        AppPermission.CONTACTS -> R.string.permission_contacts_message
        AppPermission.CALL_LOG -> R.string.permission_call_log_message
        // Never shown: it does not enrich the recordings, so it has no notice.
        AppPermission.CALL_PHONE -> R.string.permission_call_phone_purpose
    }
