package otaroid.arrivals.widget.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.ui.main.MainRoute
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme

/**
 * Launcher activity and the widget's `APPWIDGET_CONFIGURE` target. Nothing is configured
 * per widget — every widget renders the shared favorites list.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Graph.init(this)
        // The nearby board cannot show anything before the stop list is loaded, and it is
        // only asked for once the location prompt closes. Started here, the cache read (and
        // any download) overlaps with the prompt instead of following it.
        Graph.current.prewarmStops()
        enableEdgeToEdge()
        acknowledgeWidgetConfiguration()
        setContent {
            ArrivalsTheme {
                MainRoute()
            }
        }
    }

    /** Report success straight away when launched to configure a freshly placed widget. */
    private fun acknowledgeWidgetConfiguration() {
        val widgetId = intent?.appWidgetId() ?: return
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
    }
}

private fun Intent.appWidgetId(): Int? =
    getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
