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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.ui.format.formatClock
import otaroid.arrivals.widget.ui.main.BoardStatus
import otaroid.arrivals.widget.ui.main.BoardTab
import otaroid.arrivals.widget.ui.preview.BoardPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleUpdatedAt
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme

/** How long one turn of the refresh glyph takes while a load is in flight. */
private const val SPIN_MILLIS = 900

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
fun BoardTopBar(status: BoardStatus, onRefresh: () -> Unit, onOpenSettings: () -> Unit) {
    BoardBar {
        Text("TBILISI ARRIVALS", style = ArrivalsTheme.styles.title)
        Spacer(Modifier.weight(1f))
        UpdatedAtLabel(status.updatedAt)
        RefreshButton(status.isRefreshing, onRefresh)
        SettingsButton(onOpenSettings)
    }
}

@Composable
private fun SettingsButton(onOpenSettings: () -> Unit) {
    IconButton(onClick = onOpenSettings) {
        Text("⚙", style = ArrivalsTheme.styles.glyph)
    }
}

/** Always on screen: a board that has never loaded reads `UPD --:--`, same as the widget. */
@Composable
private fun UpdatedAtLabel(updatedAt: Long?) {
    Text("UPD ${updatedAt?.let(::formatClock) ?: "--:--"}", style = ArrivalsTheme.styles.caption)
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
 * Settled over mid-refresh. The spin itself is an animation, so a static render shows the
 * glyph at rest either way — run the preview interactive to see it turn.
 */
@BoardPreview
@Composable
private fun BoardTopBarPreview() {
    PreviewBoard {
        Column {
            BoardTopBar(
                status = BoardStatus(updatedAt = SampleUpdatedAt),
                onRefresh = {},
                onOpenSettings = {},
            )
            BoardTopBar(
                status = BoardStatus(isRefreshing = true),
                onRefresh = {},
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
