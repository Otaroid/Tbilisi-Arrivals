package otaroid.arrivals.widget

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import otaroid.arrivals.widget.core.TimeProvider
import otaroid.arrivals.widget.domain.model.AppSettings
import otaroid.arrivals.widget.domain.model.Arrival
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.NearbyStop
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.model.Stop
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay
import otaroid.arrivals.widget.domain.repository.ArrivalsRepository
import otaroid.arrivals.widget.domain.repository.AssistantRepository
import otaroid.arrivals.widget.domain.repository.FavoritesRepository
import otaroid.arrivals.widget.domain.repository.LocationRepository
import otaroid.arrivals.widget.domain.repository.SettingsRepository
import otaroid.arrivals.widget.domain.repository.StopsRepository
import otaroid.arrivals.widget.domain.usecase.LoadArrivalsUseCase
import otaroid.arrivals.widget.domain.usecase.LoadNearbyStopsUseCase
import otaroid.arrivals.widget.domain.usecase.RenameFavoriteUseCase
import otaroid.arrivals.widget.domain.usecase.SummarizeBoardUseCase
import otaroid.arrivals.widget.domain.usecase.ToggleFavoriteUseCase
import otaroid.arrivals.widget.domain.widget.WidgetRefreshScheduler
import otaroid.arrivals.widget.ui.main.BoardTab
import otaroid.arrivals.widget.ui.main.MainAction
import otaroid.arrivals.widget.ui.main.MainViewModel

private const val LOAD_TIME = 1_700_000_000_000L

/** What the header clock and the pull indicators are driven by, per board. */
@OptIn(ExperimentalCoroutinesApi::class)
class RefreshStatusTest {

    private val dispatcher = StandardTestDispatcher()
    private var now = LOAD_TIME
    private val favoritesRepository = FakeFavoritesRepository()
    private val arrivalsRepository = FakeArrivalsRepository()
    private val stopsRepository = FakeStopsRepository()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `nearby is only stamped once every stop on it has come back`() = runTest {
        arrivalsRepository.gate = CompletableDeferred()
        val viewModel = viewModel()

        viewModel.onAction(MainAction.LocationPermissionResolved)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.nearbyStatus.isRefreshing)
        assertNull(viewModel.state.value.nearbyStatus.updatedAt)

