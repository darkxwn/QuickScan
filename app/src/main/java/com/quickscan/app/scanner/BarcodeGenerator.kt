package com.quickscan.app.scanner

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.common.BitMatrix
import com.quickscan.app.model.BarcodeSymbology
import kotlin.math.min

object BarcodeGenerator {

    fun isSquareSymbology(symbology: BarcodeSymbology): Boolean = when (symbology) {
        BarcodeSymbology.QR_CODE,
        BarcodeSymbology.AZTEC,
        BarcodeSymbology.DATA_MATRIX,
        BarcodeSymbology.UNKNOWN,
        -> true
        else -> false
    }

    fun generateBitmap(
        rawValue: String,
        symbology: BarcodeSymbology,
        widthPx: Int,
        heightPx: Int,
    ): Bitmap? {
        if (rawValue.isBlank() || widthPx <= 0 || heightPx <= 0) return null

        val targetFormat = symbology.toZxingFormat()
        val (targetWidth, targetHeight) = if (isSquareSymbology(symbology)) {
            val side = min(widthPx, heightPx)
            side to side
        } else {
            widthPx to heightPx
        }

        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.MARGIN to 1,
        )

        val matrix: BitMatrix = runCatching {
            MultiFormatWriter().encode(rawValue, targetFormat, targetWidth, targetHeight, hints)
        }.getOrElse {
            if (targetFormat != BarcodeFormat.QR_CODE) {
                val side = min(widthPx, heightPx)
                runCatching {
                    MultiFormatWriter().encode(rawValue, BarcodeFormat.QR_CODE, side, side, hints)
                }.getOrNull()
            } else {
                null
            }
        } ?: return null

        return matrix.toBitmap()
    }

    private fun BitMatrix.toBitmap(): Bitmap {
        val w = width
        val h = height
        val pixels = IntArray(w * h)
        for (y in 0 until h) {
            val offset = y * w
            for (x in 0 until w) {
                pixels[offset + x] = if (get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    private fun BarcodeSymbology.toZxingFormat(): BarcodeFormat = when (this) {
        BarcodeSymbology.QR_CODE -> BarcodeFormat.QR_CODE
        BarcodeSymbology.AZTEC -> BarcodeFormat.AZTEC
        BarcodeSymbology.DATA_MATRIX -> BarcodeFormat.DATA_MATRIX
        BarcodeSymbology.PDF_417 -> BarcodeFormat.PDF_417
        BarcodeSymbology.EAN_13 -> BarcodeFormat.EAN_13
        BarcodeSymbology.EAN_8 -> BarcodeFormat.EAN_8
        BarcodeSymbology.UPC_A -> BarcodeFormat.UPC_A
        BarcodeSymbology.UPC_E -> BarcodeFormat.UPC_E
        BarcodeSymbology.CODE_128 -> BarcodeFormat.CODE_128
        BarcodeSymbology.CODE_39 -> BarcodeFormat.CODE_39
        BarcodeSymbology.CODE_93 -> BarcodeFormat.CODE_93
        BarcodeSymbology.CODABAR -> BarcodeFormat.CODABAR
        BarcodeSymbology.ITF -> BarcodeFormat.ITF
        BarcodeSymbology.UNKNOWN -> BarcodeFormat.QR_CODE
    }
}
