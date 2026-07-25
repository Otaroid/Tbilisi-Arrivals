package otaroid.arrivals.widget.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val BoardColorScheme = darkColorScheme(
    primary = BoardColors.Amber,
    secondary = BoardColors.AmberDim,
    background = BoardColors.Black,
    surface = BoardColors.Panel,
    onPrimary = BoardColors.Black,
    onBackground = BoardColors.Amber,
    onSurface = BoardColors.Amber,
)

@Composable
fun ArrivalsTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = BoardColorScheme, content = content)
}
