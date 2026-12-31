package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.*
import com.example.ui.components.SectionHeader
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun LazyListScope.sellerFinanzasItems(
    uiState: MainUiState,
    user: UserEntity,
    myBooth: BoothEntity?,
    permittedDraws: List<DrawEntity>,
    assignedAdminName: String,
    serverNowMillis: Long,
    timeZone: TimeZone
) {
    item {
        SellerFinanzasContent(
            uiState = uiState,
            user = user,
            myBooth = myBooth,
            permittedDraws = permittedDraws,
            assignedAdminName = assignedAdminName,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }
}

private fun formatCommissionPct(pct: Double): String {
    return if (pct % 1.0 == 0.0) {
        "${pct.toInt()}%"
    } else {
        "${"%.2f".format(Locale.US, pct)}%"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SellerFinanzasContent(
    uiState: MainUiState,
    user: UserEntity,
    myBooth: BoothEntity?,
    permittedDraws: List<DrawEntity>,
    assignedAdminName: String,
    serverNowMillis: Long,
    timeZone: TimeZone
) {
    // Hard UI-level guard: Finanzas is available to UserRole.SELLER (commission or fixed salary)
    if (!SellerFinanzasEngine.isFinanzasAvailableForUser(user)) {
        return
    }
    val isFixedSalary = user.compEnum == CompensationType.FIXED

    var selectedDatePreset by remember { mutableStateOf(SellerDrawDatePreset.ALL) }
    var customStartMillis by remember {
        mutableStateOf(
            SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis - 7L * 86_400_000L, timeZone)
        )
    }
    var customEndMillis by remember {
        mutableStateOf(SellerFinishedDrawsEngine.endOfDayMillis(serverNowMillis, timeZone))
    }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var selectedDrawIdFilter by remember { mutableStateOf("") }
    var selectedCollectionScope by remember { mutableStateOf(SellerFinanzasCollectionScope.ALL) }

    val dateFormatter = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    val orderedBoothDraws = remember(myBooth, uiState.scopedDraws) {
        SellerFinanzasEngine.resolveOrderedBoothDraws(myBooth, uiState.scopedDraws)
    }

    val allSellerRows = remember(
        user,
        myBooth?.id,
        uiState.activeTenantId,
        uiState.scopedFinishedDrawRecords,
        uiState.scopedDraws,
        uiState.tickets,
        uiState.dailyDrawRegistry,
        serverNowMillis / 30_000L,
        timeZone.id
    ) {
        SellerFinanzasEngine.buildSellerSalesRows(
            seller = user,
            tenantId = uiState.activeTenantId,
            persistedFinishedRecords = uiState.scopedFinishedDrawRecords,
            draws = uiState.scopedDraws,
            tickets = uiState.tickets,
            dailyRegistry = uiState.dailyDrawRegistry,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone,
            booth = myBooth
        )
    }

    val drawFilterOptions = remember(permittedDraws, uiState.scopedDraws, allSellerRows) {
        val soldDrawIds = allSellerRows.map { it.drawId }.toSet()
        val combined = (permittedDraws + uiState.scopedDraws.filter { it.id in soldDrawIds })
            .distinctBy { it.id }
        RestrictedNumberValidator.sortDrawsByCutoffAscending(combined)
    }

    val (effectiveStartMillis, effectiveEndMillis) = remember(
        selectedDatePreset,
        customStartMillis,
        customEndMillis,
        serverNowMillis / 60_000L,
        timeZone.id
    ) {
        when (selectedDatePreset) {
            SellerDrawDatePreset.ALL -> null to null
            SellerDrawDatePreset.CUSTOM -> {
                val low = minOf(customStartMillis, customEndMillis)
                val high = maxOf(customStartMillis, customEndMillis)
                low to high
            }
            else -> {
                val days = selectedDatePreset.daysBack ?: 0
                val start = SellerFinishedDrawsEngine.startOfDayMillis(
                    serverNowMillis - days.toLong() * 86_400_000L,
                    timeZone
                )
                val end = SellerFinishedDrawsEngine.endOfDayMillis(serverNowMillis, timeZone)
                start to end
            }
        }
    }

    val dateAndDrawFilteredRows = remember(allSellerRows, effectiveStartMillis, effectiveEndMillis, selectedDrawIdFilter, timeZone.id) {
        SellerFinanzasEngine.filterSellerSalesRows(
            rows = allSellerRows,
            startDateMillis = effectiveStartMillis,
            endDateMillis = effectiveEndMillis,
            drawIdFilter = selectedDrawIdFilter,
            collectionScope = SellerFinanzasCollectionScope.ALL,
            timeZone = timeZone
        )
    }
    val collectedCountInScope = remember(dateAndDrawFilteredRows) {
        dateAndDrawFilteredRows.count { it.isCollected }
    }

    val filteredRows = remember(dateAndDrawFilteredRows, selectedCollectionScope) {
        when (selectedCollectionScope) {
            SellerFinanzasCollectionScope.ALL -> dateAndDrawFilteredRows
            SellerFinanzasCollectionScope.COLLECTED_ONLY -> dateAndDrawFilteredRows.filter { it.isCollected }
        }
    }

    val rotatorExcludedSummary = remember(
        user,
        myBooth?.id,
        uiState.tickets,
        uiState.draws,
        uiState.users,
        uiState.rotatorBoothAssignments,
        uiState.sellerNonWorkedShifts,
        effectiveStartMillis,
        effectiveEndMillis,
        selectedDrawIdFilter,
        timeZone.id
    ) {
        SellerFinanzasEngine.buildBoothRotatorExcludedSummary(
            seller = user,
            booth = myBooth,
            tickets = uiState.tickets,
            draws = uiState.draws,
            users = uiState.users,
            assignments = uiState.rotatorBoothAssignments,
            startDateMillis = effectiveStartMillis,
            endDateMillis = effectiveEndMillis,
            drawIdFilter = selectedDrawIdFilter,
            timeZone = timeZone,
            nonWorkedShifts = uiState.sellerNonWorkedShifts
        )
    }

    val summary = remember(
        user,
        filteredRows,
        effectiveStartMillis,
        effectiveEndMillis,
        uiState.substituteShifts,
        uiState.internalLoans,
        uiState.payrollReceipts,
        rotatorExcludedSummary,
        uiState.sellerNonWorkedShifts,
        orderedBoothDraws,
        selectedDrawIdFilter,
        timeZone.id
    ) {
        SellerFinanzasEngine.computeCommissionSummary(
            seller = user,
            filteredRows = filteredRows,
            startDateMillis = effectiveStartMillis,
            endDateMillis = effectiveEndMillis,
            substituteShifts = uiState.substituteShifts,
            internalLoans = uiState.internalLoans,
            payrollReceipts = uiState.payrollReceipts,
            timeZone = timeZone,
            rotatorSummary = rotatorExcludedSummary,
            nonWorkedShifts = uiState.sellerNonWorkedShifts,
            orderedBoothDraws = orderedBoothDraws,
            drawIdFilter = selectedDrawIdFilter
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_finanzas_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = if (isFixedSalary) "Finanzas y Pago Fijo" else "Finanzas y Comisiones",
            subtitle = if (myBooth != null) {
                if (isFixedSalary) {
                    "${user.fullName} • ${myBooth.name} (${myBooth.displayBoothCode}) • Pago por turnos vendidos"
                } else {
                    "${user.fullName} • ${myBooth.name} (${myBooth.displayBoothCode}) • Solo sorteos vendidos por tu usuario"
                }
            } else {
                if (isFixedSalary) {
                    "${user.fullName} • Pago fijo por turnos vendidos"
                } else {
                    "${user.fullName} • Solo sorteos vendidos por tu usuario"
                }
            }
        )

        // 1. Financial Summary Panel (Commission or Fixed-Salary by Shifts Sold)
        SellerFinanzasSummaryPanel(
            user = user,
            summary = summary,
            assignedAdminName = assignedAdminName,
            datePresetLabel = if (selectedDatePreset == SellerDrawDatePreset.CUSTOM) {
                "${dateFormatter.format(Date(minOf(customStartMillis, customEndMillis)))} – ${dateFormatter.format(Date(maxOf(customStartMillis, customEndMillis)))}"
            } else {
                selectedDatePreset.labelEs
            },
            collectionScopeLabel = selectedCollectionScope.labelEs
        )

        // 1b. Transparent Breakdown of Rotator Shifts & Discounts/Exclusions
        SellerFinanzasRotatorExcludedCard(
            rotatorSummary = rotatorExcludedSummary,
            isFixedSalary = isFixedSalary,
            totalDiscountCount = summary.fixedRotatorShiftsDiscountCount,
            totalDiscountAmount = summary.fixedRotatorShiftsDiscountTotal
        )

        // 1c. Seller Loan Account Statement & Weekly/Biweekly Payroll Deductions
        SellerLoanStatementPanel(
            user = user,
            uiState = uiState,
            timeZone = timeZone
        )

        // 2. Search Filter Card: Commission Scope (Sorteos Cobrados / Todos) + Date Interval + Shifts
        SystemTitledPanel(
            title = "Filtro de Búsqueda (Estado, Fecha y Turno)",
            icon = Icons.Default.Tune,
            headerColor = MaterialTheme.colorScheme.primary,
            bodySpacing = 10.dp,
            headerTrailing = if (
                selectedDatePreset != SellerDrawDatePreset.ALL ||
                selectedDrawIdFilter.isNotBlank() ||
                selectedCollectionScope != SellerFinanzasCollectionScope.ALL
            ) {
                { onHdr ->
                    TextButton(
                        onClick = {
                            selectedDatePreset = SellerDrawDatePreset.ALL
                            selectedDrawIdFilter = ""
                            selectedCollectionScope = SellerFinanzasCollectionScope.ALL
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("seller_finanzas_clear_filters_btn")
                    ) {
                        Text("Limpiar", color = onHdr, fontWeight = FontWeight.Bold)
                    }
                }
            } else null
        ) {
                // Scope Filter: Todos vs Sorteos Cobrados
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (isFixedSalary) "Resumen de Pago por:" else "Resumen de Comisión por:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCollectionScope == SellerFinanzasCollectionScope.ALL,
                            onClick = { selectedCollectionScope = SellerFinanzasCollectionScope.ALL },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.AllInclusive,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "Todos (${dateAndDrawFilteredRows.size})",
                                    fontWeight = if (selectedCollectionScope == SellerFinanzasCollectionScope.ALL) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("seller_finanzas_scope_all")
                        )
                        FilterChip(
                            selected = selectedCollectionScope == SellerFinanzasCollectionScope.COLLECTED_ONLY,
                            onClick = { selectedCollectionScope = SellerFinanzasCollectionScope.COLLECTED_ONLY },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = "Sorteos Cobrados ($collectedCountInScope)",
                                    fontWeight = if (selectedCollectionScope == SellerFinanzasCollectionScope.COLLECTED_ONLY) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("seller_finanzas_scope_collected")
                        )
                    }
                }

                // Date Interval Presets + Custom Pickers
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Intervalo de Fecha:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SellerDrawDatePreset.entries) { preset ->
                            FilterChip(
                                selected = selectedDatePreset == preset,
                                onClick = { selectedDatePreset = preset },
                                leadingIcon = if (preset == SellerDrawDatePreset.CUSTOM) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                label = { Text(preset.labelEs) },
                                modifier = Modifier.testTag("seller_finanzas_date_${preset.name.lowercase()}")
                            )
                        }
                    }

                    if (selectedDatePreset == SellerDrawDatePreset.CUSTOM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showStartDatePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_finanzas_date_from_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = "Fecha inicial",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Desde: ${dateFormatter.format(Date(customStartMillis))}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { showEndDatePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("seller_finanzas_date_to_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Event,
                                    contentDescription = "Fecha final",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Hasta: ${dateFormatter.format(Date(customEndMillis))}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Shift / Draw Filter (Turnos)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Turnos / Sorteos:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedDrawIdFilter.isBlank(),
                                onClick = { selectedDrawIdFilter = "" },
                                label = { Text("Todos los turnos") },
                                modifier = Modifier.testTag("seller_finanzas_draw_all")
                            )
                        }
                        items(drawFilterOptions, key = { it.id }) { draw ->
                            val isSelected = selectedDrawIdFilter == draw.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedDrawIdFilter = if (isSelected) "" else draw.id },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(draw.colorHex))
                                    )
                                },
                                label = { Text("${draw.name} (${draw.cutoffTime})") },
                                modifier = Modifier.testTag("seller_finanzas_draw_${draw.id}")
                            )
                        }
                    }
                }
            }

        // 3. Results List with exact columns: Fecha | Sorteo | Venta | Num | Premio
        if (filteredRows.isEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_finanzas_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.RequestQuote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Sin ventas registradas en este periodo",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isFixedSalary) {
                            "Ajusta el intervalo de fecha o selecciona otro turno para revisar tus turnos vendidos y su pago equivalente."
                        } else {
                            "Ajusta el intervalo de fecha o selecciona otro turno para revisar el detalle de ventas y el cálculo de tu comisión."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            val tableHeaderColor = MaterialTheme.colorScheme.primary
            val tableOnHeader = panelHeaderContentColor(tableHeaderColor)
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.8.dp, tableHeaderColor),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_finanzas_results_list")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header Row: Fecha | Sorteo | Venta | Num | Premio
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tableHeaderColor)
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Fecha",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            modifier = Modifier.weight(1.15f)
                        )
                        Text(
                            text = "Sorteo",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            modifier = Modifier.weight(1.75f)
                        )
                        Text(
                            text = "Venta",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.3f)
                        )
                        Text(
                            text = "Num",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.8f)
                        )
                        Text(
                            text = if (isFixedSalary) "Equiv." else "Premio",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = tableOnHeader,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.3f)
                        )
                    }

                    filteredRows.forEachIndexed { idx, row ->
                        SellerFinanzasDrawListRow(
                            row = row,
                            isAlternate = idx % 2 == 1,
                            isFixedSalary = isFixedSalary
                        )
                        if (idx < filteredRows.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        }
                    }
                }
            }
        }
    }

    if (showStartDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(customStartMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMs ->
                            customStartMillis = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                            selectedDatePreset = SellerDrawDatePreset.CUSTOM
                        }
                        showStartDatePicker = false
                    }
                ) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showEndDatePicker) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(customEndMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { utcMs ->
                            val localStart = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                            customEndMillis = SellerFinishedDrawsEngine.endOfDayMillis(localStart, timeZone)
                            selectedDatePreset = SellerDrawDatePreset.CUSTOM
                        }
                        showEndDatePicker = false
                    }
                ) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
