package com.ryosoftware.call_recordings_manager.data.contacts

import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CachingContactRepositoryTest {

    private class FakeLookup : ContactLookup {
        val contacts = mutableMapOf<String, ContactInfo>()
        var denied = false
        val lookups = mutableListOf<String>()
        var onChange: (() -> Unit)? = null
        var observeCalls = 0
        val failingNumbers = mutableSetOf<String>()
        var observeFails = false

        override suspend fun lookup(number: String): ContactInfo? {
            if (denied) throw SecurityException("no permission")
            lookups += number
            if (number in failingNumbers) throw IllegalStateException("provider failure")
            return contacts[number]
        }

        override fun observeChanges(onChange: () -> Unit) {
            observeCalls++
            if (observeFails) throw IllegalStateException("provider failure")
            this.onChange = onChange
        }
    }

    private val lookup = FakeLookup()
    private val repository = CachingContactRepository(lookup)
    private val anna = ContactInfo("Anna", photoUri = "content://photo/1")

    @Test
    fun `numbers with and without contact are looked up only once`() = runTest {
        lookup.contacts["111"] = anna

        assertEquals(mapOf("111" to anna), repository.findContacts(setOf("111", "222")))
        assertEquals(mapOf("111" to anna), repository.findContacts(setOf("111", "222")))

        assertEquals(listOf("111", "222"), lookup.lookups)
    }

    @Test
    fun `known contacts are given without looking them up`() = runTest {
        lookup.contacts["111"] = anna
        assertEquals(emptyMap<String, ContactInfo?>(), repository.knownContacts(setOf("111", "222")))

        repository.findContacts(setOf("111", "222"))
        lookup.lookups.clear()

        assertEquals(mapOf("111" to anna, "222" to null), repository.knownContacts(setOf("111", "222", "333")))
        assertTrue(lookup.lookups.isEmpty())

        lookup.onChange?.invoke()
        assertEquals(emptyMap<String, ContactInfo?>(), repository.knownContacts(setOf("111", "222")))
    }

    @Test
    fun `blank numbers are not looked up`() = runTest {
        assertTrue(repository.findContacts(setOf("", " ")).isEmpty())
        assertTrue(lookup.lookups.isEmpty())
    }

    @Test
    fun `a change in the contacts clears the cache`() = runTest {
        repository.findContacts(setOf("111"))
        lookup.contacts["111"] = anna

        lookup.onChange!!.invoke()

        assertEquals(mapOf("111" to anna), repository.findContacts(setOf("111")))
        assertEquals(1, lookup.observeCalls)
    }

    @Test
    fun `a provider failure skips only that number and does not cache it`() = runTest {
        lookup.contacts["111"] = anna
        lookup.contacts["222"] = anna
        lookup.failingNumbers += "111"

        assertEquals(mapOf("222" to anna), repository.findContacts(linkedSetOf("111", "222")))
        assertEquals(setOf("222"), repository.knownContacts(setOf("111", "222")).keys)

        lookup.failingNumbers.clear()
        assertEquals(mapOf("111" to anna, "222" to anna), repository.findContacts(linkedSetOf("111", "222")))
    }

    @Test
    fun `a failure observing changes is harmless and retried later`() = runTest {
        lookup.contacts["111"] = anna
        lookup.observeFails = true

        assertEquals(mapOf("111" to anna), repository.findContacts(setOf("111")))

        lookup.observeFails = false
        repository.findContacts(setOf("111"))
        repository.findContacts(setOf("111"))
        assertEquals(2, lookup.observeCalls)
    }

    @Test
    fun `without permission returns nothing, caches nothing and does not observe`() = runTest {
        lookup.contacts["111"] = anna
        lookup.denied = true

        assertTrue(repository.findContacts(setOf("111")).isEmpty())
        assertEquals(0, lookup.observeCalls)

        lookup.denied = false // permission granted later
        assertEquals(mapOf("111" to anna), repository.findContacts(setOf("111")))
        assertEquals(1, lookup.observeCalls)
    }
}
