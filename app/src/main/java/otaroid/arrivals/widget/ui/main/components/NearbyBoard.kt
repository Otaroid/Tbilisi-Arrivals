package otaroid.arrivals.widget.ui.main.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.ui.format.formatDistance
import otaroid.arrivals.widget.ui.main.MainAction
import otaroid.arrivals.widget.ui.main.MainUiState
import otaroid.arrivals.widget.ui.main.NearbyStopUi
import otaroid.arrivals.widget.ui.preview.BoardListPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleNearbyBoardState
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

@Composable
fun NearbyBoard(
    state: MainUiState,
    onAction: (MainAction) -> Unit,
    onRequestLocation: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (state.usingFallbackLocation) {
            FallbackLocationBanner(onRequestLocation)
        }
        state.errorMessage?.let { ErrorLine(it) }
        BoardPullToRefresh(
            isRefreshing = state.nearbyStatus.isRefreshing,
            onRefresh = { onAction(MainAction.Refresh) },
        ) {
            NearbyList(state, onAction)
        }
    }
}

@Composable
private fun NearbyList(state: MainUiState, onAction: (MainAction) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = boardListPadding(),
    ) {
        items(state.nearby, key = { it.stop.id }) { item ->
            StopCard(
                card = item.toCard(isStarred = item.stop.id in state.favoriteIds),
                onToggleStar = { onAction(MainAction.ToggleFavorite(item.stop)) },
                onArrivalClick = { onAction(MainAction.TrackRoute(item.stop.id, item.stop.name, it.routeName)) },
            )
        }
    }
}

private fun NearbyStopUi.toCard(isStarred: Boolean) = StopCardUi(
    title = stop.name,
    code = stop.code,
    subtitle = formatDistance(distanceMeters),
    arrivals = arrivals,
    isStarred = isStarred,
)

@Composable
private fun FallbackLocationBanner(onRequestLocation: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(BoardColors.Panel)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "LOCATION OFF — SHOWING CITY CENTER",
            style = ArrivalsTheme.styles.caption,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRequestLocation) { LedLabel("RETRY") }
    }
}

@Composable
private fun ErrorLine(message: String) {
    Text(
        "ERROR: ${message.uppercase()}",
        style = ArrivalsTheme.styles.error,
        modifier = Modifier.padding(16.dp),
    )
}

@BoardListPreview
@Composable
private fun NearbyBoardPreview() {
    PreviewBoard {
        NearbyBoard(SampleNearbyBoardState, onAction = {}, onRequestLocation = {})
    }
}

/** The two lines that push the list down: no location fix, and a load that failed. */
@BoardListPreview
@Composable
private fun NearbyBoardFallbackPreview() {
    PreviewBoard {
        NearbyBoard(
            state = SampleNearbyBoardState.copy(
                usingFallbackLocation = true,
                errorMessage = "network error",
            ),
            onAction = {},
            onRequestLocation = {},
        )
    }
}

