package otaroid.arrivals.widget.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.data.local.arrivalsJson
import otaroid.arrivals.widget.data.local.decodeOrNull
import otaroid.arrivals.widget.domain.model.BusRecord
import otaroid.arrivals.widget.domain.repository.AccuracyRepository
import otaroid.arrivals.widget.domain.trimmed

/**
 * A store of its own. This list runs to hundreds of entries, and the app's main store re-reads
 * every value it holds on any write — a starred stop should not cost a parse of all this.
 */
private val Context.accuracyPreferences: DataStore<Preferences> by preferencesDataStore(name = "accuracy")

private val RECORDS_KEY = stringPreferencesKey("busRecords")

@Serializable
private data class BusRecordEntity(
    val stop: String,
    val stopName: String,
    val route: String,
    val at: Long,
    val arrived: Boolean,
    val readings: Int,
    val onTime: Int,
    val late: Int? = null,
    val positionLate: Int? = null,
    val pace: Int? = null,
)

class DefaultAccuracyRepository(context: Context) : AccuracyRepository {
    private val preferences = context.accuracyPreferences

    override val records: Flow<List<BusRecord>> = preferences.data
        .map { it[RECORDS_KEY] }
        .distinctUntilChanged()
        .map { raw -> decodeOrNull<List<BusRecordEntity>>(raw).orEmpty().map { it.toDomain() } }

    override suspend fun add(records: List<BusRecord>) {
        if (records.isEmpty()) return
        preferences.edit { stored ->
            val kept = decodeOrNull<List<BusRecordEntity>>(stored[RECORDS_KEY]).orEmpty().map { it.toDomain() }
            stored[RECORDS_KEY] = arrivalsJson.encodeToString((kept + records).trimmed().map { it.toEntity() })
        }
    }

    private fun BusRecordEntity.toDomain() = BusRecord(
        stopId = stop,
        stopName = stopName,
        routeName = route,
        endedAtMillis = at,
        arrived = arrived,
        readings = readings,
        onTime = onTime,
        lateSeconds = late,
        positionLateSeconds = positionLate,
        metersPerMinute = pace,
    )

    private fun BusRecord.toEntity() = BusRecordEntity(
        stop = stopId,
        stopName = stopName,
        route = routeName,
        at = endedAtMillis,
        arrived = arrived,
        readings = readings,
        onTime = onTime,
        late = lateSeconds,
        positionLate = positionLateSeconds,
        pace = metersPerMinute,
    )
}
