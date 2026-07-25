package otaroid.arrivals.widget.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit
import otaroid.arrivals.widget.domain.widget.WidgetRefreshScheduler

private const val PERIODIC_WORK = "arrivals-widget-refresh"
private const val ONESHOT_WORK = "arrivals-widget-refresh-now"
private const val REFRESH_INTERVAL_MINUTES = 15L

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

    override fun schedulePeriodic() {
        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<WidgetRefreshWorker>(
                REFRESH_INTERVAL_MINUTES,
                TimeUnit.MINUTES,
            ).setConstraints(networkConstraints).build(),
        )
    }

    override fun cancelPeriodic() {
        workManager.cancelUniqueWork(PERIODIC_WORK)
    }
}
