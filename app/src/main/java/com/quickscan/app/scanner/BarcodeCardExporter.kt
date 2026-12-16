package com.quickscan.app.scanner

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.quickscan.app.model.ScanResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BarcodeCardExporter {

    suspend fun saveToGallery(
        context: Context,
        result: ScanResult,
        typeLabel: String,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val cardBitmap = renderCardBitmap(result, typeLabel)
                ?: throw IllegalStateException("Failed to render barcode image")
            try {
                insertImageIntoMediaStore(context, cardBitmap)
            } finally {
                cardBitmap.recycle()
            }
        }
    }

    internal fun renderCardBitmap(
        result: ScanResult,
        typeLabel: String,
    ): Bitmap? {
        val cardWidth = 1080
        val horizontalPadding = 84f
        val topPadding = 84f
        val bottomPadding = 84f
        val contentWidth = (cardWidth - horizontalPadding * 2).toInt()

        val isSquare = BarcodeGenerator.isSquareSymbology(result.symbology)
        val codeWidth = if (isSquare) 740 else 860
        val codeHeight = if (isSquare) 740 else 320
        val codeBitmap = BarcodeGenerator.generateBitmap(
            rawValue = result.rawValue,
            symbology = result.symbology,
            widthPx = codeWidth,
            heightPx = codeHeight,
        ) ?: return null

        val badgeText = "$typeLabel • ${result.formatLabel}"
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#44474E")
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val badgeTextWidth = badgePaint.measureText(badgeText)
        val badgeHeight = 68f
        val badgeWidth = badgeTextWidth + 56f

        val captionText = buildCaptionText(result)
        val captionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#191C20")
            textSize = 40f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }

        val captionLayout = StaticLayout.Builder
            .obtain(captionText, 0, captionText.length, captionPaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(8f, 1f)
            .setMaxLines(6)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

        val codeTop = topPadding + badgeHeight + 48f
        val captionTop = codeTop + codeBitmap.height + 52f
        val cardHeight = (captionTop + captionLayout.height + bottomPadding).toInt()

        val output = Bitmap.createBitmap(cardWidth, cardHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        // Clean light canvas with subtle border
        canvas.drawColor(Color.parseColor("#F5F6FA"))
        val cardRect = RectF(28f, 28f, cardWidth - 28f, cardHeight - 28f)
        val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E0E2EC")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(cardRect, 56f, 56f, cardBgPaint)
        canvas.drawRoundRect(cardRect, 56f, 56f, cardStrokePaint)

        // Header badge pill
        val badgeLeft = (cardWidth - badgeWidth) / 2f
        val badgeRect = RectF(badgeLeft, topPadding, badgeLeft + badgeWidth, topPadding + badgeHeight)
        val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#EFF2F9")
        }
        canvas.drawRoundRect(badgeRect, badgeHeight / 2f, badgeHeight / 2f, badgeBgPaint)
        val badgeFontMetrics = badgePaint.fontMetrics
        val badgeBaseline = badgeRect.centerY() - (badgeFontMetrics.ascent + badgeFontMetrics.descent) / 2f
        canvas.drawText(badgeText, badgeLeft + 28f, badgeBaseline, badgePaint)

        // Rendered QR / barcode
        val codeLeft = (cardWidth - codeBitmap.width) / 2f
        canvas.drawBitmap(codeBitmap, codeLeft, codeTop, null)
        codeBitmap.recycle()

        // Text below the code
        canvas.save()
        canvas.translate(horizontalPadding, captionTop)
        captionLayout.draw(canvas)
        canvas.restore()

        return output
    }

    private fun buildCaptionText(result: ScanResult): String {
        val wifi = result.wifiDetails
        return if (wifi != null) {
            buildString {
                append(wifi.ssid)
                if (!wifi.password.isNullOrEmpty()) {
                    append("\n")
                    append(wifi.password)
                }
            }
        } else {
            result.displayValue
        }
    }

    private fun insertImageIntoMediaStore(context: Context, bitmap: Bitmap): Uri {
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "QuickScan_$timestamp.png"
        val resolver = context.contentResolver

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/QuickScan")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }

        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Failed to create MediaStore entry")

        try {
            resolver.openOutputStream(uri)?.use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    throw IOException("Failed to encode PNG")
                }
            } ?: throw IOException("Failed to open output stream")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            return uri
        } catch (e: Throwable) {
            resolver.delete(uri, null, null)
            throw e
        }
    }
}
