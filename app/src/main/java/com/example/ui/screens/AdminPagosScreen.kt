package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.BoothEntity
import com.example.data.local.CollectionInvoiceDiscountEntity
import com.example.data.local.InvoiceDiscountType
import com.example.data.repository.AdminMonthlyPaymentsDashboard
import com.example.data.repository.BoothMonthlyUtilitiesEngine
import com.example.data.repository.BoothMonthlyUtilityStatus
import com.example.data.repository.MonthlyPaymentHistoryRow
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.Locale
import java.util.TimeZone

private data class PendingUtilityPaymentTarget(
    val booth: BoothEntity,
    val type: InvoiceDiscountType,
    val configuredAmount: Double
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminPagosScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val actor = uiState.currentUser ?: return
    val activeTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val nowMs = uiState.serverClock.currentServerMillis()
    val currentYearMonth = remember(nowMs, activeTimeZone.id) {
        BoothMonthlyUtilitiesEngine.yearMonthKeyOf(nowMs, activeTimeZone)
    }
    var selectedYearMonth by remember(actor.id, currentYearMonth) {
        mutableStateOf(currentYearMonth)
    }
    var pendingTarget by remember { mutableStateOf<PendingUtilityPaymentTarget?>(null) }

    val dashboard = remember(
        actor,
        uiState.activeTenantId,
        uiState.scopedBooths,
        uiState.scopedUsers,
        uiState.scopedTickets,
        uiState.scopedCollectionInvoiceDiscounts,
        selectedYearMonth,
        currentYearMonth,
        activeTimeZone.id
    ) {
        BoothMonthlyUtilitiesEngine.buildMonthlyDashboard(
            admin = actor,
            tenantId = uiState.activeTenantId,
            scopedBooths = uiState.scopedBooths,
            users = uiState.scopedUsers,
            tickets = uiState.scopedTickets,
            discounts = uiState.scopedCollectionInvoiceDiscounts,
            yearMonthKey = selectedYearMonth,
            anchorYearMonthKey = currentYearMonth,
            timeZone = activeTimeZone,
            historyMonthsCount = 6
        )
    }

    val canGoNext = selectedYearMonth < currentYearMonth

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("admin_pagos_screen")
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "hero_header") {
                PagosHeroDashboardCard(
                    dashboard = dashboard,
                    canGoNext = canGoNext,
                    onPrevMonth = {
                        selectedYearMonth = BoothMonthlyUtilitiesEngine.shiftYearMonth(selectedYearMonth, -1)
                    },
                    onNextMonth = {
                        if (canGoNext) {
                            selectedYearMonth = BoothMonthlyUtilitiesEngine.shiftYearMonth(selectedYearMonth, 1)
                        }
                    },
                    onResetCurrent = {
                        selectedYearMonth = currentYearMonth
                    }
                )
            }

            if (dashboard.isCommissionAdmin) {
                item(key = "commission_ratio") {
                    CommissionOperationalRatioCard(dashboard = dashboard)
                }
            }

            item(key = "kpi_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    UtilityKpiCard(
                        modifier = Modifier.weight(1f),
                        title = "Alquiler",
                        icon = Icons.Default.Home,
                        accentColor = ImperialTeal,
                        paidAmount = dashboard.totalRentPaid,
                        configuredAmount = dashboard.totalRentConfigured,
                        paidCount = dashboard.rentPaidCount,
                        totalCount = dashboard.totalBoothsCount
                    )
                    UtilityKpiCard(
                        modifier = Modifier.weight(1f),
                        title = "Energía",
                        icon = Icons.Default.Bolt,
                        accentColor = BurnishedGold,
                        paidAmount = dashboard.totalElectricityPaid,
                        configuredAmount = dashboard.totalElectricityConfigured,
                        paidCount = dashboard.electricityPaidCount,
                        totalCount = dashboard.totalBoothsCount
                    )
                }
            }

            item(key = "monthly_history") {
                MonthlyPaymentsHistoryCard(
                    historyRows = dashboard.historyRows,
                    selectedYearMonth = selectedYearMonth,
                    onSelectMonth = { selectedYearMonth = it }
                )
            }

            item(key = "section_booths_title") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Storefront,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Estado por Puesto (${dashboard.totalBoothsCount})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = dashboard.dateRangeLabelEs,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (dashboard.boothRows.isEmpty()) {
                item(key = "empty_booths") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_pagos_empty_booths"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.StoreMallDirectory,
                                contentDescription = "Sin puestos",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Sin puestos asignados",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Cuando tengas puestos asignados en Gestión con sus montos mensuales de Alquiler y Energía, aquí podrás controlar y registrar sus pagos.",
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(dashboard.boothRows, key = { it.booth.id }) { row ->
                    BoothMonthlyUtilityCard(
                        status = row,
                        monthLabel = dashboard.monthLabelEs,
                        onPayClick = { type, suggested ->
                            pendingTarget = PendingUtilityPaymentTarget(
                                booth = row.booth,
                                type = type,
                                configuredAmount = suggested
                            )
                        }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    pendingTarget?.let { target ->
        RegisterMonthlyUtilityPaymentDialog(
            target = target,
            monthLabel = dashboard.monthLabelEs,
            dateRangeLabel = dashboard.dateRangeLabelEs,
            onDismiss = { pendingTarget = null },
            onConfirm = { amount, detail ->
                viewModel.recordAdminMonthlyUtilityPayment(
                    booth = target.booth,
                    type = target.type,
                    amount = amount,
                    yearMonthKey = selectedYearMonth,
                    detail = detail,
                    onPaid = { pendingTarget = null }
                )
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PagosHeroDashboardCard(
    dashboard: AdminMonthlyPaymentsDashboard,
    canGoNext: Boolean,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onResetCurrent: () -> Unit
) {
    val progress = remember(dashboard.totalPaid, dashboard.totalConfigured) {
        when {
            dashboard.totalConfigured > 0.005 -> (dashboard.totalPaid / dashboard.totalConfigured).toFloat().coerceIn(0f, 1f)
            dashboard.totalPaid > 0.005 -> 1f
            else -> 0f
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_pagos_hero_card"),
        shape = RoundedCornerShape(18.dp),
        color = MidnightNavy,
        shadowElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(MidnightNavy, SlateTeal)
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "PAGOS MENSUALES",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = BurnishedGoldLight
                    )
                    Text(
                        text = "Alquiler y Energía",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.White.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (dashboard.isCommissionAdmin) "Por Comisión" else "Salario Fijo",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }

            // Month navigation selector
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = Color.Black.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onPrevMonth,
                        modifier = Modifier.testTag("admin_pagos_prev_month")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Mes anterior",
                            tint = Color.White
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onResetCurrent)
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = dashboard.monthLabelEs,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "Intervalo ${dashboard.dateRangeLabelEs} (${dashboard.daysInMonth} días)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                    IconButton(
                        onClick = onNextMonth,
                        enabled = canGoNext,
                        modifier = Modifier.testTag("admin_pagos_next_month")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "Mes siguiente",
                            tint = if (canGoNext) Color.White else Color.White.copy(alpha = 0.3f)
                        )
                    }
                }
            }

            // Total paid highlight
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Total pagado en el mes",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Text(
                        text = formatMoney(dashboard.totalPaid),
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        modifier = Modifier.testTag("admin_pagos_total_paid")
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "Presupuesto mensual",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                    Text(
                        text = formatMoney(dashboard.totalConfigured),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = BurnishedGoldLight
                    )
                }
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = BurnishedGoldLight,
                trackColor = Color.White.copy(alpha = 0.18f)
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeroStatusPill(
                    icon = Icons.Default.Home,
                    text = "Alquiler ${dashboard.rentPaidCount}/${dashboard.totalBoothsCount}"
                )
                HeroStatusPill(
                    icon = Icons.Default.Bolt,
                    text = "Energía ${dashboard.electricityPaidCount}/${dashboard.totalBoothsCount}"
                )
                HeroStatusPill(
                    icon = Icons.Default.CheckCircle,
                    text = "Completos ${dashboard.fullyPaidBoothsCount}/${dashboard.totalBoothsCount}"
                )
            }
        }
    }
}

