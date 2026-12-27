package com.ryosoftware.call_recordings_manager.presentation.common

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.telephony.TelephonyManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/** Whether the device can make voice calls. */
@Suppress("DEPRECATION")
fun Context.canMakePhoneCalls(): Boolean =
    // Tablets with a data-only modem also declare telephony, hence the voice check.
    packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY) &&
        getSystemService(TelephonyManager::class.java)?.isVoiceCapable == true

/**
 * Returns a function that calls a phone number, or null if the device cannot make calls.
 *
 * CALL_PHONE is requested on first use: if granted the call starts directly, otherwise the dialer
 * opens with the number. It can also be granted beforehand in Settings, but it has no notice in
 * the list: nothing is missing from the recordings without it.
 *
 * @param onUnavailable no app can make or dial the call.
 */
@Composable
fun rememberPhoneCaller(onUnavailable: () -> Unit): ((String) -> Unit)? {
    val context = LocalContext.current
    val canCall = remember(context) { context.canMakePhoneCalls() }
    val currentOnUnavailable by rememberUpdatedState(onUnavailable)
    // Saved: the activity can be recreated while the system dialog is open.
    var pendingNumber by rememberSaveable { mutableStateOf<String?>(null) }
    // No handling of permanent denial is needed: once Android stops asking, it answers "denied"
    // at once, which opens the dialer.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val number = pendingNumber ?: return@rememberLauncherForActivityResult
        pendingNumber = null
        if (granted) {
            context.placeCall(number, currentOnUnavailable)
        } else {
            context.dial(number, currentOnUnavailable)
        }
    }
    if (!canCall) return null
    return { number ->
        val permission = ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE)
        if (permission == PackageManager.PERMISSION_GRANTED) {
            context.placeCall(number, currentOnUnavailable)
        } else {
            pendingNumber = number
            launcher.launch(Manifest.permission.CALL_PHONE)
        }
    }
}

private fun Context.placeCall(number: String, onUnavailable: () -> Unit) {
    try {
        startActivity(Intent(Intent.ACTION_CALL, telUri(number)))
    } catch (_: SecurityException) {
        // The permission was revoked meanwhile.
        dial(number, onUnavailable)
    } catch (_: ActivityNotFoundException) {
        dial(number, onUnavailable)
    }
}

private fun Context.dial(number: String, onUnavailable: () -> Unit) {
    try {
        startActivity(Intent(Intent.ACTION_DIAL, telUri(number)))
    } catch (_: ActivityNotFoundException) {
        onUnavailable()
    }
}

// Built from parts so that characters such as '#' are encoded.
private fun telUri(number: String): Uri = Uri.fromParts("tel", number, null)
