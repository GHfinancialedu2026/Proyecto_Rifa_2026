package com.example.data.repository

import com.example.data.local.DailyDrawRegistryEntity
import com.example.data.local.DrawEntity
import com.example.data.local.FinishedDrawRecordEntity
import com.example.data.local.TicketSaleEntity
import com.example.data.local.UserEntity
import com.example.security.SecurityConstants
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure, deterministic builder for the automatic daily draws registry (`daily_draw_registry`).
 *
 * Every calendar day, the system automatically creates one database record for each draw declared
 * by Owner or Management, assigning:
 *  - the current day's date (`drawDateKey` = yyyy-MM-dd, `drawDateMillis` = start of day)
 *  - a unique, deterministic daily identifier (`SRT-YYYYMMDD-XXXX`) per draw & date
 *  - live status (`ACTIVO`, `CERRADO`, `DECLARADO`) and official winning number when declared.
 */
object DailyDrawRegistryBuilder {

    const val STATUS_ACTIVE = "ACTIVO"
    const val STATUS_CLOSED = "CERRADO"
    const val STATUS_DECLARED = "DECLARADO"

    fun dayKeyOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun displayDateOf(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        val fmt = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun startOfDayMillis(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Long {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun entryIdFor(drawId: String, drawDateKey: String): String = "${drawId}_$drawDateKey"

    /**
     * Generates a readable, deterministic, unique daily identifier for a draw on a specific date.
     * Example: "SRT-20261126-4F9A"
     */
    fun generateDailyIdentifier(drawId: String, drawDateKey: String): String {
        val compactDate = drawDateKey.replace("-", "")
        val code4 = SecurityConstants.sha256Hex("$drawId|$drawDateKey")
            .take(4)
            .uppercase(Locale.US)
        return "SRT-$compactDate-$code4"
    }

    /**
     * General rule: A draw on [drawDateKey] with [cutoffTime] has finished ONLY when:
     * - [drawDateKey] is before today's date (`drawDateKey < todayKey`), OR
     * - [drawDateKey] is today (`drawDateKey == todayKey`) AND [serverNowMillis] has reached or passed
     *   today's configured cutoff hour/minute (`serverNowMillis >= cutoffMillis`).
     * Future dates and today's draws prior to their cutoff time have NOT finished and cannot receive a winner.
     */
    fun isDrawFinishedForDate(
        drawDateKey: String,
        cutoffTime: String,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Boolean {
        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        if (drawDateKey > todayKey) return false
        if (drawDateKey < todayKey) return true

        val hm = RestrictedNumberValidator.parseCutoffHourMinute(cutoffTime) ?: return false
        val cutoffCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = serverNowMillis
            set(Calendar.HOUR_OF_DAY, hm.first)
            set(Calendar.MINUTE, hm.second)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return serverNowMillis >= cutoffCal.timeInMillis
    }

    /**
     * Evaluates the live status (`ACTIVO`, `CERRADO`, `DECLARADO`) of a daily registry entry
     * against the authoritative clock [serverNowMillis].
     */
    fun effectiveStatusOf(
        entry: DailyDrawRegistryEntity,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        if (!entry.winningNumber.isNullOrBlank()) return STATUS_DECLARED
        return if (isDrawFinishedForDate(entry.drawDateKey, entry.cutoffTime, serverNowMillis, timeZone)) {
            STATUS_CLOSED
        } else {
            STATUS_ACTIVE
        }
    }

    /**
     * Human-readable Spanish status badge label consistent across Gestión → Sorteos & Ganadores.
     */
    fun statusDisplayLabel(status: String): String = when (status) {
        STATUS_DECLARED -> "DECLARADO"
        STATUS_CLOSED -> "FINALIZADO"
        else -> "ACTIVO"
    }

    /**
     * General rule for Gestión → Sorteos:
     * If a draw is NOT declared (no winning number for the target date) and NOT finished
     * (has not reached cutoff time / not finalized), then its status is always [STATUS_ACTIVE].
     *
     * When [todayRegistryEntry] is supplied for [targetDateKey], its winning number is authoritative
     * for that date (preventing stale prior-day `draw.isClosed` / `draw.winningNumber` flags from
     * misclassifying today's active draw).
     */
    fun effectiveDrawStatus(
        draw: DrawEntity,
        serverNowMillis: Long,
        todayRegistryEntry: DailyDrawRegistryEntity? = null,
        targetDateKey: String = dayKeyOf(serverNowMillis, TimeZone.getDefault()),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val matchingEntry = todayRegistryEntry?.takeIf {
            it.drawId == draw.id && it.drawDateKey == targetDateKey
        }
        val effectiveWinner = if (matchingEntry != null) {
            matchingEntry.winningNumber?.trim()?.takeIf { it.isNotBlank() }
        } else {
            draw.winningNumber?.trim()?.takeIf { it.isNotBlank() }
        }
        if (!effectiveWinner.isNullOrBlank()) return STATUS_DECLARED

        val isFinishedByClock = isDrawFinishedForDate(targetDateKey, draw.cutoffTime, serverNowMillis, timeZone)
        val isFinalized = if (matchingEntry != null) {
            isFinishedByClock
        } else {
            draw.isClosed || isFinishedByClock
        }
        return if (isFinalized) STATUS_CLOSED else STATUS_ACTIVE
    }

    /**
     * General governance rule for Owner full draw edits & max risk/loss cap edits:
     * A draw can be modified by the Owner ONLY when it is currently ACTIVE (neither finished
     * nor declared) AND corresponds to the current date.
     */
    fun isDrawActiveOnCurrentDate(
        draw: DrawEntity,
        serverNowMillis: Long,
        targetDateKey: String = dayKeyOf(serverNowMillis, TimeZone.getDefault()),
        timeZone: TimeZone = TimeZone.getDefault(),
        todayRegistryEntry: DailyDrawRegistryEntity? = null
    ): Boolean {
        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        if (targetDateKey != todayKey) return false
        return effectiveDrawStatus(
            draw = draw,
            serverNowMillis = serverNowMillis,
            todayRegistryEntry = todayRegistryEntry,
            targetDateKey = targetDateKey,
            timeZone = timeZone
        ) == STATUS_ACTIVE
    }

    fun computeStatusForToday(
        draw: DrawEntity,
        winningNumber: String?,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        return when {
            !winningNumber.isNullOrBlank() -> STATUS_DECLARED
            isDrawFinishedForDate(todayKey, draw.cutoffTime, serverNowMillis, timeZone) -> STATUS_CLOSED
            else -> STATUS_ACTIVE
        }
    }

    /**
     * Normalizes a valid HH:mm (or H:mm) cutoff time string to strict 2-digit "HH:mm" format.
     * Returns null if [cutoffTime] is not a valid 24-hour clock time.
     */
    private val cutoffFormatRegex = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$")

    fun normalizeCutoffTime(cutoffTime: String): String? {
        val match = cutoffFormatRegex.matchEntire(cutoffTime.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        return "%02d:%02d".format(Locale.US, hour, minute)
    }

    /**
     * Normative uniqueness check: returns any existing draw (excluding [excludeDrawId]) that
     * already declares the same cutoff/finalization hour as [cutoffTime], or null if unique.
     */
    fun findDrawWithSameCutoffTime(
        cutoffTime: String,
        existingDraws: List<DrawEntity>,
        excludeDrawId: String? = null
    ): DrawEntity? {
        val target = normalizeCutoffTime(cutoffTime) ?: return null
        return existingDraws.firstOrNull { draw ->
            draw.id != excludeDrawId && normalizeCutoffTime(draw.cutoffTime) == target
        }
    }

    /**
     * Suggests a default cutoff time (HH:mm) that is still ahead of [serverNowMillis] today
     * and does not collide with any cutoff time already declared in [usedCutoffs].
     */
    fun defaultActiveCutoffTime(
        serverNowMillis: Long,
        usedCutoffs: Set<String> = emptySet(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        val normalizedUsed = usedCutoffs.mapNotNull { normalizeCutoffTime(it) }.toSet()
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = serverNowMillis }
        val currentHour = cal.get(Calendar.HOUR_OF_DAY)
        val currentMinute = cal.get(Calendar.MINUTE)
        val startHour = if (currentHour < 18) 18 else (currentHour + 1).coerceAtMost(23)

        for (h in startHour..23) {
            val candidate = "%02d:00".format(Locale.US, h)
            if (candidate !in normalizedUsed && (h > currentHour || (h == currentHour && 0 > currentMinute))) {
                return candidate
            }
            val halfCandidate = "%02d:30".format(Locale.US, h)
            if (halfCandidate !in normalizedUsed && (h > currentHour || (h == currentHour && 30 > currentMinute))) {
                return halfCandidate
            }
        }
        val fallback = if (currentMinute < 55) "23:55" else "23:59"
        return if (fallback !in normalizedUsed) fallback else "23:59"
    }

    /**
     * Builds the list of NEW or UPDATED daily registry records that must be persisted for [serverNowMillis]:
     * 1. Ensures every configured draw in [draws] for [tenantId] has a daily record for today with
     *    today's date and its unique daily identifier (initial state: ACTIVO unless already finalized/declared).
     * 2. Updates today's record metadata/status if the draw was edited or crossed cutoff time.
     * 3. Closes any prior-day records (`drawDateKey < todayKey`) that were still marked `ACTIVO`.
     */
    fun buildEntriesToUpsert(
        tenantId: String,
        draws: List<DrawEntity>,
        existingEntries: List<DailyDrawRegistryEntity>,
        serverNowMillis: Long,
        actor: UserEntity? = null,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<DailyDrawRegistryEntity> {
        val todayKey = dayKeyOf(serverNowMillis, timeZone)
        val todayStartMillis = startOfDayMillis(serverNowMillis, timeZone)
        val existingById = existingEntries.associateBy { it.id }
        val result = mutableListOf<DailyDrawRegistryEntity>()

        // 1. Reconcile any past-day records that were still ACTIVO -> transition to CERRADO (Finalizado)
        existingEntries
            .filter { it.tenantId == tenantId && it.drawDateKey < todayKey && it.status == STATUS_ACTIVE }
            .forEach { stale ->
                val newStatus = if (!stale.winningNumber.isNullOrBlank()) STATUS_DECLARED else STATUS_CLOSED
                result.add(
                    stale.copy(
                        status = newStatus,
                        updatedAt = serverNowMillis
                    )
                )
            }

        // 2. Ensure every draw configured for this tenant has today's daily registry row
        draws.filter { it.tenantId == tenantId }.forEach { draw ->
            val id = entryIdFor(draw.id, todayKey)
            val existing = existingById[id]
            val dailyId = existing?.dailyIdentifier?.takeIf { it.isNotBlank() }
                ?: generateDailyIdentifier(draw.id, todayKey)

            // Prevent carrying over a winning number that already belonged to a previous day's registry row
            val priorDaySameWinner = draw.winningNumber != null && existingEntries.any {
                it.drawId == draw.id &&
                    it.drawDateKey < todayKey &&
                    it.winningNumber == draw.winningNumber
            }
            val effectiveWinner = existing?.winningNumber
                ?: if (priorDaySameWinner) null else draw.winningNumber?.trim()?.takeIf { it.isNotBlank() }?.padStart(2, '0')

            val effectiveStatus = computeStatusForToday(draw, effectiveWinner, serverNowMillis, timeZone)
            val candidate = DailyDrawRegistryEntity(
                id = id,
                dailyIdentifier = dailyId,
                tenantId = tenantId,
                drawId = draw.id,
                drawName = draw.name,
                drawColorHex = draw.colorHex,
                cutoffTime = draw.cutoffTime,
                payoutMultiplier = draw.payoutMultiplier,
                maxTotalRiskCap = draw.maxTotalRiskCap,
                drawDateKey = todayKey,
                drawDateMillis = todayStartMillis,
                winningNumber = effectiveWinner,
                declaredByUserId = if (!effectiveWinner.isNullOrBlank()) {
                    existing?.declaredByUserId ?: actor?.takeIf { it.roleEnum.isExecutive }?.id
                } else {
                    null
                },
                declaredByName = if (!effectiveWinner.isNullOrBlank()) {
                    existing?.declaredByName ?: actor?.takeIf { it.roleEnum.isExecutive }?.fullName
                } else {
                    null
                },
                status = effectiveStatus,
                createdAt = existing?.createdAt ?: serverNowMillis,
                updatedAt = existing?.updatedAt ?: serverNowMillis
            )

            val hasMeaningfulChange = existing == null ||
                existing.drawName != candidate.drawName ||
                existing.drawColorHex != candidate.drawColorHex ||
                existing.cutoffTime != candidate.cutoffTime ||
                existing.payoutMultiplier != candidate.payoutMultiplier ||
                existing.maxTotalRiskCap != candidate.maxTotalRiskCap ||
                existing.winningNumber != candidate.winningNumber ||
                existing.status != candidate.status

            if (hasMeaningfulChange) {
                result.add(candidate.copy(updatedAt = serverNowMillis))
            }
        }

        return result
    }

    /**
     * Builds (or updates) the daily registry row for a specific date ([targetDateMillis])
     * when Owner or Management declares or modifies an official winning number for [draw].
     */
    fun buildDeclaredWinnerEntry(
        draw: DrawEntity,
        winningNumber: String,
        actor: UserEntity,
        existingEntry: DailyDrawRegistryEntity?,
        serverNowMillis: Long,
        targetDateMillis: Long = serverNowMillis,
        timeZone: TimeZone = TimeZone.getDefault()
    ): DailyDrawRegistryEntity {
        val targetDateKey = dayKeyOf(targetDateMillis, timeZone)
        val targetStartMillis = startOfDayMillis(targetDateMillis, timeZone)
        val cleanNum = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        val id = entryIdFor(draw.id, targetDateKey)
        val dailyId = existingEntry?.dailyIdentifier?.takeIf { it.isNotBlank() }
            ?: generateDailyIdentifier(draw.id, targetDateKey)

        return DailyDrawRegistryEntity(
            id = id,
            dailyIdentifier = dailyId,
            tenantId = draw.tenantId,
            drawId = draw.id,
            drawName = draw.name,
            drawColorHex = draw.colorHex,
            cutoffTime = draw.cutoffTime,
            payoutMultiplier = draw.payoutMultiplier,
            maxTotalRiskCap = draw.maxTotalRiskCap,
            drawDateKey = targetDateKey,
            drawDateMillis = targetStartMillis,
            winningNumber = cleanNum,
            declaredByUserId = actor.id,
            declaredByName = actor.fullName,
            status = STATUS_DECLARED,
            createdAt = existingEntry?.createdAt ?: serverNowMillis,
            updatedAt = serverNowMillis
        )
    }

    /**
     * Result of checking whether a draw can be safely deleted without violating sales integrity
     * across all internal and external Sellers and Rotators.
     */
    data class DrawDeletionCheckResult(
        val canDelete: Boolean,
        val internalTicketCount: Int,
        val externalTicketCount: Int,
        val internalFinishedRecordCount: Int,
        val externalFinishedRecordCount: Int
    ) {
        val totalSalesRecords: Int
            get() = internalTicketCount + externalTicketCount + internalFinishedRecordCount + externalFinishedRecordCount

        fun buildDenialSummaryEs(): String {
            val parts = mutableListOf<String>()
            val internalTotal = internalTicketCount + internalFinishedRecordCount
            val externalTotal = externalTicketCount + externalFinishedRecordCount
            if (internalTotal > 0) {
                parts.add("$internalTotal registro(s) de ventas de vendedores/rotadores internos")
            }
            if (externalTotal > 0) {
                parts.add("$externalTotal registro(s) de ventas de vendedores/rotadores externos")
            }
            return parts.joinToString(" y ")
        }
    }

    /**
     * General rule for draw deletion:
     * Inspects ALL sales records (both `ticket_sales` and `finished_draw_records`) across ALL
     * internal AND external Sellers and Rotators. If any sales record is assigned to [drawId],
     * deletion is strictly denied; otherwise deletion is permitted.
     */
    fun checkDrawDeletionEligibility(
        drawId: String,
        allTickets: List<TicketSaleEntity>,
        allFinishedRecords: List<FinishedDrawRecordEntity>,
        allUsers: List<UserEntity>
    ): DrawDeletionCheckResult {
        val usersById = allUsers.associateBy { it.id }

        var internalTickets = 0
        var externalTickets = 0
        allTickets
            .asSequence()
            .filter { it.drawId == drawId }
            .forEach { ticket ->
                val seller = usersById[ticket.sellerId]
                val isSellerOrRotator = seller == null || seller.roleEnum.isStandardSeller
                if (isSellerOrRotator) {
                    val isExternal = seller?.isExternalRental == true ||
                        ticket.tenantId != SecurityConstants.TENANT_INTERNAL
                    if (isExternal) externalTickets++ else internalTickets++
                }
            }

        var internalFinished = 0
        var externalFinished = 0
        allFinishedRecords
            .asSequence()
            .filter { it.drawId == drawId && it.sellerRoleEnum.isStandardSeller && (it.playCount > 0 || it.totalSold > 0.0) }
            .forEach { record ->
                val seller = usersById[record.sellerId]
                val isExternal = seller?.isExternalRental == true ||
                    record.tenantId != SecurityConstants.TENANT_INTERNAL
                if (isExternal) externalFinished++ else internalFinished++
            }

        val total = internalTickets + externalTickets + internalFinished + externalFinished
        return DrawDeletionCheckResult(
            canDelete = total == 0,
            internalTicketCount = internalTickets,
            externalTicketCount = externalTickets,
            internalFinishedRecordCount = internalFinished,
            externalFinishedRecordCount = externalFinished
        )
    }
}