@Composable
private fun HeroStatusPill(icon: ImageVector, text: String) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color.White.copy(alpha = 0.14f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = BurnishedGoldLight,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun CommissionOperationalRatioCard(dashboard: AdminMonthlyPaymentsDashboard) {
    val pct = dashboard.operationalConsumptionPct
    val hasCommission = dashboard.monthlyOperationalCommission > 0.005
    val statusColor = when {
        !hasCommission && dashboard.totalPaid > 0.005 -> RiskRed
        pct > 100.0 -> RiskRed
        pct > 80.0 -> RiskAmber
        else -> RiskGreen
    }
    val statusBg = when {
        !hasCommission && dashboard.totalPaid > 0.005 -> RiskRedContainer
        pct > 100.0 -> RiskRedContainer
        pct > 80.0 -> RiskAmberContainer
        else -> RiskGreenContainer
    }
    val statusLabel = when {
        !hasCommission && dashboard.totalPaid <= 0.005 -> "Sin comisión generada"
        !hasCommission -> "Excede comisión del mes"
        pct > 100.0 -> "Supera el 100% operativo"
        pct > 80.0 -> "Cerca del límite operativo"
        else -> "Dentro de la comisión"
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_pagos_commission_ratio_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.2.dp, statusColor.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(statusBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PieChart,
                            contentDescription = null,
                            tint = statusColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Impacto en Comisión Operativa",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Base 100%: ${String.format(Locale.US, "%.1f", dashboard.operationalExpensePct)}% de ventas (${dashboard.daysInMonth} días)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusBg
                ) {
                    Text(
                        text = if (hasCommission) "${String.format(Locale.US, "%.1f", pct)}%" else "—",
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                            .testTag("admin_pagos_commission_pct"),
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor
                    )
                }
            }

            LinearProgressIndicator(
                progress = { (pct / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(5.dp)),
                color = statusColor,
                trackColor = statusColor.copy(alpha = 0.16f)
            )

            if (!hasCommission) {
                Text(
                    text = "Sin comisión generada en el mes (${dashboard.dateRangeLabelEs}). Ventas registradas en el mes: ${formatMoney(dashboard.monthlyTotalSales)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CommissionMiniStat(
                        modifier = Modifier.weight(1f),
                        label = "Comisión op. (100%)",
                        value = formatMoney(dashboard.monthlyOperationalCommission),
                        valueColor = MaterialTheme.colorScheme.onSurface
                    )
                    CommissionMiniStat(
                        modifier = Modifier.weight(1f),
                        label = "Alquiler + Energía",
                        value = formatMoney(dashboard.totalPaid),
                        valueColor = statusColor
                    )
                    CommissionMiniStat(
                        modifier = Modifier.weight(1f),
                        label = if (dashboard.remainingOperationalCommission >= 0.0) "Disponible" else "Déficit",
                        value = formatMoney(kotlin.math.abs(dashboard.remainingOperationalCommission)),
                        valueColor = if (dashboard.remainingOperationalCommission >= 0.0) RiskGreen else RiskRed
                    )
                }
                Text(
                    text = "$statusLabel • Ventas del mes (${dashboard.dateRangeLabelEs}): ${formatMoney(dashboard.monthlyTotalSales)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CommissionMiniStat(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    valueColor: Color
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UtilityKpiCard(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    accentColor: Color,
    paidAmount: Double,
    configuredAmount: Double,
    paidCount: Int,
    totalCount: Int
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(accentColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "$paidCount/$totalCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            }
            Text(
                text = formatMoney(paidAmount),
                style = MaterialTheme.typography.titleMedium,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "de ${formatMoney(configuredAmount)}",
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MonthlyPaymentsHistoryCard(
    historyRows: List<MonthlyPaymentHistoryRow>,
    selectedYearMonth: String,
    onSelectMonth: (String) -> Unit
) {
    val maxMonthTotal = remember(historyRows) {
        historyRows.maxOfOrNull { it.totalPaid }?.takeIf { it > 0.005 } ?: 1.0
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_pagos_history_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BarChart,
                        contentDescription = null,
                        tint = ImperialTeal,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Pagado por Mes (Últimos 6 meses)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Toca un mes para ver el detalle de sus puestos",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                historyRows.forEach { item ->
                    val isSelected = item.yearMonthKey == selectedYearMonth
                    val rentFraction = (item.rentPaid / maxMonthTotal).toFloat().coerceIn(0f, 1f)
                    val elecFraction = (item.electricityPaid / maxMonthTotal).toFloat().coerceIn(0f, 1f)
                    val totalFraction = (rentFraction + elecFraction).coerceIn(0f, 1f)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSelected) ImperialTeal.copy(alpha = 0.12f)
                                else Color.Transparent
                            )
                            .clickable { onSelectMonth(item.yearMonthKey) }
                            .padding(vertical = 6.dp, horizontal = 2.dp)
                            .testTag("admin_pagos_history_${item.yearMonthKey}"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (item.totalPaid > 0.005) {
                                formatCompactMoney(item.totalPaid)
                            } else {
                                "C$0"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isSelected) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .height(68.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            if (totalFraction > 0f) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(totalFraction)
                                        .clip(RoundedCornerShape(6.dp))
                                ) {
                                    if (item.electricityPaid > 0.005) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight((item.electricityPaid / item.totalPaid).toFloat().coerceAtLeast(0.05f))
                                                .background(BurnishedGold)
                                        )
                                    }
                                    if (item.rentPaid > 0.005) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight((item.rentPaid / item.totalPaid).toFloat().coerceAtLeast(0.05f))
                                                .background(ImperialTeal)
                                        )
                                    }
                                }
                            }
                        }
                        Text(
                            text = item.shortLabelEs.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(color = ImperialTeal, label = "Alquiler")
                LegendDot(color = BurnishedGold, label = "Energía")
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun BoothMonthlyUtilityCard(
    status: BoothMonthlyUtilityStatus,
    monthLabel: String,
    onPayClick: (InvoiceDiscountType, Double) -> Unit
) {
    val cardBorder = if (status.isFullyPaid) RiskGreen.copy(alpha = 0.55f)
    else MaterialTheme.colorScheme.outlineVariant

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_pagos_booth_${status.booth.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MidnightNavy.copy(alpha = 0.1f)
                        ) {
                            Text(
                                text = status.booth.displayBoothCode,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = status.booth.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Vendedor: ${status.sellerName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatMoney(status.totalPaid),
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (status.isFullyPaid) RiskGreen else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "de ${formatMoney(status.totalConfigured)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            UtilityStatusRow(
                label = "Alquiler",
                icon = Icons.Default.Home,
                accentColor = ImperialTeal,
                configuredAmount = status.configuredRent,
                payment = status.rentPayment,
                boothId = status.booth.id,
                type = InvoiceDiscountType.ALQUILER,
                monthLabel = monthLabel,
                onPay = { onPayClick(InvoiceDiscountType.ALQUILER, status.configuredRent) }
            )

            UtilityStatusRow(
                label = "Energía",
                icon = Icons.Default.Bolt,
                accentColor = BurnishedGold,
                configuredAmount = status.configuredElectricity,
                payment = status.electricityPayment,
                boothId = status.booth.id,
                type = InvoiceDiscountType.ENERGIA,
                monthLabel = monthLabel,
                onPay = { onPayClick(InvoiceDiscountType.ENERGIA, status.configuredElectricity) }
            )
        }
    }
}

@Composable
private fun UtilityStatusRow(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    configuredAmount: Double,
    payment: CollectionInvoiceDiscountEntity?,
    boothId: String,
    type: InvoiceDiscountType,
    monthLabel: String,
    onPay: () -> Unit
) {
    val isPaid = payment != null
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = if (isPaid) RiskGreenContainer.copy(alpha = 0.45f)
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isPaid) RiskGreen else RiskAmber
                    ) {
                        Text(
                            text = if (isPaid) "Pagado" else "Pendiente",
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                if (payment != null) {
                    val who = payment.detailedByName.ifBlank {
                        if (payment.detailedByRoleEnum.isStandardSeller) "Vendedor" else "Administrador"
                    }
                    Text(
                        text = "${formatMoney(payment.amount)} • $who • ${payment.discountDateKey}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = if (configuredAmount > 0.005) {
                            "Mensual configurado: ${formatMoney(configuredAmount)}"
                        } else {
                            "Sin monto configurado en $monthLabel"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (isPaid) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "$label pagado",
                    tint = RiskGreen,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                Button(
                    onClick = onPay,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_pagos_pay_${type.name.lowercase(Locale.US)}_$boothId"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = "Pagar",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun RegisterMonthlyUtilityPaymentDialog(
    target: PendingUtilityPaymentTarget,
    monthLabel: String,
    dateRangeLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (amount: Double, detail: String) -> Unit
) {
    var amountText by remember(target.booth.id, target.type) {
        mutableStateOf(
            if (target.configuredAmount > 0.005) {
                String.format(Locale.US, "%.2f", target.configuredAmount)
            } else {
                ""
            }
        )
    }
    var detailText by remember(target.booth.id, target.type) { mutableStateOf("") }
    val parsedAmount = amountText.replace(",", "").trim().toDoubleOrNull() ?: 0.0
    val isValid = parsedAmount > 0.005

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (target.type == InvoiceDiscountType.ALQUILER) Icons.Default.Home else Icons.Default.Bolt,
                contentDescription = null,
                tint = if (target.type == InvoiceDiscountType.ALQUILER) ImperialTeal else BurnishedGold
            )
        },
        title = {
            Text(
                text = "Registrar pago de ${target.type.labelEs}",
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "${target.booth.displayBoothCode} • ${target.booth.name}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$monthLabel ($dateRangeLabel)",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        if (raw.matches(Regex("^\\d*\\.?\\d{0,2}$"))) amountText = raw
                    },
                    label = { Text("Monto pagado (C$)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_pagos_dialog_amount_input")
                )

                OutlinedTextField(
                    value = detailText,
                    onValueChange = { detailText = it },
                    label = { Text("Detalle o referencia (opcional)") },
                    placeholder = { Text("Ej. Recibo #104, transferencia") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_pagos_dialog_detail_input")
                )

                Text(
                    text = "Solo se permite un registro mensual de ${target.type.labelEs} para este puesto. Al guardarlo, quedará bloqueado para otros ingresos durante $monthLabel.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_pagos_dialog_cancel")
            ) {
                Text("Cancelar")
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(parsedAmount, detailText.trim()) },
                enabled = isValid,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_pagos_dialog_confirm")
            ) {
                Text("Confirmar pago")
            }
        }
    )
}

private fun formatCompactMoney(value: Double): String = when {
    value >= 1_000_000.0 -> "C$${String.format(Locale.US, "%.1fM", value / 1_000_000.0)}"
    value >= 1_000.0 -> "C$${String.format(Locale.US, "%.1fk", value / 1_000.0)}"
    else -> "C$${String.format(Locale.US, "%.0f", value)}"
}
