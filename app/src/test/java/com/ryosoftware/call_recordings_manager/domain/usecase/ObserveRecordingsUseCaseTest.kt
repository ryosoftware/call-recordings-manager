package com.ryosoftware.call_recordings_manager.domain.usecase

import app.cash.turbine.test
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.AppSettings
import com.ryosoftware.call_recordings_manager.domain.model.CallType
import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.domain.model.FileListing
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.PhoneCall
import com.ryosoftware.call_recordings_manager.domain.parser.PatternError
import com.ryosoftware.call_recordings_manager.testing.FakeAudioDurationRepository
import com.ryosoftware.call_recordings_manager.testing.FakeCallLogRepository
import com.ryosoftware.call_recordings_manager.testing.FakeContactRepository
import com.ryosoftware.call_recordings_manager.testing.FakePermissionRepository
import com.ryosoftware.call_recordings_manager.testing.FakeRecordingFileRepository
import com.ryosoftware.call_recordings_manager.testing.FakeSettingsRepository
import com.ryosoftware.call_recordings_manager.testing.audioFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

class ObserveRecordingsUseCaseTest {

    private val settings = FakeSettingsRepository(AppSettings(directoryUri = "content://tree"))
    private val files = FakeRecordingFileRepository()
    private val durations = FakeAudioDurationRepository()
    private val permissions = FakePermissionRepository()
    private val contacts = FakeContactRepository()
    private val callLog = FakeCallLogRepository()
    private val time = TestTimeSource()
    private val useCase = ObserveRecordingsUseCase(settings, files, durations, permissions, contacts, callLog, { a, b -> a == b }, { ZONE }, time)

    private val first = audioFile("CallRecord_20261216-181652_684523524.m4a")
    private val second = audioFile("CallRecord_20261216-190000_600000000.amr", mimeType = "audio/amr")

    @Test
    fun `without directory asks for one`() = runTest {
        val settings = FakeSettingsRepository()
        ObserveRecordingsUseCase(settings, files, durations, permissions, contacts, callLog, { a, b -> a == b }, { ZONE }, time)(emptyFlow()).test {
            assertEquals(RecordingsState.Loading, awaitItem())
            assertEquals(RecordingsState.NoDirectory, awaitItem())
        }
    }

    @Test
    fun `invalid stored pattern is reported without reading the directory`() = runTest {
        settings.setFileNamePattern(FileNamePatternConfig.DEFAULT.copy(regex = ""))

        useCase(emptyFlow()).test {
            assertEquals(RecordingsState.Loading, awaitItem())
            assertEquals(RecordingsState.InvalidPattern(PatternError.EmptyRegex), awaitItem())
        }
        assertEquals(0, files.listCalls)
    }

    @Test
    fun `unavailable directory and read errors are reported`() = runTest {
        files.listing = FileListing.Unavailable(DirectoryStatus.NO_PERMISSION)
        useCase(emptyFlow()).test {
            awaitItem()
            assertEquals(RecordingsState.DirectoryUnavailable(DirectoryStatus.NO_PERMISSION), awaitItem())
        }

        files.listing = FileListing.ReadError
        useCase(emptyFlow()).test {
            awaitItem()
            assertEquals(RecordingsState.ReadError, awaitItem())
        }
    }

    @Test
    fun `only audio files whose name matches the pattern become recordings`() = runTest {
        durations.known += mapOf(first.id to Duration.ofSeconds(30), second.id to Duration.ofSeconds(5))
        files.listing = FileListing.Files(
            listOf(
                first,
                second,
                audioFile("voice_note.m4a"),
                audioFile("CallRecord_20261216-181652_684523524.txt", mimeType = "text/plain"),
                audioFile("CallRecord_20261216-181652_684523524.bin", mimeType = null),
                audioFile("CallRecord_20261399-181652_684523524.m4a"),
            ),
        )

        useCase(emptyFlow()).test {
            awaitItem()
            val loaded = awaitItem() as RecordingsState.Loaded
            assertEquals(listOf(first.id, second.id), loaded.recordings.map { it.id })
            assertEquals(LocalDateTime.of(2026, 12, 16, 18, 16, 52), loaded.recordings[0].startDateTime)
            assertEquals("684523524", loaded.recordings[0].phoneNumber)
            assertEquals(first.uri, loaded.recordings[0].uri)
            assertFalse(loaded.durationsPending)
        }
    }

