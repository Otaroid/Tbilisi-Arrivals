package otaroid.arrivals.widget.domain.repository

import kotlinx.coroutines.flow.Flow
import otaroid.arrivals.widget.domain.model.BusRecord

/** What buses did against what was predicted. Kept on the phone, trimmed per stop and route. */
interface AccuracyRepository {
    val records: Flow<List<BusRecord>>

    suspend fun add(records: List<BusRecord>)
}
