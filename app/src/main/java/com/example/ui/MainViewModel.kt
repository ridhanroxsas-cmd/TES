package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AnalyticsSummary
import com.example.data.model.BarcodeFormatType
import com.example.data.model.CategoryCount
import com.example.data.model.FilterCriteria
import com.example.data.model.GeoPoint
import com.example.data.model.OutletRecord
import com.example.data.model.SyncConfig
import com.example.data.model.SyncLogItem
import com.example.data.repository.OutletRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class DashboardTab {
    VIEWER,
    ALL_DATA,
    ANALYTICS
}

data class MainUiState(
    val allOutlets: List<OutletRecord> = emptyList(),
    val filteredOutlets: List<OutletRecord> = emptyList(),
    val filter: FilterCriteria = FilterCriteria(),
    val skhOptions: List<String> = emptyList(),
    val muhOptions: List<String> = emptyList(),
    val cycleOptions: List<String> = FIXED_CYCLE_OPTIONS,
    val visitDayOptions: List<String> = FIXED_VISIT_DAY_OPTIONS,
    val currentIndex: Int = 0,
    val barcodeFormat: BarcodeFormatType = BarcodeFormatType.QR_CODE,
    val selectedDashboardTab: DashboardTab = DashboardTab.VIEWER,
    val analytics: AnalyticsSummary = AnalyticsSummary(),
    val syncConfig: SyncConfig = SyncConfig(),
    val syncLogs: List<SyncLogItem> = emptyList(),
    val isSyncing: Boolean = false,
    val countdownSeconds: Int = 60,
    val userNotice: String? = null
) {
    val currentOutlet: OutletRecord?
        get() = filteredOutlets.getOrNull(currentIndex)

    companion object {
        val FIXED_CYCLE_OPTIONS = listOf("GANJIL", "GENAP")
        val FIXED_VISIT_DAY_OPTIONS = listOf("SENIN", "SELASA", "RABU", "KAMIS", "JUMAT", "SABTU")
    }
}

