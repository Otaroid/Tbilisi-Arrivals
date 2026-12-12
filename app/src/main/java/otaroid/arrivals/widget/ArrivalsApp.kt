package otaroid.arrivals.widget

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.trips.TripAlerts
import otaroid.arrivals.widget.trips.WalkGeofences

class ArrivalsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        keepTripsArmed(this)
    }
}

/**
 * Trip alarms and walk fences follow what they are built from — places, trips, favorites, the
 * stops plans have boarded at — so any change to those re-arms both. The first emission also
 * covers a fresh process, which is how a lost alarm or fence (an update, a force-stop) comes back.
 * Places and favorites changing is also when a new (place, favorite) walk needs routing, and a
 * failed one retries — on its own collector, so the re-arm never waits for it.
 */
private fun keepTripsArmed(context: Context) {
    val container = Graph.current
    val repository = container.placesRepository
    container.applicationScope.launch {
        combine(
            repository.places,
            repository.trips,
            repository.watchedStopIds,
            container.favoritesRepository.favorites,
        ) { places, trips, watched, favorites -> listOf(places, trips, watched, favorites.map { it.id }) }
            .collect {
                TripAlerts.scheduleAll(context)
                WalkGeofences.register(context)
            }
    }
    // Apart from the re-arm above: routing is up to one slow request per pair, and a trip's
    // alarm must not wait behind it. A newer change restarts it; routed pairs are skipped.
    container.applicationScope.launch {
        combine(repository.places, container.favoritesRepository.favorites) { places, favorites ->
            places to favorites.map { it.id }
        }.collectLatest { container.refreshRoutedWalks() }
    }
}

private val REARM_ACTIONS = setOf(
    Intent.ACTION_BOOT_COMPLETED,
    Intent.ACTION_MY_PACKAGE_REPLACED,
    "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
)

/** Alarms and fences do not survive a reboot; the process start this wakes re-arms them. */
class RearmTripsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Exported for the system's broadcasts; anything else is ignored.
        if (intent.action !in REARM_ACTIONS) return
        Graph.init(context)
        val pending = goAsync()
        Graph.current.applicationScope.launch {
            try {
                TripAlerts.scheduleAll(context)
                WalkGeofences.register(context)
            } finally {
                pending.finish()
            }
        }
    }
}
