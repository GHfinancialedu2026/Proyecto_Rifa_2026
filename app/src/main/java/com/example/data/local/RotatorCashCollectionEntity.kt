package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class RotatorCollectionStatus(
    val labelEs: String,
    val shortLabelEs: String
) {
    PENDING_ROTATOR_PAYMENT("Pendiente de Pago (Requerida por Admin)", "Pendiente"),
    PAYMENT_SENT_PENDING_CONFIRM("Pago Enviado (Por Confirmar Admin)", "Por Confirmar"),
    PAID("Pagada al Administrador", "Pagada")
}

enum class RotatorExpenseDiscountCategory(val labelEs: String) {
    FOOD("Comida"),
    TRANSPORT("Transporte"),
    RECHARGE("Recarga"),
    OTHER("Otros")
}

data class RotatorInvoiceExpenseDiscount(
    val id: String = UUID.randomUUID().toString(),
    val category: RotatorExpenseDiscountCategory,
    val amount: Double,
    val detail: String = ""
)

/**
 * Audit & billing record linking an Administrator and a Rotator ("Cobro Rotador" / "Facturación Rotador").
 * Supports:
 * - Admin directly receiving cash (`PAID`)
 * - Admin sending a payment invoice to the Rotator (`PENDING_ROTATOR_PAYMENT`)
 * - Automatic commission deduction when the Rotator is on PERCENTAGE compensation
 * - Rotator adding expense discounts (Comida, Transporte, Recarga, Otros) & modifying delivery amount
 * - Rotator paying an invoice or submitting live Caja cash (`PAYMENT_SENT_PENDING_CONFIRM`)
 * - Admin confirming payment receipt (`PAID`)
 *
 * Persisted in `prueba2_secure_ledger.db` for internal corporate operations and in
 * `prueba2_external_collections.db` for external rental isolation.
 */
