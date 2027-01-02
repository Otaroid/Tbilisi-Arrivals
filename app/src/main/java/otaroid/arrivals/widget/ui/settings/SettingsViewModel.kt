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
import kotlinx.coroutines.flow.first
import otaroid.arrivals.widget.domain.model.Place
import otaroid.arrivals.widget.domain.model.Trip
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.byRoute
import otaroid.arrivals.widget.domain.repository.AccuracyRepository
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
    accuracy: AccuracyRepository,
    private val checkTripNow: (String) -> Unit,
) : ViewModel() {

    /** The name prompt and its error: screen-only, never stored. */
    private val prompt = MutableStateFlow(SettingsUiState())

    val state: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        placesRepository.places,
        placesRepository.walkTimings,
        placesRepository.trips,
        prompt,
    ) { settings, places, walks, trips, prompt ->
        val names = places.associate { it.id to it.name }
        prompt.copy(
            trips = trips.map { trip ->
                TripUi(
                    id = trip.id,
                    route = "${names[trip.fromPlaceId]} → ${names[trip.toPlaceId]}",
                    schedule = trip.days.sorted().joinToString(" ") { it.name.take(3) } +
                        " · ${formatMinute(trip.startMinute)}–${formatMinute(trip.endMinute)}",
                )
            },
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
        // combine() takes five flows by type; the sixth joins what they made.
        .combine(accuracy.records) { state, records -> state.copy(accuracy = records.byRoute()) }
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
            SettingsAction.StartAddTrip -> prompt.update { it.copy(tripDraft = TripDraft()) }
            is SettingsAction.EditTrip -> prompt.update { it.copy(tripDraft = action.draft) }
            SettingsAction.DismissTrip -> prompt.update { it.copy(tripDraft = null) }
            SettingsAction.ConfirmTrip -> saveTrip()
            is SettingsAction.RemoveTrip -> applicationScope.launch { placesRepository.removeTrip(action.tripId) }
            is SettingsAction.CheckTrip -> checkTripNow(action.tripId)
        }
    }

    /** Checks the editor's fields; a bad one keeps the editor open and says which. */
    private fun saveTrip() {
        val draft = prompt.value.tripDraft ?: return
        viewModelScope.launch {
            val places = placesRepository.places.first()
            val from = places.getOrNull(draft.fromIndex)
            val to = places.getOrNull(draft.toIndex)
            val start = parseMinute(draft.start)
            val end = parseMinute(draft.end)
            val error = when {
                from == null || to == null || from == to -> "PICK TWO DIFFERENT PLACES"
                draft.days.isEmpty() -> "PICK AT LEAST ONE DAY"
                start == null || end == null -> "TIMES ARE HH:MM"
                end <= start -> "THE WINDOW MUST END AFTER IT STARTS"
                else -> null
            }
            if (error != null) {
                prompt.update { it.copy(tripDraft = draft.copy(error = error)) }
                return@launch
            }
            prompt.update { it.copy(tripDraft = null) }
            applicationScope.launch {
                placesRepository.addTrip(
                    Trip(UUID.randomUUID().toString(), from!!.id, to!!.id, draft.days, start!!, end!!),
                )
            }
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
                    accuracy = container.accuracyRepository,
                    checkTripNow = container::checkTripNow,
                )
            }
        }
    }
}

/** `08:05` → 485; anything else → null. */
internal fun parseMinute(text: String): Int? {
    val (hours, minutes) = text.trim().split(":").takeIf { it.size == 2 }?.map { it.toIntOrNull() } ?: return null
    if (hours == null || minutes == null || hours !in 0..23 || minutes !in 0..59) return null
    return hours * 60 + minutes
}

internal fun formatMinute(minute: Int): String = "%02d:%02d".format(minute / 60, minute % 60)
