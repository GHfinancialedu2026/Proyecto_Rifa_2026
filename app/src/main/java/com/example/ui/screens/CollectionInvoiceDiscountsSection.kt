package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.AdminFactGenPendEngine
import com.example.ui.components.ColoredSubmenuChip
import com.example.ui.components.SectionHeader
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.boothAccentColor
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

internal fun invoiceDiscountTypeIcon(type: InvoiceDiscountType): ImageVector = when (type) {
    InvoiceDiscountType.ALQUILER -> Icons.Default.HomeWork
    InvoiceDiscountType.ENERGIA -> Icons.Default.Bolt
    InvoiceDiscountType.RECARGA -> Icons.Default.PhoneAndroid
    InvoiceDiscountType.INTERNET -> Icons.Default.Wifi
    InvoiceDiscountType.MARCADORES -> Icons.Default.Edit
    InvoiceDiscountType.CANGUROS -> Icons.Default.WorkOutline
    InvoiceDiscountType.PAGO_SALARIO -> Icons.Default.AccountBalanceWallet
    InvoiceDiscountType.ADELANTO_SALARIO -> Icons.Default.Payments
    InvoiceDiscountType.BOLSAS -> Icons.Default.ShoppingBag
    InvoiceDiscountType.PREMIO_PAGADO -> Icons.Default.EmojiEvents
    InvoiceDiscountType.OTRO -> Icons.Default.ReceiptLong
}

