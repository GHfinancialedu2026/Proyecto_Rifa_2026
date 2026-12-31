package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ApprovalStatus
import com.example.data.local.HrLoanFundMovementEntity
import com.example.data.local.HrLoanFundMovementType
import com.example.data.local.InternalLoanEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.data.repository.HrLoanEngine
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.ColoredSubmenuChip
import com.example.ui.components.SwipeToConfirmBar
import com.example.ui.components.SystemDateRangeCalendarRow
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.theme.ActionCreateGreen
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.ImperialTeal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RiskGreen
import com.example.ui.theme.RiskRed
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class HrLoanSubView(val labelEs: String) {
    DASHBOARD("Dashboard"),
    COLLECTION("Cobranza"),
    LOANS("Préstamos"),
    CAPITAL_MOVEMENTS("Movimientos"),
    PETTY_CASH_LEDGER("Caja Chica"),
    CAJA_TRANSFERS_AUDIT("Giros Caja"),
    STATEMENTS("Estados Cuenta")
}

enum class HrLoanStatusFilter(val labelEs: String) {
    ACTIVE("Activos"),
    NO_MOVEMENTS("Sin Movimientos"),
    SETTLED("Saldados"),
    PENDING("Pendientes"),
    ALL("Todos")
}

enum class HrLedgerTypeFilter(val labelEs: String) {
    ALL("Todos"),
    OUTFLOWS("Salidas"),
    INFLOWS("Entradas"),
    CAJA_FUNDING("Fondeo Caja")
}

/**
 * Modular LazyColumn content for RRHH -> Préstamos (subTab == 9).
 */
