package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class UserRole(val labelEs: String) {
    OWNER("Dueño"),
    MANAGEMENT("Gerencia"),
    ADMINISTRATOR("Administrador"),
    CASHIER("Caja"),
    HR("Recursos Humanos"),
    SELLER("Vendedor"),
    ROTATOR("Rotador / Suplente");

    val isExecutive: Boolean get() = this == OWNER || this == MANAGEMENT
    val isStandardSeller: Boolean get() = this == SELLER || this == ROTATOR
}

enum class CapMode(val labelEs: String) {
    DYNAMIC("Tope Dinámico"),
    STATIC("Tope Estático")
}

enum class SalesRegime(val labelEs: String) {
    CONDITIONAL("Ventas Condicionadas"),
    FREE_CAPPED("Ventas Libres (Con Tope)"),
    FREE_UNLIMITED("Ventas Libres (Sin Tope)")
}

enum class CompensationType(val labelEs: String) {
    PERCENTAGE("Porcentaje / Comisión"),
    FIXED("Salario Fijo + Meta")
}

enum class FixedSalaryPeriod(val labelEs: String) {
    STANDARD("Salario Fijo"),
    BIWEEKLY("Salario Fijo Quincenal")
}

enum class PaymentMethod(val labelEs: String) {
    CASH("Efectivo"),
    CARD("Tarjeta"),
    WALLET("Billetera Digital")
}

enum class CurrencyCode(val symbol: String, val labelEs: String) {
    NIO("C$", "Córdobas (C$)")
}

enum class ShiftAccountingState(val labelEs: String) {
    ACTIVE_TRANSIT("Cuenta en Tránsito (Sorteo Activo)"),
    CLOSED_RECEIVABLE("Cuenta por Cobrar (Sorteo Cerrado)"),
    SETTLED("Recaudado y Liquidado")
}

enum class HandoverType(val labelEs: String) {
    ADMIN_TO_CASHIER("Entrega Admin → Caja"),
    CASHIER_TO_MANAGEMENT("Entrega Caja → Gerencia"),
    CASHIER_TO_HR("Desembolso Caja → RRHH"),
    MGMT_TO_OWNER("Entrega Gerencia → Dueño (Capital Banca)"),
    OWNER_CAPITAL_ALLOCATION("Asignación Capital Banca"),
    PETTY_CASH_ALLOCATION("Entrega Caja Chica (Gerencia → Caja)")
}

enum class ApprovalStatus(val labelEs: String) {
    LOCKED_PENDING("Bloqueado • Pendiente Firma"),
    APPROVED("Aprobado y Liberado"),
    REJECTED("Rechazado")
}

enum class PayrollStatus(val labelEs: String) {
    PENDING_APPROVAL("Pendiente Aprobación Gerencia"),
    APPROVED("Aprobado para Pago"),
    LIQUIDADO("Liquidado (Bloqueado)")
}

enum class PrizePayoutStatus(val labelEs: String) {
    NONE("Sin Definir"),
    NO_WINNER("Sin Premio"),
    PENDING_PAYOUT("Pendiente de Pago"),
    PAID("Pagado");

    /**
     * Regla General:
     * Solo se puede cambiar el estado de un número ganador si su estado actual es
     * [PENDING_PAYOUT] ("Pendiente de Pago").
     */
    fun canChangeWinningNumberStatus(): Boolean = this == PENDING_PAYOUT
}

enum class BoothReceiptIcon(val labelEs: String, val badgeSymbol: String) {
    STORE("Tienda", "🏪"),
    STAR("Estrella", "★"),
    DIAMOND("Diamante", "◆"),
    BOLT("Rayo", "⚡"),
    TROPHY("Trofeo", "🏆"),
    TICKET("Boleto", "🎟"),
    VERIFIED("Sello", "✔"),
    CROWN("Corona", "♛")
}

@Entity(tableName = "tenants")
data class TenantEntity(
    @PrimaryKey val tenantId: String,
    val name: String,
    val isInternal: Boolean,
    val maxBooths: Int,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "raffle_names")
data class RaffleNameEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdByUserId: String = "",
    val createdByName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val username: String,
    val fullName: String,
    val idNumber: String = "", // Número de cédula / identificación obligatorio
    val whatsappContact: String = "", // Contacto WhatsApp (solo números)
    val role: String, // UserRole.name
    val passwordHash: String,
    val passwordSalt: String,
    val twoFactorCode: String,
    val facialBiometricEnabled: Boolean = false,
    val isActive: Boolean = true,
    val isOfflineMode: Boolean = false,
    val offlineActiveAllowed: Boolean = true,
    val boundDeviceId: String = "",
    val isExternalRental: Boolean = false,
    val externalCompanyName: String = "",
    val maxBoothQuota: Int = 5,
    val maxRotatorsQuota: Int = 1,
    val operationalExpensePct: Double = 3.0,
    val compensationType: String = CompensationType.PERCENTAGE.name,
    val fixedSalaryPeriod: String = FixedSalaryPeriod.STANDARD.name,
    val commissionPct: Double = 10.0,
    val monthlyFixedSalary: Double = 0.0,
    val biweeklyFixedSalary: Double = 0.0,
    val dailyWage: Double = 30.0,
    val shift1Wage: Double = 10.0,
    val shift2Wage: Double = 10.0,
    val shift3Wage: Double = 10.0,
    val goalBonusAmount: Double = 25.0,
    val salesGoalTarget: Double = 1500.0,
    val cashHoldingLimit: Double = 2500.0,
    val administratorId: String = "",
    val assignedRaffleId: String = "",
    val assignedRaffleName: String = "",
    val assignedBoothId: String = "",
    val assignedBoothName: String = "",
    val createdByUserId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val startDateMillis: Long = createdAt,
    val isLiquidated: Boolean = false,
    val liquidatedAt: Long? = null
) {
    val roleEnum: UserRole get() = UserRole.entries.firstOrNull { it.name == role } ?: UserRole.SELLER
    val compEnum: CompensationType get() = CompensationType.entries.firstOrNull { it.name == compensationType } ?: CompensationType.PERCENTAGE
    val fixedSalaryPeriodEnum: FixedSalaryPeriod
        get() = FixedSalaryPeriod.entries.firstOrNull { it.name == fixedSalaryPeriod } ?: FixedSalaryPeriod.STANDARD
    val isBiweeklyFixedSalary: Boolean
        get() = compEnum == CompensationType.FIXED && fixedSalaryPeriodEnum == FixedSalaryPeriod.BIWEEKLY
    val compensationDisplayLabel: String
        get() = if (isBiweeklyFixedSalary) FixedSalaryPeriod.BIWEEKLY.labelEs else compEnum.labelEs
    val effectiveStartDateMillis: Long
        get() = if (startDateMillis > 0L) startDateMillis else createdAt
}

