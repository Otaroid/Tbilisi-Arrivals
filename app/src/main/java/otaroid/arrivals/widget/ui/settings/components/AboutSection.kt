package otaroid.arrivals.widget.ui.settings.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import otaroid.arrivals.widget.BuildConfig
import otaroid.arrivals.widget.ui.preview.BoardPreview
import otaroid.arrivals.widget.ui.preview.PreviewBoard
import otaroid.arrivals.widget.ui.theme.ArrivalsTheme

/** What this app is, where its arrivals come from, and which build is installed. */
@Composable
fun AboutSection() {
    SettingsSection(title = "ABOUT") {
        Text(
            "TBILISI ARRIVALS ${BuildConfig.VERSION_NAME}",
            style = ArrivalsTheme.styles.arrival,
        )
        Text(
            "LIVE BUS ARRIVALS FOR TBILISI, ON A HOME-SCREEN BOARD.",
            style = ArrivalsTheme.styles.info,
            modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            "ARRIVALS COME FROM THE TTC TRANSIT GATEWAY, WHICH IS UNOFFICIAL AND CAN GO " +
                "QUIET WITHOUT NOTICE — A STOP READING \"NO DATA\" IS USUALLY THAT.",
            style = ArrivalsTheme.styles.caption,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@BoardPreview
@Composable
private fun AboutSectionPreview() {
    PreviewBoard { AboutSection() }
}
