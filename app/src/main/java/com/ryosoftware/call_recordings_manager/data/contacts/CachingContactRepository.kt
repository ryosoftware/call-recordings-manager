package com.ryosoftware.call_recordings_manager.data.contacts

import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.repository.ContactRepository
import java.util.concurrent.CancellationException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/** Looks up the contact owning a phone number in the system contacts. */
interface ContactLookup {

    /** Null if no contact has [number]. Throws SecurityException without the contacts permission. */
    suspend fun lookup(number: String): ContactInfo?

    /** Registers [onChange] to be called whenever the system contacts change. */
    fun observeChanges(onChange: () -> Unit)
}

/**
 * [ContactRepository] that remembers every lookup (including "no contact") so the contacts are
 * not queried again for the same number. The memory is cleared when the contacts change.
 * Contacts are optional information, so no failure of the provider is propagated.
 * Pure JVM.
 */
@Singleton
class CachingContactRepository @Inject constructor(
    private val lookup: ContactLookup,
) : ContactRepository {

    /** Wrapper because ConcurrentHashMap does not accept null values ("no contact"). */
    private data class Entry(val contact: ContactInfo?)

    private val cache = ConcurrentHashMap<String, Entry>()
    private val observing = AtomicBoolean(false)

    override suspend fun findContacts(numbers: Set<String>): Map<String, ContactInfo> {
        val result = HashMap<String, ContactInfo>()
        for (number in numbers) {
            if (number.isBlank()) continue
            val entry = cache[number] ?: try {
                Entry(lookup.lookup(number)).also { cache[number] = it }
            } catch (_: SecurityException) {
                // Permission missing or revoked: nothing can be shown, and nothing is cached.
                return emptyMap()
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                // Unexpected provider failure: skip the number, uncached so it is tried again.
                continue
            }
            // Contacts have been read, so the permission is held: start observing their changes.
            observeChangesOnce()
            entry.contact?.let { result[number] = it }
        }
        return result
    }

    private fun observeChangesOnce() {
        if (!observing.compareAndSet(false, true)) return
        try {
            lookup.observeChanges { cache.clear() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: RuntimeException) {
            observing.set(false) // Try again on a later lookup.
        }
    }

    override fun knownContacts(numbers: Set<String>): Map<String, ContactInfo?> =
        numbers.mapNotNull { number -> cache[number]?.let { number to it.contact } }.toMap()
}
