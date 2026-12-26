package com.ryosoftware.call_recordings_manager.data.contacts

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.PhoneLookup
import dagger.hilt.android.qualifiers.ApplicationContext
import com.ryosoftware.call_recordings_manager.di.IoDispatcher
import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * [ContactLookup] backed by the Contacts provider.
 *
 * PhoneLookup matches numbers the way the dialer does, so it copes with the usual format
 * differences (international prefix or not, spaces, dashes).
 */
class ContactsProviderLookup @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ContactLookup {

    override suspend fun lookup(number: String): ContactInfo? = withContext(ioDispatcher) {
        val uri = Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        context.contentResolver.query(uri, PROJECTION, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val name = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: return@use null
            ContactInfo(displayName = name, photoUri = cursor.getString(1), lookupKey = cursor.getString(2))
        }
    }

    override fun observeChanges(onChange: () -> Unit) {
        try {
            context.contentResolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) = onChange()
                },
            )
        } catch (_: SecurityException) {
            // Without permission there is nothing cached to invalidate.
        }
    }

    private companion object {
        val PROJECTION = arrayOf(PhoneLookup.DISPLAY_NAME, PhoneLookup.PHOTO_THUMBNAIL_URI, PhoneLookup.LOOKUP_KEY)
    }
}
