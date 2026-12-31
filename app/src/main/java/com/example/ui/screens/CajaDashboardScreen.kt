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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.CajaDashboardPeriod
import com.example.data.repository.CajaDashboardSnapshot
import com.example.data.repository.formatNetCurrency
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Modular Material 3 Dashboard for the Caja Department displaying the prominent live Cash on Hand
 * balance and all 10 required financial KPIs grouped into clean operational blocks.
 */
fun LazyListScope.cajaDashboardItems(
    snapshot: CajaDashboardSnapshot,
    selectedPeriod: CajaDashboardPeriod,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onSelectPeriod: (CajaDashboardPeriod) -> Unit,
    onNavigateToSubTab: (Int) -> Unit,
    onOpenRetainedPrizesDetail: () -> Unit,
    onPrintSummary: () -> Unit
) {
    // 1. Period Filter Bar + Print Report Action
    item(key = "caja_dashboard_period_controls") {
        CajaDashboardControlsBar(
            selectedPeriod = selectedPeriod,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone,
            onSelectPeriod = onSelectPeriod,
            onPrintSummary = onPrintSummary
        )
    }

    // 1B. Management Delivery Cutoff Banner (strict post-delivery cycle indicator)
    item(key = "caja_dashboard_management_cutoff_banner") {
        CajaManagementDeliveryCutoffBanner(
            snapshot = snapshot,
            timeZone = timeZone
        )
    }

    // 2. Hero Card — Total de Dinero en Caja (Efectivo, en grande con importancia)
    item(key = "caja_dashboard_hero_cash_card") {
        CajaCashBalanceHeroCard(
            snapshot = snapshot,
            onOpenCajaVault = { onNavigateToSubTab(0) }
        )
    }

    // 3. Section 1: Flujo de Efectivo, Administradores y Gerencia
    item(key = "caja_dashboard_section_inflow_header") {
        CajaDashboardSectionTitle(
            title = "Tesorería, Administradores y Gerencia",
            subtitle = "Recaudaciones confirmadas, desembolsos a administradores y fondeos",
            icon = Icons.Default.AccountBalance
        )
    }

    item(key = "caja_dashboard_row_collected_vs_admins") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CajaDashboardKpiCard(
                title = "Dinero Recaudado",
                amount = snapshot.totalCollectedInflow,
                detail = "${snapshot.collectedOperationsCount} operación(es) recibida(s)",
                icon = Icons.Default.SouthWest,
                accentColor = RiskGreen,
                badgeText = "ENTRADA",
                onClick = { onNavigateToSubTab(11) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("caja_dash_kpi_collected")
            )
            CajaDashboardKpiCard(
                title = "Salida a Administradores",
                amount = snapshot.totalOutflowToAdmins,
                detail = "${snapshot.adminOutflowOperationsCount} entrega(s) / pago(s)",
                icon = Icons.Default.NorthEast,
                accentColor = RiskRed,
                badgeText = "SALIDA",
                onClick = { onNavigateToSubTab(11) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("caja_dash_kpi_admin_outflow")
            )
        }
    }

    item(key = "caja_dashboard_row_management_funding") {
        CajaDashboardWideKpiCard(
            title = "Dinero Asignado por Gerencia",
            amount = snapshot.totalAssignedByManagement,
            detail = "${snapshot.managementFundingCount} asignación(es) de Caja Inicial / Capital validadas",
            pendingNotice = if (snapshot.pendingInitialFundingCount > 0) {
                "${snapshot.pendingInitialFundingCount} pendiente(s) por validar"
            } else null,
            icon = Icons.Default.Payments,
            accentColor = BurnishedGold,
            actionLabel = "Ver Caja Inicial",
            onClick = { onNavigateToSubTab(12) },
            modifier = Modifier.testTag("caja_dash_kpi_management_funding")
        )
    }

    // 3B. Dedicated Panel: Dinero Retenido al Administrador por Premios No Pagados Requeridos al Vendedor
    item(key = "caja_dashboard_section_retained_prizes_header") {
        CajaDashboardSectionTitle(
            title = "Retenciones por Premios No Pagados",
            subtitle = "Sorteos cobrados cuyos premios no se pagaron y se requirieron al vendedor",
            icon = Icons.Default.LockClock
        )
    }

    item(key = "caja_dashboard_retained_admin_prizes_panel_item") {
        CajaRetainedAdminPrizesPanel(
            snapshot = snapshot,
            onOpenDetailDialog = onOpenRetainedPrizesDetail,
            onOpenCajaManagement = { onNavigateToSubTab(0) }
        )
    }

    // 4. Section 2: Egresos Operativos, Compras y Nómina
    item(key = "caja_dashboard_section_expenses_header") {
        CajaDashboardSectionTitle(
            title = "Egresos Operativos, Compras y Nómina",
            subtitle = "Desembolsos directos de operación, suministros y planilla RRHH",
            icon = Icons.Default.ReceiptLong
        )
    }

    item(key = "caja_dashboard_row_operational_vs_purchases") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CajaDashboardKpiCard(
                title = "Total Pagos Operativos",
                amount = snapshot.totalOperationalPayments,
                detail = "${snapshot.operationalPaymentsCount} servicio(s) pagado(s)",
                icon = Icons.Default.Bolt,
                accentColor = InfoBlue,
                badgeText = "SERVICIOS",
                onClick = { onNavigateToSubTab(1) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("caja_dash_kpi_operational_payments")
            )
            CajaDashboardKpiCard(
                title = "Total Compras",
                amount = snapshot.totalPurchases,
                detail = "${snapshot.purchasesCount} compra(s) de insumos/papel",
                icon = Icons.Default.ShoppingBag,
                accentColor = ImperialTeal,
                badgeText = "COMPRAS",
                onClick = { onNavigateToSubTab(1) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("caja_dash_kpi_purchases")
            )
        }
    }

    item(key = "caja_dashboard_row_payroll_disbursement") {
        val payrollBreakdown = buildString {
            append("${snapshot.payrollDisbursementsCount} pago(s)")
            if (snapshot.payrollRunsAmount > 0.005) {
                append(" • Planillas: ${formatNetCurrency("C$", snapshot.payrollRunsAmount)}")
            }
            if (snapshot.payrollLiquidationsAndBenefitsAmount > 0.005) {
                append(" • Liq./Prest.: ${formatNetCurrency("C$", snapshot.payrollLiquidationsAndBenefitsAmount)}")
            }
            if (snapshot.payrollIndividualReceiptsAmount > 0.005) {
                append(" • Recibos: ${formatNetCurrency("C$", snapshot.payrollIndividualReceiptsAmount)}")
            }
        }
        CajaDashboardWideKpiCard(
            title = "Total Desembolso Nómina",
            amount = snapshot.totalPayrollDisbursements,
            detail = payrollBreakdown,
            pendingNotice = null,
            icon = Icons.Default.Badge,
            accentColor = MaterialTheme.colorScheme.secondary,
            actionLabel = "Ver Caja",
            onClick = { onNavigateToSubTab(0) },
            modifier = Modifier.testTag("caja_dash_kpi_payroll")
        )
    }

    // 5. Section 3: Cartera y Caja de Préstamos
    item(key = "caja_dashboard_section_loans_header") {
        CajaDashboardSectionTitle(
            title = "Caja de Préstamos y Recuperación",
            subtitle = "Giros hacia fondo de préstamos, intereses cobrados y capital abonado",
            icon = Icons.Default.Savings
        )
    }

    item(key = "caja_dashboard_row_loan_transfers") {
        CajaDashboardWideKpiCard(
            title = "Total Dinero Girado Caja Préstamos",
            amount = snapshot.totalTransferredToLoanFund,
            detail = "${snapshot.loanTransfersCount} giro(s) desde Caja General hacia Fondo de Préstamos",
            pendingNotice = if (snapshot.pendingHrLoanRequestsCount > 0) {
                "${snapshot.pendingHrLoanRequestsCount} solicitud(es) RRHH pendiente(s)"
            } else null,
            icon = Icons.Default.CurrencyExchange,
            accentColor = RiskAmber,
            actionLabel = "Ir a Giros RRHH",
            onClick = { onNavigateToSubTab(10) },
            modifier = Modifier.testTag("caja_dash_kpi_loan_transfers")
        )
    }

    item(key = "caja_dashboard_row_loan_interest_and_capital") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            CajaDashboardKpiCard(
                title = "Total Intereses Préstamos",
                amount = snapshot.totalLoanInterestCollected,
                detail = "${snapshot.loanInterestPaymentsCount} cobro(s) de interés",
                icon = Icons.Default.TrendingUp,
                accentColor = RiskGreen,
                badgeText = "INTERESES",
                onClick = { onNavigateToSubTab(10) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("caja_dash_kpi_loan_interest")
            )
            CajaDashboardKpiCard(
                title = "Capital Cuotas Abonadas",
                amount = snapshot.totalLoanCapitalInstallmentsPaid,
                detail = "${snapshot.loanCapitalPaymentsCount} abono(s) a capital",
                icon = Icons.Default.TaskAlt,
                accentColor = ImperialTeal,
                badgeText = "CAPITAL",
                onClick = { onNavigateToSubTab(10) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("caja_dash_kpi_loan_capital")
            )
        }
    }

    // 6. Compact Reconciliation Footer for Loan Fund & Benefits Reserve
    item(key = "caja_dashboard_reserves_footer") {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("caja_dash_reserves_footer")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "TOTAL RECUPERADO PRÉSTAMOS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatNetCurrency("C$", snapshot.totalLoanRecovered),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Black
                        ),
                        color = RiskGreen
                    )
                }
                VerticalDivider(
                    modifier = Modifier
                        .height(34.dp)
                        .padding(horizontal = 10.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "SALDO FONDO PRÉSTAMOS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatNetCurrency("C$", snapshot.loanFundCurrentBalance),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Black
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    item(key = "caja_dashboard_bottom_spacer") {
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun CajaDashboardControlsBar(
    selectedPeriod: CajaDashboardPeriod,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onSelectPeriod: (CajaDashboardPeriod) -> Unit,
    onPrintSummary: () -> Unit
) {
    val updatedLabel = rememberFormattedTimestamp(serverNowMillis, timeZone)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Dashboard de Caja",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Corte en tiempo real • $updatedLabel",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onPrintSummary,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("caja_dash_print_summary_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Print,
                    contentDescription = "Imprimir resumen del Dashboard de Caja",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Imprimir", fontWeight = FontWeight.Bold)
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            items(CajaDashboardPeriod.entries, key = { it.name }) { period ->
                FilterChip(
                    selected = selectedPeriod == period,
                    onClick = { onSelectPeriod(period) },
                    label = {
                        Text(
                            text = period.labelEs,
                            fontWeight = if (selectedPeriod == period) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    leadingIcon = if (selectedPeriod == period) {
                        {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else null,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("caja_dash_period_${period.name.lowercase(Locale.ROOT)}")
                )
            }
        }
    }
}

@Composable
private fun CajaCashBalanceHeroCard(
    snapshot: CajaDashboardSnapshot,
    onOpenCajaVault: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.tertiary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val isNegative = snapshot.totalCashInCaja < -0.005

    val heroBrush = Brush.linearGradient(
        colors = if (isNegative) {
            listOf(
                RiskRed,
                RiskRed.copy(alpha = 0.82f)
            )
        } else {
            listOf(
                primaryColor,
                Color(
                    red = (primaryColor.red * 0.72f + secondaryColor.red * 0.28f).coerceIn(0f, 1f),
                    green = (primaryColor.green * 0.72f + secondaryColor.green * 0.28f).coerceIn(0f, 1f),
                    blue = (primaryColor.blue * 0.72f + secondaryColor.blue * 0.28f).coerceIn(0f, 1f),
                    alpha = 1f
                )
            )
        }
    )

    Surface(
        onClick = onOpenCajaVault,
        shape = RoundedCornerShape(22.dp),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_dash_hero_cash_balance")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroBrush)
                .drawBehind {
                    drawCircle(
                        color = onPrimaryColor.copy(alpha = 0.08f),
                        radius = size.minDimension * 0.62f,
                        center = Offset(size.width * 0.92f, size.height * 0.14f)
                    )
                    drawCircle(
                        color = onPrimaryColor.copy(alpha = 0.05f),
                        radius = size.minDimension * 0.45f,
                        center = Offset(size.width * 0.08f, size.height * 0.95f)
                    )
                }
                .padding(horizontal = 18.dp, vertical = 18.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = onPrimaryColor.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, onPrimaryColor.copy(alpha = 0.28f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = "Total de dinero en caja en efectivo",
                                tint = onPrimaryColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "EFECTIVO TOTAL EN CAJA",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp,
                                color = onPrimaryColor
                            )
                        }
                    }

                    Surface(
                        color = onPrimaryColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "CÓRDOBAS (C$)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = onPrimaryColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Giant Authoritative Cash Balance Figure
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = formatNetCurrency("C$", snapshot.totalCashInCaja),
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = 36.sp,
                            lineHeight = 42.sp,
                            letterSpacing = (-0.5).sp
                        ),
                        color = onPrimaryColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("caja_dash_hero_cash_amount_text")
                    )
                    Text(
                        text = boldAmountsAndCounts(
                            text = "Saldo disponible en efectivo • Base Banca: ${formatNetCurrency("C$", snapshot.capitalBancaBaseBalance)} • Recaudación Neta Post-Corte: ${formatNetCurrency("C$", snapshot.afterCutoffNetAdminCashDelta)}",
                            fontWeight = FontWeight.Black,
                            highlightColor = onPrimaryColor
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = onPrimaryColor.copy(alpha = 0.90f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Translucent Period Flow Summary Strip (Entradas vs Salidas)
                Surface(
                    color = onPrimaryColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, onPrimaryColor.copy(alpha = 0.2f)),
                    modifier = Modifier.fillMaxWidth()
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
                                text = "ENTRADAS (${snapshot.period.labelEs.uppercase(Locale.ROOT)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = onPrimaryColor.copy(alpha = 0.8f),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "+${formatNetCurrency("C$", snapshot.totalPeriodInflows)}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Black
                                ),
                                color = onPrimaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(30.dp)
                                .background(onPrimaryColor.copy(alpha = 0.25f))
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "SALIDAS (${snapshot.period.labelEs.uppercase(Locale.ROOT)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = onPrimaryColor.copy(alpha = 0.8f),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "-${formatNetCurrency("C$", snapshot.totalPeriodOutflows)}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Black
                                ),
                                color = onPrimaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CajaDashboardSectionTitle(
    title: String,
    subtitle: String,
    icon: ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CajaDashboardKpiCard(
    title: String,
    amount: Double,
    detail: String,
    icon: ImageVector,
    accentColor: Color,
    badgeText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.30f)),
        modifier = modifier.heightIn(min = 122.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Surface(
                    color = accentColor.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = formatNetCurrency("C$", amount),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 17.sp
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(2.dp))

            Text(
                text = boldAmountsAndCounts(
                    text = detail,
                    fontWeight = FontWeight.ExtraBold,
                    highlightColor = MaterialTheme.colorScheme.onSurface
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CajaDashboardWideKpiCard(
    title: String,
    amount: Double,
    detail: String,
    pendingNotice: String?,
    icon: ImageVector,
    accentColor: Color,
    actionLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.34f)),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = formatNetCurrency("C$", amount),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 21.sp
                    ),
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = boldAmountsAndCounts(
                        text = detail,
                        fontWeight = FontWeight.ExtraBold,
                        highlightColor = MaterialTheme.colorScheme.onSurface
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (!pendingNotice.isNullOrBlank()) {
                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.8f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = boldAmountsAndCounts(
                                text = pendingNotice,
                                fontWeight = FontWeight.Black,
                                highlightColor = DeepInkText
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = DeepInkText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = actionLabel,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun CajaManagementDeliveryCutoffBanner(
    snapshot: CajaDashboardSnapshot,
    timeZone: TimeZone
) {
    val hasCutoff = snapshot.hasDeliveryToManagementCutoff && snapshot.lastDeliveryToManagementAt != null
    val containerColor = if (hasCutoff) {
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (hasCutoff) {
        MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_dash_management_cutoff_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (hasCutoff) Icons.Default.EventRepeat else Icons.Default.Verified,
                    contentDescription = "Estado de corte de entregas a Gerencia",
                    tint = if (hasCutoff) MaterialTheme.colorScheme.secondary else RiskGreen,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (hasCutoff) {
                        "Datos posteriores a la última entrega a Gerencia"
                    } else {
                        "Sin entregas a Gerencia registradas — ciclo abierto"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (hasCutoff) {
                val cutoffTs = rememberFormattedTimestamp(snapshot.lastDeliveryToManagementAt!!, timeZone)
                Text(
                    text = boldAmountsAndCounts(
                        text = "Último corte: $cutoffTs • Entregado: ${formatNetCurrency("C$", snapshot.lastDeliveryToManagementAmount)} (${snapshot.lastDeliveryToManagementByName.ifBlank { "Caja" }})",
                        fontWeight = FontWeight.Black,
                        highlightColor = MaterialTheme.colorScheme.onSurface
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "Los indicadores muestran los movimientos actuales mientras no se registre una entrega de dinero a Gerencia.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (snapshot.pendingDeliveryToManagementCount > 0) {
                Surface(
                    color = RiskAmberContainer.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = boldAmountsAndCounts(
                            text = "${snapshot.pendingDeliveryToManagementCount} entrega(s) a Gerencia por ${formatNetCurrency("C$", snapshot.pendingDeliveryToManagementAmount)} pendiente(s) de aprobación (al aprobarse iniciará nuevo corte).",
                            fontWeight = FontWeight.Black,
                            highlightColor = DeepInkText
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = DeepInkText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

private val PROTECTED_DATE_TIME_FOLIO_REGEX = Regex(
    """\b\d{2}/\d{2}/\d{4}(?:\s+\d{2}:\d{2})?\b|\b\d{2}:\d{2}\b|\b[A-Z]{2,}-\d[\w-]*\b"""
)
private val MONEY_OR_COUNT_REGEX = Regex(
    """[+-]?C\$\s?\d[\d,]*(?:\.\d+)?|\b\d[\d,]*(?:\.\d+)?%?\b"""
)

/**
 * Highlights all money amounts (C$ ...) and standalone numeric quantities/counts in bold
 * while keeping dates, timestamps, and alphanumeric invoice folios unbolded.
 */
internal fun boldAmountsAndCounts(
    text: String,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    highlightColor: Color = Color.Unspecified
): AnnotatedString = buildAnnotatedString {
    val protectedRanges = PROTECTED_DATE_TIME_FOLIO_REGEX.findAll(text).map { it.range }.toList()
    var lastEnd = 0
    for (match in MONEY_OR_COUNT_REGEX.findAll(text)) {
        val isProtected = protectedRanges.any { p ->
            match.range.first >= p.first && match.range.last <= p.last
        }
        if (isProtected) continue
        if (match.range.first > lastEnd) {
            append(text.substring(lastEnd, match.range.first))
        }
        val isMoney = match.value.contains("C$")
        pushStyle(
            SpanStyle(
                fontWeight = fontWeight,
                color = highlightColor,
                fontFamily = if (isMoney) JetBrainsMonoFontFamily else null
            )
        )
        append(match.value)
        pop()
        lastEnd = match.range.last + 1
    }
    if (lastEnd < text.length) {
        append(text.substring(lastEnd))
    }
}

private fun rememberFormattedTimestamp(millis: Long, timeZone: TimeZone): String {
    val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply {
        this.timeZone = timeZone
    }
    return df.format(Date(millis))
}
