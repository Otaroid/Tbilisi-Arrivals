package otaroid.arrivals.widget.core

import kotlin.coroutines.cancellation.CancellationException

/**
 * [runCatching] for suspending code. Unlike `runCatching` it never swallows
 * [CancellationException], so a cancelled caller still unwinds instead of
 * observing a bogus [Result.failure].
 */
suspend inline fun <T> safeCall(crossinline block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Throwable) {
        Result.failure(error)
    }
