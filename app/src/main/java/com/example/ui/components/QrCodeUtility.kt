package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import com.example.data.local.ImmutableQrPrintSpec
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.BitMatrix
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

/**
 * Real ISO QR code generation & offline decoding powered by ZXing Core.
 * Supports:
 * 1. Generating real scannable QR Bitmaps for receipts & WhatsApp PNG screenshots.
 * 2. Decoding QR codes directly from CameraX YUV_420_888 luminance frames.
 * 3. Decoding QR codes from gallery/WhatsApp screenshots picked via Android Photo Picker.
 */
object QrCodeUtility {

    private val decodeHints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8"
    )

    /**
     * Encodes the raw 1-cell-per-module ZXing QR BitMatrix with locked quiet zone and optimal
     * error-correction level so every module has exact uniform geometry.
     */
    fun encodeQrBitMatrix(
        content: String,
        quietZoneModules: Int = ImmutableQrPrintSpec.LOCKED_QUIET_ZONE_MODULES,
        errorCorrectionLevel: ErrorCorrectionLevel = if (content.length > 100) {
            ErrorCorrectionLevel.L
        } else {
            ErrorCorrectionLevel.M
        }
    ): BitMatrix? {
        if (content.isBlank()) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to errorCorrectionLevel,
                EncodeHintType.MARGIN to quietZoneModules.coerceIn(2, 4)
            )
            QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
    }

    /**
     * Generates a system-locked, pixel-exact pure black-on-white QR Bitmap for physical ticket
     * printing. Regardless of QR version or payload length (1 number vs 10+ numbers), the printed
     * QR outer square is ALWAYS strictly [targetSizePx] x [targetSizePx] with crisp pure B&W
     * nearest-neighbor module rendering (zero anti-aliasing, zero gray bleed, 100% uniform physical size).
     */
    fun generateImmutablePrintQrBitmap(
        content: String,
        targetSizePx: Int = ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE
    ): Bitmap? {
        if (content.isBlank() || targetSizePx <= 0) return null
        val matrix = encodeQrBitMatrix(
            content = content,
            quietZoneModules = ImmutableQrPrintSpec.LOCKED_QUIET_ZONE_MODULES
        ) ?: return null
        return runCatching {
            val mW = matrix.width.coerceAtLeast(1)
            val mH = matrix.height.coerceAtLeast(1)
            val outSize = targetSizePx.coerceAtLeast(maxOf(mW, mH))
            val pixels = IntArray(outSize * outSize) { AndroidColor.WHITE }
            for (y in 0 until outSize) {
                val my = ((y.toLong() * mH.toLong()) / outSize.toLong()).toInt().coerceIn(0, mH - 1)
                val rowOffset = y * outSize
                for (x in 0 until outSize) {
                    val mx = ((x.toLong() * mW.toLong()) / outSize.toLong()).toInt().coerceIn(0, mW - 1)
                    if (matrix.get(mx, my)) {
                        pixels[rowOffset + x] = AndroidColor.BLACK
                    }
                }
            }
            Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, outSize, 0, 0, outSize, outSize)
            }
        }.getOrNull()
    }

    /**
     * Draws a razor-sharp pure-vector QR code directly onto a Canvas (ideal for Android PdfDocument
     * System Print) with immutable pure black modules on pure white background filling exact [destRect].
     */
    fun drawVectorQrOnCanvas(
        canvas: Canvas,
        content: String,
        destRect: RectF
    ): Boolean {
        val matrix = encodeQrBitMatrix(
            content = content,
            quietZoneModules = ImmutableQrPrintSpec.LOCKED_QUIET_ZONE_MODULES
        ) ?: return false
        val mW = matrix.width.coerceAtLeast(1)
        val mH = matrix.height.coerceAtLeast(1)
        val bgPaint = Paint().apply {
            color = AndroidColor.WHITE
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        val fgPaint = Paint().apply {
            color = AndroidColor.BLACK
            style = Paint.Style.FILL
            isAntiAlias = false
        }
        canvas.drawRect(destRect, bgPaint)
        val cellSize = minOf(destRect.width() / mW.toFloat(), destRect.height() / mH.toFloat())
        val totalW = cellSize * mW
        val totalH = cellSize * mH
        val startX = destRect.left + (destRect.width() - totalW) / 2f
        val startY = destRect.top + (destRect.height() - totalH) / 2f
        for (my in 0 until mH) {
            val top = startY + my * cellSize
            val bottom = top + cellSize
            for (mx in 0 until mW) {
                if (matrix.get(mx, my)) {
                    val left = startX + mx * cellSize
                    canvas.drawRect(left, top, left + cellSize, bottom, fgPaint)
                }
            }
        }
        return true
    }

    fun generateQrBitmap(
        content: String,
        sizePx: Int = 360,
        darkColor: Int = AndroidColor.parseColor("#0D253F"),
        lightColor: Int = AndroidColor.WHITE,
        quietZoneModules: Int = 2,
        errorCorrectionLevel: ErrorCorrectionLevel = if (content.length > 100) {
            ErrorCorrectionLevel.L
        } else {
            ErrorCorrectionLevel.M
        }
    ): Bitmap? {
        if (content.isBlank() || sizePx <= 0) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.CHARACTER_SET to "UTF-8",
                EncodeHintType.ERROR_CORRECTION to errorCorrectionLevel,
                EncodeHintType.MARGIN to quietZoneModules.coerceIn(1, 4)
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val w = matrix.width
            val h = matrix.height
            val pixels = IntArray(w * h)
            for (y in 0 until h) {
                val offset = y * w
                for (x in 0 until w) {
                    pixels[offset + x] = if (matrix.get(x, y)) darkColor else lightColor
                }
            }
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setPixels(pixels, 0, w, 0, 0, w, h)
            }
        }.getOrNull()
    }

    /**
     * Decodes a QR code from the grayscale Y-plane bytes of a CameraX YUV_420_888 frame.
     * Properly handles padded [rowStride] > [width] and [pixelStride] > 1 so Android camera HAL
     * stride padding never skews scanlines, and executes a fast multi-pass decode (center ROI first,
     * then full frame, Hybrid + GlobalHistogram + inverted fallback) for instant consecutive scans.
     */
    fun decodeQrFromYPlane(
        yBytes: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int = width,
        pixelStride: Int = 1,
        reusableReader: MultiFormatReader? = null
    ): String? {
        if (width <= 0 || height <= 0 || yBytes.isEmpty()) return null
        val packedY: ByteArray = if (rowStride == width && pixelStride == 1 && yBytes.size >= width * height) {
            yBytes
        } else {
            val out = ByteArray(width * height)
            val safeRowStride = rowStride.coerceAtLeast(width)
            val safePixelStride = pixelStride.coerceAtLeast(1)
            for (row in 0 until height) {
                val srcRowOffset = row * safeRowStride
                val dstRowOffset = row * width
                if (srcRowOffset >= yBytes.size) break
                if (safePixelStride == 1) {
                    val copyLen = minOf(width, yBytes.size - srcRowOffset)
                    if (copyLen > 0) {
                        System.arraycopy(yBytes, srcRowOffset, out, dstRowOffset, copyLen)
                    }
                } else {
                    for (col in 0 until width) {
                        val srcIdx = srcRowOffset + col * safePixelStride
                        if (srcIdx >= yBytes.size) break
                        out[dstRowOffset + col] = yBytes[srcIdx]
                    }
                }
            }
            out
        }

        val reader = reusableReader ?: MultiFormatReader().apply { setHints(decodeHints) }

        // Pass 1: Center ROI crop (~76% matching viewfinder guide) — fast & avoids surrounding ticket text clutter
        val cropSize = (minOf(width, height) * 0.78f).toInt().coerceIn(64, minOf(width, height))
        val cropLeft = ((width - cropSize) / 2).coerceAtLeast(0)
        val cropTop = ((height - cropSize) / 2).coerceAtLeast(0)
        val centerSource = PlanarYUVLuminanceSource(
            packedY,
            width,
            height,
            cropLeft,
            cropTop,
            cropSize,
            cropSize,
            false
        )
        reader.reset()
        runCatching {
            return reader.decodeWithState(BinaryBitmap(HybridBinarizer(centerSource))).text
        }

        // Pass 2: Full frame with HybridBinarizer — catches off-center or very close QR tickets
        val fullSource = PlanarYUVLuminanceSource(
            packedY,
            width,
            height,
            0,
            0,
            width,
            height,
            false
        )
        reader.reset()
        runCatching {
            return reader.decodeWithState(BinaryBitmap(HybridBinarizer(fullSource))).text
        }

        // Pass 3: Center ROI with GlobalHistogramBinarizer — handles thermal paper glare / uneven light
        reader.reset()
        runCatching {
            return reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(centerSource))).text
        }

        // Pass 4: Full frame with GlobalHistogramBinarizer
        reader.reset()
        runCatching {
            return reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(fullSource))).text
        }

        // Pass 5: Inverted center ROI (handles white-on-dark QR codes displayed on phone screens)
        reader.reset()
        runCatching {
            return reader.decodeWithState(BinaryBitmap(HybridBinarizer(centerSource.invert()))).text
        }

        return null
    }

    /**
     * Decodes a QR code from an Android Bitmap (e.g. picked WhatsApp ticket screenshot).
     */
    fun decodeQrFromBitmap(bitmap: Bitmap): String? {
        val maxDim = 1280
        val scaled = if (bitmap.width > maxDim || bitmap.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }
        return try {
            val w = scaled.width
            val h = scaled.height
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            val source = RGBLuminanceSource(w, h, pixels)
            val reader = MultiFormatReader().apply { setHints(decodeHints) }
            runCatching {
                reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
            }.getOrNull() ?: runCatching {
                reader.reset()
                reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source))).text
            }.getOrNull()
        } finally {
            if (scaled !== bitmap) {
                scaled.recycle()
            }
        }
    }

    /**
     * Loads an image URI from Android Photo Picker and decodes any QR code inside it.
     */
    fun decodeQrFromUri(context: Context, uri: Uri): Result<String> = runCatching {
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream)
        } ?: error("No se pudo abrir la imagen seleccionada.")
        try {
            decodeQrFromBitmap(bitmap)
                ?: error("No se detectó ningún código QR válido en la imagen seleccionada.")
        } finally {
            bitmap.recycle()
        }
    }
}
