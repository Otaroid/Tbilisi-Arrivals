package otaroid.arrivals.widget

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import otaroid.arrivals.widget.data.remote.dto.NominatimPlaceDto
import otaroid.arrivals.widget.data.remote.dto.OsrmRouteResponseDto
import otaroid.arrivals.widget.data.remote.dto.coordinates
import otaroid.arrivals.widget.data.remote.dto.walkSeconds
import otaroid.arrivals.widget.domain.model.Coordinates

class OsmDtosTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun `nominatim result parses to coordinates`() {
        val dto = json.decodeFromString<List<NominatimPlaceDto>>(
            """[{"lat":"41.7105","lon":"44.7570","name":"Vake Park","display_name":"Vake Park, Tbilisi","osm_id":1}]""",
        ).single()
        assertEquals(Coordinates(41.7105, 44.7570), dto.coordinates())
        assertEquals("Vake Park", dto.name)
    }

    @Test fun `garbled nominatim coordinates are null`() {
        assertNull(NominatimPlaceDto(lat = "x", lon = "44.7").coordinates())
    }

    @Test fun `osrm ok route gives rounded seconds`() {
        val dto = json.decodeFromString<OsrmRouteResponseDto>("""{"code":"Ok","routes":[{"duration":412.6,"distance":530}]}""")
        assertEquals(413, dto.walkSeconds())
    }

    @Test fun `osrm without a route is null`() {
        assertNull(json.decodeFromString<OsrmRouteResponseDto>("""{"code":"NoRoute"}""").walkSeconds())
    }
}
