package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CajaDrawPaymentStatus
import com.example.data.local.DailyDrawRegistryEntity
import com.example.data.local.DrawEntity
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.ui.components.StatMetricCard
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Executive Daily Draws Registry view (Owner & Management ONLY).
 * Shows every daily draw record automatically created by the system with its assigned
 * date and unique daily identifier (SRT-YYYYMMDD-XXXX), with date-interval and draw-type filters.
 */
fun LazyListScope.dailyDrawRegistryItems(
    entries: List<DailyDrawRegistryEntity>,
    configuredDraws: List<DrawEntity>,
    serverNowMillis: Long
) {
    item {
        DailyDrawRegistryContent(
            entries = entries,
            configuredDraws = configuredDraws,
            serverNowMillis = serverNowMillis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailyDrawRegistryContent(
    entries: List<DailyDrawRegistryEntity>,
    configuredDraws: List<DrawEntity>,
    serverNowMillis: Long
) {
    var selectedDatePreset by remember { mutableStateOf(SellerDrawDatePreset.ALL) }
    var customStartMillis by remember {
        mutableStateOf(SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis - 7L * 86_400_000L))
    }
    var customEndMillis by remember {
        mutableStateOf(SellerFinishedDrawsEngine.endOfDayMillis(serverNowMillis))
    }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var selectedDrawId by remember { mutableStateOf("") }
    var selectedCajaStatusFilter by remember { mutableStateOf("ALL") }

    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val todayKey = remember(serverNowMillis / 60_000L) {
        DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis)
    }

    val (effectiveStartMillis, effectiveEndMillis) = remember(
        selectedDatePreset,
        customStartMillis,
        customEndMillis,
        serverNowMillis / 60_000L
    ) {
        when (selectedDatePreset) {
            SellerDrawDatePreset.ALL -> null to null
            SellerDrawDatePreset.CUSTOM -> {
                minOf(customStartMillis, customEndMillis) to maxOf(customStartMillis, customEndMillis)
            }
            else -> {
                val days = selectedDatePreset.daysBack ?: 0
                val start = SellerFinishedDrawsEngine.startOfDayMillis(
                    serverNowMillis - days.toLong() * 86_400_000L
                )
                val end = SellerFinishedDrawsEngine.endOfDayMillis(serverNowMillis)
                start to end
            }
        }
    }

    val filteredEntries = remember(entries, effectiveStartMillis, effectiveEndMillis, selectedDrawId, selectedCajaStatusFilter) {
        val startBound = effectiveStartMillis?.let { SellerFinishedDrawsEngine.startOfDayMillis(it) }
        val endBound = effectiveEndMillis?.let { SellerFinishedDrawsEngine.endOfDayMillis(it) }
        entries.filter { entry ->
            val inStart = startBound == null || entry.drawDateMillis >= startBound
            val inEnd = endBound == null || entry.drawDateMillis <= endBound
            val matchesDraw = selectedDrawId.isBlank() || entry.drawId == selectedDrawId
            val matchesCaja = when (selectedCajaStatusFilter) {
                CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name -> entry.isPendingCajaPayment
                CajaDrawPaymentStatus.PAID_TO_CAJA.name -> entry.isPaidToCaja
                else -> true
            }
            inStart && inEnd && matchesDraw && matchesCaja
        }
    }

    val todayCount = remember(filteredEntries, todayKey) {
        filteredEntries.count { it.drawDateKey == todayKey }
    }
    val declaredCount = remember(filteredEntries, serverNowMillis / 30_000L) {
        filteredEntries.count {
            DailyDrawRegistryBuilder.effectiveStatusOf(it, serverNowMillis) == DailyDrawRegistryBuilder.STATUS_DECLARED
        }
    }
    val pendingCajaCount = remember(filteredEntries) {
        filteredEntries.count { it.isPendingCajaPayment }
    }
    val hasActiveFilters = selectedDatePreset != SellerDrawDatePreset.ALL ||
        selectedDrawId.isNotBlank() ||
        selectedCajaStatusFilter != "ALL"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("executive_daily_draw_registry_section"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Summary KPI Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StatMetricCard(
                title = "Sorteos Diarios",
                value = filteredEntries.size.toString(),
                subtitle = "$todayCount hoy • $declaredCount decl.",
                icon = Icons.Default.CalendarMonth,
                accentColor = ImperialTeal,
                modifier = Modifier.weight(1f)
            )
            StatMetricCard(
                title = "Pend. Pagar a Caja",
                value = pendingCajaCount.toString(),
                subtitle = "Estado Caja Corporativa",
                icon = Icons.Default.AccountBalanceWallet,
                accentColor = if (pendingCajaCount > 0) RiskAmber else RiskGreen,
                modifier = Modifier.weight(1f)
            )
        }

        // Filter Card (Date Interval + Draw Type)
        ElevatedCard(
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = null,
                            tint = ImperialTeal,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Filtros del Registro Diario",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (hasActiveFilters) {
                        TextButton(
                            onClick = {
                                selectedDatePreset = SellerDrawDatePreset.ALL
                                selectedDrawId = ""
                                selectedCajaStatusFilter = "ALL"
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("daily_registry_clear_filters_btn")
                        ) {
                            Text("Limpiar")
                        }
                    }
                }

                // Date Interval Presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Intervalo de Fechas:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(SellerDrawDatePreset.entries) { preset ->
                            FilterChip(
                                selected = selectedDatePreset == preset,
                                onClick = { selectedDatePreset = preset },
                                leadingIcon = if (preset == SellerDrawDatePreset.CUSTOM) {
                                    {
                                        Icon(
                                            imageVector = Icons.Default.DateRange,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                } else null,
                                label = { Text(preset.labelEs) },
                                modifier = Modifier.testTag("daily_registry_date_${preset.name.lowercase()}")
                            )
                        }
                    }

                    if (selectedDatePreset == SellerDrawDatePreset.CUSTOM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showStartDatePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("daily_registry_date_from_btn")
                            ) {
                                Icon(Icons.Default.CalendarToday, contentDescription = "Fecha desde", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Desde: ${dateFormatter.format(Date(customStartMillis))}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { showEndDatePicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("daily_registry_date_to_btn")
                            ) {
                                Icon(Icons.Default.Event, contentDescription = "Fecha hasta", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Hasta: ${dateFormatter.format(Date(customEndMillis))}",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Draw Type Chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Tipo de Sorteo:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedDrawId.isBlank(),
                                onClick = { selectedDrawId = "" },
                                label = { Text("Todos los Sorteos") },
                                modifier = Modifier.testTag("daily_registry_type_all")
                            )
                        }
                        items(configuredDraws, key = { it.id }) { draw ->
                            FilterChip(
                                selected = selectedDrawId == draw.id,
                                onClick = { selectedDrawId = draw.id },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(draw.colorHex))
                                    )
                                },
                                label = { Text(draw.name) },
                                modifier = Modifier.testTag("daily_registry_type_${draw.id}")
                            )
                        }
                    }
                }

                // Estado Caja Corporativa filter
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Estado Caja Corporativa:",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val cajaOptions = listOf(
                            "ALL" to "Todos",
                            CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT.name to "Pendiente de pagar a Caja",
                            CajaDrawPaymentStatus.PAID_TO_CAJA.name to "Pagado a Caja"
                        )
                        items(cajaOptions, key = { it.first }) { (key, label) ->
                            FilterChip(
                                selected = selectedCajaStatusFilter == key,
                                onClick = { selectedCajaStatusFilter = key },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.testTag("daily_registry_caja_${key.lowercase()}")
                            )
                        }
                    }
                }
            }
        }

        // Daily Draw Records List
        if (filteredEntries.isEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("daily_registry_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EventNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "No se encontraron registros diarios con los filtros seleccionados.",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "El sistema registra automáticamente todos los sorteos cada día con su fecha e identificador único.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filteredEntries.forEach { entry ->
                    DailyDrawRegistryCard(
                        entry = entry,
                        isToday = entry.drawDateKey == todayKey,
                        displayDate = dateFormatter.format(Date(entry.drawDateMillis)),
                        effectiveStatus = DailyDrawRegistryBuilder.effectiveStatusOf(entry, serverNowMillis)
                    )
                }
            }
        }
    }

    if (showStartDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(customStartMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { utcMs ->
                            customStartMillis = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                            if (customStartMillis > customEndMillis) {
                                customEndMillis = SellerFinishedDrawsEngine.endOfDayMillis(customStartMillis)
                            }
                        }
                        showStartDatePicker = false
                    }
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state, title = { Text("Fecha Desde", modifier = Modifier.padding(16.dp)) })
        }
    }

    if (showEndDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(customEndMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { utcMs ->
                            val localStart = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utcMs)
                            customEndMillis = SellerFinishedDrawsEngine.endOfDayMillis(localStart)
                            if (customEndMillis < customStartMillis) {
                                customStartMillis = localStart
                            }
                        }
                        showEndDatePicker = false
                    }
                ) { Text("Aceptar") }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = state, title = { Text("Fecha Hasta", modifier = Modifier.padding(16.dp)) })
        }
    }
}