@Entity(tableName = "rotator_cash_collections")
data class RotatorCashCollectionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val collectionFolio: String,
    val tenantId: String,
    val isExternalRental: Boolean = false,
    val storagePartition: String = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
    val adminId: String,
    val adminName: String,
    val rotatorId: String,
    val rotatorName: String,
    val rotatorUsername: String = "",
    /** Comma-separated booth IDs covered in this rotator collection. */
    val boothIdsCsv: String = "",
    /** Human-readable summary of booth names covered in this collection. */
    val boothNamesSummary: String = "",
    /** Total distinct (boothId, drawId, dateKey) draws included in this handover. */
    val includedDrawsCount: Int = 0,
    /** Comma-separated `boothId|drawId|dateKey` keys included in this collection. */
    val includedDrawKeysCsv: String = "",
    /**
     * Structured lines separated by `\n`:
     * `dateKey|displayDate|boothId|boothName|drawId|drawName|ticketCount|sales|prizesPaid|net`
     */
    val includedDrawDetailsCsv: String = "",
    /** Exact ticket folio UUIDs of rotator sales settled by this collection (prevents double collection). */
    val collectedSaleFoliosCsv: String = "",
    /** Exact winning ticket folio UUIDs paid by the rotator settled by this collection. */
    val collectedPaidPrizeFoliosCsv: String = "",
    /**
     * Structured lines separated by `\n` for paid winning tickets deducted in this handover:
     * `shortFolio|drawDateDisplay|drawName|boothName|winningNumber|betAmount|prizePaidAmount`
     */
    val paidPrizeDetailsCsv: String = "",
    val totalSoldTicketsCount: Int = 0,
    val paidWinningTicketsCount: Int = 0,
    val voidedTicketsCount: Int = 0,
    val voidedTicketsAmount: Double = 0.0,
    val totalSales: Double = 0.0,
    val totalPrizesPaid: Double = 0.0,
    /** Signed final net amount to deliver after prizes paid, automatic commission, rotator expense discounts, and any rotator delivery adjustment. */
    val netCollectedAmount: Double = 0.0,
    /** Positive cash inflow received by the assigned Administrator. */
    val adminCashInflowAmount: Double = 0.0,
    /** Cash outflow if prizes/deductions exceeded sales and Admin reimbursed the difference. */
    val adminCashOutflowAmount: Double = 0.0,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    /** Workflow status: PENDING_ROTATOR_PAYMENT, PAYMENT_SENT_PENDING_CONFIRM, or PAID (default for legacy). */
    val collectionStatus: String = RotatorCollectionStatus.PAID.name,
    val rotatorPaidAt: Long? = null,
    val rotatorPaidByUserId: String = "",
    val rotatorPaidByName: String = "",
    val adminConfirmedAt: Long? = null,
    val adminConfirmedByUserId: String = "",
    val adminConfirmedByName: String = "",
    /** Rotator compensation snapshot when invoice was generated (PERCENTAGE vs FIXED). */
    val rotatorCompensationType: String = CompensationType.FIXED.name,
    val commissionPct: Double = 0.0,
    /** Automatic commission deduction applied when Rotator is on PERCENTAGE compensation. */
    val commissionDeductionAmount: Double = 0.0,
    /** Base net amount = totalSales - totalPrizesPaid - commissionDeductionAmount (before Rotator expense discounts). */
    val baseNetBeforeRotatorDiscounts: Double = 0.0,
    /**
     * Structured lines separated by `\n`:
     * `id|categoryName|amount|detail`
     */
    val rotatorExpenseDiscountsCsv: String = "",
    val rotatorExpenseDiscountTotal: Double = 0.0,
    /** Non-null when the Rotator explicitly modified their delivered cash amount upon paying the invoice. */
    val rotatorModifiedDeliveryAmount: Double? = null,
    val rotatorDeliveryModificationNote: String = ""
) {
    val collectionStatusEnum: RotatorCollectionStatus
        get() = runCatching { RotatorCollectionStatus.valueOf(collectionStatus) }
            .getOrDefault(RotatorCollectionStatus.PAID)

    val rotatorCompensationTypeEnum: CompensationType
        get() = CompensationType.entries.firstOrNull { it.name == rotatorCompensationType }
            ?: CompensationType.FIXED

    val isPaid: Boolean
        get() = collectionStatusEnum == RotatorCollectionStatus.PAID

    val isPendingRotatorPayment: Boolean
        get() = collectionStatusEnum == RotatorCollectionStatus.PENDING_ROTATOR_PAYMENT

    val isAwaitingAdminConfirm: Boolean
        get() = collectionStatusEnum == RotatorCollectionStatus.PAYMENT_SENT_PENDING_CONFIRM

    val parsedExpenseDiscounts: List<RotatorInvoiceExpenseDiscount>
        get() = parseExpenseDiscounts(rotatorExpenseDiscountsCsv)

    val effectiveBaseNetBeforeDiscounts: Double
        get() = if (kotlin.math.abs(baseNetBeforeRotatorDiscounts) > 0.005 ||
            kotlin.math.abs(commissionDeductionAmount) > 0.005 ||
            kotlin.math.abs(rotatorExpenseDiscountTotal) > 0.005 ||
            rotatorModifiedDeliveryAmount != null
        ) {
            baseNetBeforeRotatorDiscounts
        } else {
            totalSales - totalPrizesPaid
        }

    val collectedSaleFolioSet: Set<String>
        get() = collectedSaleFoliosCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()

    val collectedPaidPrizeFolioSet: Set<String>
        get() = collectedPaidPrizeFoliosCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()

    val includedDrawKeySet: Set<Triple<String, String, String>>
        get() = includedDrawKeysCsv
            .split(",")
            .mapNotNull { token ->
                val parts = token.trim().split("|")
                if (parts.size == 3 && parts.all { it.isNotBlank() }) {
                    Triple(parts[0], parts[1], parts[2])
                } else null
            }
            .toSet()

    companion object {
        fun encodeExpenseDiscounts(items: List<RotatorInvoiceExpenseDiscount>): String =
            items.filter { it.amount > 0.0 }.joinToString("\n") { item ->
                val safeDetail = item.detail.trim().replace("|", "-").replace("\n", " ")
                "${item.id}|${item.category.name}|${"%.2f".format(java.util.Locale.US, item.amount)}|$safeDetail"
            }

        fun parseExpenseDiscounts(csv: String): List<RotatorInvoiceExpenseDiscount> {
            if (csv.isBlank()) return emptyList()
            return csv.split("\n").mapNotNull { line ->
                val p = line.split("|")
                if (p.size >= 3) {
                    val cat = RotatorExpenseDiscountCategory.entries.firstOrNull { it.name == p[1].trim() }
                        ?: RotatorExpenseDiscountCategory.OTHER
                    val amt = p[2].trim().toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) {
                        RotatorInvoiceExpenseDiscount(
                            id = p[0].trim().ifBlank { UUID.randomUUID().toString() },
                            category = cat,
                            amount = amt,
                            detail = p.getOrNull(3)?.trim().orEmpty()
                        )
                    } else null
                } else null
            }
        }
    }
}

/**
 * Immutable audit record saved whenever an Administrator deletes a generated Rotator invoice,
 * restoring the included finished draws/folios back to pending while preserving complete audit history.
 */
@Entity(tableName = "deleted_rotator_cash_collections")
data class DeletedRotatorCashCollectionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val auditFolio: String,
    val originalCollectionId: String,
    val originalCollectionFolio: String,
    val tenantId: String,
    val isExternalRental: Boolean = false,
    val storagePartition: String = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
    val adminId: String,
    val adminName: String,
    val rotatorId: String,
    val rotatorName: String,
    val rotatorUsername: String = "",
    val boothNamesSummary: String = "",
    val includedDrawsCount: Int = 0,
    val includedDrawDetailsCsv: String = "",
    val totalSales: Double = 0.0,
    val totalPrizesPaid: Double = 0.0,
    val commissionPct: Double = 0.0,
    val commissionDeductionAmount: Double = 0.0,
    val rotatorExpenseDiscountTotal: Double = 0.0,
    val rotatorExpenseDiscountsCsv: String = "",
    val netCollectedAmount: Double = 0.0,
    val previousStatus: String = RotatorCollectionStatus.PENDING_ROTATOR_PAYMENT.name,
    val deletedByUserId: String,
    val deletedByName: String,
    val deletedByRole: String,
    val deletionReason: String,
    val originalCreatedAt: Long,
    val deletedAt: Long = System.currentTimeMillis()
) {
    val previousStatusEnum: RotatorCollectionStatus
        get() = runCatching { RotatorCollectionStatus.valueOf(previousStatus) }
            .getOrDefault(RotatorCollectionStatus.PENDING_ROTATOR_PAYMENT)
}
