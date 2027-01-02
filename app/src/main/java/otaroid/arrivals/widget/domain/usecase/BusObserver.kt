package otaroid.arrivals.widget.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.domain.RunLog
import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.polled
import otaroid.arrivals.widget.domain.positionMinutes
import otaroid.arrivals.widget.domain.repository.AccuracyRepository
import otaroid.arrivals.widget.domain.routeAt
import otaroid.arrivals.widget.domain.toRecord
import otaroid.arrivals.widget.domain.withEstimates

/**
 * Watches buses all the way to a stop, whoever is polling — the tracker screen, a `GO`, a trip's
 * window — and files how each one turned out. One instance per process, so two of them polling
 * the same route feed one log. It makes no requests: it only learns from polls already made.
 */
class BusObserver(private val accuracy: AccuracyRepository) {
    private val logs = HashMap<Pair<String, String>, RunLog>()
    private val arrivedAt = HashMap<Pair<String, String>, Long>()
    private val lock = Mutex()

    /** Takes in one poll and hands [approaching] back with each bus's minutes by position. */
    suspend fun observe(
        stopId: String,
        stopName: String,
        routeName: String,
        approaching: List<ApproachingBus>,
        passed: Set<String>,
        atMillis: Long,
    ): List<ApproachingBus> = lock.withLock {
        val key = stopId to routeName
        val (log, finished) = (logs[key] ?: RunLog()).polled(approaching, passed, atMillis)
        finished.filter { it.arrived }.maxOfOrNull { it.atMillis }?.let { arrivedAt[key] = it }

        val pace = accuracy.records.first().routeAt(stopId, routeName)?.metersPerMinute
        val runs = log.runs.associateBy { it.vehicleId }
        val minutes = approaching.associate { bus ->
            bus.vehicleId to runs[bus.vehicleId]?.positionMinutes(pace, bus.waitMinutes)
        }
        logs[key] = log.withEstimates(minutes, atMillis)
        // Losing a record to a full disk costs one bus; it must not cost the rider this poll.
        safeCall { accuracy.add(finished.mapNotNull { it.toRecord(stopId, stopName, routeName) }) }
        approaching.map { it.copy(positionMinutes = minutes[it.vehicleId]) }
    }

    /** When a bus on [routeName] was last seen reaching [stopId], this process. */
    suspend fun lastArrivalAt(stopId: String, routeName: String): Long? =
        lock.withLock { arrivedAt[stopId to routeName] }
}
