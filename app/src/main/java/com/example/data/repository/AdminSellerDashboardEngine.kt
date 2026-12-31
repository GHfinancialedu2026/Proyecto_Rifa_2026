package com.example.data.repository

import com.example.data.local.*
import com.example.viewmodel.MainUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToLong

data class AdminDashboardSellerOption(
    val seller: UserEntity,
    val booths: List<BoothEntity>,
    val primaryBooth: BoothEntity?,
    val boothDisplayLabel: String
)

data class AdminDashboardActiveDrawRow(
    val drawId: String,
    val drawName: String,
    val ticketsCount: Int,
    val salesAmount: Double
)

data class AdminDashboardUnpaidPrizeItem(
    val folioUuid: String,
    val shortFolio: String,
    val drawId: String,
    val drawName: String,
    val drawDateKey: String,
    val drawDateDisplay: String,
    val winningNumber: String,
    val sellerName: String,
    val prizeAmount: Double,
    val boothName: String,
    val isReclaimedByAdmin: Boolean = false,
    val reclaimedStatusLabel: String = "",
    val reclaimedInvoiceFolio: String = ""
)

data class AdminSellerDashboardSnapshot(
    val option: AdminDashboardSellerOption,

    // 1. Factura emitida y confirmada al vendedor
    val activeIssuedInvoice: CollectionInvoiceEntity?,
    val activeInvoiceToDeliverAmount: Double,
    val activeInvoiceAdminCoverOutflowAmount: Double,
    val isActiveInvoiceConfirmedBySeller: Boolean,
    val activeInvoiceStatusLabel: String,
    val confirmedInvoicesTodayTotal: Double,
    val confirmedInvoicesTodayCount: Int,
    val latestConfirmedInvoiceToday: CollectionInvoiceEntity?,

    // 2. Total de venta del día de sorteos activos
    val activeDrawsSalesToday: Double,
    val activeDrawsCount: Int,
    val activeDrawsTicketsCount: Int,
    val activeDrawRows: List<AdminDashboardActiveDrawRow>,

    // 3. Total de premios de sorteos cobrados no pagados (en poder del vendedor + lista completa con indicador de requeridos)
    val collectedDrawsUnpaidPrizesTotal: Double,
    val collectedDrawsUnpaidTicketsCount: Int,
    val collectedDrawsUnpaidTickets: List<AdminDashboardUnpaidPrizeItem>,
    val collectedDrawsAllUnpaidTickets: List<AdminDashboardUnpaidPrizeItem>,
    val excludedReclaimedPrizesTotal: Double,
    val excludedReclaimedTicketsCount: Int,

    // 4. Total de premios de la factura emitida que aún están pendientes de pago
    val issuedInvoiceUnpaidPrizesTotal: Double,
    val issuedInvoiceUnpaidTicketsCount: Int,
    val issuedInvoiceUnpaidTickets: List<AdminDashboardUnpaidPrizeItem>,
    val issuedInvoiceFolioLabel: String,

    // 5. Total de dinero que debe tener el vendedor fuera del dinero que va a entregar (factura)
    //    = activeDrawsSalesToday + collectedDrawsUnpaidPrizesTotal + issuedInvoiceUnpaidPrizesTotal
    val sellerRequiredCashOnHandOutsideInvoice: Double,

    // Companion operational figure: total physical cash in seller's drawer BEFORE handing over invoice
    val totalExpectedCashBeforeDelivery: Double,

    // Extra info: unpaid prizes on finished draws NOT yet billed on any invoice
    val unbilledFinishedDrawsUnpaidPrizesTotal: Double,
    val unbilledFinishedDrawsUnpaidTicketsCount: Int
)

data class AdminDashboardFleetTotals(
    val sellersCount: Int,
    val totalActiveInvoicesToDeliver: Double,
    val totalConfirmedInvoicesToday: Double,
    val totalActiveDrawsSalesToday: Double,
    val totalCollectedDrawsUnpaidPrizes: Double,
    val totalIssuedInvoiceUnpaidPrizes: Double,
    val totalCashOnHandOutsideInvoices: Double
)

