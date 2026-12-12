package otaroid.arrivals.widget.ui.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.distanceTo
import otaroid.arrivals.widget.domain.inside
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.MapBounds
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.toFavorite
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.usecase.ArrivalsTarget
import otaroid.arrivals.widget.domain.usecase.LoadArrivalsUseCase
import otaroid.arrivals.widget.domain.usecase.LoadMapStopsUseCase
import otaroid.arrivals.widget.domain.usecase.MapStops
import otaroid.arrivals.widget.domain.usecase.ToggleFavoriteUseCase

/** How many pins one screenful may hold — see [otaroid.arrivals.widget.domain.inside]. */
private const val MAX_PINS = 300

/** A popup is a glance, not a board: enough departures to decide, not the whole timetable. */
private const val MAX_POPUP_ARRIVALS = 4

private const val FALLBACK_ERROR = "NETWORK ERROR"

/**
 * The map's one load is the stop list; after that, panning and zooming only re-pick which of
 * those stops are pins. The network is never asked again for a move, which is why the whole
 * list is held here rather than a viewport's worth being fetched at a time.
 */
class MapViewModel(
    private val loadMapStops: LoadMapStopsUseCase,
    private val loadArrivals: LoadArrivalsUseCase,
    private val toggleFavorite: ToggleFavoriteUseCase,
    favoritesRepository: FavoritesRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(MapUiState())
    val state: StateFlow<MapUiState> = _state.asStateFlow()

    /** The whole network, kept out of [MapUiState]: the screen only ever draws a slice. */
    private var allStops: List<Stop> = emptyList()

    /** Null until the map reports where it opened. */
    private var bounds: MapBounds? = null

    private var favoriteIds: Set<String> = emptySet()

    private var loadJob: Job? = null

    /** The tapped stop's board. Cancelled by the next tap, so a stale one cannot land. */
    private var arrivalsJob: Job? = null

    init {
        // Starring a stop on the board recolours its pin here without a reload.
        favoritesRepository.favorites
            .map { favorites -> favorites.mapTo(LinkedHashSet()) { it.id } }
            .distinctUntilChanged()
            .onEach(::onFavoritesChanged)
            .launchIn(viewModelScope)
        load()
    }

    fun onAction(action: MapAction) {
        when (action) {
            is MapAction.ViewportChanged -> onViewportChanged(action.bounds)
            is MapAction.SelectStop -> onStopSelected(action.stop)
            MapAction.DismissSelection -> dismissSelection()
            MapAction.ToggleSelectedFavorite -> onStarTapped()
            MapAction.Retry -> load()
            is MapAction.TrackRoute -> Unit // navigation; MapRoute takes it before it gets here
        }
    }

    private fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            loadMapStops().fold(::onLoaded, ::onFailed)
        }
    }

    private fun onLoaded(loaded: MapStops) {
        allStops = loaded.stops
        _state.update {
            it.copy(
                origin = loaded.origin,
                usingFallbackOrigin = loaded.usingFallbackOrigin,
                isLoading = false,
                errorMessage = null,
            )
        }
        // A reload with the map already on screen keeps the view it is on.
        repaintPins()
    }

    private fun onFailed(error: Throwable) {
        _state.update {
            it.copy(isLoading = false, errorMessage = error.message ?: FALLBACK_ERROR)
        }
    }

    /**
     * The open popup is re-read too, so starring from it lights its own star — and unstarring
     * the same stop on the board drops it. Only the star: the arrivals it is showing were
     * fetched for that stop and have not changed.
     */
    private fun onFavoritesChanged(ids: Set<String>) {
        favoriteIds = ids
        repaintPins()
        _state.update { state ->
            state.copy(
                selection = state.selection?.let { it.copy(isFavorite = it.stop.id in ids) },
            )
        }
    }

    /**
     * A tapped pin opens on its name and distance and fills its board in behind — the stop
     * list is already in hand, the arrivals are not.
     */
    private fun onStopSelected(stop: Stop) {
        _state.update { it.copy(selection = selectionFor(stop, it.origin)) }
        arrivalsJob?.cancel()
        arrivalsJob = viewModelScope.launch {
            val loaded = loadArrivals(listOf(ArrivalsTarget(stop.id)), MAX_POPUP_ARRIVALS).first()
            _state.update { state -> state.withArrivals(stop.id, loaded.arrivals) }
        }
    }

    /** Ignored unless the popup is still on the stop that was asked for. */
    private fun MapUiState.withArrivals(stopId: String, arrivals: ArrivalsState): MapUiState {
        val selection = selection?.takeIf { it.stop.id == stopId } ?: return this
        return copy(selection = selection.copy(arrivals = arrivals))
    }

    private fun dismissSelection() {
        arrivalsJob?.cancel()
        _state.update { it.copy(selection = null) }
    }

    /**
     * Stars the popped-up stop with every route calling at it. The board's star opens the
     * route picker first; here the rider is looking at a map, not setting a favorite up, and
     * the picker is a tap away on the board once the stop is starred.
     */
    private fun onStarTapped() {
        val stop = _state.value.selection?.stop ?: return
        viewModelScope.launch { toggleFavorite(stop.toFavorite()) }
    }

    private fun onViewportChanged(bounds: MapBounds) {
        this.bounds = bounds
        repaintPins()
    }

    /**
     * Re-picks the pins for the view the map is on. A no-op until the map has reported a
     * viewport, so a stop list landing before the first attach is not drawn city-wide.
     */
    private fun repaintPins() {
        val bounds = bounds ?: return
        val visible = allStops.inside(bounds, MAX_PINS)
        _state.update { state ->
            state.copy(
                pins = visible.stops.map { MapPin(it, isFavorite = it.id in favoriteIds) },
                hiddenPinCount = visible.hiddenCount,
            )
        }
    }

    private fun selectionFor(stop: Stop, origin: Coordinates) = MapSelectionUi(
        stop = stop,
        isFavorite = stop.id in favoriteIds,
        distanceMeters = origin.distanceTo(stop.coordinates),
    )

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = Graph.current
                MapViewModel(
                    loadMapStops = container.loadMapStops,
                    loadArrivals = container.loadArrivals,
                    toggleFavorite = container.toggleFavorite,
                    favoritesRepository = container.favoritesRepository,
                )
            }
        }
    }
}
