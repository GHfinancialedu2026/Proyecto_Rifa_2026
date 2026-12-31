package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CollectionInvoiceDiscountEntity
import com.example.data.local.CollectionInvoiceEntity
import com.example.data.local.CompensationType
import com.example.data.local.InvoiceDiscountEvaluationStatus
import com.example.data.local.UserEntity
import com.example.data.repository.AdminFactGenPendEngine
import com.example.ui.components.CompactFilterPill
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Date search options strictly requested for the Caja -> Descuentos main menu. */
enum class CajaDiscountDateRange(val labelEs: String, val icon: ImageVector) {
    TODAY("Hoy", Icons.Default.Today),
    INTERVAL("Intervalo", Icons.Default.DateRange)
}

/** Verification status filter ordered strictly: Todos - Pendientes - Revisar - Revisados. */
private enum class CajaDiscountVerificationFilter(
    val labelEs: String,
    val icon: ImageVector
) {
    ALL("Todos", Icons.Default.ListAlt),
    PENDING("Pendientes", Icons.Default.Schedule),
    TO_REVIEW("Revisar", Icons.Default.ErrorOutline),
    REVIEWED("Revisados", Icons.Default.CheckCircle)
}

/**
 * Single source of truth filtering `collection_invoice_discounts` to keep ONLY discounts
 * tied to a Fixed-Pay Administrator (`FIXED`) AND a Fixed-Pay Seller (`FIXED`), covering
 * both discounts declared by the Administrator and those declared by the Seller on the invoice.
 */
fun filterFixedPayCajaDiscounts(
    discounts: List<CollectionInvoiceDiscountEntity>,
    users: List<UserEntity>,
    collectionInvoices: List<CollectionInvoiceEntity>
): List<CollectionInvoiceDiscountEntity> {
    val usersById = users.associateBy { it.id }
    val invoicesById = collectionInvoices.associateBy { it.id }
    return discounts
        .filter { discount ->
            if (com.example.data.repository.CajaAdminCollectionEngine.isCajaFixedCatalogOrPayment(discount.invoiceId)) {
                return@filter false
            }
            val adminComp = usersById[discount.adminId]?.compEnum
            val invoiceSellerComp = invoicesById[discount.invoiceId]?.sellerCompEnum
            val sellerComp = invoiceSellerComp ?: usersById[discount.sellerId]?.compEnum
            adminComp == CompensationType.FIXED && sellerComp == CompensationType.FIXED
        }
        .sortedByDescending { it.discountDateMillis }
}

private data class FixedPayDateBounds(
    val startMillis: Long,
    val endMillis: Long,
    val startDayKey: String,
    val endDayKey: String,
    val displayLabel: String
)

internal data class BiMonthlyInterval(
    val year: Int,
    val month: Int, // 0-based Calendar.MONTH
    val isFirstHalf: Boolean
) {
    val sortKey: Int get() = year * 24 + month * 2 + if (isFirstHalf) 0 else 1
}

internal fun currentBiMonthlyInterval(
    nowMillis: Long,
    timeZone: TimeZone
): BiMonthlyInterval {
    val cal = Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
    return BiMonthlyInterval(
        year = cal.get(Calendar.YEAR),
        month = cal.get(Calendar.MONTH),
        isFirstHalf = cal.get(Calendar.DAY_OF_MONTH) <= 15
    )
}

internal fun shiftBiMonthlyInterval(
    interval: BiMonthlyInterval,
    deltaHalfMonths: Int
): BiMonthlyInterval {
    val totalHalves = interval.sortKey + deltaHalfMonths
    val newYear = Math.floorDiv(totalHalves, 24)
    val rem = Math.floorMod(totalHalves, 24)
    return BiMonthlyInterval(
        year = newYear,
        month = rem / 2,
        isFirstHalf = (rem % 2) == 0
    )
}

internal fun lastDayOfMonth(year: Int, month: Int, timeZone: TimeZone): Int {
    val cal = Calendar.getInstance(timeZone).apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    return cal.getActualMaximum(Calendar.DAY_OF_MONTH)
}

