package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AdminPaperRollAssignmentEntity
import com.example.data.local.CompensationType
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.data.repository.PaperRollConsumptionEngine
import com.example.ui.components.ClassificationBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Departamento de Caja — Asignación de Rollos Térmicos a Administradores (solo Salario Fijo)
 * y evaluación del costo real de consumo dentro de Gastos Operativos Corporativos Internos.
 * Regla: Los Administradores por Comisión por venta no reciben rollos desde Caja porque su
 * comisión ya cubre gastos operativos (renta, rollos, marcadores).
 */
fun LazyListScope.cajaAdminPaperRollsSectionItems(
    uiState: MainUiState,
    canAssign: Boolean,
    onOpenAssignDialog: (preselectedAdmin: UserEntity?) -> Unit
) {
    val allAdmins = uiState.scopedUsers
        .filter { it.roleEnum == UserRole.ADMINISTRATOR }
        .sortedWith(
            compareBy<UserEntity> { it.compEnum == CompensationType.PERCENTAGE }
                .thenBy { it.isExternalRental }
                .thenBy { it.fullName }
        )
    val eligibleFixedAdmins = allAdmins.filter { it.compEnum != CompensationType.PERCENTAGE }
    val commissionAdminsCount = allAdmins.count { it.compEnum == CompensationType.PERCENTAGE }

    val corporateSummary = PaperRollConsumptionEngine.computeCorporateInternalPaperCostSummary(
        users = uiState.scopedUsers,
        booths = uiState.scopedBooths,
        boothConfigs = uiState.scopedBoothPaperRollConfigs,
        assignments = uiState.scopedAdminPaperRollAssignments,
        distributions = uiState.scopedAdminPaperRollDistributions
    )

    val allAdminSummaries = allAdmins.map { admin ->
        PaperRollConsumptionEngine.computeAdminPaperStockSummary(
            adminId = admin.id,
            adminName = admin.fullName,
            isExternalAdmin = admin.isExternalRental,
            assignments = uiState.scopedAdminPaperRollAssignments,
            distributions = uiState.scopedAdminPaperRollDistributions,
            booths = uiState.scopedBooths,
            boothConfigs = uiState.scopedBoothPaperRollConfigs
        )
    }

    item(key = "caja_admin_rolls_header") {
        SectionHeader(
            title = "Rollos Asignados a Administradores",
            subtitle = "Asigne rollos a Administradores de Salario Fijo para evaluar gastos operativos internos",
            action = if (canAssign && allAdmins.isNotEmpty()) {
                {
                    Button(
                        onClick = { onOpenAssignDialog(null) },
                        enabled = eligibleFixedAdmins.isNotEmpty(),
                        colors = com.example.ui.components.createActionButtonColors(),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("caja_assign_rolls_to_admin_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Asignar Rollos")
                    }
                }
            } else null
        )
    }

    if (commissionAdminsCount > 0) {
        item(key = "caja_commission_admin_rolls_rule_banner") {
            Surface(
                color = RiskAmberContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.2.dp, RiskAmber),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("caja_commission_admin_rolls_rule_banner")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        tint = RiskRed,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Regla Operativa: Administradores por Comisión por venta",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = DeepInkText
                        )
                        Text(
                            text = "Caja no puede asignar rollos a Administradores por Comisión ($commissionAdminsCount), ya que su comisión cubre gastos operativos (renta, rollos, marcadores). Ellos agregan sus propios rollos internos desde su pantalla de Rollos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepInkText.copy(alpha = 0.88f)
                        )
                    }
                }
            }
        }
    }

    // Corporate Internal Operating Cost Evaluation Panel
    item(key = "caja_corporate_internal_paper_cost_panel") {
        SystemTitledPanel(
            title = "Evaluación de Consumo • Gastos Operativos Corporativos Internos",
            subtitle = "Cálculo real basado en consumo impreso (cm/rollo) y costo unitario asignado por Caja a Administradores Internos de Salario Fijo",
            icon = Icons.Default.Assessment,
            headerColor = ImperialTeal,
            modifier = Modifier.testTag("caja_corporate_internal_paper_cost_panel")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatMetricCard(
                    title = "Gasto Real Consumido",
                    value = formatMoney(corporateSummary.totalConsumedPaperCost),
                    subtitle = "${"%.2f".format(corporateSummary.totalConsumedRolls)} rollos impresos",
                    icon = Icons.Default.LocalFireDepartment,
                    accentColor = BurnishedGold,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    title = "Inventario Asignado",
                    value = formatMoney(corporateSummary.totalAssignedInventoryCost),
                    subtitle = "${corporateSummary.totalAssignedRolls} rollos (Prom. ${formatMoney(corporateSummary.averageUnitCostPerRoll)})",
                    icon = Icons.Default.Inventory2,
                    accentColor = ImperialTeal,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("En Stock de Admins", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${corporateSummary.totalInAdminStockRolls} rollos (${formatMoney(corporateSummary.totalInAdminStockCost)})",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                        color = InfoBlue
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Distribuidos a Puestos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${corporateSummary.totalDistributedRolls} rollos (${formatMoney(corporateSummary.totalDistributedCost)})",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                        color = RiskGreen
                    )
                }
            }
        }
    }

    // Per-Administrator Roll Inventory & Consumption Breakdown
    if (allAdmins.isEmpty()) {
        item(key = "caja_no_admins_for_rolls") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No hay Administradores registrados en la empresa para asignar rollos de papel térmico.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }
    } else {
        item(key = "caja_admin_rolls_list_title") {
            Text(
                text = "Saldo y Consumo de Rollos por Administrador (${allAdmins.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        items(allAdminSummaries, key = { "caja_admin_stock_${it.adminId}" }) { summary ->
            val targetAdmin = allAdmins.firstOrNull { it.id == summary.adminId }
            val isCommissionAdmin = targetAdmin?.compEnum == CompensationType.PERCENTAGE
            val panelColor = when {
                isCommissionAdmin -> BurnishedGold
                summary.isExternalAdmin -> RestrictedPurple
                else -> ImperialTeal
            }
            val baseRoleDesc = if (summary.isExternalAdmin) "Administrador Externo / Renta" else "Administrador Corporativo Interno"
            val compDesc = if (isCommissionAdmin) {
                "Comisión por venta (${"%.1f".format(targetAdmin?.commissionPct ?: 0.0)}%)"
            } else {
                "Salario Fijo"
            }
            SystemTitledPanel(
                title = summary.adminName,
                subtitle = "$baseRoleDesc • $compDesc",
                icon = Icons.Default.ManageAccounts,
                headerColor = panelColor,
                headerTrailing = { _ ->
                    ClassificationBadge(isExternal = summary.isExternalAdmin)
                },
                modifier = Modifier.testTag("caja_admin_roll_summary_card_${summary.adminId}")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    AdminRollMiniMetric(
                        label = if (isCommissionAdmin) "Propios" else "Asignados",
                        value = "${summary.totalAssignedRolls}",
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    AdminRollMiniMetric(
                        label = "Distribuidos",
                        value = "${summary.totalDistributedRolls}",
                        color = RiskGreen
                    )
                    AdminRollMiniMetric(
                        label = "Por Distribuir",
                        value = "${summary.availableRollsToDistribute}",
                        color = if (summary.availableRollsToDistribute > 0) InfoBlue else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AdminRollMiniMetric(
                        label = "Costo/Rollo",
                        value = formatMoney(summary.weightedAvgUnitCost),
                        color = BurnishedGold
                    )
                }
                HorizontalDivider()
                if (isCommissionAdmin) {
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.65f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_assign_rolls_denied_badge_${summary.adminId}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Asignación de rollos denegada",
                                tint = RiskRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Asignación por Caja denegada (Comisión por venta)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                                Text(
                                    text = "Su comisión cubre gastos operativos (renta, rollos, marcadores). Este Administrador gestiona y agrega sus propios rollos internos.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Consumo real en puestos: ${"%.2f".format(summary.actualConsumedRollsInBooths)} rollos",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Costo consumido: ${formatMoney(summary.actualConsumedCostInBooths)} • Stock restante: ${formatMoney(summary.remainingStockCost)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = if (summary.isExternalAdmin) RestrictedPurple else BurnishedGold
                            )
                        }
                        if (canAssign && targetAdmin != null) {
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = { onOpenAssignDialog(targetAdmin) },
                                colors = com.example.ui.components.createActionButtonColors(),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("caja_assign_rolls_btn_${summary.adminId}")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Asignar")
                            }
                        }
                    }
                }
            }
        }
    }

    // Recent Assignment Batches from Caja (and Admin Internal Stock)
    val recentAssignments = uiState.scopedAdminPaperRollAssignments
    if (recentAssignments.isNotEmpty()) {
        item(key = "caja_recent_roll_assignments_header") {
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Historial de Lotes de Rollos (${recentAssignments.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        items(recentAssignments.take(25), key = { "caja_batch_${it.id}" }) { batch ->
            AdminPaperAssignmentBatchCard(batch = batch)
        }
    }
}

@Composable
private fun AdminRollMiniMetric(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold
            ),
            color = color
        )
    }
}

