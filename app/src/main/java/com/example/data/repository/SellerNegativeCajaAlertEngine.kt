package com.example.data.repository

import com.example.data.local.*
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Structured snapshot of a Seller's negative Caja balance detected immediately after
 * a winning number is declared, including the exact cash needed from the Administrator
 * to cover prize payouts AND the seller's percentage earnings.
 */
data class SellerNegativeCajaFinding(
    val tenantId: String,
    val boothId: String,
    val boothCode: String,
    val boothName: String,
    val adminId: String,
    val sellerId: String,
    val sellerName: String,
    val drawName: String,
    val drawDateKey: String,
    val winningNumber: String,
    val totalPendingSales: Double,
    val totalPendingPrizes: Double,
    val sellerCompensationType: CompensationType,
    val sellerCommissionPct: Double,
    val sellerCommissionAmount: Double,
    val rawBalanceAfterCommission: Double,
    val requiredCashAmount: Double
) {
    /** Formatted structured Spanish priority message persisted in FraudAnomalyAlertEntity. */
    fun buildPriorityAlertMessage(): String {
        val boothLabel = if (boothCode.isNotBlank()) "$boothName ($boothCode)" else boothName
        val commissionText = if (sellerCompensationType == CompensationType.PERCENTAGE) {
            "Ganancia por porcentaje (${"%.1f".format(Locale.US, sellerCommissionPct)}%): ${formatNetCordobas(sellerCommissionAmount)}"
        } else {
            "Ganancia por porcentaje: C$ 0 (Salario Fijo)"
        }
        return "SALDO NEGATIVO EN CAJA • Vendedor: $sellerName • Puesto: $boothLabel • " +
            "Sorteo: $drawName ($drawDateKey) Ganador Nº $winningNumber. " +
            "Balance actual: -${formatNetCordobas(abs(rawBalanceAfterCommission))}. " +
            "Requiere aporte urgente de ${formatNetCordobas(requiredCashAmount)} para pagar los premios y cubrir su ganancia por porcentaje. " +
            "[Ventas Caja: ${formatNetCordobas(totalPendingSales)} | " +
            "Premios por pagar: ${formatNetCordobas(totalPendingPrizes)} | " +
            "$commissionText]"
    }
}

/**
 * Pure deterministic engine implementing the General Rule:
 * Whenever a winning number is declared (or modified), analyze each affected Seller's
 * current uncollected Caja balance (`CollectionInvoiceEngine.buildBoothOverview`).
 * If the Seller's Caja balance is negative (< 0), produce a CRITICAL priority alert
 * for the booth's assigned Administrator detailing the negative balance and the cash
 * required to pay prizes and the Seller's percentage earnings.
 */
object SellerNegativeCajaAlertEngine {

    const val ALERT_CATEGORY_SELLER_NEGATIVE_CAJA = "SELLER_NEGATIVE_CAJA_PRIORITY"
    const val SEVERITY_CRITICAL = "CRITICAL"

