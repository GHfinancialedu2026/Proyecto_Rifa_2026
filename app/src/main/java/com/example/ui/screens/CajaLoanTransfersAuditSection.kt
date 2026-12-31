package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CajaLoanFundRequestEntity
import com.example.data.local.CajaLoanRequestStatus
import com.example.data.local.HrLoanFundMovementEntity
import com.example.data.local.HrLoanFundMovementType
import com.example.data.repository.CajaToLoanFundDebitReport
import com.example.data.repository.HrLoanEngine
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.SystemDateRangeCalendarRow
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Compact banner shown inside Departamento de Caja -> Caja (C$) whenever RRHH Préstamos
 * has pending debit requests, plus quick navigation to the full Giros RRHH audit history.
 */
@Composable
fun CajaPendingHrLoanRequestsBanner(
    pendingRequests: List<CajaLoanFundRequestEntity>,
    totalTransferredToLoans: Double,
    onOpenGirosAuditTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val totalPendingAmt = remember(pendingRequests) {
        HrManagementEngine.roundMoney(pendingRequests.sumOf { it.requestedAmount })
    }
    val hasPending = pendingRequests.isNotEmpty()
    val containerColor = if (hasPending) RiskAmberContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
    val borderColor = if (hasPending) BurnishedGold else MaterialTheme.colorScheme.outlineVariant
    val primaryTextColor = if (hasPending) DeepInkText else MaterialTheme.colorScheme.onSurface

    Surface(
        onClick = onOpenGirosAuditTab,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(if (hasPending) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("caja_hr_loan_transfers_summary_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (hasPending) Icons.Default.NotificationImportant else Icons.Default.Savings,
                contentDescription = "Giros Caja a Préstamos RRHH",
                tint = if (hasPending) RiskRed else ImperialTeal,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = if (hasPending) {
                        "${pendingRequests.size} Solicitud(es) de Débito desde RRHH Préstamos"
                    } else {
                        "Giros de Caja → Préstamos RRHH (Auditoría)"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = primaryTextColor
                )
                Text(
                    text = if (hasPending) {
                        "Monto solicitado pendiente: ${formatMoney(totalPendingAmt)} • Total girado histórico: ${formatMoney(totalTransferredToLoans)}"
                    } else {
                        "Total girado a Fondo Préstamos: ${formatMoney(totalTransferredToLoans)} • Tocar para ver historial por fechas"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = primaryTextColor.copy(alpha = 0.85f)
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Abrir historial de giros",
                tint = primaryTextColor
            )
        }
    }
}

/**
 * Shared LazyListScope section rendering:
 * 1. Pending cross-department debit requests from RRHH Préstamos -> Departamento de Caja
 *    (with Approve & Disburse / Reject controls in Caja, or status view in RRHH).
 * 2. Complete Date-Range Audit History of all transfers from Caja -> RRHH Préstamos
 *    with calendar range picker (`SystemDateRangeCalendarRow`), KPI summary, and Print/PDF export.
 */
fun LazyListScope.cajaLoanTransfersAuditItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    timeZone: TimeZone,
    startDateKey: String,
    endDateKey: String,
    onStartDateChange: (String) -> Unit,
    onEndDateChange: (String) -> Unit,
    canApproveInCaja: Boolean,
    keyPrefix: String,
    onOpenDirectTransferDialog: (() -> Unit)? = null,
    onTransferApprovedReport: (CajaToLoanFundDebitReport) -> Unit = {}
) {
    val startMs = if (startDateKey.isBlank()) null else HrManagementEngine.parseDateKeyToStartMillis(startDateKey, timeZone)
    val endMs = if (endDateKey.isBlank()) null else HrManagementEngine.parseDateKeyToEndMillis(endDateKey, timeZone)

    val allRequests = uiState.scopedCajaLoanFundRequests
    val pendingRequests = allRequests.filter { it.statusEnum == CajaLoanRequestStatus.PENDING }
    val allTransfers = uiState.scopedHrLoanFundMovements.filter {
        it.movementTypeEnum == HrLoanFundMovementType.FUND_DEPOSIT_CAJA
    }
    val filteredTransfers = allTransfers.filter { m ->
        (startMs == null || m.createdAt >= startMs) && (endMs == null || m.createdAt <= endMs)
    }
    val filteredResolvedRequests = allRequests.filter { req ->
        req.statusEnum != CajaLoanRequestStatus.PENDING &&
            (startMs == null || req.createdAt >= startMs) &&
            (endMs == null || req.createdAt <= endMs)
    }

    val totalTransferredInRange = HrManagementEngine.roundMoney(filteredTransfers.sumOf { it.amount })
    val totalTransferredAllTime = HrManagementEngine.roundMoney(allTransfers.sumOf { it.amount })
    val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }

    // 1. Header KPI & Direct Transfer Card
    item(key = "${keyPrefix}_audit_hero") {
        SystemTitledPanel(
            title = "Giros de Caja → Préstamos RRHH (Auditoría)",
            subtitle = "Control auditable de transferencias de capital desde Departamento de Caja hacia Fondo de Préstamos RRHH.",
            icon = Icons.Default.AccountBalance,
            headerColor = ImperialTeal
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Caja (Capital Banca)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            formatMoney(uiState.systemPrefs.capitalBancaBalance),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = BurnishedGold
                        )
                    }
                }
                Surface(
                    color = ImperialTeal.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Fondo Préstamos RRHH", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            formatMoney(uiState.systemPrefs.loanFundBalance),
                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = ImperialTeal
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = RiskGreen.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Girado en Rango (${filteredTransfers.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            formatMoney(totalTransferredInRange),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskGreen
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text("Histórico Total (${allTransfers.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            formatMoney(totalTransferredAllTime),
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (onOpenDirectTransferDialog != null) {
                Button(
                    onClick = onOpenDirectTransferDialog,
                    colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("${keyPrefix}_direct_transfer_btn")
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Girar Fondos desde Caja a Préstamos RRHH")
                }
            }
        }
    }

    // 2. Pending Debit Requests from RRHH Préstamos
    if (pendingRequests.isNotEmpty()) {
        item(key = "${keyPrefix}_pending_header") {
            Text(
                text = "Solicitudes Pendientes de Débito desde RRHH (${pendingRequests.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = RiskRed
            )
        }
        items(pendingRequests, key = { "${keyPrefix}_req_${it.id}" }) { req ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = RiskAmberContainer,
                border = BorderStroke(1.5.dp, BurnishedGold),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${keyPrefix}_pending_req_${req.id}")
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${req.folioNumber} • ${req.statusEnum.labelEs}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText
                            )
                            Text(
                                text = "Solicitó: ${req.requestedByName} (${req.requestedByRole}) • ${dateFmt.format(Date(req.createdAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.85f)
                            )
                        }
                        Text(
                            text = formatMoney(req.requestedAmount),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed
                        )
                    }
                    if (req.targetEmployeeName.isNotBlank()) {
                        Text(
                            text = "Beneficiario Préstamo: ${req.targetEmployeeName} (${req.targetEmployeeRole})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = DeepInkText
                        )
                    }
                    Text(
                        text = "Motivo: ${req.reason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = DeepInkText
                    )
                    Text(
                        text = "Saldo Fondo al solicitar: ${formatMoney(req.loanFundBalanceAtRequest)} • Faltante: ${formatMoney(req.shortfallAmount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = DeepInkText.copy(alpha = 0.85f)
                    )
                    if (canApproveInCaja) {
                        val cajaCanCover = uiState.systemPrefs.capitalBancaBalance >= req.requestedAmount
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.resolveCajaLoanDebitRequest(
                                        requestId = req.id,
                                        approve = false,
                                        decisionNote = "Rechazada desde Departamento de Caja"
                                    )
                                },
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("${keyPrefix}_reject_req_${req.id}")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Rechazar", maxLines = 1)
                            }
                            Button(
                                enabled = cajaCanCover,
                                onClick = {
                                    viewModel.resolveCajaLoanDebitRequest(
                                        requestId = req.id,
                                        approve = true,
                                        decisionNote = "Giro aprobado y debitado de Caja",
                                        onApprovedReport = onTransferApprovedReport
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .heightIn(min = 48.dp)
                                    .testTag("${keyPrefix}_approve_req_${req.id}")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (cajaCanCover) "Aprobar y Girar" else "Caja Insuf.",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 3. Date Range Filter (System Calendar Picker) + Export Audit Report
    item(key = "${keyPrefix}_date_filter") {
        val context = LocalContext.current
        SystemTitledPanel(
            title = "Historial de Giros por Intervalo de Fechas",
            subtitle = "Seleccione fecha inicial y final en el calendario para auditar los giros efectuados desde Caja.",
            icon = Icons.Default.DateRange,
            headerColor = MaterialTheme.colorScheme.primary
        ) {
            SystemDateRangeCalendarRow(
                startDateKey = startDateKey,
                endDateKey = endDateKey,
                onStartDateSelected = onStartDateChange,
                onEndDateSelected = onEndDateChange,
                timeZone = timeZone,
                clearable = true,
                startTestTag = "${keyPrefix}_transfers_range_start",
                endTestTag = "${keyPrefix}_transfers_range_end"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val lines = HrLoanEngine.buildCajaToLoanTransfersAuditReportLines(
                            transfers = filteredTransfers,
                            currentCajaBalance = uiState.systemPrefs.capitalBancaBalance,
                            currentLoanFundBalance = uiState.systemPrefs.loanFundBalance,
                            startDateKey = startDateKey,
                            endDateKey = endDateKey,
                            timeZone = timeZone
                        )
                        viewModel.printGeneralReport(
                            printContext = context,
                            title = "AUDITORÍA GIROS CAJA → PRÉSTAMOS RRHH",
                            subtitle = "Rango: ${startDateKey.ifBlank { "Inicio" }} al ${endDateKey.ifBlank { "Hoy" }}",
                            lines = lines,
                            footer = "Departamento de Caja • Auditoría RRHH Préstamos"
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${keyPrefix}_print_audit_btn")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Imprimir", maxLines = 1)
                }
                Button(
                    onClick = {
                        val lines = HrLoanEngine.buildCajaToLoanTransfersAuditReportLines(
                            transfers = filteredTransfers,
                            currentCajaBalance = uiState.systemPrefs.capitalBancaBalance,
                            currentLoanFundBalance = uiState.systemPrefs.loanFundBalance,
                            startDateKey = startDateKey,
                            endDateKey = endDateKey,
                            timeZone = timeZone
                        )
                        viewModel.shareGeneralReportAsPdf(
                            context = context,
                            title = "AUDITORÍA GIROS CAJA → PRÉSTAMOS RRHH",
                            subtitle = "Rango: ${startDateKey.ifBlank { "Inicio" }} al ${endDateKey.ifBlank { "Hoy" }}",
                            lines = lines,
                            footer = "Departamento de Caja • Auditoría RRHH Préstamos",
                            filePrefix = "auditoria_giros_caja_prestamos"
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("${keyPrefix}_pdf_audit_btn")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Exportar PDF", maxLines = 1)
                }
            }
        }
    }

    // 4. Audit List of Transfers from Caja -> RRHH Préstamos
    if (filteredTransfers.isEmpty()) {
        item(key = "${keyPrefix}_transfers_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "Sin giros de Caja a Préstamos RRHH en el intervalo seleccionado.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Cada giro aprobado o ejecutado desde Caja modificará el saldo de Caja y quedará registrado aquí permanentemente para auditoría.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        item(key = "${keyPrefix}_table_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Fecha / Folio / Responsable", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Text("Monto Girado / Saldo Fondo", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
        items(filteredTransfers, key = { "${keyPrefix}_mov_${it.id}" }) { mov ->
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("${keyPrefix}_transfer_item_${mov.id}")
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mov.folioNumber,
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${dateFmt.format(Date(mov.createdAt))} • ${mov.actorName.ifBlank { "Sistema" }} (${mov.userRole})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatMoney(mov.amount),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                            Text(
                                text = "Fondo: ${formatMoney(mov.balanceAfter)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ImperialTeal
                            )
                        }
                    }
                    if (mov.userFullName.isNotBlank()) {
                        Text(
                            text = "Destino / Beneficiario: ${mov.userFullName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (mov.notes.isNotBlank()) {
                        Text(
                            text = mov.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // 5. Resolved Request Audit Trail (Approved / Rejected)
    if (filteredResolvedRequests.isNotEmpty()) {
        item(key = "${keyPrefix}_resolved_reqs_header") {
            Text(
                text = "Solicitudes Procesadas en Rango (${filteredResolvedRequests.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(filteredResolvedRequests, key = { "${keyPrefix}_res_req_${it.id}" }) { req ->
            val isApproved = req.statusEnum == CajaLoanRequestStatus.APPROVED
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isApproved) RiskGreen.copy(alpha = 0.08f) else RiskRed.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, if (isApproved) RiskGreen.copy(alpha = 0.45f) else RiskRed.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${req.folioNumber} • ${req.statusEnum.labelEs}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isApproved) RiskGreen else RiskRed
                        )
                        Text(
                            text = formatMoney(req.requestedAmount),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Solicitó: ${req.requestedByName} • Resolvió: ${req.resolvedByName.ifBlank { "Caja" }}" +
                            if (req.linkedDebitFolio.isNotBlank()) " • Giro: ${req.linkedDebitFolio}" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (req.resolutionNote.isNotBlank()) {
                        Text(
                            text = req.resolutionNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
