package otaroid.arrivals.widget.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.domain.distanceTo
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.repository.LocationRepository

// The transit network spans ~30 km; 100 km comfortably covers it while rejecting any fix
// from outside the city (the emulator's Mountain View default, a VPN, a stale foreign
// fix), which would otherwise make every stop equidistant and collapse distance sorting.
private const val MAX_SERVICE_RADIUS_M = 100_000.0

/** How long a new fix is worth waiting for before the last known one has to do. */
private const val FRESH_FIX_TIMEOUT_MS = 2_500L

/** Walking a few hundred metres reorders the board; a fix this recent has not. */
private const val CACHED_FIX_MAX_AGE_MS = 2L * 60 * 1000

class FusedLocationRepository(private val context: Context) : LocationRepository {

    override suspend fun currentCoordinates(): Coordinates? {
        if (!LocationPermissions.hasForeground(context)) return null
        val fix = safeCall { requestFix() }.getOrNull() ?: return null
        return Coordinates(fix.latitude, fix.longitude).takeIf(::isInServiceArea)
    }

    /**
     * Sorting stops by distance tolerates a slightly old fix, but not a slow one — a cold
     * GPS can take tens of seconds and the whole nearby board waits behind it. So both are
     * asked for at once: a recent last known fix wins outright, otherwise a new one gets
     * [FRESH_FIX_TIMEOUT_MS] before the old fix (or the city center, upstream) takes over.
     */
    private suspend fun requestFix(): Location? = coroutineScope {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val fresh = async { freshFix(client) }
        val known = lastKnownFix(client)
        if (known != null && isRecent(known)) {
            fresh.cancel()
            return@coroutineScope known
        }
        fresh.await() ?: known
    }

    @SuppressLint("MissingPermission")
    private suspend fun freshFix(client: FusedLocationProviderClient): Location? {
        val cancellation = CancellationTokenSource()
        return try {
            withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
                client.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    cancellation.token,
                ).await()
            }
        } finally {
            // Timed out, or a recent fix arrived first: stop the provider chasing a fix
            // nobody is waiting for any more.
            cancellation.cancel()
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun lastKnownFix(client: FusedLocationProviderClient): Location? =
        withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
            safeCall { client.lastLocation.await() }.getOrNull()
        }

    private fun isRecent(fix: Location): Boolean =
        System.currentTimeMillis() - fix.time < CACHED_FIX_MAX_AGE_MS

    private fun isInServiceArea(coordinates: Coordinates): Boolean =
        coordinates.distanceTo(Coordinates.TBILISI_CENTER) <= MAX_SERVICE_RADIUS_M
}
