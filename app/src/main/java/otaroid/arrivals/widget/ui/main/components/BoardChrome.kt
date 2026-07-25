package otaroid.arrivals.widget.ui.main.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.ui.main.BoardTab
import otaroid.arrivals.widget.ui.theme.BoardColors
import otaroid.arrivals.widget.ui.theme.BoardTextStyles

@Composable
fun BoardTopBar(onRefresh: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("TBILISI ARRIVALS", style = BoardTextStyles.Title)
        Spacer(Modifier.weight(1f))
        Text(
            "⟳",
            style = BoardTextStyles.Glyph,
            modifier = Modifier.clickable(onClick = onRefresh),
        )
    }
}

@Composable
fun BoardTabs(
    selected: BoardTab,
    favoriteCount: Int,
    onSelect: (BoardTab) -> Unit,
) {
    PrimaryTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = BoardColors.Black,
        contentColor = BoardColors.Amber,
    ) {
        BoardTabItem("NEARBY", selected == BoardTab.NEARBY) { onSelect(BoardTab.NEARBY) }
        BoardTabItem("FAVORITES ($favoriteCount)", selected == BoardTab.FAVORITES) {
            onSelect(BoardTab.FAVORITES)
        }
    }
}

@Composable
private fun BoardTabItem(label: String, isSelected: Boolean, onClick: () -> Unit) {
    Tab(selected = isSelected, onClick = onClick, text = { LedLabel(label) })
}

@Composable
fun LedLabel(text: String) {
    Text(text, style = BoardTextStyles.Tab, maxLines = 1)
}
