package otaroid.arrivals.widget.data.local.entity

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import otaroid.arrivals.widget.domain.model.AppSettings
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay

/**
 * Settings are stored by value rather than by enum ordinal, so reordering [RefreshInterval]
 * or [BoardTheme] cannot silently repoint a stored choice. A value that no longer exists
 * falls back to the default without dragging the other setting down with it.
 *
 * The theme's stored name stays `widgetTheme` from when it only coloured the widget, so a
 * choice already on disk survives the rename.
 */
@Serializable
data class AppSettingsEntity(
    val refreshIntervalMinutes: Long = RefreshInterval.Default.minutes,
    @SerialName("widgetTheme") val boardTheme: String = BoardTheme.Default.name,
    val updatedAtDisplay: String = UpdatedAtDisplay.Default.name,
)

fun AppSettingsEntity.toDomain(): AppSettings = AppSettings(
    refreshInterval = RefreshInterval.entries.firstOrNull { it.minutes == refreshIntervalMinutes }
        ?: RefreshInterval.Default,
    // `isAvailable` as well as the name: a wallpaper board restored onto a phone older than
    // Android 12 has no colours to read and falls back rather than rendering blank.
    boardTheme = BoardTheme.entries.firstOrNull { it.name == boardTheme && it.isAvailable }
        ?: BoardTheme.Default,
    updatedAtDisplay = UpdatedAtDisplay.entries.firstOrNull { it.name == updatedAtDisplay }
        ?: UpdatedAtDisplay.Default,
)

fun AppSettings.toEntity(): AppSettingsEntity = AppSettingsEntity(
    refreshIntervalMinutes = refreshInterval.minutes,
    boardTheme = boardTheme.name,
    updatedAtDisplay = updatedAtDisplay.name,
)
