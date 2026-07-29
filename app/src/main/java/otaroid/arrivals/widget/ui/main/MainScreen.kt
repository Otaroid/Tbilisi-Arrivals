package otaroid.arrivals.widget.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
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
import otaroid.arrivals.widget.ui.preview.SampleFavoritesBoardState
import otaroid.arrivals.widget.ui.preview.SampleNearbyBoardState
import otaroid.arrivals.widget.ui.preview.SampleRoutePicker
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme

/** Stateful entry point: owns the ViewModel and the permission prompt. */
@Composable
fun MainRoute(
    onOpenMap: () -> Unit,
    onOpenSettings: () -> Unit,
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

    MainScreen(
        state = state,
        onAction = viewModel::onAction,
        onRequestLocation = requestLocation,
        onOpenMap = onOpenMap,
        onOpenSettings = onOpenSettings,
    )
}

@Composable
fun MainScreen(
    state: MainUiState,
    onAction: (MainAction) -> Unit,
    onRequestLocation: () -> Unit,
    onOpenMap: () -> Unit,
    onOpenSettings: () -> Unit,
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
        BoardTab.FAVORITES -> FavoritesBoard(state.favorites, state.favoritesStatus, onAction)
    }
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
            state = SampleFavoritesBoardState,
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
