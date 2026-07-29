package otaroid.arrivals.map

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.XYTileSource

/** CARTO serves the same tiles off four hosts; osmdroid rotates through them per request. */
private val CARTO_HOSTS = arrayOf("a", "b", "c", "d")

/**
 * CARTO's own maximum for these tiles. Asking past it gets nothing back, and osmdroid draws a
 * blank grid rather than upscaling the last zoom it had.
 */
private const val MAX_ZOOM = 20

/**
 * Whether to ask CARTO for its double-resolution tiles.
 *
 * The map is drawn with `isTilesScaledToDpi`, which stretches a tile to the device's density —
 * on a modern phone that is well over 2×, and a single-resolution tile's street names come out
 * mushy. A `@2x` tile is stretched about half as far and its labels stay sharp, at four times
 * the pixels to decode and hold.
 *
 * This is the knob to turn first if the map ever feels heavy: dropping to single resolution
 * quarters the tile memory and the decode cost, at the price of soft labels.
 */
private const val RETINA = true

private val TILE_SIZE = if (RETINA) 512 else 256

private val TILE_SUFFIX = if (RETINA) "@2x.png" else ".png"

/** Part of the source's name, so the two resolutions cannot share a tile cache. */
private val RESOLUTION_TAG = if (RETINA) "-2x" else ""

/**
 * The map's tiles: CARTO's *Dark Matter*, which is OpenStreetMap data drawn as a **basemap** —
 * street geometry and place names, and no points of interest at all.
 *
 * Two reasons it is here rather than [org.osmdroid.tileprovider.tilesource.TileSourceFactory
 * .MAPNIK], and neither can be fixed downstream of the tile server:
 *
 * *No POIs.* OSM's standard style paints a bus-stop glyph at every stop in the city, and a
 * raster tile is finished artwork: those glyphs are pixels in a PNG, so no overlay, colour
 * filter or z-order can take them back out. On this map the stops are the caller's own markers,
 * and a second set of them — un-tappable, in the wrong palette — reads as a fault. A style that
 * draws none is the only way to have just the one set.
 *
 * *Dark by design, not by inversion.* Standard-style labels are near-black on white paper, so
 * inverting the sheet turned them near-white and legible. A pale basemap's labels are already
 * grey, and inverting grey on white gives grey on black — the labels survive the filter and
 * come out unreadable. Dark Matter draws its labels light on dark to begin with, which is why
 * the map asks for no inversion (see `invertTiles`) and pays for no per-tile colour matrix.
 *
 * Attribution: CARTO's basemaps are free to use and need no key, and ask to be credited
 * alongside OSM — the credit drawn over the map must name both.
 */
val CartoDarkMatter: OnlineTileSourceBase = XYTileSource(
    "carto-dark-matter$RESOLUTION_TAG",
    0,
    MAX_ZOOM,
    TILE_SIZE,
    TILE_SUFFIX,
    CARTO_HOSTS.map { "https://$it.basemaps.cartocdn.com/dark_all/" }.toTypedArray(),
    "© OpenStreetMap contributors © CARTO",
)
