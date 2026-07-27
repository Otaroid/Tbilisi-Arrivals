package otaroid.arrivals.widget.widget

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.widget.WidgetRefreshScheduler

private const val PERIODIC_WORK = "arrivals-widget-refresh"
private const val ONESHOT_WORK = "arrivals-widget-refresh-now"

private val networkConstraints = Constraints.Builder()
    .setRequiredNetworkType(NetworkType.CONNECTED)
    .build()

class WorkManagerWidgetRefreshScheduler(private val context: Context) : WidgetRefreshScheduler {

    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    override fun refreshNow() {
        workManager.enqueueUniqueWork(
            ONESHOT_WORK,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
                .setConstraints(networkConstraints)
                .build(),
        )
    }

    override fun schedulePeriodic(interval: RefreshInterval) {
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            // UPDATE rather than KEEP: an interval the rider just changed has to replace the
            // period the existing schedule was enqueued with.
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
                interval.minutes,
                TimeUnit.MINUTES,
            ).setConstraints(networkConstraints).build(),
        )
    }

    override suspend fun reschedulePeriodic(interval: RefreshInterval) {
        if (!hasPlacedWidgets()) return
        schedulePeriodic(interval)
    }

    override fun cancelPeriodic() {
        workManager.cancelUniqueWork(PERIODIC_WORK)
    }

    private suspend fun hasPlacedWidgets(): Boolean =
        GlanceAppWidgetManager(context).getGlanceIds(ArrivalsWidget::class.java).isNotEmpty()
}
