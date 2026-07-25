package otaroid.arrivals.widget.ui.main.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.ui.main.FavoriteStopUi
import otaroid.arrivals.widget.ui.main.MainAction
import otaroid.arrivals.widget.ui.theme.BoardTextStyles

@Composable
fun FavoritesBoard(favorites: List<FavoriteStopUi>, onAction: (MainAction) -> Unit) {
    if (favorites.isEmpty()) {
        EmptyFavorites()
        return
    }
    FavoritesList(favorites, onAction)
}

@Composable
private fun FavoritesList(favorites: List<FavoriteStopUi>, onAction: (MainAction) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(16.dp),
    ) {
        items(favorites, key = { it.stop.id }) { favorite ->
            StopCard(
                card = favorite.toCard(),
                onToggleStar = { onAction(MainAction.RemoveFavorite(favorite.stop)) },
            )
        }
    }
}

private fun FavoriteStopUi.toCard() = StopCardUi(
    title = stop.name,
    code = stop.code,
    subtitle = "FAVORITE",
    arrivals = arrivals,
    isStarred = true,
)

@Composable
private fun EmptyFavorites() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("NO FAVORITE STOPS YET", style = BoardTextStyles.StopName)
        Text("STAR STOPS IN THE NEARBY TAB", style = BoardTextStyles.Info)
    }
}
