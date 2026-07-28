package otaroid.arrivals.widget.domain.usecase

import kotlinx.coroutines.flow.first
import otaroid.arrivals.widget.domain.model.stopAfter
import otaroid.arrivals.widget.domain.repository.WidgetSelectionRepository
import otaroid.arrivals.widget.domain.repository.WidgetSnapshotRepository
import otaroid.arrivals.widget.domain.widget.WidgetUpdater

/**
 * Moves the widget on to the next stop it holds and redraws it. Nothing is fetched: the
 * published snapshot already carries every board, so a toggle only changes which one shows —
 * see [BuildWidgetSnapshotUseCase] for the side that does the fetching.
 */
class AdvanceWidgetStopUseCase(
    private val snapshotRepository: WidgetSnapshotRepository,
    private val selectionRepository: WidgetSelectionRepository,
    private val widgetUpdater: WidgetUpdater,
) {
    suspend operator fun invoke() {
        val boards = snapshotRepository.snapshot.first()?.boards.orEmpty()
        val next = boards.stopAfter(selectionRepository.selectedStopId.first()) ?: return
        selectionRepository.select(next)
        // The widget collects the selection, so a widget mid-session repaints on its own; this
        // is for the ones whose session the launcher has already torn down.
        widgetUpdater.updateAll()
    }
}