private fun SellerFinanzasSummaryPanel(
    user: UserEntity,
    summary: SellerFinanzasSummary,
    assignedAdminName: String,
    datePresetLabel: String,
    collectionScopeLabel: String
) {
    val isFixed = summary.isFixedSalary
    val pctLabel = formatCommissionPct(summary.commissionPct)
    val fixedModeLabel = if (user.isBiweeklyFixedSalary) "Fijo Quincenal" else "Pago Fijo"
    var showPayrollGuideDetails by remember { mutableStateOf(true) }

    val headerColor = MaterialTheme.colorScheme.primary
    val onHeader = panelHeaderContentColor(headerColor)
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.8.dp, headerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_finanzas_summary_panel")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Payments,
                        contentDescription = null,
                        tint = onHeader,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isFixed) "Resumen de Pago Fijo" else "Resumen de Comisión",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onHeader,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    color = BurnishedGoldContainer,
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, BurnishedGold)
                ) {
                    Text(
                        text = "${if (isFixed) fixedModeLabel else pctLabel} • $collectionScopeLabel • $datePresetLabel",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = DeepInkText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {

            // 2 Metrics Row: Cantidad de Sorteos/Turnos | Suma de Ventas (NO Suma de Premios!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FinanzasMiniMetricBox(
                    label = if (isFixed) "Turnos Vendidos" else "Sorteos",
                    value = "${summary.totalDraws}",
                    sublabel = if (isFixed) {
                        "Tarifa ${formatMoney(summary.fixedAverageShiftRate)}/turno"
                    } else {
                        "${summary.totalPlays} jugadas"
                    },
                    valueColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(0.95f)
                        .testTag("seller_finanzas_total_draws")
                )
                FinanzasMiniMetricBox(
                    label = "Suma Ventas",
                    value = formatMoney(summary.totalSales),
                    sublabel = if (isFixed) "${summary.totalPlays} jugadas" else "Base comisionable",
                    valueColor = ImperialTeal,
                    modifier = Modifier
                        .weight(1.25f)
                        .testTag("seller_finanzas_total_sales")
                )
            }

            // Hero Earnings Banner (Fixed Shift Equivalent OR Commission Earned)
            Surface(
                color = RiskGreenContainer,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.6.dp, RiskGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_finanzas_commission_earned_box")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MonetizationOn,
                                contentDescription = null,
                                tint = RiskGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isFixed) {
                                    "Pago por Turnos Vendidos"
                                } else {
                                    "Ganancia por Comisión ($pctLabel)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                        }
                        Text(
                            text = if (isFixed) {
                                "${summary.totalDraws} turno${if (summary.totalDraws == 1) "" else "s"} vendido${if (summary.totalDraws == 1) "" else "s"} • Equivalente ${formatMoney(summary.fixedAverageShiftRate)}/turno"
                            } else {
                                "${formatMoney(summary.totalSales)} × $pctLabel sobre ventas de tu usuario"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepInkText.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatMoney(if (isFixed) summary.fixedShiftGrossEarned else summary.grossCommissionEarned),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp
                        ),
                        color = RiskGreen,
                        maxLines = 1,
                        modifier = Modifier.testTag("seller_finanzas_commission_earned_value")
                    )
                }
            }

            // Detailed Payroll Breakdown
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(10.dp),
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
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = ImperialTeal,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isFixed) {
                                    "Detalle de Pago Fijo y Deducciones"
                                } else {
                                    "Detalle para Generar tu Pago por Comisión"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(
                            onClick = { showPayrollGuideDetails = !showPayrollGuideDetails },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (showPayrollGuideDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = "Mostrar u ocultar detalle de pago",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (showPayrollGuideDetails) {
                        if (isFixed) {
                            if (summary.fixedRotatorShiftsDiscountCount > 0) {
                                FinanzasDetailLine(
                                    label = "Equivalente total del puesto (${summary.totalDraws + summary.fixedRotatorShiftsDiscountCount} turnos):",
                                    value = formatMoney(summary.fixedBoothTotalEquivalent),
                                    valueColor = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            FinanzasDetailLine(
                                label = if (summary.fixedRotatorShiftsDiscountCount > 0) {
                                    "Descuento turnos vendidos por rotador (${summary.fixedRotatorShiftsDiscountCount}):"
                                } else {
                                    "Descuento turnos vendidos por rotador:"
                                },
                                value = if (summary.fixedRotatorShiftsDiscountTotal > 0.0) {
                                    "-${formatMoney(summary.fixedRotatorShiftsDiscountTotal)}"
                                } else {
                                    formatMoney(0.0)
                                },
                                valueColor = if (summary.fixedRotatorShiftsDiscountTotal > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("seller_finanzas_fixed_rotator_discount")
                            )
                            FinanzasDetailLine(
                                label = "Pago equivalente por tus turnos vendidos (${summary.totalDraws}):",
                                value = formatMoney(summary.fixedShiftGrossEarned),
                                valueColor = RiskGreen
                            )
                            FinanzasDetailLine(
                                label = if (summary.activeLoanCount > 0) {
                                    "Deducción de préstamos (${summary.activeLoanCount} • saldo ${formatMoney(summary.activeLoanRemainingBalance)}):"
                                } else {
                                    "Deducción de préstamos (sin registro):"
                                },
                                value = if (summary.activeLoanInstallmentDeduction > 0.0) {
                                    "-${formatMoney(summary.activeLoanInstallmentDeduction)}"
                                } else {
                                    formatMoney(0.0)
                                },
                                valueColor = if (summary.activeLoanInstallmentDeduction > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("seller_finanzas_fixed_loan_deduction")
                            )
                        } else {
                            FinanzasDetailLine(
                                label = "Comisión bruta calculada ($pctLabel):",
                                value = formatMoney(summary.grossCommissionEarned),
                                valueColor = RiskGreen
                            )
                            FinanzasDetailLine(
                                label = if (summary.rotatorShiftDeductionsCount > 0) {
                                    "Deducción turnos cubiertos por rotador (${summary.rotatorShiftDeductionsCount}):"
                                } else {
                                    "Deducción por turnos de rotador:"
                                },
                                value = if (summary.rotatorShiftDeductions > 0.0) {
                                    "-${formatMoney(summary.rotatorShiftDeductions)}"
                                } else {
                                    formatMoney(0.0)
                                },
                                valueColor = if (summary.rotatorShiftDeductions > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FinanzasDetailLine(
                                label = if (summary.activeLoanCount > 0) {
                                    "Cuota préstamo activo (saldo ${formatMoney(summary.activeLoanRemainingBalance)}):"
                                } else {
                                    "Cuota de préstamos internos:"
                                },
                                value = if (summary.activeLoanInstallmentDeduction > 0.0) {
                                    "-${formatMoney(summary.activeLoanInstallmentDeduction)}"
                                } else {
                                    formatMoney(0.0)
                                },
                                valueColor = if (summary.activeLoanInstallmentDeduction > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        summary.latestPayrollReceipt?.let { receipt ->
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Última Planilla: ${receipt.periodLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = receipt.statusEnum.labelEs,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (receipt.statusEnum == PayrollStatus.LIQUIDADO) RiskGreen else ImperialTeal
                                        )
                                    }
                                    Text(
                                        text = formatMoney(receipt.netPayable),
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Highlighted Card 1: Estimado neto a recibir
            Surface(
                color = ImperialTeal.copy(alpha = 0.13f),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(2.dp, ImperialTeal),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = ImperialTeal,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Estimado neto a recibir",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = ImperialTeal
                            )
                        }
                        Text(
                            text = if (isFixed) {
                                if (summary.activeLoanInstallmentDeduction > 0.0) {
                                    "Pago por turnos vendidos menos deducción de préstamos"
                                } else {
                                    "Total equivalente por tus turnos vendidos"
                                }
                            } else {
                                "Total neto proyectado tras deducciones"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatMoney(
                            if (isFixed) summary.fixedEstimatedNetPayable else summary.estimatedNetCommissionPayable
                        ),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 22.sp
                        ),
                        color = ImperialTeal,
                        maxLines = 1,
                        modifier = Modifier.testTag("seller_finanzas_net_payable")
                    )
                }
            }

            // Highlighted Card 2: Promedio de venta por sorteo
            Surface(
                color = BurnishedGoldContainer,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.8.dp, BurnishedGold),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("seller_finanzas_avg_sale_per_draw")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.TrendingUp,
                                contentDescription = null,
                                tint = DeepInkText,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Promedio de venta por sorteo",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText
                            )
                        }
                        Text(
                            text = if (summary.totalDraws > 0) {
                                "Rendimiento medio en ${summary.totalDraws} sorteo(s)"
                            } else {
                                "Sin sorteos registrados en el período"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepInkText.copy(alpha = 0.8f)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatMoney(summary.averageSalePerDraw),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 20.sp
                        ),
                        color = DeepInkText,
                        maxLines = 1
                    )
                }
            }
            }
        }
    }
}

@Composable
private fun FinanzasMiniMetricBox(
    label: String,
    value: String,
    sublabel: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun FinanzasDetailLine(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = valueColor
        )
    }
}

@Composable
private fun SellerFinanzasDrawListRow(
    row: SellerFinanzasDrawRow,
    isAlternate: Boolean,
    isFixedSalary: Boolean = false
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (isAlternate) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                else MaterialTheme.colorScheme.surface
            )
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .testTag("seller_finanzas_row_${row.rowKey}"),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        // Exact order: Fecha | Sorteo | Venta | Num | Premio
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Fecha
            Text(
                text = row.shortDisplayDate,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.weight(1.15f)
            )
            // Sorteo
            Row(
                modifier = Modifier.weight(1.75f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(row.drawColorHex))
                )
                Column {
                    Text(
                        text = row.drawName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    when {
                        row.isActiveShift -> {
                            Text(
                                text = "En curso",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = InfoBlue,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        row.isCollected -> {
                            Text(
                                text = "Cobrado",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = RiskGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        else -> {
                            Text(
                                text = "Pend. cobro",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = RiskAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
            // Venta
            Text(
                text = formatMoney(row.totalSales),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.3f)
            )
            // Num
            Box(
                modifier = Modifier.weight(0.8f),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = if (row.winningNumber != null) Color(row.drawColorHex) else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = row.winningNumber ?: "--",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = if (row.winningNumber != null) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }
            // Premio (commission seller) OR Pago Equivalente del Turno (fixed-salary seller)
            Text(
                text = formatMoney(if (isFixedSalary) row.fixedShiftEquivalent else row.rowPrize),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = if (isFixedSalary) FontWeight.ExtraBold else FontWeight.SemiBold,
                    fontSize = 11.sp
                ),
                color = if (isFixedSalary) {
                    RiskGreen
                } else {
                    if (row.rowPrize > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.End,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1.3f)
            )
        }
    }
}

/**
 * Informative card in Seller Finanzas displaying sales, draw count, dates, and (for fixed-salary sellers)
 * exact per-shift wage discounts executed by Rotators in the titular Seller's booth.
 */
@Composable
private fun SellerFinanzasRotatorExcludedCard(
    rotatorSummary: BoothRotatorFinanzasSummary,
    isFixedSalary: Boolean = false,
    totalDiscountCount: Int = 0,
    totalDiscountAmount: Double = 0.0
) {
    var expanded by remember { mutableStateOf(false) }
    val hasAnyRotatorActivity = rotatorSummary.hasRotatorActivity || (isFixedSalary && totalDiscountCount > 0)
    val effectiveDiscountCount = if (isFixedSalary) {
        maxOf(totalDiscountCount, rotatorSummary.totalRotatorDrawsCount)
    } else {
        rotatorSummary.totalRotatorDrawsCount
    }
    val effectiveDiscountAmount = if (isFixedSalary) {
        maxOf(totalDiscountAmount, rotatorSummary.totalRotatorShiftDiscount)
    } else {
        0.0
    }

    SystemTitledPanel(
        title = if (isFixedSalary) {
            "Descuento por Turnos del Rotador"
        } else {
            "Ventas del Rotador (Omitidas de tu Comisión)"
        },
        icon = Icons.Default.SwapHoriz,
        headerColor = if (isFixedSalary && hasAnyRotatorActivity) RiskRed else Color(0xFF5C6BC0),
        bodySpacing = 10.dp,
        modifier = Modifier.testTag("seller_finanzas_rotator_summary_card")
    ) {
        if (!hasAnyRotatorActivity) {
            Text(
                text = if (isFixedSalary) {
                    "En el período seleccionado no se registran turnos vendidos por rotadores en tu puesto. No hay descuentos por cobertura."
                } else {
                    "En el período seleccionado no se registran ventas realizadas por usuarios rotadores en tu puesto. El 100% de los sorteos corresponden a tu usuario."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = if (isFixedSalary) {
                    "Los turnos vendidos por el Rotador en tu puesto se descuentan de tu pago fijo según la tarifa equivalente de cada turno."
                } else {
                    "Los sorteos y ventas realizados por el usuario Rotador en tu puesto se omiten automáticamente del cálculo de tu comisión por porcentaje."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isFixedSalary) RiskRedContainer.copy(alpha = 0.45f) else Color(0xFF5C6BC0).copy(alpha = 0.10f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isFixedSalary) "Total Descuento Rotador" else "Total Venta Rotador",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (isFixedSalary) {
                                "-${formatMoney(effectiveDiscountAmount)}"
                            } else {
                                formatMoney(rotatorSummary.totalRotatorSales)
                            },
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (isFixedSalary) RiskRed else Color(0xFF3949AB),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isFixedSalary) {
                                if (rotatorSummary.totalRotatorSales > 0.0) {
                                    "Venta rotador: ${formatMoney(rotatorSummary.totalRotatorSales)}"
                                } else {
                                    "Turnos descontados"
                                }
                            } else {
                                "${rotatorSummary.totalRotatorTicketsCount} boleto(s) omitido(s)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ImperialTeal.copy(alpha = 0.10f),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isFixedSalary) "Turnos del Rotador" else "Sorteos del Rotador",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (isFixedSalary) {
                                "$effectiveDiscountCount turno${if (effectiveDiscountCount == 1) "" else "s"}"
                            } else {
                                "${rotatorSummary.totalRotatorDrawsCount} sorteo(s)"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = ImperialTeal
                        )
                        Text(
                            text = if (rotatorSummary.distinctDatesDisplay.isNotEmpty()) {
                                "${rotatorSummary.distinctDatesDisplay.size} fecha(s)"
                            } else {
                                "Registrado en período"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (rotatorSummary.distinctDatesDisplay.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Fechas vendidas por el rotador:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        rotatorSummary.distinctDatesDisplay.forEach { dateDisp ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isFixedSalary) RiskRedContainer.copy(alpha = 0.5f) else Color(0xFF5C6BC0).copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = dateDisp,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isFixedSalary) RiskRed else Color(0xFF3949AB),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (rotatorSummary.entries.isNotEmpty()) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("seller_finanzas_rotator_expand_btn")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (expanded) {
                            "Ocultar detalle por turno"
                        } else if (isFixedSalary) {
                            "Ver detalle de turnos descontados (${rotatorSummary.entries.size})"
                        } else {
                            "Ver detalle de sorteos omitidos (${rotatorSummary.entries.size})"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }

                if (expanded) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        rotatorSummary.entries.forEachIndexed { idx, entry ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${entry.displayDate} • ${entry.drawName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isFixedSalary) {
                                            "Rotador: ${entry.rotatorName} • Venta ${formatMoney(entry.totalSales)}"
                                        } else {
                                            "Rotador: ${entry.rotatorName} • ${entry.ticketCount} boleto(s)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (isFixedSalary) {
                                        "-${formatMoney(entry.shiftWageEquivalent)}"
                                    } else {
                                        formatMoney(entry.totalSales)
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = if (isFixedSalary) RiskRed else Color(0xFF3949AB)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

