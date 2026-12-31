package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.CompensationType
import com.example.data.repository.AdminFactGenPendEngine
import com.example.data.repository.AdminGOperatEngine
import com.example.data.repository.AdminProjectionsEngine
import com.example.data.repository.GOperatDatePreset
import com.example.ui.components.ColoredSubmenuChip
import com.example.ui.components.DockableSubmenuLayout
import com.example.ui.components.SubmenuNavItem
import com.example.ui.components.SystemTitledPanel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.RiskAmber
import com.example.ui.theme.RiskRed
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.Locale
import java.util.TimeZone

internal enum class GOperatSubmenu(
    val labelEs: String,
    val icon: ImageVector,
    val descriptionEs: String
) {
    OVERVIEW_BOOTHS(
        labelEs = "Adm Comisión",
        icon = Icons.Default.Assessment,
        descriptionEs = "Compara venta, comisión operativa y gastos totales por puesto para detectar pérdidas o superávit por período."
    ),
    PAPER_ROLLS(
        labelEs = "Gasto de Rollos",
        icon = Icons.Default.ReceiptLong,
        descriptionEs = "Controla el consumo de papel térmico por período, configura dimensiones y stock mínimo, gestiona inventario y distribuye rollos."
    ),
    DISCOUNTS(
        labelEs = "Descuentos",
        icon = Icons.Default.Percent,
        descriptionEs = "Consulta y evalúa los descuentos aplicados en facturas por quincena o mes, filtrando por tipo y puesto."
    ),
    UTILERIA(
        labelEs = "Gestión Utilería",
        icon = Icons.Default.Build,
        descriptionEs = "Registra y consulta gastos de utilería por puesto y período, comparándolos con la comisión operativa generada."
    )
}

/**
 * Dedicated "G-Operat" workspace for the Administrator department (`AppSection.ADMIN_G_OPERAT`).
 * Centralizes all operational expense oversight and management:
 * - Period queries: Semana, Quince días, Mes, and custom Intervalo + Booth filter
 * - Total Sales, Operational Expense Commission, Total Operational Expenses, and Balance (red highlight if negative)
 * - Paper roll consumption summary & dedicated "Gasto de Rollos" submenu with full roll management
 * - Complete chronological discount breakdown with dates
 * - Per-booth operational expense vs generated commission % (highlighting booths in loss)
 * - Direct Utilería operational expense management
 */
