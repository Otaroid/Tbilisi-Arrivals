package otaroid.arrivals.widget.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import otaroid.arrivals.widget.ui.main.components.BoardTabs
import otaroid.arrivals.widget.ui.main.components.BoardTopBar
import otaroid.arrivals.widget.ui.main.components.FavoritesBoard
import otaroid.arrivals.widget.ui.main.components.NearbyBoard
import otaroid.arrivals.widget.ui.permission.rememberLocationPermissionRequest
import otaroid.arrivals.widget.ui.theme.BoardColors

/** Stateful entry point: owns the ViewModel and the permission prompt. */
@Composable
fun MainRoute(viewModel: MainViewModel = viewModel(factory = MainViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val requestLocation = rememberLocationPermissionRequest {
        viewModel.onAction(MainAction.LocationPermissionResolved)
    }

    LaunchedEffect(Unit) { requestLocation() }

    MainScreen(
        state = state,
        onAction = viewModel::onAction,
        onRequestLocation = requestLocation,
    )
}

@Composable
fun MainScreen(
    state: MainUiState,
    onAction: (MainAction) -> Unit,
    onRequestLocation: () -> Unit,
) {
    Scaffold(
        containerColor = BoardColors.Black,
        topBar = { BoardTopBar(onRefresh = { onAction(MainAction.Refresh) }) },
    ) { insets ->
        Column(modifier = Modifier.padding(insets).fillMaxSize()) {
            BoardTabs(
                selected = state.tab,
                favoriteCount = state.favorites.size,
                onSelect = { onAction(MainAction.SelectTab(it)) },
            )
            SelectedBoard(state, onAction, onRequestLocation)
        }
    }
}

@Composable
private fun SelectedBoard(
    state: MainUiState,
    onAction: (MainAction) -> Unit,
    onRequestLocation: () -> Unit,
) {
    when (state.tab) {
        BoardTab.NEARBY -> NearbyBoard(state, onAction, onRequestLocation)
        BoardTab.FAVORITES -> FavoritesBoard(state.favorites, onAction)
    }
}
