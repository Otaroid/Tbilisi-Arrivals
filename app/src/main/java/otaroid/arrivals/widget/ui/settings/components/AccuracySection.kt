package otaroid.arrivals.widget.ui.settings.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.domain.model.RouteAccuracy
import otaroid.arrivals.widget.domain.overall
import otaroid.arrivals.widget.ui.format.detailLabel
import otaroid.arrivals.widget.ui.format.ghostLabel
import otaroid.arrivals.widget.ui.format.scoreLabel
import otaroid.arrivals.widget.ui.preview.BoardPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleAccuracy
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme

/** How far the live times can be trusted: one number for everything, then each route by stop. */
@Composable
fun AccuracySection(routes: List<RouteAccuracy>) {
    SettingsSection(
        title = "ACCURACY",
        caption = "HOW MANY LIVE TIMES, SHOWN 3–15 MIN AHEAD, WERE WITHIN 2 MIN OF WHEN THE BUS " +
            "REALLY CAME. MEASURED ON THIS PHONE DURING TRIPS, GO AND THE LIVE TRACKER. AFTER " +
            "TEN BUSES A ROUTE'S LEAVE TIMES USE ITS OWN MARGIN, SET TO CATCH 9 OF 10.",
    ) {
        if (routes.isEmpty()) {
            Text("NOTHING MEASURED YET", style = ArrivalsTheme.styles.info)
            return@SettingsSection
        }
        val overall = routes.overall()
        AccuracyRow("ALL ROUTES", overall.scoreLabel(), ghostLabel(overall.ghosts, overall.arrivals).orEmpty())
        routes.forEach { route ->
            AccuracyRow("${route.routeName} · ${route.stopName.uppercase()}", route.scoreLabel(), route.detailLabel())
        }
    }
}

@Composable
private fun AccuracyRow(name: String, score: String, detail: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text(
                name,
                style = ArrivalsTheme.styles.arrival,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Text(score, style = ArrivalsTheme.styles.arrivalStrong)
        }
        if (detail.isNotEmpty()) Text(detail, style = ArrivalsTheme.styles.caption)
    }
}

@BoardPreview
@Composable
private fun AccuracySectionPreview() {
    PreviewBoard { AccuracySection(SampleAccuracy) }
}

@BoardPreview
@Composable
private fun EmptyAccuracySectionPreview() {
    PreviewBoard { AccuracySection(emptyList()) }
}