@Entity(tableName = "draws")
data class DrawEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val name: String,
    val colorHex: Long,
    val cutoffTime: String,
    val maxCapPerNumber: Double = 0.0,
    val payoutMultiplier: Double = 80.0,
    val greenThreshold: Double = 150.0,
    val amberThreshold: Double = 350.0,
    val redThreshold: Double = 600.0,
    val maxTotalRiskCap: Double = 15000.0,
    val maxRestrictedPerBuyer: Double = 200.0,
    val isAutoBlocked: Boolean = false,
    val winningNumber: String? = null,
    val isClosed: Boolean = false,
    val cajaPaymentStatus: String = "", // "" (sin ventas), "PENDING_CAJA_PAYMENT" ("Pendiente de pagar a Caja"), "PAID_TO_CAJA"
    val createdAt: Long = System.currentTimeMillis()
) {
    val isInternalCorporate: Boolean get() = tenantId == com.example.security.SecurityConstants.TENANT_INTERNAL
    val cajaPaymentStatusEnum: CajaDrawPaymentStatus?
        get() = when {
            !isInternalCorporate -> null
            cajaPaymentStatus == CajaDrawPaymentStatus.PAID_TO_CAJA.name -> CajaDrawPaymentStatus.PAID_TO_CAJA
            cajaPaymentStatus == CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name -> CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT
            else -> null
        }
    val isPendingCajaPayment: Boolean get() = cajaPaymentStatusEnum == CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT
    val isPaidToCaja: Boolean get() = cajaPaymentStatusEnum == CajaDrawPaymentStatus.PAID_TO_CAJA
}

@Entity(
    tableName = "number_rules",
    primaryKeys = ["drawId", "number"],
    indices = [
        Index(name = "idx_number_rules_tenant_draw", value = ["tenantId", "drawId"])
    ]
)
data class NumberRuleEntity(
    val drawId: String,
    val tenantId: String,
    val number: String, // "00".."99"
    val isRestricted: Boolean = false,
    val customCap: Double? = null,
    val restrictionSource: String = SOURCE_NONE // "" (normal), "SYSTEM" (automático 5 días), "OWNER" (dueño/gerencia)
) {
    val isSystemAutoRestricted: Boolean
        get() = isRestricted && restrictionSource == SOURCE_SYSTEM

    val isOwnerRestricted: Boolean
        get() = isRestricted && restrictionSource != SOURCE_SYSTEM

    val restrictionOriginLabelEs: String
        get() = when {
            !isRestricted -> "Normal"
            restrictionSource == SOURCE_SYSTEM -> "Sistema"
            else -> "Dueño"
        }

    companion object {
        const val SOURCE_NONE = ""
        const val SOURCE_SYSTEM = "SYSTEM"
        const val SOURCE_OWNER = "OWNER"
    }
}

@Entity(tableName = "booths")
data class BoothEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val boothCode: String = "", // Unique Booth ID assigned on creation (e.g. PST-0001)
    val tenantId: String,
    val adminId: String,
    val raffleId: String = "",
    val raffleName: String = "",
    val name: String,
    val location: String,
    val receiptIconKey: String = BoothReceiptIcon.STORE.name,
    val customLogoUri: String = "",
    val assignedSellerId: String,
    val salesLimit: Double, // Max amount per number in a single ticket (Límite por número en un solo boleto en C$; no límite acumulado de matriz)
    val baselineSalesLimit: Double,
    val isLimitTemporary: Boolean = false,
    val permittedDrawIdsCsv: String,
    val drawSalesLimitsCsv: String = "", // Local sales cap per draw (drawId:capAmount,...)
    val capMode: String = CapMode.DYNAMIC.name,
    val salesRegime: String = SalesRegime.CONDITIONAL.name,
    val physicalPrintEnabled: Boolean = true,
    val qrPrintEnabled: Boolean = true,
    val raffleNamePrintEnabled: Boolean = true,
    val isSuspended: Boolean = false,
    val isExternalRental: Boolean = false,
    val externalCompanyName: String = "",
    val monthlyRentAmount: Double = 0.0,
    val monthlyElectricityAmount: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis()
) {
    val displayBoothCode: String
        get() = boothCode.trim().ifBlank { "PST-${id.replace("-", "").take(6).uppercase()}" }
    val capModeEnum: CapMode get() = CapMode.entries.firstOrNull { it.name == capMode } ?: CapMode.DYNAMIC
    val salesRegimeEnum: SalesRegime get() = SalesRegime.entries.firstOrNull { it.name == salesRegime } ?: SalesRegime.CONDITIONAL
    val permittedDrawIds: List<String> get() = permittedDrawIdsCsv.split(",").filter { it.isNotBlank() }
    val receiptIconEnum: BoothReceiptIcon get() = BoothReceiptIcon.entries.firstOrNull { it.name == receiptIconKey } ?: BoothReceiptIcon.STORE
    val drawSalesLimitsMap: Map<String, Double> get() = parseDrawSalesLimitsCsv(drawSalesLimitsCsv)

    /** Returns the local sales cap assigned to [drawId] on this booth (falling back to [salesLimit] for legacy booths). */
    fun localSalesCapForDraw(drawId: String): Double {
        return drawSalesLimitsMap[drawId]?.takeIf { it > 0.0 } ?: salesLimit
    }

    companion object {
        fun parseDrawSalesLimitsCsv(csv: String): Map<String, Double> {
            if (csv.isBlank()) return emptyMap()
            return csv.split(",")
                .mapNotNull { entry ->
                    val sepIdx = entry.lastIndexOf(':')
                    if (sepIdx <= 0) return@mapNotNull null
                    val drawId = entry.substring(0, sepIdx).trim()
                    val cap = entry.substring(sepIdx + 1).trim().toDoubleOrNull()
                    if (drawId.isNotBlank() && cap != null && cap > 0.0) drawId to cap else null
                }
                .toMap()
        }

        fun encodeDrawSalesLimitsCsv(limits: Map<String, Double>): String {
            return limits.entries
                .filter { it.key.isNotBlank() && it.value > 0.0 }
                .joinToString(",") { "${it.key.trim()}:${it.value}" }
        }
    }
}

