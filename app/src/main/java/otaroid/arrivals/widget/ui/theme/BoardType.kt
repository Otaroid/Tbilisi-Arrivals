package otaroid.arrivals.widget.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import otaroid.arrivals.widget.R

/**
 * Doto — dot-matrix display face (Google Fonts), bundled at `res/font/doto.ttf`.
 * Variable font; Compose maps [FontWeight] onto its `wght` axis on API 26+.
 */
val BoardFontFamily = FontFamily(
    Font(R.font.doto, FontWeight.Normal),
    Font(R.font.doto, FontWeight.Bold),
)

/**
 * Every text size the board uses, named by role instead of repeated at call sites, built
 * over the rider's [BoardPalette]. Read these through `ArrivalsTheme.styles` rather than
 * building a set — a screen holding its own would not follow a theme change.
 *
 * The widget mirrors this in `WidgetBoardStyles`, which has to use Glance's own text stack.
 */
@Immutable
class BoardStyles(val palette: BoardPalette) {
    val title = ledStyle(16.sp, weight = FontWeight.Bold)
    val stopName = ledStyle(14.sp, weight = FontWeight.Bold)
    val tab = ledStyle(13.sp)
    val arrival = ledStyle(13.sp)
    val arrivalStrong = ledStyle(13.sp, weight = FontWeight.Bold)
    val info = ledStyle(12.sp, palette.dim)
    val caption = ledStyle(11.sp, palette.dim)

    /** Errors stay red in every theme — an alert the colour of the board is not an alert. */
    val error = ledStyle(12.sp, BoardColors.Alert)

    val glyph = TextStyle(fontSize = 22.sp, color = palette.text)

    /** Coloured at the call site: a star reads lit or dim depending on the stop. */
    val favoriteGlyph = TextStyle(fontSize = 24.sp)

    private fun ledStyle(
        size: TextUnit,
        color: Color = palette.text,
        weight: FontWeight = FontWeight.Normal,
    ) = TextStyle(
        fontFamily = BoardFontFamily,
        fontSize = size,
        fontWeight = weight,
        color = color,
    )
}
