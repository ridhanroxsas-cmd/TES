package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.SpreadsheetSourceType
import com.example.data.model.SyncConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.syncDataStore: DataStore<Preferences> by preferencesDataStore(name = "sync_settings")

const val DEFAULT_GOOGLE_SHEET_URL =
    "https://docs.google.com/spreadsheets/d/1Xq50gusg4E8VYiKxAdjcNAeBxJeO0Php7uOVCBYUIhI/edit?gid=0#gid=0"

private const val CURRENT_DEFAULT_SOURCE_REVISION = 4

class SyncPreferences(private val context: Context) {

    private object Keys {
        val SOURCE_TYPE = stringPreferencesKey("source_type")
        val SPREADSHEET_URL = stringPreferencesKey("spreadsheet_url")
        val LOCAL_FILE_NAME = stringPreferencesKey("local_file_name")
        val AUTO_SYNC_ENABLED = booleanPreferencesKey("auto_sync_enabled")
        val SYNC_INTERVAL_SECONDS = intPreferencesKey("sync_interval_seconds")
        val LAST_CONTENT_HASH = stringPreferencesKey("last_content_hash")
        val LAST_SYNCED_AT = longPreferencesKey("last_synced_at")
        val LAST_SYNC_MESSAGE = stringPreferencesKey("last_sync_message")
        val DEFAULT_SOURCE_REVISION = intPreferencesKey("default_source_revision")
    }

    val syncConfig: Flow<SyncConfig> = context.syncDataStore.data.map { prefs ->
        val sourceType = runCatching {
            SpreadsheetSourceType.valueOf(
                prefs[Keys.SOURCE_TYPE] ?: SpreadsheetSourceType.GOOGLE_SHEET_URL.name
            )
        }.getOrDefault(SpreadsheetSourceType.GOOGLE_SHEET_URL)

        SyncConfig(
            sourceType = sourceType,
            spreadsheetUrl = prefs[Keys.SPREADSHEET_URL] ?: DEFAULT_GOOGLE_SHEET_URL,
            localFileName = prefs[Keys.LOCAL_FILE_NAME] ?: "",
            autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
            syncIntervalSeconds = prefs[Keys.SYNC_INTERVAL_SECONDS] ?: 60,
            lastContentHash = prefs[Keys.LAST_CONTENT_HASH] ?: "",
            lastSyncedAtMillis = prefs[Keys.LAST_SYNCED_AT] ?: 0L,
            lastSyncMessage = prefs[Keys.LAST_SYNC_MESSAGE] ?: "Menghubungkan ke Google Sheet..."
        )
    }

    suspend fun ensureDefaultGoogleSheetConfigured(): Boolean {
        val prefs = context.syncDataStore.data.first()
        val revision = prefs[Keys.DEFAULT_SOURCE_REVISION] ?: 0
        if (revision < CURRENT_DEFAULT_SOURCE_REVISION) {
            context.syncDataStore.edit { mutablePrefs ->
                mutablePrefs[Keys.SOURCE_TYPE] = SpreadsheetSourceType.GOOGLE_SHEET_URL.name
                mutablePrefs[Keys.SPREADSHEET_URL] = DEFAULT_GOOGLE_SHEET_URL
                mutablePrefs[Keys.SYNC_INTERVAL_SECONDS] = 60
                mutablePrefs[Keys.AUTO_SYNC_ENABLED] = true
                mutablePrefs[Keys.LAST_CONTENT_HASH] = ""
                mutablePrefs[Keys.DEFAULT_SOURCE_REVISION] = CURRENT_DEFAULT_SOURCE_REVISION
            }
            return true
        }
        return false
    }

    suspend fun updateConfig(transform: (SyncConfig) -> SyncConfig) {
        context.syncDataStore.edit { prefs ->
            val current = SyncConfig(
                sourceType = runCatching {
                    SpreadsheetSourceType.valueOf(
                        prefs[Keys.SOURCE_TYPE] ?: SpreadsheetSourceType.GOOGLE_SHEET_URL.name
                    )
                }.getOrDefault(SpreadsheetSourceType.GOOGLE_SHEET_URL),
                spreadsheetUrl = prefs[Keys.SPREADSHEET_URL] ?: DEFAULT_GOOGLE_SHEET_URL,
                localFileName = prefs[Keys.LOCAL_FILE_NAME] ?: "",
                autoSyncEnabled = prefs[Keys.AUTO_SYNC_ENABLED] ?: true,
                syncIntervalSeconds = prefs[Keys.SYNC_INTERVAL_SECONDS] ?: 60,
                lastContentHash = prefs[Keys.LAST_CONTENT_HASH] ?: "",
                lastSyncedAtMillis = prefs[Keys.LAST_SYNCED_AT] ?: 0L,
                lastSyncMessage = prefs[Keys.LAST_SYNC_MESSAGE] ?: "Menghubungkan ke Google Sheet..."
            )
            val updated = transform(current)
            prefs[Keys.SOURCE_TYPE] = updated.sourceType.name
            prefs[Keys.SPREADSHEET_URL] = updated.spreadsheetUrl
            prefs[Keys.LOCAL_FILE_NAME] = updated.localFileName
            prefs[Keys.AUTO_SYNC_ENABLED] = updated.autoSyncEnabled
            prefs[Keys.SYNC_INTERVAL_SECONDS] = updated.syncIntervalSeconds
            prefs[Keys.LAST_CONTENT_HASH] = updated.lastContentHash
            prefs[Keys.LAST_SYNCED_AT] = updated.lastSyncedAtMillis
            prefs[Keys.LAST_SYNC_MESSAGE] = updated.lastSyncMessage
        }
    }
}
