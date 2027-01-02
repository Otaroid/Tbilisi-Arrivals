package otaroid.arrivals.widget

import org.junit.Assert.assertEquals
import org.junit.Test
import otaroid.arrivals.widget.domain.Announced
import otaroid.arrivals.widget.domain.Cue
import otaroid.arrivals.widget.domain.cueFor

class TripCueTest {
    private val minute = 60_000L

    /** Times in minutes. */
    private fun cue(
        leaveAt: Int,
        now: Int,
        announced: Announced? = null,
        stillDue: Boolean = true,
        canSee: Boolean = true,
    ) = cueFor(leaveAt * minute, now * minute, announced, stillDue, canSee)

    private fun told(cue: Cue, leaveAt: Int, at: Int, due: Int = leaveAt + 5) =
        Announced(cue, leaveAt * minute, due * minute, at * minute)

    @Test fun `quiet, then five minutes before, then at leave time, each once`() {
        assertEquals(Cue.QUIET, cue(leaveAt = 20, now = 10))
        assertEquals(Cue.SOON, cue(leaveAt = 20, now = 15))
        assertEquals(Cue.QUIET, cue(leaveAt = 20, now = 17, announced = told(Cue.SOON, 20, at = 15)))
        assertEquals(Cue.NOW, cue(leaveAt = 20, now = 19, announced = told(Cue.SOON, 20, at = 15)))
        assertEquals(Cue.QUIET, cue(leaveAt = 20, now = 20, announced = told(Cue.NOW, 20, at = 19)))
    }

    @Test fun `small drift stays silent, three minutes does not`() {
        val soon = told(Cue.SOON, leaveAt = 20, at = 15)
        assertEquals(Cue.QUIET, cue(leaveAt = 22, now = 16, announced = soon))
        assertEquals(Cue.MOVED, cue(leaveAt = 23, now = 16, announced = soon))
    }

    @Test fun `a bus slipping right after leave now says so at once`() {
        val now = told(Cue.NOW, leaveAt = 20, at = 20, due = 25)
        assertEquals(Cue.MOVED, cue(leaveAt = 27, now = 21, announced = now, stillDue = false))
    }

    @Test fun `the next bus waits until the rider has had time to leave`() {
        val now = told(Cue.NOW, leaveAt = 20, at = 20, due = 25)
        assertEquals(Cue.HOLD, cue(leaveAt = 32, now = 22, announced = now))
        // Short walk: the bus has been and gone inside the hold, which is not it slipping.
        val near = told(Cue.NOW, leaveAt = 20, at = 20, due = 22)
        assertEquals(Cue.HOLD, cue(leaveAt = 32, now = 23, announced = near, stillDue = false))
        assertEquals(Cue.MOVED, cue(leaveAt = 32, now = 24, announced = now))
    }

    @Test fun `a moved time gets its own warnings again`() {
        val moved = told(Cue.MOVED, leaveAt = 32, at = 24)
        assertEquals(Cue.QUIET, cue(leaveAt = 32, now = 25, announced = moved))
        assertEquals(Cue.SOON, cue(leaveAt = 32, now = 27, announced = moved))
        assertEquals(Cue.NOW, cue(leaveAt = 32, now = 31, announced = moved))
        // Already told with four minutes to go: the next sound is leave time.
        assertEquals(Cue.QUIET, cue(leaveAt = 32, now = 29, announced = told(Cue.MOVED, 32, at = 28)))
    }

    @Test fun `a time moved up to this minute is leave now`() {
        assertEquals(Cue.NOW, cue(leaveAt = 16, now = 16, announced = told(Cue.SOON, 20, at = 15)))
    }

    @Test fun `silent after leave now when leaving cannot be seen`() {
        val now = told(Cue.NOW, leaveAt = 20, at = 20)
        assertEquals(Cue.QUIET, cue(leaveAt = 32, now = 30, announced = now, canSee = false))
        assertEquals(Cue.QUIET, cue(leaveAt = 27, now = 21, announced = now, stillDue = false, canSee = false))
    }
}
