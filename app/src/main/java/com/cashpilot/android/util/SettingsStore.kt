package com.cashpilot.android.util

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cashpilot.android.model.KnownApps
import com.cashpilot.android.model.Settings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = SettingsStore.FILE_NAME)

object SettingsStore {
    /** The DataStore name. res/xml/data_extraction_rules.xml keeps its file on this device. */
    internal const val FILE_NAME = "cashpilot_settings"

    private val SERVER_URL = stringPreferencesKey("server_url")
    private val API_KEY = stringPreferencesKey("api_key")
    private val WORKER_KEY = stringPreferencesKey("worker_key")
    private val HEARTBEAT_INTERVAL = intPreferencesKey("heartbeat_interval")
    private val ENABLED_SLUGS = stringSetPreferencesKey("enabled_slugs")
    /** The apps this build knew when [ENABLED_SLUGS] was last written. See [Settings.enabledFrom]. */
    private val SEEN_SLUGS = stringSetPreferencesKey("seen_slugs")
    private val SETUP_COMPLETED = booleanPreferencesKey("setup_completed")
    private val INSTALL_ID = stringPreferencesKey("install_id")
    private val LEGACY_NAME = stringPreferencesKey("legacy_name")
    private val LEGACY_SERVER = stringPreferencesKey("legacy_server")
    private val UI_KEY = stringPreferencesKey("ui_key")
    private val SETUP_DONE_AT = stringSetPreferencesKey("setup_done_at")

    fun settings(context: Context): Flow<Settings> =
        context.dataStore.data.map { prefs ->
            Settings(
                serverUrl = prefs[SERVER_URL] ?: "",
                apiKey = prefs[API_KEY] ?: "",
                workerKey = prefs[WORKER_KEY] ?: "",
                heartbeatIntervalSeconds = prefs[HEARTBEAT_INTERVAL] ?: 30,
                enabledSlugs = Settings.enabledFrom(prefs[ENABLED_SLUGS], prefs[SEEN_SLUGS]),
                // Migration: mark as completed only if both URL and key were configured before this field existed
                setupCompleted = prefs[SETUP_COMPLETED]
                    ?: (prefs[SERVER_URL]?.isNotEmpty() == true && prefs[API_KEY]?.isNotEmpty() == true),
                installId = prefs[INSTALL_ID] ?: "",
                legacyName = prefs[LEGACY_NAME] ?: "",
                legacyServer = prefs[LEGACY_SERVER] ?: "",
                uiKey = prefs[UI_KEY] ?: "",
                setupDoneAt = Settings.decodeSetupDone(prefs[SETUP_DONE_AT]),
            )
        }

    suspend fun update(context: Context, transform: (Settings) -> Settings) {
        context.dataStore.edit { prefs ->
            val current = Settings(
                serverUrl = prefs[SERVER_URL] ?: "",
                apiKey = prefs[API_KEY] ?: "",
                workerKey = prefs[WORKER_KEY] ?: "",
                heartbeatIntervalSeconds = prefs[HEARTBEAT_INTERVAL] ?: 30,
                enabledSlugs = Settings.enabledFrom(prefs[ENABLED_SLUGS], prefs[SEEN_SLUGS]),
                setupCompleted = prefs[SETUP_COMPLETED]
                    ?: (prefs[SERVER_URL]?.isNotEmpty() == true && prefs[API_KEY]?.isNotEmpty() == true),
                installId = prefs[INSTALL_ID] ?: "",
                legacyName = prefs[LEGACY_NAME] ?: "",
                legacyServer = prefs[LEGACY_SERVER] ?: "",
                uiKey = prefs[UI_KEY] ?: "",
                setupDoneAt = Settings.decodeSetupDone(prefs[SETUP_DONE_AT]),
            )
            val updated = transform(current)
            prefs[SERVER_URL] = updated.serverUrl
            prefs[API_KEY] = updated.apiKey
            prefs[WORKER_KEY] = updated.workerKey
            prefs[HEARTBEAT_INTERVAL] = updated.heartbeatIntervalSeconds
            prefs[ENABLED_SLUGS] = updated.enabledSlugs
            prefs[SEEN_SLUGS] = (prefs[SEEN_SLUGS] ?: KnownApps.watchedIn110) + KnownApps.all.map { it.slug }
            prefs[SETUP_COMPLETED] = updated.setupCompleted
            prefs[INSTALL_ID] = updated.installId
            prefs[LEGACY_NAME] = updated.legacyName
            prefs[LEGACY_SERVER] = updated.legacyServer
            prefs[UI_KEY] = updated.uiKey
            prefs[SETUP_DONE_AT] = Settings.encodeSetupDone(updated.setupDoneAt)
        }
    }
}