    @Test
    fun `the file size reaches the recording`() = runTest {
        durations.known[first.id] = Duration.ofSeconds(30)
        files.listing = FileListing.Files(listOf(first))

        useCase(emptyFlow()).test {
            awaitItem()
            val loaded = awaitItem() as RecordingsState.Loaded
            assertEquals(first.sizeBytes, loaded.recordings.single().sizeBytes)
        }
    }

    @Test
    fun `the modification time reaches the recording`() = runTest {
        durations.known[first.id] = Duration.ofSeconds(30)
        files.listing = FileListing.Files(listOf(first))

        useCase(emptyFlow()).test {
            awaitItem()
            val loaded = awaitItem() as RecordingsState.Loaded
            assertEquals(first.lastModifiedMillis, loaded.recordings.single().lastModifiedMillis)
        }
    }

    @Test
    fun `empty directory is loaded with no recordings`() = runTest {
        useCase(emptyFlow()).test {
            awaitItem()
            assertEquals(RecordingsState.Loaded(emptyList(), durationsPending = false), awaitItem())
        }
    }

    @Test
    fun `known durations are shown at once and missing ones are read afterwards`() = runTest {
        durations.known[first.id] = Duration.ofSeconds(30)
        durations.audio[second.id] = Duration.ofSeconds(95)
        files.listing = FileListing.Files(listOf(first, second))

        useCase(emptyFlow()).test {
            awaitItem()
            val initial = awaitItem() as RecordingsState.Loaded
            assertTrue(initial.durationsPending)
            assertEquals(Duration.ofSeconds(30), initial.recordings[0].audioDuration)
            assertNull(initial.recordings[1].audioDuration)

            val complete = awaitItem() as RecordingsState.Loaded
            assertFalse(complete.durationsPending)
            assertEquals(Duration.ofSeconds(95), complete.recordings[1].audioDuration)
        }
        assertEquals(listOf(second.id), durations.readIds)
        assertEquals(listOf(first.id, second.id), durations.retained)
    }

    @Test
    fun `unreadable duration stays unknown and is not read again`() = runTest {
        files.listing = FileListing.Files(listOf(first))

        useCase(emptyFlow()).test {
            awaitItem()
            awaitItem()
            val complete = awaitItem() as RecordingsState.Loaded
            assertNull(complete.recordings.single().audioDuration)
            assertFalse(complete.durationsPending)
        }
        useCase(emptyFlow()).test {
            awaitItem()
            assertFalse((awaitItem() as RecordingsState.Loaded).durationsPending)
        }
        assertEquals(listOf(first.id), durations.readIds)
    }

    @Test
    fun `contacts are filled in after the list is shown, looking up each number once`() = runTest {
        val sameNumber = audioFile("CallRecord_20261216-200000_684523524.m4a")
        files.listing = FileListing.Files(listOf(first, second, sameNumber))
        durations.known += mapOf(first.id to Duration.ZERO, second.id to Duration.ZERO, sameNumber.id to Duration.ZERO)
        val anna = ContactInfo("Anna", photoUri = "content://photo/1")
        contacts.contacts["684523524"] = anna

        useCase(emptyFlow()).test {
            awaitItem()
            val initial = awaitItem() as RecordingsState.Loaded
            assertEquals(listOf(null, null, null), initial.recordings.map { it.contact })
            assertEquals(emptySet<AppPermission>(), initial.missingPermissions)

            val complete = awaitItem() as RecordingsState.Loaded
            assertEquals(listOf(anna, null, anna), complete.recordings.map { it.contact })
        }
        assertEquals(listOf(setOf("684523524", "600000000")), contacts.requests)
    }

    @Test
    fun `contacts are looked up newest recording first, in batches`() = runTest {
        // 25 numbers, one recording each, at 10:00, 10:01, ... 10:24.
        val many = (0 until 25).map { i ->
            audioFile(String.format(Locale.ROOT, "CallRecord_20261216-10%02d00_6000000%02d.m4a", i, i))
        }
        files.listing = FileListing.Files(many)
        durations.known += many.associate { it.id to Duration.ZERO }

        useCase(emptyFlow()).test {
            awaitItem()
            awaitItem()
            // No contact found: nothing changes, so nothing more is emitted.
        }
        val numbers = (24 downTo 0).map { String.format(Locale.ROOT, "6000000%02d", it) }
        assertEquals(listOf(numbers.take(20).toSet(), numbers.drop(20).toSet()), contacts.requests)
    }

