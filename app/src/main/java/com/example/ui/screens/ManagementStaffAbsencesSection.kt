package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.TimeZone

/**
 * Management / Owner ("Gerencia / Dueño") section to register and manage absences
 * for Administrators and Cashiers (Caja).
 *
 * Administrators, Cashiers, and Management are assumed to work every day in RRHH Nómina
 * unless Gerencia explicitly registers an absence here, which is then evaluated and
 * deducted during payroll generation and displayed in the user's payroll detail history.
 */
@OptIn(ExperimentalMaterial3Api::class)
fun LazyListScope.managementStaffAbsencesItems(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val timeZone = TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    val utcTz = TimeZone.getTimeZone("UTC")
    val nowMs = uiState.serverClock.currentServerMillis()
    val todayKey = HrManagementEngine.dayKeyOf(nowMs, timeZone)

    val eligibleStaff = uiState.scopedUsers
        .filter { u ->
            u.isActive &&
                !u.isLiquidated &&
                (u.roleEnum == UserRole.ADMINISTRATOR || u.roleEnum == UserRole.CASHIER)
        }
        .sortedWith(compareBy<UserEntity> { it.roleEnum != UserRole.ADMINISTRATOR }.thenBy { it.fullName.lowercase() })

    val allAbsences = uiState.scopedHrStaffAbsences
        .sortedWith(compareByDescending<HrStaffAbsenceEntity> { it.absenceDateKey }.thenByDescending { it.createdAt })

    item(key = "mgmt_staff_absences_header") {
        ManagementStaffAbsencesFormCard(
            eligibleStaff = eligibleStaff,
            todayKey = todayKey,
            timeZone = timeZone,
            utcTz = utcTz,
            onRecordAbsence = { targetUser, dateKey, reason, onDone ->
                viewModel.recordStaffAbsenceByManagement(
                    targetUser = targetUser,
                    absenceDateKey = dateKey,
                    reason = reason,
                    onRecorded = { onDone() }
                )
            }
        )
    }

    item(key = "mgmt_staff_absences_history_title") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Faltas Registradas (${allAbsences.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Evaluadas automáticamente en RRHH Nómina",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    if (allAbsences.isEmpty()) {
        item(key = "mgmt_staff_absences_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = RiskGreen,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "No hay faltas registradas. Sin faltas, RRHH Nómina asume que Administradores, Caja y Gerencia trabajaron todos los días.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(allAbsences, key = { "staff_abs_${it.id}" }) { absence ->
            ManagementStaffAbsenceHistoryRow(
                absence = absence,
                timeZone = timeZone,
                onDelete = { viewModel.deleteStaffAbsenceByManagement(absence) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManagementStaffAbsencesFormCard(
    eligibleStaff: List<UserEntity>,
    todayKey: String,
    timeZone: TimeZone,
    utcTz: TimeZone,
    onRecordAbsence: (UserEntity, String, String, () -> Unit) -> Unit
) {
    var roleFilter by remember { mutableStateOf<UserRole?>(null) }
    val filteredStaff = remember(eligibleStaff, roleFilter) {
        eligibleStaff.filter { roleFilter == null || it.roleEnum == roleFilter }
    }

    var selectedUserId by remember(filteredStaff) {
        mutableStateOf(filteredStaff.firstOrNull()?.id.orEmpty())
    }
    val selectedUser = filteredStaff.firstOrNull { it.id == selectedUserId } ?: filteredStaff.firstOrNull()
    var staffMenuExpanded by remember { mutableStateOf(false) }

    var absenceDateKey by remember(todayKey) { mutableStateOf(todayKey) }
    var showDatePicker by remember { mutableStateOf(false) }
    var reason by remember { mutableStateOf("") }

    val dailyDeductionPreview = remember(selectedUser) {
        if (selectedUser != null && selectedUser.compEnum == CompensationType.FIXED) {
            HrManagementEngine.resolveDailyWageEquivalent(selectedUser)
        } else {
            0.0
        }
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mgmt_staff_absences_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Hero Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(MidnightNavy, ImperialTeal)))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EventBusy,
                        contentDescription = null,
                        tint = BurnishedGold,
                        modifier = Modifier
                            .padding(8.dp)
                            .size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Control de Faltas • Admin y Caja",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "Sin falta registrada, RRHH asume asistencia completa diaria en nómina.",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.86f)
                    )
                }
            }

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Role filter chips
                val adminCount = eligibleStaff.count { it.roleEnum == UserRole.ADMINISTRATOR }
                val cashierCount = eligibleStaff.count { it.roleEnum == UserRole.CASHIER }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = roleFilter == null,
                        onClick = { roleFilter = null },
                        label = { Text("Todos (${eligibleStaff.size})") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mgmt_absence_filter_all")
                    )
                    FilterChip(
                        selected = roleFilter == UserRole.ADMINISTRATOR,
                        onClick = { roleFilter = UserRole.ADMINISTRATOR },
                        label = { Text("Administradores ($adminCount)") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mgmt_absence_filter_admin")
                    )
                    FilterChip(
                        selected = roleFilter == UserRole.CASHIER,
                        onClick = { roleFilter = UserRole.CASHIER },
                        label = { Text("Caja ($cashierCount)") },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("mgmt_absence_filter_cashier")
                    )
                }

                if (filteredStaff.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No hay usuarios activos de tipo Administrador o Caja disponibles.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                } else {
                    // Employee Dropdown Selector
                    ExposedDropdownMenuBox(
                        expanded = staffMenuExpanded,
                        onExpandedChange = { staffMenuExpanded = !staffMenuExpanded },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedUser?.let { "${it.fullName} (${it.roleEnum.labelEs})" }.orEmpty(),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Colaborador (Administrador o Caja)") },
                            supportingText = selectedUser?.let { u ->
                                {
                                    Text(
                                        text = "${u.compensationDisplayLabel} • Usuario: @${u.username}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = staffMenuExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                .fillMaxWidth()
                                .testTag("mgmt_absence_user_selector")
                        )
                        ExposedDropdownMenu(
                            expanded = staffMenuExpanded,
                            onDismissRequest = { staffMenuExpanded = false }
                        ) {
                            filteredStaff.forEach { user ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = user.fullName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "${user.roleEnum.labelEs} • ${user.compensationDisplayLabel}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedUserId = user.id
                                        staffMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    // Calendar-backed Absence Date Button
                    val displayDate = HrManagementEngine.formatDisplayDateKey(absenceDateKey, timeZone)
                    Surface(
                        onClick = { showDatePicker = true },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("mgmt_absence_date_picker_btn")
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
                                    text = "Fecha de la Falta (Día NO Trabajado)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = displayDate,
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = "Seleccionar fecha de falta",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    // Reason / Notes input
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Motivo / Observación (opcional)") },
                        placeholder = { Text("Ej: Ausencia injustificada, permiso sin goce...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mgmt_absence_reason_input")
                    )

                    // Deduction Preview Strip
                    if (selectedUser != null) {
                        Surface(
                            color = if (dailyDeductionPreview > 0.0) RiskRed.copy(alpha = 0.08f) else InfoBlue.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (dailyDeductionPreview > 0.0) RiskRed.copy(alpha = 0.35f) else InfoBlue.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Impacto en Nómina (Pago Fijo)",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (dailyDeductionPreview > 0.0) RiskRed else InfoBlue
                                    )
                                    Text(
                                        text = if (dailyDeductionPreview > 0.0) {
                                            "Se descontará 1 día laboral en la generación de nómina"
                                        } else {
                                            "Se registrará el día no trabajado en su historial"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (dailyDeductionPreview > 0.0) "-${formatMoney(dailyDeductionPreview)}" else "C$ 0.00",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (dailyDeductionPreview > 0.0) RiskRed else InfoBlue
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (selectedUser != null) {
                                onRecordAbsence(selectedUser, absenceDateKey, reason.trim()) {
                                    reason = ""
                                }
                            }
                        },
                        enabled = selectedUser != null && absenceDateKey.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("mgmt_record_absence_btn")
                    ) {
                        Icon(Icons.Default.EventBusy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Registrar Falta para Nómina",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initialUtcMillis = remember(absenceDateKey) {
            HrManagementEngine.parseDateKeyToStartMillis(absenceDateKey, utcTz)
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialUtcMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMs ->
                            absenceDateKey = HrManagementEngine.dayKeyOf(utcMs, utcTz)
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Aceptar", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDatePicker = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Cancelar") }
            }
        ) {
            DatePicker(
                state = datePickerState,
                title = {
                    Text(
                        text = "Seleccionar Fecha de Falta",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                    )
                }
            )
        }
    }
}

@Composable
private fun ManagementStaffAbsenceHistoryRow(
    absence: HrStaffAbsenceEntity,
    timeZone: TimeZone,
    onDelete: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }

    OutlinedCard(
        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mgmt_absence_row_${absence.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = absence.userFullName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    RoleChip(role = absence.roleEnum)
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = RiskRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = HrManagementEngine.formatDisplayDateKey(absence.absenceDateKey, timeZone),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    if (absence.dailySalaryDeduction > 0.0) {
                        Text(
                            text = "Desc: -${formatMoney(absence.dailySalaryDeduction)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed
                        )
                    }
                }
                if (absence.reason.isNotBlank()) {
                    Text(
                        text = "Motivo: ${absence.reason}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "Registrado por: ${absence.recordedByName} (${absence.recordedByRole})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { confirmDelete = true },
                modifier = Modifier.testTag("mgmt_delete_absence_btn_${absence.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Eliminar falta de ${absence.userFullName}",
                    tint = RiskRed
                )
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Eliminar Falta Registrada") },
            text = {
                Text(
                    "¿Deseas eliminar la falta del ${HrManagementEngine.formatDisplayDateKey(absence.absenceDateKey, timeZone)} para ${absence.userFullName}? Ese día volverá a contarse como trabajado en RRHH Nómina."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed)
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
