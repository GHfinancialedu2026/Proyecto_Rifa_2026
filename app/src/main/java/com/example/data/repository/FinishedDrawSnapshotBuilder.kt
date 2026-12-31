package com.example.data.repository

import com.example.data.local.*
import com.example.security.SecurityConstants
import com.example.ui.components.NumberMatrixAggregator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure, deterministic builder & updater for Seller & Rotator finished draw shift records.
 *
 * Business Rules:
 * 1. Whenever a draw finishes (cutoff time expires, draw is closed/auto-blocked, winning number declared,
 *    or shift belongs to a prior calendar day), verify whether each Seller or Rotator recorded valid
 *    (non-voided) sales (> 0.0). Only when sales exist, produce a complete snapshot containing:
 *    - drawId (ID sorteo)
 *    - raffleName (nombre de la rifa)
 *    - boothName (nombre del puesto)
 *    - adminName (administrador)
 *    - sellerName & sellerRole (vendedor / rotador)
 *    - totalSold (cantidad vendida)
 *    - winningNumber (número ganador)
 *    - equivalentPrize (Premio = venta del número ganador en la matriz del sorteo × premio equivalente del sorteo)
 *    - collectionStatus (estado del sorteo: COLLECTED / PENDING)
 *
 * 2. When Owner or Management declares a winning number for a draw, update ALL finished draw records
 *    of ALL internal sellers/rotators in the system that have that same draw on the SAME date,
 *    setting the declared winning number and computing Premio = winningNumberMatrixSales * draw.payoutMultiplier.
 */
object FinishedDrawSnapshotBuilder {

    const val STATUS_COLLECTED = "COLLECTED"
    const val STATUS_PENDING = "PENDING"

