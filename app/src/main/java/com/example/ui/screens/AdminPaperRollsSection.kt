package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.BoothPaperStatus
import com.example.data.repository.PaperRollConsumptionEngine
import com.example.data.repository.PaperRollStockLevel
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.components.SystemNotificationKind
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.notificationBodyTintColor
import com.example.ui.components.notificationHeaderColor
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Administrator / Executive department section for declaring per-booth thermal paper roll
 * stock, roll dimensions in CM (width x length), minimum restock alert threshold, real-time
 * physical paper consumption telemetry, quick restocking, and print consumption history.
 */
fun LazyListScope.adminPaperRollsItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    booths: List<BoothEntity>
) {
    item(key = "admin_paper_rolls_root") {
        AdminPaperRollsContent(
            uiState = uiState,
            viewModel = viewModel,
            booths = booths
        )
    }
}

@Composable
private fun AdminPaperRollsContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
    booths: List<BoothEntity>
) {
    val configsByBoothId = remember(uiState.scopedBoothPaperRollConfigs) {
        uiState.scopedBoothPaperRollConfigs.associateBy { it.boothId }
    }
    val allLogs = uiState.scopedPaperRollConsumptionLogs
    val usersById = remember(uiState.users) { uiState.users.associateBy { it.id } }

    val boothStatuses = remember(booths, configsByBoothId, allLogs) {
        booths.map { booth ->
            booth to PaperRollConsumptionEngine.computeBoothPaperStatus(
                boothId = booth.id,
                boothName = booth.name,
                config = configsByBoothId[booth.id],
                logs = allLogs
            )
        }.sortedWith(
            compareBy<Pair<BoothEntity, BoothPaperStatus>>(
                {
                    when (it.second.level) {
                        PaperRollStockLevel.DEPLETED -> 0
                        PaperRollStockLevel.EMERGENCY_MINIMUM -> 1
                        PaperRollStockLevel.WARNING_LOW -> 2
                        PaperRollStockLevel.UNCONFIGURED -> 3
                        PaperRollStockLevel.OPTIMAL -> 4
                    }
                },
                { it.first.name }
            )
        )
    }

    val emergencyBooths = remember(boothStatuses) {
        boothStatuses.filter { it.second.isAtOrBelowMinimum }
    }
    val configuredCount = remember(boothStatuses) { boothStatuses.count { it.second.isConfigured } }
    val totalRemainingRolls = remember(boothStatuses) { boothStatuses.sumOf { it.second.remainingRolls } }
    val totalConsumedCm = remember(boothStatuses) { boothStatuses.sumOf { it.second.totalConsumedCm } }

    var configuringBooth by remember { mutableStateOf<BoothEntity?>(null) }
    var restockingBooth by remember { mutableStateOf<BoothEntity?>(null) }
    var inspectingHistoryBooth by remember { mutableStateOf<BoothEntity?>(null) }
    var showDistributeDialog by remember { mutableStateOf(false) }
    var showAddInternalRollsDialog by remember { mutableStateOf(false) }
    var preferredBatchForDist by remember { mutableStateOf<AdminPaperRollAssignmentEntity?>(null) }

    val actor = uiState.currentUser
    val isInternalAdmin = actor?.roleEnum == UserRole.ADMINISTRATOR && !actor.isExternalRental
    val isCommissionAdmin = actor?.roleEnum == UserRole.ADMINISTRATOR && actor.compEnum == CompensationType.PERCENTAGE
    val showAdminRollStockPanel = isInternalAdmin || isCommissionAdmin
    val adminStockSummary = remember(
        actor?.id,
        actor?.fullName,
        actor?.isExternalRental,
        showAdminRollStockPanel,
        uiState.scopedAdminPaperRollAssignments,
        uiState.scopedAdminPaperRollDistributions,
        booths,
        uiState.scopedBoothPaperRollConfigs
    ) {
        if (showAdminRollStockPanel && actor != null) {
            PaperRollConsumptionEngine.computeAdminPaperStockSummary(
                adminId = actor.id,
                adminName = actor.fullName,
                isExternalAdmin = actor.isExternalRental,
                assignments = uiState.scopedAdminPaperRollAssignments,
                distributions = uiState.scopedAdminPaperRollDistributions,
                booths = booths,
                boothConfigs = uiState.scopedBoothPaperRollConfigs
            )
        } else null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_paper_rolls_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = "Control de Rollos de Papel por Puesto",
            subtitle = "Declare rollos, dimensiones en cm y mínimo de alerta para reabastecimiento sin detener ventas"
        )

        // Administrator Stock Panel (Caja-assigned for Fixed-Salary Internal Admins, or Self-managed Internal Stock for Commission Admins)
        if (showAdminRollStockPanel && adminStockSummary != null) {
            InternalAdminAssignedRollsPanel(
                stockSummary = adminStockSummary,
                booths = booths,
                isCommissionAdmin = isCommissionAdmin,
                commissionPct = actor?.commissionPct ?: 0.0,
                onOpenAddInternalRollsDialog = if (isCommissionAdmin) {
                    { showAddInternalRollsDialog = true }
                } else null,
                onOpenDistributeDialog = { batch ->
                    preferredBatchForDist = batch
                    showDistributeDialog = true
                }
            )
        }

        // Emergency Restock Alert Card if any booth hit or dropped below Minimum Rolls
        if (emergencyBooths.isNotEmpty()) {
            val alertHeaderColor = notificationHeaderColor(SystemNotificationKind.ALERT)
            SystemTitledPanel(
                title = "¡EMERGENCIA DE ABASTECIMIENTO! (${emergencyBooths.size} puesto${if (emergencyBooths.size == 1) "" else "s"})",
                subtitle = "Suministre nuevos rollos térmicos de inmediato para evitar detener la operación de venta.",
                icon = Icons.Default.WarningAmber,
                headerColor = alertHeaderColor,
                bodyContainerColor = notificationBodyTintColor(SystemNotificationKind.ALERT),
                borderWidth = 1.9.dp,
                modifier = Modifier.testTag("admin_paper_rolls_emergency_card")
            ) {
                emergencyBooths.forEach { (booth, st) ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, alertHeaderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${booth.name} (${booth.displayBoothCode})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Restan ${"%.2f".format(st.remainingRolls)} rollos (${"%.1f".format(st.remainingCm)} cm) • Mínimo: ${"%.2f".format(st.minRollsThreshold)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskRed,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Button(
                                onClick = { restockingBooth = booth },
                                colors = ButtonDefaults.buttonColors(containerColor = RiskRed, contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("emergency_restock_btn_${booth.id.take(8)}")
                            ) {
                                Icon(Icons.Default.AddShoppingCart, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Reabastecer", maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // KPI Overview Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatMetricCard(
                title = "Configurados",
                value = "$configuredCount/${booths.size}",
                subtitle = "Puestos activos",
                icon = Icons.Default.Store,
                accentColor = ImperialTeal,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                title = "Rollos Disp.",
                value = "${"%.2f".format(totalRemainingRolls)}",
                subtitle = "En operación",
                icon = Icons.Default.ReceiptLong,
                accentColor = if (emergencyBooths.isNotEmpty()) RiskRed else RiskGreen,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                title = "Consumido",
                value = if (totalConsumedCm >= 100.0) "${"%.2f".format(totalConsumedCm / 100.0)} m" else "${"%.1f".format(totalConsumedCm)} cm",
                subtitle = "${"%.0f".format(totalConsumedCm)} cm total",
                icon = Icons.Default.Straighten,
                accentColor = BurnishedGold,
                modifier = Modifier.weight(1f)
            )
        }

        if (booths.isEmpty()) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "No hay puestos registrados en su departamento.",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Cree un puesto en la pestaña 'Puestos' para declararle sus rollos de papel térmico.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            boothStatuses.forEach { (booth, st) ->
                val sellerName = usersById[booth.assignedSellerId]?.fullName ?: "Sin vendedor"
                val cfg = configsByBoothId[booth.id]
                val statusColor = when (st.level) {
                    PaperRollStockLevel.DEPLETED, PaperRollStockLevel.EMERGENCY_MINIMUM -> RiskRed
                    PaperRollStockLevel.WARNING_LOW -> RiskAmber
                    PaperRollStockLevel.OPTIMAL -> RiskGreen
                    PaperRollStockLevel.UNCONFIGURED -> MaterialTheme.colorScheme.outline
                }
                val statusBg = when (st.level) {
                    PaperRollStockLevel.DEPLETED, PaperRollStockLevel.EMERGENCY_MINIMUM -> RiskRedContainer
                    PaperRollStockLevel.WARNING_LOW -> RiskAmberContainer
                    PaperRollStockLevel.OPTIMAL -> RiskGreenContainer
                    PaperRollStockLevel.UNCONFIGURED -> MaterialTheme.colorScheme.surfaceVariant
                }

                ElevatedCard(
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paper_roll_booth_card_${booth.id.take(8)}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = booth.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${booth.displayBoothCode} • Vendedor: $sellerName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                color = statusBg,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = st.level.labelEs,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (st.level == PaperRollStockLevel.WARNING_LOW) DeepInkText else statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (!st.isConfigured) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Rollos aún no declarados para este puesto.",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (st.totalPrintEventsCount > 0) {
                                            "Ya se registran ${st.totalPrintEventsCount} impresión(es) (${"%.1f".format(st.totalConsumedCm)} cm). Declare los rollos y dimensiones en cm para activar el cálculo de saldo y alertas."
                                        } else {
                                            "Toque 'Declarar Rollos' para definir cantidad de rollos, dimensiones en cm y mínimo de alerta."
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        } else {
                            // Dimensions & Minimum Spec Strip
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Dimensión: ${"%.1f".format(st.rollWidthCm)} × ${"%.0f".format(st.rollLengthCm)} cm/rollo",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Mínimo alerta: ${"%.2f".format(st.minRollsThreshold)} rollo(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (st.isAtOrBelowMinimum) RiskRed else ImperialTeal
                                    )
                                }
                            }

                            // Remaining Paper Progress Bar
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Disponible: ${"%.2f".format(st.remainingRolls)} rollos (${"%.1f".format(st.remainingCm)} cm)",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = statusColor
                                    )
                                    Text(
                                        text = "${(st.remainingPercent * 100.0).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = statusColor
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { st.remainingPercent.toFloat().coerceIn(0f, 1f) },
                                    color = statusColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                )
                            }

                            // Consumption Details Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Asignados", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "${st.assignedRollsCount} rollos",
                                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${"%.0f".format(st.totalAssignedCm)} cm",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Consumido", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "${"%.2f".format(st.consumedRolls)} rollos",
                                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "${"%.1f".format(st.totalConsumedCm)} cm",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text("Impresiones", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "${st.printedTicketsCount} bol • ${st.printedReportsCount} rep",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "~${st.estimatedRemainingPrints} rest.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ImperialTeal
                                        )
                                    }
                                }
                            }
                        }

                        // Action Buttons Row (48dp minimum touch targets)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { configuringBooth = booth },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("configure_paper_rolls_btn_${booth.id.take(8)}")
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (cfg == null) "Declarar" else "Editar", maxLines = 1)
                            }
                            if (cfg != null) {
                                Button(
                                    onClick = { restockingBooth = booth },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (st.isAtOrBelowMinimum) RiskRed else ActionCreateGreen,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("restock_paper_rolls_btn_${booth.id.take(8)}")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Abastecer", maxLines = 1)
                                }
                            }
                            IconButton(
                                onClick = { inspectingHistoryBooth = booth },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("history_paper_rolls_btn_${booth.id.take(8)}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = "Ver historial de consumo de papel en cm",
                                    tint = ImperialTeal
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    configuringBooth?.let { booth ->
        ConfigureBoothPaperRollDialog(
            booth = booth,
            existingConfig = configsByBoothId[booth.id],
            onDismiss = { configuringBooth = null },
            onSave = { rollsCount, widthCm, lengthCm, minRolls, resetConsumed ->
                viewModel.configureBoothPaperRolls(
                    booth = booth,
                    assignedRollsCount = rollsCount,
                    rollWidthCm = widthCm,
                    rollLengthCm = lengthCm,
                    minRollsThreshold = minRolls,
                    resetConsumptionCounter = resetConsumed,
                    onSuccess = { configuringBooth = null }
                )
            }
        )
    }

    restockingBooth?.let { booth ->
        val existing = configsByBoothId[booth.id]
        if (existing != null) {
            RestockBoothPaperRollDialog(
                booth = booth,
                config = existing,
                onDismiss = { restockingBooth = null },
                onConfirm = { addedRolls ->
                    viewModel.restockBoothPaperRolls(
                        booth = booth,
                        addedRollsCount = addedRolls,
                        onSuccess = { restockingBooth = null }
                    )
                }
            )
        }
    }

    inspectingHistoryBooth?.let { booth ->
        val boothLogs = remember(allLogs, booth.id) {
            allLogs.filter { it.boothId == booth.id }
        }
        BoothPaperConsumptionHistoryDialog(
            booth = booth,
            status = boothStatuses.firstOrNull { it.first.id == booth.id }?.second,
            logs = boothLogs,
            onDismiss = { inspectingHistoryBooth = null }
        )
    }

    if (showAddInternalRollsDialog && isCommissionAdmin && actor != null) {
        AddInternalPaperRollsByAdminDialog(
            commissionPct = actor.commissionPct,
            onDismiss = { showAddInternalRollsDialog = false },
            onConfirm = { qty, widthCm, lengthCm, unitCost, detail, notes ->
                viewModel.registerInternalPaperRollsByCommissionAdmin(
                    quantityRolls = qty,
                    rollWidthCm = widthCm,
                    rollLengthCm = lengthCm,
                    unitCostPerRoll = unitCost,
                    paperTypeDetail = detail,
                    notes = notes,
                    onSuccess = { showAddInternalRollsDialog = false }
                )
            }
        )
    }

    if (showDistributeDialog && showAdminRollStockPanel && adminStockSummary != null && booths.isNotEmpty()) {
        DistributeAdminRollsToBoothDialog(
            stockSummary = adminStockSummary,
            booths = booths,
            configsByBoothId = configsByBoothId,
            preferredBatch = preferredBatchForDist,
            onDismiss = {
                showDistributeDialog = false
                preferredBatchForDist = null
            },
            onConfirm = { targetBooth, qty, preferredId, minThreshold, notes ->
                viewModel.distributeAdminPaperRollsToBooth(
                    targetBooth = targetBooth,
                    quantityRolls = qty,
                    preferredAssignmentId = preferredId,
                    minRollsThresholdForNewConfig = minThreshold,
                    notes = notes,
                    onSuccess = {
                        showDistributeDialog = false
                        preferredBatchForDist = null
                    }
                )
            }
        )
    }
}

@Composable
private fun ConfigureBoothPaperRollDialog(
    booth: BoothEntity,
    existingConfig: BoothPaperRollConfigEntity?,
    onDismiss: () -> Unit,
    onSave: (assignedRolls: Int, widthCm: Double, lengthCm: Double, minRolls: Double, resetConsumed: Boolean) -> Unit
) {
    var rollsQtyText by remember(booth.id) {
        mutableStateOf((existingConfig?.assignedRollsCount?.takeIf { it > 0 } ?: 10).toString())
    }
    var widthCmText by remember(booth.id) {
        mutableStateOf("%.1f".format(Locale.US, existingConfig?.rollWidthCm ?: 5.8))
    }
    var lengthCmText by remember(booth.id) {
        mutableStateOf("%.0f".format(Locale.US, existingConfig?.rollLengthCm ?: 3000.0))
    }
    var minRollsText by remember(booth.id) {
        mutableStateOf("%.1f".format(Locale.US, existingConfig?.minRollsThreshold ?: 2.0))
    }
    var resetCounter by remember(booth.id) { mutableStateOf(existingConfig == null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedRolls = rollsQtyText.trim().toIntOrNull() ?: 0
    val parsedWidth = widthCmText.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
    val parsedLength = lengthCmText.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
    val totalCmPreview = (parsedRolls.coerceAtLeast(0) * parsedLength.coerceAtLeast(0.0))

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = ImperialTeal) },
        title = {
            Column {
                Text("Declarar Rollos de Papel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "${booth.name} (${booth.displayBoothCode})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Formatos rápidos de rollo térmico (en cm):",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(
                        onClick = { widthCmText = "5.8"; lengthCmText = "1500" },
                        label = { Text("5.8×1500cm", maxLines = 1) }
                    )
                    AssistChip(
                        onClick = { widthCmText = "5.8"; lengthCmText = "3000" },
                        label = { Text("5.8×3000cm", maxLines = 1) }
                    )
                    AssistChip(
                        onClick = { widthCmText = "8.0"; lengthCmText = "3000" },
                        label = { Text("8.0×3000cm", maxLines = 1) }
                    )
                }

                OutlinedTextField(
                    value = rollsQtyText,
                    onValueChange = { rollsQtyText = it.filter { ch -> ch.isDigit() }; validationError = null },
                    label = { Text("Cantidad de Rollos Asignados") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("paper_rolls_qty_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthCmText,
                        onValueChange = { widthCmText = it; validationError = null },
                        label = { Text("Ancho (cm)") },
                        placeholder = { Text("5.8") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("paper_rolls_width_cm_input")
                    )
                    OutlinedTextField(
                        value = lengthCmText,
                        onValueChange = { lengthCmText = it; validationError = null },
                        label = { Text("Largo/rollo (cm)") },
                        placeholder = { Text("3000") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1.3f).testTag("paper_rolls_length_cm_input")
                    )
                }

                OutlinedTextField(
                    value = minRollsText,
                    onValueChange = { minRollsText = it; validationError = null },
                    label = { Text("Cantidad de Rollos Mínimo (Alerta)") },
                    supportingText = {
                        Text("Al llegar a este mínimo se envía notificación de emergencia inmediata al Administrador.")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("paper_rolls_min_threshold_input")
                )

                if (totalCmPreview > 0.0) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Capacidad total declarada: ${"%.0f".format(totalCmPreview)} cm (${"%.1f".format(totalCmPreview / 100.0)} metros) • Rollo ${"%.1f".format(parsedWidth)} cm ancho",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (existingConfig != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Reiniciar consumo acumulado (${"%.1f".format(existingConfig.totalConsumedCm)} cm → 0)",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = resetCounter,
                            onCheckedChange = { resetCounter = it },
                            modifier = Modifier.testTag("paper_rolls_reset_counter_switch")
                        )
                    }
                }

                validationError?.let { err ->
                    Text(err, style = MaterialTheme.typography.labelSmall, color = RiskRed, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = rollsQtyText.trim().toIntOrNull()
                    val w = widthCmText.replace(',', '.').trim().toDoubleOrNull()
                    val l = lengthCmText.replace(',', '.').trim().toDoubleOrNull()
                    val min = minRollsText.replace(',', '.').trim().toDoubleOrNull()
                    when {
                        qty == null || qty <= 0 -> validationError = "Ingrese una cantidad de rollos válida (> 0)."
                        w == null || w < 3.0 || w > 15.0 -> validationError = "El ancho debe estar entre 3.0 y 15.0 cm."
                        l == null || l < 50.0 -> validationError = "El largo por rollo debe ser al menos 50 cm."
                        min == null || min < 0.0 || min > qty.toDouble() ->
                            validationError = "El mínimo de rollos debe estar entre 0 y $qty."
                        else -> onSave(qty, w, l, min, resetCounter)
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("save_paper_rolls_config_btn")
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun RestockBoothPaperRollDialog(
    booth: BoothEntity,
    config: BoothPaperRollConfigEntity,
    onDismiss: () -> Unit,
    onConfirm: (addedRolls: Int) -> Unit
) {
    var addRollsText by remember(booth.id) { mutableStateOf("5") }
    val addQty = addRollsText.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
    val currentRemCm = (config.totalAssignedCm - config.totalConsumedCm).coerceAtLeast(0.0)
    val currentRemRolls = if (config.rollLengthCm > 0.0) currentRemCm / config.rollLengthCm else 0.0
    val newRemRolls = currentRemRolls + addQty

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.AddShoppingCart, contentDescription = null, tint = ImperialTeal) },
        title = { Text("Reabastecer Rollos • ${booth.name}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Saldo actual: ${"%.2f".format(currentRemRolls)} rollos (${"%.1f".format(currentRemCm)} cm) • Dimensión: ${"%.1f".format(config.rollWidthCm)}×${"%.0f".format(config.rollLengthCm)} cm.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = addRollsText,
                    onValueChange = { addRollsText = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Cantidad de Rollos a Suministrar") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("restock_paper_rolls_qty_input")
                )
                if (addQty > 0) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Nuevo saldo disponible: ${"%.2f".format(newRemRolls)} rollos (+${"%.0f".format(addQty * config.rollLengthCm)} cm)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = RiskGreen,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (addQty > 0) onConfirm(addQty) },
                enabled = addQty > 0,
                modifier = Modifier.heightIn(min = 48.dp).testTag("confirm_restock_paper_rolls_btn")
            ) {
                Text("Confirmar Reabastecimiento")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun BoothPaperConsumptionHistoryDialog(
    booth: BoothEntity,
    status: BoothPaperStatus?,
    logs: List<PaperRollConsumptionLogEntity>,
    onDismiss: () -> Unit
) {
    val dtFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.History, contentDescription = null, tint = ImperialTeal) },
        title = {
            Column {
                Text("Consumo Detallado de Papel", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("${booth.name} (${booth.displayBoothCode})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (status != null && status.isConfigured) {
                    Text(
                        text = "Consumido: ${"%.1f".format(status.totalConsumedCm)} cm • Disponible: ${"%.2f".format(status.remainingRolls)} rollos (${"%.1f".format(status.remainingCm)} cm)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (status.isAtOrBelowMinimum) RiskRed else ImperialTeal
                    )
                }
                if (logs.isEmpty()) {
                    Text(
                        text = "Aún no se han registrado impresiones físicas en este puesto.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(logs.take(50), key = { it.id }) { log ->
                            Surface(
                                color = if (log.triggeredEmergencyAlert) RiskRedContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = log.description.ifBlank { log.documentType },
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${dtFmt.format(Date(log.createdAt))} • ${log.sellerName} • Saldo: ${"%.2f".format(log.remainingRollsAfter)} rollos",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${"%.1f".format(log.printedCm)} cm",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (log.triggeredEmergencyAlert) RiskRed else ImperialTeal
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cerrar")
            }
        }
    )
}

/**
 * Real-time thermal paper consumption & print log widget shown inside the Sales department
 * (Impresora section), reflecting rolls declared by the Administrator and every physical ticket/report printed.
 */
@Composable
fun SellerBoothPaperConsumptionCard(
    booth: BoothEntity?,
    config: BoothPaperRollConfigEntity?,
    logs: List<PaperRollConsumptionLogEntity>
) {
    if (booth == null) return
    val status = remember(booth.id, booth.name, config, logs) {
        PaperRollConsumptionEngine.computeBoothPaperStatus(
            boothId = booth.id,
            boothName = booth.name,
            config = config,
            logs = logs
        )
    }
    val recentLogs = remember(logs, booth.id) { logs.filter { it.boothId == booth.id }.take(5) }
    val dtFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val accent = when (status.level) {
        PaperRollStockLevel.DEPLETED, PaperRollStockLevel.EMERGENCY_MINIMUM -> RiskRed
        PaperRollStockLevel.WARNING_LOW -> RiskAmber
        PaperRollStockLevel.OPTIMAL -> RiskGreen
        PaperRollStockLevel.UNCONFIGURED -> ImperialTeal
    }

    ElevatedCard(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (status.isAtOrBelowMinimum) RiskRedContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_paper_consumption_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                    Icon(
                        imageVector = if (status.isAtOrBelowMinimum) Icons.Default.WarningAmber else Icons.Default.ReceiptLong,
                        contentDescription = "Consumo de papel del puesto",
                        tint = accent
                    )
                    Column {
                        Text(
                            text = "Consumo de Rollo de Papel",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Puesto: ${booth.name}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = accent.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = status.level.labelEs,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (status.isConfigured) {
                LinearProgressIndicator(
                    progress = { status.remainingPercent.toFloat().coerceIn(0f, 1f) },
                    color = accent,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().height(7.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Restante: ${"%.2f".format(status.remainingRolls)} rollos (${"%.1f".format(status.remainingCm)} cm)",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.Bold,
                        color = accent
                    )
                    Text(
                        text = "Mínimo: ${"%.2f".format(status.minRollsThreshold)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Asignados por Admin: ${status.assignedRollsCount} rollo(s) de ${"%.1f".format(status.rollWidthCm)}×${"%.0f".format(status.rollLengthCm)} cm • Impreso: ${"%.1f".format(status.totalConsumedCm)} cm (${status.printedTicketsCount} boletos, ${status.printedReportsCount} reportes).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (status.isAtOrBelowMinimum) {
                    val alertHeader = notificationHeaderColor(SystemNotificationKind.ALERT)
                    val onAlertHeader = panelHeaderContentColor(alertHeader)
                    Surface(
                        color = alertHeader,
                        border = BorderStroke(1.5.dp, alertHeader),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Notificación de emergencia enviada al Administrador para abastecer nuevos rollos. Puede continuar vendiendo sin interrupción.",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = onAlertHeader,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                        )
                    }
                }
            } else {
                Text(
                    text = "Consumo registrado en este puesto: ${"%.1f".format(status.totalConsumedCm)} cm (${status.totalPrintEventsCount} impresiones). Pendiente de que el Administrador declare los rollos y dimensiones en cm.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (recentLogs.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Últimas impresiones registradas (en cm):",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                recentLogs.forEach { log ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${dtFmt.format(Date(log.createdAt))} • ${log.description.ifBlank { log.documentType }}",
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${"%.1f".format(log.printedCm)} cm",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = ImperialTeal
                        )
                    }
                }
            }
        }
    }
}
