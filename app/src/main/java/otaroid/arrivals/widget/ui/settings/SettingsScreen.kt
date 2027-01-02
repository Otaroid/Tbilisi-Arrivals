package otaroid.arrivals.widget.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import otaroid.arrivals.widget.domain.model.BoardTheme
import otaroid.arrivals.widget.domain.model.RefreshInterval
import otaroid.arrivals.widget.domain.model.UpdatedAtDisplay
import otaroid.arrivals.widget.ui.main.components.BoardBar
import otaroid.arrivals.widget.ui.main.components.LedLabel
import otaroid.arrivals.widget.trips.TripAlerts
import otaroid.arrivals.widget.ui.theme.BoardColors
import otaroid.arrivals.widget.ui.main.components.boardListPadding
import otaroid.arrivals.widget.ui.settings.components.AboutSection
import otaroid.arrivals.widget.ui.settings.components.AccuracySection
import otaroid.arrivals.widget.ui.settings.components.SettingsOption
import otaroid.arrivals.widget.ui.preview.BoardScreenPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleAccuracy
import otaroid.arrivals.widget.ui.settings.components.SettingsSection
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.paletteIn

/** Stateful entry point: owns the ViewModel. */
@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(state = state, onAction = viewModel::onAction, onBack = onBack)
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        containerColor = ArrivalsTheme.palette.background,
        contentWindowInsets = WindowInsets(0),
        topBar = { SettingsTopBar(onBack) },
    ) { insets ->
        Column(
            modifier = Modifier
                .padding(insets)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // The same frame the boards use, so settings sit on the same grid — the
                // bottom inset included, since this column scrolls under the navigation bar.
                .padding(boardListPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PlacesSection(state, onAction)
            TripsSection(state, onAction)
            AccuracySection(state.accuracy)
            RefreshIntervalSection(state.refreshInterval, onAction)
            HeaderClockSection(state.updatedAtDisplay, onAction)
            BoardThemeSection(state.boardTheme, onAction)
            AboutSection()
        }
    }
    state.newPlaceName?.let { PlaceNameDialog(it, onAction) }
    state.tripDraft?.let { TripDialog(it, state.places, onAction) }
}

@Composable
private fun SettingsTopBar(onBack: () -> Unit) {
    BoardBar(startPadding = 4.dp) {
        IconButton(onClick = onBack) { Text("←", style = ArrivalsTheme.styles.glyph) }
        Text("SETTINGS", style = ArrivalsTheme.styles.title)
    }
}

@Composable
private fun PlacesSection(state: SettingsUiState, onAction: (SettingsAction) -> Unit) {
    SettingsSection(
        title = "PLACES",
        caption = "WHERE YOU LEAVE FROM. AT A PLACE, EACH NEARBY FAVORITE GETS A LEAVE TIME. " +
            "TAP ▶ GO, THEN START WALK AT THE DOOR AND ARRIVED AT THE STOP — THE WALK IS " +
            "LEARNED FROM YOUR LAST TEN.",
    ) {
        state.places.forEach { place ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(place.name, style = ArrivalsTheme.styles.arrivalStrong, modifier = Modifier.weight(1f))
                Text("${place.walksTimed} TIMED", style = ArrivalsTheme.styles.caption)
                TextButton(onClick = { onAction(SettingsAction.RemovePlace(place.id)) }) { LedLabel("✕") }
            }
        }
        TextButton(onClick = { onAction(SettingsAction.StartAddPlace) }) { LedLabel("+ SAVE HERE") }
        state.placeError?.let { Text(it, style = ArrivalsTheme.styles.caption, color = BoardColors.Alert) }
    }
}

/** Names the place `SAVE HERE` is about to store at the current fix. */
@Composable
private fun PlaceNameDialog(name: String, onAction: (SettingsAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAction(SettingsAction.DismissAddPlace) },
        containerColor = BoardColors.Panel,
        title = { Text("NAME THIS PLACE", style = ArrivalsTheme.styles.stopName) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { onAction(SettingsAction.EditPlaceName(it.take(MAX_PLACE_NAME))) },
                singleLine = true,
                textStyle = ArrivalsTheme.styles.stopName,
                placeholder = { Text("HOME", style = ArrivalsTheme.styles.info) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onAction(SettingsAction.ConfirmAddPlace) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = ArrivalsTheme.palette.text,
                    unfocusedTextColor = ArrivalsTheme.palette.text,
                    cursorColor = ArrivalsTheme.palette.text,
                    focusedBorderColor = ArrivalsTheme.palette.text,
                    unfocusedBorderColor = ArrivalsTheme.palette.dim,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = { onAction(SettingsAction.ConfirmAddPlace) }) { LedLabel("SAVE HERE") }
        },
        dismissButton = {
            TextButton(onClick = { onAction(SettingsAction.DismissAddPlace) }) { LedLabel("CANCEL") }
        },
    )
}

