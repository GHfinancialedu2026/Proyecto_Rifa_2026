package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.SellerWinnersSearchEngine
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun FinanceAndCashierScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val actor = uiState.currentUser ?: return
    val isOwner = actor.roleEnum == UserRole.OWNER
    val isExecutive = actor.roleEnum.isExecutive

    var subTab by remember { mutableIntStateOf(0) } // 0=Caja (C$), 1=Gastos/Insumos, 2=Admin %
    var showHandoverDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var showSupplyDialog by remember { mutableStateOf(false) }
    var dateIntervalDays by remember { mutableIntStateOf(30) }

    // Accounting Segregation Calculations (excluding voided tickets)
    val validTickets = remember(uiState.scopedTickets) { uiState.scopedTickets.filter { !it.isVoided } }
    val activeTransitTotal = remember(validTickets) {
        validTickets.filter { it.shiftStateEnum == ShiftAccountingState.ACTIVE_TRANSIT }.sumOf { it.amount }
    }
    val closedReceivableTotal = remember(validTickets) {
        validTickets.filter { it.shiftStateEnum == ShiftAccountingState.CLOSED_RECEIVABLE }.sumOf { it.amount }
    }
    val settledCashTotal = remember(validTickets) {
        validTickets.filter { it.shiftStateEnum == ShiftAccountingState.SETTLED }.sumOf { it.amount }
    }
    val unclaimedSubExpenses = remember(uiState.scopedSubstituteShifts) {
        uiState.scopedSubstituteShifts.filter { !it.expensesClaimedInCashier }.sumOf { it.totalLogisticalExpenses }
    }
    val undeductedCashierExpenses = remember(uiState.scopedCashierExpenses) {
        uiState.scopedCashierExpenses.filter { !it.deductedInHandover }.sumOf { it.amount }
    }
    val pendingHandoverSummary = remember(
        uiState.scopedBooths,
        validTickets,
        uiState.scopedDraws,
        uiState.dailyDrawRegistry,
        uiState.finishedDrawRecords,
        uiState.scopedHandovers,
        actor.id,
        actor.role,
        uiState.activeTenantId,
        uiState.authoritativeTimeZoneId
    ) {
        SellerWinnersSearchEngine.evaluatePendingPrizesForHandover(
            booths = uiState.scopedBooths,
            tickets = validTickets,
            draws = uiState.scopedDraws,
            dailyRegistry = uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId },
            finishedRecords = uiState.finishedDrawRecords.filter { it.tenantId == uiState.activeTenantId },
            existingHandovers = uiState.scopedHandovers,
            actorRole = actor.roleEnum,
            actorUserId = actor.id,
            serverNowMillis = uiState.serverClock.currentServerMillis(),
            timeZone = TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = subTab == 0,
                    onClick = { subTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 3),
                    modifier = Modifier.testTag("finance_tab_vault")
                ) { Text("Caja (C$)", maxLines = 1) }
                SegmentedButton(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 3),
                    modifier = Modifier.testTag("finance_tab_supplies")
                ) { Text("Gastos/Papel", maxLines = 1) }
                SegmentedButton(
                    selected = subTab == 2,
                    onClick = { subTab = 2 },
                    shape = SegmentedButtonDefaults.itemShape(2, 3),
                    modifier = Modifier.testTag("finance_tab_admin_pct")
                ) { Text("Admin %", maxLines = 1) }
            }
        }

        if (subTab == 0) {
            // Cash Holding Threshold Alerts for Supervising Admins
            cashThresholdAlertsItems(uiState = uiState)

            // Córdobas (C$) Official Cash Reconciliation Card
            cordobasCashReconciliationItem(uiState = uiState)

            // Pending Unpaid Prizes Requirement for Admin → Caja Handover
            pendingPrizesHandoverCardItem(
                summary = pendingHandoverSummary,
                actorRole = actor.roleEnum,
                onDeliverToCajaClick = { showHandoverDialog = true }
            )

            // Segregated Accounting Overview
            item {
                SectionHeader(
                    title = "Segregación Contable de Sorteos",
                    subtitle = "Separación automática: Tránsito (abiertos) vs. Cuentas por Cobrar (cerrados)"
                )
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatMetricCard(
                        title = "En Tránsito",
                        value = formatMoney(activeTransitTotal),
                        subtitle = "Sorteos abiertos",
                        icon = Icons.Default.SyncAlt,
                        accentColor = InfoBlue,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Por Cobrar",
                        value = formatMoney(closedReceivableTotal),
                        subtitle = "Cerrados sin recaudar",
                        icon = Icons.Default.PendingActions,
                        accentColor = RiskAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatMetricCard(
                        title = "Recaudado",
                        value = formatMoney(settledCashTotal),
                        subtitle = "Cierre liquidado",
                        icon = Icons.Default.Verified,
                        accentColor = RiskGreen,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Capital Banca",
                        value = formatMoney(uiState.systemPrefs.capitalBancaBalance),
                        subtitle = "Caja chica operativa",
                        icon = Icons.Default.AccountBalance,
                        accentColor = BurnishedGold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (unclaimedSubExpenses > 0.0 || undeductedCashierExpenses > 0.0) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = RiskAmberContainer,
                        border = BorderStroke(1.dp, RiskAmber),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (unclaimedSubExpenses > 0.0) {
                                Text(
                                    "• Viáticos/Comida/Transporte Suplentes (deducibles en Caja, no salario): ${formatMoney(unclaimedSubExpenses)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText
                                )
                            }
                            if (undeductedCashierExpenses > 0.0) {
                                Text(
                                    "• Suministros y Servicios Caja pendientes de deducción en entrega a Gerencia/Dueño: ${formatMoney(undeductedCashierExpenses)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Actas y Recibos Inalterables de Entrega",
                    subtitle = "Firma digital criptográfica + gesto Swipe para liberar fondos",
                    action = {
                        Button(
                            onClick = { showHandoverDialog = true },
                            modifier = Modifier.testTag("open_handover_dialog_btn")
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Registrar")
                        }
                    }
                )
            }

            if (uiState.scopedHandovers.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No hay entregas ni cierres de caja registrados aún.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(uiState.scopedHandovers, key = { it.id }) { h ->
                val notesPlain = remember(h.notesEnc) { viewModel.decryptField(h.notesEnc) }
                val ts = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(h.createdAt))
                val canApprove = h.statusEnum == ApprovalStatus.LOCKED_PENDING && (
                    isExecutive || (h.typeEnum == HandoverType.ADMIN_TO_CASHIER && actor.roleEnum == UserRole.CASHIER)
                )

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(h.typeEnum.labelEs, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Por ${h.fromUserName} • $ts • Moneda Oficial: C$",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            val badgeColor = when (h.statusEnum) {
                                ApprovalStatus.APPROVED -> RiskGreen
                                ApprovalStatus.REJECTED -> RiskRed
                                ApprovalStatus.LOCKED_PENDING -> RiskAmber
                            }
                            Surface(color = badgeColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = h.statusEnum.labelEs,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = badgeColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                text = if (h.typeEnum == HandoverType.ADMIN_TO_CASHIER) {
                                    "Recaud.: ${h.currencyEnum.symbol} ${"%.2f".format(h.grossAmount)}"
                                } else {
                                    "Bruto: ${h.currencyEnum.symbol} ${"%.2f".format(h.grossAmount)}"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text("Puesto: -${"%.2f".format(h.boothDeductions)}", style = MaterialTheme.typography.bodySmall)
                            Text("Supl/Serv: -${"%.2f".format(h.substituteExpenses + h.supplyUtilityDeductions)}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (h.pendingPrizesAmount > 0.0) {
                            Surface(
                                color = BurnishedGoldContainer.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, BurnishedGold),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("handover_pending_prizes_badge_${h.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Premios Pend. de Pago incluidos (${h.pendingPrizesTicketCount} bol.):",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepInkText
                                    )
                                    Text(
                                        text = "+${h.currencyEnum.symbol} ${"%.2f".format(h.pendingPrizesAmount)}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = MidnightNavy
                                    )
                                }
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Total Neto: ${h.currencyEnum.symbol} ${"%.2f".format(h.netAmount)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ImperialTeal
                            )
                            if (h.digitalSignatureHash.isNotBlank()) {
                                Text("Firma: ${h.digitalSignatureHash}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        if (notesPlain.isNotBlank()) {
                            Text("Notas (E2EE): $notesPlain", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        if (canApprove) {
                            SwipeToConfirmBar(
                                label = "Deslizar para Aprobar y Firmar",
                                confirmColor = RiskGreen,
                                onConfirmed = { viewModel.approveOrRejectHandover(h, approve = true) },
                                onRejected = { viewModel.approveOrRejectHandover(h, approve = false) },
                                testTagPrefix = "approve_handover_${h.id}"
                            )
                        }
                    }
                }
            }
        } else if (subTab == 1) {
            cashierExpensesAndSuppliesItems(
                uiState = uiState,
                onOpenExpenseDialog = { showExpenseDialog = true },
                onOpenSupplyDialog = { showSupplyDialog = true }
            )
        } else {
            // Percentage-Based Administrator Monitoring Dashboard & Date-Interval Earnings History
            item {
                SectionHeader(
                    title = "Monitoreo de Administradores por Porcentaje",
                    subtitle = "Volumen por puesto, comisiones calculadas y % deducible de gastos operativos"
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(1 to "Hoy", 7 to "7 Días", 30 to "30 Días", 365 to "Historial Completo")) { (days, label) ->
                        FilterChip(
                            selected = dateIntervalDays == days,
                            onClick = { dateIntervalDays = days },
                            label = { Text(label) }
                        )
                    }
                }
            }

            val cutoffMs = System.currentTimeMillis() - dateIntervalDays * 86_400_000L
            val intervalTickets = validTickets.filter { it.createdAt >= cutoffMs }
            val admins = if (actor.roleEnum == UserRole.ADMINISTRATOR) {
                listOf(actor)
            } else {
                uiState.scopedUsers.filter { it.roleEnum == UserRole.ADMINISTRATOR || it.roleEnum == UserRole.OWNER }
            }

            items(admins, key = { it.id }) { admin ->
                val adminBooths = uiState.scopedBooths.filter { it.adminId == admin.id }
                val boothIds = adminBooths.map { it.id }.toSet()
                val adminTickets = intervalTickets.filter { it.boothId in boothIds }
                val grossVolume = adminTickets.sumOf { it.amount }
                val commissionEarned = grossVolume * (admin.commissionPct / 100.0)
                val deductibleAllowance = grossVolume * (admin.operationalExpensePct / 100.0)

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(admin.fullName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${adminBooths.size} puestos • Com. ${admin.commissionPct}% • Gastos Op ${admin.operationalExpensePct}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            RoleChip(role = admin.roleEnum, isExternal = admin.isExternalRental)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Volumen: ${formatMoney(grossVolume)}", style = MaterialTheme.typography.labelLarge)
                            Text("Comisión: ${formatMoney(commissionEarned)}", style = MaterialTheme.typography.labelLarge, color = RiskGreen)
                        }
                        Text(
                            text = "Fondo Deducible Operativo (${admin.operationalExpensePct}%): ${formatMoney(deductibleAllowance)} • Límite Retención Efectivo: ${formatMoney(admin.cashHoldingLimit)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = BurnishedGold
                        )
                        if (adminBooths.isNotEmpty()) {
                            HorizontalDivider()
                            adminBooths.forEach { b ->
                                val bVol = adminTickets.filter { it.boothId == b.id }.sumOf { it.amount }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("• ${b.name}", style = MaterialTheme.typography.bodySmall)
                                    Text(formatMoney(bVol), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog: Handover Creation (Córdobas C$ Exclusively + Pending Unpaid Prizes + Supply/Utility Auto-Deduction + Petty Cash)
    if (showHandoverDialog) {
        val availableTypes = buildList {
            add(HandoverType.ADMIN_TO_CASHIER)
            if (actor.roleEnum in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) {
                add(HandoverType.CASHIER_TO_HR)
            }
            if (isExecutive) {
                add(HandoverType.PETTY_CASH_ALLOCATION)
                add(HandoverType.MGMT_TO_OWNER)
            }
            if (isOwner) add(HandoverType.OWNER_CAPITAL_ALLOCATION)
        }
        val requiredPendingAmount = pendingHandoverSummary.remainingPendingPrizesToDeliver
        val requiredPendingCount = pendingHandoverSummary.totalPendingTicketsCount
        val defaultCollectionGross = remember(closedReceivableTotal, pendingHandoverSummary) {
            if (closedReceivableTotal > 0.0) {
                (closedReceivableTotal - pendingHandoverSummary.totalPaidPrizeAmount - requiredPendingAmount)
                    .coerceAtLeast(0.0)
            } else if (requiredPendingAmount > 0.0) {
                0.0
            } else {
                1000.0
            }
        }
        var selectedType by remember { mutableStateOf(availableTypes.first()) }
        var grossTxt by remember { mutableStateOf("%.2f".format(Locale.US, defaultCollectionGross)) }
        var pendingPrizesTxt by remember {
            mutableStateOf(if (requiredPendingAmount > 0.0) "%.2f".format(Locale.US, requiredPendingAmount) else "0")
        }
        var boothDedTxt by remember { mutableStateOf("0") }
        var subExpTxt by remember { mutableStateOf(unclaimedSubExpenses.toInt().toString()) }
        var supplyUtilTxt by remember { mutableStateOf(undeductedCashierExpenses.toInt().toString()) }
        var notesTxt by remember {
            mutableStateOf(
                if (requiredPendingAmount > 0.0) {
                    "Recaudación de puestos + C$ ${"%.2f".format(requiredPendingAmount)} de premios Pendientes de Pago ($requiredPendingCount bol.)"
                } else ""
            )
        }

        val parsedGross = grossTxt.toDoubleOrNull() ?: 0.0
        val parsedBoothDed = if (selectedType == HandoverType.ADMIN_TO_CASHIER) boothDedTxt.toDoubleOrNull() ?: 0.0 else 0.0
        val parsedSubExp = if (selectedType == HandoverType.ADMIN_TO_CASHIER) subExpTxt.toDoubleOrNull() ?: 0.0 else 0.0
        val parsedSupplyUtil = if (selectedType == HandoverType.MGMT_TO_OWNER) supplyUtilTxt.toDoubleOrNull() ?: 0.0 else 0.0
        val parsedPendingPrizes = if (selectedType == HandoverType.ADMIN_TO_CASHIER) pendingPrizesTxt.toDoubleOrNull() ?: 0.0 else 0.0
        val netCollectionPreview = (parsedGross - parsedBoothDed - parsedSubExp - parsedSupplyUtil).coerceAtLeast(0.0)
        val totalDeliverPreview = netCollectionPreview + parsedPendingPrizes
        val missingRequiredPending = selectedType == HandoverType.ADMIN_TO_CASHIER &&
            requiredPendingAmount > 0.01 &&
            parsedPendingPrizes + 0.01 < requiredPendingAmount

        AlertDialog(
            onDismissRequest = { showHandoverDialog = false },
            title = { Text("Registrar Movimiento de Caja (C$)") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableTypes.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedType == t, onClick = { selectedType = t })
                            Text(t.labelEs, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Surface(color = RiskGreenContainer, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "Moneda Oficial Única: Córdobas (C$ / NIO)",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    OutlinedTextField(
                        value = grossTxt,
                        onValueChange = { grossTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = {
                            Text(
                                if (selectedType == HandoverType.ADMIN_TO_CASHIER) {
                                    "Recaudación de Dinero en Puestos (C$)"
                                } else {
                                    "Monto Bruto (C$)"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("handover_gross_input")
                    )
                    if (selectedType == HandoverType.ADMIN_TO_CASHIER) {
                        Surface(
                            color = if (missingRequiredPending) RiskRedContainer.copy(alpha = 0.45f) else BurnishedGoldContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.2.dp, if (missingRequiredPending) RiskRed else BurnishedGold),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Premios Pendientes de Pago a Entregar a Caja",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText
                                )
                                OutlinedTextField(
                                    value = pendingPrizesTxt,
                                    onValueChange = { pendingPrizesTxt = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Premios Pendientes de Pago (C$)") },
                                    supportingText = {
                                        Text(
                                            text = if (missingRequiredPending) {
                                                "Normativa: Debe incluir al menos ${formatMoney(requiredPendingAmount)} ($requiredPendingCount boleto(s) sin pagar)."
                                            } else if (requiredPendingAmount > 0.0) {
                                                "Requerido de puestos: ${formatMoney(requiredPendingAmount)} ($requiredPendingCount bol. sin pagar)."
                                            } else {
                                                "Sin premios pendientes por requerir actualmente."
                                            },
                                            color = if (missingRequiredPending) RiskRed else DeepInkText.copy(alpha = 0.85f)
                                        )
                                    },
                                    isError = missingRequiredPending,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = BurnishedGoldContainer.copy(alpha = 0.85f),
                                        unfocusedContainerColor = BurnishedGoldContainer.copy(alpha = 0.65f),
                                        errorContainerColor = RiskRedContainer.copy(alpha = 0.6f),
                                        focusedBorderColor = MidnightNavy,
                                        unfocusedBorderColor = BurnishedGold,
                                        focusedTextColor = DeepInkText,
                                        unfocusedTextColor = DeepInkText
                                    ),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("handover_pending_prizes_input")
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = boothDedTxt,
                                onValueChange = { boothDedTxt = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Gastos Puesto (C$)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = subExpTxt,
                                onValueChange = { subExpTxt = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Viát. Suplentes (C$)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Recaudación neta puestos:", style = MaterialTheme.typography.labelSmall)
                                    Text(formatMoney(netCollectionPreview), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("(+) Premios Pend. de Pago:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                    Text(formatMoney(parsedPendingPrizes), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold), color = BurnishedGold)
                                }
                                HorizontalDivider()
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Total a Entregar a Caja:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold)
                                    Text(formatMoney(totalDeliverPreview), style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold), color = ImperialTeal)
                                }
                            }
                        }
                    }
                    if (selectedType == HandoverType.MGMT_TO_OWNER) {
                        OutlinedTextField(
                            value = supplyUtilTxt,
                            onValueChange = { supplyUtilTxt = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Ded. Suministros y Servicios (C$)") },
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = notesTxt,
                        onValueChange = { notesTxt = it },
                        label = { Text("Observaciones / Acta Formal (E2EE)") }
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !missingRequiredPending && (parsedGross + parsedPendingPrizes > 0.0),
                    onClick = {
                        viewModel.submitCashHandover(
                            type = selectedType,
                            grossAmount = parsedGross,
                            boothDeductions = parsedBoothDed,
                            substituteExpenses = parsedSubExp,
                            supplyUtilityDeductions = parsedSupplyUtil,
                            pendingPrizesAmount = parsedPendingPrizes,
                            pendingPrizesTicketCount = if (parsedPendingPrizes > 0.0) requiredPendingCount else 0,
                            notes = notesTxt
                        )
                        showHandoverDialog = false
                    },
                    modifier = Modifier.testTag("confirm_submit_handover_btn")
                ) { Text("Registrar") }
            },
            dismissButton = { TextButton(onClick = { showHandoverDialog = false }) { Text("Cancelar") } }
        )
    }

    // Dialog: Direct Cashier Supply Purchase / Utility Payment (Córdobas C$ Exclusively)
    if (showExpenseDialog) {
        var category by remember { mutableStateOf("SUPPLY") }
        var desc by remember { mutableStateOf("") }
        var invRef by remember { mutableStateOf("") }
        var amtTxt by remember { mutableStateOf("150") }

        AlertDialog(
            onDismissRequest = { showExpenseDialog = false },
            title = { Text("Registrar Compra de Insumo / Servicio (C$)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = category == "SUPPLY", onClick = { category = "SUPPLY" }, label = { Text("Suministro / Papel") })
                        FilterChip(selected = category == "UTILITY", onClick = { category = "UTILITY" }, label = { Text("Servicio (Luz/Int)") })
                    }
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Descripción (Ej: 20 rollos 58mm / Internet)") }, singleLine = true)
                    OutlinedTextField(value = invRef, onValueChange = { invRef = it }, label = { Text("Nº Factura / Recibo") }, singleLine = true)
                    OutlinedTextField(value = amtTxt, onValueChange = { amtTxt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Monto (C$)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.recordCashierExpense(category, desc, invRef, amtTxt.toDoubleOrNull() ?: 0.0)
                    showExpenseDialog = false
                }) { Text("Guardar Egreso") }
            },
            dismissButton = { TextButton(onClick = { showExpenseDialog = false }) { Text("Cancelar") } }
        )
    }

    // Dialog: Booth Supplies & Thermal Paper Inventory
    if (showSupplyDialog) {
        val boothOptions = listOf("WAREHOUSE" to "Bodega Central") + uiState.scopedBooths.map { it.id to it.name }
        var selectedBoothId by remember { mutableStateOf(boothOptions.first().first) }
        var itemName by remember { mutableStateOf("Rollo Papel Térmico 58mm") }
        var category by remember { mutableStateOf("PAPER_58MM") }
        var stockTxt by remember { mutableStateOf("20") }
        var assignedTxt by remember { mutableStateOf("4") }
        var minTxt by remember { mutableStateOf("5") }

        AlertDialog(
            onDismissRequest = { showSupplyDialog = false },
            title = { Text("Inventario de Insumos y Papel Térmico") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = itemName, onValueChange = { itemName = it }, label = { Text("Nombre del Insumo") }, singleLine = true)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("PAPER_58MM", "PAPER_80MM", "PRINTER", "TERMINAL", "SUPPLIES")) { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = stockTxt, onValueChange = { stockTxt = it.filter(Char::isDigit) }, label = { Text("Stock") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = assignedTxt, onValueChange = { assignedTxt = it.filter(Char::isDigit) }, label = { Text("Rollos Asig.") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = minTxt, onValueChange = { minTxt = it.filter(Char::isDigit) }, label = { Text("Mín.") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Text("Asignar a Bodega o Puesto:", style = MaterialTheme.typography.labelLarge)
                    boothOptions.forEach { (id, name) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedBoothId == id, onClick = { selectedBoothId = id })
                            Text(name, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val bName = boothOptions.firstOrNull { it.first == selectedBoothId }?.second ?: "Bodega Central"
                    viewModel.upsertSupplyInventory(
                        boothId = selectedBoothId,
                        boothName = bName,
                        itemName = itemName,
                        category = category,
                        stockQty = stockTxt.toIntOrNull() ?: 0,
                        assignedRollsQty = assignedTxt.toIntOrNull() ?: 0,
                        lowStockThreshold = minTxt.toIntOrNull() ?: 5
                    )
                    showSupplyDialog = false
                }) { Text("Guardar Inventario") }
            },
            dismissButton = { TextButton(onClick = { showSupplyDialog = false }) { Text("Cancelar") } }
        )
    }
}
