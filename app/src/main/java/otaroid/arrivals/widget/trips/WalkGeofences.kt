package otaroid.arrivals.widget.trips

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.data.location.LocationPermissions
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.AT_PLACE_METERS
import otaroid.arrivals.widget.domain.TRIP_REACH_METERS
import otaroid.arrivals.widget.domain.distanceTo
import otaroid.arrivals.widget.domain.fenceWalkSeconds
import otaroid.arrivals.widget.domain.isUsableWalk
import otaroid.arrivals.widget.domain.repository.Departure

/** Small enough to tell apart stops 80 m from each other, about as small as fences reliably go. */
private const val STOP_RADIUS_METERS = 60f

/** Android's ceiling is 100 fences per app. */
private const val MAX_FENCES = 100

/** Longer than this between the door and a stop is not a walk to the bus. */
private const val MAX_WALK_MILLIS = 30 * 60_000L

private const val PLACE_PREFIX = "place:"
private const val STOP_PREFIX = "stop:"

/**
 * Times the walk to the stop with no taps: a fence around each place fires when the rider
 * leaves it, a fence around each stop they might use fires when they get there, and the gap
 * between — plus the walk across both radii — is a timing like any stopwatch one.
 *
 * Fences live in Google Play services and vanish on reboot, app update or location toggle,
 * so [register] is idempotent and called from every place that could follow one of those.
 */
object WalkGeofences {

    /** Replaces every fence with the current set. Needs background location; quietly does nothing without it. */
    @SuppressLint("MissingPermission") // checked first
    suspend fun register(context: Context) {
        if (!LocationPermissions.hasBackground(context)) return
        val container = Graph.current
        val places = container.placesRepository.places.first()
        val client = LocationServices.getGeofencingClient(context)
        val intent = pendingIntent(context)
        safeCall { client.removeGeofences(intent).await() }
        if (places.isEmpty()) return

        val favoriteIds = container.favoritesRepository.favorites.first().map { it.id }
        val watchedIds = container.placesRepository.watchedStopIds.first()
        val stops = container.stops().filter { stop ->
            (stop.id in favoriteIds || stop.id in watchedIds) &&
                places.any { it.coordinates.distanceTo(stop.coordinates) <= TRIP_REACH_METERS }
        }
        val fences = places.map { place ->
            fence(PLACE_PREFIX + place.id, place.coordinates.latitude, place.coordinates.longitude,
                AT_PLACE_METERS.toFloat(), Geofence.GEOFENCE_TRANSITION_EXIT)
        } + stops.map { stop ->
            fence(STOP_PREFIX + stop.id, stop.coordinates.latitude, stop.coordinates.longitude,
                STOP_RADIUS_METERS, Geofence.GEOFENCE_TRANSITION_ENTER)
        }
        val request = GeofencingRequest.Builder()
            // No initial trigger: standing at home when the fences go up is not leaving it.
            .setInitialTrigger(0)
            .addGeofences(fences.take(MAX_FENCES))
            .build()
        safeCall { client.addGeofences(request, intent).await() }
    }

    /** One fence event: a departure opened, or a walk closed and filed. */
    suspend fun onEvent(event: GeofencingEvent) {
        if (event.hasError()) return
        val container = Graph.current
        val repository = container.placesRepository
        val at = event.triggeringLocation?.time ?: container.timeProvider.nowMillis()
        val ids = event.triggeringGeofences.orEmpty().map { it.requestId }
        when (event.geofenceTransition) {
            Geofence.GEOFENCE_TRANSITION_EXIT -> ids.firstOrNull { it.startsWith(PLACE_PREFIX) }?.let {
                repository.setDeparture(Departure(it.removePrefix(PLACE_PREFIX), at))
            }
            Geofence.GEOFENCE_TRANSITION_ENTER -> {
                val departure = repository.departure.first()?.takeIf { !it.isClosed } ?: return
                val stopId = ids.firstOrNull { it.startsWith(STOP_PREFIX) }?.removePrefix(STOP_PREFIX) ?: return
                // One walk per departure: whichever stop comes first closes it. Closed, not
                // forgotten — a trip's alerts still have to know the rider has gone.
                repository.setDeparture(departure.copy(isClosed = true))
                val elapsed = at - departure.atMillis
                if (elapsed !in 0..MAX_WALK_MILLIS) return
                val place = repository.places.first().firstOrNull { it.id == departure.placeId } ?: return
                val stop = container.stops().firstOrNull { it.id == stopId } ?: return
                if (place.coordinates.distanceTo(stop.coordinates) > TRIP_REACH_METERS) return
                val seconds = fenceWalkSeconds(elapsed, AT_PLACE_METERS, STOP_RADIUS_METERS.toDouble())
                if (isUsableWalk(seconds)) repository.recordWalk(place.id, stopId, seconds)
            }
        }
    }

    private fun fence(id: String, lat: Double, lon: Double, radius: Float, transition: Int): Geofence =
        Geofence.Builder()
            .setRequestId(id)
            .setCircularRegion(lat, lon, radius)
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(transition)
            // Fast enough to time a five-minute walk; slower than this and the gap is mostly lag.
            .setNotificationResponsiveness(30_000)
            .build()

    // Mutable: Play services fills in the event on its way back.
    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, WalkGeofenceReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )
}

class WalkGeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        Graph.init(context)
        val pending = goAsync()
        Graph.current.applicationScope.launch {
            try {
                WalkGeofences.onEvent(event)
            } finally {
                pending.finish()
            }
        }
    }
}
