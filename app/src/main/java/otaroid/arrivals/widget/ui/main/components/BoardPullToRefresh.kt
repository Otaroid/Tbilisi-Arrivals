package otaroid.arrivals.widget.ui.main.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

/**
 * Pull-to-refresh in board colors, shared by both tabs. The spinner also shows for refreshes
 * the user did not pull (first load, tapping ⟳), so it is the only loading affordance a board
 * needs.
 *
 * [content] has to be scrollable — the gesture arrives through nested scroll, so an empty
 * board still needs a `LazyColumn` around its placeholder to be pullable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BoardPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
        state = state,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = BoardColors.Panel,
                color = ArrivalsTheme.palette.text,
            )
        },
        content = content,
    )
}
