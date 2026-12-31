package com.example

import com.example.data.local.ImmutableQrPrintSpec
import com.example.data.local.ThermalRollSize
import com.example.ui.components.QrCodeUtility
import com.google.zxing.BarcodeFormat
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import org.junit.Assert.*
import org.junit.Test

class QrUniformPrintAndScanTest {

    /**
     * Converts a ZXing BitMatrix into a simulated CameraX Y-plane ByteArray with optional
     * non-trivial [rowStride] padding (matching real Android HAL buffers where rowStride > width).
     */
    private fun encodeToPaddedYPlane(
        content: String,
        frameWidth: Int,
        frameHeight: Int,
        rowStride: Int
    ): ByteArray {
        val matrix = QrCodeUtility.encodeQrBitMatrix(content)
            ?: error("Failed to encode QR matrix")
        val yPlane = ByteArray(rowStride * frameHeight) { 245.toByte() }
        val qrSize = (minOf(frameWidth, frameHeight) * 0.55f).toInt()
        val left = (frameWidth - qrSize) / 2
        val top = (frameHeight - qrSize) / 2
        for (y in 0 until qrSize) {
            val my = ((y.toLong() * matrix.height.toLong()) / qrSize.toLong()).toInt()
                .coerceIn(0, matrix.height - 1)
            val frameRow = (top + y) * rowStride
            for (x in 0 until qrSize) {
                val mx = ((x.toLong() * matrix.width.toLong()) / qrSize.toLong()).toInt()
                    .coerceIn(0, matrix.width - 1)
                val lum: Byte = if (matrix.get(mx, my)) 15.toByte() else 245.toByte()
                yPlane[frameRow + left + x] = lum
            }
        }
        return yPlane
    }

    @Test
    fun uniformQrSpec_isLockedAtExact3x3CmAcrossAllRollSizes() {
        assertTrue(ImmutableQrPrintSpec.LOCKED_PRINT_QR_ENABLED)
        assertEquals(240, ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE)
        assertEquals(30, ImmutableQrPrintSpec.LOCKED_PHYSICAL_SIZE_MM)
        assertEquals(85f, ImmutableQrPrintSpec.LOCKED_PDF_QR_SIZE_PT, 0.01f)
        assertEquals(7, ImmutableQrPrintSpec.LOCKED_ESC_POS_MODULE_SIZE)

        // All roll sizes report the exact same locked thermal dot size (240 dots = 3x3 cm) and proportional bitmap canvas size
        ThermalRollSize.entries.forEach { roll ->
            assertEquals(ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE, roll.qrSizePx)
            val bitmapPx = ImmutableQrPrintSpec.lockedBitmapQrSizePx(roll)
            assertTrue("Expected 3x3cm bitmap QR >= 160px for $roll, got $bitmapPx", bitmapPx >= 160)
            assertTrue("Expected 3x3cm bitmap QR <= ${roll.bitmapWidthPx - 48}px for $roll, got $bitmapPx", bitmapPx <= roll.bitmapWidthPx - 48)
        }
    }

    @Test
    fun decodeQrFromYPlane_decodesConsecutiveDifferentTicketsWithPaddedRowStride() {
        val reader = MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true,
                    DecodeHintType.CHARACTER_SET to "UTF-8"
                )
            )
        }

        val width = 640
        val height = 480
        // Simulate Android camera HAL padding where rowStride (768) > width (640)
        val rowStride = 768

        val ticketQr1 = "PR1-AAAA1111#n=15:ID001122"
        val ticketQr2 = "PR1-BBBB2222#n=04:ID334455,28:ID667788,99:ID990011"

        val frame1 = encodeToPaddedYPlane(ticketQr1, width, height, rowStride)
        val frame2 = encodeToPaddedYPlane(ticketQr2, width, height, rowStride)

        val decoded1 = QrCodeUtility.decodeQrFromYPlane(
            yBytes = frame1,
            width = width,
            height = height,
            rowStride = rowStride,
            pixelStride = 1,
            reusableReader = reader
        )
        assertEquals(ticketQr1, decoded1)

        // Immediately scan a completely different second ticket QR using the same reusable reader
        val decoded2 = QrCodeUtility.decodeQrFromYPlane(
            yBytes = frame2,
            width = width,
            height = height,
            rowStride = rowStride,
            pixelStride = 1,
            reusableReader = reader
        )
        assertEquals(ticketQr2, decoded2)
    }

    @Test
    fun locked3x3CmQr240Dots_remainsCleanlyScannableForShortAndMultiNumberTickets() {
        val reader = MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
                    DecodeHintType.TRY_HARDER to true,
                    DecodeHintType.CHARACTER_SET to "UTF-8"
                )
            )
        }
        val payloads = listOf(
            "PR1-SHORT123#n=07:ID112233",
            "PR1-MULTI999#n=01:ID0001,12:ID0002,25:ID0003,44:ID0004,78:ID0005,99:ID0006"
        )
        val qrSize = ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE
        val frameW = 384
        val frameH = 384
        payloads.forEach { payload ->
            val matrix = QrCodeUtility.encodeQrBitMatrix(payload)
            assertNotNull("QR matrix should encode for $payload", matrix)
            val m = matrix!!
            val yPlane = ByteArray(frameW * frameH) { 245.toByte() }
            val left = (frameW - qrSize) / 2
            val top = (frameH - qrSize) / 2
            for (y in 0 until qrSize) {
                val my = ((y.toLong() * m.height.toLong()) / qrSize.toLong()).toInt().coerceIn(0, m.height - 1)
                val rowOff = (top + y) * frameW
                for (x in 0 until qrSize) {
                    val mx = ((x.toLong() * m.width.toLong()) / qrSize.toLong()).toInt().coerceIn(0, m.width - 1)
                    yPlane[rowOff + left + x] = if (m.get(mx, my)) 10.toByte() else 245.toByte()
                }
            }
            val decoded = QrCodeUtility.decodeQrFromYPlane(
                yBytes = yPlane,
                width = frameW,
                height = frameH,
                rowStride = frameW,
                pixelStride = 1,
                reusableReader = reader
            )
            assertEquals("240-dot (3x3 cm) QR must decode cleanly", payload, decoded)
        }
    }
}
