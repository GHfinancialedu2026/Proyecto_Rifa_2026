package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.ProjectionHorizon
import com.example.data.local.DrawEntity
import com.example.data.local.NumberRuleEntity
import com.example.data.local.UserRole
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.FiveDayRiskAutoRestrictEngine
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.SellerWinnersSearchEngine
import com.example.data.repository.TicketNumberIdCodec
import com.example.security.SecurityConstants
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun DashboardAndRiskScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val user = uiState.currentUser ?: return
    val isExecutive = user.roleEnum.isExecutive
    val isOwner = user.roleEnum == UserRole.OWNER
    val canManageRiskRules = isExecutive || (user.roleEnum == UserRole.ADMINISTRATOR && user.isExternalRental)
    val canViewRiskMatrix = isExecutive || user.roleEnum == UserRole.ADMINISTRATOR
    var selectedSubTab by remember { mutableIntStateOf(0) } // 0=Matriz, 1=IA/P&L, 2=Consolidación/Riesgo

    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val serverNowMillis = uiState.serverClock.currentServerMillis()
    val todayStartMillis = remember(serverNowMillis / 60_000L, effectiveTimeZone.id) {
        DailyDrawRegistryBuilder.startOfDayMillis(serverNowMillis, effectiveTimeZone)
    }
    val sortedScopedDraws = remember(uiState.scopedDraws) {
        RestrictedNumberValidator.sortDrawsByCutoffAscending(uiState.scopedDraws)
    }

    var selectedDrawId by remember(uiState.activeTenantId) {
        mutableStateOf(
            RestrictedNumberValidator.selectNearestClosingActiveDraw(
                sortedScopedDraws,
                serverNowMillis,
                effectiveTimeZone
            )?.id ?: sortedScopedDraws.firstOrNull()?.id.orEmpty()
        )
    }
    LaunchedEffect(sortedScopedDraws, uiState.activeTenantId) {
        if (sortedScopedDraws.isNotEmpty() && sortedScopedDraws.none { it.id == selectedDrawId }) {
            selectedDrawId = RestrictedNumberValidator.selectNearestClosingActiveDraw(
                sortedScopedDraws,
                serverNowMillis,
                effectiveTimeZone
            )?.id ?: sortedScopedDraws.firstOrNull()?.id.orEmpty()
        }
    }
    val selectedDraw = sortedScopedDraws.firstOrNull { it.id == selectedDrawId }
        ?: sortedScopedDraws.firstOrNull()

    // System-wide matrix date rule: defaults to today's authoritative date, searchable by any date
    var selectedMatrixDateMillis by remember(uiState.activeTenantId) {
        mutableLongStateOf(todayStartMillis)
    }
    val selectedMatrixDateDisplay = remember(selectedMatrixDateMillis, effectiveTimeZone.id) {
        DailyDrawRegistryBuilder.displayDateOf(selectedMatrixDateMillis, effectiveTimeZone)
    }

    // Dialog & matrix mode states
    var onlySoldNumbers by remember { mutableStateOf(false) }
    var tappedNumber by remember { mutableStateOf<String?>(null) }
    var showThresholdDialog by remember { mutableStateOf(false) }
    var showOwner2FaAction by remember { mutableStateOf<String?>(null) } // "PAUSE", "RESUME", "BACKUP", "OVERRIDE_RISK", "WITHDRAWAL"
    var newWithdrawalLimitText by remember { mutableStateOf(uiState.systemPrefs.withdrawalLimit.toInt().toString()) }
    var newOverrideRiskText by remember { mutableStateOf(((selectedDraw?.maxTotalRiskCap ?: 20000.0) + 10000.0).toInt().toString()) }

    val validScopedTickets = remember(uiState.scopedTickets) {
        uiState.scopedTickets.filter { !it.isVoided }
    }
    val drawMultiplier = (selectedDraw?.payoutMultiplier ?: 80.0).coerceAtLeast(1.0)
    val matrixMap = remember(
        validScopedTickets,
        selectedDraw,
        selectedMatrixDateMillis,
        effectiveTimeZone.id
    ) {
        if (selectedDraw == null) emptyMap()
        else NumberMatrixAggregator.aggregateForDrawOnDate(
            tickets = validScopedTickets,
            draw = selectedDraw,
            targetDateMillis = selectedMatrixDateMillis,
            timeZone = effectiveTimeZone
        )
    }
    val activeBoothsInMatrix = remember(matrixMap) {
        NumberMatrixAggregator.distinctActiveBoothCount(matrixMap)
    }
    val rulesMap = remember(uiState.scopedNumberRules, selectedDraw) {
        if (selectedDraw == null) emptyMap()
        else uiState.scopedNumberRules
            .filter { it.drawId == selectedDraw.id }
            .associateBy { it.number.padStart(2, '0') }
    }
    val restrictedSet = remember(rulesMap) {
        rulesMap.filterValues { it.isRestricted }.keys
    }
    val selectedDrawFiveDayRisk = remember(
        uiState.activeTenantId,
        selectedDraw,
        uiState.tickets,
        todayStartMillis,
        effectiveTimeZone.id
    ) {
        if (uiState.activeTenantId != SecurityConstants.TENANT_INTERNAL || selectedDraw == null) {
            null
        } else {
            FiveDayRiskAutoRestrictEngine.evaluateInternalDraws(
                draws = listOf(selectedDraw),
                tickets = uiState.tickets,
                serverNowMillis = todayStartMillis,
                timeZone = effectiveTimeZone
            ).firstOrNull()
        }
    }
    val autoRestrictedPairs = remember(uiState.systemPrefs.autoRiskRestrictedPairsCsv) {
        FiveDayRiskAutoRestrictEngine.decodeAutoRestrictedPairs(uiState.systemPrefs.autoRiskRestrictedPairsCsv)
    }

    val totalGrossSales = remember(validScopedTickets) { validScopedTickets.sumOf { it.amount } }
    val drawMap = remember(uiState.scopedDraws) { uiState.scopedDraws.associateBy { it.id } }
    val totalDeclaredPayouts = remember(validScopedTickets, drawMap) {
        validScopedTickets.sumOf { t ->
            val d = drawMap[t.drawId]
            if (d?.winningNumber != null && d.winningNumber == t.number) t.amount * d.payoutMultiplier else 0.0
        }
    }
    val totalNetProfit = totalGrossSales - totalDeclaredPayouts -
        uiState.scopedPayrollReceipts.sumOf { it.netPayable } -
        uiState.scopedHandovers.sumOf { it.boothDeductions + it.substituteExpenses }

    val highestRiskEntry = remember(matrixMap) { matrixMap.values.maxByOrNull { it.totalEquivalentPrize } }
    val highestRiskNumber = highestRiskEntry?.number
    val currentMaxExposure = highestRiskEntry?.totalEquivalentPrize ?: 0.0
    val drawGrossSales = remember(matrixMap) { matrixMap.values.sumOf { it.totalAmount } }
    val drawTotalPlays = remember(matrixMap) { matrixMap.values.sumOf { it.playCount } }
    val distinctNumbersSold = matrixMap.size
    val maxAllowedSalePerNumber = if (selectedDraw != null && drawMultiplier > 0.0) {
        selectedDraw.maxTotalRiskCap / drawMultiplier
    } else 0.0
    val matrixPalette = rememberMatrixAdaptivePalette()
    val boothMap = remember(uiState.scopedBooths) { uiState.scopedBooths.associateBy { it.id } }
    val boothNamesById = remember(uiState.scopedBooths) { uiState.scopedBooths.associate { it.id to it.name } }

    val overallRiskColor = when {
        selectedDraw == null -> RiskGreen
        selectedDraw.isAutoBlocked || currentMaxExposure >= selectedDraw.maxTotalRiskCap * 0.85 -> RiskRed
        currentMaxExposure >= selectedDraw.maxTotalRiskCap * 0.50 -> RiskAmber
        else -> RiskGreen
    }
    val overallRiskLabel = when (overallRiskColor) {
        RiskRed -> "CON RIESGO"
        RiskAmber -> "RIESGO MEDIO"
        else -> "SIN RIESGO"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = if (selectedSubTab == 0) {
            PaddingValues(horizontal = 8.dp, vertical = 6.dp)
        } else {
            PaddingValues(16.dp)
        },
        verticalArrangement = Arrangement.spacedBy(if (selectedSubTab == 0) 6.dp else 14.dp)
    ) {
        // Multi-Tenant Supervisory Switcher (Owner & Management)
        if (isExecutive && uiState.tenants.size > 1) {
            item {
                SystemTitledPanel(
                    title = "Supervisión Multi-Tenant SaaS",
                    subtitle = "Entorno aislado por organización",
                    icon = Icons.Default.Hub,
                    headerColor = MaterialTheme.colorScheme.primary
                ) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(uiState.tenants) { tenant ->
                            FilterChip(
                                selected = uiState.activeTenantId == tenant.tenantId,
                                onClick = { viewModel.switchSupervisoryTenant(tenant.tenantId) },
                                label = {
                                    Text(if (tenant.isInternal) "Corporativo Interno" else "SaaS: ${tenant.name}")
                                },
                                leadingIcon = {
                                    Icon(
                                        if (tenant.isInternal) Icons.Default.Business else Icons.Default.CloudDone,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // Sub-tabs for Executive / Admin
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedSubTab == 0,
                    onClick = { selectedSubTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(0, 3),
                    icon = {},
                    modifier = Modifier.testTag("tab_risk_matrix")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Matriz", maxLines = 1)
                    }
                }
                SegmentedButton(
                    selected = selectedSubTab == 1,
                    onClick = {
                        selectedSubTab = 1
                        if (uiState.aiReport == null) {
                            viewModel.refreshAiProjections(uiState.selectedHorizon)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(1, 3),
                    icon = {},
                    modifier = Modifier.testTag("tab_analytics_ai")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Insights, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("P&L e IA", maxLines = 1)
                    }
                }
                SegmentedButton(
                    selected = selectedSubTab == 2,
                    onClick = { selectedSubTab = 2 },
                    shape = SegmentedButtonDefaults.itemShape(2, 3),
                    icon = {},
                    modifier = Modifier.testTag("tab_consolidation_risk")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("Riesgo", maxLines = 1)
                    }
                }
            }
        }

        if (selectedSubTab == 0) {
            // Optical 00-99 Risk Matrix placed immediately at top with compact single-screen layout
            if (canViewRiskMatrix) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isExecutive) "Matriz General 00–99" else "Matriz de Riesgo 00–99",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isExecutive) {
                                    "Premio completo (${drawMultiplier.toInt()}x) • ${selectedDraw?.name ?: "-"} • $selectedMatrixDateDisplay"
                                } else {
                                    "Premio completo (${drawMultiplier.toInt()}x) • $selectedMatrixDateDisplay • Toque un nº"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (canManageRiskRules) {
                            FilledTonalButton(
                                onClick = { showThresholdDialog = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 34.dp)
                                    .testTag("configure_risk_thresholds_btn")
                            ) {
                                Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Umbrales", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Draw Selector Chips (Sorted by cutoff hour ascending, compact height for single-screen fit)
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(sortedScopedDraws, key = { it.id }) { draw ->
                            val drawColor = Color(draw.colorHex)
                            val isSelected = selectedDraw?.id == draw.id
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedDrawId = draw.id
                                    tappedNumber = null
                                },
                                label = {
                                    Text(
                                        text = "${draw.name} (${draw.cutoffTime} • ${draw.payoutMultiplier.toInt()}x)",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(drawColor)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = matrixPalette.unsoldCellBg,
                                    labelColor = matrixPalette.primaryText,
                                    selectedContainerColor = matrixPalette.chipSelectedBg,
                                    selectedLabelColor = matrixPalette.chipSelectedText
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = matrixPalette.unsoldBorder,
                                    selectedBorderColor = matrixPalette.chipSelectedBg
                                ),
                                modifier = Modifier
                                    .height(30.dp)
                                    .testTag("risk_matrix_draw_${draw.id}")
                            )
                        }
                    }
                }

                // Compact Date & Draw Cutoff Search Bar
                item {
                    NumberMatrixDateSearchBar(
                        selectedDateMillis = selectedMatrixDateMillis,
                        todayStartMillis = todayStartMillis,
                        selectedDraw = selectedDraw,
                        timeZone = effectiveTimeZone,
                        palette = matrixPalette,
                        onDateSelected = { newDateMs ->
                            selectedMatrixDateMillis = newDateMs
                            tappedNumber = null
                        },
                        testTagPrefix = "risk_matrix",
                        macroBoothSummary = if (isExecutive) {
                            "Macro: $activeBoothsInMatrix/${uiState.scopedBooths.size} puestos"
                        } else {
                            "$activeBoothsInMatrix/${uiState.scopedBooths.size} puestos"
                        },
                        consultedAtMillis = serverNowMillis,
                        compactConsultedTimeInline = true
                    )
                }

                if (selectedDraw != null) {
                    // Compact Draw Matrix KPIs
                    item {
                        NumberMatrixKpiRow(
                            totalSold = drawGrossSales,
                            totalPlays = drawTotalPlays,
                            multiplierSubtitle = "Premio ${drawMultiplier.toInt()}x",
                            maxCellPrize = currentMaxExposure,
                            distinctNumbersSold = distinctNumbersSold,
                            palette = matrixPalette,
                            compact = true
                        )
                    }

                    // Compact Mode Toggle (Matriz 00-99 vs Vendidos) + Adaptive Risk Legend
                    item {
                        NumberMatrixModeAndLegendRow(
                            onlySoldNumbers = onlySoldNumbers,
                            distinctNumbersSold = distinctNumbersSold,
                            onToggleOnlySold = { onlySoldNumbers = it },
                            palette = matrixPalette,
                            legendItems = listOf(
                                MatrixLegendItem(matrixPalette.soldCellBg, "Vendido"),
                                MatrixLegendItem(RiskAmber, "Medio"),
                                MatrixLegendItem(RiskRed, "Riesgo"),
                                MatrixLegendItem(RestrictedPurple, "Rest.", isBold = false)
                            ),
                            filterAllTestTag = "risk_matrix_filter_all",
                            filterSoldTestTag = "risk_matrix_filter_sold",
                            compact = true
                        )
                    }

                    // Unified 10x10 Adaptive Grid (Full Prize Totals, Single-Screen Fit) OR Sold-Only Ranked List
                    item {
                        if (!onlySoldNumbers) {
                            NumberMatrixGrid00To99(
                                matrixMap = matrixMap,
                                restrictedSet = restrictedSet,
                                inspectedNumber = tappedNumber,
                                maxCellPrize = currentMaxExposure,
                                palette = matrixPalette,
                                cellTestTagPrefix = "matrix_cell_",
                                gridTestTag = "risk_matrix_grid_00_99",
                                cellHeightDp = 32f,
                                gridPaddingDp = 3f,
                                rowSpacingDp = 2f,
                                colSpacingDp = 1.5f,
                                onCellClick = { numKey -> tappedNumber = numKey },
                                cellStyleProvider = { _, summary, isRestricted, isInspected ->
                                    riskAwareNumberMatrixCellStyle(
                                        palette = matrixPalette,
                                        draw = selectedDraw,
                                        summary = summary,
                                        maxCellPrize = currentMaxExposure,
                                        isRestricted = isRestricted,
                                        isInspected = isInspected
                                    )
                                }
                            )
                        } else {
                            NumberMatrixSoldList(
                                matrixMap = matrixMap,
                                restrictedSet = restrictedSet,
                                inspectedNumber = tappedNumber,
                                maxCellPrize = currentMaxExposure,
                                prizeMultiplierLabel = "Premio (${drawMultiplier.toInt()}x)",
                                emptyMessage = "Sin números vendidos en ${selectedDraw.name} (${selectedDraw.cutoffTime}) el $selectedMatrixDateDisplay.",
                                palette = matrixPalette,
                                rowTestTagPrefix = "risk_matrix_sold_row_",
                                onRowClick = { numKey -> tappedNumber = numKey },
                                badgeStyleProvider = { entry ->
                                    val st = riskAwareNumberMatrixCellStyle(
                                        palette = matrixPalette,
                                        draw = selectedDraw,
                                        summary = entry,
                                        maxCellPrize = currentMaxExposure,
                                        isRestricted = entry.number in restrictedSet,
                                        isInspected = false
                                    )
                                    st.backgroundColor to st.numberTextColor
                                },
                                riskBadgeLabelProvider = { entry ->
                                    when {
                                        entry.totalEquivalentPrize >= selectedDraw.maxTotalRiskCap ||
                                            entry.totalEquivalentPrize >= selectedDraw.maxTotalRiskCap * 0.85 ||
                                            entry.totalAmount >= selectedDraw.redThreshold -> "RIESGO" to RiskRed
                                        entry.totalEquivalentPrize >= selectedDraw.maxTotalRiskCap * 0.50 ||
                                            entry.totalAmount >= selectedDraw.amberThreshold -> "MEDIO" to RiskAmber
                                        else -> null
                                    }
                                }
                            )
                        }
                    }

                    // Overall Business Risk Indicator Banner (positioned below matrix so full 00-99 grid fits in one screen)
                    item {
                        ElevatedCard(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = overallRiskColor.copy(alpha = 0.12f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.5.dp, overallRiskColor, MaterialTheme.shapes.medium)
                        ) {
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
                                        Text(
                                            text = "Pérdida Máx. del Sorteo (Premio Equiv. por Nº)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Premio Equiv. Máx.${if (highestRiskNumber != null) " (Nº $highestRiskNumber)" else ""}: ${formatMoney(currentMaxExposure)} / Tope ${formatMoney(selectedDraw.maxTotalRiskCap)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("matrix_max_equivalent_prize")
                                        )
                                    }
                                    Surface(color = overallRiskColor, shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            text = if (selectedDraw.isAutoBlocked) "BLOQUEADO" else overallRiskLabel,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }

                                val progress = (currentMaxExposure / selectedDraw.maxTotalRiskCap.coerceAtLeast(1.0)).toFloat().coerceIn(0f, 1f)
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = overallRiskColor,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Venta total sorteo: ${formatMoney(drawGrossSales)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Máx. venta/Nº (${drawMultiplier.toInt()}x): ${formatMoney(maxAllowedSalePerNumber)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = "Cada celda muestra el premio total completo (Total vendido × ${drawMultiplier.toInt()}x); ningún número puede exceder ${formatMoney(selectedDraw.maxTotalRiskCap)}.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (selectedDraw.isAutoBlocked && isOwner) {
                                    Button(
                                        onClick = { showOwner2FaAction = "OVERRIDE_RISK" },
                                        colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                                        modifier = Modifier.fillMaxWidth().testTag("owner_override_risk_block_btn")
                                    ) {
                                        Icon(Icons.Default.LockOpen, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Desbloquear Límite de Riesgo (Dueño 2FA)")
                                    }
                                }
                            }
                        }
                    }

                    // Internal 5-Day Financial Risk Auto-Restriction Summary (Top 2 highest avg-prize numbers, Sistema vs Dueño)
                    if (selectedDrawFiveDayRisk != null) {
                        item {
                            val top2 = selectedDrawFiveDayRisk.topTwoAutoRestricted
                            val windowLabel = if (selectedDrawFiveDayRisk.windowDateKeys.size >= 2) {
                                "${selectedDrawFiveDayRisk.windowDateKeys.first()} → ${selectedDrawFiveDayRisk.windowDateKeys.last()}"
                            } else {
                                "Últimos 5 días"
                            }
                            val activeRestrictedRules = remember(rulesMap) {
                                rulesMap.values
                                    .filter { it.isRestricted }
                                    .sortedWith(
                                        compareBy<NumberRuleEntity> { if (it.isSystemAutoRestricted) 0 else 1 }
                                            .thenBy { it.number }
                                    )
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = RestrictedPurple.copy(alpha = 0.09f),
                                border = BorderStroke(1.dp, RestrictedPurple.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("risk_five_day_auto_restrict_card")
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
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Shield,
                                                contentDescription = "Prevención de riesgo financiero 5 días",
                                                tint = RestrictedPurple,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Auto-Restricción Riesgo (5 días • Top 2)",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = windowLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RestrictedPurple,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = "Máx. 2 números automáticos por sorteo (Sistema). Los restringidos por el Dueño se mantienen.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (top2.isEmpty()) {
                                        Text(
                                            text = "Sin números con ventas registradas en las 5 matrices de ${selectedDraw.name} durante los últimos 5 días.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            top2.forEachIndexed { idx, stat ->
                                                val rule = rulesMap[stat.number]
                                                val isMarkedRestricted = rule?.isRestricted == true ||
                                                    (selectedDraw.id to stat.number) in autoRestrictedPairs
                                                val originLabel = when {
                                                    rule?.isOwnerRestricted == true -> "Agregado por: Dueño"
                                                    rule?.isSystemAutoRestricted == true || (selectedDraw.id to stat.number) in autoRestrictedPairs ->
                                                        "Agregado por: Sistema"
                                                    else -> "Pendiente de aplicar"
                                                }
                                                val originColor = if (rule?.isOwnerRestricted == true) BurnishedGold else RestrictedPurple
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.surface,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        if (isMarkedRestricted) originColor else MaterialTheme.colorScheme.outlineVariant
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clickable { tappedNumber = stat.number }
                                                        .testTag("risk_five_day_top_${idx + 1}_${stat.number}")
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                                    ) {
                                                        Text(
                                                            text = "#${idx + 1} • Nº ${stat.number}",
                                                            style = MaterialTheme.typography.labelLarge.copy(
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                fontWeight = FontWeight.ExtraBold
                                                            ),
                                                            color = originColor
                                                        )
                                                        Text(
                                                            text = "Prom. 5d: ${formatMoney(stat.averagePrize5Days)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = originLabel,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                            color = originColor,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    if (activeRestrictedRules.isNotEmpty()) {
                                        LazyRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("risk_active_restricted_origins_row")
                                        ) {
                                            items(activeRestrictedRules, key = { "${it.drawId}_${it.number}" }) { rule ->
                                                val isSys = rule.isSystemAutoRestricted
                                                val chipColor = if (isSys) RestrictedPurple else BurnishedGold
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = chipColor.copy(alpha = 0.14f),
                                                    border = BorderStroke(1.dp, chipColor.copy(alpha = 0.55f)),
                                                    modifier = Modifier
                                                        .clickable { tappedNumber = rule.number }
                                                        .testTag("risk_restricted_origin_chip_${rule.number}")
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (isSys) Icons.Default.AutoAwesome else Icons.Default.VerifiedUser,
                                                            contentDescription = "Origen de restricción: ${rule.restrictionOriginLabelEs}",
                                                            tint = chipColor,
                                                            modifier = Modifier.size(13.dp)
                                                        )
                                                        Text(
                                                            text = "Nº ${rule.number} • ${rule.restrictionOriginLabelEs}",
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                fontWeight = FontWeight.Bold
                                                            ),
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Global KPI Cards Grid (placed below the matrix so the full 00-99 matrix fits on one screen)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMetricCard(
                        title = "Ventas Brutas",
                        value = formatMoney(totalGrossSales),
                        subtitle = "${validScopedTickets.size} jugadas activas",
                        icon = Icons.Default.PointOfSale,
                        accentColor = ImperialTeal,
                        modifier = Modifier.weight(1f)
                    )
                    if (isOwner) {
                        StatMetricCard(
                            title = "Ganancia Neta Final",
                            value = formatMoney(totalNetProfit),
                            subtitle = "Acceso exclusivo Dueño",
                            icon = Icons.Default.TrendingUp,
                            accentColor = if (totalNetProfit >= 0) RiskGreen else RiskRed,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        StatMetricCard(
                            title = "Puestos Activos",
                            value = "${uiState.scopedBooths.count { !it.isSuspended }}/${uiState.scopedBooths.size}",
                            subtitle = "${uiState.scopedDraws.count { !it.isClosed }} sorteos abiertos",
                            icon = Icons.Default.Storefront,
                            accentColor = BurnishedGold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (isExecutive) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatMetricCard(
                            title = "Capital Banca",
                            value = formatMoney(uiState.systemPrefs.capitalBancaBalance),
                            subtitle = "Separado de utilidades",
                            icon = Icons.Default.AccountBalanceWallet,
                            accentColor = BurnishedGold,
                            modifier = Modifier.weight(1f)
                        )
                        StatMetricCard(
                            title = "Caja Prestaciones",
                            value = formatMoney(uiState.systemPrefs.benefitsReserveBalance),
                            subtitle = "Reserva laboral RRHH",
                            icon = Icons.Default.Savings,
                            accentColor = RiskGreen,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Owner Master Control Panel
            if (isOwner) {
                item {
                    val masterHeaderColor = MaterialTheme.colorScheme.primary
                    SystemTitledPanel(
                        title = "Panel de Control Maestro (Dueño • 2FA)",
                        icon = Icons.Default.AdminPanelSettings,
                        headerColor = masterHeaderColor,
                        bodyContainerColor = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large,
                        borderWidth = 2.dp,
                        headerTrailing = {
                            Surface(
                                color = if (uiState.systemPrefs.globalOperationsPaused) RiskRed else RiskGreen,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = if (uiState.systemPrefs.globalOperationsPaused) "PAUSADO" else "OPERATIVO",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    showOwner2FaAction = if (uiState.systemPrefs.globalOperationsPaused) "RESUME" else "PAUSE"
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (uiState.systemPrefs.globalOperationsPaused) RiskGreen else RiskRed
                                ),
                                modifier = Modifier.weight(1f).testTag("owner_pause_ops_btn")
                            ) {
                                Icon(
                                    if (uiState.systemPrefs.globalOperationsPaused) Icons.Default.PlayArrow else Icons.Default.PauseCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(if (uiState.systemPrefs.globalOperationsPaused) "Reanudar" else "Pausar Ops")
                            }

                            OutlinedButton(
                                onClick = { showOwner2FaAction = "BACKUP" },
                                border = BorderStroke(1.2.dp, masterHeaderColor),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = masterHeaderColor),
                                modifier = Modifier.weight(1f).testTag("owner_backup_btn")
                            ) {
                                Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Respaldo E2EE")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val lastBackupStr = if (uiState.systemPrefs.lastBackupTimestamp > 0L) {
                                SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(uiState.systemPrefs.lastBackupTimestamp))
                            } else "Pendiente"
                            Text(
                                text = "Límite retiro: ${formatMoney(uiState.systemPrefs.withdrawalLimit)} • Respaldo: $lastBackupStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { showOwner2FaAction = "WITHDRAWAL" },
                                modifier = Modifier.testTag("owner_withdrawal_limit_btn")
                            ) {
                                Text("Ajustar Límite", color = masterHeaderColor, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        } else if (selectedSubTab == 1) {
            // SUB-TAB 1: Winning Numbers Analytics + P&L Evaluation + AI Financial Projections
            val tenantDailyReg = uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId }
            val tenantFinishedRec = uiState.finishedDrawRecords.filter { it.tenantId == uiState.activeTenantId }
            val effectiveTz = TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
            val serverNow = uiState.serverClock.currentServerMillis()
            val overallPrizeEval = SellerWinnersSearchEngine.evaluateFinancePrizes(
                tickets = validScopedTickets,
                draws = uiState.scopedDraws,
                dailyRegistry = tenantDailyReg,
                finishedRecords = tenantFinishedRec,
                serverNowMillis = serverNow,
                timeZone = effectiveTz
            )

            item {
                SectionHeader(
                    title = "Análisis de Números Ganadores y P&L por Sorteo",
                    subtitle = "Evaluación financiera de premios pagados vs. pendientes por pagar"
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dashboard_pnl_prize_summary_row"),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMetricCard(
                        title = "Premios Pagados",
                        value = formatMoney(overallPrizeEval.paidPrizeTotal),
                        subtitle = "${overallPrizeEval.paidTicketsCount} boleto${if (overallPrizeEval.paidTicketsCount == 1) "" else "s"} pagado${if (overallPrizeEval.paidTicketsCount == 1) "" else "s"}",
                        icon = Icons.Default.Verified,
                        accentColor = RiskGreen,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Pend. por Pagar",
                        value = formatMoney(overallPrizeEval.pendingPrizeTotal),
                        subtitle = "${overallPrizeEval.pendingTicketsCount} boleto${if (overallPrizeEval.pendingTicketsCount == 1) "" else "s"} pendiente${if (overallPrizeEval.pendingTicketsCount == 1) "" else "s"}",
                        icon = Icons.Default.PendingActions,
                        accentColor = RiskAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val closedDraws = uiState.scopedDraws.filter { it.winningNumber != null }
            if (closedDraws.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Analytics, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Aún no hay sorteos con número ganador declarado.", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Declare un número ganador desde Operaciones → Sorteos para generar estadísticas de frecuencia y P&L.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(closedDraws) { draw ->
                    val tickets = validScopedTickets.filter { it.drawId == draw.id }
                    val gross = tickets.sumOf { it.amount }
                    val drawPrizeEval = SellerWinnersSearchEngine.evaluateFinancePrizes(
                        tickets = tickets,
                        draws = listOf(draw),
                        dailyRegistry = tenantDailyReg,
                        finishedRecords = tenantFinishedRec,
                        serverNowMillis = serverNow,
                        timeZone = effectiveTz
                    )
                    val payouts = drawPrizeEval.declaredPrizeTotal
                    val pnl = gross - payouts
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color(draw.colorHex),
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = draw.winningNumber ?: "--",
                                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = Color.White
                                        )
                                    }
                                }
                                Column {
                                    Text(draw.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Bruto: ${formatMoney(gross)} • Premios: ${formatMoney(payouts)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Pagados: ${drawPrizeEval.paidTicketsCount} (${formatMoney(drawPrizeEval.paidPrizeTotal)}) • Pend.: ${drawPrizeEval.pendingTicketsCount} (${formatMoney(drawPrizeEval.pendingPrizeTotal)})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (drawPrizeEval.pendingTicketsCount > 0) RiskAmber else RiskGreen
                                    )
                                }
                            }
                            Text(
                                text = (if (pnl >= 0) "+" else "") + formatMoney(pnl),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = if (pnl >= 0) RiskGreen else RiskRed
                            )
                        }
                    }
                }
            }

            // AI-Based Financial Projections Module
            item {
                Spacer(Modifier.height(6.dp))
                SectionHeader(
                    title = "Proyecciones Financieras Basadas en IA",
                    subtitle = "Modelado de escenarios y alertas de varianza",
                    action = {
                        IconButton(
                            onClick = { viewModel.refreshAiProjections(uiState.selectedHorizon) },
                            modifier = Modifier.testTag("refresh_ai_projection_btn")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Recalcular proyección")
                        }
                    }
                )
            }

            // Honest notice banner for Firebase AI Logic requirement
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = RiskAmberContainer,
                    border = BorderStroke(1.dp, RiskAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = RiskAmber)
                        Text(
                            text = uiState.aiReport?.noticeBanner
                                ?: "Datos de muestra: Las proyecciones en vivo con Gemini requieren habilitar Firebase AI Logic.",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepInkText
                        )
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ProjectionHorizon.entries) { h ->
                        FilterChip(
                            selected = uiState.selectedHorizon == h,
                            onClick = { viewModel.refreshAiProjections(h) },
                            label = { Text(h.labelEs) }
                        )
                    }
                }
            }

            if (uiState.aiLoading) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else {
                val report = uiState.aiReport
                if (report != null) {
                    item {
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(report.executiveSummary, style = MaterialTheme.typography.bodyMedium)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = report.varianceAlert,
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }
                        }
                    }

                    items(report.scenarios) { sc ->
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(sc.scenarioName, style = MaterialTheme.typography.titleMedium)
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (sc.projectedNetProfit >= 0) RiskGreenContainer else RiskRedContainer
                                    ) {
                                        Text(
                                            text = sc.cashFlowHealthLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (sc.projectedNetProfit >= 0) RiskGreen else RiskRed,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Ventas: ${formatMoney(sc.projectedGrossSales)}", style = MaterialTheme.typography.bodySmall)
                                    Text("Premios: ${formatMoney(sc.projectedPayouts)}", style = MaterialTheme.typography.bodySmall)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Nómina/Gastos: ${formatMoney(sc.projectedOpCostsAndPayroll)}", style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        text = "Utilidad Neta: ${formatMoney(sc.projectedNetProfit)}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (sc.projectedNetProfit >= 0) RiskGreen else RiskRed
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // SUB-TAB 2: Financial Consolidation & % Analysis + Admin Macro Number Grid + Fraud & Terminal Telemetry
            if (isExecutive) {
                financialConsolidationItems(uiState = uiState)
            }
            macroSalesByNumberGridItems(uiState = uiState)
            riskFraudTelemetryItems(context = context, uiState = uiState, viewModel = viewModel)
        }
    }

    // Cell Tap Dialog: Equivalent Prize Breakdown + Restrict Number / Adjust Cap
    val activeCellNum = tappedNumber
    if (activeCellNum != null && selectedDraw != null) {
        val existingRule = rulesMap[activeCellNum]
        val cellSummary = matrixMap[activeCellNum]
        var restricted by remember(activeCellNum) { mutableStateOf(existingRule?.isRestricted == true) }
        var capText by remember(activeCellNum) {
            mutableStateOf(existingRule?.customCap?.toInt()?.toString() ?: "")
        }
        val currentVol = cellSummary?.totalAmount ?: 0.0
        val currentEqPrize = cellSummary?.totalEquivalentPrize ?: 0.0
        val playCount = cellSummary?.playCount ?: 0
        val remainingSaleRoom = ((selectedDraw.maxTotalRiskCap - currentEqPrize).coerceAtLeast(0.0)) /
            selectedDraw.payoutMultiplier.coerceAtLeast(1.0)

        AlertDialog(
            onDismissRequest = { tappedNumber = null },
            title = { Text("Control Nº $activeCellNum • ${selectedDraw.name} ($selectedMatrixDateDisplay)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = matrixPalette.frameBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, matrixPalette.unsoldBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Premio Equivalente (${selectedDraw.payoutMultiplier.toInt()}x)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = matrixPalette.secondaryText
                                )
                                Text(
                                    text = formatMoney(currentEqPrize),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (currentEqPrize >= selectedDraw.maxTotalRiskCap * 0.85) RiskRed else matrixPalette.soldCellBg
                                )
                            }
                            Text(
                                text = "Venta acumulada: ${formatMoney(currentVol)} × ${selectedDraw.payoutMultiplier.toInt()}x • $playCount jugada(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = matrixPalette.primaryText
                            )
                            Text(
                                text = "Fecha: $selectedMatrixDateDisplay • Cierre ${selectedDraw.cutoffTime} • Disponible vender: ${formatMoney(remainingSaleRoom)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = matrixPalette.secondaryText
                            )
                        }
                    }

                    if (existingRule?.isRestricted == true) {
                        val isSysOrigin = existingRule.isSystemAutoRestricted
                        val originAccent = if (isSysOrigin) RestrictedPurple else BurnishedGold
                        Surface(
                            color = originAccent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, originAccent.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("risk_dialog_restriction_origin_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSysOrigin) Icons.Default.AutoAwesome else Icons.Default.VerifiedUser,
                                    contentDescription = "Origen de número restringido",
                                    tint = originAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isSysOrigin) {
                                        "Número Restringido • Agregado automáticamente por el Sistema (Top 2 / 5 días)"
                                    } else {
                                        "Número Restringido • Agregado manualmente por el Dueño"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (cellSummary != null && cellSummary.tickets.isNotEmpty()) {
                        val boothBreakdown = remember(cellSummary.tickets, boothNamesById, selectedDraw.payoutMultiplier) {
                            NumberMatrixAggregator.summarizeByBooth(
                                tickets = cellSummary.tickets,
                                boothNamesById = boothNamesById,
                                payoutMultiplier = selectedDraw.payoutMultiplier
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Suma macro por puesto (${boothBreakdown.size} puesto${if (boothBreakdown.size == 1) "" else "s"}):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            boothBreakdown.take(5).forEach { b ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${b.boothName} (${b.playCount} jug.) • ${formatMoney(b.totalAmount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatMoney(b.totalEquivalentPrize),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = matrixPalette.soldCellBg
                                    )
                                }
                            }
                            if (boothBreakdown.size > 5) {
                                Text(
                                    text = "+ ${boothBreakdown.size - 5} puestos adicionales",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isOwner) {
                                val internalPlays = cellSummary.tickets.filter { t ->
                                    val b = boothMap[t.boothId]
                                    val isInternalBooth = b?.let {
                                        it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental
                                    } ?: (t.tenantId == SecurityConstants.TENANT_INTERNAL)
                                    SellerWinnersSearchEngine.canUserViewSoldNumberUniqueId(user, isInternalBooth)
                                }
                                if (internalPlays.isNotEmpty()) {
                                    HorizontalDivider()
                                    Text(
                                        text = "ID Único de Números Vendidos (Exclusivo Dueño • Puestos Internos):",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = BurnishedGold
                                    )
                                    internalPlays.take(6).forEach { t ->
                                        val bName = boothMap[t.boothId]?.name ?: t.boothName.ifBlank { "Puesto Interno" }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("risk_dialog_owner_number_id_${t.id}"),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "$bName • ${formatMoney(t.amount)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = TicketNumberIdCodec.formatSoldNumberUniqueId(t.id),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = MidnightNavy
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "Normativa: ID único del número vendido denegado (solo visible para Dueño).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (canManageRiskRules) {
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Marcar como Número Restringido", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "En Ventas Condicionadas requiere un número permitido previo.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = restricted,
                                onCheckedChange = { restricted = it },
                                modifier = Modifier.testTag("number_restricted_switch")
                            )
                        }
                        OutlinedTextField(
                            value = capText,
                            onValueChange = { capText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Tope Opcional por Nº (C$)") },
                            placeholder = { Text("Vacío = solo Límite Riesgo Total") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("number_cap_input")
                        )
                    }
                }
            },
            confirmButton = {
                if (canManageRiskRules) {
                    Button(
                        onClick = {
                            viewModel.updateNumberRule(
                                draw = selectedDraw,
                                number = activeCellNum,
                                isRestricted = restricted,
                                customCap = capText.toDoubleOrNull()
                            )
                            tappedNumber = null
                        },
                        modifier = Modifier.testTag("save_number_rule_btn")
                    ) {
                        Text("Aplicar Cambio")
                    }
                } else {
                    Button(onClick = { tappedNumber = null }) {
                        Text("Cerrar")
                    }
                }
            },
            dismissButton = {
                if (canManageRiskRules) {
                    TextButton(onClick = { tappedNumber = null }) { Text("Cancelar") }
                }
            }
        )
    }

    // Risk Thresholds Dialog
    if (showThresholdDialog && selectedDraw != null) {
        val nowMs = uiState.serverClock.currentServerMillis()
        val todayKey = DailyDrawRegistryBuilder.dayKeyOf(nowMs, effectiveTimeZone)
        val todayEntry = uiState.scopedDailyDrawRegistry.firstOrNull {
            it.drawId == selectedDraw.id && it.drawDateKey == todayKey
        }
        val canEditMaxRiskCap = isOwner &&
            DailyDrawRegistryBuilder.isDrawActiveOnCurrentDate(
                draw = selectedDraw,
                serverNowMillis = nowMs,
                targetDateKey = todayKey,
                timeZone = effectiveTimeZone,
                todayRegistryEntry = todayEntry
            )
        var greenTxt by remember(selectedDraw.id) { mutableStateOf(selectedDraw.greenThreshold.toInt().toString()) }
        var amberTxt by remember(selectedDraw.id) { mutableStateOf(selectedDraw.amberThreshold.toInt().toString()) }
        var redTxt by remember(selectedDraw.id) { mutableStateOf(selectedDraw.redThreshold.toInt().toString()) }
        var maxRiskTxt by remember(selectedDraw.id) { mutableStateOf(selectedDraw.maxTotalRiskCap.toInt().toString()) }

        AlertDialog(
            onDismissRequest = { showThresholdDialog = false },
            title = { Text("Umbrales de Riesgo • ${selectedDraw.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = greenTxt,
                        onValueChange = { greenTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Sin Riesgo / Verde hasta (C$)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = amberTxt,
                        onValueChange = { amberTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Riesgo Medio / Ámbar hasta (C$)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = redTxt,
                        onValueChange = { redTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Con Riesgo / Rojo desde (C$)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = maxRiskTxt,
                        onValueChange = { maxRiskTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        enabled = canEditMaxRiskCap,
                        label = { Text("Pérdida Máx. / Premio Equiv. Máx. por Nº (C$)") },
                        supportingText = {
                            Text(
                                when {
                                    !isOwner -> "Regla general: Únicamente el Dueño puede modificar el límite máximo de riesgo y pérdida."
                                    !canEditMaxRiskCap -> "Regla general: Solo modificable por el Dueño mientras el sorteo esté ACTIVO en la fecha actual."
                                    else -> "Valor total máximo de pérdida por sorteo diario (sumatoria de premio equivalente por cada número en este sorteo)."
                                }
                            )
                        },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateDrawRiskThresholds(
                            draw = selectedDraw,
                            green = greenTxt.toDoubleOrNull() ?: selectedDraw.greenThreshold,
                            amber = amberTxt.toDoubleOrNull() ?: selectedDraw.amberThreshold,
                            red = redTxt.toDoubleOrNull() ?: selectedDraw.redThreshold,
                            maxRisk = if (canEditMaxRiskCap) {
                                maxRiskTxt.toDoubleOrNull() ?: selectedDraw.maxTotalRiskCap
                            } else {
                                selectedDraw.maxTotalRiskCap
                            }
                        )
                        showThresholdDialog = false
                    }
                ) { Text("Guardar Umbrales") }
            },
            dismissButton = {
                TextButton(onClick = { showThresholdDialog = false }) { Text("Cancelar") }
            }
        )
    }

    // Owner Mandatory 2FA Dialog for Master Control actions
    val pending2Fa = showOwner2FaAction
    if (pending2Fa != null) {
        val (title, desc) = when (pending2Fa) {
            "PAUSE" -> "Pausar Operaciones Globales" to "Detendrá inmediatamente la venta de boletos en todos los puestos."
            "RESUME" -> "Reanudar Operaciones Globales" to "Restablecerá la operación de ventas en el sistema."
            "BACKUP" -> "Ejecutar Respaldo de Seguridad E2EE" to "Generará un punto de respaldo cifrado en el registro central."
            "OVERRIDE_RISK" -> "Levantar Bloqueo Automático de Riesgo" to "Aumentará el Límite Máximo de Riesgo a C$ ${newOverrideRiskText} y reactivará el sorteo."
            else -> "Modificar Límite de Retiro" to "Actualizará el límite máximo de retiro financiero (exclusivo Dueño)."
        }

        if (pending2Fa == "WITHDRAWAL") {
            AlertDialog(
                onDismissRequest = { showOwner2FaAction = null },
                title = { Text(title) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = newWithdrawalLimitText,
                            onValueChange = { newWithdrawalLimitText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Nuevo Límite de Retiro (C$)") },
                            singleLine = true
                        )
                        var pin by remember { mutableStateOf("") }
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it },
                            label = { Text("Código 2FA Dueño") },
                            singleLine = true
                        )
                        SwipeToConfirmBar(
                            label = "Deslizar para Guardar Límite",
                            confirmColor = BurnishedGold,
                            onConfirmed = {
                                viewModel.updateWithdrawalLimitByOwner(
                                    newWithdrawalLimitText.toDoubleOrNull() ?: 5000.0,
                                    pin
                                )
                                showOwner2FaAction = null
                            }
                        )
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { showOwner2FaAction = null }) { Text("Cancelar") } }
            )
        } else {
            OwnerTwoFactorDialog(
                title = title,
                description = desc,
                onDismiss = { showOwner2FaAction = null },
                onAuthorized = { code ->
                    when (pending2Fa) {
                        "PAUSE" -> viewModel.toggleGlobalOperationsPause(true, code)
                        "RESUME" -> viewModel.toggleGlobalOperationsPause(false, code)
                        "BACKUP" -> viewModel.triggerSecurityBackup(code)
                        "OVERRIDE_RISK" -> selectedDraw?.let {
                            viewModel.overrideDrawRiskBlockByOwner(
                                it,
                                newOverrideRiskText.toDoubleOrNull() ?: (it.maxTotalRiskCap + 10000.0),
                                code
                            )
                        }
                    }
                    showOwner2FaAction = null
                }
            )
        }
    }
}
