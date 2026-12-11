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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.routeOptions
import otaroid.arrivals.widget.domain.model.toFavorite
import otaroid.arrivals.widget.domain.repository.AssistantRepository
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.repository.SettingsRepository
import otaroid.arrivals.widget.domain.usecase.ArrivalsTarget
import otaroid.arrivals.widget.domain.usecase.LoadArrivalsUseCase
import otaroid.arrivals.widget.domain.usecase.LoadNearbyStopsUseCase
import otaroid.arrivals.widget.domain.usecase.NearbyStops
import otaroid.arrivals.widget.domain.usecase.RenameFavoriteUseCase
import otaroid.arrivals.widget.domain.usecase.StopArrivals
import otaroid.arrivals.widget.domain.usecase.SummarizeBoardUseCase
import otaroid.arrivals.widget.domain.usecase.ToggleFavoriteUseCase
import otaroid.arrivals.widget.domain.usecase.toArrivalsTarget

private const val MAX_ARRIVALS_PER_STOP = 5
private const val FALLBACK_ERROR = "NETWORK ERROR"

/**
 * Arrivals are minutes counted from the fetch, so a board left open — or come back to later —
 * is off by every minute it sits. Past this it reloads itself.
 */
private const val STALE_AFTER_MILLIS = 60_000L

