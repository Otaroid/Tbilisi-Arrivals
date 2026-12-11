package otaroid.arrivals.widget.data.ai

import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import otaroid.arrivals.widget.core.safeCall
import otaroid.arrivals.widget.domain.repository.AssistantRepository

/** Low: every prompt here wants one reading of the input, not a creative one. */
private const val TEMPERATURE = 0.2f

/** ML Kit's Prompt API over AICore. No key and no network: the model lives on the phone. */
class GeminiNanoAssistant(private val scope: CoroutineScope) : AssistantRepository {

    // One client for the process. It lives in the container, which outlives every screen,
    // so there is no screen whose end should close() it.
    private val model: GenerativeModel by lazy { Generation.getClient() }

    // AICore runs one inference at a time and answers BUSY to a second; queue them instead.
    private val gate = Mutex()
    private val downloading = AtomicBoolean(false)

    override suspend fun isSupported(): Boolean = status() != FeatureStatus.UNAVAILABLE

    override suspend fun ask(prompt: String, maxOutputTokens: Int): String? {
        when (status()) {
            FeatureStatus.AVAILABLE -> Unit
            FeatureStatus.DOWNLOADABLE -> return null.also { download() }
            else -> return null
        }
        return gate.withLock {
            safeCall {
                model.generateContent(
                    generateContentRequest(TextPart(prompt)) {
                        temperature = TEMPERATURE
                        this.maxOutputTokens = maxOutputTokens
                    },
                ).candidates.firstOrNull()?.text
            }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        }
    }

    /** Anything the binder throws — an AICore too old, a missing system service — is "unavailable". */
    private suspend fun status(): Int =
        safeCall { model.checkStatus() }.getOrDefault(FeatureStatus.UNAVAILABLE)

    /**
     * AICore keeps the model for every app on the phone, so this is a one-off. It runs on the
     * app scope: a screen closing mid-download must not throw away what came down.
     */
    private fun download() {
        if (!downloading.compareAndSet(false, true)) return
        scope.launch {
            safeCall { model.download().collect {} }
            downloading.set(false)
        }
    }
}
