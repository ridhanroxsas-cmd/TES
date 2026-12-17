package com.example.data.sync

import com.example.data.model.OutletRecord
import java.security.MessageDigest

object SpreadsheetParser {

    fun normalizeSpreadsheetUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return trimmed

        if (trimmed.contains("output=csv", ignoreCase = true) ||
            trimmed.contains("format=csv", ignoreCase = true) ||
            trimmed.contains("tqx=out:csv", ignoreCase = true)
        ) {
            return trimmed
        }

        val sheetIdRegex = Regex("""docs\.google\.com/spreadsheets/d/([a-zA-Z0-9_-]+)""")
        val gidRegex = Regex("""gid=(\d+)""")

        val idMatch = sheetIdRegex.find(trimmed)
        if (idMatch != null && !trimmed.contains("/d/e/")) {
            val sheetId = idMatch.groupValues[1]
            val gid = gidRegex.find(trimmed)?.groupValues?.get(1) ?: "0"
            return "https://docs.google.com/spreadsheets/d/$sheetId/export?format=csv&gid=$gid"
        }

        val pubRegex = Regex("""docs\.google\.com/spreadsheets/d/e/([a-zA-Z0-9_-]+)""")
        val pubMatch = pubRegex.find(trimmed)
        if (pubMatch != null) {
            val pubId = pubMatch.groupValues[1]
            val gid = gidRegex.find(trimmed)?.groupValues?.get(1)
            return if (gid != null) {
                "https://docs.google.com/spreadsheets/d/e/$pubId/pub?gid=$gid&single=true&output=csv"
            } else {
                "https://docs.google.com/spreadsheets/d/e/$pubId/pub?output=csv"
            }
        }

