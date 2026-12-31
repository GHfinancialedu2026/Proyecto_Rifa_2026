package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.unit.sp
import com.example.data.local.PaperRollConsumptionLogEntity
import com.example.data.repository.AdminGOperatEngine
import com.example.data.repository.GOperatBoothRow
import com.example.data.repository.GOperatReport
import com.example.data.repository.PaperRollStockLevel
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.boothAccentColor
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

@Composable
internal fun GOperatBalanceHeroCard(report: GOperatReport) {
    val isLoss = report.isNegativeBalance
    val isSurplus = report.isPositiveBalance
    val headerColor = when {
        isLoss -> RiskRed
        isSurplus -> RiskGreen
        else -> MaterialTheme.colorScheme.primary
    }
    val balanceSign = when {
        isLoss -> "-"
        isSurplus -> "+"
        else -> ""
    }
    val balanceLabel = when {
        isLoss -> "BALANCE NEGATIVO (PÉRDIDA OPERATIVA)"
        isSurplus -> "BALANCE POSITIVO (SUPERÁVIT OPERATIVO)"
        else -> "BALANCE OPERATIVO EQUILIBRADO"
    }

    SystemTitledPanel(
        title = "Balance de Gastos Operativos",
        subtitle = "${report.rangeStartDisplay} – ${report.rangeEndDisplay} • ${report.selectedBoothLabel}",
        icon = if (isLoss) Icons.Default.WarningAmber else Icons.Default.AccountBalanceWallet,
        headerColor = headerColor,
        borderWidth = if (isLoss) 2.dp else 1.2.dp,
        modifier = Modifier.testTag("g_operat_balance_hero_card")
    ) {
        // Row 1: Total de Venta + Comisión para Gastos Operativos
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FinanceMetricBox(
                label = "Total de Venta",
                value = formatMoney(report.totalSales),
                subtitle = "${report.totalTicketsCount} boleto(s) • ${report.boothsIncludedCount} puesto(s)",
                accentColor = MaterialTheme.colorScheme.primary,
                icon = Icons.Default.PointOfSale,
                modifier = Modifier
                    .weight(1f)
                    .testTag("g_operat_total_sales_metric")
            )
            FinanceMetricBox(
                label = "Comisión Gasto operativo",
                value = formatMoney(report.generatedOperationalCommission),
                subtitle = "${"%.1f".format(Locale.US, report.operationalCommissionPct)}% s/ venta total",
                accentColor = ImperialTeal,
                icon = Icons.Default.Percent,
                modifier = Modifier
                    .weight(1f)
                    .testTag("g_operat_commission_metric")
            )
        }

        // Row 2: Total Gastos Operativos + % Consumido de Comisión
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FinanceMetricBox(
                label = "Total Gastos Op.",
                value = formatMoney(report.totalOperationalExpenses),
                subtitle = "${"%.2f".format(Locale.US, report.expenseToSalesPct)}% sobre venta",
                accentColor = if (isLoss) RiskRed else RiskAmber,
                icon = Icons.Default.MoneyOff,
                modifier = Modifier
                    .weight(1f)
                    .testTag("g_operat_total_expenses_metric")
            )
            FinanceMetricBox(
                label = "Uso de Comisión",
                value = "${"%.1f".format(Locale.US, report.commissionConsumedPct)}%",
                subtitle = if (report.lossBoothsCount > 0) {
                    "${report.lossBoothsCount} puesto(s) en pérdida"
                } else {
                    "Sin puestos en pérdida"
                },
                accentColor = if (report.commissionConsumedPct > 100.0 || report.lossBoothsCount > 0) RiskRed else RiskGreen,
                icon = Icons.Default.Speed,
                modifier = Modifier
                    .weight(1f)
                    .testTag("g_operat_commission_usage_metric")
            )
        }

        // Compact 3-column total expenses composition inside Resumen
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Descuentos (${report.totalDiscountsCount})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMoney(report.totalDiscountsAmount), style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Rollos (${"%.1f".format(Locale.US, report.totalPaperRollConsumedRolls)})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMoney(report.totalPaperRollConsumedCost), style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                }
                Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("Utilería (${report.totalUtileriaExpensesCount})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatMoney(report.totalUtileriaExpensesAmount), style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Prominent Balance Box — HIGHLIGHTED IN RED when negative
        Surface(
            color = when {
                isLoss -> RiskRedContainer
                isSurplus -> RiskGreen.copy(alpha = 0.12f)
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            },
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                width = if (isLoss) 2.dp else 1.2.dp,
                color = if (isLoss) RiskRed else if (isSurplus) RiskGreen else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("g_operat_balance_result_banner")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            imageVector = when {
                                isLoss -> Icons.Default.TrendingDown
                                isSurplus -> Icons.Default.TrendingUp
                                else -> Icons.Default.Balance
                            },
                            contentDescription = balanceLabel,
                            tint = headerColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = balanceLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = headerColor
                        )
                    }
                    Surface(
                        color = headerColor,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (isLoss) "EN PÉRDIDA" else if (isSurplus) "FAVORABLE" else "NEUTRO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                FinanceAutoFitMoneyText(
                    text = "$balanceSign${formatMoney(abs(report.operationalBalance))}",
                    color = headerColor,
                    maxFontSize = 24.sp,
                    minFontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = if (isLoss) {
                        "Alerta: los gastos operativos (${formatMoney(report.totalOperationalExpenses)}) superan la comisión generada (${formatMoney(report.generatedOperationalCommission)}) por ${formatMoney(abs(report.operationalBalance))}."
                    } else if (isSurplus) {
                        "La comisión de gastos operativos (${formatMoney(report.generatedOperationalCommission)}) cubre todos los gastos (${formatMoney(report.totalOperationalExpenses)}) con un excedente de ${formatMoney(report.operationalBalance)}."
                    } else {
                        "Fórmula: Comisión Gasto operativo (${formatMoney(report.generatedOperationalCommission)}) − Gastos Totales (${formatMoney(report.totalOperationalExpenses)})."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isLoss) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (isLoss) FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}

