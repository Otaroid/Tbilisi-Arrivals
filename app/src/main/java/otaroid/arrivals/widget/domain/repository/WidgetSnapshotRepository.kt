package otaroid.arrivals.widget.domain.repository

import kotlinx.coroutines.flow.Flow
import otaroid.arrivals.widget.domain.model.WidgetSnapshot

interface WidgetSnapshotRepository {
    /** Emits null until the first snapshot has been published. */
    val snapshot: Flow<WidgetSnapshot?>

    suspend fun save(snapshot: WidgetSnapshot)
}
