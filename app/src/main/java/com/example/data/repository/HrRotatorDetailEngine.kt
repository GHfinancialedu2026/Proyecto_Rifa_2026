package com.example.data.repository

import com.example.data.local.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class HrRotatorAssignmentBucket(val labelEs: String) {
    PENDING_TO_COVER("Pendiente por Cubrir"),
    COMPLETED("Finalizado"),
    CANCELLED("Cancelado")
}

data class HrRotatorListCardSummary(
    val rotator: UserEntity,
    val assignedAdminName: String,
    val compensationLabel: String,
    val rateSubtitle: String,
    val pendingAssignmentsCount: Int,
    val completedAssignmentsCount: Int,
    val totalDrawsSold: Int,
    val totalSalesAmount: Double,
    val totalGeneratedPay: Double,
    val activeLoansCount: Int,
    val totalActiveLoanBalance: Double,
    val overdueOrDueTodayLoanAmount: Double,
    val currentCoverageBoothLabel: String
)

data class HrRotatorAssignmentDetailRow(
    val assignment: RotatorBoothAssignmentEntity,
    val bucket: HrRotatorAssignmentBucket,
    val statusBadgeLabel: String,
    val boothDisplayName: String,
    val boothCode: String,
    val adminName: String,
    val titularSellerName: String,
    val vigenciaLabel: String,
    val drawsSummaryLabel: String,
    val scheduledShiftsCount: Int,
    val coveredWithSalesCount: Int,
    val salesInAssignment: Double,
    val earnedInAssignment: Double
)

data class HrRotatorSoldDrawRow(
    val rowKey: String,
    val dateKey: String,
    val displayDate: String,
    val boothId: String,
    val boothName: String,
    val boothCode: String,
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val cutoffTime: String,
    val winningNumber: String?,
    val titularSellerName: String,
    val ticketCount: Int,
    val totalSales: Double,
    val totalPrizesPaid: Double,
    val earnedAmount: Double,
    val earningBasisLabel: String,
    val holidayName: String? = null,
    val holidayExtraPay: Double = 0.0
)

data class HrRotatorLoanInstallmentRow(
    val loan: InternalLoanEntity,
    val installmentNumber: Int,
    val totalInstallments: Int,
    val dueDateKey: String,
    val dueDateLabel: String,
    val paidDateLabel: String?,
    val amount: Double,
    val capitalAmount: Double,
    val interestAmount: Double,
    val isPaid: Boolean,
    val isOverdue: Boolean,
    val isOverduePriorToRange: Boolean,
    val statusLabel: String
)

data class HrRotatorPayBreakdown(
    val isCommission: Boolean,
    val compensationSummaryLabel: String,
    val configuredRateDetail: String,
    val workedDaysCount: Int,
    val drawsSoldCount: Int,
    val totalTicketCount: Int,
    val totalSalesInRange: Double,
    val totalPrizesPaidInRange: Double,
    val grossPayFromDrawsSold: Double,
    val fixedPayrollGrossBase: Double,
    val manualSubstituteCredits: Double,
    val holidayBonusExtra: Double,
    val doubleDaysCount: Int,
    val totalGrossPayGenerated: Double,
    val commissionRetainedInPaidCollections: Double,
    val rotatorCollectionDiscountsTotal: Double,
    val paidCollectionsCount: Int,
    val pendingCollectionsCount: Int,
    val totalCashDeliveredToAdmin: Double,
    val pendingCashDeliveryToAdmin: Double,
    val logisticalExpensesFood: Double,
    val logisticalExpensesViaticos: Double,
    val logisticalExpensesTransport: Double,
    val totalLogisticalExpenses: Double,
    val totalLoanInstallmentsToDeduct: Double,
    val totalLoanInstallmentsAlreadyPaidInRange: Double,
    val estimatedNetPayAfterLoans: Double,
    // Commission-specific salary insights
    val salesGoalTarget: Double = 0.0,
    val goalBonusAmount: Double = 0.0,
    val goalAchieved: Boolean = false,
    val commissionPendingSettlement: Double = 0.0,
    val overdueLoanDueNowAmount: Double = 0.0,
    val commissionCoversDueLoan: Boolean = false,
    // Fixed-pay specific salary insights
    val fixedPeriodLabel: String = "",
    val configuredPeriodSalary: Double = 0.0,
    val configuredDailyWage: Double = 0.0,
    val configuredShift1Wage: Double = 0.0,
    val configuredShift2Wage: Double = 0.0,
    val configuredShift3Wage: Double = 0.0,
    val staffAbsencesCountInRange: Int = 0,
    val hrNonWorkedDeductions: Double = 0.0
)

data class HrRotatorFullDetailReport(
    val rotator: UserEntity,
    val startDateKey: String,
    val endDateKey: String,
    val dateRangeDisplayLabel: String,
    val assignedAdminName: String,
    val hireDateLabel: String,
    val tenureLabel: String,
    val pendingAssignments: List<HrRotatorAssignmentDetailRow>,
    val completedAssignments: List<HrRotatorAssignmentDetailRow>,
    val cancelledAssignments: List<HrRotatorAssignmentDetailRow>,
    val soldDraws: List<HrRotatorSoldDrawRow>,
    val payBreakdown: HrRotatorPayBreakdown,
    val activeLoans: List<InternalLoanEntity>,
    val totalActiveLoanBalance: Double,
    val loanInstallments: List<HrRotatorLoanInstallmentRow>,
    val pendingLoanInstallmentsCount: Int,
    val overdueLoanInstallmentsCount: Int,
    val paidLoanInstallmentsCount: Int,
    val collectionsInRange: List<RotatorCashCollectionEntity>,
    val payrollReceiptsInRange: List<PayrollReceiptEntity>,
    val adminPayrollVerificationsInRange: List<AdminPayrollVerificationEntity>,
    val attendanceLogsInRange: List<AttendanceLogEntity>,
    val evaluationsInRange: List<PerformanceEvalEntity>,
    val staffAbsencesInRange: List<HrStaffAbsenceEntity>,
    val benefitsAccrual: HrAguinaldoVacacionesAccrual
)

