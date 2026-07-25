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
internal fun LazyListScope.stopBoardItems(board: StopBoard) {
    item { StopHeader(board) }
    when (val arrivals = board.arrivals) {
        ArrivalsState.Loading -> item { InfoRow("LOADING…") }
        ArrivalsState.Unavailable -> item { InfoRow("NO DATA") }
        is ArrivalsState.Ready -> arrivalItems(arrivals.arrivals)
    }
}

private fun LazyListScope.arrivalItems(arrivals: List<Arrival>) {
    if (arrivals.isEmpty()) {
        item { InfoRow("NO ARRIVALS") }
        return
    }
    arrivals.forEach { arrival -> item { ArrivalRow(arrival) } }
}

@Composable
private fun StopHeader(board: StopBoard) {
    Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(
            board.name.uppercase(),
            style = WidgetTextStyles.StopName,
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        board.code?.let { Text(" #$it", style = WidgetTextStyles.StopMeta) }
        board.distanceMeters?.let {
            Text(" ${formatDistance(it)}", style = WidgetTextStyles.StopMeta)
        }
    }
}

@Composable
private fun InfoRow(message: String) {
    Text("  $message", style = WidgetTextStyles.Caption, maxLines = 1)
}

@Composable
private fun ArrivalRow(arrival: Arrival) {
    Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 1.dp)) {
        Text(arrival.routeName.padEnd(5), style = WidgetTextStyles.ArrivalStrong)
        Text(
            arrival.headsign.uppercase(),
            style = WidgetTextStyles.Arrival,
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Text(" " + arrival.waitLabel(), style = WidgetTextStyles.ArrivalStrong)
    }
}
