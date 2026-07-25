package otaroid.arrivals.widget.di

import android.content.Context
import otaroid.arrivals.widget.core.SystemTimeProvider
import otaroid.arrivals.widget.data.local.StopsFileCache
import otaroid.arrivals.widget.data.location.FusedLocationRepository
import otaroid.arrivals.widget.data.remote.KtorTtcApi
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.data.remote.createTtcHttpClient
import otaroid.arrivals.widget.data.repository.DefaultArrivalsRepository
import otaroid.arrivals.widget.data.repository.DefaultFavoritesRepository
import otaroid.arrivals.widget.data.repository.DefaultStopsRepository
import otaroid.arrivals.widget.data.repository.DefaultWidgetSnapshotRepository
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.repository.LocationRepository
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.repository.WidgetSnapshotRepository
import otaroid.arrivals.widget.domain.usecase.BuildWidgetSnapshotUseCase
import otaroid.arrivals.widget.domain.usecase.LoadArrivalsUseCase
import otaroid.arrivals.widget.domain.usecase.LoadNearbyStopsUseCase
import otaroid.arrivals.widget.domain.usecase.ToggleFavoriteUseCase
import otaroid.arrivals.widget.domain.widget.WidgetRefreshScheduler
import otaroid.arrivals.widget.widget.WorkManagerWidgetRefreshScheduler

/**
 * Dependencies shared by the activity, the widget, and the refresh worker.
 * Hand-rolled on purpose — the graph is small enough that a DI framework would cost
 * more than it saves. Wire new singletons here.
 */
interface AppContainer {
    val favoritesRepository: FavoritesRepository
    val snapshotRepository: WidgetSnapshotRepository
    val widgetRefreshScheduler: WidgetRefreshScheduler
    val loadNearbyStops: LoadNearbyStopsUseCase
    val loadArrivals: LoadArrivalsUseCase
    val toggleFavorite: ToggleFavoriteUseCase
    val buildWidgetSnapshot: BuildWidgetSnapshotUseCase
}

class DefaultAppContainer(context: Context) : AppContainer {

    private val api: TtcApi by lazy { KtorTtcApi(createTtcHttpClient()) }

    private val stopsRepository: StopsRepository by lazy {
        DefaultStopsRepository(api, StopsFileCache(context, SystemTimeProvider))
    }

    private val arrivalsRepository: ArrivalsRepository by lazy { DefaultArrivalsRepository(api) }

    private val locationRepository: LocationRepository by lazy { FusedLocationRepository(context) }

    override val favoritesRepository: FavoritesRepository by lazy {
        DefaultFavoritesRepository(context)
    }

    override val snapshotRepository: WidgetSnapshotRepository by lazy {
        DefaultWidgetSnapshotRepository(context)
    }

    override val widgetRefreshScheduler: WidgetRefreshScheduler by lazy {
        WorkManagerWidgetRefreshScheduler(context)
    }

    override val loadNearbyStops: LoadNearbyStopsUseCase by lazy {
        LoadNearbyStopsUseCase(locationRepository, stopsRepository)
    }

    override val loadArrivals: LoadArrivalsUseCase by lazy {
        LoadArrivalsUseCase(arrivalsRepository)
    }

    override val toggleFavorite: ToggleFavoriteUseCase by lazy {
        ToggleFavoriteUseCase(favoritesRepository, widgetRefreshScheduler)
    }

    override val buildWidgetSnapshot: BuildWidgetSnapshotUseCase by lazy {
        BuildWidgetSnapshotUseCase(
            favoritesRepository = favoritesRepository,
            stopsRepository = stopsRepository,
            locationRepository = locationRepository,
            loadArrivals = loadArrivals,
            timeProvider = SystemTimeProvider,
        )
    }
}
