package otaroid.arrivals.widget.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.provideContent
import kotlinx.coroutines.flow.first
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.widget.ui.BoardContent
import otaroid.arrivals.widget.widget.ui.widgetBoardStyles

/**
 * Renders the latest published snapshot and nothing else — the widget never fetches.
 * See [WidgetRefreshWorker] for the write side.
 */
class ArrivalsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Graph.init(context)
        val container = Graph.current
        val snapshots = container.snapshotRepository.snapshot
        // The whole settings value rather than a field of it: two of them shape the board now,
        // and the flow is already `distinctUntilChanged`, so this costs no extra recomposition.
        val settings = container.settingsRepository.settings
        val selections = container.widgetSelectionRepository.selectedStopId
        // Read both once up front so the first frame is already in the rider's colours and on
        // the stop they last toggled to, instead of repainting from the defaults a moment later.
        val currentSettings = settings.first()
        val currentSelection = selections.first()
        provideContent {
            val snapshot by snapshots.collectAsState(initial = null)
            val look by settings.collectAsState(initial = currentSettings)
            val selectedStopId by selections.collectAsState(initial = currentSelection)
            BoardContent(
                snapshot = snapshot,
                selectedStopId = selectedStopId,
                updatedAtDisplay = look.updatedAtDisplay,
                styles = remember(look.boardTheme) { widgetBoardStyles(look.boardTheme, context) },
            )
        }
    }
}