object AdminSellerDashboardEngine {

    fun roundMoney(value: Double): Double =
        (value * 100.0).roundToLong() / 100.0

    /**
     * Resolves all assigned Sellers belonging to the active Administrator (or all sellers in tenant for Executives).
     */
    fun resolveAssignedSellers(uiState: MainUiState): List<AdminDashboardSellerOption> {
        val actor = uiState.currentUser ?: return emptyList()
        val scopedBooths = uiState.scopedBooths
        val tenantUsers = uiState.users.filter { it.tenantId == uiState.activeTenantId }

        val candidateSellers = when (actor.roleEnum) {
            UserRole.ADMINISTRATOR -> {
                val boothSellerIds = scopedBooths.mapNotNull { it.assignedSellerId.takeIf(String::isNotBlank) }.toSet()
                tenantUsers.filter { u ->
                    u.roleEnum == UserRole.SELLER && (
                        u.administratorId == actor.id ||
                            u.createdByUserId == actor.id ||
                            u.id in boothSellerIds
                        )
                }
            }
            UserRole.OWNER, UserRole.MANAGEMENT -> {
                tenantUsers.filter { it.roleEnum == UserRole.SELLER }
            }
            else -> emptyList()
        }

        return candidateSellers
            .distinctBy { it.id }
            .map { seller ->
                val assignedBooths = scopedBooths.filter { b ->
                    b.assignedSellerId == seller.id ||
                        (seller.assignedBoothId.isNotBlank() && b.id == seller.assignedBoothId)
                }
                val primary = assignedBooths.firstOrNull()
                val label = when {
                    assignedBooths.isEmpty() -> "Sin puesto asignado"
                    assignedBooths.size == 1 -> {
                        val b = assignedBooths.first()
                        if (b.boothCode.isNotBlank()) "${b.name} (${b.boothCode})" else b.name
                    }
                    else -> "${assignedBooths.first().name} (+${assignedBooths.size - 1})"
                }
                AdminDashboardSellerOption(
                    seller = seller,
                    booths = assignedBooths,
                    primaryBooth = primary,
                    boothDisplayLabel = label
                )
            }
            .sortedWith(
                compareByDescending<AdminDashboardSellerOption> { it.seller.isActive }
                    .thenBy { it.seller.fullName.lowercase(Locale.getDefault()) }
            )
    }

