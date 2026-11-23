package otaroid.arrivals.widget.ui.ask

sealed interface AskAction {
    data class EditQuery(val text: String) : AskAction

    /** Reads the typed request and plans it. */
    data object Submit : AskAction
}
