package otaroid.arrivals.widget.widget.ui

import android.os.Build
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.wrapContentWidth
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.Text
import otaroid.arrivals.widget.R
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.StopBoard
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay
import otaroid.arrivals.widget.domain.model.WidgetSnapshot
import otaroid.arrivals.widget.domain.model.selectedIndex
import otaroid.arrivals.widget.ui.MainActivity
import otaroid.arrivals.widget.ui.format.formatClock
import otaroid.arrivals.widget.ui.preview.SampleWidgetSnapshot
import otaroid.arrivals.widget.widget.RefreshAction
import otaroid.arrivals.widget.widget.ToggleStopAction

/** The whole widget: a header rule, then either a placeholder or one stop's arrival board. */
@Composable
internal fun BoardContent(
    snapshot: WidgetSnapshot?,
    selectedStopId: String?,
    updatedAtDisplay: UpdatedAtDisplay,
    styles: WidgetBoardStyles,
) {
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(styles.background)
            .padding(10.dp),
    ) {
        BoardHeader(snapshot?.updatedAt, updatedAtDisplay, styles)
        HeaderRule(styles)
        BoardBody(snapshot, selectedStopId, styles, GlanceModifier.defaultWeight())
    }
}

@Composable
private fun BoardHeader(
    updatedAt: Long?,
    display: UpdatedAtDisplay,
    styles: WidgetBoardStyles,
) {
    Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // The title is the way into the app from a board that already has favorites — the
        // "no favorites" prompt is the only other one, and it is gone as soon as it works.
        // Padded like the footer taps, since header type on its own is a thin target.
        Text(
            "TBILISI ARRIVALS",
            style = styles.header,
            maxLines = 1,
            modifier = GlanceModifier
                .padding(vertical = 2.dp)
                .clickable(actionStartActivity<MainActivity>()),
        )
        Spacer(GlanceModifier.defaultWeight())
        // Nothing published yet, so there is no time to count from either way.
        if (updatedAt == null) {
            Text("--:--", style = styles.clock)
        } else when (display) {
            UpdatedAtDisplay.CLOCK -> Text(formatClock(updatedAt), style = styles.clock)
            UpdatedAtDisplay.ELAPSED -> ElapsedClock(updatedAt, styles.dimTint)
        }
    }
}

/**
 * The counter, and the only cell on the board the launcher draws rather than Glance.
 *
 * A widget is redrawn on refresh and on a tap, which for the rider's interval is once every
 * 15 to 60 minutes — long enough that a `MM:SS` painted as text would be wrong within a
 * second of being drawn. A `Chronometer` is ticked by whoever hosts it, so the launcher keeps
 * it honest for free: no wakeups of ours, and the "widget never fetches" rule is untouched.
 *
 * The base is on `elapsedRealtime`, which is the same clock in the launcher's process as in
 * ours, and the subtraction cancels out across a reboot — the cell reads the true age either
 * way. The format is the `Chronometer` default, which `formatElapsed` mirrors so the app
 * cannot show something different at the same moment.
 */
