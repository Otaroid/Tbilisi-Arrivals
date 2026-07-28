package otaroid.arrivals.widget.widget.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import androidx.annotation.ColorRes
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.ui.theme.WallpaperAccents
import otaroid.arrivals.widget.ui.theme.paletteIn

/**
 * Glance has its own text stack, so the board styles are mirrored here over the rider's
 * chosen theme. Custom fonts are not available to widgets — monospace is the stand-in for
 * the app's dot-matrix face.
 *
 * Colours arrive as `ColorProvider`s rather than as a `BoardPalette`: a fixed one carries a
 * colour, a resource-backed one carries an id the launcher resolves itself. See
 * [widgetBoardStyles].
 */
internal class WidgetBoardStyles(
    private val text: ColorProvider,
    private val dim: ColorProvider,
    val background: ColorProvider,
    val grid: ColorProvider,
    /** The dim colour once more, for the one cell RemoteViews draws — see [BoardTint]. */
    val dimTint: BoardTint,
) {
    val header = ledStyle(13.sp, weight = FontWeight.Bold)
    val clock = ledStyle(13.sp, dim)
    val stopName = ledStyle(12.sp, weight = FontWeight.Bold)
    val stopMeta = ledStyle(11.sp, dim)
    val arrival = ledStyle(12.sp)
    val arrivalStrong = ledStyle(12.sp, weight = FontWeight.Bold)
    val info = ledStyle(12.sp, dim)
    val caption = ledStyle(11.sp, dim)
    val emptyTitle = ledStyle(12.sp, weight = FontWeight.Bold)

    private fun ledStyle(
        size: TextUnit,
        color: ColorProvider = text,
        weight: FontWeight = FontWeight.Normal,
    ) = TextStyle(
        color = color,
        fontSize = size,
        fontWeight = weight,
        fontFamily = FontFamily.Monospace,
    )
}

/**
 * A board colour in the form `RemoteViews` takes. Glance's `ColorProvider` reaches Glance's
 * own composables and nothing else, so the elapsed clock — an Android `Chronometer` inflated
 * through `AndroidRemoteViews` — needs its own handle on the same colour.
 *
 * The split mirrors [widgetBoardStyles]: a fixed theme resolves to an argb here, while the
 * wallpaper one travels as the accent's resource id so the launcher still resolves it itself.
 */
internal sealed interface BoardTint {
    data class Fixed(val argb: Int) : BoardTint

    data class Resource(@get:ColorRes val id: Int) : BoardTint
}

/**
 * The widget's styles for [theme].
 *
 * The wallpaper board hands the launcher the accent *resource ids* instead of the colours
 * behind them, so the launcher resolves them when it inflates: a rider who changes
 * wallpaper sees the widget follow at once rather than at the next refresh, whenever that
 * lands. Every other theme is a fixed colour and has nothing to wait for.
 *
 * Glance restricts the resource-backed `ColorProvider` to its own libraries because it is
 * undefined which process resolves the id. These two are framework resources — the accents
 * are the same in the launcher's process as in ours — and being resolved over there is the
 * whole point, so the restriction does not apply to this use. It is the same mechanism
 * Glance's own dynamic theme runs on.
 */
@SuppressLint("RestrictedApi")
internal fun widgetBoardStyles(theme: BoardTheme, context: Context): WidgetBoardStyles {
    val palette = theme.paletteIn(context)
    val background = ColorProvider(palette.background)
    val grid = ColorProvider(palette.grid)
    if (theme == BoardTheme.WALLPAPER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return WidgetBoardStyles(
            text = ColorProvider(WallpaperAccents.Lit),
            dim = ColorProvider(WallpaperAccents.Dim),
            background = background,
            grid = grid,
            dimTint = BoardTint.Resource(WallpaperAccents.Dim),
        )
    }
    return WidgetBoardStyles(
        text = ColorProvider(palette.text),
        dim = ColorProvider(palette.dim),
        background = background,
        grid = grid,
        dimTint = BoardTint.Fixed(palette.dim.toArgb()),
    )
}
