package otaroid.arrivals.widget.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

private const val OSM_TIMEOUT_MS = 20_000L

/**
 * The client for openstreetmap.org's community services (Nominatim, FOSSGIS OSRM). Kept apart
 * from the TTC client so the gateway's API key never travels to them, and so it carries the
 * identifying User-Agent both usage policies require — a request without one gets blocked.
 */
fun createOsmHttpClient(userAgent: String): HttpClient = HttpClient(OkHttp) {
    install(ContentNegotiation) {
        json(Json { ignoreUnknownKeys = true })
    }
    install(HttpTimeout) {
        requestTimeoutMillis = OSM_TIMEOUT_MS
    }
    defaultRequest {
        header(HttpHeaders.UserAgent, userAgent)
    }
}
