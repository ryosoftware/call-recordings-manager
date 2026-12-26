package com.ryosoftware.call_recordings_manager.domain.repository

import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo

interface ContactRepository {

    /**
     * Contacts owning [numbers], keyed by the number exactly as given. Numbers that belong to no
     * contact are absent. Returns an empty map if contacts cannot be read (no permission).
     */
    suspend fun findContacts(numbers: Set<String>): Map<String, ContactInfo>

    /**
     * What is already known about [numbers] without querying the contacts: numbers looked up
     * before map to their contact, or to null if they belong to no contact. Numbers never looked
     * up (or forgotten since) are absent.
     */
    fun knownContacts(numbers: Set<String>): Map<String, ContactInfo?>
}
