package com.ryosoftware.call_recordings_manager.data.background

import android.app.job.JobParameters
import android.app.job.JobService
import com.ryosoftware.call_recordings_manager.domain.usecase.AutoDeleteRecordingsUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Background run of the automatic deletion. Silent: the app tells what was deleted when entered. */
@AndroidEntryPoint
class AutoDeleteJobService : JobService() {

    @Inject
    lateinit var autoDeleteRecordings: AutoDeleteRecordingsUseCase

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var run: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        run = scope.launch {
            try {
                autoDeleteRecordings()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing to tell anyone: the next run, or entering the app, tries again.
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        run?.cancel()
        return true
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