    @Test
    fun `contacts looked up before are shown at once and not looked up again`() = runTest {
        files.listing = FileListing.Files(listOf(first, second))
        durations.known += mapOf(first.id to Duration.ZERO, second.id to Duration.ZERO)
        val anna = ContactInfo("Anna", photoUri = null)
        contacts.known["684523524"] = anna
        contacts.known["600000000"] = null

        useCase(emptyFlow()).test {
            awaitItem()
            val loaded = awaitItem() as RecordingsState.Loaded
            assertEquals(listOf(anna, null), loaded.recordings.map { it.contact })
        }
        assertTrue(contacts.requests.isEmpty())
    }

    @Test
    fun `without contacts permission they are not read and the permission is reported missing`() = runTest {
        permissions.granted -= AppPermission.CONTACTS
        durations.known[first.id] = Duration.ZERO
        files.listing = FileListing.Files(listOf(first))
        contacts.contacts["684523524"] = ContactInfo("Anna", photoUri = null)

        useCase(emptyFlow()).test {
            awaitItem()
            val loaded = awaitItem() as RecordingsState.Loaded
            assertNull(loaded.recordings.single().contact)
            assertEquals(setOf(AppPermission.CONTACTS), loaded.missingPermissions)
        }
        assertTrue(contacts.requests.isEmpty())
    }

    @Test
    fun `the permission to call is not reported missing with the recordings`() = runTest {
        permissions.granted -= AppPermission.CALL_PHONE
        durations.known[first.id] = Duration.ZERO
        files.listing = FileListing.Files(listOf(first))

        useCase(emptyFlow()).test {
            awaitItem()
            val loaded = awaitItem() as RecordingsState.Loaded
            assertEquals(emptySet<AppPermission>(), loaded.missingPermissions)
        }
    }

    @Test
    fun `contacts are kept while durations are read`() = runTest {
        files.listing = FileListing.Files(listOf(first))
        durations.audio[first.id] = Duration.ofSeconds(7)
        contacts.contacts["684523524"] = ContactInfo("Anna", photoUri = null)

        useCase(emptyFlow()).test {
            awaitItem()
            awaitItem()
            awaitItem()
            val complete = awaitItem() as RecordingsState.Loaded
            assertEquals("Anna", complete.recordings.single().contact?.displayName)
            assertEquals(Duration.ofSeconds(7), complete.recordings.single().audioDuration)
        }
    }

    @Test
    fun `recordings get the call they belong to, read from around their dates`() = runTest {
        durations.known += mapOf(first.id to Duration.ZERO, second.id to Duration.ZERO)
        files.listing = FileListing.Files(listOf(first, second))
        // first: 2026-12-16 18:16:52 local (17:16:52Z); second: 19:00:00 local, no call of its number.
        val call = PhoneCall("684523524", Instant.parse("2026-12-16T17:15:00Z"), Duration.ofMinutes(5), CallType.INCOMING)
        callLog.calls += call
        callLog.calls += PhoneCall("611111111", Instant.parse("2026-12-16T17:59:00Z"), Duration.ofMinutes(5), CallType.OUTGOING)

        useCase(emptyFlow()).test {
            awaitItem()
            val loaded = awaitItem() as RecordingsState.Loaded
            assertEquals(listOf(call, null), loaded.recordings.map { it.call })
            assertEquals(CallType.INCOMING, loaded.recordings[0].callType)
        }
        val (from, to) = callLog.requests.single()
        assertEquals(Instant.parse("2026-12-15T17:16:52Z"), from)
        assertEquals(Instant.parse("2026-12-17T18:00:00Z"), to)
    }

    @Test
    fun `ambiguous recordings are left without call`() = runTest {
        durations.known[first.id] = Duration.ZERO
        files.listing = FileListing.Files(listOf(first))
        callLog.calls += PhoneCall("684523524", Instant.parse("2026-12-16T17:15:00Z"), Duration.ofMinutes(5), CallType.INCOMING)
        callLog.calls += PhoneCall("684523524", Instant.parse("2026-12-16T17:15:00Z"), Duration.ofMinutes(5), CallType.OUTGOING)

        useCase(emptyFlow()).test {
            awaitItem()
            assertNull((awaitItem() as RecordingsState.Loaded).recordings.single().call)
        }
    }

