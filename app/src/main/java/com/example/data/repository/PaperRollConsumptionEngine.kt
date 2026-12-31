package com.example.data.repository

import com.example.data.local.AdminPaperRollAssignmentEntity
import com.example.data.local.AdminPaperRollDistributionLogEntity
import com.example.data.local.BoothEntity
import com.example.data.local.BoothLogoPosition
import com.example.data.local.BoothPaperRollConfigEntity
import com.example.data.local.CompensationType
import com.example.data.local.ImmutableQrPrintSpec
import com.example.data.local.PaperRollConsumptionLogEntity
import com.example.data.local.SystemPreferences
import com.example.data.local.ThermalRollSize
import com.example.data.local.ThermalTicketPrintStyle
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import kotlin.math.ceil
import kotlin.math.roundToInt

enum class PaperRollStockLevel(val labelEs: String) {
    UNCONFIGURED("Sin configurar"),
    OPTIMAL("Óptimo"),
    WARNING_LOW("Stock Medio-Bajo"),
    EMERGENCY_MINIMUM("¡MÍNIMO ALCANZADO!"),
    DEPLETED("¡ROLLO AGOTADO!")
}

data class BoothPaperStatus(
    val boothId: String,
    val boothName: String,
    val isConfigured: Boolean,
    val rollWidthCm: Double,
    val rollLengthCm: Double,
    val assignedRollsCount: Int,
    val minRollsThreshold: Double,
    val totalAssignedCm: Double,
    val totalConsumedCm: Double,
    val remainingCm: Double,
    val remainingRolls: Double,
    val consumedRolls: Double,
    val remainingPercent: Double,
    val isAtOrBelowMinimum: Boolean,
    val isDepleted: Boolean,
    val printedTicketsCount: Int,
    val printedReportsCount: Int,
    val totalPrintEventsCount: Int,
    val avgCmPerPrint: Double,
    val estimatedRemainingPrints: Int,
    val level: PaperRollStockLevel,
    val unitCostPerRoll: Double = 0.0,
    val consumedCost: Double = 0.0,
    val paperTypeDetail: String = ""
)

data class AdminPaperStockSummary(
    val adminId: String,
    val adminName: String,
    val isExternalAdmin: Boolean,
    val totalAssignedRolls: Int,
    val totalDistributedRolls: Int,
    val availableRollsToDistribute: Int,
    val weightedAvgUnitCost: Double,
    val totalAssignedCost: Double,
    val distributedCost: Double,
    val remainingStockCost: Double,
    val actualConsumedRollsInBooths: Double,
    val actualConsumedCostInBooths: Double,
    val assignments: List<AdminPaperRollAssignmentEntity>,
    val distributions: List<AdminPaperRollDistributionLogEntity>
)

data class CorporateInternalPaperCostSummary(
    val internalAdminsCount: Int,
    val totalAssignedRolls: Int,
    val totalDistributedRolls: Int,
    val totalInAdminStockRolls: Int,
    val totalAssignedInventoryCost: Double,
    val totalDistributedCost: Double,
    val totalInAdminStockCost: Double,
    val totalConsumedRolls: Double,
    val totalConsumedPaperCost: Double,
    val averageUnitCostPerRoll: Double,
    val perAdminSummaries: List<AdminPaperStockSummary>
)

/**
 * Pure domain calculation engine for thermal paper roll measurement (in centimeters)
 * and per-booth roll consumption / emergency restock evaluation.
 */
object PaperRollConsumptionEngine {

    /** Alert category used in [com.example.data.local.FraudAnomalyAlertEntity] for immediate Admin emergencies. */
    const val ALERT_CATEGORY_PAPER_ROLL_LOW = "PAPER_ROLL_LOW_EMERGENCY"

    /** Standard 203-DPI thermal print head resolution = 80 dots per centimeter (8 dots/mm). */
    const val DOTS_PER_CM_203_DPI: Double = 80.0

    /** Standard ESC/POS line feed height = 30 dots = 0.375 cm per feed line. */
    const val CM_PER_FEED_LINE: Double = 0.375

    /** Standard thermal head-to-cutter feed distance when auto-cut is active (~0.8 cm). */
    const val AUTO_CUT_MARGIN_CM: Double = 0.80

