package otaroid.arrivals.widget.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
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
import androidx.glance.text.Text
import otaroid.arrivals.widget.domain.model.WidgetSnapshot
import otaroid.arrivals.widget.ui.MainActivity
import otaroid.arrivals.widget.ui.format.formatClock
import otaroid.arrivals.widget.ui.theme.BoardColors
import otaroid.arrivals.widget.widget.RefreshAction

/** The whole widget: a header rule, then either a placeholder or the arrival boards. */
@Composable
fun BoardContent(snapshot: WidgetSnapshot?) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(BoardColors.Black)
            .padding(10.dp),
    ) {
        BoardHeader(snapshot?.updatedAt)
        HeaderRule()
        BoardBody(snapshot, GlanceModifier.defaultWeight())
    }
}

@Composable
private fun BoardHeader(updatedAt: Long?) {
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Text("TBILISI ARRIVALS", style = WidgetTextStyles.Header)
        Spacer(GlanceModifier.defaultWeight())
        Text(updatedAt?.let(::formatClock) ?: "--:--", style = WidgetTextStyles.Clock)
    }
}

@Composable
private fun HeaderRule() {
    Spacer(GlanceModifier.height(4.dp))
    Box(GlanceModifier.fillMaxWidth().height(1.dp).background(BoardColors.GridLine)) {}
    Spacer(GlanceModifier.height(4.dp))
}

@Composable
private fun BoardBody(snapshot: WidgetSnapshot?, modifier: GlanceModifier) {
    when {
        snapshot == null -> Text("LOADING…", style = WidgetTextStyles.Info)
        snapshot.boards.isEmpty() -> NoFavoritesPrompt()
        else -> BoardList(snapshot, modifier)
    }
}

@Composable
private fun NoFavoritesPrompt() {
    Column(
        modifier = GlanceModifier
            .fillMaxWidth()
            .clickable(actionStartActivity<MainActivity>()),
    ) {
        Text("NO FAVORITE STOPS", style = WidgetTextStyles.EmptyTitle)
        Spacer(GlanceModifier.height(2.dp))
        Text("TAP TO PICK NEARBY STOPS", style = WidgetTextStyles.Caption)
    }
}

@Composable
private fun BoardList(snapshot: WidgetSnapshot, modifier: GlanceModifier) {
    LazyColumn(modifier = modifier) {
        snapshot.boards.forEach { board -> stopBoardItems(board) }
        item { RefreshFooter() }
    }
}

@Composable
private fun RefreshFooter() {
    Row(
        modifier = GlanceModifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .clickable(actionRunCallback<RefreshAction>()),
    ) {
        Spacer(GlanceModifier.defaultWeight())
        Text("⟳ REFRESH", style = WidgetTextStyles.Caption)
    }
}
