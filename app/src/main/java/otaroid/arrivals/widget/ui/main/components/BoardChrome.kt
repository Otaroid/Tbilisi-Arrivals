package otaroid.arrivals.widget.ui.main.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay
import otaroid.arrivals.widget.ui.format.formatClock
import otaroid.arrivals.widget.ui.format.formatElapsed
import otaroid.arrivals.widget.ui.main.BoardStatus
import otaroid.arrivals.widget.ui.main.BoardTab
import otaroid.arrivals.widget.ui.preview.BoardPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleUpdatedAt
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme

/** How long one turn of the refresh glyph takes while a load is in flight. */
private const val SPIN_MILLIS = 900

/** The elapsed cell counts in whole seconds, so there is nothing to gain from a finer tick. */
private const val TICK_MILLIS = 1_000L

/** `01:23` — what an elapsed cell shows in a preview, which cannot count real time. */
private const val PREVIEW_ELAPSED_MILLIS = 83_000L

/** Breathing room around board cards, on top of whatever the system bars claim. */
private val ListSpacing = 16.dp

/**
 * Content padding for a board list. The bottom inset belongs here rather than around the list
 * so the last card can be scrolled clear of the navigation bar while the list still paints
 * edge to edge.
 */
@Composable
fun boardListPadding(): PaddingValues {
    val bottomInset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    return PaddingValues(
        start = ListSpacing,
        top = ListSpacing,
        end = ListSpacing,
        bottom = ListSpacing + bottomInset,
    )
}

/**
 * The strip above a board. A plain Row, not a TopAppBar, so the status bar inset is on us.
 * [startPadding] drops to the button inset on a screen whose bar opens with an icon.
 */
@Composable
fun BoardBar(
    startPadding: Dp = 16.dp,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                )
            )
            .padding(start = startPadding, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
fun BoardTopBar(
    status: BoardStatus,
    updatedAtDisplay: UpdatedAtDisplay,
    onRefresh: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    BoardBar {
        Text("TBILISI ARRIVALS", style = ArrivalsTheme.styles.title)
        Spacer(Modifier.weight(1f))
        UpdatedAtLabel(status.updatedAt, updatedAtDisplay)
        RefreshButton(status.isRefreshing, onRefresh)
        MapButton(onOpenMap)
        SettingsButton(onOpenSettings)
    }
}

/** Between the refresh and the gear: what the board lists, laid out where it stands. */
@Composable
private fun MapButton(onOpenMap: () -> Unit) {
    IconButton(onClick = onOpenMap) {
        Text("⌖", style = ArrivalsTheme.styles.glyph)
    }
}

@Composable
private fun SettingsButton(onOpenSettings: () -> Unit) {
    IconButton(onClick = onOpenSettings) {
        Text("⚙", style = ArrivalsTheme.styles.glyph)
    }
}

/**
 * Always on screen: a board that has never loaded reads `--:--` under either setting, same
 * as the widget. The counter carries no label of its own — it is the cell that moves, which
 * is what tells it apart from a clock.
 */
@Composable
private fun UpdatedAtLabel(updatedAt: Long?, display: UpdatedAtDisplay) {
    val text = when (display) {
        UpdatedAtDisplay.CLOCK -> "UPD ${updatedAt?.let(::formatClock) ?: "--:--"}"
        // Composed only in this branch, so a board on the clock ticks nothing.
        UpdatedAtDisplay.ELAPSED -> updatedAt?.let { elapsedSince(it) } ?: "--:--"
    }
    Text(text, style = ArrivalsTheme.styles.caption)
}

/**
 * [since] as a live `MM:SS`, re-read on each whole second so the cell flips with the clock
 * rather than a fraction after it.
 *
 * A preview is fixed on purpose, and counting from a sample timestamp to today would render
 * hours of it, so under inspection the cell counts from a fixed offset instead.
 */
@Composable
private fun elapsedSince(since: Long): String {
    if (LocalInspectionMode.current) return formatElapsed(since, since + PREVIEW_ELAPSED_MILLIS)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(since) {
        while (true) {
            delay(TICK_MILLIS - System.currentTimeMillis() % TICK_MILLIS)
            now = System.currentTimeMillis()
        }
    }
    return formatElapsed(since, now)
}

/**
 * The tap target is the button's 48dp box rather than the glyph itself, and a refresh already
 * running disables it instead of restarting from scratch.
 */
@Composable
private fun RefreshButton(isRefreshing: Boolean, onRefresh: () -> Unit) {
    IconButton(onClick = onRefresh, enabled = !isRefreshing) {
        Text(
            "⟳",
            style = ArrivalsTheme.styles.glyph,
            modifier = Modifier.spinWhile(isRefreshing),
        )
    }
}

/** Composed away when idle, so a settled board animates nothing. */
@Composable
private fun Modifier.spinWhile(spinning: Boolean): Modifier {
    if (!spinning) return this
    val angle by rememberInfiniteTransition(label = "refresh").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(SPIN_MILLIS, easing = LinearEasing)),
        label = "refreshAngle",
    )
    return graphicsLayer { rotationZ = angle }
}

