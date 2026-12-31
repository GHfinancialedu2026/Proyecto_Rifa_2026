package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.example.data.local.BoothEntity
import com.example.data.local.DrawEntity
import com.example.data.local.UserEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Utility to format and render a finished shift's 00–99 Sales Matrix and share it directly
 * via WhatsApp (supporting both crisp 10x10 PNG image and formatted text, with zero storage permissions
 * and automatic fallback to Android's native share chooser if WhatsApp is not installed).
 */
object ShiftMatrixShareHelper {

    private const val WHATSAPP_PACKAGE = "com.whatsapp"
    private const val WHATSAPP_BUSINESS_PACKAGE = "com.whatsapp.w4b"

    /**
     * Builds a cleanly formatted WhatsApp plain-text summary of a finished shift's sales matrix.
     */
    fun buildWhatsAppMatrixText(
        brandName: String,
        draw: DrawEntity,
        displayDate: String,
        booth: BoothEntity?,
        seller: UserEntity,
        matrixMap: Map<String, NumberMatrixCellSummary>,
        generatedAtMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val totalSold = matrixMap.values.sumOf { it.totalAmount }
        val distinctCount = matrixMap.size
        val totalPlays = matrixMap.values.sumOf { it.playCount }
        val sortedCells = matrixMap.values.sortedBy { it.number.toIntOrNull() ?: 999 }
        val timeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }

        return buildString {
            appendLine("*MATRIZ DE VENTA — TURNO FINALIZADO*")
            if (brandName.isNotBlank()) {
                appendLine("*${brandName.trim().uppercase(Locale.getDefault())}*")
            }
            appendLine("Sorteo: *${draw.name}* (Cierre ${draw.cutoffTime})")
            appendLine("Fecha: $displayDate")
            if (booth != null) {
                appendLine("Puesto: ${booth.name} (${booth.displayBoothCode})")
            }
            appendLine("Vendedor: ${seller.fullName}")
            appendLine("--------------------------------")
            appendLine("Total Vendido: *${com.example.data.repository.formatNetCordobas(totalSold)}*")
            appendLine("Números Vendidos: *$distinctCount / 100*  •  Jugadas: *$totalPlays*")
            appendLine("--------------------------------")
            if (sortedCells.isEmpty()) {
                appendLine("_Sin ventas registradas en este turno._")
            } else {
                appendLine("*DETALLE POR NÚMERO (00–99):*")
                // Group 2 entries per line for compact, readable WhatsApp display
                sortedCells.chunked(2).forEach { pair ->
                    val line = pair.joinToString("   |   ") { cell ->
                        val num = cell.number.padStart(2, '0')
                        val amt = formatCompactCordobas(cell.totalAmount)
                        "#$num: $amt"
                    }
                    appendLine(line)
                }
            }
            appendLine("--------------------------------")
            append("Generado: ${timeFmt.format(Date(generatedAtMillis))}")
        }
    }

    private fun formatCompactCordobas(amount: Double): String {
        return "C$${com.example.data.repository.formatNetMoneyNumber(amount)}"
    }

    /**
     * Renders a crisp, high-resolution 10x10 PNG Bitmap of the finished shift's 00–99 Sales Matrix,
     * ideal for sharing over WhatsApp.
     */
    fun renderSalesMatrixBitmap(
        brandName: String,
        draw: DrawEntity,
        displayDate: String,
        booth: BoothEntity?,
        seller: UserEntity,
        matrixMap: Map<String, NumberMatrixCellSummary>,
        restrictedSet: Set<String> = emptySet(),
        generatedAtMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        boothLogoBitmap: Bitmap? = null,
        lastFiveAverageAmount: Double? = null,
        lastFiveSampleCount: Int = 0
    ): Bitmap {
        val width = 1080
        val pad = 32f
        val headerHeight = 204f
        val kpiHeight = 102f
        val gridTop = headerHeight + kpiHeight + 28f
        val cols = 10
        val rows = 10
        val gap = 8f
        val cellW = (width - pad * 2f - gap * (cols - 1)) / cols
        val cellH = 92f
        val gridHeight = rows * cellH + (rows - 1) * gap
        val footerHeight = 90f
        val totalHeight = (gridTop + gridHeight + footerHeight + 24f).toInt()

        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(AndroidColor.parseColor("#F5F7FA"))

        val totalSold = matrixMap.values.sumOf { it.totalAmount }
        val distinctCount = matrixMap.size
        val totalPlays = matrixMap.values.sumOf { it.playCount }
        val timeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }

        // Finished draw color as main header background
        val drawHeaderColor = try {
            (draw.colorHex and 0xFFFFFFFFL).toInt()
        } catch (_: Exception) {
            AndroidColor.parseColor("#0D253F")
        }
        val headerLuminance = (
            0.299 * AndroidColor.red(drawHeaderColor) +
                0.587 * AndroidColor.green(drawHeaderColor) +
                0.114 * AndroidColor.blue(drawHeaderColor)
            ) / 255.0
        val isDarkHeader = headerLuminance < 0.55
        val primaryHeaderText = if (isDarkHeader) AndroidColor.WHITE else AndroidColor.parseColor("#0D253F")
        val secondaryHeaderText = if (isDarkHeader) AndroidColor.parseColor("#F1F5F9") else AndroidColor.parseColor("#1E293B")

        val headerBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = drawHeaderColor
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, width.toFloat(), headerHeight, headerBgPaint)

        // Subtle bottom divider on header
        val headerDividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDarkHeader) AndroidColor.argb(65, 255, 255, 255) else AndroidColor.argb(65, 13, 37, 63)
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, headerHeight - 5f, width.toFloat(), headerHeight, headerDividerPaint)

        // Booth Logo frame on left of header
        val logoSize = 112f
        val logoLeft = pad
        val logoTop = 26f
        val logoRect = RectF(logoLeft, logoTop, logoLeft + logoSize, logoTop + logoSize)
        val logoBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDarkHeader) AndroidColor.argb(55, 255, 255, 255) else AndroidColor.argb(40, 13, 37, 63)
            style = Paint.Style.FILL
        }
        val logoBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryHeaderText
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(logoRect, 20f, 20f, logoBgPaint)
        if (boothLogoBitmap != null && !boothLogoBitmap.isRecycled) {
            val saveCount = canvas.save()
            val clipPath = android.graphics.Path().apply {
                addRoundRect(logoRect, 20f, 20f, android.graphics.Path.Direction.CW)
            }
            canvas.clipPath(clipPath)
            val srcSize = minOf(boothLogoBitmap.width, boothLogoBitmap.height)
            val srcLeft = (boothLogoBitmap.width - srcSize) / 2
            val srcTop = (boothLogoBitmap.height - srcSize) / 2
            val srcRect = android.graphics.Rect(srcLeft, srcTop, srcLeft + srcSize, srcTop + srcSize)
            canvas.drawBitmap(boothLogoBitmap, srcRect, logoRect, Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restoreToCount(saveCount)
        } else {
            val initials = (booth?.name?.takeIf { it.isNotBlank() } ?: brandName.ifBlank { "PV" })
                .trim()
                .split(Regex("\\s+"))
                .take(2)
                .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                .joinToString("")
                .ifBlank { "PV" }
            val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primaryHeaderText
                textSize = 42f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(initials, logoRect.centerX(), logoRect.centerY() + 14f, monoPaint)
        }
        canvas.drawRoundRect(logoRect, 20f, 20f, logoBorderPaint)

        val textStartX = logoLeft + logoSize + 22f
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryHeaderText
            textSize = 35f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val boothLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryHeaderText
            textSize = 27f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val sellerLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = secondaryHeaderText
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        val boothDisplayName = booth?.name?.takeIf { it.isNotBlank() } ?: "Puesto sin asignar"
        canvas.drawText("SORTEO: ${draw.name}", textStartX, 60f, titlePaint)
        canvas.drawText("Puesto: $boothDisplayName", textStartX, 98f, boothLinePaint)
        canvas.drawText("Vendedor: ${seller.fullName}", textStartX, 132f, sellerLinePaint)

        // Standout Date & Time Bar at bottom of header
        val dtRect = RectF(pad, 148f, width - pad, 192f)
        val dtBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDarkHeader) AndroidColor.argb(115, 0, 0, 0) else AndroidColor.parseColor("#0D253F")
            style = Paint.Style.FILL
        }
        val dtBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDarkHeader) AndroidColor.parseColor("#FFE082") else AndroidColor.parseColor("#0D253F")
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
        }
        val dtTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDarkHeader) AndroidColor.parseColor("#FFF3C4") else AndroidColor.WHITE
            textSize = 25f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawRoundRect(dtRect, 12f, 12f, dtBgPaint)
        canvas.drawRoundRect(dtRect, 12f, 12f, dtBorderPaint)
        canvas.drawText(
            "FECHA: $displayDate   •   HORA: ${draw.cutoffTime}",
            dtRect.centerX(),
            dtRect.centerY() + 9f,
            dtTextPaint
        )

        // KPI Row (Highlighted Total Sold + Highlighted Last-5-Sales Average + Numbers/Plays)
        val kpiTop = headerHeight + 16f
        val kpiGap = 14f
        val kpiW = (width - pad * 2f - kpiGap * 2f) / 3f
        data class KpiCardSpec(
            val label: String,
            val value: String,
            val accentColor: Int,
            val fillColor: Int,
            val strokeWidth: Float
        )
        val avgCardLabel = if (lastFiveSampleCount > 0) "PROM. ÚLT. 5 ($lastFiveSampleCount/5)" else "PROM. ÚLT. 5 VENTAS"
        val kpiCards = listOf(
            KpiCardSpec(
                label = "VENTA TOTAL SORTEO",
                value = com.example.data.repository.formatNetCordobas(totalSold),
                accentColor = AndroidColor.parseColor("#0F766E"),
                fillColor = AndroidColor.parseColor("#CCFBF1"),
                strokeWidth = 4.5f
            ),
            KpiCardSpec(
                label = avgCardLabel,
                value = com.example.data.repository.formatNetCordobas(lastFiveAverageAmount ?: totalSold),
                accentColor = AndroidColor.parseColor("#92600A"),
                fillColor = AndroidColor.parseColor("#FEF3C7"),
                strokeWidth = 4.5f
            ),
            KpiCardSpec(
                label = "NÚM. / JUGADAS",
                value = "$distinctCount/100 • $totalPlays",
                accentColor = AndroidColor.parseColor("#1D4ED8"),
                fillColor = AndroidColor.WHITE,
                strokeWidth = 2.5f
            )
        )
        val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val cardStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
        }
        val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 19f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val kpiValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 31f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        kpiCards.forEachIndexed { idx, spec ->
            val left = pad + idx * (kpiW + kpiGap)
            val rect = RectF(left, kpiTop, left + kpiW, kpiTop + kpiHeight - 10f)
            cardFillPaint.color = spec.fillColor
            canvas.drawRoundRect(rect, 14f, 14f, cardFillPaint)
            cardStrokePaint.color = spec.accentColor
            cardStrokePaint.strokeWidth = spec.strokeWidth
            canvas.drawRoundRect(rect, 14f, 14f, cardStrokePaint)
            kpiLabelPaint.color = spec.accentColor
            canvas.drawText(spec.label, left + 16f, kpiTop + 32f, kpiLabelPaint)
            kpiValPaint.color = AndroidColor.parseColor("#0F172A")
            canvas.drawText(spec.value, left + 16f, kpiTop + 74f, kpiValPaint)
        }

        // 10x10 Grid (00..99)
        val soldBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#DCFCE7")
            style = Paint.Style.FILL
        }
        val soldBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#15803D")
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
        }
        val restrictedBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#FEF3C7")
            style = Paint.Style.FILL
        }
        val restrictedBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#D97706")
            style = Paint.Style.STROKE
            strokeWidth = 2.6f
        }
        val unsoldBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.WHITE
            style = Paint.Style.FILL
        }
        val unsoldBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        val numSoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#0D253F")
            textSize = 27f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val numUnsoldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#94A3B8")
            textSize = 25f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val amtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#15803D")
            textSize = 18f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val prizePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#0F766E")
            textSize = 15f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }

        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val n = r * 10 + c
                val numStr = n.toString().padStart(2, '0')
                val summary = matrixMap[numStr]
                val isSold = summary != null && summary.totalAmount > 0.0
                val isRestricted = numStr in restrictedSet

                val left = pad + c * (cellW + gap)
                val top = gridTop + r * (cellH + gap)
                val rect = RectF(left, top, left + cellW, top + cellH)
                val centerX = rect.centerX()

                when {
                    isSold && isRestricted -> {
                        canvas.drawRoundRect(rect, 10f, 10f, restrictedBgPaint)
                        canvas.drawRoundRect(rect, 10f, 10f, restrictedBorderPaint)
                    }
                    isSold -> {
                        canvas.drawRoundRect(rect, 10f, 10f, soldBgPaint)
                        canvas.drawRoundRect(rect, 10f, 10f, soldBorderPaint)
                    }
                    else -> {
                        canvas.drawRoundRect(rect, 10f, 10f, unsoldBgPaint)
                        canvas.drawRoundRect(rect, 10f, 10f, unsoldBorderPaint)
                    }
                }

                if (isSold && summary != null) {
                    canvas.drawText(numStr, centerX, top + 30f, numSoldPaint)
                    canvas.drawText(formatCompactCordobas(summary.totalAmount), centerX, top + 56f, amtPaint)
                    val fullPrizeStr = NumberMatrixAggregator.formatFullPrize(summary.totalEquivalentPrize)
                    prizePaint.textSize = when {
                        fullPrizeStr.length >= 7 -> 11.5f
                        fullPrizeStr.length == 6 -> 13f
                        fullPrizeStr.length == 5 -> 14f
                        else -> 15f
                    }
                    canvas.drawText(
                        fullPrizeStr,
                        centerX,
                        top + 78f,
                        prizePaint
                    )
                } else {
                    canvas.drawText(numStr, centerX, top + 54f, numUnsoldPaint)
                }
            }
        }

        // Footer
        val footerY = gridTop + gridHeight + 44f
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = AndroidColor.parseColor("#475569")
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "Generado: ${timeFmt.format(Date(generatedAtMillis))}  •  Verde: vendido  •  Ámbar: restringido vendido",
            width / 2f,
            footerY,
            footerPaint
        )

        return bitmap
    }

    /**
     * Compresses a live UI screenshot bitmap (safely handling Android HARDWARE bitmaps)
     * into the app's FileProvider cache (`cacheDir/receipts/`) and returns its shareable content Uri.
     * Safe to invoke from `Dispatchers.IO`.
     */
    fun saveMatrixSnapshotToUri(
        context: Context,
        snapshotBitmap: Bitmap,
        draw: DrawEntity,
        displayDate: String
    ): Result<android.net.Uri> = runCatching {
        val softwareCopy = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            snapshotBitmap.config == Bitmap.Config.HARDWARE
        ) {
            snapshotBitmap.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            null
        }
        val bitmapToSave = softwareCopy ?: snapshotBitmap
        val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val safeDraw = draw.id.take(12).replace(Regex("[^A-Za-z0-9_-]"), "")
        val safeDate = displayDate.replace(Regex("[^0-9]"), "")
        val outFile = File(receiptsDir, "captura_matriz_${safeDraw}_${safeDate}.png")
        try {
            FileOutputStream(outFile).use { fos ->
                val ok = bitmapToSave.compress(Bitmap.CompressFormat.PNG, 100, fos)
                check(ok) { "No se pudo guardar la captura instantánea de la matriz." }
            }
        } finally {
            softwareCopy?.recycle()
        }

        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    /**
     * Launches WhatsApp (or WhatsApp Business / Android share sheet fallback) on the UI thread
     * with the already-saved matrix screenshot [uri].
     */
    fun shareMatrixSnapshotUriViaWhatsApp(
        context: Context,
        uri: android.net.Uri,
        draw: DrawEntity
    ): Result<Unit> = runCatching {
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = android.content.ClipData.newRawUri("Captura Matriz ${draw.name}", uri)
        }
        launchWhatsAppOrChooser(
            context = context,
            baseIntent = baseIntent,
            chooserTitle = "Enviar captura de matriz por WhatsApp"
        )
    }

    /**
     * Convenience wrapper saving [snapshotBitmap] and sharing it via WhatsApp.
     */
    fun shareMatrixSnapshotViaWhatsApp(
        context: Context,
        snapshotBitmap: Bitmap,
        draw: DrawEntity,
        displayDate: String
    ): Result<Unit> = saveMatrixSnapshotToUri(context, snapshotBitmap, draw, displayDate)
        .mapCatching { uri -> shareMatrixSnapshotUriViaWhatsApp(context, uri, draw).getOrThrow() }

    /**
     * Shares the finished shift's 10x10 Sales Matrix as a PNG image directly to WhatsApp
     * (trying WhatsApp, then WhatsApp Business, and falling back cleanly to the Android share chooser).
     */
    fun shareMatrixImageViaWhatsApp(
        context: Context,
        brandName: String,
        draw: DrawEntity,
        displayDate: String,
        booth: BoothEntity?,
        seller: UserEntity,
        matrixMap: Map<String, NumberMatrixCellSummary>,
        restrictedSet: Set<String> = emptySet(),
        generatedAtMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        lastFiveAverageAmount: Double? = null,
        lastFiveSampleCount: Int = 0
    ): Result<Unit> = runCatching {
        val decodedBoothLogo = booth?.customLogoUri
            ?.takeIf { it.isNotBlank() }
            ?.let { ReceiptImageHelper.decodeCustomLogoBitmap(context, it) }
        val bitmap = try {
            renderSalesMatrixBitmap(
                brandName = brandName,
                draw = draw,
                displayDate = displayDate,
                booth = booth,
                seller = seller,
                matrixMap = matrixMap,
                restrictedSet = restrictedSet,
                generatedAtMillis = generatedAtMillis,
                timeZone = timeZone,
                boothLogoBitmap = decodedBoothLogo,
                lastFiveAverageAmount = lastFiveAverageAmount,
                lastFiveSampleCount = lastFiveSampleCount
            )
        } finally {
            decodedBoothLogo?.recycle()
        }
        val receiptsDir = File(context.cacheDir, "receipts").apply { mkdirs() }
        val safeDraw = draw.id.take(12).replace(Regex("[^A-Za-z0-9_-]"), "")
        val safeDate = displayDate.replace(Regex("[^0-9]"), "")
        val outFile = File(receiptsDir, "matriz_${safeDraw}_${safeDate}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        bitmap.recycle()

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val caption = buildWhatsAppMatrixText(
            brandName = brandName,
            draw = draw,
            displayDate = displayDate,
            booth = booth,
            seller = seller,
            matrixMap = matrixMap,
            generatedAtMillis = generatedAtMillis,
            timeZone = timeZone
        )

        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        launchWhatsAppOrChooser(
            context = context,
            baseIntent = baseIntent,
            chooserTitle = "Compartir Matriz de Venta por WhatsApp"
        )
    }

    /**
     * Shares the finished shift's sales matrix as formatted plain text directly to WhatsApp
     * (with graceful fallback to Android's native share chooser).
     */
    fun shareMatrixTextViaWhatsApp(
        context: Context,
        brandName: String,
        draw: DrawEntity,
        displayDate: String,
        booth: BoothEntity?,
        seller: UserEntity,
        matrixMap: Map<String, NumberMatrixCellSummary>,
        generatedAtMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<Unit> = runCatching {
        val text = buildWhatsAppMatrixText(
            brandName = brandName,
            draw = draw,
            displayDate = displayDate,
            booth = booth,
            seller = seller,
            matrixMap = matrixMap,
            generatedAtMillis = generatedAtMillis,
            timeZone = timeZone
        )
        val baseIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        launchWhatsAppOrChooser(
            context = context,
            baseIntent = baseIntent,
            chooserTitle = "Compartir Matriz de Venta por WhatsApp"
        )
    }

    private fun launchWhatsAppOrChooser(
        context: Context,
        baseIntent: Intent,
        chooserTitle: String
    ) {
        val waIntent = Intent(baseIntent).setPackage(WHATSAPP_PACKAGE)
        try {
            context.startActivity(waIntent)
            return
        } catch (_: ActivityNotFoundException) {
            // Try WhatsApp Business next
        }
        val waBizIntent = Intent(baseIntent).setPackage(WHATSAPP_BUSINESS_PACKAGE)
        try {
            context.startActivity(waBizIntent)
            return
        } catch (_: ActivityNotFoundException) {
            // Fall back to Android system share sheet
        }
        context.startActivity(Intent.createChooser(baseIntent, chooserTitle))
    }
}
