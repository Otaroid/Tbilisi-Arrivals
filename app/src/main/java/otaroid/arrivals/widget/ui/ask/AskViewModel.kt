package otaroid.arrivals.widget.ui.ask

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
import otaroid.arrivals.widget.domain.usecase.AskTripUseCase

class AskViewModel(private val askTrip: AskTripUseCase) : ViewModel() {

    private val _state = MutableStateFlow(AskUiState())
    val state: StateFlow<AskUiState> = _state.asStateFlow()

    private var askJob: Job? = null

    fun onAction(action: AskAction) {
        when (action) {
            is AskAction.EditQuery -> _state.update { it.copy(query = action.text) }
            AskAction.Submit -> submit()
        }
    }

    /** A second GO replaces the first, so the answer on screen is always for the text above it. */
    private fun submit() {
        val query = _state.value.query.trim()
        if (query.isEmpty()) return
        askJob?.cancel()
        askJob = viewModelScope.launch {
            _state.update { it.copy(isThinking = true) }
            val result = askTrip(query)
            _state.update { it.copy(isThinking = false, result = result) }
        }
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { AskViewModel(Graph.current.askTrip) }
        }
    }
}
