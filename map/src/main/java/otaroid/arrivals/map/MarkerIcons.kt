package otaroid.arrivals.map

import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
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
    val label: String? = null,
)

internal val MapMarker.style: MarkerStyle get() = MarkerStyle(color, diameter, iconRes, label)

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
        ).withLabel(style.label, style.color.toArgb(), resources, onPlate = false)
    } else {
        icon(
            resources = resources,
            iconRes = style.iconRes,
            color = style.color.toArgb(),
            plateColor = ring.toArgb(),
            sizePx = sizePx,
            cornerPx = with(density) { PlateCorner.toPx() },
            labelled = style.label != null,
        ).withLabel(style.label, style.color.toArgb(), resources, onPlate = true)
    }
}

/**
 * Writes [label] into a marker bitmap: under the glyph on an icon's plate (which left the room
 * for it), or centred on a dot in the plate's own colour so it reads against the fill.
 */
private fun BitmapDrawable.withLabel(label: String?, color: Int, resources: Resources, onPlate: Boolean): Drawable {
    label ?: return this
    val canvas = Canvas(bitmap)
    val size = bitmap.width.toFloat()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = if (onPlate) color else android.graphics.Color.BLACK
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        textSize = size * if (onPlate) LABEL_ON_PLATE else LABEL_ON_DOT
    }
    val baseline = if (onPlate) size * (1f - ICON_INSET / 2f) else size / 2f - (paint.descent() + paint.ascent()) / 2f
    canvas.drawText(label, size / 2f, baseline, paint)
    return this
}

/** Caption height as a share of the marker, under a glyph and on a bare dot. */
private const val LABEL_ON_PLATE = 0.28f
private const val LABEL_ON_DOT = 0.6f

private fun dot(
    resources: Resources,
    color: Int,
    ringColor: Int,
    diameterPx: Int,
    ringPx: Float,
): BitmapDrawable {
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
    labelled: Boolean,
): BitmapDrawable {
    val bitmap = createBitmap(sizePx, sizePx)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = plateColor
    canvas.drawRoundRect(0f, 0f, sizePx.toFloat(), sizePx.toFloat(), cornerPx, cornerPx, paint)
    val artwork = ResourcesCompat.getDrawable(resources, iconRes, null)
        ?: return bitmap.toDrawable(resources)
    val inset = (sizePx * ICON_INSET).toInt()
    // A labelled icon gives up its bottom stretch to the caption.
    val bottom = if (labelled) (sizePx * (1f - LABEL_ON_PLATE - ICON_INSET / 2f)).toInt() else sizePx - inset
    // Mutated so the tint stays on this copy: a drawable loaded from resources may be shared
    // with whatever else asked for the same id.
    artwork.mutate().apply {
        val side = bottom - inset
        val left = (sizePx - side) / 2
        setBounds(left, inset, left + side, bottom)
        setTint(color)
        draw(canvas)
    }
    return bitmap.toDrawable(resources)
}