@Entity(tableName = "promotions")
data class PromotionEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val title: String,
    val description: String,
    val targetBoothId: String,
    val isActive: Boolean = true,
    val sellerPrintEnabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val sellerId: String,
    val uniqueCode: String, // e.g., CL-4821 (auto-generated, globally unique)
    val nameEnc: String,
    val phoneEnc: String,
    val referralCode: String = "",
    val referredByCode: String = "",
    val loyaltyPoints: Int = 0,
    val totalSpent: Double = 0.0,
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val createdByBoothId: String = "",
    val createdByBoothCode: String = "",
    val createdByBoothName: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "ticket_sales",
    indices = [
        Index(name = "idx_ticket_sales_tenant_draw_created", value = ["tenantId", "drawId", "createdAt"]),
        Index(name = "idx_ticket_sales_folio", value = ["ticketFolioUuid"]),
        Index(name = "idx_ticket_sales_qr", value = ["qrCodeHash"]),
        Index(name = "idx_ticket_sales_booth_shift", value = ["boothId", "shiftState"]),
        Index(name = "idx_ticket_sales_seller_created", value = ["sellerId", "createdAt"])
    ]
)
data class TicketSaleEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val ticketFolioUuid: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val drawId: String,
    val boothId: String,
    val boothCode: String = "",
    val boothName: String = "",
    val sellerId: String,
    val customerId: String? = null,
    val customerCode: String = "",
    val customerNameEnc: String,
    val customerPhoneEnc: String,
    val number: String,
    val amount: Double,
    val currency: String = CurrencyCode.NIO.name,
    val paymentMethod: String,
    val qrCodeHash: String,
    val physicalPrinted: Boolean,
    val shiftState: String = ShiftAccountingState.ACTIVE_TRANSIT.name,
    val isOfflineQueued: Boolean = false,
    val isTamperedOffline: Boolean = false,
    val isVoided: Boolean = false,
    val reprintCount: Int = 0,
    val isPrizePaid: Boolean = false,
    val prizePaidAt: Long? = null,
    val declaredWinningNumber: String? = null,
    val prizeAmount: Double = 0.0,
    val prizePaidAmount: Double = 0.0,
    val prizePaidByUserId: String = "",
    val prizePaidByName: String = "",
    val prizePaidByRole: String = "",
    val prizePaidNote: String = "",
    val prizePayoutStatus: String = PrizePayoutStatus.NONE.name,
    val royaltyCode: String = "",
    val isLoyaltyFreeTicket: Boolean = false,
    val originalPrinted: Boolean = false,
    val originalPrintedAt: Long? = null,
    val lastPrintError: String = "",
    val printAttemptCount: Int = 0,
    val isPrizeReclaimedByAdmin: Boolean = false,
    val prizeReclaimedStatus: String = "",
    val prizeReclaimedByAdminName: String = "",
    val prizeReclaimedInvoiceFolio: String = "",
    val prizeReclaimedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val paymentEnum: PaymentMethod get() = PaymentMethod.entries.firstOrNull { it.name == paymentMethod } ?: PaymentMethod.CASH
    val shiftStateEnum: ShiftAccountingState get() = ShiftAccountingState.entries.firstOrNull { it.name == shiftState } ?: ShiftAccountingState.ACTIVE_TRANSIT
    val currencyEnum: CurrencyCode get() = CurrencyCode.entries.firstOrNull { it.name == currency } ?: CurrencyCode.NIO
    val prizePayoutStatusEnum: PrizePayoutStatus
        get() = PrizePayoutStatus.entries.firstOrNull { it.name == prizePayoutStatus }
            ?: if (isPrizePaid) PrizePayoutStatus.PAID else PrizePayoutStatus.NONE

    /** Regla General: solo se puede cambiar el estado si el número ganador está en Pendiente de Pago. */
    val canChangeWinningPayoutStatus: Boolean
        get() = !isVoided && !isPrizePaid && prizePayoutStatusEnum.canChangeWinningNumberStatus()

    /** True while this line is validated & reserved in real time inside an open digital POS invoice prior to "Cobrar y Emitir". */
    val isPosDraft: Boolean
        get() = qrCodeHash.startsWith(POS_DRAFT_QR_PREFIX)

    companion object {
        const val POS_DRAFT_QR_PREFIX = "DRAFT-POS-"
    }
}