@Composable
private fun DailyDrawRegistryCard(
    entry: DailyDrawRegistryEntity,
    isToday: Boolean,
    displayDate: String,
    effectiveStatus: String
) {
    val (statusBg, statusFg) = when (effectiveStatus) {
        DailyDrawRegistryBuilder.STATUS_DECLARED -> RiskGreenContainer to RiskGreen
        DailyDrawRegistryBuilder.STATUS_CLOSED -> RiskAmberContainer to DeepInkText
        else -> InfoBlue.copy(alpha = 0.16f) to InfoBlue
    }
    val statusText = DailyDrawRegistryBuilder.statusDisplayLabel(effectiveStatus)

    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_draw_registry_card_${entry.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Draw Name + Color Dot + Status Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(entry.drawColorHex)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = entry.winningNumber ?: entry.cutoffTime,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.drawName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "$displayDate • Corte ${entry.cutoffTime}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isToday) {
                                Surface(
                                    color = ImperialTeal.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(4.dp)
                                ) {
                                    Text(
                                        text = "HOY",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = ImperialTeal,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = statusBg,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Estado Caja Corporativa (internal corporate draws with recorded sales)
            entry.cajaPaymentStatusEnum?.let { cajaStatus ->
                EstadoCajaCorporativaBanner(
                    status = cajaStatus,
                    subtitleNote = if (cajaStatus == CajaDrawPaymentStatus.PENDING_CAJA_PAYMENT) {
                        "No cambia mientras el Administrador no entregue el dinero al departamento de Caja"
                    } else {
                        "Entregado y liquidado en el departamento de Caja"
                    }
                )
            }

            // Daily Identifier & Configuration Summary
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Identificador Diario",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = entry.dailyIdentifier,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Fecha Asignada",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "$displayDate (${entry.drawDateKey})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Premio Equiv. / Riesgo Máx.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${entry.payoutMultiplier.toInt()}x • ${formatMoney(entry.maxTotalRiskCap)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            // Footer: Winning Number & Declarer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (entry.winningNumber != null) Icons.Default.EmojiEvents else Icons.Default.Schedule,
                        contentDescription = null,
                        tint = if (entry.winningNumber != null) BurnishedGold else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (entry.winningNumber != null) {
                            "Ganador Oficial: #${entry.winningNumber}"
                        } else {
                            "Número Ganador: Pendiente"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (entry.winningNumber != null) BurnishedGold else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (!entry.declaredByName.isNullOrBlank()) {
                    Text(
                        text = "Por: ${entry.declaredByName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
