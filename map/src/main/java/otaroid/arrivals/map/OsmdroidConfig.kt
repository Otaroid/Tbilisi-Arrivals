package otaroid.arrivals.map

import android.content.Context
import java.io.File
import org.osmdroid.config.Configuration

private const val PREFS_NAME = "osmdroid"

private const val CACHE_DIR = "osmdroid"

/**
 * How many tiles beyond the ones on screen to keep decoded in memory.
 *
 * This is the single most useful number here. osmdroid sizes its in-memory tile cache to
 * exactly what the current frame needs plus this overshoot, and the cache only ever grows to
 * that — so at the stock `0` a tile is evicted the moment it scrolls off the edge, and panning
 * back a finger's width re-reads and re-decodes it from disk. A ring of tiles either side of
 * the viewport is what makes a pan feel like moving a map rather than uncovering one.
 */
private const val TILE_MEMORY_OVERSHOOT: Short = 16

/** CARTO answers from four hosts, so more than the stock two fetches are worth having. */
private const val TILE_DOWNLOAD_THREADS: Short = 4

/**
 * Tbilisi at the zooms this map uses is tens of megabytes, and this lives in the host's
 * `cacheDir` — osmdroid's own ceiling is 600 MB, which is far more of the rider's storage than
 * one city is worth.
 */
private const val TILE_DISK_CACHE_MAX_BYTES = 128L * 1024 * 1024

private const val TILE_DISK_CACHE_TRIM_BYTES = 96L * 1024 * 1024

/** Streets do not move. A tile fetched last week is still the right tile. */
private const val TILE_EXTRA_LIFETIME_MILLIS = 7L * 24 * 60 * 60 * 1000

/**
 * osmdroid keeps its user agent, tile cache and threading in a process-wide singleton, so all
 * of it is set once before the first `MapView` exists.
 *
 * The user agent is not decoration: tile servers turn away clients that do not name themselves,
 * and the failure is a silent empty grid rather than an error. It is the host app's package
 * name, read off the context — this module has no application id of its own.
 *
 * The cache is moved off osmdroid's default on shared storage, which would want a storage
 * permission, and into the host's own `cacheDir`: tiles are then app data and go away with it.
 * Its directory is named after the tile source, so changing the source cannot serve stale tiles
 * from the old one.
 *
 * Idempotent — the second call finds the agent already set and leaves everything alone.
 */
internal fun configureOsmdroid(context: Context) {
    val config = Configuration.getInstance()
    // `load` reads a stored agent back, so the guard sits after it rather than before.
    config.load(context, context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))
    if (config.userAgentValue == context.packageName) return
    config.userAgentValue = context.packageName
    config.osmdroidBasePath = File(context.cacheDir, CACHE_DIR)
    config.osmdroidTileCache = File(config.osmdroidBasePath, "tiles")
    config.cacheMapTileOvershoot = TILE_MEMORY_OVERSHOOT
    config.tileDownloadThreads = TILE_DOWNLOAD_THREADS
    config.tileFileSystemCacheMaxBytes = TILE_DISK_CACHE_MAX_BYTES
    config.tileFileSystemCacheTrimBytes = TILE_DISK_CACHE_TRIM_BYTES
    config.expirationExtendedDuration = TILE_EXTRA_LIFETIME_MILLIS
}
