package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.data.repository.HrLiquidationPreview
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * HR -> Liquidación de Contratos:
 * - Acceso 0 ("Liquidar Colaborador"): Buscador por Nombre / Cédula + Categorización por Tipo de Usuario;
 *   al seleccionar un colaborador abre la ventana independiente [HrProcessLiquidationDialog].
 * - Acceso 1 ("Usuarios Liquidados"): Apartado independiente que agrupa toda la información de
 *   colaboradores liquidados y permite generar/imprimir/compartir su Reporte de Liquidación (Recibido).
 */
fun LazyListScope.hrLiquidationItems(
    uiState: MainUiState,
    actor: UserEntity,
    liquidationSubView: Int, // 0 = Liquidar Colaborador, 1 = Usuarios Liquidados
    onSelectLiquidationSubView: (Int) -> Unit,
    activeSearchQuery: String,
    onActiveSearchChange: (String) -> Unit,
    activeRoleFilter: UserRole?,
    onActiveRoleFilterChange: (UserRole?) -> Unit,
    liquidatedSearchQuery: String,
    onLiquidatedSearchChange: (String) -> Unit,
    liquidatedRoleFilter: UserRole?,
    onLiquidatedRoleFilterChange: (UserRole?) -> Unit,
    timeZone: TimeZone,
    onOpenProcessLiquidationWindow: (UserEntity) -> Unit,
    onOpenInvoiceDialog: (HrContractLiquidationEntity) -> Unit
) {
    val activeCandidates = uiState.scopedUsers
        .filter { !it.isLiquidated && it.roleEnum != UserRole.OWNER }
        .sortedBy { it.fullName }
    val allLiquidations = uiState.scopedHrContractLiquidations
    val boothsById = uiState.booths.associateBy { it.id }
    val activeLoansByUserId = uiState.scopedLoans
        .filter { it.statusEnum == ApprovalStatus.APPROVED && it.remainingBalance > 0.01 }
        .groupBy { it.employeeId }

    // Top Independent Access Switcher inside Liquidación
    item(key = "hr_liq_access_switcher") {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ColoredSubmenuChip(
                selected = liquidationSubView == 0,
                onClick = { onSelectLiquidationSubView(0) },
                label = "Liquidar Colaborador (${activeCandidates.size})",
                icon = Icons.Default.Gavel,
                modifier = Modifier.testTag("hr_liq_subtab_process")
            )
            ColoredSubmenuChip(
                selected = liquidationSubView == 1,
                onClick = { onSelectLiquidationSubView(1) },
                label = "Usuarios Liquidados (${allLiquidations.size})",
                icon = Icons.Default.FolderShared,
                modifier = Modifier.testTag("hr_liq_subtab_liquidated")
            )
        }
    }

    if (liquidationSubView == 0) {
        // --- VIEW 0: ACTIVE USERS SEARCH BY NAME/CEDULA + ROLE CATEGORIZATION ---
        item(key = "hr_liq_active_kpi") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HrCompactCountPill(
                    label = "Activos Elegibles",
                    value = "${activeCandidates.size}",
                    accent = InfoBlue,
                    modifier = Modifier.weight(1f)
                )
                HrCompactCountPill(
                    label = "Liquidados",
                    value = "${allLiquidations.size}",
                    accent = RiskRed,
                    modifier = Modifier.weight(1f)
                )
                HrCompactCountPill(
                    label = "Fondo Liq. Caja",
                    value = formatMoney(uiState.systemPrefs.benefitsReserveBalance),
                    accent = RiskGreen,
                    modifier = Modifier.weight(1.3f)
                )
            }
        }

        item(key = "hr_liq_active_search_panel") {
            SystemTitledPanel(
                title = "Buscar Colaborador para Liquidación",
                subtitle = "Busque por Nombre o Cédula, filtre por tipo de usuario y seleccione para abrir la ventana de liquidación",
                icon = Icons.Default.PersonSearch,
                headerColor = RiskAmber,
                bodyPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                bodySpacing = 6.dp
            ) {
                OutlinedTextField(
                    value = activeSearchQuery,
                    onValueChange = onActiveSearchChange,
                    label = { Text("Buscar por Nombre, Cédula o Usuario") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (activeSearchQuery.isNotBlank()) {
                            IconButton(onClick = { onActiveSearchChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_liq_active_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = activeRoleFilter == null,
                        onClick = { onActiveRoleFilterChange(null) },
                        leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Todos (${activeCandidates.size})") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hr_liq_active_role_all")
                    )
                    UserRole.entries.filter { it != UserRole.OWNER }.forEach { role ->
                        val count = activeCandidates.count { it.roleEnum == role }
                        val roleIcon = when (role) {
                            UserRole.SELLER -> Icons.Default.PointOfSale
                            UserRole.ADMINISTRATOR -> Icons.Default.ManageAccounts
                            UserRole.ROTATOR -> Icons.Default.SwapHoriz
                            UserRole.HR -> Icons.Default.Badge
                            UserRole.MANAGEMENT -> Icons.Default.BusinessCenter
                            UserRole.CASHIER -> Icons.Default.AccountBalanceWallet
                            else -> Icons.Default.Person
                        }
                        FilterChip(
                            selected = activeRoleFilter == role,
                            onClick = {
                                onActiveRoleFilterChange(if (activeRoleFilter == role) null else role)
                            },
                            leadingIcon = { Icon(roleIcon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text("${role.labelEs} ($count)") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("hr_liq_active_role_${role.name.lowercase()}")
                        )
                    }
                }
            }
        }

        val filteredActive = activeCandidates.filter { u ->
            val matchesRole = activeRoleFilter == null || u.roleEnum == activeRoleFilter
            val q = activeSearchQuery.trim()
            val matchesQuery = q.isBlank() ||
                u.fullName.contains(q, ignoreCase = true) ||
                u.idNumber.contains(q, ignoreCase = true) ||
                u.username.contains(q, ignoreCase = true) ||
                u.assignedBoothName.contains(q, ignoreCase = true)
            matchesRole && matchesQuery
        }

        if (filteredActive.isEmpty()) {
            item(key = "hr_liq_active_empty") {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (activeCandidates.isEmpty()) {
                            "No hay colaboradores activos elegibles para liquidación."
                        } else {
                            "Ningún colaborador activo coincide con el nombre, cédula o categoría seleccionada."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        } else {
            items(filteredActive, key = { "liq_cand_${it.id}" }) { u ->
                val userLoans = activeLoansByUserId[u.id].orEmpty()
                val loanBalance = userLoans.sumOf { it.remainingBalance }
                val boothLabel = u.assignedBoothName.ifBlank {
                    boothsById[u.assignedBoothId]?.name
                        ?: uiState.booths.firstOrNull { it.assignedSellerId == u.id }?.name
                        ?: "Sin puesto"
                }
                val startDisplay = HrManagementEngine.displayDateOf(u.effectiveStartDateMillis, timeZone)

                OutlinedCard(
                    onClick = { onOpenProcessLiquidationWindow(u) },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_liq_pick_user_${u.username}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = u.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Cédula: ${u.idNumber.ifBlank { "No registrada" }} • @${u.username}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InfoBlue,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            RoleChip(role = u.roleEnum)
                        }

                        Text(
                            text = "${u.compEnum.labelEs} • Puesto: $boothLabel • Inicio: $startDisplay",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (loanBalance > 0.01) {
                                Surface(
                                    color = RiskRed.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.35f))
                                ) {
                                    Text(
                                        text = "Préstamo activo: ${formatMoney(loanBalance)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = RiskRed,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "Sin préstamos activos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskGreen,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            FilledTonalButton(
                                onClick = { onOpenProcessLiquidationWindow(u) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_liq_open_window_${u.username}")
                            ) {
                                Icon(Icons.Default.Gavel, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Gestionar", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    } else {
        // --- VIEW 1: INDEPENDENT ACCESS FOR LIQUIDATED USERS REGISTRY ---
        val totalNetLiquidated = allLiquidations.sumOf { it.netLiquidationTotal }
        val totalLoansDeducted = allLiquidations.sumOf { it.loanDeductionAmount }
        val totalBenefitsPaid = allLiquidations.sumOf {
            it.aguinaldoAmount + it.vacacionesAmount + it.indemnizacionAmount
        }

        item(key = "hr_liquidated_kpi_strip") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HrCompactCountPill(
                    label = "Neto Pagado",
                    value = formatMoney(totalNetLiquidated),
                    accent = RiskGreen,
                    modifier = Modifier.weight(1f)
                )
                HrCompactCountPill(
                    label = "Fondo Liq.",
                    value = formatMoney(totalBenefitsPaid),
                    accent = InfoBlue,
                    modifier = Modifier.weight(1f)
                )
                HrCompactCountPill(
                    label = "Prést. Desc.",
                    value = formatMoney(totalLoansDeducted),
                    accent = RiskRed,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val filteredLiquidations = allLiquidations.filter { rec ->
            val matchesRole = liquidatedRoleFilter == null || rec.roleEnum == liquidatedRoleFilter
            val q = liquidatedSearchQuery.trim()
            val matchesQuery = q.isBlank() ||
                rec.userFullName.contains(q, ignoreCase = true) ||
                rec.username.contains(q, ignoreCase = true) ||
                rec.folioNumber.contains(q, ignoreCase = true) ||
                rec.userIdNumber.contains(q, ignoreCase = true)
            matchesRole && matchesQuery
        }

        item(key = "hr_liquidated_filters") {
            SystemTitledPanel(
                title = "Registro de Usuarios Liquidados (${filteredLiquidations.size}/${allLiquidations.size})",
                subtitle = "Historial completo con reporte imprimible y recibo oficial firmado",
                icon = Icons.Default.PersonOff,
                headerColor = RiskRed,
                bodyPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                bodySpacing = 6.dp
            ) {
                OutlinedTextField(
                    value = liquidatedSearchQuery,
                    onValueChange = onLiquidatedSearchChange,
                    label = { Text("Buscar liquidado por nombre, cédula, usuario o folio") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (liquidatedSearchQuery.isNotBlank()) {
                            IconButton(onClick = { onLiquidatedSearchChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_liquidated_search_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = liquidatedRoleFilter == null,
                        onClick = { onLiquidatedRoleFilterChange(null) },
                        label = { Text("Todos (${allLiquidations.size})") },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    UserRole.entries.filter { it != UserRole.OWNER }.forEach { role ->
                        val count = allLiquidations.count { it.roleEnum == role }
                        FilterChip(
                            selected = liquidatedRoleFilter == role,
                            onClick = { onLiquidatedRoleFilterChange(if (liquidatedRoleFilter == role) null else role) },
                            label = { Text("${role.labelEs} ($count)") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }
        }

        if (filteredLiquidations.isEmpty()) {
            item(key = "hr_liquidated_empty") {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (allLiquidations.isEmpty()) {
                            "Aún no hay usuarios liquidados registrados."
                        } else {
                            "Ningún usuario liquidado coincide con el filtro actual."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        } else {
            items(filteredLiquidations, key = { it.id }) { rec ->
                SystemTitledPanel(
                    title = "${rec.userFullName} • ${rec.folioNumber}",
                    subtitle = "Cédula: ${rec.userIdNumber.ifBlank { "No registrada" }} • ${rec.roleEnum.labelEs} • ${rec.compEnum.labelEs}",
                    icon = Icons.Default.PersonOff,
                    headerColor = RiskRed,
                    bodyPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    bodySpacing = 4.dp
                ) {
                    HrKeyValueRow(
                        "Vigencia Contrato",
                        "${HrManagementEngine.displayDateOf(rec.hireDateMillis, timeZone)} → ${HrManagementEngine.displayDateOf(rec.terminationDateMillis, timeZone)}"
                    )
                    HrKeyValueRow(
                        "Antigüedad / Motivo",
                        "${HrManagementEngine.formatSeniorityLabel(rec.seniorityDays)} • ${rec.motiveEnum.labelEs}"
                    )
                    HrKeyValueRow(
                        "Sin pagar + Feriados",
                        formatMoney(rec.pendingSalaryAmount + rec.holidayPayAmount)
                    )
                    HrKeyValueRow(
                        "Prestaciones (Fondo)",
                        "Ag ${formatMoney(rec.aguinaldoAmount)} • Vac ${formatMoney(rec.vacacionesAmount)} • Ind ${formatMoney(rec.indemnizacionAmount)}"
                    )
                    if (rec.loanDeductionAmount > 0.0) {
                        HrKeyValueRow("Desc. Préstamos", "-${formatMoney(rec.loanDeductionAmount)}", valueColor = RiskRed)
                    }
                    HrKeyValueRow("Neto Recibido", formatMoney(rec.netLiquidationTotal), valueColor = RiskGreen)
                    Text(
                        text = "Procesado por: ${rec.processedByName} (${rec.processedByRole}) • Puesto: ${rec.boothName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (rec.notes.isNotBlank()) {
                        Text(
                            text = "Obs: ${rec.notes}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { onOpenInvoiceDialog(rec) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("hr_view_liq_invoice_${rec.folioNumber}")
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ver / Generar Reporte de Recibido", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Printable & shareable Official Liquidation Report & Signed Receipt ("Recibido de Conformidad").
 */
@Composable
fun HrLiquidationInvoiceDialog(
    record: HrContractLiquidationEntity,
    timeZone: TimeZone,
    onPrintInvoice: (HrContractLiquidationEntity) -> Unit,
    onSharePdfReport: (HrContractLiquidationEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val idDisplay = record.userIdNumber.ifBlank { "No registrada" }
    val termDisplay = HrManagementEngine.displayDateOf(record.terminationDateMillis, timeZone)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.91f)
                .testTag("hr_liquidation_invoice_dialog"),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(color = RiskRed) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "REPORTE DE LIQUIDACIÓN Y RECIBIDO",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onError
                            )
                            Text(
                                text = "Folio: ${record.folioNumber} • ${record.userFullName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onError.copy(alpha = 0.92f)
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Cerrar reporte", tint = MaterialTheme.colorScheme.onError)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Prominent Net Received Banner
                    Surface(
                        color = RiskGreen.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, RiskGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "TOTAL NETO RECIBIDO",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskGreen
                                )
                                Text(
                                    text = "Liquidado: ${record.userFullName} • Cédula: $idDisplay",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = formatMoney(record.netLiquidationTotal),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text("DATOS DEL LIQUIDADO", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = InfoBlue)
                            HrKeyValueRow("Nombre completo", record.userFullName)
                            HrKeyValueRow("Cédula de Identidad", idDisplay)
                            HrKeyValueRow("Usuario", "@${record.username}")
                            HrKeyValueRow("WhatsApp", record.userWhatsapp.ifBlank { "No registrado" })
                            HrKeyValueRow("Cargo / Tipo", record.roleEnum.labelEs)
                            HrKeyValueRow("Modalidad", record.compEnum.labelEs)
                            HrKeyValueRow("Puesto(s)", record.boothName)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
                            Text("DATOS DE CONTRATO Y BAJA", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = InfoBlue)
                            HrKeyValueRow("Fecha de Inicio", HrManagementEngine.displayDateOf(record.hireDateMillis, timeZone))
                            HrKeyValueRow("Fecha de Baja", termDisplay)
                            HrKeyValueRow("Antigüedad", HrManagementEngine.formatSeniorityLabel(record.seniorityDays))
                            HrKeyValueRow("Motivo", record.motiveEnum.labelEs)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp))
                            Text("DESGLOSE ECONÓMICO DE LIQUIDACIÓN", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = InfoBlue)
                            HrKeyValueRow("Salario / Comisión sin pagar", formatMoney(record.pendingSalaryAmount))
                            HrKeyValueRow("Pago de días feriados", formatMoney(record.holidayPayAmount))
                            HrKeyValueRow("Aguinaldo proporcional", formatMoney(record.aguinaldoAmount))
                            HrKeyValueRow("Vacaciones proporcionales", formatMoney(record.vacacionesAmount))
                            HrKeyValueRow("Indemnización (Art. 45)", formatMoney(record.indemnizacionAmount))
                            HrKeyValueRow("SUBTOTAL BRUTO", formatMoney(record.grossLiquidationTotal))
                            HrKeyValueRow("Desc. Cancelación Préstamos", "-${formatMoney(record.loanDeductionAmount)}", valueColor = RiskRed)
                            HrKeyValueRow("Otras Deducciones", "-${formatMoney(record.otherDeductionsAmount)}", valueColor = RiskRed)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text("CONSTANCIA DE RECIBIDO CONFORME", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = InfoBlue)
                            Text(
                                text = "Yo, ${record.userFullName}, identificado(a) con Cédula No. $idDisplay, hago constar que recibí a mi entera satisfacción la suma neta de ${formatMoney(record.netLiquidationTotal)} por concepto de liquidación final de contrato laboral (Folio ${record.folioNumber}), incluyendo el ajuste de préstamos internos y prestaciones de ley al $termDisplay.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Autorizado / Procesado por: ${record.processedByName} (${record.processedByRole})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (record.notes.isNotBlank()) {
                                Text(
                                    text = "Observaciones: ${record.notes}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Recibí Conforme (Liquidado)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    Text(record.userFullName, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                                    Text("Cédula: $idDisplay", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Entregado por RR.HH.", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    Text(record.processedByName, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                                    Text(record.processedByRole, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSharePdfReport(record) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_share_liq_pdf_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("PDF / Enviar", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { onPrintInvoice(record) },
                        modifier = Modifier
                            .weight(1.2f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_print_liq_invoice_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Imprimir Recibido", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * HR -> Bitácora de Modificaciones y Eliminaciones de Usuarios (con filtro por intervalo de fecha con calendario).
 */
fun LazyListScope.hrUserChangeHistoryItems(
    uiState: MainUiState,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    typeFilter: HrChangeType?,
    onTypeFilterChange: (HrChangeType?) -> Unit,
    startDateKey: String,
    onStartDateChange: (String) -> Unit,
    endDateKey: String,
    onEndDateChange: (String) -> Unit,
    serverNowMillis: Long,
    timeZone: TimeZone
) {
    val allEvents = uiState.scopedHrUserChangeHistory
    val parsedStartMillis = if (startDateKey.isBlank()) null else HrManagementEngine.parseDateKeyToStartMillis(startDateKey.trim(), timeZone)
    val parsedEndMillis = if (endDateKey.isBlank()) null else HrManagementEngine.parseDateKeyToEndMillis(endDateKey.trim(), timeZone)

    val filtered = allEvents.filter { ev ->
        val matchesType = typeFilter == null || ev.changeTypeEnum == typeFilter
        val matchesStart = parsedStartMillis == null || ev.createdAt >= parsedStartMillis
        val matchesEnd = parsedEndMillis == null || ev.createdAt <= parsedEndMillis
        val matchesQuery = searchQuery.isBlank() ||
            ev.targetFullName.contains(searchQuery, ignoreCase = true) ||
            ev.targetUsername.contains(searchQuery, ignoreCase = true) ||
            ev.actorName.contains(searchQuery, ignoreCase = true) ||
            ev.changesSummary.contains(searchQuery, ignoreCase = true)
        matchesType && matchesStart && matchesEnd && matchesQuery
    }

    val dateTimeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply {
        this.timeZone = timeZone
    }
    val todayKey = HrManagementEngine.dateKeyOf(serverNowMillis, timeZone)

    item(key = "hr_history_header") {
        SectionHeader(
            title = "Bitácora de Modificaciones y Eliminaciones (${filtered.size}/${allEvents.size})",
            subtitle = "Auditoría completa de ediciones de perfil, cambios de prestaciones, faltas, liquidaciones y eliminaciones"
        )
    }

    item(key = "hr_history_filters") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Calendar-backed Date Interval Search Filter
            SystemTitledPanel(
                title = "Filtro por Intervalo de Fechas",
                subtitle = if (startDateKey.isBlank() && endDateKey.isBlank()) {
                    "Mostrando todas las fechas • Seleccione en calendario"
                } else {
                    val sDisp = if (startDateKey.isBlank()) "Inicio" else HrManagementEngine.formatDisplayDateKey(startDateKey, timeZone)
                    val eDisp = if (endDateKey.isBlank()) "Hoy" else HrManagementEngine.formatDisplayDateKey(endDateKey, timeZone)
                    "Rango activo: $sDisp al $eDisp"
                },
                icon = Icons.Default.DateRange,
                headerColor = InfoBlue,
                bodyPadding = PaddingValues(10.dp),
                bodySpacing = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val presets = listOf(
                        Triple("Todas", "" to "", Icons.Default.AllInclusive),
                        Triple("Hoy", todayKey to todayKey, Icons.Default.Today),
                        Triple("7 días", HrManagementEngine.dateKeyOf(serverNowMillis - 6L * 86_400_000L, timeZone) to todayKey, Icons.Default.DateRange),
                        Triple("15 días", HrManagementEngine.dateKeyOf(serverNowMillis - 14L * 86_400_000L, timeZone) to todayKey, Icons.Default.CalendarViewWeek),
                        Triple("30 días", HrManagementEngine.dateKeyOf(serverNowMillis - 29L * 86_400_000L, timeZone) to todayKey, Icons.Default.CalendarMonth)
                    )
                    presets.forEach { (label, range, presetIcon) ->
                        val isSelected = startDateKey == range.first && endDateKey == range.second
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                onStartDateChange(range.first)
                                onEndDateChange(range.second)
                            },
                            leadingIcon = {
                                Icon(presetIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }

                SystemDateRangeCalendarRow(
                    startDateKey = startDateKey,
                    endDateKey = endDateKey,
                    onStartDateSelected = onStartDateChange,
                    onEndDateSelected = onEndDateChange,
                    timeZone = timeZone,
                    clearable = true,
                    startTestTag = "hr_history_start_date_btn",
                    endTestTag = "hr_history_end_date_btn"
                )
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                label = { Text("Buscar por colaborador, autor o detalle del cambio") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hr_history_search_input")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = typeFilter == null,
                    onClick = { onTypeFilterChange(null) },
                    label = { Text("Todos (${allEvents.size})") },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                HrChangeType.entries.forEach { t ->
                    val count = allEvents.count { it.changeTypeEnum == t }
                    FilterChip(
                        selected = typeFilter == t,
                        onClick = { onTypeFilterChange(if (typeFilter == t) null else t) },
                        label = { Text("${t.labelEs} ($count)") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hr_history_filter_${t.name.lowercase()}")
                    )
                }
            }
        }
    }

    if (filtered.isEmpty()) {
        item(key = "hr_history_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (allEvents.isEmpty()) {
                        "Aún no se han registrado modificaciones, liquidaciones ni eliminaciones de usuarios."
                    } else {
                        "No hay eventos que coincidan con el filtro aplicado."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    } else {
        items(filtered, key = { it.id }) { ev ->
            val accentColor = when (ev.changeTypeEnum) {
                HrChangeType.MODIFIED -> InfoBlue
                HrChangeType.BENEFITS_EDITED -> BurnishedGold
                HrChangeType.LIQUIDATED -> RiskAmber
                HrChangeType.DELETED -> RiskRed
            }
            val icon = when (ev.changeTypeEnum) {
                HrChangeType.MODIFIED -> Icons.Default.EditNote
                HrChangeType.BENEFITS_EDITED -> Icons.Default.AccountBalanceWallet
                HrChangeType.LIQUIDATED -> Icons.Default.PersonOff
                HrChangeType.DELETED -> Icons.Default.DeleteForever
            }

            SystemTitledPanel(
                title = "${ev.targetFullName} (@${ev.targetUsername})",
                subtitle = "${ev.changeTypeEnum.labelEs} • ${dateTimeFmt.format(Date(ev.createdAt))}",
                icon = icon,
                headerColor = accentColor,
                bodyPadding = PaddingValues(12.dp),
                bodySpacing = 6.dp
            ) {
                Text(
                    text = ev.changesSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Realizado por: ${ev.actorName} (${ev.actorRole}) • Rol objetivo: ${ev.targetRole}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
