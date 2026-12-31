package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.repository.AdminFactGenPendEngine
import com.example.data.repository.AdminFinancesDatePreset
import com.example.data.repository.AdminFinancesEngine
import com.example.data.repository.AdminProjectionsEngine
import com.example.ui.components.ColoredSubmenuChip
import com.example.ui.components.SectionHeader
import com.example.ui.components.SystemTitledPanel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.Locale
import java.util.TimeZone

/**
 * Dedicated "Finanzas" workspace for the Administrator department (`AppSection.ADMIN_FINANCES`).
 * Provides complete visibility over:
 * - Date interval & Booth filtering
 * - Sales Commission Pay & Operational Expense Commission
 * - Operational Balance (Operational Commission - Total Discounts) with automatic Net Pay adjustment
 * - General sales breakdown, average sales per booth, and average sales per shift/draw
 * - Collection cashflow health & discount categories
 * - Projection achievement detail in percentage (achieved vs not achieved)
 */
@Composable
fun AdminFinancesScreen(
    uiState: MainUiState,
    viewModel: MainViewModel,
    onOpenProjections: () -> Unit = {}
) {
    val actor = uiState.currentUser ?: return
    val timeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val serverNowMillis = uiState.serverClock.currentServerMillis()
    val todayKey = remember(serverNowMillis / 60_000L, timeZone.id) {
        AdminProjectionsEngine.dayKeyOf(serverNowMillis, timeZone)
    }

    var selectedPreset by remember(actor.id) { mutableStateOf(AdminFinancesDatePreset.MONTH_30) }
    var customStartKey by remember(actor.id) {
        mutableStateOf(AdminProjectionsEngine.shiftDaysKey(serverNowMillis, -14, timeZone))
    }
    var customEndKey by remember(actor.id) { mutableStateOf(todayKey) }
    var selectedBoothId by remember(actor.id) { mutableStateOf<String?>(null) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    val (resolvedStartKey, resolvedEndKey) = remember(
        selectedPreset,
        customStartKey,
        customEndKey,
        serverNowMillis / 60_000L,
        timeZone.id
    ) {
        AdminFinancesEngine.resolvePresetRange(
            preset = selectedPreset,
            customStartKey = customStartKey,
            customEndKey = customEndKey,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    val adminBooths = remember(uiState.scopedBooths, uiState.activeTenantId, actor.id, actor.role) {
        uiState.scopedBooths
            .filter { it.tenantId == uiState.activeTenantId && (it.adminId == actor.id || actor.roleEnum.isExecutive) }
            .sortedBy { it.name.lowercase(Locale.US) }
    }

    // Clear booth selection if booth no longer in scope
    LaunchedEffect(adminBooths, selectedBoothId) {
        if (selectedBoothId != null && adminBooths.none { it.id == selectedBoothId }) {
            selectedBoothId = null
        }
    }

    val savedGoal = remember(uiState.systemPrefs, actor.id) {
        uiState.systemPrefs.projectionGoalForAdmin(actor.id)
    }

    val report = remember(
        actor,
        uiState.activeTenantId,
        adminBooths,
        uiState.users,
        uiState.scopedDraws,
        uiState.tickets,
        uiState.scopedCollectionInvoices,
        uiState.scopedCollectionInvoiceDiscounts,
        resolvedStartKey,
        resolvedEndKey,
        selectedBoothId,
        savedGoal,
        serverNowMillis / 60_000L,
        timeZone.id
    ) {
        AdminFinancesEngine.buildReport(
            admin = actor,
            tenantId = uiState.activeTenantId,
            scopedBooths = adminBooths,
            users = uiState.users,
            draws = uiState.scopedDraws,
            tickets = uiState.tickets,
            collectionInvoices = uiState.scopedCollectionInvoices,
            collectionDiscounts = uiState.scopedCollectionInvoiceDiscounts,
            rangeStartDateKey = resolvedStartKey,
            rangeEndDateKey = resolvedEndKey,
            selectedBoothId = selectedBoothId,
            goalConfig = savedGoal,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_finances_screen"),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item(key = "admin_finances_header") {
            SectionHeader(
                title = "Finanzas del Administrador",
                subtitle = "Ganancias, balance de gastos operativos vs descuentos, promedios de venta y cumplimiento de proyección."
            )
        }

        // Top Filter Panel: Date Interval + Booth Selector
        item(key = "admin_finances_filters") {
            SystemTitledPanel(
                title = "Consulta por Intervalo y Puesto",
                subtitle = "${report.rangeStartDisplay} – ${report.rangeEndDisplay} (${report.analysisDaysCount} día(s)) • ${report.selectedBoothLabel}",
                icon = Icons.Default.FilterAlt,
                headerColor = MaterialTheme.colorScheme.primary
            ) {
                // Date preset row
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_finances_date_presets_row")
                ) {
                    items(AdminFinancesDatePreset.entries, key = { it.name }) { preset ->
                        val icon = when (preset) {
                            AdminFinancesDatePreset.TODAY -> Icons.Default.Today
                            AdminFinancesDatePreset.WEEK_7 -> Icons.Default.DateRange
                            AdminFinancesDatePreset.FORTNIGHT_15 -> Icons.Default.CalendarViewWeek
                            AdminFinancesDatePreset.MONTH_30 -> Icons.Default.CalendarMonth
                            AdminFinancesDatePreset.CURRENT_MONTH -> Icons.Default.EventNote
                            AdminFinancesDatePreset.CUSTOM -> Icons.Default.EditCalendar
                        }
                        ColoredSubmenuChip(
                            selected = selectedPreset == preset,
                            onClick = { selectedPreset = preset },
                            label = preset.labelEs,
                            icon = icon,
                            modifier = Modifier.testTag("admin_finances_preset_${preset.name.lowercase(Locale.ROOT)}")
                        )
                    }
                }

                if (selectedPreset == AdminFinancesDatePreset.CUSTOM) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showStartDatePicker = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_finances_custom_start_btn")
                        ) {
                            Icon(Icons.Default.CalendarToday, contentDescription = "Fecha inicial", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Column(horizontalAlignment = Alignment.Start) {
                                Text("Desde", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = AdminFactGenPendEngine.formatDisplayDate(customStartKey),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = { showEndDatePicker = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("admin_finances_custom_end_btn")
                        ) {
                            Icon(Icons.Default.Event, contentDescription = "Fecha final", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Column(horizontalAlignment = Alignment.Start) {
                                Text("Hasta", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = AdminFactGenPendEngine.formatDisplayDate(customEndKey),
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Booth filter row
                if (adminBooths.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_finances_booths_filter_row")
                    ) {
                        item(key = "finances_booth_all") {
                            ColoredSubmenuChip(
                                selected = selectedBoothId == null,
                                onClick = { selectedBoothId = null },
                                label = "Todos los puestos (${adminBooths.size})",
                                icon = Icons.Default.Apps,
                                modifier = Modifier.testTag("admin_finances_booth_all")
                            )
                        }
                        items(adminBooths, key = { it.id }) { booth ->
                            ColoredSubmenuChip(
                                selected = selectedBoothId == booth.id,
                                onClick = { selectedBoothId = if (selectedBoothId == booth.id) null else booth.id },
                                label = booth.name,
                                icon = Icons.Default.Storefront,
                                modifier = Modifier.testTag("admin_finances_booth_${booth.id}")
                            )
                        }
                    }
                }
            }
        }

        // 1. Operational Commission vs Discounts Balance + Final Net Pay
        item(key = "admin_finances_operational_balance") {
            AdminFinancesOperationalBalanceCard(report = report)
        }

        // 2. Projection Achievement Detail (%)
        item(key = "admin_finances_projection_status") {
            AdminFinancesProjectionStatusCard(
                report = report,
                onOpenProjections = onOpenProjections
            )
        }

        // 3. General Sales Overview & Averages (Per Booth, Per Shift)
        item(key = "admin_finances_sales_overview") {
            AdminFinancesSalesOverviewCard(report = report)
        }

        // 4. Average Sales per Shift / Draw
        item(key = "admin_finances_shift_breakdown") {
            AdminFinancesShiftBreakdownCard(report = report)
        }

        // 5. Financial Detail per Booth
        item(key = "admin_finances_booth_breakdown") {
            AdminFinancesBoothBreakdownCard(
                report = report,
                selectedBoothId = selectedBoothId,
                onToggleBoothSelection = { boothId ->
                    selectedBoothId = if (selectedBoothId == boothId) null else boothId
                }
            )
        }

        // 6. Cashflow Health, Ratios & Discount Categories
        item(key = "admin_finances_cashflow_discounts") {
            AdminFinancesCashflowAndDiscountsCard(report = report)
        }
    }

    if (showStartDatePicker) {
        FactGenPendDatePickerDialog(
            title = "Fecha inicial (Desde)",
            initialDayKey = customStartKey,
            onDateSelected = { picked ->
                customStartKey = picked
                selectedPreset = AdminFinancesDatePreset.CUSTOM
            },
            onDismiss = { showStartDatePicker = false }
        )
    }

    if (showEndDatePicker) {
        FactGenPendDatePickerDialog(
            title = "Fecha final (Hasta)",
            initialDayKey = customEndKey,
            onDateSelected = { picked ->
                customEndKey = picked
                selectedPreset = AdminFinancesDatePreset.CUSTOM
            },
            onDismiss = { showEndDatePicker = false }
        )
    }
}
