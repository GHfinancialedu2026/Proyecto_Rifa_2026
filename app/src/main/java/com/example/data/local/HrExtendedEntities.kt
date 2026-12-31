package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

enum class HrPayrollFrequency(val labelEs: String, val defaultDays: Int) {
    WEEKLY("Semanal", 7),
    BIWEEKLY("Quincenal", 15),
    MONTHLY("Mensual", 30)
}

enum class HrPayrollCategory(
    val labelEs: String,
    val rolesSummaryEs: String,
    val includedRoles: Set<UserRole>
) {
    OPERATIONAL(
        labelEs = "Operativos",
        rolesSummaryEs = "Vendedores, Administradores y Rotadores",
        includedRoles = setOf(UserRole.SELLER, UserRole.ADMINISTRATOR, UserRole.ROTATOR)
    ),
    ADMINISTRATION(
        labelEs = "Administración",
        rolesSummaryEs = "RRHH, Gerencia y Caja",
        includedRoles = setOf(UserRole.HR, UserRole.MANAGEMENT, UserRole.CASHIER)
    )
}

enum class HrLiquidationMotive(val labelEs: String, val includesSeverance: Boolean) {
    DISMISSAL_NO_CAUSE("Despido sin causa (Art. 45)", true),
    VOLUNTARY_RESIGNATION("Renuncia voluntaria", false),
    MUTUAL_AGREEMENT("Mutuo acuerdo", true),
    CONTRACT_END("Finalización de contrato", false)
}

enum class HrChangeType(val labelEs: String) {
    MODIFIED("Modificación de usuario"),
    BENEFITS_EDITED("Edición de prestaciones"),
    LIQUIDATED("Baja por liquidación"),
    DELETED("Eliminación de usuario")
}

/**
 * Annual calendar holidays managed by HR and applied to Fixed-Salary users.
 */
@Entity(tableName = "hr_holidays")
data class HrHolidayEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val year: Int,
    val dateKey: String, // yyyy-MM-dd
    val name: String,
    val payMultiplier: Double = 2.0, // e.g., 2.0 = double pay when worked (+100% extra)
    val appliesToFixedSalary: Boolean = true,
    val notes: String = "",
    val createdByUserId: String = "",
    val createdByName: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Editable Aguinaldo and Vacaciones amounts/overrides per user and year.
 */
@Entity(tableName = "hr_benefit_overrides")
data class HrBenefitOverrideEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val userId: String,
    val year: Int,
    val aguinaldoOverrideAmount: Double? = null,
    val vacacionesOverrideAmount: Double? = null,
    val vacacionesDaysTaken: Double = 0.0,
    val notes: String = "",
    val updatedByUserId: String = "",
    val updatedByName: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Persisted Contract Liquidation / Termination record + printable cancellation invoice snapshot.
 */
@Entity(tableName = "hr_contract_liquidations")
data class HrContractLiquidationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val folioNumber: String,
    val tenantId: String,
    val userId: String,
    val username: String,
    val userFullName: String,
    val userIdNumber: String,
    val userWhatsapp: String,
    val userRole: String,
    val compensationType: String,
    val boothName: String,
    val hireDateMillis: Long,
    val terminationDateMillis: Long,
    val seniorityDays: Int,
    val motive: String, // HrLiquidationMotive.name
    val pendingSalaryAmount: Double,
    val holidayPayAmount: Double,
    val aguinaldoAmount: Double,
    val vacacionesAmount: Double,
    val indemnizacionAmount: Double,
    val loanDeductionAmount: Double,
    val otherDeductionsAmount: Double,
    val grossLiquidationTotal: Double,
    val netLiquidationTotal: Double,
    val notes: String = "",
    val processedByUserId: String,
    val processedByName: String,
    val processedByRole: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    val motiveEnum: HrLiquidationMotive
        get() = HrLiquidationMotive.entries.firstOrNull { it.name == motive }
            ?: HrLiquidationMotive.DISMISSAL_NO_CAUSE

    val roleEnum: UserRole
        get() = UserRole.entries.firstOrNull { it.name == userRole } ?: UserRole.SELLER

    val compEnum: CompensationType
        get() = CompensationType.entries.firstOrNull { it.name == compensationType } ?: CompensationType.PERCENTAGE
}

