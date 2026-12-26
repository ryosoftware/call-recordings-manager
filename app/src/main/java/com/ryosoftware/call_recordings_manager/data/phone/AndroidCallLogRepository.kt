package com.ryosoftware.call_recordings_manager.data.phone

import android.content.Context
import android.provider.CallLog
import dagger.hilt.android.qualifiers.ApplicationContext
import com.ryosoftware.call_recordings_manager.di.IoDispatcher
import com.ryosoftware.call_recordings_manager.domain.model.CallType
import com.ryosoftware.call_recordings_manager.domain.model.PhoneCall
import com.ryosoftware.call_recordings_manager.domain.repository.CallLogRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/** [CallLogRepository] backed by the system call log. */
class AndroidCallLogRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : CallLogRepository {

    override suspend fun calls(from: Instant, to: Instant): List<PhoneCall> = withContext(ioDispatcher) {
        try {
            query(from, to)
        } catch (e: CancellationException) {
            throw e
        } catch (_: RuntimeException) {
            // Permission revoked, or unexpected provider behaviour on some devices: the call data
            // is optional and must not break the list.
            emptyList()
        }
    }

    private fun query(from: Instant, to: Instant): List<PhoneCall> {
        val selection = "${CallLog.Calls.TYPE} IN (?, ?) AND ${CallLog.Calls.DATE} >= ? AND ${CallLog.Calls.DATE} <= ?"
        val args = arrayOf(
            CallLog.Calls.INCOMING_TYPE.toString(),
            CallLog.Calls.OUTGOING_TYPE.toString(),
            from.toEpochMilli().toString(),
            to.toEpochMilli().toString(),
        )
        val cursor = context.contentResolver.query(CallLog.Calls.CONTENT_URI, PROJECTION, selection, args, null)
            ?: return emptyList()
        return cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val type = when (it.getInt(3)) {
                        CallLog.Calls.INCOMING_TYPE -> CallType.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> CallType.OUTGOING
                        else -> continue
                    }
                    add(
                        PhoneCall(
                            phoneNumber = it.getString(0).orEmpty(),
                            startTime = Instant.ofEpochMilli(it.getLong(1)),
                            duration = Duration.ofSeconds(it.getLong(2)),
                            type = type,
                        ),
                    )
                }
            }
        }
    }

    private companion object {
        val PROJECTION = arrayOf(
            CallLog.Calls.NUMBER,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.TYPE,
        )
    }
}
