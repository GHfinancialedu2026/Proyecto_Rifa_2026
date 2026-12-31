package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import com.example.data.local.*
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.boothAccentColor
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

private enum class UtileriaDatePreset(val labelEs: String) {
    TODAY("Hoy"),
    DAYS_7("7 Días"),
    DAYS_15("15 Días"),
    DAYS_30("30 Días"),
    THIS_MONTH("Este Mes"),
    CUSTOM("Personalizado")
}

private data class BoothUtileriaComparison(
    val booth: BoothEntity,
    val grossSales: Double,
    val operationalCommissionEarned: Double,
    val utileriaSpent: Double,
    val expenseCount: Int,
    val adminInvoiceDiscounts: Double = 0.0,
    val adminInvoiceDiscountCount: Int = 0
) {
    val totalOperationalOutflow: Double
        get() = utileriaSpent + adminInvoiceDiscounts

    val netBalance: Double
        get() = operationalCommissionEarned - totalOperationalOutflow
}

private data class UtileriaIntervalReport(
    val startDateKey: String,
    val endDateKey: String,
    val operationalPct: Double,
    val totalGrossSales: Double,
    val totalTicketsCount: Int,
    val operationalCommissionEarned: Double,
    val totalUtileriaSpent: Double,
    val totalAdminInvoiceDiscounts: Double = 0.0,
    val adminInvoiceDiscountsCount: Int = 0,
    val expensesInRange: List<AdminUtileriaExpenseEntity>,
    val boothComparisons: List<BoothUtileriaComparison>,
    val breakdownByType: List<Pair<UtileriaItemType, Double>>
) {
    val totalOperationalCharged: Double
        get() = totalUtileriaSpent + totalAdminInvoiceDiscounts

    val netOperationalBalance: Double
        get() = operationalCommissionEarned - totalOperationalCharged

    val consumptionRatio: Float
        get() = when {
            operationalCommissionEarned <= 0.0 -> if (totalOperationalCharged > 0.0) 1f else 0f
            else -> (totalOperationalCharged / operationalCommissionEarned).toFloat().coerceIn(0f, 1f)
        }

    val consumptionPct: Double
        get() = if (operationalCommissionEarned > 0.0) {
            (totalOperationalCharged / operationalCommissionEarned) * 100.0
        } else if (totalOperationalCharged > 0.0) {
            100.0
        } else {
            0.0
        }
}

private fun utileriaTypeIcon(type: UtileriaItemType): ImageVector = when (type) {
    UtileriaItemType.ROLLOS -> Icons.Default.ReceiptLong
    UtileriaItemType.RENTA -> Icons.Default.HomeWork
    UtileriaItemType.RECARGA -> Icons.Default.PhoneAndroid
    UtileriaItemType.MARCADORES -> Icons.Default.Edit
    UtileriaItemType.BOLSAS -> Icons.Default.ShoppingBag
    UtileriaItemType.PIZARRA -> Icons.Default.Dashboard
    UtileriaItemType.BAJILLA -> Icons.Default.Lightbulb
    UtileriaItemType.EXTENSION -> Icons.Default.Power
    UtileriaItemType.SILLA -> Icons.Default.EventSeat
    UtileriaItemType.MESA -> Icons.Default.TableRestaurant
    UtileriaItemType.IMPRESORA -> Icons.Default.Print
}