/**
 * Full audit history of user edits, benefit edits, contract liquidations, and executive deletions.
 */
@Entity(tableName = "hr_user_change_history")
data class HrUserChangeHistoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val targetUserId: String,
    val targetUsername: String,
    val targetFullName: String,
    val targetRole: String,
    val changeType: String, // HrChangeType.name
    val changesSummary: String,
    val actorUserId: String,
    val actorName: String,
    val actorRole: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    val changeTypeEnum: HrChangeType
        get() = HrChangeType.entries.firstOrNull { it.name == changeType } ?: HrChangeType.MODIFIED
}

/**
 * Batch Payroll Run (Weekly / Biweekly / Monthly) recording exact net payout and the exact
 * benefits reserve amount that must be set aside from Caja into Caja de Liquidación.
 */
@Entity(tableName = "hr_payroll_runs")
data class HrPayrollRunEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val folioNumber: String,
    val tenantId: String,
    val category: String = HrPayrollCategory.OPERATIONAL.name, // HrPayrollCategory.name
    val frequency: String, // HrPayrollFrequency.name
    val periodLabel: String,
    val startDateKey: String, // yyyy-MM-dd
    val endDateKey: String,   // yyyy-MM-dd
    val employeeCount: Int,
    val totalGrossEarned: Double,
    val totalDeductions: Double,
    val totalNetPayable: Double,
    val totalAguinaldoReserve: Double,
    val totalVacacionesReserve: Double,
    val totalIndemnizacionReserve: Double,
    val totalLiquidationCajaReserve: Double,
    val totalCajaDeducted: Double = 0.0,
    val linkedCashierExpenseId: String = "",
    val notes: String = "",
    val breakdownSummary: String,
    val createdByUserId: String,
    val createdByName: String,
    val updatedByUserId: String = "",
    val updatedByName: String = "",
    val updatedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val categoryEnum: HrPayrollCategory
        get() = HrPayrollCategory.entries.firstOrNull { it.name == category }
            ?: HrPayrollCategory.OPERATIONAL

    val frequencyEnum: HrPayrollFrequency
        get() = HrPayrollFrequency.entries.firstOrNull { it.name == frequency }
            ?: HrPayrollFrequency.BIWEEKLY

    val effectiveTotalCajaDeducted: Double
        get() = if (totalCajaDeducted > 0.0) totalCajaDeducted else (totalNetPayable + totalLiquidationCajaReserve)
}

enum class HrBenefitSettlementType(val labelEs: String) {
    AGUINALDO("Solo Aguinaldo"),
    VACACIONES("Solo Vacaciones"),
    BOTH("Aguinaldo y Vacaciones");

    val includesAguinaldo: Boolean
        get() = this == AGUINALDO || this == BOTH

    val includesVacaciones: Boolean
        get() = this == VACACIONES || this == BOTH
}

/**
 * Persisted settlement record for Aguinaldo and/or Vacaciones.
 * The day immediately after [periodEndDateKey] becomes the exact starting point
 * for accruing the user's subsequent Aguinaldo and/or Vacaciones to date.
 */