/**
 * Shared modular utility discount editor embedded inside BOTH the Administrator's
 * "Generar Factura de Cobro" modal and eligible (Fixed-Salary) Sellers/Rotators'
 * "Pagar Factura de Cobro" modal.
 * Exposes all 9 utility discount types (Alquiler, Energía, Recarga, Internet, Marcadores,
 * Canguros, Pago salario, Adelanto de salario, Bolsas) with multi-item support.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AdminInvoiceUtileriaDiscountEditor(
    selectedType: InvoiceDiscountType,
    onSelectType: (InvoiceDiscountType) -> Unit,
    amountText: String,
    onAmountTextChange: (String) -> Unit,
    detailText: String,
    onDetailTextChange: (String) -> Unit,
    addedDiscounts: List<InvoiceDiscountDraft>,
    onAddCurrentDiscount: () -> Unit,
    onRemoveDiscountAt: (Int) -> Unit,
    title: String = "Descuento de Utilería en Factura (Opcional)",
    subtitle: String = "Seleccione el tipo de utilería y monto para que salga detallado y descontado directamente en la factura:",
    tagPrefix: String = "admin_invoice",
    lockedTypes: Map<InvoiceDiscountType, String> = emptyMap(),
    suggestedAmountsByType: Map<InvoiceDiscountType, Double> = emptyMap()
) {
    val parsedPendingAmount = amountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val selectedLockedReason = lockedTypes[selectedType]
    val isSelectedTypeLocked = selectedLockedReason != null
    val totalWithPending = addedDiscounts.sumOf { it.amount } + (if (isSelectedTypeLocked) 0.0 else parsedPendingAmount)

    LaunchedEffect(lockedTypes, selectedType) {
        if (selectedType in lockedTypes) {
            val fallback = InvoiceDiscountType.UTILERIA_TYPES.firstOrNull { it !in lockedTypes }
            if (fallback != null) {
                onSelectType(fallback)
                if (amountText.isNotBlank()) onAmountTextChange("")
            }
        }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            width = if (totalWithPending > 0.005) 1.4.dp else 1.dp,
            color = if (totalWithPending > 0.005) BurnishedGold else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("${tagPrefix}_utileria_discount_editor")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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
                        imageVector = Icons.Default.Discount,
                        contentDescription = null,
                        tint = BurnishedGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (totalWithPending > 0.005) {
                    Text(
                        text = "-${formatMoney(totalWithPending)}",
                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed
                    )
                }
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                InvoiceDiscountType.UTILERIA_TYPES.forEach { discountType ->
                    val isLocked = discountType in lockedTypes
                    FilterChip(
                        selected = !isLocked && selectedType == discountType,
                        enabled = !isLocked,
                        onClick = {
                            if (!isLocked) {
                                onSelectType(discountType)
                                val suggested = suggestedAmountsByType[discountType] ?: 0.0
                                if (suggested > 0.005 && amountText.isBlank()) {
                                    val formatted = if (suggested % 1.0 == 0.0) suggested.toInt().toString() else "%.2f".format(Locale.US, suggested)
                                    onAmountTextChange(formatted)
                                }
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isLocked) Icons.Default.Lock else invoiceDiscountTypeIcon(discountType),
                                contentDescription = if (isLocked) "${discountType.labelEs} bloqueado este mes" else null,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (isLocked) "${discountType.labelEs} (Pagado)" else discountType.labelEs,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("${tagPrefix}_discount_type_${discountType.name.lowercase(Locale.ROOT)}")
                    )
                }
            }

            if (lockedTypes.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RiskAmberContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        lockedTypes.values.forEach { msg ->
                            Text(
                                text = "🔒 $msg",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { raw ->
                    val cleaned = raw.filter { it.isDigit() || it == '.' }
                    if (cleaned.count { it == '.' } <= 1) {
                        onAmountTextChange(cleaned)
                    }
                },
                enabled = !isSelectedTypeLocked,
                label = { Text("Cantidad a descontar • ${selectedType.labelEs} (C$)") },
                placeholder = { Text("0.00") },
                prefix = { Text("C$ ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}_discount_amount_input")
            )

            OutlinedTextField(
                value = detailText,
                onValueChange = onDetailTextChange,
                enabled = !isSelectedTypeLocked,
                label = { Text("Detalle del descuento (Opcional)") },
                placeholder = { Text("Ej: Recibo semanal, compra en librería...") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${tagPrefix}_discount_detail_input")
            )

            Button(
                onClick = onAddCurrentDiscount,
                enabled = !isSelectedTypeLocked && parsedPendingAmount > 0.005,
                colors = com.example.ui.components.createActionButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("${tagPrefix}_add_discount_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Agregar otro descuento a esta factura")
            }

            if (addedDiscounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        text = "Descuentos agregados (${addedDiscounts.size}):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MidnightNavy
                    )
                    addedDiscounts.forEachIndexed { idx, item ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = invoiceDiscountTypeIcon(item.type),
                                    contentDescription = item.type.labelEs,
                                    tint = ImperialTeal,
                                    modifier = Modifier.size(16.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.type.labelEs,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (item.detail.isNotBlank()) {
                                        Text(
                                            text = item.detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = "-${formatMoney(item.amount)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                                IconButton(
                                    onClick = { onRemoveDiscountAt(idx) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Quitar descuento",
                                        tint = RiskRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class BoothDiscountSummaryRow(
    val boothId: String,
    val boothName: String,
    val boothCode: String,
    val totalAmount: Double,
    val sellerAmount: Double,
    val adminAmount: Double,
    val totalCount: Int,
    val pendingReviewCount: Int
)

private enum class DiscountPeriodPreset(
    val labelEs: String,
    val icon: ImageVector
) {
    FORTNIGHT("Quincena", Icons.Default.CalendarViewWeek),
    MONTH("Mes", Icons.Default.CalendarMonth)
}

private data class DiscountDateWindow(
    val startMillis: Long,
    val endMillis: Long,
    val startDayKey: String,
    val endDayKey: String,
    val summaryLabel: String,
    val monthLabel: String,
    val lastDayOfMonth: Int
)

private fun resolveDiscountDateWindow(
    preset: DiscountPeriodPreset,
    selectedYear: Int,
    selectedMonthZeroBased: Int,
    fortnightHalf: Int,
    timeZone: TimeZone
): DiscountDateWindow {
    val monthCal = Calendar.getInstance(timeZone).apply {
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.YEAR, selectedYear)
        set(Calendar.MONTH, selectedMonthZeroBased)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val lastDay = monthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val monthNameFmt = SimpleDateFormat("MMMM yyyy", Locale("es", "NI")).apply {
        this.timeZone = timeZone
    }
    val rawMonthLabel = monthNameFmt.format(monthCal.time)
    val monthLabel = rawMonthLabel.replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale("es", "NI")) else it.toString()
    }

    val (startDay, endDay) = when (preset) {
        DiscountPeriodPreset.FORTNIGHT -> {
            if (fortnightHalf == 1) 1 to 15 else 16 to lastDay
        }
        DiscountPeriodPreset.MONTH -> 1 to lastDay
    }

    val startMs = (monthCal.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, startDay)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val endMs = (monthCal.clone() as Calendar).apply {
        set(Calendar.DAY_OF_MONTH, endDay)
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    val startKey = AdminFactGenPendEngine.formatDayKey(startMs, timeZone)
    val endKey = AdminFactGenPendEngine.formatDayKey(endMs, timeZone)
    val startDisp = AdminFactGenPendEngine.formatDisplayDate(startKey)
    val endDisp = AdminFactGenPendEngine.formatDisplayDate(endKey)
    val summaryPrefix = if (preset == DiscountPeriodPreset.FORTNIGHT) {
        "Quincena ${startDay.toString().padStart(2, '0')}-${endDay.toString().padStart(2, '0')}"
    } else {
        "Mes $monthLabel"
    }

    return DiscountDateWindow(
        startMillis = startMs,
        endMillis = endMs,
        startDayKey = startKey,
        endDayKey = endKey,
        summaryLabel = "$summaryPrefix: $startDisp – $endDisp",
        monthLabel = monthLabel,
        lastDayOfMonth = lastDay
    )
}

/**
 * LazyListScope entry point displaying the independent `collection_invoice_discounts` registry
 * inside Caja/Finanzas so Administrators and the Caja Department can audit & evaluate every
 * booth's declared discounts (fecha, tipo, cantidad, detalle, puesto, quién lo detalló, evaluación).
 */
