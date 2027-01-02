package otaroid.arrivals.widget

import org.junit.Assert.assertEquals
import org.junit.Test
import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.ui.format.busRowLabel

class TrackFormatTest {
    private val c = Coordinates(41.7, 44.8)

    @Test fun `full row`() {
        assertEquals("#3864 · 4 STOPS · 1.2 KM · 6 MIN", busRowLabel(ApproachingBus("1:3864", c, 4, 1_240, 6)))
    }

    @Test fun `position time shows beside the gateway's when they disagree`() {
        val bus = ApproachingBus("1:3864", c, 4, 1_240, waitMinutes = 3, positionMinutes = 10)
        assertEquals("#3864 · 4 STOPS · 1.2 KM · ~10 MIN (TTC 3)", busRowLabel(bus))
        assertEquals("#3864 · 4 STOPS · 1.2 KM · 3 MIN", busRowLabel(bus.copy(positionMinutes = 4)))
        assertEquals("#3864 · 4 STOPS · 1.2 KM · ~10 MIN", busRowLabel(bus.copy(waitMinutes = null)))
    }

    @Test fun `one stop under km`() {
        assertEquals("#3864 · 1 STOP · 850 M", busRowLabel(ApproachingBus("1:3864", c, 1, 850, null)))
    }
}
