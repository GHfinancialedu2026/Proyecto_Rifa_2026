package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.RotatorAssignmentEngine
import com.example.ui.components.SectionHeader
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Administrator "Rotadores" tab inside the Gestión menu.
 * Lists all Rotator users managed by this Administrator, displays their live/scheduled booth
 * assignments, and allows selecting a Rotator to assign a booth, date(s), and draw(s) with
 * automatic cross-booth consistency conflict detection.
 */
fun LazyListScope.adminRotatorsManagementItems(
    uiState: MainUiState,
    admin: UserEntity,
    adminBooths: List<BoothEntity>,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onSelectRotatorToAssign: (UserEntity) -> Unit,
    onCancelAssignment: (RotatorBoothAssignmentEntity) -> Unit,
    onInspectBoothRotatorReport: (BoothEntity) -> Unit
) {
    val rotators = uiState.scopedUsers.filter { u ->
        u.roleEnum == UserRole.ROTATOR &&
            (u.administratorId == admin.id || u.createdByUserId == admin.id)
    }.sortedWith(compareByDescending<UserEntity> { it.isActive }.thenBy { it.fullName.lowercase(Locale.US) })

    val drawsById = uiState.scopedDraws.associateBy { it.id }
    val boothsById = adminBooths.associateBy { it.id }
    val liveAssignments = uiState.scopedRotatorBoothAssignments.filter { a ->
        a.adminId == admin.id &&
            RotatorAssignmentEngine.isAssignmentLive(
                assignment = a,
                drawsById = drawsById,
                boothsById = boothsById,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
    }
    val liveByRotatorId = liveAssignments.groupBy { it.rotatorId }

    item(key = "admin_rotators_header") {
        SectionHeader(
            title = "Rotadores (${rotators.size}/${admin.maxRotatorsQuota})",
            subtitle = "Selecciona un rotador para asignarle puesto, fecha y sorteos. El sistema impide conflictos de horario entre puestos."
        )
    }

    if (rotators.isEmpty()) {
        item(key = "admin_rotators_empty") {
            SystemTitledPanel(
                title = "Sin Rotadores Registrados",
                icon = Icons.Default.SwapHoriz,
                headerColor = ImperialTeal,
                modifier = Modifier.testTag("admin_rotators_empty_card")
            ) {
                Text(
                    text = "Aún no tienes usuarios con rol Rotador / Suplente vinculados a tu cuenta. Crea un rotador en la pestaña 'Usuarios' para poder asignarlo a tus puestos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        items(rotators, key = { "admin_rotator_card_${it.id}" }) { rotator ->
            val rotLiveAssignments = liveByRotatorId[rotator.id].orEmpty()
                .sortedWith(compareBy<RotatorBoothAssignmentEntity> { it.startDateKey }.thenBy { it.boothName })

            ElevatedCard(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_rotator_card_${rotator.id}")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (rotator.isActive) ImperialTeal.copy(alpha = 0.14f) else RiskRedContainer,
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.SwapHoriz,
                                        contentDescription = null,
                                        tint = if (rotator.isActive) ImperialTeal else RiskRed
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rotator.fullName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append("@${rotator.username}")
                                        if (rotator.whatsappContact.isNotBlank()) {
                                            append(" • ${rotator.whatsappContact}")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (rotator.isActive) RiskGreenContainer else RiskRedContainer
                        ) {
                            Text(
                                text = if (rotator.isActive) "Activo" else "Inactivo",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (rotator.isActive) RiskGreen else RiskRed,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (rotLiveAssignments.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Disponible • Sin asignaciones vigentes en puestos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Asignaciones Vigentes (${rotLiveAssignments.size}):",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ImperialTeal
                            )
                            rotLiveAssignments.forEach { asg ->
                                val vig = RotatorAssignmentEngine.formatVigenciaRange(asg.startDateKey, asg.endDateKey)
                                val boothObj = boothsById[asg.boothId]
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ImperialTeal.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.30f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = "${asg.boothName} (${asg.boothCode.ifBlank { boothObj?.displayBoothCode.orEmpty() }})",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Fecha: $vig",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Sorteos: ${asg.targetDrawNames}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Text(
                                                text = "Cubre a: ${asg.previousSellerName}${if (asg.ratePerDraw > 0.0) " • ${formatMoney(asg.ratePerDraw)}/sorteo" else ""}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Column(
                                            horizontalAlignment = Alignment.End,
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (boothObj != null) {
                                                IconButton(
                                                    onClick = { onInspectBoothRotatorReport(boothObj) },
                                                    modifier = Modifier.testTag("rotator_tab_report_${asg.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.ReceiptLong,
                                                        contentDescription = "Ver reporte diario del rotador",
                                                        tint = ImperialTeal
                                                    )
                                                }
                                            }
                                            TextButton(
                                                onClick = { onCancelAssignment(asg) },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                                modifier = Modifier.testTag("rotator_tab_cancel_${asg.id}")
                                            ) {
                                                Text("Cancelar", color = RiskRed, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            enabled = rotator.isActive && adminBooths.isNotEmpty(),
                            onClick = { onSelectRotatorToAssign(rotator) },
                            colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_assign_booth_to_rotator_${rotator.id}")
                        ) {
                            Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Asignar Puesto, Fecha y Sorteos", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Rotator-first assignment modal triggered from the Administrator's "Rotadores" tab.
 * Allows selecting a Booth, Date(s), and one or multiple Draws (or all draws), performing
 * real-time cross-booth consistency validation before allowing confirmation.
 */
@Composable
fun AssignBoothToRotatorDialog(
    rotator: UserEntity,
    availableBooths: List<BoothEntity>,
    allDraws: List<DrawEntity>,
    allUsers: List<UserEntity>,
    existingTenantAssignments: List<RotatorBoothAssignmentEntity>,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onConfirmAssign: (
        booth: BoothEntity,
        allDraws: Boolean,
        selectedDrawIds: List<String>,
        startDateKey: String,
        endDateKey: String,
        ratePerDraw: Double,
        notes: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val eligibleBooths = remember(availableBooths) {
        availableBooths.filter { !it.isSuspended && it.assignedSellerId.isNotBlank() }
    }
    val usersById = remember(allUsers) { allUsers.associateBy { it.id } }
    val allDrawsById = remember(allDraws) { allDraws.associateBy { it.id } }
    val boothsById = remember(availableBooths) { availableBooths.associateBy { it.id } }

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

    var selectedBoothId by remember(eligibleBooths) {
        mutableStateOf(eligibleBooths.firstOrNull()?.id.orEmpty())
    }
    val selectedBooth = eligibleBooths.firstOrNull { it.id == selectedBoothId }
    val titularSeller = selectedBooth?.assignedSellerId?.let { usersById[it] }

    val boothDraws = remember(selectedBooth, allDraws) {
        val filtered = if (selectedBooth != null && selectedBooth.permittedDrawIds.isNotEmpty()) {
            allDraws.filter { it.id in selectedBooth.permittedDrawIds }
        } else {
            allDraws
        }
        RestrictedNumberValidator.sortDrawsByCutoffAscending(filtered)
    }

    var allDrawsSelected by remember(selectedBoothId) { mutableStateOf(false) }
    var selectedDrawIds by remember(selectedBoothId, boothDraws) {
        val defaultDraw = boothDraws.firstOrNull {
            RestrictedNumberValidator.isDrawSellingOpen(it, serverNowMillis, timeZone)
        } ?: boothDraws.firstOrNull()
        mutableStateOf(setOfNotNull(defaultDraw?.id))
    }

    var startDateKey by remember { mutableStateOf(todayKey) }
    var endDateKey by remember { mutableStateOf(todayKey) }

    val isOnlyToday = startDateKey == todayKey && endDateKey == todayKey
    val selectableBoothDraws = remember(boothDraws, startDateKey, endDateKey, serverNowMillis / 5_000L, timeZone.id) {
        RotatorAssignmentEngine.filterSelectableDrawsForDates(
            boothDraws = boothDraws,
            startDateKey = startDateKey,
            endDateKey = endDateKey,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }
    val selectableDrawIdsSet = remember(selectableBoothDraws) {
        selectableBoothDraws.map { it.id }.toSet()
    }

    // Whenever date switches to Today (or a draw closes while open), strip finished draws from selection
    LaunchedEffect(selectedBoothId, isOnlyToday, selectableDrawIdsSet) {
        if (isOnlyToday) {
            val cleaned = selectedDrawIds.filter { it in selectableDrawIdsSet }.toSet()
            if (cleaned != selectedDrawIds) {
                selectedDrawIds = cleaned.ifEmpty { setOfNotNull(selectableBoothDraws.firstOrNull()?.id) }
            }
            if (allDrawsSelected && selectableBoothDraws.isEmpty()) {
                allDrawsSelected = false
            }
        } else if (selectedDrawIds.isEmpty() && boothDraws.isNotEmpty()) {
            selectedDrawIds = setOf(boothDraws.first().id)
        }
    }

    val suggestedRate = remember(rotator, titularSeller, boothDraws.size) {
        RotatorAssignmentEngine.suggestDefaultRotatorRatePerDraw(
            rotator = rotator,
            titularSeller = titularSeller,
            drawOrderIndex = 0,
            boothDrawCount = boothDraws.size.coerceAtLeast(1)
        )
    }
    var rateText by remember(selectedBoothId) {
        mutableStateOf(kotlin.math.round(suggestedRate).toLong().toString())
    }
    var notes by remember { mutableStateOf("") }

    val expandedDates = remember(startDateKey, endDateKey, timeZone.id) {
        RotatorAssignmentEngine.expandDateKeys(startDateKey, endDateKey, timeZone)
    }
    val coveredDraws = remember(allDrawsSelected, selectedDrawIds, boothDraws, selectableBoothDraws, selectableDrawIdsSet) {
        if (allDrawsSelected) {
            selectableBoothDraws
        } else {
            boothDraws.filter { it.id in selectedDrawIds && it.id in selectableDrawIdsSet }
        }
    }

    val liveConflict = remember(
        rotator.id,
        selectedBooth,
        coveredDraws,
        expandedDates,
        existingTenantAssignments,
        allDrawsById,
        boothsById,
        serverNowMillis,
        timeZone.id
    ) {
        if (selectedBooth == null || coveredDraws.isEmpty() || expandedDates.isEmpty()) {
            null
        } else {
            RotatorAssignmentEngine.checkRotatorAssignmentConflicts(
                rotatorId = rotator.id,
                rotatorName = rotator.fullName,
                targetBooth = selectedBooth,
                coveredDraws = coveredDraws,
                dateKeys = expandedDates,
                existingAssignments = existingTenantAssignments,
                drawsById = allDrawsById,
                boothsById = boothsById,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        }
    }

    val hasAnyOpenOrFutureSlot = remember(expandedDates, coveredDraws, serverNowMillis, timeZone.id) {
        expandedDates.any { dKey ->
            coveredDraws.any { d ->
                !RotatorAssignmentEngine.isDrawInstanceFinished(d, dKey, serverNowMillis, timeZone)
            }
        }
    }

    val validationError = when {
        eligibleBooths.isEmpty() -> "No hay puestos activos con vendedor titular asignado."
        selectedBooth == null -> "Seleccione un puesto para el rotador."
        expandedDates.isEmpty() -> "Seleccione un rango de fechas válido (inicio ≤ fin)."
        endDateKey < todayKey -> "La fecha fin no puede estar en el pasado."
        isOnlyToday && selectableBoothDraws.isEmpty() ->
            "Todos los sorteos de hoy ya finalizaron. Seleccione otra fecha (ej. Mañana) para asignar al rotador."
        coveredDraws.isEmpty() -> "Seleccione al menos un sorteo disponible que venderá el rotador."
        !hasAnyOpenOrFutureSlot -> "Los sorteos seleccionados ya finalizaron para la fecha elegida."
        liveConflict != null -> liveConflict.message
        else -> null
    }

    val openDatePicker: (Boolean) -> Unit = { isStart ->
        val currentKey = if (isStart) startDateKey else endDateKey
        val parts = currentKey.split("-")
        val initY = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance(timeZone).get(Calendar.YEAR)
        val initM = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val initD = parts.getOrNull(2)?.toIntOrNull() ?: 1
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val picked = "%04d-%02d-%02d".format(Locale.US, year, month + 1, dayOfMonth)
                if (isStart) {
                    startDateKey = picked
                    if (endDateKey < picked) endDateKey = picked
                } else {
                    endDateKey = picked
                    if (startDateKey > picked) startDateKey = picked
                }
            },
            initY,
            initM,
            initD
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = ImperialTeal) },
        title = {
            Column {
                Text("Asignar Puesto a Rotador", fontWeight = FontWeight.Bold)
                Text(
                    text = "${rotator.fullName} (@${rotator.username})",
                    style = MaterialTheme.typography.labelMedium,
                    color = ImperialTeal
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Select Booth
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "1. Seleccionar Puesto *",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (eligibleBooths.isEmpty()) {
                        Text(
                            text = "No existen puestos activos con vendedor titular disponible.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RiskRed
                        )
                    } else {
                        eligibleBooths.forEach { b ->
                            val isSelected = b.id == selectedBoothId
                            val sellerName = usersById[b.assignedSellerId]?.fullName ?: "Titular"
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) ImperialTeal.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, if (isSelected) ImperialTeal else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { selectedBoothId = b.id }
                                    .testTag("assign_rotator_pick_booth_${b.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { selectedBoothId = b.id }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${b.name} (${b.displayBoothCode})",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Titular: $sellerName",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Date / Vigencia
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "2. Fecha de Vigencia *",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = startDateKey == todayKey && endDateKey == todayKey,
                            onClick = {
                                startDateKey = todayKey
                                endDateKey = todayKey
                            },
                            label = { Text("Hoy") }
                        )
                        FilterChip(
                            selected = startDateKey == tomorrowKey && endDateKey == tomorrowKey,
                            onClick = {
                                startDateKey = tomorrowKey
                                endDateKey = tomorrowKey
                            },
                            label = { Text("Mañana") }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { openDatePicker(true) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("assign_rotator_start_date_btn")
                        ) {
                            Text("Inicio: ${RotatorAssignmentEngine.displayDateKey(startDateKey)}", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = { openDatePicker(false) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("assign_rotator_end_date_btn")
                        ) {
                            Text("Fin: ${RotatorAssignmentEngine.displayDateKey(endDateKey)}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                // 3. Draws to sell (All or Multi-Select specific draws)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "3. Sorteos que Venderá *",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    val canSelectAllDraws = selectableBoothDraws.isNotEmpty()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = canSelectAllDraws) { allDrawsSelected = !allDrawsSelected }
                            .padding(vertical = 2.dp)
                    ) {
                        Checkbox(
                            checked = allDrawsSelected && canSelectAllDraws,
                            enabled = canSelectAllDraws,
                            onCheckedChange = { if (canSelectAllDraws) allDrawsSelected = it },
                            modifier = Modifier.testTag("assign_rotator_all_draws_cb")
                        )
                        Text(
                            text = if (isOnlyToday && selectableBoothDraws.size < boothDraws.size) {
                                "Todos los sorteos disponibles hoy (${selectableBoothDraws.size} de ${boothDraws.size})"
                            } else {
                                "Todos los sorteos del puesto (${boothDraws.size})"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (canSelectAllDraws) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!allDrawsSelected) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            boothDraws.forEach { draw ->
                                val isBlockedToday = isOnlyToday && draw.id !in selectableDrawIdsSet
                                val isChecked = !isBlockedToday && draw.id in selectedDrawIds
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = when {
                                        isBlockedToday -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                                        isChecked -> Color(draw.colorHex).copy(alpha = 0.12f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !isBlockedToday) {
                                            selectedDrawIds = if (isChecked) {
                                                selectedDrawIds - draw.id
                                            } else {
                                                selectedDrawIds + draw.id
                                            }
                                        }
                                        .testTag("assign_rotator_draw_cb_${draw.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Checkbox(
                                            checked = isChecked,
                                            enabled = !isBlockedToday,
                                            onCheckedChange = { checked ->
                                                if (!isBlockedToday) {
                                                    selectedDrawIds = if (checked) {
                                                        selectedDrawIds + draw.id
                                                    } else {
                                                        selectedDrawIds - draw.id
                                                    }
                                                }
                                            }
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isBlockedToday) MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                                    else Color(draw.colorHex)
                                                )
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${draw.name} (${draw.cutoffTime})",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isBlockedToday) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                                else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (isBlockedToday) {
                                                Text(
                                                    text = "Finalizado hoy • No seleccionable",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = RiskRed
                                                )
                                            }
                                        }
                                        if (isBlockedToday) {
                                            Icon(
                                                imageVector = Icons.Default.LockClock,
                                                contentDescription = "Sorteo finalizado hoy",
                                                tint = RiskRed.copy(alpha = 0.75f),
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Optional Rate & Notes
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                    label = { Text("Pago por sorteo al rotador (C$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Live Conflict / Validation Banner
                if (validationError != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RiskRedContainer,
                        border = BorderStroke(1.dp, RiskRed),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("assign_rotator_conflict_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = RiskRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = validationError,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = RiskRed
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = validationError == null && selectedBooth != null,
                onClick = {
                    val targetBooth = selectedBooth ?: return@Button
                    val effectiveAllDrawsFlag = allDrawsSelected && (!isOnlyToday || selectableBoothDraws.size == boothDraws.size)
                    onConfirmAssign(
                        targetBooth,
                        effectiveAllDrawsFlag,
                        coveredDraws.map { it.id },
                        startDateKey,
                        endDateKey,
                        rateText.toDoubleOrNull() ?: 0.0,
                        notes
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                modifier = Modifier.testTag("confirm_assign_booth_to_rotator_btn")
            ) {
                Text("Confirmar Asignación", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