object HrRotatorDetailEngine {

    fun resolveAssignedAdminName(
        rotator: UserEntity,
        usersById: Map<String, UserEntity>,
        boothsById: Map<String, BoothEntity>,
        assignments: List<RotatorBoothAssignmentEntity>
    ): String {
        val direct = rotator.administratorId
            .takeIf { it.isNotBlank() }
            ?.let { usersById[it]?.fullName?.takeIf { n -> n.isNotBlank() } }
        if (direct != null) return direct

        val latestAssign = assignments
            .filter { it.rotatorId == rotator.id && !it.isCancelledStatus }
            .maxByOrNull { it.createdAt }
        val fromAssign = latestAssign?.adminName?.takeIf { it.isNotBlank() }
            ?: latestAssign?.adminId?.takeIf { it.isNotBlank() }?.let { usersById[it]?.fullName?.takeIf { n -> n.isNotBlank() } }
            ?: latestAssign?.boothId?.let { boothsById[it]?.adminId }?.let { usersById[it]?.fullName?.takeIf { n -> n.isNotBlank() } }
        if (fromAssign != null) return fromAssign

        val fromCreator = rotator.createdByUserId
            .takeIf { it.isNotBlank() }
            ?.let { id -> usersById[id]?.takeIf { it.roleEnum == UserRole.ADMINISTRATOR }?.fullName?.takeIf { it.isNotBlank() } }
        return fromCreator ?: "Sin administrador asignado"
    }

    fun formatCompensationHeader(rotator: UserEntity): Pair<String, String> {
        return if (rotator.compEnum == CompensationType.PERCENTAGE) {
            val label = "Comisión ${"%.1f".format(Locale.US, rotator.commissionPct)}%"
            val detail = buildString {
                append("Comisión sobre ventas: ${"%.1f".format(Locale.US, rotator.commissionPct)}%")
                if (rotator.salesGoalTarget > 0.0) {
                    append(" • Meta: ${formatNetCurrency("C$", rotator.salesGoalTarget)}")
                }
                if (rotator.goalBonusAmount > 0.0) {
                    append(" • Bono: ${formatNetCurrency("C$", rotator.goalBonusAmount)}")
                }
            }
            label to detail
        } else {
            val isBiweekly = rotator.isBiweeklyFixedSalary
            val baseSal = when {
                isBiweekly && rotator.biweeklyFixedSalary > 0.0 -> rotator.biweeklyFixedSalary
                rotator.monthlyFixedSalary > 0.0 -> rotator.monthlyFixedSalary
                else -> rotator.dailyWage * (if (isBiweekly) 15.0 else 30.0)
            }
            val periodTag = if (isBiweekly) "Quincenal" else "Mensual"
            val label = "Pago Fijo ($periodTag)"
            val detail = buildString {
                append("Base $periodTag: ${formatNetCurrency("C$", baseSal)}")
                append(" • Diario: ${formatNetCurrency("C$", rotator.dailyWage)}")
                append(" • Sorteos S1:${formatNetCurrency("C$", rotator.shift1Wage)} / S2:${formatNetCurrency("C$", rotator.shift2Wage)} / S3:${formatNetCurrency("C$", rotator.shift3Wage)}")
            }
            label to detail
        }
    }

