package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.repository.PermissionRepository

class FakePermissionRepository(
    /** Granted permissions; all by default. */
    val granted: MutableSet<AppPermission> = AppPermission.entries.toMutableSet(),
) : PermissionRepository {

    override fun isGranted(permission: AppPermission): Boolean = permission in granted
}
