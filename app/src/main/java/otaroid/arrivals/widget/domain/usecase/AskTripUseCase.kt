package otaroid.arrivals.widget.domain.usecase

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.Itinerary
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.TBILISI_ZONE
import otaroid.arrivals.widget.domain.repository.AssistantRepository
import otaroid.arrivals.widget.domain.repository.GeocoderRepository
import otaroid.arrivals.widget.domain.repository.LocationRepository
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.repository.TripPlannerRepository

private const val TRIP_TOKENS = 40

/** A time typed a few minutes ago still means today, not tomorrow. */
private const val PAST_GRACE_MILLIS = 5 * 60_000L

/** Below this share of the typed words, a stop name is not a match. */
private const val MIN_WORD_SCORE = 50

private val CLOCK = Regex("(\\d{1,2}):(\\d{2})")
private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")

/** What the rider typed, as Nano read it. [atMillis] null = now. */
data class TripQuery(val destination: String, val atMillis: Long?, val arriveBy: Boolean)

sealed interface AskedTrip {
    /** [destination] is the place or stop the query matched, by its own name. */
    data class Planned(
        val destination: String,
        val query: TripQuery,
        val itineraries: List<Itinerary>,
    ) : AskedTrip

    /** Nano is not on this phone, still downloading, or busy. */
    data object NotReady : AskedTrip

    data object NotUnderstood : AskedTrip

    data class UnknownPlace(val destination: String) : AskedTrip

    data object NoLocation : AskedTrip

    data object Offline : AskedTrip
}

/**
 * Typed request → itineraries. Nano only *reads* the request — where to, and by when. The
 * destination is matched here against the rider's places, then the stop list, then OSM's
 * Nominatim (bounded to Tbilisi, one request per ask), and every time on screen comes from the
 * TTC planner: nothing the model writes is shown as a time.
 */
class AskTripUseCase(
    private val assistant: AssistantRepository,
    private val placesRepository: PlacesRepository,
    private val stopsRepository: StopsRepository,
    private val geocoder: GeocoderRepository,
    private val locationRepository: LocationRepository,
    private val planner: TripPlannerRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(text: String): AskedTrip {
        val now = timeProvider.nowMillis()
        val places = placesRepository.places.first()
        // Primed with the first field, so the reply starts as one and cannot wander off.
        val reply = assistant.ask(tripPrompt(text, places.map { it.name }), TRIP_TOKENS)
            ?: return AskedTrip.NotReady
        val query = "TO:$reply".asTripQuery(now) ?: return AskedTrip.NotUnderstood
        // The rider's own places first: "home" means theirs, not a stop that happens to say it.
        val (name, to) = places.firstOrNull { it.name.equals(query.destination, ignoreCase = true) }
            ?.let { it.name to it.coordinates }
            ?: stopsRepository.stops().getOrNull().orEmpty().bestMatch(query.destination)
                ?.let { it.name to it.coordinates }
            ?: geocoder.search(query.destination).getOrElse { return AskedTrip.Offline }
                ?.let { it.name to it.coordinates }
            ?: return AskedTrip.UnknownPlace(query.destination)
        val from: Coordinates = locationRepository.currentCoordinates() ?: return AskedTrip.NoLocation
        val itineraries = planner.plan(from, to, query.atMillis ?: now, query.arriveBy)
            .getOrElse { return AskedTrip.Offline }
        return AskedTrip.Planned(name, query, itineraries)
    }
}

/** One worked example is what keeps a small model to the three fields. */
internal fun tripPrompt(text: String, placeNames: List<String>): String = buildString {
    appendLine("Read a Tbilisi bus rider's request and fill in three fields.")
    append("TO: where they want to go. ")
    if (placeNames.isNotEmpty()) {
        append("If they mean one of their saved places (${placeNames.joinToString(", ")}), write its name. Otherwise ")
    }
    appendLine("write the place in English, as on a Tbilisi bus stop sign.")
    appendLine("TIME: the time in 24-hour HH:MM, or NOW if they give none.")
    appendLine("MODE: ARRIVE if they must be there by that time, otherwise DEPART.")
    appendLine()
    appendLine("Request: get me to vake park by 9")
    appendLine("TO: Vake Park")
    appendLine("TIME: 09:00")
    appendLine("MODE: ARRIVE")
    appendLine()
    appendLine("Request: ${text.trim()}")
    append("TO:")
}

/**
 * `TO:` / `TIME:` / `MODE:` lines, first of each — the model may run on into a second made-up
 * request. A time is the next one at or after now (a few minutes' grace); `NOW` or a garbled
 * one is null, and arriving by "now" means nothing, so that reads as leaving now.
 */
internal fun String.asTripQuery(nowMillis: Long, zone: ZoneId = TBILISI_ZONE): TripQuery? {
    val fields = LinkedHashMap<String, String>()
    lineSequence().forEach { line ->
        val parts = line.split(':', limit = 2)
        if (parts.size == 2) fields.putIfAbsent(parts[0].trim().uppercase(), parts[1].trim())
    }
    // The prompt is primed with "TO:" and the model sometimes writes it again; left in, "to" is a
    // word the stop matcher scores, and "TO: Bassiani" matched a stop called "Turn to Okrokana".
    val destination = fields["TO"]?.removePrefix("TO:")?.trim('"', '.', ' ')?.takeIf { it.isNotEmpty() }
        ?: return null
    val atMillis = fields["TIME"]?.let { CLOCK.find(it) }?.let { match ->
        val (hours, minutes) = match.destructured
        runCatching { LocalTime.of(hours.toInt(), minutes.toInt()) }.getOrNull()
    }?.let { nextOccurrence(it, nowMillis, zone) }
    val arriveBy = atMillis != null && fields["MODE"]?.trim('.', ' ').equals("ARRIVE", ignoreCase = true)
    return TripQuery(destination, atMillis, arriveBy)
}

private fun nextOccurrence(time: LocalTime, nowMillis: Long, zone: ZoneId): Long {
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val at = today.atTime(time).atZone(zone).toInstant().toEpochMilli()
    return if (at >= nowMillis - PAST_GRACE_MILLIS) at else today.plusDays(1).atTime(time).atZone(zone).toInstant().toEpochMilli()
}

/**
 * The stop whose name best matches [query]: the same words, else every typed word, else the
 * largest share of them. The shortest name wins a tie — someone who typed "Vake Park" means
 * that stop before "Vake Park Entrance 2". Null when no name shares at least half the words.
 */
internal fun List<Stop>.bestMatch(query: String): Stop? {
    val wanted = query.words()
    if (wanted.isEmpty()) return null
    return map { it to matchScore(it.name.words(), wanted) }
        .filter { it.second >= MIN_WORD_SCORE }
        .maxWithOrNull(compareBy<Pair<Stop, Int>> { it.second }.thenByDescending { it.first.name.length })
        ?.first
}

private fun matchScore(name: List<String>, wanted: List<String>): Int = when {
    name == wanted -> 1_000
    name.containsAll(wanted) -> 500
    else -> wanted.count { it in name } * 100 / wanted.size
}

private fun String.words(): List<String> = lowercase().split(NON_WORD).filter { it.isNotEmpty() }
