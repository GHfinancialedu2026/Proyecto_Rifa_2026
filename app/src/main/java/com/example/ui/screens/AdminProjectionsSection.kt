package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.*
import com.example.ui.components.ColoredSubmenuChip
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatMoney
import com.example.ui.components.submenuAccentAt
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Primary top-level "Proyecciones" screen in the Administrator's main navigation menu.
 */
@Composable
fun AdminProjectionsScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val actor = uiState.currentUser ?: return
    val activeTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val serverNowMillis = uiState.serverClock.currentServerMillis()

    val controller = rememberAdminProjectionsController(
        actor = actor,
        tenantId = uiState.activeTenantId,
        scopedBooths = uiState.scopedBooths,
        users = uiState.users,
        tickets = uiState.tickets,
        savedGoal = uiState.systemPrefs.projectionGoalForAdmin(actor.id),
        serverNowMillis = serverNowMillis,
        timeZone = activeTimeZone,
        onSaveGoal = { targetAmt, startKey, endKey, basis ->
            viewModel.saveAdminProjectionGoal(
                targetPaymentAmount = targetAmt,
                goalStartDateKey = startKey,
                goalEndDateKey = endKey,
                goalBasis = basis
            )
        }
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_projections_main_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        adminProjectionsItems(
            state = controller,
            onPrintReport = { ctx, rep -> viewModel.printAdminProjectionReport(ctx, rep) }
        )
    }
}