    /**
     * Builds the complete Seller Cash-in-Hand audit snapshot for a single assigned Seller.
     */
    fun buildSellerSnapshot(
        option: AdminDashboardSellerOption,
        uiState: MainUiState,
        serverNowMillis: Long,
        timeZone: TimeZone
    ): AdminSellerDashboardSnapshot {
        val tenantId = uiState.activeTenantId
        val seller = option.seller
        val sellerBooths = option.booths
        val sellerBoothIds = sellerBooths.map { it.id }.toSet()
        val sellerBoothCodes = sellerBooths
            .map { it.boothCode.trim().uppercase(Locale.ROOT) }
            .filter { it.isNotBlank() }
            .toSet()

        val todayKey = FinishedDrawSnapshotBuilder.dayKeyOf(serverNowMillis, timeZone)
        val tenantDraws = uiState.draws.filter { it.tenantId == tenantId }
        val drawsById = tenantDraws.associateBy { it.id }
        val tenantDailyRegistry = uiState.dailyDrawRegistry.filter { it.tenantId == tenantId }
        val tenantFinishedRecords = uiState.finishedDrawRecords.filter { it.tenantId == tenantId }
        val tenantTickets = uiState.tickets.filter { it.tenantId == tenantId }

        fun ticketBelongsToSellerBooth(t: TicketSaleEntity): Boolean {
            if (t.boothId in sellerBoothIds) return true
            if (sellerBoothCodes.isNotEmpty() && t.boothCode.trim().uppercase(Locale.ROOT) in sellerBoothCodes) return true
            return sellerBoothIds.isEmpty() && t.sellerId == seller.id
        }

        // --- 1. Factura emitida y confirmada al vendedor ---
        val sellerInvoices = uiState.scopedCollectionInvoices
            .filter { inv ->
                inv.sellerId == seller.id || (inv.boothId.isNotBlank() && inv.boothId in sellerBoothIds)
            }
            .sortedByDescending { it.createdAt }

        // Open issued invoice (prefer PAYMENT_SENT_PENDING_CONFIRM if present, else PENDING_COLLECTION)
        val activeIssuedInvoice = sellerInvoices
            .filter {
                it.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM ||
                    it.statusEnum == CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW ||
                    it.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION
            }
            .sortedWith(
                compareByDescending<CollectionInvoiceEntity> {
                    it.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM
                }.thenByDescending {
                    it.statusEnum == CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW
                }.thenByDescending { it.createdAt }
            )
            .firstOrNull()

        val activeInvoiceToDeliver = roundMoney(activeIssuedInvoice?.finalPayableAmount ?: 0.0)
        val activeInvoiceAdminCoverOutflow = roundMoney(activeIssuedInvoice?.adminCashOutflowAmount ?: 0.0)
        val isActiveConfirmedBySeller = activeIssuedInvoice?.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM

        val confirmedInvoicesToday = sellerInvoices.filter { inv ->
            inv.statusEnum in listOf(
                CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM,
                CollectionInvoiceStatus.PAYMENT_RECEIVED,
                CollectionInvoiceStatus.DELIVERED_TO_TREASURY
            ) && FinishedDrawSnapshotBuilder.dayKeyOf(
                inv.sellerPaidAt ?: inv.adminConfirmedAt ?: inv.createdAt,
                timeZone
            ) == todayKey
        }
        val confirmedTodayTotal = roundMoney(confirmedInvoicesToday.sumOf { it.finalPayableAmount })
        val latestConfirmedToday = confirmedInvoicesToday.firstOrNull()

        val activeInvoiceStatusLabel = when (activeIssuedInvoice?.statusEnum) {
            CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM -> "Confirmada por Vendedor (Por Aceptar)"
            CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW -> "Descuento en Validación Admin"
            CollectionInvoiceStatus.PENDING_COLLECTION -> "Emitida (Pendiente Confirmación)"
            else -> if (latestConfirmedToday != null) {
                "Sin factura abierta • Confirmada hoy (${latestConfirmedToday.invoiceFolio})"
            } else {
                "Sin factura emitida abierta"
            }
        }

        // --- 2. Total de venta del día de sorteos activos ---
        val finalizedKeysToday = buildSet {
            tenantFinishedRecords
                .filter { it.shiftDayKey == todayKey }
                .forEach { add("${it.boothId}|${it.drawId}") }
            tenantDailyRegistry
                .filter { it.drawDateKey == todayKey && !it.winningNumber.isNullOrBlank() }
                .forEach { reg ->
                    sellerBoothIds.forEach { bId -> add("$bId|${reg.drawId}") }
                }
        }
        val declaredWinningDrawIdsToday = tenantDailyRegistry
            .filter { it.drawDateKey == todayKey && !it.winningNumber.isNullOrBlank() }
            .map { it.drawId }
            .toSet()

        val activeTicketsToday = tenantTickets.filter { t ->
            !t.isVoided &&
                !t.isPosDraft &&
                !t.isLoyaltyFreeTicket &&
                ticketBelongsToSellerBooth(t) &&
                FinishedDrawSnapshotBuilder.dayKeyOf(t.createdAt, timeZone) == todayKey &&
                "${t.boothId}|${t.drawId}" !in finalizedKeysToday &&
                t.drawId !in declaredWinningDrawIdsToday &&
                (drawsById[t.drawId]?.isClosed != true)
        }

        val activeDrawRows = activeTicketsToday
            .groupBy { it.drawId }
            .map { (drawId, lines) ->
                val drawName = drawsById[drawId]?.name?.ifBlank { "Sorteo" } ?: "Sorteo"
                AdminDashboardActiveDrawRow(
                    drawId = drawId,
                    drawName = drawName,
                    ticketsCount = lines.map { it.ticketFolioUuid }.distinct().size,
                    salesAmount = roundMoney(lines.sumOf { it.amount })
                )
            }
            .sortedByDescending { it.salesAmount }

        val activeDrawsSalesToday = roundMoney(activeDrawRows.sumOf { it.salesAmount })
        val activeDrawsTicketsCount = activeDrawRows.sumOf { it.ticketsCount }

        // --- 3 & 4. Premios pendientes de pago: Sorteos Cobrados vs. Factura Emitida ---
        // Parse draw keys included in the active issued invoice to partition cleanly with ZERO double-counting
        val issuedInvoiceDrawKeys: Set<Pair<String, String>> = activeIssuedInvoice
            ?.let { CollectionInvoiceEngine.parseDrawKeys(it.includedDrawKeysCsv) }
            ?: emptySet()

        val reclaimedByFolio = uiState.scopedReclaimedPendingPrizes
            .groupBy { it.ticketFolioUuid }

        val collectedUnpaidItems = mutableListOf<AdminDashboardUnpaidPrizeItem>()
        val collectedReclaimedItems = mutableListOf<AdminDashboardUnpaidPrizeItem>()
        val issuedInvoiceUnpaidItems = mutableListOf<AdminDashboardUnpaidPrizeItem>()
        val unbilledFinishedUnpaidItems = mutableListOf<AdminDashboardUnpaidPrizeItem>()
        val excludedReclaimedFolios = mutableSetOf<String>()
        var excludedReclaimedTotal = 0.0

        val seenCollectedFolios = mutableSetOf<String>()
        val seenIssuedInvoiceFolios = mutableSetOf<String>()
        val seenUnbilledFolios = mutableSetOf<String>()

        sellerBooths.forEach { booth ->
            val allBoothRows = SellerCajaEngine.buildBoothDrawRows(
                booth = booth,
                tenantId = tenantId,
                persistedFinishedRecords = tenantFinishedRecords,
                draws = tenantDraws,
                booths = uiState.booths,
                users = uiState.users,
                tickets = tenantTickets,
                dailyRegistry = tenantDailyRegistry,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone,
                rotatorCashCollections = uiState.scopedRotatorCashCollections,
                winningNumberSales = uiState.winningNumberSales
            )

            val collectedDrawKeys = allBoothRows
                .filter { it.collectionStatus == CajaDrawCollectionStatus.COLLECTED }
                .map { it.drawId to it.shiftDayKey }
                .toSet()

            val allPendingWinningGroups = SellerWinnersSearchEngine.findAllPendingWinningTicketsForBooth(
                booth = booth,
                draws = tenantDraws,
                allTenantTickets = tenantTickets,
                allUsers = uiState.users,
                dailyRegistry = tenantDailyRegistry,
                finishedRecords = tenantFinishedRecords,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )

            allPendingWinningGroups.forEach { group ->
                val drawKey = group.drawId to group.drawDateKey
                val latestReclaimed = reclaimedByFolio[group.folioUuid]?.maxByOrNull { it.updatedAt }
                val reclaimedByAdmin = when {
                    latestReclaimed != null -> latestReclaimed.statusEnum != ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER
                    else -> group.isPrizeReclaimedByAdmin
                }
                val reclaimedStatusText = when {
                    latestReclaimed != null -> latestReclaimed.statusEnum.labelEs
                    group.isPrizeReclaimedByAdmin -> group.prizeReclaimedStatus.ifBlank { "Requerido por Administrador" }
                    else -> ""
                }
                val reclaimedFolioText = when {
                    latestReclaimed != null && latestReclaimed.sourceInvoiceFolio.isNotBlank() -> latestReclaimed.sourceInvoiceFolio
                    else -> group.prizeReclaimedInvoiceFolio
                }

                val item = AdminDashboardUnpaidPrizeItem(
                    folioUuid = group.folioUuid,
                    shortFolio = group.shortTicketId,
                    drawId = group.drawId,
                    drawName = group.drawName,
                    drawDateKey = group.drawDateKey,
                    drawDateDisplay = group.drawDateDisplay,
                    winningNumber = group.winningNumber,
                    sellerName = group.sellerName,
                    prizeAmount = roundMoney(group.prizeAmount),
                    boothName = booth.name,
                    isReclaimedByAdmin = reclaimedByAdmin,
                    reclaimedStatusLabel = reclaimedStatusText,
                    reclaimedInvoiceFolio = reclaimedFolioText
                )

                when {
                    // Priority 1: Belongs strictly to the currently issued invoice (even if Seller already pressed Confirm
                    // which flips draw status to COLLECTED — ZERO double counting!)
                    drawKey in issuedInvoiceDrawKeys -> {
                        if (seenIssuedInvoiceFolios.add(group.folioUuid)) {
                            issuedInvoiceUnpaidItems += item
                        }
                    }

                    // Priority 2: Belongs to previously collected draws (outside the active issued invoice)
                    drawKey in collectedDrawKeys -> {
                        if (reclaimedByAdmin) {
                            if (excludedReclaimedFolios.add(group.folioUuid)) {
                                excludedReclaimedTotal += item.prizeAmount
                                collectedReclaimedItems += item
                            }
                        } else if (seenCollectedFolios.add(group.folioUuid)) {
                            collectedUnpaidItems += item
                        }
                    }

                    // Priority 3: Finished draw not yet collected and not yet billed in any active invoice
                    else -> {
                        if (seenUnbilledFolios.add(group.folioUuid)) {
                            unbilledFinishedUnpaidItems += item
                        }
                    }
                }
            }
        }

        val collectedUnpaidTotal = roundMoney(collectedUnpaidItems.sumOf { it.prizeAmount })
        val issuedInvoiceUnpaidTotal = roundMoney(issuedInvoiceUnpaidItems.sumOf { it.prizeAmount })
        val unbilledUnpaidTotal = roundMoney(unbilledFinishedUnpaidItems.sumOf { it.prizeAmount })

        // --- 5. Exact Cash-in-Hand Formula Outside the Invoice ---
        val requiredCashOutsideInvoice = roundMoney(
            activeDrawsSalesToday + collectedUnpaidTotal + issuedInvoiceUnpaidTotal
        )
        val totalExpectedBeforeDelivery = roundMoney(
            requiredCashOutsideInvoice + activeInvoiceToDeliver
        )

        val sortedCollectedHeld = collectedUnpaidItems.sortedByDescending { it.drawDateKey }
        val sortedCollectedReclaimed = collectedReclaimedItems.sortedByDescending { it.drawDateKey }

        return AdminSellerDashboardSnapshot(
            option = option,
            activeIssuedInvoice = activeIssuedInvoice,
            activeInvoiceToDeliverAmount = activeInvoiceToDeliver,
            activeInvoiceAdminCoverOutflowAmount = activeInvoiceAdminCoverOutflow,
            isActiveInvoiceConfirmedBySeller = isActiveConfirmedBySeller,
            activeInvoiceStatusLabel = activeInvoiceStatusLabel,
            confirmedInvoicesTodayTotal = confirmedTodayTotal,
            confirmedInvoicesTodayCount = confirmedInvoicesToday.size,
            latestConfirmedInvoiceToday = latestConfirmedToday,
            activeDrawsSalesToday = activeDrawsSalesToday,
            activeDrawsCount = activeDrawRows.size,
            activeDrawsTicketsCount = activeDrawsTicketsCount,
            activeDrawRows = activeDrawRows,
            collectedDrawsUnpaidPrizesTotal = collectedUnpaidTotal,
            collectedDrawsUnpaidTicketsCount = sortedCollectedHeld.size,
            collectedDrawsUnpaidTickets = sortedCollectedHeld,
            collectedDrawsAllUnpaidTickets = sortedCollectedHeld + sortedCollectedReclaimed,
            excludedReclaimedPrizesTotal = roundMoney(excludedReclaimedTotal),
            excludedReclaimedTicketsCount = sortedCollectedReclaimed.size,
            issuedInvoiceUnpaidPrizesTotal = issuedInvoiceUnpaidTotal,
            issuedInvoiceUnpaidTicketsCount = issuedInvoiceUnpaidItems.size,
            issuedInvoiceUnpaidTickets = issuedInvoiceUnpaidItems.sortedByDescending { it.drawDateKey },
            issuedInvoiceFolioLabel = activeIssuedInvoice?.invoiceFolio ?: "Sin factura abierta",
            sellerRequiredCashOnHandOutsideInvoice = requiredCashOutsideInvoice,
            totalExpectedCashBeforeDelivery = totalExpectedBeforeDelivery,
            unbilledFinishedDrawsUnpaidPrizesTotal = unbilledUnpaidTotal,
            unbilledFinishedDrawsUnpaidTicketsCount = unbilledFinishedUnpaidItems.size
        )
    }