private const val MAX_PLACE_NAME = 16

@Composable
private fun TripsSection(state: SettingsUiState, onAction: (SettingsAction) -> Unit) {
    val context = LocalContext.current
    SettingsSection(
        title = "TRIPS",
        caption = "DURING A TRIP'S WINDOW THE APP PLANS IT ON ITS OWN — BEST STOP, BUS OR METRO, " +
            "WITH YOUR OWN WALK TIME — AND ALERTS YOU 5 MIN BEFORE TIME TO LEAVE, THEN AT IT. " +
            "IT FOLLOWS THE BUS ITSELF, AND ALERTS YOU AGAIN IF THE TIME MOVES 3 MIN OR MORE. " +
            "WITH LOCATION ALLOWED ALL THE TIME, WALKS ARE TIMED AUTOMATICALLY AND THE NEXT BUS " +
            "IS OFFERED IF YOU HAVE NOT LEFT.",
    ) {
        state.trips.forEach { trip ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(trip.route, style = ArrivalsTheme.styles.arrivalStrong)
                    Text(trip.schedule, style = ArrivalsTheme.styles.caption)
                }
                TextButton(onClick = { onAction(SettingsAction.CheckTrip(trip.id)) }) { LedLabel("CHECK") }
                TextButton(onClick = { onAction(SettingsAction.RemoveTrip(trip.id)) }) { LedLabel("✕") }
            }
        }
        if (state.places.size >= 2) {
            TextButton(onClick = { onAction(SettingsAction.StartAddTrip) }) { LedLabel("+ ADD TRIP") }
        } else {
            Text("SAVE TWO PLACES FIRST", style = ArrivalsTheme.styles.caption)
        }
        // Without it Android may fire the alert minutes late — too late for a 5-minute warning.
        if (state.trips.isNotEmpty() && !TripAlerts.canAlarmExactly(context) &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
        ) {
            TextButton(onClick = {
                context.startActivity(
                    android.content.Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(android.net.Uri.parse("package:${context.packageName}")),
                )
            }) { LedLabel("ALLOW ON-TIME ALERTS") }
        }
    }
}

/** From, to, days and the window — taps cycle the places, the times are typed. */
@Composable
private fun TripDialog(draft: TripDraft, places: List<PlaceUi>, onAction: (SettingsAction) -> Unit) {
    fun edit(change: TripDraft) = onAction(SettingsAction.EditTrip(change.copy(error = null)))
    AlertDialog(
        onDismissRequest = { onAction(SettingsAction.DismissTrip) },
        containerColor = BoardColors.Panel,
        title = { Text("NEW TRIP", style = ArrivalsTheme.styles.stopName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { edit(draft.copy(fromIndex = (draft.fromIndex + 1) % places.size)) }) {
                    LedLabel("FROM: ${places.getOrNull(draft.fromIndex)?.name} ▸")
                }
                TextButton(onClick = { edit(draft.copy(toIndex = (draft.toIndex + 1) % places.size)) }) {
                    LedLabel("TO: ${places.getOrNull(draft.toIndex)?.name} ▸")
                }
                Row {
                    java.time.DayOfWeek.entries.forEach { day ->
                        val on = day in draft.days
                        Text(
                            day.name.take(2),
                            style = ArrivalsTheme.styles.arrivalStrong,
                            color = if (on) ArrivalsTheme.palette.text else ArrivalsTheme.palette.dim,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { edit(draft.copy(days = if (on) draft.days - day else draft.days + day)) }
                                .padding(vertical = 10.dp),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TimeField("LEAVE FROM", draft.start, Modifier.weight(1f)) { edit(draft.copy(start = it)) }
                    TimeField("UNTIL", draft.end, Modifier.weight(1f)) { edit(draft.copy(end = it)) }
                }
                draft.error?.let { Text(it, style = ArrivalsTheme.styles.caption, color = BoardColors.Alert) }
            }
        },
        confirmButton = { TextButton(onClick = { onAction(SettingsAction.ConfirmTrip) }) { LedLabel("SAVE") } },
        dismissButton = { TextButton(onClick = { onAction(SettingsAction.DismissTrip) }) { LedLabel("CANCEL") } },
    )
}

@Composable
private fun TimeField(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(5)) },
        singleLine = true,
        label = { Text(label, style = ArrivalsTheme.styles.caption) },
        textStyle = ArrivalsTheme.styles.stopName,
        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = ArrivalsTheme.palette.text,
            unfocusedTextColor = ArrivalsTheme.palette.text,
            cursorColor = ArrivalsTheme.palette.text,
            focusedBorderColor = ArrivalsTheme.palette.text,
            unfocusedBorderColor = ArrivalsTheme.palette.dim,
        ),
        modifier = modifier,
    )
}