    fun buildRotatorListSummary(
        rotator: UserEntity,
        users: List<UserEntity>,
        booths: List<BoothEntity>,
        draws: List<DrawEntity>,
        tickets: List<TicketSaleEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
        substituteShifts: List<SubstituteShiftEntity>,
        loans: List<InternalLoanEntity>,
        loanFundMovements: List<HrLoanFundMovementEntity>,
        payrollReceipts: List<PayrollReceiptEntity>,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): HrRotatorListCardSummary {
        val usersById = users.associateBy { it.id }
        val boothsById = booths.associateBy { it.id }
        val drawsById = draws.associateBy { it.id }
        val todayKey = HrManagementEngine.dateKeyOf(serverNowMillis, timeZone)

        val adminName = resolveAssignedAdminName(rotator, usersById, boothsById, assignments)
        val (compLabel, rateDetail) = formatCompensationHeader(rotator)

        val rotSummary = RotatorAssignmentEngine.buildRotatorSummary(
            rotator = rotator,
            assignments = assignments,
            shifts = nonWorkedShifts,
            tickets = tickets,
            drawsById = drawsById,
            boothsById = boothsById,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
        val legacyCredits = substituteShifts.filter { it.rotatorId == rotator.id }.sumOf { it.shiftWageAmount }
        val totalGenerated = HrManagementEngine.roundMoney(rotSummary.totalEarnedByDrawsSold + legacyCredits)

        val activeLoans = loans.filter {
            it.employeeId == rotator.id &&
                it.statusEnum == ApprovalStatus.APPROVED &&
                it.isActiveOutstanding
        }
        val activeBalance = HrManagementEngine.roundMoney(activeLoans.sumOf { it.remainingBalance })
        var dueOrOverdueAmount = 0.0
        activeLoans.forEach { loan ->
            HrLoanEngine.buildLoanInstallmentStatusRows(loan, loanFundMovements, payrollReceipts, timeZone)
                .filter { !it.isCancelledPaid }
                .forEach { inst ->
                    if (HrManagementEngine.dateKeyOf(inst.dueDateMillis, timeZone) <= todayKey) {
                        dueOrOverdueAmount += inst.amount
                    }
                }
        }

        val currentCoverageLabel = if (rotSummary.activeAssignments.isNotEmpty()) {
            rotSummary.activeAssignments.joinToString(" | ") { a ->
                "${a.boothName} (${RotatorAssignmentEngine.formatVigenciaRange(a.startDateKey, a.endDateKey)})"
            }
        } else {
            "Sin cobertura pendiente activa"
        }

        return HrRotatorListCardSummary(
            rotator = rotator,
            assignedAdminName = adminName,
            compensationLabel = compLabel,
            rateSubtitle = rateDetail,
            pendingAssignmentsCount = rotSummary.activeAssignments.size,
            completedAssignmentsCount = rotSummary.completedAssignments.size,
            totalDrawsSold = rotSummary.drawsSoldCount,
            totalSalesAmount = HrManagementEngine.roundMoney(rotSummary.totalSalesAmount),
            totalGeneratedPay = totalGenerated,
            activeLoansCount = activeLoans.size,
            totalActiveLoanBalance = activeBalance,
            overdueOrDueTodayLoanAmount = HrManagementEngine.roundMoney(dueOrOverdueAmount),
            currentCoverageBoothLabel = currentCoverageLabel
        )
    }

    fun buildRotatorFullDetail(
        rotator: UserEntity,
        startDateKey: String,
        endDateKey: String,
        users: List<UserEntity>,
        booths: List<BoothEntity>,
        draws: List<DrawEntity>,
        tickets: List<TicketSaleEntity>,
        finishedDrawRecords: List<FinishedDrawRecordEntity>,
        assignments: List<RotatorBoothAssignmentEntity>,
        nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
        substituteShifts: List<SubstituteShiftEntity>,
        rotatorCashCollections: List<RotatorCashCollectionEntity>,
        loans: List<InternalLoanEntity>,
        loanFundMovements: List<HrLoanFundMovementEntity>,
        payrollReceipts: List<PayrollReceiptEntity>,
        adminPayrollVerifications: List<AdminPayrollVerificationEntity>,
        holidays: List<HrHolidayEntity>,
        benefitOverrides: List<HrBenefitOverrideEntity>,
        benefitSettlements: List<HrBenefitSettlementEntity>,
        attendanceLogs: List<AttendanceLogEntity>,
        evaluations: List<PerformanceEvalEntity>,
        handovers: List<CashHandoverEntity>,
        collectionInvoices: List<CollectionInvoiceEntity>,
        staffAbsences: List<HrStaffAbsenceEntity>,
        serverNowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): HrRotatorFullDetailReport {
        val cleanStart = startDateKey.trim()
        val cleanEnd = endDateKey.trim()
        val hasRangeFilter = cleanStart.isNotBlank() && cleanEnd.isNotBlank() && cleanStart <= cleanEnd
        val todayKey = HrManagementEngine.dateKeyOf(serverNowMillis, timeZone)
        val effectiveStartKey = if (hasRangeFilter) cleanStart else "2000-01-01"
        val effectiveEndKey = if (hasRangeFilter) cleanEnd else "2099-12-31"
        val rangeDisplay = if (hasRangeFilter) {
            "${RotatorAssignmentEngine.displayDateKey(cleanStart)} al ${RotatorAssignmentEngine.displayDateKey(cleanEnd)}"
        } else {
            "Todo el historial"
        }

        val usersById = users.associateBy { it.id }
        val boothsById = booths.associateBy { it.id }
        val drawsById = draws.associateBy { it.id }
        val holidaysByDateKey = holidays
            .filter { it.tenantId == rotator.tenantId }
            .associateBy { it.dateKey }
        val finishedBySlot = finishedDrawRecords
            .filter { it.tenantId == rotator.tenantId }
            .associateBy { "${it.boothId}|${it.drawId}|${it.shiftDayKey}" }

        val assignedAdminName = resolveAssignedAdminName(rotator, usersById, boothsById, assignments)
        val (compLabel, rateDetail) = formatCompensationHeader(rotator)

        val hireMillis = rotator.effectiveStartDateMillis
        val hireDateLabel = HrManagementEngine.displayDateOf(hireMillis, timeZone)
        val elapsedDays = ((serverNowMillis - hireMillis).coerceAtLeast(0L) / 86_400_000L).toInt()
        val tenureMonths = elapsedDays / 30
        val tenureRemDays = elapsedDays % 30
        val tenureLabel = when {
            tenureMonths >= 12 -> {
                val yrs = tenureMonths / 12
                val remM = tenureMonths % 12
                "${yrs}a ${remM}m ($elapsedDays días)"
            }
            tenureMonths > 0 -> "${tenureMonths}m ${tenureRemDays}d ($elapsedDays días)"
            else -> "$elapsedDays día(s)"
        }

        // 1. Live valid tickets sold by this rotator + paid winning tickets
        val allRotTickets = tickets.filter {
            it.sellerId == rotator.id && !it.isVoided && !it.isPosDraft && !it.isLoyaltyFreeTicket
        }
        val ticketsInRange = allRotTickets.filter { t ->
            val dk = RotatorAssignmentEngine.dayKeyOf(t.createdAt, timeZone)
            dk in effectiveStartKey..effectiveEndKey
        }
        val allTicketsBySlot = allRotTickets.groupBy { t ->
            "${t.boothId}|${t.drawId}|${RotatorAssignmentEngine.dayKeyOf(t.createdAt, timeZone)}"
        }
        val rangeTicketsBySlot = ticketsInRange.groupBy { t ->
            "${t.boothId}|${t.drawId}|${RotatorAssignmentEngine.dayKeyOf(t.createdAt, timeZone)}"
        }

        // Paid winning prizes handled by this rotator per slot
        val paidPrizesBySlot = tickets
            .filter { t ->
                !t.isVoided && !t.isPosDraft &&
                    (t.isPrizePaid || t.prizePayoutStatusEnum == PrizePayoutStatus.PAID) &&
                    (t.prizePaidByUserId == rotator.id || (t.prizePaidByUserId.isBlank() && t.sellerId == rotator.id))
            }
            .groupBy { t ->
                "${t.boothId}|${t.drawId}|${RotatorAssignmentEngine.dayKeyOf(t.createdAt, timeZone)}"
            }

        // 2. Booth Assignments (Pending to cover vs Completed vs Cancelled), filtered by overlap with date range
        val rotAssignments = assignments
            .filter { it.rotatorId == rotator.id }
            .filter { a ->
                !hasRangeFilter || (a.endDateKey >= effectiveStartKey && a.startDateKey <= effectiveEndKey)
            }
            .sortedWith(compareByDescending<RotatorBoothAssignmentEntity> { it.startDateKey }.thenByDescending { it.createdAt })

        val shiftsByAssignmentId = nonWorkedShifts
            .filter { it.rotatorId == rotator.id && !it.isCancelled }
            .groupBy { it.assignmentId }

        val pendingAssignments = mutableListOf<HrRotatorAssignmentDetailRow>()
        val completedAssignments = mutableListOf<HrRotatorAssignmentDetailRow>()
        val cancelledAssignments = mutableListOf<HrRotatorAssignmentDetailRow>()

        rotAssignments.forEach { a ->
            val isLive = a.isActiveStatus && RotatorAssignmentEngine.isAssignmentLive(a, drawsById, boothsById, serverNowMillis, timeZone)
            val bucket = when {
                a.isCancelledStatus -> HrRotatorAssignmentBucket.CANCELLED
                isLive -> HrRotatorAssignmentBucket.PENDING_TO_COVER
                else -> HrRotatorAssignmentBucket.COMPLETED
            }
            val statusBadge = when (bucket) {
                HrRotatorAssignmentBucket.PENDING_TO_COVER -> if (a.startDateKey > todayKey) "PROGRAMADO" else "EN CURSO"
                HrRotatorAssignmentBucket.COMPLETED -> "FINALIZADO"
                HrRotatorAssignmentBucket.CANCELLED -> "CANCELADO"
            }

            val aShifts = shiftsByAssignmentId[a.id].orEmpty()
                .filter { sh -> !hasRangeFilter || sh.shiftDateKey in effectiveStartKey..effectiveEndKey }
            var coveredCount = 0
            var assignSales = 0.0
            var assignEarned = 0.0

            if (aShifts.isNotEmpty()) {
                aShifts.forEach { sh ->
                    val slotKey = "${sh.boothId}|${sh.drawId}|${sh.shiftDateKey}"
                    val liveSales = allTicketsBySlot[slotKey].orEmpty().sumOf { it.amount }.coerceAtLeast(sh.rotatorSalesTotal)
                    if (liveSales > 0.005) {
                        coveredCount++
                        assignSales += liveSales
                        assignEarned += RotatorAssignmentEngine.computeRotatorEarningForDraw(
                            rotator = rotator,
                            rotatorRatePerDraw = sh.rotatorRatePerDraw,
                            rotatorSalesTotal = liveSales
                        )
                    }
                }
            } else {
                // Fallback direct ticket scan for dates of this assignment
                val matchingTickets = allRotTickets.filter { t ->
                    val dk = RotatorAssignmentEngine.dayKeyOf(t.createdAt, timeZone)
                    t.boothId == a.boothId &&
                        dk in a.startDateKey..a.endDateKey &&
                        (!hasRangeFilter || dk in effectiveStartKey..effectiveEndKey) &&
                        (a.allDraws || t.drawId in a.targetDrawIds)
                }
                val byDrawDay = matchingTickets.groupBy { "${it.drawId}|${RotatorAssignmentEngine.dayKeyOf(it.createdAt, timeZone)}" }
                byDrawDay.values.forEach { slotTks ->
                    val sAmt = slotTks.sumOf { it.amount }
                    if (sAmt > 0.005) {
                        coveredCount++
                        assignSales += sAmt
                        assignEarned += RotatorAssignmentEngine.computeRotatorEarningForDraw(
                            rotator = rotator,
                            rotatorRatePerDraw = a.ratePerDraw,
                            rotatorSalesTotal = sAmt
                        )
                    }
                }
            }

            val booth = boothsById[a.boothId]
            val detailRow = HrRotatorAssignmentDetailRow(
                assignment = a,
                bucket = bucket,
                statusBadgeLabel = statusBadge,
                boothDisplayName = a.boothName.ifBlank { booth?.name ?: "Puesto" },
                boothCode = a.boothCode.ifBlank { booth?.displayBoothCode ?: "" },
                adminName = a.adminName.ifBlank { assignedAdminName },
                titularSellerName = a.previousSellerName.ifBlank { "Sin titular" },
                vigenciaLabel = RotatorAssignmentEngine.formatVigenciaRange(a.startDateKey, a.endDateKey),
                drawsSummaryLabel = if (a.allDraws) "Todos los sorteos" else a.targetDrawNames.ifBlank { "Sorteo específico" },
                scheduledShiftsCount = aShifts.size,
                coveredWithSalesCount = coveredCount,
                salesInAssignment = HrManagementEngine.roundMoney(assignSales),
                earnedInAssignment = HrManagementEngine.roundMoney(assignEarned)
            )
            when (bucket) {
                HrRotatorAssignmentBucket.PENDING_TO_COVER -> pendingAssignments.add(detailRow)
                HrRotatorAssignmentBucket.COMPLETED -> completedAssignments.add(detailRow)
                HrRotatorAssignmentBucket.CANCELLED -> cancelledAssignments.add(detailRow)
            }
        }

        // 3. Draws Sold by the Rotator in the selected date interval
        val shiftsInRangeBySlot = nonWorkedShifts
            .filter { it.rotatorId == rotator.id && !it.isCancelled && it.shiftDateKey in effectiveStartKey..effectiveEndKey }
            .associateBy { "${it.boothId}|${it.drawId}|${it.shiftDateKey}" }

        val allSoldSlotKeys = (rangeTicketsBySlot.keys + shiftsInRangeBySlot.filterValues { it.rotatorSalesTotal > 0.005 }.keys).distinct()
        val soldDrawRows = mutableListOf<HrRotatorSoldDrawRow>()

        allSoldSlotKeys.forEach { slotKey ->
            val parts = slotKey.split("|")
            if (parts.size != 3) return@forEach
            val bId = parts[0]
            val dId = parts[1]
            val dk = parts[2]
            val slotTickets = rangeTicketsBySlot[slotKey].orEmpty()
            val shift = shiftsInRangeBySlot[slotKey]
            val salesAmt = HrManagementEngine.roundMoney(
                slotTickets.sumOf { it.amount }.coerceAtLeast(shift?.rotatorSalesTotal ?: 0.0)
            )
            if (salesAmt <= 0.005) return@forEach

            val ticketCount = slotTickets.map { it.ticketFolioUuid }.distinct().size.coerceAtLeast(shift?.rotatorTicketCount ?: 0)
            val prizesPaid = HrManagementEngine.roundMoney(
                paidPrizesBySlot[slotKey].orEmpty().sumOf { it.prizePaidAmount.coerceAtLeast(0.0) }
            )
            val booth = boothsById[bId]
            val draw = drawsById[dId]
            val finRec = finishedBySlot[slotKey]
            val ratePerDraw = shift?.rotatorRatePerDraw ?: 0.0
            val baseEarned = HrManagementEngine.roundMoney(
                RotatorAssignmentEngine.computeRotatorEarningForDraw(
                    rotator = rotator,
                    rotatorRatePerDraw = ratePerDraw,
                    rotatorSalesTotal = salesAmt
                )
            )
            val holiday = if (rotator.compEnum == CompensationType.FIXED) {
                holidaysByDateKey[dk]?.takeIf { it.appliesToFixedSalary && it.payMultiplier > 1.0 }
            } else null
            val holidayExtra = if (holiday != null) {
                HrManagementEngine.roundMoney(baseEarned * (holiday.payMultiplier - 1.0))
            } else 0.0

            val basisLabel = when {
                ratePerDraw > 0.005 -> "Tarifa sorteo (${formatNetCurrency("C$", ratePerDraw)})"
                rotator.compEnum == CompensationType.PERCENTAGE -> "Comisión ${"%.1f".format(Locale.US, rotator.commissionPct)}%"
                else -> "Pago Fijo / Sorteo"
            }

            soldDrawRows.add(
                HrRotatorSoldDrawRow(
                    rowKey = slotKey,
                    dateKey = dk,
                    displayDate = RotatorAssignmentEngine.displayDateKey(dk),
                    boothId = bId,
                    boothName = shift?.boothName?.ifBlank { booth?.name ?: "Puesto" } ?: booth?.name ?: "Puesto",
                    boothCode = shift?.boothCode?.ifBlank { booth?.displayBoothCode ?: "" } ?: booth?.displayBoothCode ?: "",
                    drawId = dId,
                    drawName = shift?.drawName?.ifBlank { draw?.name ?: "Sorteo" } ?: draw?.name ?: "Sorteo",
                    drawColorHex = draw?.colorHex ?: 0xFF0B5D6BL,
                    cutoffTime = shift?.cutoffTime?.ifBlank { draw?.cutoffTime ?: "" } ?: draw?.cutoffTime ?: "",
                    winningNumber = finRec?.winningNumber?.takeIf { it.isNotBlank() } ?: draw?.winningNumber?.takeIf { it.isNotBlank() },
                    titularSellerName = shift?.sellerName?.ifBlank {
                        booth?.assignedSellerId?.let { usersById[it]?.fullName }.orEmpty()
                    } ?: booth?.assignedSellerId?.let { usersById[it]?.fullName }.orEmpty(),
                    ticketCount = ticketCount,
                    totalSales = salesAmt,
                    totalPrizesPaid = prizesPaid,
                    earnedAmount = baseEarned,
                    earningBasisLabel = basisLabel,
                    holidayName = holiday?.name,
                    holidayExtraPay = holidayExtra
                )
            )
        }
        val orderedSoldDraws = soldDrawRows.sortedWith(
            compareByDescending<HrRotatorSoldDrawRow> { it.dateKey }.thenByDescending { it.cutoffTime }
        )

        // 4. Active Loans & Installments in the selected interval (plus unpaid overdue prior to startDateKey)
        val activeLoans = loans.filter {
            it.employeeId == rotator.id &&
                it.statusEnum == ApprovalStatus.APPROVED &&
                it.isActiveOutstanding
        }.sortedByDescending { it.createdAt }

        val loanInstallments = mutableListOf<HrRotatorLoanInstallmentRow>()
        activeLoans.forEach { loan ->
            val rows = HrLoanEngine.buildLoanInstallmentStatusRows(
                loan = loan,
                movements = loanFundMovements,
                receipts = payrollReceipts,
                timeZone = timeZone
            )
            val totalInst = rows.size.coerceAtLeast(loan.effectiveDurationPeriods)
            rows.forEach { inst ->
                val instDateKey = HrManagementEngine.dateKeyOf(inst.dueDateMillis, timeZone)
                val inRange = !hasRangeFilter || instDateKey in effectiveStartKey..effectiveEndKey
                val overduePrior = hasRangeFilter && instDateKey < effectiveStartKey && !inst.isCancelledPaid
                if (inRange || overduePrior) {
                    val isOverdue = !inst.isCancelledPaid && instDateKey < todayKey
                    val statusLbl = when {
                        inst.isCancelledPaid -> "Cancelada"
                        overduePrior -> "Vencida (Anterior)"
                        isOverdue -> "Vencida"
                        instDateKey == todayKey -> "Vence Hoy"
                        else -> "Pendiente"
                    }
                    loanInstallments.add(
                        HrRotatorLoanInstallmentRow(
                            loan = loan,
                            installmentNumber = inst.installmentNumber,
                            totalInstallments = totalInst,
                            dueDateKey = instDateKey,
                            dueDateLabel = inst.dueDateLabel,
                            paidDateLabel = inst.paidDateLabel,
                            amount = HrManagementEngine.roundMoney(inst.amount),
                            capitalAmount = HrManagementEngine.roundMoney(inst.capitalAmount),
                            interestAmount = HrManagementEngine.roundMoney(inst.interestAmount),
                            isPaid = inst.isCancelledPaid,
                            isOverdue = isOverdue,
                            isOverduePriorToRange = overduePrior,
                            statusLabel = statusLbl
                        )
                    )
                }
            }
        }
        val orderedLoanInstallments = loanInstallments.sortedWith(
            compareBy<HrRotatorLoanInstallmentRow> { it.isPaid }
                .thenBy { it.dueDateKey }
                .thenBy { it.installmentNumber }
        )
        val pendingLoanInstallments = orderedLoanInstallments.filter { !it.isPaid }
        val paidLoanInstallments = orderedLoanInstallments.filter { it.isPaid }
        val totalToDeductLoans = HrManagementEngine.roundMoney(pendingLoanInstallments.sumOf { it.amount })
        val totalPaidLoansInRange = HrManagementEngine.roundMoney(paidLoanInstallments.sumOf { it.amount })
        val totalActiveLoanBalance = HrManagementEngine.roundMoney(activeLoans.sumOf { it.remainingBalance })

        // 5. Rotator Cash Collections, Manual Substitute Shifts, Payroll Receipts & Admin Verifications in range
        val collectionsInRange = rotatorCashCollections
            .filter { it.rotatorId == rotator.id }
            .filter { c ->
                !hasRangeFilter || HrManagementEngine.dateKeyOf(c.createdAt, timeZone) in effectiveStartKey..effectiveEndKey
            }
            .sortedByDescending { it.createdAt }

        val paidCollections = collectionsInRange.filter { it.isPaid }
        val pendingCollections = collectionsInRange.filter { !it.isPaid }

        val subShiftsInRange = substituteShifts
            .filter { it.rotatorId == rotator.id }
            .filter { s ->
                !hasRangeFilter || HrManagementEngine.dateKeyOf(s.createdAt, timeZone) in effectiveStartKey..effectiveEndKey
            }
        val manualCredits = HrManagementEngine.roundMoney(subShiftsInRange.sumOf { it.shiftWageAmount })
        val expFood = HrManagementEngine.roundMoney(subShiftsInRange.sumOf { it.foodExpense })
        val expViaticos = HrManagementEngine.roundMoney(subShiftsInRange.sumOf { it.viaticosExpense })
        val expTransp = HrManagementEngine.roundMoney(subShiftsInRange.sumOf { it.transportExpense })
        val totalLogistical = HrManagementEngine.roundMoney(expFood + expViaticos + expTransp)

        val payrollReceiptsInRange = payrollReceipts
            .filter { it.employeeId == rotator.id }
            .filter { r ->
                !hasRangeFilter || HrManagementEngine.dateKeyOf(r.createdAt, timeZone) in effectiveStartKey..effectiveEndKey
            }
            .sortedByDescending { it.createdAt }

        val adminVerificationsInRange = adminPayrollVerifications
            .filter { it.employeeId == rotator.id }
            .filter { v ->
                !hasRangeFilter || (v.periodEndDateKey >= effectiveStartKey && v.periodStartDateKey <= effectiveEndKey)
            }
            .sortedByDescending { it.createdAt }

        val attendanceInRange = attendanceLogs
            .filter { it.userId == rotator.id }
            .filter { log ->
                !hasRangeFilter || HrManagementEngine.dateKeyOf(log.checkInTs, timeZone) in effectiveStartKey..effectiveEndKey
            }
            .sortedByDescending { it.checkInTs }

        val evalsInRange = evaluations
            .filter { it.userId == rotator.id }
            .filter { e ->
                !hasRangeFilter || HrManagementEngine.dateKeyOf(e.createdAt, timeZone) in effectiveStartKey..effectiveEndKey
            }
            .sortedByDescending { it.createdAt }

        // 6. Compute official HR period detail (for fixed-pay reference & double days) + live Aguinaldo/Vacaciones
        val periodStartForHr = if (hasRangeFilter) cleanStart else HrManagementEngine.dateKeyOf(hireMillis, timeZone)
        val periodEndForHr = if (hasRangeFilter) cleanEnd else todayKey
        val hrPeriodDetail = if (periodStartForHr <= periodEndForHr) {
            HrManagementEngine.computePayrollUserPeriodDetail(
                user = rotator,
                startDateKey = periodStartForHr,
                endDateKey = periodEndForHr,
                allUsers = users,
                allBooths = booths,
                allDraws = draws,
                allTickets = tickets,
                nonWorkedShifts = nonWorkedShifts,
                substituteShifts = substituteShifts,
                rotatorAssignments = assignments,
                internalLoans = loans,
                holidays = holidays,
                benefitOverrides = benefitOverrides,
                attendanceLogs = attendanceLogs,
                handovers = handovers,
                collectionInvoices = collectionInvoices,
                staffAbsences = staffAbsences,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        } else null

        val benefitsAccrual = HrManagementEngine.computeAguinaldoAndVacacionesToDate(
            user = rotator,
            benefitSettlements = benefitSettlements,
            allBooths = booths,
            allDraws = draws,
            allTickets = tickets,
            allUsers = users,
            nonWorkedShifts = nonWorkedShifts,
            substituteShifts = substituteShifts,
            internalLoans = loans,
            payrollReceipts = payrollReceipts,
            holidays = holidays,
            benefitOverrides = benefitOverrides,
            rotatorAssignments = assignments,
            asOfMillis = serverNowMillis,
            timeZone = timeZone
        )

        val totalSalesInRange = HrManagementEngine.roundMoney(orderedSoldDraws.sumOf { it.totalSales })
        val grossFromDraws = HrManagementEngine.roundMoney(orderedSoldDraws.sumOf { it.earnedAmount })
        val holidayExtraFromDraws = HrManagementEngine.roundMoney(orderedSoldDraws.sumOf { it.holidayExtraPay })
        val effectiveHolidayExtra = if (rotator.compEnum == CompensationType.FIXED) {
            maxOf(holidayExtraFromDraws, hrPeriodDetail?.doubleDaysExtraPay ?: 0.0)
        } else 0.0
        val doubleDaysCount = if (rotator.compEnum == CompensationType.FIXED) {
            maxOf(
                orderedSoldDraws.filter { it.holidayName != null }.map { it.dateKey }.distinct().size,
                hrPeriodDetail?.doubleDaysCount ?: 0
            )
        } else 0
        val fixedPayrollBase = HrManagementEngine.roundMoney(hrPeriodDetail?.grossBaseOrCommission ?: 0.0)
        val staffAbsencesInRange = staffAbsences
            .filter { it.userId == rotator.id }
            .filter { ab -> !hasRangeFilter || ab.absenceDateKey in effectiveStartKey..effectiveEndKey }
            .sortedByDescending { it.absenceDateKey }
        val hrNonWorkedDed = HrManagementEngine.roundMoney(
            (hrPeriodDetail?.nonWorkedDrawsDeductionTotal ?: 0.0) +
                staffAbsencesInRange.sumOf { it.dailySalaryDeduction }
        )

        val isCommission = rotator.compEnum == CompensationType.PERCENTAGE
        val goalAchieved = isCommission && rotator.salesGoalTarget > 0.005 && totalSalesInRange >= rotator.salesGoalTarget
        val earnedGoalBonus = if (goalAchieved && rotator.goalBonusAmount > 0.005) {
            HrManagementEngine.roundMoney(rotator.goalBonusAmount)
        } else 0.0
        val retainedComm = HrManagementEngine.roundMoney(paidCollections.sumOf { it.commissionDeductionAmount })
        val pendingComm = if (isCommission) {
            HrManagementEngine.roundMoney((grossFromDraws - retainedComm).coerceAtLeast(0.0))
        } else 0.0
        val dueNowLoanAmt = HrManagementEngine.roundMoney(
            pendingLoanInstallments.filter { it.dueDateKey <= todayKey }.sumOf { it.amount }
        )
        val totalGrossGenerated = HrManagementEngine.roundMoney(
            grossFromDraws + manualCredits + effectiveHolidayExtra + earnedGoalBonus
        )
        val commissionCoversDueLoan = isCommission && dueNowLoanAmt > 0.005 && totalGrossGenerated >= dueNowLoanAmt
        val estimatedNetAfterLoans = HrManagementEngine.roundMoney(
            (totalGrossGenerated - hrNonWorkedDed - totalToDeductLoans).coerceAtLeast(0.0)
        )

        val isBiweekly = rotator.isBiweeklyFixedSalary
        val configuredPeriodSalary = when {
            isBiweekly && rotator.biweeklyFixedSalary > 0.0 -> rotator.biweeklyFixedSalary
            rotator.monthlyFixedSalary > 0.0 -> rotator.monthlyFixedSalary
            else -> rotator.dailyWage * (if (isBiweekly) 15.0 else 30.0)
        }

        val payBreakdown = HrRotatorPayBreakdown(
            isCommission = isCommission,
            compensationSummaryLabel = compLabel,
            configuredRateDetail = rateDetail,
            workedDaysCount = orderedSoldDraws.map { it.dateKey }.distinct().size,
            drawsSoldCount = orderedSoldDraws.size,
            totalTicketCount = orderedSoldDraws.sumOf { it.ticketCount },
            totalSalesInRange = totalSalesInRange,
            totalPrizesPaidInRange = HrManagementEngine.roundMoney(orderedSoldDraws.sumOf { it.totalPrizesPaid }),
            grossPayFromDrawsSold = grossFromDraws,
            fixedPayrollGrossBase = fixedPayrollBase,
            manualSubstituteCredits = manualCredits,
            holidayBonusExtra = HrManagementEngine.roundMoney(effectiveHolidayExtra),
            doubleDaysCount = doubleDaysCount,
            totalGrossPayGenerated = totalGrossGenerated,
            commissionRetainedInPaidCollections = retainedComm,
            rotatorCollectionDiscountsTotal = HrManagementEngine.roundMoney(collectionsInRange.sumOf { it.rotatorExpenseDiscountTotal }),
            paidCollectionsCount = paidCollections.size,
            pendingCollectionsCount = pendingCollections.size,
            totalCashDeliveredToAdmin = HrManagementEngine.roundMoney(paidCollections.sumOf { it.netCollectedAmount }),
            pendingCashDeliveryToAdmin = HrManagementEngine.roundMoney(pendingCollections.sumOf { it.netCollectedAmount }),
            logisticalExpensesFood = expFood,
            logisticalExpensesViaticos = expViaticos,
            logisticalExpensesTransport = expTransp,
            totalLogisticalExpenses = totalLogistical,
            totalLoanInstallmentsToDeduct = totalToDeductLoans,
            totalLoanInstallmentsAlreadyPaidInRange = totalPaidLoansInRange,
            estimatedNetPayAfterLoans = estimatedNetAfterLoans,
            salesGoalTarget = rotator.salesGoalTarget,
            goalBonusAmount = rotator.goalBonusAmount,
            goalAchieved = goalAchieved,
            commissionPendingSettlement = pendingComm,
            overdueLoanDueNowAmount = dueNowLoanAmt,
            commissionCoversDueLoan = commissionCoversDueLoan,
            fixedPeriodLabel = if (isBiweekly) "Quincenal" else "Mensual",
            configuredPeriodSalary = HrManagementEngine.roundMoney(configuredPeriodSalary),
            configuredDailyWage = rotator.dailyWage,
            configuredShift1Wage = rotator.shift1Wage,
            configuredShift2Wage = rotator.shift2Wage,
            configuredShift3Wage = rotator.shift3Wage,
            staffAbsencesCountInRange = staffAbsencesInRange.size,
            hrNonWorkedDeductions = hrNonWorkedDed
        )

        return HrRotatorFullDetailReport(
            rotator = rotator,
            startDateKey = cleanStart,
            endDateKey = cleanEnd,
            dateRangeDisplayLabel = rangeDisplay,
            assignedAdminName = assignedAdminName,
            hireDateLabel = hireDateLabel,
            tenureLabel = tenureLabel,
            pendingAssignments = pendingAssignments,
            completedAssignments = completedAssignments,
            cancelledAssignments = cancelledAssignments,
            soldDraws = orderedSoldDraws,
            payBreakdown = payBreakdown,
            activeLoans = activeLoans,
            totalActiveLoanBalance = totalActiveLoanBalance,
            loanInstallments = orderedLoanInstallments,
            pendingLoanInstallmentsCount = pendingLoanInstallments.size,
            overdueLoanInstallmentsCount = pendingLoanInstallments.count { it.isOverdue },
            paidLoanInstallmentsCount = paidLoanInstallments.size,
            collectionsInRange = collectionsInRange,
            payrollReceiptsInRange = payrollReceiptsInRange,
            adminPayrollVerificationsInRange = adminVerificationsInRange,
            attendanceLogsInRange = attendanceInRange,
            evaluationsInRange = evalsInRange,
            staffAbsencesInRange = staffAbsencesInRange,
            benefitsAccrual = benefitsAccrual
        )
    }

    fun buildPrintableHrRotatorReportLines(
        report: HrRotatorFullDetailReport
    ): List<String> {
        val pay = report.payBreakdown
        return buildList {
            add("REPORTE RRHH — SUPLENTE / ROTADOR")
            add("Rotador: ${report.rotator.fullName} (@${report.rotator.username})")
            if (report.rotator.idNumber.isNotBlank()) add("Cédula: ${report.rotator.idNumber}")
            if (report.rotator.whatsappContact.isNotBlank()) add("WhatsApp: ${report.rotator.whatsappContact}")
            add("Admin Asignado: ${report.assignedAdminName}")
            add("Régimen: ${pay.compensationSummaryLabel}")
            add("Ingreso: ${report.hireDateLabel} (${report.tenureLabel})")
            add("Intervalo: ${report.dateRangeDisplayLabel}")
            add("--------------------------------")
            add("PUESTOS ASIGNADOS:")
            add("  Pendientes por cubrir: ${report.pendingAssignments.size}")
            report.pendingAssignments.forEach { a ->
                add("    • [${a.statusBadgeLabel}] ${a.boothDisplayName} | ${a.vigenciaLabel} | ${a.drawsSummaryLabel}")
            }
            add("  Finalizados: ${report.completedAssignments.size}")
            report.completedAssignments.take(12).forEach { a ->
                add("    • ${a.boothDisplayName} | ${a.vigenciaLabel} | Vta ${formatNetCurrency("C$", a.salesInAssignment)}")
            }
            add("--------------------------------")
            add("SORTEOS VENDIDOS (${pay.drawsSoldCount} sorteos / ${pay.workedDaysCount} días):")
            add("  Venta Total:    ${formatNetCurrency("C$", pay.totalSalesInRange)}")
            add("  Premios Pag.:   ${formatNetCurrency("C$", pay.totalPrizesPaidInRange)}")
            add("  Pago Generado:  ${formatNetCurrency("C$", pay.totalGrossPayGenerated)}")
            if (pay.holidayBonusExtra > 0.005) {
                add("  Extra Feriados: +${formatNetCurrency("C$", pay.holidayBonusExtra)} (${pay.doubleDaysCount} días)")
            }
            if (pay.totalLogisticalExpenses > 0.005) {
                add("  Viáticos Caja:  ${formatNetCurrency("C$", pay.totalLogisticalExpenses)} (no salario)")
            }
            add("--------------------------------")
            add("PRÉSTAMOS ACTIVOS (${report.activeLoans.size}):")
            add("  Saldo Activo Total: ${formatNetCurrency("C$", report.totalActiveLoanBalance)}")
            add("  Cuotas a Deducir:  -${formatNetCurrency("C$", pay.totalLoanInstallmentsToDeduct)} (${report.pendingLoanInstallmentsCount})")
            report.loanInstallments.filter { !it.isPaid }.forEach { inst ->
                add("    • ${inst.loan.displayFolio} C#${inst.installmentNumber}/${inst.totalInstallments} (${inst.dueDateLabel}) ${formatNetCurrency("C$", inst.amount)} [${inst.statusLabel}]")
            }
            add("================================")
            add("NETO ESTIMADO RRHH: ${formatNetCurrency("C$", pay.estimatedNetPayAfterLoans)}")
            add("================================")
            add("PRESTACIONES ACUMULADAS AL DÍA:")
            add("  Aguinaldo:  ${formatNetCurrency("C$", report.benefitsAccrual.aguinaldoGeneratedAmount)}")
            add("  Vacaciones: ${formatNetCurrency("C$", report.benefitsAccrual.vacacionesGeneratedAmount)}")
        }
    }
}
