package com.example.data.local

import androidx.room.Entity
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
    val operationalExpensePct: Double = 3.0,
    val compensationType: String = CompensationType.PERCENTAGE.name,
    val commissionPct: Double = 10.0,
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
    val createdAt: Long = System.currentTimeMillis()
) {
    val roleEnum: UserRole get() = UserRole.entries.firstOrNull { it.name == role } ?: UserRole.SELLER
    val compEnum: CompensationType get() = CompensationType.entries.firstOrNull { it.name == compensationType } ?: CompensationType.PERCENTAGE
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
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "number_rules", primaryKeys = ["drawId", "number"])
data class NumberRuleEntity(
    val drawId: String,
    val tenantId: String,
    val number: String, // "00".."99"
    val isRestricted: Boolean = false,
    val customCap: Double? = null
)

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
    val isSuspended: Boolean = false,
    val isExternalRental: Boolean = false,
    val externalCompanyName: String = "",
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
    val uniqueCode: String, // e.g., CLI-4821
    val nameEnc: String,
    val phoneEnc: String,
    val referralCode: String, // e.g., REF-4821
    val referredByCode: String = "",
    val loyaltyPoints: Int = 0,
    val totalSpent: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "ticket_sales")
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
    val createdAt: Long = System.currentTimeMillis()
) {
    val statusEnum: ApprovalStatus get() = ApprovalStatus.entries.firstOrNull { it.name == status } ?: ApprovalStatus.LOCKED_PENDING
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
 * Persistent snapshot of a finished draw shift for a Seller or Rotator who recorded valid sales (> 0).
 * Captures draw ID, raffle name, booth name, administrator, seller/rotator, total sold,
 * winning number, equivalent prize, and collection status (COLLECTED / PENDING).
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
    val collectionStatus: String = "PENDING", // "COLLECTED" or "PENDING"
    val finalizedAt: Long = System.currentTimeMillis()
) {
    val isCollected: Boolean get() = collectionStatus == "COLLECTED"
    val sellerRoleEnum: UserRole get() = UserRole.entries.firstOrNull { it.name == sellerRole } ?: UserRole.SELLER
}

/**
 * Automatic daily registry of every draw declared/configured by Owner or Management.
 * Each calendar day, the system automatically creates one entry per draw with the current date
 * and a unique daily identifier (e.g., SRT-20261126-A1B2) so Owner & Management can inspect
 * the complete historical log of daily draws.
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
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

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






