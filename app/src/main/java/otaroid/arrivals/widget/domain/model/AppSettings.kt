package otaroid.arrivals.widget.domain.model

import android.os.Build

/**
 * How often the widget's background refresh runs. WorkManager will not honour a period
 * below 15 minutes, so that is the floor rather than an arbitrary pick.
 */
enum class RefreshInterval(val minutes: Long) {
    EVERY_15(15),
    EVERY_30(30),
    HOURLY(60),
    ;

    companion object {
        val Default = EVERY_15
    }
}

/** The LED colour every board renders in — the one in the app and the one on the home screen. */
enum class BoardTheme {
    AMBER,
    GREEN,
    ICE,
    RED,

    /** Not a colour of its own: the system's Material You accents, taken from the wallpaper. */
    WALLPAPER,
    ;

    /**
     * Material You landed in Android 12, so on anything older [WALLPAPER] is not offered and
     * a stored choice — a backup restored onto an older phone — reads as the default.
     */
    val isAvailable: Boolean
        get() = this != WALLPAPER || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    companion object {
        val Default = AMBER
    }
}

/**
 * What the header prints beside the board title — the same cell on both surfaces. A wall
 * clock answers "when"; a counter answers "how stale", which is the one that changes how a
 * `3 MIN` countdown below it should be read.
 */
enum class UpdatedAtDisplay {
    /** `HH:MM` — the wall clock the arrivals were fetched at. */
    CLOCK,

    /** `MM:SS` counting up since that fetch. */
    ELAPSED,
    ;

    companion object {
        val Default = CLOCK
    }
}

/** Everything the settings screen owns, in one value so it travels as a single flow. */
data class AppSettings(
    val refreshInterval: RefreshInterval = RefreshInterval.Default,
    val boardTheme: BoardTheme = BoardTheme.Default,
    val updatedAtDisplay: UpdatedAtDisplay = UpdatedAtDisplay.Default,
)
