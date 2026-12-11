package otaroid.arrivals.widget.widget.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartService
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
import otaroid.arrivals.widget.session.LeaveSessionService
import otaroid.arrivals.widget.ui.MainActivity
import otaroid.arrivals.widget.ui.format.formatClock
import otaroid.arrivals.widget.ui.format.formatDistance
import otaroid.arrivals.widget.ui.format.dueClockLabel

/**
 * One stop: its header row, then either its arrivals or why there are none. Arrivals read as
 * the clock time they are due ([fetchedAt] + wait), never `N MIN`: the widget is redrawn every
 * 15–60 min, and a countdown painted once is wrong a minute later.
 */
internal fun LazyListScope.stopBoardItems(board: StopBoard, fetchedAt: Long, styles: WidgetBoardStyles) {
    item { StopHeader(board, styles) }
    item { LeaveRow(board, styles) }
    when (val arrivals = board.arrivals) {
        ArrivalsState.Loading -> item { InfoRow("LOADING…", styles) }
        ArrivalsState.Unavailable -> item { InfoRow("NO DATA", styles) }
        is ArrivalsState.Ready -> arrivalItems(arrivals.arrivals, fetchedAt, styles)
    }
}

private fun LazyListScope.arrivalItems(arrivals: List<Arrival>, fetchedAt: Long, styles: WidgetBoardStyles) {
    if (arrivals.isEmpty()) {
        item { InfoRow("NO ARRIVALS", styles) }
        return
    }
    arrivals.forEach { arrival -> item { ArrivalRow(arrival, fetchedAt, styles) } }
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
private fun ArrivalRow(arrival: Arrival, fetchedAt: Long, styles: WidgetBoardStyles) {
    Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 1.dp)) {
        Text(arrival.routeName.padEnd(5), style = styles.arrivalStrong)
        Text(
            arrival.headsign.uppercase(),
            style = styles.arrival,
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Text(" " + arrival.dueClockLabel(fetchedAt), style = styles.arrivalStrong)
    }
}

/** `LEAVE 08:12 · 12` when the rider is at a saved place, and the `▶ GO` tap on every board. */
@Composable
private fun LeaveRow(board: StopBoard, styles: WidgetBoardStyles) {
    val context = LocalContext.current
    Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 2.dp)) {
        Text(
            board.leave?.let {
                "LEAVE ${formatClock(it.atMillis)} · ${it.routeName}" + if (it.isRealtime) "" else " SCHED"
            }.orEmpty(),
            style = styles.arrivalStrong,
            maxLines = 1,
            modifier = GlanceModifier.defaultWeight(),
        )
        Text(
            "▶ GO",
            style = styles.arrivalStrong,
            modifier = GlanceModifier.padding(horizontal = 4.dp).clickable(goAction(context, board.stopId)),
        )
    }
}

/**
 * Straight to the countdown service when its notification can show; otherwise through the app,
 * which asks for the permission and shows the countdown on screen either way.
 */
private fun goAction(context: Context, stopId: String): Action {
    val canNotify = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    return if (canNotify) {
        actionStartService(LeaveSessionService.goIntent(context, stopId), isForegroundService = true)
    } else {
        actionStartActivity(
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_GO_STOP_ID, stopId)
                // Without these an already-open app is only brought to front: the task's root
                // intent matches (extras do not count), so the GO would be silently dropped.
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP,
                ),
        )
    }
}
