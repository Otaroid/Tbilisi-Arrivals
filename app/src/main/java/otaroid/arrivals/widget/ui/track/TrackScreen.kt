package otaroid.arrivals.widget.ui.track

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import otaroid.arrivals.widget.domain.model.ApproachingBus
import otaroid.arrivals.widget.domain.usecase.TrackResult
import otaroid.arrivals.widget.ui.format.busRowLabel
import otaroid.arrivals.widget.ui.format.detailLabel
import otaroid.arrivals.widget.ui.format.scoreLabel
import otaroid.arrivals.widget.ui.main.components.BoardBar
import otaroid.arrivals.widget.ui.map.AttributionLine
import otaroid.arrivals.widget.ui.preview.BoardScreenPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleTrackState
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.track.components.TrackMap

@Composable
fun TrackRoute(
    stopId: String,
    stopName: String,
    routeName: String,
    onBack: () -> Unit,
    viewModel: TrackViewModel = viewModel(
        key = "$stopId|$routeName",
        factory = TrackViewModel.factory(stopId, stopName, routeName),
    ),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Live only while on screen: a tracker behind another app has no one to show the bus to.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.onAction(TrackAction.Refresh)
                delay(TRACK_POLL_MILLIS)
            }
        }
    }
    TrackScreen(state, onBack)
}

@Composable
fun TrackScreen(state: TrackUiState, onBack: () -> Unit) {
    val result = state.result
    val route = when (result) {
        is TrackResult.Buses -> result.route
        is TrackResult.NoBusApproaching -> result.route
        is TrackResult.NoLivePosition -> result.route
        else -> null
    }
    val buses = (result as? TrackResult.Buses)?.buses.orEmpty()
    val stop = route?.patterns?.firstNotNullOfOrNull { pattern -> pattern.stops.firstOrNull { it.id == state.stopId } }
    Scaffold(
        containerColor = ArrivalsTheme.palette.background,
        contentWindowInsets = WindowInsets(0),
        topBar = { TrackTopBar(state, onBack) },
    ) { insets ->
        Column(modifier = Modifier.padding(insets).fillMaxSize()) {
            TrackMap(stop, route, buses, modifier = Modifier.fillMaxWidth().weight(0.6f))
            AttributionLine()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.4f)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                when (result) {
                    null -> InfoLine("LOADING…")
                    is TrackResult.Buses -> buses.forEachIndexed { index, bus -> BusRow(index + 1, bus) }
                    is TrackResult.NoBusApproaching -> InfoLine("NO BUS APPROACHING")
                    is TrackResult.NoLivePosition -> InfoLine("NO LIVE POSITION")
                    TrackResult.UnknownRoute -> InfoLine("NO ROUTE ${state.routeName} AT THIS STOP")
                    TrackResult.Offline -> InfoLine("NO DATA")
                }
                if (state.isStale) Text("STALE", style = ArrivalsTheme.styles.caption)
                state.accuracy?.let { accuracy ->
                    Text(
                        listOf("ACCURACY ${accuracy.scoreLabel()}", accuracy.detailLabel())
                            .filter { it.isNotEmpty() }.joinToString(" · "),
                        style = ArrivalsTheme.styles.caption,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackTopBar(state: TrackUiState, onBack: () -> Unit) {
    BoardBar(startPadding = 4.dp) {
        IconButton(onClick = onBack) { Text("←", style = ArrivalsTheme.styles.glyph) }
        Text(
            "${state.routeName} TO ${state.stopName.uppercase()}",
            style = ArrivalsTheme.styles.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun BusRow(number: Int, bus: ApproachingBus) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text("$number  ", style = ArrivalsTheme.styles.arrivalStrong)
        Text(busRowLabel(bus), style = ArrivalsTheme.styles.arrival, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun InfoLine(text: String) {
    Text(text, style = ArrivalsTheme.styles.info)
}

@BoardScreenPreview
@Composable
private fun TrackScreenBusesPreview() {
    PreviewBoard { TrackScreen(SampleTrackState, onBack = {}) }
}

@BoardScreenPreview
@Composable
private fun TrackScreenNoBusPreview() {
    val route = (SampleTrackState.result as TrackResult.Buses).route
    PreviewBoard { TrackScreen(SampleTrackState.copy(result = TrackResult.NoBusApproaching(route)), onBack = {}) }
}

@BoardScreenPreview
@Composable
private fun TrackScreenNoLivePositionPreview() {
    val route = (SampleTrackState.result as TrackResult.Buses).route
    PreviewBoard {
        TrackScreen(SampleTrackState.copy(result = TrackResult.NoLivePosition(route), isStale = false), onBack = {})
    }
}
