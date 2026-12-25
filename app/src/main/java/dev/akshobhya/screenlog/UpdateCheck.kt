package dev.akshobhya.screenlog

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Once a week, when Android finds it convenient and there's a connection, looks for a newer version. Home then shows it; nothing new stays silent.
 * Android calls daily and the app counts the week itself: some phones forget the job when you swipe the app away, and a new job runs at once.
 */
class UpdateCheck : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as App; val now = System.currentTimeMillis()
        if (now - app.settings.checked in 0 until WEEK) return false
        work = app.scope.launch {
            val failed = try { app.settings.setUpdate(app.updates.check()); app.settings.checked = now; false } catch (e: IOException) { true }
            jobFinished(params, failed)
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { work?.cancel(); return true }

    companion object {
        private const val ID = 2; private const val DAY = 24 * 3_600_000L; private const val WEEK = 7 * DAY
        fun plan(app: App) {
            val jobs = app.getSystemService(JobScheduler::class.java)
            if (jobs.getPendingJob(ID) == null) jobs.schedule(JobInfo.Builder(ID, ComponentName(app, UpdateCheck::class.java)).setPeriodic(DAY).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true).setPersisted(true).build())
        }
    }
}