@Entity(tableName = "cash_handovers")
data class CashHandoverEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val fromUserId: String,
    val fromUserName: String,
    val toRole: String,
    val type: String, // HandoverType.name
    val currency: String = CurrencyCode.NIO.name,
    val exchangeRateApplied: Double = 1.0,
    val grossAmount: Double,
    val boothDeductions: Double,
    val substituteExpenses: Double,
    val supplyUtilityDeductions: Double = 0.0,
    val pendingPrizesAmount: Double = 0.0,
    val pendingPrizesTicketCount: Int = 0,
    val netAmount: Double,
    val notesEnc: String,
    val digitalSignatureHash: String = "",
    val status: String = ApprovalStatus.LOCKED_PENDING.name,
    val approvedByUserId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val typeEnum: HandoverType get() = HandoverType.entries.firstOrNull { it.name == type } ?: HandoverType.ADMIN_TO_CASHIER
    val statusEnum: ApprovalStatus get() = ApprovalStatus.entries.firstOrNull { it.name == status } ?: ApprovalStatus.LOCKED_PENDING
    val currencyEnum: CurrencyCode get() = CurrencyCode.entries.firstOrNull { it.name == currency } ?: CurrencyCode.NIO
}

@Entity(tableName = "cashier_expenses")
data class CashierExpenseEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val cashierId: String,
    val cashierName: String,
    val category: String, // "SUPPLY" or "UTILITY"
    val description: String,
    val invoiceRef: String,
    val amount: Double,
    val currency: String = CurrencyCode.NIO.name,
    val deductedInHandover: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "supply_inventory")
data class SupplyInventoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val boothId: String, // "WAREHOUSE" or specific boothId
    val boothName: String,
    val itemName: String,
    val category: String, // "PAPER_58MM", "PAPER_80MM", "TERMINAL", "PRINTER", "SUPPLIES"
    val stockQty: Int,
    val assignedRollsQty: Int = 0,
    val lowStockThreshold: Int = 5,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "substitute_shifts")
data class SubstituteShiftEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val rotatorId: String,
    val rotatorName: String,
    val absentSellerId: String,
    val absentSellerName: String,
    val boothId: String,
    val boothName: String,
    val shiftName: String,
    val shiftWageAmount: Double,
    val durationMinutes: Int,
    val foodExpense: Double = 0.0,
    val viaticosExpense: Double = 0.0,
    val transportExpense: Double = 0.0,
    val expensesClaimedInCashier: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    val totalLogisticalExpenses: Double get() = foodExpense + viaticosExpense + transportExpense
}

@Entity(tableName = "attendance_logs")
data class AttendanceLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val userId: String,
    val userName: String,
    val userRole: String,
    val checkInTs: Long,
    val checkOutTs: Long? = null,
    val biometricVerified: Boolean = true,
    val punctualityStatus: String = "A TIEMPO"
)

@Entity(tableName = "performance_evals")
data class PerformanceEvalEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val userId: String,
    val userName: String,
    val productivityScore: Int, // 0..100
    val punctualityScore: Int, // 0..100
    val goalAttainmentPct: Int, // 0..150
    val notes: String,
    val evaluatedBy: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "payroll_receipts")
data class PayrollReceiptEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val employeeId: String,
    val employeeName: String,
    val employeeRole: String,
    val paidByRole: String,
    val periodLabel: String,
    val drawScopeKey: String,
    val daysWorked: Int,
    val baseSalary: Double,
    val commissions: Double,
    val shiftDeductions: Double,
    val substituteCredits: Double,
    val holidayAndBonus: Double,
    val vacationAccrual: Double,
    val aguinaldoAccrual: Double,
    val severanceAccrual: Double,
    val loanCapitalDeduction: Double,
    val loanInterestDeduction: Double,
    val netPayable: Double,
    val status: String = PayrollStatus.PENDING_APPROVAL.name,
    val approvedByUserId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    val statusEnum: PayrollStatus get() = PayrollStatus.entries.firstOrNull { it.name == status } ?: PayrollStatus.PENDING_APPROVAL
}

@Entity(tableName = "internal_loans")
data class InternalLoanEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val administratorId: String = "",
    val employeeId: String,
    val employeeName: String,
    val principalAmount: Double,
    val interestRatePct: Double,
    val totalInstallments: Int,
    val remainingBalance: Double,
    val installmentCapital: Double,
    val installmentInterest: Double,
    val status: String = ApprovalStatus.LOCKED_PENDING.name,
    val approvedByUserId: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val folioNumber: String = "",
    val paymentFrequency: String = LoanPaymentFrequency.BIWEEKLY.name,
    val repaymentMode: String = LoanRepaymentMode.AMORTIZED.name,
    val durationPeriods: Int = 0,
    val totalCapitalPaid: Double = 0.0,
    val totalInterestPaid: Double = 0.0,
    val lastPaymentAt: Long? = null,
    val notes: String = ""
) {
    val statusEnum: ApprovalStatus get() = ApprovalStatus.entries.firstOrNull { it.name == status } ?: ApprovalStatus.LOCKED_PENDING

    val frequencyEnum: LoanPaymentFrequency
        get() = LoanPaymentFrequency.entries.firstOrNull { it.name == paymentFrequency }
            ?: LoanPaymentFrequency.BIWEEKLY

    val repaymentModeEnum: LoanRepaymentMode
        get() = LoanRepaymentMode.entries.firstOrNull { it.name == repaymentMode }
            ?: LoanRepaymentMode.AMORTIZED

    val effectiveDurationPeriods: Int
        get() = if (durationPeriods > 0) durationPeriods else totalInstallments.coerceAtLeast(1)

    val displayFolio: String
        get() = folioNumber.ifBlank { "PREST-${id.take(6).uppercase()}" }

    val hasAnyMovement: Boolean
        get() = totalCapitalPaid > 0.005 || totalInterestPaid > 0.005 || lastPaymentAt != null

    val isSettled: Boolean
        get() = statusEnum == ApprovalStatus.APPROVED && remainingBalance <= 0.01

    val isActiveOutstanding: Boolean
        get() = statusEnum == ApprovalStatus.APPROVED && remainingBalance > 0.01

    val isWithoutMovements: Boolean
        get() = isActiveOutstanding && !hasAnyMovement

    val periodicDeductionAmount: Double
        get() = if (!isActiveOutstanding) {
            0.0
        } else if (repaymentModeEnum == LoanRepaymentMode.INTEREST_ONLY) {
            installmentInterest.coerceAtLeast(0.0)
        } else {
            (installmentCapital + installmentInterest).coerceAtMost(remainingBalance)
        }
}

