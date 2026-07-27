package otaroid.arrivals.widget.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

/**
 * The board's own specimens — every text style and every colour, one render per theme.
 *
 * These preview the design rather than a screen: a style added to `BoardStyles` or a colour
 * that stops following the theme shows up here before it shows up as a wrong-looking card.
 */

private val SwatchSize = 28.dp

@BoardPreview
@Composable
private fun BoardTypeSpecimen(@PreviewParameter(BoardThemeProvider::class) theme: BoardTheme) {
    PreviewBoard(theme) {
        val styles = ArrivalsTheme.styles
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("TITLE — TBILISI ARRIVALS", style = styles.title)
            Text("STOP NAME — RUSTAVELI METRO", style = styles.stopName)
            Text("TAB — FAVORITES (2)", style = styles.tab)
            Text("ARRIVAL — 306  AIRPORT", style = styles.arrival)
            Text("ARRIVAL STRONG — 4 MIN", style = styles.arrivalStrong)
            Text("INFO — NO ARRIVALS", style = styles.info)
            Text("CAPTION — UPD 09:41", style = styles.caption)
            Text("ERROR — NETWORK ERROR", style = styles.error)
            Text("⟳ ⚙ ← GLYPH", style = styles.glyph)
            Row {
                Text("★", style = styles.favoriteGlyph, color = ArrivalsTheme.palette.text)
                Text("☆ ✎", style = styles.favoriteGlyph, color = ArrivalsTheme.palette.dim)
            }
        }
    }
}

@BoardPreview
@Composable
private fun BoardPaletteSpecimen(@PreviewParameter(BoardThemeProvider::class) theme: BoardTheme) {
    PreviewBoard(theme) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val palette = ArrivalsTheme.palette
            // The theme's two colours…
            Swatch("LIT", palette.text)
            Swatch("DIM", palette.dim)
            // …and the four no theme changes.
            Swatch("BACKGROUND", palette.background)
            Swatch("PANEL", BoardColors.Panel)
            Swatch("GRID", palette.grid)
            Swatch("ALERT", BoardColors.Alert)
        }
    }
}

/** A swatch needs an edge of its own: black on black is otherwise invisible. */
@Composable
private fun Swatch(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .background(BoardColors.GridLine)
                .padding(1.dp)
                .size(SwatchSize)
                .background(color),
        )
        Text(label, style = ArrivalsTheme.styles.caption, modifier = Modifier.padding(start = 8.dp))
    }
}
