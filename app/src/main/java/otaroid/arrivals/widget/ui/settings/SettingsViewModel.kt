package otaroid.arrivals.widget.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.RefreshInterval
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
) : ViewModel() {

    val state: StateFlow<SettingsUiState> = settingsRepository.settings
        .map { SettingsUiState(it.refreshInterval, it.boardTheme) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(SUBSCRIPTION_TIMEOUT_MS),
            initialValue = SettingsUiState(),
        )

    fun onAction(action: SettingsAction) {
        when (action) {
            is SettingsAction.SelectRefreshInterval -> selectRefreshInterval(action.interval)
            is SettingsAction.SelectBoardTheme -> selectBoardTheme(action.theme)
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
     * The app recolours off the stored setting on its own; the widget has to be told, and
     * only redrawn — the colours changed, not the arrivals it already holds.
     *
     * On the application scope rather than the ViewModel's, because the obvious next move
     * after picking a colour is to leave for the home screen and look at the widget, and a
     * scope that dies with the activity would take the redraw with it.
     */
    private fun selectBoardTheme(theme: BoardTheme) {
        applicationScope.launch {
            settingsRepository.setBoardTheme(theme)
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
                )
            }
        }
    }
}
