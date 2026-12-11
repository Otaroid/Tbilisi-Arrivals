package otaroid.arrivals.widget.domain.usecase

import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.repository.AssistantRepository

/** A board line is ~15 tokens; the rest is room for the model to stop on its own. */
private const val SUMMARY_TOKENS = 40
private const val MAX_SUMMARY_CHARS = 64
private const val MAX_STOPS = 5
private const val MAX_BUSES_PER_STOP = 3

private val DIGITS = Regex("\\d+")
private val LEADING_LABEL = Regex("^line:\\s*", RegexOption.IGNORE_CASE)

/**
 * One line over the favorites board, in words: which bus to go for, and from where. Gemini
 * Nano writes it from the arrivals already on screen, and it is dropped unless every number in
 * it is one the board shows — an invented route or time is worse than no line at all.
 */
class SummarizeBoardUseCase(private val assistant: AssistantRepository) {
    /** [boards] maps each stop's name to its arrivals. Null when there is nothing to say. */
    suspend operator fun invoke(boards: Map<String, List<Arrival>>): String? {
        val timed = boards
            .mapValues { (_, arrivals) -> arrivals.filter { it.waitMinutes != null }.take(MAX_BUSES_PER_STOP) }
            .filterValues { it.isNotEmpty() }
            .toList()
            .take(MAX_STOPS)
        if (timed.isEmpty()) return null
        val reply = assistant.ask(summaryPrompt(timed), SUMMARY_TOKENS) ?: return null
        return reply.asBoardLine(numbersIn(timed))
    }
}

internal fun summaryPrompt(boards: List<Pair<String, List<Arrival>>>): String = buildString {
    appendLine("You write the one status line on a Tbilisi bus arrivals board.")
    appendLine("Buses due now:")
    boards.forEach { (stop, arrivals) ->
        appendLine(
            "$stop: " + arrivals.joinToString("; ") {
                "bus ${it.routeName} to ${it.headsign} in ${it.waitMinutes} min" +
                    if (it.isRealtime) "" else " (timetable only)"
            },
        )
    }
    appendLine("Write one line of at most 60 characters telling the rider which bus to catch first and from which stop.")
    appendLine("Use only the buses, stops and minutes listed above. No quotes, no emoji.")
    append("Line:")
}

/** Every number the board shows: route names, minutes, and any digits in stop or destination names. */
internal fun numbersIn(boards: List<Pair<String, List<Arrival>>>): Set<String> =
    boards.flatMap { (stop, arrivals) ->
        listOf(stop) + arrivals.flatMap { listOf(it.routeName, it.headsign, it.waitMinutes.toString()) }
    }.flatMap { text -> DIGITS.findAll(text).map { it.value } }.toSet()

/**
 * The reply made board-shaped — first line, uppercase, cut to fit — or null when it carries a
 * number the board does not show.
 */
internal fun String.asBoardLine(allowedNumbers: Set<String>): String? {
    val line = lineSequence()
        .map { it.trim().replace(LEADING_LABEL, "").trim('"', '*', '`', ' ') }
        .firstOrNull { it.isNotEmpty() } ?: return null
    if (DIGITS.findAll(line).any { it.value !in allowedNumbers }) return null
    val upper = line.uppercase()
    return if (upper.length <= MAX_SUMMARY_CHARS) upper else upper.take(MAX_SUMMARY_CHARS).substringBeforeLast(' ') + "…"
}