    /** Minimal tear margin when auto-cut is disabled (~0.25 cm). */
    const val MANUAL_TEAR_MARGIN_CM: Double = 0.25

    /**
     * Converts a rendered receipt bitmap height (at [rollSize]) into exact physical thermal paper length in cm,
     * including post-footer feed lines, cut margin, and number of copies.
     */
    fun measureBitmapHeightCm(
        bitmapWidthPx: Int,
        bitmapHeightPx: Int,
        rollSize: ThermalRollSize,
        feedLinesAfterPrint: Int,
        autoCut: Boolean,
        copiesCount: Int = 1
    ): Double {
        if (bitmapWidthPx <= 0 || bitmapHeightPx <= 0) return 0.0
        val headDots = ((rollSize.thermalHeadDotsWidth / 8) * 8).coerceAtLeast(384).toDouble()
        val ratio = headDots / bitmapWidthPx.toDouble()
        val contentDots = bitmapHeightPx.toDouble() * ratio
        val contentCm = contentDots / DOTS_PER_CM_203_DPI
        val feedCm = feedLinesAfterPrint.coerceIn(0, 10) * CM_PER_FEED_LINE
        val cutCm = if (autoCut) AUTO_CUT_MARGIN_CM else MANUAL_TEAR_MARGIN_CM
        val singleCopyCm = (contentCm + feedCm + cutCm).coerceAtLeast(2.0)
        return roundCm(singleCopyCm * copiesCount.coerceIn(1, 3))
    }

    /**
     * Deterministically computes exact physical thermal paper length in cm for a ticket receipt,
     * accounting for booth logo, print style, number of lines, sold-number IDs, promos,
     * locked 2.5x2.5 cm QR code (with compact margins), footer, feed lines, cut margin, and copies.
     */
    fun measureTicketLengthCm(
        receipt: TicketReceiptResult,
        prefs: SystemPreferences,
        isOriginal: Boolean
    ): Double {
        val cfg = prefs.printerConfig
        val isReprint = !isOriginal || receipt.reprintCount > 0
        val isCompact = cfg.printStyle == ThermalTicketPrintStyle.COMPACT_EXPRESS
        val isExecutive = cfg.printStyle == ThermalTicketPrintStyle.EXECUTIVE_FRAMED

        val fontScale = (prefs.receiptFontSizeSp.coerceIn(10, 24) / 14.0).coerceIn(0.78, 1.45)
        val soldItemScale = (cfg.soldItemFontSizeSp.coerceIn(12, 28) / 18.0).coerceIn(0.75, 1.50)

        var cm = 0.0
        // Top logo (if enabled and present)
        val hasLogo = cfg.printLogoHeader &&
            cfg.logoPosition != BoothLogoPosition.HIDDEN &&
            receipt.boothCustomLogoUri.isNotBlank()
        if (hasLogo) {
            cm += (if (cfg.logoPosition == BoothLogoPosition.TOP_CENTER) 1.55 else 1.15) * cfg.logoSize.scaleFactor
        }

        // Header block: raffle name, booth, seller, draw/date, folio, optional customer & header subtitle
        cm += (if (isCompact) 2.55 else if (isExecutive) 3.45 else 2.95) * fontScale
        if (receipt.customerCode.isNotBlank()) cm += 0.42 * fontScale
        if (prefs.receiptHeaderText.isNotBlank()) cm += 0.45 * fontScale
        if (isReprint) cm += 0.45 * fontScale

        // Table header ("NÚMERO / MONTO") + divider
        cm += 0.65 * fontScale

        // Sold number rows (+ unique ID Nº row on original physical tickets)
        val itemsCount = receipt.items.size.coerceAtLeast(1)
        val perItemCm = (0.58 * soldItemScale) + if (!isReprint) (0.42 * fontScale) else 0.08
        cm += itemsCount * perItemCm

        // 1 empty spacing line after last number + divider + enlarged TOTAL line
        cm += (0.45 + 0.85 * soldItemScale)

        // Optional royalty code & applied promotions (only printed when booth has active promotion enabled)
        if (receipt.royaltyCode.isNotBlank() && receipt.appliedPromotions.isNotEmpty()) cm += 0.45 * fontScale
        cm += receipt.appliedPromotions.size * (0.45 * fontScale)

        // Locked uniform QR code (exact 2.5x2.5 cm = 2.5 cm + compact top/bottom margins ~0.30 cm) on original tickets when enabled by booth Administrator
        if (!isReprint && receipt.printQrEnabled && ImmutableQrPrintSpec.LOCKED_PRINT_QR_ENABLED) {
            val lockedQrCm = ImmutableQrPrintSpec.LOCKED_PHYSICAL_SIZE_MM / 10.0
            cm += lockedQrCm + 0.30
        }

        // Ticket ID notice + optional footer
        if (!isReprint && cfg.ticketIdNoticeText.isNotBlank()) cm += 0.48 * fontScale
        if (cfg.printFooter && prefs.receiptFooterText.isNotBlank()) cm += 0.52 * fontScale

        // Feed lines & cutter travel
        cm += cfg.feedLinesAfterPrint.coerceIn(0, 10) * CM_PER_FEED_LINE
        cm += if (cfg.autoCut) AUTO_CUT_MARGIN_CM else MANUAL_TEAR_MARGIN_CM

        val copies = cfg.copiesCount.coerceIn(1, 3)
        return roundCm(cm.coerceAtLeast(3.5) * copies)
    }

