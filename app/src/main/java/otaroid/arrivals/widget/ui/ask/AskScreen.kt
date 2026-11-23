package otaroid.arrivals.widget.ui.ask

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import otaroid.arrivals.widget.domain.model.Itinerary
import otaroid.arrivals.widget.domain.model.boardingLeg
import otaroid.arrivals.widget.domain.model.routeSummary
import otaroid.arrivals.widget.domain.usecase.AskedTrip
import otaroid.arrivals.widget.ui.format.formatClock
import otaroid.arrivals.widget.ui.main.components.BoardBar
import otaroid.arrivals.widget.ui.main.components.LedLabel
import otaroid.arrivals.widget.ui.main.components.boardListPadding
import otaroid.arrivals.widget.ui.preview.BoardScreenPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleAskState
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

/** The planner answers with more; past three the rider is scrolling, not choosing. */
private const val MAX_ITINERARIES = 3

@Composable
fun AskRoute(onBack: () -> Unit, viewModel: AskViewModel = viewModel(factory = AskViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AskScreen(state, viewModel::onAction, onBack)
}

/**
 * Type where to and by when; Gemini Nano reads it, the TTC planner answers. Every time on this
 * screen is the planner's — the model only turned words into a destination and a clock time.
 */
@Composable
fun AskScreen(state: AskUiState, onAction: (AskAction) -> Unit, onBack: () -> Unit) {
    Scaffold(
        containerColor = ArrivalsTheme.palette.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            BoardBar(startPadding = 4.dp) {
                IconButton(onClick = onBack) { Text("←", style = ArrivalsTheme.styles.glyph) }
                Text("✦ WHERE TO?", style = ArrivalsTheme.styles.title)
            }
        },
    ) { insets ->
        LazyColumn(
            modifier = Modifier
                .padding(insets)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .fillMaxSize(),
            contentPadding = boardListPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { QueryField(state, onAction) }
            item { StatusLine(state) }
            val planned = state.result as? AskedTrip.Planned
            if (planned != null && !state.isThinking) {
                items(planned.itineraries.take(MAX_ITINERARIES)) { ItineraryCard(it) }
            }
        }
    }
}

@Composable
private fun QueryField(state: AskUiState, onAction: (AskAction) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = state.query,
            onValueChange = { onAction(AskAction.EditQuery(it)) },
            singleLine = true,
            textStyle = ArrivalsTheme.styles.stopName,
            placeholder = { Text("VAKE PARK BY 9:00", style = ArrivalsTheme.styles.info) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onAction(AskAction.Submit) }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = ArrivalsTheme.palette.text,
                unfocusedTextColor = ArrivalsTheme.palette.text,
                cursorColor = ArrivalsTheme.palette.text,
                focusedBorderColor = ArrivalsTheme.palette.text,
                unfocusedBorderColor = ArrivalsTheme.palette.dim,
            ),
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { onAction(AskAction.Submit) }, enabled = !state.isThinking) { LedLabel("GO") }
    }
}

@Composable
private fun StatusLine(state: AskUiState) {
    val result = state.result
    val failed = result != null && result !is AskedTrip.Planned
    Text(
        text = if (state.isThinking) "✦ READING…" else result.statusText(),
        style = if (failed && !state.isThinking) ArrivalsTheme.styles.error else ArrivalsTheme.styles.info,
    )
}

private fun AskedTrip?.statusText(): String = when (this) {
    null -> "GEMINI NANO READS IT ON THIS PHONE. EVERY TIME SHOWN COMES FROM TTC."
    AskedTrip.NotReady -> "GEMINI NANO IS NOT READY — IT MAY STILL BE DOWNLOADING. TRY AGAIN SOON."
    AskedTrip.NotUnderstood -> "COULD NOT READ THAT. TRY \"VAKE PARK BY 9:00\"."
    is AskedTrip.UnknownPlace -> "NO STOP OR PLACE CALLED \"${destination.uppercase()}\"."
    AskedTrip.NoLocation -> "NO LOCATION FIX — THE PLAN STARTS WHERE YOU ARE."
    AskedTrip.Offline -> "NETWORK ERROR"
    is AskedTrip.Planned -> {
        val whenText = when {
            query.atMillis == null -> "LEAVE NOW"
            query.arriveBy -> "ARRIVE BY ${formatClock(query.atMillis)}"
            else -> "LEAVE ${formatClock(query.atMillis)}"
        }
        "TO ${destination.uppercase()} · $whenText" + if (itineraries.isEmpty()) " · NO ROUTE FOUND" else ""
    }
}

@Composable
private fun ItineraryCard(itinerary: Itinerary) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BoardColors.Panel)
            .padding(12.dp),
    ) {
        Row {
            Text(
                "${formatClock(itinerary.startMillis)} → ${formatClock(itinerary.endMillis)}",
                style = ArrivalsTheme.styles.arrivalStrong,
                modifier = Modifier.weight(1f),
            )
            Text(
                "${(itinerary.endMillis - itinerary.startMillis) / 60_000} MIN",
                style = ArrivalsTheme.styles.arrival,
            )
        }
        Text(itinerary.routeSummary, style = ArrivalsTheme.styles.stopName)
        itinerary.boardingLeg?.let { leg ->
            Text(
                "BOARD ${leg.routeName.orEmpty()} AT ${leg.fromName.uppercase()} ${formatClock(leg.startMillis)}" +
                    if (leg.isRealtime) "" else " SCHED",
                style = ArrivalsTheme.styles.caption,
            )
        }
    }
}

@BoardScreenPreview
@Composable
private fun AskScreenPlannedPreview() {
    PreviewBoard { AskScreen(SampleAskState, onAction = {}, onBack = {}) }
}

@BoardScreenPreview
@Composable
private fun AskScreenEmptyPreview() {
    PreviewBoard { AskScreen(AskUiState(), onAction = {}, onBack = {}) }
}
