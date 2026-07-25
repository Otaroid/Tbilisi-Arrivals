package otaroid.arrivals.widget.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/** Location grants the app needs, in one place so UI and data agree on the rules. */
object LocationPermissions {
    val FOREGROUND = arrayOf(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
    )

    fun hasForeground(context: Context): Boolean = FOREGROUND.any { isGranted(context, it) }

    /**
     * Below API 29 the foreground grant already covers background reads, so the widget
     * worker can locate the device; from API 29 it is a separate grant.
     */
    fun hasBackground(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            isGranted(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    /** True when the background grant is both needed and askable (foreground already held). */
    fun needsBackgroundUpgrade(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            hasForeground(context) &&
            !hasBackground(context)

    private fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
