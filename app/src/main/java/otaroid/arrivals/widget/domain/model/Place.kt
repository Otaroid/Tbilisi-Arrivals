package otaroid.arrivals.widget.domain.model

/** A spot the rider leaves from ("HOME", "WORK"), saved from a location fix. */
data class Place(
    val id: String,
    val name: String,
    val coordinates: Coordinates,
)
