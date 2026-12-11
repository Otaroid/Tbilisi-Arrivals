package otaroid.arrivals.widget.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.ui.main.components.BoardTabs
import otaroid.arrivals.widget.ui.main.components.BoardTopBar
import otaroid.arrivals.widget.ui.main.components.FavoritesBoard
import otaroid.arrivals.widget.ui.main.components.NearbyBoard
import otaroid.arrivals.widget.ui.main.components.RenameStopDialog
import otaroid.arrivals.widget.ui.main.components.RoutePickerDialog
import otaroid.arrivals.widget.ui.permission.rememberLocationPermissionRequest
import otaroid.arrivals.widget.ui.preview.BoardScreenPreview
import otaroid.arrivals.widget.ui.preview.BoardThemeProvider
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleBoardSummary
import otaroid.arrivals.widget.ui.preview.SampleFavoritesBoardState
import otaroid.arrivals.widget.ui.preview.SampleNearbyBoardState
import otaroid.arrivals.widget.ui.preview.SampleRoutePicker
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme

/** How often the on-screen board asks whether its arrivals have gone stale. */
private const val STALE_CHECK_MILLIS = 15_000L

/** Stateful entry point: owns the ViewModel and the permission prompt. */
@Composable
fun MainRoute(
    onOpenMap: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAsk: () -> Unit,
    onTrack: (stopId: String, stopName: String, routeName: String) -> Unit,
    viewModel: MainViewModel = viewModel(factory = MainViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val requestLocation = rememberLocationPermissionRequest {
        viewModel.onAction(MainAction.LocationPermissionResolved)
    }

    // Read before the effect runs, so it reflects the board as it was on arrival: coming
    // back from settings finds it already loaded and leaves it — and the loaded board —
    // alone. The ViewModel outlives this screen; a board loaded once stays loaded.
    val needsFirstLoad = state.needsInitialNearbyLoad
    LaunchedEffect(Unit) { if (needsFirstLoad) requestLocation() }

    // Only while the board is actually on screen: the first check on coming back is immediate,
    // and nothing ticks behind another app.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.onAction(MainAction.RefreshIfStale)
                delay(STALE_CHECK_MILLIS)
            }
        }
    }

    MainScreen(
        state = state,
        onAction = { action ->
            if (action is MainAction.TrackRoute) onTrack(action.stopId, action.stopName, action.routeName)
            else viewModel.onAction(action)
        },
        onRequestLocation = requestLocation,
        onOpenMap = onOpenMap,
        onOpenSettings = onOpenSettings,
        onOpenAsk = onOpenAsk,
    )
}

@Composable
fun MainScreen(
    state: MainUiState,
    onAction: (MainAction) -> Unit,
    onRequestLocation: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAsk: () -> Unit = {},
) {
    Scaffold(
        containerColor = ArrivalsTheme.palette.background,
        // Each board list carries the bottom inset in its content padding so arrivals scroll
        // under the navigation bar instead of stopping above it.
        contentWindowInsets = WindowInsets(0),
        topBar = {
            BoardTopBar(
                status = state.status,
                updatedAtDisplay = state.updatedAtDisplay,
                onRefresh = { onAction(MainAction.Refresh) },
                onOpenMap = onOpenMap,
                onOpenSettings = onOpenSettings,
            )
        },
    ) { insets ->
        Column(
            modifier = Modifier
                .padding(insets)
                // Consumed once here, so cutouts in landscape keep the tabs, banners and
                // cards clear without every board repeating it.
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .fillMaxSize()
        ) {
            BoardTabs(
                selected = state.tab,
                favoriteCount = state.favorites.size,
                onSelect = { onAction(MainAction.SelectTab(it)) },
            )
            if (state.canAsk) AskRow(onOpenAsk)
            SelectedBoard(state, onAction, onRequestLocation)
        }
    }
    state.routePicker?.let { RoutePickerDialog(it, onAction) }
    state.rename?.let { RenameStopDialog(it, onAction) }
}

@Composable
private fun SelectedBoard(
    state: MainUiState,
    onAction: (MainAction) -> Unit,
    onRequestLocation: () -> Unit,
) {
    when (state.tab) {
        BoardTab.NEARBY -> NearbyBoard(state, onAction, onRequestLocation)
        BoardTab.FAVORITES ->
            FavoritesBoard(state.favorites, state.favoritesStatus, onAction, state.favoritesSummary)
    }
}

/** The way into the typed planner — a row, since the top bar has no room left for a glyph. */
@Composable
private fun AskRow(onOpenAsk: () -> Unit) {
    Text(
        "✦ WHERE TO?",
        style = ArrivalsTheme.styles.info,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenAsk)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    )
}

@BoardScreenPreview
@Composable
private fun MainScreenNearbyPreview() {
    PreviewBoard {
        MainScreen(
            state = SampleNearbyBoardState,
            onAction = {},
            onRequestLocation = {},
            onOpenMap = {},
            onOpenSettings = {},
        )
    }
}

@BoardScreenPreview
@Composable
private fun MainScreenFavoritesPreview() {
    PreviewBoard {
        MainScreen(
            state = SampleFavoritesBoardState.copy(canAsk = true, favoritesSummary = SampleBoardSummary),
            onAction = {},
            onRequestLocation = {},
            onOpenMap = {},
            onOpenSettings = {},
        )
    }
}

/** Starring a stop opens the picker over whichever board is showing. */
@BoardScreenPreview
@Composable
private fun MainScreenRoutePickerPreview() {
    PreviewBoard {
        MainScreen(
            state = SampleNearbyBoardState.copy(routePicker = SampleRoutePicker),
            onAction = {},
            onRequestLocation = {},
            onOpenMap = {},
            onOpenSettings = {},
        )
    }
}

/**
 * The whole board in every colour the rider can pick. This is the preview that catches a
 * composable holding an amber of its own instead of reading `ArrivalsTheme`.
 */
@BoardScreenPreview
@Composable
private fun MainScreenThemePreview(
    @PreviewParameter(BoardThemeProvider::class) theme: BoardTheme,
) {
    PreviewBoard(theme) {
        MainScreen(
            state = SampleFavoritesBoardState,
            onAction = {},
            onRequestLocation = {},
            onOpenMap = {},
            onOpenSettings = {},
        )
    }
}
