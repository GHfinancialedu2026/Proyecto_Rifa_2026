package com.example.printing

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.data.local.*
import com.example.data.repository.TicketNumberIdCodec
import com.example.data.repository.TicketReceiptResult
import com.example.ui.components.QrCodeUtility
import com.example.ui.components.ReceiptImageHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

sealed class PrintExecutionResult {
    data class Success(val message: String) : PrintExecutionResult()
    data class DispatchedToSystemDialog(val message: String) : PrintExecutionResult()
    data class Failure(val reason: String, val isUnconfigured: Boolean = false) : PrintExecutionResult()
}

/**
 * Aggregated outcome of printing a sequence of independent invoices (one per selected draw & date).
 */
data class BatchPrintOutcome(
    val printedFolios: List<String>,
    val failedFolios: Map<String, String>,
    val dispatchedToSystemQueue: Boolean = false
)

data class UnprintedOriginalInvoice(
    val folioUuid: String,
    val shortFolio: String,
    val drawId: String,
    val drawName: String,
    val boothId: String,
    val boothName: String,
    val sellerId: String,
    val sellerName: String,
    val qrCodeHash: String,
    val numbersCount: Int,
    val numbersSummary: String,
    val totalAmount: Double,
    val currency: CurrencyCode,
    val paymentMethod: PaymentMethod,
    val isLoyaltyFreeTicket: Boolean,
    val lastPrintError: String,
    val printAttemptCount: Int,
    val createdAt: Long
)

object EscPosFormatter {