private data class LocalUiControlState(
    val filter: FilterCriteria = FilterCriteria(),
    val currentIndex: Int = 0,
    val barcodeFormat: BarcodeFormatType = BarcodeFormatType.QR_CODE,
    val selectedDashboardTab: DashboardTab = DashboardTab.VIEWER,
    val isSyncing: Boolean = false,
    val countdownSeconds: Int = 60,
    val userNotice: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = OutletRepository(application)
    private val localControl = MutableStateFlow(LocalUiControlState())

    val uiState: StateFlow<MainUiState> = combine(
        repository.outlets,
        repository.syncConfig,
        repository.syncLogs,
        localControl
    ) { allOutlets, syncConfig, syncLogs, control ->
        val filtered = applyFilter(allOutlets, control.filter)
        val safeIndex = if (filtered.isEmpty()) 0 else control.currentIndex.coerceIn(0, filtered.lastIndex)

        // SKH NAME: unique values from Column A
        val skhOptions = allOutlets.asSequence()
            .map { it.skhName }
            .filter { it.isNotBlank() && it != "-" }
            .distinct()
            .sorted()
            .toList()

        // MUH NAME: unique MUH Name from selected SKH NAME only
        val muhOptions = if (control.filter.skhName.isBlank()) {
            emptyList()
        } else {
            allOutlets.asSequence()
                .filter { it.skhName.equals(control.filter.skhName.trim(), ignoreCase = true) }
                .map { it.muhName }
                .filter { it.isNotBlank() && it != "-" }
                .distinct()
                .sorted()
                .toList()
        }

        val analytics = buildAnalytics(allOutlets, filtered)

        MainUiState(
            allOutlets = allOutlets,
            filteredOutlets = filtered,
            filter = control.filter,
            skhOptions = skhOptions,
            muhOptions = muhOptions,
            cycleOptions = MainUiState.FIXED_CYCLE_OPTIONS,
            visitDayOptions = MainUiState.FIXED_VISIT_DAY_OPTIONS,
            currentIndex = safeIndex,
            barcodeFormat = control.barcodeFormat,
            selectedDashboardTab = control.selectedDashboardTab,
            analytics = analytics,
            syncConfig = syncConfig,
            syncLogs = syncLogs,
            isSyncing = control.isSyncing,
            countdownSeconds = control.countdownSeconds,
            userNotice = control.userNotice
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = MainUiState()
        )

    init {
        viewModelScope.launch {
            localControl.update { it.copy(isSyncing = true) }
            repository.ensureSeededIfEmpty()
            localControl.update {
                it.copy(
                    isSyncing = false,
                    countdownSeconds = uiState.value.syncConfig.syncIntervalSeconds
                )
            }
        }
        startAutoSyncLoop()
    }

    private fun startAutoSyncLoop() {
        viewModelScope.launch {
            var remaining = 60
            var lastInterval = 60
            while (isActive) {
                delay(1000L)
                val state = uiState.value
                val config = state.syncConfig
                if (!config.autoSyncEnabled) {
                    localControl.update { it.copy(countdownSeconds = config.syncIntervalSeconds) }
                    remaining = config.syncIntervalSeconds
                    continue
                }

                if (config.syncIntervalSeconds != lastInterval) {
                    lastInterval = config.syncIntervalSeconds
                    remaining = config.syncIntervalSeconds
                }

                if (state.isSyncing) continue

                remaining -= 1
                if (remaining <= 0) {
                    remaining = config.syncIntervalSeconds
                    localControl.update { it.copy(countdownSeconds = 0, isSyncing = true) }
                    repository.performScheduledSync()
                    localControl.update {
                        it.copy(isSyncing = false, countdownSeconds = config.syncIntervalSeconds)
                    }
                } else {
                    localControl.update { it.copy(countdownSeconds = remaining) }
                }
            }
        }
    }

    fun updateSkhFilter(value: String) {
        localControl.update { current ->
            val skhChanged = !current.filter.skhName.equals(value, ignoreCase = true)
            current.copy(
                filter = current.filter.copy(
                    skhName = value,
                    muhName = if (skhChanged) "" else current.filter.muhName
                ),
                currentIndex = 0
            )
        }
    }

    fun updateMuhFilter(value: String) {
        localControl.update {
            it.copy(
                filter = it.filter.copy(muhName = value),
                currentIndex = 0
            )
        }
    }

    fun updateCycleFilter(value: String) {
        localControl.update {
            it.copy(
                filter = it.filter.copy(cycle = value),
                currentIndex = 0
            )
        }
    }

    fun updateVisitDayFilter(value: String) {
        localControl.update {
            it.copy(
                filter = it.filter.copy(visitDay = value),
                currentIndex = 0
            )
        }
    }

    fun updateQuickQuery(value: String) {
        localControl.update {
            it.copy(
                filter = it.filter.copy(quickQuery = value),
                currentIndex = 0
            )
        }
    }

    fun resetFilters() {
        localControl.update {
            it.copy(filter = FilterCriteria(), currentIndex = 0)
        }
    }

    fun stepNext() {
        val total = uiState.value.filteredOutlets.size
        if (total == 0) return
        localControl.update {
            val next = if (it.currentIndex < total - 1) it.currentIndex + 1 else 0
            it.copy(currentIndex = next)
        }
    }

    fun stepBack() {
        val total = uiState.value.filteredOutlets.size
        if (total == 0) return
        localControl.update {
            val prev = if (it.currentIndex > 0) it.currentIndex - 1 else total - 1
            it.copy(currentIndex = prev)
        }
    }

    fun selectOutletAt(index: Int, switchToViewer: Boolean = true) {
        localControl.update {
            it.copy(
                currentIndex = index.coerceAtLeast(0),
                selectedDashboardTab = if (switchToViewer) DashboardTab.VIEWER else it.selectedDashboardTab
            )
        }
    }

    fun selectDashboardTab(tab: DashboardTab) {
        localControl.update { it.copy(selectedDashboardTab = tab) }
    }

    fun setBarcodeFormat(format: BarcodeFormatType) {
        localControl.update { it.copy(barcodeFormat = format) }
    }

    fun syncNow() {
        if (localControl.value.isSyncing) return
        viewModelScope.launch {
            localControl.update { it.copy(isSyncing = true) }
            val result = repository.performScheduledSync()
            val notice = result.fold(
                onSuccess = { count -> "Sinkronisasi selesai ($count outlet)" },
                onFailure = { err -> err.message ?: "Sinkronisasi gagal" }
            )
            localControl.update {
                it.copy(
                    isSyncing = false,
                    countdownSeconds = uiState.value.syncConfig.syncIntervalSeconds,
                    userNotice = notice
                )
            }
        }
    }

    fun connectGoogleSheetUrl(url: String) {
        viewModelScope.launch {
            localControl.update { it.copy(isSyncing = true) }
            val result = repository.syncFromGoogleSheetUrl(url, saveAsActiveSource = true)
            val notice = result.fold(
                onSuccess = { count -> "Terhubung ke Spreadsheet ($count outlet dimuat)" },
                onFailure = { err -> err.message ?: "Gagal memuat Google Sheet" }
            )
            localControl.update {
                it.copy(
                    isSyncing = false,
                    countdownSeconds = uiState.value.syncConfig.syncIntervalSeconds,
                    userNotice = notice
                )
            }
        }
    }

    fun importLocalCsv(uri: Uri) {
        viewModelScope.launch {
            localControl.update { it.copy(isSyncing = true) }
            val result = repository.importLocalCsvUri(uri)
            val notice = result.fold(
                onSuccess = { count -> "Impor CSV berhasil ($count outlet)" },
                onFailure = { err -> err.message ?: "Gagal impor CSV" }
            )
            localControl.update {
                it.copy(isSyncing = false, userNotice = notice)
            }
        }
    }

    fun loadSampleTemplate() {
        viewModelScope.launch {
            localControl.update { it.copy(isSyncing = true) }
            val result = repository.loadSampleTemplate(isInitialSeed = false)
            val notice = result.fold(
                onSuccess = { count -> "Dataset BC_GEN dimuat ($count outlet)" },
                onFailure = { err -> err.message ?: "Gagal memuat dataset" }
            )
            localControl.update {
                it.copy(isSyncing = false, userNotice = notice)
            }
        }
    }

    fun updateAutoSync(enabled: Boolean, intervalSeconds: Int) {
        viewModelScope.launch {
            repository.setAutoSyncSettings(enabled, intervalSeconds)
            localControl.update { it.copy(countdownSeconds = intervalSeconds) }
        }
    }

    fun clearNotice() {
        localControl.update { it.copy(userNotice = null) }
    }

    private fun applyFilter(outlets: List<OutletRecord>, filter: FilterCriteria): List<OutletRecord> {
        return outlets.filter { item ->
            val matchSkh = filter.skhName.isBlank() ||
                item.skhName.equals(filter.skhName.trim(), ignoreCase = true)
            val matchMuh = filter.muhName.isBlank() ||
                item.muhName.equals(filter.muhName.trim(), ignoreCase = true)

            val cycleFilter = filter.cycle.trim().uppercase()
            val matchCycle = when {
                cycleFilter.isBlank() -> true
                cycleFilter == "GANJIL" -> item.cycle.contains("GANJIL", ignoreCase = true)
                cycleFilter == "GENAP" -> item.cycle.contains("GENAP", ignoreCase = true)
                else -> item.cycle.equals(cycleFilter, ignoreCase = true) ||
                    item.cycle.contains(cycleFilter, ignoreCase = true)
            }

            val matchVisitDay = filter.visitDay.isBlank() ||
                item.visitDay.equals(filter.visitDay.trim(), ignoreCase = true)

            val matchQuick = filter.quickQuery.isBlank() ||
                item.outletName.contains(filter.quickQuery.trim(), ignoreCase = true) ||
                item.outletCode.contains(filter.quickQuery.trim(), ignoreCase = true) ||
                item.muhName.contains(filter.quickQuery.trim(), ignoreCase = true)

            matchSkh && matchMuh && matchCycle && matchVisitDay && matchQuick
        }
    }

    private fun buildAnalytics(
        allOutlets: List<OutletRecord>,
        filteredOutlets: List<OutletRecord>
    ): AnalyticsSummary {
        val dayOrder = listOf("SENIN", "SELASA", "RABU", "KAMIS", "JUMAT", "SABTU", "MINGGU")
        val byDay = filteredOutlets.groupingBy { it.visitDay.uppercase() }
            .eachCount()
            .entries
            .sortedBy { entry ->
                val idx = dayOrder.indexOf(entry.key)
                if (idx >= 0) idx else Int.MAX_VALUE
            }
            .map { CategoryCount(it.key, it.value) }

        val byCycle = filteredOutlets.groupingBy { it.cycle.uppercase() }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { CategoryCount(it.key, it.value) }

        val byMuh = filteredOutlets.groupingBy { it.muhName }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { CategoryCount(it.key, it.value) }

        val validOutlets = filteredOutlets.filter { it.hasValidCoordinates }
        val step = (validOutlets.size / 400).coerceAtLeast(1)
        val sampledGeoPoints = validOutlets
            .filterIndexed { idx, _ -> idx % step == 0 }
            .take(400)
            .mapNotNull { outlet ->
                val lat = outlet.parsedLat
                val lng = outlet.parsedLng
                if (lat != null && lng != null) {
                    GeoPoint(
                        outletName = outlet.outletName,
                        outletCode = outlet.outletCode,
                        lat = lat,
                        lng = lng,
                        visitDay = outlet.visitDay
                    )
                } else {
                    null
                }
            }

        return AnalyticsSummary(
            totalOutlets = allOutlets.size,
            filteredOutlets = filteredOutlets.size,
            uniqueSkhCount = filteredOutlets.map { it.skhName }.distinct().size,
            uniqueMuhCount = filteredOutlets.map { it.muhName }.distinct().size,
            uniqueCycleCount = filteredOutlets.map { it.cycle }.distinct().size,
            validGeoCount = validOutlets.size,
            byVisitDay = byDay,
            byCycle = byCycle,
            byMuh = byMuh,
            geoPoints = sampledGeoPoints
        )
    }
}
