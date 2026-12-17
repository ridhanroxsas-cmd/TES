package com.example

import com.example.data.sync.SpreadsheetParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SpreadsheetParserTest {

    @Test
    fun normalizeGoogleSheetsEditUrl_convertsToCsvExport() {
        val raw = "https://docs.google.com/spreadsheets/d/1Xq50gusg4E8VYiKxAdjcNAeBxJeO0Php7uOVCBYUIhI/edit?gid=0#gid=0"
        val normalized = SpreadsheetParser.normalizeSpreadsheetUrl(raw)
        assertEquals(
            "https://docs.google.com/spreadsheets/d/1Xq50gusg4E8VYiKxAdjcNAeBxJeO0Php7uOVCBYUIhI/export?format=csv&gid=0",
            normalized
        )
    }

    @Test
    fun parseCsv_extractsOutletFieldsAndNormalizesMultiDotCoordinates() {
        val csv = """
            SKH NAME,ROUTE ID,MUH NAME,OUTLET CODE,OUTLET NAME,CYCLE,VISIT DAY,LATITUDE,LONGITUDE,BARCODE
            SKH TANDES,MUH4299,PATRICK REINALDO,MU-JAW-06589161,YUSAK,BI_WEEKLY_GANJIL,SENIN,-7.267.462,112.685.757,2100067895443628
            SKH BENOWO,MUH5034,HERLINA JOHARI,MU-JAW-01868530,BOBI,MONTHLY_4,RABU,-725.105,112.651.343,5100111100965201
        """.trimIndent()

        val records = SpreadsheetParser.parseCsv(csv)
        assertEquals(2, records.size)
        assertEquals("YUSAK", records[0].outletName)
        assertEquals("MU-JAW-06589161", records[0].outletCode)
        assertEquals("2100067895443628", records[0].barcodeValue)
        assertEquals("2100067895443628", records[0].qrPayload)
        assertEquals("MUH4299", records[0].routeId)
        assertEquals("", records[0].muhId)
        assertEquals("-7.267462", records[0].latitude)
        assertEquals("112.685757", records[0].longitude)
        assertEquals("-7.267462,112.685757", records[0].latLong)
        assertTrue(records[0].hasValidCoordinates)

        assertEquals("5100111100965201", records[1].barcodeValue)
        assertEquals("5100111100965201", records[1].qrPayload)
        assertEquals("-7.25105", records[1].latitude)
        assertEquals("112.651343", records[1].longitude)
        assertTrue(records[1].hasValidCoordinates)
    }

    @Test
    fun parseCsv_supportsSemicolonDelimiter() {
        val csv = "SKH NAME;MUH NAME;CYCLE;VISIT DAY;OUTLET NAME;OUTLET CODE;LATLONG\n" +
            "SKH 1;MUH 1;C1;RABU;KIOS JAYA;CODE-99;-7.25,112.75"
        val records = SpreadsheetParser.parseCsv(csv)
        assertEquals(1, records.size)
        assertEquals("CODE-99", records[0].outletCode)
        assertEquals("-7.25", records[0].latitude)
        assertEquals("112.75", records[0].longitude)
    }

    @Test
    fun parseCsv_parsesAttachedBcGenBlockDataset() {
        val file = File("src/main/assets/sample_outlets.csv")
        val content = file.readText()
        val records = SpreadsheetParser.parseCsv(content)

        assertEquals(41, records.size)
        assertEquals("SKH TANDES", records.first().skhName)
        assertEquals("BI_WEEKLY_GANJIL", records.first().cycle)
        assertEquals("SENIN", records.first().visitDay)
        assertEquals("PATRICK REINALDO", records.first().muhName)
        assertEquals("MUH-JAW-5014", records.first().muhId)
        assertEquals("YUSAK", records.first().outletName)
        assertEquals("MU-JAW-06589161", records.first().outletCode)
        assertEquals("MU-JAW-06589161", records.first().qrPayload)
        assertEquals("-7.267462", records.first().latitude)
        assertEquals("112.685757", records.first().longitude)
        assertEquals("-7.267462,112.685757", records.first().latLong)

        assertEquals("THOMAS", records.last().outletName)
        assertEquals("MU-JAW-05487336", records.last().outletCode)
        assertEquals("MU-JAW-05487336", records.last().qrPayload)
        assertEquals(41, records.last().rowOrder)
    }
}
