package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatMoney
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Dedicated management section for "Premios Pendientes por Pagar Requeridos":
 * Tracks unpaid winning-ticket cash required from Sellers by Administrators,
 * its custody transfer to Caja, Caja's reversal requests to Management/Owner,
 * Management/Owner exclusive cash-outflow authorization, and Administrator return to Seller.
 */
fun LazyListScope.reclaimedPendingPrizesManagementItems(
    reclaimedPrizes: List<ReclaimedPendingPrizeEntity>,
    actor: UserEntity,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
    onRequestReversalClick: (ReclaimedPendingPrizeEntity) -> Unit,
    onExecDecideReversalClick: (ReclaimedPendingPrizeEntity, Boolean) -> Unit,
    onAdminReturnToSellerClick: (ReclaimedPendingPrizeEntity) -> Unit,
    timeZone: TimeZone,
    keyPrefix: String = "reclaimed_prizes",
    onInspectTicketClick: ((ReclaimedPendingPrizeEntity) -> Unit)? = null
) {
    val inAdminCaja = reclaimedPrizes.filter {
        it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN ||
            it.statusEnum == ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT ||
            it.statusEnum == ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM
    }
    val inDeptCaja = reclaimedPrizes.filter {
        it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA
    }
    val pendingExecAuth = reclaimedPrizes.filter {
        it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA
    }
    val authorizedForAdmin = reclaimedPrizes.filter {
        it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC
    }
    val closedItems = reclaimedPrizes.filter {
        it.statusEnum == ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER ||
            it.statusEnum == ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT
    }

    item(key = "${keyPrefix}_header") {
        SectionHeader(
            title = "Apartado: Premios Pendientes por Pagar Requeridos (${reclaimedPrizes.size})",
            subtitle = "Custodia de premios no pagados requeridos al vendedor, solicitudes de reversión de Caja y autorización exclusiva de Gerencia/Dueño"
        )
    }

    // Summary Metrics Card
    item(key = "${keyPrefix}_summary") {
        val summaryHeaderColor = MaterialTheme.colorScheme.primary
        val summaryOnHeader = panelHeaderContentColor(summaryHeaderColor)
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.8.dp, summaryHeaderColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("${keyPrefix}_summary_card")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(summaryHeaderColor)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = summaryOnHeader,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = "Resumen de Custodia de Premios Requeridos",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = summaryOnHeader
                        )
                    }
                }
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReclaimedMetricTile(
                        label = "En Caja Admin",
                        count = inAdminCaja.size,
                        amount = inAdminCaja.sumOf { it.prizeAmount },
                        accent = RiskAmber,
                        modifier = Modifier.weight(1f)
                    )
                    ReclaimedMetricTile(
                        label = "En Depto. Caja",
                        count = inDeptCaja.size,
                        amount = inDeptCaja.sumOf { it.prizeAmount },
                        accent = ImperialTeal,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReclaimedMetricTile(
                        label = "Por Autorizar (Ger/Dueño)",
                        count = pendingExecAuth.size,
                        amount = pendingExecAuth.sumOf { it.prizeAmount },
                        accent = RiskRed,
                        modifier = Modifier.weight(1f)
                    )
                    ReclaimedMetricTile(
                        label = "Autoriz. → Admin",
                        count = authorizedForAdmin.size,
                        amount = authorizedForAdmin.sumOf { it.prizeAmount },
                        accent = RiskGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pendingExecAuth.isNotEmpty() && actor.roleEnum.isExecutive) {
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.2.dp, RiskRed),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Gavel,
                                contentDescription = "Autorización pendiente",
                                tint = RiskRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Tienes ${pendingExecAuth.size} solicitud(es) de Caja esperando autorización de salida de dinero hacia Administrador/Vendedor.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText
                            )
                        }
                    }
                }
            }
            }
        }
    }

    // Filter Chips
    item(key = "${keyPrefix}_filters") {
        val filters = listOf(
            "ALL" to "Todos (${reclaimedPrizes.size})",
            "CAJA" to "En Caja (${inDeptCaja.size})",
            "REQUESTED" to "Solicitudes (${pendingExecAuth.size})",
            "AUTHORIZED" to "Autorizados (${authorizedForAdmin.size})",
            "ADMIN" to "En Admin (${inAdminCaja.size})",
            "CLOSED" to "Cerrados (${closedItems.size})"
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filters, key = { "${keyPrefix}_f_${it.first}" }) { (code, label) ->
                FilterChip(
                    selected = selectedFilter == code,
                    onClick = { onSelectFilter(code) },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.testTag("${keyPrefix}_filter_$code")
                )
            }
        }
    }

    val filteredList = when (selectedFilter) {
        "CAJA" -> inDeptCaja
        "REQUESTED" -> pendingExecAuth
        "AUTHORIZED" -> authorizedForAdmin
        "ADMIN" -> inAdminCaja
        "CLOSED" -> closedItems
        else -> reclaimedPrizes
    }.sortedWith(
        compareBy<ReclaimedPendingPrizeEntity> {
            when (it.statusEnum) {
                ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA -> 0
                ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM -> 1
                ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC -> 2
                ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN -> 3
                ReclaimedPrizeCustodyStatus.HELD_BY_CAJA -> 4
                ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT -> 5
                ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER -> 6
                ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT -> 7
            }
        }.thenByDescending { it.updatedAt }
    )

    if (filteredList.isEmpty()) {
        item(key = "${keyPrefix}_empty") {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "No hay premios pendientes por pagar requeridos en este filtro.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(filteredList, key = { "${keyPrefix}_item_${it.id}" }) { item ->
            ReclaimedPendingPrizeManagementCard(
                item = item,
                actor = actor,
                timeZone = timeZone,
                onRequestReversal = { onRequestReversalClick(item) },
                onExecApprove = { onExecDecideReversalClick(item, true) },
                onExecReject = { onExecDecideReversalClick(item, false) },
                onAdminReturnToSeller = { onAdminReturnToSellerClick(item) },
                onInspectTicket = onInspectTicketClick?.let { handler -> { handler(item) } }
            )
        }
    }
}