    /**
     * Computes exact physical thermal paper length in cm for any printed report (sales summary,
     * cash closing, winners list, draw report, etc.) based on wrapped line count and printer config.
     */
    fun measureReportLengthCm(
        title: String,
        subtitle: String,
        lines: List<String>,
        footer: String,
        prefs: SystemPreferences
    ): Double {
        val cfg = prefs.printerConfig
        val cols = cfg.paperRollSize.columnsPerLine.coerceAtLeast(24)
        val fontScale = (prefs.receiptFontSizeSp.coerceIn(10, 24) / 14.0).coerceIn(0.82, 1.40)

        fun wrappedLineCount(text: String, maxCols: Int): Int {
            val clean = text.trim()
            if (clean.isEmpty()) return 1
            return clean.split("\n").sumOf { paragraph ->
                if (paragraph.isEmpty()) 1 else ceil(paragraph.length.toDouble() / maxCols.toDouble()).toInt().coerceAtLeast(1)
            }
        }

        var totalTextLines = 0
        // Brand header + title + timestamp + separators
        totalTextLines += wrappedLineCount(prefs.customBrandName.ifBlank { "REPORTE" }, cols) + 1
        totalTextLines += wrappedLineCount(title, (cols * 0.85).toInt().coerceAtLeast(16)) + 1
        if (subtitle.isNotBlank()) totalTextLines += wrappedLineCount(subtitle, cols)
        totalTextLines += 2 // date + separator

        lines.forEach { ln ->
            totalTextLines += wrappedLineCount(ln, cols)
        }

        if (footer.isNotBlank()) {
            totalTextLines += 1 + wrappedLineCount(footer, cols)
        } else {
            totalTextLines += 1
        }

        val lineHeightCm = 0.40 * fontScale
        val contentCm = totalTextLines * lineHeightCm
        val feedCm = cfg.feedLinesAfterPrint.coerceIn(0, 10) * CM_PER_FEED_LINE
        val cutCm = if (cfg.autoCut) AUTO_CUT_MARGIN_CM else MANUAL_TEAR_MARGIN_CM
        return roundCm((contentCm + feedCm + cutCm).coerceAtLeast(4.0))
    }

    /**
     * Computes physical thermal paper length in cm for a printer test page.
     */
    fun measureTestPageLengthCm(prefs: SystemPreferences): Double {
        val cfg = prefs.printerConfig
        val baseCm = 9.5
        val feedCm = cfg.feedLinesAfterPrint.coerceIn(0, 10) * CM_PER_FEED_LINE
        val cutCm = if (cfg.autoCut) AUTO_CUT_MARGIN_CM else MANUAL_TEAR_MARGIN_CM
        return roundCm(baseCm + feedCm + cutCm)
    }

