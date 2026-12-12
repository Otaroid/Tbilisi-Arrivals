package otaroid.arrivals.widget

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.repository.AssistantRepository
import otaroid.arrivals.widget.domain.usecase.Reading
import otaroid.arrivals.widget.domain.usecase.SecondOpinionUseCase
import otaroid.arrivals.widget.domain.usecase.SummarizeBoardUseCase
import otaroid.arrivals.widget.domain.usecase.asBoardLine
import otaroid.arrivals.widget.domain.usecase.asClockNear
import otaroid.arrivals.widget.domain.usecase.asTripQuery
import otaroid.arrivals.widget.domain.usecase.bestMatch
import otaroid.arrivals.widget.session.recorded

/** Gemini Nano's replies are untrusted text: these are the checks between them and the board. */
class AssistantRepliesTest {

    private val zone = ZoneId.of("Asia/Tbilisi")
    private val day = LocalDate.of(2026, 11, 23)

    private fun at(hours: Int, minutes: Int, plusDays: Long = 0) =
        day.plusDays(plusDays).atTime(LocalTime.of(hours, minutes)).atZone(zone).toInstant().toEpochMilli()

    // Trip requests

    @Test
    fun `a request with a deadline arrives by that time today`() {
        val query = "TO: Vake Park\nTIME: 09:00\nMODE: ARRIVE".asTripQuery(at(8, 0), zone)!!
        assertEquals("Vake Park", query.destination)
        assertEquals(at(9, 0), query.atMillis)
        assertTrue(query.arriveBy)
    }

    @Test
    fun `a time already gone means tomorrow`() {
        val query = "TO: Vake Park\nTIME: 09:00\nMODE: DEPART".asTripQuery(at(10, 0), zone)!!
        assertEquals(at(9, 0, plusDays = 1), query.atMillis)
        assertFalse(query.arriveBy)
    }

    @Test
    fun `a field label the model repeats is not part of the destination`() {
        // The prompt is primed with "TO:", and Nano sometimes writes it again.
        val query = "TO: TO: Bassiani\nTIME: NOW\nMODE: DEPART".asTripQuery(at(10, 0), zone)!!
        assertEquals("Bassiani", query.destination)
    }

    @Test
    fun `now leaves now, whatever the mode says`() {
        val query = "TO: Home\nTIME: NOW\nMODE: ARRIVE".asTripQuery(at(8, 0), zone)!!
        assertNull(query.atMillis)
        assertFalse(query.arriveBy)
    }

    @Test
    fun `a reply that runs on into a made-up request keeps the first answer`() {
        val reply = "TO: Vake Park\nTIME: NOW\nMODE: DEPART\n\nRequest: airport at 5\nTO: Airport\nTIME: 05:00"
        val query = reply.asTripQuery(at(8, 0), zone)!!
        assertEquals("Vake Park", query.destination)
        assertNull(query.atMillis)
    }

    @Test
    fun `a reply without a destination is not understood`() {
        assertNull("I am not sure what you mean.".asTripQuery(at(8, 0), zone))
        assertNull("TO:   \nTIME: 09:00".asTripQuery(at(8, 0), zone))
    }

    // Stop names

    private fun stop(name: String) = Stop(name, null, name, Coordinates(41.7, 44.8))

    private val stops = listOf(stop("Vake Park Entrance 2"), stop("Vake Park"), stop("Freedom Square"))

    @Test
    fun `the exact name wins over a longer one containing it`() {
        assertEquals("Vake Park", stops.bestMatch("vake park")?.name)
        assertEquals("Vake Park Entrance 2", stops.bestMatch("Vake Park entrance")?.name)
    }

    @Test
    fun `half the words is a match, fewer is not`() {
        assertEquals("Freedom Square", stops.bestMatch("Freedom Sq.")?.name)
        assertNull(stops.bestMatch("Airport"))
        assertNull(stops.bestMatch("   "))
    }

    // Board line

    private val boardNumbers = setOf("306", "4", "37", "11")

    @Test
    fun `a line using only the board's numbers is kept, board-shaped`() {
        assertEquals("TAKE 306 IN 4 MIN", "Take 306 in 4 min\nThen 37.".asBoardLine(boardNumbers))
        assertEquals("CATCH 37", "Line: \"Catch 37\"".asBoardLine(boardNumbers))
    }

