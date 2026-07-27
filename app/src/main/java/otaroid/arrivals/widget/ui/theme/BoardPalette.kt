package otaroid.arrivals.widget.ui.theme

import android.content.Context
import android.os.Build
import androidx.annotation.ColorRes
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import otaroid.arrivals.widget.domain.model.BoardTheme

/**
 * One board's colours: a lit shade for what matters, a dim one for everything the eye
 * should skip. The unlit parts of the board never change — a transit board is black.
 */
@Immutable
data class BoardPalette(
    val text: Color,
    val dim: Color,
    val background: Color = BoardColors.Black,
    val grid: Color = BoardColors.GridLine,
)

/** The original board. Also what anything with no context to read falls back to. */
val AmberPalette = BoardPalette(BoardColors.Amber, BoardColors.AmberDim)

/**
 * What each [BoardTheme] looks like. Amber is the original board, kept as the default.
 * A context is needed because [BoardTheme.WALLPAPER] is not a colour of its own — it is
 * read off the device.
 */
fun BoardTheme.paletteIn(context: Context): BoardPalette = when (this) {
    BoardTheme.AMBER -> AmberPalette
    BoardTheme.GREEN -> BoardPalette(Color(0xFF3DFF74), Color(0xFF1E7A3C))
    BoardTheme.ICE -> BoardPalette(Color(0xFFE3F1FF), Color(0xFF6F8CA8))
    BoardTheme.RED -> BoardPalette(Color(0xFFFF4B3E), Color(0xFF8C2B23))
    BoardTheme.WALLPAPER ->
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) WallpaperAccents.palette(context)
        else AmberPalette
}

/**
 * The two Material You accents the board borrows from the wallpaper. Tone 200 is what
 * Android itself puts on a dark surface and tone 600 its dimmed counterpart, so the
 * lit/dim split survives the jump from a hand-picked palette to whatever the rider's
 * wallpaper turns out to be.
 *
 * The ids are exposed as well as the colours: the app resolves them here, the widget hands
 * them to the launcher unresolved (see `widgetBoardStyles`).
 */
@RequiresApi(Build.VERSION_CODES.S)
internal object WallpaperAccents {
    @ColorRes
    const val Lit: Int = android.R.color.system_accent1_200

    @ColorRes
    const val Dim: Int = android.R.color.system_accent1_600

    fun palette(context: Context) = BoardPalette(
        text = Color(context.getColor(Lit)),
        dim = Color(context.getColor(Dim)),
    )
}
