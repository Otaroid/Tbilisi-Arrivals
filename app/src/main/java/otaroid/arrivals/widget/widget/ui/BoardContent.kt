package otaroid.arrivals.widget.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.Text
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.WidgetSnapshot
import otaroid.arrivals.widget.ui.MainActivity
import otaroid.arrivals.widget.ui.format.formatClock
import otaroid.arrivals.widget.ui.preview.SampleWidgetSnapshot
import otaroid.arrivals.widget.widget.RefreshAction

/** The whole widget: a header rule, then either a placeholder or the arrival boards. */
@Composable
internal fun BoardContent(snapshot: WidgetSnapshot?, styles: WidgetBoardStyles) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(styles.background)
            .padding(10.dp),
    ) {
        BoardHeader(snapshot?.updatedAt, styles)
        HeaderRule(styles)
        BoardBody(snapshot, styles, GlanceModifier.defaultWeight())
    }
}

@Composable
private fun BoardHeader(updatedAt: Long?, styles: WidgetBoardStyles) {
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Text("TBILISI ARRIVALS", style = styles.header)
        Spacer(GlanceModifier.defaultWeight())
        Text(updatedAt?.let(::formatClock) ?: "--:--", style = styles.clock)
    }
}

@Composable
private fun HeaderRule(styles: WidgetBoardStyles) {
    Spacer(GlanceModifier.height(4.dp))
    Box(GlanceModifier.fillMaxWidth().height(1.dp).background(styles.grid)) {}
    Spacer(GlanceModifier.height(4.dp))
}

@Composable
private fun BoardBody(
    snapshot: WidgetSnapshot?,
    styles: WidgetBoardStyles,
    modifier: GlanceModifier,
) {
    when {
        snapshot == null -> Text("LOADING…", style = styles.info)
        snapshot.boards.isEmpty() -> NoFavoritesPrompt(styles)
        else -> BoardList(snapshot, styles, modifier)
    }
}

@Composable
private fun NoFavoritesPrompt(styles: WidgetBoardStyles) {
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Text("NO FAVORITE STOPS", style = styles.emptyTitle)
        Spacer(GlanceModifier.height(2.dp))
        Text("TAP TO PICK NEARBY STOPS", style = styles.caption)
    }
}

@Composable
private fun BoardList(
    snapshot: WidgetSnapshot,
    styles: WidgetBoardStyles,
    modifier: GlanceModifier,
) {
    LazyColumn(modifier = modifier) {
        snapshot.boards.forEach { board -> stopBoardItems(board, styles) }
        item { RefreshFooter(styles) }
    }
}

@Composable
private fun RefreshFooter(styles: WidgetBoardStyles) {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clickable(actionRunCallback<RefreshAction>()),
    ) {
        Spacer(GlanceModifier.defaultWeight())
        Text("⟳ REFRESH", style = styles.caption)
    }
}

/**
 * Widget previews run through Glance's own renderer, not the app's: the annotation below is
 * `androidx.glance.preview.Preview`, and the sizes are widget cells rather than a phone.
 * The API is experimental, so a Studio that cannot render these will still build them.
 */
private const val WIDGET_WIDTH_DP = 250
private const val WIDGET_HEIGHT_DP = 220

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = WIDGET_HEIGHT_DP)
@Composable
private fun BoardContentPreview() {
    BoardContent(SampleWidgetSnapshot, previewStyles(BoardTheme.AMBER))
}

/** Nothing starred yet: the whole widget is a prompt to open the app. */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = 110)
@Composable
private fun EmptyBoardContentPreview() {
    BoardContent(SampleWidgetSnapshot.copy(boards = emptyList()), previewStyles(BoardTheme.AMBER))
}

/** No snapshot published yet — the only frame the widget draws without one. */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = 110)
@Composable
private fun LoadingBoardContentPreview() {
    BoardContent(snapshot = null, styles = previewStyles(BoardTheme.AMBER))
}

/** The widget follows the same setting the app does. */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = WIDGET_HEIGHT_DP)
@Composable
private fun GreenBoardContentPreview() {
    BoardContent(SampleWidgetSnapshot, previewStyles(BoardTheme.GREEN))
}

@Composable
private fun previewStyles(theme: BoardTheme) = widgetBoardStyles(theme, LocalContext.current)
