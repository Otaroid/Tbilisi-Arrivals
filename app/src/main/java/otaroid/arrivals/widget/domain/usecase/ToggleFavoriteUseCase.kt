package otaroid.arrivals.widget.domain.usecase

import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.widget.WidgetRefreshScheduler

/**
 * Stars/unstars a stop and republishes the widget, so the board on the home screen
 * always matches the favorites list in the app.
 */
class ToggleFavoriteUseCase(
    private val favoritesRepository: FavoritesRepository,
    private val widgetRefreshScheduler: WidgetRefreshScheduler,
) {
    suspend operator fun invoke(stop: FavoriteStop) {
        favoritesRepository.toggle(stop)
        widgetRefreshScheduler.refreshNow()
    }
}
