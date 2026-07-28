package otaroid.arrivals.widget

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import otaroid.arrivals.widget.data.local.entity.AppSettingsEntity
import otaroid.arrivals.widget.data.local.entity.toDomain
import otaroid.arrivals.widget.data.local.entity.toEntity
import otaroid.arrivals.widget.domain.model.AppSettings
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay
import otaroid.arrivals.widget.ui.format.formatElapsed

private const val UPDATED_AT = 1_700_000_000_000L

private const val SECOND = 1_000L
private const val MINUTE = 60 * SECOND
private const val HOUR = 60 * MINUTE

/** The one setting mirrored across the app and the widget: what the header prints. */
class HeaderClockTest {

    /**
     * The widget's counter is a `Chronometer`, which formats itself; the app formats its own.
     * These are the cases where the two could drift apart, so they pin the `Chronometer`
     * format — `DateUtils.formatElapsedTime` — exactly.
     */
    @Test
    fun `elapsed counts in MM SS up to the hour`() {
        assertEquals("00:00", elapsedAfter(0))
        assertEquals("00:07", elapsedAfter(7 * SECOND))
        assertEquals("00:59", elapsedAfter(59 * SECOND))
        assertEquals("01:00", elapsedAfter(MINUTE))
        assertEquals("14:02", elapsedAfter(14 * MINUTE + 2 * SECOND))
        assertEquals("59:59", elapsedAfter(HOUR - SECOND))
    }

    @Test
    fun `past the hour it grows an hours field rather than wrapping`() {
        assertEquals("1:00:00", elapsedAfter(HOUR))
        assertEquals("1:05:30", elapsedAfter(HOUR + 5 * MINUTE + 30 * SECOND))
        assertEquals("2:03:04", elapsedAfter(2 * HOUR + 3 * MINUTE + 4 * SECOND))
    }

    /** A clock moved backwards — a manual time change, a network sync — never counts down. */
    @Test
    fun `a snapshot stamped in the future reads as no time at all`() {
        assertEquals("00:00", elapsedAfter(-30 * SECOND))
    }

    @Test
    fun `the display choice survives a round trip through storage`() {
        UpdatedAtDisplay.entries.forEach { display ->
            val settings = AppSettings(updatedAtDisplay = display)

            assertEquals(settings, settings.toEntity().toDomain())
        }
    }

    /** A value from a build that had choices this one does not, without taking the rest down. */
    @Test
    fun `an unknown stored display falls back to the clock`() {
        val stored = AppSettingsEntity(
            refreshIntervalMinutes = RefreshInterval.HOURLY.minutes,
            updatedAtDisplay = "COUNTDOWN",
        )

        val settings = stored.toDomain()

        assertEquals(UpdatedAtDisplay.CLOCK, settings.updatedAtDisplay)
        assertEquals(RefreshInterval.HOURLY, settings.refreshInterval)
    }

    /** Settings written before this setting existed: the other two must come back untouched. */
    @Test
    fun `settings stored without a display read as the clock`() {
        val stored = """{"refreshIntervalMinutes":30,"widgetTheme":"GREEN"}"""

        val settings = Json.decodeFromString<AppSettingsEntity>(stored).toDomain()

        assertEquals(UpdatedAtDisplay.CLOCK, settings.updatedAtDisplay)
        assertEquals(RefreshInterval.EVERY_30, settings.refreshInterval)
    }

    private fun elapsedAfter(millis: Long) = formatElapsed(UPDATED_AT, UPDATED_AT + millis)
}
