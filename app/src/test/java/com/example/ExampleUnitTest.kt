package com.example

import com.example.core.Formatters
import com.example.core.QrCodeGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun qrMatrix_generatesValidFinderPatternsForUpiPayload() {
        val upiPayload = "upi://pay?pa=8817245878@fam&pn=ANALYTYUBE&tr=ATB-PRO-100001&tn=AnalyTube%20Pro&am=1596.00&cu=INR"
        val matrix = QrCodeGenerator.encodeMatrix(upiPayload)

        // Byte mode EC-M for ~97 chars picks Version 6 (41x41) or Version 7 (45x45)
        assertTrue(matrix.size >= 37)
        assertEquals(matrix.size, matrix[0].size)

        // Verify top-left 7x7 finder pattern outer black ring & inner 3x3 dark core
        for (i in 0..6) {
            assertTrue(matrix[0][i])
            assertTrue(matrix[6][i])
            assertTrue(matrix[i][0])
            assertTrue(matrix[i][6])
        }
        assertTrue(matrix[3][3])
        // Dark module at (size - 8, 8)
        assertTrue(matrix[matrix.size - 8][8])
    }

    @Test
    fun formatters_convertUsdToInrAndNormalizeUtr() {
        assertEquals(1596.0, Formatters.usdToInr(19.0), 0.001)
        assertEquals(4116.0, Formatters.usdToInr(49.0), 0.001)
        assertEquals("UTR_434412345678", Formatters.normalizeUtrKey("  434412345678 "))
    }
}
