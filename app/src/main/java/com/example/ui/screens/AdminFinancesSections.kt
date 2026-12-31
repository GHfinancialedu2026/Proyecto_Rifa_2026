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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.*
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.boothAccentColor
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun FinanceAutoFitMoneyText(
    text: String,
    color: Color,
    maxFontSize: TextUnit = 20.sp,
    minFontSize: TextUnit = 12.sp,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    modifier: Modifier = Modifier
) {
    var currentSize by remember(text, maxFontSize) { mutableStateOf(maxFontSize) }
    Text(
        text = text,
        color = color,
        style = MaterialTheme.typography.titleMedium.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = currentSize,
            fontWeight = fontWeight
        ),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        onTextLayout = { result ->
            if (result.didOverflowWidth && currentSize > minFontSize) {
                currentSize = (currentSize.value - 1f).coerceAtLeast(minFontSize.value).sp
            }
        },
        modifier = modifier
    )
}

@Composable
internal fun FinanceMetricBox(
    label: String,
    value: String,
    subtitle: String? = null,
    accentColor: Color,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FinanceAutoFitMoneyText(
                text = value,
                color = accentColor,
                maxFontSize = 17.sp,
                minFontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.fillMaxWidth()
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Core financial card:
 * 1. Displays Admin's generated Sales Commission Pay & Operational Expense Commission.
 * 2. Computes Operational Balance = Operational Commission - Total Discounts.
 * 3. Clearly applies the rule:
 *    - Negative balance (Deficit): deducted from Sales Commission Pay.
 *    - Positive balance (Surplus): added to Sales Commission Pay.
 */
@Composable
internal fun AdminFinancesOperationalBalanceCard(
    report: AdminFinancesReport
) {
    val scheme = MaterialTheme.colorScheme
    val balanceColor = when (report.operationalBalanceStatus) {
        OperationalBalanceStatus.SURPLUS -> RiskGreen
        OperationalBalanceStatus.DEFICIT -> RiskRed
        OperationalBalanceStatus.BALANCED -> ImperialTeal
    }
    val netPayColor = if (report.netFinalAdminPay >= -0.005) RiskGreen else RiskRed

    SystemTitledPanel(
        title = "Balance Operativo y Ganancia Neta",
        subtitle = "${report.rangeStartDisplay} – ${report.rangeEndDisplay} • ${report.selectedBoothLabel}",
        icon = Icons.Default.AccountBalance,
        headerColor = scheme.primary
    ) {
        // Hero Net Final Pay Box
        Surface(
            color = netPayColor.copy(alpha = 0.11f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.6.dp, netPayColor),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_finances_net_pay_hero")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (report.isCommissionAdmin) {
                            "Pago Neto Real del Administrador"
                        } else {
                            "Ajuste Operativo sobre Pago"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = balanceColor,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = report.operationalBalanceStatus.labelEs,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                FinanceAutoFitMoneyText(
                    text = formatMoney(report.netFinalAdminPay),
                    color = netPayColor,
                    maxFontSize = 28.sp,
                    minFontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = when (report.operationalBalanceStatus) {
                        OperationalBalanceStatus.SURPLUS ->
                            "Balance operativo positivo (+${formatMoney(report.operationalBalance)}): el sobrante de comisión operativa se suma a tu pago."
                        OperationalBalanceStatus.DEFICIT ->
                            "Balance operativo negativo (-${formatMoney(abs(report.operationalBalance))}): el exceso de descuentos se descuenta de tu ganancia por comisión de venta."
                        OperationalBalanceStatus.BALANCED ->
                            "Tu comisión de gastos operativos cubre exactamente el total de descuentos del período."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface
                )

                if (!report.isCommissionAdmin && report.fixedSalaryReference > 0.005) {
                    Text(
                        text = "${report.fixedSalaryLabel} configurado: ${formatMoney(report.fixedSalaryReference)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                }
            }
        }

        // Two-Column Generated Earnings Breakdown
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FinanceMetricBox(
                label = "Ganancia Pago (${"%.1f".format(Locale.US, report.adminCommissionPct)}%)",
                value = formatMoney(report.generatedSalesCommissionPay),
                subtitle = if (report.isCommissionAdmin) "Comisión por ventas" else "Régimen salario fijo",
                accentColor = scheme.primary,
                icon = Icons.Default.Payments,
                modifier = Modifier.weight(1f)
            )
            FinanceMetricBox(
                label = "Comisión Operativa (${"%.1f".format(Locale.US, report.adminOperationalPct)}%)",
                value = formatMoney(report.generatedOperationalCommission),
                subtitle = "Presupuesto para gastos",
                accentColor = ImperialTeal,
                icon = Icons.Default.AccountBalanceWallet,
                modifier = Modifier.weight(1f)
            )
        }

        // Step-by-step Operational Balance Formula Panel
        Surface(
            color = scheme.surfaceVariant.copy(alpha = 0.42f),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, scheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_finances_operational_balance_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Cálculo del Balance de Gastos Operativos",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = scheme.onSurface
                )

                FinanceLedgerLine(
                    label = "(+) Comisión Gastos Operativos (${"%.1f".format(Locale.US, report.adminOperationalPct)}%)",
                    value = formatMoney(report.generatedOperationalCommission),
                    valueColor = ImperialTeal
                )
                FinanceLedgerLine(
                    label = "(-) Total Descuentos (${report.totalDiscountsCount} reg.)",
                    value = "-${formatMoney(report.totalDiscountsAmount)}",
                    valueColor = RiskRed
                )
                if (report.totalDiscountsCount > 0) {
                    Text(
                        text = "    Vendedores/Rotadores: ${formatMoney(report.sellerDiscountsAmount)}  •  Administrador: ${formatMoney(report.adminDiscountsAmount)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = scheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = scheme.outlineVariant)

                val balancePrefix = when {
                    report.operationalBalance > 0.005 -> "+"
                    else -> ""
                }
                FinanceLedgerLine(
                    label = "(=) Balance Operativo",
                    value = "$balancePrefix${formatMoney(report.operationalBalance)}",
                    valueColor = balanceColor,
                    bold = true
                )

                // Operational budget consumption progress bar
                val progressFraction = (report.operationalConsumptionPct / 100.0).toFloat().coerceIn(0f, 1f)
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Uso del presupuesto operativo",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant
                        )
                        Text(
                            text = "${"%.1f".format(Locale.US, report.operationalConsumptionPct)}%",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (report.operationalConsumptionPct > 100.0) RiskRed else ImperialTeal
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        color = if (report.operationalConsumptionPct > 100.0) RiskRed else ImperialTeal,
                        trackColor = scheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }

                HorizontalDivider(color = scheme.outlineVariant)

                FinanceLedgerLine(
                    label = "(+) Ganancia por Comisión de Venta",
                    value = formatMoney(report.generatedSalesCommissionPay),
                    valueColor = scheme.onSurface
                )
                FinanceLedgerLine(
                    label = if (report.operationalBalance >= 0.0) {
                        "(+) Superávit Operativo sumado al pago"
                    } else {
                        "(-) Pérdida Operativa descontada del pago"
                    },
                    value = "$balancePrefix${formatMoney(report.operationalBalance)}",
                    valueColor = balanceColor
                )

                HorizontalDivider(color = scheme.outlineVariant)

                FinanceLedgerLine(
                    label = "(=) PAGO NETO FINAL",
                    value = formatMoney(report.netFinalAdminPay),
                    valueColor = netPayColor,
                    bold = true
                )
            }
        }
    }
}

@Composable
private fun FinanceLedgerLine(
    label: String,
    value: String,
    valueColor: Color,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = (if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.labelLarge).copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold
            ),
            color = valueColor
        )
    }
}

