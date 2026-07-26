package otaroid.arrivals.widget.data.local

import otaroid.arrivals.widget.domain.model.Stop

/**
 * A stop list read back from storage. [isStale] means the copy is past its TTL and worth
 * replacing — not that it is unusable: a stop keeps its corner for years, so a stale list
 * still renders a correct board while a fresh one downloads.
 */
data class CachedStops(
    val stops: List<Stop>,
    val isStale: Boolean,
)

/** Persistent copy of the full stop list. Calls block on I/O — callers dispatch them. */
interface StopsCache {
    /** Stored stops, or null when missing, empty, or unreadable. */
    fun read(): CachedStops?

    fun write(stops: List<Stop>)
}
