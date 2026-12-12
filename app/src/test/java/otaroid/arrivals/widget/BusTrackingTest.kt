package otaroid.arrivals.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import otaroid.arrivals.widget.domain.approachingBuses
import otaroid.arrivals.widget.domain.decodePolyline
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.RoutePattern
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.TrackedRoute
import otaroid.arrivals.widget.domain.model.VehiclePosition

class BusTrackingTest {
    /** Five stops due east, 200 m apart; the rider waits at s3. */
    private val stops = (0..4).map { stop("s$it", east = it * 200.0) }
    private val route = route(RoutePattern("0:01", stops, stops.map { it.coordinates }))

    @Test fun `decodes google polyline at 1e5`() {
        assertEquals(
            listOf(Coordinates(41.61098, 44.90064), Coordinates(41.61091, 44.90091), Coordinates(41.61068, 44.9017)),
            decodePolyline("sc~|F_t`qGLu@l@}C"),
        )
    }

    @Test fun `next stop is ours reads one stop`() {
        val bus = approachingBuses(route, listOf(bus("v1", east = 550.0, next = "s3")), "s3").single()
        assertEquals(1, bus.stopsAway)
        assertTrue(bus.metersAway.toString(), bus.metersAway in 45..55)
    }

    @Test fun `counts stops and metres along route`() {
        val bus = approachingBuses(route, listOf(bus("v1", east = 50.0, next = "s1")), "s3").single()
        assertEquals(3, bus.stopsAway)
        assertTrue(bus.metersAway.toString(), bus.metersAway in 545..555)
    }

    @Test fun `passed bus is discarded`() {
        assertEquals(emptyList<Any>(), approachingBuses(route, listOf(bus("v1", east = 650.0, next = "s4")), "s3"))
    }

    @Test fun `unknown next stop is dropped`() {
        assertEquals(emptyList<Any>(), approachingBuses(route, listOf(bus("v1", east = 50.0, next = "x")), "s3"))
    }

    @Test fun `bus on other pattern is ignored`() {
        val other = bus("v1", east = 50.0, next = "s1").copy(patternSuffix = "1:01")
        assertEquals(emptyList<Any>(), approachingBuses(route, listOf(other), "s3"))
    }

    @Test fun `keeps nearest three`() {
        val buses = listOf(
            bus("far", east = 10.0, next = "s1"),
            bus("near", east = 500.0, next = "s3"),
            bus("mid", east = 250.0, next = "s2"),
            bus("midfar", east = 150.0, next = "s1"),
        )
        assertEquals(listOf("near", "mid", "midfar"), approachingBuses(route, buses, "s3").map { it.vehicleId })
    }

    @Test fun `circular pattern counts to next occurrence`() {
        // Out a → b → c and back to b: the rider's stop b is served twice, 200 m and 600 m in.
        val a = stop("a", east = 0.0)
        val b = stop("b", east = 200.0)
        val c = stop("c", east = 400.0)
        val loop = route(RoutePattern("0:01", listOf(a, b, c, b), listOf(a, b, c, b).map { it.coordinates }))

        val bus = approachingBuses(loop, listOf(bus("v1", east = 350.0, next = "c")), "b").single()

        assertEquals(2, bus.stopsAway)
        assertTrue(bus.metersAway.toString(), bus.metersAway in 245..255)
    }

    @Test fun `drift toward the return pass does not snap the bus ahead`() {
        // Out a → b → c, turn, back d → e along the same street 5 m north; the rider waits at d.
        val a = stop("a", east = 0.0)
        val b = stop("b", east = 200.0)
        val c = stop("c", east = 400.0)
        val d = Stop("d", "d", "d", at(200.0, north = 5.0))
        val e = Stop("e", "e", "e", at(0.0, north = 5.0))
        val outAndBack = route(RoutePattern("0:01", listOf(a, b, c, d, e), listOf(a, b, c, d, e).map { it.coordinates }))
        // Outbound towards b, but GPS puts it nearer the return lane.
        val drifted = VehiclePosition("v1", at(150.0, north = 4.0), "b", "0:01")

        val bus = approachingBuses(outAndBack, listOf(drifted), "d").single()

        assertEquals(3, bus.stopsAway)
        assertTrue(bus.metersAway.toString(), bus.metersAway in 440..460)
    }

    @Test fun `off-route bus still measures forward`() {
        val drifted = bus("v1", east = 300.0, next = "s2", north = 80.0)
        val bus = approachingBuses(route, listOf(drifted), "s3").single()
        assertEquals(2, bus.stopsAway)
        assertTrue(bus.metersAway.toString(), bus.metersAway in 295..305)
    }

    private fun route(vararg patterns: RoutePattern) = TrackedRoute("1:R1", "301", patterns.toList())

    private fun bus(id: String, east: Double, next: String, north: Double = 0.0) =
        VehiclePosition(id, at(east, north), next, "0:01")

    private fun stop(id: String, east: Double) = Stop(id, id, id, at(east))

    private companion object {
        val Origin = Coordinates(41.7151, 44.8271)
        const val METERS_PER_DEGREE_LAT = 111_195.0
        val METERS_PER_DEGREE_LON = METERS_PER_DEGREE_LAT * Math.cos(Math.toRadians(Origin.latitude))

        fun at(east: Double, north: Double = 0.0) = Coordinates(
            Origin.latitude + north / METERS_PER_DEGREE_LAT,
            Origin.longitude + east / METERS_PER_DEGREE_LON,
        )
    }
}
