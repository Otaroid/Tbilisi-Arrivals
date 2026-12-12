package otaroid.arrivals.widget.ui.track

sealed interface TrackAction {
    /** One poll. The screen sends it every [TRACK_POLL_MILLIS] while it is resumed. */
    data object Refresh : TrackAction
}

/** The gateway samples positions about this often; polling faster only repeats them. */
const val TRACK_POLL_MILLIS = 15_000L
