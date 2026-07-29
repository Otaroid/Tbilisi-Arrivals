package otaroid.arrivals.widget.ui.main.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.ui.format.waitLabel
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme

/**
 * The arrivals half of a board: the routes calling at one stop, or why there are none.
 *
 * Shared by the board's cards and the map's popup, so a failed fetch ("NO DATA") and a stop
 * with nothing due ("NO ARRIVALS") cannot come to read the same on one surface and not the
 * other — that distinction is the whole point of [ArrivalsState.Unavailable].
 */
@Composable
fun ArrivalsSection(arrivals: ArrivalsState) {
    when (arrivals) {
        ArrivalsState.Loading -> InfoLine("LOADING…")
        ArrivalsState.Unavailable -> InfoLine("NO DATA")
        is ArrivalsState.Ready -> ArrivalLines(arrivals.arrivals)
    }
}

@Composable
private fun ArrivalLines(arrivals: List<Arrival>) {
    if (arrivals.isEmpty()) {
        InfoLine("NO ARRIVALS")
        return
    }
    arrivals.forEach { ArrivalLine(it) }
}

@Composable
private fun ArrivalLine(arrival: Arrival) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Text(arrival.routeName.padEnd(5), style = ArrivalsTheme.styles.arrivalStrong)
        Text(
            arrival.headsign.uppercase(),
            style = ArrivalsTheme.styles.arrival,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(arrival.waitLabel(), style = ArrivalsTheme.styles.arrivalStrong)
    }
}

@Composable
private fun InfoLine(text: String) {
    Text(text, style = ArrivalsTheme.styles.info)
}
