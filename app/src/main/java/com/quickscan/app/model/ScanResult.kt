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

data class WifiDetails(
    val ssid: String,
    val password: String?,
    val securityLabel: String?,
)

data class ScanResult(
    val rawValue: String,
    val displayValue: String,
    val formatLabel: String,
    val contentType: ScanContentType,
    val actionUri: String? = null,
    val wifiDetails: WifiDetails? = null,
    val boundingBox: Rect? = null,
)
