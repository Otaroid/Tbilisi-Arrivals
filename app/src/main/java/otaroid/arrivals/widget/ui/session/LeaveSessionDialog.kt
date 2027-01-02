package otaroid.arrivals.widget.ui.session

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.session.LeaveSession
import otaroid.arrivals.widget.ui.format.formatClock
import otaroid.arrivals.widget.ui.format.formatElapsed
import otaroid.arrivals.widget.ui.main.components.LedLabel
import otaroid.arrivals.widget.ui.preview.BoardDialogPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleArrivals
import otaroid.arrivals.widget.ui.preview.SampleLeaveSession
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

/**
 * The `GO` countdown on screen — the same session the notification shows, for a rider who
 * denied notifications or simply has the app open. Hiding it leaves the session running.
 */
@Composable
fun LeaveSessionDialog(
    session: LeaveSession,
    onWalk: () -> Unit,
    onArrived: () -> Unit,
    onCancel: () -> Unit,
    onHide: () -> Unit,
    /** Gemini Nano's read of when the tracked bus really turns up; null when it has none. */
    guessMillis: Long? = null,
) {
    val now = rememberNow(session.fetchedAtMillis)
    AlertDialog(
        onDismissRequest = onHide,
        containerColor = BoardColors.Panel,
        title = { Text(session.stopName.uppercase(), style = ArrivalsTheme.styles.stopName) },
        text = {
            Column {
                Text(session.headline(now), style = ArrivalsTheme.styles.title)
                session.walkStartedAtMillis?.takeIf { session.isWalking }?.let {
                    Text(formatElapsed(it, now), style = ArrivalsTheme.styles.arrivalStrong)
                }
                Text(
                    session.detail(),
                    style = ArrivalsTheme.styles.caption,
                    modifier = Modifier.padding(top = 8.dp),
                )
                // Beside the gateway's time, never instead of it: ✦ marks a model's guess.
                guessMillis?.let {
                    Text("✦ NANO GUESS ~${formatClock(it)}", style = ArrivalsTheme.styles.caption)
                }
            }
        },
        confirmButton = {
            when {
                session.isWaiting -> TextButton(onClick = onCancel) { LedLabel("DONE") }
                session.isWalking -> TextButton(onClick = onArrived) { LedLabel("ARRIVED") }
                else -> TextButton(onClick = onWalk) { LedLabel("START WALK") }
            }
        },
        dismissButton = {
            if (!session.isWaiting) TextButton(onClick = onCancel) { LedLabel("CANCEL") }
        },
    )
}

/** Ticks every second; frozen in a preview, which cannot count real time. */
@Composable
private fun rememberNow(frozenAt: Long): Long {
    val inPreview = LocalInspectionMode.current
    var now by remember { mutableLongStateOf(if (inPreview) frozenAt else System.currentTimeMillis()) }
    if (!inPreview) {
        LaunchedEffect(Unit) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1_000)
            }
        }
    }
    return now
}

@BoardDialogPreview
@Composable
private fun LeaveSessionDialogPreview() {
    PreviewBoard {
        LeaveSessionDialog(SampleLeaveSession, {}, {}, {}, {}, guessMillis = SampleLeaveSession.fetchedAtMillis + 7 * 60_000L)
    }
}

/** At the stop, with the bus further out than the gateway says: both times show. */
@BoardDialogPreview
@Composable
private fun WaitingLeaveSessionDialogPreview() {
    val late = SampleArrivals.first().copy(waitMinutes = 3, positionMinutes = 10)
    PreviewBoard {
        LeaveSessionDialog(
            SampleLeaveSession.copy(
                arrivals = ArrivalsState.Ready(listOf(late)),
                walkStartedAtMillis = SampleLeaveSession.fetchedAtMillis,
                arrivedAtMillis = SampleLeaveSession.fetchedAtMillis,
            ),
            {}, {}, {}, {},
        )
    }
}

@BoardDialogPreview
@Composable
private fun WalkingLeaveSessionDialogPreview() {
    PreviewBoard {
        LeaveSessionDialog(
            SampleLeaveSession.copy(walkStartedAtMillis = SampleLeaveSession.fetchedAtMillis),
            {}, {}, {}, {},
        )
    }
}
