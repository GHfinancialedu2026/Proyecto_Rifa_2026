package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.BoothEntity
import com.example.data.local.ReclaimedPrizeCustodyStatus
import com.example.data.repository.WinningTicketGroup
import com.example.ui.components.formatMoney
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*

/**
 * Compact action banner placed inside the Sales Department "Ganadores" screen allowing
 * the Seller/Rotator to open a popup listing ALL pending-payout winning tickets of the booth
 * across every date and draw.
 */
@Composable
fun AllBoothPendingWinnersTriggerCard(
    pendingCount: Int,
    totalPendingPrize: Double,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasPending = pendingCount > 0
    val accentColor = if (hasPending) RiskAmber else RiskGreen
    val containerColor = if (hasPending) RiskAmberContainer.copy(alpha = 0.55f) else RiskGreenContainer.copy(alpha = 0.45f)

    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.3.dp, accentColor),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .testTag("winners_open_all_pending_list_btn")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accentColor.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.FormatListBulleted,
                        contentDescription = "Ver listado de boletos pendientes por pagar",
                        tint = if (hasPending) DeepInkText else RiskGreen,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Listado de Boletos Pendientes por Pagar",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = DeepInkText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (hasPending) {
                            "$pendingCount boleto(s) en todas las fechas y turnos • Tocar para ver"
                        } else {
                            "Sin premios pendientes en el puesto • Tocar para consultar"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = DeepInkText.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    color = accentColor,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = if (hasPending) formatMoney(totalPendingPrize) else "0",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Default.OpenInNew,
                    contentDescription = "Abrir lista emergente",
                    tint = DeepInkText,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Popup modal displaying ALL pending-payout winning tickets of the booth across every date & draw
 * in a clean tabular layout with columns: ID Tickets, Fecha, Turno, Num, Premio.
 * Tapping any row opens the ticket detail / payout dialog directly.
 */
@Composable
fun AllBoothPendingWinningTicketsDialog(
    booth: BoothEntity,
    pendingTickets: List<WinningTicketGroup>,
    totalPendingPrize: Double,
    onSelectTicket: (WinningTicketGroup) -> Unit,
    onDismiss: () -> Unit
) {
    val headerColor = MaterialTheme.colorScheme.primary
    val onHeader = panelHeaderContentColor(headerColor)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.8.dp, headerColor),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 640.dp)
                .heightIn(max = 620.dp)
                .testTag("all_booth_pending_winners_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header Bar
                Surface(
                    color = headerColor,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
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
                                imageVector = Icons.Default.EmojiEvents,
                                contentDescription = null,
                                tint = onHeader,
                                modifier = Modifier.size(22.dp)
                            )
                            Column {
                                Text(
                                    text = "Boletos Pendientes por Pagar",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = onHeader,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${booth.name} (${booth.displayBoothCode}) • Todas las fechas y turnos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = onHeader.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("close_all_pending_winners_dialog_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar listado",
                                tint = onHeader
                            )
                        }
                    }
                }

                // Summary Strip
                Surface(
                    color = if (pendingTickets.isNotEmpty()) RiskAmberContainer.copy(alpha = 0.65f) else RiskGreenContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (pendingTickets.size == 1) {
                                "1 boleto pendiente por pagar"
                            } else {
                                "${pendingTickets.size} boletos pendientes por pagar"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = DeepInkText
                        )
                        Text(
                            text = "Total: ${formatMoney(totalPendingPrize)}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (pendingTickets.isNotEmpty()) RiskRed else RiskGreen
                        )
                    }
                }

                if (pendingTickets.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircleOutline,
                            contentDescription = null,
                            tint = RiskGreen,
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "Sin boletos pendientes por pagar",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Todos los boletos ganadores de este puesto han sido pagados o no hay premios pendientes registrados.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    // Table Column Headers: ID Tickets | Fecha | Turno | Num | Premio
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ID Tickets",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = "Fecha",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.05f)
                        )
                        Text(
                            text = "Turno",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.20f)
                        )
                        Text(
                            text = "Num",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.60f)
                        )
                        Text(
                            text = "Premio",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.15f)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .testTag("all_pending_winners_table_list")
                    ) {
                        itemsIndexed(
                            items = pendingTickets,
                            key = { _, ticket -> "all_pend_${ticket.folioUuid}" }
                        ) { index, ticket ->
                            val rowBg = if (index % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .clickable { onSelectTicket(ticket) }
                                    .defaultMinSize(minHeight = 48.dp)
                                    .padding(horizontal = 10.dp, vertical = 9.dp)
                                    .testTag("all_pending_winner_row_${ticket.shortTicketId}"),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // ID Tickets
                                    Text(
                                        text = ticket.shortTicketId,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 11.sp
                                        ),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.25f)
                                    )
                                    // Fecha
                                    Text(
                                        text = ticket.drawDateDisplay,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.05f)
                                    )
                                    // Turno
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.weight(1.20f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(Color(ticket.drawColorHex))
                                        )
                                        Text(
                                            text = ticket.drawName,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    // Num
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.weight(0.60f)
                                    ) {
                                        Surface(
                                            color = Color(ticket.drawColorHex),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = ticket.winningNumber,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 11.sp
                                                ),
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    // Premio
                                    Text(
                                        text = formatMoney(ticket.prizeAmount),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 11.sp
                                        ),
                                        color = RiskAmber,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.15f)
                                    )
                                }

                                if (ticket.isPrizeReclaimedByAdmin) {
                                    val custodyEnum = ReclaimedPrizeCustodyStatus.entries.firstOrNull {
                                        it.name == ticket.prizeReclaimedStatus
                                    }
                                    val statusLabel = custodyEnum?.labelEs ?: "Retenido por el Administrador"
                                    Text(
                                        text = "$statusLabel (${ticket.prizeReclaimedByAdminName.ifBlank { "Admin" }}) • Vendedor sin este efectivo",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = RiskRed,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }
                    }
                }

                // Footer Bar
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (pendingTickets.isNotEmpty()) "Toca un boleto para ver detalle o pagar" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = headerColor, contentColor = onHeader),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("close_all_pending_winners_dialog_btn")
                        ) {
                            Text("Cerrar", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