    @Test
    fun `a line with an invented number is dropped`() {
        assertNull("Take 306 in 7 min".asBoardLine(boardNumbers))
        assertNull("Bus 99 is close".asBoardLine(boardNumbers))
    }

    @Test
    fun `a long line is cut at a word`() {
        val line = "Walk over to the square and take bus 306 there because it is the soonest one".asBoardLine(boardNumbers)!!
        assertTrue(line.length <= 65)
        assertTrue(line.endsWith("…"))
    }

    @Test
    fun `summary is not asked for, and not shown, without usable arrivals`() = runTest {
        val assistant = FakeAssistant("Take 306 in 4 min")
        val summarize = SummarizeBoardUseCase(assistant)
        assertNull(summarize(mapOf("Freedom Square" to listOf(bus("306", null)))))
        assertEquals(0, assistant.asked)
        assertEquals("TAKE 306 IN 4 MIN", summarize(mapOf("Freedom Square" to listOf(bus("306", 4)))))
    }

    // Second opinion

    @Test
    fun `a guess near the gateway's time is kept`() {
        assertEquals(at(12, 37), "It will likely arrive at 12:37.".asClockNear(at(12, 34), at(12, 30), zone))
    }

    @Test
    fun `a guess far from the gateway's time, or already past, is dropped`() {
        assertNull("13:30".asClockNear(at(12, 34), at(12, 30), zone))
        assertNull("12:20".asClockNear(at(12, 34), at(12, 30), zone))
        assertNull("soon".asClockNear(at(12, 34), at(12, 30), zone))
        assertNull("25:99".asClockNear(at(12, 34), at(12, 30), zone))
    }

    @Test
    fun `a guess just past midnight lands on the next day`() {
        assertEquals(at(0, 5, plusDays = 1), "00:05".asClockNear(at(0, 2, plusDays = 1), at(23, 58), zone))
    }

    @Test
    fun `no second opinion from fewer than three readings, or a timetable bus`() = runTest {
        val assistant = FakeAssistant("12:37")
        val opinion = SecondOpinionUseCase(assistant, zone)
        val two = listOf(Reading(at(12, 29), 5), Reading(at(12, 30), 4))
        assertNull(opinion(bus("306", 4), two, at(12, 30)))
        assertNull(opinion(bus("306", 4, realtime = false), two + Reading(at(12, 31), 3), at(12, 31)))
        assertEquals(0, assistant.asked)
        assertEquals(at(12, 37), opinion(bus("306", 3), two + Reading(at(12, 31), 3), at(12, 31)))
    }

    // Session trail

    @Test
    fun `a trail grows per route, restarts when the next bus takes over, and stays short`() {
        var trail = emptyMap<String, List<Reading>>()
        listOf(3, 3, 2, 1, 0, 1).forEachIndexed { i, minutes ->
            trail = trail.recorded(ArrivalsState.Ready(listOf(bus("306", minutes), bus("306", minutes + 12))), i * 30_000L)
        }
        assertEquals(listOf(3, 2, 1, 0, 1), trail.values.single().map { it.minutes })

        trail = trail.recorded(ArrivalsState.Ready(listOf(bus("306", 12))), 200_000L)
        assertEquals(listOf(12), trail.values.single().map { it.minutes })

        assertEquals(trail, trail.recorded(ArrivalsState.Unavailable, 230_000L))

        val bothWays = listOf(bus("306", 3), bus("306", 9).copy(headsign = "Center"))
        assertEquals(2, emptyMap<String, List<Reading>>().recorded(ArrivalsState.Ready(bothWays), 0L).size)
    }

    private fun bus(route: String, minutes: Int?, realtime: Boolean = true) =
        Arrival(routeName = route, headsign = "Airport", isRealtime = realtime, waitMinutes = minutes)

    private class FakeAssistant(private val reply: String) : AssistantRepository {
        var asked = 0
            private set

        override suspend fun isSupported() = true

        override suspend fun ask(prompt: String, maxOutputTokens: Int): String {
            asked++
            return reply
        }
    }
}