internal fun monthYearLabelEs(year: Int, month: Int, timeZone: TimeZone): String {
    val cal = Calendar.getInstance(timeZone).apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val fmt = SimpleDateFormat("MMM yyyy", Locale.forLanguageTag("es"))
    fmt.timeZone = timeZone
    return fmt.format(cal.time)
        .replace(".", "")
        .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.forLanguageTag("es")) else it.toString() }
}

private fun computeFixedPayDateBounds(
    range: CajaDiscountDateRange,
    interval: BiMonthlyInterval,
    nowMillis: Long,
    timeZone: TimeZone
): FixedPayDateBounds {
    val startCal: Calendar
    val endCal: Calendar
    if (range == CajaDiscountDateRange.TODAY) {
        startCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        endCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
    } else {
        val startDay = if (interval.isFirstHalf) 1 else 16
        val endDay = if (interval.isFirstHalf) 15 else lastDayOfMonth(interval.year, interval.month, timeZone)
        startCal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, interval.year)
            set(Calendar.MONTH, interval.month)
            set(Calendar.DAY_OF_MONTH, startDay)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        endCal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, interval.year)
            set(Calendar.MONTH, interval.month)
            set(Calendar.DAY_OF_MONTH, endDay)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
    }
    val startKey = AdminFactGenPendEngine.formatDayKey(startCal.timeInMillis, timeZone)
    val endKey = AdminFactGenPendEngine.formatDayKey(endCal.timeInMillis, timeZone)
    val startDisp = AdminFactGenPendEngine.formatDisplayDate(startKey)
    val endDisp = AdminFactGenPendEngine.formatDisplayDate(endKey)
    val label = if (startKey == endKey) startDisp else "$startDisp – $endDisp"
    return FixedPayDateBounds(
        startMillis = startCal.timeInMillis,
        endMillis = endCal.timeInMillis,
        startDayKey = startKey,
        endDayKey = endKey,
        displayLabel = label
    )
}

/**
 * Main `Descuentos` menu for the Caja Department (`AppSection.CAJA_DESCUENTOS`, subTab 6).
 * Shows ONLY discounts belonging to Fixed-Pay Administrators and Fixed-Pay Sellers,
 * with compact date search (`Hoy` and fortnightly `Intervalo` 01-15 / 16-30/31),
 * status filters ordered `Todos - Pendientes - Revisar - Revisados` with icons,
 * highlighted period total, list fields (Motivo, Cantidad, Admin, Vendedor, Puesto),
 * and Cashier verification controls (`Verificado` / `Revisado` in green and `Revisar` in red).
 */
fun LazyListScope.cajaDescuentosMenuItems(
    discounts: List<CollectionInvoiceDiscountEntity>,
    users: List<UserEntity>,
    collectionInvoices: List<CollectionInvoiceEntity>,
    selectedRange: CajaDiscountDateRange,
    onSelectRange: (CajaDiscountDateRange) -> Unit,
    canEvaluateCaja: Boolean,
    onEvaluateDiscount: (discountId: String, status: InvoiceDiscountEvaluationStatus, note: String) -> Unit,
    timeZone: TimeZone,
    nowMillis: Long
) {
    item(key = "caja_descuentos_menu_root") {
        CajaDescuentosMenuContent(
            discounts = discounts,
            users = users,
            collectionInvoices = collectionInvoices,
            selectedRange = selectedRange,
            onSelectRange = onSelectRange,
            canEvaluateCaja = canEvaluateCaja,
            onEvaluateDiscount = onEvaluateDiscount,
            timeZone = timeZone,
            nowMillis = nowMillis
        )
    }
}

