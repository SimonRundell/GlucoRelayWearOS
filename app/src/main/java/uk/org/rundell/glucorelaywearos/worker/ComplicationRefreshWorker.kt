package uk.org.rundell.glucorelaywearos.worker

import android.content.ComponentName
import android.content.Context
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import uk.org.rundell.glucorelaywearos.complication.GlucoseComplicationDataSourceService
import uk.org.rundell.glucorelaywearos.settings.AppSettings
import java.util.concurrent.TimeUnit

/**
 * Asks the system to re-invoke GlucoseComplicationDataSourceService for every active instance
 * of the complication. The actual MCP fetch happens inside the complication service itself
 * (onComplicationRequest), not here - this worker only exists to trigger that on our own
 * cadence, since the system's own built-in complication refresh schedule (UPDATE_PERIOD_SECONDS)
 * has the same 15-30 minute-class floor as WorkManager and isn't driven by "did a new reading
 * actually arrive" the way this is.
 */
class ComplicationRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val requester = ComplicationDataSourceUpdateRequester.create(
            applicationContext,
            ComponentName(applicationContext, GlucoseComplicationDataSourceService::class.java),
        )
        requester.requestUpdateAll()
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "complication-refresh-periodic"

        /** Called from Application.onCreate() - KEEP never disturbs an interval the user already set. */
        fun ensureScheduled(context: Context) {
            schedule(context, AppSettings.DEFAULT_POLL_INTERVAL_MINUTES, ExistingPeriodicWorkPolicy.KEEP)
        }

        /** Called from the settings screen when the user changes the poll interval. */
        fun reschedule(context: Context, intervalMinutes: Int) {
            schedule(context, intervalMinutes, ExistingPeriodicWorkPolicy.UPDATE)
        }

        private fun schedule(context: Context, intervalMinutes: Int, policy: ExistingPeriodicWorkPolicy) {
            val request = PeriodicWorkRequestBuilder<ComplicationRefreshWorker>(intervalMinutes.toLong(), TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, policy, request)
        }
    }
}