@Entity(tableName = "hr_benefit_settlements")
data class HrBenefitSettlementEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val folioNumber: String,
    val tenantId: String,
    val userId: String,
    val username: String,
    val userFullName: String,
    val userRole: String,
    val benefitType: String, // HrBenefitSettlementType.name
    val periodStartDateKey: String, // yyyy-MM-dd
    val periodEndDateKey: String,   // yyyy-MM-dd (last day liquidated; next accrual starts on periodEndDateKey + 1 day)
    val periodStartMillis: Long,
    val periodEndMillis: Long,
    val daysSettled: Int,
    val averageMonthlyPay: Double,
    val averageDailyPay: Double,
    val aguinaldoAmount: Double,
    val vacacionesAmount: Double,
    val totalAmount: Double,
    val notes: String = "",
    val linkedCashierExpenseId: String = "",
    val processedByUserId: String,
    val processedByName: String,
    val processedByRole: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    val benefitTypeEnum: HrBenefitSettlementType
        get() = HrBenefitSettlementType.entries.firstOrNull { it.name == benefitType }
            ?: HrBenefitSettlementType.BOTH

    val roleEnum: UserRole
        get() = UserRole.entries.firstOrNull { it.name == userRole } ?: UserRole.SELLER
}

/**
 * Absence record registered by Management / Owner (Gerencia / Dueño) for an Administrator or Cashier.
 * Evaluated directly during HR Payroll generation and User Payroll Detail inspection.
 * If no absence record exists for an Administrator, Cashier, or Manager on a date, they are assumed to have worked every day.
 */
@Entity(tableName = "hr_staff_absences")
data class HrStaffAbsenceEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val userId: String,
    val username: String,
    val userFullName: String,
    val userRole: String, // UserRole.ADMINISTRATOR or UserRole.CASHIER
    val absenceDateKey: String, // yyyy-MM-dd
    val absenceDateMillis: Long,
    val dailySalaryDeduction: Double = 0.0,
    val reason: String = "",
    val recordedByUserId: String,
    val recordedByName: String,
    val recordedByRole: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    val roleEnum: UserRole
        get() = UserRole.entries.firstOrNull { it.name == userRole } ?: UserRole.ADMINISTRATOR
}

enum class LoanPaymentFrequency(val labelEs: String, val periodDays: Int) {
    WEEKLY("Semanal", 7),
    BIWEEKLY("Quincenal", 15),
    MONTHLY("Mensual", 30)
}

enum class LoanRepaymentMode(val labelEs: String, val shortLabelEs: String) {
    INTEREST_ONLY("Solo pagar intereses (capital al vencimiento/abonos)", "Solo Intereses"),
    AMORTIZED("Debitar deuda total en pagos segmentados (capital + intereses)", "Capital + Intereses")
}

enum class HrLoanFundMovementType(
    val labelEs: String,
    val shortLabelEs: String,
    val isInflow: Boolean
) {
    FUND_DEPOSIT_CAJA("Fondeo desde Finanzas de Caja", "Fondeo Caja", true),
    LOAN_DISBURSEMENT("Salida de Capital (Préstamo)", "Salida Préstamo", false),
    CAPITAL_PAYMENT("Entrada Abono de Capital", "Abono Capital", true),
    INTEREST_PAYMENT("Entrada Intereses Recaudados", "Cobro Interés", true),
    LIQUIDATION_RECOVERY("Recuperación por Liquidación", "Recup. Liquid.", true)
}

/**
 * Ledger entry for every inflow and outflow of the HR Loan Petty Cash ("Caja Chica de Préstamos").
 */
@Entity(tableName = "hr_loan_fund_movements")
data class HrLoanFundMovementEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val folioNumber: String,
    val tenantId: String,
    val loanId: String = "",
    val loanFolio: String = "",
    val userId: String = "",
    val userFullName: String = "",
    val userRole: String = "",
    val movementType: String, // HrLoanFundMovementType.name
    val isInflow: Boolean,
    val amount: Double,
    val capitalPortion: Double = 0.0,
    val interestPortion: Double = 0.0,
    val balanceAfter: Double = 0.0,
    val periodLabel: String = "",
    val notes: String = "",
    val actorUserId: String = "",
    val actorName: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val movementTypeEnum: HrLoanFundMovementType
        get() = HrLoanFundMovementType.entries.firstOrNull { it.name == movementType }
            ?: HrLoanFundMovementType.LOAN_DISBURSEMENT
}

