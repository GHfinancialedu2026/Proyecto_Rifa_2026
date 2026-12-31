package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.InternalLoanEntity
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.data.repository.HrLoanEngine
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.theme.ActionCreateGreen
import com.example.ui.theme.BurnishedGold
import com.example.ui.theme.BurnishedGoldLight
import com.example.ui.theme.HrCobalt
import com.example.ui.theme.ImperialTeal
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.MidnightNavyDeep
import com.example.ui.theme.RestrictedPurple
import com.example.ui.theme.RiskAmber
import com.example.ui.theme.RiskGreen
import com.example.viewmodel.MainUiState

/**
 * Executive RRHH Dashboard displaying loan portfolio KPIs and loan fund health
 * with distinct representative icons and quick navigation actions.
 */
fun LazyListScope.hrDashboardItems(
    uiState: MainUiState,
    actor: UserEntity,
    onOpenNewLoanDialog: () -> Unit,
    onOpenFundFromCajaDialog: () -> Unit,
    onNavigateToLoansTab: () -> Unit,
    onOpenLoanStatement: (InternalLoanEntity) -> Unit
) {
    val canManageLoans = actor.roleEnum in listOf(
        UserRole.HR, UserRole.MANAGEMENT, UserRole.OWNER, UserRole.ADMINISTRATOR
    )
    val metrics = HrLoanEngine.computeDashboardMetrics(
        loans = uiState.scopedLoans,
        movements = uiState.scopedHrLoanFundMovements,
        currentFundBalance = uiState.systemPrefs.loanFundBalance
    )
    val totalPool = (metrics.loanFundBalance + metrics.totalMoneyInLoans).coerceAtLeast(0.0)
    val utilizationRatio = if (totalPool > 0.01) {
        (metrics.totalMoneyInLoans / totalPool).toFloat().coerceIn(0f, 1f)
    } else 0f
    val utilizationPctLabel = "${"%.1f".format(utilizationRatio * 100f)}%"

    // 1. Executive Hero Card: Total en Fondo para Préstamos + Capital Utilization
    item(key = "hr_dashboard_hero_fund") {
        Surface(
            shape = RoundedCornerShape(18.dp),
            tonalElevation = 4.dp,
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("hr_dashboard_fund_card")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(MidnightNavyDeep, MidnightNavy, HrCobalt)
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = RiskGreen.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.6f))
                            ) {
                                Box(
                                    modifier = Modifier.padding(10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Savings,
                                        contentDescription = "Total en Fondo para Préstamos",
                                        tint = Color(0xFF6EE7B7),
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "DASHBOARD RRHH • PRÉSTAMOS",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BurnishedGoldLight,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Total en Fondo para Préstamos",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.14f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Dashboard,
                                    contentDescription = null,
                                    tint = BurnishedGoldLight,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${metrics.activeLoansCount} activos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Text(
                        text = formatMoney(metrics.loanFundBalance),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = Color(0xFF6EE7B7),
                        modifier = Modifier.testTag("hr_dashboard_fund_balance_value")
                    )

                    // Capital Placement Progress Bar
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Colocación de capital: $utilizationPctLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = "Base total: ${formatMoney(totalPool)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        LinearProgressIndicator(
                            progress = { utilizationRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = BurnishedGoldLight,
                            trackColor = Color.White.copy(alpha = 0.18f),
                            strokeCap = StrokeCap.Round
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Entradas al Fondo",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            Text(
                                text = formatMoney(metrics.totalInflows),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF86EFAC)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Salidas / Desembolsos",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                            Text(
                                text = formatMoney(metrics.totalOutflows),
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = BurnishedGoldLight
                            )
                        }
                    }

                    if (canManageLoans) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onOpenNewLoanDialog,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ActionCreateGreen,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_dashboard_new_loan_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Nuevo Préstamo", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onOpenFundFromCajaDialog,
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("hr_dashboard_fund_caja_btn")
                            ) {
                                Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Fondear de Caja", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }

    // 2. Primary 2x2 Bento KPI Grid (4 Core Loan Portfolio Indicators with Representative Icons)
    item(key = "hr_dashboard_kpi_row_1") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HrDashboardKpiCard(
                title = "Total Dinero en Préstamos",
                value = formatMoney(metrics.totalMoneyInLoans),
                subtitle = "Saldo c/int.: ${formatMoney(metrics.totalOutstandingWithInterest)}",
                secondaryNote = "Desembolsado act.: ${formatMoney(metrics.totalActivePrincipalDisbursed)}",
                icon = Icons.Default.AccountBalanceWallet,
                accentColor = HrCobalt,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hr_dashboard_total_money_loans_card")
            )
            HrDashboardKpiCard(
                title = "Total Intereses a Generar",
                value = formatMoney(metrics.totalInterestToGenerate),
                subtitle = "Proyectado: ${formatMoney(metrics.totalProjectedInterestActive)}",
                secondaryNote = "Recaudado: ${formatMoney(metrics.totalInterestCollected)}",
                icon = Icons.Default.TrendingUp,
                accentColor = BurnishedGold,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hr_dashboard_total_interest_card")
            )
        }
    }

    item(key = "hr_dashboard_kpi_row_2") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HrDashboardKpiCard(
                title = "Total de Clientes",
                value = metrics.totalActiveClients.toString(),
                subtitle = "Activos con préstamo",
                secondaryNote = "Históricos: ${metrics.totalHistoricalClients} • Saldados: ${metrics.settledLoansCount}",
                icon = Icons.Default.Groups,
                accentColor = ImperialTeal,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hr_dashboard_total_clients_card")
            )
            HrDashboardKpiCard(
                title = "Promedio % Préstamos",
                value = "${"%.2f".format(metrics.averageInterestRatePct)}%",
                subtitle = if (metrics.rateSampleCount > 0) {
                    "Rango: ${"%.1f".format(metrics.minInterestRatePct)}% – ${"%.1f".format(metrics.maxInterestRatePct)}%"
                } else {
                    "Sin préstamos activos"
                },
                secondaryNote = "Base: ${metrics.rateSampleCount} préstamo(s)",
                icon = Icons.Default.Percent,
                accentColor = RestrictedPurple,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hr_dashboard_avg_rate_card")
            )
        }
    }

    // 3. Portfolio Distribution & Status Summary Panel
    item(key = "hr_dashboard_distribution") {
        SystemTitledPanel(
            title = "Resumen de Cartera y Modalidades",
            subtitle = "Estado actual y frecuencia de cobro de préstamos internos",
            icon = Icons.Default.PieChart,
            headerColor = ImperialTeal,
            bodySpacing = 10.dp
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HrDashboardMiniStatPill(
                    label = "Activos",
                    count = metrics.activeLoansCount,
                    accent = RiskGreen,
                    modifier = Modifier.weight(1f)
                )
                HrDashboardMiniStatPill(
                    label = "Sin Mov.",
                    count = metrics.withoutMovementsCount,
                    accent = RiskAmber,
                    modifier = Modifier.weight(1f)
                )
                HrDashboardMiniStatPill(
                    label = "Saldados",
                    count = metrics.settledLoansCount,
                    accent = HrCobalt,
                    modifier = Modifier.weight(1f)
                )
                HrDashboardMiniStatPill(
                    label = "Pendientes",
                    count = metrics.pendingLoansCount,
                    accent = RestrictedPurple,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider()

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
                        imageVector = Icons.Default.CalendarMonth,
                        contentDescription = null,
                        tint = ImperialTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Frecuencia: Sem. (${metrics.weeklyCount}) • Quinc. (${metrics.biweeklyCount}) • Mens. (${metrics.monthlyCount})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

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
                        imageVector = Icons.Default.RequestQuote,
                        contentDescription = null,
                        tint = BurnishedGold,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Modalidad: Amortizado (${metrics.amortizedCount}) • Solo Interés (${metrics.interestOnlyCount})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    // 4. Top Active Loans Quick Access Panel
    item(key = "hr_dashboard_top_loans") {
        SystemTitledPanel(
            title = "Préstamos Activos Destacados",
            subtitle = "Toque un préstamo para ver su estado de cuenta y cuotas",
            icon = Icons.Default.ReceiptLong,
            headerColor = HrCobalt,
            bodySpacing = 8.dp
        ) {
            if (metrics.topActiveLoans.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.RequestQuote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "Aún no hay préstamos activos registrados.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (canManageLoans) {
                        Button(
                            onClick = onOpenNewLoanDialog,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ActionCreateGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("hr_dashboard_empty_new_loan_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Crear Primer Préstamo")
                        }
                    }
                }
            } else {
                metrics.topActiveLoans.forEach { loan ->
                    val remainingCap = (loan.principalAmount - loan.totalCapitalPaid).coerceAtLeast(0.0)
                    OutlinedCard(
                        onClick = { onOpenLoanStatement(loan) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hr_dashboard_loan_row_${loan.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = loan.employeeName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${loan.displayFolio} • ${"%.1f".format(loan.interestRatePct)}% • ${loan.frequencyEnum.labelEs}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatMoney(remainingCap),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = HrCobalt
                                )
                                Text(
                                    text = "Saldo: ${formatMoney(loan.remainingBalance)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onNavigateToLoansTab,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hr_dashboard_go_loans_btn")
                    ) {
                        Text("Ir a Gestión de Préstamos")
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HrDashboardKpiCard(
    title: String,
    value: String,
    subtitle: String,
    secondaryNote: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f))
                ) {
                    Box(
                        modifier = Modifier.padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = secondaryNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun HrDashboardMiniStatPill(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