@Composable
private fun ReclaimedMetricTile(
    label: String,
    count: Int,
    amount: Double,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.10f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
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
                text = formatMoney(amount),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$count boleto(s)",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReclaimedPendingPrizeManagementCard(
    item: ReclaimedPendingPrizeEntity,
    actor: UserEntity,
    timeZone: TimeZone,
    onRequestReversal: () -> Unit,
    onExecApprove: () -> Unit,
    onExecReject: () -> Unit,
    onAdminReturnToSeller: () -> Unit,
    onInspectTicket: (() -> Unit)? = null
) {
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val status = item.statusEnum
    val accentColor = when (status) {
        ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT -> RiskAmber
        ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN -> BurnishedGold
        ReclaimedPrizeCustodyStatus.HELD_BY_CAJA -> ImperialTeal
        ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA -> RiskRed
        ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC -> InfoBlue
        ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM -> InfoBlue
        ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER -> RiskGreen
        ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT -> RiskGreen
    }

    val canCajaRequestReversal = actor.roleEnum == UserRole.CASHIER &&
        status == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA

    val canExecAuthorize = (actor.roleEnum == UserRole.MANAGEMENT || actor.roleEnum == UserRole.OWNER) &&
        status == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA

    val canAdminReturnToSeller = (
        (actor.roleEnum == UserRole.ADMINISTRATOR && item.adminId == actor.id) ||
            actor.roleEnum.isExecutive
        ) && (
        status == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC ||
            status == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN
        )

    val onHeader = panelHeaderContentColor(accentColor)
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (status == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA) 2.dp else 1.7.dp,
            color = accentColor
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reclaimed_prize_card_${item.shortFolio}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Colored top header separating header from body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accentColor)
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = onHeader.copy(alpha = 0.22f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "Nº ${item.winningNumber}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = onHeader,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${item.shortFolio} • ${item.drawName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = onHeader,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Fecha Sorteo: ${item.drawDateDisplay} • Factura: ${item.sourceInvoiceFolio}",
                            style = MaterialTheme.typography.labelSmall,
                            color = onHeader.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = formatMoney(item.prizeAmount),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = onHeader
                )
            }

            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {

            // Custody Status Chip
            Surface(
                color = accentColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = when (status) {
                            ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA -> Icons.Default.PendingActions
                            ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER,
                            ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT -> Icons.Default.Verified
                            else -> Icons.Default.AccountBalanceWallet
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = buildString {
                            append(status.labelEs)
                            if (status.sellerLacksCash) {
                                append(" • Vendedor sin este efectivo")
                            }
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 2
                    )
                }
            }

            // Highlighted Invoice Code & Ticket Folio strip
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.62f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reclaimed_prize_invoice_code_row_${item.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 9.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = "Código de factura",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Código Factura:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = item.sourceInvoiceFolio.ifBlank { "Sin código" },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Bol. ${item.shortFolio}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Booth / Seller / Admin metadata
            Text(
                text = "Puesto: ${item.boothName} (${item.boothCode}) • Vendedor: ${item.sellerName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Requerido por Admin: ${item.adminName} • ${fmt.format(Date(item.createdAt))}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Reversal / Audit notes
            if (item.reversalRequestReason.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Solicitud de Caja (${item.requestedByCajaUserName}): ${item.reversalRequestReason}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        item.reversalRequestedAt?.let {
                            Text(
                                text = "Enviada: ${fmt.format(Date(it))}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (item.authorizedByExecUserName.isNotBlank()) {
                Text(
                    text = "Resolución (${item.authorizedByExecRole} ${item.authorizedByExecUserName}): ${item.reversalDecisionNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = InfoBlue,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (status == ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER && item.returnedToSellerAt != null) {
                Text(
                    text = "Devuelto al vendedor por ${item.returnedToSellerByAdminName} el ${fmt.format(Date(item.returnedToSellerAt))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = RiskGreen,
                    fontWeight = FontWeight.Bold
                )
            }

            if (status == ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT && item.discountedInInvoiceFolio.isNotBlank()) {
                Text(
                    text = "Descontado por vendedor en Factura ${item.discountedInInvoiceFolio}${item.discountedAt?.let { " (${fmt.format(Date(it))})" }.orEmpty()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = RiskGreen,
                    fontWeight = FontWeight.Bold
                )
            }

            // Action Controls by Role
            if (canCajaRequestReversal) {
                Button(
                    onClick = onRequestReversal,
                    colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("caja_request_reversal_btn_${item.id}")
                ) {
                    Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Solicitar Reversión a Gerencia/Dueño", fontWeight = FontWeight.Bold)
                }
            } else if (actor.roleEnum == UserRole.CASHIER && status == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA) {
                Text(
                    text = "Esperando autorización exclusiva de Gerencia o Dueño para liberar salida de Caja.",
                    style = MaterialTheme.typography.labelSmall,
                    color = RiskRed,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (canExecAuthorize) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExecReject,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                        border = BorderStroke(1.dp, RiskRed),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("exec_reject_reversal_btn_${item.id}")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Rechazar", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onExecApprove,
                        colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("exec_approve_reversal_btn_${item.id}")
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Autorizar Salida", fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (status == ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM) {
                Surface(
                    color = InfoBlue.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, InfoBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MarkEmailRead,
                            contentDescription = "Factura de devolución pendiente de confirmación",
                            tint = InfoBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Factura independiente de devolución emitida • Esperando confirmación de recepción del vendedor.",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else if (actor.roleEnum == UserRole.ADMINISTRATOR && status == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Entregado a Caja",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Ya entregado al Depto. de Caja • Para devolverlo, Caja debe solicitar reversión y Gerencia/Dueño autorizar.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (onInspectTicket != null) {
                OutlinedButton(
                    onClick = onInspectTicket,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("view_reclaimed_prize_ticket_btn_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.ConfirmationNumber,
                        contentDescription = "Ver detalle completo del boleto",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Ver Boleto Completo (Verificar Premio)", fontWeight = FontWeight.Bold)
                }
            }

            if (canAdminReturnToSeller) {
                Button(
                    onClick = onAdminReturnToSeller,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("admin_return_prize_to_seller_btn_${item.id}")
                ) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (status == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC) {
                            "Generar Factura de Devolución (Autorizado)"
                        } else {
                            "Devolver Premio (Generar Factura)"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            }
        }
    }
}

/**
 * Dialog for Caja (Cashier) to submit a formal reversal request to Management / Owner.
 */
@Composable
fun CajaRequestPrizeReversalDialog(
    item: ReclaimedPendingPrizeEntity,
    onConfirmSendRequest: (reason: String) -> Unit,
    onDismiss: () -> Unit
) {
    var reason by remember(item.id) { mutableStateOf("Cliente se presentó a cobrar premio; retornar a Admin y Vendedor") }
    val isValid = reason.trim().length >= 3

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Send, contentDescription = null, tint = ImperialTeal)
                Text("Solicitar Reversión a Gerencia/Dueño", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Para autorizar la salida de dinero del Departamento de Caja hacia el Administrador (${item.adminName}) y luego al Vendedor (${item.sellerName}), Gerencia o Dueño debe aprobar esta solicitud.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${item.shortFolio} • Nº Ganador #${item.winningNumber}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        Text("${item.drawName} (${item.drawDateDisplay}) • ${item.boothName}", style = MaterialTheme.typography.labelSmall)
                        Text("Monto a Revertir: ${formatMoney(item.prizeAmount)}", fontWeight = FontWeight.ExtraBold, color = ImperialTeal, style = MaterialTheme.typography.titleSmall)
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Motivo de la Solicitud de Reversión") },
                    isError = !isValid,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_reversal_reason_input")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = isValid,
                onClick = { onConfirmSendRequest(reason.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                modifier = Modifier.testTag("confirm_caja_request_reversal_btn")
            ) {
                Text("Enviar Solicitud")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

/**
 * Dialog exclusively for Management / Owner to authorize or reject a Caja reversal outflow request.
 */
@Composable
fun ExecDecidePrizeReversalDialog(
    item: ReclaimedPendingPrizeEntity,
    approve: Boolean,
    onConfirmDecision: (note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var note by remember(item.id, approve) {
        mutableStateOf(
            if (approve) "Autorizada salida de Caja hacia Administrador para devolución al vendedor."
            else "Solicitud rechazada; mantener fondos en Caja."
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = if (approve) Icons.Default.Verified else Icons.Default.GppBad,
                    contentDescription = null,
                    tint = if (approve) RiskGreen else RiskRed
                )
                Text(
                    text = if (approve) "Autorizar Salida de Caja" else "Rechazar Solicitud de Reversión",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = if (approve) RiskGreenContainer.copy(alpha = 0.65f) else RiskRedContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "${item.shortFolio} (#${item.winningNumber}) • ${formatMoney(item.prizeAmount)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = DeepInkText
                        )
                        Text(
                            text = "Puesto: ${item.boothName} • Admin: ${item.adminName} • Vend: ${item.sellerName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepInkText
                        )
                        if (item.reversalRequestReason.isNotBlank()) {
                            Text(
                                text = "Motivo Caja: ${item.reversalRequestReason}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Nota de Gerencia / Dueño") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("exec_reversal_decision_note_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmDecision(note.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = if (approve) RiskGreen else RiskRed),
                modifier = Modifier.testTag("confirm_exec_reversal_decision_btn")
            ) {
                Text(if (approve) "Autorizar Salida" else "Confirmar Rechazo")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
