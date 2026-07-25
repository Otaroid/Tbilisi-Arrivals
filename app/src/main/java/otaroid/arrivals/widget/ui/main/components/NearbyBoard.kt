package otaroid.arrivals.widget.ui.main.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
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
import otaroid.arrivals.widget.ui.theme.BoardColors
import otaroid.arrivals.widget.ui.theme.BoardTextStyles

private val ListPadding = PaddingValues(16.dp)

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
        if (state.isLoadingNearby) {
            LoadingBar()
        }
        NearbyList(state, onAction)
    }
}

@Composable
private fun NearbyList(state: MainUiState, onAction: (MainAction) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = ListPadding,
    ) {
        items(state.nearby, key = { it.stop.id }) { item ->
            StopCard(
                card = item.toCard(isStarred = item.stop.id in state.favoriteIds),
                onToggleStar = { onAction(MainAction.ToggleFavorite(item.stop)) },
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
            style = BoardTextStyles.Caption,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onRequestLocation) { LedLabel("RETRY") }
    }
}

@Composable
private fun ErrorLine(message: String) {
    Text(
        "ERROR: ${message.uppercase()}",
        style = BoardTextStyles.Error,
        modifier = Modifier.padding(16.dp),
    )
}

@Composable
private fun LoadingBar() {
    LinearProgressIndicator(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        color = BoardColors.Amber,
        trackColor = BoardColors.Panel,
    )
}
