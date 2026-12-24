package com.quickscan.app.scanner

import androidx.compose.ui.geometry.Rect
import com.google.mlkit.vision.barcode.common.Barcode
import com.quickscan.app.model.BarcodeSymbology
import com.quickscan.app.model.ScanContentType
import com.quickscan.app.model.ScanResult
import com.quickscan.app.model.WifiDetails
import com.quickscan.app.model.WifiSecurityType
import kotlin.math.hypot

object BarcodeParser {

    fun pickClosestBarcode(
        barcodes: List<Barcode>,
        centerX: Float,
        centerY: Float,
    ): Barcode? {
        if (barcodes.isEmpty()) return null
        return barcodes.minByOrNull { barcode ->
            val box = barcode.boundingBox
            if (box == null) {
                Float.MAX_VALUE
            } else {
                hypot(box.exactCenterX() - centerX, box.exactCenterY() - centerY)
            }
        }
    }

    fun parse(barcode: Barcode): ScanResult? {
        val raw = barcode.rawValue?.takeIf { it.isNotBlank() }
            ?: barcode.displayValue?.takeIf { it.isNotBlank() }
            ?: return null
        val display = barcode.displayValue?.takeIf { it.isNotBlank() } ?: raw
        val format = formatLabel(barcode.format)
        val symbology = toSymbology(barcode.format)
        val viewBox = barcode.boundingBox?.let {
            Rect(
                left = it.left.toFloat(),
                top = it.top.toFloat(),
                right = it.right.toFloat(),
                bottom = it.bottom.toFloat(),
            )
        }

        val wifiDetails = parseWifiDetails(rawValue = raw, mlKitWifi = barcode.wifi)

        val (contentType, actionUri) = classify(
            valueType = barcode.valueType,
            rawValue = raw,
            urlCandidate = barcode.url?.url,
            emailCandidate = barcode.email?.address,
            phoneCandidate = barcode.phone?.number,
            smsNumber = barcode.sms?.phoneNumber,
            geoLat = barcode.geoPoint?.lat,
            geoLng = barcode.geoPoint?.lng,
        )

        return ScanResult(
            rawValue = raw,
            displayValue = display,
            formatLabel = format,
            symbology = symbology,
            contentType = contentType,
            actionUri = actionUri,
            wifiDetails = wifiDetails,
            boundingBox = viewBox,
        )
    }

    internal fun parseWifiDetails(
        rawValue: String,
        mlKitWifi: Barcode.WiFi? = null,
    ): WifiDetails? {
        val trimmed = rawValue.trim()
        if (trimmed.startsWith("WIFI:", ignoreCase = true)) {
            val fields = splitWifiFields(trimmed.substring(5))
            var ssid = ""
            var password: String? = null
            var securityToken = ""
            var isHidden = false

            for (field in fields) {
                when {
                    field.startsWith("S:") -> ssid = unescapeWifiValue(field.substring(2))
                    field.startsWith("P:") -> password = unescapeWifiValue(field.substring(2))
                        .takeIf { it.isNotEmpty() }
                    field.startsWith("T:") -> securityToken = field.substring(2).trim().uppercase()
                    field.startsWith("H:") -> isHidden = field.substring(2).trim().equals("true", ignoreCase = true)
                }
            }

            if (ssid.isNotBlank() || mlKitWifi != null) {
                val resolvedSsid = ssid.ifBlank { mlKitWifi?.ssid.orEmpty() }
                val resolvedPassword = password ?: mlKitWifi?.password?.takeIf { it.isNotEmpty() }
                val (securityType, securityLabel) = when (securityToken) {
                    "SAE", "WPA3" -> WifiSecurityType.WPA3 to "WPA3"
                    "WEP" -> WifiSecurityType.WEP to "WEP"
                    "NOPASS" -> WifiSecurityType.OPEN to null
                    "" -> if (resolvedPassword.isNullOrEmpty()) {
                        WifiSecurityType.OPEN to null
                    } else {
                        WifiSecurityType.WPA2 to "WPA/WPA2"
                    }
                    else -> WifiSecurityType.WPA2 to "WPA/WPA2"
                }
                if (resolvedSsid.isNotBlank()) {
                    return WifiDetails(
                        ssid = resolvedSsid,
                        password = resolvedPassword,
                        securityType = securityType,
                        securityLabel = securityLabel,
                        isHidden = isHidden,
                    )
                }
            }
        }

        return mlKitWifi?.let { wifi ->
            val ssid = wifi.ssid.orEmpty()
            if (ssid.isBlank()) return@let null
            val (securityType, securityLabel) = when (wifi.encryptionType) {
                Barcode.WiFi.TYPE_WPA -> WifiSecurityType.WPA2 to "WPA/WPA2"
                Barcode.WiFi.TYPE_WEP -> WifiSecurityType.WEP to "WEP"
                Barcode.WiFi.TYPE_OPEN -> WifiSecurityType.OPEN to null
                else -> WifiSecurityType.WPA3 to "WPA3"
            }
            WifiDetails(
                ssid = ssid,
                password = wifi.password?.takeIf { it.isNotEmpty() },
                securityType = securityType,
                securityLabel = securityLabel,
            )
        }
    }