    fun dayKeyOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun isShiftFinished(
        draw: DrawEntity,
        shiftDayKey: String,
        todayKey: String,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        return when {
            shiftDayKey < todayKey -> true
            shiftDayKey == todayKey -> {
                draw.isClosed ||
                    draw.isAutoBlocked ||
                    draw.winningNumber != null ||
                    !RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, timeZone)
            }
            else -> false
        }
    }

    fun buildFinishedSnapshots(
        tenantId: String,
        draws: List<DrawEntity>,
        booths: List<BoothEntity>,
        users: List<UserEntity>,
        tickets: List<TicketSaleEntity>,
        existingSnapshots: List<FinishedDrawRecordEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<FinishedDrawRecordEntity> {
        val drawById = draws.filter { it.tenantId == tenantId }.associateBy { it.id }
        val boothById = booths.filter { it.tenantId == tenantId }.associateBy { it.id }
        val userById = users.filter { it.tenantId == tenantId }.associateBy { it.id }
        val existingById = existingSnapshots.associateBy { it.id }
        val todayKey = dayKeyOf(serverNowMillis, timeZone)

        // Only non-voided, finalized tickets with positive sales belonging to Sellers or Rotators
        val validSellerTickets = tickets.filter { ticket ->
            if (ticket.isVoided || ticket.isPosDraft || ticket.tenantId != tenantId || ticket.amount <= 0.0) return@filter false
            if (ticket.drawId !in drawById) return@filter false
            val seller = userById[ticket.sellerId]
            seller == null || seller.roleEnum.isStandardSeller
        }

        if (validSellerTickets.isEmpty()) return emptyList()

        data class ShiftKey(
            val drawId: String,
            val boothId: String,
            val sellerId: String,
            val shiftDayKey: String
        )

        return validSellerTickets
            .groupBy { t ->
                ShiftKey(
                    drawId = t.drawId,
                    boothId = t.boothId,
                    sellerId = t.sellerId,
                    shiftDayKey = dayKeyOf(t.createdAt, timeZone)
                )
            }
            .mapNotNull { (key, shiftTickets) ->
                val draw = drawById[key.drawId] ?: return@mapNotNull null
                if (!isShiftFinished(draw, key.shiftDayKey, todayKey, serverNowMillis, timeZone)) {
                    return@mapNotNull null
                }

                val totalSold = shiftTickets.sumOf { it.amount }
                if (totalSold <= 0.0) return@mapNotNull null

                val snapshotId = "${key.drawId}_${key.boothId}_${key.sellerId}_${key.shiftDayKey}"
                val existing = existingById[snapshotId]

                val booth = boothById[key.boothId]
                val seller = userById[key.sellerId]
                val resolvedAdminId = booth?.adminId?.takeIf { it.isNotBlank() }
                    ?: seller?.administratorId?.takeIf { it.isNotBlank() }
                    ?: existing?.adminId.orEmpty()
                val admin = resolvedAdminId.takeIf { it.isNotBlank() }?.let { userById[it] }

                val resolvedRaffleName = existing?.raffleName?.takeIf { it.isNotBlank() && it != "Sin rifa" }
                    ?: booth?.raffleName?.takeIf { it.isNotBlank() }
                    ?: admin?.assignedRaffleName?.takeIf { it.isNotBlank() }
                    ?: seller?.assignedRaffleName?.takeIf { it.isNotBlank() }
                    ?: "Sin rifa"

                val resolvedBoothName = existing?.boothName?.takeIf { it.isNotBlank() && it != "Puesto" }
                    ?: booth?.name?.takeIf { it.isNotBlank() }
                    ?: seller?.assignedBoothName?.takeIf { it.isNotBlank() }
                    ?: "Puesto"

                val resolvedAdminName = existing?.adminName?.takeIf { it.isNotBlank() && it != "Sin asignar" }
                    ?: admin?.fullName?.takeIf { it.isNotBlank() }
                    ?: "Sin asignar"

                val resolvedSellerName = existing?.sellerName?.takeIf { it.isNotBlank() }
                    ?: seller?.fullName?.takeIf { it.isNotBlank() }
                    ?: "Vendedor"

                val resolvedSellerRole = seller?.role
                    ?: existing?.sellerRole?.takeIf { it.isNotBlank() }
                    ?: UserRole.SELLER.name

                val safeMultiplier = (existing?.payoutMultiplier ?: draw.payoutMultiplier).coerceAtLeast(1.0)
                val latestTicketTs = shiftTickets.maxOf { it.createdAt }

                val allSettled = shiftTickets.all { it.shiftStateEnum == ShiftAccountingState.SETTLED }
                val collectionStatus = if (existing?.collectionStatus == STATUS_COLLECTED || allSettled) {
                    STATUS_COLLECTED
                } else {
                    STATUS_PENDING
                }

                // Protect already-collected (non-pending) snapshots from retroactive winner overwrites
                val isLockedNonPending = existing != null &&
                    existing.collectionStatus != STATUS_PENDING &&
                    !existing.winningNumber.isNullOrBlank()

                // Only apply draw.winningNumber automatically for TODAY's pending shifts; past/collected preserve their recorded winner
                val normalizedWinningNumber: String? = when {
                    isLockedNonPending -> existing?.winningNumber
                    key.shiftDayKey == todayKey -> {
                        draw.winningNumber?.trim()?.takeIf { it.isNotBlank() }?.padStart(2, '0')
                            ?: existing?.winningNumber
                    }
                    else -> existing?.winningNumber
                }

                val matrix = NumberMatrixAggregator.aggregateForDraw(
                    tickets = shiftTickets,
                    drawId = draw.id,
                    payoutMultiplier = safeMultiplier
                )
                val winningCell = normalizedWinningNumber?.let { matrix[it] }

                val preserveExistingPrize = isLockedNonPending ||
                    (key.shiftDayKey < todayKey && existing?.winningNumber != null && existing.winningNumber == normalizedWinningNumber)

                val equivalentPrize = if (preserveExistingPrize) {
                    existing?.equivalentPrize ?: 0.0
                } else {
                    winningCell?.totalEquivalentPrize ?: 0.0
                }

                val winningPlayCount = if (preserveExistingPrize) {
                    existing?.winningPlayCount ?: 0
                } else {
                    winningCell?.playCount ?: 0
                }

                val defaultCajaStatus = if (tenantId == SecurityConstants.TENANT_INTERNAL) {
                    CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name
                } else {
                    CajaDrawPaymentStatus.NOT_APPLICABLE.name
                }
                val resolvedCajaPaymentStatus = if (tenantId == SecurityConstants.TENANT_INTERNAL) {
                    existing?.cajaPaymentStatus?.takeIf {
                        it == CajaDrawPaymentStatus.PAID_TO_CAJA.name ||
                            it == CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name
                    } ?: defaultCajaStatus
                } else {
                    CajaDrawPaymentStatus.NOT_APPLICABLE.name
                }

                FinishedDrawRecordEntity(
                    id = snapshotId,
                    tenantId = tenantId,
                    drawId = draw.id,
                    drawName = existing?.drawName?.takeIf { it.isNotBlank() } ?: draw.name,
                    drawColorHex = draw.colorHex,
                    cutoffTime = existing?.cutoffTime?.takeIf { it.isNotBlank() } ?: draw.cutoffTime,
                    payoutMultiplier = safeMultiplier,
                    raffleName = resolvedRaffleName,
                    boothId = key.boothId,
                    boothName = resolvedBoothName,
                    adminId = resolvedAdminId,
                    adminName = resolvedAdminName,
                    sellerId = key.sellerId,
                    sellerName = resolvedSellerName,
                    sellerRole = resolvedSellerRole,
                    shiftDayKey = key.shiftDayKey,
                    shiftDateMillis = latestTicketTs,
                    totalSold = totalSold,
                    playCount = shiftTickets.size,
                    winningNumber = normalizedWinningNumber,
                    equivalentPrize = equivalentPrize,
                    winningPlayCount = winningPlayCount,
                    collectionStatus = collectionStatus,
                    cajaPaymentStatus = resolvedCajaPaymentStatus,
                    paidToCajaAt = if (resolvedCajaPaymentStatus == CajaDrawPaymentStatus.PAID_TO_CAJA.name) existing?.paidToCajaAt else null,
                    finalizedAt = existing?.finalizedAt ?: serverNowMillis
                )
            }
            .sortedByDescending { it.shiftDateMillis }
    }

    /**
     * Propagates an officially declared winning number to ALL matching seller/rotator draw records
     * for the SAME draw on the SAME date ([targetDayKey]).
     *
     * - When [internalSellersOnly] is true (Owner / Management declaring a winning number on an internal draw):
     *   Targets ALL internal sellers & rotators across the system (`!user.isExternalRental` and internal booth/tenant).
     *   Strictly excludes external rental sellers (`isExternalRental == true`), other draws, and other dates.
     *
     * - When [scopedExternalAdminId] is provided (External Administrator declaring a winning number):
     *   Targets ONLY external sellers & rotators (`user.isExternalRental == true`) belonging to that specific
     *   External Administrator (`administratorId == adminId || createdByUserId == adminId || booth.adminId == adminId`)
     *   in that tenant, for the SAME draw on the SAME date ([targetDayKey]).
     *   Strictly excludes other external administrators' sellers, internal sellers, other draws, and other dates.
     *
     * Computes Premio (`equivalentPrize`) = winning number sales in that seller's matrix for that draw
     * multiplied by the draw's assigned equivalent prize value (`declaredDraw.payoutMultiplier`).
     */
    fun applyDeclaredWinningNumberToRecords(
        declaredDraw: DrawEntity,
        winningNumber: String,
        targetDayKey: String,
        allDraws: List<DrawEntity>,
        allBooths: List<BoothEntity>,
        allUsers: List<UserEntity>,
        allTickets: List<TicketSaleEntity>,
        existingSnapshots: List<FinishedDrawRecordEntity>,
        internalSellersOnly: Boolean,
        serverNowMillis: Long,
        scopedExternalAdminId: String? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<FinishedDrawRecordEntity> {
        val cleanWinner = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        if (cleanWinner.isBlank()) return emptyList()

        val safeMultiplier = declaredDraw.payoutMultiplier.coerceAtLeast(1.0)
        val drawById = allDraws.associateBy { it.id }
        val boothById = allBooths.associateBy { it.id }
        val userById = allUsers.associateBy { it.id }

        fun matchesDeclaredDraw(drawId: String, drawName: String): Boolean {
            if (drawId == declaredDraw.id) return true
            if (internalSellersOnly || !scopedExternalAdminId.isNullOrBlank()) {
                return drawName.trim().equals(declaredDraw.name.trim(), ignoreCase = true)
            }
            return false
        }

        fun isEligibleSeller(
            sellerId: String,
            boothId: String,
            recordTenantId: String,
            recordAdminId: String = ""
        ): Boolean {
            val seller = userById[sellerId]
            val booth = boothById[boothId]
            return when {
                internalSellersOnly -> {
                    val sellerIsInternal = if (seller != null) {
                        seller.roleEnum.isStandardSeller && !seller.isExternalRental
                    } else {
                        recordTenantId == SecurityConstants.TENANT_INTERNAL
                    }
                    val boothIsInternal = booth == null || !booth.isExternalRental
                    sellerIsInternal && boothIsInternal
                }
                !scopedExternalAdminId.isNullOrBlank() -> {
                    if (recordTenantId != declaredDraw.tenantId) return false
                    val sellerIsExternal = if (seller != null) {
                        seller.roleEnum.isStandardSeller && seller.isExternalRental
                    } else {
                        recordTenantId != SecurityConstants.TENANT_INTERNAL
                    }
                    if (!sellerIsExternal) return false
                    val boothIsExternal = booth == null || booth.isExternalRental
                    if (!boothIsExternal) return false
                    val belongsToExternalAdmin =
                        (seller != null && (seller.administratorId == scopedExternalAdminId || seller.createdByUserId == scopedExternalAdminId)) ||
                            (booth != null && booth.adminId == scopedExternalAdminId) ||
                            (recordAdminId == scopedExternalAdminId)
                    belongsToExternalAdmin
                }
                else -> {
                    recordTenantId == declaredDraw.tenantId &&
                        (seller == null || seller.roleEnum.isStandardSeller)
                }
            }
        }

        // Index all valid (non-voided) tickets on targetDayKey matching this draw & eligible sellers
        data class ShiftTriple(val drawId: String, val boothId: String, val sellerId: String)

        val eligibleTicketsByShift = allTickets
            .filter { t ->
                if (t.isVoided || t.amount <= 0.0) return@filter false
                if (dayKeyOf(t.createdAt, timeZone) != targetDayKey) return@filter false
                val drawName = drawById[t.drawId]?.name.orEmpty()
                if (!matchesDeclaredDraw(t.drawId, drawName)) return@filter false
                isEligibleSeller(t.sellerId, t.boothId, t.tenantId)
            }
            .groupBy { ShiftTriple(it.drawId, it.boothId, it.sellerId) }

        val updatedById = LinkedHashMap<String, FinishedDrawRecordEntity>()

        // 1. Update every ALREADY persisted FinishedDrawRecordEntity matching same draw + same date + eligible seller
        existingSnapshots
            .filter { rec ->
                rec.shiftDayKey == targetDayKey &&
                    matchesDeclaredDraw(rec.drawId, rec.drawName) &&
                    isEligibleSeller(rec.sellerId, rec.boothId, rec.tenantId, rec.adminId)
            }
            .forEach { rec ->
                val shiftTickets = eligibleTicketsByShift[ShiftTriple(rec.drawId, rec.boothId, rec.sellerId)].orEmpty()
                val matrix = NumberMatrixAggregator.aggregateForDraw(
                    tickets = shiftTickets,
                    drawId = rec.drawId,
                    payoutMultiplier = safeMultiplier
                )
                val winningCell = matrix[cleanWinner]
                val winningMatrixSales = winningCell?.totalAmount ?: 0.0
                val calculatedPrize = winningMatrixSales * safeMultiplier
                val winningPlayCount = winningCell?.playCount ?: 0

                val refreshedTotalSold = if (shiftTickets.isNotEmpty()) shiftTickets.sumOf { it.amount } else rec.totalSold
                val refreshedPlayCount = if (shiftTickets.isNotEmpty()) shiftTickets.size else rec.playCount

                updatedById[rec.id] = rec.copy(
                    payoutMultiplier = safeMultiplier,
                    totalSold = refreshedTotalSold,
                    playCount = refreshedPlayCount,
                    winningNumber = cleanWinner,
                    equivalentPrize = calculatedPrize,
                    winningPlayCount = winningPlayCount
                )
            }

        // 2. Also create & populate records for any eligible seller/rotator who has valid sales on targetDayKey
        //    for this draw even if their finished draw record had not yet been persisted
        eligibleTicketsByShift.forEach { (triple, shiftTickets) ->
            val snapshotId = "${triple.drawId}_${triple.boothId}_${triple.sellerId}_$targetDayKey"
            if (snapshotId in updatedById) return@forEach

            val totalSold = shiftTickets.sumOf { it.amount }
            if (totalSold <= 0.0) return@forEach

            val draw = drawById[triple.drawId] ?: declaredDraw
            val booth = boothById[triple.boothId]
            val seller = userById[triple.sellerId]
            val resolvedAdminId = booth?.adminId?.takeIf { it.isNotBlank() }
                ?: seller?.administratorId?.takeIf { it.isNotBlank() }
                ?: ""
            val admin = resolvedAdminId.takeIf { it.isNotBlank() }?.let { userById[it] }

            val resolvedRaffleName = booth?.raffleName?.takeIf { it.isNotBlank() }
                ?: admin?.assignedRaffleName?.takeIf { it.isNotBlank() }
                ?: seller?.assignedRaffleName?.takeIf { it.isNotBlank() }
                ?: "Sin rifa"

            val resolvedBoothName = booth?.name?.takeIf { it.isNotBlank() }
                ?: seller?.assignedBoothName?.takeIf { it.isNotBlank() }
                ?: "Puesto"

            val resolvedAdminName = admin?.fullName?.takeIf { it.isNotBlank() } ?: "Sin asignar"
            val resolvedSellerName = seller?.fullName?.takeIf { it.isNotBlank() } ?: "Vendedor"
            val resolvedSellerRole = seller?.role ?: UserRole.SELLER.name

            val matrix = NumberMatrixAggregator.aggregateForDraw(
                tickets = shiftTickets,
                drawId = triple.drawId,
                payoutMultiplier = safeMultiplier
            )
            val winningCell = matrix[cleanWinner]
            val winningMatrixSales = winningCell?.totalAmount ?: 0.0
            val calculatedPrize = winningMatrixSales * safeMultiplier
            val winningPlayCount = winningCell?.playCount ?: 0

            val allSettled = shiftTickets.all { it.shiftStateEnum == ShiftAccountingState.SETTLED }
            val recordTenantId = shiftTickets.first().tenantId

            updatedById[snapshotId] = FinishedDrawRecordEntity(
                id = snapshotId,
                tenantId = recordTenantId,
                drawId = triple.drawId,
                drawName = draw.name,
                drawColorHex = draw.colorHex,
                cutoffTime = draw.cutoffTime,
                payoutMultiplier = safeMultiplier,
                raffleName = resolvedRaffleName,
                boothId = triple.boothId,
                boothName = resolvedBoothName,
                adminId = resolvedAdminId,
                adminName = resolvedAdminName,
                sellerId = triple.sellerId,
                sellerName = resolvedSellerName,
                sellerRole = resolvedSellerRole,
                shiftDayKey = targetDayKey,
                shiftDateMillis = shiftTickets.maxOf { it.createdAt },
                totalSold = totalSold,
                playCount = shiftTickets.size,
                winningNumber = cleanWinner,
                equivalentPrize = calculatedPrize,
                winningPlayCount = winningPlayCount,
                collectionStatus = if (allSettled) STATUS_COLLECTED else STATUS_PENDING,
                cajaPaymentStatus = if (recordTenantId == SecurityConstants.TENANT_INTERNAL) {
                    CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name
                } else {
                    CajaDrawPaymentStatus.NOT_APPLICABLE.name
                },
                paidToCajaAt = null,
                finalizedAt = serverNowMillis
            )
        }

        return updatedById.values.sortedByDescending { it.shiftDateMillis }
    }

    /**
     * Per-Administrator accounting breakdown produced when the Owner modifies a draw's winning number
     * on a specific date.
     */
    data class AdminModificationBreakdown(
        val adminId: String,
        val adminName: String,
        val modifiedCount: Int,
        val skippedNonPendingCount: Int
    )

    /**
     * Full result of an Owner-initiated winning number modification on a specific date:
     * - [updatedPendingRecords]: ONLY internal Seller/Rotator records matching draw + date whose status
     *   is strictly [STATUS_PENDING] ("Pendiente de Cobro"). Records with any other status (e.g., COLLECTED)
     *   are NEVER modified.
     * - [perAdminCounts]: Exact per-Administrator tally of how many matching draws were modified vs skipped
     *   because their status was different from Pendiente de Cobro.
     */
    data class OwnerDrawModificationOutcome(
        val updatedPendingRecords: List<FinishedDrawRecordEntity>,
        val perAdminCounts: Map<String, AdminModificationBreakdown>,
        val totalModifiedPendingCount: Int,
        val totalSkippedNonPendingCount: Int
    )

    fun applyOwnerWinningNumberModification(
        declaredDraw: DrawEntity,
        winningNumber: String,
        targetDayKey: String,
        allDraws: List<DrawEntity>,
        allBooths: List<BoothEntity>,
        allUsers: List<UserEntity>,
        allTickets: List<TicketSaleEntity>,
        existingSnapshots: List<FinishedDrawRecordEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): OwnerDrawModificationOutcome {
        val cleanWinner = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        if (cleanWinner.isBlank()) {
            return OwnerDrawModificationOutcome(emptyList(), emptyMap(), 0, 0)
        }

        val safeMultiplier = declaredDraw.payoutMultiplier.coerceAtLeast(1.0)
        val drawById = allDraws.associateBy { it.id }
        val boothById = allBooths.associateBy { it.id }
        val userById = allUsers.associateBy { it.id }

        fun matchesDeclaredDraw(drawId: String, drawName: String): Boolean {
            if (drawId == declaredDraw.id) return true
            return drawName.trim().equals(declaredDraw.name.trim(), ignoreCase = true)
        }

        fun isInternalSellerOrRotator(
            sellerId: String,
            boothId: String,
            recordTenantId: String
        ): Boolean {
            val seller = userById[sellerId]
            val booth = boothById[boothId]
            val sellerIsInternal = if (seller != null) {
                seller.roleEnum.isStandardSeller && !seller.isExternalRental
            } else {
                recordTenantId == SecurityConstants.TENANT_INTERNAL
            }
            val boothIsInternal = booth == null || !booth.isExternalRental
            return sellerIsInternal && boothIsInternal
        }

        fun resolveAdminInfo(
            recordAdminId: String,
            recordAdminName: String,
            boothId: String,
            sellerId: String
        ): Pair<String, String> {
            val booth = boothById[boothId]
            val seller = userById[sellerId]
            val adminId = recordAdminId.takeIf { it.isNotBlank() }
                ?: booth?.adminId?.takeIf { it.isNotBlank() }
                ?: seller?.administratorId?.takeIf { it.isNotBlank() }
                ?: seller?.createdByUserId?.takeIf { it.isNotBlank() && userById[it]?.roleEnum == UserRole.ADMINISTRATOR }
                ?: ""
            val adminName = userById[adminId]?.fullName?.takeIf { it.isNotBlank() }
                ?: recordAdminName.takeIf { it.isNotBlank() && it != "Sin asignar" }
                ?: "Sin asignar"
            return adminId to adminName
        }

        data class ShiftTriple(val drawId: String, val boothId: String, val sellerId: String)

        val eligibleTicketsByShift = allTickets
            .filter { t ->
                if (t.isVoided || t.amount <= 0.0) return@filter false
                if (dayKeyOf(t.createdAt, timeZone) != targetDayKey) return@filter false
                val drawName = drawById[t.drawId]?.name.orEmpty()
                if (!matchesDeclaredDraw(t.drawId, drawName)) return@filter false
                isInternalSellerOrRotator(t.sellerId, t.boothId, t.tenantId)
            }
            .groupBy { ShiftTriple(it.drawId, it.boothId, it.sellerId) }

        val updatedPendingById = LinkedHashMap<String, FinishedDrawRecordEntity>()
        val evaluatedSnapshotIds = HashSet<String>()
        val modifiedByAdmin = LinkedHashMap<String, Int>()
        val skippedByAdmin = LinkedHashMap<String, Int>()
        val adminNameCache = LinkedHashMap<String, String>()
        var totalModified = 0
        var totalSkipped = 0

        fun recordAdminCount(adminId: String, adminName: String, wasModified: Boolean) {
            if (adminId.isNotBlank()) {
                adminNameCache[adminId] = adminName
                if (wasModified) {
                    modifiedByAdmin[adminId] = (modifiedByAdmin[adminId] ?: 0) + 1
                } else {
                    skippedByAdmin[adminId] = (skippedByAdmin[adminId] ?: 0) + 1
                }
            }
            if (wasModified) totalModified++ else totalSkipped++
        }

        // 1. Evaluate all existing persisted snapshots for matching internal sellers/rotators on targetDayKey
        existingSnapshots
            .filter { rec ->
                rec.shiftDayKey == targetDayKey &&
                    matchesDeclaredDraw(rec.drawId, rec.drawName) &&
                    isInternalSellerOrRotator(rec.sellerId, rec.boothId, rec.tenantId)
            }
            .forEach { rec ->
                evaluatedSnapshotIds += rec.id
                val (adminId, adminName) = resolveAdminInfo(rec.adminId, rec.adminName, rec.boothId, rec.sellerId)
                if (rec.collectionStatus != STATUS_PENDING) {
                    // Strictly DO NOT modify records whose status is different from Pendiente de Cobro
                    recordAdminCount(adminId, adminName, wasModified = false)
                    return@forEach
                }

                val shiftTickets = eligibleTicketsByShift[ShiftTriple(rec.drawId, rec.boothId, rec.sellerId)].orEmpty()
                val matrix = NumberMatrixAggregator.aggregateForDraw(
                    tickets = shiftTickets,
                    drawId = rec.drawId,
                    payoutMultiplier = safeMultiplier
                )
                val winningCell = matrix[cleanWinner]
                val winningMatrixSales = winningCell?.totalAmount ?: 0.0
                val calculatedPrize = winningMatrixSales * safeMultiplier
                val winningPlayCount = winningCell?.playCount ?: 0

                val refreshedTotalSold = if (shiftTickets.isNotEmpty()) shiftTickets.sumOf { it.amount } else rec.totalSold
                val refreshedPlayCount = if (shiftTickets.isNotEmpty()) shiftTickets.size else rec.playCount

                updatedPendingById[rec.id] = rec.copy(
                    payoutMultiplier = safeMultiplier,
                    totalSold = refreshedTotalSold,
                    playCount = refreshedPlayCount,
                    winningNumber = cleanWinner,
                    equivalentPrize = calculatedPrize,
                    winningPlayCount = winningPlayCount
                )
                recordAdminCount(adminId, adminName, wasModified = true)
            }

        // 2. Also evaluate any unarchived internal seller/rotator shift with valid sales on targetDayKey
        eligibleTicketsByShift.forEach { (triple, shiftTickets) ->
            val snapshotId = "${triple.drawId}_${triple.boothId}_${triple.sellerId}_$targetDayKey"
            if (snapshotId in evaluatedSnapshotIds) return@forEach

            val totalSold = shiftTickets.sumOf { it.amount }
            if (totalSold <= 0.0) return@forEach

            val (adminId, adminName) = resolveAdminInfo("", "", triple.boothId, triple.sellerId)
            val allSettled = shiftTickets.all { it.shiftStateEnum == ShiftAccountingState.SETTLED }
            if (allSettled) {
                // Already collected/settled -> do NOT modify
                recordAdminCount(adminId, adminName, wasModified = false)
                return@forEach
            }

            val draw = drawById[triple.drawId] ?: declaredDraw
            val booth = boothById[triple.boothId]
            val seller = userById[triple.sellerId]
            val admin = adminId.takeIf { it.isNotBlank() }?.let { userById[it] }

            val resolvedRaffleName = booth?.raffleName?.takeIf { it.isNotBlank() }
                ?: admin?.assignedRaffleName?.takeIf { it.isNotBlank() }
                ?: seller?.assignedRaffleName?.takeIf { it.isNotBlank() }
                ?: "Sin rifa"
            val resolvedBoothName = booth?.name?.takeIf { it.isNotBlank() }
                ?: seller?.assignedBoothName?.takeIf { it.isNotBlank() }
                ?: "Puesto"
            val resolvedSellerName = seller?.fullName?.takeIf { it.isNotBlank() } ?: "Vendedor"
            val resolvedSellerRole = seller?.role ?: UserRole.SELLER.name

            val matrix = NumberMatrixAggregator.aggregateForDraw(
                tickets = shiftTickets,
                drawId = triple.drawId,
                payoutMultiplier = safeMultiplier
            )
            val winningCell = matrix[cleanWinner]
            val winningMatrixSales = winningCell?.totalAmount ?: 0.0
            val calculatedPrize = winningMatrixSales * safeMultiplier
            val winningPlayCount = winningCell?.playCount ?: 0

            updatedPendingById[snapshotId] = FinishedDrawRecordEntity(
                id = snapshotId,
                tenantId = shiftTickets.first().tenantId,
                drawId = triple.drawId,
                drawName = draw.name,
                drawColorHex = draw.colorHex,
                cutoffTime = draw.cutoffTime,
                payoutMultiplier = safeMultiplier,
                raffleName = resolvedRaffleName,
                boothId = triple.boothId,
                boothName = resolvedBoothName,
                adminId = adminId,
                adminName = adminName,
                sellerId = triple.sellerId,
                sellerName = resolvedSellerName,
                sellerRole = resolvedSellerRole,
                shiftDayKey = targetDayKey,
                shiftDateMillis = shiftTickets.maxOf { it.createdAt },
                totalSold = totalSold,
                playCount = shiftTickets.size,
                winningNumber = cleanWinner,
                equivalentPrize = calculatedPrize,
                winningPlayCount = winningPlayCount,
                collectionStatus = STATUS_PENDING,
                cajaPaymentStatus = if (shiftTickets.first().tenantId == SecurityConstants.TENANT_INTERNAL) {
                    CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name
                } else {
                    CajaDrawPaymentStatus.NOT_APPLICABLE.name
                },
                paidToCajaAt = null,
                finalizedAt = serverNowMillis
            )
            recordAdminCount(adminId, adminName, wasModified = true)
        }

        val allAdminIds = (modifiedByAdmin.keys + skippedByAdmin.keys)
        val perAdminCounts = allAdminIds.associateWith { admId ->
            AdminModificationBreakdown(
                adminId = admId,
                adminName = adminNameCache[admId] ?: userById[admId]?.fullName ?: "Administrador",
                modifiedCount = modifiedByAdmin[admId] ?: 0,
                skippedNonPendingCount = skippedByAdmin[admId] ?: 0
            )
        }

        return OwnerDrawModificationOutcome(
            updatedPendingRecords = updatedPendingById.values.sortedByDescending { it.shiftDateMillis },
            perAdminCounts = perAdminCounts,
            totalModifiedPendingCount = totalModified,
            totalSkippedNonPendingCount = totalSkipped
        )
    }

    /**
     * Generates one notification per internal Administrator informing them of the Owner's draw
     * winning number modification: date, draw name, previous -> new winning number, how many
     * draws corresponding to that Administrator were modified (Pendiente de Cobro), and how many
     * were NOT modified because their status was different from Pendiente de Cobro.
     */
    fun buildAdminModificationNotifications(
        owner: UserEntity,
        draw: DrawEntity,
        dailyIdentifier: String,
        drawDateKey: String,
        drawDateMillis: Long,
        previousWinningNumber: String?,
        newWinningNumber: String,
        outcome: OwnerDrawModificationOutcome,
        allUsers: List<UserEntity>,
        serverNowMillis: Long
    ): List<AdminDrawModificationNotificationEntity> {
        val internalAdminsById = LinkedHashMap<String, String>()
        // Include all internal Administrators in the system
        allUsers
            .filter { it.roleEnum == UserRole.ADMINISTRATOR && !it.isExternalRental }
            .forEach { admin ->
                internalAdminsById[admin.id] = admin.fullName
            }
        // Also ensure any internal admin referenced in outcome counts receives a notification
        outcome.perAdminCounts.forEach { (adminId, breakdown) ->
            val user = allUsers.firstOrNull { it.id == adminId }
            if (user == null || !user.isExternalRental) {
                internalAdminsById.putIfAbsent(adminId, breakdown.adminName)
            }
        }

        return internalAdminsById.map { (adminId, adminName) ->
            val breakdown = outcome.perAdminCounts[adminId]
            AdminDrawModificationNotificationEntity(
                tenantId = SecurityConstants.TENANT_INTERNAL,
                adminId = adminId,
                adminName = adminName,
                drawId = draw.id,
                dailyIdentifier = dailyIdentifier,
                drawName = draw.name,
                drawColorHex = draw.colorHex,
                drawDateKey = drawDateKey,
                drawDateMillis = drawDateMillis,
                previousWinningNumber = previousWinningNumber,
                newWinningNumber = newWinningNumber,
                modifiedCount = breakdown?.modifiedCount ?: 0,
                skippedNonPendingCount = breakdown?.skippedNonPendingCount ?: 0,
                modifiedByOwnerId = owner.id,
                modifiedByOwnerName = owner.fullName,
                isRead = false,
                createdAt = serverNowMillis
            )
        }
    }

    /**
     * Returns only snapshots that are brand new or whose persisted values changed,
     * preventing redundant database writes during periodic clock checks.
     */
    fun findSnapshotsToUpsert(
        computed: List<FinishedDrawRecordEntity>,
        existingSnapshots: List<FinishedDrawRecordEntity>
    ): List<FinishedDrawRecordEntity> {
        val existingById = existingSnapshots.associateBy { it.id }
        return computed.filter { candidate ->
            val current = existingById[candidate.id]
            current == null || current != candidate
        }
    }
}
