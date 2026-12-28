package com.ryosoftware.call_recordings_manager.domain.model

/**
 * Persisted application configuration.
 *
 * @property directoryUri recordings directory chosen by the user (SAF tree URI as string), or
 *   null if none has been chosen yet.
 * @property hiddenPermissionNotices permissions whose notice in the recordings list the user has
 *   hidden. They can still be granted from the settings screen.
 * @property permanentlyDeniedPermissions permissions for which Android was seen to stop showing
 *   its dialog, so they can only be granted from the system settings. Remembered because Android
 *   offers no way to ask this before requesting.
 * @property hapticFeedback whether the app vibrates on touch. The system's touch vibration setting
 *   still applies on top of it.
 * @property initialView view shown when the app opens.
 * @property autoDeleteDays age, in days, after which recordings are deleted automatically; null
 *   while the automatic deletion is off.
 */
data class AppSettings(
    val directoryUri: String? = null,
    val fileNamePattern: FileNamePatternConfig = FileNamePatternConfig.DEFAULT,
    val hiddenPermissionNotices: Set<AppPermission> = emptySet(),
    val permanentlyDeniedPermissions: Set<AppPermission> = emptySet(),
    val hapticFeedback: Boolean = true,
    val initialView: RecordingsView = RecordingsView.ALL,
    val autoDeleteDays: Int? = null,
)
