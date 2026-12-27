package com.ryosoftware.call_recordings_manager.data.permission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.repository.PermissionRepository
import javax.inject.Inject

class AndroidPermissionRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : PermissionRepository {

    override fun isGranted(permission: AppPermission): Boolean {
        val name = when (permission) {
            AppPermission.CONTACTS -> Manifest.permission.READ_CONTACTS
            AppPermission.CALL_LOG -> Manifest.permission.READ_CALL_LOG
            AppPermission.CALL_PHONE -> Manifest.permission.CALL_PHONE
        }
        return ContextCompat.checkSelfPermission(context, name) == PackageManager.PERMISSION_GRANTED
    }
}
