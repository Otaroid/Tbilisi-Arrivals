package otaroid.arrivals.widget.domain.usecase

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.domain.distanceTo
import otaroid.arrivals.widget.domain.leavePlan
import otaroid.arrivals.widget.domain.marginSeconds
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.LeaveAt
import otaroid.arrivals.widget.domain.model.StopBoard
import otaroid.arrivals.widget.domain.model.WidgetSnapshot
import otaroid.arrivals.widget.domain.repository.AccuracyRepository
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.repository.LocationRepository
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.routeAt

/**
 * Builds the single snapshot the widget renders: pick which favorites to show, fetch
 * their arrivals, stamp the time. The widget itself never touches the network.
 */
class BuildWidgetSnapshotUseCase(
    private val favoritesRepository: FavoritesRepository,
    private val stopsRepository: StopsRepository,
    private val locationRepository: LocationRepository,
    private val loadArrivals: LoadArrivalsUseCase,
    private val placesRepository: PlacesRepository,
    private val resolveWalk: ResolveWalkUseCase,
    private val accuracy: AccuracyRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(): WidgetSnapshot {
        val favorites = favoritesRepository.favorites.first()
        // Nothing to rank with one favorite and nowhere to leave from without places, so this
        // refresh — which runs every 15 minutes — skips asking for a fix when neither applies.
        val needsFix = favorites.size > 1 || placesRepository.places.first().isNotEmpty()
        val fix = if (needsFix) locationRepository.currentCoordinates() else null
        val targets = selectTargets(favorites, fix)
        val now = timeProvider.nowMillis()
        val boards = boardsFor(targets).map { it.copy(leave = leaveAt(it, fix, now)) }
        return WidgetSnapshot(updatedAt = now, boards = boards)
    }

    /** Only from a saved place: a leave time from a street corner is a guess no one asked for. */
    private suspend fun leaveAt(board: StopBoard, fix: Coordinates?, now: Long): LeaveAt? {
        val arrivals = (board.arrivals as? ArrivalsState.Ready)?.arrivals ?: return null
        val walk = resolveWalk(fix, board.stopId)?.takeIf { it.place != null } ?: return null
        val records = accuracy.records.first()
        val plan = leavePlan(arrivals, walk.seconds) { bus ->
            marginSeconds(bus, records.routeAt(board.stopId, bus.routeName))
        } ?: return null
        return LeaveAt(now + plan.leaveInSeconds * 1_000L, plan.target.routeName, plan.target.isRealtime)
    }

    /**
     * With a usable fix and 2+ favorites, narrow to the [MAX_RANKED_BOARDS] closest that are
     * [within reach][withinReach], nearest first and each with its distance — the boards the
     * widget's toggle moves between. Without a fix there is nothing to rank by, so every
     * favorite goes on with no distance.
     */
    private suspend fun selectTargets(favorites: List<FavoriteStop>, fix: Coordinates?): List<Target> {
        if (favorites.size <= 1) return favorites.map(::Target)
        val origin = fix ?: return favorites.map(::Target)
        return nearestTargets(favorites, origin).ifEmpty { favorites.map(::Target) }
    }

    /** A favorite the current stop list no longer carries has no coordinates to rank by. */
    private suspend fun nearestTargets(
        favorites: List<FavoriteStop>,
        origin: Coordinates,
    ): List<Target> {
        val coordinatesById = stopsRepository.stops().getOrNull().orEmpty().associate {
            it.id to it.coordinates
        }
        return favorites
            .mapNotNull { favorite ->
                coordinatesById[favorite.id]?.let { Target(favorite, origin.distanceTo(it)) }
            }
            .sortedBy { it.distanceMeters ?: Double.MAX_VALUE }
            .take(MAX_RANKED_BOARDS)
            .withinReach()
    }

    /**
     * A favorite the rider is nowhere near is not a board they are about to want, so it is left
     * off — and when nothing else is close the lone board takes the widget's `» NEXT` tap with
     * it, since a single board has nowhere to toggle to. The nearest is always kept: far from
     * everything is still a place to stand and wait.
     */
    private fun List<Target>.withinReach(): List<Target> =
        take(1) + drop(1).filter { (it.distanceMeters ?: Double.MAX_VALUE) <= REACH_METERS }

    private suspend fun boardsFor(targets: List<Target>): List<StopBoard> {
        val arrivalsByStop = loadArrivals(
            targets = targets.map { it.favorite.toArrivalsTarget() },
            maxPerStop = MAX_ARRIVALS_PER_STOP,
        )
            .toList()
            .associate { it.stopId to it.arrivals }
        return targets.map { it.toBoard(arrivalsByStop[it.favorite.id] ?: ArrivalsState.Unavailable) }
    }

    private data class Target(
        val favorite: FavoriteStop,
        val distanceMeters: Double? = null,
    )

    private fun Target.toBoard(arrivals: ArrivalsState) = StopBoard(
        stopId = favorite.id,
        code = favorite.code,
        name = favorite.displayName,
        arrivals = arrivals,
        distanceMeters = distanceMeters,
    )

    private companion object {
        const val MAX_ARRIVALS_PER_STOP = 4

        /** How many of the nearest favorites the widget toggles between. */
        const val MAX_RANKED_BOARDS = 3

        /** How far a second board may be from the rider before it is not worth a toggle. */
        const val REACH_METERS = 1_024.0
    }
}
