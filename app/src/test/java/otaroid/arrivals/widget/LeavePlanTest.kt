package otaroid.arrivals.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import otaroid.arrivals.widget.domain.estimatedWalkSeconds
import otaroid.arrivals.widget.domain.isUsableWalk
import otaroid.arrivals.widget.domain.leavePlan
import otaroid.arrivals.widget.domain.placeAt
import otaroid.arrivals.widget.domain.plusWalk
import otaroid.arrivals.widget.domain.walkSeconds
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Place

class LeavePlanTest {

    private fun bus(route: String, minutes: Int?) = Arrival(route, "", true, minutes)

    @Test
    fun `targets first bus the walk can make and keeps the one after`() {
        // 5 min walk + 1 min margin = 6 min needed: the 3 min bus is gone, the 8 min one is it.
        val plan = leavePlan(listOf(bus("12", 8), bus("3", 3), bus("12", 20)), walkSeconds = 300)!!
        assertEquals(8, plan.target.waitMinutes)
        assertEquals(120, plan.leaveInSeconds)
        assertEquals(20, plan.next?.waitMinutes)
    }

    @Test
    fun `bus due exactly when needed means leave now`() {
        val plan = leavePlan(listOf(bus("12", 6)), walkSeconds = 300)!!
        assertEquals(0, plan.leaveInSeconds)
        assertNull(plan.next)
    }

    @Test
    fun `nothing reachable or no known times gives no plan`() {
        assertNull(leavePlan(listOf(bus("12", 2), bus("3", null)), walkSeconds = 300))
        assertNull(leavePlan(emptyList(), walkSeconds = 0))
    }

    @Test
    fun `median of timings replaces the estimate`() {
        assertEquals(400, walkSeconds(emptyList(), estimate = 400))
        assertEquals(300, walkSeconds(listOf(300, 900, 290), estimate = 400))
        assertEquals(295, walkSeconds(listOf(300, 290), estimate = 400))
    }

    @Test
    fun `only the last ten walks are kept`() {
        val kept = (1..10).toList().plusWalk(99)
        assertEquals(10, kept.size)
        assertEquals(2, kept.first())
        assertEquals(99, kept.last())
    }

    @Test
    fun `mis-taps and forgotten stopwatches are discarded`() {
        assertFalse(isUsableWalk(29))
        assertTrue(isUsableWalk(30))
        assertTrue(isUsableWalk(1800))
        assertFalse(isUsableWalk(1801))
    }

    @Test
    fun `estimate is detoured straight line at walking pace`() {
        // ~1 km north: 1000 m * 1.3 / 1.3 m/s ≈ 1000 s.
        val from = Coordinates(41.7000, 44.8000)
        val to = Coordinates(41.7090, 44.8000)
        assertEquals(1000.0, estimatedWalkSeconds(from, to).toDouble(), 10.0)
    }

    @Test
    fun `rider is at the nearest place within range`() {
        val home = Place("h", "HOME", Coordinates(41.7000, 44.8000))
        val work = Place("w", "WORK", Coordinates(41.7200, 44.8000))
        assertEquals(home, listOf(work, home).placeAt(Coordinates(41.7005, 44.8000)))
        assertNull(listOf(work, home).placeAt(Coordinates(41.7100, 44.8000)))
    }
}
