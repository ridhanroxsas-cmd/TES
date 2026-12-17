package com.example.util

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.model.BarcodeFormatType
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

object BarcodeGenerator {

    fun generateBitmap(
        content: String,
        formatType: BarcodeFormatType,
        sizePx: Int = 640
    ): Bitmap? {
        val safeContent = content.trim().ifEmpty { "EMPTY" }
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M
            )
            val width = sizePx
            val height = if (formatType == BarcodeFormatType.QR_CODE) sizePx else (sizePx * 0.42f).toInt()
            val zxingFormat = if (formatType == BarcodeFormatType.QR_CODE) {
                BarcodeFormat.QR_CODE
            } else {
                BarcodeFormat.CODE_128
            }
            val bitMatrix = MultiFormatWriter().encode(
                safeContent,
                zxingFormat,
                width,
                height,
                hints
            )
            val bmp = Bitmap.createBitmap(bitMatrix.width, bitMatrix.height, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(bitMatrix.width * bitMatrix.height)
            for (y in 0 until bitMatrix.height) {
                val offset = y * bitMatrix.width
                for (x in 0 until bitMatrix.width) {
                    pixels[offset + x] = if (bitMatrix[x, y]) Color.BLACK else Color.WHITE
                }
            }
            bmp.setPixels(pixels, 0, bitMatrix.width, 0, 0, bitMatrix.width, bitMatrix.height)
            bmp
        }.getOrNull()
    }
}
