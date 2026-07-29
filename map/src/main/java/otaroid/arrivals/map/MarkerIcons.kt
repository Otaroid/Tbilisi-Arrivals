package otaroid.arrivals.map

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toDrawable

/** A ring in the map's own background colour, so a dot still reads over a pale tile. */
private val Ring = 2.dp

/** The corner of the plate an icon marker sits on — square enough to read as a cell. */
private val PlateCorner = 2.dp

/**
 * How much of an icon marker is plate rather than artwork. The tiles under a marker are
 * whatever the city looks like there, so a glyph drawn edge to edge would be read against a
 * different backdrop in every part of town.
 */
private const val ICON_INSET = 0.16f

/** What two markers have to share to be drawn from the same bitmap. */
internal data class MarkerStyle(
    val color: Color,
    val diameter: Dp,
    @param:DrawableRes val iconRes: Int?,
)

internal val MapMarker.style: MarkerStyle get() = MarkerStyle(color, diameter, iconRes)

/**
 * One bitmap per distinct marker style, shared by every marker that wants it — a bitmap per
 * marker would be hundreds of them on every pan.
 */
internal fun markerIcons(
    styles: Set<MarkerStyle>,
    ring: Color,
    density: Density,
    resources: Resources,
): Map<MarkerStyle, Drawable> = styles.associateWith { style ->
    val sizePx = with(density) { style.diameter.roundToPx() }
    if (style.iconRes == null) {
        dot(
            resources = resources,
            color = style.color.toArgb(),
            ringColor = ring.toArgb(),
            diameterPx = sizePx,
            ringPx = with(density) { Ring.toPx() },
        )
    } else {
        icon(
            resources = resources,
            iconRes = style.iconRes,
            color = style.color.toArgb(),
            plateColor = ring.toArgb(),
            sizePx = sizePx,
            cornerPx = with(density) { PlateCorner.toPx() },
        )
    }
}

private fun dot(
    resources: Resources,
    color: Int,
    ringColor: Int,
    diameterPx: Int,
    ringPx: Float,
): Drawable {
    val bitmap = createBitmap(diameterPx, diameterPx)
    val canvas = Canvas(bitmap)
    val radius = diameterPx / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = ringColor
    canvas.drawCircle(radius, radius, radius, paint)
    paint.color = color
    canvas.drawCircle(radius, radius, radius - ringPx, paint)
    return bitmap.toDrawable(resources)
}

/**
 * The caller's drawable, tinted and baked into a bitmap of its own. Baked rather than handed
 * to osmdroid as it is, because every marker sharing one mutable drawable would share its
 * bounds and its tint — the last one set would win the whole map.
 */
private fun icon(
    resources: Resources,
    @DrawableRes iconRes: Int,
    color: Int,
    plateColor: Int,
    sizePx: Int,
    cornerPx: Float,
): Drawable {
    val bitmap = createBitmap(sizePx, sizePx)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = plateColor
    canvas.drawRoundRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), cornerPx, cornerPx, paint)
    val artwork = ResourcesCompat.getDrawable(resources, iconRes, null)
        ?: return bitmap.toDrawable(resources)
    val inset = (sizePx * ICON_INSET).toInt()
    // Mutated so the tint stays on this copy: a drawable loaded from resources may be shared
    // with whatever else asked for the same id.
    artwork.mutate().apply {
        setBounds(inset, inset, sizePx - inset, sizePx - inset)
        setTint(color)
        draw(canvas)
    }
    return bitmap.toDrawable(resources)
}