@Composable
fun AdminGOperatScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val actor = uiState.currentUser ?: return
    val timeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val serverNowMillis = uiState.serverClock.currentServerMillis()
    val todayKey = remember(serverNowMillis / 60_000L, timeZone.id) {
        AdminProjectionsEngine.dayKeyOf(serverNowMillis, timeZone)
    }

    val initialCal = remember(serverNowMillis / 60_000L, timeZone.id) {
        java.util.Calendar.getInstance(timeZone).apply { timeInMillis = serverNowMillis }
    }
    var selectedPreset by remember(actor.id) { mutableStateOf(GOperatDatePreset.FORTNIGHT_15) }
    var selectedYear by remember(actor.id) { mutableIntStateOf(initialCal.get(java.util.Calendar.YEAR)) }
    var selectedMonth by remember(actor.id) { mutableIntStateOf(initialCal.get(java.util.Calendar.MONTH)) }
    var fortnightHalf by remember(actor.id) {
        mutableIntStateOf(if (initialCal.get(java.util.Calendar.DAY_OF_MONTH) <= 15) 1 else 2)
    }
    var weekAnchorDayKey by remember(actor.id) { mutableStateOf(todayKey) }
    var customStartKey by remember(actor.id) {
        mutableStateOf(AdminProjectionsEngine.shiftDaysKey(serverNowMillis, -14, timeZone))
    }
    var customEndKey by remember(actor.id) { mutableStateOf(todayKey) }
    var selectedBoothId by remember(actor.id) { mutableStateOf<String?>(null) }
    var selectedSubmenu by remember(actor.id) { mutableStateOf(GOperatSubmenu.OVERVIEW_BOOTHS) }
    var showMonthDatePicker by remember { mutableStateOf(false) }
    var showWeekDatePicker by remember { mutableStateOf(false) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    val selectedMonthLastDay = remember(selectedYear, selectedMonth, timeZone.id) {
        java.util.Calendar.getInstance(timeZone).apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.YEAR, selectedYear)
            set(java.util.Calendar.MONTH, selectedMonth)
        }.getActualMaximum(java.util.Calendar.DAY_OF_MONTH)
    }
    val selectedMonthLabel = remember(selectedYear, selectedMonth, timeZone.id) {
        val cal = java.util.Calendar.getInstance(timeZone).apply {
            set(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.YEAR, selectedYear)
            set(java.util.Calendar.MONTH, selectedMonth)
        }
        val raw = java.text.SimpleDateFormat("MMMM yyyy", Locale("es", "NI")).apply {
            this.timeZone = timeZone
        }.format(cal.time)
        raw.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("es", "NI")) else it.toString() }
    }

    val (resolvedStartKey, resolvedEndKey) = remember(
        selectedPreset,
        customStartKey,
        customEndKey,
        selectedYear,
        selectedMonth,
        fortnightHalf,
        weekAnchorDayKey,
        serverNowMillis / 60_000L,
        timeZone.id
    ) {
        AdminGOperatEngine.resolvePresetRange(
            preset = selectedPreset,
            customStartKey = customStartKey,
            customEndKey = customEndKey,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone,
            selectedYear = selectedYear,
            selectedMonthZeroBased = selectedMonth,
            fortnightHalf = fortnightHalf,
            weekAnchorDayKey = weekAnchorDayKey
        )
    }

    val adminBooths = remember(uiState.scopedBooths, uiState.activeTenantId, actor.id, actor.role) {
        uiState.scopedBooths
            .filter { it.tenantId == uiState.activeTenantId && (it.adminId == actor.id || actor.roleEnum.isExecutive) }
            .sortedBy { it.name.lowercase(Locale.US) }
    }

    LaunchedEffect(adminBooths, selectedBoothId) {
        if (selectedBoothId != null && adminBooths.none { it.id == selectedBoothId }) {
            selectedBoothId = null
        }
    }

    val managementBooths = remember(adminBooths, selectedBoothId) {
        if (selectedBoothId != null) {
            adminBooths.filter { it.id == selectedBoothId }
        } else {
            adminBooths
        }
    }

    val report = remember(
        actor,
        uiState.activeTenantId,
        adminBooths,
        uiState.users,
        uiState.tickets,
        uiState.scopedCollectionInvoiceDiscounts,
        uiState.scopedBoothPaperRollConfigs,
        uiState.scopedPaperRollConsumptionLogs,
        uiState.scopedAdminPaperRollDistributions,
        uiState.scopedAdminUtileriaExpenses,
        resolvedStartKey,
        resolvedEndKey,
        selectedBoothId,
        timeZone.id
    ) {
        AdminGOperatEngine.buildReport(
            admin = actor,
            tenantId = uiState.activeTenantId,
            scopedBooths = adminBooths,
            users = uiState.users,
            tickets = uiState.tickets,
            collectionDiscounts = uiState.scopedCollectionInvoiceDiscounts,
            boothPaperRollConfigs = uiState.scopedBoothPaperRollConfigs,
            paperRollConsumptionLogs = uiState.scopedPaperRollConsumptionLogs,
            adminPaperRollDistributions = uiState.scopedAdminPaperRollDistributions,
            adminUtileriaExpenses = uiState.scopedAdminUtileriaExpenses,
            rangeStartDateKey = resolvedStartKey,
            rangeEndDateKey = resolvedEndKey,
            selectedBoothId = selectedBoothId,
            timeZone = timeZone
        )
    }

    val isCommissionAdmin = actor.compEnum == CompensationType.PERCENTAGE

    val gOperatSubmenuItems = remember(
        report.lossBoothsCount,
        report.lowPaperBoothsCount,
        uiState.scopedCollectionInvoiceDiscounts.size,
        report.totalUtileriaExpensesCount
    ) {
        GOperatSubmenu.entries.map { tab ->
            val badgeCount = when (tab) {
                GOperatSubmenu.OVERVIEW_BOOTHS -> report.lossBoothsCount
                GOperatSubmenu.PAPER_ROLLS -> report.lowPaperBoothsCount
                GOperatSubmenu.DISCOUNTS -> uiState.scopedCollectionInvoiceDiscounts.size
                GOperatSubmenu.UTILERIA -> report.totalUtileriaExpensesCount
            }
            SubmenuNavItem(
                key = tab.name,
                label = tab.labelEs,
                icon = tab.icon,
                testTag = "g_operat_tab_${tab.name.lowercase(Locale.ROOT)}",
                badgeCount = badgeCount
            )
        }
    }

    DockableSubmenuLayout(
        screenKey = "admin_g_operat",
        screenTitle = "Gasto operativo",
        items = gOperatSubmenuItems,
        selectedKey = selectedSubmenu.name,
        onSelect = { key ->
            selectedSubmenu = GOperatSubmenu.entries.firstOrNull { it.name == key } ?: GOperatSubmenu.OVERVIEW_BOOTHS
        }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("admin_g_operat_screen"),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "g_operat_submenu_description") {
                AnimatedContent(
                    targetState = selectedSubmenu,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(120))
                    },
                    label = "g_operat_submenu_description_anim"
                ) { submenu ->
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("g_operat_submenu_description_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(9.dp)
                            ) {
                                Icon(
                                    imageVector = submenu.icon,
                                    contentDescription = submenu.labelEs,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .padding(7.dp)
                                        .size(18.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = submenu.labelEs,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = submenu.descriptionEs,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

        // Top Query Filter Panel: shown for Resumen y Puestos & Gasto de Rollos (% Descuentos and Utilería provide their own complete filter bars)
        if (selectedSubmenu == GOperatSubmenu.OVERVIEW_BOOTHS || selectedSubmenu == GOperatSubmenu.PAPER_ROLLS) {
            item(key = "g_operat_filters") {
                SystemTitledPanel(
                    title = "Consulta de Período y Puesto",
                    subtitle = "${report.rangeStartDisplay} – ${report.rangeEndDisplay} (${report.analysisDaysCount} día(s)) • ${report.selectedBoothLabel}",
                    icon = Icons.Default.DateRange,
                    headerColor = MaterialTheme.colorScheme.primary
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("g_operat_date_presets_row")
                    ) {
                        items(GOperatDatePreset.entries, key = { it.name }) { preset ->
                            val icon = when (preset) {
                                GOperatDatePreset.FORTNIGHT_15 -> Icons.Default.CalendarViewWeek
                                GOperatDatePreset.MONTH_30 -> Icons.Default.CalendarMonth
                                GOperatDatePreset.WEEK_7 -> Icons.Default.DateRange
                                GOperatDatePreset.CUSTOM -> Icons.Default.EditCalendar
                            }
                            ColoredSubmenuChip(
                                selected = selectedPreset == preset,
                                onClick = {
                                    selectedPreset = preset
                                    if (preset == GOperatDatePreset.WEEK_7) {
                                        showWeekDatePicker = true
                                    }
                                },
                                label = preset.labelEs,
                                icon = icon,
                                modifier = Modifier.testTag("g_operat_preset_${preset.name.lowercase(Locale.ROOT)}")
                            )
                        }
                    }

                    when (selectedPreset) {
                        GOperatDatePreset.FORTNIGHT_15 -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = fortnightHalf == 1,
                                    onClick = { fortnightHalf = 1 },
                                    label = { Text("01–15", fontWeight = FontWeight.Bold) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("g_operat_fortnight_first_chip")
                                )
                                FilterChip(
                                    selected = fortnightHalf == 2,
                                    onClick = { fortnightHalf = 2 },
                                    label = { Text("16–$selectedMonthLastDay", fontWeight = FontWeight.Bold) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("g_operat_fortnight_second_chip")
                                )
                                OutlinedButton(
                                    onClick = { showMonthDatePicker = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("g_operat_pick_month_btn")
                                ) {
                                    Icon(Icons.Default.CalendarMonth, contentDescription = "Cambiar mes", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = selectedMonthLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        GOperatDatePreset.MONTH_30 -> {
                            OutlinedButton(
                                onClick = { showMonthDatePicker = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("g_operat_pick_month_btn")
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = "Seleccionar mes y año", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = selectedMonthLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        GOperatDatePreset.WEEK_7 -> {
                            OutlinedButton(
                                onClick = { showWeekDatePicker = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("g_operat_pick_week_btn")
                            ) {
                                Icon(Icons.Default.DateRange, contentDescription = "Seleccionar semana en calendario", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Semana: ${AdminGOperatEngine.formatDayKeyDisplay(resolvedStartKey)} – ${AdminGOperatEngine.formatDayKeyDisplay(resolvedEndKey)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        GOperatDatePreset.CUSTOM -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showStartDatePicker = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("g_operat_pick_start_btn")
                                ) {
                                    Icon(Icons.Default.CalendarToday, contentDescription = "Fecha desde", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Desde: ${AdminGOperatEngine.formatDayKeyDisplay(customStartKey)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        maxLines = 1
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showEndDatePicker = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("g_operat_pick_end_btn")
                                ) {
                                    Icon(Icons.Default.Event, contentDescription = "Fecha hasta", modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = "Hasta: ${AdminGOperatEngine.formatDayKeyDisplay(customEndKey)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (adminBooths.isNotEmpty()) {
                        Text(
                            text = "Filtrar por puesto",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("g_operat_booth_filter_row")
                        ) {
                            item(key = "g_operat_booth_all") {
                                ColoredSubmenuChip(
                                    selected = selectedBoothId == null,
                                    onClick = { selectedBoothId = null },
                                    label = "Todos (${adminBooths.size})",
                                    icon = Icons.Default.Storefront,
                                    modifier = Modifier.testTag("g_operat_booth_chip_all")
                                )
                            }
                            items(adminBooths, key = { it.id }) { booth ->
                                val boothLabel = if (booth.boothCode.isNotBlank()) "${booth.name} (${booth.boothCode})" else booth.name
                                ColoredSubmenuChip(
                                    selected = selectedBoothId == booth.id,
                                    onClick = { selectedBoothId = booth.id },
                                    label = boothLabel,
                                    icon = Icons.Default.Store,
                                    modifier = Modifier.testTag("g_operat_booth_chip_${booth.id}")
                                )
                            }
                        }
                    }
                }
            }
        }

        // Dedicated Submenu Content — each tab displays exclusively its own relevant information
        when (selectedSubmenu) {
            GOperatSubmenu.OVERVIEW_BOOTHS -> {
                item(key = "g_operat_balance_hero") {
                    GOperatBalanceHeroCard(report = report)
                }

                item(key = "g_operat_booths_comparison") {
                    GOperatBoothComparisonCard(report = report)
                }
            }

            GOperatSubmenu.PAPER_ROLLS -> {
                item(key = "g_operat_paper_rolls_period_summary") {
                    GOperatPaperRollsPeriodCard(
                        report = report,
                        timeZone = timeZone
                    )
                }

                // Full interactive roll management (configure dimensions/cost, add internal stock, distribute, restock, view logs)
                adminPaperRollsItems(
                    uiState = uiState,
                    viewModel = viewModel,
                    booths = managementBooths
                )
            }

            GOperatSubmenu.DISCOUNTS -> {
                collectionInvoiceDiscountsItems(
                    discounts = uiState.scopedCollectionInvoiceDiscounts,
                    booths = uiState.scopedBooths,
                    actorRole = actor.roleEnum,
                    onEvaluateDiscount = { discountId, status, note ->
                        viewModel.evaluateCollectionInvoiceDiscount(
                            discountId = discountId,
                            status = status,
                            note = note
                        )
                    },
                    timeZone = timeZone,
                    nowMillis = serverNowMillis
                )
            }

            GOperatSubmenu.UTILERIA -> {
                if (isCommissionAdmin) {
                    adminUtileriaItems(
                        uiState = uiState,
                        viewModel = viewModel,
                        actor = actor,
                        booths = managementBooths,
                        serverNowMillis = serverNowMillis
                    )
                } else {
                    item(key = "g_operat_utileria_readonly_info") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("g_operat_utileria_non_commission_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = "Información de utilería",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "Utilería Operativa",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "El registro manual de gastos de Utilería aplica a Administradores de tipo Comisión por venta. Puede continuar gestionando el consumo de rollos y revisando todos los descuentos operativos desde los demás submenús de Gasto operativo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }

    if (showMonthDatePicker) {
        val initialMonthDayKey = String.format(Locale.US, "%04d-%02d-01", selectedYear, selectedMonth + 1)
        FactGenPendDatePickerDialog(
            title = "Seleccionar mes y año",
            initialDayKey = initialMonthDayKey,
            onDateSelected = { pickedKey ->
                val parts = pickedKey.split("-")
                val y = parts.getOrNull(0)?.toIntOrNull()
                val m = parts.getOrNull(1)?.toIntOrNull()
                if (y != null && m != null && m in 1..12) {
                    selectedYear = y
                    selectedMonth = m - 1
                }
            },
            onDismiss = { showMonthDatePicker = false }
        )
    }

    if (showWeekDatePicker) {
        FactGenPendDatePickerDialog(
            title = "Señala un día de la semana que deseas mostrar",
            initialDayKey = weekAnchorDayKey,
            onDateSelected = { pickedKey ->
                weekAnchorDayKey = pickedKey
                selectedPreset = GOperatDatePreset.WEEK_7
            },
            onDismiss = { showWeekDatePicker = false }
        )
    }

    if (showStartDatePicker) {
        FactGenPendDatePickerDialog(
            title = "Fecha inicial (Desde)",
            initialDayKey = customStartKey,
            onDateSelected = { pickedKey ->
                customStartKey = pickedKey
                if (customStartKey > customEndKey) customEndKey = pickedKey
                selectedPreset = GOperatDatePreset.CUSTOM
            },
            onDismiss = { showStartDatePicker = false }
        )
    }

    if (showEndDatePicker) {
        FactGenPendDatePickerDialog(
            title = "Fecha final (Hasta)",
            initialDayKey = customEndKey,
            onDateSelected = { pickedKey ->
                customEndKey = pickedKey
                if (customEndKey < customStartKey) customStartKey = pickedKey
                selectedPreset = GOperatDatePreset.CUSTOM
            },
            onDismiss = { showEndDatePicker = false }
        )
    }
}
