package otaroid.arrivals.widget.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import java.util.concurrent.TimeUnit

/** Public key the TTC web app ships with; not a secret, may rotate without notice. */
private const val API_KEY = "c0a2f304-551a-4d08-b8df-2c53ecd57f9f"

private const val REQUEST_TIMEOUT_MS = 20_000L

/**
 * How many gateway calls the app allows itself at once. Boards are one request per stop,
 * so a nearby list of twenty stops would otherwise open twenty of them. Every call goes to
 * one host over one multiplexed connection, so this is set to clear that list in a few
 * waves rather than to spare sockets.
 */
const val MAX_PARALLEL_REQUESTS = 8

/**
 * OkHttp queues everything past its own per-host limit (5 by default), which would both
 * throttle the fan-out below [MAX_PARALLEL_REQUESTS] and hold requests in a queue where
 * [REQUEST_TIMEOUT_MS] is already ticking. The engine gets headroom instead; the real cap
 * lives in the arrivals repository, applied before a call starts.
 */
private const val MAX_ENGINE_REQUESTS = MAX_PARALLEL_REQUESTS + 2

private const val KEEP_ALIVE_MINUTES = 5L

fun createTtcHttpClient(): HttpClient = HttpClient(OkHttp) {
    engine {
        config {
            dispatcher(
                Dispatcher().apply {
                    maxRequests = MAX_ENGINE_REQUESTS
                    maxRequestsPerHost = MAX_ENGINE_REQUESTS
                },
            )
            // Every call goes to the same host, so keeping the sockets warm saves a TLS
            // handshake per board on each fan-out.
            connectionPool(
                ConnectionPool(MAX_ENGINE_REQUESTS, KEEP_ALIVE_MINUTES, TimeUnit.MINUTES),
            )
        }
    }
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