@Composable
private fun AdminPaperAssignmentBatchCard(batch: AdminPaperRollAssignmentEntity) {
    val ts = remember(batch.createdAt) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(Date(batch.createdAt))
    }
    val remaining = batch.remainingRollsToDistribute
    OutlinedCard(
        border = BorderStroke(
            1.2.dp,
            if (remaining > 0) ImperialTeal.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_assignment_batch_${batch.id.take(8)}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${batch.adminName} • ${batch.quantityRolls} rollo(s)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${batch.paperTypeDetail} (${"%.1f".format(batch.rollWidthCm)}×${"%.0f".format(batch.rollLengthCm)} cm)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = if (remaining > 0) RiskGreenContainer else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (remaining > 0) "$remaining disp." else "Distribuido",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (remaining > 0) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Costo/rollo: ${formatMoney(batch.unitCostPerRoll)} • Total: ${formatMoney(batch.totalCost)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.Bold,
                    color = BurnishedGold
                )
                Text(
                    text = ts,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            val isSelfRegistered = batch.assignedByRole == UserRole.ADMINISTRATOR.name
            Text(
                text = "${if (isSelfRegistered) "Ingreso interno por Admin (Comisión):" else "Asignado por"} ${batch.assignedByName} • Distribuidos a puestos: ${batch.distributedRolls}/${batch.quantityRolls}${if (batch.notes.isNotBlank()) " • ${batch.notes}" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Dialog in Caja department to assign thermal paper roll quantities, dimensions, technical details,
 * and unit cost per roll to an eligible Fixed-Salary Administrator.
 * Commission-based Administrators (Comisión por venta) are explicitly blocked.
 */
@Composable
fun AssignPaperRollsToAdminDialog(
    admins: List<UserEntity>,
    preselectedAdmin: UserEntity?,
    onDismiss: () -> Unit,
    onConfirm: (
        targetAdmin: UserEntity,
        quantityRolls: Int,
        rollWidthCm: Double,
        rollLengthCm: Double,
        unitCostPerRoll: Double,
        paperTypeDetail: String,
        notes: String
    ) -> Unit
) {
    val sortedAdmins = remember(admins) {
        admins.sortedWith(
            compareBy<UserEntity> { it.compEnum == CompensationType.PERCENTAGE }
                .thenBy { it.isExternalRental }
                .thenBy { it.fullName }
        )
    }
    val eligibleAdmins = remember(sortedAdmins) {
        sortedAdmins.filter { it.compEnum != CompensationType.PERCENTAGE }
    }
    var selectedAdminId by remember(preselectedAdmin?.id, eligibleAdmins) {
        val validPreselected = preselectedAdmin?.takeIf { it.compEnum != CompensationType.PERCENTAGE }
        mutableStateOf(validPreselected?.id ?: eligibleAdmins.firstOrNull()?.id ?: "")
    }
    var qtyText by remember { mutableStateOf("20") }
    var widthText by remember { mutableStateOf("5.8") }
    var lengthText by remember { mutableStateOf("3000") }
    var unitCostText by remember { mutableStateOf("25.00") }
    var detailText by remember { mutableStateOf("Papel Térmico 58mm Alta Densidad") }
    var notesText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val selectedAdmin = eligibleAdmins.firstOrNull { it.id == selectedAdminId }
    val parsedQty = qtyText.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
    val parsedWidth = widthText.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
    val parsedLength = lengthText.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
    val parsedUnitCost = unitCostText.replace(',', '.').trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val totalCostPreview = parsedQty * parsedUnitCost
    val totalMetersPreview = (parsedQty * parsedLength) / 100.0

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = ImperialTeal) },
        title = {
            Column {
                Text("Asignar Rollos a Administrador", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Solo Administradores de Salario Fijo • Comisión por venta denegada",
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
                if (eligibleAdmins.isEmpty()) {
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.2.dp, RiskRed),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_assign_rolls_no_eligible_admins_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, tint = RiskRed, modifier = Modifier.size(18.dp))
                            Text(
                                text = "No hay Administradores de Salario Fijo disponibles. Los Administradores por Comisión cubren renta, rollos y marcadores con su propia comisión.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Text(
                    text = "Seleccione el Administrador destino:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    sortedAdmins.forEach { admin ->
                        val isCommissionDenied = admin.compEnum == CompensationType.PERCENTAGE
                        val isSel = !isCommissionDenied && admin.id == selectedAdminId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = when {
                                isCommissionDenied -> RiskRedContainer.copy(alpha = 0.32f)
                                isSel -> ImperialTeal.copy(alpha = 0.14f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                width = if (isSel) 1.6.dp else 1.dp,
                                color = when {
                                    isCommissionDenied -> RiskRed.copy(alpha = 0.55f)
                                    isSel -> ImperialTeal
                                    else -> MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .let { mod ->
                                    if (isCommissionDenied) mod
                                    else mod.clickable { selectedAdminId = admin.id; validationError = null }
                                }
                                .testTag(
                                    if (isCommissionDenied) "assign_rolls_denied_admin_${admin.id}"
                                    else "assign_rolls_select_admin_${admin.id}"
                                )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isCommissionDenied) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = "Denegado por comisión",
                                            tint = RiskRed,
                                            modifier = Modifier
                                                .padding(horizontal = 10.dp)
                                                .size(20.dp)
                                        )
                                    } else {
                                        RadioButton(
                                            selected = isSel,
                                            onClick = { selectedAdminId = admin.id; validationError = null }
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = admin.fullName,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isCommissionDenied) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = if (isCommissionDenied) {
                                                "Denegado • Comisión ${"%.1f".format(admin.commissionPct)}% (cubre renta, rollos y marcadores)"
                                            } else {
                                                "${admin.username} • Salario Fijo"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isCommissionDenied) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                ClassificationBadge(isExternal = admin.isExternalRental)
                            }
                        }
                    }
                }

                Text(
                    text = "Formatos rápidos de rollo térmico:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(
                        onClick = { widthText = "5.8"; lengthText = "1500"; detailText = "Papel Térmico 58mm × 15m" },
                        label = { Text("5.8×1500cm", maxLines = 1) }
                    )
                    AssistChip(
                        onClick = { widthText = "5.8"; lengthText = "3000"; detailText = "Papel Térmico 58mm × 30m" },
                        label = { Text("5.8×3000cm", maxLines = 1) }
                    )
                    AssistChip(
                        onClick = { widthText = "8.0"; lengthText = "3000"; detailText = "Papel Térmico 80mm × 30m" },
                        label = { Text("8.0×3000cm", maxLines = 1) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { ch -> ch.isDigit() }; validationError = null },
                        label = { Text("Cant. Rollos") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("caja_assign_rolls_qty_input")
                    )
                    OutlinedTextField(
                        value = unitCostText,
                        onValueChange = { unitCostText = it; validationError = null },
                        label = { Text("Costo/Rollo (C$)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("caja_assign_rolls_cost_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthText,
                        onValueChange = { widthText = it; validationError = null },
                        label = { Text("Ancho (cm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("caja_assign_rolls_width_input")
                    )
                    OutlinedTextField(
                        value = lengthText,
                        onValueChange = { lengthText = it; validationError = null },
                        label = { Text("Largo/rollo (cm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("caja_assign_rolls_length_input")
                    )
                }

                OutlinedTextField(
                    value = detailText,
                    onValueChange = { detailText = it; validationError = null },
                    label = { Text("Detalle / Especificación del Rollo") },
                    placeholder = { Text("Ej. Térmico 58mm Alta Densidad, Caja #4") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_assign_rolls_detail_input")
                )

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Notas / Ref. Factura (Opcional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_assign_rolls_notes_input")
                )

                if (parsedQty > 0) {
                    Surface(
                        color = BurnishedGoldContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, BurnishedGold),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Costo Total del Lote: ${formatMoney(totalCostPreview)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText
                            )
                            Text(
                                text = "$parsedQty rollos × ${formatMoney(parsedUnitCost)} • Capacidad: ${"%.1f".format(totalMetersPreview)} metros",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.85f)
                            )
                            if (selectedAdmin != null && !selectedAdmin.isExternalRental) {
                                Text(
                                    text = "Se evaluará automáticamente en Gastos Operativos Corporativos Internos conforme se consuma en puestos.",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ImperialTeal
                                )
                            }
                        }
                    }
                }

                validationError?.let { err ->
                    Text(err, style = MaterialTheme.typography.labelSmall, color = RiskRed, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selectedAdmin != null && selectedAdmin.compEnum != CompensationType.PERCENTAGE,
                onClick = {
                    val admin = selectedAdmin
                    val qty = qtyText.trim().toIntOrNull()
                    val w = widthText.replace(',', '.').trim().toDoubleOrNull()
                    val l = lengthText.replace(',', '.').trim().toDoubleOrNull()
                    val cost = unitCostText.replace(',', '.').trim().toDoubleOrNull()
                    when {
                        admin == null -> validationError = "Seleccione un Administrador de Salario Fijo."
                        admin.compEnum == CompensationType.PERCENTAGE ->
                            validationError = "Denegado: no se puede asignar rollos desde Caja a un Administrador por Comisión por venta."
                        qty == null || qty <= 0 -> validationError = "Ingrese una cantidad de rollos mayor que 0."
                        w == null || w < 3.0 || w > 15.0 -> validationError = "El ancho debe estar entre 3.0 y 15.0 cm."
                        l == null || l < 50.0 -> validationError = "El largo por rollo debe ser al menos 50 cm."
                        cost == null || cost < 0.0 -> validationError = "Ingrese un costo por rollo válido (>= 0)."
                        else -> onConfirm(admin, qty, w, l, cost, detailText.trim(), notesText.trim())
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("caja_confirm_assign_rolls_btn")
            ) {
                Text("Confirmar Asignación")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        }
    )
}
