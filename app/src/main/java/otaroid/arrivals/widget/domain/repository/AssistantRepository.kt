package otaroid.arrivals.widget.domain.repository

/**
 * On-device Gemini Nano. Every reply is a model's guess: callers check it against the data it
 * was given before any of it reaches the board, and read null as "nothing to add".
 */
interface AssistantRepository {
    /** The phone can run Nano now or once its download finishes — the gate for the ASK screen. */
    suspend fun isSupported(): Boolean

    /**
     * The model's reply, or null: not on this phone, still downloading, busy, over the app's
     * battery quota, or the app is not in the foreground — AICore refuses background use, so
     * nothing behind the widget or a notification can ask.
     */
    suspend fun ask(prompt: String, maxOutputTokens: Int): String?
}