fun LazyListScope.collectionInvoiceDiscountsItems(
    discounts: List<CollectionInvoiceDiscountEntity>,
    booths: List<BoothEntity>,
    actorRole: UserRole,
    onEvaluateDiscount: (discountId: String, status: InvoiceDiscountEvaluationStatus, note: String) -> Unit,
    timeZone: TimeZone,
    nowMillis: Long = System.currentTimeMillis()
) {
    item(key = "collection_invoice_discounts_registry_root") {
        CollectionInvoiceDiscountsRegistryContent(
            discounts = discounts,
            booths = booths,
            actorRole = actorRole,
            onEvaluateDiscount = onEvaluateDiscount,
            timeZone = timeZone,
            nowMillis = nowMillis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CollectionInvoiceDiscountsRegistryContent(
    discounts: List<CollectionInvoiceDiscountEntity>,
    booths: List<BoothEntity>,
    actorRole: UserRole,
    onEvaluateDiscount: (discountId: String, status: InvoiceDiscountEvaluationStatus, note: String) -> Unit,
    timeZone: TimeZone,
    nowMillis: Long
) {
    val initialCal = remember(nowMillis / 60_000L, timeZone.id) {
        Calendar.getInstance(timeZone).apply { timeInMillis = nowMillis }
    }
    var periodPreset by remember { mutableStateOf(DiscountPeriodPreset.MONTH) }
    var selectedYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var fortnightHalf by remember {
        mutableIntStateOf(if (initialCal.get(Calendar.DAY_OF_MONTH) <= 15) 1 else 2)
    }
    var showMonthDatePicker by remember { mutableStateOf(false) }

    var boothFilterId by remember { mutableStateOf<String?>(null) }
    var typeFilter by remember { mutableStateOf<InvoiceDiscountType?>(null) }
    var observingItem by remember { mutableStateOf<CollectionInvoiceDiscountEntity?>(null) }

    val canEvaluateCaja = actorRole == UserRole.CASHIER || actorRole.isExecutive

    val activeDateWindow = remember(periodPreset, selectedYear, selectedMonth, fortnightHalf, timeZone.id) {
        resolveDiscountDateWindow(
            preset = periodPreset,
            selectedYear = selectedYear,
            selectedMonthZeroBased = selectedMonth,
            fortnightHalf = fortnightHalf,
            timeZone = timeZone
        )
    }

    val dateFilteredDiscounts = remember(discounts, activeDateWindow) {
        discounts.filter { item ->
            val millis = item.discountDateMillis
            if (millis > 0L) {
                millis in activeDateWindow.startMillis..activeDateWindow.endMillis
            } else {
                item.discountDateKey >= activeDateWindow.startDayKey &&
                    item.discountDateKey <= activeDateWindow.endDayKey
            }
        }
    }

    val filtered = remember(dateFilteredDiscounts, boothFilterId, typeFilter) {
        dateFilteredDiscounts.filter { item ->
            val boothOk = boothFilterId == null || item.boothId == boothFilterId
            val typeOk = typeFilter == null || item.discountTypeEnum == typeFilter
            boothOk && typeOk
        }
    }

    val distinctBoothsCount = remember(filtered) {
        filtered.map { it.boothId }.distinct().size
    }

    val totalAmount = remember(filtered) { filtered.sumOf { it.amount } }
    val filteredPendingCount = remember(filtered) {
        filtered.count { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.PENDING_REVIEW }
    }
    val filteredApprovedCount = remember(filtered) {
        filtered.count { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.APPROVED }
    }
    val filteredObservedCount = remember(filtered) {
        filtered.count { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.OBSERVED }
    }
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("collection_invoice_discounts_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        // 1. Compact Date Period Search Filter (Quincena / Mes + Calendar Month/Year selector)
        SystemTitledPanel(
            title = "Búsqueda por Período",
            subtitle = activeDateWindow.summaryLabel,
            icon = Icons.Default.DateRange,
            headerColor = MaterialTheme.colorScheme.primary
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("discounts_period_filter_row")
            ) {
                DiscountPeriodPreset.entries.forEach { preset ->
                    ColoredSubmenuChip(
                        selected = periodPreset == preset,
                        onClick = { periodPreset = preset },
                        label = preset.labelEs,
                        icon = preset.icon,
                        modifier = Modifier.testTag("discount_period_${preset.name.lowercase(Locale.ROOT)}")
                    )
                }
                OutlinedButton(
                    onClick = { showMonthDatePicker = true },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("discount_period_pick_month_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = "Seleccionar mes y año",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = activeDateWindow.monthLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (periodPreset == DiscountPeriodPreset.FORTNIGHT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val secondHalfEnd = activeDateWindow.lastDayOfMonth
                    FilterChip(
                        selected = fortnightHalf == 1,
                        onClick = { fortnightHalf = 1 },
                        leadingIcon = {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("01–15", fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("discount_fortnight_first_half_chip")
                    )
                    FilterChip(
                        selected = fortnightHalf == 2,
                        onClick = { fortnightHalf = 2 },
                        leadingIcon = {
                            Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("16–$secondHalfEnd", fontWeight = FontWeight.Bold) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("discount_fortnight_second_half_chip")
                    )
                }
            }
        }

        // 2. Reorganized Full-Visibility Totals Panels (Full-Width Hero + 2-Column Breakdown)
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, RiskRed.copy(alpha = 0.45f)),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("discounts_total_hero_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(RiskRed.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Discount,
                                contentDescription = "Total de descuentos",
                                tint = RiskRed,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Total Descuentos",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${filtered.size} registro${if (filtered.size == 1) "" else "s"} • $distinctBoothsCount puesto${if (distinctBoothsCount == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = periodPreset.labelEs,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                DiscountAutoFitAmountText(
                    text = formatMoney(totalAmount),
                    color = RiskRed,
                    maxFontSize = 26.sp,
                    minFontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DiscountStatusCountPill(
                        label = "Pend. Caja: $filteredPendingCount",
                        accent = RiskAmber
                    )
                    DiscountStatusCountPill(
                        label = "Aprobados: $filteredApprovedCount",
                        accent = RiskGreen
                    )
                    DiscountStatusCountPill(
                        label = "Observados: $filteredObservedCount",
                        accent = RiskRed
                    )
                }
            }
        }

        // 4. Filter Panel (Filtros de Consulta y Evaluación — Tipo de descuento + Búsqueda por puesto)
        SystemTitledPanel(
            title = "Filtros de Consulta y Evaluación",
            subtitle = "Filtre por tipo de descuento o busque por puesto",
            icon = Icons.Default.FilterList,
            headerColor = ImperialTeal
        ) {
            // Type filter
            Text(
                text = "Tipo de descuento",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item(key = "type_all") {
                    FilterChip(
                        selected = typeFilter == null,
                        onClick = { typeFilter = null },
                        label = { Text("Todos los tipos") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("discount_type_filter_all")
                    )
                }
                items(InvoiceDiscountType.entries, key = { it.name }) { dt ->
                    FilterChip(
                        selected = typeFilter == dt,
                        onClick = { typeFilter = if (typeFilter == dt) null else dt },
                        leadingIcon = {
                            Icon(invoiceDiscountTypeIcon(dt), contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        label = { Text(dt.labelEs, maxLines = 1) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("discount_type_filter_${dt.name.lowercase(Locale.ROOT)}")
                    )
                }
            }

            // Booth filter (horizontal scrollable selector)
            if (booths.size > 1 || boothFilterId != null) {
                Text(
                    text = "Puesto",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item(key = "booth_all") {
                        FilterChip(
                            selected = boothFilterId == null,
                            onClick = { boothFilterId = null },
                            label = { Text("Todos los puestos") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("discount_booth_filter_all")
                        )
                    }
                    items(booths, key = { it.id }) { booth ->
                        FilterChip(
                            selected = boothFilterId == booth.id,
                            onClick = { boothFilterId = if (boothFilterId == booth.id) null else booth.id },
                            label = { Text(booth.name, maxLines = 1) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("discount_booth_filter_${booth.id}")
                        )
                    }
                }
            }
        }

        // 5. Records List
        if (filtered.isEmpty()) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        text = "Sin descuentos registrados para esta consulta",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "No se encontraron descuentos en ${activeDateWindow.summaryLabel} con los filtros seleccionados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.forEach { item ->
                    InvoiceDiscountRecordCard(
                        item = item,
                        formattedDate = fmt.format(Date(item.discountDateMillis)),
                        canEvaluateCaja = canEvaluateCaja,
                        onApproveClick = {
                            onEvaluateDiscount(item.id, InvoiceDiscountEvaluationStatus.APPROVED, "Revisado y aprobado por Caja")
                        },
                        onObserveClick = { observingItem = item }
                    )
                }
            }
        }
    }

    if (showMonthDatePicker) {
        val initialDayKey = String.format(
            Locale.US,
            "%04d-%02d-01",
            selectedYear,
            selectedMonth + 1
        )
        FactGenPendDatePickerDialog(
            title = "Seleccionar mes en calendario",
            initialDayKey = initialDayKey,
            onDateSelected = { picked ->
                val parts = picked.split("-")
                val y = parts.getOrNull(0)?.toIntOrNull()
                val m = parts.getOrNull(1)?.toIntOrNull()
                if (y != null && m != null && m in 1..12) {
                    selectedYear = y
                    selectedMonth = m - 1
                }
            },
            onDismiss = { showMonthDatePicker = false }
        )
    }

    observingItem?.let { target ->
        CajaObserveDiscountDialog(
            item = target,
            onConfirmObserve = { note ->
                onEvaluateDiscount(target.id, InvoiceDiscountEvaluationStatus.OBSERVED, note)
                observingItem = null
            },
            onDismiss = { observingItem = null }
        )
    }
}

@Composable
private fun DiscountRoleTotalCard(
    title: String,
    amount: Double,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            DiscountAutoFitAmountText(
                text = formatMoney(amount),
                color = accentColor,
                maxFontSize = 18.sp,
                minFontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DiscountStatusCountPill(
    label: String,
    accent: Color
) {
    Surface(
        color = accent.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun DiscountAutoFitAmountText(
    text: String,
    color: Color,
    maxFontSize: androidx.compose.ui.unit.TextUnit,
    minFontSize: androidx.compose.ui.unit.TextUnit,
    fontWeight: FontWeight,
    modifier: Modifier = Modifier
) {
    var currentSize by remember(text, maxFontSize) { mutableStateOf(maxFontSize) }
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.titleMedium.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = currentSize,
            fontWeight = fontWeight
        ),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { result ->
            if (result.didOverflowWidth && currentSize > minFontSize) {
                currentSize = (currentSize.value - 1f).coerceAtLeast(minFontSize.value).sp
            }
        },
        modifier = modifier
    )
}

@Composable
private fun InvoiceDiscountRecordCard(
    item: CollectionInvoiceDiscountEntity,
    formattedDate: String,
    canEvaluateCaja: Boolean,
    onApproveClick: () -> Unit,
    onObserveClick: () -> Unit
) {
    val isSeller = item.detailedByRoleEnum.isStandardSeller
    val roleColor = if (isSeller) BurnishedGold else ImperialTeal
    val evalColor = when (item.evaluationStatusEnum) {
        InvoiceDiscountEvaluationStatus.PENDING_REVIEW -> RiskAmber
        InvoiceDiscountEvaluationStatus.APPROVED -> RiskGreen
        InvoiceDiscountEvaluationStatus.OBSERVED -> RiskRed
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("invoice_discount_record_${item.id.take(8)}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(roleColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = invoiceDiscountTypeIcon(item.discountTypeEnum),
                        contentDescription = item.discountTypeLabel,
                        tint = roleColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.discountTypeLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${item.boothName}${if (item.boothCode.isNotBlank()) " (${item.boothCode})" else ""}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = "-${formatMoney(item.amount)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = RiskRed
                )
            }

            if (item.detail.isNotBlank()) {
                Text(
                    text = "Detalle: ${item.detail}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = roleColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Detalló: ${item.detailedByRoleLabelEs} (${item.detailedByName})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = roleColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Factura: ${item.invoiceFolio}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = evalColor.copy(alpha = 0.15f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = item.evaluationStatusEnum.labelEs,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = evalColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            if (item.evaluatedByName.isNotBlank()) {
                Text(
                    text = "Evaluó Caja: ${item.evaluatedByName}${if (item.evaluationNote.isNotBlank()) " • ${item.evaluationNote}" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = evalColor
                )
            }

            if (canEvaluateCaja) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onApproveClick,
                        enabled = item.evaluationStatusEnum != InvoiceDiscountEvaluationStatus.APPROVED,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("caja_approve_discount_${item.id.take(8)}")
                    ) {
                        Icon(Icons.Default.CheckCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = RiskGreen)
                        Spacer(Modifier.width(4.dp))
                        Text("Aprobar", color = RiskGreen)
                    }
                    OutlinedButton(
                        onClick = onObserveClick,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .testTag("caja_observe_discount_${item.id.take(8)}")
                    ) {
                        Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(16.dp), tint = RiskRed)
                        Spacer(Modifier.width(4.dp))
                        Text("Observar", color = RiskRed)
                    }
                }
            }
        }
    }
}

@Composable
private fun CajaObserveDiscountDialog(
    item: CollectionInvoiceDiscountEntity,
    onConfirmObserve: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var noteText by remember(item.id) { mutableStateOf(item.evaluationNote) }
    val validNote = noteText.trim().length >= 3

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Flag, contentDescription = null, tint = RiskRed) },
        title = { Text("Observar Descuento de Puesto") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${item.discountTypeLabel} (-${formatMoney(item.amount)}) • ${item.boothName} (${item.invoiceFolio})",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Observación de Caja") },
                    placeholder = { Text("Ej: Solicitar recibo físico / monto excede límite...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_observe_discount_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmObserve(noteText.trim()) },
                enabled = validNote,
                colors = ButtonDefaults.buttonColors(containerColor = RiskRed, contentColor = Color.White),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("caja_observe_discount_confirm_btn")
            ) {
                Text("Guardar Observación")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        }
    )
}
