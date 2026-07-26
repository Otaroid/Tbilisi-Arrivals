package otaroid.arrivals.widget.ui.main.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.domain.model.RouteOption
import otaroid.arrivals.widget.ui.main.MainAction
import otaroid.arrivals.widget.ui.main.RoutePickerUi
import otaroid.arrivals.widget.ui.theme.BoardColors
import otaroid.arrivals.widget.ui.theme.BoardTextStyles

private val MaxRouteListHeight = 260.dp

/**
 * Asks which buses a stop should show before it is starred. Everything is kept by
 * default — the rider unchecks the routes they never ride.
 */
@Composable
fun RoutePickerDialog(picker: RoutePickerUi, onAction: (MainAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAction(MainAction.DismissRoutePicker) },
        containerColor = BoardColors.Panel,
        title = {
            Text(
                picker.stop.name.uppercase(),
                style = BoardTextStyles.StopName,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = { PickerBody(picker, onAction) },
        confirmButton = {
            TextButton(
                onClick = { onAction(MainAction.ConfirmFavorite) },
                enabled = picker.canApply,
            ) {
                LedLabel("ADD STOP")
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(MainAction.DismissRoutePicker) }) { LedLabel("CANCEL") }
        },
    )
}

@Composable
private fun PickerBody(picker: RoutePickerUi, onAction: (MainAction) -> Unit) {
    when {
        picker.isLoadingRoutes -> Text("LOADING ROUTES…", style = BoardTextStyles.Info)
        !picker.hasChoice -> Text("NO ROUTE DATA — SHOWS ALL BUSES", style = BoardTextStyles.Info)
        else -> RouteChoices(picker, onAction)
    }
}

@Composable
private fun RouteChoices(picker: RoutePickerUi, onAction: (MainAction) -> Unit) {
    Column {
        SelectionHeader(picker, onAction)
        Column(
            modifier = Modifier
                .heightIn(max = MaxRouteListHeight)
                .verticalScroll(rememberScrollState()),
        ) {
            picker.routes.forEach { route ->
                RouteRow(
                    route = route,
                    isKept = route.routeName in picker.selected,
                    onToggle = { onAction(MainAction.ToggleRoute(route.routeName)) },
                )
            }
        }
    }
}

@Composable
private fun SelectionHeader(picker: RoutePickerUi, onAction: (MainAction) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "SHOW BUSES (${picker.selected.size}/${picker.routes.size})",
            style = BoardTextStyles.Caption,
            modifier = Modifier.weight(1f),
        )
        val keepAll = picker.selected.size < picker.routes.size
        Text(
            if (keepAll) "ALL" else "NONE",
            style = BoardTextStyles.Caption,
            color = BoardColors.Amber,
            modifier = Modifier
                .clickable { onAction(MainAction.SetAllRoutes(keepAll)) }
                .padding(4.dp),
        )
    }
}

/** `[X] 306  VAZISUBANI` — the destination is what tells two directions apart. */
@Composable
private fun RouteRow(route: RouteOption, isKept: Boolean, onToggle: () -> Unit) {
    val color = if (isKept) BoardColors.Amber else BoardColors.AmberDim
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (isKept) "[X] " else "[ ] ",
            style = BoardTextStyles.ArrivalStrong,
            color = color,
        )
        Text(
            route.routeName.padEnd(5),
            style = BoardTextStyles.ArrivalStrong,
            color = color,
        )
        Text(
            route.destinationLine(),
            style = BoardTextStyles.Arrival,
            color = color,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** A stop served both ways lists both headsigns, so neither direction is a guess. */
private fun RouteOption.destinationLine(): String =
    destinations.takeIf { it.isNotEmpty() }?.joinToString(" / ") { it.uppercase() } ?: "—"