    private val CMD_INIT = byteArrayOf(0x1B, 0x40)
    private val CMD_ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00)
    private val CMD_ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01)
    private val CMD_ALIGN_RIGHT = byteArrayOf(0x1B, 0x61, 0x02)
    private val CMD_BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01)
    private val CMD_BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00)
    private val CMD_DOUBLE_HEIGHT_ON = byteArrayOf(0x1B, 0x21, 0x10)
    private val CMD_DOUBLE_ALL_ON = byteArrayOf(0x1B, 0x21, 0x30)
    private val CMD_FONT_NORMAL = byteArrayOf(0x1B, 0x21, 0x00)
    private val CMD_FONT_COMPACT = byteArrayOf(0x1B, 0x21, 0x01)
    private val CMD_FONT_A = byteArrayOf(0x1B, 0x4D, 0x00)
    private val CMD_FONT_B = byteArrayOf(0x1B, 0x4D, 0x01)
    private val CMD_CHAR_SIZE_NORMAL = byteArrayOf(0x1D, 0x21, 0x00)
    private val CMD_CHAR_SIZE_DOUBLE_H = byteArrayOf(0x1D, 0x21, 0x01)
    private val CMD_CHAR_SIZE_DOUBLE_WH = byteArrayOf(0x1D, 0x21, 0x11)
    private val CMD_PARTIAL_CUT = byteArrayOf(0x1D, 0x56, 0x42, 0x00)
    private val CMD_CASH_DRAWER = byteArrayOf(0x1B, 0x70, 0x00, 0x19, 0xFA.toByte())
    private val CMD_LEFT_MARGIN_ZERO = byteArrayOf(0x1D, 0x4C, 0x00, 0x00)

    /** Sets explicit printable area width (`GS W nL nH`) so 80mm printers never stay clamped to 58mm width. */
    private fun printAreaWidthCommand(headDots: Int): ByteArray {
        val safeDots = ((headDots / 8) * 8).coerceAtLeast(384)
        return byteArrayOf(
            0x1D, 0x57,
            (safeDots and 0xFF).toByte(),
            ((safeDots shr 8) and 0xFF).toByte()
        )
    }

    /** Safe raster strip height (24 dots) so even 80mm (72 B/row -> 1,728 B) never overflows printer raster RAM. */
    const val SAFE_RASTER_STRIP_HEIGHT: Int = 24

    fun resolveCharset(encodingName: String): Charset {
        return runCatching {
            when (encodingName.trim().uppercase(Locale.US)) {
                "UTF-8", "UTF8" -> Charsets.UTF_8
                "CP1252", "WINDOWS-1252" -> Charset.forName("windows-1252")
                else -> Charset.forName("IBM850")
            }
        }.getOrElse { Charsets.ISO_8859_1 }
    }

    fun selectCodePageCommand(encodingName: String): ByteArray {
        return when (encodingName.trim().uppercase(Locale.US)) {
            "CP1252", "WINDOWS-1252" -> byteArrayOf(0x1B, 0x74, 0x10) // WPC1252
            "UTF-8", "UTF8" -> byteArrayOf(0x1B, 0x74, 0x02)
            else -> byteArrayOf(0x1B, 0x74, 0x02) // PC850 Multilingual
        }
    }

    /**
     * Deterministic ESC/POS text encoder that guarantees Spanish characters never garble on Android
     * devices lacking the JVM "IBM850" charset while preserving exact UTF-8 when explicitly configured.
     */
    fun encodeEscPosText(text: String, encodingName: String): ByteArray {
        val norm = encodingName.trim().uppercase(Locale.US)
        if (norm == "UTF-8" || norm == "UTF8") {
            return text.toByteArray(Charsets.UTF_8)
        }
        val isCp1252 = norm == "CP1252" || norm == "WINDOWS-1252"
        val out = ByteArrayOutputStream(text.length + 8)
        for (ch in text) {
            if (ch.code in 0x20..0x7E || ch == '\n' || ch == '\r' || ch == '\t') {
                out.write(ch.code)
                continue
            }
            val mapped: Int? = if (isCp1252) {
                when (ch) {
                    'á' -> 0xE1; 'é' -> 0xE9; 'í' -> 0xED; 'ó' -> 0xF3; 'ú' -> 0xFA
                    'Á' -> 0xC1; 'É' -> 0xC9; 'Í' -> 0xCD; 'Ó' -> 0xD3; 'Ú' -> 0xDA
                    'ñ' -> 0xF1; 'Ñ' -> 0xD1; 'ü' -> 0xFC; 'Ü' -> 0xDC
                    'º' -> 0xBA; 'ª' -> 0xAA; '°' -> 0xB0; '¡' -> 0xA1; '¿' -> 0xBF
                    '•' -> '-'.code; '★' -> '*'.code; '—', '–' -> '-'.code
                    else -> null
                }
            } else {
                // Exact PC850 Multilingual (ESC t 2) code page bytes
                when (ch) {
                    'á' -> 0xA0; 'é' -> 0x82; 'í' -> 0xA1; 'ó' -> 0xA2; 'ú' -> 0xA3
                    'Á' -> 0xB5; 'É' -> 0x90; 'Í' -> 0xD6; 'Ó' -> 0xE0; 'Ú' -> 0xE9
                    'ñ' -> 0xA4; 'Ñ' -> 0xA5; 'ü' -> 0x81; 'Ü' -> 0x9A
                    'º' -> 0xA7; 'ª' -> 0xA6; '°' -> 0xF8; '¡' -> 0xAD; '¿' -> 0xA8
                    '•' -> '-'.code; '★' -> '*'.code; '—', '–' -> '-'.code
                    else -> null
                }
            }
            if (mapped != null) {
                out.write(mapped)
            } else {
                out.write('?'.code)
            }
        }
        return out.toByteArray()
    }

    fun formatTwoColumnLine(left: String, right: String, columns: Int): String {
        val safeCols = columns.coerceAtLeast(20)
        val cleanLeft = left.trim()
        val cleanRight = right.trim()
        val maxLeft = (safeCols - cleanRight.length - 1).coerceAtLeast(6)
        val trimmedLeft = if (cleanLeft.length > maxLeft) cleanLeft.take(maxLeft) else cleanLeft
        val spaces = (safeCols - trimmedLeft.length - cleanRight.length).coerceAtLeast(1)
        return trimmedLeft + " ".repeat(spaces) + cleanRight
    }

    fun wrapText(text: String, columns: Int): List<String> {
        val safeCols = columns.coerceAtLeast(20)
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        var remaining = clean
        while (remaining.length > safeCols) {
            val splitAt = remaining.lastIndexOf(' ', safeCols).takeIf { it > 4 } ?: safeCols
            result.add(remaining.substring(0, splitAt).trim())
            remaining = remaining.substring(splitAt).trim()
        }
        if (remaining.isNotEmpty()) result.add(remaining)
        return result
    }

    /**
     * Converts a Bitmap into ESC/POS raster bit image (`GS v 0`) bytes scaled to thermal roll width.
     */
    fun encodeBitmapToEscPosRaster(
        source: Bitmap,
        rollSize: ThermalRollSize,
        logoPosition: BoothLogoPosition,
        logoSize: BoothLogoSize = BoothLogoSize.MEDIUM,
        logoColorMode: BoothLogoColorMode = BoothLogoColorMode.ORIGINAL
    ): ByteArray {
        if (logoPosition == BoothLogoPosition.HIDDEN) return ByteArray(0)
        val baseDotsWidth = when (rollSize) {
            ThermalRollSize.MM_58 -> 224
            ThermalRollSize.MM_76 -> 272
            ThermalRollSize.MM_80 -> 304
            ThermalRollSize.MM_112 -> 368
        }
        val headLimit = (rollSize.thermalHeadDotsWidth - 16).coerceAtLeast(240)
        val maxDotsWidth = (baseDotsWidth * logoSize.scaleFactor).toInt().coerceIn(112, headLimit)
        val maxHeight = (160 * logoSize.scaleFactor).toInt().coerceIn(72, 300)
        val targetW = ((minOf(source.width, maxDotsWidth) + 7) / 8) * 8
        val ratio = targetW.toFloat() / source.width.coerceAtLeast(1).toFloat()
        val targetH = (source.height * ratio).toInt().coerceIn(24, maxHeight)
        val scaled = Bitmap.createScaledBitmap(source, targetW.coerceAtLeast(8), targetH, true)
        val widthBytes = scaled.width / 8
        val height = scaled.height

        val out = ByteArrayOutputStream()
        when (logoPosition) {
            BoothLogoPosition.TOP_LEFT -> out.write(CMD_ALIGN_LEFT)
            BoothLogoPosition.TOP_RIGHT -> out.write(CMD_ALIGN_RIGHT)
            else -> out.write(CMD_ALIGN_CENTER)
        }
        val bayer4x4 = arrayOf(
            intArrayOf(0, 8, 2, 10),
            intArrayOf(12, 4, 14, 6),
            intArrayOf(3, 11, 1, 9),
            intArrayOf(15, 7, 13, 5)
        )
        val pixels = IntArray(scaled.width * height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, height)
        var yStart = 0
        while (yStart < height) {
            val bandH = minOf(SAFE_RASTER_STRIP_HEIGHT, height - yStart)
            out.write(
                byteArrayOf(
                    0x1D, 0x76, 0x30, 0x00,
                    (widthBytes and 0xFF).toByte(),
                    ((widthBytes shr 8) and 0xFF).toByte(),
                    (bandH and 0xFF).toByte(),
                    ((bandH shr 8) and 0xFF).toByte()
                )
            )
            for (y in yStart until (yStart + bandH)) {
                val rowOff = y * scaled.width
                for (xByte in 0 until widthBytes) {
                    var byteVal = 0
                    val baseX = xByte * 8
                    for (bit in 0 until 8) {
                        val pxX = baseX + bit
                        val px = pixels[rowOff + pxX]
                        val alpha = Color.alpha(px)
                        val luminance = (Color.red(px) * 0.299 + Color.green(px) * 0.587 + Color.blue(px) * 0.114)
                        val isInk = if (logoColorMode == BoothLogoColorMode.MONOCHROME) {
                            alpha > 80 && luminance < 172.0
                        } else {
                            // Ordered 4x4 halftone preserves original logo tonal gradation on 1-bit heads
                            val ditherThreshold = 52.0 + (bayer4x4[y and 3][pxX and 3] * 11.5)
                            alpha > 80 && luminance < ditherThreshold
                        }
                        if (isInk) {
                            byteVal = byteVal or (1 shl (7 - bit))
                        }
                    }
                    out.write(byteVal)
                }
            }
            yStart += bandH
        }
        out.write('\n'.code)
        if (scaled !== source) scaled.recycle()
        return out.toByteArray()
    }

    /**
     * Converts a fully rendered TrueType ticket Bitmap into multi-strip ESC/POS raster (`GS v 0`)
     * commands sized to the configured thermal head width (58/76/80/112mm). This guarantees that
     * all 5 bundled TrueType fonts, exact 10/12/14/16sp sizing, booth logo position, and enlarged
     * TOTAL line reproduce identically on Bluetooth and WiFi/Network thermal printers.
     */
    fun encodeFullTicketBitmapToEscPosRaster(
        source: Bitmap,
        prefs: SystemPreferences,
        qrRectOnSource: RectF? = null,
        qrPayload: String? = null
    ): ByteArray {
        val cfg = prefs.printerConfig
        val headDots = ((cfg.paperRollSize.thermalHeadDotsWidth / 8) * 8).coerceAtLeast(384)
        val ratio = headDots.toFloat() / source.width.coerceAtLeast(1).toFloat()
        val targetH = (source.height * ratio).toInt().coerceAtLeast(24)
        var scaled = if (source.width == headDots && source.height == targetH) {
            source
        } else {
            Bitmap.createScaledBitmap(source, headDots, targetH, true)
        }

        // Stamp a 1:1 native 203-DPI pixel-exact QR directly onto the head buffer (ZERO scaling blur,
        // ZERO fractional module aliasing) and record its exact dot bounds so PrinterDensity never
        // alters QR module thickness.
        var qrDotLeft = -1
        var qrDotTop = -1
        var qrDotRight = -1
        var qrDotBottom = -1
        if (qrRectOnSource != null && !qrPayload.isNullOrBlank()) {
            val qrDotSize = ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE.coerceAtMost(headDots - 16)
            val nativeQrBmp = QrCodeUtility.generateImmutablePrintQrBitmap(
                content = qrPayload,
                targetSizePx = qrDotSize
            )
            if (nativeQrBmp != null) {
                if (scaled === source && !scaled.isMutable) {
                    scaled = source.copy(Bitmap.Config.ARGB_8888, true)
                }
                val canvas = Canvas(scaled)
                val clearRect = RectF(
                    (qrRectOnSource.left * ratio - 1f).coerceAtLeast(0f),
                    (qrRectOnSource.top * ratio - 1f).coerceAtLeast(0f),
                    (qrRectOnSource.right * ratio + 1f).coerceAtMost(headDots.toFloat()),
                    (qrRectOnSource.bottom * ratio + 1f).coerceAtMost(targetH.toFloat())
                )
                val whitePaint = Paint().apply {
                    color = Color.WHITE
                    style = Paint.Style.FILL
                    isAntiAlias = false
                }
                canvas.drawRect(clearRect, whitePaint)

                val drawSize = nativeQrBmp.width
                val left = ((headDots - drawSize) / 2).coerceAtLeast(0)
                val centerY = (qrRectOnSource.centerY() * ratio).toInt()
                val top = (centerY - drawSize / 2).coerceIn(0, (targetH - drawSize).coerceAtLeast(0))
                val crispPaint = Paint().apply {
                    isFilterBitmap = false
                    isAntiAlias = false
                    isDither = false
                }
                canvas.drawBitmap(nativeQrBmp, left.toFloat(), top.toFloat(), crispPaint)
                nativeQrBmp.recycle()

                qrDotLeft = left
                qrDotTop = top
                qrDotRight = left + drawSize
                qrDotBottom = top + drawSize
            }
        }

        val widthBytes = scaled.width / 8
        val totalHeight = scaled.height
        val lumThreshold = when (cfg.printDensity) {
            PrinterDensity.LIGHT -> 125.0
            PrinterDensity.NORMAL -> 155.0
            PrinterDensity.DARK -> 185.0
        }
        val lockedQrThreshold = ImmutableQrPrintSpec.LOCKED_RASTER_LUMINANCE_THRESHOLD
        val stripHeight = SAFE_RASTER_STRIP_HEIGHT
        val singleCopyOut = ByteArrayOutputStream()
        singleCopyOut.write(CMD_INIT)
        singleCopyOut.write(CMD_LEFT_MARGIN_ZERO)
        singleCopyOut.write(printAreaWidthCommand(headDots))
        singleCopyOut.write(CMD_ALIGN_LEFT)

        val pixels = IntArray(scaled.width * totalHeight)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, totalHeight)
        val bandBuf = ByteArray(widthBytes * stripHeight)

        var yStart = 0
        while (yStart < totalHeight) {
            val bandH = minOf(stripHeight, totalHeight - yStart)
            var bandHasInk = false
            var outIdx = 0
            for (y in yStart until (yStart + bandH)) {
                val inQrY = qrDotTop >= 0 && y in qrDotTop until qrDotBottom
                val rowOff = y * scaled.width
                for (xByte in 0 until widthBytes) {
                    var byteVal = 0
                    val baseX = xByte * 8
                    for (bit in 0 until 8) {
                        val pxX = baseX + bit
                        val px = pixels[rowOff + pxX]
                        val alpha = (px ushr 24) and 0xFF
                        val r = (px shr 16) and 0xFF
                        val g = (px shr 8) and 0xFF
                        val b = px and 0xFF
                        val lum = r * 0.299 + g * 0.587 + b * 0.114
                        val threshold = if (inQrY && pxX in qrDotLeft until qrDotRight) lockedQrThreshold else lumThreshold
                        if (alpha > 80 && lum < threshold) {
                            byteVal = byteVal or (1 shl (7 - bit))
                        }
                    }
                    if (byteVal != 0) bandHasInk = true
                    bandBuf[outIdx++] = byteVal.toByte()
                }
            }
            if (!bandHasInk) {
                // Compact micro-feed (ESC J n) skips blank white bands without sending dead zero bytes
                singleCopyOut.write(byteArrayOf(0x1B, 0x4A, bandH.toByte()))
            } else {
                singleCopyOut.write(
                    byteArrayOf(
                        0x1D, 0x76, 0x30, 0x00,
                        (widthBytes and 0xFF).toByte(),
                        ((widthBytes shr 8) and 0xFF).toByte(),
                        (bandH and 0xFF).toByte(),
                        ((bandH shr 8) and 0xFF).toByte()
                    )
                )
                singleCopyOut.write(bandBuf, 0, outIdx)
            }
            yStart += bandH
        }
        if (scaled !== source) scaled.recycle()

        val rasterBytes = singleCopyOut.toByteArray()
        val finalOut = ByteArrayOutputStream()
        val copies = cfg.copiesCount.coerceIn(1, 3)
        repeat(copies) { copyIdx ->
            finalOut.write(rasterBytes)
            repeat(cfg.feedLinesAfterPrint.coerceIn(0, 10)) { finalOut.write('\n'.code) }
            if (cfg.openCashDrawer && copyIdx == 0) {
                finalOut.write(CMD_CASH_DRAWER)
            }
            if (cfg.autoCut) {
                finalOut.write(CMD_PARTIAL_CUT)
            }
        }
        return finalOut.toByteArray()
    }

    /**
     * Returns the system-locked ESC/POS QR module thickness (dots per module on 203-DPI heads).
     * Intentionally immutable across all roll sizes, print styles, fonts, and densities so no user
     * can modify the QR code's printed size or module thickness.
     */
    @Suppress("UNUSED_PARAMETER")
    fun resolveAdaptiveQrModuleSize(rollSize: ThermalRollSize, payloadLength: Int): Int {
        return ImmutableQrPrintSpec.LOCKED_ESC_POS_MODULE_SIZE
    }

    /**
     * Native ESC/POS QR code command (`GS ( k`) with system-locked module size and clean font/bold
     * reset so user typography, density, and size adjustments can never distort the printed QR.
     */
    @Suppress("UNUSED_PARAMETER")
    fun buildEscPosQrBytes(
        payload: String,
        moduleSize: Int = ImmutableQrPrintSpec.LOCKED_ESC_POS_MODULE_SIZE
    ): ByteArray {
        val data = payload.toByteArray(Charsets.UTF_8)
        val storeLen = data.size + 3
        val pL = (storeLen and 0xFF).toByte()
        val pH = ((storeLen shr 8) and 0xFF).toByte()
        val ecLevel: Byte = if (data.size > 100) 0x30 else 0x31 // L (48) for long payloads, M (49) otherwise
        val lockedModuleByte = ImmutableQrPrintSpec.LOCKED_ESC_POS_MODULE_SIZE.toByte()
        val out = ByteArrayOutputStream()
        // Explicitly isolate QR output from any active user font, character scale, or bold emphasis
        out.write(CMD_FONT_NORMAL)
        out.write(CMD_FONT_A)
        out.write(CMD_CHAR_SIZE_NORMAL)
        out.write(CMD_BOLD_OFF)
        out.write(CMD_ALIGN_CENTER)
        // Model 2
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00))
        // Locked module size (fixed dots per module — non-modifiable)
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x43, lockedModuleByte))
        // Error correction level
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x45, ecLevel))
        // Store QR data
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, pL, pH, 0x31, 0x50, 0x30))
        out.write(data)
        // Print QR with compact 4-dot bottom feed (0.5mm) instead of full blank line to save paper
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x51, 0x30))
        out.write(byteArrayOf(0x1B, 0x4A, 0x04))
        return out.toByteArray()
    }

    /**
     * Builds the complete ESC/POS binary payload for a physical ticket honoring:
     * - 3 Print Styles (CLASSIC_POS, EXECUTIVE_FRAMED, COMPACT_EXPRESS)
     * - Booth Logo Position (TOP_CENTER, TOP_LEFT, TOP_RIGHT, HIDDEN)
     * - Raffle Name, Booth Name, and Seller Name loaded at the START of the ticket
     * - Roll Size (58/76/80/112mm), Roll Type, Print Density, Copies, Auto-Cut, QR, Cash Drawer
     * - Unique Sold Number Verification ID (`ID Nº: NUM-XXXX-XXXX`) per line on the physical receipt
     */
    fun buildTicketEscPosBytes(
        receipt: TicketReceiptResult,
        prefs: SystemPreferences,
        isOriginal: Boolean,
        logoBitmap: Bitmap? = null
    ): ByteArray {
        val cfg = prefs.printerConfig
        val cols = cfg.paperRollSize.columnsPerLine
        val charset = resolveCharset(cfg.characterEncoding)
        val style = cfg.printStyle
        val timeOnlyStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(receipt.timestamp))
        val dateStr = if (receipt.drawDateDisplay.isNotBlank()) {
            "${receipt.drawDateDisplay} $timeOnlyStr"
        } else {
            SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(receipt.timestamp))
        }
        val shouldPrintRaffleName = receipt.printRaffleNameEnabled
        val raffleLabel = if (shouldPrintRaffleName) {
            receipt.raffleName.ifBlank { prefs.customBrandName }
        } else {
            ""
        }
        val boothLabel = receipt.boothName.ifBlank { "Puesto POS" }
        val sellerLabel = receipt.sellerName.ifBlank { "Vendedor" }
        val sepChar = when (style) {
            ThermalTicketPrintStyle.EXECUTIVE_FRAMED -> '='
            ThermalTicketPrintStyle.COMPACT_EXPRESS -> '.'
            ThermalTicketPrintStyle.CLASSIC_POS -> '-'
        }
        val sepLine = sepChar.toString().repeat(cols)
        val thinSep = "-".repeat(cols)
        val out = ByteArrayOutputStream()

        fun writeLine(text: String) {
            out.write(encodeEscPosText(text, cfg.characterEncoding))
            out.write('\n'.code)
        }

        val totalCopies = cfg.copiesCount.coerceIn(1, 3)
        repeat(totalCopies) { copyIndex ->
            out.write(CMD_INIT)
            out.write(CMD_LEFT_MARGIN_ZERO)
            out.write(printAreaWidthCommand(cfg.paperRollSize.thermalHeadDotsWidth))
            out.write(selectCodePageCommand(cfg.characterEncoding))
            if (cfg.printDensity.escPosBoldEmphasis || cfg.paperRollType.recommendedHeatLevel >= 2) {
                out.write(CMD_BOLD_ON)
            }

            // 1. Booth Logo in configured position, size & Original/Monochrome mode (if enabled)
            if (cfg.printLogoHeader && cfg.logoPosition != BoothLogoPosition.HIDDEN && logoBitmap != null) {
                runCatching {
                    out.write(
                        encodeBitmapToEscPosRaster(
                            source = logoBitmap,
                            rollSize = cfg.paperRollSize,
                            logoPosition = cfg.logoPosition,
                            logoSize = cfg.logoSize,
                            logoColorMode = cfg.logoColorMode
                        )
                    )
                }
            }

            // 2. START OF TICKET: Optional Raffle Name (controlled by Admin booth setting), Booth Name, Seller Name
            val selectedFont = ReceiptPrintFont.fromKey(prefs.receiptFontFamily)
            val useCompactBase = style == ThermalTicketPrintStyle.COMPACT_EXPRESS ||
                prefs.receiptFontSizeSp <= 10 ||
                selectedFont.escPosCompactFontB
            val baseFont = if (useCompactBase) CMD_FONT_COMPACT else CMD_FONT_NORMAL
            val baseFontSelect = if (useCompactBase) CMD_FONT_B else CMD_FONT_A
            val bodySizeCmd = when {
                useCompactBase -> CMD_CHAR_SIZE_NORMAL
                prefs.receiptFontSizeSp >= 16 -> CMD_CHAR_SIZE_DOUBLE_WH
                prefs.receiptFontSizeSp >= 14 -> CMD_CHAR_SIZE_DOUBLE_H
                else -> CMD_CHAR_SIZE_NORMAL
            }
            val bodyCols = if (!useCompactBase && prefs.receiptFontSizeSp >= 16) (cols / 2).coerceAtLeast(16) else cols
            out.write(baseFont)
            out.write(baseFontSelect)
            out.write(CMD_CHAR_SIZE_NORMAL)

            when (style) {
                ThermalTicketPrintStyle.EXECUTIVE_FRAMED -> {
                    out.write(CMD_ALIGN_CENTER)
                    writeLine(sepLine)
                    out.write(CMD_BOLD_ON)
                    out.write(CMD_DOUBLE_HEIGHT_ON)
                    if (shouldPrintRaffleName && raffleLabel.isNotBlank()) {
                        writeLine(raffleLabel.uppercase(Locale.getDefault()).take(cols))
                        out.write(baseFont)
                        writeLine(prefs.customBrandName.uppercase(Locale.getDefault()).take(cols))
                    } else {
                        writeLine(boothLabel.uppercase(Locale.getDefault()).take(cols))
                        out.write(baseFont)
                    }
                    out.write(CMD_BOLD_OFF)
                    writeLine(sepLine)
                    out.write(CMD_ALIGN_LEFT)
                    out.write(CMD_BOLD_ON)
                    if (shouldPrintRaffleName && raffleLabel.isNotBlank()) {
                        writeLine("RIFA    : ${raffleLabel.take((cols - 10).coerceAtLeast(10))}")
                    }
                    writeLine("PUESTO  : ${boothLabel.take((cols - 10).coerceAtLeast(10))}")
                    writeLine("VENDEDOR: ${sellerLabel.take((cols - 10).coerceAtLeast(10))}")
                    out.write(CMD_BOLD_OFF)
                    writeLine(thinSep)
                }
                ThermalTicketPrintStyle.COMPACT_EXPRESS -> {
                    if (shouldPrintRaffleName && raffleLabel.isNotBlank()) {
                        out.write(CMD_ALIGN_CENTER)
                        out.write(CMD_BOLD_ON)
                        writeLine(raffleLabel.uppercase(Locale.getDefault()).take(cols))
                        out.write(CMD_BOLD_OFF)
                    }
                    out.write(CMD_ALIGN_LEFT)
                    writeLine("Puesto: $boothLabel | Vend: $sellerLabel".take(cols))
                    writeLine(sepLine)
                }
                ThermalTicketPrintStyle.CLASSIC_POS -> {
                    out.write(CMD_ALIGN_CENTER)
                    out.write(CMD_BOLD_ON)
                    out.write(CMD_DOUBLE_HEIGHT_ON)
                    if (shouldPrintRaffleName && raffleLabel.isNotBlank()) {
                        writeLine(raffleLabel.uppercase(Locale.getDefault()).take(cols))
                    } else {
                        writeLine(boothLabel.uppercase(Locale.getDefault()).take(cols))
                    }
                    out.write(baseFont)
                    out.write(CMD_BOLD_OFF)
                    writeLine(sepLine)
                    out.write(CMD_ALIGN_LEFT)
                    if (shouldPrintRaffleName && raffleLabel.isNotBlank()) {
                        writeLine("Rifa: $raffleLabel".take(cols))
                    }
                    writeLine("Puesto: $boothLabel".take(cols))
                    writeLine("Vendedor: $sellerLabel".take(cols))
                    writeLine(sepLine)
                }
            }

            // Subtitle line configured by seller (replaces previous "BOLETO ORIGINAL" line).
            // Only if the ticket is a reprint, add the REIMPRESO legend right below the subtitle.
            out.write(CMD_ALIGN_CENTER)
            out.write(CMD_BOLD_ON)
            val sellerSubtitle = prefs.receiptHeaderText.trim()
            if (sellerSubtitle.isNotBlank()) {
                wrapText(sellerSubtitle, cols).forEach { writeLine(it) }
            }
            val isReprintTicket = !isOriginal || receipt.reprintCount > 0
            if (isReprintTicket) {
                val reprintNum = receipt.reprintCount.coerceAtLeast(1)
                writeLine("** REIMPRESO #$reprintNum **")
            } else if (copyIndex > 0) {
                writeLine("** COPIA #${copyIndex + 1} DE CONTROL **")
            }
            out.write(CMD_BOLD_OFF)

            // Draw, Date, #Fac, Customer
            out.write(CMD_ALIGN_LEFT)
            out.write(baseFontSelect)
            out.write(bodySizeCmd)
            wrapText("Sorteo: ${receipt.drawName}", bodyCols).forEach { writeLine(it) }
            writeLine("Fecha: $dateStr".take(bodyCols))
            writeLine("#Fac: ${receipt.folioUuid.take(12).uppercase(Locale.US)}".take(bodyCols))
            if (receipt.customerCode.isNotBlank()) {
                writeLine("Cliente: ${receipt.customerCode} ${receipt.customerDisplayName}".take(bodyCols))
            }
            out.write(CMD_CHAR_SIZE_NORMAL)
            writeLine(sepLine)

            // Numbers table header
            out.write(CMD_BOLD_ON)
            writeLine(formatTwoColumnLine("NUMERO", "MONTO (${receipt.currency.symbol})", cols))
            out.write(CMD_BOLD_OFF)
            if (style != ThermalTicketPrintStyle.COMPACT_EXPRESS) {
                writeLine(thinSep)
            }

            // Sold Numbers + Configurable Size (`soldItemFontSizeSp`) + Physical Unique Sold-Number ID
            val soldSizeSp = cfg.soldItemFontSizeSp.coerceIn(10, 28)
            val soldSizeCmd = when {
                soldSizeSp >= 18 -> CMD_CHAR_SIZE_DOUBLE_WH
                soldSizeSp >= 14 -> CMD_CHAR_SIZE_DOUBLE_H
                else -> CMD_CHAR_SIZE_NORMAL
            }
            val soldCols = if (soldSizeSp >= 18) (cols / 2).coerceAtLeast(16) else cols

            // Regla General Antifraude: el ID único del número vendido solo se imprime en el boleto ORIGINAL.
            // En cualquier reimpresión o copia adicional se omite para impedir que el vendedor conozca el ID.
            val allowSoldNumberIds = !isReprintTicket && copyIndex == 0
            receipt.items.forEachIndexed { idx, item ->
                val numCol = if (soldCols < 18) "#${item.number.padStart(2, '0')}" else "No. ${item.number.padStart(2, '0')}"
                val amtCol = com.example.data.repository.formatNetCurrency(receipt.currency.symbol, item.amount)
                out.write(CMD_FONT_A)
                out.write(CMD_BOLD_ON)
                out.write(soldSizeCmd)
                writeLine(formatTwoColumnLine(numCol, amtCol, soldCols))
                out.write(CMD_CHAR_SIZE_NORMAL)
                out.write(CMD_BOLD_OFF)
                out.write(baseFontSelect)
                val saleId = receipt.ticketIds.getOrNull(idx).orEmpty()
                if (allowSoldNumberIds && saleId.isNotBlank()) {
                    val uid = TicketNumberIdCodec.formatSoldNumberUniqueId(saleId)
                    writeLine("  ID No: $uid".take(cols))
                }
            }

            // Exactly 1 empty line after the last sold number
            out.write('\n'.code)
            writeLine(sepLine)
            // Enlarged TOTAL line (double width + double height + bold for clear visual prominence)
            val totalDoubleCols = (cols / 2).coerceAtLeast(16)
            val totalStr = if (receipt.isLoyaltyFreeTicket) {
                "GRATIS"
            } else {
                com.example.data.repository.formatNetCurrency(receipt.currency.symbol, receipt.totalAmount)
            }
            out.write(CMD_FONT_A)
            out.write(CMD_BOLD_ON)
            out.write(CMD_CHAR_SIZE_DOUBLE_WH)
            writeLine(formatTwoColumnLine("TOTAL", totalStr, totalDoubleCols))
            out.write(CMD_CHAR_SIZE_NORMAL)
            out.write(CMD_BOLD_OFF)
            out.write(baseFontSelect)

            if (receipt.royaltyCode.isNotBlank() && receipt.appliedPromotions.isNotEmpty()) {
                writeLine("Regalia: ${receipt.royaltyCode}".take(cols))
            }
            receipt.appliedPromotions.forEach { promo ->
                wrapText("* $promo", cols).forEach { writeLine(it) }
            }

            // Booth Administrator controls whether QR is printed; when enabled, QR size remains system-locked
            // (2.5x2.5 cm) on ORIGINAL tickets and NEVER prints on reprints or duplicate copies.
            val allowQrOnThisCopy = receipt.printQrEnabled && ImmutableQrPrintSpec.LOCKED_PRINT_QR_ENABLED && !isReprintTicket && copyIndex == 0
            if (allowQrOnThisCopy) {
                val qrPayload = receipt.physicalQrPayload
                val headDots = ((cfg.paperRollSize.thermalHeadDotsWidth / 8) * 8).coerceAtLeast(384)
                val qrDotSize = ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE.coerceAtMost(headDots - 16)
                val uniformQrBmp = QrCodeUtility.generateImmutablePrintQrBitmap(
                    content = qrPayload,
                    targetSizePx = qrDotSize
                )
                if (uniformQrBmp != null) {
                    try {
                        val rowBitmap = Bitmap.createBitmap(headDots, uniformQrBmp.height, Bitmap.Config.ARGB_8888)
                        try {
                            val rowCanvas = Canvas(rowBitmap)
                            rowCanvas.drawColor(Color.WHITE)
                            val left = ((headDots - uniformQrBmp.width) / 2).coerceAtLeast(0)
                            val crispPaint = Paint().apply {
                                isFilterBitmap = false
                                isAntiAlias = false
                                isDither = false
                            }
                            rowCanvas.drawBitmap(uniformQrBmp, left.toFloat(), 0f, crispPaint)
                            val widthBytes = headDots / 8
                            val heightPx = rowBitmap.height
                            val pixels = IntArray(headDots * heightPx)
                            rowBitmap.getPixels(pixels, 0, headDots, 0, 0, headDots, heightPx)
                            out.write(CMD_LEFT_MARGIN_ZERO)
                            out.write(CMD_ALIGN_LEFT)
                            val rowBytes = ByteArray(widthBytes)
                            var yStart = 0
                            while (yStart < heightPx) {
                                val bandH = minOf(SAFE_RASTER_STRIP_HEIGHT, heightPx - yStart)
                                out.write(
                                    byteArrayOf(
                                        0x1D, 0x76, 0x30, 0x00,
                                        (widthBytes and 0xFF).toByte(),
                                        ((widthBytes shr 8) and 0xFF).toByte(),
                                        (bandH and 0xFF).toByte(),
                                        ((bandH shr 8) and 0xFF).toByte()
                                    )
                                )
                                for (y in yStart until (yStart + bandH)) {
                                    rowBytes.fill(0)
                                    val rowOff = y * headDots
                                    for (xByte in 0 until widthBytes) {
                                        var b = 0
                                        val baseX = xByte * 8
                                        for (bit in 0 until 8) {
                                            val px = pixels[rowOff + baseX + bit]
                                            val r = (px shr 16) and 0xFF
                                            val g = (px shr 8) and 0xFF
                                            val bl = px and 0xFF
                                            val lum = 0.299 * r + 0.587 * g + 0.114 * bl
                                            if (lum < ImmutableQrPrintSpec.LOCKED_RASTER_LUMINANCE_THRESHOLD) {
                                                b = b or (1 shl (7 - bit))
                                            }
                                        }
                                        rowBytes[xByte] = b.toByte()
                                    }
                                    out.write(rowBytes)
                                }
                                yStart += bandH
                            }
                            // Minimal 4-dot micro-feed below QR (instead of full line break) to save thermal paper
                            out.write(byteArrayOf(0x1B, 0x4A, 0x04))
                        } finally {
                            rowBitmap.recycle()
                        }
                    } finally {
                        uniformQrBmp.recycle()
                    }
                } else {
                    val lockedModSize = resolveAdaptiveQrModuleSize(cfg.paperRollSize, qrPayload.length)
                    out.write(buildEscPosQrBytes(qrPayload, moduleSize = lockedModSize))
                }
            }

            out.write(CMD_ALIGN_CENTER)
            out.write(baseFont)
            out.write(baseFontSelect)
            val idNotice = cfg.ticketIdNoticeText.trim()
            if (idNotice.isNotBlank()) {
                wrapText(idNotice, cols).forEach { writeLine(it) }
            }
            if (cfg.printFooter && prefs.receiptFooterText.isNotBlank()) {
                wrapText(prefs.receiptFooterText, cols).forEach { writeLine(it) }
            }

            repeat(cfg.feedLinesAfterPrint.coerceIn(0, 10)) { out.write('\n'.code) }
            if (cfg.openCashDrawer && copyIndex == 0) {
                out.write(CMD_CASH_DRAWER)
            }
            if (cfg.autoCut) {
                out.write(CMD_PARTIAL_CUT)
            }
        }
        return out.toByteArray()
    }

    /**
     * Builds an ESC/POS non-system retail demo invoice for "Probar Impresora".
     * Deliberately excludes raffle/booth/seller names, lottery numbers, winning IDs, and system QR codes
     * while verifying font sizes, roll width, density, enlarged TOTAL, footer, and post-footer spacing lines.
     */
    fun buildTestPageEscPosBytes(
        prefs: SystemPreferences,
        raffleName: String = "",
        boothName: String = "",
        sellerName: String = "",
        logoBitmap: Bitmap? = null
    ): ByteArray {
        val cfg = prefs.printerConfig
        val cols = cfg.paperRollSize.columnsPerLine
        val charset = resolveCharset(cfg.characterEncoding)
        val sep = "=".repeat(cols)
        val thin = "-".repeat(cols)
        val nowStr = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        val out = ByteArrayOutputStream()

        fun writeLine(text: String) {
            out.write(encodeEscPosText(text, cfg.characterEncoding))
            out.write('\n'.code)
        }

        val selectedFont = ReceiptPrintFont.fromKey(prefs.receiptFontFamily)
        val useCompactBase = prefs.receiptFontSizeSp <= 10 || selectedFont.escPosCompactFontB
        val baseFontSelect = if (useCompactBase) CMD_FONT_B else CMD_FONT_A
        val bodySizeCmd = when {
            useCompactBase -> CMD_CHAR_SIZE_NORMAL
            prefs.receiptFontSizeSp >= 16 -> CMD_CHAR_SIZE_DOUBLE_WH
            prefs.receiptFontSizeSp >= 14 -> CMD_CHAR_SIZE_DOUBLE_H
            else -> CMD_CHAR_SIZE_NORMAL
        }
        val bodyCols = if (!useCompactBase && prefs.receiptFontSizeSp >= 16) (cols / 2).coerceAtLeast(16) else cols
        val itemSizeSp = cfg.soldItemFontSizeSp.coerceIn(10, 28)
        val itemSizeCmd = when {
            itemSizeSp >= 18 -> CMD_CHAR_SIZE_DOUBLE_WH
            itemSizeSp >= 14 -> CMD_CHAR_SIZE_DOUBLE_H
            else -> CMD_CHAR_SIZE_NORMAL
        }
        val itemCols = if (itemSizeSp >= 18) (cols / 2).coerceAtLeast(16) else cols
        val totalDoubleCols = (cols / 2).coerceAtLeast(16)
        val postFooterLines = cfg.feedLinesAfterPrint.coerceIn(0, 10)

        out.write(CMD_INIT)
        out.write(selectCodePageCommand(cfg.characterEncoding))
        out.write(baseFontSelect)
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        writeLine(sep)
        writeLine("COMERCIO DEMO - PRUEBA".take(cols))
        writeLine("FACTURA DE PRUEBA (SIN VALIDEZ)".take(cols))
        out.write(CMD_BOLD_OFF)
        writeLine("NO PERTENECE AL SISTEMA DE RIFAS".take(cols))
        writeLine(sep)

        out.write(CMD_ALIGN_LEFT)
        out.write(bodySizeCmd)
        writeLine("Doc      : DEMO-0001".take(bodyCols))
        writeLine("Fecha    : $nowStr".take(bodyCols))
        writeLine("Cliente  : Prueba de Impresora".take(bodyCols))
        out.write(CMD_CHAR_SIZE_NORMAL)
        writeLine(thin)
        writeLine("Impresora: ${cfg.displayName}".take(cols))
        writeLine("Rollo    : ${cfg.paperRollSize.widthMm}mm (${cols} cols)".take(cols))
        writeLine("Papel    : ${cfg.paperRollType.shortLabelEs}".take(cols))
        writeLine("Fuente   : ${selectedFont.shortLabelEs} (${prefs.receiptFontSizeSp}sp)".take(cols))
        writeLine("Item Size: ${itemSizeSp}sp".take(cols))
        writeLine("Esp. Pie : $postFooterLines linea(s)".take(cols))
        writeLine("Corte    : ${if (cfg.autoCut) "Automatico" else "Manual"}".take(cols))
        writeLine(thin)

        out.write(CMD_BOLD_ON)
        writeLine(formatTwoColumnLine("ARTICULO", "MONTO (C$)", cols))
        out.write(CMD_BOLD_OFF)
        writeLine(thin)

        out.write(CMD_FONT_A)
        out.write(CMD_BOLD_ON)
        out.write(itemSizeCmd)
        val item1Name = if (itemCols >= 24) "1x Cafe Negro" else "1x Cafe"
        val item2Name = if (itemCols >= 24) "2x Pan Dulce" else "2x Pan"
        writeLine(formatTwoColumnLine(item1Name, "C$ 85.00", itemCols))
        writeLine(formatTwoColumnLine(item2Name, "C$ 65.00", itemCols))
        out.write(CMD_CHAR_SIZE_NORMAL)
        out.write(CMD_BOLD_OFF)
        out.write(baseFontSelect)

        writeLine(sep)
        out.write(CMD_FONT_A)
        out.write(CMD_BOLD_ON)
        out.write(CMD_CHAR_SIZE_DOUBLE_WH)
        writeLine(formatTwoColumnLine("TOTAL", "C$ 150", totalDoubleCols))
        out.write(CMD_CHAR_SIZE_NORMAL)
        out.write(CMD_BOLD_OFF)
        out.write(baseFontSelect)

        out.write(CMD_ALIGN_CENTER)
        writeLine("Pago: Efectivo (Comprobante Demo)".take(cols))
        writeLine("PRUEBA DE IMPRESORA COMPLETADA OK".take(cols))
        if (cfg.printFooter && prefs.receiptFooterText.isNotBlank()) {
            wrapText(prefs.receiptFooterText, cols).forEach { writeLine(it) }
        }
        repeat(postFooterLines) { out.write('\n'.code) }
        if (cfg.autoCut) out.write(CMD_PARTIAL_CUT)
        return out.toByteArray()
    }

    /**
     * Builds an ESC/POS payload for ANY general system report (daily sales, finished draws,
     * cash closing, audit summary) using the device's unified thermal printer config.
     */
    fun buildReportEscPosBytes(
        title: String,
        subtitle: String,
        lines: List<String>,
        footer: String,
        prefs: SystemPreferences
    ): ByteArray {
        val cfg = prefs.printerConfig
        val cols = cfg.paperRollSize.columnsPerLine
        val charset = resolveCharset(cfg.characterEncoding)
        val sep = "=".repeat(cols)
        val thin = "-".repeat(cols)
        val nowStr = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        val out = ByteArrayOutputStream()

        fun writeLine(text: String) {
            out.write(encodeEscPosText(text, cfg.characterEncoding))
            out.write('\n'.code)
        }

        out.write(CMD_INIT)
        out.write(selectCodePageCommand(cfg.characterEncoding))
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        writeLine(prefs.customBrandName.uppercase(Locale.getDefault()).take(cols))
        writeLine(sep)
        wrapText(title.uppercase(Locale.getDefault()), cols).forEach { writeLine(it) }
        out.write(CMD_BOLD_OFF)
        if (subtitle.isNotBlank()) {
            wrapText(subtitle, cols).forEach { writeLine(it) }
        }
        writeLine(nowStr)
        writeLine(thin)
        out.write(CMD_ALIGN_LEFT)
        lines.forEach { raw ->
            if (raw == "---") {
                writeLine(thin)
            } else {
                wrapText(raw, cols).forEach { writeLine(it) }
            }
        }
        writeLine(sep)
        if (footer.isNotBlank()) {
            out.write(CMD_ALIGN_CENTER)
            wrapText(footer, cols).forEach { writeLine(it) }
        }
        repeat(cfg.feedLinesAfterPrint.coerceIn(0, 10)) { out.write('\n'.code) }
        if (cfg.autoCut) out.write(CMD_PARTIAL_CUT)
        return out.toByteArray()
    }
}