@Composable
internal fun GOperatRollConsumptionOverviewCard(
    report: GOperatReport,
    onOpenRollsSubmenu: () -> Unit
) {
    val hasAlert = report.lowPaperBoothsCount > 0
    SystemTitledPanel(
        title = "Consumo de Rollos en el Período",
        subtitle = "Telemetría física de papel térmico, costo del período y stock en puestos",
        icon = Icons.Default.ReceiptLong,
        headerColor = if (hasAlert) RiskRed else MaterialTheme.colorScheme.secondary,
        modifier = Modifier.testTag("g_operat_roll_overview_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FinanceMetricBox(
                label = "Rollos Consumidos",
                value = "${"%.2f".format(Locale.US, report.totalPaperRollConsumedRolls)} rollo(s)",
                subtitle = "${"%.1f".format(Locale.US, report.totalPaperRollConsumedCm)} cm • ${report.totalPaperRollPrintEventsCount} impr.",
                accentColor = MaterialTheme.colorScheme.primary,
                icon = Icons.Default.Straighten,
                modifier = Modifier.weight(1f)
            )
            FinanceMetricBox(
                label = "Costo Consumo",
                value = formatMoney(report.totalPaperRollConsumedCost),
                subtitle = "Entregados: ${report.totalPaperRollDistributedRolls} rollo(s)",
                accentColor = ImperialTeal,
                icon = Icons.Default.Payments,
                modifier = Modifier.weight(1f)
            )
        }

        Surface(
            color = if (hasAlert) RiskRedContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (hasAlert) RiskRed else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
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
                        text = if (hasAlert) {
                            "¡${report.lowPaperBoothsCount} puesto(s) en mínimo de papel!"
                        } else {
                            "Stock restante en puestos: ${"%.1f".format(Locale.US, report.totalRemainingRollsInBooths)} rollo(s)"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (hasAlert) RiskRed else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Gestione stock, entregas y detalle completo en Gasto de Rollos.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onOpenRollsSubmenu,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("g_operat_open_rolls_submenu_btn")
                ) {
                    Text("Ver Rollos", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
internal fun GOperatExpenseCompositionCard(
    report: GOperatReport,
    onOpenDiscounts: () -> Unit,
    onOpenRolls: () -> Unit,
    onOpenUtileria: () -> Unit
) {
    val total = report.totalOperationalExpenses.coerceAtLeast(0.0)
    fun pctOfTotal(part: Double): Double = if (total > 0.0) (part / total) * 100.0 else 0.0

    SystemTitledPanel(
        title = "Desglose de Gastos Operativos",
        subtitle = "Rubros que componen el total de ${formatMoney(report.totalOperationalExpenses)}",
        icon = Icons.Default.PieChart,
        headerColor = MaterialTheme.colorScheme.tertiary,
        modifier = Modifier.testTag("g_operat_composition_card")
    ) {
        GOperatBreakdownRow(
            title = "Descuentos en Facturas (${report.totalDiscountsCount})",
            amount = report.totalDiscountsAmount,
            sharePct = pctOfTotal(report.totalDiscountsAmount),
            subtitle = "Vendedores/Rot.: ${formatMoney(report.sellerDiscountsAmount)} • Admin: ${formatMoney(report.adminDiscountsAmount)}",
            accentColor = RiskAmber,
            actionLabel = "Ver detalle",
            onAction = onOpenDiscounts
        )
        HorizontalDivider()
        GOperatBreakdownRow(
            title = "Consumo de Rollos (${"%.2f".format(Locale.US, report.totalPaperRollConsumedRolls)} rollos)",
            amount = report.totalPaperRollConsumedCost,
            sharePct = pctOfTotal(report.totalPaperRollConsumedCost),
            subtitle = "${"%.1f".format(Locale.US, report.totalPaperRollConsumedCm)} cm impresos • Entregas: ${formatMoney(report.totalPaperRollDistributedCost)}",
            accentColor = ImperialTeal,
            actionLabel = "Ver rollos",
            onAction = onOpenRolls
        )
        HorizontalDivider()
        GOperatBreakdownRow(
            title = "Gastos de Utilería (${report.totalUtileriaExpensesCount})",
            amount = report.totalUtileriaExpensesAmount,
            sharePct = pctOfTotal(report.totalUtileriaExpensesAmount),
            subtitle = "Renta, recargas, insumos, mobiliario y otros gastos registrados",
            accentColor = MaterialTheme.colorScheme.primary,
            actionLabel = "Gestionar",
            onAction = onOpenUtileria
        )
    }
}

@Composable
private fun GOperatBreakdownRow(
    title: String,
    amount: Double,
    sharePct: Double,
    subtitle: String,
    accentColor: Color,
    actionLabel: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatMoney(amount),
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor
                )
                Text(
                    text = "${"%.1f".format(Locale.US, sharePct)}% del gasto",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LinearProgressIndicator(
                progress = { (sharePct / 100.0).toFloat().coerceIn(0f, 1f) },
                color = accentColor,
                trackColor = accentColor.copy(alpha = 0.16f),
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.width(8.dp))
            TextButton(
                onClick = onAction,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun GOperatBoothComparisonCard(report: GOperatReport) {
    SystemTitledPanel(
        title = "Gastos Operativos por Puesto vs % Comisión",
        subtitle = if (report.lossBoothsCount > 0) {
            "${report.lossBoothsCount} puesto(s) con PÉRDIDA (gasto mayor a su comisión generada) • Ordenados primero"
        } else {
            "Comparativo por puesto: gastos totales vs comisión generada (${"%.1f".format(Locale.US, report.operationalCommissionPct)}%)"
        },
        icon = Icons.Default.Storefront,
        headerColor = if (report.lossBoothsCount > 0) RiskRed else MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag("g_operat_booths_comparison_card")
    ) {
        if (report.boothRows.isEmpty()) {
            Text(
                text = "No hay puestos asignados dentro del filtro seleccionado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            report.boothRows.forEachIndexed { idx, row ->
                GOperatBoothDetailItem(row = row, index = idx)
            }
        }
    }
}

@Composable
private fun GOperatBoothDetailItem(row: GOperatBoothRow, index: Int) {
    val accent = if (row.isLoss) RiskRed else boothAccentColor(row.boothId, index)
    val balanceColor = if (row.isLoss) RiskRed else if (row.operationalBalance > 0.005) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant
    val balanceSign = if (row.isLoss) "-" else if (row.operationalBalance > 0.005) "+" else ""

    Surface(
        color = if (row.isLoss) RiskRedContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (row.isLoss) 1.8.dp else 1.dp,
            color = if (row.isLoss) RiskRed else accent.copy(alpha = 0.45f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("g_operat_booth_row_${row.boothId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header row: Booth Name + Loss / Surplus status chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildString {
                            append(row.boothName)
                            if (row.boothCode.isNotBlank()) append(" (${row.boothCode})")
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (row.isLoss) RiskRed else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Vendedor: ${row.sellerName} • ${row.ticketsCount} bol.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = if (row.isLoss) RiskRed else if (row.operationalBalance > 0.005) RiskGreen else MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (row.isLoss) "PÉRDIDA" else if (row.operationalBalance > 0.005) "SUPERÁVIT" else "EQUILIBRADO",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (row.isLoss || row.operationalBalance > 0.005) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Key numbers grid: Sales | Op Commission | Total Expenses | Balance
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FinanceMetricBox(
                    label = "Venta Puesto",
                    value = formatMoney(row.totalSales),
                    subtitle = "Comisión ${"%.1f".format(Locale.US, row.operationalCommissionPct)}%: ${formatMoney(row.generatedOperationalCommission)}",
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                FinanceMetricBox(
                    label = "Gasto Op. Total",
                    value = formatMoney(row.totalOperationalExpenses),
                    subtitle = "${"%.2f".format(Locale.US, row.expenseToSalesPct)}% venta (${"%.0f".format(Locale.US, row.commissionConsumedPct)}% com.)",
                    accentColor = if (row.isLoss) RiskRed else RiskAmber,
                    modifier = Modifier.weight(1f)
                )
            }

            // Itemized mini-strip: Discounts + Rolls + Utilería
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Descuentos (${row.discountsCount})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatMoney(row.discountsAmount), style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Rollos (${"%.1f".format(Locale.US, row.paperRollConsumedRolls)})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatMoney(row.paperRollConsumedCost), style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("Utilería (${row.utileriaExpensesCount})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatMoney(row.utileriaExpensesAmount), style = MaterialTheme.typography.labelMedium, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Progress bar + Net Balance footer
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { (row.commissionConsumedPct / 100.0).toFloat().coerceIn(0f, 1f) },
                    color = if (row.isLoss) RiskRed else if (row.commissionConsumedPct > 80.0) RiskAmber else RiskGreen,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (row.isLoss) {
                            "Gasta ${"%.2f".format(Locale.US, row.expenseToSalesPct)}% vs ${"%.1f".format(Locale.US, row.operationalCommissionPct)}% generado"
                        } else {
                            "Consumo de comisión: ${"%.1f".format(Locale.US, row.commissionConsumedPct)}%"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (row.isLoss) FontWeight.Bold else FontWeight.Normal,
                        color = if (row.isLoss) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Balance: $balanceSign${formatMoney(abs(row.operationalBalance))}",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        color = balanceColor
                    )
                }
            }
        }
    }
}

@Composable
internal fun GOperatPaperRollsPeriodCard(
    report: GOperatReport,
    timeZone: TimeZone
) {
    val dtFormat = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }

    SystemTitledPanel(
        title = "Gasto y Consumo de Rollos en el Período",
        subtitle = "${report.rangeStartDisplay} – ${report.rangeEndDisplay} • ${report.selectedBoothLabel}",
        icon = Icons.Default.ReceiptLong,
        headerColor = ImperialTeal,
        modifier = Modifier.testTag("g_operat_rolls_period_card")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FinanceMetricBox(
                label = "Consumo Físico",
                value = "${"%.2f".format(Locale.US, report.totalPaperRollConsumedRolls)} rollo(s)",
                subtitle = "${"%.1f".format(Locale.US, report.totalPaperRollConsumedCm)} cm • ${report.totalPaperRollPrintEventsCount} eventos",
                accentColor = MaterialTheme.colorScheme.primary,
                icon = Icons.Default.Straighten,
                modifier = Modifier.weight(1f)
            )
            FinanceMetricBox(
                label = "Gasto Estimado Rollos",
                value = formatMoney(report.totalPaperRollConsumedCost),
                subtitle = "Entregas período: ${report.totalPaperRollDistributedRolls} (${formatMoney(report.totalPaperRollDistributedCost)})",
                accentColor = ImperialTeal,
                icon = Icons.Default.Payments,
                modifier = Modifier.weight(1f)
            )
        }

        // Per-booth roll consumption breakdown in queried period
        if (report.boothRows.isNotEmpty()) {
            Text(
                text = "Consumo por Puesto (Período Consultado)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            report.boothRows.forEach { row ->
                val stockColor = when (row.paperStockLevel) {
                    PaperRollStockLevel.DEPLETED, PaperRollStockLevel.EMERGENCY_MINIMUM -> RiskRed
                    PaperRollStockLevel.WARNING_LOW -> RiskAmber
                    PaperRollStockLevel.OPTIMAL -> RiskGreen
                    PaperRollStockLevel.UNCONFIGURED -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (row.isLowPaperAlert) RiskRed else MaterialTheme.colorScheme.outlineVariant),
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
                                text = row.boothName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = formatMoney(row.paperRollConsumedCost),
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = ImperialTeal
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${"%.2f".format(Locale.US, row.paperRollConsumedRolls)} rollo(s) • ${"%.1f".format(Locale.US, row.paperRollConsumedCm)} cm • ${row.paperRollPrintEventsCount} impr.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Stock: ${"%.1f".format(Locale.US, row.remainingRollsInBooth)} r.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = stockColor
                            )
                        }
                        if (row.paperRollDistributedRolls > 0) {
                            Text(
                                text = "Entregados en período: ${row.paperRollDistributedRolls} rollo(s) (${formatMoney(row.paperRollDistributedCost)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        // Distributions in period
        if (report.rollDistributionsInPeriod.isNotEmpty()) {
            HorizontalDivider()
            Text(
                text = "Entregas de Rollos Realizadas (${report.rollDistributionsInPeriod.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            report.rollDistributionsInPeriod.take(15).forEach { dist ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${dist.boothName} • ${dist.quantityRolls} rollo(s)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${dtFormat.format(Date(dist.createdAt))} • ${dist.paperTypeDetail.ifBlank { "${dist.rollWidthCm}×${dist.rollLengthCm} cm" }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (dist.notes.isNotBlank()) {
                                Text(
                                    text = dist.notes,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatMoney(dist.totalCost),
                            style = MaterialTheme.typography.labelLarge,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = ImperialTeal
                        )
                    }
                }
            }
        }

        // Recent consumption print logs in period
        if (report.rollLogsInPeriod.isNotEmpty()) {
            HorizontalDivider()
            Text(
                text = "Últimos Eventos de Consumo (${report.rollLogsInPeriod.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            report.rollLogsInPeriod.take(12).forEach { log ->
                val docLabel = when (log.documentType) {
                    PaperRollConsumptionLogEntity.DOC_ORIGINAL_TICKET -> "Boleto"
                    PaperRollConsumptionLogEntity.DOC_REPRINT -> "Reimpresión"
                    PaperRollConsumptionLogEntity.DOC_REPORT -> "Reporte"
                    PaperRollConsumptionLogEntity.DOC_TEST_PRINT -> "Prueba"
                    else -> log.documentType
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${log.boothName} • $docLabel${if (log.copiesCount > 1) " (×${log.copiesCount})" else ""}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${dtFormat.format(Date(log.createdAt))} • ${log.sellerName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${"%.1f".format(Locale.US, log.printedCm)} cm",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (log.triggeredEmergencyAlert) RiskRed else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
internal fun GOperatDiscountsDetailCard(
    report: GOperatReport,
    timeZone: TimeZone
) {
    val dateTimeFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }

    SystemTitledPanel(
        title = "Detalle de Todos los Descuentos y Fechas",
        subtitle = "${report.totalDiscountsCount} descuento(s) • Total ${formatMoney(report.totalDiscountsAmount)} (${report.rangeStartDisplay} – ${report.rangeEndDisplay})",
        icon = Icons.Default.LocalOffer,
        headerColor = RiskAmber,
        modifier = Modifier.testTag("g_operat_discounts_detail_card")
    ) {
        // Totals breakdown
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FinanceMetricBox(
                label = "Total Descuentos",
                value = formatMoney(report.totalDiscountsAmount),
                subtitle = "${report.totalDiscountsCount} registro(s)",
                accentColor = RiskRed,
                icon = Icons.Default.LocalOffer,
                modifier = Modifier.weight(1f)
            )
            FinanceMetricBox(
                label = "Por Vendedor / Admin",
                value = formatMoney(report.sellerDiscountsAmount),
                subtitle = "Admin: ${formatMoney(report.adminDiscountsAmount)}",
                accentColor = RiskAmber,
                icon = Icons.Default.People,
                modifier = Modifier.weight(1f)
            )
        }

        // Category breakdown chips
        if (report.discountCategoryRows.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Resumen por Categoría de Descuento",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                report.discountCategoryRows.forEach { cat ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${cat.labelEs} (${cat.count})",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${formatMoney(cat.totalAmount)} (${"%.1f".format(Locale.US, cat.sharePct)}%)",
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = RiskAmber
                        )
                    }
                }
            }
            HorizontalDivider()
        }

        // Chronological list of ALL discounts with exact dates
        if (report.filteredDiscounts.isEmpty()) {
            Text(
                text = "No se registraron descuentos en el intervalo y puesto seleccionados.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            Text(
                text = "Listado Cronológico de Descuentos (${report.filteredDiscounts.size})",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            report.filteredDiscounts.forEach { disc ->
                val dateLabel = if (disc.discountDateKey.isNotBlank()) {
                    AdminGOperatEngine.formatDayKeyDisplay(disc.discountDateKey)
                } else {
                    dateTimeFmt.format(Date(disc.discountDateMillis))
                }
                val exactTimestamp = dateTimeFmt.format(Date(disc.createdAt))

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("g_operat_discount_item_${disc.id}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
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
                                Surface(
                                    color = RiskAmber.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = disc.discountTypeLabel.ifBlank { disc.discountTypeEnum.labelEs },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskAmber,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = dateLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Text(
                                text = "-${formatMoney(disc.amount)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskRed
                            )
                        }

                        Text(
                            text = buildString {
                                append(disc.boothName)
                                if (disc.boothCode.isNotBlank()) append(" (${disc.boothCode})")
                                if (disc.invoiceFolio.isNotBlank()) append(" • Factura ${disc.invoiceFolio}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Text(
                            text = "Registrado por: ${disc.detailedByName} (${disc.detailedByRoleLabelEs}) • $exactTimestamp",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (disc.detail.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Detalle: ${disc.detail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Text(
                            text = "Evaluación Caja: ${disc.evaluationStatusEnum.labelEs}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
