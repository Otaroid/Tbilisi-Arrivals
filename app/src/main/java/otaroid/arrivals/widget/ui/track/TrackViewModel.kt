package otaroid.arrivals.widget.ui.track

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.repository.AccuracyRepository
import otaroid.arrivals.widget.domain.routeAt
import otaroid.arrivals.widget.domain.usecase.TrackBusesUseCase
import otaroid.arrivals.widget.domain.usecase.TrackResult

class TrackViewModel(
    stopId: String,
    stopName: String,
    routeName: String,
    private val trackBuses: TrackBusesUseCase,
    accuracy: AccuracyRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(TrackUiState(stopId, stopName, routeName))
    val state: StateFlow<TrackUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            accuracy.records.collect { records ->
                _state.update { it.copy(accuracy = records.routeAt(stopId, routeName)) }
            }
        }
    }

    /** One poll at a time: a slow gateway must not stack a queue of them behind it. */
    private var pollJob: Job? = null

    fun onAction(action: TrackAction) {
        when (action) {
            TrackAction.Refresh -> refresh()
        }
    }

    private fun refresh() {
        if (pollJob?.isActive == true) return
        pollJob = viewModelScope.launch {
            val current = _state.value
            val result = trackBuses(current.stopId, current.routeName)
            _state.update { state ->
                if (result == TrackResult.Offline && state.result is TrackResult.Buses) {
                    state.copy(isStale = true)
                } else {
                    state.copy(result = result, isStale = false)
                }
            }
        }
    }

    companion object {
        fun factory(stopId: String, stopName: String, routeName: String): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val container = Graph.current
                    TrackViewModel(stopId, stopName, routeName, container.trackBuses, container.accuracyRepository)
                }
            }
    }
}
