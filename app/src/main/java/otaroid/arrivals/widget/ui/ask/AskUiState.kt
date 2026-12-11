package otaroid.arrivals.widget.ui.ask

import otaroid.arrivals.widget.domain.usecase.AskedTrip

data class AskUiState(
    val query: String = "",
    val isThinking: Boolean = false,
    /** The last answer; null before the first ask. */
    val result: AskedTrip? = null,
)