@Composable
private fun RefreshIntervalSection(
    selected: RefreshInterval,
    onAction: (SettingsAction) -> Unit,
) {
    SettingsSection(
        title = "WIDGET UPDATES",
        caption = "HOW OFTEN THE WIDGET FETCHES ARRIVALS ON ITS OWN. ANDROID BATCHES " +
            "BACKGROUND WORK, SO AN UPDATE CAN LAND LATE — TAPPING ⟳ ON THE WIDGET " +
            "ALWAYS FETCHES RIGHT AWAY.",
    ) {
        RefreshInterval.entries.forEach { interval ->
            SettingsOption(
                label = interval.label(),
                isSelected = interval == selected,
                onSelect = { onAction(SettingsAction.SelectRefreshInterval(interval)) },
            )
        }
    }
}

@Composable
private fun HeaderClockSection(
    selected: UpdatedAtDisplay,
    onAction: (SettingsAction) -> Unit,
) {
    SettingsSection(
        title = "HEADER CLOCK",
        caption = "WHAT SITS BESIDE THE BOARD TITLE, HERE AND ON THE HOME SCREEN. THE " +
            "WIDGET'S COUNTER TICKS ON ITS OWN — THE ARRIVALS UNDER IT STILL ONLY MOVE " +
            "ON A REFRESH.",
    ) {
        UpdatedAtDisplay.entries.forEach { display ->
            SettingsOption(
                label = display.label(),
                isSelected = display == selected,
                onSelect = { onAction(SettingsAction.SelectUpdatedAtDisplay(display)) },
            )
        }
    }
}

@Composable
private fun BoardThemeSection(selected: BoardTheme, onAction: (SettingsAction) -> Unit) {
    val context = LocalContext.current
    SettingsSection(
        title = "BOARD THEME",
        caption = "COLORS EVERY BOARD — THIS ONE AND THE ONE ON THE HOME SCREEN.",
    ) {
        // Wallpaper colours need Android 12, so an older rider is not shown a choice the
        // device cannot honour.
        BoardTheme.entries.filter { it.isAvailable }.forEach { theme ->
            // Each row is drawn in the palette it stands for, so the list is its own preview.
            val palette = remember(theme, context) { theme.paletteIn(context) }
            SettingsOption(
                label = theme.label(),
                isSelected = theme == selected,
                onSelect = { onAction(SettingsAction.SelectBoardTheme(theme)) },
                litColor = palette.text,
                dimColor = palette.dim,
            )
        }
    }
}

private fun RefreshInterval.label(): String = when (this) {
    RefreshInterval.EVERY_15 -> "EVERY 15 MIN"
    RefreshInterval.EVERY_30 -> "EVERY 30 MIN"
    RefreshInterval.HOURLY -> "EVERY HOUR"
}

/** Each label is its own sample of the format it picks. */
private fun UpdatedAtDisplay.label(): String = when (this) {
    UpdatedAtDisplay.CLOCK -> "14:32 — TIME OF LAST UPDATE"
    UpdatedAtDisplay.ELAPSED -> "01:23 — TIME SINCE UPDATE"
}

private fun BoardTheme.label(): String = when (this) {
    BoardTheme.AMBER -> "AMBER — CLASSIC BOARD"
    BoardTheme.GREEN -> "GREEN — PHOSPHOR"
    BoardTheme.ICE -> "ICE — COOL WHITE"
    BoardTheme.RED -> "RED — LED SIGN"
    BoardTheme.WALLPAPER -> "WALLPAPER — MATERIAL YOU"
}

@BoardScreenPreview
@Composable
private fun SettingsScreenPreview() {
    PreviewBoard { SettingsScreen(state = SettingsUiState(), onAction = {}, onBack = {}) }
}

/**
 * A rider on another board. The screen is wrapped in the same theme it has selected, so the
 * checked row and the chrome around it should be the one colour — while the unchecked theme
 * rows keep previewing their own palettes.
 */
@BoardScreenPreview
@Composable
private fun GreenSettingsScreenPreview() {
    PreviewBoard(BoardTheme.GREEN) {
        SettingsScreen(
            state = SettingsUiState(
                places = listOf(PlaceUi("home", "HOME", walksTimed = 4), PlaceUi("work", "WORK", 0)),
                refreshInterval = RefreshInterval.HOURLY,
                boardTheme = BoardTheme.GREEN,
                updatedAtDisplay = UpdatedAtDisplay.ELAPSED,
                accuracy = SampleAccuracy,
            ),
            onAction = {},
            onBack = {},
        )
    }
}