        arrivalsRepository.gate?.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.nearbyStatus.isRefreshing)
        assertEquals(LOAD_TIME, viewModel.state.value.nearbyStatus.updatedAt)
    }

    @Test
    fun `each board keeps its own update time`() = runTest {
        favoritesRepository.favorites.value = listOf(FavoriteStop("1", "1", "STOP ONE"))
        val viewModel = viewModel()

        viewModel.onAction(MainAction.LocationPermissionResolved)
        advanceUntilIdle()
        now = LOAD_TIME + 60_000L
        viewModel.onAction(MainAction.SelectTab(BoardTab.FAVORITES))
        viewModel.onAction(MainAction.Refresh)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(LOAD_TIME, state.nearbyStatus.updatedAt)
        assertEquals(LOAD_TIME + 60_000L, state.favoritesStatus.updatedAt)
        assertEquals(state.favoritesStatus, state.status)
    }

    @Test
    fun `a failed nearby load stops refreshing without stamping a time`() = runTest {
        stopsRepository.failing = true
        val viewModel = viewModel()

        viewModel.onAction(MainAction.LocationPermissionResolved)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.nearbyStatus.isRefreshing)
        assertNull(viewModel.state.value.nearbyStatus.updatedAt)
    }

    @Test
    fun `an open board reloads itself quietly once its arrivals are a minute old`() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(MainAction.LocationPermissionResolved)
        advanceUntilIdle()
        val loadsBefore = arrivalsRepository.loads

        now = LOAD_TIME + 59_000L
        viewModel.onAction(MainAction.RefreshIfStale)
        advanceUntilIdle()
        assertEquals(loadsBefore, arrivalsRepository.loads)

        arrivalsRepository.gate = CompletableDeferred()
        now = LOAD_TIME + 60_000L
        viewModel.onAction(MainAction.RefreshIfStale)
        advanceUntilIdle()
        // Mid-load, but no spinner: and a second tick does not restart it.
        assertFalse(viewModel.state.value.nearbyStatus.isRefreshing)
        viewModel.onAction(MainAction.RefreshIfStale)
        arrivalsRepository.gate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(loadsBefore + 1, arrivalsRepository.loads)
        assertEquals(LOAD_TIME + 60_000L, viewModel.state.value.nearbyStatus.updatedAt)
    }

    private fun viewModel() = MainViewModel(
        favoritesRepository = favoritesRepository,
        loadNearbyStops = LoadNearbyStopsUseCase(FakeLocationRepository(), stopsRepository),
        loadArrivals = LoadArrivalsUseCase(arrivalsRepository),
        toggleFavoriteUseCase = ToggleFavoriteUseCase(
            favoritesRepository,
            NoopRefreshScheduler(),
        ),
        renameFavoriteUseCase = RenameFavoriteUseCase(
            favoritesRepository,
            NoopRefreshScheduler(),
        ),
        settingsRepository = FakeSettingsRepository(),
        timeProvider = TimeProvider { now },
        assistant = NoAssistant,
        summarizeBoard = SummarizeBoardUseCase(NoAssistant),
    )

    /** A phone without Gemini Nano: no ask row, no summary line. */
    private object NoAssistant : AssistantRepository {
        override suspend fun isSupported() = false

        override suspend fun ask(prompt: String, maxOutputTokens: Int): String? = null
    }

    private class FakeFavoritesRepository : FavoritesRepository {
        override val favorites = MutableStateFlow<List<FavoriteStop>>(emptyList())

        override suspend fun toggle(stop: FavoriteStop) {
            val current = favorites.value
            favorites.value =
                if (current.any { it.id == stop.id }) current.filterNot { it.id == stop.id }
                else current + stop
        }

        override suspend fun rename(stopId: String, customName: String?) {
            favorites.value = favorites.value.map {
                if (it.id == stopId) it.copy(customName = customName) else it
            }
        }
    }

    private class FakeArrivalsRepository : ArrivalsRepository {
        /** Held open to keep a board mid-load. */
        var gate: CompletableDeferred<Unit>? = null
        var loads = 0
            private set

        override suspend fun arrivals(
            stopId: String,
            forceRefresh: Boolean,
        ): Result<List<Arrival>> {
            loads++
            gate?.await()
            return Result.success(
                listOf(Arrival(stopId, "SOMEWHERE", isRealtime = true, waitMinutes = 3)),
            )
        }
    }

    private class FakeStopsRepository : StopsRepository {
        var failing = false

        override fun prewarm() = Unit

        override suspend fun stops(forceRefresh: Boolean): Result<List<Stop>> = result()

        override suspend fun nearby(
            origin: Coordinates,
            limit: Int,
        ): Result<List<NearbyStop>> = result().map { stops ->
            stops.map { NearbyStop(it, distanceMeters = 100.0) }
        }

        private fun result(): Result<List<Stop>> =
            if (failing) Result.failure(IllegalStateException("GATEWAY DOWN"))
            else Result.success(listOf(Stop("1", "1", "STOP ONE", Coordinates.TBILISI_CENTER)))
    }

    private class FakeLocationRepository : LocationRepository {
        override suspend fun currentCoordinates(): Coordinates? = Coordinates.TBILISI_CENTER
    }

    /** The header's own setting; nothing here writes to it, so the stored defaults will do. */
    private class FakeSettingsRepository : SettingsRepository {
        override val settings = MutableStateFlow(AppSettings())

        override suspend fun setRefreshInterval(interval: RefreshInterval) = Unit

        override suspend fun setBoardTheme(theme: BoardTheme) = Unit

        override suspend fun setUpdatedAtDisplay(display: UpdatedAtDisplay) = Unit
    }

    private class NoopRefreshScheduler : WidgetRefreshScheduler {
        override fun refreshNow() = Unit

        override fun schedulePeriodic(interval: RefreshInterval) = Unit

        override suspend fun reschedulePeriodic(interval: RefreshInterval) = Unit

        override fun cancelPeriodic() = Unit
    }
}
