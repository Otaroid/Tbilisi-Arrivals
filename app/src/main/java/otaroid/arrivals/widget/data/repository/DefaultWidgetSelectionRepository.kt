package otaroid.arrivals.widget.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import otaroid.arrivals.widget.data.local.arrivalsPreferences
import otaroid.arrivals.widget.domain.repository.WidgetSelectionRepository

private val SELECTED_STOP_KEY = stringPreferencesKey("widget_selected_stop")

/**
 * A bare stop id rather than a position, so the pick survives a refresh that reorders the
 * boards. A stop that has left the snapshot needs no cleanup here — the widget reads it as
 * "no pick" and falls back to the nearest board.
 */
class DefaultWidgetSelectionRepository(context: Context) : WidgetSelectionRepository {
    private val preferences = context.arrivalsPreferences

    /**
     * Favorites, settings and the widget snapshot share this DataStore, so every write to any
     * of them re-emits here. Distinct-until-changed keeps that off the widget, which would
     * otherwise recompose on each snapshot save.
     */
    override val selectedStopId: Flow<String?> = preferences.data
        .map { it[SELECTED_STOP_KEY] }
        .distinctUntilChanged()

    override suspend fun select(stopId: String) {
        preferences.edit { it[SELECTED_STOP_KEY] = stopId }
    }
}