@Composable
private fun ElapsedClock(updatedAt: Long, tint: BoardTint) {
    val context = LocalContext.current
    val base = SystemClock.elapsedRealtime() - (System.currentTimeMillis() - updatedAt)
    val views = RemoteViews(context.packageName, R.layout.widget_elapsed_clock).apply {
        setChronometer(R.id.elapsed_clock, base, null, true)
        when (tint) {
            is BoardTint.Fixed -> setTextColor(R.id.elapsed_clock, tint.argb)
            // Handing over the id rather than the colour, so a new wallpaper recolours the
            // counter with the rest of the board instead of a refresh behind it. Only ever
            // built on Android 12+ — that is where the accents exist at all.
            is BoardTint.Resource ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setColorStateList(R.id.elapsed_clock, "setTextColor", tint.id)
                }
        }
    }
    // The width is not optional. Glance sizes a view from its `WidthModifier` and, from API
    // 33, does nothing at all when there is none — the frame around these RemoteViews keeps
    // its layout's own width and eats the whole header row, taking the corner the clock is
    // supposed to sit in with it.
    AndroidRemoteViews(views, GlanceModifier.wrapContentWidth())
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
    selectedStopId: String?,
    styles: WidgetBoardStyles,
    modifier: GlanceModifier,
) {
    val boards = snapshot?.boards.orEmpty()
    when {
        snapshot == null -> Text("LOADING…", style = styles.info)
        boards.isEmpty() -> NoFavoritesPrompt(styles)
        else -> BoardList(boards, boards.selectedIndex(selectedStopId), snapshot.updatedAt, styles, modifier)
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

/**
 * One stop at a time, in as much room as it has. Every board the worker published is already
 * in hand, so the footer's toggle only moves between them — the widget never fetches.
 */
@Composable
private fun BoardList(
    boards: List<StopBoard>,
    selected: Int,
    fetchedAt: Long,
    styles: WidgetBoardStyles,
    modifier: GlanceModifier,
) {
    LazyColumn(modifier = modifier) {
        stopBoardItems(boards[selected], fetchedAt, styles)
        item { BoardFooter(position = selected + 1, total = boards.size, styles = styles) }
    }
}

/** Everything the rider can do without opening the app: next stop, and refresh now. */
@Composable
private fun BoardFooter(position: Int, total: Int, styles: WidgetBoardStyles) {
    Row(modifier = GlanceModifier.fillMaxWidth().padding(top = 6.dp)) {
        // A single board has nowhere to toggle to, so the tap that would go nowhere is not
        // offered — the spacer keeps refresh where it has always been.
        if (total > 1) {
            FooterTap(
                // Kept short so it still fits beside REFRESH on the narrowest widget the
                // rider can resize to, in a face with no narrow glyphs.
                label = "» NEXT $position/$total",
                alignment = Alignment.CenterStart,
                action = actionRunCallback<ToggleStopAction>(),
                styles = styles,
                modifier = GlanceModifier.defaultWeight(),
            )
        } else {
            Spacer(GlanceModifier.defaultWeight())
        }
        FooterTap(
            label = "⟳ REFRESH",
            alignment = Alignment.CenterEnd,
            action = actionRunCallback<RefreshAction>(),
            styles = styles,
            modifier = GlanceModifier.defaultWeight(),
        )
    }
}

/** Half the footer wide rather than as wide as its label: caption type is a small target. */
@Composable
private fun FooterTap(
    label: String,
    alignment: Alignment,
    action: Action,
    styles: WidgetBoardStyles,
    modifier: GlanceModifier,
) {
    Box(
        modifier = modifier.padding(vertical = 2.dp).clickable(action),
        contentAlignment = alignment,
    ) {
        Text(label, style = styles.caption, maxLines = 1)
    }
}

/**
 * Widget previews run through Glance's own renderer, not the app's: the annotation below is
 * `androidx.glance.preview.Preview`, and the sizes are widget cells rather than a phone.
 * The API is experimental, so a Studio that cannot render these will still build them.
 */
private const val WIDGET_WIDTH_DP = 250
private const val WIDGET_HEIGHT_DP = 180

/** Untoggled: the nearest of the three favorites, with `1/3` on the toggle. */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = WIDGET_HEIGHT_DP)
@Composable
private fun BoardContentPreview() {
    BoardContent(
        snapshot = SampleWidgetSnapshot,
        selectedStopId = null,
        updatedAtDisplay = UpdatedAtDisplay.CLOCK,
        styles = previewStyles(BoardTheme.AMBER),
    )
}

/**
 * Toggled on one stop, and on a snapshot built without a location fix: the boards could not be
 * ranked, so none of them carries a distance.
 */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = 110)
@Composable
private fun ToggledBoardContentPreview() {
    val unranked = SampleWidgetSnapshot.boards.map { it.copy(distanceMeters = null) }
    BoardContent(
        snapshot = SampleWidgetSnapshot.copy(boards = unranked),
        selectedStopId = unranked[1].stopId,
        updatedAtDisplay = UpdatedAtDisplay.CLOCK,
        styles = previewStyles(BoardTheme.AMBER),
    )
}

/** One favorite: nothing to toggle between, so only refresh is offered. */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = WIDGET_HEIGHT_DP)
@Composable
private fun SingleBoardContentPreview() {
    BoardContent(
        snapshot = SampleWidgetSnapshot.copy(boards = SampleWidgetSnapshot.boards.take(1)),
        selectedStopId = null,
        updatedAtDisplay = UpdatedAtDisplay.CLOCK,
        styles = previewStyles(BoardTheme.AMBER),
    )
}

/** Nothing starred yet: the whole widget is a prompt to open the app. */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = 110)
@Composable
private fun EmptyBoardContentPreview() {
    BoardContent(
        snapshot = SampleWidgetSnapshot.copy(boards = emptyList()),
        selectedStopId = null,
        updatedAtDisplay = UpdatedAtDisplay.CLOCK,
        styles = previewStyles(BoardTheme.AMBER),
    )
}

/** No snapshot published yet — the only frame the widget draws without one. */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = 110)
@Composable
private fun LoadingBoardContentPreview() {
    BoardContent(
        snapshot = null,
        selectedStopId = null,
        updatedAtDisplay = UpdatedAtDisplay.CLOCK,
        styles = previewStyles(BoardTheme.AMBER),
    )
}

/**
 * The header on the elapsed setting. The counter is a `Chronometer` behind
 * `AndroidRemoteViews`, which Glance's preview renderer may leave blank — it inflates on a
 * real launcher, and the rest of the header still reads here.
 */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = WIDGET_HEIGHT_DP)
@Composable
private fun ElapsedBoardContentPreview() {
    BoardContent(
        snapshot = SampleWidgetSnapshot,
        selectedStopId = null,
        updatedAtDisplay = UpdatedAtDisplay.ELAPSED,
        styles = previewStyles(BoardTheme.AMBER),
    )
}

/** The widget follows the same setting the app does. */
@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WIDGET_WIDTH_DP, heightDp = WIDGET_HEIGHT_DP)
@Composable
private fun GreenBoardContentPreview() {
    BoardContent(
        snapshot = SampleWidgetSnapshot,
        selectedStopId = null,
        updatedAtDisplay = UpdatedAtDisplay.CLOCK,
        styles = previewStyles(BoardTheme.GREEN),
    )
}

@Composable
private fun previewStyles(theme: BoardTheme) = widgetBoardStyles(theme, LocalContext.current)
