package com.ryosoftware.call_recordings_manager.testing

import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.repository.ContactRepository

class FakeContactRepository : ContactRepository {

    /** Contacts by number, exactly as it appears in the file name. */
    val contacts = mutableMapOf<String, ContactInfo>()

    val requests = mutableListOf<Set<String>>()

    override suspend fun findContacts(numbers: Set<String>): Map<String, ContactInfo> {
        requests += numbers
        return contacts.filterKeys { it in numbers }
    }

    /** Numbers whose lookup is already known, as [ContactRepository.knownContacts] gives them. */
    val known = mutableMapOf<String, ContactInfo?>()

    override fun knownContacts(numbers: Set<String>): Map<String, ContactInfo?> = known.filterKeys { it in numbers }
}
