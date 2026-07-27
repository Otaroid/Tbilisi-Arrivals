package otaroid.arrivals.widget.domain.repository

import kotlinx.coroutines.flow.Flow
import otaroid.arrivals.widget.domain.model.AppSettings
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.RefreshInterval

/** The rider's preferences. Read by the app, the widget and the refresh scheduler alike. */
interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setRefreshInterval(interval: RefreshInterval)

    suspend fun setBoardTheme(theme: BoardTheme)
}
