package com.ryosoftware.call_recordings_manager.data.phone

import android.content.Context
import android.telephony.TelephonyManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Locale
import javax.inject.Inject

/**
 * Region used to interpret numbers without international prefix: country of the SIM, else of the
 * mobile network, else of the device locale. Read each time, so a SIM change is picked up.
 */
class DeviceRegion @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun current(): String {
        val telephony = context.getSystemService(TelephonyManager::class.java)
        return listOfNotNull(telephony?.simCountryIso, telephony?.networkCountryIso, Locale.getDefault().country)
            .firstOrNull { it.length == 2 }
            ?.uppercase(Locale.ROOT)
            ?: UNKNOWN_REGION
    }

    private companion object {
        /** libphonenumber's "unknown region": only numbers with international prefix can be parsed. */
        const val UNKNOWN_REGION = "ZZ"
    }
}