    /**
     * Computes comprehensive live paper roll telemetry for a booth given its [config] and [logs].
     */
    fun computeBoothPaperStatus(
        boothId: String,
        boothName: String,
        config: BoothPaperRollConfigEntity?,
        logs: List<PaperRollConsumptionLogEntity>
    ): BoothPaperStatus {
        val boothLogs = logs.filter { it.boothId == boothId }
        val printedTicketsCount = boothLogs.count {
            it.documentType == PaperRollConsumptionLogEntity.DOC_ORIGINAL_TICKET ||
                it.documentType == PaperRollConsumptionLogEntity.DOC_REPRINT
        }
        val printedReportsCount = boothLogs.count {
            it.documentType == PaperRollConsumptionLogEntity.DOC_REPORT
        }
        val totalPrintEvents = boothLogs.size

        if (config == null || config.rollLengthCm <= 0.0 || config.totalAssignedCm <= 0.0) {
            val loggedCm = boothLogs.sumOf { it.printedCm }
            val avg = if (totalPrintEvents > 0) loggedCm / totalPrintEvents else 0.0
            return BoothPaperStatus(
                boothId = boothId,
                boothName = boothName,
                isConfigured = false,
                rollWidthCm = config?.rollWidthCm ?: 5.8,
                rollLengthCm = config?.rollLengthCm ?: 3000.0,
                assignedRollsCount = config?.assignedRollsCount ?: 0,
                minRollsThreshold = config?.minRollsThreshold ?: 1.0,
                totalAssignedCm = 0.0,
                totalConsumedCm = roundCm(loggedCm),
                remainingCm = 0.0,
                remainingRolls = 0.0,
                consumedRolls = 0.0,
                remainingPercent = 0.0,
                isAtOrBelowMinimum = false,
                isDepleted = false,
                printedTicketsCount = printedTicketsCount,
                printedReportsCount = printedReportsCount,
                totalPrintEventsCount = totalPrintEvents,
                avgCmPerPrint = roundCm(avg),
                estimatedRemainingPrints = 0,
                level = PaperRollStockLevel.UNCONFIGURED
            )
        }

        val consumedCm = config.totalConsumedCm.coerceAtLeast(0.0)
        val remainingCm = (config.totalAssignedCm - consumedCm).coerceAtLeast(0.0)
        val remainingRolls = remainingCm / config.rollLengthCm
        val consumedRolls = consumedCm / config.rollLengthCm
        val remainingPct = (remainingCm / config.totalAssignedCm).coerceIn(0.0, 1.0)
        val isDepleted = remainingCm <= 0.5
        val isAtOrBelowMin = remainingRolls <= config.minRollsThreshold + 1e-6
        val avgPerPrint = if (totalPrintEvents > 0) {
            boothLogs.sumOf { it.printedCm } / totalPrintEvents.toDouble()
        } else {
            13.5 // reasonable baseline estimate per ticket before first print
        }
        val estRemainingPrints = if (avgPerPrint > 0.1) (remainingCm / avgPerPrint).toInt().coerceAtLeast(0) else 0

        val level = when {
            isDepleted -> PaperRollStockLevel.DEPLETED
            isAtOrBelowMin -> PaperRollStockLevel.EMERGENCY_MINIMUM
            remainingRolls <= config.minRollsThreshold * 1.5 -> PaperRollStockLevel.WARNING_LOW
            else -> PaperRollStockLevel.OPTIMAL
        }

        val unitCost = config.unitCostPerRoll.coerceAtLeast(0.0)
        val consumedCost = roundMoney(consumedRolls * unitCost)

        return BoothPaperStatus(
            boothId = boothId,
            boothName = boothName,
            isConfigured = true,
            rollWidthCm = config.rollWidthCm,
            rollLengthCm = config.rollLengthCm,
            assignedRollsCount = config.assignedRollsCount,
            minRollsThreshold = config.minRollsThreshold,
            totalAssignedCm = roundCm(config.totalAssignedCm),
            totalConsumedCm = roundCm(consumedCm),
            remainingCm = roundCm(remainingCm),
            remainingRolls = roundRolls(remainingRolls),
            consumedRolls = roundRolls(consumedRolls),
            remainingPercent = remainingPct,
            isAtOrBelowMinimum = isAtOrBelowMin,
            isDepleted = isDepleted,
            printedTicketsCount = printedTicketsCount,
            printedReportsCount = printedReportsCount,
            totalPrintEventsCount = totalPrintEvents,
            avgCmPerPrint = roundCm(avgPerPrint),
            estimatedRemainingPrints = estRemainingPrints,
            level = level,
            unitCostPerRoll = roundMoney(unitCost),
            consumedCost = consumedCost,
            paperTypeDetail = config.paperTypeDetail
        )
    }

