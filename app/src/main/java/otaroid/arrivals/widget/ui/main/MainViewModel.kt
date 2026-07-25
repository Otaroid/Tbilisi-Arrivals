package otaroid.arrivals.widget.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.toFavorite
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.usecase.LoadArrivalsUseCase
import otaroid.arrivals.widget.domain.usecase.LoadNearbyStopsUseCase
import otaroid.arrivals.widget.domain.usecase.NearbyStops
import otaroid.arrivals.widget.domain.usecase.ToggleFavoriteUseCase

private const val MAX_ARRIVALS_PER_STOP = 5
private const val FALLBACK_ERROR = "NETWORK ERROR"

class MainViewModel(
    private val favoritesRepository: FavoritesRepository,
    private val loadNearbyStops: LoadNearbyStopsUseCase,
    private val loadArrivals: LoadArrivalsUseCase,
    private val toggleFavoriteUseCase: ToggleFavoriteUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var nearbyJob: Job? = null
    private var nearbyArrivalsJob: Job? = null
    private var favoriteArrivalsJob: Job? = null

    init {
        favoritesRepository.favorites
            .onEach(::onFavoritesChanged)
            .launchIn(viewModelScope)
    }

    fun onAction(action: MainAction) {
        when (action) {
            is MainAction.SelectTab -> _state.update { it.copy(tab = action.tab) }
            MainAction.Refresh -> refreshCurrentTab()
            MainAction.LocationPermissionResolved -> refreshNearby()
            is MainAction.ToggleFavorite -> star(action.stop.toFavorite())
            is MainAction.RemoveFavorite -> star(action.stop)
        }
    }

    private fun refreshCurrentTab() {
        when (_state.value.tab) {
            BoardTab.NEARBY -> refreshNearby()
            BoardTab.FAVORITES -> refreshFavoriteArrivals()
        }
    }

    private fun refreshNearby() {
        nearbyJob?.cancel()
        nearbyJob = viewModelScope.launch {
            _state.update { it.copy(isLoadingNearby = true, errorMessage = null) }
            loadNearbyStops().fold(::onNearbyLoaded, ::onNearbyFailed)
        }
    }

    private fun onNearbyLoaded(nearby: NearbyStops) {
        _state.update { it.withNearby(nearby) }
        nearbyArrivalsJob?.cancel()
        nearbyArrivalsJob = collectArrivals(nearby.stops.map { it.stop.id })
    }

    private fun onNearbyFailed(error: Throwable) {
        _state.update { it.withError(error.message ?: FALLBACK_ERROR) }
    }

    private fun onFavoritesChanged(favorites: List<FavoriteStop>) {
        _state.update { it.withFavorites(favorites) }
        refreshFavoriteArrivals()
    }

    private fun refreshFavoriteArrivals() {
        favoriteArrivalsJob?.cancel()
        favoriteArrivalsJob = collectArrivals(_state.value.favorites.map { it.stop.id })
    }

    /** Streams boards into state one stop at a time, as each request lands. */
    private fun collectArrivals(stopIds: List<String>): Job =
        loadArrivals(stopIds, MAX_ARRIVALS_PER_STOP)
            .onEach { loaded -> _state.update { it.withArrivals(loaded.stopId, loaded.arrivals) } }
            .launchIn(viewModelScope)

    private fun star(stop: FavoriteStop) {
        viewModelScope.launch { toggleFavoriteUseCase(stop) }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = Graph.current
                MainViewModel(
                    favoritesRepository = container.favoritesRepository,
                    loadNearbyStops = container.loadNearbyStops,
                    loadArrivals = container.loadArrivals,
                    toggleFavoriteUseCase = container.toggleFavorite,
                )
            }
        }
    }
}
