package com.ryosoftware.call_recordings_manager.domain.usecase

import com.ryosoftware.call_recordings_manager.domain.matching.CallRecordingMatcher
import com.ryosoftware.call_recordings_manager.domain.matching.MatchResult
import com.ryosoftware.call_recordings_manager.domain.matching.PhoneNumberMatcher
import com.ryosoftware.call_recordings_manager.domain.model.AppPermission
import com.ryosoftware.call_recordings_manager.domain.model.ContactInfo
import com.ryosoftware.call_recordings_manager.domain.model.DirectoryStatus
import com.ryosoftware.call_recordings_manager.domain.model.FileListing
import com.ryosoftware.call_recordings_manager.domain.model.FileNamePatternConfig
import com.ryosoftware.call_recordings_manager.domain.model.Recording
import com.ryosoftware.call_recordings_manager.domain.model.RecordingFile
import com.ryosoftware.call_recordings_manager.domain.parser.FileNameParser
import com.ryosoftware.call_recordings_manager.domain.parser.FileNamePatternValidator
import com.ryosoftware.call_recordings_manager.domain.parser.ParseResult
import com.ryosoftware.call_recordings_manager.domain.parser.PatternError
import com.ryosoftware.call_recordings_manager.domain.parser.PatternValidationResult
import com.ryosoftware.call_recordings_manager.domain.repository.AudioDurationRepository
import com.ryosoftware.call_recordings_manager.domain.repository.CallLogRepository
import com.ryosoftware.call_recordings_manager.domain.repository.ContactRepository
import com.ryosoftware.call_recordings_manager.domain.repository.PermissionRepository
import com.ryosoftware.call_recordings_manager.domain.repository.RecordingFileRepository
import com.ryosoftware.call_recordings_manager.domain.repository.SettingsRepository
import com.ryosoftware.call_recordings_manager.domain.repository.TimeZoneProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import java.time.Duration
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

sealed interface RecordingsState {
    data object Loading : RecordingsState
    data object NoDirectory : RecordingsState
    data class DirectoryUnavailable(val status: DirectoryStatus) : RecordingsState
    data object ReadError : RecordingsState
    data class InvalidPattern(val error: PatternError) : RecordingsState

    /**
     * Recordings found. Files whose name does not match the pattern, and non-audio files, are
     * left out. The list is emitted as soon as the files are known, and again as contacts and
     * durations arrive. While [durationsPending], some durations are still being read.
     * [missingPermissions] are the permissions not granted whose information (e.g. contacts) is
     * therefore missing.
     */
    data class Loaded(
        val recordings: List<Recording>,
        val durationsPending: Boolean,
        val missingPermissions: Set<AppPermission> = emptySet(),
    ) : RecordingsState
}

/**
 * Observes the recordings of the configured directory.
 *
 * Reloads when the directory or the file-name pattern change, and on each emission of the
 * `refreshes` flow. [RecordingsState.Loading] is only emitted when the directory or the pattern
 * change, so a plain refresh keeps showing the previous list until the new one is ready.
 *
 * The returned flow remembers which directory and pattern it last delivered a result for, so that
 * collecting it again (e.g. when `WhileSubscribed` restarts it after the app was in the
 * background) does not replace the list still on screen with [RecordingsState.Loading]. Because of
 * that memory, each returned flow is meant for one collector at a time.
 */
class ObserveRecordingsUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val fileRepository: RecordingFileRepository,
    private val durationRepository: AudioDurationRepository,
    private val permissionRepository: PermissionRepository,
    private val contactRepository: ContactRepository,
    private val callLogRepository: CallLogRepository,
    private val numberMatcher: PhoneNumberMatcher,
    private val timeZoneProvider: TimeZoneProvider,
    private val timeSource: TimeSource,
) {

    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(refreshes: Flow<Unit>): Flow<RecordingsState> {
        // Outside flow {} so that it survives re-collections. Only set once a result is delivered:
        // a load cancelled before that has shown nothing, so it must start from Loading again.
        var shownKey: LoadKey? = null

        return flow {
            val sources = settingsRepository.settings
                .map { LoadKey(it.directoryUri, it.fileNamePattern) }
                .distinctUntilChanged()

            emitAll(
                combine(sources, refreshes.onStart { emit(Unit) }) { key, _ -> key }
                    .transformLatest { key ->
                        if (key != shownKey) emit(RecordingsState.Loading)
                        flow { load(key) }.collect { state ->
                            emit(state)
                            shownKey = key
                        }
                    },
            )
        }
    }

    private suspend fun FlowCollector<RecordingsState>.load(key: LoadKey) {
        val directoryUri = key.directoryUri ?: return emit(RecordingsState.NoDirectory)

        val parser = when (val validation = FileNamePatternValidator.validate(key.pattern)) {
            is PatternValidationResult.Invalid -> return emit(RecordingsState.InvalidPattern(validation.error))
            is PatternValidationResult.Valid -> validation.parser
        }

        val files = when (val listing = fileRepository.listFiles(directoryUri)) {
            is FileListing.Unavailable -> return emit(RecordingsState.DirectoryUnavailable(listing.status))
            FileListing.ReadError -> return emit(RecordingsState.ReadError)
            is FileListing.Files -> listing.files.filter { it.isAudio }
        }

        val missingPermissions = AppPermission.entries.filterTo(mutableSetOf()) {
            it.enrichesRecordings && !permissionRepository.isGranted(it)
        }
        val parsed = files.mapNotNull { file -> parse(file, parser) }
            .let { withCalls(it, missingPermissions) }
        loadDetails(parsed, files, missingPermissions)
    }

    private fun parse(file: RecordingFile, parser: FileNameParser): Pair<RecordingFile, Recording>? {
        val result = parser.parse(file.name) as? ParseResult.Success ?: return null
        return file to Recording(
            id = file.id,
            uri = file.uri,
            fileName = file.name,
            mimeType = file.mimeType,
            startDateTime = result.value.startDateTime,
            phoneNumber = result.value.phoneNumber,
            sizeBytes = file.sizeBytes,
            lastModifiedMillis = file.lastModifiedMillis,
        )
    }

    /**
     * Associates each recording with its call in the call log, if the permission is granted.
     * Only unambiguous matches are kept (see [CallRecordingMatcher]).
     */
    private suspend fun withCalls(
        parsed: List<Pair<RecordingFile, Recording>>,
        missingPermissions: Set<AppPermission>,
    ): List<Pair<RecordingFile, Recording>> {
        if (AppPermission.CALL_LOG in missingPermissions || parsed.isEmpty()) return parsed
        val zone = timeZoneProvider.current()
        val recordings = parsed.map { it.second }
        val from = recordings.minOf { it.startDateTime }.atZone(zone).toInstant() - CALL_LOG_MARGIN
        val to = recordings.maxOf { it.startDateTime }.atZone(zone).toInstant() + CALL_LOG_MARGIN
        val calls = callLogRepository.calls(from, to)
        if (calls.isEmpty()) return parsed

        val results = CallRecordingMatcher(numberMatcher, zone).match(recordings, calls)
        return parsed.map { (file, recording) ->
            val call = (results[recording.id] as? MatchResult.Matched)?.call
            file to if (call != null) recording.copy(call = call) else recording
        }
    }

    /**
     * Emits the list at once with what is already known (cached durations, contacts looked up
     * before), then again as missing contacts and durations arrive. Both are loaded at the same
     * time; contacts are looked up newest recording first, so the top of the list fills first.
     */
    private suspend fun FlowCollector<RecordingsState>.loadDetails(
        parsed: List<Pair<RecordingFile, Recording>>,
        allFiles: List<RecordingFile>,
        missingPermissions: Set<AppPermission>,
    ) = coroutineScope {
        val recordingFiles = parsed.map { it.first }
        val durations: MutableMap<String, Duration?> = durationRepository.cached(recordingFiles).toMutableMap()
        val missingDurations = recordingFiles.filter { it.id !in durations }

        val contacts = HashMap<String, ContactInfo>()
        val pendingNumbers = if (AppPermission.CONTACTS in missingPermissions) {
            emptyList()
        } else {
            val numbers = parsed.sortedByDescending { it.second.startDateTime }
                .map { it.second.phoneNumber }
                .filter { it.isNotBlank() }
                .distinct()
            val known = contactRepository.knownContacts(numbers.toSet())
            known.forEach { (number, contact) -> if (contact != null) contacts[number] = contact }
            numbers.filter { it !in known }
        }

        var durationsPending = missingDurations.isNotEmpty()
        fun current() = RecordingsState.Loaded(
            recordings = parsed.map { (_, recording) ->
                recording.copy(contact = contacts[recording.phoneNumber], audioDuration = durations[recording.id])
            },
            durationsPending = durationsPending,
            missingPermissions = missingPermissions,
        )

        emit(current())

        if (pendingNumbers.isNotEmpty() || missingDurations.isNotEmpty()) {
            // Producers run concurrently; only this coroutine emits, as Flow requires.
            val updates = Channel<DetailsUpdate>(Channel.UNLIMITED)
            val producers = listOf(
                launch {
                    for (batch in pendingNumbers.chunked(CONTACT_BATCH_SIZE)) {
                        updates.send(DetailsUpdate.Contacts(contactRepository.findContacts(batch.toSet())))
                    }
                },
                launch {
                    val batches = missingDurations.chunked(DURATION_BATCH_SIZE)
                    var lastSave = timeSource.markNow()
                    batches.forEachIndexed { index, batch ->
                        val read = coroutineScope {
                            batch.map { file -> async { file.id to durationRepository.read(file) } }.awaitAll()
                        }
                        updates.send(DetailsUpdate.Durations(read.toMap(), done = index == batches.lastIndex))
                        // Each save rewrites the whole cache, so only now and then; what is left
                        // is written by retainOnly once the load completes.
                        if (lastSave.elapsedNow() >= DURATION_SAVE_INTERVAL) {
                            durationRepository.save()
                            lastSave = timeSource.markNow()
                        }
                    }
                },
            )
            launch {
                producers.joinAll()
                updates.close()
            }
            for (update in updates) {
                when (update) {
                    is DetailsUpdate.Contacts -> {
                        if (update.contacts.isEmpty()) continue
                        contacts.putAll(update.contacts)
                    }
                    is DetailsUpdate.Durations -> {
                        durations.putAll(update.durations)
                        if (update.done) durationsPending = false
                    }
                }
                emit(current())
            }
        }

        durationRepository.retainOnly(allFiles)
    }

    private sealed interface DetailsUpdate {
        data class Contacts(val contacts: Map<String, ContactInfo>) : DetailsUpdate
        data class Durations(val durations: Map<String, Duration?>, val done: Boolean) : DetailsUpdate
    }

    private data class LoadKey(val directoryUri: String?, val pattern: FileNamePatternConfig)

    private companion object {
        /** Files whose duration is read in parallel before publishing an update. */
        const val DURATION_BATCH_SIZE = 16

        /** Minimum time between writes of the duration cache while loading. */
        val DURATION_SAVE_INTERVAL = 5.seconds

        /** Numbers looked up in the contacts before publishing an update. */
        const val CONTACT_BATCH_SIZE = 20

        /**
         * Calls read around the recordings: a call that started up to a day before a recording
         * can contain it, and the call after a recording limits the tolerance of the previous one.
         */
        val CALL_LOG_MARGIN: Duration = Duration.ofDays(1)
    }
}