    /**
     * Computes live inventory & cost valuation for a single Administrator's Caja-assigned paper rolls
     * and actual consumption cost across that Administrator's booths.
     */
    fun computeAdminPaperStockSummary(
        adminId: String,
        adminName: String,
        isExternalAdmin: Boolean,
        assignments: List<AdminPaperRollAssignmentEntity>,
        distributions: List<AdminPaperRollDistributionLogEntity>,
        booths: List<BoothEntity>,
        boothConfigs: List<BoothPaperRollConfigEntity>
    ): AdminPaperStockSummary {
        val adminAssignments = assignments.filter { it.adminId == adminId }.sortedByDescending { it.createdAt }
        val adminDistributions = distributions.filter { it.adminId == adminId }.sortedByDescending { it.createdAt }
        val totalAssigned = adminAssignments.sumOf { it.quantityRolls }
        val totalDistributed = adminAssignments.sumOf { it.distributedRolls.coerceIn(0, it.quantityRolls) }
        val availableRolls = (totalAssigned - totalDistributed).coerceAtLeast(0)
        val totalAssignedCost = adminAssignments.sumOf { it.totalCost }
        val distributedCost = adminAssignments.sumOf { it.distributedStockCost }
        val remainingStockCost = adminAssignments.sumOf { it.remainingStockCost }
        val weightedAvgCost = if (totalAssigned > 0) totalAssignedCost / totalAssigned.toDouble() else 0.0

        val adminBoothIds = booths.filter { it.adminId == adminId }.map { it.id }.toSet()
        val adminBoothConfigs = boothConfigs.filter { it.boothId in adminBoothIds || it.adminId == adminId }

        var consumedRollsSum = 0.0
        var consumedCostSum = 0.0
        adminBoothConfigs.forEach { cfg ->
            if (cfg.rollLengthCm > 0.0 && cfg.totalConsumedCm > 0.0) {
                val cRolls = cfg.totalConsumedCm / cfg.rollLengthCm
                val effectiveUnitCost = if (cfg.unitCostPerRoll > 0.0) cfg.unitCostPerRoll else weightedAvgCost
                consumedRollsSum += cRolls
                consumedCostSum += cRolls * effectiveUnitCost
            }
        }

        return AdminPaperStockSummary(
            adminId = adminId,
            adminName = adminName,
            isExternalAdmin = isExternalAdmin,
            totalAssignedRolls = totalAssigned,
            totalDistributedRolls = totalDistributed,
            availableRollsToDistribute = availableRolls,
            weightedAvgUnitCost = roundMoney(weightedAvgCost),
            totalAssignedCost = roundMoney(totalAssignedCost),
            distributedCost = roundMoney(distributedCost),
            remainingStockCost = roundMoney(remainingStockCost),
            actualConsumedRollsInBooths = roundRolls(consumedRollsSum),
            actualConsumedCostInBooths = roundMoney(consumedCostSum),
            assignments = adminAssignments,
            distributions = adminDistributions
        )
    }