    private fun roundMoney(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    data class EvaluationResult(
        val negativeFindings: List<SellerNegativeCajaFinding>,
        val recoveredBoothIds: Set<String>
    )

    fun evaluateSellersAfterWinningDeclaration(
        tenantId: String,
        declaredDrawName: String,
        declaredDateKey: String,
        declaredWinningNumber: String,
        targetBoothIds: Set<String>? = null,
        users: List<UserEntity>,
        draws: List<DrawEntity>,
        booths: List<BoothEntity>,
        tickets: List<TicketSaleEntity>,
        dailyRegistry: List<DailyDrawRegistryEntity>,
        persistedFinishedRecords: List<FinishedDrawRecordEntity>,
        invoices: List<CollectionInvoiceEntity>,
        rotatorCashCollections: List<RotatorCashCollectionEntity>,
        winningNumberSales: List<WinningNumberSaleEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): EvaluationResult {
        val cleanWin = declaredWinningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        val tenantBooths = booths.filter { b ->
            b.tenantId == tenantId &&
                (targetBoothIds == null || b.id in targetBoothIds)
        }
        val tenantDraws = draws.filter { it.tenantId == tenantId }
        val tenantRegistry = dailyRegistry.filter { it.tenantId == tenantId }
        val tenantFinished = persistedFinishedRecords.filter { it.tenantId == tenantId }

        val findings = mutableListOf<SellerNegativeCajaFinding>()
        val recoveredBoothIds = mutableSetOf<String>()

        tenantBooths.forEach { booth ->
            val overview = CollectionInvoiceEngine.buildBoothOverview(
                booth = booth,
                tenantId = tenantId,
                users = users,
                draws = tenantDraws,
                booths = booths,
                tickets = tickets,
                dailyRegistry = tenantRegistry,
                persistedFinishedRecords = tenantFinished,
                invoices = invoices.filter { it.tenantId == tenantId },
                serverNowMillis = serverNowMillis,
                timeZone = timeZone,
                rotatorCashCollections = rotatorCashCollections.filter { it.tenantId == tenantId },
                winningNumberSales = winningNumberSales
            )

            if (overview.isNegativeBalance && overview.requiredNegativeCoverAmount > 0.005) {
                findings.add(
                    SellerNegativeCajaFinding(
                        tenantId = tenantId,
                        boothId = booth.id,
                        boothCode = booth.displayBoothCode,
                        boothName = booth.name,
                        adminId = booth.adminId,
                        sellerId = booth.assignedSellerId,
                        sellerName = overview.sellerDisplayName,
                        drawName = declaredDrawName,
                        drawDateKey = declaredDateKey,
                        winningNumber = cleanWin,
                        totalPendingSales = roundMoney(overview.totalPendingSales),
                        totalPendingPrizes = roundMoney(overview.totalPendingPrizes),
                        sellerCompensationType = overview.sellerCompensationType,
                        sellerCommissionPct = overview.sellerCommissionPct,
                        sellerCommissionAmount = roundMoney(overview.sellerCommissionAmount),
                        rawBalanceAfterCommission = roundMoney(overview.rawBalanceAfterCommission),
                        requiredCashAmount = roundMoney(overview.requiredNegativeCoverAmount)
                    )
                )
            } else {
                recoveredBoothIds.add(booth.id)
            }
        }

        return EvaluationResult(
            negativeFindings = findings.sortedByDescending { it.requiredCashAmount },
            recoveredBoothIds = recoveredBoothIds
        )
    }

    /**
     * Finds the negative-balance payout invoice (`isNegativeBalance == true` or Admin cash outflow/cover > 0)
     * generated for this alert's booth to send cash to the Seller for prize payouts & commission.
     * Matches invoices for the same tenant and booth created at or after the alert (5s clock tolerance).
     */
    fun findCoveringPayoutInvoiceForAlert(
        alert: FraudAnomalyAlertEntity,
        invoices: List<CollectionInvoiceEntity>
    ): CollectionInvoiceEntity? {
        if (alert.category != ALERT_CATEGORY_SELLER_NEGATIVE_CAJA) return null
        return invoices
            .filter { inv ->
                inv.tenantId == alert.tenantId &&
                    inv.boothId == alert.boothId &&
                    (inv.isNegativeBalance || inv.adminNegativeCoverAmount > 0.005 || inv.adminCashOutflowAmount > 0.005) &&
                    inv.createdAt >= alert.createdAt - 5_000L
            }
            .maxByOrNull { it.createdAt }
    }

    /**
     * True once the Administrator has generated the payout invoice sending money to the Seller
     * for this negative-Caja alert, unlocking manual closing ("Cerrar Alerta") by the Administrator.
     */
    fun canAdminCloseNegativeCajaAlert(
        alert: FraudAnomalyAlertEntity,
        invoices: List<CollectionInvoiceEntity>
    ): Boolean = findCoveringPayoutInvoiceForAlert(alert, invoices) != null

    /**
     * Live structured view model for displaying each active solid-red alert cleanly in the UI,
     * combining the persisted alert metadata with live BoothCollectionOverview figures if available.
     */
    data class LiveNegativeCajaAlertCardData(
        val alert: FraudAnomalyAlertEntity,
        val boothName: String,
        val boothCode: String,
        val sellerName: String,
        val liveOverview: BoothCollectionOverview?
    )
}
