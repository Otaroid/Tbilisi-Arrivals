package otaroid.arrivals.widget.ui.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors
import otaroid.arrivals.widget.ui.theme.paletteIn

/** A phone's width. Board cards fill it, so a wrap-content preview would say nothing. */
private const val BOARD_WIDTH_DP = 360

/** Tall enough for a board list to have something to scroll. */
private const val BOARD_HEIGHT_DP = 560

/** Room around a prompt, without the whole screen behind it. */
private const val DIALOG_HEIGHT_DP = 420

/** `@Preview` paints white unless told otherwise, and a board is black. */
private const val BOARD_BACKGROUND = 0xFF000000L

/** One board component, on the board's own black, at a real phone's width. */
@Preview(
    name = "BOARD",
    showBackground = true,
    backgroundColor = BOARD_BACKGROUND,
    widthDp = BOARD_WIDTH_DP,
)
annotation class BoardPreview

/**
 * A board list. Same as [BoardPreview] but bounded in height: a `LazyColumn` asked to fill
 * an unbounded preview collapses to nothing, so the height is not decoration.
 */
@Preview(
    name = "BOARD LIST",
    showBackground = true,
    backgroundColor = BOARD_BACKGROUND,
    widthDp = BOARD_WIDTH_DP,
    heightDp = BOARD_HEIGHT_DP,
)
annotation class BoardListPreview

/**
 * A prompt. A dialog centres itself in the window it is handed, so it needs a window-shaped
 * preview — wrap-content leaves it nothing to centre in.
 */
@Preview(
    name = "DIALOG",
    showBackground = true,
    backgroundColor = BOARD_BACKGROUND,
    widthDp = BOARD_WIDTH_DP,
    heightDp = DIALOG_HEIGHT_DP,
)
annotation class BoardDialogPreview

/**
 * A whole screen, with the system bars. Both screens draw edge to edge and pad themselves
 * out of the bars' way, and a preview with no bars would not show that padding working.
 */
@Preview(name = "SCREEN", showSystemUi = true)
annotation class BoardScreenPreview

/**
 * The frame every preview in this app needs. Composables read their colours and text styles
 * from [ArrivalsTheme] rather than from constants, so one left unwrapped renders in
 * Material's defaults instead of in board type — and the black underneath comes from
 * `AppRoot`, which a preview does not go through.
 *
 * [theme] is the rider's choice, so pass it to see a component in another palette.
 */
@Composable
internal fun PreviewBoard(
    theme: BoardTheme = BoardTheme.Default,
    content: @Composable () -> Unit,
) {
    ArrivalsTheme(palette = theme.paletteIn(LocalContext.current)) {
        Box(Modifier.background(BoardColors.Black)) { content() }
    }
}

/**
 * Every board colour the device can offer, for previews that check a component follows the
 * theme instead of holding an amber of its own. `WALLPAPER` is filtered out below Android 12
 * for the same reason the settings screen filters it out.
 */
internal class BoardThemeProvider : PreviewParameterProvider<BoardTheme> {
    override val values: Sequence<BoardTheme> =
        BoardTheme.entries.asSequence().filter { it.isAvailable }
}