class MainViewModel(
    private val favoritesRepository: FavoritesRepository,
    private val loadNearbyStops: LoadNearbyStopsUseCase,
    private val loadArrivals: LoadArrivalsUseCase,
    private val toggleFavoriteUseCase: ToggleFavoriteUseCase,
    private val renameFavoriteUseCase: RenameFavoriteUseCase,
    private val settingsRepository: SettingsRepository,
    private val timeProvider: TimeProvider,
    private val assistant: AssistantRepository,
    private val summarizeBoard: SummarizeBoardUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(MainUiState())
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    private var nearbyJob: Job? = null
    private var nearbyArrivalsJob: Job? = null
    private var favoriteArrivalsJob: Job? = null
    private var routesJob: Job? = null
    private var summaryJob: Job? = null

    init {
        favoritesRepository.favorites
            .onEach(::onFavoritesChanged)
            .launchIn(viewModelScope)
        // The header cell follows the setting live, so a change made in settings is already
        // in place on the way back — the board is not reloaded to pick it up.
        settingsRepository.settings
            .map { it.updatedAtDisplay }
            .distinctUntilChanged()
            .onEach { display -> _state.update { it.copy(updatedAtDisplay = display) } }
            .launchIn(viewModelScope)
        viewModelScope.launch {
            val canAsk = assistant.isSupported()
            _state.update { it.copy(canAsk = canAsk) }
        }
    }

    fun onAction(action: MainAction) {
        when (action) {
            is MainAction.SelectTab -> _state.update { it.copy(tab = action.tab) }
            MainAction.Refresh -> refreshCurrentTab()
            MainAction.RefreshIfStale -> refreshIfStale()
            MainAction.LocationPermissionResolved -> refreshNearby()
            is MainAction.ToggleFavorite -> onStarTapped(action.stop)
            is MainAction.RemoveFavorite -> star(action.stop)
            is MainAction.ToggleRoute -> _state.update { it.withRouteToggled(action.routeName) }
            is MainAction.SetAllRoutes -> _state.update { it.withAllRoutes(action.keep) }
            MainAction.ConfirmFavorite -> confirmFavorite()
            MainAction.DismissRoutePicker -> dismissRoutePicker()
            is MainAction.RenameFavorite -> _state.update { it.renaming(action.stop) }
            is MainAction.EditFavoriteName -> _state.update { it.withRenameText(action.text) }
            MainAction.ConfirmRename -> confirmRename()
            MainAction.DismissRename -> _state.update { it.withoutRename() }
            is MainAction.TrackRoute -> Unit // navigation; MainRoute takes it before it gets here
        }
    }

    /** Only a deliberate refresh bypasses the arrivals cache; everything else may replay it. */
    private fun refreshCurrentTab() {
        when (_state.value.tab) {
            BoardTab.NEARBY -> refreshNearby(forceRefresh = true)
            BoardTab.FAVORITES -> refreshFavoriteArrivals(forceRefresh = true)
        }
    }

    /**
     * Quiet — no spinner — since a board that pulls itself down once a minute would never sit
     * still. Nearby re-reads arrivals only: re-locating would blank every card to LOADING.
     */
    private fun refreshIfStale() {
        val state = _state.value
        val updatedAt = state.status.updatedAt ?: return
        if (state.status.isRefreshing || timeProvider.nowMillis() - updatedAt < STALE_AFTER_MILLIS) return
        when (state.tab) {
            BoardTab.NEARBY -> if (nearbyArrivalsJob?.isActive != true) {
                nearbyArrivalsJob = collectNearbyArrivals(forceRefresh = false)
            }
            BoardTab.FAVORITES -> if (favoriteArrivalsJob?.isActive != true) {
                favoriteArrivalsJob = collectFavoriteArrivals(forceRefresh = false)
            }
        }
    }

    private fun refreshNearby(forceRefresh: Boolean = false) {
        nearbyJob?.cancel()
        nearbyJob = viewModelScope.launch {
            _state.update { it.refreshing(BoardTab.NEARBY).copy(errorMessage = null) }
            loadNearbyStops().fold({ onNearbyLoaded(it, forceRefresh) }, ::onNearbyFailed)
        }
    }

    private fun onNearbyLoaded(nearby: NearbyStops, forceRefresh: Boolean) {
        _state.update { it.withNearby(nearby) }
        nearbyArrivalsJob?.cancel()
        nearbyArrivalsJob = collectNearbyArrivals(forceRefresh)
    }

    private fun collectNearbyArrivals(forceRefresh: Boolean): Job = collectArrivals(
        tab = BoardTab.NEARBY,
        targets = _state.value.nearby.map { ArrivalsTarget(it.stop.id) },
        forceRefresh = forceRefresh,
        onLoaded = MainUiState::withNearbyArrivals,
    )

    private fun onNearbyFailed(error: Throwable) {
        _state.update { it.withError(error.message ?: FALLBACK_ERROR) }
    }

    private fun onFavoritesChanged(favorites: List<FavoriteStop>) {
        _state.update { it.withFavorites(favorites) }
        refreshFavoriteArrivals()
    }

    private fun refreshFavoriteArrivals(forceRefresh: Boolean = false) {
        favoriteArrivalsJob?.cancel()
        _state.update { it.refreshing(BoardTab.FAVORITES) }
        favoriteArrivalsJob = collectFavoriteArrivals(forceRefresh)
    }

    private fun collectFavoriteArrivals(forceRefresh: Boolean): Job = collectArrivals(
        tab = BoardTab.FAVORITES,
        targets = _state.value.favorites.map { it.stop.toArrivalsTarget() },
        forceRefresh = forceRefresh,
        onLoaded = MainUiState::withFavoriteArrivals,
    )

    /**
     * Streams boards into state one stop at a time, as each request lands, then stamps the
     * board's update time once the last one is in. A cancelled run leaves the stamp alone —
     * the refresh that replaced it will set its own.
     */
    private fun collectArrivals(
        tab: BoardTab,
        targets: List<ArrivalsTarget>,
        forceRefresh: Boolean,
        onLoaded: MainUiState.(StopArrivals) -> MainUiState,
    ): Job = loadArrivals(targets, MAX_ARRIVALS_PER_STOP, forceRefresh)
        .onEach { loaded -> _state.update { it.onLoaded(loaded) } }
        .onCompletion { cause ->
            if (cause == null) {
                _state.update { it.settled(tab, timeProvider.nowMillis()) }
                if (tab == BoardTab.FAVORITES) summarizeFavorites()
            }
        }
        .launchIn(viewModelScope)

    /** Rewritten on every settled reload, so the line is never older than the board under it. */
    private fun summarizeFavorites() {
        summaryJob?.cancel()
        summaryJob = viewModelScope.launch {
            val boards = _state.value.favorites.mapNotNull { favorite ->
                (favorite.arrivals as? ArrivalsState.Ready)?.let { favorite.stop.displayName to it.arrivals }
            }.toMap()
            val summary = summarizeBoard(boards)
            _state.update { it.copy(favoritesSummary = summary) }
        }
    }

    /** Starring asks which buses to keep first; unstarring takes effect straight away. */
    private fun onStarTapped(stop: Stop) {
        if (stop.id in _state.value.favoriteIds) {
            star(stop.toFavorite())
            return
        }
        _state.update { it.pickingRoutesFor(stop) }
        loadRoutesFor(stop.id)
    }

    /**
     * The nearby board only holds the next few arrivals, so the picker asks for the stop's
     * full, uncapped board to list every route calling there.
     */
    private fun loadRoutesFor(stopId: String) {
        routesJob?.cancel()
        routesJob = viewModelScope.launch {
            val loaded = loadArrivals(listOf(ArrivalsTarget(stopId))).first()
            val routes =
                (loaded.arrivals as? ArrivalsState.Ready)?.arrivals?.routeOptions().orEmpty()
            _state.update { it.withPickerRoutes(stopId, routes) }
        }
    }

    private fun confirmFavorite() {
        val picker = _state.value.routePicker ?: return
        dismissRoutePicker()
        star(picker.stop.toFavorite(picker.appliedFilter()))
    }

    private fun dismissRoutePicker() {
        routesJob?.cancel()
        _state.update { it.withoutRoutePicker() }
    }

    private fun star(stop: FavoriteStop) {
        viewModelScope.launch { toggleFavoriteUseCase(stop) }
    }

    /** The favorites flow carries the new label back in, so nothing is written to state here. */
    private fun confirmRename() {
        val rename = _state.value.rename ?: return
        _state.update { it.withoutRename() }
        viewModelScope.launch { renameFavoriteUseCase(rename.stopId, rename.text) }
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
                    renameFavoriteUseCase = container.renameFavorite,
                    settingsRepository = container.settingsRepository,
                    timeProvider = container.timeProvider,
                    assistant = container.assistant,
                    summarizeBoard = container.summarizeBoard,
                )
            }
        }
    }
}
