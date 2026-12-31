package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Full custody and anti-fraud reversal lifecycle for unpaid winning ticket prizes ("Premios Pendientes por Pagar")
 * from already-collected draws that an Administrator requires back from a Seller on a collection invoice.
 */
enum class ReclaimedPrizeCustodyStatus(val labelEs: String) {
    /** Added by Administrator to a collection invoice not yet paid by the Seller. */
    PENDING_SELLER_PAYMENT("Factura Pendiente de Pago"),

    /** Paid/accepted by Seller; retained by the Administrator until transferred to General Caja or reversed. */
    HELD_BY_ADMIN("Retenido por el Administrador"),

    /** Transferred by Administrator to General Caja / Finance custody. */
    HELD_BY_CAJA("En Departamento de Caja"),

    /** Caja submitted a reversal request to Management / Owner to disburse funds back to the Administrator. */
    REVERSAL_REQUESTED_BY_CAJA("Solicitud Reversión a Gerencia/Dueño"),

    /** Strictly authorized by Management or Owner; cash released from Caja back to Administrator custody. */
    REVERSAL_AUTHORIZED_BY_EXEC("Autorizado — En Manos de Admin"),

    /** Administrator generated an independent return invoice awaiting Seller receipt confirmation. */
    RETURN_INVOICE_PENDING_SELLER_CONFIRM("Factura Devolución — Por Confirmar Vendedor"),

    /** Administrator delivered the reversed prize cash back to the Seller (confirmed). */
    RETURNED_TO_SELLER("Revertido y Entregado al Vendedor"),

    /** Seller paid the winning ticket out of pocket and discounted it on a subsequent collection invoice. */
    SETTLED_VIA_SELLER_DISCOUNT("Descontado por Vendedor en Factura");

    /** True while the Seller does NOT physically hold the cash for this winning ticket. */
    val sellerLacksCash: Boolean
        get() = this != RETURNED_TO_SELLER && this != SETTLED_VIA_SELLER_DISCOUNT

    /** True while this reclaimed prize can be discounted by Seller once they pay the ticket out of pocket. */
    val eligibleForSellerDiscountAfterPayout: Boolean
        get() = this == HELD_BY_ADMIN || this == HELD_BY_CAJA || this == REVERSAL_REQUESTED_BY_CAJA

    /** True when the Administrator can directly issue an independent return invoice (not yet delivered to Caja, or already authorized back by Management/Owner). */
    val canAdminIssueReturnInvoice: Boolean
        get() = this == HELD_BY_ADMIN || this == REVERSAL_AUTHORIZED_BY_EXEC
}

/**
 * Persistent accounting record for an unpaid winning ticket prize from an already-collected draw
 * that was required from the Seller by the Administrator on a collection invoice.
 * Stored in `prueba2_secure_ledger.db` for internal corporate operations and physically isolated
 * in `prueba2_external_collections.db` for external rental users.
 */
@Entity(tableName = "reclaimed_pending_prizes")
data class ReclaimedPendingPrizeEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val isExternalRental: Boolean = false,
    val storagePartition: String = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
    val ticketFolioUuid: String,
    val shortFolio: String,
    val qrCodeHash: String = "",
    val drawId: String,
    val drawName: String,
    val drawDateKey: String,
    val drawDateDisplay: String,
    val winningNumber: String,
    val boothId: String,
    val boothCode: String = "",
    val boothName: String,
    val sellerId: String,
    val sellerName: String,
    val adminId: String,
    val adminName: String,
    val sourceInvoiceId: String,
    val sourceInvoiceFolio: String,
    val prizeAmount: Double,
    val status: String = ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT.name,
    val requestedByCajaUserId: String = "",
    val requestedByCajaUserName: String = "",
    val reversalRequestedAt: Long? = null,
    val reversalRequestReason: String = "",
    val authorizedByExecUserId: String = "",
    val authorizedByExecUserName: String = "",
    val authorizedByExecRole: String = "",
    val reversalAuthorizedAt: Long? = null,
    val reversalDecisionNote: String = "",
    val returnedToSellerAt: Long? = null,
    val returnedToSellerByAdminId: String = "",
    val returnedToSellerByAdminName: String = "",
    val discountedInInvoiceId: String = "",
    val discountedInInvoiceFolio: String = "",
    val discountedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val statusEnum: ReclaimedPrizeCustodyStatus
        get() = ReclaimedPrizeCustodyStatus.entries.firstOrNull { it.name == status }
            ?: ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT
}

enum class ReclaimedPrizeReturnInvoiceStatus(
    val labelEs: String,
    val shortLabelEs: String
) {
    PENDING_SELLER_CONFIRM("Pendiente Confirmación Vendedor", "Por Confirmar"),
    CONFIRMED_BY_SELLER("Confirmada por Vendedor (Devuelto)", "Confirmada"),
    CANCELLED_BY_ADMIN("Anulada por Administrador", "Anulada")
}

/**
 * Independent auditable invoice generated when an Administrator reverses/returns a previously
 * required unpaid winning prize back to the Seller (with Seller notification & confirmation).
 * Stored in `prueba2_secure_ledger.db` (internal corporate) or `prueba2_external_collections.db` (external rental).
 */
@Entity(tableName = "reclaimed_prize_return_invoices")
data class ReclaimedPrizeReturnInvoiceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val returnInvoiceFolio: String,
    val tenantId: String,
    val isExternalRental: Boolean = false,
    val storagePartition: String = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
    val reclaimedPrizeId: String,
    val sourceCollectionInvoiceId: String,
    val sourceCollectionInvoiceFolio: String,
    val ticketFolioUuid: String,
    val shortFolio: String,
    val winningNumber: String,
    val drawId: String,
    val drawName: String,
    val drawDateKey: String,
    val drawDateDisplay: String,
    val boothId: String,
    val boothCode: String = "",
    val boothName: String,
    val sellerId: String,
    val sellerName: String,
    val adminId: String,
    val adminName: String,
    val prizeAmount: Double,
    val previousCustodyStatus: String = ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN.name,
    val status: String = ReclaimedPrizeReturnInvoiceStatus.PENDING_SELLER_CONFIRM.name,
    val reasonNote: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val sellerConfirmedAt: Long? = null,
    val sellerConfirmedByUserId: String = "",
    val sellerConfirmedByName: String = "",
    val sellerConfirmationNote: String = "",
    val adminConfirmationAcknowledged: Boolean = false,
    val cancelledAt: Long? = null,
    val cancelledByUserId: String = "",
    val cancelledByName: String = "",
    val cancellationReason: String = "",
    val updatedAt: Long = System.currentTimeMillis()
) {
    val statusEnum: ReclaimedPrizeReturnInvoiceStatus
        get() = ReclaimedPrizeReturnInvoiceStatus.entries.firstOrNull { it.name == status }
            ?: ReclaimedPrizeReturnInvoiceStatus.PENDING_SELLER_CONFIRM

    val previousCustodyStatusEnum: ReclaimedPrizeCustodyStatus
        get() = ReclaimedPrizeCustodyStatus.entries.firstOrNull { it.name == previousCustodyStatus }
            ?: ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN

    val isPendingSellerConfirm: Boolean
        get() = statusEnum == ReclaimedPrizeReturnInvoiceStatus.PENDING_SELLER_CONFIRM

    val isConfirmedBySeller: Boolean
        get() = statusEnum == ReclaimedPrizeReturnInvoiceStatus.CONFIRMED_BY_SELLER

    val isCancelled: Boolean
        get() = statusEnum == ReclaimedPrizeReturnInvoiceStatus.CANCELLED_BY_ADMIN
}
