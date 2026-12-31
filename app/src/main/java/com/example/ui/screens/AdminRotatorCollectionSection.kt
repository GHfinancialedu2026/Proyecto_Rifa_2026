package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DeletedRotatorCashCollectionEntity
import com.example.data.local.RotatorCashCollectionEntity
import com.example.data.repository.*
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * LazyColumn items for the Administrator's "Cobro Rotador" module inside Recaudación:
 * - Search rotators by name, username, phone, or booth
 * - Inspect all movements (sales, prizes paid, voided tickets) & draw-level breakdown
 * - Require & receive total cash held by the rotator (persisted for audit)
 * - Print live handover preview or historical saved delivery reports
 */
fun LazyListScope.adminRotatorCollectionItems(
    candidates: List<RotatorCollectionCandidate>,
    selectedRotatorId: String?,
    selectedWorkspace: RotatorCollectionWorkspace?,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectRotator: (String) -> Unit,
    canCollectCash: Boolean,
    onRequestCollectCash: (RotatorCollectionWorkspace) -> Unit,
    onSendRotatorInvoice: (RotatorCollectionWorkspace) -> Unit = {},
    onConfirmRotatorPayment: (RotatorCashCollectionEntity) -> Unit = {},
    onRevokeRotatorPayment: (RotatorCashCollectionEntity) -> Unit = {},
    onPrintLivePendingReport: (Context, RotatorCollectionWorkspace) -> Unit,
    onViewAuditReceipt: (RotatorCashCollectionEntity) -> Unit,
    onPrintAuditReceipt: (Context, RotatorCashCollectionEntity) -> Unit,
    onDeleteRotatorInvoice: (RotatorCashCollectionEntity) -> Unit = {},
    onPrintDeletedRotatorAudit: (Context, DeletedRotatorCashCollectionEntity) -> Unit = { _, _ -> },
    timeZone: TimeZone
) {
    item(key = "cobro_rotador_header") {
        SectionHeader(
            title = "Cobro Rotador",
            subtitle = "Solo se cobra efectivo de sorteos ya terminados. Incluye descuento automático de comisión, eliminación con auditoría e impresión."
        )
    }

    item(key = "cobro_rotador_search_bar") {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            label = { Text("Buscar rotador por nombre, usuario, teléfono o puesto") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Buscar rotador") },
            trailingIcon = {
                if (searchQuery.isNotBlank()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_cobro_rotador_search_input")
        )
    }

    if (candidates.isEmpty()) {
        item(key = "cobro_rotador_empty") {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PersonSearch,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = if (searchQuery.isBlank()) {
                            "No hay rotadores registrados o con movimientos en tus puestos."
                        } else {
                            "Sin resultados para \"$searchQuery\"."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    item(key = "cobro_rotador_candidates_strip") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val totalPendingAcrossCandidates = candidates.sumOf { it.pendingNetToCollect }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Rotadores (${candidates.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MidnightNavy
                )
                Surface(
                    color = if (totalPendingAcrossCandidates > 0.005) RiskAmberContainer else RiskGreenContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "Pend. total: ${formatMoney(totalPendingAcrossCandidates)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (totalPendingAcrossCandidates > 0.005) DeepInkText else RiskGreen,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_cobro_rotador_candidates_row")
            ) {
                items(candidates, key = { it.rotatorId }) { candidate ->
                    val isSelected = candidate.rotatorId == selectedRotatorId
                    RotatorCandidateSelectorCard(
                        candidate = candidate,
                        isSelected = isSelected,
                        onClick = { onSelectRotator(candidate.rotatorId) }
                    )
                }
            }
        }
    }

    if (selectedWorkspace != null) {
        item(key = "cobro_rotador_workspace_${selectedWorkspace.rotatorId}") {
            RotatorCollectionWorkspacePanel(
                workspace = selectedWorkspace,
                canCollectCash = canCollectCash,
                onRequestCollectCash = { onRequestCollectCash(selectedWorkspace) },
                onSendRotatorInvoice = { onSendRotatorInvoice(selectedWorkspace) },
                onConfirmRotatorPayment = onConfirmRotatorPayment,
                onRevokeRotatorPayment = onRevokeRotatorPayment,
                onPrintLivePendingReport = onPrintLivePendingReport,
                onViewAuditReceipt = onViewAuditReceipt,
                onPrintAuditReceipt = onPrintAuditReceipt,
                onDeleteRotatorInvoice = onDeleteRotatorInvoice,
                onPrintDeletedRotatorAudit = onPrintDeletedRotatorAudit,
                timeZone = timeZone
            )
        }
    }
}

@Composable
private fun RotatorCandidateSelectorCard(
    candidate: RotatorCollectionCandidate,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val hasPending = candidate.pendingDrawsCount > 0 || abs(candidate.pendingNetToCollect) > 0.005
    val netColor = when {
        candidate.pendingNetToCollect > 0.005 -> RiskGreen
        candidate.pendingNetToCollect < -0.005 -> RiskRed
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val borderColor = when {
        isSelected -> ImperialTeal
        hasPending -> RiskAmber.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) ImperialTeal.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 3.dp else 1.dp),
        modifier = Modifier
            .widthIn(min = 215.dp, max = 250.dp)
            .clickable(onClick = onClick)
            .testTag("admin_rotator_card_${candidate.rotatorId}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) ImperialTeal else MidnightNavy.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SwapHoriz,
                        contentDescription = null,
                        tint = if (isSelected) Color.White else MidnightNavy,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = candidate.rotatorName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (candidate.rotatorUsername.isNotBlank()) {
                        Text(
                            text = "@${candidate.rotatorUsername}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Text(
                text = candidate.assignedBoothsLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Surface(
                color = when {
                    candidate.pendingNetToCollect > 0.005 -> RiskGreenContainer.copy(alpha = 0.7f)
                    candidate.pendingNetToCollect < -0.005 -> RiskRedContainer.copy(alpha = 0.7f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                },
                shape = RoundedCornerShape(8.dp),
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
                        text = if (candidate.pendingDrawsCount > 0) "${candidate.pendingDrawsCount} term. pend." else "Al día",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = DeepInkText
                    )
                    Text(
                        text = if (candidate.pendingNetToCollect < -0.005) {
                            "-${formatMoney(abs(candidate.pendingNetToCollect))}"
                        } else {
                            formatMoney(candidate.pendingNetToCollect)
                        },
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = netColor
                    )
                }
            }
            if (candidate.activeOpenDrawsCount > 0) {
                Text(
                    text = "${candidate.activeOpenDrawsCount} sorteo(s) en curso (${formatMoney(candidate.activeOpenSalesTotal)}) — no cobrable aún",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RotatorCollectionWorkspacePanel(
    workspace: RotatorCollectionWorkspace,
    canCollectCash: Boolean,
    onRequestCollectCash: () -> Unit,
    onSendRotatorInvoice: () -> Unit,
    onConfirmRotatorPayment: (RotatorCashCollectionEntity) -> Unit,
    onRevokeRotatorPayment: (RotatorCashCollectionEntity) -> Unit,
    onPrintLivePendingReport: (Context, RotatorCollectionWorkspace) -> Unit,
    onViewAuditReceipt: (RotatorCashCollectionEntity) -> Unit,
    onPrintAuditReceipt: (Context, RotatorCashCollectionEntity) -> Unit,
    onDeleteRotatorInvoice: (RotatorCashCollectionEntity) -> Unit,
    onPrintDeletedRotatorAudit: (Context, DeletedRotatorCashCollectionEntity) -> Unit,
    timeZone: TimeZone
) {
    val context = LocalContext.current
    var drawFilter by remember(workspace.rotatorId) { mutableStateOf("PENDING") } // PENDING, COLLECTED, ALL
    var movementFilter by remember(workspace.rotatorId) { mutableStateOf("ALL") } // ALL, SALE, PRIZE_PAYOUT, TICKET_VOID
    var showAllMovements by remember(workspace.rotatorId) { mutableStateOf(false) }

    val timeFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    val isPositive = workspace.pendingNetToCollect > 0.005
    val isNegative = workspace.pendingNetToCollect < -0.005
    val netBg = when {
        isNegative -> RiskRedContainer.copy(alpha = 0.72f)
        isPositive -> RiskGreenContainer.copy(alpha = 0.72f)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val netBorder = when {
        isNegative -> RiskRed
        isPositive -> RiskGreen
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val netTextColor = when {
        isNegative -> RiskRed
        isPositive -> RiskGreen
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Primary Cash Summary & Require/Receive Action Card
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.6.dp, ImperialTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_rotator_workspace_summary_card")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MidnightNavy)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = workspace.rotatorName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val sub = buildString {
                            if (workspace.rotatorUsername.isNotBlank()) append("@${workspace.rotatorUsername}")
                            if (workspace.rotatorPhone.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(workspace.rotatorPhone)
                            }
                        }.ifBlank { "Usuario Rotador" }
                        Text(
                            text = sub,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                    Surface(
                        color = if (workspace.hasPendingCashToCollect) RiskAmber else RiskGreen,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = if (workspace.hasPendingCashToCollect) {
                                "${workspace.pendingDrawRows.size} pend."
                            } else {
                                "Sin saldo pend."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (workspace.hasPendingCashToCollect) DeepInkText else Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (workspace.coveredBoothNames.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storefront,
                                contentDescription = null,
                                tint = ImperialTeal,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Puesto(s): ${workspace.coveredBoothNames.joinToString(", ")}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RotatorMetricBox(
                            title = "Ventas Terminadas",
                            value = formatMoney(workspace.pendingTotalSales),
                            subtitle = "${workspace.pendingTotalSoldTicketsCount} boleto(s) pend.",
                            accentColor = ImperialTeal,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_rotator_pending_sales")
                        )
                        RotatorMetricBox(
                            title = "Premios Pagados",
                            value = "-${formatMoney(workspace.pendingTotalPrizesPaid)}",
                            subtitle = "${workspace.pendingPaidWinningTickets.size} boleto(s) pag.",
                            accentColor = RiskRed,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_rotator_pending_prizes_paid")
                        )
                    }

                    if (workspace.isCommissionRotator) {
                        Surface(
                            color = BurnishedGold.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, BurnishedGold),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_rotator_commission_deduction_box")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Descuento Automático Comisión (${"%.1f".format(Locale.US, workspace.rotatorCommissionPct)}%)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MidnightNavy
                                    )
                                    Text(
                                        text = "Se aplica automáticamente al generar la factura del rotador por comisión.",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "-${formatMoney(workspace.pendingCommissionDeduction)}",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = RiskRed
                                )
                            }
                        }
                    }

                    if (workspace.activeOpenDrawRows.isNotEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_rotator_active_open_draws_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = "Sorteos en curso",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "${workspace.activeOpenDrawRows.size} sorteo(s) activo(s) en curso (${formatMoney(workspace.activeOpenTotalSales)}) — No incluidos porque aún no han terminado.",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    // Highlighted Total Cash Held by Rotator / To Require (Finished draws only)
                    Surface(
                        color = netBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, netBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_rotator_pending_net_box")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = when {
                                        isNegative -> "Saldo a Favor del Rotador"
                                        isPositive -> "Total Cobrable (Sorteos Terminados)"
                                        else -> "Efectivo Pendiente de Entrega"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = netTextColor
                                )
                                Text(
                                    text = when {
                                        isNegative -> "Los premios/comisión superan las ventas terminadas pendientes."
                                        isPositive -> "Disponible para requerir por el Administrador (${workspace.adminName})."
                                        workspace.activeOpenDrawRows.isNotEmpty() -> "Hay sorteos en curso; estarán cobrables al finalizar."
                                        else -> "Todos los sorteos terminados de este rotador ya fueron liquidados."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.8f)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isNegative) {
                                    "-${formatMoney(abs(workspace.pendingNetToCollect))}"
                                } else {
                                    formatMoney(workspace.pendingNetToCollect)
                                },
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 18.sp
                                ),
                                color = netTextColor,
                                modifier = Modifier.testTag("admin_rotator_pending_net_value")
                            )
                        }
                    }

                    // Action Buttons
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (canCollectCash) {
                                Button(
                                    onClick = onRequestCollectCash,
                                    enabled = workspace.hasPendingCashToCollect,
                                    colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                                    modifier = Modifier
                                        .weight(1.35f)
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_collect_rotator_cash_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Payments,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (isNegative) "Liquidar y Recibir" else "Requerir y Recibir",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            OutlinedButton(
                                onClick = { onPrintLivePendingReport(context, workspace) },
                                enabled = workspace.hasPendingCashToCollect || workspace.pendingDrawRows.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_print_live_rotator_report_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Print,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "Imprimir",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        if (canCollectCash) {
                            OutlinedButton(
                                onClick = onSendRotatorInvoice,
                                enabled = workspace.hasPendingCashToCollect,
                                border = BorderStroke(1.2.dp, MidnightNavy.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_send_rotator_invoice_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ReceiptLong,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Enviar Factura al Rotador (Para Pago en Gestión)",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Historical accumulated caption
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Histórico cobrado: ${formatMoney(workspace.totalHistoricalCollectedNet)} (${workspace.paidInvoices.size} pagadas)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (workspace.pendingVoidedTicketsCount > 0) {
                            Text(
                                text = "Anul. pend.: ${workspace.pendingVoidedTicketsCount}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskRed,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 1B. Open Rotator Invoices (Sent to Rotator or Paid by Rotator Awaiting Admin Confirmation)
        if (workspace.pendingPaymentInvoices.isNotEmpty()) {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = RiskAmberContainer.copy(alpha = 0.32f)),
                border = BorderStroke(1.4.dp, RiskAmber),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_rotator_open_invoices_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Facturas de Rotador Pendientes / Por Confirmar (${workspace.pendingPaymentInvoices.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MidnightNavy
                    )
                    workspace.pendingPaymentInvoices.forEach { inv ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (inv.isAwaitingAdminConfirm) RiskGreen else RiskAmber
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = inv.collectionFolio,
                                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MidnightNavy
                                        )
                                        Text(
                                            text = "${inv.collectionStatusEnum.labelEs} • ${timeFmt.format(Date(inv.createdAt))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (inv.isAwaitingAdminConfirm) RiskGreen else DeepInkText
                                        )
                                    }
                                    Text(
                                        text = if (inv.netCollectedAmount < -0.005) {
                                            "-${formatMoney(abs(inv.netCollectedAmount))}"
                                        } else {
                                            formatMoney(inv.netCollectedAmount)
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = if (inv.netCollectedAmount < -0.005) RiskRed else MidnightNavy
                                    )
                                }
                                if (inv.commissionDeductionAmount > 0.005) {
                                    Text(
                                        text = "Comisión automática (${"%.1f".format(Locale.US, inv.commissionPct)}%): -${formatMoney(inv.commissionDeductionAmount)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                val expenseDiscounts = inv.parsedExpenseDiscounts
                                if (expenseDiscounts.isNotEmpty()) {
                                    Surface(
                                        color = RiskAmberContainer.copy(alpha = 0.50f),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.65f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Subtotal base factura:",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = DeepInkText
                                                )
                                                Text(
                                                    text = formatMoney(inv.effectiveBaseNetBeforeDiscounts),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    fontWeight = FontWeight.Bold,
                                                    color = MidnightNavy
                                                )
                                            }
                                            Text(
                                                text = "Descuentos declarados por rotador (-${formatMoney(inv.rotatorExpenseDiscountTotal)}):",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = RiskRed
                                            )
                                            expenseDiscounts.forEach { d ->
                                                val det = if (d.detail.isNotBlank()) " — ${d.detail}" else ""
                                                Text(
                                                    text = "• ${d.category.labelEs}$det: -${formatMoney(d.amount)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 11.sp,
                                                        fontFamily = JetBrainsMonoFontFamily
                                                    ),
                                                    color = DeepInkText
                                                )
                                            }
                                            HorizontalDivider(color = RiskAmber.copy(alpha = 0.5f))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = "Total recalculado a recibir:",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MidnightNavy
                                                )
                                                Text(
                                                    text = if (inv.netCollectedAmount < -0.005) {
                                                        "-${formatMoney(abs(inv.netCollectedAmount))}"
                                                    } else {
                                                        formatMoney(inv.netCollectedAmount)
                                                    },
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (inv.netCollectedAmount < -0.005) RiskRed else RiskGreen
                                                )
                                            }
                                        }
                                    }
                                }
                                if (inv.notes.contains("Pago revocado", ignoreCase = true)) {
                                    Surface(
                                        color = RiskRedContainer.copy(alpha = 0.4f),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = inv.notes,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskRed,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                if (inv.rotatorModifiedDeliveryAmount != null) {
                                    Text(
                                        text = "Entrega modificada por rotador: ${formatMoney(inv.rotatorModifiedDeliveryAmount)}" +
                                            if (inv.rotatorDeliveryModificationNote.isNotBlank()) " • ${inv.rotatorDeliveryModificationNote}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ImperialTeal
                                    )
                                }
                                if (canCollectCash && inv.isAwaitingAdminConfirm) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { onConfirmRotatorPayment(inv) },
                                            colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_confirm_rotator_invoice_${inv.id}")
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "Confirmar",
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onRevokeRotatorPayment(inv) },
                                            border = BorderStroke(1.2.dp, RiskRed),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_revoke_rotator_payment_${inv.id}")
                                        ) {
                                            Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "Revocar Pago",
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { onViewAuditReceipt(inv) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_view_rotator_invoice_${inv.id}")
                                        ) {
                                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Ver Detalle y Descuentos", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        OutlinedButton(
                                            onClick = { onDeleteRotatorInvoice(inv) },
                                            border = BorderStroke(1.dp, RiskRed),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                                            contentPadding = PaddingValues(horizontal = 10.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("admin_delete_rotator_invoice_${inv.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.DeleteForever,
                                                contentDescription = "Eliminar factura del rotador",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (canCollectCash) {
                                            Button(
                                                onClick = { onConfirmRotatorPayment(inv) },
                                                colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("admin_confirm_rotator_invoice_${inv.id}")
                                            ) {
                                                Text(
                                                    text = "Marcar Pagada",
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = { onViewAuditReceipt(inv) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Ver")
                                        }
                                        if (canCollectCash) {
                                            OutlinedButton(
                                                onClick = { onDeleteRotatorInvoice(inv) },
                                                border = BorderStroke(1.dp, RiskRed),
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                                                contentPadding = PaddingValues(horizontal = 10.dp),
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("admin_delete_rotator_invoice_${inv.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteForever,
                                                    contentDescription = "Eliminar factura del rotador",
                                                    modifier = Modifier.size(18.dp)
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
        }

        // 2. Detail of Draws Sold by Rotator
        val displayedDraws = remember(
            workspace.pendingDrawRows,
            workspace.activeOpenDrawRows,
            workspace.collectedDrawRows,
            drawFilter
        ) {
            when (drawFilter) {
                "PENDING" -> workspace.pendingDrawRows
                "ACTIVE" -> workspace.activeOpenDrawRows
                "COLLECTED" -> workspace.collectedDrawRows
                else -> (workspace.pendingDrawRows + workspace.activeOpenDrawRows + workspace.collectedDrawRows)
                    .sortedByDescending { it.dateKey }
            }
        }

        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_rotator_draws_detail_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Detalle de Sorteos Vendidos",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MidnightNavy
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = drawFilter == "PENDING",
                            onClick = { drawFilter = "PENDING" },
                            label = { Text("Terminados (${workspace.pendingDrawRows.size})") },
                            modifier = Modifier.testTag("admin_rotator_draws_filter_pending")
                        )
                    }
                    if (workspace.activeOpenDrawRows.isNotEmpty()) {
                        item {
                            FilterChip(
                                selected = drawFilter == "ACTIVE",
                                onClick = { drawFilter = "ACTIVE" },
                                label = { Text("En curso (${workspace.activeOpenDrawRows.size})") },
                                modifier = Modifier.testTag("admin_rotator_draws_filter_active")
                            )
                        }
                    }
                    item {
                        FilterChip(
                            selected = drawFilter == "COLLECTED",
                            onClick = { drawFilter = "COLLECTED" },
                            label = { Text("Cobrados (${workspace.collectedDrawRows.size})") },
                            modifier = Modifier.testTag("admin_rotator_draws_filter_collected")
                        )
                    }
                    item {
                        FilterChip(
                            selected = drawFilter == "ALL",
                            onClick = { drawFilter = "ALL" },
                            label = { Text("Todos") },
                            modifier = Modifier.testTag("admin_rotator_draws_filter_all")
                        )
                    }
                }

                if (displayedDraws.isEmpty()) {
                    Text(
                        text = if (drawFilter == "PENDING" && workspace.activeOpenDrawRows.isNotEmpty()) {
                            "Sin sorteos terminados pendientes. Los sorteos activos aparecerán aquí al finalizar."
                        } else {
                            "No hay sorteos en esta vista."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                } else {
                    displayedDraws.forEachIndexed { index, row ->
                        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        RotatorDrawDetailRowItem(row = row)
                    }
                }
            }
        }

        // 3. Complete Movements Audit Log (Sales, Prizes Paid, Voided Tickets)
        val filteredMovements = remember(workspace.allMovements, movementFilter) {
            when (movementFilter) {
                "SALE" -> workspace.allMovements.filter { it.type == RotatorActivityType.SALE }
                "PRIZE_PAYOUT" -> workspace.allMovements.filter { it.type == RotatorActivityType.PRIZE_PAYOUT }
                "TICKET_VOID" -> workspace.allMovements.filter { it.type == RotatorActivityType.TICKET_VOID }
                else -> workspace.allMovements
            }
        }
        val visibleMovements = if (showAllMovements) filteredMovements else filteredMovements.take(20)

        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_rotator_movements_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Todos los Movimientos del Rotador (${workspace.allMovements.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MidnightNavy
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = movementFilter == "ALL",
                            onClick = { movementFilter = "ALL" },
                            label = { Text("Todos (${workspace.allMovements.size})") }
                        )
                    }
                    item {
                        val c = workspace.allMovements.count { it.type == RotatorActivityType.SALE }
                        FilterChip(
                            selected = movementFilter == "SALE",
                            onClick = { movementFilter = "SALE" },
                            label = { Text("Ventas ($c)") }
                        )
                    }
                    item {
                        val c = workspace.allMovements.count { it.type == RotatorActivityType.PRIZE_PAYOUT }
                        FilterChip(
                            selected = movementFilter == "PRIZE_PAYOUT",
                            onClick = { movementFilter = "PRIZE_PAYOUT" },
                            label = { Text("Premios Pagados ($c)") }
                        )
                    }
                    item {
                        val c = workspace.allMovements.count { it.type == RotatorActivityType.TICKET_VOID }
                        FilterChip(
                            selected = movementFilter == "TICKET_VOID",
                            onClick = { movementFilter = "TICKET_VOID" },
                            label = { Text("Eliminados ($c)") }
                        )
                    }
                }

                if (visibleMovements.isEmpty()) {
                    Text(
                        text = "Sin movimientos registrados para este filtro.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                } else {
                    visibleMovements.forEachIndexed { idx, entry ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        RotatorMovementLogRow(entry = entry, timeFmt = timeFmt)
                    }
                    if (filteredMovements.size > 20) {
                        TextButton(
                            onClick = { showAllMovements = !showAllMovements },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text(
                                text = if (showAllMovements) {
                                    "Mostrar menos"
                                } else {
                                    "Ver todos los movimientos (${filteredMovements.size})"
                                }
                            )
                        }
                    }
                }
            }
        }

        // 4. Saved Collection / Audit History (Printable Delivery Receipts)
        Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_rotator_audit_history_card")
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = ImperialTeal,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Historial de Entregas y Auditoría (${workspace.pastCollections.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MidnightNavy
                    )
                }

                if (workspace.pastCollections.isEmpty()) {
                    Text(
                        text = "Aún no se han registrado cobros recibidos de este rotador.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    workspace.pastCollections.forEachIndexed { idx, record ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        RotatorSavedCollectionHistoryRow(
                            record = record,
                            timeFmt = timeFmt,
                            onView = { onViewAuditReceipt(record) },
                            onPrint = { onPrintAuditReceipt(context, record) },
                            onDelete = if (canCollectCash) {
                                { onDeleteRotatorInvoice(record) }
                            } else null
                        )
                    }
                }
            }
        }

        // 5. Deleted Rotator Invoices Audit Trail
        if (workspace.deletedCollections.isNotEmpty()) {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = RiskRedContainer.copy(alpha = 0.24f)),
                border = BorderStroke(1.2.dp, RiskRed.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_rotator_deleted_audit_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = null,
                            tint = RiskRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Facturas Eliminadas — Auditoría (${workspace.deletedCollections.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed
                        )
                    }
                    workspace.deletedCollections.forEachIndexed { idx, deleted ->
                        if (idx > 0) HorizontalDivider(color = RiskRed.copy(alpha = 0.25f))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${deleted.originalCollectionFolio} • Aud: ${deleted.auditFolio}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = RiskRed
                                    )
                                    Text(
                                        text = "Eliminó: ${deleted.deletedByName} • ${timeFmt.format(Date(deleted.deletedAt))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = formatMoney(deleted.netCollectedAmount),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = RiskRed
                                )
                            }
                            Text(
                                text = "Motivo: ${deleted.deletionReason} • Estado previo: ${deleted.previousStatusEnum.shortLabelEs}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText
                            )
                            OutlinedButton(
                                onClick = { onPrintDeletedRotatorAudit(context, deleted) },
                                border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.7f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_print_deleted_rotator_audit_${deleted.id}")
                            ) {
                                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Imprimir Auditoría de Eliminación", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RotatorMetricBox(
    title: String,
    value: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accentColor.copy(alpha = 0.08f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.3f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RotatorDrawDetailRowItem(row: RotatorCollectionDrawRow) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(Color(row.drawColorHex))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${row.displayDate} • ${row.drawName}${if (!row.winningNumber.isNullOrBlank()) " [#${row.winningNumber}]" else ""}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${row.boothName} • ${row.ticketCount} bol.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Surface(
                color = when {
                    !row.isDrawFinished -> MaterialTheme.colorScheme.secondaryContainer
                    row.isPendingCollection -> RiskAmberContainer
                    else -> RiskGreenContainer
                },
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = when {
                        !row.isDrawFinished -> "En curso"
                        row.isPendingCollection -> "Terminado"
                        else -> "Cobrado"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                    color = when {
                        !row.isDrawFinished -> MaterialTheme.colorScheme.onSecondaryContainer
                        row.isPendingCollection -> DeepInkText
                        else -> RiskGreen
                    },
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Vta: ${formatMoney(row.totalSales)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = ImperialTeal,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Prm Pag: -${formatMoney(row.totalPrizesPaid)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = if (row.totalPrizesPaid > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Neto: ${if (row.netCash < -0.005) "-${formatMoney(abs(row.netCash))}" else formatMoney(row.netCash)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                fontWeight = FontWeight.ExtraBold,
                color = if (row.netCash < -0.005) RiskRed else RiskGreen
            )
        }

        if (!row.isPendingCollection && row.collectedFolio.isNotBlank()) {
            Text(
                text = "Folio entrega: ${row.collectedFolio}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RotatorMovementLogRow(
    entry: RotatorActivityLogEntry,
    timeFmt: SimpleDateFormat
) {
    val (icon, accent, prefix) = when (entry.type) {
        RotatorActivityType.SALE -> Triple(Icons.Default.ReceiptLong, ImperialTeal, "+")
        RotatorActivityType.PRIZE_PAYOUT -> Triple(Icons.Default.EmojiEvents, RiskRed, "-")
        RotatorActivityType.TICKET_VOID -> Triple(Icons.Default.DeleteForever, RiskAmber, "")
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = entry.type.labelEs, tint = accent, modifier = Modifier.size(16.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${entry.type.labelEs} • #${entry.folioShort}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "$prefix${formatMoney(entry.amount)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = accent
                )
            }
            Text(
                text = "${entry.drawName} • ${timeFmt.format(Date(entry.timestamp))}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (entry.summary.isNotBlank()) {
                Text(
                    text = entry.summary,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (entry.detailNote.isNotBlank()) {
                Text(
                    text = entry.detailNote,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun RotatorSavedCollectionHistoryRow(
    record: RotatorCashCollectionEntity,
    timeFmt: SimpleDateFormat,
    onView: () -> Unit,
    onPrint: () -> Unit,
    onDelete: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.collectionFolio,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    fontWeight = FontWeight.ExtraBold,
                    color = MidnightNavy
                )
                Text(
                    text = "${timeFmt.format(Date(record.createdAt))} • ${record.collectionStatusEnum.shortLabelEs} • Admin: ${record.adminName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${record.boothNamesSummary} • ${record.includedDrawsCount} sorteo(s)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (record.commissionDeductionAmount > 0.005 || record.rotatorExpenseDiscountTotal > 0.005 || record.rotatorModifiedDeliveryAmount != null) {
                    val extras = buildList {
                        if (record.commissionDeductionAmount > 0.005) {
                            add("Com. -${formatMoney(record.commissionDeductionAmount)}")
                        }
                        if (record.rotatorExpenseDiscountTotal > 0.005) {
                            add("Desc. Rot. -${formatMoney(record.rotatorExpenseDiscountTotal)}")
                        }
                        if (record.rotatorModifiedDeliveryAmount != null) {
                            add("Entrega ajustada")
                        }
                    }.joinToString(" • ")
                    Text(
                        text = extras,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = ImperialTeal,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = if (record.netCollectedAmount < -0.005) {
                    "-${formatMoney(abs(record.netCollectedAmount))}"
                } else {
                    formatMoney(record.netCollectedAmount)
                },
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = if (record.netCollectedAmount < -0.005) RiskRed else RiskGreen
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onView,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("admin_view_rotator_receipt_${record.id}")
            ) {
                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Auditoría", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            Button(
                onClick = onPrint,
                colors = ButtonDefaults.buttonColors(containerColor = MidnightNavy),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("admin_print_rotator_receipt_${record.id}")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Imprimir", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            if (onDelete != null) {
                OutlinedButton(
                    onClick = onDelete,
                    border = BorderStroke(1.dp, RiskRed),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_delete_rotator_history_${record.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteForever,
                        contentDescription = "Eliminar factura guardada",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Confirmation dialog for the Administrator to require & receive the Rotator's total pending cash
 * and store an immutable audit record (`RotatorCashCollectionEntity`).
 */
@Composable
fun AdminConfirmRotatorCollectionDialog(
    workspace: RotatorCollectionWorkspace,
    onConfirmCollect: (notes: String) -> Unit,
    onDismiss: () -> Unit
) {
    var notes by remember(workspace.rotatorId) { mutableStateOf("") }
    val isNegative = workspace.pendingNetToCollect < -0.005

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Payments, contentDescription = null, tint = ImperialTeal)
                Text(
                    text = "Confirmar Cobro Rotador",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Rotador: ${workspace.rotatorName}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Administrador que recibe: ${workspace.adminName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Puesto(s): ${workspace.coveredBoothNames.joinToString(", ").ifBlank { "—" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ImperialTeal,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (workspace.pendingDrawRows.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Sorteos incluidos (${workspace.pendingDrawRows.size}):",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MidnightNavy
                            )
                            workspace.pendingDrawRows.forEach { d ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${d.displayDate} • ${d.drawName} (${d.boothName})",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = formatMoney(d.netCash),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (d.netCash < -0.005) RiskRed else ImperialTeal
                                    )
                                }
                            }
                        }
                    }
                }

                InvoiceKeyValueRow("Total Ventas (Solo Terminados):", formatMoney(workspace.pendingTotalSales), ImperialTeal)
                InvoiceKeyValueRow("Premios Pagados por Rotador:", "-${formatMoney(workspace.pendingTotalPrizesPaid)}", RiskRed)
                if (workspace.pendingCommissionDeduction > 0.005) {
                    InvoiceKeyValueRow(
                        label = "Comisión Rotador (${"%.1f".format(Locale.US, workspace.rotatorCommissionPct)}%):",
                        value = "-${formatMoney(workspace.pendingCommissionDeduction)}",
                        valueColor = RiskRed
                    )
                }
                HorizontalDivider()
                InvoiceKeyValueRow(
                    label = if (isNegative) "REEMBOLSO AL ROTADOR:" else "TOTAL A RECIBIR ADMIN:",
                    value = if (isNegative) {
                        "-${formatMoney(abs(workspace.pendingNetToCollect))}"
                    } else {
                        formatMoney(workspace.pendingNetToCollect)
                    },
                    valueColor = if (isNegative) RiskRed else RiskGreen,
                    bold = true
                )

                Text(
                    text = "Solo se incluyen sorteos ya terminados. Al confirmar, este monto quedará guardado para auditoría, se descontará automáticamente de la caja/factura del vendedor del puesto y podrás imprimir el reporte de entrega.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Observaciones de entrega (opcional)") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_confirm_rotator_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmCollect(notes.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_confirm_rotator_collect_btn")
            ) {
                Text("Confirmar y Recibir", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

/**
 * Full persisted audit receipt dialog for a [RotatorCashCollectionEntity], with one-tap thermal/system printing.
 */
@Composable
fun RotatorCollectionReceiptDialog(
    record: RotatorCashCollectionEntity,
    timeZone: TimeZone,
    onPrintReport: (Context, RotatorCashCollectionEntity) -> Unit,
    onDismiss: () -> Unit,
    onConfirmPayment: (() -> Unit)? = null,
    onRevokePayment: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val drawItems = remember(record.includedDrawDetailsCsv) {
        RotatorCollectionEngine.parseDrawDetails(record.includedDrawDetailsCsv)
    }
    val prizeItems = remember(record.paidPrizeDetailsCsv) {
        RotatorCollectionEngine.parsePaidPrizeDetails(record.paidPrizeDetailsCsv)
    }
    val isNegative = record.netCollectedAmount < -0.005

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.Verified, contentDescription = null, tint = RiskGreen)
                    Text(
                        text = "Reporte de Entrega • Rotador",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Text(
                    text = record.collectionFolio,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = ImperialTeal,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Rotador: ${record.rotatorName}${if (record.rotatorUsername.isNotBlank()) " (@${record.rotatorUsername})" else ""}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Recibido por Admin: ${record.adminName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Estado: ${record.collectionStatusEnum.labelEs}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = when (record.collectionStatusEnum) {
                                com.example.data.local.RotatorCollectionStatus.PAID -> RiskGreen
                                com.example.data.local.RotatorCollectionStatus.PAYMENT_SENT_PENDING_CONFIRM -> ImperialTeal
                                com.example.data.local.RotatorCollectionStatus.PENDING_ROTATOR_PAYMENT -> RiskRed
                            }
                        )
                        Text(
                            text = "Fecha emisión: ${fmt.format(Date(record.createdAt))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Puesto(s): ${record.boothNamesSummary.ifBlank { "—" }}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ImperialTeal,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (drawItems.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MidnightNavy)
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("Sorteo", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.7f))
                                Text("Venta", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                Text("Prm Pag", style = MaterialTheme.typography.labelSmall, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                            }
                            drawItems.forEachIndexed { idx, d ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f) else MaterialTheme.colorScheme.surface)
                                        .padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1.7f)) {
                                        Text(d.drawName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${d.displayDate} • ${d.boothName}", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(formatMoney(d.totalSales), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp), textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                    Text(formatMoney(d.totalPrizesPaid), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp), color = if (d.totalPrizesPaid > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                if (prizeItems.isNotEmpty()) {
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Premios Pagados Descontados (${prizeItems.size}):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = RiskRed
                            )
                            prizeItems.forEach { p ->
                                Text(
                                    text = "#${p.shortFolio} • ${p.drawDateDisplay} ${p.drawName} N°${p.winningNumber}: -${formatMoney(p.prizePaidAmount)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily),
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                }

                val expenseDiscounts = remember(record.rotatorExpenseDiscountsCsv) {
                    record.parsedExpenseDiscounts
                }
                if (expenseDiscounts.isNotEmpty()) {
                    Surface(
                        color = RiskAmberContainer.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.65f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Descuentos Cargados por el Rotador (${expenseDiscounts.size}):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText
                            )
                            expenseDiscounts.forEach { d ->
                                val det = if (d.detail.isNotBlank()) " — ${d.detail}" else ""
                                Text(
                                    text = "• ${d.category.labelEs}$det: -${formatMoney(d.amount)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily),
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    InvoiceKeyValueRow("Total Ventas Rotador:", formatMoney(record.totalSales), ImperialTeal)
                    InvoiceKeyValueRow("Premios Pagados:", "-${formatMoney(record.totalPrizesPaid)}", RiskRed)
                    if (record.commissionDeductionAmount > 0.005) {
                        InvoiceKeyValueRow(
                            label = "Comisión Rotador (${"%.1f".format(Locale.US, record.commissionPct)}%):",
                            value = "-${formatMoney(record.commissionDeductionAmount)}",
                            valueColor = RiskRed
                        )
                    }
                    if (record.rotatorExpenseDiscountTotal > 0.005) {
                        InvoiceKeyValueRow(
                            label = "Descuentos Gastos Rotador:",
                            value = "-${formatMoney(record.rotatorExpenseDiscountTotal)}",
                            valueColor = RiskRed
                        )
                    }
                    if (record.rotatorModifiedDeliveryAmount != null) {
                        val expectedBeforeMod = record.effectiveBaseNetBeforeDiscounts - record.rotatorExpenseDiscountTotal
                        val diff = record.rotatorModifiedDeliveryAmount - expectedBeforeMod
                        InvoiceKeyValueRow(
                            label = "Ajuste Entrega Rotador:",
                            value = if (diff >= 0) "+${formatMoney(diff)}" else "-${formatMoney(abs(diff))}",
                            valueColor = ImperialTeal
                        )
                    }
                    HorizontalDivider()
                    InvoiceKeyValueRow(
                        label = if (isNegative) "REEMBOLSO AL ROTADOR:" else "TOTAL ENTREGA / RECIBIDO:",
                        value = if (isNegative) "-${formatMoney(abs(record.netCollectedAmount))}" else formatMoney(record.netCollectedAmount),
                        valueColor = if (isNegative) RiskRed else RiskGreen,
                        bold = true
                    )
                    if (record.rotatorDeliveryModificationNote.isNotBlank()) {
                        Text(
                            text = "Motivo ajuste entrega: ${record.rotatorDeliveryModificationNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ImperialTeal,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Auditoría: ${record.totalSoldTicketsCount} bol. vendidos • ${record.paidWinningTicketsCount} premios pagados • ${record.voidedTicketsCount} anulados (${formatMoney(record.voidedTicketsAmount)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (record.notes.isNotBlank()) {
                        Text(
                            text = "Observaciones: ${record.notes}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                if (record.isAwaitingAdminConfirm && (onConfirmPayment != null || onRevokePayment != null)) {
                    Surface(
                        color = ImperialTeal.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Revisión de Pago del Administrador",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MidnightNavy
                            )
                            Text(
                                text = "Verifica los descuentos declarados arriba y decide si confirmas o revocas este pago:",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (onConfirmPayment != null) {
                                    Button(
                                        onClick = onConfirmPayment,
                                        colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_receipt_confirm_payment_btn")
                                    ) {
                                        Text("Confirmar", fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                                if (onRevokePayment != null) {
                                    OutlinedButton(
                                        onClick = onRevokePayment,
                                        border = BorderStroke(1.2.dp, RiskRed),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_receipt_revoke_payment_btn")
                                    ) {
                                        Text("Revocar", fontWeight = FontWeight.Bold, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPrintReport(context, record) },
                colors = ButtonDefaults.buttonColors(containerColor = MidnightNavy),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_rotator_receipt_print_btn")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Imprimir Reporte", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}