    fun computeFleetTotals(snapshots: List<AdminSellerDashboardSnapshot>): AdminDashboardFleetTotals =
        AdminDashboardFleetTotals(
            sellersCount = snapshots.size,
            totalActiveInvoicesToDeliver = roundMoney(snapshots.sumOf { it.activeInvoiceToDeliverAmount }),
            totalConfirmedInvoicesToday = roundMoney(snapshots.sumOf { it.confirmedInvoicesTodayTotal }),
            totalActiveDrawsSalesToday = roundMoney(snapshots.sumOf { it.activeDrawsSalesToday }),
            totalCollectedDrawsUnpaidPrizes = roundMoney(snapshots.sumOf { it.collectedDrawsUnpaidPrizesTotal }),
            totalIssuedInvoiceUnpaidPrizes = roundMoney(snapshots.sumOf { it.issuedInvoiceUnpaidPrizesTotal }),
            totalCashOnHandOutsideInvoices = roundMoney(snapshots.sumOf { it.sellerRequiredCashOnHandOutsideInvoice })
        )

    fun buildPrintableAuditLines(
        snapshot: AdminSellerDashboardSnapshot,
        adminName: String,
        serverNowMillis: Long,
        timeZone: TimeZone
    ): List<String> {
        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply {
            this.timeZone = timeZone
        }
        fun fmt(v: Double): String = formatNetCurrency("C$", v)
        return buildList {
            add("Fecha/Hora: ${df.format(Date(serverNowMillis))}")
            add("Administrador: $adminName")
            add("Vendedor: ${snapshot.option.seller.fullName}")
            add("Puesto: ${snapshot.option.boothDisplayLabel}")
            add("--------------------------------")
            add("DINERO EN MANO (FUERA FACTURA):")
            add("  ${fmt(snapshot.sellerRequiredCashOnHandOutsideInvoice)}")
            add("--------------------------------")
            add("DESGLOSE EFECTIVO EN MANO:")
            add("1. Ventas Activas Hoy (${snapshot.activeDrawsCount} sort.):")
            add("   ${fmt(snapshot.activeDrawsSalesToday)}")
            add("2. Prem. Cobrados No Pag. (${snapshot.collectedDrawsUnpaidTicketsCount} bol.):")
            add("   ${fmt(snapshot.collectedDrawsUnpaidPrizesTotal)}")
            add("3. Prem. Factura Emitida Pend. (${snapshot.issuedInvoiceUnpaidTicketsCount} bol.):")
            add("   ${fmt(snapshot.issuedInvoiceUnpaidPrizesTotal)}")
            add("--------------------------------")
            add("FACTURA EMITIDA / CONFIRMADA:")
            add("  Folio: ${snapshot.issuedInvoiceFolioLabel}")
            add("  Estado: ${snapshot.activeInvoiceStatusLabel}")
            add("  A Entregar: ${fmt(snapshot.activeInvoiceToDeliverAmount)}")
            if (snapshot.confirmedInvoicesTodayCount > 0) {
                add("  Confirmado Hoy (${snapshot.confirmedInvoicesTodayCount}): ${fmt(snapshot.confirmedInvoicesTodayTotal)}")
            }
            add("--------------------------------")
            add("TOTAL EN GAVETA ANTES DE RETIRO:")
            add("  ${fmt(snapshot.totalExpectedCashBeforeDelivery)}")
        }
    }
}
