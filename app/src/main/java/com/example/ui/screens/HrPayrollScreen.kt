package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.security.BiometricAuthHelper
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HrPayrollScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val actor = uiState.currentUser ?: return
    val isExecutive = actor.roleEnum.isExecutive

    var subTab by remember { mutableIntStateOf(0) } // 0=Nómina, 1=Suplentes, 2=Asist./Eval., 3=Préstamos
    var showGeneratePayrollDialog by remember { mutableStateOf(false) }
    var showAssignSubstituteDialog by remember { mutableStateOf(false) }
    var showRequestLoanDialog by remember { mutableStateOf(false) }
    var editingLoanTarget by remember { mutableStateOf<InternalLoanEntity?>(null) }
    var repayLoanTarget by remember { mutableStateOf<InternalLoanEntity?>(null) }
    var showEvalDialog by remember { mutableStateOf(false) }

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
                    shape = SegmentedButtonDefaults.itemShape(0, 4),
                    modifier = Modifier.testTag("hr_tab_payroll")
                ) { Text("Nómina", maxLines = 1) }
                SegmentedButton(
                    selected = subTab == 1,
                    onClick = { subTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 4),
                    modifier = Modifier.testTag("hr_tab_substitutes")
                ) { Text("Supl.", maxLines = 1) }
                SegmentedButton(
                    selected = subTab == 2,
                    onClick = { subTab = 2 },
                    shape = SegmentedButtonDefaults.itemShape(2, 4),
                    modifier = Modifier.testTag("hr_tab_attendance")
                ) { Text("Asist.", maxLines = 1) }
                SegmentedButton(
                    selected = subTab == 3,
                    onClick = { subTab = 3 },
                    shape = SegmentedButtonDefaults.itemShape(3, 4),
                    modifier = Modifier.testTag("hr_tab_loans")
                ) { Text("Prést.", maxLines = 1) }
            }
        }

        if (subTab == 0) {
            item {
                SectionHeader(
                    title = "Recibos de Pago Detallados (RRHH)",
                    subtitle = "Admin paga Vendedores • Caja paga Admin/Gerencia • Bloqueo Liquidado anti-duplicado",
                    action = {
                        if (isExecutive || actor.roleEnum == UserRole.HR) {
                            Button(
                                onClick = { showGeneratePayrollDialog = true },
                                modifier = Modifier.testTag("open_generate_payroll_btn")
                            ) {
                                Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Generar")
                            }
                        }
                    }
                )
            }

            if (uiState.scopedPayrollReceipts.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No hay recibos de nómina generados en este periodo.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(uiState.scopedPayrollReceipts, key = { it.id }) { r ->
                val statusColor = when (r.statusEnum) {
                    PayrollStatus.PENDING_APPROVAL -> RiskAmber
                    PayrollStatus.APPROVED -> InfoBlue
                    PayrollStatus.LIQUIDADO -> RiskGreen
                }
                val canExecute = r.statusEnum == PayrollStatus.APPROVED &&
                    (actor.role == r.paidByRole || isExecutive)
                val empRecord = uiState.users.firstOrNull { it.id == r.employeeId }
                val empBoothLabel = if (empRecord?.roleEnum?.isStandardSeller == true) {
                    val bName = empRecord.assignedBoothName.ifBlank {
                        uiState.booths.firstOrNull { it.assignedSellerId == empRecord.id }?.name.orEmpty()
                    }
                    " • Puesto: ${bName.ifBlank { "Sin puesto" }}"
                } else ""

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
                                Text("${r.employeeName} • ${r.periodLabel}", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Días: ${r.daysWorked} • Ejecuta pago: ${r.paidByRole}$empBoothLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(color = statusColor.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = r.statusEnum.labelEs,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        HorizontalDivider()
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Base: ${formatMoney(r.baseSalary)}", style = MaterialTheme.typography.bodySmall)
                            Text("Comisiones: ${formatMoney(r.commissions)}", style = MaterialTheme.typography.bodySmall)
                            Text("Bono/Fer: ${formatMoney(r.holidayAndBonus)}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (r.shiftDeductions > 0.0 || r.substituteCredits > 0.0) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Ausencias Sorteo: -${formatMoney(r.shiftDeductions)}", style = MaterialTheme.typography.bodySmall, color = RiskRed)
                                Text("Suplencias: +${formatMoney(r.substituteCredits)}", style = MaterialTheme.typography.bodySmall, color = RiskGreen)
                            }
                        }
                        if (r.loanCapitalDeduction > 0.0 || r.loanInterestDeduction > 0.0) {
                            Text(
                                "Préstamo Interno: Capital -${formatMoney(r.loanCapitalDeduction)} • Interés -${formatMoney(r.loanInterestDeduction)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskRed
                            )
                        }
                        Text(
                            "Reserva Ley (Caja Prestaciones): Vac ${formatMoney(r.vacationAccrual)} • Aguin ${formatMoney(r.aguinaldoAccrual)} • Prest ${formatMoney(r.severanceAccrual)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("NETO A PAGAR", style = MaterialTheme.typography.labelLarge)
                            Text(
                                formatMoney(r.netPayable),
                                style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = RiskGreen
                            )
                        }

                        if (r.statusEnum == PayrollStatus.PENDING_APPROVAL && isExecutive) {
                            SwipeToConfirmBar(
                                label = "Deslizar para Aprobar Recibo (Gerencia)",
                                confirmColor = InfoBlue,
                                onConfirmed = { viewModel.approvePayrollReceipt(r) },
                                testTagPrefix = "approve_payroll_${r.id}"
                            )
                        } else if (canExecute) {
                            SwipeToConfirmBar(
                                label = "Deslizar para Liquidar y Bloquear Pago",
                                confirmColor = RiskGreen,
                                onConfirmed = { viewModel.executePayrollDisbursement(r) },
                                testTagPrefix = "pay_payroll_${r.id}"
                            )
                        }
                    }
                }
            }
        } else if (subTab == 1) {
            // Dedicated Substitute / Rotator Movement History & Earnings Panel
            item {
                SectionHeader(
                    title = "Historial de Movimientos y Sorteos de Rotadores",
                    subtitle = "Control RRHH de puestos asignados, historial de movimientos del rotador para cálculo de pago y viáticos deducibles en Caja",
                    action = {
                        if (actor.roleEnum in listOf(UserRole.OWNER, UserRole.MANAGEMENT, UserRole.ADMINISTRATOR, UserRole.HR)) {
                            Button(
                                onClick = { showAssignSubstituteDialog = true },
                                modifier = Modifier.testTag("open_assign_substitute_btn")
                            ) {
                                Icon(Icons.Default.SwapCalls, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Asignar")
                            }
                        }
                    }
                )
            }

            // Summary per Rotator (Assigned Booth + Movement History Totals)
            val rotators = uiState.scopedUsers.filter { it.roleEnum == UserRole.ROTATOR }
            if (rotators.isNotEmpty()) {
                items(rotators, key = { "summary_${it.id}" }) { rot ->
                    val shifts = uiState.scopedSubstituteShifts.filter { it.rotatorId == rot.id }
                    val totalEarned = shifts.sumOf { it.shiftWageAmount }
                    val totalMinutes = shifts.sumOf { it.durationMinutes }
                    val boothsVisited = shifts.map { it.boothName }.distinct().joinToString(", ").ifBlank { "Sin movimientos aún" }
                    val totalExpenses = shifts.sumOf { it.totalLogisticalExpenses }
                    val currentBoothName = rot.assignedBoothName.ifBlank {
                        uiState.booths.firstOrNull { it.assignedSellerId == rot.id }?.name.orEmpty()
                    }

                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rotator_summary_${rot.username}")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rot.fullName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = if (currentBoothName.isNotBlank()) "Puesto actual: $currentBoothName" else "Puesto actual: Sin puesto asignado",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (currentBoothName.isNotBlank()) ImperialTeal else RiskAmber,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                RoleChip(role = UserRole.ROTATOR)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Movimientos: ${shifts.size}", style = MaterialTheme.typography.labelLarge)
                                Text("Duración: ${totalMinutes / 60}h ${totalMinutes % 60}m", style = MaterialTheme.typography.labelLarge)
                                Text("Pago Mov.: ${formatMoney(totalEarned)}", style = MaterialTheme.typography.labelLarge, color = RiskGreen)
                            }
                            Text("Historial de puestos visitados: $boothsVisited", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (totalExpenses > 0.0) {
                                Text(
                                    "Comida/Viáticos/Transporte (a Caja, no salario): ${formatMoney(totalExpenses)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BurnishedGold
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.scopedSubstituteShifts.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No hay movimientos o suplencias de rotadores registrados todavía. Cuando un Administrador asigne un Rotador a un puesto, su historial aparecerá automáticamente aquí.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                val movementDateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
                items(uiState.scopedSubstituteShifts, key = { it.id }) { s ->
                    val isAbsenceCoverage = s.absentSellerId.isNotBlank()
                    val dateStr = movementDateFmt.format(Date(s.createdAt))
                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rotator_movement_${s.id}")
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isAbsenceCoverage) {
                                        "${s.rotatorName} cubrió ${s.shiftName} de ${s.absentSellerName}"
                                    } else {
                                        "${s.rotatorName} • ${s.shiftName} → ${s.boothName}"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = dateStr,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = if (isAbsenceCoverage) {
                                    "${s.boothName} • ${s.durationMinutes} min • Transferido: ${formatMoney(s.shiftWageAmount)}"
                                } else {
                                    "${s.absentSellerName} • ${s.durationMinutes} min • Crédito RRHH: ${formatMoney(s.shiftWageAmount)}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (s.totalLogisticalExpenses > 0.0) {
                                Text(
                                    "Caja: Comida ${formatMoney(s.foodExpense)} | Viáticos ${formatMoney(s.viaticosExpense)} | Transp. ${formatMoney(s.transportExpense)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ImperialTeal
                                )
                            }
                        }
                    }
                }
            }
        } else if (subTab == 2) {
            // Biometric Attendance Registration + Staff Performance Evaluations
            item {
                SectionHeader(
                    title = "Registro de Asistencia Biométrica",
                    subtitle = "Entrada y salida con validación biométrica facial/huella contra fraude horario"
                )
            }

            item {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Usuario Activo: ${actor.fullName} (${actor.roleEnum.labelEs})", style = MaterialTheme.typography.titleSmall)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    BiometricAuthHelper.promptBiometric(
                                        context = context,
                                        title = "Asistencia Biométrica (Entrada)",
                                        subtitle = "Valide su rostro o huella para marcar entrada",
                                        onSuccess = { viewModel.recordBiometricAttendance(isCheckIn = true, biometricVerified = true) },
                                        onError = { viewModel.recordBiometricAttendance(isCheckIn = true, biometricVerified = false) }
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                modifier = Modifier.weight(1f).testTag("biometric_checkin_btn")
                            ) {
                                Icon(Icons.Default.Face, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Marcar Entrada")
                            }
                            OutlinedButton(
                                onClick = { viewModel.recordBiometricAttendance(isCheckIn = false, biometricVerified = true) },
                                modifier = Modifier.weight(1f).testTag("biometric_checkout_btn")
                            ) {
                                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Marcar Salida")
                            }
                        }
                    }
                }
            }

            items(uiState.scopedAttendanceLogs.take(15), key = { it.id }) { log ->
                val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
                val inStr = fmt.format(Date(log.checkInTs))
                val outStr = log.checkOutTs?.let { fmt.format(Date(it)) } ?: "En sorteo"
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${log.userName} (${log.userRole})", style = MaterialTheme.typography.titleSmall)
                            Text("Entrada: $inStr • Salida: $outStr", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(color = RiskGreenContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                if (log.biometricVerified) "BIOMÉTRICO" else "MANUAL",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                SectionHeader(
                    title = "Evaluación de Desempeño del Personal",
                    subtitle = "Productividad, puntualidad y cumplimiento de metas para bonos y ascensos",
                    action = {
                        if (actor.roleEnum in listOf(UserRole.OWNER, UserRole.MANAGEMENT, UserRole.HR, UserRole.ADMINISTRATOR)) {
                            Button(onClick = { showEvalDialog = true }, modifier = Modifier.testTag("open_perf_eval_btn")) {
                                Icon(Icons.Default.Grade, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Evaluar")
                            }
                        }
                    }
                )
            }

            if (uiState.scopedPerformanceEvals.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Sin evaluaciones de desempeño registradas aún.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(14.dp))
                    }
                }
            } else {
                items(uiState.scopedPerformanceEvals, key = { it.id }) { ev ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(ev.userName, style = MaterialTheme.typography.titleMedium)
                                Text("Por ${ev.evaluatedBy}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Productividad: ${ev.productivityScore}%", style = MaterialTheme.typography.labelLarge, color = ImperialTeal)
                                Text("Puntualidad: ${ev.punctualityScore}%", style = MaterialTheme.typography.labelLarge, color = RiskGreen)
                                Text("Meta: ${ev.goalAttainmentPct}%", style = MaterialTheme.typography.labelLarge, color = BurnishedGold)
                            }
                            if (ev.notes.isNotBlank()) {
                                Text(ev.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        } else {
            // Benefits & Severance Reserve Fund + Internal Loans
            item {
                StatMetricCard(
                    title = "Caja de Prestaciones y Beneficios (Fondo Acumulativo)",
                    value = formatMoney(uiState.systemPrefs.benefitsReserveBalance),
                    subtitle = "Segregado del flujo operativo • Financia préstamos internos",
                    icon = Icons.Default.Savings,
                    accentColor = RiskGreen,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                SectionHeader(
                    title = "Préstamos Internos de Personal",
                    subtitle = if (actor.roleEnum == UserRole.ADMINISTRATOR) {
                        "Facultad exclusiva de Administrador • ID: ${actor.id.take(8).uppercase()} • Solo Vendedores/Rotadores propios"
                    } else {
                        "Emisión exclusiva del Administrador asignado • Supervisión y deducción automática en planilla"
                    },
                    action = {
                        if (actor.roleEnum == UserRole.ADMINISTRATOR) {
                            Button(
                                onClick = { showRequestLoanDialog = true },
                                modifier = Modifier.testTag("open_request_loan_btn")
                            ) {
                                Icon(Icons.Default.RequestQuote, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Préstamo")
                            }
                        }
                    }
                )
            }

            item {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Policy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = if (actor.roleEnum == UserRole.ADMINISTRATOR) {
                                "Vinculación por defecto (administrator_id = ${actor.id.take(8).uppercase()}): Solo puede ver, gestionar y generar préstamos a los Vendedores y Rotadores registrados bajo su cuenta."
                            } else {
                                "Normativa General: Únicamente el rol Administrador puede generar y gestionar préstamos internos para sus Vendedores y Rotadores vinculados por administrator_id."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            if (uiState.scopedLoans.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (actor.roleEnum == UserRole.ADMINISTRATOR) {
                                "No hay préstamos registrados para sus Vendedores/Rotadores vinculados."
                            } else {
                                "No hay préstamos internos registrados. Solo cada Administrador puede generar préstamos para sus usuarios vinculados."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(uiState.scopedLoans, key = { it.id }) { loan ->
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
                            Column {
                                Text(loan.employeeName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Capital: ${formatMoney(loan.principalAmount)} • Interés: ${loan.interestRatePct}% • ${loan.totalInstallments} cuotas" +
                                        if (loan.administratorId.isNotBlank()) " • Admin: ${loan.administratorId.take(8).uppercase()}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "Saldo: ${formatMoney(loan.remainingBalance)}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = if (loan.remainingBalance > 0.01) BurnishedGold else RiskGreen
                            )
                        }
                        Text(
                            "Cuota nómina: Cap ${formatMoney(loan.installmentCapital)} + Int ${formatMoney(loan.installmentInterest)} • Estado: ${loan.statusEnum.labelEs}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val isOwningAdmin = actor.roleEnum == UserRole.ADMINISTRATOR && loan.administratorId == actor.id
                        if (loan.statusEnum == ApprovalStatus.LOCKED_PENDING && isOwningAdmin) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                TextButton(
                                    onClick = { editingLoanTarget = loan },
                                    modifier = Modifier.testTag("edit_loan_terms_${loan.id}")
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ajustar Cuotas / Interés")
                                }
                            }
                            SwipeToConfirmBar(
                                label = "Deslizar para Desembolsar Préstamo",
                                confirmColor = RiskGreen,
                                onConfirmed = { viewModel.approveInternalLoan(loan, approve = true) },
                                onRejected = { viewModel.approveInternalLoan(loan, approve = false) },
                                testTagPrefix = "approve_loan_${loan.id}"
                            )
                        } else if (loan.statusEnum == ApprovalStatus.APPROVED && loan.remainingBalance > 0.01 && isOwningAdmin) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { repayLoanTarget = loan },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("repay_loan_${loan.id}")
                                ) {
                                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Registrar Abono / Cuota")
                                }
                            }
                        } else if (loan.statusEnum == ApprovalStatus.APPROVED && loan.remainingBalance <= 0.01) {
                            Text(
                                text = "Préstamo saldado en su totalidad",
                                style = MaterialTheme.typography.labelMedium,
                                color = RiskGreen
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Dialog: Generate Payroll Receipt ---
    if (showGeneratePayrollDialog) {
        val employees = uiState.scopedUsers.filter { it.roleEnum != UserRole.OWNER }
        var empId by remember { mutableStateOf(employees.firstOrNull()?.id ?: "") }
        var period by remember { mutableStateOf("Quincena Actual") }
        var daysTxt by remember { mutableStateOf("15") }

        AlertDialog(
            onDismissRequest = { showGeneratePayrollDialog = false },
            title = { Text("Generar Recibo Detallado RRHH") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(value = period, onValueChange = { period = it }, label = { Text("Etiqueta de Periodo / Sorteo") }, singleLine = true)
                    OutlinedTextField(value = daysTxt, onValueChange = { daysTxt = it.filter { c -> c.isDigit() } }, label = { Text("Días Laborados") }, singleLine = true)
                    Text("Seleccione Empleado:", style = MaterialTheme.typography.labelLarge)
                    if (employees.isEmpty()) {
                        Text("Cree empleados en Operaciones → Usuarios primero.", color = RiskRed, style = MaterialTheme.typography.bodySmall)
                    } else {
                        val selectedEmp = employees.firstOrNull { it.id == empId }
                        if (selectedEmp?.roleEnum == UserRole.ROTATOR) {
                            val rotMovements = uiState.scopedSubstituteShifts.filter { it.rotatorId == selectedEmp.id }
                            val rotCredits = rotMovements.sumOf { it.shiftWageAmount }
                            val rotBooth = selectedEmp.assignedBoothName.ifBlank {
                                uiState.booths.firstOrNull { it.assignedSellerId == selectedEmp.id }?.name.orEmpty()
                            }
                            Surface(
                                color = ImperialTeal.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        "Control RRHH Rotador • Puesto actual: ${rotBooth.ifBlank { "Sin puesto" }}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ImperialTeal,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Historial: ${rotMovements.size} movimiento(s) • Créditos acumulados: ${formatMoney(rotCredits)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                        employees.forEach { e ->
                            val boothTag = if (e.roleEnum.isStandardSeller) {
                                val bName = e.assignedBoothName.ifBlank {
                                    uiState.booths.firstOrNull { it.assignedSellerId == e.id }?.name.orEmpty()
                                }
                                " • Puesto: ${bName.ifBlank { "Sin asignar" }}"
                            } else ""
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { empId = e.id }) {
                                RadioButton(selected = empId == e.id, onClick = { empId = e.id })
                                Text("${e.fullName} (${e.roleEnum.labelEs})$boothTag", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = employees.isNotEmpty(),
                    onClick = {
                        val emp = employees.firstOrNull { it.id == empId }
                        if (emp != null) {
                            viewModel.generatePayrollReceipt(emp, period, daysTxt.toIntOrNull() ?: 15)
                            showGeneratePayrollDialog = false
                        }
                    }
                ) { Text("Generar Recibo") }
            },
            dismissButton = { TextButton(onClick = { showGeneratePayrollDialog = false }) { Text("Cancelar") } }
        )
    }

    // --- Dialog: Assign Substitute Shift + Logistical Expenses ---
    if (showAssignSubstituteDialog) {
        val rotators = uiState.scopedUsers.filter { it.roleEnum == UserRole.ROTATOR }
        val sellers = uiState.scopedUsers.filter { it.roleEnum == UserRole.SELLER }
        var rotId by remember { mutableStateOf(rotators.firstOrNull()?.id ?: "") }
        var selId by remember { mutableStateOf(sellers.firstOrNull()?.id ?: "") }
        var boothId by remember { mutableStateOf(uiState.scopedBooths.firstOrNull()?.id ?: "") }
        var shiftIdx by remember { mutableIntStateOf(1) }
        var durTxt by remember { mutableStateOf("240") }
        var foodTxt by remember { mutableStateOf("8") }
        var viatTxt by remember { mutableStateOf("5") }
        var transTxt by remember { mutableStateOf("4") }

        AlertDialog(
            onDismissRequest = { showAssignSubstituteDialog = false },
            title = { Text("Asignar Suplencia de Sorteo") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (rotators.isEmpty() || sellers.isEmpty()) {
                        Text("Requiere al menos un Vendedor y un Rotador/Suplente creados en Operaciones → Usuarios.", color = RiskRed, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text("Vendedor Ausente:", style = MaterialTheme.typography.labelLarge)
                        sellers.forEach { s ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { selId = s.id }) {
                                RadioButton(selected = selId == s.id, onClick = { selId = s.id })
                                Text("${s.fullName} (S1:C$ ${s.shift1Wage.toInt()} / S2:C$ ${s.shift2Wage.toInt()} / S3:C$ ${s.shift3Wage.toInt()})")
                            }
                        }
                        Text("Suplente / Rotador Asignado:", style = MaterialTheme.typography.labelLarge)
                        rotators.forEach { r ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { rotId = r.id }) {
                                RadioButton(selected = rotId == r.id, onClick = { rotId = r.id })
                                Text(r.fullName)
                            }
                        }
                        Text("Sorteo Cubierto:", style = MaterialTheme.typography.labelLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1 to "Mañana", 2 to "Tarde", 3 to "Noche").forEach { (idx, lbl) ->
                                FilterChip(selected = shiftIdx == idx, onClick = { shiftIdx = idx }, label = { Text(lbl) })
                            }
                        }
                        OutlinedTextField(value = durTxt, onValueChange = { durTxt = it.filter { c -> c.isDigit() } }, label = { Text("Duración (minutos)") }, singleLine = true)
                        Text("Gastos Logísticos (Deducibles en Caja, NO del Salario):", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = foodTxt, onValueChange = { foodTxt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Comida") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = viatTxt, onValueChange = { viatTxt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Viát.") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = transTxt, onValueChange = { transTxt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Transp.") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = rotators.isNotEmpty() && sellers.isNotEmpty(),
                    onClick = {
                        val rot = rotators.firstOrNull { it.id == rotId }
                        val sel = sellers.firstOrNull { it.id == selId }
                        val booth = uiState.scopedBooths.firstOrNull { it.id == boothId }
                        if (rot != null && sel != null) {
                            viewModel.recordSubstituteShift(
                                rotator = rot,
                                absentSeller = sel,
                                booth = booth,
                                shiftIndex = shiftIdx,
                                durationMinutes = durTxt.toIntOrNull() ?: 240,
                                foodExpense = foodTxt.toDoubleOrNull() ?: 0.0,
                                viaticosExpense = viatTxt.toDoubleOrNull() ?: 0.0,
                                transportExpense = transTxt.toDoubleOrNull() ?: 0.0
                            )
                            showAssignSubstituteDialog = false
                        }
                    }
                ) { Text("Registrar Suplencia") }
            },
            dismissButton = { TextButton(onClick = { showAssignSubstituteDialog = false }) { Text("Cancelar") } }
        )
    }

    // --- Dialog: Generate Internal Loan (Strictly Administrator-Exclusive for Linked Sellers/Rotators) ---
    if (showRequestLoanDialog && actor.roleEnum == UserRole.ADMINISTRATOR) {
        val linkedEmployees = uiState.scopedUsers.filter {
            it.roleEnum.isStandardSeller && (it.administratorId == actor.id || it.createdByUserId == actor.id)
        }
        var empId by remember { mutableStateOf(linkedEmployees.firstOrNull()?.id ?: "") }
        var principalTxt by remember { mutableStateOf("300") }
        var rateTxt by remember { mutableStateOf("5") }
        var instTxt by remember { mutableStateOf("6") }

        AlertDialog(
            onDismissRequest = { showRequestLoanDialog = false },
            title = { Text("Generar Préstamo Interno") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Fondo disponible: ${formatMoney(uiState.systemPrefs.benefitsReserveBalance)}", style = MaterialTheme.typography.labelLarge, color = RiskGreen)
                    Text(
                        "Solo puede generar préstamos a Vendedores/Rotadores vinculados a su ID (${actor.id.take(8).uppercase()}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (linkedEmployees.isEmpty()) {
                        Text(
                            "Aún no tiene Vendedores o Rotadores registrados bajo su cuenta. Créelos en Gestión → Usuarios primero.",
                            color = RiskRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        OutlinedTextField(value = principalTxt, onValueChange = { principalTxt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Monto Principal (C$)") }, singleLine = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = rateTxt, onValueChange = { rateTxt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Interés (%)") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = instTxt, onValueChange = { instTxt = it.filter { c -> c.isDigit() } }, label = { Text("Cuotas") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                        Text("Vendedor / Rotador Vinculado:", style = MaterialTheme.typography.labelLarge)
                        linkedEmployees.forEach { e ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { empId = e.id }) {
                                RadioButton(selected = empId == e.id, onClick = { empId = e.id })
                                Text("${e.fullName} (${e.roleEnum.labelEs})")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = linkedEmployees.isNotEmpty() && empId.isNotBlank(),
                    onClick = {
                        val target = linkedEmployees.firstOrNull { it.id == empId }
                        if (target != null) {
                            viewModel.requestInternalLoan(
                                employee = target,
                                principal = principalTxt.toDoubleOrNull() ?: 0.0,
                                interestPct = rateTxt.toDoubleOrNull() ?: 5.0,
                                installments = instTxt.toIntOrNull() ?: 6
                            )
                            showRequestLoanDialog = false
                        }
                    }
                ) { Text("Generar Préstamo") }
            },
            dismissButton = { TextButton(onClick = { showRequestLoanDialog = false }) { Text("Cancelar") } }
        )
    }

    // --- Dialog: Adjust Pending Loan Terms (Supervising Administrator Exclusive) ---
    editingLoanTarget?.let { targetLoan ->
        if (actor.roleEnum == UserRole.ADMINISTRATOR && targetLoan.administratorId == actor.id) {
            var rateTxt by remember(targetLoan.id) { mutableStateOf(targetLoan.interestRatePct.toString()) }
            var instTxt by remember(targetLoan.id) { mutableStateOf(targetLoan.totalInstallments.toString()) }
            AlertDialog(
                onDismissRequest = { editingLoanTarget = null },
                title = { Text("Gestionar Condiciones del Préstamo") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "${targetLoan.employeeName} • Capital: ${formatMoney(targetLoan.principalAmount)}",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = rateTxt,
                                onValueChange = { rateTxt = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Interés (%)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = instTxt,
                                onValueChange = { instTxt = it.filter { c -> c.isDigit() } },
                                label = { Text("Cuotas") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            viewModel.updateLoanTermsByAdmin(
                                loan = targetLoan,
                                interestPct = rateTxt.toDoubleOrNull() ?: targetLoan.interestRatePct,
                                installments = instTxt.toIntOrNull() ?: targetLoan.totalInstallments
                            )
                            editingLoanTarget = null
                        },
                        modifier = Modifier.testTag("confirm_edit_loan_terms_btn")
                    ) { Text("Guardar Cambios") }
                },
                dismissButton = { TextButton(onClick = { editingLoanTarget = null }) { Text("Cancelar") } }
            )
        }
    }

    // --- Dialog: Record Manual Loan Repayment (Supervising Administrator Exclusive) ---
    repayLoanTarget?.let { targetLoan ->
        if (actor.roleEnum == UserRole.ADMINISTRATOR && targetLoan.administratorId == actor.id) {
            val defaultInstallment = (targetLoan.installmentCapital + targetLoan.installmentInterest)
                .coerceAtMost(targetLoan.remainingBalance)
            var amountTxt by remember(targetLoan.id) { mutableStateOf("%.2f".format(Locale.US, defaultInstallment)) }
            AlertDialog(
                onDismissRequest = { repayLoanTarget = null },
                title = { Text("Registrar Abono a Préstamo") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            "${targetLoan.employeeName} • Saldo Pendiente: ${formatMoney(targetLoan.remainingBalance)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = BurnishedGold
                        )
                        OutlinedTextField(
                            value = amountTxt,
                            onValueChange = { amountTxt = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Monto del Abono (C$)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("repay_loan_amount_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = false,
                                onClick = { amountTxt = "%.2f".format(Locale.US, defaultInstallment) },
                                label = { Text("1 Cuota (${formatMoney(defaultInstallment)})") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = { amountTxt = "%.2f".format(Locale.US, targetLoan.remainingBalance) },
                                label = { Text("Liquidar Total") }
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val amt = amountTxt.toDoubleOrNull() ?: 0.0
                            viewModel.recordLoanRepaymentByAdmin(targetLoan, amt)
                            repayLoanTarget = null
                        },
                        modifier = Modifier.testTag("confirm_repay_loan_btn")
                    ) { Text("Aplicar Abono") }
                },
                dismissButton = { TextButton(onClick = { repayLoanTarget = null }) { Text("Cancelar") } }
            )
        }
    }

    // --- Dialog: Staff Performance Evaluation ---
    if (showEvalDialog) {
        val employees = uiState.scopedUsers.filter { it.roleEnum != UserRole.OWNER }
        var empId by remember { mutableStateOf(employees.firstOrNull()?.id ?: actor.id) }
        var prodTxt by remember { mutableStateOf("92") }
        var puntTxt by remember { mutableStateOf("95") }
        var goalTxt by remember { mutableStateOf("105") }
        var notesTxt by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showEvalDialog = false },
            title = { Text("Evaluar Desempeño de Personal") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = prodTxt, onValueChange = { prodTxt = it.filter(Char::isDigit) }, label = { Text("Prod %") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = puntTxt, onValueChange = { puntTxt = it.filter(Char::isDigit) }, label = { Text("Punt %") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = goalTxt, onValueChange = { goalTxt = it.filter(Char::isDigit) }, label = { Text("Meta %") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    OutlinedTextField(value = notesTxt, onValueChange = { notesTxt = it }, label = { Text("Observaciones / Retroalimentación") })
                    employees.forEach { e ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { empId = e.id }) {
                            RadioButton(selected = empId == e.id, onClick = { empId = e.id })
                            Text("${e.fullName} (${e.roleEnum.labelEs})")
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val emp = uiState.scopedUsers.firstOrNull { it.id == empId } ?: actor
                    viewModel.recordPerformanceEvaluation(
                        employee = emp,
                        productivityScore = prodTxt.toIntOrNull() ?: 90,
                        punctualityScore = puntTxt.toIntOrNull() ?: 90,
                        goalAttainmentPct = goalTxt.toIntOrNull() ?: 100,
                        notes = notesTxt
                    )
                    showEvalDialog = false
                }) { Text("Guardar Evaluación") }
            },
            dismissButton = { TextButton(onClick = { showEvalDialog = false }) { Text("Cancelar") } }
        )
    }
}
