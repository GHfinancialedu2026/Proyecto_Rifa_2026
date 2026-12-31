package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CompensationType
import com.example.data.local.InternalLoanEntity
import com.example.data.repository.HrManagementEngine
import com.example.data.repository.HrRotatorFullDetailReport
import com.example.data.repository.RotatorAssignmentEngine
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class HrRotatorDetailTab(val label: String) {
    OVERVIEW("Resumen RRHH"),
    ASSIGNMENTS("Puestos"),
    DRAWS("Sorteos"),
    PAYMENTS("Pagos"),
    LOANS("Préstamos")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HrRotatorDetailScreen(
    report: HrRotatorFullDetailReport,
    startDateKey: String,
    endDateKey: String,
    todayKey: String,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onDateRangeChange: (String, String) -> Unit,
    onOpenLoanStatement: (InternalLoanEntity) -> Unit,
    onPrintReport: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    var selectedTab by remember { mutableStateOf(HrRotatorDetailTab.OVERVIEW) }
    var pickingStartDate by remember { mutableStateOf(false) }
    var pickingEndDate by remember { mutableStateOf(false) }

    val rot = report.rotator
    val isCommission = rot.compEnum == CompensationType.PERCENTAGE
    val compAccent = if (isCommission) ImperialTeal else InfoBlue
    val (statusLabel, statusColor) = when {
        rot.isLiquidated -> "Liquidado" to RiskRed
        !rot.isActive -> "Inactivo" to RiskAmber
        else -> "Activo" to RiskGreen
    }

    val utcDateFormatter = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            this.timeZone = TimeZone.getTimeZone("UTC")
        }
    }

    fun dateKeyToUtcMillis(key: String): Long? {
        if (key.isBlank()) return null
        return runCatching { utcDateFormatter.parse(key)?.time }.getOrNull()
    }

    val monthStartKey = remember(serverNowMillis, timeZone) {
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = serverNowMillis
            set(Calendar.DAY_OF_MONTH, 1)
        }
        HrManagementEngine.dateKeyOf(cal.timeInMillis, timeZone)
    }
    val last7StartKey = remember(serverNowMillis, timeZone) {
        HrManagementEngine.dateKeyOf(serverNowMillis - 6L * 86_400_000L, timeZone)
    }
    val last15StartKey = remember(serverNowMillis, timeZone) {
        HrManagementEngine.dateKeyOf(serverNowMillis - 14L * 86_400_000L, timeZone)
    }
    val last30StartKey = remember(serverNowMillis, timeZone) {
        HrManagementEngine.dateKeyOf(serverNowMillis - 29L * 86_400_000L, timeZone)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Dedicated Sticky Top Header
        Surface(
            modifier = Modifier.fillMaxWidth(),
            tonalElevation = 2.dp,
            shadowElevation = 1.dp,
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("hr_rotator_detail_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver a lista de suplentes"
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = rot.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(
                            color = statusColor.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = compAccent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = report.payBreakdown.compensationSummaryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = compAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = "Admin: ${report.assignedAdminName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onPrintReport,
                    modifier = Modifier.testTag("hr_rotator_detail_print_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Print,
                        contentDescription = "Imprimir reporte RRHH del rotador",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Scrollable Detail Content
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("hr_rotator_detail_list"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Date Interval Filter Card
            item {
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hr_rotator_date_filter_card"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DateRange,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Intervalo de Fechas",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = report.dateRangeDisplayLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        // Quick Presets
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = startDateKey == todayKey && endDateKey == todayKey,
                                onClick = { onDateRangeChange(todayKey, todayKey) },
                                label = { Text("Hoy") },
                                modifier = Modifier.testTag("hr_rotator_preset_today")
                            )
                            FilterChip(
                                selected = startDateKey == last7StartKey && endDateKey == todayKey,
                                onClick = { onDateRangeChange(last7StartKey, todayKey) },
                                label = { Text("7 días") },
                                modifier = Modifier.testTag("hr_rotator_preset_7d")
                            )
                            FilterChip(
                                selected = startDateKey == last15StartKey && endDateKey == todayKey,
                                onClick = { onDateRangeChange(last15StartKey, todayKey) },
                                label = { Text("15 días") },
                                modifier = Modifier.testTag("hr_rotator_preset_15d")
                            )
                            FilterChip(
                                selected = startDateKey == last30StartKey && endDateKey == todayKey,
                                onClick = { onDateRangeChange(last30StartKey, todayKey) },
                                label = { Text("30 días") },
                                modifier = Modifier.testTag("hr_rotator_preset_30d")
                            )
                            FilterChip(
                                selected = startDateKey == monthStartKey && endDateKey == todayKey,
                                onClick = { onDateRangeChange(monthStartKey, todayKey) },
                                label = { Text("Mes actual") },
                                modifier = Modifier.testTag("hr_rotator_preset_month")
                            )
                            FilterChip(
                                selected = startDateKey.isBlank() && endDateKey.isBlank(),
                                onClick = { onDateRangeChange("", "") },
                                label = { Text("Todo") },
                                modifier = Modifier.testTag("hr_rotator_preset_all")
                            )
                        }

                        // Custom Start & End Date Pickers
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { pickingStartDate = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_rotator_start_date_btn"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text("Desde", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = if (startDateKey.isBlank()) "Inicio" else RotatorAssignmentEngine.displayDateKey(startDateKey),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { pickingEndDate = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_rotator_end_date_btn"),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.Event, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Column(horizontalAlignment = Alignment.Start) {
                                    Text("Hasta", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        text = if (endDateKey.isBlank()) "Hoy" else RotatorAssignmentEngine.displayDateKey(endDateKey),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Section Tabs with Live Counters
            item {
                val totalAssignments = report.pendingAssignments.size + report.completedAssignments.size
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HrRotatorDetailTab.entries.forEach { tab ->
                        val countLabel = when (tab) {
                            HrRotatorDetailTab.OVERVIEW -> tab.label
                            HrRotatorDetailTab.ASSIGNMENTS -> "${tab.label} ($totalAssignments)"
                            HrRotatorDetailTab.DRAWS -> "${tab.label} (${report.soldDraws.size})"
                            HrRotatorDetailTab.PAYMENTS -> tab.label
                            HrRotatorDetailTab.LOANS -> "${tab.label} (${report.pendingLoanInstallmentsCount})"
                        }
                        val isAlertLoans = tab == HrRotatorDetailTab.LOANS && report.pendingLoanInstallmentsCount > 0
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = { selectedTab = tab },
                            label = {
                                Text(
                                    text = countLabel,
                                    fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            leadingIcon = {
                                val ic = when (tab) {
                                    HrRotatorDetailTab.OVERVIEW -> Icons.Default.Badge
                                    HrRotatorDetailTab.ASSIGNMENTS -> Icons.Default.Storefront
                                    HrRotatorDetailTab.DRAWS -> Icons.Default.ConfirmationNumber
                                    HrRotatorDetailTab.PAYMENTS -> Icons.Default.Payments
                                    HrRotatorDetailTab.LOANS -> Icons.Default.RequestQuote
                                }
                                Icon(
                                    imageVector = ic,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (isAlertLoans && selectedTab != tab) RiskRed else LocalContentColor.current
                                )
                            },
                            border = if (isAlertLoans && selectedTab != tab) {
                                BorderStroke(1.dp, RiskRed.copy(alpha = 0.5f))
                            } else {
                                null
                            },
                            modifier = Modifier.testTag("hr_rotator_tab_${tab.name.lowercase()}")
                        )
                    }
                }
            }

            // 3. Active Tab Content
            when (selectedTab) {
                HrRotatorDetailTab.OVERVIEW -> hrRotatorOverviewTabItems(
                    report = report,
                    timeZone = timeZone,
                    onJumpToTab = { selectedTab = it }
                )
                HrRotatorDetailTab.ASSIGNMENTS -> hrRotatorAssignmentsTabItems(report = report)
                HrRotatorDetailTab.DRAWS -> hrRotatorSoldDrawsTabItems(report = report)
                HrRotatorDetailTab.PAYMENTS -> hrRotatorPaymentsTabItems(report = report, timeZone = timeZone)
                HrRotatorDetailTab.LOANS -> hrRotatorLoansTabItems(
                    report = report,
                    onOpenLoanStatement = onOpenLoanStatement
                )
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    // Material 3 DatePickerDialog: Start Date
    if (pickingStartDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateKeyToUtcMillis(startDateKey) ?: dateKeyToUtcMillis(todayKey)
        )
        DatePickerDialog(
            onDismissRequest = { pickingStartDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = utcDateFormatter.format(Date(millis))
                            val newEnd = when {
                                endDateKey.isBlank() -> todayKey.coerceAtLeast(picked)
                                picked > endDateKey -> picked
                                else -> endDateKey
                            }
                            onDateRangeChange(picked, newEnd)
                        }
                        pickingStartDate = false
                    }
                ) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { pickingStartDate = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = pickerState, title = {
                Text("Fecha de Inicio", modifier = Modifier.padding(start = 24.dp, top = 16.dp))
            })
        }
    }

    // Material 3 DatePickerDialog: End Date
    if (pickingEndDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = dateKeyToUtcMillis(endDateKey) ?: dateKeyToUtcMillis(todayKey)
        )
        DatePickerDialog(
            onDismissRequest = { pickingEndDate = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val picked = utcDateFormatter.format(Date(millis))
                            val newStart = when {
                                startDateKey.isBlank() -> picked
                                picked < startDateKey -> picked
                                else -> startDateKey
                            }
                            onDateRangeChange(newStart, picked)
                        }
                        pickingEndDate = false
                    }
                ) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { pickingEndDate = false }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = pickerState, title = {
                Text("Fecha Final", modifier = Modifier.padding(start = 24.dp, top = 16.dp))
            })
        }
    }
}
