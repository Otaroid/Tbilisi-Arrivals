package otaroid.arrivals.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import otaroid.arrivals.widget.domain.LEAVE_MARGIN_SECONDS
import otaroid.arrivals.widget.domain.byRoute
import otaroid.arrivals.widget.domain.leavePlan
import otaroid.arrivals.widget.domain.learnedMargin
import otaroid.arrivals.widget.domain.marginSeconds
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.settledMinutes
import otaroid.arrivals.widget.domain.overall
import otaroid.arrivals.widget.domain.routeAt
import otaroid.arrivals.widget.domain.trimmed
import otaroid.arrivals.widget.ui.format.detailLabel
import otaroid.arrivals.widget.ui.format.planLabel
import otaroid.arrivals.widget.ui.format.scoreLabel

class AccuracyTest {
    private fun bus(wait: Int, position: Int? = null, live: Boolean = true) =
        Arrival("301", "", live, wait, position)

    @Test fun `position wins only when it is more than two minutes away`() {
        assertEquals(3, settledMinutes(3, 5))
        assertEquals(10, settledMinutes(3, 10))
        assertEquals(2, settledMinutes(9, 2))
        assertEquals(3, settledMinutes(3, null))
        assertEquals(6, settledMinutes(null, 6))
    }

    @Test fun `leave time follows the position, and both times show`() {
        val disputed = bus(3, position = 10)
        val plan = leavePlan(listOf(disputed), walkSeconds = 300)!!
        assertEquals(4 * 60, plan.leaveInSeconds)
        assertEquals("~10 MIN (TTC 3)", disputed.planLabel())
        assertEquals("3 MIN", bus(3, position = 4).planLabel())
    }

    @Test fun `margin lets one bus in ten go`() {
        // One came a minute early, nine on the dot: the early one is the one given up.
        assertEquals(30, learnedMargin(listOf(-60) + List(9) { 0 }))
        assertEquals(90, learnedMargin(listOf(-120, -60) + List(8) { 0 }))
    }

    @Test fun `a route that always runs late lets the rider leave later, within reason`() {
        assertEquals(-90, learnedMargin(List(12) { 120 }))
        assertEquals(-180, learnedMargin(List(12) { 900 }))
        assertEquals(300, learnedMargin(List(12) { -900 }))
    }

    @Test fun `nine arrivals are not enough to learn from`() {
        assertNull(learnedMargin(List(9) { 0 }))
        val nine = List(9) { record(late = 0) }.routeAt("s4", "301")
        assertEquals(LEAVE_MARGIN_SECONDS, marginSeconds(bus(5), nine))
        assertEquals("LEARNING 9/10", nine!!.scoreLabel())
    }

    @Test fun `margin comes from whichever time the bus is planned by`() {
        val route = List(10) { record(late = 120, positionLate = 0) }.routeAt("s4", "301")
        assertEquals(-90, marginSeconds(bus(5), route))
        assertEquals(30, marginSeconds(bus(3, position = 10), route))
        assertEquals(LEAVE_MARGIN_SECONDS, marginSeconds(bus(5, live = false), route))
    }

    @Test fun `ghosts pull the score down and are counted`() {
        val records = List(10) { record(late = 130, readings = 10, onTime = 8) } +
            List(2) { record(late = null, arrived = false, readings = 10, onTime = 0) }
        val route = records.byRoute().single()
        assertEquals("67%", route.scoreLabel())
        assertEquals("USUALLY 2 MIN LATE · 2 OF 12 NEVER CAME", route.detailLabel())
    }

    @Test fun `overall weighs every prediction the same`() {
        val records = List(10) { record(late = 0, readings = 10, onTime = 10) } +
            List(10) { record(late = 0, route = "12", readings = 30, onTime = 15) }
        assertEquals("63%", records.byRoute().overall().scoreLabel())
    }

    @Test fun `only the latest buses are kept, and pace-only ones never crowd out scored ones`() {
        val scored = List(40) { record(late = it, at = it.toLong()) }
        val paceOnly = List(40) { record(late = null, readings = 0, pace = 300, at = 100L + it) }
        val kept = (scored + paceOnly).trimmed()
        assertEquals((10..39).toList(), kept.mapNotNull { it.lateSeconds })
        assertEquals(10, kept.count { it.readings == 0 })
    }
}
