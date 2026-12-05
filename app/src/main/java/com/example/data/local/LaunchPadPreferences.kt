package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ClassRecording
import com.example.data.model.DEFAULT_WIDGET_LAYOUT
import com.example.data.model.StoredClassConnectEvent
import com.example.data.model.WidgetInstance
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore by preferencesDataStore(name = "canvas_launchpad_prefs")

@Serializable
data class SavedWeatherLocation(
    val type: String, // "query" or "coords"
    val query: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
)

data class OAuthSession(
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtMs: Long?,
)

class LaunchPadPreferences(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        private val KEY_DARK_MODE = booleanPreferencesKey("dark_mode")
        private val KEY_WIDGETS = stringPreferencesKey("widgets_json_v1")
        private val KEY_BELL_ENABLED = booleanPreferencesKey("bell_enabled")
        private val KEY_WEATHER_UNIT = stringPreferencesKey("weather_unit")
        private val KEY_WEATHER_LOCATION = stringPreferencesKey("weather_location_json")
        private val KEY_OAUTH_ACCESS_TOKEN = stringPreferencesKey("oauth_access_token")
        private val KEY_OAUTH_REFRESH_TOKEN = stringPreferencesKey("oauth_refresh_token")
        private val KEY_OAUTH_EXPIRES_AT = longPreferencesKey("oauth_expires_at")
        private val KEY_PENDING_OAUTH_STATE = stringPreferencesKey("pending_oauth_state")
        private val KEY_PENDING_OAUTH_STATE_AT = longPreferencesKey("pending_oauth_state_at")
        private val KEY_RECORDINGS = stringPreferencesKey("local_recordings_json")
        private val KEY_EVENTS = stringPreferencesKey("local_cc_events_json")
    }

    val darkModeFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_DARK_MODE] ?: true
    }

    val widgetsFlow: Flow<List<WidgetInstance>> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_WIDGETS]
        if (raw.isNullOrBlank()) {
            DEFAULT_WIDGET_LAYOUT
        } else {
            try {
                val parsed = json.decodeFromString<List<WidgetInstance>>(raw)
                parsed.ifEmpty { DEFAULT_WIDGET_LAYOUT }
            } catch (_: Exception) {
                DEFAULT_WIDGET_LAYOUT
            }
        }
    }

    val bellEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_BELL_ENABLED] ?: true
    }

    val weatherUnitFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[KEY_WEATHER_UNIT] ?: "F"
    }

    val weatherLocationFlow: Flow<SavedWeatherLocation?> = context.dataStore.data.map { prefs ->
        val raw = prefs[KEY_WEATHER_LOCATION] ?: return@map null
        try {
            json.decodeFromString<SavedWeatherLocation>(raw)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.dataStore.edit { it[KEY_DARK_MODE] = enabled }
    }

    suspend fun saveWidgets(widgets: List<WidgetInstance>) {
        context.dataStore.edit { it[KEY_WIDGETS] = json.encodeToString(widgets) }
    }

    suspend fun setBellEnabled(enabled: Boolean) {
        context.dataStore.edit { it[KEY_BELL_ENABLED] = enabled }
    }

    suspend fun setWeatherUnit(unit: String) {
        context.dataStore.edit { it[KEY_WEATHER_UNIT] = unit }
    }

    suspend fun saveWeatherLocation(loc: SavedWeatherLocation?) {
        context.dataStore.edit { prefs ->
            if (loc == null) prefs.remove(KEY_WEATHER_LOCATION)
            else prefs[KEY_WEATHER_LOCATION] = json.encodeToString(loc)
        }
    }

    suspend fun getOAuthSession(): OAuthSession? {
        val prefs = context.dataStore.data.first()
        val token = prefs[KEY_OAUTH_ACCESS_TOKEN]?.takeIf { it.isNotBlank() } ?: return null
        return OAuthSession(
            accessToken = token,
            refreshToken = prefs[KEY_OAUTH_REFRESH_TOKEN]?.takeIf { it.isNotBlank() },
            expiresAtMs = prefs[KEY_OAUTH_EXPIRES_AT],
        )
    }

    suspend fun saveOAuthSession(session: OAuthSession?) {
        context.dataStore.edit { prefs ->
            if (session == null) {
                prefs.remove(KEY_OAUTH_ACCESS_TOKEN)
                prefs.remove(KEY_OAUTH_REFRESH_TOKEN)
                prefs.remove(KEY_OAUTH_EXPIRES_AT)
            } else {
                prefs[KEY_OAUTH_ACCESS_TOKEN] = session.accessToken
                if (session.refreshToken != null) {
                    prefs[KEY_OAUTH_REFRESH_TOKEN] = session.refreshToken
                }
                if (session.expiresAtMs != null) {
                    prefs[KEY_OAUTH_EXPIRES_AT] = session.expiresAtMs
                }
            }
        }
    }

    suspend fun savePendingOAuthState(state: String?) {
        context.dataStore.edit { prefs ->
            if (state.isNullOrBlank()) {
                prefs.remove(KEY_PENDING_OAUTH_STATE)
                prefs.remove(KEY_PENDING_OAUTH_STATE_AT)
            } else {
                prefs[KEY_PENDING_OAUTH_STATE] = state
                prefs[KEY_PENDING_OAUTH_STATE_AT] = System.currentTimeMillis()
            }
        }
    }

    suspend fun consumePendingOAuthState(maxAgeMs: Long = 15 * 60 * 1000L): String? {
        var matched: String? = null
        val now = System.currentTimeMillis()
        context.dataStore.edit { prefs ->
            val stored = prefs[KEY_PENDING_OAUTH_STATE]?.takeIf { it.isNotBlank() }
            val createdAt = prefs[KEY_PENDING_OAUTH_STATE_AT] ?: 0L
            prefs.remove(KEY_PENDING_OAUTH_STATE)
            prefs.remove(KEY_PENDING_OAUTH_STATE_AT)
            if (stored != null && createdAt > 0L && (now - createdAt) in 0L..maxAgeMs) {
                matched = stored
            }
        }
        return matched
    }

    suspend fun loadRecordings(): List<ClassRecording> {
        val raw = context.dataStore.data.first()[KEY_RECORDINGS] ?: return emptyList()
        return try {
            json.decodeFromString<List<ClassRecording>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveRecordings(list: List<ClassRecording>) {
        context.dataStore.edit { it[KEY_RECORDINGS] = json.encodeToString(list) }
    }

    suspend fun loadStoredEvents(): List<StoredClassConnectEvent> {
        val raw = context.dataStore.data.first()[KEY_EVENTS] ?: return emptyList()
        return try {
            json.decodeFromString<List<StoredClassConnectEvent>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun saveStoredEvents(list: List<StoredClassConnectEvent>) {
        context.dataStore.edit { it[KEY_EVENTS] = json.encodeToString(list) }
    }
}
