package otaroid.arrivals.widget.domain.model

data class Coordinates(
    val latitude: Double,
    val longitude: Double,
) {
    companion object {
        /** Liberty Square — origin used when no usable device fix is available. */
        val TBILISI_CENTER = Coordinates(latitude = 41.6938, longitude = 44.8015)
    }
}
