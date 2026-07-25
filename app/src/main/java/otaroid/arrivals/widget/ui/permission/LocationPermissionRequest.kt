package otaroid.arrivals.widget.ui.permission

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import otaroid.arrivals.widget.data.location.LocationPermissions

/**
 * Returns a callback that asks for location access and reports back once the prompt
 * closes — granted or not, since the caller falls back to the city center either way.
 *
 * The widget's nearest-favorite refresh runs in a worker, which needs the background
 * grant; that is only askable after the foreground one is in place, so it is chained.
 */
@Composable
fun rememberLocationPermissionRequest(onResolved: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentOnResolved by rememberUpdatedState(onResolved)

    val backgroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {}
    val requestBackgroundUpgrade = {
        if (LocationPermissions.needsBackgroundUpgrade(context)) {
            backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
        }
    }

    val foregroundLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        currentOnResolved()
        requestBackgroundUpgrade()
    }

    return {
        if (LocationPermissions.hasForeground(context)) {
            currentOnResolved()
            requestBackgroundUpgrade()
        } else {
            foregroundLauncher.launch(LocationPermissions.FOREGROUND)
        }
    }
}
