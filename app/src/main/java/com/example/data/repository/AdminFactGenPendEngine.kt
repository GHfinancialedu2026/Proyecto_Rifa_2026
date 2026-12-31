package com.example.data.repository

import com.example.data.local.BoothEntity
import com.example.data.local.CollectionInvoiceEntity
import com.example.data.local.CollectionInvoiceStatus
import com.example.data.local.DeletedCollectionInvoiceEntity
import com.example.data.local.RotatorCashCollectionEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

enum class FactGenPendCategory(val labelEs: String) {
    ALL("Todas"),
    PENDING_PAYMENT("Pendientes de pago"),
    PENDING_CONFIRM("Por confirmar"),
    PAID("Pagadas"),
    DELETED("Eliminadas")
}

enum class FactGenPendDateRangePreset(val labelEs: String) {
    TODAY("Hoy"),
    LAST_7_DAYS("7 días"),
    LAST_30_DAYS("30 días"),
    ALL_TIME("Todo"),
    CUSTOM("Rango fechas")
}

data class FactGenPendBoothOption(
    val boothId: String,
    val boothName: String,
    val boothCode: String
)

/**
 * Organized, filtered result snapshot powering the Administrator's
 * Recaudaciones -> "Fact GenPend" management screen.
 */
data class FactGenPendFilterResult(
    /** Pending invoices already paid by seller awaiting Admin's "Aceptar Pago" (priority). */
    val pendingConfirmInvoices: List<CollectionInvoiceEntity>,
    /** Rotator invoices already sent/paid by rotator awaiting Admin's confirmation. */
    val pendingConfirmRotatorInvoices: List<RotatorCashCollectionEntity> = emptyList(),
    /** Generated invoices currently waiting for seller payment (`PENDING_COLLECTION`). */
    val pendingAwaitingSellerInvoices: List<CollectionInvoiceEntity>,
    /** Paid invoices (`PAYMENT_RECEIVED` and `DELIVERED_TO_TREASURY`). */
    val paidInvoices: List<CollectionInvoiceEntity>,
    /** Persisted deleted unpaid invoices (`DeletedCollectionInvoiceEntity`). */
    val deletedInvoices: List<DeletedCollectionInvoiceEntity>,
    /** Counts across the active booth/date/search criteria (prior to status category slicing). */
    val countPendingConfirm: Int,
    val countPendingConfirmRotator: Int = 0,
    val countPendingAwaitingSeller: Int,
    val countPaid: Int,
    val countDeleted: Int,
    /** Monetary totals across the active booth/date/search criteria. */
    val totalPendingAmount: Double,
    val totalPendingConfirmAmount: Double = 0.0,
    val totalPaidAmount: Double,
    val totalDeletedAmount: Double,
    /** Visible lists strictly matching the selected [FactGenPendCategory]. */
    val visiblePendingConfirm: List<CollectionInvoiceEntity>,
    val visiblePendingConfirmRotator: List<RotatorCashCollectionEntity> = emptyList(),
    val visiblePendingAwaitingSeller: List<CollectionInvoiceEntity>,
    val visiblePaid: List<CollectionInvoiceEntity>,
    val visibleDeleted: List<DeletedCollectionInvoiceEntity>
) {
    val countPendingConfirmTotal: Int get() = countPendingConfirm + countPendingConfirmRotator
    val countPendingAll: Int get() = countPendingConfirmTotal + countPendingAwaitingSeller
    val countAll: Int get() = countPendingAll + countPaid + countDeleted
    val visibleCount: Int
        get() = visiblePendingConfirm.size +
            visiblePendingConfirmRotator.size +
            visiblePendingAwaitingSeller.size +
            visiblePaid.size +
            visibleDeleted.size
}

/**
 * Pure deterministic engine for organizing, searching, and filtering all invoices generated
 * by an Administrator in "Fact GenPend":
 * - Status categories: Pendientes de pago (Generadas & Por Confirmar), Pagadas, Eliminadas, Todas
 * - Booth filter (por puesto)
 * - Date interval filter (presets or custom start/end dates)
 * - Free-text search (folio, puesto, vendedor, sorteos, motivo)
 */
object AdminFactGenPendEngine {

    private fun roundMoney(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    fun formatDayKey(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = timeZone
        }.format(Date(epochMillis))
    }

    fun formatDisplayDate(dayKey: String): String {
        val parts = dayKey.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else dayKey
    }