fun LazyListScope.hrLoansManagementItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    actor: UserEntity,
    timeZone: TimeZone,
    selectedSubView: HrLoanSubView,
    onSelectSubView: (HrLoanSubView) -> Unit,
    statusFilter: HrLoanStatusFilter,
    onSelectStatusFilter: (HrLoanStatusFilter) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    ledgerStartDateKey: String,
    ledgerEndDateKey: String,
    onLedgerStartDateChange: (String) -> Unit,
    onLedgerEndDateChange: (String) -> Unit,
    ledgerTypeFilter: HrLedgerTypeFilter,
    onLedgerTypeFilterChange: (HrLedgerTypeFilter) -> Unit,
    statementSelectedLoanId: String,
    onSelectStatementLoanId: (String) -> Unit,
    onOpenNewLoanDialog: () -> Unit,
    onOpenFundFromCajaDialog: () -> Unit,
    onOpenRecordPaymentDialog: (InternalLoanEntity) -> Unit,
    onOpenEditTermsDialog: (InternalLoanEntity) -> Unit,
    onOpenLoanStatementDialog: (InternalLoanEntity) -> Unit,
    onOpenDisbursementReceipt: (InternalLoanEntity) -> Unit = {},
    onOpenPaymentReceipt: (com.example.data.repository.LoanPaymentReceiptData) -> Unit = {},
    onTransferApprovedReport: (com.example.data.repository.CajaToLoanFundDebitReport) -> Unit = {},
    cobranzaFilter: HrCobranzaStatusFilter = HrCobranzaStatusFilter.ALL,
    onSelectCobranzaFilter: (HrCobranzaStatusFilter) -> Unit = {}
) {
    val canManageLoans = actor.roleEnum in listOf(
        UserRole.HR, UserRole.MANAGEMENT, UserRole.OWNER, UserRole.ADMINISTRATOR
    )
    val loans = uiState.scopedLoans
    val movements = uiState.scopedHrLoanFundMovements
    val fundSummary = HrLoanEngine.computeFundSummary(
        loans = loans,
        movements = movements,
        currentFundBalance = uiState.systemPrefs.loanFundBalance
    )
    val dailyCollectionSummary = HrLoanEngine.computeDailyCollectionSummary(
        loans = loans,
        movements = movements,
        receipts = uiState.scopedPayrollReceipts,
        users = uiState.users,
        booths = uiState.booths,
        rotatorAssignments = uiState.scopedRotatorBoothAssignments,
        serverNowMillis = uiState.serverClock.currentServerMillis(),
        timeZone = timeZone
    )
    val usersById = uiState.users.associateBy { it.id }

    // 1. Sub-navigation Tabs inside Préstamos (with Dashboard first and Cobranza with daily due indicator)
    item(key = "hr_loans_subtabs") {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(HrLoanSubView.entries) { sub ->
                val icon = when (sub) {
                    HrLoanSubView.DASHBOARD -> Icons.Default.Dashboard
                    HrLoanSubView.COLLECTION -> Icons.Default.Today
                    HrLoanSubView.LOANS -> Icons.Default.RequestQuote
                    HrLoanSubView.CAPITAL_MOVEMENTS -> Icons.Default.SwapHoriz
                    HrLoanSubView.PETTY_CASH_LEDGER -> Icons.Default.TableChart
                    HrLoanSubView.CAJA_TRANSFERS_AUDIT -> Icons.Default.AccountBalance
                    HrLoanSubView.STATEMENTS -> Icons.Default.ReceiptLong
                }
                val chipBadgeCount = when (sub) {
                    HrLoanSubView.COLLECTION -> dailyCollectionSummary.totalInstallmentsCount
                    HrLoanSubView.CAJA_TRANSFERS_AUDIT -> uiState.pendingCajaLoanFundRequests.size
                    else -> 0
                }
                val chipBadgeColor = when (sub) {
                    HrLoanSubView.COLLECTION -> if (dailyCollectionSummary.pendingInstallmentsCount > 0) RiskRed else ActionCreateGreen
                    else -> RiskRed
                }
                ColoredSubmenuChip(
                    selected = selectedSubView == sub,
                    onClick = { onSelectSubView(sub) },
                    label = sub.labelEs,
                    icon = icon,
                    badgeCount = chipBadgeCount,
                    badgeColor = chipBadgeColor,
                    modifier = Modifier.testTag("hr_loans_subtab_${sub.name.lowercase()}")
                )
            }
        }
    }

    // 2. Render Active Sub-View (Fondo para Préstamos panel lives exclusively in Dashboard)
    when (selectedSubView) {
        HrLoanSubView.DASHBOARD -> {
            hrDashboardItems(
                uiState = uiState,
                actor = actor,
                onOpenNewLoanDialog = onOpenNewLoanDialog,
                onOpenFundFromCajaDialog = onOpenFundFromCajaDialog,
                onNavigateToLoansTab = { onSelectSubView(HrLoanSubView.LOANS) },
                onOpenLoanStatement = onOpenLoanStatementDialog
            )
        }
        HrLoanSubView.COLLECTION -> {
            hrLoanCobranzaItems(
                summary = dailyCollectionSummary,
                canManageLoans = canManageLoans,
                statusFilter = cobranzaFilter,
                onSelectStatusFilter = onSelectCobranzaFilter,
                onOpenRecordPaymentDialog = onOpenRecordPaymentDialog,
                onOpenLoanStatementDialog = onOpenLoanStatementDialog
            )
        }
        HrLoanSubView.LOANS -> {
            item(key = "hr_loans_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        label = { Text("Buscar por colaborador o folio") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hr_loans_search_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(HrLoanStatusFilter.entries) { f ->
                            val count = when (f) {
                                HrLoanStatusFilter.ACTIVE -> fundSummary.activeCount
                                HrLoanStatusFilter.NO_MOVEMENTS -> fundSummary.withoutMovementsCount
                                HrLoanStatusFilter.SETTLED -> fundSummary.settledCount
                                HrLoanStatusFilter.PENDING -> fundSummary.pendingCount
                                HrLoanStatusFilter.ALL -> loans.size
                            }
                            FilterChip(
                                selected = statusFilter == f,
                                onClick = { onSelectStatusFilter(f) },
                                label = { Text("${f.labelEs} ($count)", maxLines = 1) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_loans_filter_${f.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            val q = searchQuery.trim().lowercase()
            val filteredLoans = loans.filter { loan ->
                val matchesStatus = when (statusFilter) {
                    HrLoanStatusFilter.ACTIVE -> loan.isActiveOutstanding
                    HrLoanStatusFilter.NO_MOVEMENTS -> loan.isWithoutMovements
                    HrLoanStatusFilter.SETTLED -> loan.isSettled
                    HrLoanStatusFilter.PENDING -> loan.statusEnum == ApprovalStatus.LOCKED_PENDING
                    HrLoanStatusFilter.ALL -> true
                }
                val matchesQuery = q.isBlank() ||
                    loan.employeeName.lowercase().contains(q) ||
                    loan.displayFolio.lowercase().contains(q)
                matchesStatus && matchesQuery
            }.sortedByDescending { it.createdAt }

            if (filteredLoans.isEmpty()) {
                item(key = "hr_loans_empty") {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "No hay préstamos en la categoría \"${statusFilter.labelEs}\".",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(filteredLoans, key = { it.id }) { loan ->
                    val loanEmp = usersById[loan.employeeId]
                    HrLoanCardItem(
                        loan = loan,
                        canManage = canManageLoans && (
                            actor.roleEnum != UserRole.ADMINISTRATOR || loan.administratorId == actor.id
                            ),
                        timeZone = timeZone,
                        onRecordPayment = { onOpenRecordPaymentDialog(loan) },
                        onOpenStatement = { onOpenLoanStatementDialog(loan) },
                        onOpenCancellationReceipt = if (loan.isSettled) {
                            {
                                val cancelData = HrLoanEngine.buildCancellationReceiptDataForSettledLoan(
                                    loan = loan,
                                    employee = loanEmp,
                                    movements = movements,
                                    receipts = uiState.scopedPayrollReceipts,
                                    fallbackActorName = actor.fullName,
                                    fallbackActorRole = actor.roleEnum.labelEs,
                                    timeZone = timeZone
                                )
                                onOpenPaymentReceipt(cancelData)
                            }
                        } else null,
                        onEditTerms = { onOpenEditTermsDialog(loan) },
                        onApprove = { approve -> viewModel.approveInternalLoan(loan, approve) }
                    )
                }
            }
        }

        HrLoanSubView.CAPITAL_MOVEMENTS -> {
            item(key = "hr_loans_cap_int_summary") {
                SystemTitledPanel(
                    title = "Resumen de Salidas de Capital y Entradas",
                    icon = Icons.Default.SwapHoriz,
                    headerColor = ImperialTeal,
                    bodySpacing = 8.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LoanFlowMetricTile(
                            label = "Salida de Capital",
                            value = formatMoney(fundSummary.totalCapitalDisbursed),
                            subtitle = "Préstamos otorgados",
                            accent = RiskRed,
                            modifier = Modifier.weight(1f)
                        )
                        LoanFlowMetricTile(
                            label = "Abonos de Capital",
                            value = formatMoney(fundSummary.totalCapitalRecovered),
                            subtitle = "Capital recuperado",
                            accent = RiskGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LoanFlowMetricTile(
                            label = "Intereses Recaudados",
                            value = formatMoney(fundSummary.totalInterestCollected),
                            subtitle = "Ganancia del departamento",
                            accent = ImperialTeal,
                            modifier = Modifier.weight(1f)
                        )
                        LoanFlowMetricTile(
                            label = "Fondeos desde Caja",
                            value = formatMoney(fundSummary.totalCajaDeposits),
                            subtitle = "Transferencias Caja",
                            accent = BurnishedGold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Total Entradas (Abonos + Intereses):",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            formatMoney(fundSummary.totalCapitalRecovered + fundSummary.totalInterestCollected),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskGreen
                        )
                    }
                }
            }

            // Outflows breakdown (Disbursed Loans)
            val outflows = movements.filter { !it.isInflow }
            item(key = "hr_loans_outflows_header") {
                Text(
                    "Salidas de Capital en Préstamos (${outflows.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = RiskRed
                )
            }
            if (outflows.isEmpty()) {
                item(key = "hr_loans_outflows_empty") {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Sin salidas de capital registradas.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }
            } else {
                items(outflows.take(25), key = { "out_${it.id}" }) { mov ->
                    HrLoanMovementCompactRow(mov = mov, timeZone = timeZone)
                }
            }

            // Inflows breakdown (Capital Repayments & Collected Interest)
            val inflows = movements.filter { it.isInflow }
            item(key = "hr_loans_inflows_header") {
                Text(
                    "Entradas al Departamento (Abonos, Intereses y Fondeos: ${inflows.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = RiskGreen
                )
            }
            if (inflows.isEmpty()) {
                item(key = "hr_loans_inflows_empty") {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Sin entradas de capital ni intereses registradas aún.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }
            } else {
                items(inflows.take(35), key = { "in_${it.id}" }) { mov ->
                    HrLoanMovementCompactRow(mov = mov, timeZone = timeZone)
                }
            }
        }

        HrLoanSubView.PETTY_CASH_LEDGER -> {
            item(key = "hr_loans_ledger_controls") {
                val context = LocalContext.current
                val startMs = HrManagementEngine.parseDateKeyToStartMillis(ledgerStartDateKey, timeZone)
                val endMs = HrManagementEngine.parseDateKeyToEndMillis(ledgerEndDateKey, timeZone)
                val filteredMovements = movements.filter { m ->
                    val inDate = (startMs == null || m.createdAt >= startMs) && (endMs == null || m.createdAt <= endMs)
                    val inType = when (ledgerTypeFilter) {
                        HrLedgerTypeFilter.ALL -> true
                        HrLedgerTypeFilter.OUTFLOWS -> !m.isInflow
                        HrLedgerTypeFilter.INFLOWS -> m.isInflow && m.movementTypeEnum != HrLoanFundMovementType.FUND_DEPOSIT_CAJA
                        HrLedgerTypeFilter.CAJA_FUNDING -> m.movementTypeEnum == HrLoanFundMovementType.FUND_DEPOSIT_CAJA
                    }
                    inDate && inType
                }

                SystemTitledPanel(
                    title = "Historial Caja Chica de Préstamos (Columnas y Filas)",
                    icon = Icons.Default.TableChart,
                    headerColor = ImperialTeal,
                    bodySpacing = 8.dp
                ) {
                    SystemDateRangeCalendarRow(
                        startDateKey = ledgerStartDateKey,
                        endDateKey = ledgerEndDateKey,
                        onStartDateSelected = onLedgerStartDateChange,
                        onEndDateSelected = onLedgerEndDateChange,
                        timeZone = timeZone,
                        clearable = true,
                        startTestTag = "hr_loan_ledger_start_date",
                        endTestTag = "hr_loan_ledger_end_date"
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(HrLedgerTypeFilter.entries) { tf ->
                            FilterChip(
                                selected = ledgerTypeFilter == tf,
                                onClick = { onLedgerTypeFilterChange(tf) },
                                label = { Text(tf.labelEs, maxLines = 1) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_loan_ledger_type_${tf.name.lowercase()}")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val lines = HrLoanEngine.buildLoanPettyCashLedgerReportLines(
                                    movements = filteredMovements,
                                    currentBalance = fundSummary.currentFundBalance,
                                    startDateKey = ledgerStartDateKey.ifBlank { "Inicio" },
                                    endDateKey = ledgerEndDateKey.ifBlank { "Hoy" },
                                    timeZone = timeZone
                                )
                                viewModel.printGeneralReport(
                                    printContext = context,
                                    title = "HISTORIAL CAJA CHICA DE PRÉSTAMOS",
                                    subtitle = "Movimientos: ${filteredMovements.size}",
                                    lines = lines,
                                    footer = "RRHH • Control de Caja Chica de Préstamos"
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("hr_loan_ledger_print_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Imprimir", maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val lines = HrLoanEngine.buildLoanPettyCashLedgerReportLines(
                                    movements = filteredMovements,
                                    currentBalance = fundSummary.currentFundBalance,
                                    startDateKey = ledgerStartDateKey.ifBlank { "Inicio" },
                                    endDateKey = ledgerEndDateKey.ifBlank { "Hoy" },
                                    timeZone = timeZone
                                )
                                viewModel.shareGeneralReportAsPdf(
                                    context = context,
                                    title = "HISTORIAL CAJA CHICA DE PRÉSTAMOS",
                                    subtitle = "Movimientos: ${filteredMovements.size}",
                                    lines = lines,
                                    footer = "RRHH • Control de Caja Chica de Préstamos",
                                    filePrefix = "caja_chica_prestamos"
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("hr_loan_ledger_pdf_btn")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF", maxLines = 1)
                        }
                    }

                    HrLoanPettyCashTable(
                        movements = filteredMovements,
                        timeZone = timeZone
                    )
                }
            }
        }

        HrLoanSubView.STATEMENTS -> {
            item(key = "hr_loans_statements_panel") {
                val context = LocalContext.current
                val selectedLoan = loans.firstOrNull { it.id == statementSelectedLoanId } ?: loans.firstOrNull()
                SystemTitledPanel(
                    title = "Generar Reporte de Estado de Cuenta",
                    icon = Icons.Default.ReceiptLong,
                    headerColor = ImperialTeal,
                    bodySpacing = 8.dp
                ) {
                    if (loans.isEmpty()) {
                        Text(
                            "No existen préstamos registrados para generar estados de cuenta.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text("Seleccione el préstamo / colaborador:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(loans.sortedByDescending { it.createdAt }, key = { "st_${it.id}" }) { loan ->
                                FilterChip(
                                    selected = selectedLoan?.id == loan.id,
                                    onClick = { onSelectStatementLoanId(loan.id) },
                                    label = { Text("${loan.employeeName} (${loan.displayFolio})", maxLines = 1) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("hr_loan_stmt_pick_${loan.id}")
                                )
                            }
                        }

                        if (selectedLoan != null) {
                            val emp = usersById[selectedLoan.employeeId]
                            val installmentRows = HrLoanEngine.buildLoanInstallmentStatusRows(
                                loan = selectedLoan,
                                movements = movements,
                                receipts = uiState.scopedPayrollReceipts,
                                timeZone = timeZone
                            )
                            val rows = HrLoanEngine.buildSellerDeductionRows(
                                loan = selectedLoan,
                                receipts = uiState.scopedPayrollReceipts,
                                movements = movements,
                                timeZone = timeZone
                            )
                            val lines = HrLoanEngine.buildLoanStatementReportLines(
                                loan = selectedLoan,
                                employee = emp,
                                movements = movements,
                                receipts = uiState.scopedPayrollReceipts,
                                timeZone = timeZone
                            )

                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("${selectedLoan.employeeName} • ${selectedLoan.displayFolio}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Capital: ${formatMoney(selectedLoan.principalAmount)} • ${selectedLoan.interestRatePct}% • ${selectedLoan.frequencyEnum.labelEs} (${selectedLoan.effectiveDurationPeriods} cuotas) • ${selectedLoan.repaymentModeEnum.shortLabelEs}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Capital abonado: ${formatMoney(selectedLoan.totalCapitalPaid)}", style = MaterialTheme.typography.labelSmall, color = RiskGreen, fontWeight = FontWeight.Bold)
                                        Text("Intereses: ${formatMoney(selectedLoan.totalInterestPaid)}", style = MaterialTheme.typography.labelSmall, color = ImperialTeal, fontWeight = FontWeight.Bold)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("SALDO PENDIENTE:", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                                        Text(
                                            formatMoney(selectedLoan.remainingBalance),
                                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (selectedLoan.remainingBalance > 0.01) BurnishedGold else RiskGreen
                                        )
                                    }
                                    Text(
                                        "Pagos/Deducciones registradas: ${rows.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Structured Installments List: # Cuota | Fecha | Cantidad | Estado (Cancelado / Pendiente) + Receipt Print
                            LoanInstallmentStatusListTable(
                                installments = installmentRows,
                                testTagPrefix = "hr_stmt_panel_${selectedLoan.id}",
                                onEmitInstallmentReceipt = { inst ->
                                    val receiptData = HrLoanEngine.buildReceiptDataForInstallment(
                                        loan = selectedLoan,
                                        employee = emp,
                                        installment = inst,
                                        fallbackActorName = actor.fullName,
                                        fallbackActorRole = actor.roleEnum.labelEs
                                    )
                                    onOpenPaymentReceipt(receiptData)
                                }
                            )

                            // Physical Receipts Row: Recibido de Otorgamiento + Recibo de Cancelación (if settled)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenDisbursementReceipt(selectedLoan) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("hr_loan_stmt_grant_receipt_btn")
                                ) {
                                    Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp), tint = ImperialTeal)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Recibido Préstamo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (selectedLoan.isSettled) {
                                    Button(
                                        onClick = {
                                            val cancelData = HrLoanEngine.buildCancellationReceiptDataForSettledLoan(
                                                loan = selectedLoan,
                                                employee = emp,
                                                movements = movements,
                                                receipts = uiState.scopedPayrollReceipts,
                                                fallbackActorName = actor.fullName,
                                                fallbackActorRole = actor.roleEnum.labelEs,
                                                timeZone = timeZone
                                            )
                                            onOpenPaymentReceipt(cancelData)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("hr_loan_stmt_cancel_receipt_btn")
                                    ) {
                                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Recibo Cancelación", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onOpenLoanStatementDialog(selectedLoan) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("hr_loan_stmt_view_detail_btn")
                                ) {
                                    Text("Ver Detalle", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        viewModel.printGeneralReport(
                                            printContext = context,
                                            title = "ESTADO DE CUENTA DE PRÉSTAMO",
                                            subtitle = "${selectedLoan.employeeName} • ${selectedLoan.displayFolio}",
                                            lines = lines,
                                            footer = "RRHH • Administración de Préstamos"
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("hr_loan_stmt_print_btn")
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Imprimir", maxLines = 1)
                                }
                                Button(
                                    onClick = {
                                        viewModel.shareGeneralReportAsPdf(
                                            context = context,
                                            title = "ESTADO DE CUENTA DE PRÉSTAMO",
                                            subtitle = "${selectedLoan.employeeName} • ${selectedLoan.displayFolio}",
                                            lines = lines,
                                            footer = "RRHH • Administración de Préstamos",
                                            filePrefix = "estado_cuenta_${selectedLoan.displayFolio}"
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("hr_loan_stmt_pdf_btn")
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("PDF", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }

        HrLoanSubView.CAJA_TRANSFERS_AUDIT -> {
            cajaLoanTransfersAuditItems(
                uiState = uiState,
                viewModel = viewModel,
                timeZone = timeZone,
                startDateKey = ledgerStartDateKey,
                endDateKey = ledgerEndDateKey,
                onStartDateChange = onLedgerStartDateChange,
                onEndDateChange = onLedgerEndDateChange,
                canApproveInCaja = actor.roleEnum in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER, UserRole.HR),
                keyPrefix = "hr_loans_caja_audit",
                onOpenDirectTransferDialog = if (canManageLoans) onOpenFundFromCajaDialog else null,
                onTransferApprovedReport = onTransferApprovedReport
            )
        }
    }
}

@Composable
private fun HrLoanCardItem(
    loan: InternalLoanEntity,
    canManage: Boolean,
    timeZone: TimeZone,
    onRecordPayment: () -> Unit,
    onOpenStatement: () -> Unit,
    onOpenCancellationReceipt: (() -> Unit)? = null,
    onEditTerms: () -> Unit,
    onApprove: (Boolean) -> Unit
) {
    val dateFmt = SimpleDateFormat("dd/MM/yyyy", Locale("es", "NI")).apply { this.timeZone = timeZone }
    val badgeText: String
    val badgeColor = when {
        loan.isSettled -> {
            badgeText = "SALDADO"
            RiskGreen
        }
        loan.isWithoutMovements -> {
            badgeText = "SIN MOVIMIENTOS"
            BurnishedGold
        }
        loan.isActiveOutstanding -> {
            badgeText = "ACTIVO"
            ImperialTeal
        }
        loan.statusEnum == ApprovalStatus.LOCKED_PENDING -> {
            badgeText = "PENDIENTE"
            BurnishedGold
        }
        else -> {
            badgeText = loan.statusEnum.labelEs.uppercase()
            RiskRed
        }
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hr_loan_card_${loan.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            loan.employeeName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            color = badgeColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = badgeColor,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        "${loan.displayFolio} • ${dateFmt.format(Date(loan.createdAt))} • ${loan.frequencyEnum.labelEs} (${loan.effectiveDurationPeriods}) • ${loan.interestRatePct}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Saldo", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        formatMoney(loan.remainingBalance),
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = if (loan.remainingBalance > 0.01) BurnishedGold else RiskGreen
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Capital: ${formatMoney(loan.principalAmount)} • ${loan.repaymentModeEnum.shortLabelEs}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "Cuota: ${formatMoney(loan.periodicDeductionAmount)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Abono Cap: ${formatMoney(loan.totalCapitalPaid)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = RiskGreen,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Intereses Pag.: ${formatMoney(loan.totalInterestPaid)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ImperialTeal,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (loan.statusEnum == ApprovalStatus.LOCKED_PENDING && canManage) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = onEditTerms,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("edit_loan_terms_${loan.id}")
                    ) {
                        Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ajustar")
                    }
                }
                SwipeToConfirmBar(
                    label = "Deslizar para Desembolsar Préstamo",
                    confirmColor = RiskGreen,
                    onConfirmed = { onApprove(true) },
                    onRejected = { onApprove(false) },
                    testTagPrefix = "approve_loan_${loan.id}"
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (loan.isActiveOutstanding && canManage) {
                        Button(
                            onClick = onRecordPayment,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("repay_loan_${loan.id}")
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Registrar Pago", maxLines = 1)
                        }
                    } else if (loan.isSettled && onOpenCancellationReceipt != null) {
                        Button(
                            onClick = onOpenCancellationReceipt,
                            colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("cancel_receipt_loan_${loan.id}")
                        ) {
                            Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Recibo Cancel.", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenStatement,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("statement_loan_${loan.id}")
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Estado de Cuenta", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoanFlowMetricTile(
    label: String,
    value: String,
    subtitle: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.10f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HrLoanMovementCompactRow(
    mov: HrLoanFundMovementEntity,
    timeZone: TimeZone
) {
    val dateFmt = SimpleDateFormat("dd/MM/yy HH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
    val color = if (mov.isInflow) RiskGreen else RiskRed
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (mov.isInflow) Icons.Default.ArrowDownward else Icons.Default.ArrowUpward,
                contentDescription = if (mov.isInflow) "Entrada" else "Salida",
                tint = color,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "${mov.userFullName.ifBlank { mov.actorName }} • ${mov.movementTypeEnum.shortLabelEs}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${dateFmt.format(Date(mov.createdAt))} • ${mov.folioNumber}" +
                        if (mov.periodLabel.isNotBlank()) " • ${mov.periodLabel}" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "${if (mov.isInflow) "+" else "-"}${formatMoney(mov.amount)}",
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = color
                )
                Text(
                    "Saldo: ${formatMoney(mov.balanceAfter)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/**
 * Structured multi-column rows & columns table for Caja Chica de Préstamos history:
 * Fecha | Usuario | Tipo | Monto | Saldo
 */
@Composable
private fun HrLoanPettyCashTable(
    movements: List<HrLoanFundMovementEntity>,
    timeZone: TimeZone
) {
    val dateFmt = SimpleDateFormat("dd/MM/yy\nHH:mm", Locale("es", "NI")).apply { this.timeZone = timeZone }
    val scrollState = rememberScrollState()

    if (movements.isEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Sin movimientos de entrada o salida en el rango seleccionado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
        return
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hr_loan_petty_cash_table")
    ) {
        Column(modifier = Modifier.horizontalScroll(scrollState)) {
            // Header Row
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Fecha", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.width(76.dp))
                Text("Usuario", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.width(126.dp))
                Text("Tipo", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.width(104.dp))
                Text("Monto", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.End, modifier = Modifier.width(86.dp))
                Text("Saldo", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onPrimary, textAlign = TextAlign.End, modifier = Modifier.width(86.dp))
            }

            // Data Rows
            movements.forEachIndexed { idx, mov ->
                val bg = if (idx % 2 == 0) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                }
                val amtColor = if (mov.isInflow) RiskGreen else RiskRed
                val typeColor = when (mov.movementTypeEnum) {
                    HrLoanFundMovementType.LOAN_DISBURSEMENT -> RiskRed
                    HrLoanFundMovementType.FUND_DEPOSIT_CAJA -> BurnishedGold
                    HrLoanFundMovementType.INTEREST_PAYMENT -> ImperialTeal
                    else -> RiskGreen
                }

                Row(
                    modifier = Modifier
                        .background(bg)
                        .padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        dateFmt.format(Date(mov.createdAt)),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(76.dp)
                    )
                    Column(modifier = Modifier.width(126.dp).padding(end = 4.dp)) {
                        Text(
                            mov.userFullName.ifBlank { mov.actorName.ifBlank { "Caja" } },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (mov.loanFolio.isNotBlank() || mov.folioNumber.isNotBlank()) {
                            Text(
                                mov.loanFolio.ifBlank { mov.folioNumber },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        color = typeColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.width(100.dp).padding(end = 4.dp)
                    ) {
                        Text(
                            mov.movementTypeEnum.shortLabelEs,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = typeColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        "${if (mov.isInflow) "+" else "-"}${formatMoney(mov.amount)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = amtColor,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(86.dp)
                    )
                    Text(
                        formatMoney(mov.balanceAfter),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                        modifier = Modifier.width(86.dp)
                    )
                }
                if (idx < movements.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
            }
        }
    }
}