    /**
     * Evaluates internal corporate paper roll inventory and real pro-rated consumption cost
     * (Gastos Operativos Corporativos Internos) exclusively for Internal Corporate Administrators
     * and Internal Corporate Booths (strictly excluding External/Rental SaaS accounts).
     */
    fun computeCorporateInternalPaperCostSummary(
        users: List<UserEntity>,
        booths: List<BoothEntity>,
        boothConfigs: List<BoothPaperRollConfigEntity>,
        assignments: List<AdminPaperRollAssignmentEntity>,
        distributions: List<AdminPaperRollDistributionLogEntity>
    ): CorporateInternalPaperCostSummary {
        val commissionAdminIds = users
            .filter { it.roleEnum == UserRole.ADMINISTRATOR && it.compEnum == CompensationType.PERCENTAGE }
            .map { it.id }
            .toSet()
        val internalAdmins = users.filter {
            it.roleEnum == UserRole.ADMINISTRATOR && !it.isExternalRental && it.compEnum != CompensationType.PERCENTAGE
        }
        val internalAdminIds = internalAdmins.map { it.id }.toSet()
        val internalAssignments = assignments.filter {
            !it.isExternalAdmin &&
                it.assignedByRole != UserRole.ADMINISTRATOR.name &&
                it.adminId !in commissionAdminIds &&
                (it.adminId in internalAdminIds || internalAdminIds.isEmpty())
        }

        val adminMap = internalAdmins.associateBy { it.id }.toMutableMap()
        val summaries = mutableListOf<AdminPaperStockSummary>()
        val coveredAdminIds = mutableSetOf<String>()

        internalAdmins.forEach { admin ->
            coveredAdminIds.add(admin.id)
            summaries.add(
                computeAdminPaperStockSummary(
                    adminId = admin.id,
                    adminName = admin.fullName,
                    isExternalAdmin = false,
                    assignments = internalAssignments,
                    distributions = distributions,
                    booths = booths.filter { !it.isExternalRental && it.adminId !in commissionAdminIds },
                    boothConfigs = boothConfigs
                )
            )
        }
        // Include any historical internal assignment whose admin user is no longer in list
        internalAssignments
            .groupBy { it.adminId }
            .forEach { (aid, list) ->
                if (aid !in coveredAdminIds) {
                    val sample = list.first()
                    summaries.add(
                        computeAdminPaperStockSummary(
                            adminId = aid,
                            adminName = adminMap[aid]?.fullName ?: sample.adminName,
                            isExternalAdmin = false,
                            assignments = internalAssignments,
                            distributions = distributions,
                            booths = booths.filter { !it.isExternalRental && it.adminId !in commissionAdminIds },
                            boothConfigs = boothConfigs
                        )
                    )
                }
            }

        val totalAssigned = summaries.sumOf { it.totalAssignedRolls }
        val totalDistributed = summaries.sumOf { it.totalDistributedRolls }
        val totalInAdminStock = summaries.sumOf { it.availableRollsToDistribute }
        val totalAssignedCost = summaries.sumOf { it.totalAssignedCost }
        val totalDistributedCost = summaries.sumOf { it.distributedCost }
        val totalInAdminStockCost = summaries.sumOf { it.remainingStockCost }
        val avgUnitCost = if (totalAssigned > 0) totalAssignedCost / totalAssigned.toDouble() else 0.0

        // Only include internal fixed-salary booths (commission admins cover rolls from their own commission)
        val internalBoothIds = booths
            .filter { !it.isExternalRental && it.adminId !in commissionAdminIds }
            .map { it.id }
            .toSet()
        val adminAvgCostLookup = summaries.associate { it.adminId to it.weightedAvgUnitCost }
        var totalConsumedRolls = 0.0
        var totalConsumedCost = 0.0
        boothConfigs
            .filter { it.boothId in internalBoothIds }
            .forEach { cfg ->
                if (cfg.rollLengthCm > 0.0 && cfg.totalConsumedCm > 0.0) {
                    val cRolls = cfg.totalConsumedCm / cfg.rollLengthCm
                    val effectiveCost = when {
                        cfg.unitCostPerRoll > 0.0 -> cfg.unitCostPerRoll
                        (adminAvgCostLookup[cfg.adminId] ?: 0.0) > 0.0 -> adminAvgCostLookup[cfg.adminId] ?: 0.0
                        else -> avgUnitCost
                    }
                    totalConsumedRolls += cRolls
                    totalConsumedCost += cRolls * effectiveCost
                }
            }

        return CorporateInternalPaperCostSummary(
            internalAdminsCount = summaries.size,
            totalAssignedRolls = totalAssigned,
            totalDistributedRolls = totalDistributed,
            totalInAdminStockRolls = totalInAdminStock,
            totalAssignedInventoryCost = roundMoney(totalAssignedCost),
            totalDistributedCost = roundMoney(totalDistributedCost),
            totalInAdminStockCost = roundMoney(totalInAdminStockCost),
            totalConsumedRolls = roundRolls(totalConsumedRolls),
            totalConsumedPaperCost = roundMoney(totalConsumedCost),
            averageUnitCostPerRoll = roundMoney(avgUnitCost),
            perAdminSummaries = summaries.sortedByDescending { it.availableRollsToDistribute }
        )
    }

    fun roundCm(value: Double): Double = (value * 10.0).roundToInt() / 10.0

    fun roundRolls(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    fun roundMoney(value: Double): Double = (value * 100.0).roundToInt() / 100.0
}
