package com.ryosoftware.call_recordings_manager.domain.repository

import com.ryosoftware.call_recordings_manager.domain.model.AppPermission

interface PermissionRepository {
    fun isGranted(permission: AppPermission): Boolean
}
