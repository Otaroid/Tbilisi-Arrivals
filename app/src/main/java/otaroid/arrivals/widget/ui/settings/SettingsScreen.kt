package otaroid.arrivals.widget.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay
import otaroid.arrivals.widget.ui.main.components.BoardBar
import otaroid.arrivals.widget.ui.main.components.boardListPadding
import otaroid.arrivals.widget.ui.settings.components.AboutSection
import otaroid.arrivals.widget.ui.settings.components.SettingsOption
import otaroid.arrivals.widget.ui.preview.BoardScreenPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.settings.components.SettingsSection
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.paletteIn

/** Stateful entry point: owns the ViewModel. */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(state = state, onAction = viewModel::onAction, onBack = onBack)
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        containerColor = ArrivalsTheme.palette.background,
        contentWindowInsets = WindowInsets(0),
        topBar = { SettingsTopBar(onBack) },
    ) { insets ->
        Column(
            modifier = Modifier
                .padding(insets)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // The same frame the boards use, so settings sit on the same grid — the
                // bottom inset included, since this column scrolls under the navigation bar.
                .padding(boardListPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            RefreshIntervalSection(state.refreshInterval, onAction)
            HeaderClockSection(state.updatedAtDisplay, onAction)
            BoardThemeSection(state.boardTheme, onAction)
            AboutSection()
        }
    }
}

@Composable
private fun SettingsTopBar(onBack: () -> Unit) {
    BoardBar(startPadding = 4.dp) {
        IconButton(onClick = onBack) { Text("←", style = ArrivalsTheme.styles.glyph) }
        Text("SETTINGS", style = ArrivalsTheme.styles.title)
    }
}

@Composable
private fun RefreshIntervalSection(
    selected: RefreshInterval,
    onAction: (SettingsAction) -> Unit,
) {
    SettingsSection(
        title = "WIDGET UPDATES",
        caption = "HOW OFTEN THE WIDGET FETCHES ARRIVALS ON ITS OWN. ANDROID BATCHES " +
            "BACKGROUND WORK, SO AN UPDATE CAN LAND LATE — TAPPING ⟳ ON THE WIDGET " +
            "ALWAYS FETCHES RIGHT AWAY.",
    ) {
        RefreshInterval.entries.forEach { interval ->
            SettingsOption(
                label = interval.label(),
                isSelected = interval == selected,
                onSelect = { onAction(SettingsAction.SelectRefreshInterval(interval)) },
            )
        }
    }
}

@Composable
private fun HeaderClockSection(
    selected: UpdatedAtDisplay,
    onAction: (SettingsAction) -> Unit,
) {
    SettingsSection(
        title = "HEADER CLOCK",
        caption = "WHAT SITS BESIDE THE BOARD TITLE, HERE AND ON THE HOME SCREEN. THE " +
            "WIDGET'S COUNTER TICKS ON ITS OWN — THE ARRIVALS UNDER IT STILL ONLY MOVE " +
            "ON A REFRESH.",
    ) {
        UpdatedAtDisplay.entries.forEach { display ->
            SettingsOption(
                label = display.label(),
                isSelected = display == selected,
                onSelect = { onAction(SettingsAction.SelectUpdatedAtDisplay(display)) },
            )
        }
    }
}

@Composable
private fun BoardThemeSection(selected: BoardTheme, onAction: (SettingsAction) -> Unit) {
    val context = LocalContext.current
    SettingsSection(
        title = "BOARD THEME",
        caption = "COLORS EVERY BOARD — THIS ONE AND THE ONE ON THE HOME SCREEN.",
    ) {
        // Wallpaper colours need Android 12, so an older rider is not shown a choice the
        // device cannot honour.
        BoardTheme.entries.filter { it.isAvailable }.forEach { theme ->
            // Each row is drawn in the palette it stands for, so the list is its own preview.
            val palette = remember(theme, context) { theme.paletteIn(context) }
            SettingsOption(
                label = theme.label(),
                isSelected = theme == selected,
                onSelect = { onAction(SettingsAction.SelectBoardTheme(theme)) },
                litColor = palette.text,
                dimColor = palette.dim,
            )
        }
    }
}

private fun RefreshInterval.label(): String = when (this) {
    RefreshInterval.EVERY_15 -> "EVERY 15 MIN"
    RefreshInterval.EVERY_30 -> "EVERY 30 MIN"
    RefreshInterval.HOURLY -> "EVERY HOUR"
}

/** Each label is its own sample of the format it picks. */
private fun UpdatedAtDisplay.label(): String = when (this) {
    UpdatedAtDisplay.CLOCK -> "14:32 — TIME OF LAST UPDATE"
    UpdatedAtDisplay.ELAPSED -> "01:23 — TIME SINCE UPDATE"
}

private fun BoardTheme.label(): String = when (this) {
    BoardTheme.AMBER -> "AMBER — CLASSIC BOARD"
    BoardTheme.GREEN -> "GREEN — PHOSPHOR"
    BoardTheme.ICE -> "ICE — COOL WHITE"
    BoardTheme.RED -> "RED — LED SIGN"
    BoardTheme.WALLPAPER -> "WALLPAPER — MATERIAL YOU"
}

@BoardScreenPreview
@Composable
private fun SettingsScreenPreview() {
    PreviewBoard { SettingsScreen(state = SettingsUiState(), onAction = {}, onBack = {}) }
}

/**
 * A rider on another board. The screen is wrapped in the same theme it has selected, so the
 * checked row and the chrome around it should be the one colour — while the unchecked theme
 * rows keep previewing their own palettes.
 */
@BoardScreenPreview
@Composable
private fun GreenSettingsScreenPreview() {
    PreviewBoard(BoardTheme.GREEN) {
        SettingsScreen(
            state = SettingsUiState(
                refreshInterval = RefreshInterval.HOURLY,
                boardTheme = BoardTheme.GREEN,
                updatedAtDisplay = UpdatedAtDisplay.ELAPSED,
            ),
            onAction = {},
            onBack = {},
        )
    }
}
