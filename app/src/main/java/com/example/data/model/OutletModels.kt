package com.example.data.model

enum class SpreadsheetSourceType {
    SAMPLE_TEMPLATE,
    GOOGLE_SHEET_URL,
    LOCAL_CSV_FILE
}

enum class BarcodeFormatType {
    QR_CODE,
    CODE_128
}

data class OutletRecord(
    val id: Long = 0L,
    val rowOrder: Int,
    val skhName: String,
    val routeId: String = "",
    val muhName: String,
    val muhId: String = "",
    val cycle: String,
    val visitDay: String,
    val outletName: String,
    val outletCode: String,
    val barcodeValue: String = "",
    val latitude: String,
    val longitude: String,
    val latLong: String,
    val gpsAddress: String = ""
) {
    val qrPayload: String
        get() = barcodeValue.ifBlank { outletCode }

    val parsedLat: Double?
        get() = latitude.replace(',', '.').toDoubleOrNull()

    val parsedLng: Double?
        get() = longitude.replace(',', '.').toDoubleOrNull()

    val hasValidCoordinates: Boolean
        get() = parsedLat != null && parsedLng != null
}

data class FilterCriteria(
    val skhName: String = "",
    val muhName: String = "",
    val cycle: String = "",
    val visitDay: String = "",
    val quickQuery: String = ""
) {
    val hasActiveFilter: Boolean
        get() = skhName.isNotBlank() ||
            muhName.isNotBlank() ||
            cycle.isNotBlank() ||
            visitDay.isNotBlank() ||
            quickQuery.isNotBlank()
}

data class SyncConfig(
    val sourceType: SpreadsheetSourceType = SpreadsheetSourceType.SAMPLE_TEMPLATE,
    val spreadsheetUrl: String = "",
    val localFileName: String = "",
    val autoSyncEnabled: Boolean = true,
    val syncIntervalSeconds: Int = 30,
    val lastContentHash: String = "",
    val lastSyncedAtMillis: Long = 0L,
    val lastSyncMessage: String = "Template bawaan siap digunakan"
)

data class SyncLogItem(
    val id: Long,
    val timestampMillis: Long,
    val sourceLabel: String,
    val status: String,
    val rowCount: Int,
    val message: String
)

data class CategoryCount(
    val label: String,
    val count: Int
)

data class GeoPoint(
    val outletName: String,
    val outletCode: String,
    val lat: Double,
    val lng: Double,
    val visitDay: String
)

data class AnalyticsSummary(
    val totalOutlets: Int = 0,
    val filteredOutlets: Int = 0,
    val uniqueSkhCount: Int = 0,
    val uniqueMuhCount: Int = 0,
    val uniqueCycleCount: Int = 0,
    val validGeoCount: Int = 0,
    val byVisitDay: List<CategoryCount> = emptyList(),
    val byCycle: List<CategoryCount> = emptyList(),
    val byMuh: List<CategoryCount> = emptyList(),
    val geoPoints: List<GeoPoint> = emptyList()
) {
    val geoCoveragePercent: Int
        get() = if (filteredOutlets == 0) 0 else ((validGeoCount * 100f) / filteredOutlets).toInt()
}
