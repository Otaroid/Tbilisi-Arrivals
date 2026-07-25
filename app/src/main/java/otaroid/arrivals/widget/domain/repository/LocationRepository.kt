package otaroid.arrivals.widget.domain.repository

import otaroid.arrivals.widget.domain.model.Coordinates

interface LocationRepository {
    /**
     * Current device position, or null when it is denied, unavailable, or outside the
     * transit service area. Callers treat null as "use [Coordinates.TBILISI_CENTER]".
     */
    suspend fun currentCoordinates(): Coordinates?
}
