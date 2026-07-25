package otaroid.arrivals.widget.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import otaroid.arrivals.widget.data.local.decodeOrNull
import otaroid.arrivals.widget.data.local.entity.WidgetSnapshotEntity
import otaroid.arrivals.widget.data.local.entity.toDomain
import otaroid.arrivals.widget.data.local.entity.toEntity
import otaroid.arrivals.widget.data.local.arrivalsJson
import otaroid.arrivals.widget.data.local.arrivalsPreferences
import otaroid.arrivals.widget.domain.model.WidgetSnapshot
import otaroid.arrivals.widget.domain.repository.WidgetSnapshotRepository

// v2: the stored arrival shape changed; a legacy payload simply fails to decode and the
// widget shows "LOADING…" until the refresh that follows every widget update lands.
private val SNAPSHOT_KEY = stringPreferencesKey("widget_snapshot_v2")

class DefaultWidgetSnapshotRepository(context: Context) : WidgetSnapshotRepository {
    private val preferences = context.arrivalsPreferences

    override val snapshot: Flow<WidgetSnapshot?> = preferences.data.map { stored ->
        decodeOrNull<WidgetSnapshotEntity>(stored[SNAPSHOT_KEY])?.toDomain()
    }

    override suspend fun save(snapshot: WidgetSnapshot) {
        val raw = arrivalsJson.encodeToString(snapshot.toEntity())
        preferences.edit { it[SNAPSHOT_KEY] = raw }
    }
}
