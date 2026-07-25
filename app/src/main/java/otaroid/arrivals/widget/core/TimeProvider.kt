package otaroid.arrivals.widget.core

/** Wall clock, injected so snapshot timestamps are fakeable in tests. */
fun interface TimeProvider {
    fun nowMillis(): Long
}

object SystemTimeProvider : TimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
