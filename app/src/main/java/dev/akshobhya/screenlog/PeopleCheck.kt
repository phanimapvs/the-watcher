package dev.akshobhya.screenlog

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import dev.akshobhya.screenlog.data.Reminder
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Once a day, when Android finds it convenient and there's a connection, looks for new projects of people you follow. */
class PeopleCheck : JobService() {
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as App; val today = LocalDate.now()
        work = app.scope.launch {
            val news = app.repo.checkPeople(today)
            if (app.settings.news.value) news.forEach { n -> Reminders.show(app, Reminder(0, "n${n.t.key}".hashCode(), n.t.name, n.text(today), "title/none/${n.t.key}"), "people", "People you follow") }
            jobFinished(params, false)
        }
        return true
    }
    override fun onStopJob(params: JobParameters): Boolean { work?.cancel(); return true }

    companion object {
        private const val ID = 1
        /** Runs only while there is someone to check. */
        fun plan(app: App, on: Boolean) {
            val jobs = app.getSystemService(JobScheduler::class.java)
            if (!on) jobs.cancel(ID)
            // Scheduling it again would start the day over each time the app opens.
            else if (jobs.getPendingJob(ID) == null) jobs.schedule(JobInfo.Builder(ID, ComponentName(app, PeopleCheck::class.java)).setPeriodic(24 * 3_600_000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setRequiresBatteryNotLow(true).setPersisted(true).build())
        }
    }
}
