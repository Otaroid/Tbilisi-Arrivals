package otaroid.arrivals.widget.domain.model

data class Stop(
    val id: String,
    val code: String?,
    val name: String,
    val coordinates: Coordinates,
)

data class NearbyStop(
    val stop: Stop,
    val distanceMeters: Double,
)
