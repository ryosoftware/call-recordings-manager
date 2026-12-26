package com.ryosoftware.call_recordings_manager.domain.repository

import java.time.ZoneId

/** Time zone in which the recorder app wrote the file-name times: the device's current zone. */
fun interface TimeZoneProvider {
    fun current(): ZoneId
}