@Entity(tableName = "fraud_alerts")
data class FraudAnomalyAlertEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val boothId: String,
    val sellerId: String,
    val severity: String, // "MEDIUM", "HIGH", "CRITICAL"
    val category: String, // "VOID_SPIKE", "OFFLINE_TAMPER", "CASH_THRESHOLD", "RISK_CAP"
    val message: String,
    val isResolved: Boolean = false,
    val resolvedByOwner: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "maintenance_logs")
data class SystemMaintenanceLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val operation: String, // "ARCHIVE_6M", "CACHE_PURGE", "DB_REINDEX", "INTEGRITY_CHECK", "DIAGNOSTIC_LOG"
    val summary: String,
    val affectedCount: Int,
    val checksumHash: String,
    val actorName: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val actorUserId: String,
    val actorName: String,
    val actorRole: String,
    val action: String,
    val entityType: String,
    val entityId: String,
    val detailsEnc: String,
    val integrityHash: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Corporate Internal Caja payment status for finished draws that recorded sales:
 * - [PENDING_CAJA_PAYMENT]: "Pendiente de pagar a Caja" — assigned automatically once an internal
 *   corporate draw with sales finishes its cutoff time. Remains unchanged even after the
 *   Administrator collects the money from the Seller; only changes when the Administrator
 *   delivers the money to the Caja department.
 * - [PAID_TO_CAJA]: "Pagado a Caja" — set ONLY once the Administrator delivers the money for this
 *   draw to the Caja department.
 * - [NOT_APPLICABLE]: External rental draws (separate external accounting).
 */
enum class CajaDrawPaymentStatus(val labelEs: String, val shortLabelEs: String) {
    PENDING_CAJA_PAYMENT("Pendiente de pagar a Caja", "Pend. Pagar a Caja"),
    PAID_TO_CAJA("Pagado a Caja", "Pagado a Caja"),
    NOT_APPLICABLE("No aplica (Externo)", "Externo")
}

/**
 * Persistent snapshot of a finished draw shift for a Seller or Rotator who recorded valid sales (> 0).
 * Captures draw ID, raffle name, booth name, administrator, seller/rotator, total sold,
 * winning number, equivalent prize, Admin collection status (COLLECTED / PENDING),
 * and internal corporate Caja payment status (PENDING_CAJA_PAYMENT / PAID_TO_CAJA).
 */
@Entity(tableName = "finished_draw_records")
data class FinishedDrawRecordEntity(
    @PrimaryKey val id: String, // Deterministic: "${drawId}_${boothId}_${sellerId}_${shiftDayKey}"
    val tenantId: String,
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val cutoffTime: String,
    val payoutMultiplier: Double,
    val raffleName: String,
    val boothId: String,
    val boothName: String,
    val adminId: String,
    val adminName: String,
    val sellerId: String,
    val sellerName: String,
    val sellerRole: String, // UserRole.SELLER.name or UserRole.ROTATOR.name
    val shiftDayKey: String, // yyyy-MM-dd
    val shiftDateMillis: Long,
    val totalSold: Double,
    val playCount: Int,
    val winningNumber: String? = null,
    val equivalentPrize: Double = 0.0,
    val winningPlayCount: Int = 0,
    val collectionStatus: String = "PENDING", // "COLLECTED" or "PENDING" (Seller -> Admin)
    val cajaPaymentStatus: String = CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name, // Admin -> Caja (Internal Corporate)
    val paidToCajaAt: Long? = null,
    val finalizedAt: Long = System.currentTimeMillis()
) {
    val isCollected: Boolean get() = collectionStatus == "COLLECTED"
    val sellerRoleEnum: UserRole get() = UserRole.entries.firstOrNull { it.name == sellerRole } ?: UserRole.SELLER
    val isInternalCorporate: Boolean get() = tenantId == com.example.security.SecurityConstants.TENANT_INTERNAL
    val cajaPaymentStatusEnum: CajaDrawPaymentStatus
        get() = if (!isInternalCorporate) {
            CajaDrawPaymentStatus.NOT_APPLICABLE
        } else {
            CajaDrawPaymentStatus.entries.firstOrNull { it.name == cajaPaymentStatus }
                ?: CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT
        }
    val isPaidToCaja: Boolean get() = isInternalCorporate && cajaPaymentStatusEnum == CajaDrawPaymentStatus.PAID_TO_CAJA
    val isPendingCajaPayment: Boolean get() = isInternalCorporate && cajaPaymentStatusEnum == CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT
}

/**
 * Automatic daily registry of every draw declared/configured by Owner or Management.
 * Each calendar day, the system automatically creates one entry per draw with the current date
 * and a unique daily identifier (e.g., SRT-20261126-A1B2) so Owner & Management can inspect
 * the complete historical log of daily draws and their corporate Caja payment status.
 */
