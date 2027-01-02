package otaroid.arrivals.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import otaroid.arrivals.widget.domain.FinishedRun
import otaroid.arrivals.widget.domain.RunLog
import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.polled
import otaroid.arrivals.widget.domain.positionMinutes
import otaroid.arrivals.widget.domain.toRecord

class BusRunsTest {
    private val second = 1_000L
    private val minute = 60 * second

    private var log = RunLog()
    private val finished = mutableListOf<FinishedRun>()

    private fun poll(at: Long, vararg buses: ApproachingBus, passed: Set<String> = emptySet()) {
        val (next, done) = log.polled(buses.toList(), passed, at)
        log = next
        finished += done
    }

    private fun bus(meters: Int, stops: Int, wait: Int?, id: String = "v1") =
        ApproachingBus(id, Coordinates(0.0, 0.0), stops, meters, wait)

    private fun FinishedRun.record() = toRecord("s", "STOP", "306")

    @Test fun `a bus that slips from 3 to 10 minutes is one late bus, not two`() {
        // Says 3 min while it is ten away, then owns up; the bus keeps one id throughout.
        for (i in 0..3) poll(i * 30 * second, bus(3_000 - i * 150, 8, 3))
        for (i in 4..19) poll(i * 30 * second, bus(3_000 - i * 150, 8 - i / 3, 10 - i / 2))
        poll(20 * 30 * second, passed = setOf("v1"))

        val run = finished.single()
        assertTrue(run.arrived)
        assertEquals(19 * 30 * second + 15 * second, run.atMillis)
        val record = run.record()!!
        // The four at "3 MIN" were wrong by five to seven minutes.
        assertEquals(4, record.readings - record.onTime)
    }

    @Test fun `arrival is halfway between the last two polls`() {
        poll(0, bus(400, 1, 3))
        poll(30 * second, bus(100, 1, 1))
        poll(60 * second, passed = setOf("v1"))
        assertEquals(45 * second, finished.single().atMillis)
    }

    @Test fun `only predictions 3 to 15 minutes ahead are scored`() {
        listOf(20, 16, 15, 3, 2, 0).forEachIndexed { i, wait -> poll(i * 30 * second, bus(900 - i * 10, 3, wait)) }
        assertEquals(listOf(15, 3), log.runs.single().predictions.map { it.minutes })
    }

    @Test fun `polling twice as fast does not count double`() {
        for (i in 0..8) poll(i * 15 * second, bus(900, 3, 5))
        assertEquals(5, log.runs.single().predictions.size)
    }

    @Test fun `a bus gone from the road for three minutes never came`() {
        poll(0, bus(2_000, 5, 6))
        for (i in 1..5) poll(i * 30 * second)
        assertTrue(finished.isEmpty())
        poll(6 * 30 * second)
        val record = finished.single().record()!!
        assertFalse(record.arrived)
        assertEquals(1, record.readings)
        assertEquals(0, record.onTime)
        assertNull(record.lateSeconds)
    }

    @Test fun `a short dropout is not a ghost`() {
        poll(0, bus(2_000, 5, 6))
        poll(30 * second)
        poll(60 * second)
        poll(90 * second, bus(1_500, 4, 5))
        assertTrue(finished.isEmpty())
        assertEquals(1, log.runs.size)
        assertEquals(2_000, log.runs.single().firstMeters)
    }

    @Test fun `what happened while nobody was polling is not guessed at`() {
        poll(0, bus(2_000, 5, 6), bus(300, 1, 1, id = "v2"))
        poll(10 * minute, passed = setOf("v2"))
        assertTrue(finished.isEmpty())
        assertTrue(log.runs.isEmpty())
    }

    @Test fun `vanishing at the stop is arriving, a little way off is unclear`() {
        poll(0, bus(200, 1, 3, id = "near"), bus(500, 1, 4, id = "off"))
        poll(30 * second)
        assertEquals("near", finished.single().run.vehicleId)
        assertTrue(log.runs.isEmpty())
    }

    @Test fun `a bus starting its next lap has arrived and is a new run`() {
        poll(0, bus(100, 1, 3))
        poll(30 * second, bus(9_000, 25, 30))
        assertTrue(finished.single().arrived)
        assertEquals(9_000, log.runs.single().firstMeters)
    }

    @Test fun `standing at the terminus does not count towards pace`() {
        for (i in 0..19) poll(i * 30 * second, bus(3_000, 8, null)) // ten minutes parked
        for (i in 1..19) poll((19 + i) * 30 * second, bus(3_000 - i * 150, 8 - i / 3, null))
        poll(39 * 30 * second, passed = setOf("v1"))
        // 3000 m in just under ten minutes of driving, not twenty.
        assertEquals(307, finished.single().record()!!.metersPerMinute)
    }

    @Test fun `position time uses the route's pace, then the bus's own`() {
        for (i in 0..8) poll(i * 30 * second, bus(3_000 - i * 100, 8, 3))
        val run = log.runs.single()
        assertEquals(7, run.positionMinutes(routePace = 300, gatewayMinutes = 3))
        assertEquals(11, run.positionMinutes(routePace = null, gatewayMinutes = 3)) // 200 m a minute
    }

    @Test fun `a parked bus is never called sooner than the gateway says`() {
        poll(0, bus(3_000, 8, 20))
        val run = log.runs.single()
        assertNull(run.positionMinutes(routePace = 300, gatewayMinutes = 20))
        assertNull(run.positionMinutes(routePace = 300, gatewayMinutes = null))
        assertEquals(10, run.positionMinutes(routePace = 300, gatewayMinutes = 3))
    }
}
