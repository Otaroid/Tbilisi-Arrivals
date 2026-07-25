package otaroid.arrivals.widget.data.local

import android.content.Context
import java.io.File
import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.data.local.entity.StopEntity
import otaroid.arrivals.widget.data.local.entity.toDomain
import otaroid.arrivals.widget.data.local.entity.toEntity
import otaroid.arrivals.widget.domain.model.Stop

/**
 * Disk cache for the full stop list. The network list is ~thousands of entries and
 * changes rarely, so it is kept for [CACHE_TTL_MS] to keep cold starts offline-friendly.
 * All calls are blocking file I/O — callers dispatch them.
 */
class StopsFileCache(
    context: Context,
    private val timeProvider: TimeProvider,
) {
    private val file = File(context.cacheDir, "stops.json")

    /** Cached stops, or null when missing, stale, or unreadable. */
    fun read(): List<Stop>? {
        if (!isFresh()) return null
        val raw = runCatching { file.readText() }.getOrNull()
        return decodeOrNull<List<StopEntity>>(raw)?.map(StopEntity::toDomain)
    }

    fun write(stops: List<Stop>) {
        val raw = arrivalsJson.encodeToString(stops.map(Stop::toEntity))
        runCatching { file.writeText(raw) }
    }

    private fun isFresh(): Boolean =
        file.exists() && timeProvider.nowMillis() - file.lastModified() < CACHE_TTL_MS

    private companion object {
        const val CACHE_TTL_MS = 24L * 60 * 60 * 1000
    }
}
