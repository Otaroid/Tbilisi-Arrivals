package otaroid.arrivals.widget.di

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.trips.TripAlerts
import otaroid.arrivals.widget.core.SystemTimeProvider
import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.data.ai.GeminiNanoAssistant
import otaroid.arrivals.widget.data.local.StopsFileCache
import otaroid.arrivals.widget.data.location.FusedLocationRepository
import otaroid.arrivals.widget.data.remote.KtorTtcApi
import otaroid.arrivals.widget.data.remote.TtcApi
import otaroid.arrivals.widget.BuildConfig
import otaroid.arrivals.widget.data.remote.KtorOsmApi
import otaroid.arrivals.widget.data.remote.OsmApi
import otaroid.arrivals.widget.data.remote.createOsmHttpClient
import otaroid.arrivals.widget.data.remote.createTtcHttpClient
import otaroid.arrivals.widget.data.repository.DefaultAccuracyRepository
import otaroid.arrivals.widget.data.repository.DefaultArrivalsRepository
import otaroid.arrivals.widget.data.repository.DefaultFavoritesRepository
import otaroid.arrivals.widget.data.repository.DefaultPlacesRepository
import otaroid.arrivals.widget.data.repository.DefaultSettingsRepository
import otaroid.arrivals.widget.data.repository.DefaultStopsRepository
import otaroid.arrivals.widget.data.repository.DefaultBusTrackerRepository
import otaroid.arrivals.widget.data.repository.DefaultTripPlannerRepository
import otaroid.arrivals.widget.data.repository.NominatimGeocoderRepository
import otaroid.arrivals.widget.data.repository.OsmWalkRouterRepository
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.usecase.PlanTripUseCase
import otaroid.arrivals.widget.data.repository.DefaultWidgetSelectionRepository
import otaroid.arrivals.widget.data.repository.DefaultWidgetSnapshotRepository
import otaroid.arrivals.widget.domain.repository.AccuracyRepository
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository
import otaroid.arrivals.widget.domain.repository.AssistantRepository
import otaroid.arrivals.widget.domain.repository.BusTrackerRepository
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.repository.LocationRepository
import otaroid.arrivals.widget.domain.repository.PlacesRepository
import otaroid.arrivals.widget.domain.repository.SettingsRepository
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.repository.WidgetSelectionRepository
import otaroid.arrivals.widget.domain.repository.WidgetSnapshotRepository
import otaroid.arrivals.widget.domain.usecase.AdvanceWidgetStopUseCase
import otaroid.arrivals.widget.domain.usecase.AskTripUseCase
import otaroid.arrivals.widget.domain.usecase.BuildWidgetSnapshotUseCase
import otaroid.arrivals.widget.domain.usecase.LoadArrivalsUseCase
import otaroid.arrivals.widget.domain.usecase.LoadMapStopsUseCase
import otaroid.arrivals.widget.domain.usecase.LoadNearbyStopsUseCase
import otaroid.arrivals.widget.domain.usecase.RenameFavoriteUseCase
import otaroid.arrivals.widget.domain.usecase.RefreshRoutedWalksUseCase
import otaroid.arrivals.widget.domain.usecase.ResolveWalkUseCase
import otaroid.arrivals.widget.domain.usecase.BusObserver
import otaroid.arrivals.widget.domain.usecase.TrackBusesUseCase
import otaroid.arrivals.widget.domain.usecase.SecondOpinionUseCase
import otaroid.arrivals.widget.domain.usecase.SummarizeBoardUseCase
import otaroid.arrivals.widget.domain.usecase.ToggleFavoriteUseCase
import otaroid.arrivals.widget.domain.widget.WidgetRefreshScheduler
import otaroid.arrivals.widget.domain.widget.WidgetUpdater
import otaroid.arrivals.widget.session.LeaveSession
import otaroid.arrivals.widget.widget.GlanceWidgetUpdater
import otaroid.arrivals.widget.widget.WorkManagerWidgetRefreshScheduler

