package com.quickscan.app

import com.google.mlkit.vision.barcode.common.Barcode
import com.quickscan.app.model.BarcodeSymbology
import com.quickscan.app.model.ScanContentType
import com.quickscan.app.scanner.BarcodeParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
