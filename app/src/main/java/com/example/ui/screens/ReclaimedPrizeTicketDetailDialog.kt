package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.*
import com.example.ui.components.formatMoney
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Full ticket inspection dialog opened from any Reclaimed Prize card, History dialog,
 * or Return Invoice confirmation dialog so the Administrator can verify the exact
 * collection invoice code and EVERY number/detail on the winning ticket before returning it.
 */
@Composable
fun ReclaimedPrizeTicketDetailDialog(
    prize: ReclaimedPendingPrizeEntity,
    ticketLines: List<TicketSaleEntity>,
    draw: DrawEntity?,
    relatedReturnInvoices: List<ReclaimedPrizeReturnInvoiceEntity>,
    customerDisplayName: String,
    sellerRoleLabel: String,
    timeZone: TimeZone,
    canAdminReturnToSeller: Boolean,
    onReturnPrizeClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val dtFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale("es", "NI")).apply {
            this.timeZone = timeZone
        }
    }
    val sortedLines = remember(ticketLines, prize.winningNumber) {
        val targetWin = prize.winningNumber.trim().padStart(2, '0')
        ticketLines.sortedWith(
            compareByDescending<TicketSaleEntity> { it.number.trim().padStart(2, '0') == targetWin }
                .thenBy { it.number.trim().padStart(2, '0') }
        )
    }
    val firstLine = sortedLines.firstOrNull()
    val totalBet = remember(sortedLines) { sortedLines.sumOf { it.amount } }
    val payoutMultiplier = draw?.payoutMultiplier ?: 80.0
    val normalizedWinningNumber = prize.winningNumber.trim().padStart(2, '0')
    val status = prize.statusEnum
    val statusColor = when (status) {
        ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT -> RiskAmber
        ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN -> BurnishedGold
        ReclaimedPrizeCustodyStatus.HELD_BY_CAJA -> ImperialTeal
        ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA -> RiskRed
        ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC -> InfoBlue
        ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM -> InfoBlue
        ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER,
        ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT -> RiskGreen
    }
    val headerBg = MaterialTheme.colorScheme.primary
    val onHeader = panelHeaderContentColor(headerBg)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.background,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .testTag("reclaimed_prize_full_ticket_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(headerBg)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ConfirmationNumber,
                            contentDescription = "Detalle completo del boleto",
                            tint = onHeader,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = "Detalle Completo del Boleto",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = onHeader,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${prize.shortFolio} • Nº Ganador #$normalizedWinningNumber • ${formatMoney(prize.prizeAmount)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = onHeader.copy(alpha = 0.90f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_reclaimed_ticket_detail_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar detalle del boleto",
                            tint = onHeader
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 1. Invoice Code & Custody Verification Card
                    item(key = "invoice_and_custody_card") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = statusColor.copy(alpha = 0.10f),
                            border = BorderStroke(1.5.dp, statusColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reclaimed_ticket_invoice_code_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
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
                                            imageVector = Icons.Default.ReceiptLong,
                                            contentDescription = "Código de factura",
                                            tint = statusColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Código de Factura (Requerimiento)",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.65f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = prize.sourceInvoiceFolio.ifBlank { "Sin código" },
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.testTag("reclaimed_ticket_source_invoice_code")
                                        )
                                        Text(
                                            text = formatMoney(prize.prizeAmount),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = statusColor
                                        )
                                    }
                                }

                                TicketInspectKeyValueRow(
                                    label = "Estado de Custodia:",
                                    value = status.labelEs,
                                    valueColor = statusColor,
                                    bold = true
                                )
                                TicketInspectKeyValueRow(
                                    label = "Requerido por Admin:",
                                    value = "${prize.adminName} • ${dtFmt.format(Date(prize.createdAt))}"
                                )

                                if (relatedReturnInvoices.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    relatedReturnInvoices.sortedByDescending { it.createdAt }.forEach { ret ->
                                        val retColor = when (ret.statusEnum) {
                                            ReclaimedPrizeReturnInvoiceStatus.PENDING_SELLER_CONFIRM -> RiskAmber
                                            ReclaimedPrizeReturnInvoiceStatus.CONFIRMED_BY_SELLER -> RiskGreen
                                            ReclaimedPrizeReturnInvoiceStatus.CANCELLED_BY_ADMIN -> RiskRed
                                        }
                                        TicketInspectKeyValueRow(
                                            label = "Factura Devolución:",
                                            value = "${ret.returnInvoiceFolio} (${ret.statusEnum.shortLabelEs})",
                                            valueColor = retColor,
                                            mono = true,
                                            bold = true
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 2. Full Ticket Metadata Card
                    item(key = "full_ticket_metadata_card") {
                        OutlinedCard(
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Info,
                                        contentDescription = "Datos del boleto",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Información General del Boleto",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                                TicketInspectKeyValueRow("ID del Boleto:", prize.shortFolio, mono = true, bold = true)
                                TicketInspectKeyValueRow(
                                    label = "ID Único Número Ganador:",
                                    value = "Oculto (ver boleto físico)",
                                    valueColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TicketInspectKeyValueRow("Sorteo:", "${prize.drawName} (${prize.drawDateDisplay})", bold = true)
                                TicketInspectKeyValueRow(
                                    "Puesto:",
                                    "${prize.boothName}${if (prize.boothCode.isNotBlank()) " (${prize.boothCode})" else ""}"
                                )
                                TicketInspectKeyValueRow(
                                    "Vendido por:",
                                    "${prize.sellerName}${if (sellerRoleLabel.isNotBlank()) " ($sellerRoleLabel)" else ""}"
                                )

                                val customerLabel = buildString {
                                    append(customerDisplayName.ifBlank { "Venta Anónima" })
                                    val code = firstLine?.customerCode?.trim().orEmpty()
                                    if (code.isNotBlank()) append(" ($code)")
                                }
                                TicketInspectKeyValueRow("Cliente:", customerLabel)

                                if (firstLine != null) {
                                    val saleTime = sortedLines.minOfOrNull { it.createdAt } ?: firstLine.createdAt
                                    TicketInspectKeyValueRow("Fecha / Hora Venta:", dtFmt.format(Date(saleTime)))
                                    TicketInspectKeyValueRow("Método de Pago:", firstLine.paymentEnum.labelEs)
                                    TicketInspectKeyValueRow(
                                        "Total Apostado Boleto:",
                                        formatMoney(totalBet),
                                        mono = true,
                                        bold = true
                                    )
                                    TicketInspectKeyValueRow(
                                        "Números en el Boleto:",
                                        "${sortedLines.size} número${if (sortedLines.size == 1) "" else "s"}"
                                    )
                                    val ticketFlags = buildList {
                                        if (firstLine.isVoided) add("ANULADO")
                                        if (firstLine.isLoyaltyFreeTicket) add("Regalía / Fidelidad")
                                        if (firstLine.physicalPrinted || firstLine.originalPrinted) add("Impreso") else add("No Impreso")
                                        val winningPaid = sortedLines.any {
                                            it.number.trim().padStart(2, '0') == normalizedWinningNumber && it.isPrizePaid
                                        }
                                        add(if (winningPaid) "Premio Pagado al Cliente" else "Premio Pendiente de Pago")
                                    }.joinToString(" • ")
                                    TicketInspectKeyValueRow("Estado del Boleto:", ticketFlags)
                                }
                            }
                        }
                    }

                    // 3. Complete Played Numbers Breakdown
                    item(key = "played_numbers_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Números Jugados en el Boleto (${sortedLines.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Ganador: #$normalizedWinningNumber",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                        }
                    }

                    if (sortedLines.isEmpty()) {
                        item(key = "fallback_single_winning_line") {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = RiskGreenContainer.copy(alpha = 0.55f),
                                border = BorderStroke(1.2.dp, RiskGreen),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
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
                                                imageVector = Icons.Default.EmojiEvents,
                                                contentDescription = "Número ganador",
                                                tint = RiskGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Nº $normalizedWinningNumber • GANADOR",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = RiskGreen
                                            )
                                        }
                                        Text(
                                            text = formatMoney(prize.prizeAmount),
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = RiskGreen
                                        )
                                    }
                                    Text(
                                        text = "El registro detallado de los demás números de este boleto no está disponible en caché local; se muestra el número ganador oficial vinculado a la factura ${prize.sourceInvoiceFolio}.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(sortedLines, key = { it.id }) { line ->
                            val numStr = line.number.trim().padStart(2, '0')
                            val isWinningLine = numStr == normalizedWinningNumber
                            val computedPrize = if (line.prizeAmount > 0.0) line.prizeAmount else line.amount * payoutMultiplier
                            Surface(
                                color = if (isWinningLine) {
                                    RiskGreenContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                shape = RoundedCornerShape(9.dp),
                                border = if (isWinningLine) BorderStroke(1.3.dp, RiskGreen) else BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reclaimed_ticket_line_$numStr")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 11.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                                    ) {
                                        if (isWinningLine) {
                                            Icon(
                                                imageVector = Icons.Default.EmojiEvents,
                                                contentDescription = "Número ganador",
                                                tint = RiskGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.Tag,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                        Column {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "Nº $numStr",
                                                    style = MaterialTheme.typography.titleSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.ExtraBold
                                                    ),
                                                    color = if (isWinningLine) RiskGreen else MaterialTheme.colorScheme.onSurface
                                                )
                                                if (isWinningLine) {
                                                    Surface(
                                                        color = RiskGreen,
                                                        shape = RoundedCornerShape(4.dp)
                                                    ) {
                                                        Text(
                                                            text = "GANADOR",
                                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = MaterialTheme.colorScheme.onPrimary,
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (isWinningLine) {
                                                Text(
                                                    text = if (line.isPrizePaid) "Pagado al cliente" else "Pendiente de pago • x${payoutMultiplier.toInt()}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = if (isWinningLine) {
                                                "${formatMoney(line.amount)} → ${formatMoney(computedPrize)}"
                                            } else {
                                                formatMoney(line.amount)
                                            },
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = if (isWinningLine) FontWeight.ExtraBold else FontWeight.SemiBold
                                            ),
                                            color = if (isWinningLine) RiskGreen else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (isWinningLine) {
                                            Text(
                                                text = "Premio del boleto",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                color = RiskGreen
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Totals footer inside list
                        item(key = "played_numbers_totals") {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    TicketInspectKeyValueRow(
                                        label = "Total Apostado (${sortedLines.size} núm.):",
                                        value = formatMoney(totalBet),
                                        mono = true,
                                        bold = true
                                    )
                                    TicketInspectKeyValueRow(
                                        label = "Premio Requerido a Verificar:",
                                        value = formatMoney(prize.prizeAmount),
                                        valueColor = RiskGreen,
                                        mono = true,
                                        bold = true
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Verification Action Bar
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(if (canAdminReturnToSeller && onReturnPrizeClick != null) 0.9f else 1f)
                            .heightIn(min = 48.dp)
                            .testTag("dismiss_reclaimed_ticket_detail_btn")
                    ) {
                        Text("Cerrar", fontWeight = FontWeight.Bold)
                    }
                    if (canAdminReturnToSeller && onReturnPrizeClick != null) {
                        Button(
                            onClick = onReturnPrizeClick,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .testTag("confirm_return_from_ticket_detail_btn")
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Devolver Premio",
                                fontWeight = FontWeight.ExtraBold,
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
private fun TicketInspectKeyValueRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    mono: Boolean = false,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = if (mono) {
                MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
            } else {
                MaterialTheme.typography.labelSmall
            },
            fontWeight = if (bold || mono) FontWeight.Bold else FontWeight.Medium,
            color = valueColor
        )
    }
}
