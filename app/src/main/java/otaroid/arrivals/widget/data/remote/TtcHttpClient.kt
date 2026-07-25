package otaroid.arrivals.widget.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

/** Public key the TTC web app ships with; not a secret, may rotate without notice. */
private const val API_KEY = "c0a2f304-551a-4d08-b8df-2c53ecd57f9f"

private const val REQUEST_TIMEOUT_MS = 20_000L

fun createTtcHttpClient(): HttpClient = HttpClient(OkHttp) {
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }
    install(HttpTimeout) {
        requestTimeoutMillis = REQUEST_TIMEOUT_MS
    }
    defaultRequest {
        header("X-Api-Key", API_KEY)
    }
}
