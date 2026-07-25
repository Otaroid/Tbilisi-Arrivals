package otaroid.arrivals.widget.widget.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import otaroid.arrivals.widget.ui.theme.BoardColors

/**
 * Glance has its own text stack, so the board styles are mirrored here over the shared
 * [BoardColors]. Custom fonts are not available to widgets — monospace is the stand-in
 * for the app's dot-matrix face.
 */
internal object WidgetTextStyles {
    val Header = ledStyle(13.sp, weight = FontWeight.Bold)
    val Clock = ledStyle(13.sp, BoardColors.AmberDim)
    val StopName = ledStyle(12.sp, weight = FontWeight.Bold)
    val StopMeta = ledStyle(11.sp, BoardColors.AmberDim)
    val Arrival = ledStyle(12.sp)
    val ArrivalStrong = ledStyle(12.sp, weight = FontWeight.Bold)
    val Info = ledStyle(12.sp, BoardColors.AmberDim)
    val Caption = ledStyle(11.sp, BoardColors.AmberDim)
    val EmptyTitle = ledStyle(12.sp, weight = FontWeight.Bold)
}

private fun ledStyle(
    size: TextUnit,
    color: Color = BoardColors.Amber,
    weight: FontWeight = FontWeight.Normal,
) = TextStyle(
    color = ColorProvider(color),
    fontSize = size,
    fontWeight = weight,
    fontFamily = FontFamily.Monospace,
)
