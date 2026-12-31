package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class SaleAuthorizationResult(
    val authorized: Boolean,
    val booth: BoothEntity? = null,
    val activeRotatorAssignment: RotatorBoothAssignmentEntity? = null,
    val denialReason: String? = null
)

data class RotatorSoldDrawsSummary(
    val rotatorId: String,
    val rotatorName: String,
    val drawsSoldCount: Int,
    val assignedShiftsCount: Int,
    val totalSalesAmount: Double,
    val totalTicketCount: Int,
    val totalEarnedByDrawsSold: Double,
    val boothsCoveredNames: List<String>,
    val activeAssignments: List<RotatorBoothAssignmentEntity>,
    val completedAssignments: List<RotatorBoothAssignmentEntity>
)

data class SellerNonWorkedSummary(
    val sellerId: String,
    val sellerName: String,
    val nonWorkedShiftsCount: Int,
    val coveredWithSalesCount: Int,
    val totalWageDeduction: Double,
    val shifts: List<SellerNonWorkedShiftEntity>
)

data class RotatorSyncEvaluation(
    val expiredAssignmentsToComplete: List<RotatorBoothAssignmentEntity>,
    val updatedShifts: List<SellerNonWorkedShiftEntity>
)

data class RotatorAssignmentConflict(
    val existingAssignment: RotatorBoothAssignmentEntity,
    val conflictingDraw: DrawEntity,
    val conflictingDateKey: String,
    val isSameBooth: Boolean,
    val message: String
)

data class ActiveRotatorSellerLock(
    val assignment: RotatorBoothAssignmentEntity,
    val activeDraw: DrawEntity,
    val dateKey: String,
    val message: String
)

/**
 * Deterministic General Rule & HR Engine for Manual Temporary Rotator Booth Assignments:
 * 1) Only the permanent titular Seller assigned to a booth ([BoothEntity.assignedSellerId]) can create sales.
 * 2) For a Rotator ([UserRole.ROTATOR]) to sell in a booth, an Administrator must manually assign them
 *    for a single draw or all draws of the booth, strictly for specific dates ([startDateKey..endDateKey]).
 * 3) While an assignment is active for (booth, draw, date), ONLY that Rotator may sell in that draw/date
 *    (the titular Seller is temporarily paused for that covered draw/date only).
 * 4) As soon as the specific draw/date validity ends, the booth automatically reverts to its previous
 *    titular Seller.
 * 5) Every non-worked shift of the titular Seller is stored in [SellerNonWorkedShiftEntity] so HR/RRHH
 *    can compute the Seller's salary deductions AND calculate the Rotator's earnings by draws sold.
 */
object RotatorAssignmentEngine {

    const val MAX_ASSIGNMENT_SPAN_DAYS = 60

    fun dayKeyOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun displayDateKey(dateKey: String): String {
        val parts = dateKey.trim().split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else dateKey
    }

    fun formatVigenciaRange(startDateKey: String, endDateKey: String): String {
        val s = displayDateKey(startDateKey)
        val e = displayDateKey(endDateKey)
        return if (startDateKey == endDateKey) s else "$s al $e"
    }

    fun startOfDayMillisForKey(dateKey: String, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val parts = dateKey.trim().split("-")
        if (parts.size != 3) return System.currentTimeMillis()
        val year = parts[0].toIntOrNull() ?: return System.currentTimeMillis()
        val month = (parts[1].toIntOrNull() ?: 1) - 1
        val day = parts[2].toIntOrNull() ?: 1
        val cal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /** Expands [startDateKey]..[endDateKey] inclusive into ordered yyyy-MM-dd date keys. */
    fun expandDateKeys(
        startDateKey: String,
        endDateKey: String,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<String> {
        if (startDateKey.isBlank() || endDateKey.isBlank() || startDateKey > endDateKey) return emptyList()
        val startMs = startOfDayMillisForKey(startDateKey, timeZone)
        val endMs = startOfDayMillisForKey(endDateKey, timeZone)
        if (startMs > endMs) return emptyList()
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = startMs }
        val keys = mutableListOf<String>()
        var guard = 0
        while (cal.timeInMillis <= endMs && guard < MAX_ASSIGNMENT_SPAN_DAYS) {
            keys.add(dayKeyOf(cal.timeInMillis, timeZone))
            cal.add(Calendar.DAY_OF_MONTH, 1)
            guard++
        }
        return keys
    }

    fun shiftRecordId(assignmentId: String, drawId: String, shiftDateKey: String): String {
        return "${assignmentId}_${drawId}_${shiftDateKey}"
    }

    /** Returns true if [assignment] covers [drawId] on [dateKey] (ignoring lifecycle expiration). */
    fun matchesDrawAndDate(
        assignment: RotatorBoothAssignmentEntity,
        drawId: String,
        dateKey: String,
        boothPermittedDrawIds: List<String> = emptyList()
    ): Boolean {
        if (!assignment.isActiveStatus) return false
        if (dateKey < assignment.startDateKey || dateKey > assignment.endDateKey) return false
        if (assignment.allDraws) {
            val allowed = assignment.targetDrawIds.ifEmpty { boothPermittedDrawIds }
            return allowed.isEmpty() || drawId in allowed
        }
        return drawId in assignment.targetDrawIds
    }

    /**
     * Checks whether a single (draw, shiftDateKey) has already concluded relative to [serverNowMillis].
     */
    fun isDrawInstanceFinished(
        draw: DrawEntity?,
        shiftDateKey: String,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        if (shiftDateKey < todayKey) return true
        if (shiftDateKey > todayKey) return false
        if (draw == null) return true
        return draw.isClosed ||
            draw.isAutoBlocked ||
            draw.winningNumber != null ||
            !RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, timeZone)
    }

