package otaroid.arrivals.widget.domain

import kotlin.math.abs

/** The heads-up comes this long before leave time, then again at it. */
const val WARN_MILLIS = 5 * 60_000L

/** A leave time has to move this far from what the rider was told to be worth a second buzz. */
const val MOVED_MILLIS = 3 * 60_000L

/** Leaving takes a while to see — the fence is 150 m out and lags — so the next bus waits for it. */
const val DEPARTURE_HOLD_MILLIS = 4 * 60_000L

/** Alarms and polls land a few seconds late; within this, it is still time. */
private const val WARN_SLOP_MILLIS = 30_000L
private const val NOW_MILLIS = 60_000L

/** What to do with the rider's leave time after one more look at the bus. */
enum class Cue {
    /** Update the ongoing line without a sound. */
    QUIET,

    /** Leave everything as it stands: the rider was just sent off and may already be walking. */
    HOLD,

    /** Nearly time. */
    SOON,

    /** Time. */
    NOW,

    /** The time the rider was told aloud is no longer right. */
    MOVED,
}

/** What the rider was last told aloud: to leave at [leaveAtMillis] for a bus due [dueAtMillis]. */
data class Announced(
    val cue: Cue,
    val leaveAtMillis: Long,
    val dueAtMillis: Long,
    val atMillis: Long,
)

/** True while the rider has been sent off so recently that they may be on their way unseen. */
fun Announced?.isHolding(nowMillis: Long): Boolean =
    this != null && cue == Cue.NOW && nowMillis < atMillis + DEPARTURE_HOLD_MILLIS

/**
 * Whether the new leave time deserves a sound, for a rider who has not been seen leaving.
 *
 * After `LEAVE NOW` a later time means one of two things. The bus slipped: its old due time has
 * not come yet and nothing is expected around it any more ([announcedBusStillDue] is false) —
 * say so at once, there is still time to sit down. Or the rider's bus is simply out of reach by
 * now and this is the one after it — that waits out the hold, in case they did leave.
 *
 * [canSeeLeaving] is false without background location. Then nobody knows whether the rider is
 * still there once told to go, so nothing makes a sound after `LEAVE NOW`.
 */
fun cueFor(
    leaveAtMillis: Long,
    nowMillis: Long,
    announced: Announced?,
    announcedBusStillDue: Boolean,
    canSeeLeaving: Boolean,
): Cue {
    val leaveIn = leaveAtMillis - nowMillis
    val timely = when {
        leaveIn <= NOW_MILLIS -> Cue.NOW
        leaveIn <= WARN_MILLIS + WARN_SLOP_MILLIS -> Cue.SOON
        else -> null
    }
    if (announced == null) return timely ?: Cue.QUIET
    val sentOff = announced.cue == Cue.NOW
    if (sentOff && !canSeeLeaving) return Cue.QUIET
    if (abs(leaveAtMillis - announced.leaveAtMillis) >= MOVED_MILLIS) {
        val slipped = nowMillis < announced.dueAtMillis && !announcedBusStillDue
        if (announced.isHolding(nowMillis) && !slipped) return Cue.HOLD
        return if (timely == Cue.NOW) Cue.NOW else Cue.MOVED
    }
    return when {
        sentOff -> Cue.QUIET
        timely == Cue.NOW -> Cue.NOW
        // MOVED inside the last five minutes has already said it; anything earlier has not.
        timely == Cue.SOON && announced.cue != Cue.SOON &&
            announced.atMillis < announced.leaveAtMillis - WARN_MILLIS - WARN_SLOP_MILLIS -> Cue.SOON
        else -> Cue.QUIET
    }
}
