package com.example.data.repository

import com.example.data.local.*
import com.example.security.SecurityConstants
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/**
 * Repository governing the full Seller ↔ Administrator ↔ Caja/Finanzas collection invoice workflow,
 * enforcing strict physical storage isolation:
 * - Internal corporate invoices → `prueba2_secure_ledger.db` ([AppDao])
 * - External rental invoices → `prueba2_external_collections.db` ([ExternalCollectionDao])
 */
class CollectionInvoiceRepository(
    private val baseRepo: Prueba2Repository,
    private val externalDao: ExternalCollectionDao
) {
    private val internalDao get() = baseRepo.dao
    private val cryptoVault get() = baseRepo.cryptoVault

    val allInternalCollectionInvoices: Flow<List<CollectionInvoiceEntity>> =
        internalDao.observeAllCollectionInvoices()

    val allExternalCollectionInvoices: Flow<List<CollectionInvoiceEntity>> =
        externalDao.observeAllExternalCollectionInvoices()

    val allInternalReclaimedPrizes: Flow<List<ReclaimedPendingPrizeEntity>> =
        internalDao.observeAllReclaimedPendingPrizes()

    val allExternalReclaimedPrizes: Flow<List<ReclaimedPendingPrizeEntity>> =
        externalDao.observeAllExternalReclaimedPendingPrizes()

    val allInternalReclaimedPrizeReturnInvoices: Flow<List<ReclaimedPrizeReturnInvoiceEntity>> =
        internalDao.observeAllReclaimedPrizeReturnInvoices()

    val allExternalReclaimedPrizeReturnInvoices: Flow<List<ReclaimedPrizeReturnInvoiceEntity>> =
        externalDao.observeAllExternalReclaimedPrizeReturnInvoices()

    val allInternalCollectionInvoiceDiscounts: Flow<List<CollectionInvoiceDiscountEntity>> =
        internalDao.observeAllCollectionInvoiceDiscounts()

    val allExternalCollectionInvoiceDiscounts: Flow<List<CollectionInvoiceDiscountEntity>> =
        externalDao.observeAllExternalCollectionInvoiceDiscounts()

    val allInternalRotatorCashCollections: Flow<List<RotatorCashCollectionEntity>> =
        internalDao.observeAllRotatorCashCollections()

    val allExternalRotatorCashCollections: Flow<List<RotatorCashCollectionEntity>> =
        externalDao.observeAllExternalRotatorCashCollections()

    val allInternalDeletedCollectionInvoices: Flow<List<DeletedCollectionInvoiceEntity>> =
        internalDao.observeAllDeletedCollectionInvoices()

    val allExternalDeletedCollectionInvoices: Flow<List<DeletedCollectionInvoiceEntity>> =
        externalDao.observeAllExternalDeletedCollectionInvoices()

    val allInternalDeletedRotatorCashCollections: Flow<List<DeletedRotatorCashCollectionEntity>> =
        internalDao.observeAllDeletedRotatorCashCollections()

    val allExternalDeletedRotatorCashCollections: Flow<List<DeletedRotatorCashCollectionEntity>> =
        externalDao.observeAllExternalDeletedRotatorCashCollections()

    private fun isExternalScope(
        tenantId: String,
        isExternalFlag: Boolean
    ): Boolean = isExternalFlag || tenantId != SecurityConstants.TENANT_INTERNAL

    private suspend fun persistInvoice(invoice: CollectionInvoiceEntity) {
        if (isExternalScope(invoice.tenantId, invoice.isExternalRental)) {
            externalDao.upsertExternalCollectionInvoice(
                invoice.copy(
                    isExternalRental = true,
                    storagePartition = CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED
                )
            )
        } else {
            internalDao.upsertCollectionInvoice(
                invoice.copy(
                    isExternalRental = false,
                    storagePartition = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL
                )
            )
        }
    }

    private suspend fun persistInvoices(invoices: List<CollectionInvoiceEntity>) {
        val external = invoices.filter { isExternalScope(it.tenantId, it.isExternalRental) }
            .map { it.copy(isExternalRental = true, storagePartition = CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED) }
        val internal = invoices.filter { !isExternalScope(it.tenantId, it.isExternalRental) }
            .map { it.copy(isExternalRental = false, storagePartition = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL) }
        if (external.isNotEmpty()) externalDao.upsertExternalCollectionInvoices(external)
        if (internal.isNotEmpty()) internalDao.upsertCollectionInvoices(internal)
    }

    private suspend fun findInvoiceById(id: String, isExternalHint: Boolean): CollectionInvoiceEntity? {
        return if (isExternalHint) {
            externalDao.getExternalCollectionInvoiceById(id) ?: internalDao.getCollectionInvoiceById(id)
        } else {
            internalDao.getCollectionInvoiceById(id) ?: externalDao.getExternalCollectionInvoiceById(id)
        }
    }

    private suspend fun persistReclaimedPrize(item: ReclaimedPendingPrizeEntity) {
        if (isExternalScope(item.tenantId, item.isExternalRental)) {
            externalDao.upsertExternalReclaimedPendingPrize(
                item.copy(
                    isExternalRental = true,
                    storagePartition = CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED
                )
            )
        } else {
            internalDao.upsertReclaimedPendingPrize(
                item.copy(
                    isExternalRental = false,
                    storagePartition = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL
                )
            )
        }
    }

    private suspend fun persistReturnInvoice(item: ReclaimedPrizeReturnInvoiceEntity) {
        if (isExternalScope(item.tenantId, item.isExternalRental)) {
            externalDao.upsertExternalReclaimedPrizeReturnInvoice(
                item.copy(
                    isExternalRental = true,
                    storagePartition = CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED
                )
            )
        } else {
            internalDao.upsertReclaimedPrizeReturnInvoice(
                item.copy(
                    isExternalRental = false,
                    storagePartition = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL
                )
            )
        }
    }

    private suspend fun findReturnInvoiceById(
        id: String,
        isExternalHint: Boolean
    ): ReclaimedPrizeReturnInvoiceEntity? {
        return if (isExternalHint) {
            externalDao.getExternalReclaimedPrizeReturnInvoiceById(id)
                ?: internalDao.getReclaimedPrizeReturnInvoiceById(id)
        } else {
            internalDao.getReclaimedPrizeReturnInvoiceById(id)
                ?: externalDao.getExternalReclaimedPrizeReturnInvoiceById(id)
        }
    }

    private suspend fun persistReclaimedPrizes(items: List<ReclaimedPendingPrizeEntity>) {
        val external = items.filter { isExternalScope(it.tenantId, it.isExternalRental) }
            .map { it.copy(isExternalRental = true, storagePartition = CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED) }
        val internal = items.filter { !isExternalScope(it.tenantId, it.isExternalRental) }
            .map { it.copy(isExternalRental = false, storagePartition = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL) }
        if (external.isNotEmpty()) externalDao.upsertExternalReclaimedPendingPrizes(external)
        if (internal.isNotEmpty()) internalDao.upsertReclaimedPendingPrizes(internal)
    }

    private suspend fun persistInvoiceDiscounts(items: List<CollectionInvoiceDiscountEntity>) {
        if (items.isEmpty()) return
        val external = items.filter { isExternalScope(it.tenantId, it.isExternalRental) }
            .map { it.copy(isExternalRental = true, storagePartition = CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED) }
        val internal = items.filter { !isExternalScope(it.tenantId, it.isExternalRental) }
            .map { it.copy(isExternalRental = false, storagePartition = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL) }
        if (external.isNotEmpty()) externalDao.upsertExternalCollectionInvoiceDiscounts(external)
        if (internal.isNotEmpty()) internalDao.upsertCollectionInvoiceDiscounts(internal)
    }

    private suspend fun findInvoiceDiscountById(id: String, isExternalHint: Boolean): CollectionInvoiceDiscountEntity? {
        return if (isExternalHint) {
            externalDao.getExternalCollectionInvoiceDiscountById(id) ?: internalDao.getCollectionInvoiceDiscountById(id)
        } else {
            internalDao.getCollectionInvoiceDiscountById(id) ?: externalDao.getExternalCollectionInvoiceDiscountById(id)
        }
    }

    private suspend fun persistSingleInvoiceDiscount(item: CollectionInvoiceDiscountEntity) {
        if (isExternalScope(item.tenantId, item.isExternalRental)) {
            externalDao.upsertExternalCollectionInvoiceDiscount(
                item.copy(isExternalRental = true, storagePartition = CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED)
            )
        } else {
            internalDao.upsertCollectionInvoiceDiscount(
                item.copy(isExternalRental = false, storagePartition = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL)
            )
        }
    }

    private suspend fun deleteSingleInvoiceDiscount(item: CollectionInvoiceDiscountEntity) {
        if (isExternalScope(item.tenantId, item.isExternalRental)) {
            externalDao.deleteExternalCollectionInvoiceDiscountById(item.id)
        } else {
            internalDao.deleteCollectionInvoiceDiscountById(item.id)
        }
    }

    private suspend fun getAllDiscountsForScope(isExternal: Boolean, tenantId: String): List<CollectionInvoiceDiscountEntity> {
        val list = if (isExternal) {
            externalDao.observeAllExternalCollectionInvoiceDiscounts().first()
        } else {
            internalDao.observeAllCollectionInvoiceDiscounts().first()
        }
        return list.filter { it.tenantId == tenantId }
    }

    private fun buildDiscountEntitiesFromDrafts(
        invoice: CollectionInvoiceEntity,
        drafts: List<InvoiceDiscountDraft>,
        detailedBy: UserEntity,
        serverNowMillis: Long,
        timeZone: TimeZone
    ): List<CollectionInvoiceDiscountEntity> {
        val dateKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        return drafts.filter { it.amount > 0.005 }.map { item ->
            CollectionInvoiceDiscountEntity(
                tenantId = invoice.tenantId,
                isExternalRental = invoice.isExternalRental,
                storagePartition = invoice.storagePartition,
                invoiceId = invoice.id,
                invoiceFolio = invoice.invoiceFolio,
                discountDateKey = dateKey,
                discountDateMillis = serverNowMillis,
                discountType = item.type.name,
                discountTypeLabel = item.type.labelEs,
                amount = item.amount,
                detail = item.detail.trim().ifBlank { item.type.labelEs },
                boothId = invoice.boothId,
                boothCode = invoice.boothCode,
                boothName = invoice.boothName,
                adminId = invoice.adminId,
                adminName = invoice.adminName,
                sellerId = invoice.sellerId,
                sellerName = invoice.sellerName,
                detailedByUserId = detailedBy.id,
                detailedByName = detailedBy.fullName,
                detailedByRole = detailedBy.roleEnum.name,
                createdAt = serverNowMillis
            )
        }
    }

    private suspend fun findReclaimedPrizeById(id: String, isExternalHint: Boolean): ReclaimedPendingPrizeEntity? {
        return if (isExternalHint) {
            externalDao.getExternalReclaimedPendingPrizeById(id) ?: internalDao.getReclaimedPendingPrizeById(id)
        } else {
            internalDao.getReclaimedPendingPrizeById(id) ?: externalDao.getExternalReclaimedPendingPrizeById(id)
        }
    }

    private suspend fun findReclaimedPrizesByInvoice(invoiceId: String, isExternalHint: Boolean): List<ReclaimedPendingPrizeEntity> {
        return if (isExternalHint) {
            externalDao.getExternalReclaimedPendingPrizesByInvoice(invoiceId)
                .ifEmpty { internalDao.getReclaimedPendingPrizesByInvoice(invoiceId) }
        } else {
            internalDao.getReclaimedPendingPrizesByInvoice(invoiceId)
                .ifEmpty { externalDao.getExternalReclaimedPendingPrizesByInvoice(invoiceId) }
        }
    }

    private suspend fun findReclaimedPrizesByFolio(folioUuid: String, isExternalHint: Boolean): List<ReclaimedPendingPrizeEntity> {
        val primary = if (isExternalHint) {
            externalDao.getExternalReclaimedPendingPrizesByFolio(folioUuid)
        } else {
            internalDao.getReclaimedPendingPrizesByFolio(folioUuid)
        }
        return primary.ifEmpty {
            if (isExternalHint) internalDao.getReclaimedPendingPrizesByFolio(folioUuid)
            else externalDao.getExternalReclaimedPendingPrizesByFolio(folioUuid)
        }
    }

    private suspend fun syncTicketReclaimStatus(
        folioUuid: String,
        status: ReclaimedPrizeCustodyStatus,
        adminName: String,
        invoiceFolio: String,
        reclaimedAt: Long?,
        updatedAt: Long
    ) {
        internalDao.updateTicketPrizeReclaimStatus(
            folioUuid = folioUuid,
            reclaimed = status.sellerLacksCash,
            status = status.name,
            adminName = adminName,
            invoiceFolio = invoiceFolio,
            reclaimedAt = reclaimedAt
        )
        internalDao.updateWinningNumberSalePrizeReclaimStatus(
            folioUuid = folioUuid,
            reclaimed = status.sellerLacksCash,
            status = status.name,
            adminName = adminName,
            invoiceFolio = invoiceFolio,
            reclaimedAt = reclaimedAt,
            updatedAt = updatedAt
        )
    }

    /**
     * Step 1: Administrator generates a collection invoice for a selected booth's pending draws.
     * - Automatically deducts Seller's % commission if Seller is under [CompensationType.PERCENTAGE].
     * - If balance after commission is negative, Administrator provides [adminNegativeCoverAmount]
     *   (>= abs(rawBalance)) so the invoice closes at C$ 0.00 and Seller confirms receiving that cash.
     */
    suspend fun generateCollectionInvoice(
        actor: UserEntity,
        overview: BoothCollectionOverview,
        adminNegativeCoverAmount: Double = 0.0,
        selectedReclaimedPrizes: List<PendingPayoutInCollectedDrawTicket> = emptyList(),
        adminDiscounts: List<InvoiceDiscountDraft> = emptyList(),
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<CollectionInvoiceEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo el Administrador o Gerencia/Dueño puede generar facturas de cobro."))
        }
        val booth = overview.booth
        if (actor.roleEnum == UserRole.ADMINISTRATOR && booth.adminId != actor.id) {
            return Result.failure(SecurityException("Solo puede generar facturas para puestos asignados a su usuario."))
        }
        // General Rule: Only draws strictly in PENDING status (by date & draw) are added to the invoice,
        // regardless of whether they were sold by the assigned Seller or a Rotator.
        val strictlyPendingDraws = overview.pendingDraws.filter {
            it.collectionStatus == CajaDrawCollectionStatus.PENDING
        }
        val distinctSelectedPrizes = selectedReclaimedPrizes.distinctBy { it.folioUuid }

        if (strictlyPendingDraws.isEmpty() && distinctSelectedPrizes.isEmpty()) {
            return Result.failure(IllegalStateException("Este puesto no tiene sorteos pendientes ni premios pendientes seleccionados por requerir."))
        }
        if (overview.activeOpenInvoice != null) {
            return Result.failure(
                IllegalStateException(
                    "Ya existe una factura activa (${overview.activeOpenInvoice.invoiceFolio} • ${overview.activeOpenInvoice.statusEnum.adminLabelEs}) para este puesto."
                )
            )
        }

        val isExt = isExternalScope(
            tenantId = booth.tenantId,
            isExternalFlag = booth.isExternalRental || actor.isExternalRental
        )

        // Prevent duplicate reclamation of any winning ticket already actively held/required
        for (prizeTicket in distinctSelectedPrizes) {
            val existingReclaims = findReclaimedPrizesByFolio(prizeTicket.folioUuid, isExternalHint = isExt)
            if (existingReclaims.any { it.statusEnum.sellerLacksCash }) {
                return Result.failure(
                    IllegalStateException(
                        "El boleto ganador ${prizeTicket.shortFolio} (#${prizeTicket.winningNumber}) ya fue requerido anteriormente por el Administrador."
                    )
                )
            }
        }

        val pendingTotalSales = strictlyPendingDraws.sumOf { it.totalSales }
        val pendingTotalPrizes = strictlyPendingDraws.sumOf { it.totalPrize }
        val pendingSellerOwnSales = strictlyPendingDraws.sumOf { it.sellerOwnSales }
        val pendingSellerOwnPrizes = strictlyPendingDraws.sumOf { it.sellerOwnPrize }
        val pendingRotatorSales = strictlyPendingDraws.sumOf { it.rotatorSales }
        val pendingRotatorPrizesPaid = strictlyPendingDraws.sumOf { it.rotatorPrizesPaid }
        val pendingRotatorPrizesAssumedBySeller = strictlyPendingDraws.sumOf { it.rotatorPrizesAssumedBySeller }
        val pendingRotatorPrizesAssumedDetail = CollectionInvoiceEngine.buildRotatorPrizesAssumedDetail(strictlyPendingDraws)
        val pendingRotatorNetMovement = strictlyPendingDraws.sumOf { it.rotatorNetMovement }
        val pendingRotatorDetail = CollectionInvoiceEngine.buildRotatorMovementDetail(
            rotatorRows = strictlyPendingDraws.filter { it.hasRotatorActivity },
            rotatorSales = pendingRotatorSales,
            rotatorPrizesPaid = pendingRotatorPrizesPaid,
            rotatorNetMovement = pendingRotatorNetMovement
        )
        // Strict rule: For commission-based sellers, commission is calculated ONLY on Seller's own sales (omitting Rotator draws/sales)
        val pendingCommissionAmount = CollectionInvoiceEngine.computeSellerCommissionDeduction(
            totalSales = pendingSellerOwnSales,
            compensationType = overview.sellerCompensationType,
            commissionPct = overview.sellerCommissionPct
        )

        // Automatic Loan Deduction Rule (Commission Sellers Only):
        // If a commission seller has active approved loans with unpaid installments due TODAY or OVERDUE,
        // deduct full installment(s) directly from their generated commission ONLY when commission >= installment amount.
        // Never apply partial deductions when generated commission is less than the pending installment.
        val resolvedSellerId = overview.assignedSeller?.id?.ifBlank { booth.assignedSellerId } ?: booth.assignedSellerId
        val loanDeductionPlan = if (!isExt &&
            overview.sellerCompensationType == CompensationType.PERCENTAGE &&
            resolvedSellerId.isNotBlank() &&
            pendingCommissionAmount > 0.005
        ) {
            val allLoans = internalDao.observeAllInternalLoans().first()
                .filter { it.tenantId == booth.tenantId }
            val allMovements = internalDao.observeAllHrLoanFundMovements().first()
                .filter { it.tenantId == booth.tenantId }
            val allReceipts = internalDao.observeAllPayrollReceipts().first()
                .filter { it.tenantId == booth.tenantId }
            HrLoanEngine.evaluateCommissionLoanInstallmentDeduction(
                sellerId = resolvedSellerId,
                compensationType = overview.sellerCompensationType,
                grossCommissionAmount = pendingCommissionAmount,
                loans = allLoans,
                movements = allMovements,
                receipts = allReceipts,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        } else {
            CommissionLoanDeductionPlan(
                grossCommissionAmount = pendingCommissionAmount,
                netSellerCommissionAfterLoan = pendingCommissionAmount
            )
        }
        val automaticLoanDeductionAmount = loanDeductionPlan.totalDeductedAmount
        val automaticLoanDeductionDetail = loanDeductionPlan.summaryDetail
        val effectiveNetSellerCommission = (pendingCommissionAmount - automaticLoanDeductionAmount).coerceAtLeast(0.0)

        val validAdminDiscounts = adminDiscounts.filter { it.amount > 0.005 }
        val currentYearMonth = BoothMonthlyUtilitiesEngine.yearMonthKeyOf(serverNowMillis, timeZone)
        val existingScopeDiscounts = if (validAdminDiscounts.any { BoothMonthlyUtilitiesEngine.isUtilityType(it.type) }) {
            getAllDiscountsForScope(isExternal = isExt, tenantId = booth.tenantId)
        } else {
            emptyList()
        }
        val dupUtilityErr = BoothMonthlyUtilitiesEngine.validateNoDuplicateUtilityDrafts(
            drafts = validAdminDiscounts,
            boothId = booth.id,
            boothName = booth.name,
            existingDiscounts = existingScopeDiscounts,
            yearMonthKey = currentYearMonth,
            timeZone = timeZone
        )
        if (dupUtilityErr != null) {
            return Result.failure(IllegalStateException(dupUtilityErr))
        }
        val adminDiscountTotal = validAdminDiscounts.sumOf { it.amount }
        val adminDiscountDetailSummary = CollectionInvoiceEngine.formatDiscountDraftsSummary(validAdminDiscounts)

        val reclaimedPrizesTotal = distinctSelectedPrizes.sumOf { it.prizeAmount.coerceAtLeast(0.0) }
        val rawPendingBalance = pendingTotalSales -
            pendingTotalPrizes -
            effectiveNetSellerCommission -
            pendingRotatorNetMovement +
            reclaimedPrizesTotal -
            adminDiscountTotal
        val isPendingNegative = rawPendingBalance < -0.005
        val requiredNegativeCover = if (isPendingNegative) kotlin.math.abs(rawPendingBalance) else 0.0
        // Strict accounting rule: when balance is negative, Admin must deliver the EXACT negative amount to Seller
        val effectiveCover = if (isPendingNegative) requiredNegativeCover else 0.0

        val settlement = CollectionInvoiceEngine.calculateSettlement(
            totalSales = pendingTotalSales,
            totalPrizes = pendingTotalPrizes,
            sellerCommissionAmount = pendingCommissionAmount,
            adminNegativeCoverAmount = effectiveCover,
            sellerDiscountAmount = 0.0,
            reclaimedPendingPrizesAmount = reclaimedPrizesTotal,
            adminDiscountAmount = adminDiscountTotal,
            rotatorMovementDeductionAmount = pendingRotatorNetMovement,
            loanInstallmentDeductionAmount = automaticLoanDeductionAmount
        )

        val suffix = UUID.randomUUID().toString().replace("-", "").take(4)
        val folio = CollectionInvoiceEngine.buildInvoiceFolio(
            serverNowMillis = serverNowMillis,
            boothCode = booth.displayBoothCode,
            sequenceSuffix = suffix
        )
        val drawsSummary = if (strictlyPendingDraws.isNotEmpty()) {
            strictlyPendingDraws.take(4).joinToString(", ") {
                "${it.drawName} (${it.shortDisplayDate})"
            } + if (strictlyPendingDraws.size > 4) " +${strictlyPendingDraws.size - 4} más" else ""
        } else {
            "Requerimiento de ${distinctSelectedPrizes.size} premio(s) pendiente(s) de pago"
        }

        val reclaimedFoliosCsv = distinctSelectedPrizes.joinToString(", ") {
            "${it.shortFolio} (#${it.winningNumber})"
        }

        val invoice = CollectionInvoiceEntity(
            invoiceFolio = folio,
            tenantId = booth.tenantId,
            isExternalRental = isExt,
            storagePartition = if (isExt) {
                CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED
            } else {
                CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL
            },
            adminId = booth.adminId.ifBlank { actor.id },
            adminName = actor.fullName,
            boothId = booth.id,
            boothCode = booth.displayBoothCode,
            boothName = booth.name,
            sellerId = resolvedSellerId,
            sellerName = overview.sellerDisplayName,
            sellerCompensationType = overview.sellerCompensationType.name,
            sellerCommissionPct = overview.sellerCommissionPct,
            lastCollectedDrawDate = overview.lastCollectedDrawDate,
            lastCollectedDrawName = overview.lastCollectedDrawName,
            pendingDrawsCount = strictlyPendingDraws.size,
            includedDrawsSummary = drawsSummary,
            includedDrawKeysCsv = CollectionInvoiceEngine.encodeDrawKeys(strictlyPendingDraws),
            includedDrawDetailsCsv = CollectionInvoiceEngine.encodeDrawDetails(strictlyPendingDraws),
            totalSales = settlement.totalSales,
            totalPrizes = settlement.totalPrizes,
            sellerCommissionAmount = settlement.sellerCommissionAmount,
            reclaimedPendingPrizesAmount = settlement.reclaimedPendingPrizesAmount,
            reclaimedPendingPrizesCount = distinctSelectedPrizes.size,
            reclaimedPendingPrizeFoliosCsv = reclaimedFoliosCsv,
            rawBalanceAfterCommission = settlement.rawBalanceAfterCommission,
            isNegativeBalance = isPendingNegative,
            adminNegativeCoverAmount = settlement.adminNegativeCoverAmount,
            adminDiscountAmount = settlement.adminDiscountAmount,
            adminDiscountDetail = adminDiscountDetailSummary,
            sellerOwnSales = pendingSellerOwnSales,
            rotatorSalesAmount = pendingRotatorSales,
            rotatorPrizesPaidAmount = pendingRotatorPrizesPaid,
            rotatorMovementDeductionAmount = settlement.rotatorMovementDeductionAmount,
            rotatorMovementDetail = pendingRotatorDetail,
            sellerOwnPrizes = pendingSellerOwnPrizes,
            rotatorPrizesAssumedBySellerAmount = pendingRotatorPrizesAssumedBySeller,
            rotatorPrizesAssumedDetail = pendingRotatorPrizesAssumedDetail,
            loanInstallmentDeductionAmount = settlement.loanInstallmentDeductionAmount,
            loanInstallmentDeductionDetail = automaticLoanDeductionDetail,
            sellerDiscountAmount = 0.0,
            sellerDiscountDetail = "",
            finalPayableAmount = settlement.finalPayableAmount,
            adminCashInflowAmount = settlement.adminCashInflowAmount,
            adminCashOutflowAmount = settlement.adminCashOutflowAmount,
            cashDirection = settlement.cashDirection.name,
            status = CollectionInvoiceStatus.PENDING_COLLECTION.name,
            createdAt = serverNowMillis
        )

        persistInvoice(invoice)

        // Automatically record each deducted loan installment against the seller's active loan(s)
        if (!isExt && loanDeductionPlan.hasDeductionApplied) {
            val latestLoanById = mutableMapOf<String, InternalLoanEntity>()
            loanDeductionPlan.deductedInstallments.forEachIndexed { idx, item ->
                val currentLoan = latestLoanById[item.loan.id] ?: item.loan
                if (currentLoan.remainingBalance > 0.01) {
                    val paymentKind = if (
                        currentLoan.repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY &&
                        item.capitalAmount > 0.005
                    ) {
                        LoanPaymentKind.FULL_PAYOFF
                    } else {
                        LoanPaymentKind.PERIODIC_INSTALLMENT
                    }
                    val payResult = baseRepo.recordLoanPayment(
                        actor = actor,
                        loan = currentLoan,
                        paymentKind = paymentKind,
                        capitalAmount = item.capitalAmount,
                        interestAmount = item.interestAmount,
                        periodLabel = "Cuota #${item.installmentNumber}/${item.totalInstallments} • Fac. ${invoice.invoiceFolio}",
                        notes = "Deducción automática de comisión en factura ${invoice.invoiceFolio} (${booth.name}) • Venc. ${item.dueDateLabel}",
                        serverNowMillis = serverNowMillis + (idx * 5L),
                        timeZone = timeZone,
                        allowAdminCollectionDeduction = true
                    )
                    payResult.getOrNull()?.let { receipt ->
                        latestLoanById[item.loan.id] = receipt.loan
                    }
                }
            }
        }

        if (validAdminDiscounts.isNotEmpty()) {
            persistInvoiceDiscounts(
                buildDiscountEntitiesFromDrafts(
                    invoice = invoice,
                    drafts = validAdminDiscounts,
                    detailedBy = actor,
                    serverNowMillis = serverNowMillis,
                    timeZone = timeZone
                )
            )
        }

        if (distinctSelectedPrizes.isNotEmpty()) {
            val reclaimedRecords = distinctSelectedPrizes.map { p ->
                ReclaimedPendingPrizeEntity(
                    tenantId = booth.tenantId,
                    isExternalRental = isExt,
                    storagePartition = invoice.storagePartition,
                    ticketFolioUuid = p.folioUuid,
                    shortFolio = p.shortFolio,
                    qrCodeHash = p.qrCodeHash,
                    drawId = p.drawId,
                    drawName = p.drawName,
                    drawDateKey = p.drawDateKey,
                    drawDateDisplay = p.drawDateDisplay,
                    winningNumber = p.winningNumber,
                    boothId = booth.id,
                    boothCode = booth.displayBoothCode,
                    boothName = booth.name,
                    sellerId = invoice.sellerId,
                    sellerName = invoice.sellerName,
                    adminId = invoice.adminId,
                    adminName = invoice.adminName,
                    sourceInvoiceId = invoice.id,
                    sourceInvoiceFolio = invoice.invoiceFolio,
                    prizeAmount = p.prizeAmount,
                    status = ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT.name,
                    createdAt = serverNowMillis,
                    updatedAt = serverNowMillis
                )
            }
            persistReclaimedPrizes(reclaimedRecords)
            reclaimedRecords.forEach { rec ->
                syncTicketReclaimStatus(
                    folioUuid = rec.ticketFolioUuid,
                    status = ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT,
                    adminName = rec.adminName,
                    invoiceFolio = invoice.invoiceFolio,
                    reclaimedAt = serverNowMillis,
                    updatedAt = serverNowMillis
                )
            }
        }

        if (!isExt) {
            val loanAuditSuffix = if (invoice.loanInstallmentDeductionAmount > 0.005) {
                ", Ded. Cuota Préstamo de Com. +C$ ${"%.2f".format(invoice.loanInstallmentDeductionAmount)} (${invoice.loanInstallmentDeductionDetail})"
            } else ""
            baseRepo.recordAudit(
                tenantId = booth.tenantId,
                actor = actor,
                action = "COLLECTION_INVOICE_GENERATED",
                entityType = "CollectionInvoice",
                entityId = invoice.id,
                plainDetails = "Factura ${invoice.invoiceFolio} generada para ${booth.name} (${invoice.sellerName}): ${invoice.pendingDrawsCount} sorteos, Ventas C$ ${"%.2f".format(invoice.totalSales)}, Premios C$ ${"%.2f".format(invoice.totalPrizes)}, Prem. Pend. Req. +C$ ${"%.2f".format(invoice.reclaimedPendingPrizesAmount)} (${invoice.reclaimedPendingPrizesCount}), Com. -C$ ${"%.2f".format(invoice.sellerCommissionAmount)}$loanAuditSuffix, Aporte Neg. C$ ${"%.2f".format(invoice.adminNegativeCoverAmount)}, Total C$ ${"%.2f".format(invoice.finalPayableAmount)}."
            )
        }
        return Result.success(invoice)
    }

    /**
     * Step 2: Seller opens the invoice notification in Seller Caja, optionally adds discounts
     * (e.g., rent) with mandatory detail text, reviews commission deduction (or confirms receipt
     * of Admin's cash for negative-balance zeroed invoices), and taps "Pagar Factura".
     *
     * Side effects:
     * - Updates EVERY draw included in the invoice to `COLLECTED` ("Cobrado") in `finished_draw_records`
     *   and marks matching booth tickets as `SETTLED`.
     * - Transitions invoice to [CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM]:
     *   Seller sees "Pendiente por Confirmar"; Administrator sees "Enviado el Pago" with "Aceptar Pago".
     */
    /**
     * Allows a Seller/Rotator to propose one or more discounts on a pending collection invoice.
     * Because adding a discount modifies the original invoice amount, the invoice is NOT paid:
     * instead it transitions to [CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW] so the
     * Administrator receives a priority alert and can accept or delete each discount before
     * resending the updated invoice back to the Seller for payment.
     */
    suspend fun sellerSubmitInvoiceDiscountForValidation(
        seller: UserEntity,
        invoiceId: String,
        newManualDiscounts: List<InvoiceDiscountDraft>,
        newDiscountedReclaimedPrizeIds: List<String> = emptyList(),
        sellerManualDiscountType: InvoiceDiscountType? = null,
        discountDetail: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<CollectionInvoiceEntity> {
        val isExtHint = isExternalScope(seller.tenantId, seller.isExternalRental)
        val existing = findInvoiceById(invoiceId, isExternalHint = isExtHint)
            ?: return Result.failure(IllegalArgumentException("Factura no encontrada."))

        if (existing.statusEnum != CollectionInvoiceStatus.PENDING_COLLECTION) {
            return Result.failure(
                IllegalStateException(
                    "Esta factura no puede modificarse en su estado actual (${existing.statusEnum.sellerLabelEs})."
                )
            )
        }
        if (seller.roleEnum.isStandardSeller) {
            val isSellerAssigned = existing.sellerId == seller.id || seller.assignedBoothId == existing.boothId
            val booth = internalDao.getBoothById(existing.boothId)
            val matchesBooth = booth?.assignedSellerId == seller.id
            if (!isSellerAssigned && !matchesBooth) {
                val activeRotators = internalDao.getRotatorBoothAssignmentsByTenant(seller.tenantId)
                val isCoveringRotator = activeRotators.any {
                    it.boothId == existing.boothId && it.rotatorId == seller.id && it.status == "ACTIVE"
                }
                if (!isCoveringRotator) {
                    return Result.failure(SecurityException("No está autorizado para modificar facturas de este puesto."))
                }
            }
        }

        val alreadyApprovedReclaimedIds = existing.sellerDiscountedReclaimedPrizeIdsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

        // Validate newly selected paid reclaimed prizes (do NOT settle them yet until Seller actually pays!)
        val validNewPrizes = mutableListOf<ReclaimedPendingPrizeEntity>()
        if (newDiscountedReclaimedPrizeIds.isNotEmpty()) {
            val tenantTickets = internalDao.observeTicketsByTenant(existing.tenantId).first()
            for (prizeId in newDiscountedReclaimedPrizeIds.distinct()) {
                if (prizeId in alreadyApprovedReclaimedIds) continue
                val rec = findReclaimedPrizeById(prizeId, isExternalHint = existing.isExternalRental)
                    ?: return Result.failure(IllegalArgumentException("El premio pendiente a descontar no fue encontrado."))
                val sameBooth = rec.boothId == existing.boothId ||
                    (existing.boothCode.isNotBlank() && rec.boothCode.equals(existing.boothCode, ignoreCase = true))
                if (!sameBooth) {
                    return Result.failure(SecurityException("El premio ${rec.shortFolio} no pertenece a este puesto."))
                }
                if (!rec.statusEnum.eligibleForSellerDiscountAfterPayout) {
                    return Result.failure(
                        IllegalStateException(
                            "El premio ${rec.shortFolio} no está disponible para descuento (${rec.statusEnum.labelEs})."
                        )
                    )
                }
                val folioTickets = tenantTickets.filter { it.ticketFolioUuid == rec.ticketFolioUuid && !it.isVoided }
                val isTicketPaid = folioTickets.any { it.isPrizePaid || it.prizePayoutStatusEnum == PrizePayoutStatus.PAID }
                if (!isTicketPaid) {
                    return Result.failure(
                        IllegalStateException(
                            "El boleto ganador ${rec.shortFolio} debe figurar como PAGADO al cliente antes de poder descontarlo en factura."
                        )
                    )
                }
                validNewPrizes += rec
            }
        }

        val validManualDrafts = newManualDiscounts.filter { it.amount > 0.005 }.map { draft ->
            val resolvedDetail = draft.detail.trim().ifBlank { discountDetail.trim() }.ifBlank { draft.type.labelEs }
            draft.copy(detail = resolvedDetail)
        }
        val reclaimedSum = validNewPrizes.sumOf { it.prizeAmount }
        val manualSum = validManualDrafts.sumOf { it.amount }
        val newTotalDiscount = CajaAdminCollectionEngine.roundMoney(reclaimedSum + manualSum)
        if (newTotalDiscount <= 0.005) {
            return Result.failure(IllegalArgumentException("Agregue al menos un descuento válido mayor a C$ 0.00 para enviar a validación."))
        }

        val effectiveUtilityDrafts = if (validManualDrafts.isNotEmpty()) {
            validManualDrafts
        } else if (manualSum > 0.005) {
            val resolvedType = sellerManualDiscountType ?: InvoiceDiscountType.inferFromText(discountDetail)
            listOf(InvoiceDiscountDraft(resolvedType, manualSum, discountDetail.trim().ifBlank { resolvedType.labelEs }))
        } else {
            emptyList()
        }
        if (effectiveUtilityDrafts.any { BoothMonthlyUtilitiesEngine.isUtilityType(it.type) }) {
            val currentYearMonth = BoothMonthlyUtilitiesEngine.yearMonthKeyOf(serverNowMillis, timeZone)
            val existingScopeDiscounts = getAllDiscountsForScope(
                isExternal = existing.isExternalRental,
                tenantId = existing.tenantId
            )
            val dupErr = BoothMonthlyUtilitiesEngine.validateNoDuplicateUtilityDrafts(
                drafts = effectiveUtilityDrafts,
                boothId = existing.boothId,
                boothName = existing.boothName,
                existingDiscounts = existingScopeDiscounts,
                yearMonthKey = currentYearMonth,
                timeZone = timeZone
            )
            if (dupErr != null) {
                return Result.failure(IllegalStateException(dupErr))
            }
        }

        // Persist each NEW proposed discount row flagged for Administrator review
        val dateKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val proposedDiscountEntities = buildList {
            validNewPrizes.forEach { prize ->
                add(
                    CollectionInvoiceDiscountEntity(
                        tenantId = existing.tenantId,
                        isExternalRental = existing.isExternalRental,
                        storagePartition = existing.storagePartition,
                        invoiceId = existing.id,
                        invoiceFolio = existing.invoiceFolio,
                        discountDateKey = dateKey,
                        discountDateMillis = serverNowMillis,
                        discountType = InvoiceDiscountType.PREMIO_PAGADO.name,
                        discountTypeLabel = InvoiceDiscountType.PREMIO_PAGADO.labelEs,
                        amount = CajaAdminCollectionEngine.roundMoney(prize.prizeAmount),
                        detail = "Premio pagado ${prize.shortFolio} (#${prize.winningNumber})",
                        boothId = existing.boothId,
                        boothCode = existing.boothCode,
                        boothName = existing.boothName,
                        adminId = existing.adminId,
                        adminName = existing.adminName,
                        sellerId = existing.sellerId,
                        sellerName = existing.sellerName,
                        detailedByUserId = seller.id,
                        detailedByName = seller.fullName,
                        detailedByRole = seller.roleEnum.name,
                        createdAt = serverNowMillis,
                        evaluationStatus = InvoiceDiscountEvaluationStatus.PENDING_REVIEW.name,
                        evaluatedByUserId = "",
                        evaluationNote = "${CollectionInvoiceEntity.SELLER_DISCOUNT_PENDING_ADMIN_MARKER}${CollectionInvoiceEntity.RECLAIMED_PRIZE_TAG_PREFIX}${prize.id}${CollectionInvoiceEntity.RECLAIMED_PRIZE_TAG_SUFFIX}"
                    )
                )
            }
            effectiveUtilityDrafts.forEach { draft ->
                add(
                    CollectionInvoiceDiscountEntity(
                        tenantId = existing.tenantId,
                        isExternalRental = existing.isExternalRental,
                        storagePartition = existing.storagePartition,
                        invoiceId = existing.id,
                        invoiceFolio = existing.invoiceFolio,
                        discountDateKey = dateKey,
                        discountDateMillis = serverNowMillis,
                        discountType = draft.type.name,
                        discountTypeLabel = draft.type.labelEs,
                        amount = CajaAdminCollectionEngine.roundMoney(draft.amount),
                        detail = draft.detail.trim().ifBlank { draft.type.labelEs },
                        boothId = existing.boothId,
                        boothCode = existing.boothCode,
                        boothName = existing.boothName,
                        adminId = existing.adminId,
                        adminName = existing.adminName,
                        sellerId = existing.sellerId,
                        sellerName = existing.sellerName,
                        detailedByUserId = seller.id,
                        detailedByName = seller.fullName,
                        detailedByRole = seller.roleEnum.name,
                        createdAt = serverNowMillis,
                        evaluationStatus = InvoiceDiscountEvaluationStatus.PENDING_REVIEW.name,
                        evaluatedByUserId = "",
                        evaluationNote = CollectionInvoiceEntity.SELLER_DISCOUNT_PENDING_ADMIN_MARKER
                    )
                )
            }
        }
        persistInvoiceDiscounts(proposedDiscountEntities)

        val combinedSellerDiscountAmount = CajaAdminCollectionEngine.roundMoney(existing.sellerDiscountAmount + newTotalDiscount)
        val proposedSummary = proposedDiscountEntities.joinToString(" | ") {
            "${it.discountTypeLabel}: ${formatNetCurrency("C$", it.amount)}"
        }
        val combinedDetail = listOf(existing.sellerDiscountDetail.trim(), proposedSummary)
            .filter { it.isNotBlank() }
            .joinToString(" | ")
        val combinedReclaimedIds = (alreadyApprovedReclaimedIds + validNewPrizes.map { it.id })
            .distinct()
            .joinToString(",")

        val settlement = CollectionInvoiceEngine.calculateSettlement(
            totalSales = existing.totalSales,
            totalPrizes = existing.totalPrizes,
            sellerCommissionAmount = existing.sellerCommissionAmount,
            adminNegativeCoverAmount = existing.adminNegativeCoverAmount,
            sellerDiscountAmount = combinedSellerDiscountAmount,
            reclaimedPendingPrizesAmount = existing.reclaimedPendingPrizesAmount,
            adminDiscountAmount = existing.adminDiscountAmount,
            rotatorMovementDeductionAmount = existing.rotatorMovementDeductionAmount,
            loanInstallmentDeductionAmount = existing.loanInstallmentDeductionAmount
        )

        val updated = existing.copy(
            sellerDiscountAmount = settlement.sellerDiscountAmount,
            sellerDiscountDetail = combinedDetail,
            sellerDiscountedReclaimedPrizeIdsCsv = combinedReclaimedIds,
            finalPayableAmount = settlement.finalPayableAmount,
            adminCashInflowAmount = settlement.adminCashInflowAmount,
            adminCashOutflowAmount = settlement.adminCashOutflowAmount,
            cashDirection = settlement.cashDirection.name,
            status = CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW.name
        )
        persistInvoice(updated)

        if (!updated.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = updated.tenantId,
                actor = seller,
                action = "COLLECTION_INVOICE_SELLER_DISCOUNT_SENT",
                entityType = "CollectionInvoice",
                entityId = updated.id,
                plainDetails = "Vendedor ${seller.fullName} envió descuento a validación del Administrador en factura ${updated.invoiceFolio} (${updated.boothName}): +C$ ${"%.2f".format(newTotalDiscount)} ($proposedSummary). Nuevo monto propuesto: C$ ${"%.2f".format(updated.finalPayableAmount)}."
            )
        }

        return Result.success(updated)
    }

    suspend fun sellerPayOrConfirmInvoice(
        seller: UserEntity,
        invoiceId: String,
        sellerDiscountAmount: Double,
        sellerDiscountDetail: String,
        confirmZeroNegativeReceipt: Boolean,
        discountedReclaimedPrizeIds: List<String> = emptyList(),
        sellerManualDiscountType: InvoiceDiscountType? = null,
        sellerManualDiscounts: List<InvoiceDiscountDraft> = emptyList(),
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<CollectionInvoiceEntity> {
        val isExtHint = isExternalScope(seller.tenantId, seller.isExternalRental)
        val existing = findInvoiceById(invoiceId, isExternalHint = isExtHint)
            ?: return Result.failure(IllegalArgumentException("Factura no encontrada."))

        if (existing.statusEnum == CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW) {
            return Result.failure(IllegalStateException("Esta factura tiene un descuento en validación por el Administrador. Espere a que sea aceptado o eliminado y reenviado."))
        }
        if (existing.statusEnum != CollectionInvoiceStatus.PENDING_COLLECTION) {
            return Result.failure(IllegalStateException("Esta factura ya fue procesada (${existing.statusEnum.sellerLabelEs})."))
        }
        if (seller.roleEnum.isStandardSeller) {
            val isSellerAssigned = existing.sellerId == seller.id || seller.assignedBoothId == existing.boothId
            val booth = internalDao.getBoothById(existing.boothId)
            val matchesBooth = booth?.assignedSellerId == seller.id
            if (!isSellerAssigned && !matchesBooth) {
                // Allow active assigned rotator covering this booth as well
                val activeRotators = internalDao.getRotatorBoothAssignmentsByTenant(seller.tenantId)
                val isCoveringRotator = activeRotators.any {
                    it.boothId == existing.boothId && it.rotatorId == seller.id && it.status == "ACTIVE"
                }
                if (!isCoveringRotator) {
                    return Result.failure(SecurityException("No está autorizado para pagar facturas de este puesto."))
                }
            }
        }

        // Enforce Admin discount validation gate: any NEW discount modifying the invoice amount
        // MUST go through `sellerSubmitInvoiceDiscountForValidation` first.
        val approvedSellerDiscountAmount = existing.sellerDiscountAmount.coerceAtLeast(0.0)
        val approvedReclaimedIds = existing.sellerDiscountedReclaimedPrizeIdsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        val hasNewManualDiscount = sellerManualDiscounts.any { it.amount > 0.005 }
        val hasNewReclaimedDiscount = discountedReclaimedPrizeIds.any { it !in approvedReclaimedIds }
        val hasHigherDiscountTotal = sellerDiscountAmount > approvedSellerDiscountAmount + 0.01
        if (hasNewManualDiscount || hasNewReclaimedDiscount || hasHigherDiscountTotal) {
            return Result.failure(
                IllegalStateException(
                    "Al agregar un descuento no puedes pagar directamente. Usa \"Enviar para Validar Descuento\" para que el Administrador apruebe o elimine el cambio."
                )
            )
        }

        // Resolve pre-approved paid reclaimed prizes (if Admin validated & accepted them earlier)
        val validDiscountedPrizes = mutableListOf<ReclaimedPendingPrizeEntity>()
        if (approvedReclaimedIds.isNotEmpty()) {
            for (prizeId in approvedReclaimedIds.distinct()) {
                val rec = findReclaimedPrizeById(prizeId, isExternalHint = existing.isExternalRental)
                if (rec != null && rec.statusEnum.eligibleForSellerDiscountAfterPayout) {
                    validDiscountedPrizes += rec
                }
            }
        }

        val cleanDiscount = approvedSellerDiscountAmount
        val cleanDetail = existing.sellerDiscountDetail.trim()
        if (existing.isNegativeBalance && !confirmZeroNegativeReceipt) {
            return Result.failure(
                IllegalArgumentException(
                    "Confirme que recibió el monto de C$ ${"%.2f".format(existing.adminNegativeCoverAmount)} entregado por el Administrador para dejar la factura en C$ 0.00."
                )
            )
        }

        val settlement = CollectionInvoiceEngine.calculateSettlement(
            totalSales = existing.totalSales,
            totalPrizes = existing.totalPrizes,
            sellerCommissionAmount = existing.sellerCommissionAmount,
            adminNegativeCoverAmount = existing.adminNegativeCoverAmount,
            sellerDiscountAmount = cleanDiscount,
            reclaimedPendingPrizesAmount = existing.reclaimedPendingPrizesAmount,
            adminDiscountAmount = existing.adminDiscountAmount,
            rotatorMovementDeductionAmount = existing.rotatorMovementDeductionAmount,
            loanInstallmentDeductionAmount = existing.loanInstallmentDeductionAmount
        )

        val updated = existing.copy(
            sellerDiscountAmount = settlement.sellerDiscountAmount,
            sellerDiscountDetail = cleanDetail,
            sellerDiscountedReclaimedPrizeIdsCsv = validDiscountedPrizes.joinToString(",") { it.id },
            finalPayableAmount = settlement.finalPayableAmount,
            adminCashInflowAmount = settlement.adminCashInflowAmount,
            adminCashOutflowAmount = settlement.adminCashOutflowAmount,
            cashDirection = settlement.cashDirection.name,
            status = CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM.name,
            sellerPaidAt = serverNowMillis,
            sellerPaidByUserId = seller.id,
            sellerPaidByName = seller.fullName,
            sellerConfirmedZeroReceipt = existing.isNegativeBalance && confirmZeroNegativeReceipt
        )

        persistInvoice(updated)

        // Mark any Admin-approved paid reclaimed prizes as settled now that Seller is actually paying
        if (validDiscountedPrizes.isNotEmpty()) {
            val settledPrizes = validDiscountedPrizes.map { rec ->
                rec.copy(
                    status = ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT.name,
                    discountedInInvoiceId = updated.id,
                    discountedInInvoiceFolio = updated.invoiceFolio,
                    discountedAt = serverNowMillis,
                    updatedAt = serverNowMillis
                )
            }
            persistReclaimedPrizes(settledPrizes)
            settledPrizes.forEach { rec ->
                syncTicketReclaimStatus(
                    folioUuid = rec.ticketFolioUuid,
                    status = ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT,
                    adminName = rec.adminName,
                    invoiceFolio = updated.invoiceFolio,
                    reclaimedAt = rec.createdAt,
                    updatedAt = serverNowMillis
                )
            }
        }

        // Transition any reclaimed pending prizes from already-collected draws attached to this invoice
        // immediately to HELD_BY_ADMIN ("Retenido por el Administrador") once the Seller accepts/pays.
        val invoiceReclaimedToRetain = findReclaimedPrizesByInvoice(updated.id, isExternalHint = updated.isExternalRental)
            .filter { it.statusEnum == ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT }
        if (invoiceReclaimedToRetain.isNotEmpty()) {
            val retainedByAdmin = invoiceReclaimedToRetain.map { rec ->
                rec.copy(
                    status = ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN.name,
                    updatedAt = serverNowMillis
                )
            }
            persistReclaimedPrizes(retainedByAdmin)
            retainedByAdmin.forEach { rec ->
                syncTicketReclaimStatus(
                    folioUuid = rec.ticketFolioUuid,
                    status = ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN,
                    adminName = rec.adminName,
                    invoiceFolio = rec.sourceInvoiceFolio,
                    reclaimedAt = rec.createdAt,
                    updatedAt = serverNowMillis
                )
            }
        }

        // Update ALL included draws in this invoice to COLLECTED ("Cobrado")
        markIncludedDrawsAsCollected(
            invoice = updated,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        if (!updated.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = updated.tenantId,
                actor = seller,
                action = "COLLECTION_INVOICE_SELLER_PAID",
                entityType = "CollectionInvoice",
                entityId = updated.id,
                plainDetails = "Vendedor ${seller.fullName} pagó/confirmó factura ${updated.invoiceFolio} (${updated.boothName}): ${updated.pendingDrawsCount} sorteos marcados COBRADO, Premios Pend. Retenidos por Admin: ${invoiceReclaimedToRetain.size} (+C$ ${"%.2f".format(updated.reclaimedPendingPrizesAmount)}), Desc. -C$ ${"%.2f".format(updated.sellerDiscountAmount)} ($cleanDetail), Premios Descontados: ${validDiscountedPrizes.size}, Total C$ ${"%.2f".format(updated.finalPayableAmount)}. Estado: Enviado el Pago / Pendiente por Confirmar."
            )
        }

        return Result.success(updated)
    }

    /**
     * Administrator reviews each Seller-proposed discount on an invoice in
     * [CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW], accepts or permanently deletes each one,
     * recalculates the payable invoice amount, and resends it back to the Seller in
     * [CollectionInvoiceStatus.PENDING_COLLECTION] so the Seller can pay the updated invoice.
     */
    suspend fun adminResolveSellerInvoiceDiscountAndResend(
        admin: UserEntity,
        invoiceId: String,
        acceptedDiscountIds: Set<String>,
        adminNote: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<CollectionInvoiceEntity> {
        if (admin.roleEnum != UserRole.ADMINISTRATOR && !admin.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo el Administrador asignado o Gerencia/Dueño puede validar descuentos."))
        }
        val existing = findInvoiceById(invoiceId, isExternalHint = isExternalScope(admin.tenantId, admin.isExternalRental))
            ?: return Result.failure(IllegalArgumentException("Factura no encontrada."))
        if (admin.roleEnum == UserRole.ADMINISTRATOR && existing.adminId != admin.id) {
            return Result.failure(SecurityException("Solo puede validar descuentos de sus propios puestos asignados."))
        }
        if (existing.statusEnum != CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW) {
            return Result.failure(IllegalStateException("Esta factura no tiene descuentos pendientes de validación (${existing.statusEnum.adminLabelEs})."))
        }

        val allInvoiceDiscounts = findInvoiceDiscountsByInvoice(existing.id, existing.isExternalRental)
        val pendingSellerDiscounts = allInvoiceDiscounts.filter {
            it.detailedByRoleEnum.isStandardSeller &&
                it.evaluationNote.contains(CollectionInvoiceEntity.SELLER_DISCOUNT_PENDING_ADMIN_MARKER)
        }
        val cleanNote = adminNote.trim()
        var acceptedCount = 0
        var deletedCount = 0
        val deletedReclaimedPrizeIds = mutableSetOf<String>()

        pendingSellerDiscounts.forEach { disc ->
            if (disc.id in acceptedDiscountIds) {
                val prizeTag = extractReclaimedPrizeTag(disc.evaluationNote)
                val updatedNote = buildString {
                    append(CollectionInvoiceEntity.SELLER_DISCOUNT_APPROVED_BY_ADMIN_MARKER)
                    if (prizeTag.isNotBlank()) append(" $prizeTag")
                    if (cleanNote.isNotBlank()) append(" $cleanNote")
                }
                persistSingleInvoiceDiscount(
                    disc.copy(
                        evaluatedByUserId = admin.id,
                        evaluatedByName = admin.fullName,
                        evaluatedAt = serverNowMillis,
                        evaluationNote = updatedNote
                    )
                )
                acceptedCount++
            } else {
                val prizeId = extractReclaimedPrizeId(disc.evaluationNote)
                if (prizeId.isNotBlank()) deletedReclaimedPrizeIds += prizeId
                deleteSingleInvoiceDiscount(disc)
                deletedCount++
            }
        }

        val remainingDiscounts = findInvoiceDiscountsByInvoice(existing.id, existing.isExternalRental)
        val remainingSellerDiscounts = remainingDiscounts.filter { it.detailedByRoleEnum.isStandardSeller }
        val newSellerDiscountAmount = CajaAdminCollectionEngine.roundMoney(remainingSellerDiscounts.sumOf { it.amount })
        val newSellerDiscountDetail = remainingSellerDiscounts.joinToString(" | ") {
            "${it.discountTypeLabel}: ${formatNetCurrency("C$", it.amount)}"
        }
        val remainingReclaimedCsv = existing.sellerDiscountedReclaimedPrizeIdsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() && it !in deletedReclaimedPrizeIds }
            .joinToString(",")

        val settlement = CollectionInvoiceEngine.calculateSettlement(
            totalSales = existing.totalSales,
            totalPrizes = existing.totalPrizes,
            sellerCommissionAmount = existing.sellerCommissionAmount,
            adminNegativeCoverAmount = existing.adminNegativeCoverAmount,
            sellerDiscountAmount = newSellerDiscountAmount,
            reclaimedPendingPrizesAmount = existing.reclaimedPendingPrizesAmount,
            adminDiscountAmount = existing.adminDiscountAmount,
            rotatorMovementDeductionAmount = existing.rotatorMovementDeductionAmount,
            loanInstallmentDeductionAmount = existing.loanInstallmentDeductionAmount
        )

        val updated = existing.copy(
            sellerDiscountAmount = settlement.sellerDiscountAmount,
            sellerDiscountDetail = newSellerDiscountDetail,
            sellerDiscountedReclaimedPrizeIdsCsv = remainingReclaimedCsv,
            finalPayableAmount = settlement.finalPayableAmount,
            adminCashInflowAmount = settlement.adminCashInflowAmount,
            adminCashOutflowAmount = settlement.adminCashOutflowAmount,
            cashDirection = settlement.cashDirection.name,
            status = CollectionInvoiceStatus.PENDING_COLLECTION.name
        )
        persistInvoice(updated)

        if (!updated.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = updated.tenantId,
                actor = admin,
                action = "COLLECTION_INVOICE_ADMIN_DISCOUNT_RESOLVED",
                entityType = "CollectionInvoice",
                entityId = updated.id,
                plainDetails = "Administrador ${admin.fullName} validó descuentos en factura ${updated.invoiceFolio} (${updated.boothName}): $acceptedCount aceptado(s), $deletedCount eliminado(s). Total descuento vendedor: C$ ${"%.2f".format(updated.sellerDiscountAmount)}. Nuevo monto a pagar por vendedor: C$ ${"%.2f".format(updated.finalPayableAmount)}.${if (cleanNote.isNotBlank()) " Nota: $cleanNote" else ""}"
            )
        }

        return Result.success(updated)
    }

    private fun extractReclaimedPrizeId(note: String): String {
        val startIdx = note.indexOf(CollectionInvoiceEntity.RECLAIMED_PRIZE_TAG_PREFIX)
        if (startIdx < 0) return ""
        val afterPrefix = startIdx + CollectionInvoiceEntity.RECLAIMED_PRIZE_TAG_PREFIX.length
        val endIdx = note.indexOf(CollectionInvoiceEntity.RECLAIMED_PRIZE_TAG_SUFFIX, afterPrefix)
        if (endIdx < 0) return ""
        return note.substring(afterPrefix, endIdx).trim()
    }

    private fun extractReclaimedPrizeTag(note: String): String {
        val id = extractReclaimedPrizeId(note)
        return if (id.isNotBlank()) {
            "${CollectionInvoiceEntity.RECLAIMED_PRIZE_TAG_PREFIX}$id${CollectionInvoiceEntity.RECLAIMED_PRIZE_TAG_SUFFIX}"
        } else ""
    }

    /**
     * Step 3: Administrator verifies physical cash receipt (or confirms completed negative-balance delivery)
     * and taps "Aceptar Pago".
     * - Transitions invoice from `PAYMENT_SENT_PENDING_CONFIRM` → `PAYMENT_RECEIVED` ("Pago Recibido").
     * - Moves any reclaimed pending prizes on this invoice to `HELD_BY_ADMIN` ("En Caja del Administrador").
     */
    suspend fun adminAcceptInvoicePayment(
        admin: UserEntity,
        invoiceId: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<CollectionInvoiceEntity> {
        if (admin.roleEnum != UserRole.ADMINISTRATOR && !admin.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo el Administrador asignado o Gerencia/Dueño puede confirmar la recepción del pago."))
        }
        val existing = findInvoiceById(invoiceId, isExternalHint = isExternalScope(admin.tenantId, admin.isExternalRental))
            ?: return Result.failure(IllegalArgumentException("Factura no encontrada."))

        if (admin.roleEnum == UserRole.ADMINISTRATOR && existing.adminId != admin.id) {
            return Result.failure(SecurityException("Solo puede aceptar pagos de sus propios puestos asignados."))
        }
        if (existing.statusEnum != CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM) {
            return Result.failure(IllegalStateException("Esta factura no está pendiente de confirmación (${existing.statusEnum.adminLabelEs})."))
        }

        val updated = existing.copy(
            status = CollectionInvoiceStatus.PAYMENT_RECEIVED.name,
            adminConfirmedAt = serverNowMillis,
            adminConfirmedByUserId = admin.id,
            adminConfirmedByName = admin.fullName,
            sellerConfirmationAcknowledged = false
        )

        persistInvoice(updated)

        // Transition any reclaimed pending prizes attached to this invoice into HELD_BY_ADMIN custody
        val invoiceReclaimed = findReclaimedPrizesByInvoice(updated.id, isExternalHint = updated.isExternalRental)
            .filter { it.statusEnum == ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT }
        if (invoiceReclaimed.isNotEmpty()) {
            val movedToAdmin = invoiceReclaimed.map { rec ->
                rec.copy(
                    status = ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN.name,
                    updatedAt = serverNowMillis
                )
            }
            persistReclaimedPrizes(movedToAdmin)
            movedToAdmin.forEach { rec ->
                syncTicketReclaimStatus(
                    folioUuid = rec.ticketFolioUuid,
                    status = ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN,
                    adminName = rec.adminName,
                    invoiceFolio = rec.sourceInvoiceFolio,
                    reclaimedAt = rec.createdAt,
                    updatedAt = serverNowMillis
                )
            }
        }

        if (!updated.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = updated.tenantId,
                actor = admin,
                action = "COLLECTION_INVOICE_ADMIN_CONFIRMED",
                entityType = "CollectionInvoice",
                entityId = updated.id,
                plainDetails = "Administrador ${admin.fullName} aceptó pago de factura ${updated.invoiceFolio} (${updated.boothName}): Entrada C$ ${"%.2f".format(updated.adminCashInflowAmount)}, Salida C$ ${"%.2f".format(updated.adminCashOutflowAmount)}, Prem. Pend. Req. C$ ${"%.2f".format(updated.reclaimedPendingPrizesAmount)}. Estado: PAGO RECIBIDO."
            )
        }

        return Result.success(updated)
    }

    /**
     * Marks a confirmed collection invoice's priority notification as acknowledged by the Seller/Rotator.
     */
    suspend fun acknowledgeSellerConfirmedInvoice(
        seller: UserEntity,
        invoiceId: String
    ): Result<CollectionInvoiceEntity> {
        val existing = findInvoiceById(invoiceId, isExternalHint = isExternalScope(seller.tenantId, seller.isExternalRental))
            ?: return Result.failure(IllegalArgumentException("Factura no encontrada."))
        if (existing.sellerConfirmationAcknowledged) {
            return Result.success(existing)
        }
        val updated = existing.copy(sellerConfirmationAcknowledged = true)
        persistInvoice(updated)
        return Result.success(updated)
    }

    /**
     * Step 4: Transfers confirmed Administrator collections (`PAYMENT_RECEIVED`) to the General Caja / Finance
     * department, updating them to `DELIVERED_TO_TREASURY` ("Facturas Entregadas"), moving linked reclaimed
     * pending prizes into `HELD_BY_CAJA` custody, and creating a linked `CashHandoverEntity(ADMIN_TO_CASHIER)`.
     */
    suspend fun deliverAdminCollectionsToTreasury(
        actor: UserEntity,
        targetAdminId: String,
        targetAdminName: String,
        invoicesToDeliver: List<CollectionInvoiceEntity>,
        deliveryNotes: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        includeReclaimedPrizes: Boolean = true,
        explicitReclaimedPrizeIds: Set<String>? = null,
        overrideNetAmount: Double? = null
    ): Result<Pair<List<CollectionInvoiceEntity>, CashHandoverEntity?>> {
        val eligible = invoicesToDeliver.filter { it.statusEnum == CollectionInvoiceStatus.PAYMENT_RECEIVED }
        if (eligible.isEmpty()) {
            return Result.failure(IllegalStateException("No hay facturas en estado Pago Recibido pendientes de entrega para este Administrador."))
        }
        val canDeliver = actor.roleEnum in listOf(
            UserRole.ADMINISTRATOR,
            UserRole.CASHIER,
            UserRole.MANAGEMENT,
            UserRole.OWNER
        )
        if (!canDeliver) {
            return Result.failure(SecurityException("No tiene permisos para gestionar entregas de recaudaciones a Caja."))
        }
        if (actor.roleEnum == UserRole.ADMINISTRATOR && actor.id != targetAdminId) {
            return Result.failure(SecurityException("Solo puede entregar sus propias recaudaciones."))
        }

        val isExt = eligible.any { isExternalScope(it.tenantId, it.isExternalRental) }
        val tenantId = eligible.first().tenantId

        val targetAdmin = internalDao.getUserById(targetAdminId)
        val treasuryReq = CollectionInvoiceEngine.computeAdminTreasuryRequirement(
            admin = targetAdmin,
            invoices = eligible
        )

        val totalInflow = eligible.sumOf { it.adminCashInflowAmount }
        val totalOutflow = eligible.sumOf { it.adminCashOutflowAmount }
        val totalDiscounts = eligible.sumOf { it.totalDiscountsAmount }
        val totalCommissions = eligible.sumOf { it.sellerCommissionAmount }
        val totalSales = treasuryReq.totalSales
        val totalPrizes = treasuryReq.totalPrizes
        val netCashTransferred = overrideNetAmount ?: treasuryReq.requiredByCajaAmount
        val foliosList = eligible.joinToString(", ") { it.invoiceFolio }

        // Gather reclaimed pending prizes linked to these invoices still held by Admin (only if includeReclaimedPrizes == true)
        val reclaimedToMoveToCaja = if (!includeReclaimedPrizes) {
            emptyList()
        } else if (explicitReclaimedPrizeIds != null) {
            val allTenantReclaimed = if (isExt) {
                externalDao.observeAllExternalReclaimedPendingPrizes().first()
            } else {
                internalDao.observeAllReclaimedPendingPrizes().first()
            }
            allTenantReclaimed.filter {
                it.id in explicitReclaimedPrizeIds &&
                    (it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN ||
                        it.statusEnum == ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT)
            }.distinctBy { it.id }
        } else {
            eligible.flatMap { inv ->
                findReclaimedPrizesByInvoice(inv.id, isExternalHint = inv.isExternalRental)
            }.filter {
                it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN ||
                    it.statusEnum == ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT
            }.distinctBy { it.id }
        }

        val reclaimedAmountDelivered = reclaimedToMoveToCaja.sumOf { it.prizeAmount }

        val handoverId = UUID.randomUUID().toString()
        val isDirectCajaCollection = actor.roleEnum in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)

        val detailedNote = buildString {
            if (treasuryReq.isCommissionAdmin) {
                append("Requerimiento Caja a Admin Comisión $targetAdminName (${eligible.size} factura(s)): [$foliosList]. ")
                append("Ventas: C$ ${"%.2f".format(totalSales)} | Premios: -C$ ${"%.2f".format(totalPrizes)} | ")
                append("Com. Admin (${"%.1f".format(treasuryReq.adminCommissionPct)}%): -C$ ${"%.2f".format(treasuryReq.adminCommissionAmount)} | ")
                append("Com. Gastos Op. (${"%.1f".format(treasuryReq.adminOperationalExpensePct)}%): -C$ ${"%.2f".format(treasuryReq.adminOperationalExpenseCommission)} | ")
                append("Com. Vendedores por Comisión: -C$ ${"%.2f".format(treasuryReq.commissionSellersTotal)} | ")
                if (reclaimedAmountDelivered > 0.0) {
                    append("Premios Pend. Requeridos: +C$ ${"%.2f".format(reclaimedAmountDelivered)} (${reclaimedToMoveToCaja.size} bol.) | ")
                }
                append("Desc. Declarados Admin (-C$ ${"%.2f".format(treasuryReq.adminDeclaredDiscountsTotal)}) restados de Com. Gastos Op. → Saldo Neto Op. Admin: C$ ${"%.2f".format(treasuryReq.netOperationalCommissionRemaining)} | ")
                append("Total Requerido Caja: C$ ${"%.2f".format(netCashTransferred)}.")
            } else {
                append("Entrega de ${eligible.size} factura(s) cobrada(s) de Admin $targetAdminName: [$foliosList]. ")
                append("Ventas: C$ ${"%.2f".format(totalSales)} | Premios: -C$ ${"%.2f".format(totalPrizes)} | ")
                if (reclaimedAmountDelivered > 0.0) {
                    append("Premios Pend. Requeridos: +C$ ${"%.2f".format(reclaimedAmountDelivered)} (${reclaimedToMoveToCaja.size} bol.) | ")
                }
                append("Comisiones: -C$ ${"%.2f".format(totalCommissions)} | Descuentos Puesto: -C$ ${"%.2f".format(totalDiscounts)} | ")
                append("Entradas Admin: +C$ ${"%.2f".format(totalInflow)} | Salidas Saldo Neg.: -C$ ${"%.2f".format(totalOutflow)} | ")
                append("Neto Transferido: C$ ${"%.2f".format(netCashTransferred)}.")
            }
            if (deliveryNotes.isNotBlank()) {
                append(" Obs: ${deliveryNotes.trim()}")
            }
        }

        val handover: CashHandoverEntity? = if (!isExt) {
            val sig = SecurityConstants.sha256Hex(
                "$handoverId|$targetAdminId|${actor.id}|$netCashTransferred|$serverNowMillis"
            ).take(16).uppercase()
            val entity = CashHandoverEntity(
                id = handoverId,
                tenantId = tenantId,
                fromUserId = targetAdminId,
                fromUserName = targetAdminName,
                toRole = UserRole.CASHIER.name,
                type = HandoverType.ADMIN_TO_CASHIER.name,
                currency = CurrencyCode.NIO.name,
                exchangeRateApplied = 1.0,
                grossAmount = if (treasuryReq.isCommissionAdmin) totalSales else totalInflow,
                boothDeductions = if (treasuryReq.isCommissionAdmin) {
                    totalPrizes + treasuryReq.commissionSellersTotal
                } else {
                    totalOutflow
                },
                substituteExpenses = 0.0,
                supplyUtilityDeductions = if (treasuryReq.isCommissionAdmin) {
                    treasuryReq.adminCommissionAmount + treasuryReq.adminOperationalExpenseCommission
                } else {
                    0.0
                },
                pendingPrizesAmount = reclaimedAmountDelivered,
                pendingPrizesTicketCount = reclaimedToMoveToCaja.size,
                netAmount = netCashTransferred,
                notesEnc = cryptoVault.encrypt(detailedNote),
                digitalSignatureHash = sig,
                status = if (isDirectCajaCollection) ApprovalStatus.APPROVED.name else ApprovalStatus.LOCKED_PENDING.name,
                approvedByUserId = if (isDirectCajaCollection) actor.id else null,
                createdAt = serverNowMillis
            )
            internalDao.insertHandover(entity)
            entity
        } else {
            null
        }

        val updatedInvoices = eligible.map { inv ->
            inv.copy(
                status = CollectionInvoiceStatus.DELIVERED_TO_TREASURY.name,
                deliveredToTreasuryAt = serverNowMillis,
                deliveredToTreasuryByUserId = actor.id,
                deliveredToTreasuryByName = actor.fullName,
                linkedHandoverId = handover?.id ?: "EXT-TR-${handoverId.take(8).uppercase()}"
            )
        }
        persistInvoices(updatedInvoices)

        // Internal Corporate Rule: ONLY when the Administrator delivers money to the Caja department
        // does each included draw's "Estado Caja Corporativa" transition from "Pendiente de pagar a Caja" to "Pagado a Caja".
        if (!isExt && tenantId == SecurityConstants.TENANT_INTERNAL) {
            markDeliveredInvoiceDrawsAsPaidToCaja(
                tenantId = tenantId,
                deliveredInvoices = updatedInvoices,
                serverNowMillis = serverNowMillis
            )
        }

        if (reclaimedToMoveToCaja.isNotEmpty()) {
            val movedToCaja = reclaimedToMoveToCaja.map { rec ->
                rec.copy(
                    status = ReclaimedPrizeCustodyStatus.HELD_BY_CAJA.name,
                    updatedAt = serverNowMillis
                )
            }
            persistReclaimedPrizes(movedToCaja)
            movedToCaja.forEach { rec ->
                syncTicketReclaimStatus(
                    folioUuid = rec.ticketFolioUuid,
                    status = ReclaimedPrizeCustodyStatus.HELD_BY_CAJA,
                    adminName = rec.adminName,
                    invoiceFolio = rec.sourceInvoiceFolio,
                    reclaimedAt = rec.createdAt,
                    updatedAt = serverNowMillis
                )
            }
        }

        if (!isExt) {
            baseRepo.recordAudit(
                tenantId = tenantId,
                actor = actor,
                action = "COLLECTION_INVOICES_DELIVERED_TO_CAJA",
                entityType = "CashHandover",
                entityId = handover?.id ?: handoverId,
                plainDetails = detailedNote
            )
        }

        return Result.success(updatedInvoices to handover)
    }

    /**
     * Reversal Step 1 (Caja Department):
     * Caja submits a formal cash-outflow reversal request to Management / Owner to return
     * a reclaimed unpaid prize (`HELD_BY_CAJA`) back to the Administrator and then to the Seller.
     * Caja CANNOT self-authorize cash outflow.
     */
    suspend fun cajaRequestReclaimedPrizeReversal(
        actor: UserEntity,
        reclaimedPrizeId: String,
        reason: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<ReclaimedPendingPrizeEntity> {
        if (actor.roleEnum != UserRole.CASHIER) {
            return Result.failure(
                SecurityException("Solo el Departamento de Caja puede enviar solicitudes de reversión de premios pendientes a Gerencia o Dueño.")
            )
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Ingrese el motivo de la solicitud de reversión (ej. Cliente llegó a cobrar su premio)."))
        }
        val existing = findReclaimedPrizeById(
            id = reclaimedPrizeId,
            isExternalHint = isExternalScope(actor.tenantId, actor.isExternalRental)
        ) ?: return Result.failure(IllegalArgumentException("Registro de premio pendiente requerido no encontrado."))

        if (existing.statusEnum != ReclaimedPrizeCustodyStatus.HELD_BY_CAJA) {
            return Result.failure(
                IllegalStateException("Solo se puede solicitar reversión para premios en custodia de Caja (actual: ${existing.statusEnum.labelEs}).")
            )
        }

        val updated = existing.copy(
            status = ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA.name,
            requestedByCajaUserId = actor.id,
            requestedByCajaUserName = actor.fullName,
            reversalRequestedAt = serverNowMillis,
            reversalRequestReason = cleanReason,
            updatedAt = serverNowMillis
        )
        persistReclaimedPrize(updated)
        syncTicketReclaimStatus(
            folioUuid = updated.ticketFolioUuid,
            status = ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA,
            adminName = updated.adminName,
            invoiceFolio = updated.sourceInvoiceFolio,
            reclaimedAt = updated.createdAt,
            updatedAt = serverNowMillis
        )
        if (!updated.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = updated.tenantId,
                actor = actor,
                action = "RECLAIMED_PRIZE_REVERSAL_REQUESTED",
                entityType = "ReclaimedPendingPrize",
                entityId = updated.id,
                plainDetails = "Caja (${actor.fullName}) solicitó reversión a Gerencia/Dueño del premio ${updated.shortFolio} (#${updated.winningNumber}, C$ ${"%.2f".format(updated.prizeAmount)}) para Admin ${updated.adminName} / Puesto ${updated.boothName}. Motivo: $cleanReason"
            )
        }
        return Result.success(updated)
    }

    /**
     * Reversal Step 2 (STRICTLY Management or Owner):
     * Authorizes or rejects the cash outflow from Caja back to the Administrator.
     */
    suspend fun executiveDecideReclaimedPrizeReversal(
        actor: UserEntity,
        reclaimedPrizeId: String,
        approve: Boolean,
        note: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<ReclaimedPendingPrizeEntity> {
        if (actor.roleEnum != UserRole.MANAGEMENT && actor.roleEnum != UserRole.OWNER) {
            return Result.failure(
                SecurityException("Únicamente Gerencia o Dueño están autorizados para aprobar o rechazar la salida de dinero del Departamento de Caja.")
            )
        }
        val existing = findReclaimedPrizeById(
            id = reclaimedPrizeId,
            isExternalHint = isExternalScope(actor.tenantId, actor.isExternalRental)
        ) ?: return Result.failure(IllegalArgumentException("Registro de premio pendiente requerido no encontrado."))

        if (existing.statusEnum != ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA) {
            return Result.failure(
                IllegalStateException("Este registro no tiene una solicitud de reversión pendiente de autorización (${existing.statusEnum.labelEs}).")
            )
        }

        val targetStatus = if (approve) {
            ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC
        } else {
            ReclaimedPrizeCustodyStatus.HELD_BY_CAJA
        }
        val cleanNote = note.trim()
        val updated = existing.copy(
            status = targetStatus.name,
            authorizedByExecUserId = actor.id,
            authorizedByExecUserName = actor.fullName,
            authorizedByExecRole = actor.roleEnum.labelEs,
            reversalAuthorizedAt = serverNowMillis,
            reversalDecisionNote = cleanNote.ifBlank { if (approve) "Autorizado por ${actor.roleEnum.labelEs}" else "Rechazado por ${actor.roleEnum.labelEs}" },
            updatedAt = serverNowMillis
        )
        persistReclaimedPrize(updated)
        syncTicketReclaimStatus(
            folioUuid = updated.ticketFolioUuid,
            status = targetStatus,
            adminName = updated.adminName,
            invoiceFolio = updated.sourceInvoiceFolio,
            reclaimedAt = updated.createdAt,
            updatedAt = serverNowMillis
        )
        if (!updated.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = updated.tenantId,
                actor = actor,
                action = if (approve) "RECLAIMED_PRIZE_REVERSAL_AUTHORIZED" else "RECLAIMED_PRIZE_REVERSAL_REJECTED",
                entityType = "ReclaimedPendingPrize",
                entityId = updated.id,
                plainDetails = "${actor.roleEnum.labelEs} (${actor.fullName}) ${if (approve) "AUTORIZÓ salida de Caja hacia Admin ${updated.adminName}" else "RECHAZÓ solicitud de reversión"} para premio ${updated.shortFolio} (#${updated.winningNumber}, C$ ${"%.2f".format(updated.prizeAmount)}). Nota: ${updated.reversalDecisionNote}"
            )
        }
        return Result.success(updated)
    }

    /**
     * Reversal Step 3 (Administrator → Seller):
     * Once Management/Owner authorizes the reversal from Caja (or if the money is still held by Admin before
     * delivery to Caja), the Administrator hands the cash back to the Seller and clears the "Vendedor no cuenta con dinero" flag.
     */
    suspend fun adminDeliverReversedPrizeToSeller(
        actor: UserEntity,
        reclaimedPrizeId: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<ReclaimedPendingPrizeEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(
                SecurityException("Solo el Administrador asignado o Gerencia/Dueño puede confirmar la devolución del dinero al Vendedor.")
            )
        }
        val existing = findReclaimedPrizeById(
            id = reclaimedPrizeId,
            isExternalHint = isExternalScope(actor.tenantId, actor.isExternalRental)
        ) ?: return Result.failure(IllegalArgumentException("Registro de premio pendiente requerido no encontrado."))

        if (actor.roleEnum == UserRole.ADMINISTRATOR && existing.adminId != actor.id) {
            return Result.failure(SecurityException("Solo puede devolver al Vendedor premios correspondientes a sus puestos asignados."))
        }

        val canDeliverToSeller = existing.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC ||
            existing.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN
        if (!canDeliverToSeller) {
            return Result.failure(
                IllegalStateException(
                    "Para entregar al vendedor, el dinero debe estar en manos del Administrador o con salida de Caja autorizada por Gerencia/Dueño (actual: ${existing.statusEnum.labelEs})."
                )
            )
        }

        val updated = existing.copy(
            status = ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER.name,
            returnedToSellerAt = serverNowMillis,
            returnedToSellerByAdminId = actor.id,
            returnedToSellerByAdminName = actor.fullName,
            updatedAt = serverNowMillis
        )
        persistReclaimedPrize(updated)
        syncTicketReclaimStatus(
            folioUuid = updated.ticketFolioUuid,
            status = ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER,
            adminName = updated.adminName,
            invoiceFolio = updated.sourceInvoiceFolio,
            reclaimedAt = updated.createdAt,
            updatedAt = serverNowMillis
        )
        if (!updated.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = updated.tenantId,
                actor = actor,
                action = "RECLAIMED_PRIZE_RETURNED_TO_SELLER",
                entityType = "ReclaimedPendingPrize",
                entityId = updated.id,
                plainDetails = "Administrador ${actor.fullName} devolvió C$ ${"%.2f".format(updated.prizeAmount)} del premio ${updated.shortFolio} (#${updated.winningNumber}) al Vendedor ${updated.sellerName} (${updated.boothName})."
            )
        }
        return Result.success(updated)
    }

    /**
     * Independent Reversal Invoice Step 1 (Administrator → Seller):
     * Generates an independent invoice (`DEV-PRM-...`) to reverse/return a reclaimed prize back
     * to the Seller while the funds have NOT yet been delivered to Caja (or after Management/Owner
     * authorized release from Caja back to Admin). Places the prize into
     * `RETURN_INVOICE_PENDING_SELLER_CONFIRM` so it cannot be delivered to Caja or double-returned
     * while the Seller receives notification and confirms physical cash receipt.
     */
    suspend fun adminCreateReclaimedPrizeReturnInvoice(
        actor: UserEntity,
        reclaimedPrizeId: String,
        reasonNote: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<ReclaimedPrizeReturnInvoiceEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(
                SecurityException("Solo el Administrador asignado o Gerencia/Dueño puede generar una factura de devolución de premio.")
            )
        }
        val existing = findReclaimedPrizeById(
            id = reclaimedPrizeId,
            isExternalHint = isExternalScope(actor.tenantId, actor.isExternalRental)
        ) ?: return Result.failure(IllegalArgumentException("Registro de premio requerido no encontrado."))

        if (actor.roleEnum == UserRole.ADMINISTRATOR && existing.adminId != actor.id) {
            return Result.failure(SecurityException("Solo puede emitir devoluciones para premios correspondientes a sus puestos asignados."))
        }
        if (existing.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA ||
            existing.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA
        ) {
            return Result.failure(
                IllegalStateException(
                    "Este premio ya fue entregado al Departamento de Caja. Para revertirlo, Caja debe solicitar reversión y Gerencia/Dueño autorizar la salida."
                )
            )
        }
        if (existing.statusEnum == ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM) {
            return Result.failure(
                IllegalStateException("Ya existe una factura independiente de devolución pendiente de confirmación por el vendedor.")
            )
        }
        if (!existing.statusEnum.canAdminIssueReturnInvoice) {
            return Result.failure(
                IllegalStateException(
                    "Solo se puede emitir factura de devolución para premios en manos del Administrador (actual: ${existing.statusEnum.labelEs})."
                )
            )
        }

        val dayStamp = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).apply {
            this.timeZone = timeZone
        }.format(java.util.Date(serverNowMillis))
        val suffix = UUID.randomUUID().toString().replace("-", "").take(4).uppercase()
        val folio = "DEV-PRM-$dayStamp-$suffix"
        val cleanReason = reasonNote.trim().ifBlank { "Devolución directa de premio requerido al vendedor" }

        val returnInvoice = ReclaimedPrizeReturnInvoiceEntity(
            returnInvoiceFolio = folio,
            tenantId = existing.tenantId,
            isExternalRental = existing.isExternalRental,
            storagePartition = existing.storagePartition,
            reclaimedPrizeId = existing.id,
            sourceCollectionInvoiceId = existing.sourceInvoiceId,
            sourceCollectionInvoiceFolio = existing.sourceInvoiceFolio,
            ticketFolioUuid = existing.ticketFolioUuid,
            shortFolio = existing.shortFolio,
            winningNumber = existing.winningNumber,
            drawId = existing.drawId,
            drawName = existing.drawName,
            drawDateKey = existing.drawDateKey,
            drawDateDisplay = existing.drawDateDisplay,
            boothId = existing.boothId,
            boothCode = existing.boothCode,
            boothName = existing.boothName,
            sellerId = existing.sellerId,
            sellerName = existing.sellerName,
            adminId = existing.adminId,
            adminName = existing.adminName.ifBlank { actor.fullName },
            prizeAmount = existing.prizeAmount,
            previousCustodyStatus = existing.status,
            status = ReclaimedPrizeReturnInvoiceStatus.PENDING_SELLER_CONFIRM.name,
            reasonNote = cleanReason,
            createdAt = serverNowMillis,
            adminConfirmationAcknowledged = false,
            updatedAt = serverNowMillis
        )
        persistReturnInvoice(returnInvoice)

        val updatedPrize = existing.copy(
            status = ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM.name,
            updatedAt = serverNowMillis
        )
        persistReclaimedPrize(updatedPrize)
        syncTicketReclaimStatus(
            folioUuid = updatedPrize.ticketFolioUuid,
            status = ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM,
            adminName = updatedPrize.adminName,
            invoiceFolio = returnInvoice.returnInvoiceFolio,
            reclaimedAt = updatedPrize.createdAt,
            updatedAt = serverNowMillis
        )

        if (!returnInvoice.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = returnInvoice.tenantId,
                actor = actor,
                action = "RECLAIMED_PRIZE_RETURN_INVOICE_CREATED",
                entityType = "ReclaimedPrizeReturnInvoice",
                entityId = returnInvoice.id,
                plainDetails = "Administrador ${actor.fullName} generó factura independiente de devolución ${returnInvoice.returnInvoiceFolio} por C$ ${"%.2f".format(returnInvoice.prizeAmount)} del premio ${returnInvoice.shortFolio} (#${returnInvoice.winningNumber}, ${returnInvoice.drawName}) para Vendedor ${returnInvoice.sellerName} (${returnInvoice.boothName}). Motivo: $cleanReason. Notificación enviada al Vendedor para confirmación."
            )
        }
        return Result.success(returnInvoice)
    }

    /**
     * Independent Reversal Invoice Step 2 (Seller Confirmation):
     * Seller verifies receipt of the returned prize cash and confirms the independent invoice.
     * Unlocks the winning ticket (`RETURNED_TO_SELLER`) and sends confirmation notice back to Admin.
     */
    suspend fun sellerConfirmReclaimedPrizeReturnInvoice(
        seller: UserEntity,
        returnInvoiceId: String,
        confirmationNote: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<ReclaimedPrizeReturnInvoiceEntity> {
        val isAllowedActor = seller.roleEnum.isStandardSeller ||
            seller.roleEnum == UserRole.ROTATOR ||
            seller.roleEnum.isExecutive
        if (!isAllowedActor) {
            return Result.failure(
                SecurityException("Solo el Vendedor destinatario (o Gerencia/Dueño) puede confirmar la recepción de esta factura de devolución.")
            )
        }
        val existingInvoice = findReturnInvoiceById(
            id = returnInvoiceId,
            isExternalHint = isExternalScope(seller.tenantId, seller.isExternalRental)
        ) ?: return Result.failure(IllegalArgumentException("Factura de devolución de premio no encontrada."))

        if (!existingInvoice.isPendingSellerConfirm) {
            return Result.failure(
                IllegalStateException("Esta factura de devolución ya fue procesada (${existingInvoice.statusEnum.labelEs}).")
            )
        }
        if (seller.roleEnum.isStandardSeller) {
            val matchesSellerOrBooth = existingInvoice.sellerId == seller.id ||
                (seller.assignedBoothId.isNotBlank() && existingInvoice.boothId == seller.assignedBoothId)
            if (!matchesSellerOrBooth) {
                return Result.failure(SecurityException("Esta factura de devolución corresponde a otro vendedor o puesto."))
            }
        }

        val cleanNote = confirmationNote.trim()
        val confirmedInvoice = existingInvoice.copy(
            status = ReclaimedPrizeReturnInvoiceStatus.CONFIRMED_BY_SELLER.name,
            sellerConfirmedAt = serverNowMillis,
            sellerConfirmedByUserId = seller.id,
            sellerConfirmedByName = seller.fullName,
            sellerConfirmationNote = cleanNote,
            adminConfirmationAcknowledged = false,
            updatedAt = serverNowMillis
        )
        persistReturnInvoice(confirmedInvoice)

        val linkedPrize = findReclaimedPrizeById(
            id = confirmedInvoice.reclaimedPrizeId,
            isExternalHint = confirmedInvoice.isExternalRental
        )
        if (linkedPrize != null) {
            val updatedPrize = linkedPrize.copy(
                status = ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER.name,
                returnedToSellerAt = serverNowMillis,
                returnedToSellerByAdminId = confirmedInvoice.adminId,
                returnedToSellerByAdminName = confirmedInvoice.adminName,
                updatedAt = serverNowMillis
            )
            persistReclaimedPrize(updatedPrize)
            syncTicketReclaimStatus(
                folioUuid = updatedPrize.ticketFolioUuid,
                status = ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER,
                adminName = updatedPrize.adminName,
                invoiceFolio = confirmedInvoice.returnInvoiceFolio,
                reclaimedAt = updatedPrize.createdAt,
                updatedAt = serverNowMillis
            )
        }

        if (!confirmedInvoice.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = confirmedInvoice.tenantId,
                actor = seller,
                action = "RECLAIMED_PRIZE_RETURN_INVOICE_CONFIRMED",
                entityType = "ReclaimedPrizeReturnInvoice",
                entityId = confirmedInvoice.id,
                plainDetails = "Vendedor ${seller.fullName} CONFIRMÓ recepción de factura de devolución ${confirmedInvoice.returnInvoiceFolio} por C$ ${"%.2f".format(confirmedInvoice.prizeAmount)} (Boleto ${confirmedInvoice.shortFolio} #${confirmedInvoice.winningNumber}). Premio devuelto y habilitado para pago."
            )
        }
        return Result.success(confirmedInvoice)
    }

    /**
     * Allows the Administrator (or Management/Owner) to cancel a return invoice that has NOT yet
     * been confirmed by the Seller, restoring the reclaimed prize to its previous custody status.
     */
    suspend fun adminCancelReclaimedPrizeReturnInvoice(
        actor: UserEntity,
        returnInvoiceId: String,
        cancellationReason: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<ReclaimedPrizeReturnInvoiceEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo el Administrador asignado o Gerencia/Dueño puede anular una factura de devolución pendiente."))
        }
        val existingInvoice = findReturnInvoiceById(
            id = returnInvoiceId,
            isExternalHint = isExternalScope(actor.tenantId, actor.isExternalRental)
        ) ?: return Result.failure(IllegalArgumentException("Factura de devolución no encontrada."))

        if (actor.roleEnum == UserRole.ADMINISTRATOR && existingInvoice.adminId != actor.id) {
            return Result.failure(SecurityException("Solo puede anular facturas de devolución emitidas por usted."))
        }
        if (!existingInvoice.isPendingSellerConfirm) {
            return Result.failure(
                IllegalStateException("Solo se pueden anular facturas de devolución pendientes de confirmación (${existingInvoice.statusEnum.labelEs}).")
            )
        }

        val cleanReason = cancellationReason.trim().ifBlank { "Anulada por el Administrador antes de confirmación del vendedor" }
        val cancelledInvoice = existingInvoice.copy(
            status = ReclaimedPrizeReturnInvoiceStatus.CANCELLED_BY_ADMIN.name,
            cancelledAt = serverNowMillis,
            cancelledByUserId = actor.id,
            cancelledByName = actor.fullName,
            cancellationReason = cleanReason,
            adminConfirmationAcknowledged = true,
            updatedAt = serverNowMillis
        )
        persistReturnInvoice(cancelledInvoice)

        val linkedPrize = findReclaimedPrizeById(
            id = cancelledInvoice.reclaimedPrizeId,
            isExternalHint = cancelledInvoice.isExternalRental
        )
        if (linkedPrize != null) {
            val restoredStatus = cancelledInvoice.previousCustodyStatusEnum
            val restoredPrize = linkedPrize.copy(
                status = restoredStatus.name,
                updatedAt = serverNowMillis
            )
            persistReclaimedPrize(restoredPrize)
            syncTicketReclaimStatus(
                folioUuid = restoredPrize.ticketFolioUuid,
                status = restoredStatus,
                adminName = restoredPrize.adminName,
                invoiceFolio = restoredPrize.sourceInvoiceFolio,
                reclaimedAt = restoredPrize.createdAt,
                updatedAt = serverNowMillis
            )
        }

        if (!cancelledInvoice.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = cancelledInvoice.tenantId,
                actor = actor,
                action = "RECLAIMED_PRIZE_RETURN_INVOICE_CANCELLED",
                entityType = "ReclaimedPrizeReturnInvoice",
                entityId = cancelledInvoice.id,
                plainDetails = "${actor.roleEnum.labelEs} ${actor.fullName} anuló factura de devolución ${cancelledInvoice.returnInvoiceFolio} (${cancelledInvoice.shortFolio}, C$ ${"%.2f".format(cancelledInvoice.prizeAmount)}). Motivo: $cleanReason"
            )
        }
        return Result.success(cancelledInvoice)
    }

    /**
     * Marks a Seller-confirmed return invoice notification as acknowledged by the Administrator.
     */
    suspend fun acknowledgeAdminPrizeReturnConfirmation(
        actor: UserEntity,
        returnInvoiceId: String
    ): Result<ReclaimedPrizeReturnInvoiceEntity> {
        val existing = findReturnInvoiceById(
            id = returnInvoiceId,
            isExternalHint = isExternalScope(actor.tenantId, actor.isExternalRental)
        ) ?: return Result.failure(IllegalArgumentException("Factura de devolución no encontrada."))

        val updated = existing.copy(adminConfirmationAcknowledged = true)
        persistReturnInvoice(updated)
        return Result.success(updated)
    }

    /**
     * Allows the Caja Department (Cashier, Management, or Owner) to formally evaluate a
     * recorded booth invoice discount as APPROVED or OBSERVED with an optional audit note.
     */
    suspend fun evaluateCollectionInvoiceDiscount(
        actor: UserEntity,
        discountId: String,
        status: InvoiceDiscountEvaluationStatus,
        note: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<CollectionInvoiceDiscountEntity> {
        val canEvaluate = actor.roleEnum == UserRole.CASHIER || actor.roleEnum.isExecutive
        if (!canEvaluate) {
            return Result.failure(SecurityException("Solo el Departamento de Caja, Gerencia o Dueño puede evaluar descuentos de puestos."))
        }
        val existing = findInvoiceDiscountById(
            id = discountId,
            isExternalHint = isExternalScope(actor.tenantId, actor.isExternalRental)
        ) ?: return Result.failure(IllegalArgumentException("Registro de descuento no encontrado."))

        val cleanNote = note.trim()
        if (status == InvoiceDiscountEvaluationStatus.OBSERVED && cleanNote.length < 3) {
            return Result.failure(IllegalArgumentException("Ingrese una observación breve al marcar un descuento como Observado."))
        }
        val updated = existing.copy(
            evaluationStatus = status.name,
            evaluatedByUserId = actor.id,
            evaluatedByName = actor.fullName,
            evaluatedAt = serverNowMillis,
            evaluationNote = cleanNote
        )
        persistSingleInvoiceDiscount(updated)
        if (!updated.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = updated.tenantId,
                actor = actor,
                action = "INVOICE_DISCOUNT_EVALUATED_BY_CAJA",
                entityType = "CollectionInvoiceDiscount",
                entityId = updated.id,
                plainDetails = "Caja (${actor.fullName}) evaluó descuento ${updated.discountTypeLabel} (-C$ ${"%.2f".format(updated.amount)}) del puesto ${updated.boothName} (${updated.invoiceFolio}) como ${status.labelEs}. ${if (cleanNote.isNotBlank()) "Nota: $cleanNote" else ""}"
            )
        }
        return Result.success(updated)
    }

    /**
     * Permanently deletes a billing discount from `collection_invoice_discounts`, recalculates
     * any linked collection invoice (or open Caja-Admin invoice if previously approved),
     * sends a CRITICAL priority notification to the Administrator, records an audit log,
     * and returns a printable [DeletedBillingDiscountReport].
     */
    suspend fun deleteCollectionInvoiceDiscountByCaja(
        actor: UserEntity,
        discountId: String,
        reason: String,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<DeletedBillingDiscountReport> {
        val canDelete = actor.roleEnum == UserRole.CASHIER || actor.roleEnum.isExecutive
        if (!canDelete) {
            return Result.failure(SecurityException("Solo el Departamento de Caja, Gerencia o Dueño puede eliminar descuentos de facturación."))
        }
        val existing = findInvoiceDiscountById(
            id = discountId,
            isExternalHint = isExternalScope(actor.tenantId, actor.isExternalRental)
        ) ?: return Result.failure(IllegalArgumentException("Registro de descuento no encontrado."))

        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Ingrese un motivo claro para eliminar el descuento (mínimo 3 caracteres)."))
        }

        // 1. Soft-delete the discount record so Caja can later restore it to verification if needed
        val softDeleted = existing.copy(
            evaluationStatus = InvoiceDiscountEvaluationStatus.DELETED_BY_CAJA.name,
            evaluatedByUserId = actor.id,
            evaluatedByName = actor.fullName,
            evaluatedAt = serverNowMillis,
            evaluationNote = cleanReason
        )
        persistSingleInvoiceDiscount(softDeleted)

        // 2. Recalculate linked CollectionInvoiceEntity if this discount belongs to a booth invoice
        var recalculated = false
        var updatedTotal: Double? = null
        val isDirectAdminDiscount = existing.invoiceId == CajaAdminCollectionEngine.ADMIN_DIRECT_DISCOUNT_INVOICE_ID
        if (!isDirectAdminDiscount && existing.invoiceId.isNotBlank()) {
            val linkedCollectionInv = findInvoiceById(existing.invoiceId, existing.isExternalRental)
            if (linkedCollectionInv != null) {
                val remaining = findInvoiceDiscountsByInvoice(linkedCollectionInv.id, linkedCollectionInv.isExternalRental)
                    .filter { it.evaluationStatusEnum != InvoiceDiscountEvaluationStatus.DELETED_BY_CAJA }
                val newAdminDisc = CajaAdminCollectionEngine.roundMoney(
                    remaining.filter { !it.detailedByRoleEnum.isStandardSeller }.sumOf { it.amount }
                )
                val newSellerDisc = CajaAdminCollectionEngine.roundMoney(
                    remaining.filter { it.detailedByRoleEnum.isStandardSeller }.sumOf { it.amount }
                )
                val newAdminDetail = remaining
                    .filter { !it.detailedByRoleEnum.isStandardSeller }
                    .joinToString(" | ") { "${it.discountTypeLabel}: ${formatNetCurrency("C$", it.amount)}" }
                val newSellerDetail = remaining
                    .filter { it.detailedByRoleEnum.isStandardSeller }
                    .joinToString(" | ") { "${it.discountTypeLabel}: ${formatNetCurrency("C$", it.amount)}" }
                val netBeforeDiscounts = linkedCollectionInv.rawBalanceAfterCommission -
                    linkedCollectionInv.rotatorMovementDeductionAmount
                val adjustedPayable = CajaAdminCollectionEngine.roundMoney(
                    (netBeforeDiscounts + linkedCollectionInv.reclaimedPendingPrizesAmount - newAdminDisc - newSellerDisc)
                        .coerceAtLeast(0.0)
                )
                val newInflow = if (adjustedPayable > 0.0) adjustedPayable else 0.0
                val newOutflow = if (netBeforeDiscounts - newAdminDisc - newSellerDisc < 0.0) {
                    CajaAdminCollectionEngine.roundMoney(-(netBeforeDiscounts - newAdminDisc - newSellerDisc))
                } else {
                    0.0
                }
                val updatedCollectionInv = linkedCollectionInv.copy(
                    adminDiscountAmount = newAdminDisc,
                    adminDiscountDetail = newAdminDetail,
                    sellerDiscountAmount = newSellerDisc,
                    sellerDiscountDetail = newSellerDetail,
                    finalPayableAmount = adjustedPayable,
                    adminCashInflowAmount = newInflow,
                    adminCashOutflowAmount = newOutflow
                )
                persistInvoice(updatedCollectionInv)
                recalculated = true
                updatedTotal = adjustedPayable
            } else {
                // Check if linked to an open CajaAdminInvoiceEntity (FCA-...)
                val cajaInv = internalDao.getCajaAdminInvoiceById(existing.invoiceId)
                if (cajaInv != null && !cajaInv.isConfirmedPaid && !cajaInv.isDeleted) {
                    val wasApproved = existing.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.APPROVED
                    if (wasApproved) {
                        val newAdj = CajaAdminCollectionEngine.roundMoney(cajaInv.cajaAdjustmentAmount + existing.amount)
                        val newFinal = CajaAdminCollectionEngine.roundMoney(
                            (cajaInv.baseNetRequiredByCaja +
                                (if (cajaInv.includeReclaimedPrizes) cajaInv.reclaimedPrizesIncludedAmount else 0.0) +
                                (if (cajaInv.includeAdminLoanDeduction) cajaInv.adminLoanDeductedAmount else 0.0) +
                                newAdj).coerceAtLeast(0.0)
                        )
                        val updatedCajaInv = cajaInv.copy(
                            cajaAdjustmentAmount = newAdj,
                            finalTotalRequiredByCaja = newFinal,
                            cajaNotes = (cajaInv.cajaNotes + " | Descuento ${existing.discountTypeLabel} (-${formatNetCurrency("C$", existing.amount)}) eliminado por ${actor.fullName}.").trim(' ', '|'),
                            updatedAt = serverNowMillis
                        )
                        internalDao.updateCajaAdminInvoice(updatedCajaInv)
                        recalculated = true
                        updatedTotal = newFinal
                    }
                }
            }
        }

        val reportFolio = "RED-${SimpleDateFormat("yyMMdd-HHmm", Locale.US).apply { this.timeZone = timeZone }.format(Date(serverNowMillis))}-${existing.id.take(4).uppercase(Locale.US)}"
        val report = DeletedBillingDiscountReport(
            reportFolio = reportFolio,
            discountId = existing.id,
            invoiceId = existing.invoiceId,
            invoiceFolio = existing.invoiceFolio,
            adminId = existing.adminId,
            adminName = existing.adminName,
            sellerName = existing.sellerName,
            boothCode = existing.boothCode,
            boothName = existing.boothName.ifBlank { "General Facturación" },
            discountTypeLabel = existing.discountTypeLabel.ifBlank { existing.discountTypeEnum.labelEs },
            originalDetail = existing.detail,
            amount = existing.amount,
            originalDateMillis = existing.discountDateMillis,
            detailedByName = existing.detailedByName,
            detailedByRoleLabel = existing.detailedByRoleLabelEs,
            deletedByName = actor.fullName,
            deletedByRoleLabel = actor.roleEnum.labelEs,
            deletedAtMillis = serverNowMillis,
            deletionReason = cleanReason,
            invoiceRecalculated = recalculated,
            updatedInvoiceTotal = updatedTotal
        )

        val dateFmt = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
        val boothTxt = if (report.boothCode.isNotBlank()) "${report.boothCode} • ${report.boothName}" else report.boothName
        val newTotalMsg = if (recalculated && updatedTotal != null) " | Nuevo total: ${formatNetCurrency("C$", updatedTotal)}" else ""

        // 3. Priority notification to the Administrator (via FraudAnomalyAlertEntity, visible in Admin notifications & Admin Caja banner)
        if (!existing.isExternalRental) {
            internalDao.insertFraudAlert(
                FraudAnomalyAlertEntity(
                    tenantId = existing.tenantId,
                    boothId = existing.boothId.ifBlank { "CAJA" },
                    sellerId = existing.adminId,
                    severity = "CRITICAL",
                    category = CajaAdminCollectionEngine.ALERT_CATEGORY_DISCOUNT_DELETED,
                    message = "PRIORIDAD • DESCUENTO ELIMINADO DE FACTURA [$reportFolio] | ID_DESC: ${existing.id} | Factura: ${report.invoiceFolio} | Puesto: $boothTxt | Motivo desc.: ${report.discountTypeLabel} (-${formatNetCurrency("C$", report.amount)}) | Declaró: ${report.detailedByName} (${report.detailedByRoleLabel}) | Eliminó Caja: ${actor.fullName} | Razón: $cleanReason | Fecha: ${dateFmt.format(Date(serverNowMillis))}$newTotalMsg",
                    isResolved = false,
                    createdAt = serverNowMillis
                )
            )
            baseRepo.recordAudit(
                tenantId = existing.tenantId,
                actor = actor,
                action = "INVOICE_DISCOUNT_DELETED_BY_CAJA",
                entityType = "CollectionInvoiceDiscount",
                entityId = existing.id,
                plainDetails = "Reporte $reportFolio: Caja (${actor.fullName}) eliminó descuento ${report.discountTypeLabel} (-${formatNetCurrency("C$", report.amount)}) de ${report.invoiceFolio} (Admin: ${report.adminName}, Puesto: $boothTxt). Motivo eliminación: $cleanReason.$newTotalMsg"
            )
        }

        return Result.success(report)
    }

    /**
     * Restores a discount previously deleted by Caja back to PENDING_REVIEW ("Sin validar / Verificar"),
     * recalculates any linked CollectionInvoiceEntity if applicable, and resolves the associated
     * priority deletion alert so it leaves the Eliminados tab.
     * Supports both soft-deleted rows and legacy hard-deleted alert entries.
     */
    suspend fun restoreDeletedDiscountToPendingReviewByCaja(
        actor: UserEntity,
        adminId: String,
        adminName: String,
        deletedRow: CajaAdminDeletedDiscountRow,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<CollectionInvoiceDiscountEntity> {
        val canRestore = actor.roleEnum == UserRole.CASHIER || actor.roleEnum.isExecutive
        if (!canRestore) {
            return Result.failure(SecurityException("Solo el Departamento de Caja, Gerencia o Dueño puede restaurar descuentos eliminados."))
        }
        val isExt = isExternalScope(actor.tenantId, actor.isExternalRental)
        val restoreNote = "Restaurado de eliminado a verificar por ${actor.fullName}"
        val existing = deletedRow.discountEntityId?.takeIf { it.isNotBlank() }?.let { id ->
            findInvoiceDiscountById(id = id, isExternalHint = isExt)
        }

        val restored: CollectionInvoiceDiscountEntity = if (existing != null) {
            val updated = existing.copy(
                evaluationStatus = InvoiceDiscountEvaluationStatus.PENDING_REVIEW.name,
                evaluatedByUserId = "",
                evaluatedByName = "",
                evaluatedAt = null,
                evaluationNote = restoreNote
            )
            persistSingleInvoiceDiscount(updated)
            updated
        } else {
            // Legacy fallback: discount was hard-deleted before soft-delete existed, rebuild from alert metadata
            val inferredRole = when {
                deletedRow.detailedByRoleLabel.contains("Rotador", ignoreCase = true) ||
                    deletedRow.detailedByName.contains("Rotador", ignoreCase = true) -> UserRole.ROTATOR
                deletedRow.detailedByRoleLabel.contains("Vendedor", ignoreCase = true) ||
                    deletedRow.detailedByName.contains("Vendedor", ignoreCase = true) -> UserRole.SELLER
                else -> UserRole.ADMINISTRATOR
            }
            val cleanDeclarerName = deletedRow.detailedByName
                .substringBefore("(")
                .trim()
                .ifBlank { adminName }
            val inferredType = InvoiceDiscountType.inferFromText(deletedRow.discountTypeLabel)
            val dateKey = DailyDrawRegistryBuilder.dayKeyOf(deletedRow.deletedAtMillis.takeIf { it > 0L } ?: serverNowMillis, timeZone)
            val recreated = CollectionInvoiceDiscountEntity(
                tenantId = actor.tenantId,
                isExternalRental = isExt,
                storagePartition = if (isExt) CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED else CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
                invoiceId = CajaAdminCollectionEngine.ADMIN_DIRECT_DISCOUNT_INVOICE_ID,
                invoiceFolio = deletedRow.invoiceFolio.ifBlank { CajaAdminCollectionEngine.ADMIN_DIRECT_DISCOUNT_FOLIO },
                discountDateKey = dateKey,
                discountDateMillis = deletedRow.deletedAtMillis.takeIf { it > 0L } ?: serverNowMillis,
                discountType = inferredType.name,
                discountTypeLabel = deletedRow.discountTypeLabel.ifBlank { inferredType.labelEs },
                amount = CajaAdminCollectionEngine.roundMoney(deletedRow.amount),
                detail = "${deletedRow.discountTypeLabel} (restaurado desde Eliminados; razón previa: ${deletedRow.reason})",
                boothId = "",
                boothCode = "",
                boothName = deletedRow.boothLabel.ifBlank { "General Facturación" },
                adminId = adminId,
                adminName = adminName,
                sellerId = "",
                sellerName = "",
                detailedByUserId = "",
                detailedByName = cleanDeclarerName,
                detailedByRole = inferredRole.name,
                createdAt = serverNowMillis,
                evaluationStatus = InvoiceDiscountEvaluationStatus.PENDING_REVIEW.name,
                evaluationNote = restoreNote
            )
            persistSingleInvoiceDiscount(recreated)
            recreated
        }

        // Recalculate linked CollectionInvoiceEntity if applicable
        if (restored.invoiceId != CajaAdminCollectionEngine.ADMIN_DIRECT_DISCOUNT_INVOICE_ID && restored.invoiceId.isNotBlank()) {
            val linkedCollectionInv = findInvoiceById(restored.invoiceId, restored.isExternalRental)
            if (linkedCollectionInv != null) {
                val activeDiscounts = findInvoiceDiscountsByInvoice(linkedCollectionInv.id, linkedCollectionInv.isExternalRental)
                    .filter { it.evaluationStatusEnum != InvoiceDiscountEvaluationStatus.DELETED_BY_CAJA }
                val newAdminDisc = CajaAdminCollectionEngine.roundMoney(
                    activeDiscounts.filter { !it.detailedByRoleEnum.isStandardSeller }.sumOf { it.amount }
                )
                val newSellerDisc = CajaAdminCollectionEngine.roundMoney(
                    activeDiscounts.filter { it.detailedByRoleEnum.isStandardSeller }.sumOf { it.amount }
                )
                val newAdminDetail = activeDiscounts
                    .filter { !it.detailedByRoleEnum.isStandardSeller }
                    .joinToString(" | ") { "${it.discountTypeLabel}: ${formatNetCurrency("C$", it.amount)}" }
                val newSellerDetail = activeDiscounts
                    .filter { it.detailedByRoleEnum.isStandardSeller }
                    .joinToString(" | ") { "${it.discountTypeLabel}: ${formatNetCurrency("C$", it.amount)}" }
                val netBeforeDiscounts = linkedCollectionInv.rawBalanceAfterCommission -
                    linkedCollectionInv.rotatorMovementDeductionAmount
                val adjustedPayable = CajaAdminCollectionEngine.roundMoney(
                    (netBeforeDiscounts + linkedCollectionInv.reclaimedPendingPrizesAmount - newAdminDisc - newSellerDisc)
                        .coerceAtLeast(0.0)
                )
                val newInflow = if (adjustedPayable > 0.0) adjustedPayable else 0.0
                val newOutflow = if (netBeforeDiscounts - newAdminDisc - newSellerDisc < 0.0) {
                    CajaAdminCollectionEngine.roundMoney(-(netBeforeDiscounts - newAdminDisc - newSellerDisc))
                } else {
                    0.0
                }
                persistInvoice(
                    linkedCollectionInv.copy(
                        adminDiscountAmount = newAdminDisc,
                        adminDiscountDetail = newAdminDetail,
                        sellerDiscountAmount = newSellerDisc,
                        sellerDiscountDetail = newSellerDetail,
                        finalPayableAmount = adjustedPayable,
                        adminCashInflowAmount = newInflow,
                        adminCashOutflowAmount = newOutflow
                    )
                )
            }
        }

        // Resolve the corresponding priority deletion alert so it leaves the active Eliminados tab
        if (deletedRow.alertId.isNotBlank()) {
            internalDao.getFraudAlertById(deletedRow.alertId)?.let { alert ->
                internalDao.updateFraudAlert(alert.copy(isResolved = true))
            }
        }

        if (!restored.isExternalRental) {
            baseRepo.recordAudit(
                tenantId = restored.tenantId,
                actor = actor,
                action = "INVOICE_DISCOUNT_RESTORED_BY_CAJA",
                entityType = "CollectionInvoiceDiscount",
                entityId = restored.id,
                plainDetails = "Caja (${actor.fullName}) cambió descuento ${restored.discountTypeLabel} (-${formatNetCurrency("C$", restored.amount)}) de Eliminado a Pendiente de verificar (${restored.invoiceFolio}, Admin: ${restored.adminName})."
            )
        }
        return Result.success(restored)
    }

    /**
     * Allows an Administrator to submit a billing discount from "Descuentos Admin" to Caja
     * so Caja can review, approve, and deduct it from billing.
     */
    suspend fun submitAdminDirectCajaDiscount(
        actor: UserEntity,
        type: InvoiceDiscountType,
        amount: Double,
        detail: String,
        booth: BoothEntity?,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<CollectionInvoiceDiscountEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR) {
            return Result.failure(SecurityException("Solo un Administrador puede registrar descuentos en Descuentos Admin."))
        }
        if (actor.compEnum != CompensationType.FIXED) {
            return Result.failure(SecurityException("Solo los Administradores de tipo Salario Fijo pueden enviar descuentos a Caja."))
        }
        val roundedAmount = CajaAdminCollectionEngine.roundMoney(amount)
        if (roundedAmount <= 0.005) {
            return Result.failure(IllegalArgumentException("Ingrese un monto mayor a C$ 0.00."))
        }
        val cleanDetail = detail.trim()
        if (cleanDetail.length < 3) {
            return Result.failure(IllegalArgumentException("Describa el motivo del descuento (mínimo 3 caracteres)."))
        }
        val isExt = isExternalScope(actor.tenantId, actor.isExternalRental)
        if (BoothMonthlyUtilitiesEngine.isUtilityType(type)) {
            if (booth == null) {
                return Result.failure(IllegalArgumentException("Debe seleccionar un puesto asignado para registrar el pago de ${type.labelEs}."))
            }
            if (booth.adminId != actor.id) {
                return Result.failure(SecurityException("Solo puede aplicar ${type.labelEs} a puestos asignados a su usuario."))
            }
            val currentYearMonth = BoothMonthlyUtilitiesEngine.yearMonthKeyOf(serverNowMillis, timeZone)
            val existingScopeDiscounts = getAllDiscountsForScope(isExternal = isExt, tenantId = actor.tenantId)
            val dupErr = BoothMonthlyUtilitiesEngine.validateNoDuplicateUtilityDrafts(
                drafts = listOf(InvoiceDiscountDraft(type, roundedAmount, cleanDetail)),
                boothId = booth.id,
                boothName = booth.name,
                existingDiscounts = existingScopeDiscounts,
                yearMonthKey = currentYearMonth,
                timeZone = timeZone
            )
            if (dupErr != null) {
                return Result.failure(IllegalStateException(dupErr))
            }
        }
        val dateKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val item = CollectionInvoiceDiscountEntity(
            tenantId = actor.tenantId,
            isExternalRental = isExt,
            storagePartition = if (isExt) CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED else CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
            invoiceId = CajaAdminCollectionEngine.ADMIN_DIRECT_DISCOUNT_INVOICE_ID,
            invoiceFolio = CajaAdminCollectionEngine.ADMIN_DIRECT_DISCOUNT_FOLIO,
            discountDateKey = dateKey,
            discountDateMillis = serverNowMillis,
            discountType = type.name,
            discountTypeLabel = type.labelEs,
            amount = roundedAmount,
            detail = cleanDetail,
            boothId = booth?.id.orEmpty(),
            boothCode = booth?.boothCode.orEmpty(),
            boothName = booth?.name ?: "General Facturación",
            adminId = actor.id,
            adminName = actor.fullName,
            sellerId = "",
            sellerName = "",
            detailedByUserId = actor.id,
            detailedByName = actor.fullName,
            detailedByRole = UserRole.ADMINISTRATOR.name,
            createdAt = serverNowMillis,
            evaluationStatus = InvoiceDiscountEvaluationStatus.PENDING_REVIEW.name
        )
        persistSingleInvoiceDiscount(item)
        if (!isExt) {
            baseRepo.recordAudit(
                tenantId = actor.tenantId,
                actor = actor,
                action = "ADMIN_DIRECT_CAJA_DISCOUNT_SUBMITTED",
                entityType = "CollectionInvoiceDiscount",
                entityId = item.id,
                plainDetails = "Admin ${actor.fullName} envió descuento a Caja (${type.labelEs}: -${formatNetCurrency("C$", roundedAmount)}) para descontar de facturación. Motivo: $cleanDetail."
            )
        }
        return Result.success(item)
    }

    /**
     * Persists one or more discount drafts proposed by an Administrator directly on an open
     * generated Caja invoice (`CajaAdminInvoiceEntity`).
     */
    suspend fun createPendingDiscountsForCajaAdminInvoice(
        actor: UserEntity,
        cajaInvoice: CajaAdminInvoiceEntity,
        drafts: List<InvoiceDiscountDraft>,
        booth: BoothEntity?,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<List<CollectionInvoiceDiscountEntity>> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR || actor.id != cajaInvoice.adminId) {
            return Result.failure(SecurityException("Solo el Administrador titular de esta factura puede agregar descuentos."))
        }
        if (actor.compEnum != CompensationType.FIXED || cajaInvoice.adminCompEnum != CompensationType.FIXED) {
            return Result.failure(SecurityException("Solo los Administradores de tipo Salario Fijo pueden agregar descuentos a una factura generada."))
        }
        val validDrafts = drafts.filter { it.amount > 0.005 }
        if (validDrafts.isEmpty()) {
            return Result.failure(IllegalArgumentException("Agregue al menos un descuento con monto mayor a C$ 0.00."))
        }
        if (validDrafts.any { BoothMonthlyUtilitiesEngine.isUtilityType(it.type) }) {
            if (booth == null) {
                return Result.failure(IllegalArgumentException("Debe seleccionar un puesto asignado para registrar Alquiler o Energía."))
            }
            if (booth.adminId != actor.id) {
                return Result.failure(SecurityException("Solo puede aplicar Alquiler o Energía a puestos asignados a su usuario."))
            }
            val currentYearMonth = BoothMonthlyUtilitiesEngine.yearMonthKeyOf(serverNowMillis, timeZone)
            val existingScopeDiscounts = getAllDiscountsForScope(isExternal = false, tenantId = cajaInvoice.tenantId)
            val dupErr = BoothMonthlyUtilitiesEngine.validateNoDuplicateUtilityDrafts(
                drafts = validDrafts,
                boothId = booth.id,
                boothName = booth.name,
                existingDiscounts = existingScopeDiscounts,
                yearMonthKey = currentYearMonth,
                timeZone = timeZone
            )
            if (dupErr != null) {
                return Result.failure(IllegalStateException(dupErr))
            }
        }
        val dateKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val entities = validDrafts.map { d ->
            CollectionInvoiceDiscountEntity(
                tenantId = cajaInvoice.tenantId,
                isExternalRental = false,
                storagePartition = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
                invoiceId = cajaInvoice.id,
                invoiceFolio = cajaInvoice.invoiceFolio,
                discountDateKey = dateKey,
                discountDateMillis = serverNowMillis,
                discountType = d.type.name,
                discountTypeLabel = d.type.labelEs,
                amount = CajaAdminCollectionEngine.roundMoney(d.amount),
                detail = d.detail.trim().ifBlank { d.type.labelEs },
                boothId = booth?.id.orEmpty(),
                boothCode = booth?.boothCode.orEmpty(),
                boothName = booth?.name ?: "Factura Caja",
                adminId = actor.id,
                adminName = actor.fullName,
                sellerId = "",
                sellerName = "",
                detailedByUserId = actor.id,
                detailedByName = actor.fullName,
                detailedByRole = UserRole.ADMINISTRATOR.name,
                createdAt = serverNowMillis,
                evaluationStatus = InvoiceDiscountEvaluationStatus.PENDING_REVIEW.name
            )
        }
        persistInvoiceDiscounts(entities)
        return Result.success(entities)
    }

    /**
     * Records a monthly (01–30/31) local Rent (Alquiler) or Electricity (Energía) payment
     * directly from the Administrator's "Pagos" dashboard. Available to both Fixed-Pay and
     * Commission-based Administrators, strictly enforcing max 1 payment per booth per type per month.
     */
    suspend fun recordAdminMonthlyUtilityPayment(
        actor: UserEntity,
        booth: BoothEntity,
        type: InvoiceDiscountType,
        amount: Double,
        yearMonthKey: String,
        detail: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<CollectionInvoiceDiscountEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo un Administrador o Dirección puede registrar pagos mensuales del local."))
        }
        if (actor.roleEnum == UserRole.ADMINISTRATOR && booth.adminId != actor.id) {
            return Result.failure(SecurityException("Solo puede registrar pagos para puestos asignados a su usuario."))
        }
        if (!BoothMonthlyUtilitiesEngine.isUtilityType(type)) {
            return Result.failure(IllegalArgumentException("Solo se admiten pagos de tipo Alquiler o Energía."))
        }
        val cleanMonth = yearMonthKey.trim()
        if (!cleanMonth.matches(Regex("^\\d{4}-\\d{2}$"))) {
            return Result.failure(IllegalArgumentException("Mes de pago inválido."))
        }
        val roundedAmount = CajaAdminCollectionEngine.roundMoney(amount)
        if (roundedAmount <= 0.005) {
            return Result.failure(IllegalArgumentException("Ingrese un monto mayor a C$ 0.00."))
        }
        val isExt = isExternalScope(booth.tenantId, booth.isExternalRental || actor.isExternalRental)
        val existingScopeDiscounts = getAllDiscountsForScope(isExternal = isExt, tenantId = booth.tenantId)
        val dupErr = BoothMonthlyUtilitiesEngine.validateNoDuplicateUtilityDrafts(
            drafts = listOf(InvoiceDiscountDraft(type, roundedAmount, detail)),
            boothId = booth.id,
            boothName = booth.name,
            existingDiscounts = existingScopeDiscounts,
            yearMonthKey = cleanMonth,
            timeZone = timeZone
        )
        if (dupErr != null) {
            return Result.failure(IllegalStateException(dupErr))
        }
        val paymentMillis = BoothMonthlyUtilitiesEngine.paymentTimestampInsideMonth(
            yearMonthKey = cleanMonth,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        val payDateKey = DailyDrawRegistryBuilder.dayKeyOf(paymentMillis, timeZone)
        val displayDate = AdminFactGenPendEngine.formatDisplayDate(payDateKey)
        val cleanDetail = detail.trim().ifBlank {
            "Pago mensual ${type.labelEs} • ${BoothMonthlyUtilitiesEngine.monthLabelEs(cleanMonth)}"
        }
        val assignedSeller = if (booth.assignedSellerId.isNotBlank()) {
            baseRepo.dao.getUserById(booth.assignedSellerId)
        } else null
        val record = CollectionInvoiceDiscountEntity(
            tenantId = booth.tenantId,
            isExternalRental = isExt,
            storagePartition = if (isExt) CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED else CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
            invoiceId = BoothMonthlyUtilitiesEngine.ADMIN_MONTHLY_UTILITY_PAYMENT_INVOICE_ID,
            invoiceFolio = "${BoothMonthlyUtilitiesEngine.ADMIN_MONTHLY_UTILITY_PAYMENT_FOLIO_PREFIX}-$cleanMonth",
            discountDateKey = payDateKey,
            discountDateMillis = paymentMillis,
            discountType = type.name,
            discountTypeLabel = type.labelEs,
            amount = roundedAmount,
            detail = cleanDetail,
            boothId = booth.id,
            boothCode = booth.boothCode,
            boothName = booth.name,
            adminId = booth.adminId.ifBlank { actor.id },
            adminName = if (booth.adminId == actor.id) actor.fullName else baseRepo.dao.getUserById(booth.adminId)?.fullName.orEmpty().ifBlank { actor.fullName },
            sellerId = assignedSeller?.id.orEmpty(),
            sellerName = assignedSeller?.fullName.orEmpty(),
            detailedByUserId = actor.id,
            detailedByName = actor.fullName,
            detailedByRole = actor.roleEnum.name,
            createdAt = serverNowMillis,
            evaluationStatus = InvoiceDiscountEvaluationStatus.APPROVED.name,
            evaluatedByUserId = actor.id,
            evaluatedByName = actor.fullName,
            evaluatedAt = serverNowMillis,
            evaluationNote = "Pago local mensual registrado el $displayDate por ${actor.fullName}"
        )
        persistSingleInvoiceDiscount(record)
        if (!isExt) {
            baseRepo.recordAudit(
                tenantId = booth.tenantId,
                actor = actor,
                action = BoothMonthlyUtilitiesEngine.AUDIT_ACTION_ADMIN_MONTHLY_UTILITY_PAID,
                entityType = "BoothMonthlyUtilityPayment",
                entityId = record.id,
                plainDetails = "PAGO MENSUAL LOCAL [$cleanMonth] | Tipo: ${record.discountTypeLabel} | Monto: ${formatNetCurrency("C$", roundedAmount)} | Puesto: ${booth.displayBoothCode} ${booth.name} | Fecha: $displayDate | Detalle: $cleanDetail | Registrado por: ${actor.fullName} (${actor.roleEnum.labelEs})."
            )
        }
        return Result.success(record)
    }

    /**
     * Creates a fixed booth discount (`ALQUILER` or `ENERGIA`) managed by the Caja department,
     * strictly allowed ONLY for booths assigned to Fixed-Pay Administrators (`CompensationType.FIXED`).
     */
    suspend fun createCajaFixedBoothDiscount(
        actor: UserEntity,
        booth: BoothEntity,
        admin: UserEntity,
        type: InvoiceDiscountType,
        amount: Double,
        detail: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<CollectionInvoiceDiscountEntity> {
        if (actor.roleEnum != UserRole.CASHIER && !actor.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo el Departamento de Caja o Dirección puede agregar descuentos fijos."))
        }
        if (admin.compEnum != CompensationType.FIXED) {
            return Result.failure(SecurityException("Solo se pueden agregar descuentos fijos a puestos asignados a Administradores de tipo Pago Fijo."))
        }
        if (booth.adminId != admin.id) {
            return Result.failure(IllegalArgumentException("El puesto seleccionado no está asignado a este Administrador."))
        }
        if (type != InvoiceDiscountType.ALQUILER && type != InvoiceDiscountType.ENERGIA) {
            return Result.failure(IllegalArgumentException("Los descuentos fijos solo pueden ser de tipo Alquiler o Energía."))
        }
        val existingForBoothAndType = internalDao.getCollectionInvoiceDiscountsByInvoice(
            CajaAdminCollectionEngine.CAJA_FIXED_DISCOUNT_INVOICE_ID
        ).firstOrNull {
            it.tenantId == actor.tenantId && it.boothId == booth.id && it.discountType == type.name
        }
        if (existingForBoothAndType != null) {
            return Result.failure(
                IllegalStateException(
                    "El puesto ${booth.name} ya tiene un descuento fijo de ${type.labelEs} (${formatNetCurrency("C$", existingForBoothAndType.amount)}). Use «Modificar Cantidad» para ajustarlo."
                )
            )
        }
        val roundedAmount = CajaAdminCollectionEngine.roundMoney(amount)
        if (roundedAmount <= 0.005) {
            return Result.failure(IllegalArgumentException("Ingrese una cantidad mayor a C$ 0.00."))
        }
        val cleanDetail = detail.trim().ifBlank { "${type.labelEs} fijo • ${booth.name}" }
        val dateKey = DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
        val sellerUser = if (booth.assignedSellerId.isNotBlank()) {
            baseRepo.dao.getUserById(booth.assignedSellerId)
        } else null
        val item = CollectionInvoiceDiscountEntity(
            tenantId = actor.tenantId,
            isExternalRental = false,
            storagePartition = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
            invoiceId = CajaAdminCollectionEngine.CAJA_FIXED_DISCOUNT_INVOICE_ID,
            invoiceFolio = CajaAdminCollectionEngine.CAJA_FIXED_DISCOUNT_FOLIO,
            discountDateKey = dateKey,
            discountDateMillis = serverNowMillis,
            discountType = type.name,
            discountTypeLabel = type.labelEs,
            amount = roundedAmount,
            detail = cleanDetail,
            boothId = booth.id,
            boothCode = booth.boothCode,
            boothName = booth.name,
            adminId = admin.id,
            adminName = admin.fullName,
            sellerId = sellerUser?.id.orEmpty(),
            sellerName = sellerUser?.fullName.orEmpty(),
            detailedByUserId = actor.id,
            detailedByName = actor.fullName,
            detailedByRole = actor.roleEnum.name,
            createdAt = serverNowMillis,
            evaluationStatus = InvoiceDiscountEvaluationStatus.APPROVED.name,
            evaluatedByUserId = actor.id,
            evaluatedByName = actor.fullName,
            evaluatedAt = serverNowMillis,
            evaluationNote = "Registrado en Descuentos Fijos por ${actor.fullName}"
        )
        persistSingleInvoiceDiscount(item)
        baseRepo.recordAudit(
            tenantId = actor.tenantId,
            actor = actor,
            action = CajaAdminCollectionEngine.AUDIT_ACTION_FIXED_DISCOUNT_CREATED,
            entityType = "CajaFixedDiscount",
            entityId = item.id,
            plainDetails = "DESCUENTO FIJO CREADO | Tipo: ${type.labelEs} | Puesto: ${booth.boothCode.ifBlank { booth.id }} ${booth.name} | Admin (Pago Fijo): ${admin.fullName} | Cantidad: ${formatNetCurrency("C$", roundedAmount)} | Detalle: $cleanDetail | Registrado por: ${actor.fullName} (${actor.roleEnum.labelEs})."
        )
        return Result.success(item)
    }

    /**
     * Modifies the amount of an existing Caja fixed booth discount (`ALQUILER` or `ENERGIA`)
     * and creates a permanent audit report documenting the previous amount, new amount, delta, and reason.
     */
    suspend fun modifyCajaFixedBoothDiscountAmount(
        actor: UserEntity,
        discountId: String,
        newAmount: Double,
        reason: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<FixedDiscountModificationReport> {
        if (actor.roleEnum != UserRole.CASHIER && !actor.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo el Departamento de Caja o Dirección puede modificar descuentos fijos."))
        }
        val existing = internalDao.getCollectionInvoiceDiscountById(discountId)
            ?: return Result.failure(IllegalArgumentException("No se encontró el descuento fijo seleccionado."))
        if (existing.invoiceId != CajaAdminCollectionEngine.CAJA_FIXED_DISCOUNT_INVOICE_ID) {
            return Result.failure(IllegalArgumentException("Este registro no corresponde a un Descuento Fijo."))
        }
        val roundedNew = CajaAdminCollectionEngine.roundMoney(newAmount)
        if (roundedNew <= 0.005) {
            return Result.failure(IllegalArgumentException("La nueva cantidad debe ser mayor a C$ 0.00."))
        }
        val roundedPrev = CajaAdminCollectionEngine.roundMoney(existing.amount)
        if (kotlin.math.abs(roundedNew - roundedPrev) < 0.005) {
            return Result.failure(IllegalArgumentException("La nueva cantidad debe ser distinta a la actual (${formatNetCurrency("C$", roundedPrev)})."))
        }
        val cleanReason = reason.trim()
        if (cleanReason.length < 3) {
            return Result.failure(IllegalArgumentException("Ingrese el motivo de la modificación para auditoría (mínimo 3 caracteres)."))
        }
        val delta = CajaAdminCollectionEngine.roundMoney(roundedNew - roundedPrev)
        val reportFolio = "AUD-DF-${SimpleDateFormat("yyMMdd-HHmmss", Locale.US).format(Date(serverNowMillis))}"
        val diffPrefix = if (delta >= 0.0) "+" else "-"
        val updated = existing.copy(
            amount = roundedNew,
            evaluatedByUserId = actor.id,
            evaluatedByName = actor.fullName,
            evaluatedAt = serverNowMillis,
            evaluationNote = "Modificado $reportFolio: ${formatNetCurrency("C$", roundedPrev)} → ${formatNetCurrency("C$", roundedNew)} • $cleanReason"
        )
        internalDao.upsertCollectionInvoiceDiscount(updated)
        val report = FixedDiscountModificationReport(
            reportFolio = reportFolio,
            discountId = existing.id,
            discountType = existing.discountType,
            discountTypeLabel = existing.discountTypeLabel.ifBlank { existing.discountTypeEnum.labelEs },
            boothId = existing.boothId,
            boothCode = existing.boothCode,
            boothName = existing.boothName,
            adminId = existing.adminId,
            adminName = existing.adminName,
            previousAmount = roundedPrev,
            newAmount = roundedNew,
            deltaAmount = delta,
            reason = cleanReason,
            modifiedByName = actor.fullName,
            modifiedByRoleLabel = actor.roleEnum.labelEs,
            modifiedAtMillis = serverNowMillis
        )
        baseRepo.recordAudit(
            tenantId = existing.tenantId,
            actor = actor,
            action = CajaAdminCollectionEngine.AUDIT_ACTION_FIXED_DISCOUNT_MODIFIED,
            entityType = "CajaFixedDiscount",
            entityId = existing.id,
            plainDetails = "REPORTE MODIFICACIÓN DESCUENTO FIJO [$reportFolio] | Tipo: ${report.discountTypeLabel} | Puesto: ${report.boothCode.ifBlank { report.boothId }} ${report.boothName} | Admin (Pago Fijo): ${report.adminName} | Anterior: ${formatNetCurrency("C$", roundedPrev)} → Nueva: ${formatNetCurrency("C$", roundedNew)} ($diffPrefix${formatNetCurrency("C$", kotlin.math.abs(delta))}) | Motivo: $cleanReason | Modificado por: ${actor.fullName} (${actor.roleEnum.labelEs})."
        )
        return Result.success(report)
    }

    /**
     * Records the monthly payment of a declared Caja fixed booth discount (`ALQUILER` or `ENERGIA`),
     * preventing duplicate payment in the same `yyyy-MM` month and storing the exact payment date
     * so bi-monthly intervals (`01-15` and `16-30/31`) evaluate accurately.
     */
    suspend fun payCajaFixedBoothDiscountMonthly(
        actor: UserEntity,
        fixedDiscountId: String,
        yearMonthKey: String,
        paymentDateMillis: Long = System.currentTimeMillis(),
        note: String = "",
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<CollectionInvoiceDiscountEntity> {
        if (actor.roleEnum != UserRole.CASHIER && !actor.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo el Departamento de Caja o Dirección puede pagar descuentos fijos."))
        }
        val fixed = internalDao.getCollectionInvoiceDiscountById(fixedDiscountId)
            ?: return Result.failure(IllegalArgumentException("No se encontró el descuento fijo declarado."))
        if (fixed.invoiceId != CajaAdminCollectionEngine.CAJA_FIXED_DISCOUNT_INVOICE_ID) {
            return Result.failure(IllegalArgumentException("El registro seleccionado no es un Descuento Fijo."))
        }
        val booth = baseRepo.dao.getBoothById(fixed.boothId)
            ?: return Result.failure(IllegalStateException("El puesto ${fixed.boothName} ya no existe."))
        val admin = baseRepo.dao.getUserById(booth.adminId)
        if (admin == null || admin.compEnum != CompensationType.FIXED) {
            return Result.failure(SecurityException("Solo se pueden pagar descuentos fijos de puestos asignados a Administradores de tipo Pago Fijo."))
        }
        val cleanMonth = yearMonthKey.trim()
        if (!cleanMonth.matches(Regex("^\\d{4}-\\d{2}$"))) {
            return Result.failure(IllegalArgumentException("Mes de pago inválido."))
        }
        val paymentId = CajaAdminCollectionEngine.fixedDiscountPaymentId(fixed.id, cleanMonth)
        val alreadyPaid = internalDao.getCollectionInvoiceDiscountById(paymentId)
        if (alreadyPaid != null) {
            return Result.failure(IllegalStateException("El descuento ${fixed.discountTypeLabel} de ${booth.name} ya fue pagado para $cleanMonth."))
        }
        val payDateKey = DailyDrawRegistryBuilder.dayKeyOf(paymentDateMillis, timeZone)
        val displayDate = AdminFactGenPendEngine.formatDisplayDate(payDateKey)
        val cleanNote = note.trim().ifBlank { "Pago mensual ${fixed.discountTypeLabel} • Mes $cleanMonth" }
        val paymentRecord = CollectionInvoiceDiscountEntity(
            id = paymentId,
            tenantId = fixed.tenantId,
            isExternalRental = false,
            storagePartition = CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL,
            invoiceId = CajaAdminCollectionEngine.CAJA_FIXED_DISCOUNT_PAYMENT_INVOICE_ID,
            invoiceFolio = "PAG-DF-$cleanMonth",
            discountDateKey = payDateKey,
            discountDateMillis = paymentDateMillis,
            discountType = fixed.discountType,
            discountTypeLabel = fixed.discountTypeLabel,
            amount = CajaAdminCollectionEngine.roundMoney(fixed.amount),
            detail = cleanNote,
            boothId = booth.id,
            boothCode = booth.boothCode,
            boothName = booth.name,
            adminId = admin.id,
            adminName = admin.fullName,
            sellerId = fixed.id, // Reference to source declared fixed discount
            sellerName = "",
            detailedByUserId = actor.id,
            detailedByName = actor.fullName,
            detailedByRole = actor.roleEnum.name,
            createdAt = paymentDateMillis,
            evaluationStatus = InvoiceDiscountEvaluationStatus.APPROVED.name,
            evaluatedByUserId = actor.id,
            evaluatedByName = actor.fullName,
            evaluatedAt = paymentDateMillis,
            evaluationNote = "Pagado el $displayDate por ${actor.fullName}"
        )
        persistSingleInvoiceDiscount(paymentRecord)
        baseRepo.recordAudit(
            tenantId = fixed.tenantId,
            actor = actor,
            action = CajaAdminCollectionEngine.AUDIT_ACTION_FIXED_DISCOUNT_PAID,
            entityType = "CajaFixedDiscountPayment",
            entityId = paymentRecord.id,
            plainDetails = "PAGO MENSUAL DESCUENTO FIJO [$cleanMonth] | Tipo: ${paymentRecord.discountTypeLabel} | Cantidad: ${formatNetCurrency("C$", paymentRecord.amount)} | Puesto: ${booth.boothCode.ifBlank { booth.id }} ${booth.name} | Admin: ${admin.fullName} | Fecha pago: $displayDate | Nota: $cleanNote | Pagado por: ${actor.fullName} (${actor.roleEnum.labelEs})."
        )
        return Result.success(paymentRecord)
    }

    /**
     * Ensures every finished draw key inside [invoice] is persisted and marked `COLLECTED` ("Cobrado")
     * in `finished_draw_records`, and updates matching booth tickets to `SETTLED`.
     */
    private suspend fun markIncludedDrawsAsCollected(
        invoice: CollectionInvoiceEntity,
        serverNowMillis: Long,
        timeZone: TimeZone
    ) {
        val targetKeys = CollectionInvoiceEngine.parseDrawKeys(invoice.includedDrawKeysCsv)
        if (targetKeys.isEmpty()) return

        val tenantId = invoice.tenantId
        val boothId = invoice.boothId

        val draws = internalDao.observeDrawsByTenant(tenantId).first()
        val booths = internalDao.observeBoothsByTenant(tenantId).first()
        val users = internalDao.observeUsersByTenant(tenantId).first()
        val allTickets = internalDao.observeTicketsByTenant(tenantId).first()
        val existingRecords = internalDao.getFinishedDrawRecordsByTenant(tenantId)

        val boothsById = booths.associateBy { it.id }
        val normalizedBoothCode = invoice.boothCode.trim()
        fun matchesInvoiceBooth(recBoothId: String, recBoothCode: String = ""): Boolean {
            if (recBoothId == boothId) return true
            if (normalizedBoothCode.isBlank()) return false
            val resolvedCode = recBoothCode.ifBlank { boothsById[recBoothId]?.boothCode.orEmpty() }.trim()
            return resolvedCode.equals(normalizedBoothCode, ignoreCase = true)
        }

        val boothTickets = allTickets.filter { t ->
            !t.isVoided && !t.isPosDraft && matchesInvoiceBooth(t.boothId, t.boothCode)
        }

        val liveSnapshots = FinishedDrawSnapshotBuilder.buildFinishedSnapshots(
            tenantId = tenantId,
            draws = draws,
            booths = booths,
            users = users,
            tickets = boothTickets,
            existingSnapshots = existingRecords,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        // Merge ALL persisted + live snapshots (both Seller and Rotator) for this booth matching the invoice's included (drawId, shiftDayKey)
        val merged = LinkedHashMap<String, FinishedDrawRecordEntity>()
        existingRecords.filter { matchesInvoiceBooth(it.boothId) }.forEach { merged[it.id] = it }
        liveSnapshots.filter { matchesInvoiceBooth(it.boothId) }.forEach { snap ->
            if (snap.id !in merged) merged[snap.id] = snap
        }

        val toMarkCollected = merged.values
            .filter { (it.drawId to it.shiftDayKey) in targetKeys }
            .map { it.copy(collectionStatus = "COLLECTED") }

        if (toMarkCollected.isNotEmpty()) {
            internalDao.upsertFinishedDrawRecords(toMarkCollected)
        }

        val matchingBoothIds = (listOf(boothId) + toMarkCollected.map { it.boothId }).distinct()
        targetKeys.forEach { (drawId, dayKey) ->
            matchingBoothIds.forEach { targetBoothId ->
                internalDao.markFinishedDrawRecordCollectedForBoothDrawDay(
                    tenantId = tenantId,
                    boothId = targetBoothId,
                    drawId = drawId,
                    shiftDayKey = dayKey
                )
            }
        }

        // Also settle matching tickets (both Seller and Rotator) so Segregated Accounting reflects collection immediately
        val ticketsToSettle = boothTickets.filter { t ->
            val dayKey = FinishedDrawSnapshotBuilder.dayKeyOf(t.createdAt, timeZone)
            (t.drawId to dayKey) in targetKeys && t.shiftStateEnum != ShiftAccountingState.SETTLED
        }.map { it.copy(shiftState = ShiftAccountingState.SETTLED.name) }

        if (ticketsToSettle.isNotEmpty()) {
            internalDao.updateTickets(ticketsToSettle)
        }
    }

    /**
     * Marks all internal corporate finished draw records included in [deliveredInvoices] as
     * `PAID_TO_CAJA` ("Pagado a Caja") once the Administrator delivers the money to the Caja
     * department, then reconciles `daily_draw_registry` and `draws` ("Estado Caja Corporativa").
     */
    private suspend fun markDeliveredInvoiceDrawsAsPaidToCaja(
        tenantId: String,
        deliveredInvoices: List<CollectionInvoiceEntity>,
        serverNowMillis: Long
    ) {
        if (tenantId != SecurityConstants.TENANT_INTERNAL || deliveredInvoices.isEmpty()) return

        val booths = internalDao.observeBoothsByTenant(tenantId).first()
        val boothsById = booths.associateBy { it.id }
        val existingRecords = internalDao.getFinishedDrawRecordsByTenant(tenantId)

        deliveredInvoices.forEach { invoice ->
            val targetKeys = CollectionInvoiceEngine.parseDrawKeys(invoice.includedDrawKeysCsv)
            if (targetKeys.isEmpty()) return@forEach

            val normalizedCode = invoice.boothCode.trim()
            val matchingBoothIds = buildSet {
                add(invoice.boothId)
                if (normalizedCode.isNotBlank()) {
                    booths.filter { it.boothCode.trim().equals(normalizedCode, ignoreCase = true) }
                        .forEach { add(it.id) }
                    existingRecords.filter { rec ->
                        val resolved = boothsById[rec.boothId]?.boothCode.orEmpty().trim()
                        resolved.equals(normalizedCode, ignoreCase = true)
                    }.forEach { add(it.boothId) }
                }
            }

            targetKeys.forEach { (drawId, dayKey) ->
                matchingBoothIds.forEach { targetBoothId ->
                    internalDao.markFinishedDrawRecordPaidToCajaForBoothDrawDay(
                        tenantId = tenantId,
                        boothId = targetBoothId,
                        drawId = drawId,
                        shiftDayKey = dayKey,
                        paidAt = serverNowMillis
                    )
                }
            }
        }

        // Reconcile daily_draw_registry and master draws for internal corporate system
        val updatedRecords = internalDao.getFinishedDrawRecordsByTenant(tenantId)
        val draws = internalDao.observeDrawsByTenant(tenantId).first()
        val tickets = internalDao.observeTicketsByTenant(tenantId).first()
        val existingDaily = internalDao.getDailyDrawRegistryByTenant(tenantId)

        val dailyUpdates = DailyDrawRegistryBuilder.buildEntriesToUpsert(
            tenantId = tenantId,
            draws = draws,
            existingEntries = existingDaily,
            serverNowMillis = serverNowMillis,
            finishedRecords = updatedRecords,
            tickets = tickets
        )
        if (dailyUpdates.isNotEmpty()) {
            internalDao.upsertDailyDrawRegistryEntries(dailyUpdates)
        }
        draws.forEach { draw ->
            val desiredCajaStatus = DailyDrawRegistryBuilder.computeCajaPaymentStatusForDraw(
                draw = draw,
                finishedRecords = updatedRecords,
                tickets = tickets
            )
            if (draw.cajaPaymentStatus != desiredCajaStatus) {
                internalDao.updateDraw(draw.copy(cajaPaymentStatus = desiredCajaStatus))
            }
        }
    }

    private suspend fun findInvoiceDiscountsByInvoice(
        invoiceId: String,
        isExternalHint: Boolean
    ): List<CollectionInvoiceDiscountEntity> {
        return if (isExternalHint) {
            externalDao.getExternalCollectionInvoiceDiscountsByInvoice(invoiceId)
                .ifEmpty { internalDao.getCollectionInvoiceDiscountsByInvoice(invoiceId) }
        } else {
            internalDao.getCollectionInvoiceDiscountsByInvoice(invoiceId)
                .ifEmpty { externalDao.getExternalCollectionInvoiceDiscountsByInvoice(invoiceId) }
        }
    }

    /**
     * Deletes an emitted collection invoice ONLY if it has NOT yet been paid by the Seller
     * (`CollectionInvoiceStatus.PENDING_COLLECTION`).
     *
     * Completely reverses every side effect on Seller draws, reclaimed pending prizes,
     * independent invoice discounts, and Caja accounting, records an immutable audit entry,
     * and returns a printable [DeletedPendingInvoiceReport].
     */
    suspend fun deleteUnpaidPendingCollectionInvoice(
        actor: UserEntity,
        invoiceId: String,
        deletionReason: String = "",
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Result<DeletedPendingInvoiceReport> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(
                SecurityException("Solo el Administrador asignado o Gerencia/Dueño puede eliminar facturas pendientes por cobrar.")
            )
        }
        val existing = findInvoiceById(
            id = invoiceId,
            isExternalHint = isExternalScope(actor.tenantId, actor.isExternalRental)
        ) ?: return Result.failure(IllegalArgumentException("Factura de cobro no encontrada."))

        if (actor.roleEnum == UserRole.ADMINISTRATOR && existing.adminId != actor.id) {
            return Result.failure(
                SecurityException("Solo puede eliminar facturas pendientes emitidas para sus propios puestos asignados.")
            )
        }
        if (existing.statusEnum != CollectionInvoiceStatus.PENDING_COLLECTION) {
            return Result.failure(
                IllegalStateException(
                    "No se puede eliminar la factura ${existing.invoiceFolio}: el vendedor ya registró el pago o confirmación (estado actual: ${existing.statusEnum.adminLabelEs})."
                )
            )
        }

        val isExt = isExternalScope(existing.tenantId, existing.isExternalRental)
        val linkedDiscounts = findInvoiceDiscountsByInvoice(existing.id, isExternalHint = isExt)
        val linkedReclaimedPrizes = findReclaimedPrizesByInvoice(existing.id, isExternalHint = isExt)
        val targetDrawKeys = CollectionInvoiceEngine.parseDrawKeys(existing.includedDrawKeysCsv)
        val drawDetails = CollectionInvoiceEngine.parseDrawDetails(existing.includedDrawDetailsCsv)

        // 1. Revert any reclaimed pending winning prizes back to normal Seller custody
        linkedReclaimedPrizes.forEach { rec ->
            internalDao.updateTicketPrizeReclaimStatus(
                folioUuid = rec.ticketFolioUuid,
                reclaimed = false,
                status = "",
                adminName = "",
                invoiceFolio = "",
                reclaimedAt = null
            )
            internalDao.updateWinningNumberSalePrizeReclaimStatus(
                folioUuid = rec.ticketFolioUuid,
                reclaimed = false,
                status = "",
                adminName = "",
                invoiceFolio = "",
                reclaimedAt = null,
                updatedAt = serverNowMillis
            )
        }
        internalDao.deleteReclaimedPendingPrizesByInvoice(existing.id)
        externalDao.deleteExternalReclaimedPendingPrizesByInvoice(existing.id)

        // 2. Delete all invoice discounts attached to this unpaid invoice (reversing Discounts table & Admin Op. offset)
        internalDao.deleteCollectionInvoiceDiscountsByInvoice(existing.id)
        externalDao.deleteExternalCollectionInvoiceDiscountsByInvoice(existing.id)

        // 3. Ensure all included Seller draws remain PENDING (uncollected) in finished_draw_records
        if (targetDrawKeys.isNotEmpty()) {
            val booths = internalDao.observeBoothsByTenant(existing.tenantId).first()
            val normalizedCode = existing.boothCode.trim()
            val matchingBoothIds = buildList {
                add(existing.boothId)
                if (normalizedCode.isNotBlank()) {
                    booths.filter { it.boothCode.trim().equals(normalizedCode, ignoreCase = true) }
                        .forEach { add(it.id) }
                }
            }.distinct()

            targetDrawKeys.forEach { (drawId, dayKey) ->
                matchingBoothIds.forEach { bId ->
                    internalDao.markFinishedDrawRecordPendingForBoothDrawDay(
                        tenantId = existing.tenantId,
                        boothId = bId,
                        drawId = drawId,
                        shiftDayKey = dayKey
                    )
                }
            }
        }

        // 4. Delete the unpaid collection invoice row itself so booth Caja returns cleanly to pre-invoice state
        if (isExt) {
            externalDao.deleteExternalCollectionInvoiceById(existing.id)
            internalDao.deleteCollectionInvoiceById(existing.id)
        } else {
            internalDao.deleteCollectionInvoiceById(existing.id)
        }

        val cleanReason = deletionReason.trim().ifBlank {
            "Eliminación de factura pendiente por cobrar antes de pago del vendedor"
        }
        val compLabel = buildString {
            append(existing.sellerCompEnum.labelEs)
            if (existing.sellerCompEnum == CompensationType.PERCENTAGE) {
                append(" (${"%.1f".format(existing.sellerCommissionPct)}%)")
            }
        }
        val revertedDiscountsTotal = linkedDiscounts.sumOf { it.amount }
        val revertedReclaimedTotal = linkedReclaimedPrizes.sumOf { it.prizeAmount }
        val restoredDrawsCount = maxOf(existing.pendingDrawsCount, targetDrawKeys.size)

        val report = DeletedPendingInvoiceReport(
            reportFolio = "ELIM-${existing.invoiceFolio}",
            deletedAt = serverNowMillis,
            deletedByUserId = actor.id,
            deletedByName = actor.fullName,
            deletedByRole = actor.roleEnum,
            deletionReason = cleanReason,
            invoiceFolio = existing.invoiceFolio,
            isExternalRental = isExt,
            invoiceCreatedAt = existing.createdAt,
            boothId = existing.boothId,
            boothCode = existing.boothCode,
            boothName = existing.boothName,
            sellerName = existing.sellerName,
            adminName = existing.adminName,
            sellerCompensationLabel = compLabel,
            pendingDrawsCount = existing.pendingDrawsCount,
            includedDrawsSummary = existing.includedDrawsSummary,
            drawDetails = drawDetails,
            totalSales = existing.totalSales,
            totalPrizes = existing.totalPrizes,
            sellerCommissionAmount = existing.sellerCommissionAmount,
            adminDiscountAmount = existing.adminDiscountAmount,
            adminDiscountDetail = existing.adminDiscountDetail,
            reclaimedPendingPrizesAmount = existing.reclaimedPendingPrizesAmount,
            reclaimedPendingPrizesCount = existing.reclaimedPendingPrizesCount,
            reclaimedPendingPrizeFoliosCsv = existing.reclaimedPendingPrizeFoliosCsv,
            adminNegativeCoverAmount = existing.adminNegativeCoverAmount,
            finalPayableAmount = existing.finalPayableAmount,
            revertedDiscountsCount = linkedDiscounts.size,
            revertedDiscountsTotal = revertedDiscountsTotal,
            revertedReclaimedPrizesCount = linkedReclaimedPrizes.size,
            revertedReclaimedPrizesTotal = revertedReclaimedTotal,
            restoredDrawsCount = restoredDrawsCount
        )

        val deletedEntity = DeletedCollectionInvoiceEntity(
            id = "del_${existing.id}",
            reportFolio = report.reportFolio,
            invoiceId = existing.id,
            invoiceFolio = existing.invoiceFolio,
            tenantId = existing.tenantId,
            isExternalRental = isExt,
            storagePartition = if (isExt) {
                CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED
            } else {
                CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL
            },
            adminId = existing.adminId,
            adminName = existing.adminName,
            boothId = existing.boothId,
            boothCode = existing.boothCode,
            boothName = existing.boothName,
            sellerId = existing.sellerId,
            sellerName = existing.sellerName,
            sellerCompensationLabel = compLabel,
            pendingDrawsCount = existing.pendingDrawsCount,
            includedDrawsSummary = existing.includedDrawsSummary,
            includedDrawDetailsCsv = existing.includedDrawDetailsCsv,
            totalSales = existing.totalSales,
            totalPrizes = existing.totalPrizes,
            sellerCommissionAmount = existing.sellerCommissionAmount,
            adminDiscountAmount = existing.adminDiscountAmount,
            adminDiscountDetail = existing.adminDiscountDetail,
            reclaimedPendingPrizesAmount = existing.reclaimedPendingPrizesAmount,
            reclaimedPendingPrizesCount = existing.reclaimedPendingPrizesCount,
            reclaimedPendingPrizeFoliosCsv = existing.reclaimedPendingPrizeFoliosCsv,
            adminNegativeCoverAmount = existing.adminNegativeCoverAmount,
            finalPayableAmount = existing.finalPayableAmount,
            revertedDiscountsCount = linkedDiscounts.size,
            revertedDiscountsTotal = revertedDiscountsTotal,
            revertedReclaimedPrizesCount = linkedReclaimedPrizes.size,
            revertedReclaimedPrizesTotal = revertedReclaimedTotal,
            restoredDrawsCount = restoredDrawsCount,
            deletedByUserId = actor.id,
            deletedByName = actor.fullName,
            deletedByRole = actor.role,
            deletionReason = cleanReason,
            invoiceCreatedAt = existing.createdAt,
            deletedAt = serverNowMillis
        )
        if (isExt) {
            externalDao.upsertExternalDeletedCollectionInvoice(deletedEntity)
        } else {
            internalDao.upsertDeletedCollectionInvoice(deletedEntity)
        }

        if (!isExt) {
            baseRepo.recordAudit(
                tenantId = existing.tenantId,
                actor = actor,
                action = "COLLECTION_INVOICE_PENDING_DELETED",
                entityType = "CollectionInvoice",
                entityId = existing.id,
                plainDetails = "Reporte ${report.reportFolio}: Factura pendiente NO pagada ${existing.invoiceFolio} (${existing.boothName} / ${existing.sellerName}) eliminada por ${actor.fullName}. " +
                    "Motivo: $cleanReason. " +
                    "Revertidos: $restoredDrawsCount sorteo(s) a Pendiente, ${linkedDiscounts.size} descuento(s) (-C$ ${"%.2f".format(revertedDiscountsTotal)}), " +
                    "${linkedReclaimedPrizes.size} premio(s) pendiente(s) (C$ ${"%.2f".format(revertedReclaimedTotal)}). " +
                    "Importes anulados: Ventas C$ ${"%.2f".format(existing.totalSales)}, Premios C$ ${"%.2f".format(existing.totalPrizes)}, Total Factura C$ ${"%.2f".format(existing.finalPayableAmount)}."
            )
        }

        return Result.success(report)
    }

    /**
     * Requires and receives all pending cash currently held by a Rotator ("Cobro Rotador"),
     * persisting an immutable [RotatorCashCollectionEntity] receipt and audit trail entry
     * for future auditing and delivery report printing.
     */
    suspend fun collectRotatorCash(
        actor: UserEntity,
        tenantId: String,
        workspace: RotatorCollectionWorkspace,
        notes: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<RotatorCashCollectionEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(
                SecurityException("Solo el Administrador asignado o Gerencia/Dueño puede requerir y recibir el dinero del Rotador.")
            )
        }
        if (!workspace.hasPendingCashToCollect) {
            val msg = if (workspace.activeOpenDrawRows.isNotEmpty()) {
                "Solo se puede requerir dinero de sorteos asignados ya terminados. Los sorteos activos en curso aún no pueden facturarse."
            } else {
                "El rotador ${workspace.rotatorName} no tiene sorteos terminados pendientes de cobro."
            }
            return Result.failure(IllegalStateException(msg))
        }

        val isExt = isExternalScope(
            tenantId = tenantId,
            isExternalFlag = actor.isExternalRental
        )
        val suffix = UUID.randomUUID().toString().replace("-", "").take(4)
        val folio = RotatorCollectionEngine.buildCollectionFolio(
            serverNowMillis = serverNowMillis,
            rotatorName = workspace.rotatorName,
            sequenceSuffix = suffix
        )
        val boothNameByDrawId = workspace.pendingDrawRows.associate { it.drawId to it.boothName }
        val netAmt = workspace.pendingNetToCollect
        val inflow = if (netAmt > 0.005) netAmt else 0.0
        val outflow = if (netAmt < -0.005) kotlin.math.abs(netAmt) else 0.0

        val record = RotatorCashCollectionEntity(
            collectionFolio = folio,
            tenantId = tenantId,
            isExternalRental = isExt,
            storagePartition = if (isExt) {
                CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED
            } else {
                CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL
            },
            adminId = actor.id,
            adminName = actor.fullName,
            rotatorId = workspace.rotatorId,
            rotatorName = workspace.rotatorName,
            rotatorUsername = workspace.rotatorUsername,
            boothIdsCsv = workspace.coveredBoothIds.joinToString(","),
            boothNamesSummary = workspace.coveredBoothNames.joinToString(", "),
            includedDrawsCount = workspace.pendingDrawRows.size,
            includedDrawKeysCsv = RotatorCollectionEngine.encodeDrawKeys(workspace.pendingDrawRows),
            includedDrawDetailsCsv = RotatorCollectionEngine.encodeDrawDetails(workspace.pendingDrawRows),
            collectedSaleFoliosCsv = workspace.pendingSaleFolios.joinToString(","),
            collectedPaidPrizeFoliosCsv = workspace.pendingPaidPrizeFolios.joinToString(","),
            paidPrizeDetailsCsv = RotatorCollectionEngine.encodePaidPrizeDetails(
                paidTickets = workspace.pendingPaidWinningTickets,
                boothsByDrawIdFallback = boothNameByDrawId
            ),
            totalSoldTicketsCount = workspace.pendingTotalSoldTicketsCount,
            paidWinningTicketsCount = workspace.pendingPaidWinningTickets.size,
            voidedTicketsCount = workspace.pendingVoidedTicketsCount,
            voidedTicketsAmount = workspace.pendingVoidedTicketsAmount,
            totalSales = workspace.pendingTotalSales,
            totalPrizesPaid = workspace.pendingTotalPrizesPaid,
            netCollectedAmount = netAmt,
            adminCashInflowAmount = inflow,
            adminCashOutflowAmount = outflow,
            notes = notes.trim(),
            createdAt = serverNowMillis,
            collectionStatus = RotatorCollectionStatus.PAID.name,
            rotatorPaidAt = serverNowMillis,
            rotatorPaidByUserId = workspace.rotatorId,
            rotatorPaidByName = workspace.rotatorName,
            adminConfirmedAt = serverNowMillis,
            adminConfirmedByUserId = actor.id,
            adminConfirmedByName = actor.fullName,
            rotatorCompensationType = workspace.rotatorCompensationType.name,
            commissionPct = workspace.rotatorCommissionPct,
            commissionDeductionAmount = workspace.pendingCommissionDeduction,
            baseNetBeforeRotatorDiscounts = netAmt
        )

        if (isExt) {
            externalDao.upsertExternalRotatorCashCollection(record)
        } else {
            internalDao.upsertRotatorCashCollection(record)
        }

        if (!isExt) {
            baseRepo.recordAudit(
                tenantId = tenantId,
                actor = actor,
                action = "ROTATOR_CASH_COLLECTED",
                entityType = "RotatorCashCollection",
                entityId = record.id,
                plainDetails = "Cobro Rotador ${record.collectionFolio}: Administrador ${actor.fullName} requirió y recibió dinero de ${record.rotatorName} " +
                    "(${record.includedDrawsCount} sorteos terminados en ${record.boothNamesSummary.ifBlank { "Puesto" }}). " +
                    "Ventas: C$ ${"%.2f".format(record.totalSales)}, Premios Pagados: -C$ ${"%.2f".format(record.totalPrizesPaid)}" +
                    (if (record.commissionDeductionAmount > 0.005) ", Comisión (${"%.1f".format(record.commissionPct)}%): -C$ ${"%.2f".format(record.commissionDeductionAmount)}" else "") +
                    ", Total Neto Recibido: C$ ${"%.2f".format(record.netCollectedAmount)}." +
                    if (record.notes.isNotBlank()) " Obs.: ${record.notes}" else ""
            )
        }

        return Result.success(record)
    }

    /**
     * Administrator sends a formal payment invoice (`PENDING_ROTATOR_PAYMENT`) to the Rotator
     * strictly for FINISHED draws, automatically applying the commission deduction when the
     * Rotator operates under PERCENTAGE compensation.
     */
    suspend fun requestRotatorCashInvoice(
        actor: UserEntity,
        tenantId: String,
        workspace: RotatorCollectionWorkspace,
        notes: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<RotatorCashCollectionEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(
                SecurityException("Solo el Administrador asignado o Gerencia/Dueño puede emitir una factura de cobro al Rotador.")
            )
        }
        if (!workspace.hasPendingCashToCollect) {
            val msg = if (workspace.activeOpenDrawRows.isNotEmpty()) {
                "Solo se pueden facturar sorteos asignados ya terminados. Los sorteos activos en curso aún no pueden requerirse."
            } else {
                "El rotador ${workspace.rotatorName} no tiene sorteos terminados pendientes por facturar."
            }
            return Result.failure(IllegalStateException(msg))
        }

        val isExt = isExternalScope(tenantId = tenantId, isExternalFlag = actor.isExternalRental)
        val suffix = UUID.randomUUID().toString().replace("-", "").take(4)
        val folio = RotatorCollectionEngine.buildCollectionFolio(
            serverNowMillis = serverNowMillis,
            rotatorName = workspace.rotatorName,
            sequenceSuffix = suffix
        )
        val boothNameByDrawId = workspace.pendingDrawRows.associate { it.drawId to it.boothName }
        val netAmt = workspace.pendingNetToCollect
        val inflow = if (netAmt > 0.005) netAmt else 0.0
        val outflow = if (netAmt < -0.005) kotlin.math.abs(netAmt) else 0.0

        val record = RotatorCashCollectionEntity(
            collectionFolio = folio,
            tenantId = tenantId,
            isExternalRental = isExt,
            storagePartition = if (isExt) {
                CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED
            } else {
                CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL
            },
            adminId = actor.id,
            adminName = actor.fullName,
            rotatorId = workspace.rotatorId,
            rotatorName = workspace.rotatorName,
            rotatorUsername = workspace.rotatorUsername,
            boothIdsCsv = workspace.coveredBoothIds.joinToString(","),
            boothNamesSummary = workspace.coveredBoothNames.joinToString(", "),
            includedDrawsCount = workspace.pendingDrawRows.size,
            includedDrawKeysCsv = RotatorCollectionEngine.encodeDrawKeys(workspace.pendingDrawRows),
            includedDrawDetailsCsv = RotatorCollectionEngine.encodeDrawDetails(workspace.pendingDrawRows),
            collectedSaleFoliosCsv = workspace.pendingSaleFolios.joinToString(","),
            collectedPaidPrizeFoliosCsv = workspace.pendingPaidPrizeFolios.joinToString(","),
            paidPrizeDetailsCsv = RotatorCollectionEngine.encodePaidPrizeDetails(
                paidTickets = workspace.pendingPaidWinningTickets,
                boothsByDrawIdFallback = boothNameByDrawId
            ),
            totalSoldTicketsCount = workspace.pendingTotalSoldTicketsCount,
            paidWinningTicketsCount = workspace.pendingPaidWinningTickets.size,
            voidedTicketsCount = workspace.pendingVoidedTicketsCount,
            voidedTicketsAmount = workspace.pendingVoidedTicketsAmount,
            totalSales = workspace.pendingTotalSales,
            totalPrizesPaid = workspace.pendingTotalPrizesPaid,
            netCollectedAmount = netAmt,
            adminCashInflowAmount = inflow,
            adminCashOutflowAmount = outflow,
            notes = notes.trim(),
            createdAt = serverNowMillis,
            collectionStatus = RotatorCollectionStatus.PENDING_ROTATOR_PAYMENT.name,
            rotatorCompensationType = workspace.rotatorCompensationType.name,
            commissionPct = workspace.rotatorCommissionPct,
            commissionDeductionAmount = workspace.pendingCommissionDeduction,
            baseNetBeforeRotatorDiscounts = netAmt
        )

        if (isExt) {
            externalDao.upsertExternalRotatorCashCollection(record)
        } else {
            internalDao.upsertRotatorCashCollection(record)
        }

        if (!isExt) {
            baseRepo.recordAudit(
                tenantId = tenantId,
                actor = actor,
                action = "ROTATOR_INVOICE_REQUESTED",
                entityType = "RotatorCashCollection",
                entityId = record.id,
                plainDetails = "Factura Rotador ${record.collectionFolio} enviada a ${record.rotatorName} por ${actor.fullName} (${record.includedDrawsCount} sorteos terminados). " +
                    (if (record.commissionDeductionAmount > 0.005) "Comisión automática (${"%.1f".format(record.commissionPct)}%): -C$ ${"%.2f".format(record.commissionDeductionAmount)}. " else "") +
                    "Estado: Pendiente de Pago. Neto requerido: C$ ${"%.2f".format(record.netCollectedAmount)}."
            )
        }

        return Result.success(record)
    }

    /**
     * Rotator pays an existing invoice required by their Administrator (`PENDING_ROTATOR_PAYMENT` -> `PAYMENT_SENT_PENDING_CONFIRM`),
     * optionally adding categorized expense discounts (Comida, Transporte, Recarga, Otros) and modifying their delivery amount.
     */
    suspend fun rotatorPayCollectionInvoice(
        actor: UserEntity,
        invoiceId: String,
        expenseDiscounts: List<RotatorInvoiceExpenseDiscount> = emptyList(),
        modifiedDeliveryAmount: Double? = null,
        deliveryModificationNote: String = "",
        paymentNote: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<RotatorCashCollectionEntity> {
        if (actor.roleEnum != UserRole.ROTATOR) {
            return Result.failure(SecurityException("Solo el usuario Rotador asignado puede pagar esta factura."))
        }
        val isExt = isExternalScope(tenantId = actor.tenantId, isExternalFlag = actor.isExternalRental)
        val existing = if (isExt) {
            externalDao.getExternalRotatorCashCollectionById(invoiceId)
        } else {
            internalDao.getRotatorCashCollectionById(invoiceId)
        } ?: return Result.failure(IllegalArgumentException("Factura de rotador no encontrada."))

        if (existing.rotatorId != actor.id) {
            return Result.failure(SecurityException("No puedes pagar una factura asignada a otro rotador."))
        }
        if (existing.isPaid) {
            return Result.failure(IllegalStateException("La factura ${existing.collectionFolio} ya se encuentra pagada y confirmada."))
        }
        if (existing.isAwaitingAdminConfirm) {
            return Result.failure(IllegalStateException("El pago de la factura ${existing.collectionFolio} ya fue enviado y espera confirmación del Administrador."))
        }

        val cleanDiscounts = expenseDiscounts.filter { it.amount > 0.005 }
        val discountTotal = kotlin.math.round(cleanDiscounts.sumOf { it.amount } * 100.0) / 100.0
        val baseNet = existing.effectiveBaseNetBeforeDiscounts
        // Accounting integrity lock: invoice is strictly recalculated as (baseNet - declared discounts).
        val finalNet = kotlin.math.round((baseNet - discountTotal) * 100.0) / 100.0
        val inflow = if (finalNet > 0.005) finalNet else 0.0
        val outflow = if (finalNet < -0.005) kotlin.math.abs(finalNet) else 0.0

        val combinedNote = listOf(existing.notes, paymentNote.trim())
            .filter { it.isNotBlank() }
            .joinToString(" | ")
        val updated = existing.copy(
            collectionStatus = RotatorCollectionStatus.PAYMENT_SENT_PENDING_CONFIRM.name,
            rotatorPaidAt = serverNowMillis,
            rotatorPaidByUserId = actor.id,
            rotatorPaidByName = actor.fullName,
            baseNetBeforeRotatorDiscounts = baseNet,
            rotatorExpenseDiscountsCsv = RotatorCashCollectionEntity.encodeExpenseDiscounts(cleanDiscounts),
            rotatorExpenseDiscountTotal = discountTotal,
            rotatorModifiedDeliveryAmount = null,
            rotatorDeliveryModificationNote = "",
            netCollectedAmount = finalNet,
            adminCashInflowAmount = inflow,
            adminCashOutflowAmount = outflow,
            notes = combinedNote
        )

        if (isExt) {
            externalDao.upsertExternalRotatorCashCollection(updated)
        } else {
            internalDao.upsertRotatorCashCollection(updated)
        }

        if (!isExt) {
            val discDetail = if (cleanDiscounts.isNotEmpty()) {
                " Descuentos (-C$ ${"%.2f".format(discountTotal)}): " +
                    cleanDiscounts.joinToString(", ") { "${it.category.labelEs} C$ ${"%.2f".format(it.amount)}" } + "."
            } else ""
            baseRepo.recordAudit(
                tenantId = existing.tenantId,
                actor = actor,
                action = "ROTATOR_INVOICE_PAYMENT_SENT",
                entityType = "RotatorCashCollection",
                entityId = updated.id,
                plainDetails = "Rotador ${actor.fullName} registró pago de factura ${updated.collectionFolio} por C$ ${"%.2f".format(updated.netCollectedAmount)} hacia Administrador ${updated.adminName}.$discDetail"
            )
        }

        return Result.success(updated)
    }

    /**
     * Rotator proactively pays their current live unbilled FINISHED Caja balance to their assigned Administrator,
     * with automatic commission deduction and optional expense discounts (Comida, Transporte, Recarga, Otros) & modified delivery.
     */
    suspend fun rotatorSubmitCajaPaymentToAdmin(
        actor: UserEntity,
        tenantId: String,
        workspace: RotatorCollectionWorkspace,
        expenseDiscounts: List<RotatorInvoiceExpenseDiscount> = emptyList(),
        modifiedDeliveryAmount: Double? = null,
        deliveryModificationNote: String = "",
        paymentNote: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<RotatorCashCollectionEntity> {
        if (actor.roleEnum != UserRole.ROTATOR || actor.id != workspace.rotatorId) {
            return Result.failure(SecurityException("Solo el propio Rotador puede remitir su saldo en caja al Administrador."))
        }
        if (!workspace.hasPendingCashToCollect) {
            val msg = if (workspace.activeOpenDrawRows.isNotEmpty()) {
                "Solo puedes pagar sorteos ya terminados. Espera a que concluyan tus sorteos en curso."
            } else {
                "No tienes saldo de sorteos terminados pendientes en caja para pagar."
            }
            return Result.failure(IllegalStateException(msg))
        }

        val isExt = isExternalScope(tenantId = tenantId, isExternalFlag = actor.isExternalRental)
        val suffix = UUID.randomUUID().toString().replace("-", "").take(4)
        val folio = RotatorCollectionEngine.buildCollectionFolio(
            serverNowMillis = serverNowMillis,
            rotatorName = workspace.rotatorName,
            sequenceSuffix = suffix
        )
        val boothNameByDrawId = workspace.pendingDrawRows.associate { it.drawId to it.boothName }
        val cleanDiscounts = expenseDiscounts.filter { it.amount > 0.005 }
        val discountTotal = kotlin.math.round(cleanDiscounts.sumOf { it.amount } * 100.0) / 100.0
        val baseNet = workspace.pendingNetToCollect
        // Accounting integrity lock: invoice is strictly recalculated as (baseNet - declared discounts).
        val finalNet = kotlin.math.round((baseNet - discountTotal) * 100.0) / 100.0
        val inflow = if (finalNet > 0.005) finalNet else 0.0
        val outflow = if (finalNet < -0.005) kotlin.math.abs(finalNet) else 0.0

        val record = RotatorCashCollectionEntity(
            collectionFolio = folio,
            tenantId = tenantId,
            isExternalRental = isExt,
            storagePartition = if (isExt) {
                CollectionInvoiceEntity.PARTITION_EXTERNAL_ISOLATED
            } else {
                CollectionInvoiceEntity.PARTITION_CORPORATE_INTERNAL
            },
            adminId = workspace.adminId,
            adminName = workspace.adminName,
            rotatorId = workspace.rotatorId,
            rotatorName = workspace.rotatorName,
            rotatorUsername = workspace.rotatorUsername,
            boothIdsCsv = workspace.coveredBoothIds.joinToString(","),
            boothNamesSummary = workspace.coveredBoothNames.joinToString(", "),
            includedDrawsCount = workspace.pendingDrawRows.size,
            includedDrawKeysCsv = RotatorCollectionEngine.encodeDrawKeys(workspace.pendingDrawRows),
            includedDrawDetailsCsv = RotatorCollectionEngine.encodeDrawDetails(workspace.pendingDrawRows),
            collectedSaleFoliosCsv = workspace.pendingSaleFolios.joinToString(","),
            collectedPaidPrizeFoliosCsv = workspace.pendingPaidPrizeFolios.joinToString(","),
            paidPrizeDetailsCsv = RotatorCollectionEngine.encodePaidPrizeDetails(
                paidTickets = workspace.pendingPaidWinningTickets,
                boothsByDrawIdFallback = boothNameByDrawId
            ),
            totalSoldTicketsCount = workspace.pendingTotalSoldTicketsCount,
            paidWinningTicketsCount = workspace.pendingPaidWinningTickets.size,
            voidedTicketsCount = workspace.pendingVoidedTicketsCount,
            voidedTicketsAmount = workspace.pendingVoidedTicketsAmount,
            totalSales = workspace.pendingTotalSales,
            totalPrizesPaid = workspace.pendingTotalPrizesPaid,
            netCollectedAmount = finalNet,
            adminCashInflowAmount = inflow,
            adminCashOutflowAmount = outflow,
            notes = paymentNote.trim().ifBlank { "Pago remitido desde Departamento del Rotador" },
            createdAt = serverNowMillis,
            collectionStatus = RotatorCollectionStatus.PAYMENT_SENT_PENDING_CONFIRM.name,
            rotatorPaidAt = serverNowMillis,
            rotatorPaidByUserId = actor.id,
            rotatorPaidByName = actor.fullName,
            rotatorCompensationType = workspace.rotatorCompensationType.name,
            commissionPct = workspace.rotatorCommissionPct,
            commissionDeductionAmount = workspace.pendingCommissionDeduction,
            baseNetBeforeRotatorDiscounts = baseNet,
            rotatorExpenseDiscountsCsv = RotatorCashCollectionEntity.encodeExpenseDiscounts(cleanDiscounts),
            rotatorExpenseDiscountTotal = discountTotal,
            rotatorModifiedDeliveryAmount = null,
            rotatorDeliveryModificationNote = ""
        )

        if (isExt) {
            externalDao.upsertExternalRotatorCashCollection(record)
        } else {
            internalDao.upsertRotatorCashCollection(record)
        }

        if (!isExt) {
            val discDetail = if (cleanDiscounts.isNotEmpty()) {
                " Descuentos (-C$ ${"%.2f".format(discountTotal)}): " +
                    cleanDiscounts.joinToString(", ") { "${it.category.labelEs} C$ ${"%.2f".format(it.amount)}" } + "."
            } else ""
            baseRepo.recordAudit(
                tenantId = tenantId,
                actor = actor,
                action = "ROTATOR_CAJA_PAYMENT_SUBMITTED",
                entityType = "RotatorCashCollection",
                entityId = record.id,
                plainDetails = "Rotador ${actor.fullName} remitió pago de caja ${record.collectionFolio} por C$ ${"%.2f".format(record.netCollectedAmount)} al Administrador ${record.adminName} (${record.includedDrawsCount} sorteos terminados).$discDetail"
            )
        }

        return Result.success(record)
    }

    /**
     * Administrator confirms receipt of a Rotator's invoice payment (`PAYMENT_SENT_PENDING_CONFIRM` or `PENDING_ROTATOR_PAYMENT` -> `PAID`).
     */
    suspend fun adminConfirmRotatorPayment(
        actor: UserEntity,
        invoiceId: String,
        confirmNote: String = "",
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<RotatorCashCollectionEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo el Administrador o Gerencia/Dueño puede confirmar el pago del Rotador."))
        }
        val isExt = isExternalScope(tenantId = actor.tenantId, isExternalFlag = actor.isExternalRental)
        val existing = if (isExt) {
            externalDao.getExternalRotatorCashCollectionById(invoiceId)
        } else {
            internalDao.getRotatorCashCollectionById(invoiceId)
        } ?: return Result.failure(IllegalArgumentException("Factura de rotador no encontrada."))

        if (existing.isPaid) {
            return Result.failure(IllegalStateException("La factura ${existing.collectionFolio} ya fue confirmada como pagada."))
        }

        val combinedNote = listOf(existing.notes, confirmNote.trim())
            .filter { it.isNotBlank() }
            .joinToString(" | ")
        val updated = existing.copy(
            collectionStatus = RotatorCollectionStatus.PAID.name,
            rotatorPaidAt = existing.rotatorPaidAt ?: serverNowMillis,
            rotatorPaidByUserId = existing.rotatorPaidByUserId.ifBlank { existing.rotatorId },
            rotatorPaidByName = existing.rotatorPaidByName.ifBlank { existing.rotatorName },
            adminConfirmedAt = serverNowMillis,
            adminConfirmedByUserId = actor.id,
            adminConfirmedByName = actor.fullName,
            notes = combinedNote
        )

        if (isExt) {
            externalDao.upsertExternalRotatorCashCollection(updated)
        } else {
            internalDao.upsertRotatorCashCollection(updated)
        }

        if (!isExt) {
            baseRepo.recordAudit(
                tenantId = existing.tenantId,
                actor = actor,
                action = "ROTATOR_INVOICE_PAYMENT_CONFIRMED",
                entityType = "RotatorCashCollection",
                entityId = updated.id,
                plainDetails = "Administrador ${actor.fullName} confirmó recepción de pago de factura Rotador ${updated.collectionFolio} de ${updated.rotatorName} por C$ ${"%.2f".format(updated.netCollectedAmount)}."
            )
        }

        return Result.success(updated)
    }

    /**
     * Administrator revokes a Rotator's submitted invoice payment (`PAYMENT_SENT_PENDING_CONFIRM` -> `PENDING_ROTATOR_PAYMENT`),
     * rejecting any declared expense discounts, restoring the invoice to its full base net amount,
     * and recording a permanent audit trail entry with the revocation reason.
     */
    suspend fun adminRevokeRotatorPayment(
        actor: UserEntity,
        invoiceId: String,
        reason: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<RotatorCashCollectionEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo el Administrador o Gerencia/Dueño puede revocar el pago del Rotador."))
        }
        val isExt = isExternalScope(tenantId = actor.tenantId, isExternalFlag = actor.isExternalRental)
        val existing = if (isExt) {
            externalDao.getExternalRotatorCashCollectionById(invoiceId)
        } else {
            internalDao.getRotatorCashCollectionById(invoiceId)
        } ?: return Result.failure(IllegalArgumentException("Factura de rotador no encontrada."))

        if (actor.roleEnum == UserRole.ADMINISTRATOR && existing.adminId.isNotBlank() && existing.adminId != actor.id) {
            return Result.failure(SecurityException("Solo el Administrador asignado a esta factura puede revocar el pago."))
        }
        if (existing.isPaid) {
            return Result.failure(IllegalStateException("La factura ${existing.collectionFolio} ya fue confirmada como pagada."))
        }
        if (!existing.isAwaitingAdminConfirm) {
            return Result.failure(IllegalStateException("La factura ${existing.collectionFolio} aún no tiene un pago enviado para revocar."))
        }

        val cleanReason = reason.trim().ifBlank { "Pago revocado por el Administrador" }
        val restoredBaseNet = kotlin.math.round(existing.effectiveBaseNetBeforeDiscounts * 100.0) / 100.0
        val revokedDiscounts = existing.parsedExpenseDiscounts
        val revokedDiscountTotal = existing.rotatorExpenseDiscountTotal
        val previousSentNet = existing.netCollectedAmount
        val inflow = if (restoredBaseNet > 0.005) restoredBaseNet else 0.0
        val outflow = if (restoredBaseNet < -0.005) kotlin.math.abs(restoredBaseNet) else 0.0

        val revocationTag = buildString {
            append("Pago revocado por ${actor.fullName}: $cleanReason")
            if (revokedDiscountTotal > 0.005) {
                append(" (Descuentos rechazados: -C$ ${"%.2f".format(revokedDiscountTotal)})")
            }
        }

        val updated = existing.copy(
            collectionStatus = RotatorCollectionStatus.PENDING_ROTATOR_PAYMENT.name,
            rotatorPaidAt = null,
            rotatorPaidByUserId = "",
            rotatorPaidByName = "",
            baseNetBeforeRotatorDiscounts = restoredBaseNet,
            rotatorExpenseDiscountsCsv = "",
            rotatorExpenseDiscountTotal = 0.0,
            rotatorModifiedDeliveryAmount = null,
            rotatorDeliveryModificationNote = "",
            netCollectedAmount = restoredBaseNet,
            adminCashInflowAmount = inflow,
            adminCashOutflowAmount = outflow,
            notes = revocationTag
        )

        if (isExt) {
            externalDao.upsertExternalRotatorCashCollection(updated)
        } else {
            internalDao.upsertRotatorCashCollection(updated)
        }

        if (!isExt) {
            val discSummary = if (revokedDiscounts.isNotEmpty()) {
                " Descuentos revocados (-C$ ${"%.2f".format(revokedDiscountTotal)}): " +
                    revokedDiscounts.joinToString(", ") { d ->
                        val det = if (d.detail.isNotBlank()) " (${d.detail})" else ""
                        "${d.category.labelEs}$det C$ ${"%.2f".format(d.amount)}"
                    } + "."
            } else ""
            baseRepo.recordAudit(
                tenantId = existing.tenantId,
                actor = actor,
                action = "ROTATOR_INVOICE_PAYMENT_REVOKED",
                entityType = "RotatorCashCollection",
                entityId = updated.id,
                plainDetails = "Administrador ${actor.fullName} revocó el pago enviado por el Rotador ${existing.rotatorName} en factura ${existing.collectionFolio} (enviado: C$ ${"%.2f".format(previousSentNet)}, restaurado a pendiente: C$ ${"%.2f".format(restoredBaseNet)}). Motivo: $cleanReason.$discSummary"
            )
        }

        return Result.success(updated)
    }

    /**
     * Administrator deletes a generated Rotator invoice, persisting an immutable
     * [DeletedRotatorCashCollectionEntity] audit snapshot and restoring the included
     * finished draws/folios back to pending for clean re-billing.
     */
    suspend fun deleteRotatorCashCollectionInvoice(
        actor: UserEntity,
        invoiceId: String,
        reason: String,
        serverNowMillis: Long = System.currentTimeMillis()
    ): Result<DeletedRotatorCashCollectionEntity> {
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            return Result.failure(SecurityException("Solo el Administrador o Gerencia/Dueño puede eliminar facturas de rotador."))
        }
        val isExt = isExternalScope(tenantId = actor.tenantId, isExternalFlag = actor.isExternalRental)
        val existing = if (isExt) {
            externalDao.getExternalRotatorCashCollectionById(invoiceId)
        } else {
            internalDao.getRotatorCashCollectionById(invoiceId)
        } ?: return Result.failure(IllegalArgumentException("Factura de rotador no encontrada."))

        if (actor.roleEnum == UserRole.ADMINISTRATOR && existing.adminId.isNotBlank() && existing.adminId != actor.id) {
            return Result.failure(SecurityException("Solo el Administrador emisor de esta factura puede eliminarla."))
        }

        val cleanReason = reason.trim().ifBlank { "Eliminación administrativa de factura de rotador" }
        val suffix = UUID.randomUUID().toString().replace("-", "").take(4).uppercase(java.util.Locale.US)
        val datePart = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.US).format(java.util.Date(serverNowMillis))
        val auditFolio = "DEL-CROT-$datePart-$suffix"

        val deletedAudit = DeletedRotatorCashCollectionEntity(
            auditFolio = auditFolio,
            originalCollectionId = existing.id,
            originalCollectionFolio = existing.collectionFolio,
            tenantId = existing.tenantId,
            isExternalRental = isExt,
            storagePartition = existing.storagePartition,
            adminId = existing.adminId,
            adminName = existing.adminName,
            rotatorId = existing.rotatorId,
            rotatorName = existing.rotatorName,
            rotatorUsername = existing.rotatorUsername,
            boothNamesSummary = existing.boothNamesSummary,
            includedDrawsCount = existing.includedDrawsCount,
            includedDrawDetailsCsv = existing.includedDrawDetailsCsv,
            totalSales = existing.totalSales,
            totalPrizesPaid = existing.totalPrizesPaid,
            commissionPct = existing.commissionPct,
            commissionDeductionAmount = existing.commissionDeductionAmount,
            rotatorExpenseDiscountTotal = existing.rotatorExpenseDiscountTotal,
            rotatorExpenseDiscountsCsv = existing.rotatorExpenseDiscountsCsv,
            netCollectedAmount = existing.netCollectedAmount,
            previousStatus = existing.collectionStatus,
            deletedByUserId = actor.id,
            deletedByName = actor.fullName,
            deletedByRole = actor.role,
            deletionReason = cleanReason,
            originalCreatedAt = existing.createdAt,
            deletedAt = serverNowMillis
        )

        if (isExt) {
            externalDao.upsertExternalDeletedRotatorCashCollection(deletedAudit)
            externalDao.deleteExternalRotatorCashCollectionById(existing.id)
        } else {
            internalDao.upsertDeletedRotatorCashCollection(deletedAudit)
            internalDao.deleteRotatorCashCollectionById(existing.id)
        }

        if (!isExt) {
            baseRepo.recordAudit(
                tenantId = existing.tenantId,
                actor = actor,
                action = "ROTATOR_INVOICE_DELETED",
                entityType = "RotatorCashCollection",
                entityId = existing.id,
                plainDetails = "Auditoría ${deletedAudit.auditFolio}: Factura Rotador ${existing.collectionFolio} (${existing.rotatorName}, estado previo: ${existing.collectionStatusEnum.labelEs}) eliminada por ${actor.fullName}. " +
                    "Motivo: $cleanReason. Ventas: C$ ${"%.2f".format(existing.totalSales)}, Premios: -C$ ${"%.2f".format(existing.totalPrizesPaid)}, " +
                    "Comisión: -C$ ${"%.2f".format(existing.commissionDeductionAmount)}, Descuentos: -C$ ${"%.2f".format(existing.rotatorExpenseDiscountTotal)}, " +
                    "Total anulado: C$ ${"%.2f".format(existing.netCollectedAmount)}. Los ${existing.includedDrawsCount} sorteos fueron restaurados a pendiente."
            )
        }

        return Result.success(deletedAudit)
    }

    /**
     * General Rule: Immediately upon declaring (or modifying) a winning number,
     * analyze every affected Seller's current uncollected Caja balance.
     * If any Seller has a negative Caja balance, persist/refresh a CRITICAL solid-red
     * priority alert (`SELLER_NEGATIVE_CAJA_PRIORITY`) targeted to the booth's assigned
     * Administrator explaining that the Seller needs funds to cover prize payouts AND
     * their percentage earnings. Auto-resolves any stale alerts for booths whose balance
     * is no longer negative.
     */
    suspend fun evaluateAndPersistNegativeSellerCajaAlerts(
        actor: UserEntity,
        tenantId: String,
        declaredDrawName: String,
        declaredDateKey: String,
        declaredWinningNumber: String,
        targetBoothIds: Set<String>? = null,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<SellerNegativeCajaFinding> {
        val allUsers = internalDao.observeAllUsers().first()
        val allDraws = internalDao.observeAllDraws().first()
        val allBooths = internalDao.observeAllBooths().first()
        val allTickets = internalDao.observeAllTickets().first()
        val allDailyRegistry = internalDao.observeAllDailyDrawRegistry().first()
        val allFinished = internalDao.observeAllFinishedDrawRecords().first()
        val allWinningSales = internalDao.observeAllWinningNumberSales().first()
        val isExternalTenant = tenantId != SecurityConstants.TENANT_INTERNAL
        val invoices = if (isExternalTenant) {
            externalDao.observeAllExternalCollectionInvoices().first()
        } else {
            internalDao.observeAllCollectionInvoices().first()
        }
        val rotatorCollections = if (isExternalTenant) {
            externalDao.observeAllExternalRotatorCashCollections().first()
        } else {
            internalDao.observeAllRotatorCashCollections().first()
        }

        val evaluation = SellerNegativeCajaAlertEngine.evaluateSellersAfterWinningDeclaration(
            tenantId = tenantId,
            declaredDrawName = declaredDrawName,
            declaredDateKey = declaredDateKey,
            declaredWinningNumber = declaredWinningNumber,
            targetBoothIds = targetBoothIds,
            users = allUsers,
            draws = allDraws,
            booths = allBooths,
            tickets = allTickets,
            dailyRegistry = allDailyRegistry,
            persistedFinishedRecords = allFinished,
            invoices = invoices,
            rotatorCashCollections = rotatorCollections,
            winningNumberSales = allWinningSales,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        evaluation.negativeFindings.forEach { finding ->
            val existing = internalDao.getUnresolvedAlertsByCategoryAndBooth(
                tenantId = tenantId,
                category = SellerNegativeCajaAlertEngine.ALERT_CATEGORY_SELLER_NEGATIVE_CAJA,
                boothId = finding.boothId
            )
            val msg = finding.buildPriorityAlertMessage()
            if (existing.isNotEmpty()) {
                val primary = existing.first()
                internalDao.updateFraudAlert(
                    primary.copy(
                        sellerId = finding.sellerId,
                        severity = SellerNegativeCajaAlertEngine.SEVERITY_CRITICAL,
                        message = msg,
                        isResolved = false,
                        resolvedByOwner = null,
                        createdAt = serverNowMillis
                    )
                )
                existing.drop(1).forEach { dup ->
                    internalDao.updateFraudAlert(
                        dup.copy(
                            isResolved = true,
                            resolvedByOwner = "Consolidado automáticamente"
                        )
                    )
                }
            } else {
                internalDao.insertFraudAlert(
                    FraudAnomalyAlertEntity(
                        tenantId = tenantId,
                        boothId = finding.boothId,
                        sellerId = finding.sellerId,
                        severity = SellerNegativeCajaAlertEngine.SEVERITY_CRITICAL,
                        category = SellerNegativeCajaAlertEngine.ALERT_CATEGORY_SELLER_NEGATIVE_CAJA,
                        message = msg,
                        isResolved = false,
                        createdAt = serverNowMillis
                    )
                )
            }
            if (!isExternalTenant) {
                baseRepo.recordAudit(
                    tenantId = tenantId,
                    actor = actor,
                    action = "SELLER_NEGATIVE_CAJA_PRIORITY_ALERT",
                    entityType = "Booth",
                    entityId = finding.boothId,
                    plainDetails = msg
                )
            }
        }

        evaluation.recoveredBoothIds.forEach { boothId ->
            val stale = internalDao.getUnresolvedAlertsByCategoryAndBooth(
                tenantId = tenantId,
                category = SellerNegativeCajaAlertEngine.ALERT_CATEGORY_SELLER_NEGATIVE_CAJA,
                boothId = boothId
            )
            stale.forEach { alert ->
                internalDao.updateFraudAlert(
                    alert.copy(
                        isResolved = true,
                        resolvedByOwner = "Auto-resuelto (Balance Caja ≥ C$ 0)"
                    )
                )
            }
        }

        return evaluation.negativeFindings
    }

    /**
     * Auto-resolves active negative Seller Caja priority alerts for [boothId] once
     * the Administrator covers/settles the negative balance invoice.
     */
    suspend fun autoResolveNegativeCajaAlertsForBooth(
        tenantId: String,
        boothId: String,
        resolvedByName: String
    ) {
        val active = internalDao.getUnresolvedAlertsByCategoryAndBooth(
            tenantId = tenantId,
            category = SellerNegativeCajaAlertEngine.ALERT_CATEGORY_SELLER_NEGATIVE_CAJA,
            boothId = boothId
        )
        active.forEach { alert ->
            internalDao.updateFraudAlert(
                alert.copy(
                    isResolved = true,
                    resolvedByOwner = resolvedByName
                )
            )
        }
    }
}
