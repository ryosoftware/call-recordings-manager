package com.ryosoftware.call_recordings_manager.data.background

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import com.ryosoftware.call_recordings_manager.domain.repository.AutoDeletionScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * [AutoDeletionScheduler] with the framework's JobScheduler: a periodic job once a day, kept across
 * restarts of the device. The system decides the exact moment.
 */
class JobSchedulerAutoDeletionScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : AutoDeletionScheduler {

    private val jobScheduler: JobScheduler get() = context.getSystemService(JobScheduler::class.java)

    override fun schedule() {
        // Scheduling it again would restart the period.
        if (jobScheduler.getPendingJob(JOB_ID) != null) return
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, AutoDeleteJobService::class.java))
            .setPeriodic(TimeUnit.DAYS.toMillis(1))
            .setPersisted(true)
            .build()
        jobScheduler.schedule(job)
    }

    override fun cancel() = jobScheduler.cancel(JOB_ID)

    private companion object {
        const val JOB_ID = 1
    }
}
