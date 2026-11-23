package otaroid.arrivals.widget.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineScope
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.model.Place
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.repository.LocationRepository
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.repository.SettingsRepository
import otaroid.arrivals.widget.domain.widget.WidgetRefreshScheduler
import otaroid.arrivals.widget.domain.widget.WidgetUpdater

/** Long enough to ride out a rotation without dropping the DataStore subscription. */
private const val SUBSCRIPTION_TIMEOUT_MS = 5_000L

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val widgetRefreshScheduler: WidgetRefreshScheduler,
    private val widgetUpdater: WidgetUpdater,
    private val applicationScope: CoroutineScope,
    private val placesRepository: PlacesRepository,
    private val locationRepository: LocationRepository,
) : ViewModel() {

    /** The name prompt and its error: screen-only, never stored. */
    private val prompt = MutableStateFlow(SettingsUiState())

    val state: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        placesRepository.places,
        placesRepository.walkTimings,
        prompt,
    ) { settings, places, walks, prompt ->
        prompt.copy(
            refreshInterval = settings.refreshInterval,
            boardTheme = settings.boardTheme,
            updatedAtDisplay = settings.updatedAtDisplay,
            places = places.map { place ->
                PlaceUi(
                    id = place.id,
                    name = place.name,
                    walksTimed = walks.filterKeys { it.startsWith("${place.id}|") }.values.sumOf { it.size },
                )
            },
        )
    }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS),
            initialValue = SettingsUiState(),
        )

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SelectRefreshInterval -> selectRefreshInterval(action.interval)
            is SettingsAction.SelectBoardTheme ->
                redrawingWidget { settingsRepository.setBoardTheme(action.theme) }

            is SettingsAction.SelectUpdatedAtDisplay ->
                redrawingWidget { settingsRepository.setUpdatedAtDisplay(action.display) }

            SettingsAction.StartAddPlace -> prompt.update { it.copy(newPlaceName = "", placeError = null) }
            is SettingsAction.EditPlaceName -> prompt.update { it.copy(newPlaceName = action.text) }
            SettingsAction.DismissAddPlace -> prompt.update { it.copy(newPlaceName = null) }
            SettingsAction.ConfirmAddPlace -> saveHere()
            is SettingsAction.RemovePlace -> refreshingWidget { placesRepository.remove(action.placeId) }
        }
    }

    /** `SAVE HERE`: the place is wherever the phone is now, so a fix is required. */
    private fun saveHere() {
        val name = prompt.value.newPlaceName?.trim()?.uppercase()?.takeIf { it.isNotEmpty() } ?: return
        prompt.update { it.copy(newPlaceName = null) }
        viewModelScope.launch {
            val fix = locationRepository.currentCoordinates()
            if (fix == null) {
                prompt.update { it.copy(placeError = "NO LOCATION FIX — ALLOW LOCATION AND TRY AGAIN") }
                return@launch
            }
            refreshingWidget { placesRepository.add(Place(UUID.randomUUID().toString(), name, fix)) }
        }
    }

    /** Places change which boards get a LEAVE line, so the widget needs new data, not a redraw. */
    private fun refreshingWidget(write: suspend () -> Unit) {
        applicationScope.launch {
            write()
            widgetRefreshScheduler.refreshNow()
        }
    }

    /**
     * The stored value is what a newly placed widget schedules with; a schedule already
     * running has to be re-timed on the spot, or the change waits out the old period.
     */
    private fun selectRefreshInterval(interval: RefreshInterval) {
        applicationScope.launch {
            settingsRepository.setRefreshInterval(interval)
            widgetRefreshScheduler.reschedulePeriodic(interval)
        }
    }

    /**
     * A setting that changes how a board *looks*. The app follows the stored value on its
     * own; the widget has to be told, and only redrawn — what changed is the drawing, not
     * the arrivals it already holds, so this must never turn into a fetch.
     *
     * On the application scope rather than the ViewModel's, because the obvious next move
     * after picking one of these is to leave for the home screen and look at the widget, and
     * a scope that dies with the activity would take the redraw with it.
     */
    private fun redrawingWidget(write: suspend () -> Unit) {
        applicationScope.launch {
            write()
            widgetUpdater.updateAll()
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = Graph.current
                SettingsViewModel(
                    settingsRepository = container.settingsRepository,
                    widgetRefreshScheduler = container.widgetRefreshScheduler,
                    widgetUpdater = container.widgetUpdater,
                    applicationScope = container.applicationScope,
                    placesRepository = container.placesRepository,
                    locationRepository = container.locationRepository,
                )
            }
        }
    }
}