object ThermalPrinterManager {

    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private const val TCP_CONNECT_TIMEOUT_MS = 3_200

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private val NON_PRINTER_MAJOR_CLASSES = setOf(
        BluetoothClass.Device.Major.AUDIO_VIDEO, // 0x0400 Headphones, speakers, car audio
        BluetoothClass.Device.Major.PHONE,       // 0x0200 Phones
        BluetoothClass.Device.Major.WEARABLE,    // 0x0700 Smartwatches, bands
        BluetoothClass.Device.Major.HEALTH,      // 0x0900 Health devices
        BluetoothClass.Device.Major.TOY,         // 0x0800 Toys
        BluetoothClass.Device.Major.COMPUTER,    // 0x0100 PCs / Laptops
        BluetoothClass.Device.Major.NETWORKING   // 0x0300 Routers / LAN access points
    )

    private val BT_PRINTER_NAME_KEYWORDS = listOf(
        "print", "impres", "pos-", "pos58", "pos80", "pos_", "pos ",
        "mpt", "mtp-", "mtp2", "mtp3", "rpp", "zj-", "zj58", "zj80",
        "gp-", "gprinter", "xp-", "xprinter", "epson", "tm-", "star ",
        "tsp", "bixolon", "spp-", "rongta", "goojprt", "munbyn", "zebra",
        "brother", "citizen", "sewoo", "hprt", "sunmi", "innerprinter",
        "thermal", "termic", "pt-2", "pt210", "mp58", "mp80",
        "bt-58", "bt-80", "bt58", "bt80", "58mm", "80mm",
        "receipt", "ticket", "niimbot", "phomemo", "escpos", "catprinter", "peripage"
    )

