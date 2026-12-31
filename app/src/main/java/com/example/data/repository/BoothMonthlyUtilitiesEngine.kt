package com.example.data.repository

import com.example.data.local.*
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.round

data class BoothMonthlyUtilityStatus(
    val booth: BoothEntity,
    val sellerName: String,
    val configuredRent: Double,
    val rentPayment: CollectionInvoiceDiscountEntity?,
    val configuredElectricity: Double,
    val electricityPayment: CollectionInvoiceDiscountEntity?
) {
    val isRentPaid: Boolean get() = rentPayment != null
    val isElectricityPaid: Boolean get() = electricityPayment != null
    val rentPaidAmount: Double get() = rentPayment?.amount ?: 0.0
    val electricityPaidAmount: Double get() = electricityPayment?.amount ?: 0.0
    val totalConfigured: Double get() = configuredRent + configuredElectricity
    val totalPaid: Double get() = rentPaidAmount + electricityPaidAmount
    val isFullyPaid: Boolean get() = isRentPaid && isElectricityPaid
}

data class MonthlyPaymentHistoryRow(
    val yearMonthKey: String,
    val shortLabelEs: String,
    val fullLabelEs: String,
    val rentPaid: Double,
    val electricityPaid: Double,
    val totalPaid: Double,
    val paymentsCount: Int
)

data class AdminMonthlyPaymentsDashboard(
    val yearMonthKey: String,
    val monthLabelEs: String,
    val dateRangeLabelEs: String,
    val daysInMonth: Int,
    val admin: UserEntity,
    val isCommissionAdmin: Boolean,
    val operationalExpensePct: Double,
    val monthlyTotalSales: Double,
    val monthlyOperationalCommission: Double,
    val operationalConsumptionPct: Double,
    val remainingOperationalCommission: Double,
    val totalRentConfigured: Double,
    val totalRentPaid: Double,
    val totalElectricityConfigured: Double,
    val totalElectricityPaid: Double,
    val totalConfigured: Double,
    val totalPaid: Double,
    val rentPaidCount: Int,
    val electricityPaidCount: Int,
    val fullyPaidBoothsCount: Int,
    val totalBoothsCount: Int,
    val boothRows: List<BoothMonthlyUtilityStatus>,
    val historyRows: List<MonthlyPaymentHistoryRow>
)

/**
 * Single source of truth for the monthly (01–30/31) local Rent (Alquiler) and Electricity (Energía)
 * payment rule shared by Sellers, Administrators, and the Administrator "Pagos" dashboard.
 */
object BoothMonthlyUtilitiesEngine {

    const val ADMIN_MONTHLY_UTILITY_PAYMENT_INVOICE_ID = "ADMIN_MONTHLY_UTILITY_PAY"
    const val ADMIN_MONTHLY_UTILITY_PAYMENT_FOLIO_PREFIX = "PAG-LOC"
    const val AUDIT_ACTION_ADMIN_MONTHLY_UTILITY_PAID = "ADMIN_MONTHLY_UTILITY_PAID"

    private val SPANISH_MONTHS = arrayOf(
        "Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio",
        "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"
    )
    private val SPANISH_MONTHS_SHORT = arrayOf(
        "Ene", "Feb", "Mar", "Abr", "May", "Jun",
        "Jul", "Ago", "Sep", "Oct", "Nov", "Dic"
    )

    private fun roundMoney(value: Double): Double = round(value * 100.0) / 100.0

    fun isUtilityType(type: InvoiceDiscountType): Boolean =
        type == InvoiceDiscountType.ALQUILER || type == InvoiceDiscountType.ENERGIA

    fun isUtilityPaymentRecord(discount: CollectionInvoiceDiscountEntity): Boolean {
        val type = discount.discountTypeEnum
        if (!isUtilityType(type)) return false
        // Exclude catalog template declarations from Caja -> Descuentos Fijos
        if (discount.invoiceId == CajaAdminCollectionEngine.CAJA_FIXED_DISCOUNT_INVOICE_ID) return false
        if (discount.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.DELETED_BY_CAJA) return false
        return discount.amount > 0.005
    }

