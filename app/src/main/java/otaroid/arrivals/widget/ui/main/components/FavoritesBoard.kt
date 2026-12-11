package otaroid.arrivals.widget.ui.main.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.ui.main.BoardStatus
import otaroid.arrivals.widget.ui.main.FavoriteStopUi
import otaroid.arrivals.widget.ui.main.MainAction
import otaroid.arrivals.widget.ui.preview.BoardListPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleFavorites
import otaroid.arrivals.widget.ui.preview.SampleUpdatedAt
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme

@Composable
fun FavoritesBoard(
    favorites: List<FavoriteStopUi>,
    status: BoardStatus,
    onAction: (MainAction) -> Unit,
    summary: String? = null,
) {
    BoardPullToRefresh(
        isRefreshing = status.isRefreshing,
        onRefresh = { onAction(MainAction.Refresh) },
    ) {
        FavoritesList(favorites, summary, onAction)
    }
}

/** The placeholder lives inside the list so an empty board can still be pulled. */
@Composable
private fun FavoritesList(
    favorites: List<FavoriteStopUi>,
    summary: String?,
    onAction: (MainAction) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = boardListPadding(),
    ) {
        if (favorites.isEmpty()) {
            item { EmptyFavorites(Modifier.fillParentMaxSize()) }
        } else {
            // ✦ marks it as Gemini Nano's words, not the gateway's.
            summary?.let { item(key = "summary") { Text("✦ $it", style = ArrivalsTheme.styles.arrivalStrong) } }
            items(favorites, key = { it.stop.id }) { favorite ->
                StopCard(
                    card = favorite.toCard(),
                    onToggleStar = { onAction(MainAction.RemoveFavorite(favorite.stop)) },
                    onRename = { onAction(MainAction.RenameFavorite(favorite.stop)) },
                    onArrivalClick = {
                        onAction(MainAction.TrackRoute(favorite.stop.id, favorite.stop.displayName, it.routeName))
                    },
                )
            }
        }
    }
}

private fun FavoriteStopUi.toCard() = StopCardUi(
    title = stop.displayName,
    code = stop.code,
    subtitle = stop.routeFilter.takeIf { it.isNotEmpty() }?.let { "BUSES ${it.joinToString(", ")}" }
        ?: "ALL BUSES",
    arrivals = arrivals,
    isStarred = true,
)

@Composable
private fun EmptyFavorites(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("NO FAVORITE STOPS YET", style = ArrivalsTheme.styles.stopName)
        Text("STAR STOPS IN THE NEARBY TAB", style = ArrivalsTheme.styles.info)
    }
}

@BoardListPreview
@Composable
private fun FavoritesBoardPreview() {
    PreviewBoard {
        FavoritesBoard(
            favorites = SampleFavorites,
            status = BoardStatus(updatedAt = SampleUpdatedAt),
            onAction = {},
        )
    }
}

/** Nothing starred yet — the placeholder that has to stay pullable. */
@BoardListPreview
@Composable
private fun EmptyFavoritesBoardPreview() {
    PreviewBoard {
        FavoritesBoard(favorites = emptyList(), status = BoardStatus(), onAction = {})
    }
}

/** Mid-reload: the pull indicator shows for refreshes the rider did not pull, too. */
@BoardListPreview
@Composable
private fun RefreshingFavoritesBoardPreview() {
    PreviewBoard {
        FavoritesBoard(
            favorites = SampleFavorites,
            status = BoardStatus(isRefreshing = true, updatedAt = SampleUpdatedAt),
            onAction = {},
        )
    }
}
