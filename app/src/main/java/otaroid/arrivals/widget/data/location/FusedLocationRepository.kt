package otaroid.arrivals.widget.data.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.domain.distanceTo
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.repository.LocationRepository

// The transit network spans ~30 km; 100 km comfortably covers it while rejecting any fix
// from outside the city (the emulator's Mountain View default, a VPN, a stale foreign
// fix), which would otherwise make every stop equidistant and collapse distance sorting.
private const val MAX_SERVICE_RADIUS_M = 100_000.0

class FusedLocationRepository(private val context: Context) : LocationRepository {

    override suspend fun currentCoordinates(): Coordinates? {
        if (!LocationPermissions.hasForeground(context)) return null
        val fix = safeCall { requestFix() }.getOrNull() ?: return null
        return Coordinates(fix.latitude, fix.longitude).takeIf(::isInServiceArea)
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFix(): Location? {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val fresh = client.getCurrentLocation(
            Priority.PRIORITY_BALANCED_POWER_ACCURACY,
            CancellationTokenSource().token,
        ).await()
        return fresh ?: client.lastLocation.await()
    }

    private fun isInServiceArea(coordinates: Coordinates): Boolean =
        coordinates.distanceTo(Coordinates.TBILISI_CENTER) <= MAX_SERVICE_RADIUS_M
}
