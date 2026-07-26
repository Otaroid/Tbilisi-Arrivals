package otaroid.arrivals.widget.domain.usecase

import otaroid.arrivals.widget.domain.model.toCustomName
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.widget.WidgetRefreshScheduler

/**
 * Relabels a favorite and republishes the widget, so the home-screen board carries the
 * rider's own name for the stop as soon as it is set.
 */
class RenameFavoriteUseCase(
    private val favoritesRepository: FavoritesRepository,
    private val widgetRefreshScheduler: WidgetRefreshScheduler,
) {
    /** A blank [name] drops the label and goes back to the official stop name. */
    suspend operator fun invoke(stopId: String, name: String) {
        favoritesRepository.rename(stopId, name.toCustomName())
        widgetRefreshScheduler.refreshNow()
    }
}