private fun computePresetBounds(
    preset: UtileriaDatePreset,
    serverNowMillis: Long,
    timeZone: TimeZone
): Pair<Long, Long> {
    val endCal = Calendar.getInstance(timeZone).apply {
        timeInMillis = serverNowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val endDayStart = endCal.timeInMillis
    val startCal = Calendar.getInstance(timeZone).apply { timeInMillis = endDayStart }
    when (preset) {
        UtileriaDatePreset.TODAY -> Unit
        UtileriaDatePreset.DAYS_7 -> startCal.add(Calendar.DAY_OF_MONTH, -6)
        UtileriaDatePreset.DAYS_15 -> startCal.add(Calendar.DAY_OF_MONTH, -14)
        UtileriaDatePreset.DAYS_30 -> startCal.add(Calendar.DAY_OF_MONTH, -29)
        UtileriaDatePreset.THIS_MONTH -> startCal.set(Calendar.DAY_OF_MONTH, 1)
        UtileriaDatePreset.CUSTOM -> Unit
    }
    return startCal.timeInMillis to endDayStart
}

private fun fmtCordobas(amount: Double): String =
    com.example.data.repository.formatNetCordobas(amount)

/**
 * LazyListScope entry point for the Commission Administrator's "Utilería" management tab.
 */
fun LazyListScope.adminUtileriaItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    actor: UserEntity,
    booths: List<BoothEntity>,
    serverNowMillis: Long
) {
    item(key = "admin_utileria_root") {
        AdminUtileriaContent(
            uiState = uiState,
            viewModel = viewModel,
            actor = actor,
            booths = booths,
            serverNowMillis = serverNowMillis
        )
    }
}

