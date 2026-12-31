package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.util.Base64
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.BoothReceiptIcon
import com.example.data.local.ImmutableQrPrintSpec
import com.example.data.local.ReceiptPrintFont
import com.example.data.local.SystemPreferences
import com.example.data.repository.TicketNumberIdCodec
import com.example.data.repository.TicketReceiptResult
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

internal data class RenderedReceiptResult(
    val bitmap: Bitmap,
    val qrRectPx: RectF?,
    val qrPayload: String?
)

object ReceiptImageHelper {

    /**
     * Encodes a zero-permission Photo Picker image URI into a compact Base64 data URI
     * (max 256x256 px) so the booth's uploaded logo is stored directly inside the Room database
     * and remains permanently available across restarts, headers, and printed/shared tickets.
     */
    fun persistPickedLogoForDatabase(
        context: Context,
        sourceUri: Uri
    ): Result<String> = runCatching {
        val rawBitmap = context.contentResolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input)
        } ?: error("No se pudo leer la imagen seleccionada del dispositivo.")

        val maxDim = 256
        val scaledBitmap = if (rawBitmap.width > maxDim || rawBitmap.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / rawBitmap.width, maxDim.toFloat() / rawBitmap.height)
            val targetW = (rawBitmap.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (rawBitmap.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true).also {
                if (it !== rawBitmap) rawBitmap.recycle()
            }
        } else {
            rawBitmap
        }

        val pngStream = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.PNG, 90, pngStream)
        val pngBytes = pngStream.toByteArray()

        val (mimeType, finalBytes) = if (pngBytes.size <= 96 * 1024) {
            "image/png" to pngBytes
        } else {
            val jpgStream = ByteArrayOutputStream()
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 85, jpgStream)
            "image/jpeg" to jpgStream.toByteArray()
        }
        scaledBitmap.recycle()

        val encoded = Base64.encodeToString(finalBytes, Base64.NO_WRAP)
        "data:$mimeType;base64,$encoded"
    }

    /**
     * Copies a zero-permission Photo Picker image URI into app-private internal storage
     * (filesDir/booth_logos/) scaled cleanly to <= 512px so the custom logo remains
     * permanently accessible across app restarts without requiring storage permissions.
     */
    fun persistPickedImageToInternalStorage(
        context: Context,
        sourceUri: Uri,
        folderName: String = "booth_logos"
    ): Result<String> = runCatching {
        val rawBitmap = context.contentResolver.openInputStream(sourceUri)?.use { input ->
            BitmapFactory.decodeStream(input)
        } ?: error("No se pudo leer la imagen seleccionada del dispositivo.")

        val maxDim = 512
        val scaledBitmap = if (rawBitmap.width > maxDim || rawBitmap.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / rawBitmap.width, maxDim.toFloat() / rawBitmap.height)
            val targetW = (rawBitmap.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (rawBitmap.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true).also {
                if (it !== rawBitmap) rawBitmap.recycle()
            }
        } else {
            rawBitmap
        }

        val logosDir = File(context.filesDir, folderName).apply { mkdirs() }
        val outFile = File(logosDir, "logo_${UUID.randomUUID().toString().take(12)}.png")
        FileOutputStream(outFile).use { fos ->
            scaledBitmap.compress(Bitmap.CompressFormat.PNG, 92, fos)
        }
        scaledBitmap.recycle()
        Uri.fromFile(outFile).toString()
    }

    fun decodeCustomLogoBitmap(context: Context, uriString: String): Bitmap? {
        val trimmed = uriString.trim()
        if (trimmed.isBlank()) return null
        return runCatching {
            if (trimmed.startsWith("data:image", ignoreCase = true)) {
                val base64Part = trimmed.substringAfter("base64,", "")
                if (base64Part.isBlank()) return@runCatching null
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            } else {
                val uri = Uri.parse(trimmed)
                if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                    BitmapFactory.decodeFile(uri.path)
                } else {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }
            }
        }.getOrNull()
    }

    /**
     * Renders a formatted thermal-style PNG screenshot of the digital ticket receipt,
     * saves it into app cacheDir/receipts/, and launches an ACTION_SEND image/png Intent
     * (prioritizing WhatsApp or Android share sheet) with ZERO storage permissions.
     *
     * Security rule: Digital PNG receipts NEVER display per-number unique IDs as text;
     * those IDs are printed only on the physical ticket and embedded inside the QR matrix.
     */
    fun shareReceiptAsPngScreenshot(
        context: Context,
        receipt: TicketReceiptResult,
        prefs: SystemPreferences
    ): Result<Unit> {
        return runCatching {
            val bitmap = renderReceiptBitmap(
                context = context,
                receipt = receipt,
                prefs = prefs,
                includeSoldNumberIds = false,
                includePostFooterSpace = false
            )
            val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
            val safeFolio = receipt.folioUuid.take(12).replace(Regex("[^A-Za-z0-9_-]"), "")
            val outFile = File(receiptsDir, "boleto_${safeFolio}.png")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
            bitmap.recycle()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Boleto ${prefs.customBrandName} • ${receipt.drawName} • #Fac ${receipt.folioUuid.take(8).uppercase()} • QR ${receipt.qrVerificationCode}"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(
                Intent.createChooser(shareIntent, "Compartir Captura de Boleto (WhatsApp / Telegram)")
            )
        }
    }

    /**
     * Launches Android's native PrintManager to print the PHYSICAL ticket using the device's
     * unified ThermalPrinterConfig (roll size 58/76/80/112mm, 3 print styles, booth logo position,
     * raffle/booth/seller header at start, QR code, and unique verification ID `NUM-XXXX-XXXX`).
     */
    fun printPhysicalTicket(
        context: Context,
        receipt: TicketReceiptResult,
        prefs: SystemPreferences,
        isOriginal: Boolean = receipt.reprintCount == 0,
        onPrintOutcome: ((Boolean, String?) -> Unit)? = null,
        customJobName: String? = null
    ): Result<Unit> {
        return runCatching {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: error("Servicio de impresión no disponible en este dispositivo.")
            val cfg = prefs.printerConfig
            val jobPrefix = if (isOriginal && receipt.reprintCount == 0) "Boleto_Original" else "Boleto_Reimp"
            val jobName = customJobName?.takeIf { it.isNotBlank() }
                ?: "${jobPrefix}_${receipt.folioUuid.take(8).uppercase()}"
            val mediaSize = PrintAttributes.MediaSize(
                "THERMAL_${cfg.paperRollSize.widthMm}MM",
                "Rollo ${cfg.paperRollSize.widthMm}mm",
                (cfg.paperRollSize.widthMm * 39.37f).toInt(), // mils (1/1000 inch)
                8000
            )
            val attrs = PrintAttributes.Builder()
                .setMediaSize(mediaSize)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()

            var printJobRef: android.print.PrintJob? = null
            val adapter = object : PrintDocumentAdapter() {
                private var writeCompleted = false
                private var lastWriteError: String? = null
                private var outcomeDispatched = false

                private fun dispatchOutcomeOnce(success: Boolean, error: String?) {
                    if (outcomeDispatched) return
                    outcomeDispatched = true
                    onPrintOutcome?.invoke(success, error)
                }

                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(cfg.copiesCount.coerceIn(1, 3))
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    val rendered = renderReceiptBitmapWithQrRegion(
                        context = context,
                        receipt = receipt,
                        prefs = prefs,
                        includeSoldNumberIds = true,
                        isOriginal = isOriginal,
                        includePostFooterSpace = true
                    )
                    val bitmap = rendered.bitmap
                    val pdfDoc = PdfDocument()
                    try {
                        val pageWidthPt = cfg.paperRollSize.pdfWidthPoints
                        val scale = pageWidthPt.toFloat() / bitmap.width.coerceAtLeast(1).toFloat()
                        val pageHeightPt = (bitmap.height * scale).toInt().coerceAtLeast(280)
                        val copies = cfg.copiesCount.coerceIn(1, 3)
                        for (copyNum in 1..copies) {
                            val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, copyNum).create()
                            val page = pdfDoc.startPage(pageInfo)
                            val destRect = RectF(0f, 0f, pageWidthPt.toFloat(), pageHeightPt.toFloat())
                            page.canvas.drawBitmap(
                                bitmap,
                                null,
                                destRect,
                                Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                            )
                            val qrRect = rendered.qrRectPx
                            val qrPayload = rendered.qrPayload
                            if (qrRect != null && !qrPayload.isNullOrBlank()) {
                                val clearQrRect = RectF(
                                    (qrRect.left * scale - 1f).coerceAtLeast(0f),
                                    (qrRect.top * scale - 1f).coerceAtLeast(0f),
                                    (qrRect.right * scale + 1f).coerceAtMost(pageWidthPt.toFloat()),
                                    (qrRect.bottom * scale + 1f).coerceAtMost(pageHeightPt.toFloat())
                                )
                                val clearPaint = Paint().apply {
                                    color = AndroidColor.WHITE
                                    style = Paint.Style.FILL
                                    isAntiAlias = false
                                }
                                page.canvas.drawRect(clearQrRect, clearPaint)

                                val uniformPdfQrSize = ImmutableQrPrintSpec.LOCKED_PDF_QR_SIZE_PT
                                    .coerceAtMost((pageWidthPt - 12).toFloat().coerceAtLeast(48f))
                                val pdfLeft = ((pageWidthPt.toFloat() - uniformPdfQrSize) / 2f).coerceAtLeast(0f)
                                val pdfCenterY = qrRect.centerY() * scale
                                val pdfTop = (pdfCenterY - uniformPdfQrSize / 2f)
                                    .coerceIn(0f, (pageHeightPt.toFloat() - uniformPdfQrSize).coerceAtLeast(0f))
                                val pdfQrRect = RectF(
                                    pdfLeft,
                                    pdfTop,
                                    pdfLeft + uniformPdfQrSize,
                                    pdfTop + uniformPdfQrSize
                                )
                                QrCodeUtility.drawVectorQrOnCanvas(page.canvas, qrPayload, pdfQrRect)
                            }
                            pdfDoc.finishPage(page)
                        }

                        if (cancellationSignal?.isCanceled == true) {
                            writeCompleted = false
                            lastWriteError = "Impresión cancelada en el diálogo del dispositivo."
                            callback.onWriteCancelled()
                            return
                        }
                        FileOutputStream(destination.fileDescriptor).use { out ->
                            pdfDoc.writeTo(out)
                        }
                        writeCompleted = true
                        lastWriteError = null
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        val errMsg = e.message ?: "Error al generar boleto físico."
                        writeCompleted = false
                        lastWriteError = errMsg
                        callback.onWriteFailed(errMsg)
                    } finally {
                        pdfDoc.close()
                        bitmap.recycle()
                    }
                }

                override fun onFinish() {
                    super.onFinish()
                    val jobCancelledOrFailed = runCatching {
                        printJobRef?.isCancelled == true || printJobRef?.isFailed == true
                    }.getOrDefault(false)
                    if (writeCompleted && !jobCancelledOrFailed) {
                        dispatchOutcomeOnce(true, null)
                    } else {
                        dispatchOutcomeOnce(
                            false,
                            lastWriteError ?: "Impresión cancelada o impresora del dispositivo no seleccionada."
                        )
                    }
                }
            }
            printJobRef = printManager.print(jobName, adapter, attrs)
        }
    }

    /**
     * Renders a generic, non-system retail demo invoice for "Probar Impresora".
     * Deliberately excludes raffle names, booth names, lottery numbers, winning IDs, and system QR codes
     * while faithfully exercising the configured font family, sizes, roll width, density, enlarged TOTAL,
     * optional footer, and post-footer blank spacing lines.
     */
    fun renderNonSystemDemoInvoiceBitmap(
        context: Context,
        prefs: SystemPreferences,
        includePostFooterSpace: Boolean = true
    ): Bitmap {
        val cfg = prefs.printerConfig
        val style = cfg.printStyle
        val width = cfg.paperRollSize.bitmapWidthPx.coerceAtLeast(540)
        val pad = (width * 0.05f).coerceIn(24f, 44f)
        val contentMaxW = (width - pad * 2f).coerceAtLeast(240f)
        val isCompact = style == com.example.data.local.ThermalTicketPrintStyle.COMPACT_EXPRESS
        val isExecutive = style == com.example.data.local.ThermalTicketPrintStyle.EXECUTIVE_FRAMED

        val refPxPerDot = com.example.data.local.ThermalRollSize.MM_58.bitmapWidthPx.toFloat() /
            com.example.data.local.ThermalRollSize.MM_58.thermalHeadDotsWidth.toFloat()
        val rollPxPerDot = width.toFloat() / cfg.paperRollSize.thermalHeadDotsWidth.coerceAtLeast(384).toFloat()
        val widthScaleFactor = (rollPxPerDot / refPxPerDot).coerceIn(0.92f, 1.15f)
        val densityBoost = if (cfg.printDensity == com.example.data.local.PrinterDensity.DARK) 1.05f else 1f
        val baseSize = (prefs.receiptFontSizeSp.coerceIn(10, 24) * 2.55f * widthScaleFactor * densityBoost).coerceIn(26f, 68f)
        val itemSize = (cfg.soldItemFontSizeSp.coerceIn(12, 28) * 2.85f * widthScaleFactor * densityBoost).coerceIn(34f, 84f)
        val totalLineSize = maxOf(baseSize * 1.45f, itemSize * 1.18f).coerceIn(42f, 96f)
        val rowStep = (baseSize * 1.32f).coerceAtLeast(32f)
        val postFooterPx = if (includePostFooterSpace) (cfg.feedLinesAfterPrint.coerceIn(0, 10) * rowStep).toInt() else 0

        val maxBufferHeight = (3600 + postFooterPx).coerceAtLeast(2400)
        val rawBmp = Bitmap.createBitmap(width, maxBufferHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(rawBmp)
        canvas.drawColor(AndroidColor.WHITE)

        val typeface = resolveAndroidTypeface(context, prefs.receiptFontFamily)
        val darkInk = AndroidColor.parseColor("#0D253F")
        val accentInk = if (isExecutive) AndroidColor.parseColor("#8A5A00") else AndroidColor.parseColor("#0F6B7A")

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = baseSize + (if (isCompact) 4f else 10f)
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentInk
            textSize = baseSize
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#111827")
            textSize = if (isCompact) (baseSize - 2f).coerceAtLeast(22f) else baseSize
            this.typeface = if (cfg.printDensity == com.example.data.local.PrinterDensity.DARK) {
                Typeface.create(typeface, Typeface.BOLD)
            } else typeface
            textAlign = Paint.Align.LEFT
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = baseSize + 2f
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#0B1220")
            textSize = itemSize
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = totalLineSize
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#374151")
            textSize = (baseSize - 2f).coerceAtLeast(22f)
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        val linePaint = Paint().apply {
            color = if (isExecutive) darkInk else AndroidColor.parseColor("#94A3B8")
            strokeWidth = if (isExecutive) 3.5f else 2.5f
        }

        val fontMeta = ReceiptPrintFont.fromKey(prefs.receiptFontFamily)
        val nowStr = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        var y = 6f

        if (isExecutive) {
            canvas.drawLine(pad, y, width - pad, y, linePaint)
            y += 6f
            canvas.drawLine(pad, y, width - pad, y, linePaint)
            y += 8f
        }
        y += (-headerPaint.ascent()).coerceAtLeast(headerPaint.textSize * 0.72f)

        y = drawWrappedCenterLines(canvas, "COMERCIO DEMO - PRUEBA", width / 2f, y, contentMaxW, headerPaint, headerPaint.textSize * 1.22f)
        y = drawWrappedCenterLines(canvas, "FACTURA DE PRUEBA (SIN VALIDEZ)", width / 2f, y, contentMaxW, titlePaint, rowStep)
        y = drawWrappedCenterLines(canvas, "NO PERTENECE AL SISTEMA DE RIFAS", width / 2f, y, contentMaxW, mutedPaint, rowStep)

        y += 8f
        canvas.drawLine(pad, y, width - pad, y, linePaint)
        y += rowStep

        y = drawWrappedLeftLines(canvas, "Doc: DEMO-0001  •  $nowStr", pad, y, contentMaxW, bodyPaint, rowStep)
        y = drawWrappedLeftLines(canvas, "Cliente: Prueba de Impresora", pad, y, contentMaxW, bodyPaint, rowStep)
        y = drawWrappedLeftLines(
            canvas,
            "Rollo ${cfg.paperRollSize.widthMm}mm • ${fontMeta.shortLabelEs} ${prefs.receiptFontSizeSp}sp • Item ${cfg.soldItemFontSizeSp}sp",
            pad,
            y,
            contentMaxW,
            bodyPaint,
            rowStep
        )
        y = drawWrappedLeftLines(
            canvas,
            "Espacio post-pie: ${cfg.feedLinesAfterPrint.coerceIn(0, 10)} línea(s) • ${if (cfg.autoCut) "Corte Auto" else "Corte Manual"}",
            pad,
            y,
            contentMaxW,
            bodyPaint,
            rowStep
        )

        y += 8f
        canvas.drawLine(pad, y, width - pad, y, linePaint)
        y += rowStep

        canvas.drawText("ARTÍCULO", pad, y, boldPaint)
        boldPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("MONTO (C$)", width - pad, y, boldPaint)
        boldPaint.textAlign = Paint.Align.LEFT
        y += 14f
        canvas.drawLine(pad, y, width - pad, y, linePaint)
        y += itemSize * 1.15f

        val demoItems = listOf(
            "1x Cafe Americano" to "C$ 85.00",
            "2x Pan Artesanal" to "C$ 65.00"
        )
        demoItems.forEach { (desc, amt) ->
            drawFittedTwoColumnLine(canvas, desc, amt, pad, width - pad, y, itemPaint, baseSize)
            y += itemSize * 1.28f
        }

        canvas.drawLine(pad, y, width - pad, y, linePaint)
        if (isExecutive) {
            y += 7f
            canvas.drawLine(pad, y, width - pad, y, linePaint)
        }
        y += totalLineSize * 1.15f

        drawFittedTwoColumnLine(canvas, "TOTAL", "C$ 150", pad, width - pad, y, totalPaint, baseSize + 6f)
        y += rowStep * 1.1f
        y = drawWrappedCenterLines(canvas, "Pago: Efectivo (Comprobante Demo)", width / 2f, y, contentMaxW, mutedPaint, rowStep)
        y = drawWrappedCenterLines(canvas, "PRUEBA DE IMPRESORA COMPLETADA OK", width / 2f, y, contentMaxW, titlePaint, rowStep)

        if (cfg.printFooter && prefs.receiptFooterText.isNotBlank()) {
            y += 6f
            y = drawWrappedCenterLines(canvas, prefs.receiptFooterText.trim(), width / 2f, y, contentMaxW, mutedPaint, rowStep)
        }

        val finalHeight = (y + 34f + postFooterPx).toInt().coerceIn(320, maxBufferHeight)
        return cropBitmapToHeight(rawBmp, width, finalHeight)
    }

    fun renderTestPageBitmap(
        context: Context,
        prefs: SystemPreferences,
        raffleName: String = "",
        boothName: String = "",
        sellerName: String = "",
        boothCustomLogoUri: String = "",
        includePostFooterSpace: Boolean = false
    ): Bitmap {
        return renderNonSystemDemoInvoiceBitmap(
            context = context,
            prefs = prefs,
            includePostFooterSpace = includePostFooterSpace
        )
    }

    /**
     * Launches Android PrintManager to print the non-system demo test invoice honoring the active
     * ThermalPrinterConfig (roll size, font, font sizes, enlarged TOTAL, footer, and post-footer spacing).
     */
    fun printTestPageViaSystemPrint(
        context: Context,
        prefs: SystemPreferences,
        raffleName: String = "",
        boothName: String = "",
        sellerName: String = "",
        boothCustomLogoUri: String = ""
    ): Result<Unit> {
        return runCatching {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: error("Servicio de impresión no disponible en este dispositivo.")
            val cfg = prefs.printerConfig
            val jobName = "Factura_Prueba_Demo_${cfg.paperRollSize.widthMm}mm"
            val mediaSize = PrintAttributes.MediaSize(
                "THERMAL_DEMO_${cfg.paperRollSize.widthMm}MM",
                "Rollo ${cfg.paperRollSize.widthMm}mm",
                (cfg.paperRollSize.widthMm * 39.37f).toInt(),
                8000
            )
            val attrs = PrintAttributes.Builder()
                .setMediaSize(mediaSize)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()

            val adapter = object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    val bmp = renderNonSystemDemoInvoiceBitmap(
                        context = context,
                        prefs = prefs,
                        includePostFooterSpace = true
                    )
                    val pdfDoc = PdfDocument()
                    try {
                        val pageWidthPt = cfg.paperRollSize.pdfWidthPoints
                        val scale = pageWidthPt.toFloat() / bmp.width.coerceAtLeast(1).toFloat()
                        val pageHeightPt = (bmp.height * scale).toInt().coerceAtLeast(280)
                        val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, 1).create()
                        val page = pdfDoc.startPage(pageInfo)
                        page.canvas.drawBitmap(
                            bmp,
                            null,
                            RectF(0f, 0f, pageWidthPt.toFloat(), pageHeightPt.toFloat()),
                            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                        )
                        pdfDoc.finishPage(page)
                        if (cancellationSignal?.isCanceled == true) {
                            callback.onWriteCancelled()
                            return
                        }
                        FileOutputStream(destination.fileDescriptor).use { pdfDoc.writeTo(it) }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback.onWriteFailed(e.message ?: "Error al generar factura de prueba.")
                    } finally {
                        pdfDoc.close()
                        bmp.recycle()
                    }
                }
            }
            printManager.print(jobName, adapter, attrs)
        }
    }

    /**
     * Launches Android PrintManager to print any general system report (sales, finished draws,
     * cash handover, audit summary) formatted to the configured thermal roll width.
     */
    fun printGeneralReportViaSystemPrint(
        context: Context,
        title: String,
        subtitle: String,
        lines: List<String>,
        footer: String,
        prefs: SystemPreferences
    ): Result<Unit> {
        return runCatching {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: error("Servicio de impresión no disponible en este dispositivo.")
            val cfg = prefs.printerConfig
            val jobName = "Reporte_${title.take(18).replace(Regex("[^A-Za-z0-9_]"), "_")}"
            val mediaSize = PrintAttributes.MediaSize(
                "THERMAL_REP_${cfg.paperRollSize.widthMm}MM",
                "Rollo ${cfg.paperRollSize.widthMm}mm",
                (cfg.paperRollSize.widthMm * 39.37f).toInt(),
                10000
            )
            val attrs = PrintAttributes.Builder()
                .setMediaSize(mediaSize)
                .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                .build()

            val adapter = object : PrintDocumentAdapter() {
                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(1)
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    val bmp = renderGeneralReportBitmap(context, title, subtitle, lines, footer, prefs)
                    val pdfDoc = PdfDocument()
                    try {
                        val pageWidthPt = cfg.paperRollSize.pdfWidthPoints
                        val scale = pageWidthPt.toFloat() / bmp.width.coerceAtLeast(1).toFloat()
                        val pageHeightPt = (bmp.height * scale).toInt().coerceAtLeast(280)
                        val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, 1).create()
                        val page = pdfDoc.startPage(pageInfo)
                        page.canvas.drawBitmap(
                            bmp,
                            null,
                            RectF(0f, 0f, pageWidthPt.toFloat(), pageHeightPt.toFloat()),
                            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                        )
                        pdfDoc.finishPage(page)
                        if (cancellationSignal?.isCanceled == true) {
                            callback.onWriteCancelled()
                            return
                        }
                        FileOutputStream(destination.fileDescriptor).use { pdfDoc.writeTo(it) }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback.onWriteFailed(e.message ?: "Error al generar reporte para impresión.")
                    } finally {
                        pdfDoc.close()
                        bmp.recycle()
                    }
                }
            }
            printManager.print(jobName, adapter, attrs)
        }
    }

    /**
     * Generates a clean, signable PDF document of any system report (such as Liquidation Received Receipt)
     * in app cacheDir/receipts/ and launches an Android Share intent (PDF) with zero storage permissions.
     */
    fun shareGeneralReportAsPdf(
        context: Context,
        title: String,
        subtitle: String,
        lines: List<String>,
        footer: String,
        prefs: SystemPreferences,
        filePrefix: String = "reporte_liquidacion"
    ): Result<Unit> {
        return runCatching {
            val bmp = renderGeneralReportBitmap(context, title, subtitle, lines, footer, prefs)
            val pdfDoc = PdfDocument()
            try {
                // Standard Letter width (612pt) scaled proportionally for crisp printable receipt PDF
                val pageWidthPt = 595
                val marginPt = 36f
                val drawWidth = pageWidthPt - marginPt * 2f
                val scale = drawWidth / bmp.width.coerceAtLeast(1).toFloat()
                val drawHeight = bmp.height * scale
                val pageHeightPt = (drawHeight + marginPt * 2f).toInt().coerceAtLeast(420)
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, 1).create()
                val page = pdfDoc.startPage(pageInfo)
                page.canvas.drawColor(android.graphics.Color.WHITE)
                page.canvas.drawBitmap(
                    bmp,
                    null,
                    RectF(marginPt, marginPt, marginPt + drawWidth, marginPt + drawHeight),
                    Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
                )
                pdfDoc.finishPage(page)

                val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
                val safeName = filePrefix.replace(Regex("[^A-Za-z0-9_-]"), "_").take(32)
                val outFile = File(receiptsDir, "${safeName}_${System.currentTimeMillis() % 100000}.pdf")
                FileOutputStream(outFile).use { fos -> pdfDoc.writeTo(fos) }

                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "$title - $subtitle")
                    putExtra(Intent.EXTRA_TEXT, "$title\n$subtitle")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(
                    Intent.createChooser(shareIntent, "Compartir / Guardar Reporte PDF de Liquidación")
                )
            } finally {
                pdfDoc.close()
                bmp.recycle()
            }
        }
    }

    /**
     * Plain-text thermal representation for physical ESC/POS printers, including Raffle Name,
     * Booth Name, and Seller at the top plus each sold number's unique verification ID (`ID Nº: NUM-XXXX-XXXX`).
     */
    fun buildPhysicalThermalPlainText(
        receipt: TicketReceiptResult,
        prefs: SystemPreferences,
        isOriginal: Boolean = receipt.reprintCount == 0
    ): String {
        val isReprintTicket = !isOriginal || receipt.reprintCount > 0
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(receipt.timestamp))
        val shouldPrintRaffleName = receipt.printRaffleNameEnabled
        val raffle = if (shouldPrintRaffleName) receipt.raffleName.ifBlank { prefs.customBrandName } else ""
        return buildString {
            if (shouldPrintRaffleName && raffle.isNotBlank()) {
                appendLine("RIFA: ${raffle.uppercase()}")
            }
            appendLine("PUESTO: ${receipt.boothName}")
            appendLine("VENDEDOR: ${receipt.sellerName}")
            appendLine(prefs.receiptHeaderText)
            if (isReprintTicket) {
                appendLine("** REIMPRESO #${receipt.reprintCount.coerceAtLeast(1)} • SIN QR NI ID **")
            }
            appendLine("Sorteo: ${receipt.drawName}")
            appendLine("Fecha: $dateStr")
            appendLine("#Fac: ${receipt.folioUuid.take(12).uppercase()}")
            appendLine("--------------------------------")
            receipt.items.forEachIndexed { idx, item ->
                val saleId = receipt.ticketIds.getOrNull(idx).orEmpty()
                appendLine("Nº ${item.number.padStart(2, '0')}   ${com.example.data.repository.formatNetCurrency(receipt.currency.symbol, item.amount)}")
                if (!isReprintTicket && saleId.isNotBlank()) {
                    appendLine("  ID Nº: ${TicketNumberIdCodec.formatSoldNumberUniqueId(saleId)}")
                }
            }
            appendLine("--------------------------------")
            val totalLabel = if (receipt.isLoyaltyFreeTicket) "CANJE PUNTOS (C$ 0)" else com.example.data.repository.formatNetCurrency(receipt.currency.symbol, receipt.totalAmount)
            appendLine("TOTAL: $totalLabel")
            if (!isReprintTicket) {
                appendLine("QR: ${receipt.qrVerificationCode}")
            }
            if (prefs.printerConfig.printFooter && prefs.receiptFooterText.isNotBlank()) {
                appendLine(prefs.receiptFooterText)
            }
        }
    }

    private fun resolveAndroidTypeface(context: Context, fontKey: String?): Typeface {
        val font = ReceiptPrintFont.fromKey(fontKey)
        val resId = when (font) {
            ReceiptPrintFont.MONO -> R.font.jetbrains_mono
            ReceiptPrintFont.SANS -> R.font.plus_jakarta_sans
            ReceiptPrintFont.SERIF -> R.font.merriweather
            ReceiptPrintFont.GROTESK -> R.font.space_grotesk
            ReceiptPrintFont.CONDENSED -> R.font.oswald
        }
        return runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull()
            ?: when (font) {
                ReceiptPrintFont.SERIF -> Typeface.SERIF
                ReceiptPrintFont.SANS, ReceiptPrintFont.GROTESK, ReceiptPrintFont.CONDENSED -> Typeface.SANS_SERIF
                ReceiptPrintFont.MONO -> Typeface.MONOSPACE
            }
    }

    /**
     * Dedicated, system-locked monospace typeface exclusively for the printed QR verification block.
     * Deliberately ignores user font family, size, print style, and density settings.
     */
    private fun resolveLockedQrTypeface(context: Context): Typeface {
        val base = runCatching { ResourcesCompat.getFont(context, R.font.jetbrains_mono) }.getOrNull()
            ?: Typeface.MONOSPACE
        return Typeface.create(base, Typeface.BOLD)
    }

    private fun wrapPaintText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        val safeMax = maxWidth.coerceAtLeast(120f)
        if (paint.measureText(clean) <= safeMax) return listOf(clean)

        val lines = mutableListOf<String>()
        val words = clean.split(Regex("\\s+"))
        var current = ""
        for (word in words) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (paint.measureText(candidate) <= safeMax) {
                current = candidate
            } else {
                if (current.isNotEmpty()) {
                    lines.add(current)
                    current = ""
                }
                if (paint.measureText(word) <= safeMax) {
                    current = word
                } else {
                    var part = word
                    while (part.isNotEmpty()) {
                        val count = paint.breakText(part, true, safeMax, null).coerceAtLeast(1)
                        lines.add(part.substring(0, count))
                        part = part.substring(count)
                    }
                }
            }
        }
        if (current.isNotEmpty()) lines.add(current)
        return lines
    }

    private fun drawWrappedCenterLines(
        canvas: Canvas,
        text: String,
        centerX: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        stepY: Float
    ): Float {
        val prevAlign = paint.textAlign
        paint.textAlign = Paint.Align.CENTER
        var y = startY
        val lines = wrapPaintText(text, paint, maxWidth)
        lines.forEach { line ->
            canvas.drawText(line, centerX, y, paint)
            y += stepY
        }
        paint.textAlign = prevAlign
        return y
    }

    private fun drawWrappedLeftLines(
        canvas: Canvas,
        text: String,
        leftX: Float,
        startY: Float,
        maxWidth: Float,
        paint: Paint,
        stepY: Float
    ): Float {
        val prevAlign = paint.textAlign
        paint.textAlign = Paint.Align.LEFT
        var y = startY
        val lines = wrapPaintText(text, paint, maxWidth)
        lines.forEach { line ->
            canvas.drawText(line, leftX, y, paint)
            y += stepY
        }
        paint.textAlign = prevAlign
        return y
    }

    private fun drawFittedTwoColumnLine(
        canvas: Canvas,
        leftText: String,
        rightText: String,
        leftX: Float,
        rightX: Float,
        y: Float,
        paint: Paint,
        minTextSize: Float
    ) {
        val originalSize = paint.textSize
        val originalAlign = paint.textAlign
        val maxW = (rightX - leftX).coerceAtLeast(120f)
        val combinedW = paint.measureText(leftText) + paint.measureText(rightText) + 18f
        if (combinedW > maxW && combinedW > 0f) {
            paint.textSize = (originalSize * (maxW / combinedW)).coerceAtLeast(minTextSize)
        }
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(leftText, leftX, y, paint)
        paint.textAlign = Paint.Align.RIGHT
        canvas.drawText(rightText, rightX, y, paint)
        paint.textSize = originalSize
        paint.textAlign = originalAlign
    }

    private fun cropBitmapToHeight(rawBmp: Bitmap, width: Int, targetHeight: Int): Bitmap {
        val clampedH = targetHeight.coerceIn(220, rawBmp.height)
        if (clampedH >= rawBmp.height) return rawBmp
        val cropped = Bitmap.createBitmap(rawBmp, 0, 0, width, clampedH)
        rawBmp.recycle()
        return cropped
    }

    private fun renderGeneralReportBitmap(
        context: Context,
        title: String,
        subtitle: String,
        lines: List<String>,
        footer: String,
        prefs: SystemPreferences
    ): Bitmap {
        val cfg = prefs.printerConfig
        val width = cfg.paperRollSize.bitmapWidthPx.coerceAtLeast(540)
        val pad = (width * 0.05f).coerceIn(24f, 44f)
        val contentMaxW = (width - pad * 2f).coerceAtLeast(240f)
        val widthScaleFactor = (width / 540f).coerceIn(1.0f, 1.75f)
        val baseSize = (prefs.receiptFontSizeSp.coerceIn(10, 24) * 2.4f * widthScaleFactor).coerceIn(24f, 62f)
        val rowStep = (baseSize * 1.32f).coerceAtLeast(30f)
        val postFooterPx = (cfg.feedLinesAfterPrint.coerceIn(0, 10) * rowStep).toInt()
        val maxBufferHeight = (900 + lines.size * (rowStep.toInt() * 3) + postFooterPx).coerceAtLeast(1200)
        val rawBmp = Bitmap.createBitmap(width, maxBufferHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(rawBmp)
        canvas.drawColor(AndroidColor.WHITE)

        val typeface = resolveAndroidTypeface(context, prefs.receiptFontFamily)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#0D253F")
            textSize = baseSize + 8f
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#0F6B7A")
            textSize = baseSize
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#111827")
            textSize = baseSize
            this.typeface = typeface
        }
        val metaPaint = Paint(bodyPaint).apply {
            textAlign = Paint.Align.CENTER
            textSize = (baseSize - 3f).coerceAtLeast(20f)
        }
        val linePaint = Paint().apply {
            color = AndroidColor.parseColor("#94A3B8")
            strokeWidth = 2.5f
        }
        var y = 6f + (-titlePaint.ascent()).coerceAtLeast(titlePaint.textSize * 0.72f)
        y = drawWrappedCenterLines(canvas, prefs.customBrandName.uppercase(), width / 2f, y, contentMaxW, titlePaint, titlePaint.textSize * 1.25f)
        y = drawWrappedCenterLines(canvas, title.uppercase(), width / 2f, y, contentMaxW, subPaint, rowStep)
        if (subtitle.isNotBlank()) {
            y = drawWrappedCenterLines(canvas, subtitle, width / 2f, y, contentMaxW, metaPaint, rowStep)
        }
        val nowStr = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date())
        y = drawWrappedCenterLines(canvas, "$nowStr • Rollo ${cfg.paperRollSize.widthMm}mm", width / 2f, y, contentMaxW, metaPaint, rowStep)
        y += 6f
        canvas.drawLine(pad, y, width - pad, y, linePaint)
        y += rowStep
        lines.forEach { raw ->
            if (raw == "---") {
                canvas.drawLine(pad, y - (rowStep * 0.35f), width - pad, y - (rowStep * 0.35f), linePaint)
                y += 18f
            } else {
                y = drawWrappedLeftLines(canvas, raw, pad, y, contentMaxW, bodyPaint, rowStep)
            }
        }
        y += 8f
        canvas.drawLine(pad, y, width - pad, y, linePaint)
        if (footer.isNotBlank()) {
            y += rowStep
            y = drawWrappedCenterLines(canvas, footer, width / 2f, y, contentMaxW, metaPaint, rowStep)
        }
        val finalHeight = (y + 34f + postFooterPx).toInt().coerceIn(360, maxBufferHeight)
        return cropBitmapToHeight(rawBmp, width, finalHeight)
    }

    internal fun renderReceiptBitmap(
        context: Context,
        receipt: TicketReceiptResult,
        prefs: SystemPreferences,
        includeSoldNumberIds: Boolean,
        isOriginal: Boolean = receipt.reprintCount == 0,
        includePostFooterSpace: Boolean = true
    ): Bitmap = renderReceiptBitmapWithQrRegion(
        context = context,
        receipt = receipt,
        prefs = prefs,
        includeSoldNumberIds = includeSoldNumberIds,
        isOriginal = isOriginal,
        includePostFooterSpace = includePostFooterSpace
    ).bitmap

    internal fun renderReceiptBitmapWithQrRegion(
        context: Context,
        receipt: TicketReceiptResult,
        prefs: SystemPreferences,
        includeSoldNumberIds: Boolean,
        isOriginal: Boolean = receipt.reprintCount == 0,
        includePostFooterSpace: Boolean = true
    ): RenderedReceiptResult {
        val cfg = prefs.printerConfig
        val style = cfg.printStyle
        val logoPos = if (cfg.printLogoHeader) cfg.logoPosition else com.example.data.local.BoothLogoPosition.HIDDEN
        val width = cfg.paperRollSize.bitmapWidthPx.coerceAtLeast(540)
        val pad = (width * 0.048f).coerceIn(22f, 44f)
        val contentMaxW = (width - pad * 2f).coerceAtLeast(240f)
        val lineCount = receipt.items.size
        val extraPromos = receipt.appliedPromotions.size
        val customLogo = if (logoPos != com.example.data.local.BoothLogoPosition.HIDDEN) {
            decodeCustomLogoBitmap(context, receipt.boothCustomLogoUri)
        } else null
        val isCompact = style == com.example.data.local.ThermalTicketPrintStyle.COMPACT_EXPRESS
        val isExecutive = style == com.example.data.local.ThermalTicketPrintStyle.EXECUTIVE_FRAMED

        // Anchor typography to physical 203-DPI thermal printhead density (8 dots/mm) so 58mm stays
        // unchanged (1.0x) while 80mm avoids bloated 41% oversized raster height that overflows 80mm buffers.
        val refPxPerDot = com.example.data.local.ThermalRollSize.MM_58.bitmapWidthPx.toFloat() /
            com.example.data.local.ThermalRollSize.MM_58.thermalHeadDotsWidth.toFloat()
        val rollPxPerDot = width.toFloat() / cfg.paperRollSize.thermalHeadDotsWidth.coerceAtLeast(384).toFloat()
        val widthScaleFactor = (rollPxPerDot / refPxPerDot).coerceIn(0.92f, 1.15f)
        val densityBoost = if (cfg.printDensity == com.example.data.local.PrinterDensity.DARK) 1.05f else 1f
        val baseSize = (prefs.receiptFontSizeSp.coerceIn(10, 24) * 2.55f * widthScaleFactor * densityBoost).coerceIn(26f, 68f)
        val soldItemSize = (cfg.soldItemFontSizeSp.coerceIn(12, 28) * 2.85f * widthScaleFactor * densityBoost).coerceIn(34f, 84f)
        val totalLineSize = maxOf(baseSize * 1.45f, soldItemSize * 1.18f).coerceIn(42f, 96f)
        val rowStep = (baseSize * 1.32f).coerceAtLeast(32f)
        val postFooterPx = if (includePostFooterSpace) (cfg.feedLinesAfterPrint.coerceIn(0, 10) * rowStep).toInt() else 0

        val isReprintTicket = !isOriginal || receipt.reprintCount > 0
        // Regla General Antifraude: el ID único del número vendido y el QR verificable
        // SOLO se imprimen en el boleto físico ORIGINAL; jamás en reimpresiones ni capturas digitales.
        val isPhysicalTicket = includeSoldNumberIds
        val shouldPrintSoldNumberIds = isPhysicalTicket && !isReprintTicket
        // Booth Administrator controls whether QR is printed; when enabled, QR size remains system-locked (2.5x2.5 cm).
        // NEVER render QR on reprints.
        val shouldRenderQr = !isReprintTicket && receipt.printQrEnabled && ImmutableQrPrintSpec.LOCKED_PRINT_QR_ENABLED
        val lockedQrSizePx = ImmutableQrPrintSpec.lockedBitmapQrSizePx(cfg.paperRollSize)
        val perLineEstimate = (soldItemSize * 1.6f + if (shouldPrintSoldNumberIds) (baseSize * 1.6f) else 18f).toInt().coerceAtLeast(80)
        val qrBlockExtra = if (shouldRenderQr) (lockedQrSizePx + 180) else 80
        val logoScale = cfg.logoSize.scaleFactor
        val logoExtraPx = if (customLogo != null) (logoScale * 180f).toInt() else 0
        val maxBufferHeight = (2400 + logoExtraPx + (lineCount * perLineEstimate) + (extraPromos * (rowStep.toInt() * 3)) + qrBlockExtra + postFooterPx).coerceAtLeast(2400)

        val rawBmp = Bitmap.createBitmap(width, maxBufferHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(rawBmp)
        canvas.drawColor(AndroidColor.WHITE)

        val typeface = resolveAndroidTypeface(context, prefs.receiptFontFamily)
        val darkInk = AndroidColor.parseColor("#0D253F")
        val accentInk = if (isExecutive) AndroidColor.parseColor("#8A5A00") else AndroidColor.parseColor("#0F6B7A")

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = baseSize + (if (isCompact) 4f else 10f)
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentInk
            textSize = baseSize
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#111827")
            textSize = if (isCompact) (baseSize - 2f).coerceAtLeast(22f) else baseSize
            this.typeface = if (cfg.printDensity == com.example.data.local.PrinterDensity.DARK) {
                Typeface.create(typeface, Typeface.BOLD)
            } else typeface
        }
        val soldItemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#0B1220")
            textSize = soldItemSize
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = baseSize + 2f
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }
        val totalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkInk
            textSize = totalLineSize
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#374151")
            textSize = (baseSize - 2f).coerceAtLeast(22f)
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
        val linePaint = Paint().apply {
            color = if (isExecutive) darkInk else AndroidColor.parseColor("#CBD5E1")
            strokeWidth = if (isExecutive) 3.5f else 2.5f
        }

        val shouldPrintRaffleName = receipt.printRaffleNameEnabled
        val raffleDisplay = if (shouldPrintRaffleName) receipt.raffleName.ifBlank { prefs.customBrandName } else ""
        // Compact top margin on physical tickets to optimize thermal paper roll consumption
        var y = if (includeSoldNumberIds) 4f else 20f

        // Style 2 (Executive Framed): Top double border banner
        if (isExecutive) {
            canvas.drawLine(pad, y, width - pad, y, linePaint)
            y += 6f
            canvas.drawLine(pad, y, width - pad, y, linePaint)
            y += 8f
        }

        // 1. TOP BLOCK: Booth Logo (configured position, size & Original/Monochrome mode) + Optional Raffle Name + Booth Name + Seller Name
        val logoDrawPaint = buildLogoDrawPaint(cfg.logoColorMode)
        if (customLogo != null && logoPos == com.example.data.local.BoothLogoPosition.TOP_CENTER) {
            val maxLogoW = (width * 0.34f * logoScale).coerceIn(width * 0.18f, width * 0.72f)
            val maxLogoH = (115f * logoScale).coerceIn(72f, 240f)
            val scale = minOf(maxLogoW / customLogo.width.coerceAtLeast(1), maxLogoH / customLogo.height.coerceAtLeast(1))
            val drawW = customLogo.width * scale
            val drawH = customLogo.height * scale
            val left = (width - drawW) / 2f
            canvas.drawBitmap(customLogo, null, RectF(left, y, left + drawW, y + drawH), logoDrawPaint)
            customLogo.recycle()
            y += drawH + (-headerPaint.ascent()).coerceAtLeast(headerPaint.textSize * 0.72f) + 4f
            if (shouldPrintRaffleName && raffleDisplay.isNotBlank()) {
                y = drawWrappedCenterLines(canvas, raffleDisplay.uppercase(), width / 2f, y, contentMaxW, headerPaint, headerPaint.textSize * 1.2f)
            }
            y = drawWrappedCenterLines(canvas, "Puesto: ${receipt.boothName}", width / 2f, y, contentMaxW, titlePaint, rowStep)
            y = drawWrappedCenterLines(canvas, "Vendedor: ${receipt.sellerName}", width / 2f, y, contentMaxW, mutedPaint, rowStep)
        } else if (customLogo != null && (logoPos == com.example.data.local.BoothLogoPosition.TOP_LEFT || logoPos == com.example.data.local.BoothLogoPosition.TOP_RIGHT)) {
            val logoBox = (width * 0.22f * logoScale).coerceIn(66f, width * 0.40f)
            val scale = minOf(logoBox / customLogo.width.coerceAtLeast(1), logoBox / customLogo.height.coerceAtLeast(1))
            val drawW = customLogo.width * scale
            val drawH = customLogo.height * scale
            val logoLeft = if (logoPos == com.example.data.local.BoothLogoPosition.TOP_LEFT) pad else width - pad - drawW
            canvas.drawBitmap(customLogo, null, RectF(logoLeft, y, logoLeft + drawW, y + drawH), logoDrawPaint)
            customLogo.recycle()

            val sideMaxW = (contentMaxW - drawW - 18f).coerceAtLeast(180f)
            val isLeftLogo = logoPos == com.example.data.local.BoothLogoPosition.TOP_LEFT
            val sideAlign = if (isLeftLogo) Paint.Align.LEFT else Paint.Align.RIGHT
            val textPaintSide = Paint(headerPaint).apply {
                textAlign = sideAlign
                textSize = (baseSize + 4f).coerceAtMost(48f)
            }
            val infoPaint = Paint(bodyPaint).apply {
                textAlign = sideAlign
                textSize = (baseSize - 2f).coerceAtLeast(22f)
            }
            val textX = if (isLeftLogo) pad + drawW + 16f else width - pad - drawW - 16f
            var ty = y + (-textPaintSide.ascent()).coerceAtLeast(textPaintSide.textSize * 0.72f)
            if (shouldPrintRaffleName && raffleDisplay.isNotBlank()) {
                wrapPaintText(raffleDisplay.uppercase(), textPaintSide, sideMaxW).forEach { ln ->
                    canvas.drawText(ln, textX, ty, textPaintSide)
                    ty += textPaintSide.textSize * 1.18f
                }
            }
            val boothSidePaint = Paint(infoPaint).apply {
                this.typeface = Typeface.create(infoPaint.typeface, Typeface.BOLD)
                color = accentInk
            }
            wrapPaintText("Puesto: ${receipt.boothName}", boothSidePaint, sideMaxW).forEach { ln ->
                canvas.drawText(ln, textX, ty, boothSidePaint)
                ty += infoPaint.textSize * 1.22f
            }
            wrapPaintText("Vend: ${receipt.sellerName}", infoPaint, sideMaxW).forEach { ln ->
                canvas.drawText(ln, textX, ty, infoPaint)
                ty += infoPaint.textSize * 1.22f
            }
            y = maxOf(y + drawH + 10f, ty + 4f)
        } else {
            customLogo?.recycle()
            y += (-headerPaint.ascent()).coerceAtLeast(headerPaint.textSize * 0.72f)
            if (shouldPrintRaffleName && raffleDisplay.isNotBlank()) {
                y = drawWrappedCenterLines(canvas, raffleDisplay.uppercase(), width / 2f, y, contentMaxW, headerPaint, headerPaint.textSize * 1.2f)
            }
            y = drawWrappedCenterLines(canvas, "Puesto: ${receipt.boothName}", width / 2f, y, contentMaxW, titlePaint, rowStep)
            y = drawWrappedCenterLines(canvas, "Vendedor: ${receipt.sellerName}", width / 2f, y, contentMaxW, mutedPaint, rowStep)
        }

        if (isExecutive) {
            canvas.drawLine(pad, y, width - pad, y, linePaint)
            y += rowStep
        }

        val timeOnlyStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(receipt.timestamp))
        val dateStr = if (receipt.drawDateDisplay.isNotBlank()) {
            "${receipt.drawDateDisplay} $timeOnlyStr"
        } else {
            SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(receipt.timestamp))
        }
        val drawLinePaint = Paint(titlePaint).apply { color = darkInk }
        y = drawWrappedCenterLines(canvas, "Sorteo: ${receipt.drawName}", width / 2f, y, contentMaxW, drawLinePaint, rowStep)
        y = drawWrappedCenterLines(canvas, "Fecha: $dateStr", width / 2f, y, contentMaxW, mutedPaint, rowStep)
        y = drawWrappedCenterLines(canvas, "#Fac: ${receipt.folioUuid.take(12).uppercase()}", width / 2f, y, contentMaxW, mutedPaint, rowStep)
        if (receipt.customerCode.isNotBlank()) {
            y = drawWrappedCenterLines(canvas, "Cliente: ${receipt.customerCode} (${receipt.customerDisplayName})", width / 2f, y, contentMaxW, mutedPaint, rowStep)
        }
        val sellerSubtitle = prefs.receiptHeaderText.trim()
        if (sellerSubtitle.isNotBlank()) {
            val subPaint = Paint(titlePaint).apply { color = accentInk }
            y = drawWrappedCenterLines(canvas, sellerSubtitle, width / 2f, y, contentMaxW, subPaint, rowStep)
        }
        if (isReprintTicket) {
            val reprintNum = receipt.reprintCount.coerceAtLeast(1)
            val warnPaint = Paint(titlePaint).apply { color = AndroidColor.parseColor("#D97706") }
            y = drawWrappedCenterLines(canvas, "REIMPRESO #$reprintNum • SIN QR NI ID", width / 2f, y, contentMaxW, warnPaint, rowStep)
        }

        // Tight transition directly below subtitle (no extra blank line before separator)
        y = (y - rowStep + titlePaint.descent().coerceAtLeast(6f) + 6f).coerceAtLeast(y - rowStep * 0.72f)
        canvas.drawLine(pad, y, width - pad, y, linePaint)
        y += boldPaint.textSize * 1.15f

        drawFittedTwoColumnLine(canvas, "NÚMERO", "MONTO (${receipt.currency.symbol})", pad + 4f, width - pad - 4f, y, boldPaint, 22f)
        y += 12f
        if (!isCompact) {
            canvas.drawLine(pad, y, width - pad, y, linePaint)
            y += soldItemSize * 1.12f
        } else {
            y += soldItemSize * 1.05f
        }

        val numberIdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#0F6B7A")
            textSize = (baseSize - 4f).coerceAtLeast(21f)
            this.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }

        receipt.items.forEachIndexed { idx, item ->
            val isLastItem = idx == receipt.items.lastIndex
            val numStr = "Nº ${item.number.padStart(2, '0')}"
            val amtStr = com.example.data.repository.formatNetCurrency(receipt.currency.symbol, item.amount)
            drawFittedTwoColumnLine(canvas, numStr, amtStr, pad + 4f, width - pad - 4f, y, soldItemPaint, baseSize)
            if (shouldPrintSoldNumberIds) {
                val saleId = receipt.ticketIds.getOrNull(idx).orEmpty()
                if (saleId.isNotBlank()) {
                    y += (numberIdPaint.textSize * 1.25f).coerceAtLeast(28f)
                    y = drawWrappedLeftLines(
                        canvas,
                        "ID Nº: ${TicketNumberIdCodec.formatSoldNumberUniqueId(saleId)}",
                        pad + 14f,
                        y,
                        (contentMaxW - 14f).coerceAtLeast(180f),
                        numberIdPaint,
                        numberIdPaint.textSize * 1.2f
                    )
                    if (isLastItem) {
                        // Exactly 1 empty line of space after the last sold number
                        y += (rowStep - numberIdPaint.textSize * 0.65f).coerceAtLeast(rowStep * 0.55f)
                    } else {
                        y += soldItemSize * 0.48f
                    }
                } else {
                    y += if (isLastItem) {
                        soldItemPaint.descent().coerceAtLeast(8f) + rowStep
                    } else {
                        soldItemSize * 1.25f
                    }
                }
            } else {
                y += if (isLastItem) {
                    soldItemPaint.descent().coerceAtLeast(8f) + rowStep
                } else {
                    soldItemSize * 1.25f
                }
            }
        }

        canvas.drawLine(pad, y, width - pad, y, linePaint)
        if (isExecutive) {
            y += 7f
            canvas.drawLine(pad, y, width - pad, y, linePaint)
        }
        y += (totalLineSize * 1.15f)

        val totalLeftText = "TOTAL"
        val totalLabel = if (receipt.isLoyaltyFreeTicket) "CANJE (C$ 0)" else com.example.data.repository.formatNetCurrency(receipt.currency.symbol, receipt.totalAmount)
        drawFittedTwoColumnLine(canvas, totalLeftText, totalLabel, pad + 4f, width - pad - 4f, y, totalPaint, baseSize + 6f)

        val shouldPrintRoyaltyCode = receipt.royaltyCode.isNotBlank() && receipt.appliedPromotions.isNotEmpty()
        val hasPostTotalMeta = !includeSoldNumberIds || shouldPrintRoyaltyCode || receipt.appliedPromotions.isNotEmpty()
        if (hasPostTotalMeta) {
            y += rowStep * 1.1f
            if (!includeSoldNumberIds) {
                y = drawWrappedCenterLines(canvas, "Pago: ${receipt.paymentMethod.labelEs}", width / 2f, y, contentMaxW, mutedPaint, rowStep)
            }
            if (shouldPrintRoyaltyCode) {
                y = drawWrappedCenterLines(canvas, "Código Regalía Promocional: ${receipt.royaltyCode}", width / 2f, y, contentMaxW, titlePaint, rowStep)
            }
            for (promo in receipt.appliedPromotions) {
                y = drawWrappedCenterLines(canvas, "★ $promo", width / 2f, y, contentMaxW, mutedPaint, rowStep)
            }
        }

        val idNoticeClean = cfg.ticketIdNoticeText.trim()
        val hasPostQrNotice = shouldPrintSoldNumberIds && idNoticeClean.isNotBlank()
        val hasPostQrFooter = cfg.printFooter && prefs.receiptFooterText.isNotBlank()
        val hasPostQrText = hasPostQrNotice || hasPostQrFooter

        var renderedQrRect: RectF? = null
        var renderedQrPayload: String? = null
        if (shouldRenderQr) {
            // Compact paper-saving top margin above QR: QR's built-in 2-module quiet zone preserves optical scannability.
            y = if (hasPostTotalMeta) {
                (y - rowStep + mutedPaint.descent().coerceAtLeast(3f) + 2f).coerceAtLeast(y - rowStep * 0.72f)
            } else {
                y + (totalPaint.descent() * 0.35f).coerceAtLeast(2f)
            }
            // System-locked QR size (exact 2.5x2.5 cm = 25mm / 200 thermal dots), pure crisp module rendering:
            // NEVER modified by any user, role, print style, font family, font size, density, or paper roll width.
            val qrSize = lockedQrSizePx
            val qrLeft = (width - qrSize) / 2f
            val qrTop = y
            // Only the ORIGINAL physical ticket embeds sold-number unique IDs inside the QR;
            // digital screenshots only contain the ticket verification code so sellers cannot extract sold-number IDs.
            val qrContent = if (shouldPrintSoldNumberIds) receipt.physicalQrPayload else receipt.qrVerificationCode
            val qrBitmap = QrCodeUtility.generateImmutablePrintQrBitmap(
                content = qrContent,
                targetSizePx = qrSize
            )
            if (qrBitmap != null) {
                val qrPaint = Paint().apply {
                    isFilterBitmap = false
                    isAntiAlias = false
                    isDither = false
                }
                canvas.drawBitmap(qrBitmap, qrLeft, qrTop, qrPaint)
                qrBitmap.recycle()
            }
            renderedQrRect = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)
            renderedQrPayload = qrContent

            if (!isPhysicalTicket) {
                val qrCaptionSize = ImmutableQrPrintSpec.lockedBitmapCaptionSizePx(cfg.paperRollSize)
                val qrCaptionStep = (qrCaptionSize * 1.24f).coerceAtLeast(28f)
                val qrCaptionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AndroidColor.BLACK
                    textSize = qrCaptionSize
                    this.typeface = resolveLockedQrTypeface(context)
                    textAlign = Paint.Align.CENTER
                }
                y += qrSize + (-qrCaptionPaint.ascent()).coerceAtLeast(qrCaptionSize * 0.72f) + 4f
                y = drawWrappedCenterLines(canvas, "QR: ${receipt.qrVerificationCode}", width / 2f, y, contentMaxW, qrCaptionPaint, qrCaptionStep)
            } else {
                // Physical ticket: compact paper-saving bottom margin below QR (QR quiet zone separates cleanly from footer/notice)
                y += if (hasPostQrText) {
                    qrSize + (-mutedPaint.ascent()).coerceAtLeast(mutedPaint.textSize * 0.72f) + 2f
                } else {
                    qrSize + 4f
                }
            }
        } else if (!hasPostTotalMeta) {
            // Advance cleanly past TOTAL baseline when QR is omitted (e.g. reprints)
            y += totalPaint.descent().coerceAtLeast(8f) + rowStep
        }

        if (hasPostQrNotice) {
            y = drawWrappedCenterLines(canvas, idNoticeClean, width / 2f, y, contentMaxW, mutedPaint, rowStep)
        }
        if (hasPostQrFooter) {
            y = drawWrappedCenterLines(canvas, prefs.receiptFooterText.trim(), width / 2f, y, contentMaxW, mutedPaint, rowStep)
        }

        val trailingPullback = if (isPhysicalTicket && hasPostQrText) (rowStep * 0.45f) else 0f
        val finalHeight = (y - trailingPullback + 12f + postFooterPx).toInt().coerceIn(320, maxBufferHeight)
        return RenderedReceiptResult(
            bitmap = cropBitmapToHeight(rawBmp, width, finalHeight),
            qrRectPx = renderedQrRect,
            qrPayload = renderedQrPayload
        )
    }

    private fun buildLogoDrawPaint(colorMode: com.example.data.local.BoothLogoColorMode): Paint {
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (colorMode == com.example.data.local.BoothLogoColorMode.MONOCHROME) {
            val gray = android.graphics.ColorMatrix().apply { setSaturation(0f) }
            val contrast = 1.35f
            val translate = 128f * (1f - contrast)
            val contrastMatrix = android.graphics.ColorMatrix(
                floatArrayOf(
                    contrast, 0f, 0f, 0f, translate,
                    0f, contrast, 0f, 0f, translate,
                    0f, 0f, contrast, 0f, translate,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            gray.postConcat(contrastMatrix)
            paint.colorFilter = android.graphics.ColorMatrixColorFilter(gray)
        }
        return paint
    }
}
