package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.repository.CollectionInvoiceEngine
import com.example.data.repository.DeletedPendingInvoiceReport
import java.util.UUID

/**
 * Immutable persisted audit record created whenever an Administrator (or Executive) deletes
 * an unpaid (`PENDING_COLLECTION`) collection invoice.
 *
 * Stored in `prueba2_secure_ledger.db` for internal corporate operations and in
 * `prueba2_external_collections.db` for external rental isolation, enabling full search,
 * date-range filtering, and report reprinting from the Administrator's "Fact GenPend" menu.
 */
@Entity(tableName = "deleted_collection_invoices")
data class DeletedCollectionInvoiceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val reportFolio: String,
    val invoiceId: String,
    val invoiceFolio: String,
    val tenantId: String,
    val isExternalRental: Boolean = false,
    val storagePartition: String = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
    val adminId: String,
    val adminName: String,
    val boothId: String,
    val boothCode: String = "",
    val boothName: String,
    val sellerId: String = "",
    val sellerName: String,
    val sellerCompensationLabel: String = "",
    val pendingDrawsCount: Int = 0,
    val includedDrawsSummary: String = "",
    val includedDrawDetailsCsv: String = "",
    val totalSales: Double = 0.0,
    val totalPrizes: Double = 0.0,
    val sellerCommissionAmount: Double = 0.0,
    val adminDiscountAmount: Double = 0.0,
    val adminDiscountDetail: String = "",
    val reclaimedPendingPrizesAmount: Double = 0.0,
    val reclaimedPendingPrizesCount: Int = 0,
    val reclaimedPendingPrizeFoliosCsv: String = "",
    val adminNegativeCoverAmount: Double = 0.0,
    val finalPayableAmount: Double = 0.0,
    val revertedDiscountsCount: Int = 0,
    val revertedDiscountsTotal: Double = 0.0,
    val revertedReclaimedPrizesCount: Int = 0,
    val revertedReclaimedPrizesTotal: Double = 0.0,
    val restoredDrawsCount: Int = 0,
    val deletedByUserId: String,
    val deletedByName: String,
    val deletedByRole: String,
    val deletionReason: String = "",
    val invoiceCreatedAt: Long,
    val deletedAt: Long = System.currentTimeMillis()
) {
    val deletedByRoleEnum: UserRole
        get() = UserRole.entries.firstOrNull { it.name == deletedByRole } ?: UserRole.ADMINISTRATOR

    fun toReport(): DeletedPendingInvoiceReport = DeletedPendingInvoiceReport(
        reportFolio = reportFolio,
        deletedAt = deletedAt,
        deletedByUserId = deletedByUserId,
        deletedByName = deletedByName,
        deletedByRole = deletedByRoleEnum,
        deletionReason = deletionReason,
        invoiceFolio = invoiceFolio,
        isExternalRental = isExternalRental,
        invoiceCreatedAt = invoiceCreatedAt,
        boothId = boothId,
        boothCode = boothCode,
        boothName = boothName,
        sellerName = sellerName,
        adminName = adminName,
        sellerCompensationLabel = sellerCompensationLabel,
        pendingDrawsCount = pendingDrawsCount,
        includedDrawsSummary = includedDrawsSummary,
        drawDetails = CollectionInvoiceEngine.parseDrawDetails(includedDrawDetailsCsv),
        totalSales = totalSales,
        totalPrizes = totalPrizes,
        sellerCommissionAmount = sellerCommissionAmount,
        adminDiscountAmount = adminDiscountAmount,
        adminDiscountDetail = adminDiscountDetail,
        reclaimedPendingPrizesAmount = reclaimedPendingPrizesAmount,
        reclaimedPendingPrizesCount = reclaimedPendingPrizesCount,
        reclaimedPendingPrizeFoliosCsv = reclaimedPendingPrizeFoliosCsv,
        adminNegativeCoverAmount = adminNegativeCoverAmount,
        finalPayableAmount = finalPayableAmount,
        revertedDiscountsCount = revertedDiscountsCount,
        revertedDiscountsTotal = revertedDiscountsTotal,
        revertedReclaimedPrizesCount = revertedReclaimedPrizesCount,
        revertedReclaimedPrizesTotal = revertedReclaimedPrizesTotal,
        restoredDrawsCount = restoredDrawsCount
    )
}
