package otaroid.arrivals.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.RouteOption
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.forRoutes
import otaroid.arrivals.widget.domain.model.routeOptions
import otaroid.arrivals.widget.ui.main.RoutePickerUi

class RouteFilterTest {

    private val arrivals = listOf(
        arrival("306", 2, "VAZISUBANI"),
        arrival("37", 4, "DIDUBE"),
        arrival("306", 11, "STATION SQUARE"),
        arrival("3", 15, ""),
    )

    @Test
    fun `empty filter keeps every route`() {
        assertEquals(arrivals, arrivals.forRoutes(emptySet()))
    }

    @Test
    fun `filter keeps only the picked routes`() {
        val kept = arrivals.forRoutes(setOf("306"))

        assertEquals(listOf(2, 11), kept.map { it.waitMinutes })
    }

    @Test
    fun `route options are distinct and ordered numerically`() {
        assertEquals(listOf("3", "37", "306"), arrivals.routeOptions().map { it.routeName })
    }

    @Test
    fun `a route lists every destination it was seen heading to`() {
        val options = arrivals.routeOptions().associateBy { it.routeName }

        assertEquals(listOf("VAZISUBANI", "STATION SQUARE"), options.getValue("306").destinations)
        assertEquals(listOf("DIDUBE"), options.getValue("37").destinations)
    }

    @Test
    fun `a blank headsign is not offered as a destination`() {
        assertEquals(emptyList<String>(), arrivals.routeOptions().first().destinations)
    }

    @Test
    fun `keeping every route stores no filter`() {
        val picker = picker(routes = listOf("3", "37"), selected = setOf("3", "37"))

        assertEquals(emptySet<String>(), picker.appliedFilter())
        assertTrue(picker.canApply)
    }

    @Test
    fun `dropping a route stores the remaining ones`() {
        val picker = picker(routes = listOf("3", "37"), selected = setOf("37"))

        assertEquals(setOf("37"), picker.appliedFilter())
    }

    @Test
    fun `dropping every route cannot be applied`() {
        val picker = picker(routes = listOf("3", "37"), selected = emptySet())

        assertFalse(picker.canApply)
    }

    @Test
    fun `a stop with no route data is added unfiltered`() {
        val picker = picker(routes = emptyList(), selected = emptySet())

        assertTrue(picker.canApply)
        assertEquals(emptySet<String>(), picker.appliedFilter())
    }

    private fun picker(routes: List<String>, selected: Set<String>) = RoutePickerUi(
        stop = Stop("1", code = "1", name = "Liberty Square", coordinates = Coordinates(0.0, 0.0)),
        routes = routes.map { RouteOption(it, listOf("SOMEWHERE")) },
        selected = selected,
        isLoadingRoutes = false,
    )

    private fun arrival(routeName: String, waitMinutes: Int, headsign: String) = Arrival(
        routeName = routeName,
        headsign = headsign,
        isRealtime = true,
        waitMinutes = waitMinutes,
    )
}
