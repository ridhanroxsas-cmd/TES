package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.model.BarcodeFormatType
import com.example.data.model.FilterCriteria
import com.example.data.model.OutletRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object PdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 18f
    private const val MARGIN_TOP = 16f
    private const val MARGIN_BOTTOM = 16f
    private const val HEADER_HEIGHT = 16f
    private const val COL_GAP = 6f
    private const val ROW_GAP = 6f
    private const val COLUMNS = 5
    private const val ROWS_PER_PAGE = 8
    private const val ITEMS_PER_PAGE = COLUMNS * ROWS_PER_PAGE

    fun buildSuggestedFileName(filter: FilterCriteria): String {
        fun clean(raw: String): String =
            raw.trim()
                .replace(Regex("""[^A-Za-z0-9]+"""), "_")
                .trim('_')
                .ifBlank { "ALL" }

        val parts = listOf(
            "ROXSLABS",
            clean(filter.skhName),
            clean(filter.muhName),
            clean(filter.cycle),
            clean(filter.visitDay)
        )
        return "${parts.joinToString("_")}.pdf"
    }

    suspend fun exportOutletsToPdf(
        context: Context,
        outputUri: Uri,
        outlets: List<OutletRecord>,
        filter: FilterCriteria
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            require(outlets.isNotEmpty()) { "Tidak ada data outlet untuk diekspor" }

            val pdfDocument = PdfDocument()
            try {
                val chunks = outlets.chunked(ITEMS_PER_PAGE)
                val totalPages = chunks.size

                val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(71, 85, 105)
                    textSize = 7.5f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                }
                val pageNumPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(100, 116, 139)
                    textSize = 7.5f
                    textAlign = Paint.Align.RIGHT
                }
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(203, 213, 225)
                    style = Paint.Style.STROKE
                    strokeWidth = 0.7f
                }
                val outletNameSinglePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(15, 23, 42)
                    textSize = 7.2f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }
                val outletNameTwoLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(15, 23, 42)
                    textSize = 6.4f
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    textAlign = Paint.Align.CENTER
                }

                val usableWidth = PAGE_WIDTH - MARGIN_X * 2f
                val cellWidth = (usableWidth - COL_GAP * (COLUMNS - 1)) / COLUMNS
                val gridTop = MARGIN_TOP + HEADER_HEIGHT
                val gridHeight = PAGE_HEIGHT - MARGIN_BOTTOM - gridTop
                val cellHeight = (gridHeight - ROW_GAP * (ROWS_PER_PAGE - 1)) / ROWS_PER_PAGE

                chunks.forEachIndexed { pageIdx, pageItems ->
                    val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIdx + 1).create()
                    val page = pdfDocument.startPage(pageInfo)
                    val canvas = page.canvas

                    val headerLabel = "${filter.skhName} • ${filter.muhName} • ${filter.cycle} • ${filter.visitDay}"
                    canvas.drawText(
                        ellipsize(headerLabel, headerPaint, usableWidth - 60f),
                        MARGIN_X,
                        MARGIN_TOP + 9f,
                        headerPaint
                    )
                    canvas.drawText(
                        "Hal ${pageIdx + 1}/$totalPages",
                        PAGE_WIDTH - MARGIN_X,
                        MARGIN_TOP + 9f,
                        pageNumPaint
                    )

                    pageItems.forEachIndexed { itemIdx, outlet ->
                        val col = itemIdx % COLUMNS
                        val row = itemIdx / COLUMNS

                        val left = MARGIN_X + col * (cellWidth + COL_GAP)
                        val top = gridTop + row * (cellHeight + ROW_GAP)
                        val right = left + cellWidth
                        val bottom = top + cellHeight

                        val cellRect = RectF(left, top, right, bottom)
                        canvas.drawRoundRect(cellRect, 4f, 4f, borderPaint)

                        // QR Code from Column J BARCODE
                        val qrSize = 68f
                        val qrLeft = left + (cellWidth - qrSize) / 2f
                        val qrTop = top + 4f
                        val qrBitmap = BarcodeGenerator.generateBitmap(
                            content = outlet.qrPayload,
                            formatType = BarcodeFormatType.QR_CODE,
                            sizePx = 220
                        )
                        if (qrBitmap != null) {
                            val src = Rect(0, 0, qrBitmap.width, qrBitmap.height)
                            val dst = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)
                            canvas.drawBitmap(qrBitmap, src, dst, null)
                            qrBitmap.recycle()
                        }

                        // NAMA OUTLET centered beneath QR Code
                        val maxTextWidth = cellWidth - 6f
                        val centerX = left + cellWidth / 2f
                        val name = outlet.outletName.trim()
                        if (outletNameSinglePaint.measureText(name) <= maxTextWidth) {
                            canvas.drawText(
                                name,
                                centerX,
                                qrTop + qrSize + 12f,
                                outletNameSinglePaint
                            )
                        } else {
                            val lines = wrapTwoLines(name, outletNameTwoLinePaint, maxTextWidth)
                            if (lines.size == 1) {
                                canvas.drawText(
                                    lines[0],
                                    centerX,
                                    qrTop + qrSize + 12f,
                                    outletNameTwoLinePaint
                                )
                            } else {
                                canvas.drawText(
                                    lines[0],
                                    centerX,
                                    qrTop + qrSize + 9.5f,
                                    outletNameTwoLinePaint
                                )
                                canvas.drawText(
                                    lines[1],
                                    centerX,
                                    qrTop + qrSize + 17.5f,
                                    outletNameTwoLinePaint
                                )
                            }
                        }
                    }

                    pdfDocument.finishPage(page)
                }

                val outStream = context.contentResolver.openOutputStream(outputUri)
                    ?: error("Gagal membuka lokasi penyimpanan PDF")
                outStream.use { stream ->
                    pdfDocument.writeTo(stream)
                    stream.flush()
                }
                outlets.size
            } finally {
                pdfDocument.close()
            }
        }
    }

    private fun wrapTwoLines(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (paint.measureText(text) <= maxWidth) return listOf(text)
        val words = text.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        if (words.size <= 1) {
            var split = text.length
            while (split > 1 && paint.measureText(text.substring(0, split)) > maxWidth) {
                split--
            }
            val line1 = text.substring(0, split)
            val line2 = ellipsize(text.substring(split), paint, maxWidth)
            return listOf(line1, line2)
        }

        val line1Builder = StringBuilder()
        var wordIdx = 0
        while (wordIdx < words.size) {
            val candidate = if (line1Builder.isEmpty()) words[wordIdx] else "$line1Builder ${words[wordIdx]}"
            if (paint.measureText(candidate) <= maxWidth) {
                if (line1Builder.isNotEmpty()) line1Builder.append(' ')
                line1Builder.append(words[wordIdx])
                wordIdx++
            } else {
                break
            }
        }
        if (line1Builder.isEmpty()) {
            var split = words[0].length
            while (split > 1 && paint.measureText(words[0].substring(0, split)) > maxWidth) {
                split--
            }
            val line1 = words[0].substring(0, split)
            val remainder = (words[0].substring(split) + " " + words.drop(1).joinToString(" ")).trim()
            return listOf(line1, ellipsize(remainder, paint, maxWidth))
        }

        val remaining = words.drop(wordIdx).joinToString(" ")
        return if (remaining.isEmpty()) {
            listOf(line1Builder.toString())
        } else {
            listOf(line1Builder.toString(), ellipsize(remaining, paint, maxWidth))
        }
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "...") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "..."
    }
}