    @Test
    fun `without call log permission it is not read and the permission is reported missing`() = runTest {
        permissions.granted -= AppPermission.CALL_LOG
        durations.known[first.id] = Duration.ZERO
        files.listing = FileListing.Files(listOf(first))
        callLog.calls += PhoneCall("684523524", Instant.parse("2026-12-16T17:15:00Z"), Duration.ofMinutes(5), CallType.INCOMING)

        useCase(emptyFlow()).test {
            awaitItem()
            val loaded = awaitItem() as RecordingsState.Loaded
            assertNull(loaded.recordings.single().call)
            assertEquals(setOf(AppPermission.CALL_LOG), loaded.missingPermissions)
        }
        assertTrue(callLog.requests.isEmpty())
    }

    @Test
    fun `collecting the same flow again does not go back to loading`() = runTest {
        val recordings = useCase(emptyFlow())
        recordings.test {
            assertEquals(RecordingsState.Loading, awaitItem())
            awaitItem()
        }

        recordings.test {
            assertEquals(RecordingsState.Loaded(emptyList(), durationsPending = false), awaitItem())
        }
    }

    @Test
    fun `collecting again after the pattern changed starts from loading`() = runTest {
        val recordings = useCase(emptyFlow())
        recordings.test {
            awaitItem()
            awaitItem()
        }

        settings.setFileNamePattern(FileNamePatternConfig.DEFAULT.copy(regex = ""))

        recordings.test {
            assertEquals(RecordingsState.Loading, awaitItem())
            assertEquals(RecordingsState.InvalidPattern(PatternError.EmptyRegex), awaitItem())
        }
    }

    @Test
    fun `collecting again after a load cancelled without result starts from loading`() = runTest {
        val recordings = useCase(emptyFlow())
        files.listGate = CompletableDeferred()
        recordings.test {
            assertEquals(RecordingsState.Loading, awaitItem())
        }

        files.listGate = null

        recordings.test {
            assertEquals(RecordingsState.Loading, awaitItem())
            assertEquals(RecordingsState.Loaded(emptyList(), durationsPending = false), awaitItem())
        }
    }

    @Test
    fun `the duration cache is saved at most every five seconds while loading`() = runTest {
        // Four batches of 16 files, 3.2 s each: saves are due after the second and the fourth.
        files.listing = FileListing.Files(
            List(64) { audioFile("CallRecord_20261216-1000${it.toString().padStart(2, '0')}_1.m4a") },
        )
        durations.onRead = { time += 200.milliseconds }

        useCase(emptyFlow()).test {
            var state = awaitItem()
            while ((state as? RecordingsState.Loaded)?.durationsPending != false) state = awaitItem()
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(2, durations.saveCalls)
    }

    @Test
    fun `refresh reloads without going back to loading`() = runTest {
        val refreshes = MutableSharedFlow<Unit>()
        durations.known += mapOf(first.id to Duration.ZERO, second.id to Duration.ZERO)
        files.listing = FileListing.Files(listOf(first))

        useCase(refreshes).test {
            assertEquals(RecordingsState.Loading, awaitItem())
            assertEquals(1, (awaitItem() as RecordingsState.Loaded).recordings.size)

            files.listing = FileListing.Files(listOf(first, second)) // file added externally
            refreshes.emit(Unit)
            assertEquals(2, (awaitItem() as RecordingsState.Loaded).recordings.size)

            files.listing = FileListing.Files(emptyList()) // files deleted externally
            refreshes.emit(Unit)
            assertEquals(RecordingsState.Loaded(emptyList(), false), awaitItem())
        }
    }

    @Test
    fun `changing directory or pattern reloads from loading`() = runTest {
        durations.known[first.id] = Duration.ZERO
        files.listing = FileListing.Files(listOf(first))

        useCase(emptyFlow()).test {
            awaitItem()
            assertEquals(1, (awaitItem() as RecordingsState.Loaded).recordings.size)

            settings.setDirectoryUri("content://other")
            assertEquals(RecordingsState.Loading, awaitItem())
            assertEquals(1, (awaitItem() as RecordingsState.Loaded).recordings.size)

            settings.setFileNamePattern(FileNamePatternConfig.DEFAULT.copy(regex = """^Other_(?<date>\d{8})-(?<time>\d{6})_(?<phone>.+)$"""))
            assertEquals(RecordingsState.Loading, awaitItem())
            assertEquals(RecordingsState.Loaded(emptyList(), false), awaitItem())
        }
    }

    private companion object {
        val ZONE: ZoneId = ZoneId.of("Europe/Madrid")
    }
}
