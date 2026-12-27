package com.ryosoftware.call_recordings_manager.presentation.common

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission

/** Requests a runtime permission, falling back to the app settings once the system no longer asks. */
@Stable
class PermissionRequest internal constructor(
    private val onLaunch: () -> Unit,
    private val onOpenSettings: () -> Unit,
    private val readPermanentlyDenied: () -> Boolean,
) {
    /**
     * True once the user has denied the permission and Android no longer shows the dialog:
     * it can then only be granted from the app settings.
     */
    val permanentlyDenied: Boolean get() = readPermanentlyDenied()

    /** Shows the system dialog or, if it can no longer be shown, opens the app settings. */
    fun request() = if (permanentlyDenied) onOpenSettings() else onLaunch()
}

/**
 * @param rememberedDenial the persisted "permanently denied" flag of [permission].
 * @param onDenialChange called to persist or clear that flag.
 * @param onResult called after the system dialog closes, whatever the answer. Returning from the
 * app settings is not reported: the screen refreshes on resume.
 */
@Composable
fun rememberPermissionRequest(
    permission: AppPermission,
    rememberedDenial: Boolean,
    onDenialChange: (Boolean) -> Unit,
    onResult: () -> Unit,
): PermissionRequest {
    val activity = LocalActivity.current
    val context = LocalContext.current
    val name = permission.manifestName
    var deniedThisSession by rememberSaveable(name) { mutableStateOf(false) }
    // Saveable: the activity can be recreated while the system dialog is open.
    var rationaleBeforeRequest by rememberSaveable(name) { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (activity != null) {
            val outcome = denialOutcome(granted, rationaleBeforeRequest, activity.showsRationale(name))
            deniedThisSession = outcome != DenialOutcome.NOT_PERMANENT
            when (outcome) {
                DenialOutcome.PERMANENT -> onDenialChange(true)
                DenialOutcome.NOT_PERMANENT -> onDenialChange(false)
                DenialOutcome.AMBIGUOUS -> Unit
            }
        }
        onResult()
    }

    ForgetOutdatedDenial(permission, rememberedDenial || deniedThisSession) {
        deniedThisSession = false
        if (rememberedDenial) onDenialChange(false)
    }

    return PermissionRequest(
        onLaunch = {
            rationaleBeforeRequest = activity?.showsRationale(name) == true
            launcher.launch(name)
        },
        onOpenSettings = {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", context.packageName, null))
            try {
                context.startActivity(intent)
            } catch (_: ActivityNotFoundException) {
                // No settings screen: nothing else can be done.
            }
        },
        readPermanentlyDenied = {
            isPermanentlyDenied(
                remembered = rememberedDenial,
                seenThisSession = deniedThisSession,
                granted = context.isGranted(name),
                rationale = activity?.showsRationale(name) == true,
            )
        },
    )
}

/**
 * Calls [onOutdated] if, when the screen is resumed, a denial of [permission] is no longer true,
 * e.g. because it has been granted from the system settings.
 */
@Composable
fun ForgetOutdatedDenial(permission: AppPermission, denied: Boolean, onOutdated: () -> Unit) {
    val activity = LocalActivity.current
    val context = LocalContext.current
    val name = permission.manifestName
    val currentOnOutdated by rememberUpdatedState(onOutdated)
    LifecycleResumeEffect(name, denied) {
        val rationale = activity?.showsRationale(name) == true
        if (denied && isDenialOutdated(context.isGranted(name), rationale)) currentOnOutdated()
        onPauseOrDispose { }
    }
}

private fun Activity.showsRationale(name: String): Boolean =
    ActivityCompat.shouldShowRequestPermissionRationale(this, name)

private fun Context.isGranted(name: String): Boolean =
    ContextCompat.checkSelfPermission(this, name) == PackageManager.PERMISSION_GRANTED

private val AppPermission.manifestName: String
    get() = when (this) {
        AppPermission.CONTACTS -> Manifest.permission.READ_CONTACTS
        AppPermission.CALL_LOG -> Manifest.permission.READ_CALL_LOG
        AppPermission.CALL_PHONE -> Manifest.permission.CALL_PHONE
    }
