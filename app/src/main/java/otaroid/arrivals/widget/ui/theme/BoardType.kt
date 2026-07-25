package otaroid.arrivals.widget.ui.theme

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

/** Every text size the board uses, named by role instead of repeated at call sites. */
object BoardTextStyles {
    val Title = ledStyle(16.sp, weight = FontWeight.Bold)
    val StopName = ledStyle(14.sp, weight = FontWeight.Bold)
    val Tab = ledStyle(13.sp)
    val Arrival = ledStyle(13.sp)
    val ArrivalStrong = ledStyle(13.sp, weight = FontWeight.Bold)
    val Info = ledStyle(12.sp, BoardColors.AmberDim)
    val Caption = ledStyle(11.sp, BoardColors.AmberDim)
    val Error = ledStyle(12.sp, BoardColors.Alert)
    val Glyph = TextStyle(fontSize = 22.sp, color = BoardColors.Amber)
    val FavoriteGlyph = TextStyle(fontSize = 24.sp)
}

private fun ledStyle(
    size: TextUnit,
    color: Color = BoardColors.Amber,
    weight: FontWeight = FontWeight.Normal,
) = TextStyle(
    fontFamily = BoardFontFamily,
    fontSize = size,
    fontWeight = weight,
    color = color,
)