@Composable
private fun CajaDescuentosMenuContent(
    discounts: List<CollectionInvoiceDiscountEntity>,
    users: List<UserEntity>,
    collectionInvoices: List<CollectionInvoiceEntity>,
    selectedRange: CajaDiscountDateRange,
    onSelectRange: (CajaDiscountDateRange) -> Unit,
    canEvaluateCaja: Boolean,
    onEvaluateDiscount: (discountId: String, status: InvoiceDiscountEvaluationStatus, note: String) -> Unit,
    timeZone: TimeZone,
    nowMillis: Long
) {
    var statusFilter by remember { mutableStateOf(CajaDiscountVerificationFilter.ALL) }
    var flaggingItem by remember { mutableStateOf<CollectionInvoiceDiscountEntity?>(null) }

    val currentInterval = remember(nowMillis / 60_000L, timeZone.id) {
        currentBiMonthlyInterval(nowMillis, timeZone)
    }
    var selectedInterval by remember(timeZone.id) { mutableStateOf(currentInterval) }

    val fixedPayDiscounts = remember(discounts, users, collectionInvoices) {
        filterFixedPayCajaDiscounts(
            discounts = discounts,
            users = users,
            collectionInvoices = collectionInvoices
        )
    }

    // Track invoices that have both Admin-declared and Seller-declared discounts for quick pairing context
    val pairedRolesByInvoiceId = remember(fixedPayDiscounts) {
        fixedPayDiscounts.groupBy { it.invoiceId }.mapValues { (_, list) ->
            val hasAdmin = list.any { !it.detailedByRoleEnum.isStandardSeller }
            val hasSeller = list.any { it.detailedByRoleEnum.isStandardSeller }
            hasAdmin && hasSeller
        }
    }

    val dateBounds = remember(selectedRange, selectedInterval, nowMillis / 60_000L, timeZone.id) {
        computeFixedPayDateBounds(
            range = selectedRange,
            interval = selectedInterval,
            nowMillis = nowMillis,
            timeZone = timeZone
        )
    }
    val intervalMonthLabel = remember(selectedInterval.year, selectedInterval.month, timeZone.id) {
        monthYearLabelEs(selectedInterval.year, selectedInterval.month, timeZone)
    }
    val intervalMonthLastDay = remember(selectedInterval.year, selectedInterval.month, timeZone.id) {
        lastDayOfMonth(selectedInterval.year, selectedInterval.month, timeZone)
    }

    val inDateRange = remember(fixedPayDiscounts, dateBounds) {
        fixedPayDiscounts.filter { item ->
            val ms = item.discountDateMillis
            if (ms > 0L) {
                ms in dateBounds.startMillis..dateBounds.endMillis
            } else {
                item.discountDateKey >= dateBounds.startDayKey &&
                    item.discountDateKey <= dateBounds.endDayKey
            }
        }
    }

    val reviewedCount = remember(inDateRange) {
        inDateRange.count { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.APPROVED }
    }
    val toReviewCount = remember(inDateRange) {
        inDateRange.count { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.OBSERVED }
    }
    val pendingCount = remember(inDateRange) {
        inDateRange.count { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.PENDING_REVIEW }
    }
    val totalPeriodAmount = remember(inDateRange) { inDateRange.sumOf { it.amount } }

    val visibleDiscounts = remember(inDateRange, statusFilter) {
        when (statusFilter) {
            CajaDiscountVerificationFilter.ALL -> inDateRange
            CajaDiscountVerificationFilter.PENDING -> inDateRange.filter {
                it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.PENDING_REVIEW
            }
            CajaDiscountVerificationFilter.REVIEWED -> inDateRange.filter {
                it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.APPROVED
            }
            CajaDiscountVerificationFilter.TO_REVIEW -> inDateRange.filter {
                it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.OBSERVED
            }
        }
    }

    val dateFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_descuentos_main_screen"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Compact Header + Date Interval Filter + Summary Strip
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("caja_descuentos_filter_panel")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Percent,
                            contentDescription = "Descuentos Pago Fijo",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Descuentos • Pago Fijo",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = dateBounds.displayLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Prominently highlighted total discounts amount
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RiskRedContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.5.dp, RiskRed),
                        modifier = Modifier.testTag("caja_descuentos_total_highlight")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "TOTAL DESCUENTOS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    letterSpacing = 0.4.sp
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskRed,
                                maxLines = 1
                            )
                            Text(
                                text = "-${formatMoney(totalPeriodAmount)}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 17.sp
                                ),
                                fontWeight = FontWeight.Black,
                                color = RiskRed,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Compact search mode selector: Hoy - Intervalo
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("caja_descuentos_date_filter_row"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CajaDiscountDateRange.entries.forEach { range ->
                        CajaColoredStatusPill(
                            label = range.labelEs,
                            icon = range.icon,
                            selected = selectedRange == range,
                            accentColor = MaterialTheme.colorScheme.primary,
                            onClick = { onSelectRange(range) },
                            modifier = Modifier.testTag("caja_descuentos_range_${range.name.lowercase(Locale.ROOT)}")
                        )
                    }
                }

                // Compact bi-monthly interval selector (01-15 and 16-30/31) when Intervalo is active
                if (selectedRange == CajaDiscountDateRange.INTERVAL) {
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_descuentos_bimonthly_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { selectedInterval = shiftBiMonthlyInterval(selectedInterval, -1) },
                                modifier = Modifier.testTag("caja_descuentos_interval_prev")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChevronLeft,
                                    contentDescription = "Quincena anterior",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = intervalMonthLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CompactFilterPill(
                                        label = "01–15",
                                        selected = selectedInterval.isFirstHalf,
                                        onClick = { selectedInterval = selectedInterval.copy(isFirstHalf = true) },
                                        modifier = Modifier.testTag("caja_descuentos_interval_first_half")
                                    )
                                    CompactFilterPill(
                                        label = "16–$intervalMonthLastDay",
                                        selected = !selectedInterval.isFirstHalf,
                                        onClick = { selectedInterval = selectedInterval.copy(isFirstHalf = false) },
                                        modifier = Modifier.testTag("caja_descuentos_interval_second_half")
                                    )
                                }
                            }

                            IconButton(
                                onClick = { selectedInterval = shiftBiMonthlyInterval(selectedInterval, 1) },
                                modifier = Modifier.testTag("caja_descuentos_interval_next")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Quincena siguiente",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Status filters ordered strictly: Todos - Pendientes - Revisar - Revisados (with icons)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .testTag("caja_descuentos_status_filter_row"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CajaColoredStatusPill(
                        label = "Todos (${inDateRange.size})",
                        icon = CajaDiscountVerificationFilter.ALL.icon,
                        selected = statusFilter == CajaDiscountVerificationFilter.ALL,
                        accentColor = MaterialTheme.colorScheme.primary,
                        onClick = { statusFilter = CajaDiscountVerificationFilter.ALL },
                        modifier = Modifier.testTag("caja_descuentos_status_all")
                    )
                    CajaColoredStatusPill(
                        label = "Pendientes ($pendingCount)",
                        icon = CajaDiscountVerificationFilter.PENDING.icon,
                        selected = statusFilter == CajaDiscountVerificationFilter.PENDING,
                        accentColor = RiskAmber,
                        onClick = { statusFilter = CajaDiscountVerificationFilter.PENDING },
                        modifier = Modifier.testTag("caja_descuentos_status_pending")
                    )
                    CajaColoredStatusPill(
                        label = "Revisar ($toReviewCount)",
                        icon = CajaDiscountVerificationFilter.TO_REVIEW.icon,
                        selected = statusFilter == CajaDiscountVerificationFilter.TO_REVIEW,
                        accentColor = RiskRed,
                        onClick = { statusFilter = CajaDiscountVerificationFilter.TO_REVIEW },
                        modifier = Modifier.testTag("caja_descuentos_status_to_review")
                    )
                    CajaColoredStatusPill(
                        label = "Revisados ($reviewedCount)",
                        icon = CajaDiscountVerificationFilter.REVIEWED.icon,
                        selected = statusFilter == CajaDiscountVerificationFilter.REVIEWED,
                        accentColor = RiskGreen,
                        onClick = { statusFilter = CajaDiscountVerificationFilter.REVIEWED },
                        modifier = Modifier.testTag("caja_descuentos_status_reviewed")
                    )
                }

                Text(
                    text = "Solo descuentos de Administradores y Vendedores por pago fijo.",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // 2. Results List
        if (visibleDiscounts.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("caja_descuentos_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Percent,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = if (selectedRange == CajaDiscountDateRange.TODAY) {
                            "Sin descuentos para Hoy"
                        } else {
                            "Sin descuentos en ${dateBounds.displayLabel}"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "No se encontraron descuentos declarados entre administradores y vendedores por pago fijo en este intervalo.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("caja_descuentos_results_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleDiscounts.forEach { item ->
                    CajaFixedPayDiscountCard(
                        item = item,
                        formattedDate = dateFmt.format(Date(item.discountDateMillis)),
                        isPairedWithCounterpart = pairedRolesByInvoiceId[item.invoiceId] == true,
                        canEvaluateCaja = canEvaluateCaja,
                        onMarkVerified = {
                            onEvaluateDiscount(
                                item.id,
                                InvoiceDiscountEvaluationStatus.APPROVED,
                                "Verificado por Caja"
                            )
                        },
                        onMarkToReview = { flaggingItem = item }
                    )
                }
            }
        }
    }

    flaggingItem?.let { target ->
        CajaMarkToReviewDiscountDialog(
            item = target,
            onConfirm = { note ->
                onEvaluateDiscount(target.id, InvoiceDiscountEvaluationStatus.OBSERVED, note)
                flaggingItem = null
            },
            onDismiss = { flaggingItem = null }
        )
    }
}

