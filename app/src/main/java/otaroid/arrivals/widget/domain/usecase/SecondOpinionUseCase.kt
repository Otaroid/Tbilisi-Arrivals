package otaroid.arrivals.widget.domain.usecase

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.repository.AssistantRepository

/** Fewer than this is a point, not a trend — nothing for the model to read. */
private const val MIN_READINGS = 3
private const val OPINION_TOKENS = 8
private const val MINUTE_MILLIS = 60_000L

/**
 * How far a guess may land from the gateway's own time and still be shown. Later is the point
 * — a prediction that stalls is a bus running behind — so the window leans that way.
 */
private const val EARLIEST_OFFSET_MILLIS = -2 * MINUTE_MILLIS
private const val LATEST_OFFSET_MILLIS = 15 * MINUTE_MILLIS

private val CLOCK = Regex("(\\d{1,2}):(\\d{2})")
private val SECONDS_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

/** One poll's word on a bus: due [minutes] after [atMillis]. */
data class Reading(val atMillis: Long, val minutes: Int)

/**
 * Gemini Nano's guess at when a bus really turns up, from how its live prediction has moved
 * across polls. Shown beside the gateway's time, never instead of it, and only when it lands
 * near it.
 */
class SecondOpinionUseCase(
    private val assistant: AssistantRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    /** Epoch millis of the guessed arrival, or null when there is no usable guess. */
    suspend operator fun invoke(bus: Arrival, readings: List<Reading>, nowMillis: Long): Long? {
        // A timetable time does not move between polls, so there is no trend to read.
        if (readings.size < MIN_READINGS || !bus.isRealtime) return null
        val reply = assistant.ask(opinionPrompt(bus, readings, zone), OPINION_TOKENS) ?: return null
        val last = readings.last()
        return reply.asClockNear(last.atMillis + last.minutes * MINUTE_MILLIS, nowMillis, zone)
    }
}

internal fun opinionPrompt(bus: Arrival, readings: List<Reading>, zone: ZoneId): String = buildString {
    appendLine("A Tbilisi bus app tracks bus ${bus.routeName} to ${bus.headsign}.")
    appendLine("Its live arrival prediction, read at each clock time:")
    readings.forEach {
        appendLine("${SECONDS_FORMAT.format(Instant.ofEpochMilli(it.atMillis).atZone(zone))} -> ${it.minutes} min")
    }
    appendLine("A prediction that stalls or creeps later means the bus is running behind.")
    append("At what clock time will the bus most likely arrive? Reply with only the time as HH:MM.")
}

/**
 * The first `HH:MM` in the reply, on whichever day puts it nearest [nowMillis] — or null when
 * there is none, it has already passed, or it lands outside the window around
 * [gatewayEtaMillis].
 */
internal fun String.asClockNear(gatewayEtaMillis: Long, nowMillis: Long, zone: ZoneId): Long? {
    val (hours, minutes) = CLOCK.find(this)?.destructured ?: return null
    val time = runCatching { LocalTime.of(hours.toInt(), minutes.toInt()) }.getOrNull() ?: return null
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val guess = (-1L..1L)
        .map { today.plusDays(it).atTime(time).atZone(zone).toInstant().toEpochMilli() }
        .minBy { abs(it - nowMillis) }
    val window = (gatewayEtaMillis + EARLIEST_OFFSET_MILLIS)..(gatewayEtaMillis + LATEST_OFFSET_MILLIS)
    return guess.takeIf { it in window && it >= nowMillis - MINUTE_MILLIS }
}
