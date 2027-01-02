package otaroid.arrivals.widget.ui.format

import kotlin.math.abs
import kotlin.math.roundToInt
import otaroid.arrivals.widget.domain.ENOUGH_ARRIVALS
import otaroid.arrivals.widget.domain.model.OverallAccuracy
import otaroid.arrivals.widget.domain.model.RouteAccuracy

/** `74%` of live predictions were right, or `LEARNING 4/10` until enough buses have been seen. */
fun RouteAccuracy.scoreLabel(): String = scoreLabel(readings, onTime, arrivals)

fun OverallAccuracy.scoreLabel(): String = scoreLabel(readings, onTime, arrivals)

private fun scoreLabel(readings: Int, onTime: Int, arrivals: Int): String =
    if (arrivals < ENOUGH_ARRIVALS || readings == 0) "LEARNING $arrivals/$ENOUGH_ARRIVALS"
    else "${(onTime * 100.0 / readings).roundToInt()}%"

/** `USUALLY 2 MIN LATE`; null until the route has a score to go with it. */
fun RouteAccuracy.latenessLabel(): String? {
    val late = usualLateSeconds?.takeIf { arrivals >= ENOUGH_ARRIVALS } ?: return null
    val minutes = (late / 60.0).roundToInt()
    return when {
        minutes == 0 -> "USUALLY ON TIME"
        else -> "USUALLY ${abs(minutes)} MIN ${if (minutes > 0) "LATE" else "EARLY"}"
    }
}

/** `2 OF 31 NEVER CAME`; null when every one of them did. */
fun ghostLabel(ghosts: Int, arrivals: Int): String? =
    if (ghosts == 0) null else "$ghosts OF ${ghosts + arrivals} NEVER CAME"

/** Everything but the score, on one line: `USUALLY 2 MIN LATE · 2 OF 31 NEVER CAME`. */
fun RouteAccuracy.detailLabel(): String =
    listOfNotNull(latenessLabel(), ghostLabel(ghosts, arrivals)).joinToString(" · ")
