package otaroid.arrivals.widget.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * The transit-board palette: amber LED on black. Shared by the app and the widget so
 * both surfaces stay in sync — Glance wraps these in its own `ColorProvider`.
 */
object BoardColors {
    val Black = Color(0xFF000000)
    val Panel = Color(0xFF0A0A0A)
    val Amber = Color(0xFFFFB300)
    val AmberDim = Color(0xFF8F6A00)
    val GridLine = Color(0xFF262626)
    val Alert = Color(0xFFFF5252)
}
