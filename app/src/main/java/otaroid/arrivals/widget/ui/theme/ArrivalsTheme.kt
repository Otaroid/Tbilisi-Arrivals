package otaroid.arrivals.widget.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Static rather than dynamic: a theme change is rare and repaints the screen anyway, so
 * there is nothing to gain from tracking which composable read which colour.
 */
private val LocalBoardPalette = staticCompositionLocalOf { AmberPalette }
private val LocalBoardStyles = staticCompositionLocalOf { BoardStyles(AmberPalette) }

/**
 * Wraps the app in the rider's board colours. Everything downstream reads them through
 * [ArrivalsTheme], so a new [palette] recolours the whole app on the next frame. The widget
 * takes the same [BoardPalette] through its own `WidgetBoardStyles`.
 */
@Composable
fun ArrivalsTheme(
    palette: BoardPalette = AmberPalette,
    content: @Composable () -> Unit,
) {
    val styles = remember(palette) { BoardStyles(palette) }
    MaterialTheme(colorScheme = remember(palette) { boardColorScheme(palette) }) {
        CompositionLocalProvider(
            LocalBoardPalette provides palette,
            LocalBoardStyles provides styles,
            content = content,
        )
    }
}

/** Board colours and text styles, the way `MaterialTheme` exposes its own. */
object ArrivalsTheme {
    val palette: BoardPalette
        @Composable @ReadOnlyComposable get() = LocalBoardPalette.current

    val styles: BoardStyles
        @Composable @ReadOnlyComposable get() = LocalBoardStyles.current
}

/**
 * Material's own colours still show through in ripples, text selection and dialog scrims,
 * so they follow the board rather than sitting at a leftover amber.
 */
private fun boardColorScheme(palette: BoardPalette) = darkColorScheme(
    primary = palette.text,
    secondary = palette.dim,
    background = palette.background,
    surface = BoardColors.Panel,
    onPrimary = palette.background,
    onBackground = palette.text,
    onSurface = palette.text,
)
