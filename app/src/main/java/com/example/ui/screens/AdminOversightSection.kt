package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel

/**
 * Dedicated Administrator Management & Oversight Section for Management (Gerencia) and Business Owner (Dueño).
 * Displays each Administrator's assigned official raffle, booth/seller 1:1 quota utilization,
 * deductible operational expense %, supervised booths, assigned sellers, live collections & commissions,
 * quota/expense editing, access revocation, External SaaS tenant suspension, and Owner-only 2FA deletion.
 */
fun LazyListScope.adminOversightItems(
    uiState: MainUiState,
    isOwner: Boolean,
    classificationFilter: Boolean?,
    onClassificationFilterChange: (Boolean?) -> Unit,
    onCreateAdminClick: () -> Unit,
    onInspectAdmin: (UserEntity) -> Unit,
    onEditAdminQuota: (UserEntity) -> Unit,
    onToggleAdminAccess: (UserEntity, Boolean) -> Unit,
    onToggleExternalTenant: (tenantId: String, companyLabel: String, active: Boolean) -> Unit,
    onOwnerEditAdmin: (UserEntity) -> Unit,
    onOwnerDeleteAdmin: (UserEntity) -> Unit
) {
    val allAdmins = uiState.users.filter { it.roleEnum == UserRole.ADMINISTRATOR }
    val filteredAdmins = allAdmins.filter { admin ->
        classificationFilter == null || admin.isExternalRental == classificationFilter
    }
    val tenantMap = uiState.tenants.associateBy { it.tenantId }
    val validTickets = uiState.tickets.filter { !it.isVoided }
    val totalManagedBooths = uiState.booths.count { b -> allAdmins.any { it.id == b.adminId } }
    val totalAdminSales = validTickets.filter { t ->
        uiState.booths.any { it.id == t.boothId && allAdmins.any { a -> a.id == it.adminId } }
    }.sumOf { it.amount }

    item {
        SectionHeader(
            title = "Supervisión de Administradores",
            subtitle = "Cuotas 1:1 de puestos/vendedores, % gastos deducibles, recaudación en vivo y control SaaS",
            action = {
                Button(
                    onClick = onCreateAdminClick,
                    colors = createActionButtonColors(),
                    modifier = Modifier.testTag("admin_oversight_create_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Admin")
                }
            }
        )
    }

    // Executive KPI Strip
    item {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatMetricCard(
                title = "Administradores",
                value = "${allAdmins.size}",
                subtitle = "${allAdmins.count { !it.isExternalRental }} Int • ${allAdmins.count { it.isExternalRental }} SaaS Ext",
                icon = Icons.Default.SupervisorAccount,
                accentColor = ImperialTeal,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                title = "Recaudación Red",
                value = formatMoney(totalAdminSales),
                subtitle = "$totalManagedBooths puestos supervisados",
                icon = Icons.Default.AccountBalanceWallet,
                accentColor = RiskGreen,
                modifier = Modifier.weight(1f)
            )
        }
    }

    // Classification Filter Chips
    item {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                FilterChip(
                    selected = classificationFilter == null,
                    onClick = { onClassificationFilterChange(null) },
                    label = { Text("Todos (${allAdmins.size})") },
                    modifier = Modifier.testTag("admin_filter_all")
                )
            }
            item {
                FilterChip(
                    selected = classificationFilter == false,
                    onClick = { onClassificationFilterChange(if (classificationFilter == false) null else false) },
                    label = { Text("Internos (${allAdmins.count { !it.isExternalRental }})") },
                    modifier = Modifier.testTag("admin_filter_internal")
                )
            }
            item {
                FilterChip(
                    selected = classificationFilter == true,
                    onClick = { onClassificationFilterChange(if (classificationFilter == true) null else true) },
                    label = { Text("Externos / Renta (${allAdmins.count { it.isExternalRental }})") },
                    modifier = Modifier.testTag("admin_filter_external")
                )
            }
        }
    }

    if (filteredAdmins.isEmpty()) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No hay Administradores registrados en esta categoría.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    } else {
        items(filteredAdmins, key = { it.id }) { admin ->
            val supervisedBooths = uiState.booths.filter { it.adminId == admin.id }
            val supervisedBoothIds = supervisedBooths.map { it.id }.toSet()
            val assignedRegularSellers = uiState.users.filter {
                it.roleEnum == UserRole.SELLER && (it.administratorId == admin.id || it.createdByUserId == admin.id)
            }
            val assignedRotators = uiState.users.filter {
                it.roleEnum == UserRole.ROTATOR && (it.administratorId == admin.id || it.createdByUserId == admin.id)
            }
            val assignedSellers = assignedRegularSellers + assignedRotators
            val adminTickets = validTickets.filter { it.boothId in supervisedBoothIds }
            val grossCollections = adminTickets.sumOf { it.amount }
            val accruedComp = if (admin.compEnum == CompensationType.PERCENTAGE) {
                grossCollections * (admin.commissionPct / 100.0)
            } else {
                if (admin.monthlyFixedSalary > 0.0) admin.monthlyFixedSalary else (admin.dailyWage * 30.0)
            }
            val maxDeductibleOpExpense = grossCollections * (admin.operationalExpensePct / 100.0)
            val tenant = tenantMap[admin.tenantId]
            val tenantActive = tenant?.isActive ?: true

            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_oversight_card_${admin.username}")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Header: Identity + Classification + Status
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = admin.fullName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "@${admin.username} • Cédula: ${admin.idNumber.ifBlank { "N/A" }} • ${if (admin.isActive) "Activo" else "SUSPENDIDO"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (admin.isActive) RiskGreen else RiskRed
                            )
                            if (admin.whatsappContact.isNotBlank()) {
                                Text(
                                    text = "WhatsApp: ${admin.whatsappContact}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Rifa Oficial: ${admin.assignedRaffleName.ifBlank { "Sin asignar" }}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ClassificationBadge(
                                isExternal = admin.isExternalRental,
                                companyName = admin.externalCompanyName
                            )
                            AdminCompensationChip(
                                compType = admin.compEnum,
                                modifier = Modifier.testTag("admin_oversight_comp_${admin.username}")
                            )
                            if (admin.isExternalRental) {
                                Surface(
                                    color = if (tenantActive) RiskGreenContainer else RiskRedContainer,
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = if (tenantActive) "ENTORNO ACTIVO" else "ENTORNO SUSPENDIDO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (tenantActive) RiskGreen else RiskRed,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Quota & Expense Telemetry Surface
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Puestos: ${supervisedBooths.size}/${admin.maxBoothQuota}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Vendedores: ${assignedRegularSellers.size}/${admin.maxBoothQuota}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Rotadores: ${assignedRotators.size}/${admin.maxRotatorsQuota}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ImperialTeal
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                Text(
                                    text = "Gastos Op: ${admin.operationalExpensePct}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BurnishedGold,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Recaudación Bruta", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        formatMoney(grossCollections),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = ImperialTeal
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        if (admin.compEnum == CompensationType.PERCENTAGE) "Comisión (${admin.commissionPct}%)" else "Salario Mensual Fijo",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        formatMoney(accruedComp),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = RiskGreen
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Tope Gasto Op.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        formatMoney(maxDeductibleOpExpense),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = BurnishedGold
                                    )
                                }
                            }
                        }
                    }

                    // Supervised Booths & Assigned Sellers Summary
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Puestos (${supervisedBooths.size}): " + if (supervisedBooths.isEmpty()) {
                                "Sin puestos creados"
                            } else {
                                supervisedBooths.joinToString(", ") { b ->
                                    "${b.name}${if (b.isSuspended) " [Susp]" else ""}"
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Vendedores/Rotadores (${assignedSellers.size}): " + if (assignedSellers.isEmpty()) {
                                "Sin personal vinculado"
                            } else {
                                assignedSellers.joinToString(", ") { s ->
                                    "${s.fullName} (${s.roleEnum.labelEs})"
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Primary Actions Row (Management & Owner)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onInspectAdmin(admin) },
                            modifier = Modifier.weight(1f).testTag("admin_oversight_profile_${admin.username}")
                        ) {
                            Text("Perfil", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = { onEditAdminQuota(admin) },
                            modifier = Modifier.weight(1f).testTag("admin_oversight_quota_${admin.username}")
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Cuota/%", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { onToggleAdminAccess(admin, !admin.isActive) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).testTag("admin_oversight_access_${admin.username}")
                        ) {
                            Text(if (admin.isActive) "Suspender" else "Activar", maxLines = 1)
                        }
                    }

                    // Secondary Row: External Tenant Isolation Control & Owner-Only 2FA Actions
                    if (admin.isExternalRental || isOwner) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (admin.isExternalRental) {
                                OutlinedButton(
                                    onClick = {
                                        onToggleExternalTenant(
                                            admin.tenantId,
                                            admin.externalCompanyName.ifBlank { admin.fullName },
                                            !tenantActive
                                        )
                                    },
                                    border = BorderStroke(1.dp, if (tenantActive) RiskAmber else RiskGreen),
                                    modifier = Modifier.weight(1f).testTag("admin_oversight_tenant_${admin.username}")
                                ) {
                                    Icon(
                                        imageVector = if (tenantActive) Icons.Default.DomainDisabled else Icons.Default.DomainVerification,
                                        contentDescription = null,
                                        tint = if (tenantActive) RiskAmber else RiskGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = if (tenantActive) "Susp. SaaS" else "React. SaaS",
                                        color = if (tenantActive) RiskAmber else RiskGreen,
                                        maxLines = 1
                                    )
                                }
                            }
                            if (isOwner) {
                                FilledTonalButton(
                                    onClick = { onOwnerEditAdmin(admin) },
                                    modifier = Modifier.weight(1f).testTag("admin_oversight_owner_edit_${admin.username}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Editar 2FA", maxLines = 1)
                                }
                                IconButton(
                                    onClick = { onOwnerDeleteAdmin(admin) },
                                    modifier = Modifier.testTag("admin_oversight_delete_${admin.username}")
                                ) {
                                    Icon(
                                        Icons.Default.DeleteForever,
                                        contentDescription = "Eliminar Administrador (Dueño 2FA)",
                                        tint = RiskRed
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

/**
 * Immutable chronological movement & modification audit dialog for a specific Booth (Puesto de Venta).
 */
@Composable
fun BoothMovementAuditDialog(
    booth: BoothEntity,
    auditLogs: List<AuditLogEntity>,
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
    val boothLogs = remember(booth.id, auditLogs) {
        auditLogs.filter { it.entityType == "BOOTH" && it.entityId == booth.id }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = "Historial de movimientos del puesto",
                tint = ImperialTeal
            )
        },
        title = {
            Column {
                Text("Bitácora del Puesto", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${booth.name} • ${booth.raffleName.ifBlank { "Rifa Oficial" }}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            if (boothLogs.isEmpty()) {
                Text(
                    text = "Aún no se registran movimientos de auditoría para este puesto.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    boothLogs.forEach { log ->
                        val decryptedDetails = remember(log.id, log.detailsEnc) {
                            viewModel.decryptField(log.detailsEnc)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = log.action,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = ImperialTeal
                                    )
                                    Text(
                                        text = formatTimestampEs(log.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = decryptedDetails,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Text(
                                    text = "Responsable: ${log.actorName} (${log.actorRole}) • Hash: ${log.integrityHash.take(10)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("booth_history_close_btn")
            ) {
                Text("Cerrar")
            }
        }
    )
}
