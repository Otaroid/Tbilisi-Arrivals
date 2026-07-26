package otaroid.arrivals.widget.data.local

import android.content.Context
import java.io.File
import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.data.local.entity.StopEntity
import otaroid.arrivals.widget.data.local.entity.toDomain
import otaroid.arrivals.widget.data.local.entity.toEntity
import otaroid.arrivals.widget.domain.model.Stop

/**
 * Disk cache for the full stop list. The network list is ~thousands of entries and changes
 * rarely, so a stored copy is always handed back and only flagged stale after
 * [CACHE_TTL_MS] — the repository serves it and refreshes behind the caller, instead of
 * making a cold start wait for the download all over again.
 * All calls are blocking file I/O — callers dispatch them.
 */
class StopsFileCache(
    context: Context,
    private val timeProvider: TimeProvider,
) : StopsCache {
    private val file = File(context.cacheDir, "stops.json")

    override fun read(): CachedStops? {
        if (!file.exists()) return null
        val raw = runCatching { file.readText() }.getOrNull()
        // An empty list would render an empty board and suppress the download, so it counts
        // as no cache at all.
        val stops = decodeOrNull<List<StopEntity>>(raw)
            ?.map(StopEntity::toDomain)
            ?.takeIf(List<Stop>::isNotEmpty)
            ?: return null
        return CachedStops(stops = stops, isStale = !isFresh())
    }

    override fun write(stops: List<Stop>) {
        val raw = arrivalsJson.encodeToString(stops.map(Stop::toEntity))
        runCatching { file.writeText(raw) }
    }

    private fun isFresh(): Boolean =
        timeProvider.nowMillis() - file.lastModified() < CACHE_TTL_MS

    private companion object {
        const val CACHE_TTL_MS = 24L * 60 * 60 * 1000
    }
}
