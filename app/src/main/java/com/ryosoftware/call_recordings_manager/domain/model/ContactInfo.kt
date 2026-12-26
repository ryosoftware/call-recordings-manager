package com.ryosoftware.call_recordings_manager.domain.model

/** Contact data shown for a recording's phone number, when the number belongs to a contact. */
data class ContactInfo(
    val displayName: String,
    /** Opaque reference (URI string) to the contact photo, or null if it has none. */
    val photoUri: String?,
    /** Identifies the contact, as two contacts may have the same name. */
    val lookupKey: String? = null,
)
