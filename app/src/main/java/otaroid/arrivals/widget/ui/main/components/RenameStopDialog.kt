package otaroid.arrivals.widget.ui.main.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.ui.main.MainAction
import otaroid.arrivals.widget.ui.main.RenameStopUi
import otaroid.arrivals.widget.ui.preview.BoardDialogPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.preview.SampleRename
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme
import otaroid.arrivals.widget.ui.theme.BoardColors

/** Long stop names still fit on a board; a rider's own label should too. */
private const val MAX_NAME_LENGTH = 24

/**
 * Gives a starred stop the rider's own name ("HOME") in place of the official one.
 * Clearing the field puts the official name back.
 */
@Composable
fun RenameStopDialog(rename: RenameStopUi, onAction: (MainAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { onAction(MainAction.DismissRename) },
        containerColor = BoardColors.Panel,
        title = { Text("NAME THIS STOP", style = ArrivalsTheme.styles.stopName) },
        text = { RenameBody(rename, onAction) },
        confirmButton = {
            TextButton(onClick = { onAction(MainAction.ConfirmRename) }) {
                LedLabel(if (rename.isClearing) "USE STOP NAME" else "SAVE")
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(MainAction.DismissRename) }) { LedLabel("CANCEL") }
        },
    )
}

@Composable
private fun RenameBody(rename: RenameStopUi, onAction: (MainAction) -> Unit) {
    Column {
        NameField(rename, onAction)
        Text(
            rename.captionLine(),
            style = ArrivalsTheme.styles.caption,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** Keeps the official name in view, so a renamed stop is never a mystery. */
private fun RenameStopUi.captionLine(): String = if (isClearing) {
    "BOARD READS: ${officialName.uppercase()}"
} else {
    "${officialName.uppercase()} → ${preview.uppercase()}"
}

/** Opens focused: the prompt exists only to type into. */
@Composable
private fun NameField(rename: RenameStopUi, onAction: (MainAction) -> Unit) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(rename.stopId) { focusRequester.requestFocus() }

    OutlinedTextField(
        value = rename.text,
        onValueChange = { onAction(MainAction.EditFavoriteName(it.take(MAX_NAME_LENGTH))) },
        singleLine = true,
        textStyle = ArrivalsTheme.styles.stopName,
        placeholder = {
            Text(
                rename.officialName.uppercase(),
                style = ArrivalsTheme.styles.info,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onAction(MainAction.ConfirmRename) }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = ArrivalsTheme.palette.text,
            unfocusedTextColor = ArrivalsTheme.palette.text,
            cursorColor = ArrivalsTheme.palette.text,
            focusedBorderColor = ArrivalsTheme.palette.text,
            unfocusedBorderColor = ArrivalsTheme.palette.dim,
        ),
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
    )
}

/** A label typed in: the caption shows what the board is about to read. */
@BoardDialogPreview
@Composable
private fun RenameStopDialogPreview() {
    PreviewBoard { RenameStopDialog(SampleRename, onAction = {}) }
}

/** An emptied field: the official name comes back, and the button says so. */
@BoardDialogPreview
@Composable
private fun ClearingRenameStopDialogPreview() {
    PreviewBoard { RenameStopDialog(SampleRename.copy(text = ""), onAction = {}) }
}