/**
 * Dependencies shared by the activity, the widget, and the refresh worker.
 * Hand-rolled on purpose — the graph is small enough that a DI framework would cost
 * more than it saves. Wire new singletons here.
 */
interface AppContainer {
    /**
     * Starts loading the stop list before the UI asks for it. Called from the activity, not
     * from `Application.onCreate`, because a widget update wakes the process too and only a
     * user opening the app is certain to need the list.
     */
    fun prewarmStops()

    /**
     * Outlives any one screen or receiver callback. For work that has to finish after the
     * caller is gone — a broadcast receiver reading a setting, say — not for anything a
     * ViewModel scope could own.
     */
    val applicationScope: CoroutineScope

    val timeProvider: TimeProvider
    val favoritesRepository: FavoritesRepository
    val placesRepository: PlacesRepository
    val locationRepository: LocationRepository
    val resolveWalk: ResolveWalkUseCase

    /** Route structure and live buses for the tracker screen; cached per process. */
    val busTracker: BusTrackerRepository

    val trackBuses: TrackBusesUseCase

    /** How predictions have turned out, and the watcher that finds out. */
    val accuracyRepository: AccuracyRepository
    val busObserver: BusObserver

    /** Fills in OSM-routed walks. App scope only — never the widget worker or alarms. */
    val refreshRoutedWalks: RefreshRoutedWalksUseCase

    val planTrip: PlanTripUseCase

    /** Gemini Nano, on the phone. Foreground only — never from the widget, worker or a service. */
    val assistant: AssistantRepository
    val askTrip: AskTripUseCase
    val summarizeBoard: SummarizeBoardUseCase
    val secondOpinion: SecondOpinionUseCase

    /** Plans [tripId] right now, schedule or not, and posts what it found. */
    fun checkTripNow(tripId: String)

    /** The whole network's stops, or empty when neither the cache nor the gateway has them. */
    suspend fun stops(): List<Stop>

    /** The running `GO`, if any. Written only by the session service. */
    val leaveSession: MutableStateFlow<LeaveSession?>
    val settingsRepository: SettingsRepository
    val snapshotRepository: WidgetSnapshotRepository
    val widgetSelectionRepository: WidgetSelectionRepository
    val widgetRefreshScheduler: WidgetRefreshScheduler
    val widgetUpdater: WidgetUpdater
    val loadNearbyStops: LoadNearbyStopsUseCase
    val loadMapStops: LoadMapStopsUseCase
    val loadArrivals: LoadArrivalsUseCase
    val toggleFavorite: ToggleFavoriteUseCase
    val renameFavorite: RenameFavoriteUseCase
    val buildWidgetSnapshot: BuildWidgetSnapshotUseCase
    val advanceWidgetStop: AdvanceWidgetStopUseCase
}

class DefaultAppContainer(context: Context) : AppContainer {

    private val api: TtcApi by lazy { KtorTtcApi(createTtcHttpClient()) }

    private val osmApi: OsmApi by lazy {
        KtorOsmApi(createOsmHttpClient("${BuildConfig.APPLICATION_ID}/${BuildConfig.VERSION_NAME}"))
    }

    override val applicationScope: CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val timeProvider: TimeProvider = SystemTimeProvider

    private val stopsRepository: StopsRepository by lazy {
        DefaultStopsRepository(api, StopsFileCache(context, timeProvider))
    }

    private val arrivalsRepository: ArrivalsRepository by lazy { DefaultArrivalsRepository(api) }

    override val locationRepository: LocationRepository by lazy { FusedLocationRepository(context) }

    override fun prewarmStops() = stopsRepository.prewarm()

    override val favoritesRepository: FavoritesRepository by lazy {
        DefaultFavoritesRepository(context)
    }

    override val leaveSession = MutableStateFlow<LeaveSession?>(null)

    private val tripPlanner by lazy { DefaultTripPlannerRepository(api) }

    override val planTrip: PlanTripUseCase by lazy {
        PlanTripUseCase(placesRepository, stopsRepository, tripPlanner, accuracyRepository)
    }