enum class CajaLoanRequestStatus(val labelEs: String) {
    PENDING("Pendiente en Caja"),
    APPROVED("Girado por Caja"),
    REJECTED("Rechazada")
}

/**
 * Persistent cross-department debit request sent from RRHH Préstamos to Departamento de Caja
 * whenever a loan disbursement exceeds the available HR Loan Fund balance.
 */
@Entity(tableName = "caja_loan_fund_requests")
data class CajaLoanFundRequestEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val folioNumber: String,
    val tenantId: String,
    val requestedByUserId: String,
    val requestedByName: String,
    val requestedByRole: String = "",
    val targetEmployeeId: String = "",
    val targetEmployeeName: String = "",
    val targetEmployeeRole: String = "",
    val requestedAmount: Double,
    val loanFundBalanceAtRequest: Double = 0.0,
    val shortfallAmount: Double = 0.0,
    val reason: String = "",
    val status: String = CajaLoanRequestStatus.PENDING.name,
    val resolvedByUserId: String = "",
    val resolvedByName: String = "",
    val resolutionNote: String = "",
    val linkedDebitFolio: String = "",
    val resolvedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
) {
    val statusEnum: CajaLoanRequestStatus
        get() = CajaLoanRequestStatus.entries.firstOrNull { it.name == status }
            ?: CajaLoanRequestStatus.PENDING
}

enum class AdminPayrollVerificationStatus(val labelEs: String, val shortLabelEs: String) {
    AWAITING_SELLER_CONFIRMATION("Pendiente por pagar", "Pendiente"),
    DISBURSED("Desembolsado", "Desembolsado"),
    OBSERVATION_REPORTED("Pendiente por pagar (Con observación)", "Observación")
}

/**
 * Payment verification record sent by an Administrator to an assigned Fixed-Salary Seller or Rotator.
 * While unconfirmed by the seller, the payment remains "Pendiente por pagar".
 * Once confirmed by the seller/rotator, its status transitions to "Desembolsado".
 */
@Entity(tableName = "admin_payroll_verifications")
data class AdminPayrollVerificationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val folioNumber: String,
    val tenantId: String,
    val administratorId: String,
    val administratorName: String,
    val employeeId: String,
    val employeeName: String,
    val employeeUsername: String = "",
    val employeeRole: String, // UserRole.SELLER.name or UserRole.ROTATOR.name
    val boothLabel: String = "",
    val frequency: String = HrPayrollFrequency.BIWEEKLY.name,
    val periodStartDateKey: String,
    val periodEndDateKey: String,
    val periodLabel: String,
    val workedDrawsCount: Int = 0,
    val nonWorkedDrawsCount: Int = 0,
    val grossSalary: Double = 0.0,
    val holidayBonus: Double = 0.0,
    val nonWorkedDeductions: Double = 0.0,
    val loanDeduction: Double = 0.0,
    val netPayAmount: Double,
    val detailBreakdown: String = "",
    val adminMessageNote: String = "",
    val status: String = AdminPayrollVerificationStatus.AWAITING_SELLER_CONFIRMATION.name,
    val sellerConfirmedAt: Long = 0L,
    val sellerConfirmationNote: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val statusEnum: AdminPayrollVerificationStatus
        get() = AdminPayrollVerificationStatus.entries.firstOrNull { it.name == status }
            ?: AdminPayrollVerificationStatus.AWAITING_SELLER_CONFIRMATION

    val employeeRoleEnum: UserRole
        get() = UserRole.entries.firstOrNull { it.name == employeeRole } ?: UserRole.SELLER

    val frequencyEnum: HrPayrollFrequency
        get() = HrPayrollFrequency.entries.firstOrNull { it.name == frequency }
            ?: HrPayrollFrequency.BIWEEKLY

    val isDisbursed: Boolean
        get() = statusEnum == AdminPayrollVerificationStatus.DISBURSED
}