@Composable
private fun CajaColoredStatusPill(
    label: String,
    icon: ImageVector? = null,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = if (selected) accentColor.copy(alpha = 0.2f) else accentColor.copy(alpha = 0.08f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else accentColor.copy(alpha = 0.4f)
        ),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(15.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CajaFixedPayDiscountCard(
    item: CollectionInvoiceDiscountEntity,
    formattedDate: String,
    isPairedWithCounterpart: Boolean,
    canEvaluateCaja: Boolean,
    onMarkVerified: () -> Unit,
    onMarkToReview: () -> Unit
) {
    val isSellerOrigin = item.detailedByRoleEnum.isStandardSeller
    val originColor = if (isSellerOrigin) BurnishedGold else ImperialTeal
    val evalStatus = item.evaluationStatusEnum

    val statusLabel: String
    val statusColor: Color
    val statusIcon: androidx.compose.ui.graphics.vector.ImageVector
    when (evalStatus) {
        InvoiceDiscountEvaluationStatus.APPROVED -> {
            statusLabel = "Revisados"
            statusColor = RiskGreen
            statusIcon = Icons.Default.CheckCircle
        }
        InvoiceDiscountEvaluationStatus.OBSERVED -> {
            statusLabel = "Revisar"
            statusColor = RiskRed
            statusIcon = Icons.Default.ErrorOutline
        }
        InvoiceDiscountEvaluationStatus.PENDING_REVIEW -> {
            statusLabel = "Pendiente"
            statusColor = RiskAmber
            statusIcon = Icons.Default.Schedule
        }
    }
    val cardStatusLabel = if (evalStatus == InvoiceDiscountEvaluationStatus.APPROVED) "Revisado" else statusLabel

    val motiveTitle = item.discountTypeLabel.ifBlank { item.discountTypeEnum.labelEs }
    val showSubDetail = item.detail.isNotBlank() &&
        !item.detail.trim().equals(motiveTitle.trim(), ignoreCase = true)
    val sellerDisplay = item.sellerName.ifBlank {
        if (isSellerOrigin) item.detailedByName else "—"
    }
    val boothDisplay = if (item.boothCode.isNotBlank()) {
        "${item.boothName} (${item.boothCode})"
    } else {
        item.boothName.ifBlank { "—" }
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (evalStatus == InvoiceDiscountEvaluationStatus.PENDING_REVIEW) 1.dp else 1.4.dp,
            color = if (evalStatus == InvoiceDiscountEvaluationStatus.PENDING_REVIEW) {
                MaterialTheme.colorScheme.outlineVariant
            } else {
                statusColor.copy(alpha = 0.65f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_descuento_card_${item.id.take(8)}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Row 1: Motivo (descuento) + Cantidad
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(originColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = invoiceDiscountTypeIcon(item.discountTypeEnum),
                        contentDescription = motiveTitle,
                        tint = originColor,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Motivo",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = motiveTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (showSubDetail) {
                        Text(
                            text = item.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Cantidad",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "-${formatMoney(item.amount)}",
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed
                    )
                }
            }

            // Row 2: Required fields — Admin, Vendedor, Puesto
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CajaDiscountFieldRow(label = "Admin:", value = item.adminName.ifBlank { "—" })
                    CajaDiscountFieldRow(label = "Vendedor:", value = sellerDisplay)
                    CajaDiscountFieldRow(label = "Puesto:", value = boothDisplay)
                }
            }

            // Row 3: Origin tag + Pairing indicator + Verification Status badge (green Revisado / red Revisar)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = originColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = if (isSellerOrigin) "Declaró Vendedor" else "Declaró Admin",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = originColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                    if (isPairedWithCounterpart) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Par factura",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                maxLines = 1
                            )
                        }
                    }
                }

                Surface(
                    color = statusColor.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.65f)),
                    modifier = Modifier.testTag("caja_descuento_status_badge_${item.id.take(8)}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = cardStatusLabel,
                            tint = statusColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = cardStatusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Black,
                            color = statusColor,
                            maxLines = 1
                        )
                    }
                }
            }

            // Row 4: Folio + timestamp (+ evaluator note when present)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fac. ${item.invoiceFolio}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (item.evaluatedByName.isNotBlank()) {
                val notePart = if (item.evaluationNote.isNotBlank()) " • ${item.evaluationNote}" else ""
                Text(
                    text = "${if (evalStatus == InvoiceDiscountEvaluationStatus.APPROVED) "Revisado" else "Revisar"} por ${item.evaluatedByName}$notePart",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = statusColor
                )
            }

            // Row 5: Cashier Verification Actions (Verificado in green / Revisar in red)
            if (canEvaluateCaja) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val isVerified = evalStatus == InvoiceDiscountEvaluationStatus.APPROVED
                    val isToReview = evalStatus == InvoiceDiscountEvaluationStatus.OBSERVED

                    OutlinedButton(
                        onClick = onMarkVerified,
                        colors = if (isVerified) {
                            ButtonDefaults.outlinedButtonColors(
                                containerColor = RiskGreen,
                                contentColor = Color.White
                            )
                        } else {
                            ButtonDefaults.outlinedButtonColors(
                                contentColor = RiskGreen
                            )
                        },
                        border = BorderStroke(1.2.dp, RiskGreen),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("caja_descuento_verify_btn_${item.id.take(8)}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Marcar como verificado",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Verificado",
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }

                    OutlinedButton(
                        onClick = onMarkToReview,
                        colors = if (isToReview) {
                            ButtonDefaults.outlinedButtonColors(
                                containerColor = RiskRed,
                                contentColor = Color.White
                            )
                        } else {
                            ButtonDefaults.outlinedButtonColors(
                                contentColor = RiskRed
                            )
                        },
                        border = BorderStroke(1.2.dp, RiskRed),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("caja_descuento_review_btn_${item.id.take(8)}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Flag,
                            contentDescription = "Marcar para revisar",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Revisar",
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CajaDiscountFieldRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(62.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CajaMarkToReviewDiscountDialog(
    item: CollectionInvoiceDiscountEntity,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var noteText by remember(item.id) { mutableStateOf(item.evaluationNote) }
    val validNote = noteText.trim().length >= 3
    val quickReasons = listOf(
        "Sin comprobante físico",
        "Monto no coincide",
        "Confirmar con admin",
        "Confirmar con vendedor"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Flag, contentDescription = null, tint = RiskRed) },
        title = { Text("Marcar para Revisar", color = RiskRed, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${item.discountTypeLabel} (-${formatMoney(item.amount)}) • ${item.boothName}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickReasons.forEach { reason ->
                        CompactFilterPill(
                            label = reason,
                            selected = noteText.trim() == reason,
                            onClick = { noteText = reason }
                        )
                    }
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Motivo para revisar") },
                    placeholder = { Text("Indique qué debe verificarse...") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_descuento_review_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(noteText.trim()) },
                enabled = validNote,
                colors = ButtonDefaults.buttonColors(containerColor = RiskRed, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("caja_descuento_review_confirm_btn")
            ) {
                Text("Marcar Revisar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar")
            }
        }
    )
}