    /**
     * Strictly identifies whether a paired Bluetooth device is a printer.
     * Excludes headphones, speakers, cars, phones, wearables, PCs, and generic accessories.
     */
    fun isBluetoothPrinterDevice(
        deviceName: String?,
        majorDeviceClass: Int?,
        fullDeviceClass: Int?
    ): Boolean {
        val major = majorDeviceClass ?: 0
        val full = fullDeviceClass ?: 0
        if (major in NON_PRINTER_MAJOR_CLASSES) return false

        // Standard Bluetooth SIG Imaging class (0x0600) with Printer minor bit (0x80) or generic imaging printer
        if (major == BluetoothClass.Device.Major.IMAGING) {
            val hasPrinterBit = (full and 0x0080) != 0
            val isPureCameraOrDisplay = !hasPrinterBit && ((full and 0x0030) != 0)
            if (hasPrinterBit || !isPureCameraOrDisplay) return true
        }

        // Many portable ESC/POS thermal printers report UNCATEGORIZED (0x1F00) or MISC (0x0000)
        val cleanName = deviceName?.trim().orEmpty()
        if (cleanName.isBlank()) return false
        return BT_PRINTER_NAME_KEYWORDS.any { keyword ->
            cleanName.contains(keyword, ignoreCase = true)
        }
    }

