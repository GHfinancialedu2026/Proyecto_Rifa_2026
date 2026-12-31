package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.InternalLoanEntity
import com.example.data.repository.DailyLoanCollectionRow
import com.example.data.repository.DailyLoanCollectionSummary
import com.example.ui.components.createActionButtonColors
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.util.Locale

enum class HrCobranzaStatusFilter(val labelEs: String) {
    ALL("Todas"),
    PENDING("Pendientes"),
    PAID("Pagadas")
}

/**
 * RRHH -> Préstamos -> Cobranza submenu:
 * Displays all loan installments scheduled for the current calendar day, their Paid (Green) vs
 * Pending (Red) status, daily installment & monetary totals, and assigned Administrator info
 * for Sellers/Rotators (or user type only for other roles).
 */
fun LazyListScope.hrLoanCobranzaItems(
    summary: DailyLoanCollectionSummary,
    canManageLoans: Boolean,
    statusFilter: HrCobranzaStatusFilter,
    onSelectStatusFilter: (HrCobranzaStatusFilter) -> Unit,
    onOpenRecordPaymentDialog: (InternalLoanEntity) -> Unit,
    onOpenLoanStatementDialog: (InternalLoanEntity) -> Unit
) {
    // 1. Daily Cobranza Summary Header & KPI Cards
    item(key = "hr_cobranza_summary_card") {
        HrCobranzaDailySummarySection(summary = summary)
    }

    // 2. Status Filter Row
    item(key = "hr_cobranza_filters") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HrCobranzaStatusFilter.entries.forEach { filter ->
                val count = when (filter) {
                    HrCobranzaStatusFilter.ALL -> summary.totalInstallmentsCount
                    HrCobranzaStatusFilter.PENDING -> summary.pendingInstallmentsCount
                    HrCobranzaStatusFilter.PAID -> summary.paidInstallmentsCount
                }
                val tintColor = when (filter) {
                    HrCobranzaStatusFilter.ALL -> MaterialTheme.colorScheme.primary
                    HrCobranzaStatusFilter.PENDING -> RiskRed
                    HrCobranzaStatusFilter.PAID -> ActionCreateGreen
                }
                FilterChip(
                    selected = statusFilter == filter,
                    onClick = { onSelectStatusFilter(filter) },
                    label = {
                        Text(
                            text = "${filter.labelEs} ($count)",
                            fontWeight = FontWeight.Bold,
                            color = if (statusFilter == filter) tintColor else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("hr_cobranza_filter_${filter.name.lowercase(Locale.ROOT)}")
                )
            }
        }
    }

    val filteredRows = when (statusFilter) {
        HrCobranzaStatusFilter.ALL -> summary.rows
        HrCobranzaStatusFilter.PENDING -> summary.rows.filter { !it.isPaid }
        HrCobranzaStatusFilter.PAID -> summary.rows.filter { it.isPaid }
    }

    if (filteredRows.isEmpty()) {
        item(key = "hr_cobranza_empty") {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hr_cobranza_empty_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EventAvailable,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = if (summary.totalInstallmentsCount == 0) {
                            "No hay cuotas programadas para hoy (${summary.dateDisplayLabel})."
                        } else {
                            "No hay cuotas en el filtro \"${statusFilter.labelEs}\" para hoy."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(
            items = filteredRows,
            key = { "cobranza_${it.loan.id}_${it.installmentNumber}" }
        ) { row ->
            HrCobranzaInstallmentCard(
                row = row,
                canManageLoans = canManageLoans,
                onRecordPayment = { onOpenRecordPaymentDialog(row.loan) },
                onOpenStatement = { onOpenLoanStatementDialog(row.loan) }
            )
        }
    }
}

@Composable
private fun HrCobranzaDailySummarySection(
    summary: DailyLoanCollectionSummary
) {
    val scheme = MaterialTheme.colorScheme
    val progress = if (summary.totalAmountDue > 0.01) {
        (summary.paidAmount / summary.totalAmountDue).toFloat().coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hr_cobranza_summary_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Daily Header Banner
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MidnightNavy,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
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
                            imageVector = Icons.Default.Today,
                            contentDescription = "Cobranza del día",
                            tint = BurnishedGoldLight,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "COBRANZA DEL DÍA",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = BurnishedGoldLight
                            )
                            Text(
                                text = "Fecha: ${summary.dateDisplayLabel}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = when {
                            summary.pendingInstallmentsCount > 0 -> RiskRed
                            summary.totalInstallmentsCount > 0 -> ActionCreateGreen
                            else -> Color.White.copy(alpha = 0.16f)
                        }
                    ) {
                        Text(
                            text = "${summary.totalInstallmentsCount} cuota(s) hoy",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                if (summary.totalInstallmentsCount > 0) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Avance de cobro: ${"%.0f".format(progress * 100f)}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = "Total del día: ${formatMoney(summary.totalAmountDue)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = Color(0xFF4ADE80),
                            trackColor = RiskRed.copy(alpha = 0.45f),
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }
        }

        // Row 1: Counts — Total Cuotas, Cuotas Pagadas (Green), Cuotas Pendientes (Red)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CobranzaKpiTile(
                title = "Total Cuotas",
                value = "${summary.totalInstallmentsCount}",
                icon = Icons.Default.FormatListNumbered,
                accentColor = scheme.primary,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hr_cobranza_kpi_total_count")
            )
            CobranzaKpiTile(
                title = "Pagadas",
                value = "${summary.paidInstallmentsCount}",
                icon = Icons.Default.CheckCircle,
                accentColor = ActionCreateGreen,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hr_cobranza_kpi_paid_count")
            )
            CobranzaKpiTile(
                title = "Pendientes",
                value = "${summary.pendingInstallmentsCount}",
                icon = Icons.Default.ErrorOutline,
                accentColor = RiskRed,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hr_cobranza_kpi_pending_count")
            )
        }

        // Row 2: Money — Dinero Pagado Hoy (Green) vs Dinero Pendiente por Pagar (Red)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CobranzaMoneyTile(
                title = "Pagado Hoy",
                amount = formatMoney(summary.paidAmount),
                subtitle = "${summary.paidInstallmentsCount} cuota(s) cancelada(s)",
                icon = Icons.Default.Paid,
                accentColor = ActionCreateGreen,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hr_cobranza_kpi_paid_amount")
            )
            CobranzaMoneyTile(
                title = "Pendiente por Pagar",
                amount = formatMoney(summary.pendingAmount),
                subtitle = "${summary.pendingInstallmentsCount} cuota(s) pendiente(s)",
                icon = Icons.Default.PendingActions,
                accentColor = RiskRed,
                modifier = Modifier
                    .weight(1f)
                    .testTag("hr_cobranza_kpi_pending_amount")
            )
        }
    }
}

