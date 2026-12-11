package otaroid.arrivals.widget.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import kotlinx.coroutines.launch
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.session.LeaveSessionService

/**
 * Launcher activity and the widget's `APPWIDGET_CONFIGURE` target. Nothing is configured
 * per widget — every widget renders the shared favorites list.
 */
class MainActivity : ComponentActivity() {
    private var pendingGoStopId: String? = null

    // Granted or not, the session starts: without the notification it still shows in the app.
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { startPendingGo() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Graph.init(this)
        // The nearby board cannot show anything before the stop list is loaded, and it is
        // only asked for once the location prompt closes. Started here, the cache read (and
        // any download) overlaps with the prompt instead of following it.
        Graph.current.prewarmStops()
        enableEdgeToEdge()
        acknowledgeWidgetConfiguration()
        // AppRoot owns the theme: the board colour is a stored setting, so it has to be
        // read before it can be applied.
        setContent { AppRoot() }
        if (savedInstanceState == null) handleGo(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleGo(intent)
    }

    /** The widget's `GO`, routed here when the notification permission is still missing. */
    private fun handleGo(intent: Intent?) {
        pendingGoStopId = intent?.getStringExtra(EXTRA_GO_STOP_ID) ?: return
        intent.removeExtra(EXTRA_GO_STOP_ID)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startPendingGo()
        }
    }

    private fun startPendingGo() {
        val stopId = pendingGoStopId ?: return
        pendingGoStopId = null
        ContextCompat.startForegroundService(this, LeaveSessionService.goIntent(this, stopId))
        // The widget picks a GO path by permission when drawn; redraw so it takes the new one.
        Graph.current.applicationScope.launch { Graph.current.widgetUpdater.updateAll() }
    }

    /** Report success straight away when launched to configure a freshly placed widget. */
    private fun acknowledgeWidgetConfiguration() {
        val widgetId = intent?.appWidgetId() ?: return
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
    }

    companion object {
        const val EXTRA_GO_STOP_ID = "goStopId"
    }
}

private fun Intent.appWidgetId(): Int? =
    getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        .takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
