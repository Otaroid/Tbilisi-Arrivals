package otaroid.arrivals.map

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.XYTileSource

/**
 * The highest zoom openstreetmap.org renders. Asking past it gets nothing back, and osmdroid
 * draws a blank grid rather than upscaling the last zoom it had.
 */
private const val MAX_ZOOM = 19

/**
 * The map's tiles: OpenStreetMap's own *standard* style, served by openstreetmap.org — the map
 * uses OSM's infrastructure and nobody else's.
 *
 * *Drawn as a negative.* The standard style is pale paper with near-black labels, so the map
 * inverts every tile (`invertTiles`, on by default): the labels come out near-white on dark and
 * stay legible on the board's black. A pale *basemap* would not survive this — its grey labels
 * invert to grey — which is why the source is the full style and not a light basemap.
 *
 * *Its bus stops are baked in.* The standard style paints a stop glyph at every bus stop, and a
 * raster tile is finished artwork, so nothing downstream can remove them. The caller's markers
 * are sized to sit over them; where OSM and the gateway place a stop a few metres apart, both
 * can show. Accepted as the price of OSM-only tiles.
 *
 * *Single resolution.* openstreetmap.org has no `@2x` tiles, so street names are softer on a
 * dense screen than a retina source would give.
 *
 * Usage policy: a real User-Agent (set in `configureOsmdroid`), at most two download threads,
 * honour caching, and credit "© OpenStreetMap contributors" wherever the tiles are drawn.
 */
val OsmStandard: OnlineTileSourceBase = XYTileSource(
    "osm-standard",
    0,
    MAX_ZOOM,
    256,
    ".png",
    arrayOf("https://tile.openstreetmap.org/"),
    "© OpenStreetMap contributors",
)
