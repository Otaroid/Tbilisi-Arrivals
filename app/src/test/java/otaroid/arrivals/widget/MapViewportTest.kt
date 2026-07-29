package otaroid.arrivals.widget

import org.junit.Assert.assertEquals
import org.junit.Test
import otaroid.arrivals.widget.domain.inside
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.MapBounds
import otaroid.arrivals.widget.domain.model.Stop

/**
 * Which stops become pins. The map holds the whole network and picks a screenful out of it,
 * so this is the rule that decides what a pan draws.
 */
class MapViewportTest {

    /** A box around Liberty Square, roughly a kilometre on a side. */
    private val bounds = MapBounds(south = 41.688, west = 44.796, north = 41.700, east = 44.808)

    @Test
    fun `a stop outside the box is not a pin`() {
        val visible = listOf(inBox("center", bounds.center), outside("vake")).inside(bounds, LIMIT)

        assertEquals(listOf("center"), visible.stops.map { it.id })
        assertEquals(0, visible.hiddenCount)
    }

    @Test
    fun `under the cap nothing is dropped and nothing is counted as hidden`() {
        val stops = (1..LIMIT).map { inBox("stop$it", bounds.center.nudged(it)) }

        val visible = stops.inside(bounds, LIMIT)

        assertEquals(LIMIT, visible.stops.size)
        assertEquals(0, visible.hiddenCount)
    }

    /**
     * Over the cap the map keeps the stops nearest the middle of the view, so zooming out
     * thins the edges rather than the middle — and owns up to what it left off.
     */
    @Test
    fun `over the cap the nearest to the middle of the view are kept`() {
        val stops = (1..LIMIT + 3).map { inBox("stop$it", bounds.center.nudged(it)) }

        val visible = stops.inside(bounds, LIMIT)

        assertEquals((1..LIMIT).map { "stop$it" }, visible.stops.map { it.id })
        assertEquals(3, visible.hiddenCount)
    }

    /** The far stop is nowhere near the box, so the cap has nothing to do with it. */
    @Test
    fun `the box is applied before the cap`() {
        val stops = listOf(outside("vake")) + (1..LIMIT).map { inBox("stop$it", bounds.center.nudged(it)) }

        val visible = stops.inside(bounds, LIMIT)

        assertEquals(LIMIT, visible.stops.size)
        assertEquals(0, visible.hiddenCount)
        assertEquals(emptyList<String>(), visible.stops.map { it.id }.filter { it == "vake" })
    }

    private fun inBox(id: String, at: Coordinates) = stop(id, at)

    /** Vake, kilometres west of the box. */
    private fun outside(id: String) =
        stop(id, Coordinates(latitude = 41.7093, longitude = 44.7527))

    private fun stop(id: String, at: Coordinates) =
        Stop(id = id, code = null, name = id, coordinates = at)

    /** [step] rungs north of the middle, each well inside the box and each further out. */
    private fun Coordinates.nudged(step: Int) =
        copy(latitude = latitude + step * 0.0001)

    private companion object {
        /** Small enough to write the expectations out; the app's own cap is far higher. */
        const val LIMIT = 4
    }
}
