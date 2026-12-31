package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ApprovalStatus
import com.example.data.local.LoanPaymentFrequency
import com.example.data.local.LoanRepaymentMode
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.data.repository.HrLoanEngine
import com.example.data.repository.HrManagementEngine
import com.example.data.repository.LoanCreationResult
import com.example.ui.components.formatMoney
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.DeepInkText
import com.example.ui.theme.ImperialTeal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RiskAmberContainer
import com.example.ui.theme.RiskGreen
import com.example.ui.theme.RiskRed
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.TimeZone
import kotlin.math.round

@Composable
fun HrNewLoanDialog(
    uiState: MainUiState,
    viewModel: MainViewModel,
    actor: UserEntity,
    onDismiss: () -> Unit,
    onLoanCreated: (LoanCreationResult) -> Unit
) {
    val timeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val nowMs = uiState.serverClock.currentServerMillis()

    val eligibleUsers = remember(uiState.scopedUsers, actor) {
        uiState.scopedUsers
            .filter { u ->
                u.isActive && !u.isLiquidated && u.roleEnum != UserRole.OWNER && (
                    actor.roleEnum != UserRole.ADMINISTRATOR ||
                        (u.roleEnum.isStandardSeller && (u.administratorId == actor.id || u.createdByUserId == actor.id))
                    )
            }
            .sortedBy { it.fullName.lowercase() }
    }

    val availableRoleCategories = remember(eligibleUsers) {
        eligibleUsers.map { it.roleEnum }.distinct().sortedBy { it.ordinal }
    }
    var selectedRoleCategory by remember { mutableStateOf<UserRole?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    val filteredUsers = remember(eligibleUsers, selectedRoleCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        eligibleUsers.filter { u ->
            (selectedRoleCategory == null || u.roleEnum == selectedRoleCategory) &&
                (q.isBlank() ||
                    u.fullName.lowercase().contains(q) ||
                    u.username.lowercase().contains(q) ||
                    u.idNumber.lowercase().contains(q) ||
                    u.roleEnum.labelEs.lowercase().contains(q))
        }
    }

    var selectedUserId by remember { mutableStateOf(eligibleUsers.firstOrNull()?.id ?: "") }
    LaunchedEffect(filteredUsers) {
        if (filteredUsers.isNotEmpty() && filteredUsers.none { it.id == selectedUserId }) {
            selectedUserId = filteredUsers.first().id
        }
    }
    val selectedUser = remember(filteredUsers, eligibleUsers, selectedUserId) {
        filteredUsers.firstOrNull { it.id == selectedUserId }
            ?: filteredUsers.firstOrNull()
            ?: eligibleUsers.firstOrNull()
    }

    // Active loan check: strictly deny more than 1 active/pending loan per user
    val existingActiveLoan = remember(selectedUser, uiState.scopedLoans) {
        selectedUser?.let { u ->
            uiState.scopedLoans.firstOrNull { loan ->
                loan.employeeId == u.id &&
                    loan.statusEnum != ApprovalStatus.REJECTED &&
                    loan.remainingBalance > 0.01
            }
        }
    }

    // Calculate selected user's accrued prestaciones to date and suggested loan amount
    val benefitsAccrual = remember(
        selectedUser,
        uiState.scopedHrBenefitSettlements,
        uiState.booths,
        uiState.scopedDraws,
        uiState.scopedTickets,
        uiState.users,
        uiState.scopedSellerNonWorkedShifts,
        uiState.scopedSubstituteShifts,
        uiState.scopedLoans,
        uiState.scopedPayrollReceipts,
        uiState.scopedHrHolidays,
        uiState.scopedHrBenefitOverrides,
        uiState.scopedRotatorBoothAssignments,
        nowMs
    ) {
        selectedUser?.let { u ->
            HrManagementEngine.computeAguinaldoAndVacacionesToDate(
                user = u,
                benefitSettlements = uiState.scopedHrBenefitSettlements,
                allBooths = uiState.booths,
                allDraws = uiState.scopedDraws,
                allTickets = uiState.scopedTickets,
                allUsers = uiState.users,
                nonWorkedShifts = uiState.scopedSellerNonWorkedShifts,
                substituteShifts = uiState.scopedSubstituteShifts,
                internalLoans = uiState.scopedLoans,
                payrollReceipts = uiState.scopedPayrollReceipts,
                holidays = uiState.scopedHrHolidays,
                benefitOverrides = uiState.scopedHrBenefitOverrides,
                rotatorAssignments = uiState.scopedRotatorBoothAssignments,
                asOfMillis = nowMs,
                timeZone = timeZone
            )
        }
    }

    val indemnizacionAccrued = remember(selectedUser, benefitsAccrual, nowMs) {
        if (selectedUser == null || benefitsAccrual == null) 0.0
        else {
            val seniorityDays = (((nowMs - selectedUser.effectiveStartDateMillis).coerceAtLeast(0L)) / 86_400_000L).toInt()
            HrManagementEngine.computeArt45Indemnizacion(benefitsAccrual.averageMonthlyPay, seniorityDays)
        }
    }

    val totalPrestacionesGenerated = remember(benefitsAccrual, indemnizacionAccrued) {
        HrManagementEngine.roundMoney(
            (benefitsAccrual?.aguinaldoGeneratedAmount ?: 0.0) +
                (benefitsAccrual?.vacacionesGeneratedAmount ?: 0.0) +
                indemnizacionAccrued
        )
    }

    val suggestedLoanAmount = remember(totalPrestacionesGenerated) {
        if (totalPrestacionesGenerated >= 100.0) {
            round(totalPrestacionesGenerated / 10.0) * 10.0
        } else {
            HrManagementEngine.roundMoney(totalPrestacionesGenerated)
        }
    }

    var principalTxt by remember { mutableStateOf("") }
    var interestPctTxt by remember { mutableStateOf("5") }
    var durationTxt by remember { mutableStateOf("6") }
    var frequency by remember { mutableStateOf(LoanPaymentFrequency.BIWEEKLY) }
    var repaymentMode by remember { mutableStateOf(LoanRepaymentMode.AMORTIZED) }
    var notesTxt by remember { mutableStateOf("") }
    var debitCajaEnabled by remember { mutableStateOf(false) }
    var customCajaTransferTxt by remember { mutableStateOf("") }

    // Pre-suggest loan amount similar to user's accrued prestaciones whenever user changes
    LaunchedEffect(selectedUser?.id, suggestedLoanAmount) {
        if (suggestedLoanAmount > 0.0) {
            principalTxt = if (suggestedLoanAmount % 1.0 == 0.0) {
                suggestedLoanAmount.toLong().toString()
            } else {
                "%.2f".format(java.util.Locale.US, suggestedLoanAmount)
            }
        } else if (principalTxt.isBlank()) {
            principalTxt = "500"
        }
        debitCajaEnabled = false
        customCajaTransferTxt = ""
    }

    val principalVal = principalTxt.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val interestPctVal = interestPctTxt.toDoubleOrNull()?.coerceIn(0.0, 100.0) ?: 0.0
    val durationVal = durationTxt.toIntOrNull()?.coerceIn(1, 60) ?: 1

    val loanFundBalance = uiState.systemPrefs.loanFundBalance
    val cajaBalance = uiState.systemPrefs.capitalBancaBalance
    val isFundInsufficient = principalVal > loanFundBalance
    val shortfall = HrManagementEngine.roundMoney((principalVal - loanFundBalance).coerceAtLeast(0.0))

    LaunchedEffect(shortfall, isFundInsufficient) {
        if (isFundInsufficient && customCajaTransferTxt.isBlank()) {
            customCajaTransferTxt = "%.2f".format(java.util.Locale.US, shortfall)
        }
    }

    var sentCajaRequestFolio by remember { mutableStateOf<String?>(null) }
    val transferAmtVal = (customCajaTransferTxt.toDoubleOrNull() ?: shortfall).coerceAtLeast(shortfall)
    val cajaHasEnough = cajaBalance >= transferAmtVal

    val schedulePreview = remember(principalVal, interestPctVal, durationVal, frequency, repaymentMode, nowMs, timeZone.id) {
        HrLoanEngine.computeLoanSchedulePreview(
            principal = principalVal,
            interestRatePct = interestPctVal,
            durationPeriods = durationVal,
            frequency = frequency,
            repaymentMode = repaymentMode,
            startDateMillis = nowMs,
            timeZone = timeZone
        )
    }

    val canSubmit = selectedUser != null &&
        existingActiveLoan == null &&
        principalVal > 0.0 &&
        (!isFundInsufficient || (debitCajaEnabled && cajaHasEnough))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Savings, contentDescription = null, tint = ImperialTeal)
                Text("Nuevo Préstamo Interno RRHH", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Live Loan Petty Cash vs Caja strip
                Surface(
                    color = ImperialTeal.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Fondo para Préstamos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                formatMoney(loanFundBalance),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = if (isFundInsufficient) RiskRed else RiskGreen
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Finanzas de Caja", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                formatMoney(cajaBalance),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = ImperialTeal
                            )
                        }
                    }
                }

                // User Category Filter Chips (Categorías por Tipo de Usuario)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Categoría de Usuario:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hr_new_loan_role_categories"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item(key = "role_all") {
                            FilterChip(
                                selected = selectedRoleCategory == null,
                                onClick = { selectedRoleCategory = null },
                                label = { Text("Todos (${eligibleUsers.size})", maxLines = 1) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_new_loan_cat_all")
                            )
                        }
                        items(availableRoleCategories, key = { it.name }) { role ->
                            val roleCount = eligibleUsers.count { it.roleEnum == role }
                            FilterChip(
                                selected = selectedRoleCategory == role,
                                onClick = { selectedRoleCategory = role },
                                label = { Text("${role.labelEs} ($roleCount)", maxLines = 1) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_new_loan_cat_${role.name.lowercase()}")
                            )
                        }
                    }
                }

                // User Search & Selector
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Buscar colaborador (nombre, cédula, rol)") },
                    leadingIcon = { Icon(Icons.Default.PersonSearch, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_new_loan_user_search")
                )

                if (filteredUsers.isEmpty()) {
                    Text(
                        "No hay colaboradores internos en esta categoría.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskRed
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            filteredUsers.take(8).forEach { u ->
                                val hasActive = uiState.scopedLoans.any {
                                    it.employeeId == u.id && it.statusEnum != ApprovalStatus.REJECTED && it.remainingBalance > 0.01
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { selectedUserId = u.id }
                                        .padding(horizontal = 4.dp)
                                        .testTag("hr_new_loan_user_${u.id}")
                                ) {
                                    RadioButton(
                                        selected = selectedUser?.id == u.id,
                                        onClick = { selectedUserId = u.id }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            u.fullName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            "${u.roleEnum.labelEs} • ${u.compensationDisplayLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (hasActive) {
                                        Surface(
                                            color = RiskRed.copy(alpha = 0.14f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                "CON PRÉSTAMO",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RiskRed,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            if (filteredUsers.size > 8) {
                                Text(
                                    "Mostrando 8 de ${filteredUsers.size}. Use el buscador para filtrar.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                // Active Loan Denial Banner
                if (existingActiveLoan != null && selectedUser != null) {
                    Surface(
                        color = RiskRed.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, RiskRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hr_new_loan_active_blocker")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Block, contentDescription = null, tint = RiskRed, modifier = Modifier.size(22.dp))
                            Column {
                                Text(
                                    "Préstamo Denegado (Máx. 1 Activo)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                                Text(
                                    "${selectedUser.fullName} ya tiene el préstamo ${existingActiveLoan.displayFolio} activo con saldo ${formatMoney(existingActiveLoan.remainingBalance)}. Debe saldarlo antes de solicitar otro.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                // Accrued Prestaciones Preview & Suggested Amount
                if (selectedUser != null && benefitsAccrual != null) {
                    Surface(
                        color = RiskGreen.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hr_new_loan_prestaciones_card")
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Prestaciones Generadas a la Fecha",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskGreen
                                )
                                Text(
                                    formatMoney(totalPrestacionesGenerated),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskGreen
                                )
                            }
                            Text(
                                "Aguinaldo: ${formatMoney(benefitsAccrual.aguinaldoGeneratedAmount)} • Vacaciones: ${formatMoney(benefitsAccrual.vacacionesGeneratedAmount)} • Indem.: ${formatMoney(indemnizacionAccrued)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (suggestedLoanAmount > 0.0) {
                                OutlinedButton(
                                    onClick = {
                                        principalTxt = if (suggestedLoanAmount % 1.0 == 0.0) {
                                            suggestedLoanAmount.toLong().toString()
                                        } else {
                                            "%.2f".format(java.util.Locale.US, suggestedLoanAmount)
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("hr_new_loan_apply_suggested_btn")
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = BurnishedGold)
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        "Sugerido por Prestaciones: ${formatMoney(suggestedLoanAmount)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Loan Terms Configuration
                OutlinedTextField(
                    value = principalTxt,
                    onValueChange = { principalTxt = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Monto del Préstamo (C$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_new_loan_principal_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = interestPctTxt,
                        onValueChange = { interestPctTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Porcentaje (%)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hr_new_loan_interest_input")
                    )
                    OutlinedTextField(
                        value = durationTxt,
                        onValueChange = { durationTxt = it.filter { c -> c.isDigit() } },
                        label = { Text("Duración (Periodos)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hr_new_loan_duration_input")
                    )
                }

                // Payment Frequency (Semanal / Quincenal / Mensual)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Tipo de Pago de Porcentaje (Frecuencia):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LoanPaymentFrequency.entries.forEach { freq ->
                            FilterChip(
                                selected = frequency == freq,
                                onClick = { frequency = freq },
                                label = { Text(freq.labelEs, maxLines = 1) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_new_loan_freq_${freq.name.lowercase()}")
                            )
                        }
                    }
                }

                // Repayment Mode: Solo Intereses vs Debitar Gradualmente (Capital + Intereses)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Modalidad de Pago:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LoanRepaymentMode.entries.forEach { mode ->
                        val selected = repaymentMode == mode
                        Surface(
                            selected = selected,
                            onClick = { repaymentMode = mode },
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("hr_new_loan_mode_${mode.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RadioButton(selected = selected, onClick = { repaymentMode = mode })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        mode.shortLabelEs,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        mode.labelEs,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Insufficient Loan Fund -> Send Request Message to Departamento de Caja OR Direct Debit
                if (isFundInsufficient && existingActiveLoan == null) {
                    Surface(
                        color = RiskAmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.5.dp, BurnishedGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hr_new_loan_insufficient_fund_box")
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = DeepInkText)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Fondo Insuficiente para Desembolso",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = DeepInkText
                                    )
                                    Text(
                                        "Fondo actual: ${formatMoney(loanFundBalance)} • Faltante: ${formatMoney(shortfall)} • Disponible en Caja: ${formatMoney(cajaBalance)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText
                                    )
                                }
                            }
                            HorizontalDivider(color = BurnishedGold.copy(alpha = 0.45f))

                            OutlinedTextField(
                                value = customCajaTransferTxt,
                                onValueChange = { customCajaTransferTxt = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Monto a Solicitar / Debitar de Caja (Mín. ${formatMoney(shortfall)})") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("hr_new_loan_caja_transfer_input")
                            )

                            // Primary Cross-Department Flow: Send Debit Request Message to Departamento de Caja
                            Button(
                                onClick = {
                                    val reasonMsg = notesTxt.trim().ifBlank {
                                        "Solicitud de giro de Caja para préstamo de ${selectedUser?.fullName ?: "colaborador"} por ${formatMoney(principalVal)} (faltante ${formatMoney(shortfall)})"
                                    }
                                    viewModel.requestCajaDebitForLoanFund(
                                        requestedAmount = transferAmtVal,
                                        targetEmployee = selectedUser,
                                        reason = reasonMsg,
                                        onCreated = { req -> sentCajaRequestFolio = req.folioNumber }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_new_loan_send_caja_request_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Solicitar Débito al Departamento de Caja (${formatMoney(transferAmtVal)})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            if (sentCajaRequestFolio != null) {
                                Surface(
                                    color = RiskGreen.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, RiskGreen),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("hr_new_loan_caja_request_sent_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = RiskGreen, modifier = Modifier.size(16.dp))
                                        Text(
                                            "Mensaje enviado a Caja ($sentCajaRequestFolio). Cuando Caja gire los fondos, el saldo se acreditará automáticamente y quedará en Auditoría.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DeepInkText,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = BurnishedGold.copy(alpha = 0.35f))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable { debitCajaEnabled = !debitCajaEnabled },
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Debitar de Caja ahora y Desembolsar",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepInkText
                                    )
                                    Text(
                                        "Ejecuta el giro inmediato desde Caja, genera el comprobante y registra en Auditoría.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText.copy(alpha = 0.85f)
                                    )
                                }
                                Switch(
                                    checked = debitCajaEnabled,
                                    onCheckedChange = { debitCajaEnabled = it },
                                    modifier = Modifier.testTag("hr_new_loan_debit_caja_switch")
                                )
                            }
                            if (debitCajaEnabled) {
                                if (!cajaHasEnough) {
                                    Text(
                                        "Fondos insuficientes en Finanzas de Caja (${formatMoney(cajaBalance)}).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = RiskGreen, modifier = Modifier.size(16.dp))
                                        Text(
                                            "Se debitará ${formatMoney(transferAmtVal)} de Caja y se generará el reporte oficial de débito.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DeepInkText,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notesTxt,
                    onValueChange = { notesTxt = it },
                    label = { Text("Observaciones / Motivo (Opcional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_new_loan_notes_input")
                )

                // Complete Generated Installment Schedule at Bottom of Form
                if (principalVal > 0.0 && schedulePreview.installments.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hr_new_loan_installments_schedule")
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Default.CalendarMonth,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Plan de Cuotas Generado",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        "${schedulePreview.durationPeriods} cuotas • ${schedulePreview.frequency.labelEs} • ${schedulePreview.repaymentMode.shortLabelEs}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Summary KPI strip
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(6.dp)) {
                                        Text("Total Intereses", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                                        Text(
                                            formatMoney(schedulePreview.totalEstimatedInterest),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = BurnishedGold
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(6.dp)) {
                                        Text("Debitar / Cuota", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                                        Text(
                                            formatMoney(schedulePreview.periodicPayment),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(6.dp)) {
                                        Text("Total a Pagar", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                        Text(
                                            formatMoney(schedulePreview.totalEstimatedRepayment),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    }
                                }
                            }

                            // Table Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 6.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("#", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                                Text("Fecha Pago", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.1f))
                                Text("Cap./Int.", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.2f))
                                Text("A Debitar", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }

                            // Generated Rows
                            schedulePreview.installments.forEachIndexed { idx, row ->
                                val rowBg = if (idx % 2 == 0) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(rowBg, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 5.dp)
                                        .testTag("hr_new_loan_installment_row_${row.installmentNumber}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${row.installmentNumber}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.width(24.dp)
                                    )
                                    Column(modifier = Modifier.weight(1.1f)) {
                                        Text(
                                            row.dueDateLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                        Text(
                                            schedulePreview.frequency.labelEs,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1.2f)) {
                                        Text(
                                            "C: ${formatMoney(row.capitalAmount)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            maxLines = 1
                                        )
                                        Text(
                                            "I: ${formatMoney(row.interestAmount)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = BurnishedGold,
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        formatMoney(row.totalDebitAmount),
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                onClick = {
                    val target = selectedUser ?: return@Button
                    viewModel.createInternalLoanByHr(
                        employee = target,
                        principal = principalVal,
                        interestPct = interestPctVal,
                        durationPeriods = durationVal,
                        frequency = frequency,
                        repaymentMode = repaymentMode,
                        notes = notesTxt,
                        debitCajaIfInsufficient = isFundInsufficient && debitCajaEnabled,
                        customCajaTransferAmount = if (isFundInsufficient && debitCajaEnabled) transferAmtVal else 0.0,
                        onResult = { res ->
                            onLoanCreated(res)
                        }
                    )
                },
                colors = com.example.ui.components.createActionButtonColors(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hr_new_loan_confirm_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isFundInsufficient && debitCajaEnabled) "Debitar Caja y Crear" else "Desembolsar Préstamo"
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("hr_new_loan_cancel_btn")
            ) {
                Text("Cancelar")
            }
        }
    )
}
