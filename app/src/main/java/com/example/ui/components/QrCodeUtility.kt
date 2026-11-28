package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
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
     */
    fun decodeQrFromYPlane(
        yBytes: ByteArray,
        width: Int,
        height: Int
    ): String? {
        if (width <= 0 || height <= 0 || yBytes.size < width * height) return null
        val reader = MultiFormatReader().apply { setHints(decodeHints) }
        val source = PlanarYUVLuminanceSource(
            yBytes,
            width,
            height,
            0,
            0,
            width,
            height,
            false
        )
        runCatching {
            return reader.decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
        }
        reader.reset()
        runCatching {
            return reader.decodeWithState(BinaryBitmap(GlobalHistogramBinarizer(source))).text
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