    fun yearMonthKeyOf(millis: Long, timeZone: TimeZone): String {
        val cal = Calendar.getInstance(timeZone).apply { timeInMillis = millis }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        return "%04d-%02d".format(Locale.US, year, month)
    }

    fun resolveYearMonthKeyForDiscount(
        discount: CollectionInvoiceDiscountEntity,
        timeZone: TimeZone
    ): String {
        val key = discount.discountDateKey.trim()
        if (key.length >= 7 && key[4] == '-') {
            val ym = key.substring(0, 7)
            if (ym.matches(Regex("^\\d{4}-\\d{2}$"))) return ym
        }
        return if (discount.discountDateMillis > 0L) {
            yearMonthKeyOf(discount.discountDateMillis, timeZone)
        } else {
            ""
        }
    }

    fun daysInMonth(yearMonthKey: String): Int {
        val parts = yearMonthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return 30
        val month = parts.getOrNull(1)?.toIntOrNull() ?: return 30
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
        }
        return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    }

    fun shiftYearMonth(yearMonthKey: String, deltaMonths: Int): String {
        val parts = yearMonthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = parts.getOrNull(1)?.toIntOrNull() ?: 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return "%04d-%02d".format(Locale.US, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun monthLabelEs(yearMonthKey: String): String {
        val parts = yearMonthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: return yearMonthKey
        val monthIdx = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12) - 1
        return "${SPANISH_MONTHS[monthIdx]} $year"
    }

    fun shortMonthLabelEs(yearMonthKey: String): String {
        val parts = yearMonthKey.split("-")
        val yearShort = (parts.getOrNull(0)?.toIntOrNull() ?: 2026) % 100
        val monthIdx = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12) - 1
        return "${SPANISH_MONTHS_SHORT[monthIdx]} '$yearShort"
    }

    fun dateRangeLabelEs(yearMonthKey: String): String {
        val lastDay = daysInMonth(yearMonthKey)
        val parts = yearMonthKey.split("-")
        val monthNum = parts.getOrNull(1)?.toIntOrNull() ?: 1
        val mm = "%02d".format(Locale.US, monthNum)
        return "01/$mm – $lastDay/$mm"
    }

    fun monthStartEndMillis(yearMonthKey: String, timeZone: TimeZone): Pair<Long, Long> {
        val parts = yearMonthKey.split("-")
        val year = parts.getOrNull(0)?.toIntOrNull() ?: 2026
        val month = (parts.getOrNull(1)?.toIntOrNull() ?: 1).coerceIn(1, 12)
        val startCal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val maxDay = startCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val endCal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, maxDay)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
        return startCal.timeInMillis to endCal.timeInMillis
    }

    fun paymentTimestampInsideMonth(
        yearMonthKey: String,
        serverNowMillis: Long,
        timeZone: TimeZone
    ): Long {
        val (startMs, endMs) = monthStartEndMillis(yearMonthKey, timeZone)
        return serverNowMillis.coerceIn(startMs, endMs)
    }

    fun configuredAmountFor(booth: BoothEntity, type: InvoiceDiscountType): Double = when (type) {
        InvoiceDiscountType.ALQUILER -> booth.monthlyRentAmount.coerceAtLeast(0.0)
        InvoiceDiscountType.ENERGIA -> booth.monthlyElectricityAmount.coerceAtLeast(0.0)
        else -> 0.0
    }

    fun findMonthlyUtilityPayment(
        discounts: List<CollectionInvoiceDiscountEntity>,
        boothId: String,
        type: InvoiceDiscountType,
        yearMonthKey: String,
        timeZone: TimeZone
    ): CollectionInvoiceDiscountEntity? {
        if (boothId.isBlank() || !isUtilityType(type) || yearMonthKey.isBlank()) return null
        return discounts
            .asSequence()
            .filter { isUtilityPaymentRecord(it) }
            .filter { it.boothId == boothId && it.discountTypeEnum == type }
            .filter { resolveYearMonthKeyForDiscount(it, timeZone) == yearMonthKey }
            .maxByOrNull { it.discountDateMillis }
    }

    fun lockedUtilityReasonsForBoothInMonth(
        discounts: List<CollectionInvoiceDiscountEntity>,
        boothId: String,
        yearMonthKey: String,
        timeZone: TimeZone
    ): Map<InvoiceDiscountType, String> {
        val result = linkedMapOf<InvoiceDiscountType, String>()
        listOf(InvoiceDiscountType.ALQUILER, InvoiceDiscountType.ENERGIA).forEach { type ->
            val existing = findMonthlyUtilityPayment(discounts, boothId, type, yearMonthKey, timeZone)
            if (existing != null) {
                val who = existing.detailedByName.ifBlank {
                    if (existing.detailedByRoleEnum.isStandardSeller) "Vendedor" else "Administrador"
                }
                result[type] = "${type.labelEs} ya pagado en ${monthLabelEs(yearMonthKey)} (01–${daysInMonth(yearMonthKey)}) por $who"
            }
        }
        return result
    }

    fun validateNoDuplicateUtilityDrafts(
        drafts: List<InvoiceDiscountDraft>,
        boothId: String,
        boothName: String,
        existingDiscounts: List<CollectionInvoiceDiscountEntity>,
        yearMonthKey: String,
        timeZone: TimeZone
    ): String? {
        val utilityDrafts = drafts.filter { it.amount > 0.005 && isUtilityType(it.type) }
        if (utilityDrafts.isEmpty()) return null

        val seenInRequest = mutableSetOf<InvoiceDiscountType>()
        for (draft in utilityDrafts) {
            if (!seenInRequest.add(draft.type)) {
                return "Solo se permite registrar un solo pago mensual de ${draft.type.labelEs} para el puesto '$boothName' en el intervalo 01–${daysInMonth(yearMonthKey)}."
            }
            if (boothId.isBlank()) {
                return "Debe seleccionar un puesto asignado para registrar el pago de ${draft.type.labelEs}."
            }
            val existing = findMonthlyUtilityPayment(existingDiscounts, boothId, draft.type, yearMonthKey, timeZone)
            if (existing != null) {
                val who = existing.detailedByName.ifBlank { "otro usuario" }
                return "Ya existe un pago de ${draft.type.labelEs} para '$boothName' en ${monthLabelEs(yearMonthKey)} (01–${daysInMonth(yearMonthKey)}), registrado por $who. No se permite duplicarlo."
            }
        }
        return null
    }

    fun buildMonthlyDashboard(
        admin: UserEntity,
        tenantId: String,
        scopedBooths: List<BoothEntity>,
        users: List<UserEntity>,
        tickets: List<TicketSaleEntity>,
        discounts: List<CollectionInvoiceDiscountEntity>,
        yearMonthKey: String,
        anchorYearMonthKey: String,
        timeZone: TimeZone,
        historyMonthsCount: Int = 6
    ): AdminMonthlyPaymentsDashboard {
        val adminBooths = scopedBooths
            .filter { it.tenantId == tenantId && (it.adminId == admin.id || admin.roleEnum.isExecutive) }
            .sortedBy { it.name.lowercase(Locale.US) }
        val adminBoothIds = adminBooths.map { it.id }.toSet()
        val usersById = users.associateBy { it.id }

        val (monthStartMs, monthEndMs) = monthStartEndMillis(yearMonthKey, timeZone)
        val isCommissionAdmin = admin.compEnum == CompensationType.PERCENTAGE
        val opPct = admin.operationalExpensePct.coerceAtLeast(0.0)

        // Full calendar month (01–30/31) valid sales for this Administrator's assigned booths
        val monthlyTotalSales = roundMoney(
            tickets.asSequence()
                .filter {
                    !it.isVoided &&
                        !it.isPosDraft &&
                        it.tenantId == tenantId &&
                        it.boothId in adminBoothIds &&
                        it.createdAt in monthStartMs..monthEndMs
                }
                .sumOf { it.amount.coerceAtLeast(0.0) }
        )
        val monthlyOperationalCommission = if (isCommissionAdmin) {
            roundMoney(monthlyTotalSales * (opPct / 100.0))
        } else {
            0.0
        }

        val boothRows = adminBooths.map { booth ->
            val sellerName = usersById[booth.assignedSellerId]?.fullName?.ifBlank { "Sin vendedor" }
                ?: "Sin vendedor"
            val rentPay = findMonthlyUtilityPayment(discounts, booth.id, InvoiceDiscountType.ALQUILER, yearMonthKey, timeZone)
            val elecPay = findMonthlyUtilityPayment(discounts, booth.id, InvoiceDiscountType.ENERGIA, yearMonthKey, timeZone)
            BoothMonthlyUtilityStatus(
                booth = booth,
                sellerName = sellerName,
                configuredRent = roundMoney(booth.monthlyRentAmount.coerceAtLeast(0.0)),
                rentPayment = rentPay,
                configuredElectricity = roundMoney(booth.monthlyElectricityAmount.coerceAtLeast(0.0)),
                electricityPayment = elecPay
            )
        }

        val totalRentConfigured = roundMoney(boothRows.sumOf { it.configuredRent })
        val totalRentPaid = roundMoney(boothRows.sumOf { it.rentPaidAmount })
        val totalElectricityConfigured = roundMoney(boothRows.sumOf { it.configuredElectricity })
        val totalElectricityPaid = roundMoney(boothRows.sumOf { it.electricityPaidAmount })
        val totalConfigured = roundMoney(totalRentConfigured + totalElectricityConfigured)
        val totalPaid = roundMoney(totalRentPaid + totalElectricityPaid)

        val consumptionPct = when {
            !isCommissionAdmin -> 0.0
            monthlyOperationalCommission > 0.005 -> roundMoney((totalPaid / monthlyOperationalCommission) * 100.0)
            totalPaid > 0.005 -> 100.0
            else -> 0.0
        }
        val remainingOp = if (isCommissionAdmin) {
            roundMoney(monthlyOperationalCommission - totalPaid)
        } else {
            0.0
        }

        // Rolling monthly history so Admin can see how much has been paid each month
        val relevantDiscounts = discounts.filter {
            isUtilityPaymentRecord(it) && it.boothId in adminBoothIds
        }
        val historyRows = (-(historyMonthsCount - 1)..0).map { offset ->
            val ym = shiftYearMonth(anchorYearMonthKey, offset)
            val monthItems = relevantDiscounts.filter {
                resolveYearMonthKeyForDiscount(it, timeZone) == ym
            }
            val rPaid = roundMoney(monthItems.filter { it.discountTypeEnum == InvoiceDiscountType.ALQUILER }.sumOf { it.amount })
            val ePaid = roundMoney(monthItems.filter { it.discountTypeEnum == InvoiceDiscountType.ENERGIA }.sumOf { it.amount })
            MonthlyPaymentHistoryRow(
                yearMonthKey = ym,
                shortLabelEs = shortMonthLabelEs(ym),
                fullLabelEs = monthLabelEs(ym),
                rentPaid = rPaid,
                electricityPaid = ePaid,
                totalPaid = roundMoney(rPaid + ePaid),
                paymentsCount = monthItems.size
            )
        }

        return AdminMonthlyPaymentsDashboard(
            yearMonthKey = yearMonthKey,
            monthLabelEs = monthLabelEs(yearMonthKey),
            dateRangeLabelEs = dateRangeLabelEs(yearMonthKey),
            daysInMonth = daysInMonth(yearMonthKey),
            admin = admin,
            isCommissionAdmin = isCommissionAdmin,
            operationalExpensePct = opPct,
            monthlyTotalSales = monthlyTotalSales,
            monthlyOperationalCommission = monthlyOperationalCommission,
            operationalConsumptionPct = consumptionPct,
            remainingOperationalCommission = remainingOp,
            totalRentConfigured = totalRentConfigured,
            totalRentPaid = totalRentPaid,
            totalElectricityConfigured = totalElectricityConfigured,
            totalElectricityPaid = totalElectricityPaid,
            totalConfigured = totalConfigured,
            totalPaid = totalPaid,
            rentPaidCount = boothRows.count { it.isRentPaid },
            electricityPaidCount = boothRows.count { it.isElectricityPaid },
            fullyPaidBoothsCount = boothRows.count { it.isFullyPaid },
            totalBoothsCount = boothRows.size,
            boothRows = boothRows,
            historyRows = historyRows
        )
    }
}
