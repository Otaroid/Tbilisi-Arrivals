package otaroid.arrivals.widget.ui.settings.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.ui.preview.BoardPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors
import otaroid.arrivals.widget.ui.theme.paletteIn

/** Rows shorter than this are hard to hit with a thumb. */
private val MinRowHeight = 44.dp

/** One panel of the settings board: a heading, the choices, and why they matter. */
@Composable
fun SettingsSection(
    title: String,
    caption: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(BoardColors.Panel)
            .padding(12.dp),
    ) {
        Text(title, style = ArrivalsTheme.styles.stopName)
        HorizontalDivider(
            color = BoardColors.GridLine,
            modifier = Modifier.padding(vertical = 6.dp),
        )
        content()
        caption?.let {
            Text(
                it,
                style = ArrivalsTheme.styles.caption,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
}

/**
 * `[X] EVERY 15 MIN` — the same checkbox idiom the route picker uses, so a setting reads
 * like the rest of the board. [litColor] lets a theme option preview its own palette.
 */
@Composable
fun SettingsOption(
    label: String,
    isSelected: Boolean,
    onSelect: () -> Unit,
    litColor: Color = ArrivalsTheme.palette.text,
    dimColor: Color = ArrivalsTheme.palette.dim,
) {
    val color = if (isSelected) litColor else dimColor
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .heightIn(min = MinRowHeight)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (isSelected) "[X] " else "[ ] ",
            style = ArrivalsTheme.styles.arrivalStrong,
            color = color,
        )
        Text(label, style = ArrivalsTheme.styles.arrival, color = color)
    }
}

/** A panel with its choices and the caption under them — one whole settings block. */
@BoardPreview
@Composable
private fun SettingsSectionPreview() {
    PreviewBoard {
        SettingsSection(
            title = "WIDGET UPDATES",
            caption = "HOW OFTEN THE WIDGET FETCHES ARRIVALS ON ITS OWN. ANDROID BATCHES " +
                "BACKGROUND WORK, SO AN UPDATE CAN LAND LATE.",
        ) {
            SettingsOption("EVERY 15 MIN", isSelected = true, onSelect = {})
            SettingsOption("EVERY 30 MIN", isSelected = false, onSelect = {})
            SettingsOption("EVERY HOUR", isSelected = false, onSelect = {})
        }
    }
}

/**
 * The theme rows, each drawn in the palette it stands for — the one place [SettingsOption]
 * is handed colours other than the board's own.
 */
@BoardPreview
@Composable
private fun ThemeSettingsSectionPreview() {
    val context = LocalContext.current
    PreviewBoard {
        SettingsSection(title = "BOARD THEME") {
            BoardTheme.entries.filter { it.isAvailable }.forEach { theme ->
                val palette = theme.paletteIn(context)
                SettingsOption(
                    label = theme.name,
                    isSelected = theme == BoardTheme.Default,
                    onSelect = {},
                    litColor = palette.text,
                    dimColor = palette.dim,
                )
            }
        }
    }
}