    /**
     * Returns true once ALL draws covered by [assignment] on or before [assignment.endDateKey]
     * have finished according to authoritative [serverNowMillis].
     * When true, the booth automatically reverts to its permanent titular Seller.
     */
    fun isAssignmentExpired(
        assignment: RotatorBoothAssignmentEntity,
        drawsById: Map<String, DrawEntity>,
        boothPermittedDrawIds: List<String>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (!assignment.isActiveStatus) return true
        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        if (todayKey > assignment.endDateKey) return true
        if (todayKey < assignment.endDateKey) return false

        // todayKey == assignment.endDateKey -> expired once every covered draw has finished today
        val coveredDrawIds = if (assignment.allDraws) {
            assignment.targetDrawIds.ifEmpty { boothPermittedDrawIds }.ifEmpty { drawsById.keys.toList() }
        } else {
            assignment.targetDrawIds
        }
        if (coveredDrawIds.isEmpty()) return true
        return coveredDrawIds.all { dId ->
            isDrawInstanceFinished(drawsById[dId], todayKey, serverNowMillis, timeZone)
        }
    }

    /**
     * Returns true if [assignment] is still LIVE (ACTIVE and NOT expired — either currently in effect
     * or scheduled for an upcoming date/draw).
     */
    fun isAssignmentLive(
        assignment: RotatorBoothAssignmentEntity,
        drawsById: Map<String, DrawEntity>,
        boothsById: Map<String, BoothEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        if (!assignment.isActiveStatus) return false
        val boothPermitted = boothsById[assignment.boothId]?.permittedDrawIds.orEmpty()
        return !isAssignmentExpired(assignment, drawsById, boothPermitted, serverNowMillis, timeZone)
    }

    /**
     * Finds the active, non-expired rotator assignment covering ([boothId], [drawId], [targetDateKey]), if any.
     */
    fun findActiveAssignmentForDraw(
        boothId: String,
        drawId: String,
        targetDateKey: String,
        assignments: List<RotatorBoothAssignmentEntity>,
        drawsById: Map<String, DrawEntity>,
        boothPermittedDrawIds: List<String>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): RotatorBoothAssignmentEntity? {
        return assignments.firstOrNull { a ->
            a.boothId == boothId &&
                matchesDrawAndDate(a, drawId, targetDateKey, boothPermittedDrawIds) &&
                !isAssignmentExpired(a, drawsById, boothPermittedDrawIds, serverNowMillis, timeZone) &&
                !isDrawInstanceFinished(drawsById[drawId], targetDateKey, serverNowMillis, timeZone)
        }
    }

