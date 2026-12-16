package com.quickscan.app.model

import androidx.compose.ui.geometry.Rect

enum class ScanContentType {
    URL,
    WIFI,
    EMAIL,
    PHONE,
    SMS,
    GEO,
    CONTACT,
    PRODUCT,
    TEXT,
}

enum class BarcodeSymbology {
    QR_CODE,
    AZTEC,
    DATA_MATRIX,
    PDF_417,
    EAN_13,
    EAN_8,
    UPC_A,
    UPC_E,
    CODE_128,
    CODE_39,
    CODE_93,
    CODABAR,
    ITF,
    UNKNOWN,
}

data class WifiDetails(
    val ssid: String,
    val password: String?,
    val securityLabel: String?,
)

data class ScanResult(
    val rawValue: String,
    val displayValue: String,
    val formatLabel: String,
    val symbology: BarcodeSymbology = BarcodeSymbology.QR_CODE,
    val contentType: ScanContentType,
    val actionUri: String? = null,
    val wifiDetails: WifiDetails? = null,
    val boundingBox: Rect? = null,
)
