package otaroid.arrivals.widget.ui.map.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.ArrivalsState
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.ui.format.formatDistance
import otaroid.arrivals.widget.ui.main.components.ArrivalsSection
import otaroid.arrivals.widget.ui.map.MapSelectionUi
import otaroid.arrivals.widget.ui.preview.BoardPreview
import otaroid.arrivals.widget.ui.preview.BoardThemeProvider
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleMapSelection
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

/**
 * The tapped stop, drawn as the widget draws one: black behind a thin frame, a header rule,
 * the stop's next few departures, then a footer of taps. Dropping the home-screen board onto
 * the map is what makes a pin readable — a name and a distance say where a stop is, and the
 * question the rider is actually asking is what calls there.
 *
 * The one thing the widget cannot offer is the star, which is why the popup exists at all:
 * the map is where an unstarred stop is found, so it is where it should be starred.
 */
@Composable
fun StopPopup(
    selection: MapSelectionUi,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onArrivalClick: ((Arrival) -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .background(BoardColors.Black)
            // The frame is what lifts the board off the tiles; the map behind it is not black.
            .border(1.dp, ArrivalsTheme.palette.dim)
            .padding(10.dp),
    ) {
        PopupHeader(selection)
        HorizontalDivider(
            color = BoardColors.GridLine,
            modifier = Modifier.padding(vertical = 6.dp),
        )
        ArrivalsSection(selection.arrivals, onArrivalClick)
        PopupFooter(selection.isFavorite, onToggleFavorite, onDismiss)
    }
}

@Composable
private fun PopupHeader(selection: MapSelectionUi) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            selection.stop.name.uppercase(),
            style = ArrivalsTheme.styles.stopName,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(selection.metaLine(), style = ArrivalsTheme.styles.caption, maxLines = 1)
    }
}

/** `#2201 • 84 M` — the code only when the stop has one; the distance always. */
private fun MapSelectionUi.metaLine(): String = buildList {
    stop.code?.let { add("#$it") }
    add(formatDistance(distanceMeters))
}.joinToString(" • ")

/**
 * The widget's footer, with the star in place of the stop toggle: an action on the left, one
 * on the right, both a whole half of the row wide, because caption type is a thin target.
 */
@Composable
private fun PopupFooter(isFavorite: Boolean, onToggleFavorite: () -> Unit, onDismiss: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        FooterTap(
            label = if (isFavorite) "★ STARRED" else "☆ ADD TO FAVORITES",
            // Lit once the stop is starred, the way its pin and its card are.
            color = if (isFavorite) ArrivalsTheme.palette.text else ArrivalsTheme.palette.dim,
            alignment = Alignment.CenterStart,
            onClick = onToggleFavorite,
            modifier = Modifier.weight(1f),
        )
        FooterTap(
            label = "✕ CLOSE",
            color = ArrivalsTheme.palette.dim,
            alignment = Alignment.CenterEnd,
            onClick = onDismiss,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun FooterTap(
    label: String,
    color: Color,
    alignment: Alignment,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.clickable(onClick = onClick).padding(vertical = 6.dp),
        contentAlignment = alignment,
    ) {
        Text(label, style = ArrivalsTheme.styles.caption, color = color, maxLines = 1)
    }
}

/** A starred stop with a board behind it: the footer's star is lit and offers to drop it. */
@BoardPreview
@Composable
private fun StopPopupPreview(@PreviewParameter(BoardThemeProvider::class) theme: BoardTheme) {
    PreviewBoard(theme) {
        StopPopup(SampleMapSelection, onToggleFavorite = {}, onDismiss = {})
    }
}

/** Freshly tapped, then starred but quiet, then a stop whose board failed to load. */
@BoardPreview
@Composable
private fun LoadingStopPopupPreview() {
    PreviewBoard {
        StopPopup(
            SampleMapSelection.copy(isFavorite = false, arrivals = ArrivalsState.Loading),
            onToggleFavorite = {},
            onDismiss = {},
        )
    }
}

@BoardPreview
@Composable
private fun EmptyStopPopupPreview() {
    PreviewBoard {
        StopPopup(
            SampleMapSelection.copy(arrivals = ArrivalsState.Ready(emptyList())),
            onToggleFavorite = {},
            onDismiss = {},
        )
    }
}

@BoardPreview
@Composable
private fun UnavailableStopPopupPreview() {
    PreviewBoard {
        StopPopup(
            SampleMapSelection.copy(isFavorite = false, arrivals = ArrivalsState.Unavailable),
            onToggleFavorite = {},
            onDismiss = {},
        )
    }
}
