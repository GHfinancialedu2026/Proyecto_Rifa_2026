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
import androidx.compose.runtime.*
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
import com.example.data.local.ReclaimedPendingPrizeEntity
import com.example.data.repository.PendingPayoutInCollectedDrawTicket
import com.example.ui.components.formatMoney
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*

/**
 * Compact access banner placed inside the Administrator's "Generar Factura de Cobro" modal.
 * Opens the dedicated popup window where the Administrator can view all pending-payout winning
 * tickets of the booth in tabular form and check which ones to load onto the invoice.
 */
@Composable
fun AdminInvoicePendingWinnersAccessCard(
    allPendingTickets: List<PendingPayoutInCollectedDrawTicket>,
    activeReclaimedByFolio: Map<String, ReclaimedPendingPrizeEntity>,
    selectedTickets: List<PendingPayoutInCollectedDrawTicket>,
    selectedTotal: Double,
    onOpenSelector: () -> Unit,
    modifier: Modifier = Modifier
) {
    val availableCount = remember(allPendingTickets, activeReclaimedByFolio) {
        allPendingTickets.count { !activeReclaimedByFolio.containsKey(it.folioUuid) }
    }
    val hasSelected = selectedTickets.isNotEmpty()
    val hasAvailable = availableCount > 0
    val hasAny = allPendingTickets.isNotEmpty()

    val borderColor = when {
        hasSelected -> ImperialTeal
        hasAvailable -> RiskAmber
        hasAny -> InfoBlue.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val containerColor = when {
        hasSelected -> ImperialTeal.copy(alpha = 0.12f)
        hasAvailable -> RiskAmberContainer.copy(alpha = 0.48f)
        hasAny -> InfoBlue.copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)
    }
    val iconTint = when {
        hasSelected -> ImperialTeal
        hasAvailable -> BurnishedGold
        hasAny -> InfoBlue
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onOpenSelector,
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.3.dp, borderColor),
        tonalElevation = 1.dp,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 58.dp)
            .testTag("admin_open_select_pending_winners_btn")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(iconTint.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = "Abrir ventana de boletos ganadores pendientes",
                            tint = iconTint,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Boletos Ganadores Pendientes (${allPendingTickets.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                hasSelected -> "${selectedTickets.size} seleccionado(s) y cargado(s) • +${formatMoney(selectedTotal)}"
                                hasAvailable -> "$availableCount disponible(s) para seleccionar y cargar"
                                hasAny -> "Todos ya requeridos • Toca para consultar"
                                else -> "Sin boletos pendientes en sorteos cobrados"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (hasSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (hasSelected) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = when {
                        hasSelected -> ImperialTeal
                        hasAvailable -> MidnightNavy
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when {
                                hasSelected -> "Editar (${selectedTickets.size})"
                                hasAvailable -> "Seleccionar"
                                else -> "Ver"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (hasSelected || hasAvailable) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Icon(
                            imageVector = Icons.Default.OpenInNew,
                            contentDescription = null,
                            tint = if (hasSelected || hasAvailable) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            if (hasSelected) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Cargados: " + selectedTickets.joinToString(", ") { "${it.shortFolio} (#${it.winningNumber})" },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "+${formatMoney(selectedTotal)}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = ImperialTeal
                        )
                    }
                }
            }
        }
    }
}

/**
 * Dedicated popup window for the Administrator to review all pending-payout winning tickets
 * (from already-collected draws) in a structured tabular list with columns:
 * ID Tickets | Fecha | Turno | Num | Premio | Check
 * and load the checked tickets directly onto the Collection Invoice being generated.
 */
@Composable
fun AdminSelectPendingWinningTicketsDialog(
    booth: BoothEntity,
    pendingTickets: List<PendingPayoutInCollectedDrawTicket>,
    activeReclaimedByFolio: Map<String, ReclaimedPendingPrizeEntity>,
    initialSelectedFolios: Set<String>,
    onConfirmSelection: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val availableTickets = remember(pendingTickets, activeReclaimedByFolio) {
        pendingTickets.filter { !activeReclaimedByFolio.containsKey(it.folioUuid) }
    }
    var draftSelectedFolios by remember(booth.id, initialSelectedFolios) {
        mutableStateOf(
            initialSelectedFolios.filterTo(mutableSetOf()) { folio ->
                availableTickets.any { it.folioUuid == folio }
            }.toSet()
        )
    }

    val draftSelectedTickets = remember(availableTickets, draftSelectedFolios) {
        availableTickets.filter { it.folioUuid in draftSelectedFolios }
    }
    val draftSelectedTotal = remember(draftSelectedTickets) {
        draftSelectedTickets.sumOf { it.prizeAmount }
    }
    val allAvailableSelected = availableTickets.isNotEmpty() && draftSelectedTickets.size == availableTickets.size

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
                .fillMaxWidth(0.96f)
                .widthIn(max = 680.dp)
                .heightIn(max = 640.dp)
                .testTag("admin_select_pending_winners_dialog")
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
                                    text = "Boletos Ganadores Pendientes",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = onHeader,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${booth.name} (${booth.displayBoothCode}) • Marca Check para cargar a factura",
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
                                .testTag("admin_close_select_pending_winners_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar ventana de boletos ganadores",
                                tint = onHeader
                            )
                        }
                    }
                }

                // Live Selection Summary & Quick Toggle Strip
                Surface(
                    color = if (draftSelectedTickets.isNotEmpty()) {
                        ImperialTeal.copy(alpha = 0.14f)
                    } else if (availableTickets.isNotEmpty()) {
                        RiskAmberContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column {
                                Text(
                                    text = "${draftSelectedTickets.size} seleccionado(s) de ${availableTickets.size} disponible(s)",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (availableTickets.size < pendingTickets.size) {
                                    val alreadyCount = pendingTickets.size - availableTickets.size
                                    Text(
                                        text = "$alreadyCount boleto(s) ya requerido(s) previamente",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = InfoBlue,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            if (availableTickets.size > 1) {
                                TextButton(
                                    onClick = {
                                        draftSelectedFolios = if (allAvailableSelected) {
                                            emptySet()
                                        } else {
                                            availableTickets.map { it.folioUuid }.toSet()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier
                                        .heightIn(min = 36.dp)
                                        .testTag("admin_toggle_all_pending_winners_btn")
                                ) {
                                    Text(
                                        text = if (allAvailableSelected) "Ninguno" else "Todos",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                        }
                        Text(
                            text = "+${formatMoney(draftSelectedTotal)}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (draftSelectedTotal > 0.0) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant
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
                            text = "Sin boletos ganadores pendientes",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Este puesto no tiene boletos ganadores pendientes por pagar en sorteos ya cobrados.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    // Tabular Header: ID Tickets | Fecha | Turno | Num | Premio | Check
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ID Tickets",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.18f)
                        )
                        Text(
                            text = "Fecha",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.02f)
                        )
                        Text(
                            text = "Turno",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1.10f)
                        )
                        Text(
                            text = "Num",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.56f)
                        )
                        Text(
                            text = "Premio",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.06f)
                        )
                        Text(
                            text = "Check",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(44.dp)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .testTag("admin_select_pending_winners_list")
                    ) {
                        itemsIndexed(
                            items = pendingTickets,
                            key = { _, ticket -> "admin_sel_pend_${ticket.folioUuid}" }
                        ) { index, prizeTicket ->
                            val alreadyReq = activeReclaimedByFolio[prizeTicket.folioUuid]
                            val isChecked = prizeTicket.folioUuid in draftSelectedFolios
                            val canToggle = alreadyReq == null

                            val rowBg = when {
                                alreadyReq != null -> InfoBlue.copy(alpha = 0.09f)
                                isChecked -> ImperialTeal.copy(alpha = 0.14f)
                                index % 2 == 1 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
                                else -> MaterialTheme.colorScheme.surface
                            }

                            val toggleSelection: () -> Unit = {
                                if (canToggle) {
                                    draftSelectedFolios = if (isChecked) {
                                        draftSelectedFolios - prizeTicket.folioUuid
                                    } else {
                                        draftSelectedFolios + prizeTicket.folioUuid
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(rowBg)
                                    .then(
                                        if (canToggle) Modifier.clickable(onClick = toggleSelection)
                                        else Modifier
                                    )
                                    .defaultMinSize(minHeight = 50.dp)
                                    .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
                                    .testTag("admin_reclaim_prize_row_${prizeTicket.shortFolio}"),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // ID Tickets
                                    Text(
                                        text = prizeTicket.shortFolio,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.5.sp
                                        ),
                                        color = if (alreadyReq != null) InfoBlue else MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.18f)
                                    )
                                    // Fecha
                                    Text(
                                        text = prizeTicket.drawDateDisplay,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 9.5.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.02f)
                                    )
                                    // Turno
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.weight(1.10f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(Color(prizeTicket.drawColorHex))
                                        )
                                        Text(
                                            text = prizeTicket.drawName,
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    // Num
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.weight(0.56f)
                                    ) {
                                        Surface(
                                            color = Color(prizeTicket.drawColorHex),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = prizeTicket.winningNumber,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 10.5.sp
                                                ),
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    // Premio
                                    Text(
                                        text = formatMoney(prizeTicket.prizeAmount),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 10.5.sp
                                        ),
                                        color = when {
                                            alreadyReq != null -> InfoBlue
                                            isChecked -> ImperialTeal
                                            else -> RiskRed
                                        },
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.06f)
                                    )
                                    // Check
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.width(44.dp)
                                    ) {
                                        Checkbox(
                                            checked = alreadyReq != null || isChecked,
                                            enabled = canToggle,
                                            onCheckedChange = { checked ->
                                                if (canToggle) {
                                                    draftSelectedFolios = if (checked) {
                                                        draftSelectedFolios + prizeTicket.folioUuid
                                                    } else {
                                                        draftSelectedFolios - prizeTicket.folioUuid
                                                    }
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = ImperialTeal,
                                                checkmarkColor = Color.White
                                            ),
                                            modifier = Modifier.testTag("admin_reclaim_prize_checkbox_${prizeTicket.shortFolio}")
                                        )
                                    }
                                }

                                if (alreadyReq != null) {
                                    Text(
                                        text = "Ya requerido (${alreadyReq.statusEnum.labelEs} • ${alreadyReq.sourceInvoiceFolio})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = InfoBlue,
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
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_cancel_select_pending_winners_btn")
                        ) {
                            Text("Cancelar", fontWeight = FontWeight.SemiBold)
                        }

                        val hasChangesOrSelection = draftSelectedTickets.isNotEmpty() || initialSelectedFolios.isNotEmpty()
                        Button(
                            onClick = { onConfirmSelection(draftSelectedFolios) },
                            enabled = hasChangesOrSelection,
                            colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_confirm_load_pending_winners_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddTask,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    draftSelectedTickets.isNotEmpty() -> "Cargar (${draftSelectedTickets.size}) a Factura"
                                    initialSelectedFolios.isNotEmpty() -> "Quitar de Factura"
                                    else -> "Cargar a Factura"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
