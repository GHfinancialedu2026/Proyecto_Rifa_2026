package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.RotatorAssignmentEngine
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignRotatorToBoothDialog(
    booth: BoothEntity,
    titularSeller: UserEntity?,
    availableRotators: List<UserEntity>,
    boothDraws: List<DrawEntity>,
    existingBoothAssignments: List<RotatorBoothAssignmentEntity>,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onAssign: (
        rotator: UserEntity,
        allDraws: Boolean,
        selectedDrawId: String?,
        startDateKey: String,
        endDateKey: String,
        ratePerDraw: Double,
        notes: String
    ) -> Unit,
    onCancelAssignment: (RotatorBoothAssignmentEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val sortedDraws = remember(boothDraws) {
        RestrictedNumberValidator.sortDrawsByCutoffAscending(boothDraws)
    }
    val todayKey = remember(serverNowMillis, timeZone.id) {
        RotatorAssignmentEngine.dayKeyOf(serverNowMillis, timeZone)
    }
    val tomorrowKey = remember(serverNowMillis, timeZone.id) {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = serverNowMillis
            add(Calendar.DAY_OF_MONTH, 1)
        }
        RotatorAssignmentEngine.dayKeyOf(cal.timeInMillis, timeZone)
    }

    var selectedRotatorId by remember(availableRotators) {
        mutableStateOf(availableRotators.firstOrNull()?.id.orEmpty())
    }
    var allDraws by remember { mutableStateOf(false) }
    var selectedDrawId by remember(sortedDraws) {
        val openFirst = sortedDraws.firstOrNull {
            RestrictedNumberValidator.isDrawSellingOpen(it, serverNowMillis, timeZone)
        } ?: sortedDraws.firstOrNull()
        mutableStateOf(openFirst?.id.orEmpty())
    }
    var startDateKey by remember { mutableStateOf(todayKey) }
    var endDateKey by remember { mutableStateOf(todayKey) }

    val isOnlyToday = startDateKey == todayKey && endDateKey == todayKey
    val selectableDraws = remember(sortedDraws, startDateKey, endDateKey, serverNowMillis / 5_000L, timeZone.id) {
        RotatorAssignmentEngine.filterSelectableDrawsForDates(
            boothDraws = sortedDraws,
            startDateKey = startDateKey,
            endDateKey = endDateKey,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }
    val selectableDrawIdsSet = remember(selectableDraws) {
        selectableDraws.map { it.id }.toSet()
    }

    LaunchedEffect(isOnlyToday, selectableDrawIdsSet) {
        if (isOnlyToday) {
            if (selectedDrawId !in selectableDrawIdsSet) {
                selectedDrawId = selectableDraws.firstOrNull()?.id.orEmpty()
            }
            if (allDraws && selectableDraws.isEmpty()) {
                allDraws = false
            }
        } else if (selectedDrawId.isBlank() && sortedDraws.isNotEmpty()) {
            selectedDrawId = sortedDraws.first().id
        }
    }

    val selectedRotator = availableRotators.firstOrNull { it.id == selectedRotatorId }
    val suggestedRate = remember(selectedRotator, titularSeller, sortedDraws.size) {
        RotatorAssignmentEngine.suggestDefaultRotatorRatePerDraw(
            rotator = selectedRotator,
            titularSeller = titularSeller,
            drawOrderIndex = 0,
            boothDrawCount = sortedDraws.size.coerceAtLeast(1)
        )
    }
    var rateText by remember(selectedRotatorId) {
        mutableStateOf(kotlin.math.round(suggestedRate).toLong().toString())
    }
    var notes by remember { mutableStateOf("") }

    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }

    val drawsById = remember(sortedDraws) { sortedDraws.associateBy { it.id } }
    val activeAssignments = remember(existingBoothAssignments, drawsById, serverNowMillis, timeZone.id) {
        existingBoothAssignments.filter { a ->
            a.isActiveStatus && !RotatorAssignmentEngine.isAssignmentExpired(
                assignment = a,
                drawsById = drawsById,
                boothPermittedDrawIds = booth.permittedDrawIds,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        }
    }

    val expandedDates = remember(startDateKey, endDateKey, timeZone.id) {
        RotatorAssignmentEngine.expandDateKeys(startDateKey, endDateKey, timeZone)
    }
    val effectiveCoveredDraws = if (allDraws) {
        selectableDraws
    } else {
        sortedDraws.filter { it.id == selectedDrawId && it.id in selectableDrawIdsSet }
    }
    val totalShiftsCount = expandedDates.sumOf { dKey ->
        effectiveCoveredDraws.count { d ->
            !RotatorAssignmentEngine.isDrawInstanceFinished(d, dKey, serverNowMillis, timeZone)
        }
    }
    val parsedRate = rateText.toDoubleOrNull() ?: 0.0

    val validationError = when {
        titularSeller == null -> "El puesto no tiene un Vendedor titular asignado."
        availableRotators.isEmpty() -> "No hay usuarios con rol Rotador / Suplente vinculados a su cuenta."
        selectedRotator == null -> "Seleccione un usuario Rotador."
        sortedDraws.isEmpty() -> "El puesto no tiene sorteos autorizados."
        startDateKey.isBlank() || endDateKey.isBlank() || startDateKey > endDateKey ->
            "La fecha de inicio debe ser menor o igual a la fecha de fin."
        endDateKey < todayKey -> "La fecha de fin no puede estar en el pasado."
        isOnlyToday && selectableDraws.isEmpty() ->
            "Todos los sorteos de hoy ya finalizaron. Seleccione otra fecha (ej. Mañana)."
        !allDraws && (selectedDrawId.isBlank() || selectedDrawId !in selectableDrawIdsSet) ->
            if (isOnlyToday) "Seleccione un sorteo disponible (los sorteos finalizados hoy no se pueden seleccionar)."
            else "Seleccione el sorteo específico."
        totalShiftsCount == 0 -> "Los sorteos seleccionados ya finalizaron para la fecha elegida."
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("assign_rotator_booth_dialog"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Asignar Rotador a Puesto",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${booth.name} (${booth.displayBoothCode}) • Titular: ${titularSeller?.fullName ?: "Sin titular"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = ImperialTeal,
                    fontWeight = FontWeight.SemiBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Active Assignments Banner (with early cancel / revert option)
                if (activeAssignments.isNotEmpty()) {
                    Surface(
                        color = RiskAmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RiskAmber),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Asignaciones de Rotador Vigentes (${activeAssignments.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText
                            )
                            activeAssignments.forEach { active ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${active.rotatorName} • ${active.targetDrawNames}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DeepInkText
                                        )
                                        Text(
                                            text = "Vigencia: ${RotatorAssignmentEngine.formatVigenciaRange(active.startDateKey, active.endDateKey)} • Tarifa/sorteo: ${formatMoney(active.ratePerDraw)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DeepInkText.copy(alpha = 0.85f)
                                        )
                                    }
                                    TextButton(
                                        onClick = { onCancelAssignment(active) },
                                        modifier = Modifier.testTag("cancel_rotator_assignment_${active.id}")
                                    ) {
                                        Text("Revertir", color = RiskRed, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                // 1. Select Rotator
                Text("1. Seleccionar Rotador / Suplente *:", style = MaterialTheme.typography.labelLarge)
                if (availableRotators.isEmpty()) {
                    Surface(
                        color = RiskRedContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Cree un usuario con rol 'Rotador / Suplente' en Usuarios para poder asignarlo temporalmente a este puesto.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RiskRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        availableRotators.forEach { rot ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedRotatorId = rot.id }
                                    .testTag("rotator_pick_${rot.username}")
                            ) {
                                RadioButton(
                                    selected = selectedRotatorId == rot.id,
                                    onClick = { selectedRotatorId = rot.id }
                                )
                                Column {
                                    Text(rot.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "@${rot.username} • Pago por sorteos vendidos",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Scope: Single Draw vs All Booth Draws
                Text("2. Alcance de Sorteos *:", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !allDraws,
                        onClick = { allDraws = false },
                        label = { Text("Un solo sorteo") },
                        leadingIcon = if (!allDraws) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rotator_scope_single_draw")
                    )
                    FilterChip(
                        selected = allDraws && selectableDraws.isNotEmpty(),
                        enabled = selectableDraws.isNotEmpty(),
                        onClick = { if (selectableDraws.isNotEmpty()) allDraws = true },
                        label = {
                            Text(
                                if (isOnlyToday && selectableDraws.size < sortedDraws.size) {
                                    "Disponibles hoy (${selectableDraws.size})"
                                } else {
                                    "Todos los sorteos"
                                }
                            )
                        },
                        leadingIcon = if (allDraws && selectableDraws.isNotEmpty()) {
                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rotator_scope_all_draws")
                    )
                }

                if (!allDraws) {
                    Text(
                        text = if (isOnlyToday) "Seleccione el sorteo disponible hoy:" else "Seleccione el sorteo específico:",
                        style = MaterialTheme.typography.labelMedium
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(sortedDraws, key = { it.id }) { draw ->
                            val isBlockedToday = isOnlyToday && draw.id !in selectableDrawIdsSet
                            val drawColor = Color(draw.colorHex)
                            FilterChip(
                                selected = !isBlockedToday && selectedDrawId == draw.id,
                                enabled = !isBlockedToday,
                                onClick = { if (!isBlockedToday) selectedDrawId = draw.id },
                                label = {
                                    Text(
                                        if (isBlockedToday) "${draw.name} • Finalizado"
                                        else "${draw.name} • ${draw.cutoffTime}"
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = drawColor.copy(alpha = 0.22f)
                                ),
                                modifier = Modifier.testTag("rotator_draw_opt_${draw.id}")
                            )
                        }
                    }
                } else {
                    Text(
                        text = if (isOnlyToday && selectableDraws.size < sortedDraws.size) {
                            "Cubrirá los ${selectableDraws.size} sorteos aún disponibles hoy: ${selectableDraws.joinToString(", ") { it.name }}"
                        } else {
                            "Cubrirá los ${selectableDraws.size} sorteos del puesto: ${selectableDraws.joinToString(", ") { it.name }}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ImperialTeal
                    )
                }

                // 3. Specific Dates / Vigencia
                Text("3. Fechas de Vigencia *:", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistChip(
                        onClick = {
                            startDateKey = todayKey
                            endDateKey = todayKey
                        },
                        label = { Text("Solo Hoy") },
                        modifier = Modifier.testTag("rotator_date_preset_today")
                    )
                    AssistChip(
                        onClick = {
                            startDateKey = tomorrowKey
                            endDateKey = tomorrowKey
                        },
                        label = { Text("Solo Mañana") },
                        modifier = Modifier.testTag("rotator_date_preset_tomorrow")
                    )
                    AssistChip(
                        onClick = {
                            startDateKey = todayKey
                            endDateKey = tomorrowKey
                        },
                        label = { Text("Hoy y Mañana") },
                        modifier = Modifier.testTag("rotator_date_preset_both")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { pickingStartDate = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("rotator_pick_start_date_btn")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Desde", style = MaterialTheme.typography.labelSmall)
                            Text(
                                RotatorAssignmentEngine.displayDateKey(startDateKey),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { pickingEndDate = true },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("rotator_pick_end_date_btn")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Hasta", style = MaterialTheme.typography.labelSmall)
                            Text(
                                RotatorAssignmentEngine.displayDateKey(endDateKey),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // 4. Rotator Pay Rate per Draw Sold + Notes
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Pago al Rotador por sorteo vendido (C$)") },
                    supportingText = {
                        Text("El rotador genera pago únicamente por los sorteos en los que registre ventas.")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rotator_rate_per_draw_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Motivo / Nota para RRHH (Opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Automatic Reversion & HR Persistence Summary
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = ImperialTeal, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Reversión Automática y Control RRHH",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ImperialTeal
                            )
                        }
                        Text(
                            text = "• Se guardarán $totalShiftsCount turno(s) no trabajado(s) de ${titularSeller?.fullName ?: "titular"} en la BD para RRHH.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Tarifa rotador por sorteo vendido: ${formatMoney(parsedRate)} (máx. estimado ${formatMoney(parsedRate * totalShiftsCount)}).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "• Al vencer la vigencia (${RotatorAssignmentEngine.formatVigenciaRange(startDateKey, endDateKey)}), el puesto volverá automáticamente a ${titularSeller?.fullName ?: "su vendedor titular"}.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError,
                        style = MaterialTheme.typography.labelSmall,
                        color = RiskRed,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = validationError == null,
                onClick = {
                    val rot = selectedRotator ?: return@Button
                    onAssign(
                        rot,
                        allDraws,
                        if (allDraws) null else selectedDrawId,
                        startDateKey,
                        endDateKey,
                        parsedRate,
                        notes
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                modifier = Modifier.testTag("confirm_assign_rotator_btn")
            ) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Asignar Rotador")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )

    if (pickingStartDate) {
        val initUtc = RotatorAssignmentEngine.startOfDayMillisForKey(startDateKey, TimeZone.getTimeZone("UTC"))
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initUtc)
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { selMs ->
                            val pickedKey = RotatorAssignmentEngine.dayKeyOf(selMs, TimeZone.getTimeZone("UTC"))
                            startDateKey = pickedKey
                            if (endDateKey < pickedKey) endDateKey = pickedKey
                        }
                        pickingStartDate = false
                    }
                ) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { pickingStartDate = false }) { Text("Cancelar") } }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (pickingEndDate) {
        val initUtc = RotatorAssignmentEngine.startOfDayMillisForKey(endDateKey, TimeZone.getTimeZone("UTC"))
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initUtc)
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { selMs ->
                            val pickedKey = RotatorAssignmentEngine.dayKeyOf(selMs, TimeZone.getTimeZone("UTC"))
                            endDateKey = pickedKey
                            if (startDateKey > pickedKey) startDateKey = pickedKey
                        }
                        pickingEndDate = false
                    }
                ) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { pickingEndDate = false }) { Text("Cancelar") } }
        ) {
            DatePicker(state = pickerState)
        }
    }
}