/**
 * Stateful holder & LazyList items for the Administrator's "Proyecciones" window.
 * Allows embedding directly inside LazyColumn-based screens without nested scrolling conflicts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberAdminProjectionsController(
    actor: UserEntity,
    tenantId: String,
    scopedBooths: List<BoothEntity>,
    users: List<UserEntity>,
    tickets: List<TicketSaleEntity>,
    savedGoal: AdminProjectionGoalConfig,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onSaveGoal: (targetAmount: Double, startKey: String, endKey: String, basis: ProjectionGoalBasis) -> Unit
): AdminProjectionsControllerState {
    val todayKey = remember(serverNowMillis / 60_000L, timeZone.id) {
        AdminProjectionsEngine.dayKeyOf(serverNowMillis, timeZone)
    }
    val defaultMonthStart = remember(serverNowMillis / 60_000L, timeZone.id) {
        AdminProjectionsEngine.startOfMonthKey(serverNowMillis, timeZone)
    }
    val defaultMonthEnd = remember(serverNowMillis / 60_000L, timeZone.id) {
        AdminProjectionsEngine.endOfMonthKey(serverNowMillis, timeZone)
    }

    var datePreset by remember(actor.id) { mutableStateOf(ProjectionsDateRangePreset.LAST_7_DAYS) }
    var customStartKey by remember(actor.id) { mutableStateOf(AdminProjectionsEngine.shiftDaysKey(serverNowMillis, -6, timeZone)) }
    var customEndKey by remember(actor.id) { mutableStateOf(todayKey) }
    var searchQuery by remember(actor.id) { mutableStateOf("") }

    var targetPaymentText by remember(actor.id, savedGoal.targetPaymentAmount) {
        mutableStateOf(
            if (savedGoal.targetPaymentAmount > 0.005) {
                "${kotlin.math.round(savedGoal.targetPaymentAmount).toLong()}"
            } else ""
        )
    }
    var goalStartKey by remember(actor.id, savedGoal.goalStartDateKey) {
        mutableStateOf(savedGoal.goalStartDateKey.ifBlank { defaultMonthStart })
    }
    var goalEndKey by remember(actor.id, savedGoal.goalEndDateKey) {
        mutableStateOf(savedGoal.goalEndDateKey.ifBlank { defaultMonthEnd })
    }
    var goalBasis by remember(actor.id, savedGoal.goalBasis) {
        mutableStateOf(savedGoal.goalBasis)
    }

    // Active DatePicker dialog target: "RANGE_START", "RANGE_END", "GOAL_START", "GOAL_END"
    var activeDatePickerTarget by remember { mutableStateOf<String?>(null) }

    val (resolvedStartKey, resolvedEndKey) = remember(
        datePreset, customStartKey, customEndKey, serverNowMillis / 60_000L, timeZone.id
    ) {
        AdminProjectionsEngine.resolvePresetRange(
            preset = datePreset,
            customStartKey = customStartKey,
            customEndKey = customEndKey,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    val liveTargetAmount = targetPaymentText.trim().replace(",", ".").toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val liveGoalConfig = remember(liveTargetAmount, goalStartKey, goalEndKey, goalBasis) {
        AdminProjectionGoalConfig(
            targetPaymentAmount = liveTargetAmount,
            goalStartDateKey = goalStartKey,
            goalEndDateKey = goalEndKey,
            goalBasis = goalBasis
        )
    }

    val report = remember(
        actor,
        tenantId,
        scopedBooths,
        users,
        tickets,
        resolvedStartKey,
        resolvedEndKey,
        liveGoalConfig,
        searchQuery,
        serverNowMillis / 30_000L,
        timeZone.id
    ) {
        AdminProjectionsEngine.buildReport(
            admin = actor,
            tenantId = tenantId,
            scopedBooths = scopedBooths,
            users = users,
            tickets = tickets,
            rangeStartDateKey = resolvedStartKey,
            rangeEndDateKey = resolvedEndKey,
            goalConfig = liveGoalConfig,
            searchQuery = searchQuery,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    // DatePickerDialog hosted right here whenever user taps any of the 4 date buttons
    activeDatePickerTarget?.let { target ->
        val initialKey = when (target) {
            "RANGE_START" -> resolvedStartKey
            "RANGE_END" -> resolvedEndKey
            "GOAL_START" -> goalStartKey
            else -> goalEndKey
        }
        val initialMs = remember(target, initialKey) {
            AdminProjectionsEngine.dayStartMillis(initialKey, TimeZone.getTimeZone("UTC"))
                .takeIf { it > 0L } ?: serverNowMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMs)
        DatePickerDialog(
            onDismissRequest = { activeDatePickerTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            val pickedKey = AdminProjectionsEngine.dayKeyOf(utcMillis, TimeZone.getTimeZone("UTC"))
                            when (target) {
                                "RANGE_START" -> {
                                    customStartKey = pickedKey
                                    if (customEndKey < pickedKey) customEndKey = pickedKey
                                    datePreset = ProjectionsDateRangePreset.CUSTOM
                                }
                                "RANGE_END" -> {
                                    customEndKey = pickedKey
                                    if (customStartKey > pickedKey) customStartKey = pickedKey
                                    datePreset = ProjectionsDateRangePreset.CUSTOM
                                }
                                "GOAL_START" -> {
                                    goalStartKey = pickedKey
                                    if (goalEndKey < pickedKey) goalEndKey = pickedKey
                                }
                                "GOAL_END" -> {
                                    goalEndKey = pickedKey
                                    if (goalStartKey > pickedKey) goalStartKey = pickedKey
                                }
                            }
                        }
                        activeDatePickerTarget = null
                    }
                ) { Text("Aceptar", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { activeDatePickerTarget = null }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    return AdminProjectionsControllerState(
        report = report,
        datePreset = datePreset,
        onSelectDatePreset = { datePreset = it },
        searchQuery = searchQuery,
        onSearchQueryChange = { searchQuery = it },
        onPickRangeStart = { activeDatePickerTarget = "RANGE_START" },
        onPickRangeEnd = { activeDatePickerTarget = "RANGE_END" },
        targetPaymentText = targetPaymentText,
        onTargetPaymentTextChange = { raw ->
            if (raw.isEmpty() || raw.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                targetPaymentText = raw
            }
        },
        goalBasis = goalBasis,
        onSelectGoalBasis = { goalBasis = it },
        onPickGoalStart = { activeDatePickerTarget = "GOAL_START" },
        onPickGoalEnd = { activeDatePickerTarget = "GOAL_END" },
        onApplyQuickGoalDuration = { days ->
            goalStartKey = todayKey
            goalEndKey = AdminProjectionsEngine.shiftDaysKey(serverNowMillis, days - 1, timeZone)
        },
        onSaveGoalClick = {
            onSaveGoal(liveTargetAmount, goalStartKey, goalEndKey, goalBasis)
        },
        onClearGoalClick = {
            targetPaymentText = ""
            onSaveGoal(0.0, goalStartKey, goalEndKey, goalBasis)
        },
        hasUnsavedGoalChanges = abs(liveTargetAmount - savedGoal.targetPaymentAmount) > 0.005 ||
            goalStartKey != savedGoal.goalStartDateKey ||
            goalEndKey != savedGoal.goalEndDateKey ||
            goalBasis != savedGoal.goalBasis
    )
}

data class AdminProjectionsControllerState(
    val report: AdminProjectionsReport,
    val datePreset: ProjectionsDateRangePreset,
    val onSelectDatePreset: (ProjectionsDateRangePreset) -> Unit,
    val searchQuery: String,
    val onSearchQueryChange: (String) -> Unit,
    val onPickRangeStart: () -> Unit,
    val onPickRangeEnd: () -> Unit,
    val targetPaymentText: String,
    val onTargetPaymentTextChange: (String) -> Unit,
    val goalBasis: ProjectionGoalBasis,
    val onSelectGoalBasis: (ProjectionGoalBasis) -> Unit,
    val onPickGoalStart: () -> Unit,
    val onPickGoalEnd: () -> Unit,
    val onApplyQuickGoalDuration: (Int) -> Unit,
    val onSaveGoalClick: () -> Unit,
    val onClearGoalClick: () -> Unit,
    val hasUnsavedGoalChanges: Boolean
)

fun LazyListScope.adminProjectionsItems(
    state: AdminProjectionsControllerState,
    onPrintReport: (Context, AdminProjectionsReport) -> Unit
) {
    val report = state.report

    // 1. Header + Print Action
    item(key = "admin_projections_header") {
        val context = LocalContext.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_projections_header"),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.weight(1f)) {
                SectionHeader(
                    title = "Proyecciones",
                    subtitle = "Ventas por puesto, comisiones y meta diaria por vendedor."
                )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { onPrintReport(context, report) },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_projections_print_btn")
            ) {
                Icon(Icons.Default.Print, contentDescription = "Imprimir proyección", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Imprimir", fontWeight = FontWeight.Bold)
            }
        }
    }

    // 2. Searchable Date Range Card
    item(key = "admin_projections_date_range") {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_projections_date_card")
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
                            imageVector = Icons.Default.DateRange,
                            contentDescription = null,
                            tint = SubmenuIndigo,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Rango de Fecha de Consulta",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MidnightNavy
                        )
                    }
                    Surface(
                        color = SubmenuIndigo.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${report.analysisDaysCount} día(s)",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = SubmenuIndigo,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(ProjectionsDateRangePreset.entries) { idx, preset ->
                        val presetIcon = when (preset) {
                            ProjectionsDateRangePreset.TODAY -> Icons.Default.Today
                            ProjectionsDateRangePreset.LAST_7_DAYS -> Icons.Default.DateRange
                            ProjectionsDateRangePreset.LAST_15_DAYS -> Icons.Default.CalendarViewWeek
                            ProjectionsDateRangePreset.LAST_30_DAYS -> Icons.Default.CalendarMonth
                            ProjectionsDateRangePreset.CURRENT_MONTH -> Icons.Default.EventNote
                            ProjectionsDateRangePreset.CUSTOM -> Icons.Default.EditCalendar
                        }
                        ColoredSubmenuChip(
                            selected = state.datePreset == preset,
                            onClick = { state.onSelectDatePreset(preset) },
                            label = preset.labelEs,
                            accentColor = submenuAccentAt(idx),
                            icon = presetIcon,
                            modifier = Modifier.testTag("admin_proj_preset_${preset.name.lowercase(Locale.US)}")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProjectionDateButton(
                        label = "Desde",
                        dateDisplay = report.rangeStartDisplay,
                        onClick = state.onPickRangeStart,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_proj_range_start_btn")
                    )
                    ProjectionDateButton(
                        label = "Hasta",
                        dateDisplay = report.rangeEndDisplay,
                        onClick = state.onPickRangeEnd,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_proj_range_end_btn")
                    )
                }

                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = state.onSearchQueryChange,
                    label = { Text("Buscar puesto o vendedor") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Buscar puesto") },
                    trailingIcon = {
                        if (state.searchQuery.isNotBlank()) {
                            IconButton(onClick = { state.onSearchQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_proj_search_input")
                )
            }
        }
    }

    // 3. Executive Consolidated Hero Summary (Total Sales + Commission Pay + Operational Commission)
    item(key = "admin_projections_consolidated_hero") {
        Card(
            shape = MaterialTheme.shapes.large,
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_projections_summary_hero")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(MidnightNavy, SlateTeal, ImperialTeal)
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "SUMA TOTAL DE TODOS TUS PUESTOS",
                                style = MaterialTheme.typography.labelSmall,
                                color = BurnishedGoldLight,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = formatMoney(report.totalSalesAllBooths),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = Color.White,
                                modifier = Modifier.testTag("admin_proj_total_sales_value")
                            )
                            Text(
                                text = "${report.totalBoothsCount} puesto(s) (${report.activeBoothsCount} activos) • ${report.totalTicketsCount} boleto(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.82f)
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "Prom. Diario",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = formatMoney(report.overallDailyAverageSales),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.18f))

                    // Commission Pay vs Operational Expense Commission
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ProjectionHeroCommissionTile(
                            title = "Pago por Comisión",
                            pctLabel = if (report.isCommissionAdmin) "${"%.1f".format(Locale.US, report.adminCommissionPct)}%" else "Fijo",
                            amountText = formatMoney(report.generatedCommissionPay),
                            accentBg = BurnishedGold.copy(alpha = 0.24f),
                            accentBorder = BurnishedGoldLight.copy(alpha = 0.65f),
                            valueColor = BurnishedGoldLight,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_proj_commission_pay_tile")
                        )
                        ProjectionHeroCommissionTile(
                            title = "Comisión Pagos Operativos",
                            pctLabel = "${"%.1f".format(Locale.US, report.adminOperationalPct)}%",
                            amountText = formatMoney(report.generatedOperationalCommission),
                            accentBg = Color.White.copy(alpha = 0.13f),
                            accentBorder = Color.White.copy(alpha = 0.35f),
                            valueColor = Color.White,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_proj_operational_commission_tile")
                        )
                    }

                    // Combined Total + Weekly Average strip
                    Surface(
                        color = Color.Black.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "Total Combinado (${"%.1f".format(Locale.US, report.combinedAdminPct)}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = formatMoney(report.totalCombinedAdminCommission),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = RiskGreenContainer,
                                    modifier = Modifier.testTag("admin_proj_combined_commission_value")
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Prom. Semanal Global",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = formatMoney(report.overallWeeklyAverageSales),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 4. Interactive Payment Goal Planner ("Meta de Pago por Fechas")
    item(key = "admin_projections_goal_planner") {
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.5.dp, SubmenuEmerald),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_projections_goal_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SubmenuEmerald.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Flag,
                                contentDescription = null,
                                tint = SubmenuEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Meta de Pago en Proyección",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MidnightNavy
                            )
                            Text(
                                text = "Define cuánto deseas ganar y en qué fechas para calcular la meta diaria por vendedor.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Target Payment Amount Input
                OutlinedTextField(
                    value = state.targetPaymentText,
                    onValueChange = state.onTargetPaymentTextChange,
                    label = { Text("Pago deseado a alcanzar (C$)") },
                    placeholder = { Text("Ej.: 15000") },
                    leadingIcon = {
                        Icon(Icons.Default.Payments, contentDescription = null, tint = SubmenuEmerald)
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_proj_goal_amount_input")
                )

                // Goal Basis Selector (Solo Pago Comisión vs Combinado con Operativos)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(ProjectionGoalBasis.entries) { idx, basis ->
                        val rateTxt = when (basis) {
                            ProjectionGoalBasis.COMMISSION_PAY_ONLY -> "${"%.1f".format(Locale.US, report.adminCommissionPct)}%"
                            ProjectionGoalBasis.COMBINED_WITH_OPERATIONAL -> "${"%.1f".format(Locale.US, report.combinedAdminPct)}%"
                        }
                        val basisIcon = when (basis) {
                            ProjectionGoalBasis.COMMISSION_PAY_ONLY -> Icons.Default.Percent
                            ProjectionGoalBasis.COMBINED_WITH_OPERATIONAL -> Icons.Default.AccountBalanceWallet
                        }
                        ColoredSubmenuChip(
                            selected = state.goalBasis == basis,
                            onClick = { state.onSelectGoalBasis(basis) },
                            label = "${basis.shortLabelEs} ($rateTxt)",
                            accentColor = if (idx == 0) SubmenuEmerald else SubmenuPlum,
                            icon = basisIcon,
                            modifier = Modifier.testTag("admin_proj_goal_basis_${basis.name.lowercase(Locale.US)}")
                        )
                    }
                }

                // Quick Goal Period Chips + Custom Start/End Pickers
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val quickPeriods = listOf(
                        Triple(7, "Semana (7d)", Icons.Default.DateRange),
                        Triple(15, "Quincena (15d)", Icons.Default.CalendarViewWeek),
                        Triple(30, "Mes (30d)", Icons.Default.CalendarMonth)
                    )
                    itemsIndexed(quickPeriods) { idx, (days, label, periodIcon) ->
                        ColoredSubmenuChip(
                            selected = report.goalDaysCount == days,
                            onClick = { state.onApplyQuickGoalDuration(days) },
                            label = label,
                            accentColor = submenuAccentAt(idx + 2),
                            icon = periodIcon,
                            modifier = Modifier.testTag("admin_proj_goal_period_$days")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProjectionDateButton(
                        label = "Inicio Meta",
                        dateDisplay = report.goalStartDisplay,
                        onClick = state.onPickGoalStart,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_proj_goal_start_btn")
                    )
                    ProjectionDateButton(
                        label = "Fin Meta (${report.goalDaysCount}d)",
                        dateDisplay = report.goalEndDisplay,
                        onClick = state.onPickGoalEnd,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_proj_goal_end_btn")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = state.onSaveGoalClick,
                        enabled = state.hasUnsavedGoalChanges,
                        colors = ButtonDefaults.buttonColors(containerColor = SubmenuEmerald),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("admin_proj_save_goal_btn")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (state.hasUnsavedGoalChanges) "Guardar Meta" else "Meta Guardada",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (report.targetPaymentAmount > 0.005) {
                        OutlinedButton(
                            onClick = state.onClearGoalClick,
                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.65f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_proj_clear_goal_btn")
                        ) {
                            Text("Limpiar", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Live Calculated Target Output
                if (report.hasActiveGoal) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, SubmenuEmerald),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_proj_required_per_seller_card")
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
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "META DIARIA POR VENDEDOR / PUESTO",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SubmenuEmerald
                                    )
                                    Text(
                                        text = "Cada vendedor debe promediar esta venta diaria durante ${report.goalDaysCount} día(s) (${report.activeBoothsCount.coerceAtLeast(1)} puestos):",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText.copy(alpha = 0.82f)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = formatMoney(report.requiredDailySalesPerSeller),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp
                                    ),
                                    color = SubmenuEmerald,
                                    modifier = Modifier.testTag("admin_proj_required_daily_per_seller_value")
                                )
                            }

                            HorizontalDivider(color = SubmenuEmerald.copy(alpha = 0.25f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Venta Total Requerida", style = MaterialTheme.typography.labelSmall, color = DeepInkText.copy(alpha = 0.72f))
                                    Text(
                                        text = formatMoney(report.requiredTotalSalesForGoal),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
                                        color = MidnightNavy
                                    )
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("Meta Diaria Global", style = MaterialTheme.typography.labelSmall, color = DeepInkText.copy(alpha = 0.72f))
                                    Text(
                                        text = formatMoney(report.requiredDailySalesAllBooths),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
                                        color = MidnightNavy
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("Meta Sem./Puesto", style = MaterialTheme.typography.labelSmall, color = DeepInkText.copy(alpha = 0.72f))
                                    Text(
                                        text = formatMoney(report.requiredWeeklySalesPerSeller),
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
                                        color = SubmenuIndigo
                                    )
                                }
                            }

                            // Live Progress Bar inside Goal Date Range
                            val progressFraction = (report.goalProgressPct / 100.0).toFloat().coerceIn(0f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Avance en fechas meta: ${formatMoney(report.actualEarnedInGoalWindow)} / ${formatMoney(report.targetPaymentAmount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = DeepInkText
                                    )
                                    Text(
                                        text = "${"%.1f".format(Locale.US, report.goalProgressPct)}%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
                                        color = SubmenuEmerald
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { progressFraction },
                                    color = SubmenuEmerald,
                                    trackColor = Color.White.copy(alpha = 0.75f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                                if (report.remainingDaysInGoal > 0 && report.remainingSalesForGoal > 0.005) {
                                    Text(
                                        text = "Restan ${report.remainingDaysInGoal} día(s) • Para completar el saldo restante, cada vendedor requiere ${formatMoney(report.adjustedDailyPerSellerRemaining)}/día.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MidnightNavy,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                } else if (report.targetPaymentAmount > 0.005 && report.effectiveGoalRatePct <= 0.0001) {
                    Surface(
                        color = RiskAmberContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Tu usuario tiene 0% de comisión configurada. Cambia la base a 'Comisión + Operativo' o verifica tu porcentaje con Gerencia.",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepInkText,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }

    // 5. Booth Comparison Header
    item(key = "admin_projections_booths_header") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Comparativo por Puesto (${report.boothRows.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MidnightNavy
                )
                Text(
                    text = "Promedio diario y semanal real vs meta diaria requerida.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (report.hasActiveGoal) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = RiskGreenContainer, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "${report.boothsMeetingGoalCount} OK",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskGreen,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Surface(color = RiskRedContainer, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "${report.boothsBelowGoalCount} Bajos",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }

    // 6. Per-Booth Cards
    if (report.boothRows.isEmpty()) {
        item(key = "admin_projections_booths_empty") {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Storefront,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = if (state.searchQuery.isBlank()) {
                            "No tienes puestos asignados en este entorno."
                        } else {
                            "Sin puestos que coincidan con \"${state.searchQuery}\"."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(report.boothRows, key = { "proj_booth_${it.boothId}" }) { row ->
            AdminBoothProjectionComparisonCard(
                row = row,
                analysisDaysCount = report.analysisDaysCount,
                hasActiveGoal = report.hasActiveGoal
            )
        }
    }
}

@Composable
private fun ProjectionHeroCommissionTile(
    title: String,
    pctLabel: String,
    amountText: String,
    accentBg: Color,
    accentBorder: Color,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accentBg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accentBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(4.dp))
                Surface(
                    color = Color.White.copy(alpha = 0.18f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = pctLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            Text(
                text = amountText,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProjectionDateButton(
    label: String,
    dateDisplay: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = dateDisplay,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MidnightNavy,
                    maxLines = 1
                )
            }
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = label,
                tint = SubmenuIndigo,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun AdminBoothProjectionComparisonCard(
    row: AdminBoothProjectionRow,
    analysisDaysCount: Int,
    hasActiveGoal: Boolean
) {
    val (statusBg, statusFg, borderCol) = when (row.goalStatus) {
        BoothGoalStatus.MEETS_GOAL -> Triple(RiskGreenContainer, RiskGreen, RiskGreen.copy(alpha = 0.65f))
        BoothGoalStatus.NEAR_GOAL -> Triple(RiskAmberContainer, DeepInkText, RiskAmber.copy(alpha = 0.7f))
        BoothGoalStatus.BELOW_GOAL -> Triple(RiskRedContainer, RiskRed, RiskRed.copy(alpha = 0.65f))
        BoothGoalStatus.NO_GOAL -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.outlineVariant
        )
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (hasActiveGoal) 1.3.dp else 1.dp, borderCol),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_proj_booth_card_${row.boothId}")
    ) {
        Column(
            modifier = Modifier.padding(13.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Header: Booth Name + Seller + Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(SubmenuTeal.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storefront,
                            contentDescription = null,
                            tint = SubmenuTeal,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.boothName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MidnightNavy,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${row.sellerName} • ${row.ticketsCount} bol. (${row.activeSellingDays}/$analysisDaysCount d)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatMoney(row.totalSales),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = ImperialTeal
                    )
                    Surface(color = statusBg, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = row.goalStatus.labelEs,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = statusFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // 3-Column Comparison Strip: Daily Avg vs Weekly Avg vs Daily Target
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProjectionMiniStat(
                    label = "Prom. Diario",
                    value = formatMoney(row.dailyAverageSales),
                    accentColor = SubmenuCobalt,
                    modifier = Modifier.weight(1f)
                )
                ProjectionMiniStat(
                    label = "Prom. Semanal",
                    value = formatMoney(row.weeklyAverageSales),
                    accentColor = SubmenuPlum,
                    modifier = Modifier.weight(1f)
                )
                ProjectionMiniStat(
                    label = "Meta Diaria",
                    value = if (row.requiredDailySales > 0.005) formatMoney(row.requiredDailySales) else "—",
                    accentColor = if (row.requiredDailySales > 0.005) SubmenuEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            // Comparison Progress Bar + Gap Readout
            if (row.requiredDailySales > 0.005) {
                val barProgress = (row.dailyCompliancePct / 100.0).toFloat().coerceIn(0f, 1f)
                val barColor = when (row.goalStatus) {
                    BoothGoalStatus.MEETS_GOAL -> RiskGreen
                    BoothGoalStatus.NEAR_GOAL -> RiskAmber
                    else -> RiskRed
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (row.dailyGapAmount >= -0.005) {
                                "Superávit diario: +${formatMoney(abs(row.dailyGapAmount))}/día"
                            } else {
                                "Faltante diario: -${formatMoney(abs(row.dailyGapAmount))}/día"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = barColor
                        )
                        Text(
                            text = "${"%.1f".format(Locale.US, row.dailyCompliancePct)}% de meta",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = barColor
                        )
                    }
                    LinearProgressIndicator(
                        progress = { barProgress },
                        color = barColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            // Footer: Booth Commission & Operational Expense Contribution
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Comisión generada: ${formatMoney(row.generatedAdminCommission)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = BurnishedGold,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Operativo: ${formatMoney(row.generatedOperationalCommission)}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun ProjectionMiniStat(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accentColor.copy(alpha = 0.08f),
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
