package otaroid.arrivals.widget.widget

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import otaroid.arrivals.widget.di.Graph

/**
 * Publishes a fresh [otaroid.arrivals.widget.domain.model.WidgetSnapshot] and redraws the widget.
 * All the deciding lives in the use case; this is only the WorkManager entry point.
 */
class WidgetRefreshWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Graph.init(applicationContext)
        val container = Graph.current
        container.snapshotRepository.save(container.buildWidgetSnapshot())
        ArrivalsWidget().updateAll(applicationContext)
        return Result.success()
    }
}
