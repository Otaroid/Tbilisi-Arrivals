package otaroid.arrivals.widget.session

import android.content.Context
import android.os.PowerManager

/**
 * Keeps the processor up while a service polls on a timer. A foreground service keeps the process
 * alive but not the processor: with the screen off a `delay` simply stops counting, and a bus
 * polled "every 30 s" from a pocket is polled whenever the phone happens to stir. Always with a
 * [timeoutMillis], so a service that dies without releasing it cannot hold the phone awake.
 */
internal fun Context.pollingWakeLock(timeoutMillis: Long): PowerManager.WakeLock =
    getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "arrivals:polling")
        .apply {
            setReferenceCounted(false)
            acquire(timeoutMillis)
        }

internal fun PowerManager.WakeLock?.releaseIfHeld() {
    if (this != null && isHeld) release()
}
