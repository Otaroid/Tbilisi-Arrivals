package otaroid.arrivals.widget.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.serialization.json.Json

/**
 * Single Preferences DataStore for the whole app. Values are stored as JSON strings so
 * structured state (favorites, widget snapshot) fits in a key/value store.
 */
internal val Context.arrivalsPreferences: DataStore<Preferences> by preferencesDataStore(name = "arrivals")

internal val arrivalsJson = Json { ignoreUnknownKeys = true }

/** Decodes stored JSON, treating any corrupt or stale payload as absent. */
internal inline fun <reified T> decodeOrNull(raw: String?): T? =
    raw?.let { runCatching { arrivalsJson.decodeFromString<T>(it) }.getOrNull() }