/**
 * Projection achievement detail in percentage (`si se logró o no, presentado en porcentaje`).
 */
@Composable
internal fun AdminFinancesProjectionStatusCard(
    report: AdminFinancesReport,
    onOpenProjections: () -> Unit
) {
    val proj = report.projectionReport
    val statusColor = when (report.projectionStatus) {
        ProjectionAchievementStatus.ACHIEVED -> RiskGreen
        ProjectionAchievementStatus.IN_PROGRESS -> RiskAmber
        ProjectionAchievementStatus.NOT_ACHIEVED -> RiskRed
        ProjectionAchievementStatus.NO_GOAL -> MaterialTheme.colorScheme.secondary
    }
    val statusIcon = when (report.projectionStatus) {
        ProjectionAchievementStatus.ACHIEVED -> Icons.Default.Verified
        ProjectionAchievementStatus.IN_PROGRESS -> Icons.Default.TrendingUp
        ProjectionAchievementStatus.NOT_ACHIEVED -> Icons.Default.Cancel
        ProjectionAchievementStatus.NO_GOAL -> Icons.Default.Flag
    }

    SystemTitledPanel(
        title = "Cumplimiento de Proyección",
        subtitle = if (proj.hasActiveGoal) {
            "Período meta: ${proj.goalStartDisplay} – ${proj.goalEndDisplay} (${proj.goalDaysCount} días)"
        } else {
            "Meta de pago y desempeño de proyección"
        },
        icon = Icons.Default.TrackChanges,
        headerColor = statusColor
    ) {
        if (!proj.hasActiveGoal) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Aún no tienes una meta de proyección configurada. Configura tu objetivo de pago en Proyecciones para ver aquí tu porcentaje de cumplimiento.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = onOpenProjections,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_finances_open_projections_btn")
                ) {
                    Icon(Icons.Default.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Configurar Meta en Proyecciones", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            // Verdict banner with large percentage
            Surface(
                color = statusColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.5.dp, statusColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_finances_projection_verdict_card")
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = report.projectionStatus.labelEs,
                                tint = statusColor,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text(
                                    text = when (report.projectionStatus) {
                                        ProjectionAchievementStatus.ACHIEVED -> "¡PROYECCIÓN LOGRADA!"
                                        ProjectionAchievementStatus.IN_PROGRESS -> "EN PROGRESO — AÚN NO LOGRADA"
                                        ProjectionAchievementStatus.NOT_ACHIEVED -> "PROYECCIÓN NO LOGRADA"
                                        ProjectionAchievementStatus.NO_GOAL -> "SIN META"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = statusColor
                                )
                                Text(
                                    text = "Base: ${proj.goalBasis.shortLabelEs} (${"%.1f".format(Locale.US, proj.effectiveGoalRatePct)}%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            color = statusColor,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${"%.1f".format(Locale.US, report.projectionAchievedPct)}%",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    LinearProgressIndicator(
                        progress = { (report.projectionAchievedPct / 100.0).toFloat().coerceIn(0f, 1f) },
                        color = statusColor,
                        trackColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                    )

                    Text(
                        text = when (report.projectionStatus) {
                            ProjectionAchievementStatus.ACHIEVED ->
                                "Superaste o alcanzaste tu meta de pago con un cumplimiento del ${"%.1f".format(Locale.US, report.projectionAchievedPct)}% (+${formatMoney(report.projectionShortfallOrSurplusAmount.coerceAtLeast(0.0))} sobre la meta)."
                            ProjectionAchievementStatus.IN_PROGRESS ->
                                "Llevas ${"%.1f".format(Locale.US, report.projectionAchievedPct)}% logrado. Faltan ${proj.remainingDaysInGoal} día(s) y ${formatMoney(abs(report.projectionShortfallOrSurplusAmount))} en pago para cumplir el 100%."
                            ProjectionAchievementStatus.NOT_ACHIEVED ->
                                "El período cerró con ${"%.1f".format(Locale.US, report.projectionAchievedPct)}% de cumplimiento (faltó ${"%.1f".format(Locale.US, (100.0 - report.projectionAchievedPct).coerceAtLeast(0.0))}% / ${formatMoney(abs(report.projectionShortfallOrSurplusAmount))})."
                            ProjectionAchievementStatus.NO_GOAL -> ""
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FinanceMetricBox(
                    label = "Meta de Pago",
                    value = formatMoney(proj.targetPaymentAmount),
                    subtitle = "Venta req.: ${formatMoney(proj.requiredTotalSalesForGoal)}",
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                FinanceMetricBox(
                    label = "Pago Logrado",
                    value = formatMoney(proj.actualEarnedInGoalWindow),
                    subtitle = "Venta log.: ${formatMoney(proj.actualSalesInGoalWindow)}",
                    accentColor = statusColor,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Puestos que cumplen: ${proj.boothsMeetingGoalCount}  •  Por debajo: ${proj.boothsBelowGoalCount}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onOpenProjections,
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text("Ver Proyecciones", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * General Sales Detail + Average per Booth + Average per Shift.
 */
@Composable
internal fun AdminFinancesSalesOverviewCard(
    report: AdminFinancesReport
) {
    val scheme = MaterialTheme.colorScheme
    SystemTitledPanel(
        title = "Detalle General de Ventas y Promedios",
        subtitle = "${report.analysisDaysCount} día(s) • ${report.totalTicketsCount} boletos en ${report.uniqueFoliosCount} recibos",
        icon = Icons.Default.BarChart,
        headerColor = ImperialTeal
    ) {
        // Full-width Sales Total
        FinanceMetricBox(
            label = "Venta Bruta Total (${report.selectedBoothLabel})",
            value = formatMoney(report.totalSales),
            subtitle = "Promedio diario: ${formatMoney(report.dailyAverageSales)}/día  •  Ticket prom.: ${formatMoney(report.averageTicketAmount)}",
            accentColor = scheme.primary,
            icon = Icons.Default.PointOfSale,
            modifier = Modifier.fillMaxWidth()
        )

        // Core requested averages: Average per Booth & Average per Shift
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FinanceMetricBox(
                label = "Promedio Venta / Puesto",
                value = formatMoney(report.averageSalesPerBooth),
                subtitle = "${report.boothsIncludedCount} puesto(s) • ${formatMoney(report.averageDailySalesPerBooth)}/día",
                accentColor = ImperialTeal,
                icon = Icons.Default.Storefront,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_finances_avg_per_booth")
            )
            FinanceMetricBox(
                label = "Promedio Venta / Turno",
                value = formatMoney(report.averageSalesPerShift),
                subtitle = "${report.totalShiftOccurrencesCount} turno(s) con venta",
                accentColor = BurnishedGold,
                icon = Icons.Default.Schedule,
                modifier = Modifier
                    .weight(1f)
                    .testTag("admin_finances_avg_per_shift")
            )
        }

        // Prizes & Net Sales Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FinanceMetricBox(
                label = "Premios Generados",
                value = formatMoney(report.totalPrizesWon),
                subtitle = "Pagados: ${formatMoney(report.totalPrizesPaid)} • Pend.: ${formatMoney(report.totalPrizesPending)}",
                accentColor = RiskRed,
                icon = Icons.Default.EmojiEvents,
                modifier = Modifier.weight(1f)
            )
            FinanceMetricBox(
                label = "Venta Neta (Post-Premios)",
                value = formatMoney(report.netSalesAfterPrizes),
                subtitle = "Relación premios: ${"%.1f".format(Locale.US, report.prizeToSalesRatioPct)}%",
                accentColor = if (report.netSalesAfterPrizes >= 0.0) RiskGreen else RiskRed,
                icon = Icons.Default.TrendingUp,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/**
 * Per-Shift / Draw Sales & Averages Breakdown.
 */
@Composable
internal fun AdminFinancesShiftBreakdownCard(
    report: AdminFinancesReport
) {
    SystemTitledPanel(
        title = "Promedio de Venta por Turno (${report.shiftRows.size})",
        subtitle = "Rendimiento individual de cada sorteo/turno en el rango consultado",
        icon = Icons.Default.Schedule,
        headerColor = BurnishedGold
    ) {
        if (report.shiftRows.isEmpty()) {
            Text(
                text = "Sin ventas registradas por turno en el intervalo seleccionado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                report.shiftRows.forEach { shift ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (shift.cutoffTime.isNotBlank()) {
                                            "${shift.drawName} (${shift.cutoffTime})"
                                        } else {
                                            shift.drawName
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${shift.shiftOccurrencesCount} ejecución(es) • ${shift.ticketsCount} boletos • ${"%.1f".format(Locale.US, shift.shareOfSalesPct)}% de ventas",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = formatMoney(shift.totalSales),
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Promedio por turno:",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${formatMoney(shift.averageSalesPerOccurrence)} / turno",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = BurnishedGold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Per-Booth Financial Detail: Sales, Averages, Commissions, Discounts, Operational Balance & Net Pay Contribution.
 */
@Composable
internal fun AdminFinancesBoothBreakdownCard(
    report: AdminFinancesReport,
    selectedBoothId: String?,
    onToggleBoothSelection: (String) -> Unit
) {
    SystemTitledPanel(
        title = "Desempeño Financiero por Puesto (${report.boothRows.size})",
        subtitle = "Toque un puesto para enfocar toda la consulta financiera en ese puesto",
        icon = Icons.Default.Storefront,
        headerColor = MaterialTheme.colorScheme.secondary
    ) {
        if (report.boothRows.isEmpty()) {
            Text(
                text = "No hay puestos disponibles en el ámbito del administrador.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                report.boothRows.forEachIndexed { idx, row ->
                    val accent = boothAccentColor(row.boothId, idx)
                    val isSelected = selectedBoothId == row.boothId
                    val operColor = when {
                        row.operationalBalance > 0.005 -> RiskGreen
                        row.operationalBalance < -0.005 -> RiskRed
                        else -> ImperialTeal
                    }
                    Surface(
                        onClick = { onToggleBoothSelection(row.boothId) },
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else accent.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_finances_booth_row_${row.boothId}")
                    ) {
                        Column(
                            modifier = Modifier.padding(11.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${row.boothName}${if (row.boothCode.isNotBlank()) " (${row.boothCode})" else ""}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Vendedor: ${row.sellerName} • ${row.ticketsCount} boletos",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatMoney(row.totalSales),
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${formatMoney(row.dailyAverageSales)}/día",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(7.dp)) {
                                        Text("Com. Venta", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        FinanceAutoFitMoneyText(
                                            text = formatMoney(row.generatedSalesCommission),
                                            color = MaterialTheme.colorScheme.primary,
                                            maxFontSize = 13.sp,
                                            minFontSize = 10.sp
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(7.dp)) {
                                        Text("Com. Oper.", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        FinanceAutoFitMoneyText(
                                            text = formatMoney(row.generatedOperationalCommission),
                                            color = ImperialTeal,
                                            maxFontSize = 13.sp,
                                            minFontSize = 10.sp
                                        )
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(modifier = Modifier.padding(7.dp)) {
                                        Text("Descuentos", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        FinanceAutoFitMoneyText(
                                            text = "-${formatMoney(row.totalDiscountsAmount)}",
                                            color = RiskRed,
                                            maxFontSize = 13.sp,
                                            minFontSize = 10.sp
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Bal. Operativo: ${if (row.operationalBalance > 0.005) "+" else ""}${formatMoney(row.operationalBalance)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = operColor
                                )
                                Text(
                                    text = "Aporte neto: ${formatMoney(row.netAdminPayContribution)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (row.netAdminPayContribution >= 0.0) RiskGreen else RiskRed
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Additional Administrator financial intelligence:
 * - Collection cashflow status in period
 * - Discount breakdown by category (Alquiler, Energía, Recarga, etc.)
 * - Key profitability & efficiency ratios
 */
@Composable
internal fun AdminFinancesCashflowAndDiscountsCard(
    report: AdminFinancesReport
) {
    val scheme = MaterialTheme.colorScheme
    SystemTitledPanel(
        title = "Salud Financiera, Recaudación y Rubros de Gasto",
        subtitle = "Indicadores clave de flujo de efectivo y rentabilidad operativa",
        icon = Icons.Default.Insights,
        headerColor = scheme.primary
    ) {
        // Efficiency Ratios
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FinanceMetricBox(
                label = "Margen Neto Real",
                value = "${"%.2f".format(Locale.US, report.netAdminMarginOnSalesPct)}%",
                subtitle = "Pago neto / Ventas",
                accentColor = if (report.netAdminMarginOnSalesPct >= 0.0) RiskGreen else RiskRed,
                modifier = Modifier.weight(1f)
            )
            FinanceMetricBox(
                label = "Peso Descuentos",
                value = "${"%.2f".format(Locale.US, report.discountToSalesRatioPct)}%",
                subtitle = "Descuentos / Ventas",
                accentColor = if (report.discountToSalesRatioPct > report.adminOperationalPct) RiskRed else ImperialTeal,
                modifier = Modifier.weight(1f)
            )
        }

        // Collection Cashflow Status
        Surface(
            color = scheme.surfaceVariant.copy(alpha = 0.35f),
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, scheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "Flujo de Recaudación (${report.invoicesInPeriodCount} factura(s) en rango)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold
                )
                FinanceLedgerLine(
                    label = "Cobrado y confirmado en Caja Admin",
                    value = formatMoney(report.confirmedCollectedAmount),
                    valueColor = RiskGreen
                )
                FinanceLedgerLine(
                    label = "Entregado a Caja General",
                    value = formatMoney(report.deliveredToTreasuryAmount),
                    valueColor = ImperialTeal
                )
                FinanceLedgerLine(
                    label = "Enviado por vendedor (por confirmar)",
                    value = formatMoney(report.pendingConfirmAmount),
                    valueColor = RiskAmber
                )
                FinanceLedgerLine(
                    label = "Pendiente de pago por vendedores",
                    value = formatMoney(report.pendingSellerPaymentAmount),
                    valueColor = RiskRed
                )
            }
        }

        // Discount Categories Breakdown
        if (report.discountCategoryRows.isNotEmpty()) {
            Surface(
                color = scheme.surfaceVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, scheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Desglose de Descuentos por Rubro",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    report.discountCategoryRows.forEach { cat ->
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
                                    imageVector = invoiceDiscountTypeIcon(cat.discountType),
                                    contentDescription = cat.labelEs,
                                    tint = RiskRed,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${cat.labelEs} (${cat.count}) • ${"%.1f".format(Locale.US, cat.shareOfDiscountsPct)}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "-${formatMoney(cat.totalAmount)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = RiskRed
                            )
                        }
                    }
                }
            }
        }
    }
}
