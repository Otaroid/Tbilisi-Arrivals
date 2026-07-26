package otaroid.arrivals.widget

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import otaroid.arrivals.widget.data.local.entity.FavoriteStopEntity
import otaroid.arrivals.widget.data.local.entity.toDomain
import otaroid.arrivals.widget.data.local.entity.toEntity
import otaroid.arrivals.widget.domain.model.FavoriteStop
import otaroid.arrivals.widget.domain.model.toCustomName
import otaroid.arrivals.widget.ui.main.MainUiState
import otaroid.arrivals.widget.ui.main.renaming
import otaroid.arrivals.widget.ui.main.withRenameText
import otaroid.arrivals.widget.ui.main.withoutRename

class FavoriteNameTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `an unnamed favorite shows the official stop name`() {
        assertEquals("Rustaveli 4", favorite().displayName)
    }

    @Test
    fun `a named favorite shows the rider's label`() {
        assertEquals("HOME", favorite(customName = "HOME").displayName)
    }

    @Test
    fun `a blank label is no label`() {
        assertNull("   ".toCustomName())
        assertNull("".toCustomName())
        assertNull(null.toCustomName())
    }

    @Test
    fun `a label is stored trimmed`() {
        assertEquals("HOME", "  HOME ".toCustomName())
    }

    @Test
    fun `the label survives a round trip through storage`() {
        val stored = favorite(customName = "HOME").toEntity()

        assertEquals("HOME", json.decodeFromString<FavoriteStopEntity>(
            json.encodeToString(stored),
        ).toDomain().customName)
    }

    @Test
    fun `favorites saved before naming decode unnamed`() {
        val legacy = """{"id":"1","code":"1","name":"Rustaveli 4","routes":["306"]}"""

        val decoded = json.decodeFromString<FavoriteStopEntity>(legacy).toDomain()

        assertNull(decoded.customName)
        assertEquals("Rustaveli 4", decoded.displayName)
    }

    @Test
    fun `the prompt opens on the label already in use`() {
        val rename = MainUiState().renaming(favorite(customName = "HOME")).rename

        assertEquals("HOME", rename?.text)
        assertEquals("Rustaveli 4", rename?.officialName)
        assertFalse(rename!!.isClearing)
    }

    @Test
    fun `emptying the field falls back to the official name`() {
        val rename = MainUiState().renaming(favorite(customName = "HOME"))
            .withRenameText("  ")
            .rename

        assertTrue(rename!!.isClearing)
        assertEquals("Rustaveli 4", rename.preview)
    }

    @Test
    fun `typing previews the label the board will read`() {
        val rename = MainUiState().renaming(favorite()).withRenameText(" WORK ").rename

        assertEquals("WORK", rename?.preview)
    }

    @Test
    fun `dismissing closes the prompt`() {
        assertNull(MainUiState().renaming(favorite()).withoutRename().rename)
    }

    private fun favorite(customName: String? = null) = FavoriteStop(
        id = "1",
        code = "1",
        name = "Rustaveli 4",
        routeFilter = setOf("306"),
        customName = customName,
    )
}
