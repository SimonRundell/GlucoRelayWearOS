package uk.org.rundell.glucorelaywearos.settings

import android.content.Context
import androidx.core.content.edit
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "glucorelaywearos_settings")

/**
 * MCP endpoint URL + poll interval -> DataStore (Preferences); the device API key ->
 * EncryptedSharedPreferences (androidx.security-crypto), never plain SharedPreferences.
 * Same split as GlucoRelayWatch's AppSettings - it's the same key GlucoRelay itself uses
 * to post readings, since the MCP endpoint authenticates with that identical Bearer token.
 */
class AppSettings(context: Context) {
    private val appContext = context.applicationContext

    val mcpEndpointUrl: Flow<String> = appContext.dataStore.data.map { it[MCP_ENDPOINT_URL_KEY] ?: DEFAULT_MCP_ENDPOINT_URL }

    val pollIntervalMinutes: Flow<Int> = appContext.dataStore.data.map {
        it[POLL_INTERVAL_MINUTES_KEY] ?: DEFAULT_POLL_INTERVAL_MINUTES
    }

    suspend fun setMcpEndpointUrl(url: String) {
        appContext.dataStore.edit { it[MCP_ENDPOINT_URL_KEY] = url.trim() }
    }

    suspend fun setPollIntervalMinutes(minutes: Int) {
        appContext.dataStore.edit {
            it[POLL_INTERVAL_MINUTES_KEY] = minutes.coerceIn(MIN_POLL_INTERVAL_MINUTES, MAX_POLL_INTERVAL_MINUTES)
        }
    }

    /** Last time the complication was actually refreshed with new data - a Flow so the Status UI updates live. */
    val lastSyncedAtUtcMillis: Flow<Long> = appContext.dataStore.data.map { it[LAST_SYNCED_AT_KEY] ?: 0L }

    suspend fun setLastSyncedAtUtcMillis(utcMillis: Long) {
        appContext.dataStore.edit { it[LAST_SYNCED_AT_KEY] = utcMillis }
    }

    /**
     * The captured_at of the last reading actually rendered, so the refresh worker can skip
     * requesting a complication update for an unchanged reading on every poll tick.
     */
    suspend fun getLastSentCapturedAt(): String? =
        appContext.dataStore.data.first()[LAST_SENT_CAPTURED_AT_KEY]

    suspend fun setLastSentCapturedAt(capturedAt: String) {
        appContext.dataStore.edit { it[LAST_SENT_CAPTURED_AT_KEY] = capturedAt }
    }

    // Lazy because MasterKey generation touches the Android Keystore - avoid doing that
    // until a caller actually needs the API key.
    private val securePrefs by lazy {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            appContext,
            SECURE_PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun getApiKey(): String = securePrefs.getString(API_KEY_PREF, "") ?: ""

    fun setApiKey(apiKey: String) {
        // A pasted key can easily carry a trailing newline/whitespace from whatever it was
        // copied from - OkHttp rejects any Authorization header value containing a control
        // character, so an untrimmed key fails every single fetch with no obvious symptom
        // beyond the complication quietly showing no data. Confirmed live on real hardware.
        securePrefs.edit { putString(API_KEY_PREF, apiKey.trim()) }
    }

    companion object {
        private val MCP_ENDPOINT_URL_KEY = stringPreferencesKey("mcp_endpoint_url")
        private val POLL_INTERVAL_MINUTES_KEY = intPreferencesKey("poll_interval_minutes")
        private val LAST_SYNCED_AT_KEY = longPreferencesKey("last_synced_at_utc_millis")
        private val LAST_SENT_CAPTURED_AT_KEY = stringPreferencesKey("last_sent_captured_at")
        private const val SECURE_PREFS_FILE_NAME = "glucorelaywearos_secure_prefs"
        private const val API_KEY_PREF = "api_key"

        // Pre-filled for the same reason as GlucoRelayWatch's default: closed testing,
        // still editable, anyone self-hosting overrides it.
        const val DEFAULT_MCP_ENDPOINT_URL = "https://glucose.simonrundell.com/api/mcp.php"
        // WorkManager enforces a 15-minute floor on periodic work, the same platform limit
        // that applies on Wear OS as on a phone.
        const val DEFAULT_POLL_INTERVAL_MINUTES = 15
        const val MIN_POLL_INTERVAL_MINUTES = 15
        const val MAX_POLL_INTERVAL_MINUTES = 60
    }
}