@Entity(tableName = "daily_draw_registry")
data class DailyDrawRegistryEntity(
    @PrimaryKey val id: String, // Deterministic: "${drawId}_${drawDateKey}"
    val dailyIdentifier: String, // Unique readable daily ID: "SRT-YYYYMMDD-XXXX"
    val tenantId: String,
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val cutoffTime: String,
    val payoutMultiplier: Double,
    val maxTotalRiskCap: Double,
    val drawDateKey: String, // yyyy-MM-dd
    val drawDateMillis: Long, // Start of day epoch millis
    val winningNumber: String? = null,
    val declaredByUserId: String? = null,
    val declaredByName: String? = null,
    val status: String = "ACTIVO", // "ACTIVO", "CERRADO", "DECLARADO"
    val cajaPaymentStatus: String = "", // "" (active/no sales), "PENDING_CAJA_PAYMENT", "PAID_TO_CAJA"
    val paidToCajaAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isInternalCorporate: Boolean get() = tenantId == com.example.security.SecurityConstants.TENANT_INTERNAL
    val cajaPaymentStatusEnum: CajaDrawPaymentStatus?
        get() = when {
            !isInternalCorporate -> null
            cajaPaymentStatus == CajaDrawPaymentStatus.PAID_TO_CAJA.name -> CajaDrawPaymentStatus.PAID_TO_CAJA
            cajaPaymentStatus == CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name -> CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT
            else -> null
        }
    val isPendingCajaPayment: Boolean get() = cajaPaymentStatusEnum == CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT
    val isPaidToCaja: Boolean get() = cajaPaymentStatusEnum == CajaDrawPaymentStatus.PAID_TO_CAJA
}

/**
 * Notification sent to internal Administrators whenever the Owner modifies the winning number
 * of a draw on a specific date. Captures the modified draw name, date, winning number change,
 * how many of that Administrator's seller/rotator draws were modified (status == PENDING),
 * and how many were skipped because their status was different from Pendiente de Cobro.
 */
@Entity(tableName = "admin_draw_modification_notifications")
data class AdminDrawModificationNotificationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val adminId: String,
    val adminName: String,
    val drawId: String,
    val dailyIdentifier: String = "",
    val drawName: String,
    val drawColorHex: Long,
    val drawDateKey: String, // yyyy-MM-dd
    val drawDateMillis: Long,
    val previousWinningNumber: String? = null,
    val newWinningNumber: String,
    val modifiedCount: Int,
    val skippedNonPendingCount: Int,
    val modifiedByOwnerId: String,
    val modifiedByOwnerName: String,
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Full persistent log of every Draw creation ("CREADO") and modification ("MODIFICADO").
 * Captures complete configuration parameters, actor identity/role, timestamp, and previous values on edits.
 */
@Entity(tableName = "draw_change_history")
data class DrawChangeHistoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val drawId: String,
    val actionType: String, // "CREADO" or "MODIFICADO"
    val actorUserId: String,
    val actorName: String,
    val actorRole: String,
    val drawName: String,
    val colorHex: Long,
    val cutoffTime: String,
    val payoutMultiplier: Double,
    val maxTotalRiskCap: Double,
    val maxRestrictedPerBuyer: Double,
    val previousDrawName: String? = null,
    val previousCutoffTime: String? = null,
    val previousPayoutMultiplier: Double? = null,
    val previousMaxTotalRiskCap: Double? = null,
    val previousMaxRestrictedPerBuyer: Double? = null,
    val previousColorHex: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Full persistent log of every Booth ("Puesto") creation ("CREADO") and modification ("MODIFICADO").
 * Captures complete booth configuration, actor identity/role, timestamp, and previous values on edits.
 */
@Entity(tableName = "booth_change_history")
data class BoothChangeHistoryEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val boothId: String,
    val adminId: String,
    val actionType: String, // "CREADO" or "MODIFICADO"
    val actorUserId: String,
    val actorName: String,
    val actorRole: String,
    val raffleName: String,
    val boothName: String,
    val location: String,
    val assignedSellerName: String,
    val salesLimit: Double,
    val permittedDrawNames: String,
    val capModeLabel: String,
    val salesRegimeLabel: String,
    val physicalPrintEnabled: Boolean,
    val isSuspended: Boolean,
    val previousRaffleName: String? = null,
    val previousBoothName: String? = null,
    val previousLocation: String? = null,
    val previousAssignedSellerName: String? = null,
    val previousSalesLimit: Double? = null,
    val previousPermittedDrawNames: String? = null,
    val previousCapModeLabel: String? = null,
    val previousSalesRegimeLabel: String? = null,
    val previousPhysicalPrintEnabled: Boolean? = null,
    val previousIsSuspended: Boolean? = null,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Persistent report entry saved whenever a ticket is deleted/voided while its draw is still active.
 * Captures booth unique ID & name, draw & date, original seller & role, deleter user & role,
 * numbers count, itemized numbers summary, total value, deletion reason, and timestamps.
 */
@Entity(tableName = "deleted_ticket_reports")
data class DeletedTicketReportEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val ticketFolioUuid: String,
    val shortTicketId: String,
    val qrCodeHash: String,
    val boothId: String,
    val boothCode: String,
    val boothName: String,
    val drawId: String,
    val drawName: String,
    val drawDateKey: String, // yyyy-MM-dd
    val originalSellerId: String,
    val originalSellerName: String,
    val originalSellerRole: String, // UserRole.name
    val deletedByUserId: String,
    val deletedByName: String,
    val deletedByRole: String, // UserRole.name
    val numbersCount: Int,
    val numbersSummary: String,
    val totalAmount: Double,
    val currency: String = CurrencyCode.NIO.name,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val reason: String = "",
    val originalSoldAt: Long,
    val deletedAt: Long = System.currentTimeMillis()
) {
    val originalSellerRoleEnum: UserRole
        get() = UserRole.entries.firstOrNull { it.name == originalSellerRole } ?: UserRole.SELLER
    val deletedByRoleEnum: UserRole
        get() = UserRole.entries.firstOrNull { it.name == deletedByRole } ?: UserRole.SELLER
}

/**
 * Persistent sales/payout record created or modified to "Pendiente de Pago" (PENDING_PAYOUT)
 * for every Internal System winning number line matching the draw and date when Owner or
 * Management assigns or modifies a winning number.
 */
