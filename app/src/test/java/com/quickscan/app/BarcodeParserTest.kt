package com.quickscan.app

import com.google.mlkit.vision.barcode.common.Barcode
import com.quickscan.app.model.BarcodeSymbology
import com.quickscan.app.model.ScanContentType
import com.quickscan.app.model.WifiSecurityType
import com.quickscan.app.scanner.BarcodeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeParserTest {

    @Test
    fun `classifies url with missing scheme and normalizes to https`() {
        val (type, uri) = BarcodeParser.classify(
            valueType = Barcode.TYPE_URL,
            rawValue = "example.com/path",
            urlCandidate = "example.com/path",
        )
        assertEquals(ScanContentType.URL, type)
        assertEquals("https://example.com/path", uri)
    }

    @Test
    fun `classifies plain text without action uri`() {
        val (type, uri) = BarcodeParser.classify(
            valueType = Barcode.TYPE_TEXT,
            rawValue = "Hello QuickScan 12345",
        )
        assertEquals(ScanContentType.TEXT, type)
        assertNull(uri)
    }

    @Test
    fun `classifies http text payload as url`() {
        val (type, uri) = BarcodeParser.classify(
            valueType = Barcode.TYPE_TEXT,
            rawValue = "https://github.com",
        )
        assertEquals(ScanContentType.URL, type)
        assertEquals("https://github.com", uri)
    }

    @Test
    fun `classifies product barcode without action uri`() {
        val (type, uri) = BarcodeParser.classify(
            valueType = Barcode.TYPE_PRODUCT,
            rawValue = "4601234567890",
        )
        assertEquals(ScanContentType.PRODUCT, type)
        assertNull(uri)
    }

    @Test
    fun `parses wpa2 wifi qr with escaped characters and hidden flag`() {
        val wifi = BarcodeParser.parseWifiDetails("WIFI:S:Home\\;Net;T:WPA;P:pass\\:123;H:true;;")
        assertNotNull(wifi)
        assertEquals("Home;Net", wifi?.ssid)
        assertEquals("pass:123", wifi?.password)
        assertEquals(WifiSecurityType.WPA2, wifi?.securityType)
        assertEquals("WPA/WPA2", wifi?.securityLabel)
        assertTrue(wifi?.isHidden == true)
    }

    @Test
    fun `parses wpa3 sae and open wifi qr payloads`() {
        val wpa3 = BarcodeParser.parseWifiDetails("WIFI:S:FastNet;T:SAE;P:supersecret;;")
        assertEquals(WifiSecurityType.WPA3, wpa3?.securityType)
        assertEquals("WPA3", wpa3?.securityLabel)

        val open = BarcodeParser.parseWifiDetails("WIFI:S:CafeGuest;T:nopass;;")
        assertEquals(WifiSecurityType.OPEN, open?.securityType)
        assertNull(open?.password)
        assertNull(open?.securityLabel)
    }

    @Test
    fun `classifies wifi payload even when reported as plain text`() {
        val (type, uri) = BarcodeParser.classify(
            valueType = Barcode.TYPE_TEXT,
            rawValue = "WIFI:S:Hotspot;T:WPA;P:12345678;;",
        )
        assertEquals(ScanContentType.WIFI, type)
        assertNull(uri)
    }

    @Test
    fun `maps barcode formats to readable labels`() {
        assertEquals("QR Code", BarcodeParser.formatLabel(Barcode.FORMAT_QR_CODE))
        assertEquals("EAN-13", BarcodeParser.formatLabel(Barcode.FORMAT_EAN_13))
        assertEquals("Code 128", BarcodeParser.formatLabel(Barcode.FORMAT_CODE_128))
        assertEquals("Data Matrix", BarcodeParser.formatLabel(Barcode.FORMAT_DATA_MATRIX))
    }

    @Test
    fun `maps ml kit formats to symbology enum`() {
        assertEquals(BarcodeSymbology.QR_CODE, BarcodeParser.toSymbology(Barcode.FORMAT_QR_CODE))
        assertEquals(BarcodeSymbology.EAN_13, BarcodeParser.toSymbology(Barcode.FORMAT_EAN_13))
        assertEquals(BarcodeSymbology.CODE_128, BarcodeParser.toSymbology(Barcode.FORMAT_CODE_128))
        assertEquals(BarcodeSymbology.UNKNOWN, BarcodeParser.toSymbology(Barcode.FORMAT_UNKNOWN))
    }
}
