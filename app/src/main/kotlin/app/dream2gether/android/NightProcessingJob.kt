package app.dream2gether.android

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Overnight processing: once the phone is charging and idle, works through this phone's waiting
 * nights ([NightJobs.processAll]). Plain JobScheduler, so no extra permissions. Not kept across
 * reboots (that would need RECEIVE_BOOT_COMPLETED); it's scheduled again after every recording
 * and whenever the app opens.
 */
class NightProcessingJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        NightJobs.processAll(applicationContext, SpaceSession(applicationContext))
            .invokeOnCompletion { jobFinished(params, false) }
        return true
    }

    /** Unplugged or woken up: finish the night in hand, then go again next time. */
    override fun onStopJob(params: JobParameters): Boolean {
        NightJobs.stopAfterCurrent()
        return true
    }

    companion object {
        private const val ID = 204

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
            if (scheduler.getPendingJob(ID) != null) return
            scheduler.schedule(
                JobInfo.Builder(ID, ComponentName(context, NightProcessingJob::class.java))
                    .setRequiresCharging(true)
                    .setRequiresDeviceIdle(true)
                    .build(),
            )
        }
    }
}