    private fun splitWifiFields(body: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var escaped = false
        for (ch in body) {
            if (escaped) {
                current.append('\\').append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else if (ch == ';') {
                if (current.isNotEmpty()) {
                    result.add(current.toString())
                    current.clear()
                }
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) {
            result.add(current.toString())
        }
        return result
    }

    private fun unescapeWifiValue(value: String): String {
        val out = StringBuilder(value.length)
        var escaped = false
        for (ch in value) {
            if (escaped) {
                out.append(ch)
                escaped = false
            } else if (ch == '\\') {
                escaped = true
            } else {
                out.append(ch)
            }
        }
        if (escaped) {
            out.append('\\')
        }
        return out.toString()
    }

    internal fun classify(
        valueType: Int,
        rawValue: String,
        urlCandidate: String? = null,
        emailCandidate: String? = null,
        phoneCandidate: String? = null,
        smsNumber: String? = null,
        geoLat: Double? = null,
        geoLng: Double? = null,
    ): Pair<ScanContentType, String?> {
        if (rawValue.trim().startsWith("WIFI:", ignoreCase = true)) {
            return ScanContentType.WIFI to null
        }
        return when (valueType) {
            Barcode.TYPE_URL -> {
                val url = normalizeWebUrl(urlCandidate ?: rawValue)
                ScanContentType.URL to url
            }
            Barcode.TYPE_WIFI -> ScanContentType.WIFI to null
            Barcode.TYPE_EMAIL -> {
                val address = emailCandidate?.takeIf { it.isNotBlank() }
                    ?: rawValue.removePrefix("mailto:").substringBefore("?")
                val uri = if (rawValue.startsWith("mailto:", ignoreCase = true)) {
                    rawValue
                } else {
                    "mailto:$address"
                }
                ScanContentType.EMAIL to uri
            }
            Barcode.TYPE_PHONE -> {
                val number = phoneCandidate?.takeIf { it.isNotBlank() }
                    ?: rawValue.removePrefix("tel:")
                ScanContentType.PHONE to "tel:$number"
            }
            Barcode.TYPE_SMS -> {
                val number = smsNumber?.takeIf { it.isNotBlank() }
                ScanContentType.SMS to number?.let { "smsto:$it" }
            }
            Barcode.TYPE_GEO -> {
                val uri = if (geoLat != null && geoLng != null) {
                    "geo:$geoLat,$geoLng"
                } else if (rawValue.startsWith("geo:", ignoreCase = true)) {
                    rawValue
                } else {
                    null
                }
                ScanContentType.GEO to uri
            }
            Barcode.TYPE_CONTACT_INFO -> ScanContentType.CONTACT to null
            Barcode.TYPE_PRODUCT, Barcode.TYPE_ISBN -> ScanContentType.PRODUCT to null
            else -> classifyPlainText(rawValue)
        }
    }

    internal fun classifyPlainText(rawValue: String): Pair<ScanContentType, String?> {
        val trimmed = rawValue.trim()
        return when {
            trimmed.startsWith("WIFI:", ignoreCase = true) -> {
                ScanContentType.WIFI to null
            }
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> {
                ScanContentType.URL to trimmed
            }
            trimmed.startsWith("mailto:", ignoreCase = true) -> {
                ScanContentType.EMAIL to trimmed
            }
            trimmed.startsWith("tel:", ignoreCase = true) -> {
                ScanContentType.PHONE to trimmed
            }
            trimmed.startsWith("geo:", ignoreCase = true) -> {
                ScanContentType.GEO to trimmed
            }
            else -> ScanContentType.TEXT to null
        }
    }

    internal fun normalizeWebUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun toSymbology(format: Int): BarcodeSymbology = when (format) {
        Barcode.FORMAT_QR_CODE -> BarcodeSymbology.QR_CODE
        Barcode.FORMAT_AZTEC -> BarcodeSymbology.AZTEC
        Barcode.FORMAT_DATA_MATRIX -> BarcodeSymbology.DATA_MATRIX
        Barcode.FORMAT_PDF417 -> BarcodeSymbology.PDF_417
        Barcode.FORMAT_EAN_13 -> BarcodeSymbology.EAN_13
        Barcode.FORMAT_EAN_8 -> BarcodeSymbology.EAN_8
        Barcode.FORMAT_UPC_A -> BarcodeSymbology.UPC_A
        Barcode.FORMAT_UPC_E -> BarcodeSymbology.UPC_E
        Barcode.FORMAT_CODE_128 -> BarcodeSymbology.CODE_128
        Barcode.FORMAT_CODE_39 -> BarcodeSymbology.CODE_39
        Barcode.FORMAT_CODE_93 -> BarcodeSymbology.CODE_93
        Barcode.FORMAT_CODABAR -> BarcodeSymbology.CODABAR
        Barcode.FORMAT_ITF -> BarcodeSymbology.ITF
        else -> BarcodeSymbology.UNKNOWN
    }

    fun formatLabel(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "QR Code"
        Barcode.FORMAT_AZTEC -> "Aztec"
        Barcode.FORMAT_DATA_MATRIX -> "Data Matrix"
        Barcode.FORMAT_PDF417 -> "PDF417"
        Barcode.FORMAT_EAN_13 -> "EAN-13"
        Barcode.FORMAT_EAN_8 -> "EAN-8"
        Barcode.FORMAT_UPC_A -> "UPC-A"
        Barcode.FORMAT_UPC_E -> "UPC-E"
        Barcode.FORMAT_CODE_128 -> "Code 128"
        Barcode.FORMAT_CODE_39 -> "Code 39"
        Barcode.FORMAT_CODE_93 -> "Code 93"
        Barcode.FORMAT_CODABAR -> "Codabar"
        Barcode.FORMAT_ITF -> "ITF"
        else -> "Barcode"
    }
}
