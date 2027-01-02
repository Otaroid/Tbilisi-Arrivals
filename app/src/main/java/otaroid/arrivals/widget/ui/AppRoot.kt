package otaroid.arrivals.widget.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.map
import otaroid.arrivals.widget.di.Graph
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.ui.ask.AskRoute
import otaroid.arrivals.widget.ui.main.MainRoute
import otaroid.arrivals.widget.session.LeaveSessionService
import otaroid.arrivals.widget.ui.map.MapRoute
import otaroid.arrivals.widget.ui.session.LeaveSessionDialog
import otaroid.arrivals.widget.ui.track.TrackRoute
import otaroid.arrivals.widget.ui.settings.SettingsRoute
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors
import otaroid.arrivals.widget.ui.theme.paletteIn

private enum class AppScreen { BOARD, MAP, SETTINGS, ASK, TRACK }

/**
 * Owns the one piece of state above both screens: the board colour. Read here rather than
 * in a screen's ViewModel so a change lands on the app and the widget at once — the theme
 * is one setting, not a property of whichever screen happens to be up.
 */
@Composable
fun AppRoot() {
    val themes = remember { Graph.current.settingsRepository.settings.map { it.boardTheme } }
    // Null until DataStore answers. The board waits out that first read instead of being
    // drawn in the default palette and recoloured a frame later: a rider who picked green
    // would see an amber flash on every cold start, and the board is black underneath.
    val theme: BoardTheme? by themes.collectAsStateWithLifecycle(initialValue = null)
    // The wallpaper theme is read off the device, so the palette is not the theme alone.
    // A new wallpaper is a configuration change and recreates the activity, which lands here.
    val context = LocalContext.current
    val palette = remember(theme, context) { (theme ?: BoardTheme.Default).paletteIn(context) }

    ArrivalsTheme(palette = palette) {
        Box(Modifier.fillMaxSize().background(BoardColors.Black)) {
            if (theme != null) {
                Navigation()
                LeaveSessionOverlay()
            }
        }
    }
}

/** The running `GO`, over whichever screen is up, until the rider hides it. */
@Composable
private fun LeaveSessionOverlay() {
    val context = LocalContext.current
    val session by Graph.current.leaveSession.collectAsStateWithLifecycle()
    var hiddenSession by rememberSaveable { mutableStateOf<Long?>(null) }
    val current = session?.takeIf { it.startedAtMillis != hiddenSession } ?: return
    // Asked from here, while the dialog is up: AICore refuses an app in the background, so the
    // service polling behind the notification could never ask for itself. One ask per poll, and
    // none for a bus timed by its position: that beats a guess, and three times is two too many.
    val guess by produceState<Long?>(null, current.startedAtMillis, current.fetchedAtMillis) {
        val container = Graph.current
        value = current.trackedBus?.takeIf { it.positionMinutes == null }?.let { bus ->
            container.secondOpinion(bus, current.trailOf(bus), container.timeProvider.nowMillis())
        }
    }
    LeaveSessionDialog(
        session = current,
        guessMillis = guess,
        onWalk = { LeaveSessionService.send(context, LeaveSessionService.ACTION_WALK) },
        onArrived = { LeaveSessionService.send(context, LeaveSessionService.ACTION_ARRIVED) },
        onCancel = { LeaveSessionService.send(context, LeaveSessionService.ACTION_CANCEL) },
        onHide = { hiddenSession = current.startedAtMillis },
    )
}

/**
 * A board and the two screens reached from its top bar, each of which leads only back, so a
 * navigation library would be all overhead. The state holder keeps each screen's scroll
 * position and prompts across the trip, the way a back stack entry would.
 */
@Composable
private fun Navigation() {
    var screen by rememberSaveable { mutableStateOf(AppScreen.BOARD) }
    val screenState = rememberSaveableStateHolder()
    // What the tracker follows — stop id, stop name, route — and where back leads from it.
    var track by rememberSaveable { mutableStateOf(listOf<String>()) }
    var trackFrom by rememberSaveable { mutableStateOf(AppScreen.BOARD) }
    val openTrack = { from: AppScreen ->
        { stopId: String, stopName: String, routeName: String ->
            track = listOf(stopId, stopName, routeName)
            trackFrom = from
            screen = AppScreen.TRACK
        }
    }

    when (screen) {
        AppScreen.BOARD -> screenState.SaveableStateProvider(AppScreen.BOARD.name) {
            MainRoute(
                onOpenMap = { screen = AppScreen.MAP },
                onOpenSettings = { screen = AppScreen.SETTINGS },
                onOpenAsk = { screen = AppScreen.ASK },
                onTrack = openTrack(AppScreen.BOARD),
            )
        }

        AppScreen.MAP -> screenState.SaveableStateProvider(AppScreen.MAP.name) {
            BackHandler { screen = AppScreen.BOARD }
            MapRoute(onBack = { screen = AppScreen.BOARD }, onTrack = openTrack(AppScreen.MAP))
        }

        AppScreen.SETTINGS -> screenState.SaveableStateProvider(AppScreen.SETTINGS.name) {
            BackHandler { screen = AppScreen.BOARD }
            SettingsRoute(onBack = { screen = AppScreen.BOARD })
        }

        AppScreen.ASK -> screenState.SaveableStateProvider(AppScreen.ASK.name) {
            BackHandler { screen = AppScreen.BOARD }
            AskRoute(onBack = { screen = AppScreen.BOARD })
        }

        // Not kept in the state holder: each opening is a fresh stop and route.
        AppScreen.TRACK -> {
            BackHandler { screen = trackFrom }
            val (stopId, stopName, routeName) = track
            TrackRoute(stopId, stopName, routeName, onBack = { screen = trackFrom })
        }
    }
}