@Entity(tableName = "winning_number_sales")
data class WinningNumberSaleEntity(
    @PrimaryKey val id: String, // Deterministic: "${drawId}_${drawDateKey}_${ticketSaleId}"
    val tenantId: String,
    val ticketSaleId: String,
    val ticketFolioUuid: String,
    val qrCodeHash: String,
    val drawId: String,
    val drawName: String,
    val drawDateKey: String, // yyyy-MM-dd
    val drawDateMillis: Long,
    val boothId: String,
    val boothCode: String,
    val boothName: String,
    val sellerId: String,
    val sellerName: String,
    val sellerRole: String,
    val winningNumber: String,
    val betAmount: Double,
    val payoutMultiplier: Double,
    val prizeAmount: Double,
    val payoutStatus: String = PrizePayoutStatus.PENDING_PAYOUT.name,
    val paidAt: Long? = null,
    val paidByUserId: String = "",
    val paidByName: String = "",
    val paidByRole: String = "",
    val paidNote: String = "",
    val isPrizeReclaimedByAdmin: Boolean = false,
    val prizeReclaimedStatus: String = "",
    val prizeReclaimedByAdminName: String = "",
    val prizeReclaimedInvoiceFolio: String = "",
    val prizeReclaimedAt: Long? = null,
    val saleCreatedAt: Long,
    val updatedAt: Long = System.currentTimeMillis()
) {
    val payoutStatusEnum: PrizePayoutStatus
        get() = PrizePayoutStatus.entries.firstOrNull { it.name == payoutStatus } ?: PrizePayoutStatus.PENDING_PAYOUT

    /** Regla General: solo se puede cambiar el estado si el número ganador está en Pendiente de Pago. */
    val canChangePayoutStatus: Boolean
        get() = payoutStatusEnum.canChangeWinningNumberStatus()
}

/**
 * Persistent executive winning summary record for Owner & Management per (date + draw).
 * Captures:
 * - Quantity of winning tickets (distinct winning ticket folios) for that date & draw
 * - Total prize sum
 * - Quantity of Internal System booths that sold the winning number
 * - Total quantity of Internal System booths
 */
@Entity(tableName = "executive_winning_draw_summaries")
data class ExecutiveWinningDrawSummaryEntity(
    @PrimaryKey val id: String, // Deterministic: "${drawId}_${drawDateKey}"
    val tenantId: String,
    val dailyIdentifier: String = "",
    val drawId: String,
    val drawName: String,
    val drawColorHex: Long,
    val cutoffTime: String,
    val drawDateKey: String, // yyyy-MM-dd
    val drawDateMillis: Long,
    val winningNumber: String,
    val payoutMultiplier: Double,
    val winningTicketCount: Int,
    val winningPlayLinesCount: Int,
    val pendingPayoutTicketCount: Int,
    val totalWinningBetAmount: Double,
    val totalPrizeAmount: Double,
    val internalBoothsWithWinnerCount: Int,
    val totalInternalBoothsCount: Int,
    val updatedByUserId: String,
    val updatedByName: String,
    val updatedByRole: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Manual temporary assignment created by an Administrator so a Rotator/Substitute user
 * can sell in a specific booth for either a single draw or all booth draws, strictly within
 * specific dates [startDateKey..endDateKey]. Once validity expires, the booth automatically
 * reverts to its permanent titular seller ([previousSellerId]).
 */
@Entity(tableName = "rotator_booth_assignments")
data class RotatorBoothAssignmentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val adminId: String,
    val adminName: String,
    val boothId: String,
    val boothCode: String = "",
    val boothName: String,
    val previousSellerId: String,
    val previousSellerName: String,
    val rotatorId: String,
    val rotatorName: String,
    val allDraws: Boolean,
    val targetDrawIdsCsv: String,
    val targetDrawNames: String,
    val startDateKey: String, // yyyy-MM-dd
    val endDateKey: String,   // yyyy-MM-dd
    val ratePerDraw: Double = 0.0,
    val status: String = STATUS_ACTIVE, // "ACTIVE", "COMPLETED", "CANCELLED"
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null
) {
    val targetDrawIds: List<String>
        get() = targetDrawIdsCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }

    val isActiveStatus: Boolean get() = status == STATUS_ACTIVE
    val isCompletedStatus: Boolean get() = status == STATUS_COMPLETED
    val isCancelledStatus: Boolean get() = status == STATUS_CANCELLED

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_COMPLETED = "COMPLETED"
        const val STATUS_CANCELLED = "CANCELLED"
    }
}

/**
 * Persistent HR/RRHH ledger row recording every draw shift NOT worked by a booth's titular
 * Seller because a Rotator was manually assigned to cover that booth/draw/date.
 * Used by RRHH to:
 * 1) Calculate salary deductions for the Seller's non-worked shifts, and
 * 2) Calculate earnings generated by the Rotator based on actual draws sold.
 */
@Entity(tableName = "seller_non_worked_shifts")
data class SellerNonWorkedShiftEntity(
    @PrimaryKey val id: String, // Deterministic: "${assignmentId}_${drawId}_${shiftDateKey}"
    val tenantId: String,
    val assignmentId: String,
    val adminId: String,
    val boothId: String,
    val boothCode: String = "",
    val boothName: String,
    val sellerId: String,
    val sellerName: String,
    val rotatorId: String,
    val rotatorName: String,
    val drawId: String,
    val drawName: String,
    val cutoffTime: String,
    val shiftDateKey: String, // yyyy-MM-dd
    val shiftDateMillis: Long,
    val sellerShiftWageDeduction: Double = 0.0,
    val rotatorRatePerDraw: Double = 0.0,
    val rotatorSalesTotal: Double = 0.0,
    val rotatorTicketCount: Int = 0,
    val rotatorSoldInDraw: Boolean = false,
    val rotatorEarnedAmount: Double = 0.0,
    val status: String = STATUS_SCHEDULED, // "PROGRAMADO", "CUBIERTO", "EXPIRADO_SIN_VENTA", "CANCELADO"
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isCancelled: Boolean get() = status == STATUS_CANCELLED

    companion object {
        const val STATUS_SCHEDULED = "PROGRAMADO"
        const val STATUS_COVERED = "CUBIERTO"
        const val STATUS_EXPIRED_NO_SALES = "EXPIRADO_SIN_VENTA"
        const val STATUS_CANCELLED = "CANCELADO"
    }
}

