package otaroid.arrivals.widget.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import otaroid.arrivals.widget.data.remote.dto.ArrivalDto
import otaroid.arrivals.widget.data.remote.dto.StopDto

/** Network contract for the Tbilisi Transport Company gateway. */
interface TtcApi {
    suspend fun stops(locale: String = DEFAULT_LOCALE): List<StopDto>

    suspend fun arrivals(stopId: String, locale: String = DEFAULT_LOCALE): List<ArrivalDto>

    companion object {
        const val DEFAULT_LOCALE = "en"
    }
}

/**
 * Ktor implementation of the unofficial TTC gateway. Same API and key the official
 * transit.ttc.com.ge web app ships with; may rotate without notice.
 */
class KtorTtcApi(private val client: HttpClient) : TtcApi {
    override suspend fun stops(locale: String): List<StopDto> =
        client.get("$BASE_URL/stops") {
            parameter("locale", locale)
        }.body()

    override suspend fun arrivals(stopId: String, locale: String): List<ArrivalDto> =
        client.get("$BASE_URL/stops/$stopId/arrival-times") {
            parameter("locale", locale)
            parameter("ignoreScheduledArrivalTimes", "false")
        }.body()

    private companion object {
        const val BASE_URL = "https://transit.ttc.com.ge/pis-gateway/api/v2"
    }
}
