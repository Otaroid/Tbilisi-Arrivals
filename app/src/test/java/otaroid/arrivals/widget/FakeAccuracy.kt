package otaroid.arrivals.widget

import kotlinx.coroutines.flow.MutableStateFlow
import otaroid.arrivals.widget.domain.model.BusRecord
import otaroid.arrivals.widget.domain.repository.AccuracyRepository

internal class FakeAccuracy(initial: List<BusRecord> = emptyList()) : AccuracyRepository {
    override val records = MutableStateFlow(initial)
    override suspend fun add(records: List<BusRecord>) {
        this.records.value += records
    }
}

internal fun record(
    late: Int?,
    route: String = "301",
    stop: String = "s4",
    arrived: Boolean = true,
    readings: Int = 10,
    onTime: Int = 7,
    positionLate: Int? = null,
    pace: Int? = null,
    at: Long = 0,
) = BusRecord(stop, stop.uppercase(), route, at, arrived, readings, onTime, late, positionLate, pace)