    /**
     * Resolves the active booth for a Seller or Rotator on the POS screen.
     * - For [UserRole.SELLER]: returns their permanently assigned booth ([BoothEntity.assignedSellerId]).
     * - For [UserRole.ROTATOR]: returns ONLY the booth where they currently have an active,
     *   non-expired manual assignment from the Administrator (preferring an assignment active today).
     */
    fun resolveActiveBoothForUser(
        user: UserEntity,
        tenantBooths: List<BoothEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        drawsById: Map<String, DrawEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<BoothEntity?, RotatorBoothAssignmentEntity?> {
        if (user.roleEnum == UserRole.SELLER) {
            val booth = tenantBooths.firstOrNull { it.assignedSellerId == user.id && !it.isSuspended }
                ?: tenantBooths.firstOrNull { it.assignedSellerId == user.id }
            return booth to null
        }
        if (user.roleEnum == UserRole.ROTATOR) {
            val boothsById = tenantBooths.associateBy { it.id }
            val todayKey = dayKeyOf(serverNowMillis, timeZone)
            val liveAssignments = assignments.filter { a ->
                a.rotatorId == user.id &&
                    isAssignmentLive(a, drawsById, boothsById, serverNowMillis, timeZone) &&
                    boothsById[a.boothId] != null
            }
            val activeToday = liveAssignments.firstOrNull { a ->
                todayKey >= a.startDateKey && todayKey <= a.endDateKey && boothsById[a.boothId]?.isSuspended == false
            } ?: liveAssignments.firstOrNull { a ->
                todayKey >= a.startDateKey && todayKey <= a.endDateKey
            } ?: liveAssignments.firstOrNull { a ->
                boothsById[a.boothId]?.isSuspended == false
            } ?: liveAssignments.firstOrNull()

            val booth = activeToday?.let { boothsById[it.boothId] }
            return booth to activeToday
        }
        return null to null
    }

    /**
     * Returns ALL booths that a Rotator currently has live (non-expired) assignments for.
     */
    fun resolveLiveBoothsForRotator(
        rotatorId: String,
        tenantBooths: List<BoothEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        drawsById: Map<String, DrawEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<BoothEntity> {
        val boothsById = tenantBooths.associateBy { it.id }
        val liveBoothIds = assignments
            .filter { a ->
                a.rotatorId == rotatorId &&
                    isAssignmentLive(a, drawsById, boothsById, serverNowMillis, timeZone)
            }
            .map { it.boothId }
            .toSet()
        return tenantBooths.filter { it.id in liveBoothIds }
    }

    /**
     * Returns true when [draw] cannot be selected for an assignment spanning
     * [startDateKey]..[endDateKey] — specifically when the admin selected today's date only
     * ([startDateKey] == today && [endDateKey] == today) and [draw] has already finished today.
     */
    fun isDrawBlockedForAssignmentDates(
        draw: DrawEntity,
        startDateKey: String,
        endDateKey: String,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        if (startDateKey != todayKey || endDateKey != todayKey) return false
        return isDrawInstanceFinished(draw, todayKey, serverNowMillis, timeZone)
    }

    /**
     * Returns only the draws eligible for selection on [startDateKey]..[endDateKey].
     * When the selected date is today only, finished draws are excluded.
     */
    fun filterSelectableDrawsForDates(
        boothDraws: List<DrawEntity>,
        startDateKey: String,
        endDateKey: String,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<DrawEntity> {
        return boothDraws.filterNot {
            isDrawBlockedForAssignmentDates(it, startDateKey, endDateKey, serverNowMillis, timeZone)
        }
    }

    /**
     * Checks whether assigning [rotatorId] to [targetBooth] for [coveredDraws] on [dateKeys]
     * conflicts with ANY live active assignment:
     * 1) Same rotator already assigned to ANOTHER booth on the same date(s) and draw(s)
     *    (strictly denied to prevent system inconsistency).
     * 2) Same booth already covered by an active rotator on the same date(s) and draw(s).
     */
    fun checkRotatorAssignmentConflicts(
        rotatorId: String,
        rotatorName: String,
        targetBooth: BoothEntity,
        coveredDraws: List<DrawEntity>,
        dateKeys: List<String>,
        existingAssignments: List<RotatorBoothAssignmentEntity>,
        drawsById: Map<String, DrawEntity>,
        boothsById: Map<String, BoothEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): RotatorAssignmentConflict? {
        for (existing in existingAssignments) {
            if (!isAssignmentLive(existing, drawsById, boothsById, serverNowMillis, timeZone)) {
                continue
            }
            val existingPermitted = boothsById[existing.boothId]?.permittedDrawIds.orEmpty()
            for (dKey in dateKeys) {
                for (draw in coveredDraws) {
                    val sameSlot = matchesDrawAndDate(
                        assignment = existing,
                        drawId = draw.id,
                        dateKey = dKey,
                        boothPermittedDrawIds = existingPermitted
                    )
                    if (!sameSlot) continue
                    val dateDisp = displayDateKey(dKey)
                    if (existing.rotatorId == rotatorId && existing.boothId != targetBooth.id) {
                        return RotatorAssignmentConflict(
                            existingAssignment = existing,
                            conflictingDraw = draw,
                            conflictingDateKey = dKey,
                            isSameBooth = false,
                            message = "Asignación denegada por inconsistencia: El rotador $rotatorName ya tiene asignado el puesto '${existing.boothName}' para el sorteo '${draw.name}' en la fecha $dateDisp."
                        )
                    }
                    if (existing.boothId == targetBooth.id) {
                        return RotatorAssignmentConflict(
                            existingAssignment = existing,
                            conflictingDraw = draw,
                            conflictingDateKey = dKey,
                            isSameBooth = true,
                            message = "Asignación denegada: Ya existe una asignación activa del rotador ${existing.rotatorName} en '${targetBooth.name}' para el sorteo '${draw.name}' en la fecha $dateDisp."
                        )
                    }
                }
            }
        }
        return null
    }

    /**
     * Evaluates whether a titular [UserRole.SELLER] attempting to operate right now ([serverNowMillis])
     * must be locked out of selling and deleting tickets because a Rotator assigned by the same
     * Administrator is covering their booth on today's date for the currently active draw window.
     *
     * Automatically releases once the covered draw's cutoff / assignment finishes.
     */
    fun findBlockingRotatorAssignmentForSellerNow(
        seller: UserEntity,
        booth: BoothEntity?,
        assignments: List<RotatorBoothAssignmentEntity>,
        draws: List<DrawEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ActiveRotatorSellerLock? {
        if (seller.roleEnum != UserRole.SELLER || booth == null) return null
        if (booth.assignedSellerId != seller.id) return null

        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        val expectedAdminId = booth.adminId.ifBlank { seller.administratorId }
        val drawsById = draws.associateBy { it.id }
        val boothDraws = RestrictedNumberValidator.sortDrawsByCutoffAscending(
            if (booth.permittedDrawIds.isNotEmpty()) {
                draws.filter { it.id in booth.permittedDrawIds }
            } else {
                draws
            }
        )
        if (boothDraws.isEmpty()) return null

        // Determine the currently active draw being sold right now based on authoritative clock
        val currentActiveDraw = RestrictedNumberValidator.selectNearestClosingActiveDraw(
            draws = boothDraws,
            nowMillis = serverNowMillis,
            timeZone = timeZone
        ) ?: return null

        if (isDrawInstanceFinished(currentActiveDraw, todayKey, serverNowMillis, timeZone)) {
            return null
        }

        val matchingAssignment = assignments.firstOrNull { a ->
            a.isActiveStatus &&
                a.boothId == booth.id &&
                a.rotatorId != seller.id &&
                (expectedAdminId.isBlank() || a.adminId.isBlank() || a.adminId == expectedAdminId) &&
                matchesDrawAndDate(a, currentActiveDraw.id, todayKey, booth.permittedDrawIds) &&
                !isAssignmentExpired(a, drawsById, booth.permittedDrawIds, serverNowMillis, timeZone)
        } ?: return null

        val dateDisp = displayDateKey(todayKey)
        return ActiveRotatorSellerLock(
            assignment = matchingAssignment,
            activeDraw = currentActiveDraw,
            dateKey = todayKey,
            message = "Acceso denegado a vender y eliminar tickets: El rotador ${matchingAssignment.rotatorName} tiene asignado tu puesto '${booth.name}' para el sorteo activo '${currentActiveDraw.name}' (cierre ${currentActiveDraw.cutoffTime}) el $dateDisp. Podrás volver a operar cuando finalice la asignación del rotador."
        )
    }

    /**
     * Checks whether a titular [UserRole.SELLER] is denied from selling or deleting tickets
     * for a specific ([boothId], [drawId], [targetDateKey]) because an active, non-expired
     * [RotatorBoothAssignmentEntity] already covers that draw on that date (even when that draw
     * is not the currently nearest-closing draw).
     */
    fun findSellerDrawDenialByRotator(
        seller: UserEntity,
        boothId: String,
        boothName: String,
        boothPermittedDrawIds: List<String>,
        drawId: String,
        drawName: String,
        targetDateKey: String,
        assignments: List<RotatorBoothAssignmentEntity>,
        drawsById: Map<String, DrawEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ActiveRotatorSellerLock? {
        if (seller.roleEnum != UserRole.SELLER) return null
        if (boothId.isBlank() || drawId.isBlank() || targetDateKey.isBlank()) return null

        val matching = assignments.firstOrNull { a ->
            a.isActiveStatus &&
                a.boothId == boothId &&
                a.rotatorId != seller.id &&
                matchesDrawAndDate(a, drawId, targetDateKey, boothPermittedDrawIds) &&
                !isAssignmentExpired(a, drawsById, boothPermittedDrawIds, serverNowMillis, timeZone)
        } ?: return null

        val targetDraw = drawsById[drawId] ?: DrawEntity(
            id = drawId,
            tenantId = seller.tenantId,
            name = drawName.ifBlank { "Sorteo" },
            colorHex = 0xFF0F6B7AL,
            cutoffTime = ""
        )
        val resolvedDrawName = drawName.ifBlank { targetDraw.name }
        val resolvedBoothName = boothName.ifBlank { matching.boothName.ifBlank { "Puesto" } }
        val dateDisp = displayDateKey(targetDateKey)
        return ActiveRotatorSellerLock(
            assignment = matching,
            activeDraw = targetDraw,
            dateKey = targetDateKey,
            message = "Acceso denegado: El sorteo '$resolvedDrawName' ($dateDisp) ya fue asignado al rotador ${matching.rotatorName} en '$resolvedBoothName'. El vendedor no puede vender ni eliminar tickets en este sorteo hasta que finalice la asignación."
        )
    }

    /**
     * Returns true when the booth's titular Seller currently has an active session in the system,
     * which strictly prevents any Rotator from entering or selling in that same booth.
     */
    fun isBoothBlockedByActiveSeller(
        booth: BoothEntity,
        activeSellerBoothSessions: Map<String, String>
    ): Boolean {
        val activeSellerId = activeSellerBoothSessions[booth.id]?.trim().orEmpty()
        if (activeSellerId.isEmpty()) return false
        return booth.assignedSellerId != null && booth.assignedSellerId == activeSellerId
    }

    /**
     * Central General Rule Enforcement for EVERY ticket sale (manual POS, draft, finalize, multi-draw):
     * - [UserRole.SELLER]: MUST be the permanent assigned seller of the booth, AND no active Rotator
     *   assignment may be covering that (booth, draw, date).
     * - [UserRole.ROTATOR]: MUST have an active, non-expired manual [RotatorBoothAssignmentEntity]
     *   assigned by the Administrator covering that exact (booth, draw, date), AND the booth's titular
     *   Seller MUST NOT be active in the system on that booth.
     */
    fun authorizeUserSale(
        user: UserEntity,
        preferredBooth: BoothEntity?,
        draw: DrawEntity,
        targetDateKey: String,
        tenantBooths: List<BoothEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        drawsById: Map<String, DrawEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault(),
        activeSellerBoothSessions: Map<String, String> = emptyMap()
    ): SaleAuthorizationResult {
        if (!user.roleEnum.isStandardSeller) {
            return SaleAuthorizationResult(
                authorized = false,
                denialReason = "Acceso denegado: Solo los Vendedores o Rotadores asignados pueden crear ventas."
            )
        }

        val boothsById = tenantBooths.associateBy { it.id }

        if (user.roleEnum == UserRole.ROTATOR) {
            val matchingAssignment = assignments.firstOrNull { a ->
                a.rotatorId == user.id &&
                    (preferredBooth == null || a.boothId == preferredBooth.id) &&
                    matchesDrawAndDate(a, draw.id, targetDateKey, boothsById[a.boothId]?.permittedDrawIds.orEmpty()) &&
                    !isAssignmentExpired(a, drawsById, boothsById[a.boothId]?.permittedDrawIds.orEmpty(), serverNowMillis, timeZone)
            } ?: assignments.firstOrNull { a ->
                a.rotatorId == user.id &&
                    matchesDrawAndDate(a, draw.id, targetDateKey, boothsById[a.boothId]?.permittedDrawIds.orEmpty()) &&
                    !isAssignmentExpired(a, drawsById, boothsById[a.boothId]?.permittedDrawIds.orEmpty(), serverNowMillis, timeZone)
            }

            if (matchingAssignment == null) {
                val dateDisp = displayDateKey(targetDateKey)
                return SaleAuthorizationResult(
                    authorized = false,
                    denialReason = "Regla General (Rotador sin asignación vigente): Como Rotador/Suplente solo puedes vender en el puesto, sorteo y fecha asignados manualmente por tu Administrador. No tienes asignación activa para '${draw.name}' el $dateDisp."
                )
            }
            val coveredBooth = boothsById[matchingAssignment.boothId]
                ?: return SaleAuthorizationResult(
                    authorized = false,
                    denialReason = "El puesto asignado temporalmente ya no existe en el sistema."
                )
            if (isBoothBlockedByActiveSeller(coveredBooth, activeSellerBoothSessions)) {
                return SaleAuthorizationResult(
                    authorized = false,
                    booth = coveredBooth,
                    activeRotatorAssignment = matchingAssignment,
                    denialReason = "Regla de Exclusión: El vendedor titular del puesto '${coveredBooth.name}' se encuentra activo en el sistema. El usuario rotador no puede entrar a vender en el mismo puesto mientras el vendedor esté activo."
                )
            }
            if (coveredBooth.isSuspended) {
                return SaleAuthorizationResult(
                    authorized = false,
                    denialReason = "El puesto '${coveredBooth.name}' se encuentra suspendido."
                )
            }
            if (coveredBooth.permittedDrawIds.isNotEmpty() && draw.id !in coveredBooth.permittedDrawIds) {
                return SaleAuthorizationResult(
                    authorized = false,
                    denialReason = "El puesto '${coveredBooth.name}' no está autorizado para vender en '${draw.name}'."
                )
            }
            return SaleAuthorizationResult(
                authorized = true,
                booth = coveredBooth,
                activeRotatorAssignment = matchingAssignment
            )
        }

        // UserRole.SELLER (Titular Seller)
        val assignedBooth = tenantBooths.firstOrNull {
            preferredBooth != null && it.id == preferredBooth.id && it.assignedSellerId == user.id
        } ?: tenantBooths.firstOrNull { it.assignedSellerId == user.id && !it.isSuspended }
            ?: tenantBooths.firstOrNull { it.assignedSellerId == user.id }

        if (assignedBooth == null) {
            return SaleAuthorizationResult(
                authorized = false,
                denialReason = "Regla General: Solo el vendedor asignado a un puesto puede crear ventas. No tienes un puesto asignado; contacta a tu Administrador."
            )
        }
        if (assignedBooth.isSuspended) {
            return SaleAuthorizationResult(
                authorized = false,
                denialReason = "El puesto '${assignedBooth.name}' se encuentra suspendido."
            )
        }
        if (assignedBooth.permittedDrawIds.isNotEmpty() && draw.id !in assignedBooth.permittedDrawIds) {
            return SaleAuthorizationResult(
                authorized = false,
                denialReason = "El puesto '${assignedBooth.name}' no está autorizado para vender en '${draw.name}'."
            )
        }

        // Check if a Rotator from the same Administrator is covering the CURRENT active draw right now
        val currentHourLock = findBlockingRotatorAssignmentForSellerNow(
            seller = user,
            booth = assignedBooth,
            assignments = assignments,
            draws = drawsById.values.toList(),
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        if (currentHourLock != null) {
            return SaleAuthorizationResult(
                authorized = false,
                booth = assignedBooth,
                activeRotatorAssignment = currentHourLock.assignment,
                denialReason = currentHourLock.message
            )
        }

        // Check if an Administrator has manually assigned a Rotator to cover THIS booth + draw + date
        val drawRotatorDenial = findSellerDrawDenialByRotator(
            seller = user,
            boothId = assignedBooth.id,
            boothName = assignedBooth.name,
            boothPermittedDrawIds = assignedBooth.permittedDrawIds,
            drawId = draw.id,
            drawName = draw.name,
            targetDateKey = targetDateKey,
            assignments = assignments,
            drawsById = drawsById,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        if (drawRotatorDenial != null) {
            return SaleAuthorizationResult(
                authorized = false,
                booth = assignedBooth,
                activeRotatorAssignment = drawRotatorDenial.assignment,
                denialReason = drawRotatorDenial.message
            )
        }

        return SaleAuthorizationResult(
            authorized = true,
            booth = assignedBooth
        )
    }

    /**
     * Calculates the wage deduction value for one missed draw shift of the titular Seller.
     * - For FIXED-salary sellers: uses shift1/shift2/shift3 wage by draw order (fallback dailyWage / drawCount).
     * - For PERCENTAGE sellers: 0.0 deduction (they only earn commission on their own sales, never on rotator sales),
     *   while the shift record is still persisted in DB for full HR attendance/shift tracking.
     */
    fun computeSellerShiftWageDeduction(
        seller: UserEntity?,
        drawOrderIndex: Int,
        boothDrawCount: Int
    ): Double {
        if (seller == null || seller.compEnum != CompensationType.FIXED) return 0.0
        val bySlot = when (drawOrderIndex) {
            0 -> seller.shift1Wage
            1 -> seller.shift2Wage
            2 -> seller.shift3Wage
            else -> 0.0
        }
        if (bySlot > 0.0) return bySlot
        val safeCount = boothDrawCount.coerceAtLeast(1)
        if (seller.dailyWage > 0.0) return seller.dailyWage / safeCount
        return 0.0
    }

    /**
     * Suggests the default per-draw pay rate for a Rotator covering a draw.
     */
    fun suggestDefaultRotatorRatePerDraw(
        rotator: UserEntity?,
        titularSeller: UserEntity?,
        drawOrderIndex: Int,
        boothDrawCount: Int
    ): Double {
        val rotSlot = when (drawOrderIndex) {
            0 -> rotator?.shift1Wage ?: 0.0
            1 -> rotator?.shift2Wage ?: 0.0
            2 -> rotator?.shift3Wage ?: 0.0
            else -> 0.0
        }
        if (rotSlot > 0.0) return rotSlot
        val safeCount = boothDrawCount.coerceAtLeast(1)
        if (rotator != null && rotator.dailyWage > 0.0) return rotator.dailyWage / safeCount
        val sellerSlot = computeSellerShiftWageDeduction(titularSeller, drawOrderIndex, safeCount)
        if (sellerSlot > 0.0) return sellerSlot
        return 10.0
    }

    /**
     * Calculates what the Rotator earns for a single covered draw shift:
     * Rotators earn strictly by DRAWS SOLD ([rotatorSalesTotal] > 0.0).
     * - If the rotator did NOT sell in that draw, earnings = 0.0.
     * - If [rotatorRatePerDraw] > 0.0, earns that configured rate per draw sold.
     * - Otherwise if rotator is PERCENTAGE-based, earns [rotatorSalesTotal] * (commissionPct / 100.0).
     * - Otherwise falls back to rotator's shift/daily rate.
     */
    fun computeRotatorEarningForDraw(
        rotator: UserEntity?,
        rotatorRatePerDraw: Double,
        rotatorSalesTotal: Double,
        drawOrderIndex: Int = 0,
        boothDrawCount: Int = 3
    ): Double {
        if (rotatorSalesTotal <= 0.0) return 0.0
        if (rotatorRatePerDraw > 0.0) return rotatorRatePerDraw
        if (rotator != null && rotator.compEnum == CompensationType.PERCENTAGE && rotator.commissionPct > 0.0) {
            return rotatorSalesTotal * (rotator.commissionPct / 100.0)
        }
        return suggestDefaultRotatorRatePerDraw(rotator, null, drawOrderIndex, boothDrawCount)
    }

    /**
     * Evaluates all active rotator assignments & non-worked shift rows against current live tickets
     * and authoritative [serverNowMillis]:
     * 1) Marks expired ACTIVE assignments as COMPLETED (automatic reversion to titular Seller).
     * 2) Updates every non-cancelled [SellerNonWorkedShiftEntity] with live rotator sales totals,
     *    ticket counts, sold-draw flag, earned amount, and status (PROGRAMADO / CUBIERTO / EXPIRADO_SIN_VENTA).
     */
    fun evaluateLifecycleAndSales(
        assignments: List<RotatorBoothAssignmentEntity>,
        existingShifts: List<SellerNonWorkedShiftEntity>,
        booths: List<BoothEntity>,
        draws: List<DrawEntity>,
        users: List<UserEntity>,
        tickets: List<TicketSaleEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): RotatorSyncEvaluation {
        val boothsById = booths.associateBy { it.id }
        val drawsById = draws.associateBy { it.id }
        val usersById = users.associateBy { it.id }

        val expiredToComplete = mutableListOf<RotatorBoothAssignmentEntity>()
        assignments.forEach { a ->
            if (a.isActiveStatus) {
                val boothPermitted = boothsById[a.boothId]?.permittedDrawIds.orEmpty()
                if (isAssignmentExpired(a, drawsById, boothPermitted, serverNowMillis, timeZone)) {
                    expiredToComplete.add(
                        a.copy(
                            status = RotatorBoothAssignmentEntity.STATUS_COMPLETED,
                            completedAt = serverNowMillis
                        )
                    )
                }
            }
        }

        // Index valid non-voided, non-draft tickets by (rotatorId, boothId, drawId, dayKey)
        val validTickets = tickets.filter { !it.isVoided && !it.isPosDraft && !it.isLoyaltyFreeTicket }
        val ticketsBySlot = validTickets.groupBy { t ->
            "${t.sellerId}|${t.boothId}|${t.drawId}|${dayKeyOf(t.createdAt, timeZone)}"
        }

        val updatedShifts = mutableListOf<SellerNonWorkedShiftEntity>()
        existingShifts.forEach { shift ->
            if (shift.isCancelled) return@forEach
            val slotKey = "${shift.rotatorId}|${shift.boothId}|${shift.drawId}|${shift.shiftDateKey}"
            val slotTickets = ticketsBySlot[slotKey].orEmpty()
            val salesTotal = slotTickets.sumOf { it.amount }
            val ticketCount = slotTickets.map { it.ticketFolioUuid }.distinct().size
            val soldInDraw = salesTotal > 0.0
            val rotatorUser = usersById[shift.rotatorId]
            val earned = computeRotatorEarningForDraw(
                rotator = rotatorUser,
                rotatorRatePerDraw = shift.rotatorRatePerDraw,
                rotatorSalesTotal = salesTotal
            )
            val finished = isDrawInstanceFinished(
                draw = drawsById[shift.drawId],
                shiftDateKey = shift.shiftDateKey,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
            val newStatus = when {
                soldInDraw -> SellerNonWorkedShiftEntity.STATUS_COVERED
                finished -> SellerNonWorkedShiftEntity.STATUS_EXPIRED_NO_SALES
                else -> SellerNonWorkedShiftEntity.STATUS_SCHEDULED
            }

            val changed = kotlin.math.abs(shift.rotatorSalesTotal - salesTotal) > 0.005 ||
                shift.rotatorTicketCount != ticketCount ||
                shift.rotatorSoldInDraw != soldInDraw ||
                kotlin.math.abs(shift.rotatorEarnedAmount - earned) > 0.005 ||
                shift.status != newStatus

            if (changed) {
                updatedShifts.add(
                    shift.copy(
                        rotatorSalesTotal = salesTotal,
                        rotatorTicketCount = ticketCount,
                        rotatorSoldInDraw = soldInDraw,
                        rotatorEarnedAmount = earned,
                        status = newStatus,
                        updatedAt = serverNowMillis
                    )
                )
            }
        }

        return RotatorSyncEvaluation(
            expiredAssignmentsToComplete = expiredToComplete,
            updatedShifts = updatedShifts
        )
    }

    /**
     * Computes live HR/RRHH summary of draws sold & earnings generated by a Rotator.
     * Combines synced [SellerNonWorkedShiftEntity] rows with live valid tickets for zero-lag reporting.
     */
    fun buildRotatorSummary(
        rotator: UserEntity,
        assignments: List<RotatorBoothAssignmentEntity>,
        shifts: List<SellerNonWorkedShiftEntity>,
        tickets: List<TicketSaleEntity>,
        drawsById: Map<String, DrawEntity>,
        boothsById: Map<String, BoothEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): RotatorSoldDrawsSummary {
        val rotAssignments = assignments.filter { it.rotatorId == rotator.id }
        val activeAssignments = rotAssignments.filter {
            isAssignmentLive(it, drawsById, boothsById, serverNowMillis, timeZone)
        }
        val completedAssignments = rotAssignments.filter {
            it.isCompletedStatus || (it.isActiveStatus && it !in activeAssignments)
        }

        val rotShifts = shifts.filter { it.rotatorId == rotator.id && !it.isCancelled }
        val validRotTickets = tickets.filter {
            it.sellerId == rotator.id && !it.isVoided && !it.isPosDraft && !it.isLoyaltyFreeTicket
        }
        val ticketsBySlot = validRotTickets.groupBy { t ->
            "${t.boothId}|${t.drawId}|${dayKeyOf(t.createdAt, timeZone)}"
        }

        var drawsSold = 0
        var totalSales = 0.0
        var totalTickets = 0
        var totalEarned = 0.0
        val accountedSlots = mutableSetOf<String>()

        rotShifts.forEach { shift ->
            val slotKey = "${shift.boothId}|${shift.drawId}|${shift.shiftDateKey}"
            accountedSlots.add(slotKey)
            val slotTickets = ticketsBySlot[slotKey].orEmpty()
            val liveSales = slotTickets.sumOf { it.amount }.coerceAtLeast(shift.rotatorSalesTotal)
            val liveTicketCount = slotTickets.map { it.ticketFolioUuid }.distinct().size.coerceAtLeast(shift.rotatorTicketCount)
            if (liveSales > 0.0) {
                drawsSold++
                totalSales += liveSales
                totalTickets += liveTicketCount
                totalEarned += computeRotatorEarningForDraw(
                    rotator = rotator,
                    rotatorRatePerDraw = shift.rotatorRatePerDraw,
                    rotatorSalesTotal = liveSales
                )
            }
        }

        // Also account for any historical draws sold by this rotator outside newer assignment rows
        ticketsBySlot.forEach { (slotKey, slotTickets) ->
            if (slotKey !in accountedSlots) {
                val salesAmt = slotTickets.sumOf { it.amount }
                if (salesAmt > 0.0) {
                    drawsSold++
                    totalSales += salesAmt
                    totalTickets += slotTickets.map { it.ticketFolioUuid }.distinct().size
                    totalEarned += computeRotatorEarningForDraw(
                        rotator = rotator,
                        rotatorRatePerDraw = 0.0,
                        rotatorSalesTotal = salesAmt
                    )
                }
            }
        }

        val boothNames = (rotShifts.map { it.boothName } + rotAssignments.map { it.boothName })
            .filter { it.isNotBlank() }
            .distinct()

        return RotatorSoldDrawsSummary(
            rotatorId = rotator.id,
            rotatorName = rotator.fullName,
            drawsSoldCount = drawsSold,
            assignedShiftsCount = rotShifts.size,
            totalSalesAmount = totalSales,
            totalTicketCount = totalTickets,
            totalEarnedByDrawsSold = totalEarned,
            boothsCoveredNames = boothNames,
            activeAssignments = activeAssignments,
            completedAssignments = completedAssignments
        )
    }

    /**
     * Computes live HR/RRHH summary of non-worked shifts stored in DB for a titular Seller.
     */
    fun buildSellerNonWorkedSummary(
        seller: UserEntity,
        shifts: List<SellerNonWorkedShiftEntity>
    ): SellerNonWorkedSummary {
        val sellerShifts = shifts.filter { it.sellerId == seller.id && !it.isCancelled }
        return SellerNonWorkedSummary(
            sellerId = seller.id,
            sellerName = seller.fullName,
            nonWorkedShiftsCount = sellerShifts.size,
            coveredWithSalesCount = sellerShifts.count { it.rotatorSoldInDraw },
            totalWageDeduction = sellerShifts.sumOf { it.sellerShiftWageDeduction },
            shifts = sellerShifts.sortedByDescending { it.shiftDateMillis }
        )
    }
}
