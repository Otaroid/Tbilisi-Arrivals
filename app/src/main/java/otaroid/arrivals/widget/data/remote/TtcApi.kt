package otaroid.arrivals.widget.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import java.time.Instant
import java.time.format.DateTimeFormatter
import otaroid.arrivals.widget.data.remote.dto.ArrivalDto
import otaroid.arrivals.widget.data.remote.dto.PlanDto
import otaroid.arrivals.widget.domain.model.Coordinates
import otaroid.arrivals.widget.domain.model.TBILISI_ZONE
import otaroid.arrivals.widget.data.remote.dto.StopDto

/** Network contract for the Tbilisi Transport Company gateway. */
interface TtcApi {
    suspend fun stops(locale: String = DEFAULT_LOCALE): List<StopDto>

    suspend fun arrivals(stopId: String, locale: String = DEFAULT_LOCALE): List<ArrivalDto>

    /**
     * Door-to-door itineraries from [from], realtime included: leaving at [atMillis], or arriving
     * by it when [arriveBy].
     */
    suspend fun plan(from: Coordinates, to: Coordinates, atMillis: Long, arriveBy: Boolean = false): PlanDto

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

    override suspend fun plan(from: Coordinates, to: Coordinates, atMillis: Long, arriveBy: Boolean): PlanDto {
        val at = Instant.ofEpochMilli(atMillis).atZone(TBILISI_ZONE)
        return client.get("$BASE_URL/plan") {
            parameter("fromPlace", "${from.latitude},${from.longitude}")
            parameter("toPlace", "${to.latitude},${to.longitude}")
            parameter("departMode", if (arriveBy) "arriveBy" else "departAt")
            parameter("date", at.format(DateTimeFormatter.ISO_LOCAL_DATE))
            parameter("time", at.format(DateTimeFormatter.ofPattern("HH:mm")))
            parameter("modes", "WALK,BUS,SUBWAY,GONDOLA")
            parameter("optimize", "quick")
            parameter("ignoreRealtimeUpdates", "false")
            parameter("locale", TtcApi.DEFAULT_LOCALE)
        }.body()
    }

    private companion object {
        const val BASE_URL = "https://transit.ttc.com.ge/pis-gateway/api/v2"
    }
}
