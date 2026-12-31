package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ExecutiveWinningDrawSummaryEntity
import com.example.data.local.PrizePayoutStatus
import com.example.data.local.WinningNumberSaleEntity
import com.example.data.repository.TicketNumberIdCodec
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Executive Summary Panel for Owner & Management showing saved Internal System winning draw records
 * filtered by Date and Draw:
 * - Quantity of winning tickets by date & draw
 * - Total prize sum
 * - Quantity of Internal booths that sold the winning number
 * - Total quantity of Internal booths
 */
@Composable
fun ExecutiveWinningSummaryOverviewCard(
    summaries: List<ExecutiveWinningDrawSummaryEntity>,
    liveTotalInternalBoothsCount: Int,
    onInspectSummary: (ExecutiveWinningDrawSummaryEntity) -> Unit
) {
    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val totalWinningTickets = remember(summaries) { summaries.sumOf { it.winningTicketCount } }
    val totalPendingTickets = remember(summaries) { summaries.sumOf { it.pendingPayoutTicketCount } }
    val totalPrizeSum = remember(summaries) { summaries.sumOf { it.totalPrizeAmount } }
    val boothsWithWinnerSum = remember(summaries) {
        if (summaries.size == 1) summaries.first().internalBoothsWithWinnerCount
        else summaries.sumOf { it.internalBoothsWithWinnerCount }
    }
    val totalInternalBooths = remember(summaries, liveTotalInternalBoothsCount) {
        summaries.firstOrNull()?.totalInternalBoothsCount ?: liveTotalInternalBoothsCount
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.34f)
        ),
        border = BorderStroke(1.2.dp, BurnishedGold.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("executive_winning_summary_overview_card")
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
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = BurnishedGold
                    ) {
                        Icon(
                            imageVector = Icons.Default.Assessment,
                            contentDescription = null,
                            tint = DeepInkText,
                            modifier = Modifier.padding(6.dp).size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Registro de Ganadores • Sistema Interno",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Control de boletos ganadores, premios y puestos internos",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    color = BurnishedGoldContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "${summaries.size} reg.",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = DeepInkText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // 2x2 Executive KPI Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExecutiveSummaryMetricTile(
                    label = "Boletos Ganadores",
                    value = "$totalWinningTickets",
                    sublabel = "$totalPendingTickets Pend. de Pago",
                    accentColor = ImperialTeal,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("exec_summary_winning_tickets")
                )
                ExecutiveSummaryMetricTile(
                    label = "Suma Premio Total",
                    value = com.example.data.repository.formatNetCordobas(totalPrizeSum),
                    sublabel = "Sistema Interno",
                    accentColor = BurnishedGold,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("exec_summary_total_prize")
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExecutiveSummaryMetricTile(
                    label = if (summaries.size <= 1) "Puestos c/ Ganador" else "Puestos c/ Ganador (Acum.)",
                    value = "$boothsWithWinnerSum",
                    sublabel = "Vendieron el ganador",
                    accentColor = RiskGreen,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("exec_summary_booths_with_winner")
                )
                ExecutiveSummaryMetricTile(
                    label = "Total Puestos Internos",
                    value = "$totalInternalBooths",
                    sublabel = "Red Interna activa",
                    accentColor = InfoBlue,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("exec_summary_total_internal_booths")
                )
            }

            if (summaries.isEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Al asignar o modificar un número ganador en un sorteo finalizado, aquí se registrará automáticamente el resumen interno por fecha y sorteo y cada venta ganadora pasará a Pendiente de Pago.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Text(
                    text = "Detalle por Fecha y Sorteo (toque para ver ventas en Pendiente de Pago):",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    summaries.take(8).forEach { summary ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onInspectSummary(summary) }
                                .testTag("exec_summary_row_${summary.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(summary.drawColorHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "#${summary.winningNumber}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = Color.White
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${summary.drawName} • ${dateFormatter.format(Date(summary.drawDateMillis))}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Boletos: ${summary.winningTicketCount} (${summary.pendingPayoutTicketCount} Pend. Pago) • Puestos: ${summary.internalBoothsWithWinnerCount}/${summary.totalInternalBoothsCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = com.example.data.repository.formatNetCordobas(summary.totalPrizeAmount),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = BurnishedGold
                                    )
                                    Text(
                                        text = "Ver detalle",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.primary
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

@Composable
private fun ExecutiveSummaryMetricTile(
    label: String,
    value: String,
    sublabel: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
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
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact 4-metric strip embedded directly inside each declared [ExecutiveWinnerRecordCard].
 */
@Composable
fun ExecutiveWinnerCardSummaryStrip(
    summary: ExecutiveWinningDrawSummaryEntity,
    onInspectDetails: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("winner_card_summary_strip_${summary.id}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Resumen Interno del Sorteo",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    color = if (summary.pendingPayoutTicketCount > 0) BurnishedGoldContainer else RiskGreenContainer,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (summary.pendingPayoutTicketCount > 0) {
                            "${summary.pendingPayoutTicketCount} Pendiente de Pago"
                        } else if (summary.winningTicketCount > 0) {
                            "Premios Liquidados"
                        } else {
                            "Sin Boletos Ganadores"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (summary.pendingPayoutTicketCount > 0) DeepInkText else RiskGreen,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MiniKpiBadge(
                    label = "Boletos Gan.",
                    value = "${summary.winningTicketCount}",
                    color = ImperialTeal,
                    modifier = Modifier.weight(1f)
                )
                MiniKpiBadge(
                    label = "Premio Total",
                    value = com.example.data.repository.formatNetCordobas(summary.totalPrizeAmount),
                    color = BurnishedGold,
                    modifier = Modifier.weight(1.35f)
                )
                MiniKpiBadge(
                    label = "Puestos Int.",
                    value = "${summary.internalBoothsWithWinnerCount}/${summary.totalInternalBoothsCount}",
                    color = RiskGreen,
                    modifier = Modifier.weight(1f)
                )
            }

            if (summary.winningTicketCount > 0) {
                TextButton(
                    onClick = onInspectDetails,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier
                        .align(Alignment.End)
                        .heightIn(min = 48.dp)
                        .testTag("winner_card_inspect_sales_${summary.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Ver boletos ganadores (${summary.winningTicketCount})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniKpiBadge(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(8.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)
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
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Dialog displaying full Executive Winning Summary metrics and every individual Internal System
 * winning sale record (`WinningNumberSaleEntity`) in "Pendiente de Pago" / "Pagado" status.
 */
@Composable
fun ExecutiveWinningSalesDetailDialog(
    summary: ExecutiveWinningDrawSummaryEntity,
    winningSales: List<WinningNumberSaleEntity>,
    isOwner: Boolean = false,
    onDismiss: () -> Unit
) {
    val dateFormatter = remember { SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${summary.drawName} • Ganador #${summary.winningNumber}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Fecha: ${dateFormatter.format(Date(summary.drawDateMillis))} • Corte ${summary.cutoffTime} • ${summary.payoutMultiplier.toInt()}x",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "• Boletos ganadores: ${summary.winningTicketCount} (${summary.pendingPayoutTicketCount} en Pendiente de Pago)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "• Suma de premio total: ${com.example.data.repository.formatNetCordobas(summary.totalPrizeAmount)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = BurnishedGold
                        )
                        Text(
                            text = "• Puestos internos que vendieron el ganador: ${summary.internalBoothsWithWinnerCount}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• Total puestos internos del sistema: ${summary.totalInternalBoothsCount}",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "• Registrado por: ${summary.updatedByName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (winningSales.isEmpty()) {
                    Text(
                        text = "No se registraron boletos internos con el número ganador #${summary.winningNumber} para este sorteo y fecha.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Ventas del Número Ganador (${winningSales.size}):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                    ) {
                        items(winningSales, key = { it.id }) { sale ->
                            val isPending = sale.payoutStatusEnum == PrizePayoutStatus.PENDING_PAYOUT
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (isPending) BurnishedGold.copy(alpha = 0.55f) else RiskGreen.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Folio ${sale.ticketFolioUuid.replace("-", "").take(8).uppercase()} • ${timeFormatter.format(Date(sale.saleCreatedAt))}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                        Surface(
                                            color = if (isPending) BurnishedGoldContainer else RiskGreenContainer,
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(
                                                text = sale.payoutStatusEnum.labelEs,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (isPending) DeepInkText else RiskGreen,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${sale.boothName} (${sale.boothCode.ifBlank { "Interno" }}) • ${sale.sellerName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Jugada #${sale.winningNumber}: ${com.example.data.repository.formatNetCordobas(sale.betAmount)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                        )
                                        Text(
                                            text = "Premio: ${com.example.data.repository.formatNetCordobas(sale.prizeAmount)}",
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = BurnishedGold
                                        )
                                    }
                                    if (isOwner) {
                                        Surface(
                                            color = BurnishedGoldContainer.copy(alpha = 0.72f),
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, BurnishedGold),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("exec_winning_owner_number_id_${sale.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "ID Único Nº (Solo Dueño):",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = DeepInkText
                                                )
                                                Text(
                                                    text = TicketNumberIdCodec.formatSoldNumberUniqueId(sale.ticketSaleId),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.ExtraBold
                                                    ),
                                                    color = MidnightNavy
                                                )
                                            }
                                        }
                                    } else {
                                        Text(
                                            text = "ID Único del Número: Denegado (exclusivo Dueño)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.testTag("exec_winning_denied_number_id_${sale.id}")
                                        )
                                    }
                                    if (!isPending && (sale.paidByName.isNotBlank() || sale.paidNote.isNotBlank())) {
                                        Text(
                                            text = buildString {
                                                if (sale.paidByName.isNotBlank()) {
                                                    append("Pagado por ")
                                                    append(sale.paidByName)
                                                }
                                                if (sale.paidNote.isNotBlank()) {
                                                    if (isNotEmpty()) append(" • ")
                                                    append("Registro: ")
                                                    append(sale.paidNote)
                                                }
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskGreen,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("exec_winning_sales_dialog_close")
            ) {
                Text("Cerrar")
            }
        }
    )
}
