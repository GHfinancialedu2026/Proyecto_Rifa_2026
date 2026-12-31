package com.example.ui.screens

import android.content.Context
import android.os.BatteryManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.PaperRollConsumptionEngine
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.SellerWinnersSearchEngine
import com.example.data.repository.TicketNumberIdCodec
import com.example.security.SecurityConstants
import com.example.ui.components.MatrixLegendItem
import com.example.ui.components.NumberMatrixAggregator
import com.example.ui.components.NumberMatrixDateSearchBar
import com.example.ui.components.NumberMatrixGrid00To99
import com.example.ui.components.NumberMatrixKpiRow
import com.example.ui.components.NumberMatrixModeAndLegendRow
import com.example.ui.components.NumberMatrixSoldList
import com.example.ui.components.SectionHeader
import com.example.ui.components.SwipeToConfirmBar
import com.example.ui.components.SystemNotificationKind
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.components.notificationBodyTintColor
import com.example.ui.components.notificationHeaderColor
import com.example.ui.components.rememberMatrixAdaptivePalette
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun LazyListScope.financialConsolidationItems(uiState: MainUiState) {
    val validTickets = uiState.scopedTickets.filter { !it.isVoided }
    val drawMap = uiState.scopedDraws.associateBy { it.id }
    val grossSales = validTickets.sumOf { it.amount }
    val payouts = validTickets.sumOf { t ->
        val d = drawMap[t.drawId]
        if (d?.winningNumber != null && d.winningNumber == t.number) t.amount * d.payoutMultiplier else 0.0
    }
    val payrollAndBenefits = uiState.scopedPayrollReceipts.sumOf {
        it.netPayable + it.vacationAccrual + it.aguinaldoAccrual + it.severanceAccrual
    }
    val paperInternalCostSummary = PaperRollConsumptionEngine.computeCorporateInternalPaperCostSummary(
        users = uiState.scopedUsers,
        booths = uiState.scopedBooths,
        boothConfigs = uiState.scopedBoothPaperRollConfigs,
        assignments = uiState.scopedAdminPaperRollAssignments,
        distributions = uiState.scopedAdminPaperRollDistributions
    )
    val internalPaperConsumedCost = paperInternalCostSummary.totalConsumedPaperCost
    val boothOpExpenses = uiState.scopedHandovers.sumOf { it.boothDeductions + it.substituteExpenses } +
        uiState.scopedCashierExpenses.filter { it.category == "SUPPLY" }.sumOf { it.amount }
    val utilitiesExpenses = uiState.scopedCashierExpenses.filter { it.category == "UTILITY" }.sumOf { it.amount }
    val netProfit = grossSales - payouts - payrollAndBenefits - boothOpExpenses - internalPaperConsumedCost - utilitiesExpenses

    fun pct(v: Double): String = if (grossSales <= 0.01) "0.0%" else "${"%.1f".format((v / grossSales) * 100.0)}%"

    item {
        SectionHeader(
            title = "Consolidación Financiera y Análisis Porcentual",
            subtitle = "Ventas Brutas Macro = 100% base • Desglose exacto de costos y utilidad neta"
        )
    }

    item {
        SystemTitledPanel(
            title = "BASE MACRO VENTAS BRUTAS",
            icon = Icons.Default.Assessment,
            headerColor = MaterialTheme.colorScheme.primary,
            bodyPadding = PaddingValues(16.dp),
            bodySpacing = 10.dp,
            headerTrailing = { onHdr ->
                Text(
                    "${formatMoney(grossSales)} (100.0%)",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = onHdr
                )
            }
        ) {
            ConsolidationPctRow("Premios Declarados", payouts, pct(payouts), RiskAmber)
            ConsolidationPctRow("Nómina y Prestaciones", payrollAndBenefits, pct(payrollAndBenefits), InfoBlue)
            ConsolidationPctRow("Gastos Operativos e Insumos", boothOpExpenses, pct(boothOpExpenses), BurnishedGold)
            ConsolidationPctRow(
                "Consumo Rollos Térmicos (Gasto Op. Interno)",
                internalPaperConsumedCost,
                pct(internalPaperConsumedCost),
                ImperialTeal
            )
            if (paperInternalCostSummary.totalAssignedRolls > 0 || paperInternalCostSummary.totalConsumedRolls > 0.0) {
                Text(
                    text = "Rollos internos: ${"%.2f".format(paperInternalCostSummary.totalConsumedRolls)} consumidos • Costo prom.: ${formatMoney(paperInternalCostSummary.averageUnitCostPerRoll)}/rollo • Stock en Admins: ${paperInternalCostSummary.totalInAdminStockRolls} (${formatMoney(paperInternalCostSummary.totalInAdminStockCost)})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ConsolidationPctRow("Servicios Básicos (Luz/Internet/Agua)", utilitiesExpenses, pct(utilitiesExpenses), RestrictedPurple)
            HorizontalDivider()
            ConsolidationPctRow(
                "UTILIDAD / INGRESO NETO",
                netProfit,
                pct(netProfit),
                if (netProfit >= 0) RiskGreen else RiskRed,
                isBold = true
            )
        }
    }
}

@Composable
private fun ConsolidationPctRow(
    label: String,
    amount: Double,
    pctLabel: String,
    color: Color,
    isBold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (isBold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = formatMoney(amount),
            style = (if (isBold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall).copy(fontFamily = JetBrainsMonoFontFamily),
            color = color
        )
        Spacer(Modifier.width(10.dp))
        Surface(color = color.copy(alpha = 0.15f), shape = RoundedCornerShape(6.dp)) {
            Text(
                text = pctLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = color,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
            )
        }
    }
}

fun LazyListScope.macroSalesByNumberGridItems(uiState: MainUiState) {
    item {
        MacroSalesNumberMatrixSection(uiState = uiState)
    }
}

@Composable
private fun MacroSalesNumberMatrixSection(uiState: MainUiState) {
    val palette = rememberMatrixAdaptivePalette()
    val isExecutive = uiState.currentUser?.roleEnum?.isExecutive == true
    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val serverNowMillis = uiState.serverClock.currentServerMillis()
    val todayStartMillis = remember(serverNowMillis / 60_000L, effectiveTimeZone.id) {
        DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis, effectiveTimeZone)
    }

    val draws = remember(uiState.scopedDraws) {
        RestrictedNumberValidator.sortDrawsByCutoffAscending(uiState.scopedDraws)
    }
    val boothMap = remember(uiState.scopedBooths) { uiState.scopedBooths.associateBy { it.id } }
    val boothNamesById = remember(uiState.scopedBooths) { uiState.scopedBooths.associate { it.id to it.name } }
    val scopedBoothIds = remember(uiState.scopedBooths) { uiState.scopedBooths.map { it.id }.toSet() }

    val validTickets = remember(uiState.scopedTickets, scopedBoothIds, isExecutive) {
        uiState.scopedTickets.filter {
            !it.isVoided && (isExecutive || scopedBoothIds.isEmpty() || it.boothId in scopedBoothIds)
        }
    }

    // System-wide rule: Always select a specific draw (defaulting to the nearest active draw for today)
    // and current date (default) or user-selected search date, summing all booths for that draw & cutoff hour.
    var selectedDrawId by remember(uiState.activeTenantId) {
        mutableStateOf(
            RestrictedNumberValidator.selectNearestClosingActiveDraw(
                draws,
                serverNowMillis,
                effectiveTimeZone
            )?.id ?: draws.firstOrNull()?.id.orEmpty()
        )
    }
    LaunchedEffect(draws, uiState.activeTenantId) {
        if (draws.isNotEmpty() && draws.none { it.id == selectedDrawId }) {
            selectedDrawId = RestrictedNumberValidator.selectNearestClosingActiveDraw(
                draws,
                serverNowMillis,
                effectiveTimeZone
            )?.id ?: draws.firstOrNull()?.id.orEmpty()
        }
    }
    var selectedDateMillis by remember(uiState.activeTenantId) {
        mutableLongStateOf(todayStartMillis)
    }
    val selectedDateDisplay = remember(selectedDateMillis, effectiveTimeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(selectedDateMillis, effectiveTimeZone)
    }

    var onlySoldNumbers by remember { mutableStateOf(false) }
    var inspectedNumber by remember(selectedDrawId, selectedDateMillis) { mutableStateOf<String?>(null) }

    val selectedDraw = draws.firstOrNull { it.id == selectedDrawId } ?: draws.firstOrNull()
    val drawMultiplier = (selectedDraw?.payoutMultiplier ?: 80.0).coerceAtLeast(1.0)
    val matrixMap = remember(
        validTickets,
        selectedDraw,
        selectedDateMillis,
        effectiveTimeZone.id
    ) {
        if (selectedDraw == null) emptyMap()
        else NumberMatrixAggregator.aggregateForDrawOnDate(
            tickets = validTickets,
            draw = selectedDraw,
            targetDateMillis = selectedDateMillis,
            timeZone = effectiveTimeZone
        )
    }
    val activeBoothsInMatrix = remember(matrixMap) {
        NumberMatrixAggregator.distinctActiveBoothCount(matrixMap)
    }
    val restrictedSet = remember(uiState.scopedNumberRules, selectedDraw?.id) {
        val targetId = selectedDraw?.id.orEmpty()
        uiState.scopedNumberRules
            .filter { rule -> rule.isRestricted && rule.drawId == targetId }
            .map { it.number.padStart(2, '0') }
            .toSet()
    }

    val totalSoldCordobas = remember(matrixMap) { matrixMap.values.sumOf { it.totalAmount } }
    val distinctNumbersSold = matrixMap.size
    val totalPlays = remember(matrixMap) { matrixMap.values.sumOf { it.playCount } }
    val maxCellPrize = remember(matrixMap) { matrixMap.values.maxOfOrNull { it.totalEquivalentPrize } ?: 0.0 }
    val multiplierSubtitle = "Premio ${drawMultiplier.toInt()}x • ${selectedDraw?.cutoffTime ?: "--:--"}"
    val prizeRowLabel = "Premio (${drawMultiplier.toInt()}x)"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("macro_number_matrix_section"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Spacer(Modifier.height(4.dp))
        SectionHeader(
            title = "Matriz Macro General 00–99 (Todos los Puestos)",
            subtitle = if (selectedDraw != null) {
                "Suma macro de puestos • ${selectedDraw.name} (${selectedDraw.cutoffTime}) • Fecha $selectedDateDisplay"
            } else {
                "Suma macro de movimiento de puestos por sorteo, fecha y hora específica"
            }
        )

        // Draw Selector Chips (Specific Draw + Cutoff Hour + Multiplier)
        if (draws.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(draws, key = { it.id }) { draw ->
                    val drawColor = Color(draw.colorHex)
                    val isSelected = draw.id == selectedDraw?.id
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            selectedDrawId = draw.id
                            inspectedNumber = null
                        },
                        leadingIcon = {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(drawColor)
                            )
                        },
                        label = { Text("${draw.name} (${draw.cutoffTime} • ${draw.payoutMultiplier.toInt()}x)") },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = palette.unsoldCellBg,
                            labelColor = palette.primaryText,
                            selectedContainerColor = palette.chipSelectedBg,
                            selectedLabelColor = palette.chipSelectedText
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = palette.unsoldBorder,
                            selectedBorderColor = palette.chipSelectedBg
                        ),
                        modifier = Modifier.testTag("macro_matrix_draw_${draw.id}")
                    )
                }
            }
        }

        // Date & Draw Cutoff Search Bar (Current Date by default or searched date)
        NumberMatrixDateSearchBar(
            selectedDateMillis = selectedDateMillis,
            todayStartMillis = todayStartMillis,
            selectedDraw = selectedDraw,
            timeZone = effectiveTimeZone,
            palette = palette,
            onDateSelected = { newDateMs ->
                selectedDateMillis = newDateMs
                inspectedNumber = null
            },
            testTagPrefix = "macro_matrix",
            macroBoothSummary = if (isExecutive) {
                "Macro: $activeBoothsInMatrix/${uiState.scopedBooths.size} puestos"
            } else {
                "$activeBoothsInMatrix/${uiState.scopedBooths.size} puestos"
            },
            consultedAtMillis = serverNowMillis,
            compactConsultedTimeInline = true
        )

        // Macro KPIs matching Seller Matrix configuration
        NumberMatrixKpiRow(
            totalSold = totalSoldCordobas,
            totalPlays = totalPlays,
            multiplierSubtitle = multiplierSubtitle,
            maxCellPrize = maxCellPrize,
            distinctNumbersSold = distinctNumbersSold,
            palette = palette,
            salesTitle = "Suma Macro Puestos",
            compact = true
        )

        // Mode Toggle + Adaptive Legend
        NumberMatrixModeAndLegendRow(
            onlySoldNumbers = onlySoldNumbers,
            distinctNumbersSold = distinctNumbersSold,
            onToggleOnlySold = { onlySoldNumbers = it },
            palette = palette,
            legendItems = listOf(
                MatrixLegendItem(palette.soldCellBg, "Vendido"),
                MatrixLegendItem(palette.soldPeakCellBg, "Top"),
                MatrixLegendItem(RestrictedPurple, "Rest.", isBold = false)
            ),
            filterAllTestTag = "macro_matrix_filter_all",
            filterSoldTestTag = "macro_matrix_filter_sold",
            compact = true
        )

        // Inspected Number Detail Card with Per-Booth Macro Sum + Recent Plays
        val activeNum = inspectedNumber
        if (activeNum != null && selectedDraw != null) {
            val cell = matrixMap[activeNum]
            val isRestricted = activeNum in restrictedSet
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = palette.cardBg,
                border = BorderStroke(1.5.dp, if (cell != null) palette.soldCellBg else palette.unsoldBorder),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("macro_matrix_detail_card")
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                color = if (cell != null) palette.soldCellBg else palette.frameBg,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "#$activeNum",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = if (cell != null) palette.soldNumText else palette.primaryText,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                            if (isRestricted) {
                                Surface(color = RestrictedPurple, shape = RoundedCornerShape(4.dp)) {
                                    Text(
                                        text = "RESTRINGIDO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Premio: ${formatMoney(cell?.totalEquivalentPrize ?: 0.0)}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = if (cell != null) palette.soldCellBg else palette.secondaryText
                            )
                            if (cell != null) {
                                Text(
                                    text = "Venta ${formatMoney(cell.totalAmount)} × ${drawMultiplier.toInt()}x (${cell.playCount} jug.)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.secondaryText
                                )
                            }
                        }
                    }

                    if (cell == null) {
                        Text(
                            text = "Sin ventas para el número #$activeNum en ${selectedDraw.name} (${selectedDraw.cutoffTime}) el $selectedDateDisplay.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.secondaryText
                        )
                    } else {
                        val boothBreakdown = remember(cell.tickets, boothNamesById, drawMultiplier) {
                            NumberMatrixAggregator.summarizeByBooth(
                                tickets = cell.tickets,
                                boothNamesById = boothNamesById,
                                payoutMultiplier = drawMultiplier
                            )
                        }
                        Text(
                            text = "Desglose macro por puesto (${boothBreakdown.size} puesto${if (boothBreakdown.size == 1) "" else "s"} • $selectedDateDisplay):",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = palette.secondaryText
                        )
                        boothBreakdown.take(6).forEach { b ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${b.boothName} (${b.playCount} jug.) • Venta ${formatMoney(b.totalAmount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.primaryText,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatMoney(b.totalEquivalentPrize),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = palette.soldCellBg
                                )
                            }
                        }
                        if (boothBreakdown.size > 6) {
                            Text(
                                text = "+ ${boothBreakdown.size - 6} puestos adicionales",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryText
                            )
                        }
                        HorizontalDivider(color = palette.unsoldBorder.copy(alpha = 0.6f))
                        val actorUser = uiState.currentUser
                        val isOwnerActor = actorUser?.roleEnum == UserRole.OWNER
                        Text(
                            text = if (isOwnerActor) {
                                "Últimas jugadas registradas (ID único visible solo Dueño):"
                            } else {
                                "Últimas jugadas registradas (ID único denegado — solo Dueño):"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondaryText
                        )
                        cell.tickets.take(6).forEach { ticket ->
                            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).apply {
                                timeZone = effectiveTimeZone
                            }.format(Date(ticket.createdAt))
                            val ticketBooth = boothMap[ticket.boothId]
                            val boothLabel = ticketBooth?.name ?: "Puesto"
                            val linePrize = ticket.amount * drawMultiplier
                            val isInternalBooth = ticketBooth?.let {
                                it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental
                            } ?: (ticket.tenantId == SecurityConstants.TENANT_INTERNAL)
                            val showUniqueNumberId = SellerWinnersSearchEngine.canUserViewSoldNumberUniqueId(
                                actor = actorUser,
                                isInternalBooth = isInternalBooth
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$boothLabel • $timeStr • Venta ${formatMoney(ticket.amount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = palette.primaryText,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatMoney(linePrize),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = palette.soldCellBg
                                    )
                                }
                                if (showUniqueNumberId) {
                                    Text(
                                        text = "ID Único Nº: ${TicketNumberIdCodec.formatSoldNumberUniqueId(ticket.id)}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = BurnishedGold,
                                        modifier = Modifier.testTag("macro_owner_number_id_${ticket.id}")
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Full 10x10 Adaptive Grid OR Compact Sold-Only Sorted List
        if (!onlySoldNumbers) {
            NumberMatrixGrid00To99(
                matrixMap = matrixMap,
                restrictedSet = restrictedSet,
                inspectedNumber = inspectedNumber,
                maxCellPrize = maxCellPrize,
                palette = palette,
                cellTestTagPrefix = "macro_matrix_cell_",
                gridTestTag = "macro_matrix_grid_00_99",
                cellHeightDp = 33f,
                gridPaddingDp = 3f,
                rowSpacingDp = 2f,
                colSpacingDp = 1.5f,
                onCellClick = { numKey ->
                    inspectedNumber = if (inspectedNumber == numKey) null else numKey
                }
            )
        } else {
            NumberMatrixSoldList(
                matrixMap = matrixMap,
                restrictedSet = restrictedSet,
                inspectedNumber = inspectedNumber,
                maxCellPrize = maxCellPrize,
                prizeMultiplierLabel = prizeRowLabel,
                emptyMessage = "Sin números vendidos en ${selectedDraw?.name ?: "el sorteo"} (${selectedDraw?.cutoffTime ?: "--:--"}) el $selectedDateDisplay.",
                palette = palette,
                rowTestTagPrefix = "macro_matrix_sold_row_",
                onRowClick = { numKey ->
                    inspectedNumber = if (inspectedNumber == numKey) null else numKey
                }
            )
        }
    }
}

fun LazyListScope.riskFraudTelemetryItems(
    context: Context,
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    val batteryPct = batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: 100
    val activeAlerts = uiState.scopedFraudAlerts.filter { !it.isResolved }
    val isExecutive = uiState.currentUser?.roleEnum?.isExecutive == true

    item {
        Spacer(Modifier.height(6.dp))
        SectionHeader(
            title = "Riesgo Operativo, Fraude y Telemetría POS",
            subtitle = "Salud de terminal, alertas de anomalías y resolución con gesto Swipe"
        )
    }

    // Live Hardware & Terminal Telemetry Strip
    item {
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Telemetría de Terminal en Vivo", style = MaterialTheme.typography.titleSmall)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Batería: $batteryPct%", style = MaterialTheme.typography.bodySmall, color = if (batteryPct > 20) RiskGreen else RiskRed)
                    Text("Impresora: ${if (uiState.systemPrefs.globalPhysicalPrintEnabled) "Térmica Lista" else "Papel Cero"}", style = MaterialTheme.typography.bodySmall)
                    Text("ID: ${uiState.deviceId}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    "Cola Offline: ${uiState.scopedTickets.count { it.isOfflineQueued }} boletos • Alertas Abiertas: ${activeAlerts.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (activeAlerts.isEmpty()) RiskGreen else RiskAmber
                )
            }
        }
    }

    if (activeAlerts.isEmpty()) {
        item {
            SystemTitledPanel(
                title = "Estado Operativo Sin Anomalías",
                icon = Icons.Default.VerifiedUser,
                headerColor = notificationHeaderColor(SystemNotificationKind.CONFIRMATION_SUCCESS),
                bodyContainerColor = notificationBodyTintColor(SystemNotificationKind.CONFIRMATION_SUCCESS),
                borderWidth = 1.6.dp
            ) {
                Text(
                    "Sin anomalías de fraude, picos de anulación ni umbrales de efectivo excedidos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    } else {
        items(activeAlerts, key = { it.id }) { alert ->
            val ts = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(alert.createdAt))
            val alertHeader = notificationHeaderColor(SystemNotificationKind.ALERT)
            SystemTitledPanel(
                title = "ALERTA • ${alert.severity} (${alert.category})",
                subtitle = ts,
                icon = Icons.Default.WarningAmber,
                headerColor = alertHeader,
                bodyContainerColor = notificationBodyTintColor(SystemNotificationKind.ALERT),
                borderWidth = 1.8.dp
            ) {
                Text(
                    text = alert.message,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isExecutive) {
                    SwipeToConfirmBar(
                        label = "Deslizar para Resolver Alerta",
                        confirmColor = RiskGreen,
                        onConfirmed = { viewModel.resolveFraudAlert(alert) },
                        testTagPrefix = "resolve_alert_${alert.id}"
                    )
                }
            }
        }
    }
}