    override val assistant: AssistantRepository by lazy { GeminiNanoAssistant(applicationScope) }

    override val askTrip: AskTripUseCase by lazy {
        AskTripUseCase(
            assistant,
            placesRepository,
            stopsRepository,
            NominatimGeocoderRepository(osmApi),
            locationRepository,
            tripPlanner,
            timeProvider,
        )
    }

    override val summarizeBoard: SummarizeBoardUseCase by lazy { SummarizeBoardUseCase(assistant) }

    override val secondOpinion: SecondOpinionUseCase by lazy { SecondOpinionUseCase(assistant) }

    private val appContext = context.applicationContext

    override fun checkTripNow(tripId: String) {
        applicationScope.launch { TripAlerts.check(appContext, tripId, manual = true) }
    }

    override suspend fun stops(): List<Stop> = stopsRepository.stops().getOrNull().orEmpty()

    override val placesRepository: PlacesRepository by lazy { DefaultPlacesRepository(context) }

    override val resolveWalk: ResolveWalkUseCase by lazy {
        ResolveWalkUseCase(placesRepository, stopsRepository)
    }

    override val busTracker: BusTrackerRepository by lazy { DefaultBusTrackerRepository(api) }

    override val accuracyRepository: AccuracyRepository by lazy { DefaultAccuracyRepository(context) }

    override val busObserver: BusObserver by lazy { BusObserver(accuracyRepository) }

    override val trackBuses: TrackBusesUseCase by lazy {
        TrackBusesUseCase(busTracker, arrivalsRepository, busObserver, timeProvider)
    }

    override val refreshRoutedWalks: RefreshRoutedWalksUseCase by lazy {
        RefreshRoutedWalksUseCase(placesRepository, favoritesRepository, stopsRepository, OsmWalkRouterRepository(osmApi))
    }

    override val settingsRepository: SettingsRepository by lazy {
        DefaultSettingsRepository(context)
    }

    override val snapshotRepository: WidgetSnapshotRepository by lazy {
        DefaultWidgetSnapshotRepository(context)
    }

    override val widgetSelectionRepository: WidgetSelectionRepository by lazy {
        DefaultWidgetSelectionRepository(context)
    }

    override val widgetRefreshScheduler: WidgetRefreshScheduler by lazy {
        WorkManagerWidgetRefreshScheduler(context)
    }

    override val widgetUpdater: WidgetUpdater by lazy { GlanceWidgetUpdater(context) }

    override val loadNearbyStops: LoadNearbyStopsUseCase by lazy {
        LoadNearbyStopsUseCase(locationRepository, stopsRepository)
    }

    override val loadMapStops: LoadMapStopsUseCase by lazy {
        LoadMapStopsUseCase(locationRepository, stopsRepository)
    }

    override val loadArrivals: LoadArrivalsUseCase by lazy {
        LoadArrivalsUseCase(arrivalsRepository)
    }

    override val toggleFavorite: ToggleFavoriteUseCase by lazy {
        ToggleFavoriteUseCase(favoritesRepository, widgetRefreshScheduler)
    }

    override val renameFavorite: RenameFavoriteUseCase by lazy {
        RenameFavoriteUseCase(favoritesRepository, widgetRefreshScheduler)
    }

    override val buildWidgetSnapshot: BuildWidgetSnapshotUseCase by lazy {
        BuildWidgetSnapshotUseCase(
            favoritesRepository = favoritesRepository,
            stopsRepository = stopsRepository,
            locationRepository = locationRepository,
            loadArrivals = loadArrivals,
            placesRepository = placesRepository,
            resolveWalk = resolveWalk,
            accuracy = accuracyRepository,
            timeProvider = timeProvider,
        )
    }

    override val advanceWidgetStop: AdvanceWidgetStopUseCase by lazy {
        AdvanceWidgetStopUseCase(snapshotRepository, widgetSelectionRepository, widgetUpdater)
    }
}