    @SuppressLint("MissingPermission")
    fun listPairedBluetoothPrinters(context: Context): Result<List<DiscoveredPrinterDevice>> {
        if (!hasBluetoothConnectPermission(context)) {
            return Result.failure(
                SecurityException("Conceda el permiso de Dispositivos Cercanos (Bluetooth) para ver las impresoras vinculadas.")
            )
        }
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = btManager?.adapter
            ?: @Suppress("DEPRECATION") BluetoothAdapter.getDefaultAdapter()

        if (adapter == null) {
            return Result.failure(IllegalStateException("Este dispositivo no cuenta con adaptador Bluetooth."))
        }
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("El Bluetooth está apagado. Enciéndalo para detectar impresoras inalámbricas."))
        }
        val bonded: Set<BluetoothDevice> = runCatching { adapter.bondedDevices }.getOrNull().orEmpty()

        val devices = bonded.mapNotNull { dev ->
            val devName = runCatching { dev.name }.getOrNull().orEmpty()
            val btClass = runCatching { dev.bluetoothClass }.getOrNull()
            val majorClass = btClass?.majorDeviceClass
            val fullClass = btClass?.deviceClass
            if (!isBluetoothPrinterDevice(devName, majorClass, fullClass)) {
                return@mapNotNull null
            }
            DiscoveredPrinterDevice(
                id = "bt_${dev.address}",
                name = devName.ifBlank { "Impresora Bluetooth" },
                connectionType = PrinterConnectionType.BLUETOOTH,
                addressOrHost = dev.address,
                port = 0,
                detail = "Impresora Bluetooth vinculada (${dev.address})"
            )
        }.sortedBy { it.name.lowercase(Locale.getDefault()) }
        return Result.success(devices)
    }

    /**
     * Scans the local Wi-Fi/LAN IPv4 /24 subnet concurrently on the specified TCP printer port
     * (default 9100 for RAW/JetDirect ESC/POS printers) to discover reachable network printers.
     */
    suspend fun scanNetworkPrinters(
        port: Int = 9100
    ): List<DiscoveredPrinterDevice> = withContext(Dispatchers.IO) {
        val safePort = port.coerceIn(1, 65535)
        val localIpv4 = findLocalIpv4Address() ?: return@withContext emptyList()
        val parts = localIpv4.split(".")
        if (parts.size != 4) return@withContext emptyList()
        val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
        val myOctet = parts[3].toIntOrNull() ?: -1

        val found = mutableListOf<DiscoveredPrinterDevice>()
        val allHosts = (1..254).filter { it != myOctet }
        // Scan in batches of 32 sockets so we stay fast and gentle on network stack
        for (batch in allHosts.chunked(32)) {
            val batchHits = coroutineScope {
                batch.map { hostOctet ->
                    async(Dispatchers.IO) {
                        val ip = "$prefix.$hostOctet"
                        val reachable = runCatching {
                            Socket().use { socket ->
                                socket.connect(InetSocketAddress(ip, safePort), 260)
                                true
                            }
                        }.getOrDefault(false)
                        if (reachable) {
                            DiscoveredPrinterDevice(
                                id = "net_${ip}_$safePort",
                                name = "Impresora Red ($ip)",
                                connectionType = PrinterConnectionType.NETWORK_TCP,
                                addressOrHost = ip,
                                port = safePort,
                                detail = "TCP $ip:$safePort • Accesible en red local"
                            )
                        } else null
                    }
                }.awaitAll().filterNotNull()
            }
            found.addAll(batchHits)
        }
        found.sortedBy { it.addressOrHost }
    }

    fun findLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val ip = addr.hostAddress.orEmpty()
                        if (ip.isNotBlank()) return@runCatching ip
                    }
                }
            }
            null
        }.getOrNull()
    }

    suspend fun testConnection(
        context: Context,
        config: ThermalPrinterConfig
    ): PrintExecutionResult = withContext(Dispatchers.IO) {
        when (config.connectionType) {
            PrinterConnectionType.NONE -> PrintExecutionResult.Failure(
                reason = "No hay ninguna impresora configurada en el dispositivo.",
                isUnconfigured = true
            )
            PrinterConnectionType.SYSTEM_PRINT -> {
                val pm = context.getSystemService(Context.PRINT_SERVICE)
                if (pm != null) {
                    PrintExecutionResult.Success("Servicio de Impresión del dispositivo Android disponible (${config.paperRollSize.widthMm}mm).")
                } else {
                    PrintExecutionResult.Failure("El servicio de impresión de Android no está disponible en este dispositivo.")
                }
            }
            PrinterConnectionType.NETWORK_TCP -> {
                if (config.networkHost.isBlank()) {
                    return@withContext PrintExecutionResult.Failure(
                        reason = "Ingrese la dirección IP de la impresora de red.",
                        isUnconfigured = true
                    )
                }
                runCatching {
                    Socket().use { socket ->
                        socket.connect(InetSocketAddress(config.networkHost.trim(), config.networkPort), TCP_CONNECT_TIMEOUT_MS)
                    }
                    PrintExecutionResult.Success("Conexión exitosa con impresora en red ${config.networkHost}:${config.networkPort}.")
                }.getOrElse { err ->
                    PrintExecutionResult.Failure(
                        reason = "Impresora de red (${config.networkHost}:${config.networkPort}) apagada o inaccesible: ${err.localizedMessage ?: "sin respuesta"}."
                    )
                }
            }
            PrinterConnectionType.BLUETOOTH -> {
                if (config.bluetoothAddress.isBlank()) {
                    return@withContext PrintExecutionResult.Failure(
                        reason = "Seleccione una impresora Bluetooth vinculada.",
                        isUnconfigured = true
                    )
                }
                sendBytesOverBluetooth(context, config.bluetoothAddress, byteArrayOf(0x1B, 0x40))
                    .let { res ->
                        if (res is PrintExecutionResult.Success) {
                            PrintExecutionResult.Success("Impresora Bluetooth '${config.displayName}' conectada y lista.")
                        } else res
                    }
            }
        }
    }

    suspend fun printTicket(
        context: Context,
        receipt: TicketReceiptResult,
        prefs: SystemPreferences,
        isOriginal: Boolean,
        onSystemPrintOutcome: ((Boolean, String?) -> Unit)? = null
    ): PrintExecutionResult {
        val cfg = prefs.printerConfig
        if (!cfg.isConfigured) {
            return PrintExecutionResult.Failure(
                reason = "Impresora no configurada en el dispositivo.",
                isUnconfigured = true
            )
        }
        return when (cfg.connectionType) {
            PrinterConnectionType.NONE -> PrintExecutionResult.Failure(
                reason = "Impresora no configurada en el dispositivo.",
                isUnconfigured = true
            )
            PrinterConnectionType.BLUETOOTH -> withContext(Dispatchers.IO) {
                val payload = buildDirectThermalTicketPayload(context, receipt, prefs, isOriginal)
                sendBytesOverBluetooth(context, cfg.bluetoothAddress, payload)
            }
            PrinterConnectionType.NETWORK_TCP -> withContext(Dispatchers.IO) {
                val payload = buildDirectThermalTicketPayload(context, receipt, prefs, isOriginal)
                sendBytesOverTcp(cfg.networkHost, cfg.networkPort, payload)
            }
            PrinterConnectionType.SYSTEM_PRINT -> withContext(Dispatchers.Main) {
                val printResult = ReceiptImageHelper.printPhysicalTicket(
                    context = context,
                    receipt = receipt,
                    prefs = prefs,
                    isOriginal = isOriginal,
                    onPrintOutcome = onSystemPrintOutcome
                )
                printResult.fold(
                    onSuccess = {
                        PrintExecutionResult.DispatchedToSystemDialog(
                            "Enviado al diálogo de impresión del dispositivo (${cfg.paperRollSize.widthMm}mm • ${cfg.printStyle.shortLabelEs})."
                        )
                    },
                    onFailure = { err ->
                        PrintExecutionResult.Failure(
                            err.message ?: "No se pudo abrir el servicio de impresión del dispositivo."
                        )
                    }
                )
            }
        }
    }

    /**
     * Pure helper that builds one completely independent ESC/POS ticket byte payload per receipt
     * (each with its own header, draw name, selected date, #Fac, sold numbers/IDs, TOTAL, QR,
     * post-footer spacing, and cut command). Never merges multiple draws or dates onto one invoice.
     */
    fun buildIndependentEscPosPayloadsForReceipts(
        receipts: List<TicketReceiptResult>,
        prefs: SystemPreferences,
        isOriginal: Boolean
    ): List<Pair<TicketReceiptResult, ByteArray>> = receipts.map { rec ->
        rec to EscPosFormatter.buildTicketEscPosBytes(rec, prefs, isOriginal)
    }

    /**
     * Prints a batch of independent invoices — strictly 1 separate physical invoice per receipt
     * (e.g., 1 per selected draw and date in QR multi-draw replication) — safely across all
     * printer transports:
     * - BLUETOOTH: single RFCOMM socket session flushing each independent cut invoice sequentially
     *   with a settle pause so consecutive tickets never drop on RFCOMM reconnects.
     * - NETWORK_TCP: sequential independent invoice streaming with automatic reconnect fallback.
     * - SYSTEM_PRINT: sequential chained PrintManager dialogs (`Factura 1/N`, `2/N`, ...) driven by
     *   `onFinish()` so dialogs never collide on screen.
     */
    @SuppressLint("MissingPermission")
    suspend fun printMultipleIndependentTickets(
        context: Context,
        receipts: List<TicketReceiptResult>,
        prefs: SystemPreferences,
        isOriginal: Boolean,
        onTicketPrinted: (TicketReceiptResult) -> Unit = {},
        onTicketFailed: (TicketReceiptResult, String) -> Unit = { _, _ -> },
        onSystemQueueCompleted: ((printedCount: Int, failedCount: Int) -> Unit)? = null
    ): BatchPrintOutcome {
        if (receipts.isEmpty()) {
            return BatchPrintOutcome(emptyList(), emptyMap())
        }
        val cfg = prefs.printerConfig
        if (!cfg.isConfigured || cfg.connectionType == PrinterConnectionType.NONE) {
            val reason = "Impresora no configurada en el dispositivo."
            receipts.forEach { onTicketFailed(it, reason) }
            return BatchPrintOutcome(
                printedFolios = emptyList(),
                failedFolios = receipts.associate { it.folioUuid to reason }
            )
        }

        return when (cfg.connectionType) {
            PrinterConnectionType.NONE -> {
                val reason = "Impresora no configurada en el dispositivo."
                receipts.forEach { onTicketFailed(it, reason) }
                BatchPrintOutcome(emptyList(), receipts.associate { it.folioUuid to reason })
            }

            PrinterConnectionType.BLUETOOTH -> withContext(Dispatchers.IO) {
                val printed = mutableListOf<String>()
                val failed = linkedMapOf<String, String>()
                if (!hasBluetoothConnectPermission(context)) {
                    val reason = "Falta permiso de Bluetooth para conectar con la impresora."
                    receipts.forEach {
                        failed[it.folioUuid] = reason
                        onTicketFailed(it, reason)
                    }
                    return@withContext BatchPrintOutcome(printed, failed)
                }
                val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
                val adapter = btManager?.adapter ?: @Suppress("DEPRECATION") BluetoothAdapter.getDefaultAdapter()
                if (adapter == null) {
                    val reason = "Adaptador Bluetooth no disponible en este dispositivo."
                    receipts.forEach {
                        failed[it.folioUuid] = reason
                        onTicketFailed(it, reason)
                    }
                    return@withContext BatchPrintOutcome(printed, failed)
                }
                if (!adapter.isEnabled) {
                    val reason = "Bluetooth apagado: enciéndalo para imprimir."
                    receipts.forEach {
                        failed[it.folioUuid] = reason
                        onTicketFailed(it, reason)
                    }
                    return@withContext BatchPrintOutcome(printed, failed)
                }

                // Pre-render each independent invoice payload before opening BT link
                val payloads = receipts.map { rec ->
                    rec to buildDirectThermalTicketPayload(context, rec, prefs, isOriginal)
                }
                val mac = cfg.bluetoothAddress.trim()
                val connectErr = runCatching {
                    val device = adapter.getRemoteDevice(mac)
                    val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                    socket.use { sock ->
                        runCatching { adapter.cancelDiscovery() }
                        sock.connect()
                        val out = sock.outputStream
                        payloads.forEachIndexed { idx, (rec, bytes) ->
                            writeEscPosChunked(
                                out = out,
                                bytes = bytes,
                                chunkSize = BT_CHUNK_SIZE_BYTES,
                                delayMsPerChunk = BT_CHUNK_DELAY_MS
                            )
                            printed.add(rec.folioUuid)
                            onTicketPrinted(rec)
                            val settleMs = if (idx < payloads.lastIndex) {
                                (bytes.size / 90L).coerceIn(550L, 1_400L)
                            } else {
                                (bytes.size / 90L).coerceIn(500L, 1_500L)
                            }
                            delay(settleMs)
                        }
                    }
                }.exceptionOrNull()

                if (connectErr != null) {
                    val reason = "Impresora Bluetooth apagada o inaccesible ($mac): ${connectErr.localizedMessage ?: "sin conexión"}."
                    val printedSet = printed.toSet()
                    receipts.filter { it.folioUuid !in printedSet }.forEach { rec ->
                        failed[rec.folioUuid] = reason
                        onTicketFailed(rec, reason)
                    }
                }
                BatchPrintOutcome(printed, failed)
            }

            PrinterConnectionType.NETWORK_TCP -> withContext(Dispatchers.IO) {
                val printed = mutableListOf<String>()
                val failed = linkedMapOf<String, String>()
                val cleanHost = cfg.networkHost.trim()
                if (cleanHost.isBlank()) {
                    val reason = "Dirección IP de impresora de red vacía."
                    receipts.forEach {
                        failed[it.folioUuid] = reason
                        onTicketFailed(it, reason)
                    }
                    return@withContext BatchPrintOutcome(printed, failed)
                }
                val safePort = cfg.networkPort.coerceIn(1, 65535)
                val payloads = receipts.map { rec ->
                    rec to buildDirectThermalTicketPayload(context, rec, prefs, isOriginal)
                }
                var abortReason: String? = null
                for ((idx, pair) in payloads.withIndex()) {
                    val (rec, bytes) = pair
                    if (abortReason != null) {
                        failed[rec.folioUuid] = abortReason
                        onTicketFailed(rec, abortReason)
                        continue
                    }
                    when (val res = sendBytesOverTcp(cleanHost, safePort, bytes)) {
                        is PrintExecutionResult.Success -> {
                            printed.add(rec.folioUuid)
                            onTicketPrinted(rec)
                            if (idx < payloads.lastIndex) {
                                delay(300L)
                            }
                        }
                        is PrintExecutionResult.Failure -> {
                            abortReason = res.reason
                            failed[rec.folioUuid] = res.reason
                            onTicketFailed(rec, res.reason)
                        }
                        is PrintExecutionResult.DispatchedToSystemDialog -> Unit
                    }
                }
                BatchPrintOutcome(printed, failed)
            }

            PrinterConnectionType.SYSTEM_PRINT -> withContext(Dispatchers.Main) {
                val total = receipts.size
                val mainHandler = Handler(Looper.getMainLooper())
                var printedCount = 0
                var failedCount = 0

                fun buildJobName(index: Int, rec: TicketReceiptResult): String {
                    val safeDraw = rec.drawName.replace(Regex("[^A-Za-z0-9]+"), "_").trim('_').take(16)
                    val safeDate = rec.drawDateKey.ifBlank {
                        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(rec.timestamp))
                    }
                    return "Factura_${index + 1}de${total}_${safeDraw}_${safeDate}_${rec.folioUuid.take(6).uppercase(Locale.US)}"
                }

                fun dispatchNext(index: Int) {
                    if (index >= total) {
                        onSystemQueueCompleted?.invoke(printedCount, failedCount)
                        return
                    }
                    val rec = receipts[index]
                    val printResult = ReceiptImageHelper.printPhysicalTicket(
                        context = context,
                        receipt = rec,
                        prefs = prefs,
                        isOriginal = isOriginal,
                        customJobName = buildJobName(index, rec),
                        onPrintOutcome = { success, errMsg ->
                            if (success) {
                                printedCount++
                                onTicketPrinted(rec)
                            } else {
                                failedCount++
                                onTicketFailed(rec, errMsg ?: "Impresión cancelada o impresora inaccesible.")
                            }
                            if (index + 1 < total) {
                                mainHandler.postDelayed({ dispatchNext(index + 1) }, 260L)
                            } else {
                                onSystemQueueCompleted?.invoke(printedCount, failedCount)
                            }
                        }
                    )
                    if (printResult.isFailure) {
                        val errMsg = printResult.exceptionOrNull()?.message
                            ?: "No se pudo abrir el servicio de impresión del dispositivo."
                        for (remIdx in index until total) {
                            failedCount++
                            onTicketFailed(receipts[remIdx], errMsg)
                        }
                        onSystemQueueCompleted?.invoke(printedCount, failedCount)
                    }
                }

                dispatchNext(0)
                BatchPrintOutcome(
                    printedFolios = emptyList(),
                    failedFolios = emptyMap(),
                    dispatchedToSystemQueue = true
                )
            }
        }
    }

    private fun buildDirectThermalTicketPayload(
        context: Context,
        receipt: TicketReceiptResult,
        prefs: SystemPreferences,
        isOriginal: Boolean
    ): ByteArray {
        val cfg = prefs.printerConfig
        // Render full TrueType bitmap -> ESC/POS raster so all 5 fonts, configured sizes (10/12/14/16sp),
        // roll width, logo position, and enlarged TOTAL line print faithfully on Bluetooth/TCP printers.
        val rasterBytes = runCatching {
            val rendered = ReceiptImageHelper.renderReceiptBitmapWithQrRegion(
                context = context,
                receipt = receipt,
                prefs = prefs,
                includeSoldNumberIds = true,
                isOriginal = isOriginal,
                includePostFooterSpace = false
            )
            try {
                EscPosFormatter.encodeFullTicketBitmapToEscPosRaster(
                    source = rendered.bitmap,
                    prefs = prefs,
                    qrRectOnSource = rendered.qrRectPx,
                    qrPayload = rendered.qrPayload
                )
            } finally {
                rendered.bitmap.recycle()
            }
        }.getOrNull()
        if (rasterBytes != null && rasterBytes.isNotEmpty()) {
            return rasterBytes
        }
        val logoBmp = if (cfg.printLogoHeader && cfg.logoPosition != BoothLogoPosition.HIDDEN) {
            ReceiptImageHelper.decodeCustomLogoBitmap(context, receipt.boothCustomLogoUri)
        } else null
        return try {
            EscPosFormatter.buildTicketEscPosBytes(receipt, prefs, isOriginal, logoBmp)
        } finally {
            logoBmp?.recycle()
        }
    }

    suspend fun printTestPage(
        context: Context,
        prefs: SystemPreferences,
        raffleName: String,
        boothName: String,
        sellerName: String,
        boothCustomLogoUri: String
    ): PrintExecutionResult {
        val cfg = prefs.printerConfig
        if (!cfg.isConfigured) {
            return PrintExecutionResult.Failure(
                reason = "Seleccione o configure una impresora antes de ejecutar la prueba de impresión.",
                isUnconfigured = true
            )
        }
        return when (cfg.connectionType) {
            PrinterConnectionType.NONE -> PrintExecutionResult.Failure(
                reason = "Sin impresora configurada.",
                isUnconfigured = true
            )
            PrinterConnectionType.BLUETOOTH -> withContext(Dispatchers.IO) {
                val payload = buildDirectThermalTestPayload(
                    context, prefs, raffleName, boothName, sellerName, boothCustomLogoUri
                )
                sendBytesOverBluetooth(context, cfg.bluetoothAddress, payload)
            }
            PrinterConnectionType.NETWORK_TCP -> withContext(Dispatchers.IO) {
                val payload = buildDirectThermalTestPayload(
                    context, prefs, raffleName, boothName, sellerName, boothCustomLogoUri
                )
                sendBytesOverTcp(cfg.networkHost, cfg.networkPort, payload)
            }
            PrinterConnectionType.SYSTEM_PRINT -> withContext(Dispatchers.Main) {
                ReceiptImageHelper.printTestPageViaSystemPrint(
                    context = context,
                    prefs = prefs,
                    raffleName = raffleName,
                    boothName = boothName,
                    sellerName = sellerName,
                    boothCustomLogoUri = boothCustomLogoUri
                ).fold(
                    onSuccess = {
                        PrintExecutionResult.Success(
                            "Prueba de impresión enviada al servicio Android (${cfg.shortSpecSummary})."
                        )
                    },
                    onFailure = { err ->
                        PrintExecutionResult.Failure(err.message ?: "Error en servicio de impresión Android.")
                    }
                )
            }
        }
    }

    private fun buildDirectThermalTestPayload(
        context: Context,
        prefs: SystemPreferences,
        raffleName: String,
        boothName: String,
        sellerName: String,
        boothCustomLogoUri: String
    ): ByteArray {
        val rasterBytes = runCatching {
            val bmp = ReceiptImageHelper.renderNonSystemDemoInvoiceBitmap(
                context = context,
                prefs = prefs,
                includePostFooterSpace = false
            )
            try {
                EscPosFormatter.encodeFullTicketBitmapToEscPosRaster(bmp, prefs)
            } finally {
                bmp.recycle()
            }
        }.getOrNull()
        if (rasterBytes != null && rasterBytes.isNotEmpty()) {
            return rasterBytes
        }
        return EscPosFormatter.buildTestPageEscPosBytes(prefs)
    }

    suspend fun printGeneralReport(
        context: Context,
        title: String,
        subtitle: String,
        lines: List<String>,
        footer: String,
        prefs: SystemPreferences
    ): PrintExecutionResult {
        val cfg = prefs.printerConfig
        if (!cfg.isConfigured) {
            return PrintExecutionResult.Failure(
                reason = "No hay impresora configurada en el dispositivo. Configúrela en el menú Impresora.",
                isUnconfigured = true
            )
        }
        return when (cfg.connectionType) {
            PrinterConnectionType.NONE -> PrintExecutionResult.Failure(
                reason = "Sin impresora configurada.",
                isUnconfigured = true
            )
            PrinterConnectionType.BLUETOOTH -> withContext(Dispatchers.IO) {
                val payload = EscPosFormatter.buildReportEscPosBytes(title, subtitle, lines, footer, prefs)
                sendBytesOverBluetooth(context, cfg.bluetoothAddress, payload)
            }
            PrinterConnectionType.NETWORK_TCP -> withContext(Dispatchers.IO) {
                val payload = EscPosFormatter.buildReportEscPosBytes(title, subtitle, lines, footer, prefs)
                sendBytesOverTcp(cfg.networkHost, cfg.networkPort, payload)
            }
            PrinterConnectionType.SYSTEM_PRINT -> withContext(Dispatchers.Main) {
                ReceiptImageHelper.printGeneralReportViaSystemPrint(
                    context = context,
                    title = title,
                    subtitle = subtitle,
                    lines = lines,
                    footer = footer,
                    prefs = prefs
                ).fold(
                    onSuccess = {
                        PrintExecutionResult.Success("Reporte enviado a la impresora (${cfg.paperRollSize.widthMm}mm).")
                    },
                    onFailure = { err ->
                        PrintExecutionResult.Failure(err.message ?: "No se pudo imprimir el reporte.")
                    }
                )
            }
        }
    }

    internal const val BT_CHUNK_SIZE_BYTES = 256
    internal const val BT_CHUNK_DELAY_MS = 20L
    internal const val TCP_CHUNK_SIZE_BYTES = 1024
    internal const val TCP_CHUNK_DELAY_MS = 10L

    /**
     * Streams ESC/POS bytes in paced chunks so 80mm/112mm raster tickets never overflow thermal
     * printer RX buffers (which causes mid-raster byte loss -> garbled text & half-printed tickets).
     */
    internal fun writeEscPosChunked(
        out: java.io.OutputStream,
        bytes: ByteArray,
        chunkSize: Int,
        delayMsPerChunk: Long
    ) {
        if (bytes.isEmpty()) return
        val safeChunk = chunkSize.coerceAtLeast(128)
        var offset = 0
        while (offset < bytes.size) {
            val len = minOf(safeChunk, bytes.size - offset)
            out.write(bytes, offset, len)
            out.flush()
            offset += len
            if (offset < bytes.size && delayMsPerChunk > 0L) {
                Thread.sleep(delayMsPerChunk)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun sendBytesOverBluetooth(
        context: Context,
        macAddress: String,
        bytes: ByteArray
    ): PrintExecutionResult {
        if (!hasBluetoothConnectPermission(context)) {
            return PrintExecutionResult.Failure("Falta permiso de Bluetooth para conectar con la impresora.")
        }
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = btManager?.adapter ?: @Suppress("DEPRECATION") BluetoothAdapter.getDefaultAdapter()
            ?: return PrintExecutionResult.Failure("Adaptador Bluetooth no disponible en este dispositivo.")
        if (!adapter.isEnabled) {
            return PrintExecutionResult.Failure("Bluetooth apagado: enciéndalo para imprimir.")
        }
        return runCatching {
            val device = adapter.getRemoteDevice(macAddress.trim())
            val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            socket.use { sock ->
                runCatching { adapter.cancelDiscovery() }
                sock.connect()
                val out = sock.outputStream
                writeEscPosChunked(
                    out = out,
                    bytes = bytes,
                    chunkSize = BT_CHUNK_SIZE_BYTES,
                    delayMsPerChunk = BT_CHUNK_DELAY_MS
                )
                // Allow Bluetooth SPP stack & 80mm thermal head to drain buffer before tearing down RFCOMM
                if (bytes.size > 32) {
                    Thread.sleep((bytes.size / 90L).coerceIn(500L, 1_500L))
                }
            }
            PrintExecutionResult.Success("Impreso correctamente por Bluetooth ($macAddress).")
        }.getOrElse { err ->
            PrintExecutionResult.Failure(
                "Impresora Bluetooth apagada o inaccesible ($macAddress): ${err.localizedMessage ?: "sin conexión"}."
            )
        }
    }

    private fun sendBytesOverTcp(
        host: String,
        port: Int,
        bytes: ByteArray
    ): PrintExecutionResult {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) {
            return PrintExecutionResult.Failure("Dirección IP de impresora de red vacía.", isUnconfigured = true)
        }
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanHost, port.coerceIn(1, 65535)), TCP_CONNECT_TIMEOUT_MS)
                socket.tcpNoDelay = true
                socket.soTimeout = 10_000
                val out = socket.getOutputStream()
                writeEscPosChunked(
                    out = out,
                    bytes = bytes,
                    chunkSize = TCP_CHUNK_SIZE_BYTES,
                    delayMsPerChunk = TCP_CHUNK_DELAY_MS
                )
                runCatching { socket.shutdownOutput() }
                if (bytes.size > 32) {
                    Thread.sleep(250L)
                }
            }
            PrintExecutionResult.Success("Impreso correctamente en red ($cleanHost:$port).")
        }.getOrElse { err ->
            PrintExecutionResult.Failure(
                "Impresora de red apagada o inaccesible ($cleanHost:$port): ${err.localizedMessage ?: "sin respuesta"}."
            )
        }
    }

    /**
     * Pure helper that extracts all non-voided ticket folios whose physical ORIGINAL
     * has NOT yet been printed (`originalPrinted == false`), sorted newest first.
     */
    fun buildUnprintedOriginalInvoices(
        tickets: List<TicketSaleEntity>,
        drawsById: Map<String, DrawEntity>,
        boothsById: Map<String, BoothEntity>,
        usersById: Map<String, UserEntity>,
        filterBoothId: String? = null,
        filterSellerId: String? = null
    ): List<UnprintedOriginalInvoice> {
        val scoped = tickets.filter { t ->
            !t.isVoided &&
                !t.isPosDraft &&
                !t.originalPrinted &&
                (filterBoothId.isNullOrBlank() || t.boothId == filterBoothId || t.sellerId == filterSellerId)
        }
        return scoped
            .groupBy { it.ticketFolioUuid }
            .values
            .map { group ->
                val sortedLines = group.sortedBy { it.createdAt }
                val first = sortedLines.first()
                val drawName = drawsById[first.drawId]?.name ?: "Sorteo"
                val boothName = first.boothName.ifBlank { boothsById[first.boothId]?.name ?: "Puesto POS" }
                val sellerName = usersById[first.sellerId]?.fullName ?: "Vendedor"
                val numbersSummary = sortedLines.joinToString(", ") {
                    "#${it.number.padStart(2, '0')} (${first.currencyEnum.symbol}${"%.0f".format(Locale.US, it.amount)})"
                }
                UnprintedOriginalInvoice(
                    folioUuid = first.ticketFolioUuid,
                    shortFolio = first.ticketFolioUuid.take(8).uppercase(Locale.US),
                    drawId = first.drawId,
                    drawName = drawName,
                    boothId = first.boothId,
                    boothName = boothName,
                    sellerId = first.sellerId,
                    sellerName = sellerName,
                    qrCodeHash = first.qrCodeHash,
                    numbersCount = sortedLines.size,
                    numbersSummary = numbersSummary,
                    totalAmount = if (first.isLoyaltyFreeTicket) 0.0 else sortedLines.sumOf { it.amount },
                    currency = first.currencyEnum,
                    paymentMethod = first.paymentEnum,
                    isLoyaltyFreeTicket = first.isLoyaltyFreeTicket,
                    lastPrintError = sortedLines.mapNotNull { it.lastPrintError.takeIf { e -> e.isNotBlank() } }.lastOrNull()
                        ?: "Pendiente de impresión original",
                    printAttemptCount = sortedLines.maxOf { it.printAttemptCount },
                    createdAt = first.createdAt
                )
            }
            .sortedByDescending { it.createdAt }
    }
}
