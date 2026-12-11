package otaroid.arrivals.widget.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.ui.main.components.BoardBar
import otaroid.arrivals.widget.ui.main.components.LedLabel
import otaroid.arrivals.widget.ui.map.components.StopMap
import otaroid.arrivals.widget.ui.map.components.StopPopup
import otaroid.arrivals.widget.ui.permission.rememberLocationPermissionRequest
import otaroid.arrivals.widget.ui.preview.BoardScreenPreview
import otaroid.arrivals.widget.ui.preview.BoardThemeProvider
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleMapSelection
import otaroid.arrivals.widget.ui.preview.SampleMapState
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

/** Stateful entry point: owns the ViewModel and the permission prompt. */
@Composable
fun MapRoute(
    onBack: () -> Unit,
    onTrack: (stopId: String, stopName: String, routeName: String) -> Unit,
    viewModel: MapViewModel = viewModel(factory = MapViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // A rider who turned location down on the board gets the city center here; granting it
    // from the banner reloads, which is what moves the camera onto them.
    val requestLocation = rememberLocationPermissionRequest {
        viewModel.onAction(MapAction.Retry)
    }

    MapScreen(
        state = state,
        onAction = { action ->
            if (action is MapAction.TrackRoute) onTrack(action.stopId, action.stopName, action.routeName)
            else viewModel.onAction(action)
        },
        onRequestLocation = requestLocation,
        onBack = onBack,
    )
}

@Composable
fun MapScreen(
    state: MapUiState,
    onAction: (MapAction) -> Unit,
    onRequestLocation: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        containerColor = ArrivalsTheme.palette.background,
        // The map draws edge to edge under the navigation bar; the panels over it carry the
        // bottom inset themselves.
        contentWindowInsets = WindowInsets(0),
        topBar = { MapTopBar(state, onBack) },
    ) { insets ->
        Column(modifier = Modifier.padding(insets).fillMaxSize()) {
            if (state.usingFallbackOrigin) FallbackOriginBanner(onRequestLocation)
            Box(modifier = Modifier.fillMaxSize()) {
                MapBody(state, onAction)
                MapOverlays(state, onAction, modifier = Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/**
 * Nothing is drawn before the stop list lands: the map opens on the rider's fix, and one
 * attached a moment early would open on the city center and then jump.
 */
@Composable
private fun MapBody(state: MapUiState, onAction: (MapAction) -> Unit) {
    when {
        state.errorMessage != null -> MapMessage("ERROR: ${state.errorMessage.uppercase()}") {
            TextButton(onClick = { onAction(MapAction.Retry) }) { LedLabel("RETRY") }
        }

        !state.hasCamera -> MapMessage("LOADING STOPS…")

        else -> StopMap(
            camera = state.origin,
            pins = state.pins,
            selectedStopId = state.selection?.stop?.id,
            onViewportChanged = { onAction(MapAction.ViewportChanged(it)) },
            onSelectStop = { onAction(MapAction.SelectStop(it)) },
            onDismissSelection = { onAction(MapAction.DismissSelection) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * The tapped stop and the credit, stacked at the bottom over the map. The credit is not
 * optional — OSM's data is shared on terms that ask for it wherever the tiles are shown.
 */
@Composable
private fun MapOverlays(
    state: MapUiState,
    onAction: (MapAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                )
            ),
    ) {
        state.selection?.let {
            StopPopup(
                selection = it,
                onToggleFavorite = { onAction(MapAction.ToggleSelectedFavorite) },
                onDismiss = { onAction(MapAction.DismissSelection) },
                onArrivalClick = { arrival ->
                    onAction(MapAction.TrackRoute(it.stop.id, it.stop.name, arrival.routeName))
                },
            )
        }
        AttributionLine()
    }
}

@Composable
private fun MapTopBar(state: MapUiState, onBack: () -> Unit) {
    BoardBar(startPadding = 4.dp) {
        IconButton(onClick = onBack) { Text("←", style = ArrivalsTheme.styles.glyph) }
        Text("MAP", style = ArrivalsTheme.styles.title)
        Spacer(Modifier.weight(1f))
        // Only when the viewport holds more stops than the map will draw, so the rider knows
        // the thinning is the cap rather than the network.
        if (state.hiddenPinCount > 0) {
            Text(
                "ZOOM IN FOR MORE",
                style = ArrivalsTheme.styles.caption,
                modifier = Modifier.padding(end = 12.dp),
            )
        }
    }
}

/**
 * OSM asks that its contributors be credited wherever its tiles are drawn, so this sits over the
 * map rather than being tucked away on the about screen.
 */
@Composable
internal fun AttributionLine() {
    Text(
        "© OPENSTREETMAP CONTRIBUTORS",
        style = ArrivalsTheme.styles.caption,
        modifier = Modifier
            .fillMaxWidth()
            .background(BoardColors.Black)
            .padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
private fun FallbackOriginBanner(onRequestLocation: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BoardColors.Panel)
            .padding(start = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "LOCATION OFF — OPENED ON CITY CENTER",
            style = ArrivalsTheme.styles.caption,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRequestLocation) { LedLabel("RETRY") }
    }
}

/** The map's own board messages: nothing to draw yet, or nothing to draw at all. */
@Composable
private fun MapMessage(text: String, action: @Composable (() -> Unit)? = null) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, style = ArrivalsTheme.styles.info)
        action?.invoke()
    }
}

/**
 * The map as the rider first sees it. A `@Preview` renders no tiles — the pins and the map
 * itself only exist on a device — so what these check is the chrome: the bar, the credit, the
 * panel, and that all of it follows the board's colours.
 */
@BoardScreenPreview
@Composable
private fun MapScreenPreview() {
    PreviewBoard {
        MapScreen(state = SampleMapState, onAction = {}, onRequestLocation = {}, onBack = {})
    }
}

/** A tapped pin, with the viewport over the pin cap so the bar carries its hint too. */
@BoardScreenPreview
@Composable
private fun MapScreenSelectionPreview() {
    PreviewBoard {
        MapScreen(
            state = SampleMapState.copy(selection = SampleMapSelection, hiddenPinCount = 112),
            onAction = {},
            onRequestLocation = {},
            onBack = {},
        )
    }
}

/** Still loading, then failed — the two boards that have no map on them. */
@BoardScreenPreview
@Composable
private fun MapScreenLoadingPreview() {
    PreviewBoard {
        MapScreen(
            state = MapUiState(isLoading = true),
            onAction = {},
            onRequestLocation = {},
            onBack = {},
        )
    }
}

@BoardScreenPreview
@Composable
private fun MapScreenErrorPreview() {
    PreviewBoard {
        MapScreen(
            state = MapUiState(isLoading = false, errorMessage = "network error"),
            onAction = {},
            onRequestLocation = {},
            onBack = {},
        )
    }
}

/** No fix: the map opens on the city center and says so. */
@BoardScreenPreview
@Composable
private fun MapScreenFallbackPreview(
    @PreviewParameter(BoardThemeProvider::class) theme: BoardTheme,
) {
    PreviewBoard(theme) {
        MapScreen(
            state = SampleMapState.copy(
                usingFallbackOrigin = true,
                selection = SampleMapSelection,
            ),
            onAction = {},
            onRequestLocation = {},
            onBack = {},
        )
    }
}