@Composable
fun BoardTabs(
    selected: BoardTab,
    favoriteCount: Int,
    onSelect: (BoardTab) -> Unit,
) {
    PrimaryTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = ArrivalsTheme.palette.background,
        contentColor = ArrivalsTheme.palette.text,
    ) {
        BoardTabItem("NEARBY", selected == BoardTab.NEARBY) { onSelect(BoardTab.NEARBY) }
        BoardTabItem("FAVORITES ($favoriteCount)", selected == BoardTab.FAVORITES) {
            onSelect(BoardTab.FAVORITES)
        }
    }
}

@Composable
private fun BoardTabItem(label: String, isSelected: Boolean, onClick: () -> Unit) {
    Tab(selected = isSelected, onClick = onClick, text = { LedLabel(label) })
}

@Composable
fun LedLabel(text: String) {
    Text(text, style = ArrivalsTheme.styles.tab, maxLines = 1)
}

/**
 * Settled over mid-refresh, then the same bar on the elapsed setting. The spin and the
 * counter are both animations, so a static render shows the glyph at rest and the counter at
 * its fixed preview offset — run the preview interactive to see either one move.
 */
@BoardPreview
@Composable
private fun BoardTopBarPreview() {
    PreviewBoard {
        Column {
            BoardTopBar(
                status = BoardStatus(updatedAt = SampleUpdatedAt),
                updatedAtDisplay = UpdatedAtDisplay.CLOCK,
                onRefresh = {},
                onOpenMap = {},
                onOpenSettings = {},
            )
            BoardTopBar(
                status = BoardStatus(isRefreshing = true),
                updatedAtDisplay = UpdatedAtDisplay.CLOCK,
                onRefresh = {},
                onOpenMap = {},
                onOpenSettings = {},
            )
            BoardTopBar(
                status = BoardStatus(updatedAt = SampleUpdatedAt),
                updatedAtDisplay = UpdatedAtDisplay.ELAPSED,
                onRefresh = {},
                onOpenMap = {},
                onOpenSettings = {},
            )
            // Never loaded: `--:--` either way, so neither setting has a blank cell.
            BoardTopBar(
                status = BoardStatus(),
                updatedAtDisplay = UpdatedAtDisplay.ELAPSED,
                onRefresh = {},
                onOpenMap = {},
                onOpenSettings = {},
            )
        }
    }
}

/** Both tabs selected in turn: the indicator is the only thing that should move. */
@BoardPreview
@Composable
private fun BoardTabsPreview() {
    PreviewBoard {
        Column {
            BoardTabs(selected = BoardTab.NEARBY, favoriteCount = 2, onSelect = {})
            BoardTabs(selected = BoardTab.FAVORITES, favoriteCount = 2, onSelect = {})
        }
    }
}
