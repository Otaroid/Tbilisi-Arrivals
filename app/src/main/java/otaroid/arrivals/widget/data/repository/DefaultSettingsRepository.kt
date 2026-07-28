package otaroid.arrivals.widget.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import otaroid.arrivals.widget.data.local.arrivalsJson
import otaroid.arrivals.widget.data.local.arrivalsPreferences
import otaroid.arrivals.widget.data.local.decodeOrNull
import otaroid.arrivals.widget.data.local.entity.AppSettingsEntity
import otaroid.arrivals.widget.data.local.entity.toDomain
import otaroid.arrivals.widget.data.local.entity.toEntity
import otaroid.arrivals.widget.domain.model.AppSettings
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay
import otaroid.arrivals.widget.domain.repository.SettingsRepository

private val SETTINGS_KEY = stringPreferencesKey("settings")

class DefaultSettingsRepository(context: Context) : SettingsRepository {
    private val preferences = context.arrivalsPreferences

    /**
     * Favorites and the widget snapshot share this DataStore, so every write to either one
     * re-emits here. Distinct-until-changed keeps that off the widget, which would otherwise
     * recompose on each snapshot save.
     */
    override val settings: Flow<AppSettings> = preferences.data
        .map { stored -> read(stored[SETTINGS_KEY]).toDomain() }
        .distinctUntilChanged()

    override suspend fun setRefreshInterval(interval: RefreshInterval) =
        update { it.copy(refreshInterval = interval) }

    override suspend fun setBoardTheme(theme: BoardTheme) =
        update { it.copy(boardTheme = theme) }

    override suspend fun setUpdatedAtDisplay(display: UpdatedAtDisplay) =
        update { it.copy(updatedAtDisplay = display) }

    /** Read-modify-write inside `edit`, so two settings changed at once cannot lose one. */
    private suspend fun update(change: (AppSettings) -> AppSettings) {
        preferences.edit { stored ->
            val current = read(stored[SETTINGS_KEY]).toDomain()
            stored[SETTINGS_KEY] = arrivalsJson.encodeToString(change(current).toEntity())
        }
    }

    private fun read(raw: String?): AppSettingsEntity =
        decodeOrNull<AppSettingsEntity>(raw) ?: AppSettingsEntity()
}
