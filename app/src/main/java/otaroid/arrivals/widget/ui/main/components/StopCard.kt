package otaroid.arrivals.widget.ui.main.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.ui.format.waitLabel
import otaroid.arrivals.widget.ui.preview.BoardPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleArrivals
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

/** Everything one card shows, so the card itself takes two parameters instead of seven. */
data class StopCardUi(
    val title: String,
    val code: String?,
    val subtitle: String,
    val arrivals: ArrivalsState,
    val isStarred: Boolean,
)

/**
 * [onRename] is only wired up on the favorites board — a stop has to be starred before it
 * can carry the rider's own name, so nearby cards show no pencil.
 */
@Composable
fun StopCard(card: StopCardUi, onToggleStar: () -> Unit, onRename: (() -> Unit)? = null) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BoardColors.Panel)
            .padding(12.dp),
    ) {
        CardHeader(card, onToggleStar, onRename)
        HorizontalDivider(
            color = BoardColors.GridLine,
            modifier = Modifier.padding(vertical = 6.dp),
        )
        ArrivalsSection(card.arrivals)
    }
}

@Composable
private fun CardHeader(card: StopCardUi, onToggleStar: () -> Unit, onRename: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                card.title.uppercase(),
                style = ArrivalsTheme.styles.stopName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                card.metaLine(),
                style = ArrivalsTheme.styles.caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        onRename?.let { RenameButton(it) }
        StarToggle(card.isStarred, onToggleStar)
    }
}

private fun StopCardUi.metaLine(): String =
    if (code == null) subtitle else "STOP #$code • $subtitle"

@Composable
private fun StarToggle(isStarred: Boolean, onToggle: () -> Unit) {
    Text(
        if (isStarred) "★" else "☆",
        style = ArrivalsTheme.styles.favoriteGlyph,
        color = if (isStarred) ArrivalsTheme.palette.text else ArrivalsTheme.palette.dim,
        modifier = Modifier.clickable(onClick = onToggle).padding(4.dp),
    )
}

@Composable
private fun RenameButton(onRename: () -> Unit) {
    Text(
        "✎",
        style = ArrivalsTheme.styles.favoriteGlyph,
        color = ArrivalsTheme.palette.dim,
        modifier = Modifier.clickable(onClick = onRename).padding(4.dp),
    )
}

@Composable
private fun ArrivalsSection(arrivals: ArrivalsState) {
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

/** Every state a card can be in, so the whole set is one preview instead of five. */
internal class StopCardProvider : PreviewParameterProvider<StopCardUi> {
    override val values = sequenceOf(
        StopCardUi(
            title = "Rustaveli Metro",
            code = "2201",
            subtitle = "84 M",
            arrivals = ArrivalsState.Ready(SampleArrivals),
            isStarred = false,
        ),
        StopCardUi(
            title = "Work",
            code = "2201",
            subtitle = "BUSES 37, 306",
            arrivals = ArrivalsState.Ready(SampleArrivals.take(2)),
            isStarred = true,
        ),
        // No code, so the meta line is the distance alone.
        StopCardUi(
            title = "Vake Park",
            code = null,
            subtitle = "1.2 KM",
            arrivals = ArrivalsState.Ready(emptyList()),
            isStarred = false,
        ),
        // The fetch failed, which is not the same as the stop being quiet.
        StopCardUi(
            title = "Station Square",
            code = "912",
            subtitle = "1.8 KM",
            arrivals = ArrivalsState.Unavailable,
            isStarred = false,
        ),
        StopCardUi(
            title = "Didube Terminal",
            code = "417",
            subtitle = "2.4 KM",
            arrivals = ArrivalsState.Loading,
            isStarred = false,
        ),
    )
}

@BoardPreview
@Composable
private fun StopCardPreview(@PreviewParameter(StopCardProvider::class) card: StopCardUi) {
    PreviewBoard {
        // Only the favorites board passes a rename, so here the pencil follows the star.
        StopCard(
            card = card,
            onToggleStar = {},
            onRename = if (card.isStarred) ({}) else null,
        )
    }
}
