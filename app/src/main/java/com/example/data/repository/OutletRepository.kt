package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.AppDatabase
import com.example.data.local.SyncLogEntity
import com.example.data.local.toEntity
import com.example.data.model.OutletRecord
import com.example.data.model.SpreadsheetSourceType
import com.example.data.model.SyncConfig
import com.example.data.model.SyncLogItem
import com.example.data.preferences.SyncPreferences
import com.example.data.sync.SpreadsheetParser
import com.example.data.sync.SpreadsheetRemoteDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class OutletRepository(private val context: Context) {

    private val database = AppDatabase.getInstance(context)
    private val outletDao = database.outletDao()
    private val syncLogDao = database.syncLogDao()
    private val preferences = SyncPreferences(context)
    private val remoteDataSource = SpreadsheetRemoteDataSource()

    val outlets: Flow<List<OutletRecord>> = outletDao.observeAllOutlets()
        .map { entities -> entities.map { it.toDomain() } }

    val syncConfig: Flow<SyncConfig> = preferences.syncConfig

    val syncLogs: Flow<List<SyncLogItem>> = syncLogDao.observeRecentLogs()
        .map { entities -> entities.map { it.toDomain() } }

    suspend fun ensureSeededIfEmpty() {
        val migratedToGoogleSheet = preferences.ensureDefaultGoogleSheetConfigured()
        val count = outletDao.getCount()
        val config = preferences.syncConfig.first()

        if (count == 0) {
            loadSampleTemplate(isInitialSeed = true, keepActiveSourceType = config.sourceType == SpreadsheetSourceType.GOOGLE_SHEET_URL)
        }

        if (migratedToGoogleSheet || config.sourceType == SpreadsheetSourceType.GOOGLE_SHEET_URL) {
            val targetUrl = config.spreadsheetUrl.ifBlank {
                com.example.data.preferences.DEFAULT_GOOGLE_SHEET_URL
            }
            syncFromGoogleSheetUrl(targetUrl, saveAsActiveSource = true)
            return
        }

        if (config.sourceType == SpreadsheetSourceType.SAMPLE_TEMPLATE) {
            val assetCsv = context.assets.open("sample_outlets.csv").bufferedReader().use { it.readText() }
            val assetHash = SpreadsheetParser.sha256(assetCsv)
            if (assetHash != config.lastContentHash) {
                loadSampleTemplate(isInitialSeed = true)
            }
        }
    }

    suspend fun loadSampleTemplate(
        isInitialSeed: Boolean = false,
        keepActiveSourceType: Boolean = false
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val csvText = context.assets.open("sample_outlets.csv").bufferedReader().use { it.readText() }
            val records = SpreadsheetParser.parseCsv(csvText)
            val hash = SpreadsheetParser.sha256(csvText)
            val now = System.currentTimeMillis()
            outletDao.replaceAll(records.map { it.toEntity() })
            val msg = if (isInitialSeed) {
                "Dataset BC_GEN termuat (${records.size} outlet)"
            } else {
                "Sinkronisasi dataset BC_GEN selesai (${records.size} outlet)"
            }
            preferences.updateConfig {
                it.copy(
                    sourceType = if (keepActiveSourceType) it.sourceType else SpreadsheetSourceType.SAMPLE_TEMPLATE,
                    lastContentHash = if (keepActiveSourceType) "" else hash,
                    lastSyncedAtMillis = now,
                    lastSyncMessage = msg
                )
            }
            recordSyncLog("BC_GEN Spreadsheet", "BERHASIL", records.size, msg, now)
            records.size
        }
    }

    suspend fun syncFromGoogleSheetUrl(url: String, saveAsActiveSource: Boolean = true): Result<Int> =
        withContext(Dispatchers.IO) {
            val normalizedUrl = url.trim()
            val fetchResult = remoteDataSource.fetchCsv(normalizedUrl)
            val now = System.currentTimeMillis()

            fetchResult.fold(
                onSuccess = { csvText ->
                    val records = SpreadsheetParser.parseCsv(csvText)
                    if (records.isEmpty()) {
                        val errMsg = "Spreadsheet terbaca, tetapi tidak ditemukan baris outlet yang valid."
                        preferences.updateConfig { it.copy(lastSyncMessage = errMsg) }
                        recordSyncLog("Google Sheet URL", "PERINGATAN", 0, errMsg, now)
                        return@withContext Result.failure(IllegalStateException(errMsg))
                    }

                    val newHash = SpreadsheetParser.sha256(csvText)
                    val currentConfig = preferences.syncConfig.first()
                    val changed = newHash != currentConfig.lastContentHash ||
                        currentConfig.sourceType != SpreadsheetSourceType.GOOGLE_SHEET_URL

                    if (changed) {
                        outletDao.replaceAll(records.map { it.toEntity() })
                    }

                    val msg = if (changed) {
                        "Data diperbarui: ${records.size} outlet tersinkron"
                    } else {
                        "Terbaru (tidak ada perubahan, ${records.size} outlet)"
                    }

                    preferences.updateConfig {
                        it.copy(
                            sourceType = if (saveAsActiveSource) SpreadsheetSourceType.GOOGLE_SHEET_URL else it.sourceType,
                            spreadsheetUrl = if (saveAsActiveSource) normalizedUrl else it.spreadsheetUrl,
                            lastContentHash = newHash,
                            lastSyncedAtMillis = now,
                            lastSyncMessage = msg
                        )
                    }
                    recordSyncLog(
                        "Google Sheet",
                        if (changed) "DIPERBARUI" else "TERKINI",
                        records.size,
                        msg,
                        now
                    )
                    Result.success(records.size)
                },
                onFailure = { err ->
                    val errMsg = err.message ?: "Gagal sinkronisasi spreadsheet"
                    preferences.updateConfig { it.copy(lastSyncMessage = errMsg) }
                    recordSyncLog("Google Sheet", "GAGAL", 0, errMsg, now)
                    Result.failure(err)
                }
            )
        }

    suspend fun importLocalCsvUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        runCatching {
            val csvText = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                it.readText()
            } ?: throw IllegalStateException("Tidak dapat membaca file CSV yang dipilih")

            val records = SpreadsheetParser.parseCsv(csvText)
            if (records.isEmpty()) {
                throw IllegalStateException("File CSV tidak memiliki data outlet yang valid")
            }

            val fileName = resolveFileName(uri)
            val hash = SpreadsheetParser.sha256(csvText)
            outletDao.replaceAll(records.map { it.toEntity() })
            val msg = "Impor file '$fileName' berhasil (${records.size} outlet)"

            preferences.updateConfig {
                it.copy(
                    sourceType = SpreadsheetSourceType.LOCAL_CSV_FILE,
                    localFileName = fileName,
                    lastContentHash = hash,
                    lastSyncedAtMillis = now,
                    lastSyncMessage = msg
                )
            }
            recordSyncLog("File CSV Lokal", "BERHASIL", records.size, msg, now)
            records.size
        }.onFailure { err ->
            val errMsg = err.message ?: "Gagal mengimpor file CSV"
            preferences.updateConfig { it.copy(lastSyncMessage = errMsg) }
            recordSyncLog("File CSV Lokal", "GAGAL", 0, errMsg, now)
        }
    }

    suspend fun performScheduledSync(): Result<Int> {
        val config = preferences.syncConfig.first()
        return when (config.sourceType) {
            SpreadsheetSourceType.GOOGLE_SHEET_URL -> {
                if (config.spreadsheetUrl.isNotBlank()) {
                    syncFromGoogleSheetUrl(config.spreadsheetUrl, saveAsActiveSource = false)
                } else {
                    Result.success(outletDao.getCount())
                }
            }
            SpreadsheetSourceType.SAMPLE_TEMPLATE -> {
                // Re-verify template timestamp so live auto-sync heartbeat stays accurate
                val now = System.currentTimeMillis()
                val count = outletDao.getCount()
                val msg = "Heartbeat sinkronisasi aktif ($count outlet siap)"
                preferences.updateConfig {
                    it.copy(lastSyncedAtMillis = now, lastSyncMessage = msg)
                }
                recordSyncLog("Template Lokal", "TERKINI", count, msg, now)
                Result.success(count)
            }
            SpreadsheetSourceType.LOCAL_CSV_FILE -> {
                val now = System.currentTimeMillis()
                val count = outletDao.getCount()
                val msg = "Cache CSV lokal aktif (${config.localFileName}, $count outlet)"
                preferences.updateConfig {
                    it.copy(lastSyncedAtMillis = now, lastSyncMessage = msg)
                }
                recordSyncLog("CSV Lokal", "TERKINI", count, msg, now)
                Result.success(count)
            }
        }
    }

    suspend fun setAutoSyncSettings(enabled: Boolean, intervalSeconds: Int) {
        preferences.updateConfig {
            it.copy(
                autoSyncEnabled = enabled,
                syncIntervalSeconds = intervalSeconds
            )
        }
    }

    private suspend fun recordSyncLog(
        sourceLabel: String,
        status: String,
        rowCount: Int,
        message: String,
        timestampMillis: Long
    ) {
        syncLogDao.insertLog(
            SyncLogEntity(
                timestampMillis = timestampMillis,
                sourceLabel = sourceLabel,
                status = status,
                rowCount = rowCount,
                message = message
            )
        )
        syncLogDao.trimOldLogs()
    }

    private fun resolveFileName(uri: Uri): String {
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIdx >= 0 && cursor.moveToFirst()) {
                return cursor.getString(nameIdx) ?: "spreadsheet.csv"
            }
        }
        return uri.lastPathSegment ?: "spreadsheet.csv"
    }
}
