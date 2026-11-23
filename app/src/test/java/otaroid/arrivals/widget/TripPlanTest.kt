package otaroid.arrivals.widget

import java.time.DayOfWeek
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import otaroid.arrivals.widget.domain.bestPlan
import otaroid.arrivals.widget.domain.fenceWalkSeconds
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Itinerary
import otaroid.arrivals.widget.domain.model.Leg
import otaroid.arrivals.widget.domain.model.TBILISI_ZONE
import otaroid.arrivals.widget.domain.model.Trip
import otaroid.arrivals.widget.domain.model.windowAtOrAfter
import otaroid.arrivals.widget.ui.settings.parseMinute

class TripPlanTest {

    private val minute = 60_000L
    private val now = 1_000_000_000_000L

    /** Walk [walkMin] minutes, ride from minute [boardAt] to [arriveAt] (minutes from now). */
    private fun itinerary(walkMin: Int, boardAt: Int, arriveAt: Int, route: String = "306") = Itinerary(
        startMillis = now + (boardAt - walkMin) * minute,
        endMillis = now + arriveAt * minute,
        legs = listOf(
            Leg("WALK", null, "Origin", Coordinates(0.0, 0.0), now + (boardAt - walkMin) * minute, now + boardAt * minute, false),
            Leg("BUS", route, "Stop", Coordinates(0.0, 0.0), now + boardAt * minute, now + arriveAt * minute, true),
        ),
    )

    @Test
    fun `earliest arrival wins, leave time uses the rider's walk and margin`() {
        val slow = itinerary(walkMin = 3, boardAt = 10, arriveAt = 40, route = "slow")
        val fast = itinerary(walkMin = 3, boardAt = 12, arriveAt = 30, route = "fast")
        val plan = listOf(slow, fast).bestPlan(now) { 5 * 60 }!!
        assertEquals("fast", plan.boarding?.routeName)
        // board at +12, walk 5, margin 1 → leave at +6
        assertEquals(now + 6 * minute, plan.leaveAtMillis)
    }

    @Test
    fun `planner walk is used when the rider has none, and missed ones drop out`() {
        val missed = itinerary(walkMin = 3, boardAt = 2, arriveAt = 20)
        val next = itinerary(walkMin = 3, boardAt = 15, arriveAt = 35)
        val plan = listOf(missed, next).bestPlan(now) { null }!!
        assertEquals(now + 35 * minute, plan.itinerary.endMillis)
        assertEquals(now + 11 * minute, plan.leaveAtMillis)
        assertNull(listOf(missed).bestPlan(now) { null })
    }

    @Test
    fun `a plan seconds past its leave time is still the one to take`() {
        // walk 5 + margin 1 → leave at exactly now - 30 s
        val justNow = itinerary(walkMin = 3, boardAt = 6, arriveAt = 20)
        val plan = listOf(justNow).bestPlan(now + 30_000L) { 5 * 60 }
        assertEquals(now, plan?.leaveAtMillis)
    }

    @Test
    fun `same arrival prefers leaving later`() {
        val early = itinerary(walkMin = 3, boardAt = 10, arriveAt = 30, route = "early")
        val late = itinerary(walkMin = 3, boardAt = 14, arriveAt = 30, route = "late")
        assertEquals("late", listOf(early, late).bestPlan(now) { null }?.boarding?.routeName)
    }

    @Test
    fun `fence timing adds the walk across both radii`() {
        // 4 min between fences + (150 + 60) m at 1.3 m/s ≈ 162 s
        assertEquals(240 + 162, fenceWalkSeconds(4 * minute, 150.0, 60.0))
    }

    @Test
    fun `window is today's when it has not ended, else the next matching day`() {
        val trip = Trip("t", "h", "w", setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY), 8 * 60, 9 * 60)
        // Monday 2026-11-23 07:00 Tbilisi
        val monday7 = ZonedDateTime.of(2026, 11, 23, 7, 0, 0, 0, TBILISI_ZONE).toInstant().toEpochMilli()
        val today = trip.windowAtOrAfter(monday7)!!
        assertEquals(monday7 + 60 * minute, today.startMillis)
        // Monday 10:00 → Wednesday 08:00
        val next = trip.windowAtOrAfter(monday7 + 3 * 60 * minute)!!
        assertEquals(monday7 + (2 * 24 * 60 + 60) * minute, next.startMillis)
        assertNull(trip.copy(days = emptySet()).windowAtOrAfter(monday7))
    }

    @Test
    fun `times parse as HH colon MM`() {
        assertEquals(8 * 60 + 5, parseMinute("08:05"))
        assertNull(parseMinute("8.05"))
        assertNull(parseMinute("24:00"))
    }
}
