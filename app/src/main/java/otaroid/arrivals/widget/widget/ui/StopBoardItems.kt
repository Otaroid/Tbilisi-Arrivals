package otaroid.arrivals.widget.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.lazy.LazyListScope
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.Text
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.StopBoard
import otaroid.arrivals.widget.ui.format.formatDistance
import otaroid.arrivals.widget.ui.format.waitLabel

/** One stop: its header row, then either its arrivals or why there are none. */
internal fun LazyListScope.stopBoardItems(board: StopBoard, styles: WidgetBoardStyles) {
    item { StopHeader(board, styles) }
    when (val arrivals = board.arrivals) {
        ArrivalsState.Loading -> item { InfoRow("LOADING…", styles) }
        ArrivalsState.Unavailable -> item { InfoRow("NO DATA", styles) }
        is ArrivalsState.Ready -> arrivalItems(arrivals.arrivals, styles)
    }
}

private fun LazyListScope.arrivalItems(arrivals: List<Arrival>, styles: WidgetBoardStyles) {
    if (arrivals.isEmpty()) {
        item { InfoRow("NO ARRIVALS", styles) }
        return
    }
    arrivals.forEach { arrival -> item { ArrivalRow(arrival, styles) } }
}

@Composable
private fun StopHeader(board: StopBoard, styles: WidgetBoardStyles) {
    Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(
            board.name.uppercase(),
            style = styles.stopName,
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        board.code?.let { Text(" #$it", style = styles.stopMeta) }
        board.distanceMeters?.let {
            Text(" ${formatDistance(it)}", style = styles.stopMeta)
        }
    }
}

@Composable
private fun InfoRow(message: String, styles: WidgetBoardStyles) {
    Text("  $message", style = styles.caption, maxLines = 1)
}

@Composable
private fun ArrivalRow(arrival: Arrival, styles: WidgetBoardStyles) {
    Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 1.dp)) {
        Text(arrival.routeName.padEnd(5), style = styles.arrivalStrong)
        Text(
            arrival.headsign.uppercase(),
            style = styles.arrival,
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Text(" " + arrival.waitLabel(), style = styles.arrivalStrong)
    }
}