    /**
     * Converts a UTC midnight date picker selection into a strict `yyyy-MM-dd` day key.
     */
    fun utcPickerMillisToDayKey(utcMillis: Long): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(utcMillis))
    }

    fun dayKeyToUtcPickerMillis(dayKey: String): Long? {
        val parts = dayKey.split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(y, m - 1, d, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun startOfDayMillis(dayKey: String, timeZone: TimeZone): Long? {
        val parts = dayKey.split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return Calendar.getInstance(timeZone).apply {
            set(y, m - 1, d, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun endOfDayMillis(dayKey: String, timeZone: TimeZone): Long? {
        val parts = dayKey.split("-")
        if (parts.size != 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        return Calendar.getInstance(timeZone).apply {
            set(y, m - 1, d, 23, 59, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    /**
     * Resolves inclusive `[startMillis, endMillis]` bounds for the chosen date range preset
     * (or custom day keys). `null` means unbounded on that side.
     */
    fun resolveDateWindowMillis(
        preset: FactGenPendDateRangePreset,
        customStartDayKey: String?,
        customEndDayKey: String?,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Pair<Long?, Long?> {
        val todayCal = Calendar.getInstance(timeZone).apply { timeInMillis = serverNowMillis }
        fun endOfToday(): Long = (todayCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        fun startDaysAgo(daysBack: Int): Long = (todayCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, -daysBack)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        return when (preset) {
            FactGenPendDateRangePreset.TODAY -> startDaysAgo(0) to endOfToday()
            FactGenPendDateRangePreset.LAST_7_DAYS -> startDaysAgo(6) to endOfToday()
            FactGenPendDateRangePreset.LAST_30_DAYS -> startDaysAgo(29) to endOfToday()
            FactGenPendDateRangePreset.ALL_TIME -> null to null
            FactGenPendDateRangePreset.CUSTOM -> {
                val rawStart = customStartDayKey?.let { startOfDayMillis(it, timeZone) }
                val rawEnd = customEndDayKey?.let { endOfDayMillis(it, timeZone) }
                if (rawStart != null && rawEnd != null && rawStart > rawEnd) {
                    val swappedStart = customEndDayKey.let { startOfDayMillis(it, timeZone) }
                    val swappedEnd = customStartDayKey.let { endOfDayMillis(it, timeZone) }
                    swappedStart to swappedEnd
                } else {
                    rawStart to rawEnd
                }
            }
        }
    }

    fun buildBoothFilterOptions(
        scopedBooths: List<BoothEntity>,
        invoices: List<CollectionInvoiceEntity>,
        deletedInvoices: List<DeletedCollectionInvoiceEntity>
    ): List<FactGenPendBoothOption> {
        val map = LinkedHashMap<String, FactGenPendBoothOption>()
        scopedBooths.forEach { b ->
            map[b.id] = FactGenPendBoothOption(b.id, b.name, b.boothCode)
        }
        invoices.forEach { inv ->
            if (inv.boothId.isNotBlank() && inv.boothId !in map) {
                map[inv.boothId] = FactGenPendBoothOption(inv.boothId, inv.boothName, inv.boothCode)
            }
        }
        deletedInvoices.forEach { del ->
            if (del.boothId.isNotBlank() && del.boothId !in map) {
                map[del.boothId] = FactGenPendBoothOption(del.boothId, del.boothName, del.boothCode)
            }
        }
        return map.values.sortedBy { it.boothName.lowercase() }
    }

    fun filterAndOrganize(
        invoices: List<CollectionInvoiceEntity>,
        deletedInvoices: List<DeletedCollectionInvoiceEntity>,
        rotatorInvoices: List<RotatorCashCollectionEntity> = emptyList(),
        category: FactGenPendCategory,
        selectedBoothId: String?,
        datePreset: FactGenPendDateRangePreset,
        customStartDayKey: String?,
        customEndDayKey: String?,
        searchQuery: String,
        serverNowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): FactGenPendFilterResult {
        val normalizedQuery = searchQuery.trim().lowercase()
        val (windowStart, windowEnd) = resolveDateWindowMillis(
            preset = datePreset,
            customStartDayKey = customStartDayKey,
            customEndDayKey = customEndDayKey,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )

        fun inDateWindow(ts: Long): Boolean {
            if (windowStart != null && ts < windowStart) return false
            if (windowEnd != null && ts > windowEnd) return false
            return true
        }

        fun matchesInvoiceQuery(inv: CollectionInvoiceEntity): Boolean {
            if (normalizedQuery.isBlank()) return true
            return inv.invoiceFolio.lowercase().contains(normalizedQuery) ||
                inv.boothName.lowercase().contains(normalizedQuery) ||
                inv.boothCode.lowercase().contains(normalizedQuery) ||
                inv.sellerName.lowercase().contains(normalizedQuery) ||
                inv.includedDrawsSummary.lowercase().contains(normalizedQuery) ||
                inv.statusEnum.adminLabelEs.lowercase().contains(normalizedQuery)
        }

        fun matchesDeletedQuery(del: DeletedCollectionInvoiceEntity): Boolean {
            if (normalizedQuery.isBlank()) return true
            return del.invoiceFolio.lowercase().contains(normalizedQuery) ||
                del.reportFolio.lowercase().contains(normalizedQuery) ||
                del.boothName.lowercase().contains(normalizedQuery) ||
                del.boothCode.lowercase().contains(normalizedQuery) ||
                del.sellerName.lowercase().contains(normalizedQuery) ||
                del.deletionReason.lowercase().contains(normalizedQuery) ||
                del.includedDrawsSummary.lowercase().contains(normalizedQuery)
        }

        fun matchesRotatorQuery(rot: RotatorCashCollectionEntity): Boolean {
            if (normalizedQuery.isBlank()) return true
            return rot.collectionFolio.lowercase().contains(normalizedQuery) ||
                rot.rotatorName.lowercase().contains(normalizedQuery) ||
                rot.boothNamesSummary.lowercase().contains(normalizedQuery) ||
                rot.notes.lowercase().contains(normalizedQuery) ||
                rot.collectionStatusEnum.labelEs.lowercase().contains(normalizedQuery)
        }

        val matchingInvoices = invoices.filter { inv ->
            val boothOk = selectedBoothId.isNullOrBlank() || inv.boothId == selectedBoothId
            boothOk && inDateWindow(inv.createdAt) && matchesInvoiceQuery(inv)
        }

        val matchingDeleted = deletedInvoices
            .filter { del ->
                val boothOk = selectedBoothId.isNullOrBlank() || del.boothId == selectedBoothId
                boothOk && inDateWindow(del.deletedAt) && matchesDeletedQuery(del)
            }
            .sortedByDescending { it.deletedAt }

        val pendingConfirmRotator = rotatorInvoices
            .filter { rot ->
                if (!rot.isAwaitingAdminConfirm) return@filter false
                val boothIds = rot.boothIdsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                val boothOk = selectedBoothId.isNullOrBlank() || selectedBoothId in boothIds
                val effectiveTs = rot.rotatorPaidAt ?: rot.createdAt
                boothOk && inDateWindow(effectiveTs) && matchesRotatorQuery(rot)
            }
            .sortedByDescending { it.rotatorPaidAt ?: it.createdAt }

        val pendingConfirm = matchingInvoices
            .filter { it.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM }
            .sortedByDescending { it.sellerPaidAt ?: it.createdAt }

        val pendingAwaitingSeller = matchingInvoices
            .filter {
                it.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION ||
                    it.statusEnum == CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW
            }
            .sortedByDescending { it.createdAt }

        val paid = matchingInvoices
            .filter {
                it.statusEnum == CollectionInvoiceStatus.PAYMENT_RECEIVED ||
                    it.statusEnum == CollectionInvoiceStatus.DELIVERED_TO_TREASURY
            }
            .sortedByDescending { it.adminConfirmedAt ?: it.createdAt }

        val totalPendingConfirmAmount = roundMoney(
            pendingConfirm.sumOf { it.finalPayableAmount } +
                pendingConfirmRotator.sumOf { it.netCollectedAmount }
        )
        val totalPendingAmount = roundMoney(
            totalPendingConfirmAmount +
                pendingAwaitingSeller.sumOf { it.finalPayableAmount }
        )
        val totalPaidAmount = roundMoney(paid.sumOf { it.finalPayableAmount })
        val totalDeletedAmount = roundMoney(matchingDeleted.sumOf { it.finalPayableAmount })

        val visiblePendingConfirm = when (category) {
            FactGenPendCategory.ALL,
            FactGenPendCategory.PENDING_PAYMENT,
            FactGenPendCategory.PENDING_CONFIRM -> pendingConfirm
            else -> emptyList()
        }
        val visiblePendingConfirmRotator = when (category) {
            FactGenPendCategory.ALL,
            FactGenPendCategory.PENDING_PAYMENT,
            FactGenPendCategory.PENDING_CONFIRM -> pendingConfirmRotator
            else -> emptyList()
        }
        val visiblePendingAwaitingSeller = when (category) {
            FactGenPendCategory.ALL, FactGenPendCategory.PENDING_PAYMENT -> pendingAwaitingSeller
            else -> emptyList()
        }
        val visiblePaid = when (category) {
            FactGenPendCategory.ALL, FactGenPendCategory.PAID -> paid
            else -> emptyList()
        }
        val visibleDeleted = when (category) {
            FactGenPendCategory.ALL, FactGenPendCategory.DELETED -> matchingDeleted
            else -> emptyList()
        }

        return FactGenPendFilterResult(
            pendingConfirmInvoices = pendingConfirm,
            pendingConfirmRotatorInvoices = pendingConfirmRotator,
            pendingAwaitingSellerInvoices = pendingAwaitingSeller,
            paidInvoices = paid,
            deletedInvoices = matchingDeleted,
            countPendingConfirm = pendingConfirm.size,
            countPendingConfirmRotator = pendingConfirmRotator.size,
            countPendingAwaitingSeller = pendingAwaitingSeller.size,
            countPaid = paid.size,
            countDeleted = matchingDeleted.size,
            totalPendingAmount = totalPendingAmount,
            totalPendingConfirmAmount = totalPendingConfirmAmount,
            totalPaidAmount = totalPaidAmount,
            totalDeletedAmount = totalDeletedAmount,
            visiblePendingConfirm = visiblePendingConfirm,
            visiblePendingConfirmRotator = visiblePendingConfirmRotator,
            visiblePendingAwaitingSeller = visiblePendingAwaitingSeller,
            visiblePaid = visiblePaid,
            visibleDeleted = visibleDeleted
        )
    }
}