        return trimmed
    }

    fun sha256(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun parseCsv(rawContent: String): List<OutletRecord> {
        val cleaned = rawContent.removePrefix("\uFEFF").trim()
        if (cleaned.isEmpty()) return emptyList()

        val firstLine = cleaned.lineSequence().firstOrNull { it.isNotBlank() } ?: return emptyList()
        val delimiter = detectDelimiter(firstLine)
        val rows = parseDelimitedRows(cleaned, delimiter)
            .filter { row -> row.any { it.isNotBlank() } }

        if (rows.isEmpty()) return emptyList()

        if (isBlockLayout(rows)) {
            return parseBlockLayout(rows)
        }

        return parseTabularLayout(rows)
    }

    private fun isBlockLayout(rows: List<List<String>>): Boolean {
        val sample = rows.take(25)
        val hasBlockMarker = sample.any { row ->
            val c0 = normalizeKey(row.getOrNull(0).orEmpty())
            val c1 = normalizeKey(row.getOrNull(1).orEmpty())
            c1 == "outlet code" || c1 == "latlong" ||
                (c0 == "skh" || c0 == "cycle" || c0 == "visit day" || c0 == "muh name" || c0 == "jumlah barcode")
        }
        return hasBlockMarker
    }

    private fun parseBlockLayout(rows: List<List<String>>): List<OutletRecord> {
        var skhName = "-"
        var routeId = ""
        var cycle = "-"
        var visitDay = "-"
        var muhName = "-"
        var muhId = ""

        var currentOrder = 0
        var currentOutletName = ""
        var currentCode = ""
        var currentLat = ""
        var currentLng = ""
        var currentLatLong = ""
        var currentGpsAddress = ""

        val records = mutableListOf<OutletRecord>()

        fun flushOutlet() {
            if (currentCode.isBlank() && currentOutletName.isBlank()) {
                currentOrder = 0
                currentOutletName = ""
                currentCode = ""
                currentLat = ""
                currentLng = ""
                currentLatLong = ""
                currentGpsAddress = ""
                return
            }

            var lat = currentLat.trim()
            var lng = currentLng.trim()
            var latLong = currentLatLong.trim()

            if ((lat.isBlank() || lng.isBlank()) && latLong.contains(",")) {
                val parts = latLong.split(",").map { it.trim() }
                if (parts.size >= 2) {
                    if (lat.isBlank()) lat = parts[0]
                    if (lng.isBlank()) lng = parts[1]
                }
            }
            if (latLong.isBlank() && lat.isNotBlank() && lng.isNotBlank()) {
                latLong = "$lat,$lng"
            }

            records.add(
                OutletRecord(
                    rowOrder = if (currentOrder > 0) currentOrder else records.size + 1,
                    skhName = skhName,
                    routeId = routeId,
                    muhName = muhName,
                    muhId = muhId,
                    cycle = cycle,
                    visitDay = visitDay,
                    outletName = currentOutletName.ifBlank { currentCode },
                    outletCode = currentCode.ifBlank { currentOutletName },
                    latitude = lat,
                    longitude = lng,
                    latLong = latLong,
                    gpsAddress = currentGpsAddress
                )
            )

            currentOrder = 0
            currentOutletName = ""
            currentCode = ""
            currentLat = ""
            currentLng = ""
            currentLatLong = ""
            currentGpsAddress = ""
        }

        for (row in rows) {
            val c0 = row.getOrNull(0)?.trim().orEmpty()
            val c1 = row.getOrNull(1)?.trim().orEmpty()
            val c2 = row.getOrNull(2)?.trim().orEmpty()

            val key0 = normalizeKey(c0)
            val key1 = normalizeKey(c1)

            when (key0) {
                "skh", "skh name", "nama skh" -> {
                    flushOutlet()
                    if (c1.isNotBlank()) skhName = c1
                    continue
                }
                "cycle", "siklus" -> {
                    flushOutlet()
                    if (c1.isNotBlank()) cycle = c1
                    continue
                }
                "visit day", "visitday", "hari kunjungan" -> {
                    flushOutlet()
                    if (c1.isNotBlank()) visitDay = c1
                    continue
                }
                "muh name", "muh", "nama muh" -> {
                    flushOutlet()
                    if (c1.isNotBlank()) muhName = c1
                    continue
                }
                "muh id" -> {
                    flushOutlet()
                    muhId = c1
                    continue
                }
                "route id" -> {
                    flushOutlet()
                    routeId = c1
                    continue
                }
                "jumlah barcode" -> continue
            }

            val rowIndexNum = c0.toIntOrNull()
            if (rowIndexNum != null && c1.isNotBlank()) {
                flushOutlet()
                currentOrder = rowIndexNum
                currentOutletName = c1
                continue
            }

            when (key1) {
                "outlet code", "kode outlet", "code" -> {
                    if (c2.isNotBlank()) currentCode = c2
                }
                "latitude", "lat" -> {
                    if (c2.isNotBlank()) currentLat = c2
                }
                "longitude", "lng", "lon", "long" -> {
                    if (c2.isNotBlank()) currentLng = c2
                }
                "latlong", "lat long", "koordinat" -> {
                    if (c2.isNotBlank()) currentLatLong = c2
                }
                "gps address", "gps adrress", "address", "alamat" -> {
                    if (c2.isNotBlank()) currentGpsAddress = c2
                }
            }
        }

        flushOutlet()
        return records
    }

    private fun parseTabularLayout(rows: List<List<String>>): List<OutletRecord> {
        if (rows.size < 2) return emptyList()

        val headers = rows.first().map { normalizeHeader(it) }
        val latLongIdx = findColumn(headers, listOf("latlong", "lat long", "koordinat", "coordinates"))
        val outletCodeIdx = findColumn(headers, listOf("outlet code", "kode outlet", "code"))
        val routeIdIdx = findColumn(headers, listOf("route id", "id route", "rute id"))
        val barcodeIdx = findColumn(
            headers,
            listOf("barcode", "qr code", "qr", "kode barcode"),
            excludedIndices = setOfNotNull(outletCodeIdx.takeIf { it >= 0 })
        )
        val colIndex = HeaderMapping(
            skh = findColumn(headers, listOf("skh name", "skh", "nama skh")),
            routeId = routeIdIdx,
            muh = findColumn(headers, listOf("muh name", "muh", "nama muh")),
            muhId = findColumn(
                headers,
                listOf("muh id", "id muh"),
                excludedIndices = setOfNotNull(routeIdIdx.takeIf { it >= 0 })
            ),
            cycle = findColumn(headers, listOf("cycle", "siklus")),
            visitDay = findColumn(headers, listOf("visit day", "visitday", "hari kunjungan", "hari", "day")),
            outletName = findColumn(
                headers,
                listOf("outlet name", "nama outlet", "outlet", "nama toko", "toko", "name"),
                excludedIndices = setOfNotNull(
                    outletCodeIdx.takeIf { it >= 0 },
                    barcodeIdx.takeIf { it >= 0 }
                )
            ),
            outletCode = outletCodeIdx,
            barcode = barcodeIdx,
            latitude = findColumn(
                headers,
                listOf("latitude", "lat"),
                excludedIndices = setOfNotNull(latLongIdx.takeIf { it >= 0 })
            ),
            longitude = findColumn(
                headers,
                listOf("longitude", "lng", "lon", "long"),
                excludedIndices = setOfNotNull(latLongIdx.takeIf { it >= 0 })
            ),
            latLong = latLongIdx,
            gpsAddress = findColumn(headers, listOf("gps address", "gps adrress", "address", "alamat"))
        )

        val records = mutableListOf<OutletRecord>()
        rows.drop(1).forEachIndexed { index, row ->
            fun cell(idx: Int): String = if (idx in row.indices) row[idx].trim() else ""

            val outletCode = cell(colIndex.outletCode)
            val outletName = cell(colIndex.outletName)
            val barcodeValue = cell(colIndex.barcode)
            if (outletCode.isBlank() && outletName.isBlank() && barcodeValue.isBlank()) return@forEachIndexed

            var lat = normalizeCoordinate(cell(colIndex.latitude), isLatitude = true)
            var lng = normalizeCoordinate(cell(colIndex.longitude), isLatitude = false)
            var latLong = cell(colIndex.latLong)

            if ((lat.isBlank() || lng.isBlank()) && latLong.contains(",")) {
                val parts = latLong.split(",").map { it.trim() }
                if (parts.size >= 2) {
                    if (lat.isBlank()) lat = normalizeCoordinate(parts[0], isLatitude = true)
                    if (lng.isBlank()) lng = normalizeCoordinate(parts[1], isLatitude = false)
                }
            }
            if (latLong.isBlank() && lat.isNotBlank() && lng.isNotBlank()) {
                latLong = "$lat,$lng"
            }

            records.add(
                OutletRecord(
                    rowOrder = index + 1,
                    skhName = cell(colIndex.skh).ifBlank { "-" },
                    routeId = cell(colIndex.routeId),
                    muhName = cell(colIndex.muh).ifBlank { "-" },
                    muhId = cell(colIndex.muhId),
                    cycle = cell(colIndex.cycle).ifBlank { "-" },
                    visitDay = cell(colIndex.visitDay).ifBlank { "-" },
                    outletName = outletName.ifBlank { outletCode.ifBlank { barcodeValue } },
                    outletCode = outletCode.ifBlank { barcodeValue.ifBlank { outletName } },
                    barcodeValue = barcodeValue,
                    latitude = lat,
                    longitude = lng,
                    latLong = latLong,
                    gpsAddress = cell(colIndex.gpsAddress)
                )
            )
        }
        return records
    }

    private fun normalizeCoordinate(raw: String, isLatitude: Boolean): String {
        val trimmed = raw.trim().replace(",", ".")
        if (trimmed.isBlank()) return ""

        val dotCount = trimmed.count { it == '.' }
        if (dotCount == 1) {
            val numeric = trimmed.toDoubleOrNull()
            val maxValid = if (isLatitude) 90.0 else 180.0
            if (numeric != null && kotlin.math.abs(numeric) <= maxValid) {
                return trimmed
            }
        }
        if (dotCount == 0) {
            val numeric = trimmed.toDoubleOrNull()
            val maxValid = if (isLatitude) 90.0 else 180.0
            if (numeric != null && kotlin.math.abs(numeric) <= maxValid) {
                return trimmed
            }
        }

        // Handle thousand-grouped coordinates like "-7.267.462", "-72.536.931", "112.685.757", "-725.105"
        val negative = trimmed.startsWith("-")
        val digitsOnly = trimmed.filter { it.isDigit() }
        if (digitsOnly.length < 3) return trimmed

        val intDigits = if (isLatitude) {
            1
        } else {
            if (digitsOnly.startsWith("1")) 3 else 2
        }
        if (digitsOnly.length <= intDigits) return trimmed

        val formatted = "${digitsOnly.substring(0, intDigits)}.${digitsOnly.substring(intDigits)}"
        return if (negative) "-$formatted" else formatted
    }

    private fun normalizeKey(raw: String): String {
        return raw.trim()
            .trimEnd(':')
            .trim()
            .lowercase()
            .replace("_", " ")
            .replace("-", " ")
            .replace(Regex("""\s+"""), " ")
    }

    private fun detectDelimiter(headerLine: String): Char {
        val commaCount = headerLine.count { it == ',' }
        val semiCount = headerLine.count { it == ';' }
        val tabCount = headerLine.count { it == '\t' }
        return when {
            tabCount >= commaCount && tabCount >= semiCount && tabCount > 0 -> '\t'
            semiCount > commaCount -> ';'
            else -> ','
        }
    }

    private fun normalizeHeader(raw: String): String {
        return raw.trim()
            .lowercase()
            .replace("_", " ")
            .replace("-", " ")
            .replace(Regex("""\s+"""), " ")
    }

    private fun findColumn(
        headers: List<String>,
        candidates: List<String>,
        excludedIndices: Set<Int> = emptySet()
    ): Int {
        for (candidate in candidates) {
            val exact = headers.indices.firstOrNull { it !in excludedIndices && headers[it] == candidate }
            if (exact != null) return exact
        }
        for (candidate in candidates) {
            val wordRegex = Regex("""\b${Regex.escape(candidate)}\b""")
            val tokenMatch = headers.indices.firstOrNull {
                it !in excludedIndices && wordRegex.containsMatchIn(headers[it])
            }
            if (tokenMatch != null) return tokenMatch
        }
        for (candidate in candidates) {
            val partial = headers.indices.firstOrNull {
                it !in excludedIndices && headers[it].contains(candidate)
            }
            if (partial != null) return partial
        }
        return -1
    }

    private fun parseDelimitedRows(text: String, delimiter: Char): List<List<String>> {
        val result = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val ch = text[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < text.length && text[i + 1] == '"') {
                            currentField.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        currentField.append(ch)
                    }
                }
                ch == '"' -> {
                    inQuotes = true
                }
                ch == delimiter -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                }
                ch == '\r' -> {
                    if (i + 1 < text.length && text[i + 1] == '\n') {
                        i++
                    }
                    currentRow.add(currentField.toString())
                    result.add(currentRow)
                    currentRow = mutableListOf()
                    currentField.clear()
                }
                ch == '\n' -> {
                    currentRow.add(currentField.toString())
                    result.add(currentRow)
                    currentRow = mutableListOf()
                    currentField.clear()
                }
                else -> currentField.append(ch)
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            result.add(currentRow)
        }
        return result
    }

    private data class HeaderMapping(
        val skh: Int,
        val routeId: Int,
        val muh: Int,
        val muhId: Int,
        val cycle: Int,
        val visitDay: Int,
        val outletName: Int,
        val outletCode: Int,
        val barcode: Int,
        val latitude: Int,
        val longitude: Int,
        val latLong: Int,
        val gpsAddress: Int
    )
}