/**
 * Per-booth thermal paper roll inventory & minimum threshold configuration declared by the Administrator.
 * Stores roll dimensions in CM (width x length per roll), assigned rolls count, minimum rolls alert
 * threshold, total assigned paper in cm, and cumulative printed consumption in cm.
 */
@Entity(tableName = "booth_paper_roll_configs")
data class BoothPaperRollConfigEntity(
    @PrimaryKey val boothId: String,
    val tenantId: String,
    val adminId: String,
    val boothCode: String = "",
    val boothName: String,
    val rollWidthCm: Double = 5.8,
    val rollLengthCm: Double = 3000.0,
    val assignedRollsCount: Int = 0,
    val minRollsThreshold: Double = 1.0,
    val totalAssignedCm: Double = 0.0,
    val totalConsumedCm: Double = 0.0,
    val unitCostPerRoll: Double = 0.0,
    val paperTypeDetail: String = "",
    val lastRestockedAt: Long = System.currentTimeMillis(),
    val lastRestockedByUserId: String = "",
    val lastRestockedByName: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * Granular ledger row saved every time a physical ticket, reprint, report, or test receipt is printed
 * in the Sales department, recording exact paper length consumed in cm and remaining stock afterward.
 */
@Entity(tableName = "paper_roll_consumption_logs")
data class PaperRollConsumptionLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val adminId: String,
    val boothId: String,
    val boothCode: String = "",
    val boothName: String,
    val sellerId: String,
    val sellerName: String,
    val documentType: String, // "BOLETO_ORIGINAL", "REIMPRESION", "REPORTE", "PRUEBA"
    val referenceId: String = "",
    val description: String = "",
    val printedCm: Double,
    val copiesCount: Int = 1,
    val remainingCmAfter: Double = 0.0,
    val remainingRollsAfter: Double = 0.0,
    val triggeredEmergencyAlert: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val DOC_ORIGINAL_TICKET = "BOLETO_ORIGINAL"
        const val DOC_REPRINT = "REIMPRESION"
        const val DOC_REPORT = "REPORTE"
        const val DOC_TEST_PRINT = "PRUEBA"
    }
}

/**
 * Batch of thermal paper rolls assigned by the Cashier/Treasury department (Caja) to an Administrator,
 * including exact dimensions, paper details, unit cost per roll (for internal corporate operating
 * expense evaluation), and remaining stock available for the Administrator to distribute to booths.
 */
@Entity(tableName = "admin_paper_roll_assignments")
data class AdminPaperRollAssignmentEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val adminId: String,
    val adminName: String,
    val isExternalAdmin: Boolean = false,
    val assignedByUserId: String,
    val assignedByName: String,
    val assignedByRole: String,
    val rollWidthCm: Double = 5.8,
    val rollLengthCm: Double = 3000.0,
    val paperTypeDetail: String = "",
    val quantityRolls: Int,
    val distributedRolls: Int = 0,
    val unitCostPerRoll: Double = 0.0,
    val totalCost: Double = 0.0,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val remainingRollsToDistribute: Int
        get() = (quantityRolls - distributedRolls).coerceAtLeast(0)

    val remainingStockCost: Double
        get() = remainingRollsToDistribute * unitCostPerRoll

    val distributedStockCost: Double
        get() = distributedRolls * unitCostPerRoll
}

/**
 * Audit & inventory log recording every distribution of thermal paper rolls from an Administrator's
 * Caja-assigned stock into a specific Booth.
 */
@Entity(tableName = "admin_paper_roll_distributions")
data class AdminPaperRollDistributionLogEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val assignmentId: String = "",
    val adminId: String,
    val adminName: String,
    val boothId: String,
    val boothCode: String = "",
    val boothName: String,
    val quantityRolls: Int,
    val rollWidthCm: Double = 5.8,
    val rollLengthCm: Double = 3000.0,
    val unitCostPerRoll: Double = 0.0,
    val totalCost: Double = 0.0,
    val paperTypeDetail: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

enum class UtileriaItemType(val labelEs: String) {
    ROLLOS("Rollos"),
    RENTA("Renta"),
    RECARGA("Recarga"),
    MARCADORES("Marcadores"),
    BOLSAS("Bolsas"),
    PIZARRA("Pizarra"),
    BAJILLA("Bujía"),
    EXTENSION("Extensión"),
    SILLA("Silla"),
    MESA("Mesa"),
    IMPRESORA("Impresora")
}

/**
 * Persistent table recording operating utility expenses (Utilería) logged by a Commission-based
 * Administrator per booth and date, used to evaluate spending by date range against total
 * operating expense commission generated across all of their assigned booths.
 */
@Entity(tableName = "admin_utileria_expenses")
data class AdminUtileriaExpenseEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val tenantId: String,
    val adminId: String,
    val adminName: String,
    val boothId: String,
    val boothCode: String = "",
    val boothName: String,
    val expenseDateKey: String,
    val expenseDateMillis: Long,
    val itemType: String,
    val amount: Double,
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val itemTypeEnum: UtileriaItemType
        get() = UtileriaItemType.entries.firstOrNull { it.name == itemType } ?: UtileriaItemType.ROLLOS
}