@Composable
private fun AdminUtileriaContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
    actor: UserEntity,
    booths: List<BoothEntity>,
    serverNowMillis: Long
) {
    val timeZone = remember { TimeZone.getDefault() }
    val adminBooths = remember(booths, actor.id) {
        booths.filter { it.adminId == actor.id }.sortedBy { it.name.lowercase(Locale.ROOT) }
    }
    val initialMonthBounds = remember(actor.id) {
        computePresetBounds(UtileriaDatePreset.THIS_MONTH, serverNowMillis, timeZone)
    }

    var activePreset by remember(actor.id) { mutableStateOf(UtileriaDatePreset.THIS_MONTH) }
    var startDateMillis by remember(actor.id) { mutableLongStateOf(initialMonthBounds.first) }
    var endDateMillis by remember(actor.id) { mutableLongStateOf(initialMonthBounds.second) }
    var selectedBoothFilterId by remember(actor.id) { mutableStateOf<String?>(null) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }
    var deletingExpense by remember { mutableStateOf<AdminUtileriaExpenseEntity?>(null) }

    val startDateKey = remember(startDateMillis) { DailyDrawRegistryBuilder.dayKeyOf(startDateMillis, timeZone) }
    val endDateKey = remember(endDateMillis) { DailyDrawRegistryBuilder.dayKeyOf(endDateMillis, timeZone) }
    val startDisplay = remember(startDateMillis) { DailyDrawRegistryBuilder.displayDateOf(startDateMillis, timeZone) }
    val endDisplay = remember(endDateMillis) { DailyDrawRegistryBuilder.displayDateOf(endDateMillis, timeZone) }

    val report = remember(
        actor.id,
        actor.operationalExpensePct,
        adminBooths,
        uiState.scopedAdminUtileriaExpenses,
        uiState.scopedCollectionInvoiceDiscounts,
        uiState.scopedTickets,
        startDateKey,
        endDateKey
    ) {
        val adminBoothIds = adminBooths.map { it.id }.toSet()
        val expensesInRange = uiState.scopedAdminUtileriaExpenses
            .filter { exp ->
                exp.adminId == actor.id &&
                    exp.expenseDateKey >= startDateKey &&
                    exp.expenseDateKey <= endDateKey
            }
            .sortedWith(compareByDescending<AdminUtileriaExpenseEntity> { it.expenseDateKey }.thenByDescending { it.createdAt })

        val adminInvoiceDiscountsInRange = uiState.scopedCollectionInvoiceDiscounts.filter { disc ->
            disc.adminId == actor.id &&
                disc.detailedByRole == UserRole.ADMINISTRATOR.name &&
                disc.discountDateKey >= startDateKey &&
                disc.discountDateKey <= endDateKey
        }

        val intervalTickets = uiState.scopedTickets.filter { ticket ->
            !ticket.isVoided &&
                ticket.boothId in adminBoothIds &&
                DailyDrawRegistryBuilder.dayKeyOf(ticket.createdAt, timeZone) in startDateKey..endDateKey
        }

        val salesByBoothId = intervalTickets.groupBy { it.boothId }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
        val expensesByBoothId = expensesInRange.groupBy { it.boothId }
        val discountsByBoothId = adminInvoiceDiscountsInRange.groupBy { it.boothId }

        val opPct = actor.operationalExpensePct.coerceAtLeast(0.0)
        val totalGrossSales = intervalTickets.sumOf { it.amount }
        val totalOpCommission = totalGrossSales * (opPct / 100.0)
        val totalSpent = expensesInRange.sumOf { it.amount }
        val totalInvoiceDiscounts = adminInvoiceDiscountsInRange.sumOf { it.amount }

        val boothComparisons = adminBooths.map { booth ->
            val boothGross = salesByBoothId[booth.id] ?: 0.0
            val boothExps = expensesByBoothId[booth.id].orEmpty()
            val boothDiscs = discountsByBoothId[booth.id].orEmpty()
            BoothUtileriaComparison(
                booth = booth,
                grossSales = boothGross,
                operationalCommissionEarned = boothGross * (opPct / 100.0),
                utileriaSpent = boothExps.sumOf { it.amount },
                expenseCount = boothExps.size,
                adminInvoiceDiscounts = boothDiscs.sumOf { it.amount },
                adminInvoiceDiscountCount = boothDiscs.size
            )
        }

        val breakdownByType = expensesInRange
            .groupBy { it.itemTypeEnum }
            .map { (type, list) -> type to list.sumOf { it.amount } }
            .sortedByDescending { it.second }

        UtileriaIntervalReport(
            startDateKey = startDateKey,
            endDateKey = endDateKey,
            operationalPct = opPct,
            totalGrossSales = totalGrossSales,
            totalTicketsCount = intervalTickets.size,
            operationalCommissionEarned = totalOpCommission,
            totalUtileriaSpent = totalSpent,
            totalAdminInvoiceDiscounts = totalInvoiceDiscounts,
            adminInvoiceDiscountsCount = adminInvoiceDiscountsInRange.size,
            expensesInRange = expensesInRange,
            boothComparisons = boothComparisons,
            breakdownByType = breakdownByType
        )
    }

    val filteredExpenses = remember(report.expensesInRange, selectedBoothFilterId) {
        if (selectedBoothFilterId == null) report.expensesInRange
        else report.expensesInRange.filter { it.boothId == selectedBoothFilterId }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_utileria_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "Utilería y Gastos Operativos",
            subtitle = "Admin por comisión (${"%.1f".format(actor.operationalExpensePct)}% gastos operativos sobre ${adminBooths.size} puesto${if (adminBooths.size == 1) "" else "s"})",
            action = {
                Button(
                    onClick = { showAddDialog = true },
                    enabled = adminBooths.isNotEmpty(),
                    colors = com.example.ui.components.createActionButtonColors(),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_add_utileria_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Registrar")
                }
            }
        )

        if (adminBooths.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Aún no tiene puestos asignados. Cree un puesto en la pestaña Puestos para registrar utilería y comparar sus gastos operativos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }
        }

        UtileriaDateRangePanel(
            activePreset = activePreset,
            startDisplay = startDisplay,
            endDisplay = endDisplay,
            onSelectPreset = { preset ->
                activePreset = preset
                if (preset != UtileriaDatePreset.CUSTOM) {
                    val (s, e) = computePresetBounds(preset, serverNowMillis, timeZone)
                    startDateMillis = s
                    endDateMillis = e
                }
            },
            onClickStartDate = { showStartPicker = true },
            onClickEndDate = { showEndPicker = true }
        )

        UtileriaOperationalComparisonPanel(
            report = report,
            startDisplay = startDisplay,
            endDisplay = endDisplay,
            boothsCount = adminBooths.size
        )

        // Expense Ledger Header + Booth Filter Chips
        SystemTitledPanel(
            title = "Detalle de Gastos de Utilería (${filteredExpenses.size})",
            subtitle = "Intervalo: $startDisplay al $endDisplay • Subtotal visible: ${fmtCordobas(filteredExpenses.sumOf { it.amount })}",
            icon = Icons.Default.Build,
            headerColor = ImperialTeal,
            modifier = Modifier.testTag("admin_utileria_ledger_panel")
        ) {
            if (adminBooths.size > 1) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item(key = "filter_all_booths") {
                        FilterChip(
                            selected = selectedBoothFilterId == null,
                            onClick = { selectedBoothFilterId = null },
                            label = { Text("Todos (${report.expensesInRange.size})") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    items(adminBooths, key = { it.id }) { booth ->
                        val count = report.expensesInRange.count { it.boothId == booth.id }
                        FilterChip(
                            selected = selectedBoothFilterId == booth.id,
                            onClick = { selectedBoothFilterId = booth.id },
                            label = { Text("${booth.name} ($count)", maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            if (filteredExpenses.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "Sin gastos de utilería en este intervalo",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Presione \"Registrar\" para ingresar gastos de rollos, renta, recargas, marcadores u otros suministros.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                filteredExpenses.forEach { expense ->
                    UtileriaExpenseRowCard(
                        expense = expense,
                        timeZone = timeZone,
                        onDeleteClick = { deletingExpense = expense }
                    )
                }
            }
        }
    }

    if (showStartPicker) {
        UtileriaSingleDatePickerDialog(
            title = "Fecha inicial (Desde)",
            initialLocalMillis = startDateMillis,
            onDismiss = { showStartPicker = false },
            onConfirmLocalMillis = { picked ->
                startDateMillis = picked
                if (endDateMillis < picked) endDateMillis = picked
                activePreset = UtileriaDatePreset.CUSTOM
                showStartPicker = false
            }
        )
    }

    if (showEndPicker) {
        UtileriaSingleDatePickerDialog(
            title = "Fecha final (Hasta)",
            initialLocalMillis = endDateMillis,
            onDismiss = { showEndPicker = false },
            onConfirmLocalMillis = { picked ->
                endDateMillis = picked
                if (startDateMillis > picked) startDateMillis = picked
                activePreset = UtileriaDatePreset.CUSTOM
                showEndPicker = false
            }
        )
    }

    if (showAddDialog) {
        AddAdminUtileriaExpenseDialog(
            adminBooths = adminBooths,
            defaultDateMillis = serverNowMillis,
            timeZone = timeZone,
            onDismiss = { showAddDialog = false },
            onSave = { booth, dateKey, dateMillis, itemType, amount, description ->
                viewModel.recordAdminUtileriaExpense(
                    booth = booth,
                    expenseDateKey = dateKey,
                    expenseDateMillis = dateMillis,
                    itemType = itemType,
                    amount = amount,
                    description = description,
                    onSuccess = { showAddDialog = false }
                )
            }
        )
    }

    deletingExpense?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingExpense = null },
            icon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = RiskRed) },
            title = { Text("Eliminar registro de utilería") },
            text = {
                Text(
                    "¿Desea eliminar el gasto de ${target.itemTypeEnum.labelEs} por ${fmtCordobas(target.amount)} " +
                        "del puesto ${target.boothName} (${target.expenseDateKey})?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteAdminUtileriaExpense(target) {
                            deletingExpense = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingExpense = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun UtileriaDateRangePanel(
    activePreset: UtileriaDatePreset,
    startDisplay: String,
    endDisplay: String,
    onSelectPreset: (UtileriaDatePreset) -> Unit,
    onClickStartDate: () -> Unit,
    onClickEndDate: () -> Unit
) {
    SystemTitledPanel(
        title = "Consulta por Intervalo de Fechas",
        subtitle = "Del $startDisplay al $endDisplay",
        icon = Icons.Default.DateRange,
        headerColor = BurnishedGold,
        modifier = Modifier.testTag("utileria_date_range_panel")
    ) {
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val quickPresets = listOf(
                UtileriaDatePreset.TODAY,
                UtileriaDatePreset.DAYS_7,
                UtileriaDatePreset.DAYS_15,
                UtileriaDatePreset.DAYS_30,
                UtileriaDatePreset.THIS_MONTH
            )
            items(quickPresets, key = { it.name }) { preset ->
                FilterChip(
                    selected = activePreset == preset,
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.labelEs, maxLines = 1) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("utileria_preset_${preset.name.lowercase(Locale.ROOT)}")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onClickStartDate,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("utileria_start_date_btn")
            ) {
                Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text("Desde", style = MaterialTheme.typography.labelSmall)
                    Text(startDisplay, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
            OutlinedButton(
                onClick = onClickEndDate,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("utileria_end_date_btn")
            ) {
                Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    Text("Hasta", style = MaterialTheme.typography.labelSmall)
                    Text(endDisplay, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun UtileriaOperationalComparisonPanel(
    report: UtileriaIntervalReport,
    startDisplay: String,
    endDisplay: String,
    boothsCount: Int
) {
    var showBoothBreakdown by remember { mutableStateOf(false) }
    var showTypeBreakdown by remember { mutableStateOf(false) }

    val isSurplus = report.netOperationalBalance >= 0.0
    val balanceColor = if (isSurplus) RiskGreen else RiskRed
    val balanceLabel = if (isSurplus) "Ganancia Neta Operativa (A Favor)" else "Sobregasto Operativo (Déficit)"

    SystemTitledPanel(
        title = "Comparativa: Ganancia vs Gasto Operativo",
        subtitle = "Comisión ${"%.1f".format(report.operationalPct)}% de todos sus puestos ($boothsCount) • $startDisplay – $endDisplay",
        icon = Icons.Default.AccountBalanceWallet,
        headerColor = if (isSurplus) RiskGreen else RiskRed,
        modifier = Modifier.testTag("utileria_comparison_panel")
    ) {
        // KPI Row 1: Operational Commission Earned vs Utileria Spent
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatMetricCard(
                title = "Comisión Gastos Op.",
                value = fmtCordobas(report.operationalCommissionEarned),
                subtitle = "${"%.1f".format(report.operationalPct)}% de ${fmtCordobas(report.totalGrossSales)}",
                icon = Icons.Default.TrendingUp,
                accentColor = RiskGreen,
                modifier = Modifier
                    .weight(1f)
                    .testTag("utileria_kpi_earned")
            )
            StatMetricCard(
                title = "Gasto + Desc. Fact.",
                value = fmtCordobas(report.totalOperationalCharged),
                subtitle = "Util. ${fmtCordobas(report.totalUtileriaSpent)} • Desc. ${fmtCordobas(report.totalAdminInvoiceDiscounts)}",
                icon = Icons.Default.Build,
                accentColor = RiskAmber,
                modifier = Modifier
                    .weight(1f)
                    .testTag("utileria_kpi_spent")
            )
        }

        // Net Balance Highlight Card
        Surface(
            color = balanceColor.copy(alpha = 0.11f),
            border = BorderStroke(1.4.dp, balanceColor),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("utileria_net_balance_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            imageVector = if (isSurplus) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                            contentDescription = balanceLabel,
                            tint = balanceColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = balanceLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = balanceColor
                        )
                    }
                    Text(
                        text = (if (isSurplus) "+" else "-") + fmtCordobas(abs(report.netOperationalBalance)),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = balanceColor
                    )
                }

                LinearProgressIndicator(
                    progress = { report.consumptionRatio },
                    color = when {
                        report.consumptionPct > 100.0 -> RiskRed
                        report.consumptionPct >= 80.0 -> RiskAmber
                        else -> RiskGreen
                    },
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                )

                Text(
                    text = buildString {
                        append("Consumo del fondo operativo: ${"%.1f".format(report.consumptionPct)}%")
                        if (report.totalAdminInvoiceDiscounts > 0.0) {
                            append(" (incluye -${fmtCordobas(report.totalAdminInvoiceDiscounts)} en ${report.adminInvoiceDiscountsCount} desc. declarados en facturas)")
                        }
                        append(" • Ventas totales en ${boothsCount} puesto(s): ${fmtCordobas(report.totalGrossSales)} (${report.totalTicketsCount} tickets)")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Expandable Per-Booth Comparison
        if (report.boothComparisons.isNotEmpty()) {
            OutlinedButton(
                onClick = { showBoothBreakdown = !showBoothBreakdown },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("utileria_toggle_booth_breakdown_btn")
            ) {
                Icon(
                    imageVector = if (showBoothBreakdown) Icons.Default.ExpandLess else Icons.Default.Storefront,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (showBoothBreakdown) "Ocultar desglose por puesto"
                    else "Ver ganancia vs gasto por puesto (${report.boothComparisons.size})"
                )
            }
            if (showBoothBreakdown) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    report.boothComparisons.forEachIndexed { index, item ->
                        val accent = boothAccentColor(item.booth.id, index)
                        val boothNetColor = if (item.netBalance >= 0.0) RiskGreen else RiskRed
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${item.booth.name} (${item.booth.displayBoothCode})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = (if (item.netBalance >= 0.0) "+" else "-") + fmtCordobas(abs(item.netBalance)),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = boothNetColor
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Venta: ${fmtCordobas(item.grossSales)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Comisión Op.: ${fmtCordobas(item.operationalCommissionEarned)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskGreen,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = buildString {
                                        append("Utilería gastada: ${fmtCordobas(item.utileriaSpent)} (${item.expenseCount} reg.)")
                                        if (item.adminInvoiceDiscounts > 0.0) {
                                            append(" • Desc. Facturas Admin: ${fmtCordobas(item.adminInvoiceDiscounts)} (${item.adminInvoiceDiscountCount})")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (item.totalOperationalOutflow > 0.0) RiskAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // Expandable Per-Type Breakdown
        if (report.breakdownByType.isNotEmpty()) {
            OutlinedButton(
                onClick = { showTypeBreakdown = !showTypeBreakdown },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("utileria_toggle_type_breakdown_btn")
            ) {
                Icon(
                    imageVector = if (showTypeBreakdown) Icons.Default.ExpandLess else Icons.Default.PieChart,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (showTypeBreakdown) "Ocultar resumen por tipo de utilería"
                    else "Ver gasto por tipo de utilería (${report.breakdownByType.size})"
                )
            }
            if (showTypeBreakdown) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    report.breakdownByType.forEach { (type, amount) ->
                        val share = if (report.totalUtileriaSpent > 0.0) (amount / report.totalUtileriaSpent) * 100.0 else 0.0
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = utileriaTypeIcon(type),
                                contentDescription = type.labelEs,
                                tint = ImperialTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = type.labelEs,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${fmtCordobas(amount)} (${"%.0f".format(share)}%)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UtileriaExpenseRowCard(
    expense: AdminUtileriaExpenseEntity,
    timeZone: TimeZone,
    onDeleteClick: () -> Unit
) {
    val itemType = expense.itemTypeEnum
    val displayDate = remember(expense.expenseDateMillis, expense.expenseDateKey) {
        if (expense.expenseDateMillis > 0L) {
            DailyDrawRegistryBuilder.displayDateOf(expense.expenseDateMillis, timeZone)
        } else {
            expense.expenseDateKey
        }
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("utileria_row_${expense.id.take(8)}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ImperialTeal.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = utileriaTypeIcon(itemType),
                    contentDescription = itemType.labelEs,
                    tint = ImperialTeal,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = itemType.labelEs,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = fmtCordobas(expense.amount),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed
                    )
                }
                Text(
                    text = "${expense.boothName}${if (expense.boothCode.isNotBlank()) " (${expense.boothCode})" else ""} • $displayDate",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (expense.description.isNotBlank()) {
                    Text(
                        text = expense.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("utileria_delete_btn_${expense.id.take(8)}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Eliminar registro de utilería",
                    tint = RiskRed
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UtileriaSingleDatePickerDialog(
    title: String,
    initialLocalMillis: Long,
    onDismiss: () -> Unit,
    onConfirmLocalMillis: (Long) -> Unit
) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(initialLocalMillis)
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val utcMs = pickerState.selectedDateMillis
                    if (utcMs != null) {
                        onConfirmLocalMillis(SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs))
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Aceptar")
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
    ) {
        DatePicker(
            state = pickerState,
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 24.dp, top = 16.dp, end = 12.dp)
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddAdminUtileriaExpenseDialog(
    adminBooths: List<BoothEntity>,
    defaultDateMillis: Long,
    timeZone: TimeZone,
    onDismiss: () -> Unit,
    onSave: (
        booth: BoothEntity,
        expenseDateKey: String,
        expenseDateMillis: Long,
        itemType: UtileriaItemType,
        amount: Double,
        description: String
    ) -> Unit
) {
    var selectedDateMillis by remember { mutableLongStateOf(defaultDateMillis) }
    var showDatePicker by remember { mutableStateOf(false) }
    var selectedBoothId by remember(adminBooths) { mutableStateOf(adminBooths.firstOrNull()?.id ?: "") }
    var selectedItemType by remember { mutableStateOf(UtileriaItemType.ROLLOS) }
    var amountText by remember { mutableStateOf("") }
    var descriptionText by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val selectedBooth = remember(adminBooths, selectedBoothId) {
        adminBooths.firstOrNull { it.id == selectedBoothId }
    }
    val dateKey = remember(selectedDateMillis) {
        DailyDrawRegistryBuilder.dayKeyOf(selectedDateMillis, timeZone)
    }
    val dateDisplay = remember(selectedDateMillis) {
        DailyDrawRegistryBuilder.displayDateOf(selectedDateMillis, timeZone)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Build, contentDescription = null, tint = ImperialTeal) },
        title = {
            Text(
                text = "Registrar Gasto de Utilería",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Fecha
                Text(
                    text = "1. Fecha del gasto",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedCard(
                    onClick = { showDatePicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("utileria_dialog_date_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = null, tint = ImperialTeal)
                            Text(
                                text = "$dateDisplay ($dateKey)",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Cambiar",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // 2. Puesto (assigned booths of this admin)
                Text(
                    text = "2. Seleccione el Puesto",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (adminBooths.isEmpty()) {
                    Text(
                        text = "No tiene puestos asignados.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskRed
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        adminBooths.forEach { booth ->
                            val isSelected = booth.id == selectedBoothId
                            Surface(
                                color = if (isSelected) ImperialTeal.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) ImperialTeal else MaterialTheme.colorScheme.outlineVariant
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { selectedBoothId = booth.id }
                                    .testTag("utileria_dialog_booth_${booth.id.take(8)}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { selectedBoothId = booth.id }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = booth.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${booth.displayBoothCode}${if (booth.location.isNotBlank()) " • ${booth.location}" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Tipo de Utilería (all 11 types)
                Text(
                    text = "3. Tipo de Utilería",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    UtileriaItemType.entries.forEach { itemType ->
                        FilterChip(
                            selected = selectedItemType == itemType,
                            onClick = { selectedItemType = itemType },
                            leadingIcon = {
                                Icon(
                                    imageVector = utileriaTypeIcon(itemType),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(itemType.labelEs, maxLines = 1) },
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("utileria_type_${itemType.name.lowercase(Locale.ROOT)}")
                        )
                    }
                }

                // 4. Valor
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() || it == '.' }
                        if (cleaned.count { it == '.' } <= 1) {
                            amountText = cleaned
                            localError = null
                        }
                    },
                    label = { Text("4. Valor (C$)") },
                    placeholder = { Text("Ej. 350") },
                    prefix = { Text("C$ ") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("utileria_amount_input")
                )

                // 5. Descripción
                OutlinedTextField(
                    value = descriptionText,
                    onValueChange = { descriptionText = it },
                    label = { Text("5. Descripción") },
                    placeholder = { Text("Detalle de compra, factura, proveedor o notas...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("utileria_description_input")
                )

                if (localError != null) {
                    Text(
                        text = localError!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val booth = selectedBooth
                    val parsedAmount = amountText.trim().toDoubleOrNull()
                    when {
                        booth == null -> localError = "Debe seleccionar un puesto asignado."
                        parsedAmount == null || parsedAmount <= 0.0 -> localError = "Ingrese un valor válido mayor a C$ 0."
                        else -> {
                            onSave(
                                booth,
                                dateKey,
                                selectedDateMillis,
                                selectedItemType,
                                parsedAmount,
                                descriptionText.trim()
                            )
                        }
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("utileria_confirm_save_btn")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Guardar")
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

    if (showDatePicker) {
        UtileriaSingleDatePickerDialog(
            title = "Fecha del gasto de utilería",
            initialLocalMillis = selectedDateMillis,
            onDismiss = { showDatePicker = false },
            onConfirmLocalMillis = { picked ->
                selectedDateMillis = picked
                showDatePicker = false
            }
        )
    }
}