@Composable
private fun CobranzaKpiTile(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = accentColor.copy(alpha = 0.09f),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor
            )
        }
    }
}

@Composable
private fun CobranzaMoneyTile(
    title: String,
    amount: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.55f)),
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentColor.copy(alpha = 0.14f),
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = title,
                            tint = accentColor,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = amount,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
private fun HrCobranzaInstallmentCard(
    row: DailyLoanCollectionRow,
    canManageLoans: Boolean,
    onRecordPayment: () -> Unit,
    onOpenStatement: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    // Strict semantic colors requested by user: Red for pending, Green for paid
    val statusColor = if (row.isPaid) ActionCreateGreen else RiskRed

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = scheme.surface,
        border = BorderStroke(1.5.dp, statusColor.copy(alpha = 0.55f)),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("hr_cobranza_row_${row.loan.id}_${row.installmentNumber}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Left vertical status bar (Green = Paid, Red = Pending)
            Box(
                modifier = Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(statusColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = row.employeeName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Folio: ${row.loan.folioNumber} • Cuota #${row.installmentNumber} de ${row.totalInstallments}",
                            style = MaterialTheme.typography.labelSmall,
                            color = scheme.onSurfaceVariant
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = formatMoney(row.amount),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            color = statusColor
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = row.statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Assigned Administrator (for Seller/Rotator) OR Role Type only (for other roles)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = scheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (row.isSellerOrRotator) Icons.Default.SupervisorAccount else Icons.Default.Badge,
                            contentDescription = null,
                            tint = scheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        if (row.isSellerOrRotator) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = scheme.primaryContainer
                                ) {
                                    Text(
                                        text = row.roleLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = scheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "Admin: ${row.assignedAdminName ?: "Sin asignar"}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                text = "Tipo de usuario: ${row.roleLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = scheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Capital / Interest + Due/Paid date info
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Capital: ${formatMoney(row.capitalAmount)} • Interés: ${formatMoney(row.interestAmount)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (row.isPaid && !row.paidDateLabel.isNullOrBlank()) {
                            "Pagada: ${row.paidDateLabel}"
                        } else {
                            "Vence: ${row.dueDateLabel}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    )
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenStatement,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("hr_cobranza_statement_btn_${row.loan.id}_${row.installmentNumber}")
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Estado Cuenta", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    if (!row.isPaid && canManageLoans) {
                        Button(
                            onClick = onRecordPayment,
                            colors = createActionButtonColors(),
                            modifier = Modifier
                                .weight(1.1f)
                                .heightIn(min = 48.dp)
                                .testTag("hr_cobranza_pay_btn_${row.loan.id}_${row.installmentNumber}")
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Registrar Pago", fontWeight = FontWeight.ExtraBold, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}
