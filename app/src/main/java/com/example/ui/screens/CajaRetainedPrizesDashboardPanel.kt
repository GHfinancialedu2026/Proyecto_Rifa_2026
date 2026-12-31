package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.ReclaimedPendingPrizeEntity
import com.example.data.local.ReclaimedPrizeCustodyStatus
import com.example.data.repository.CajaDashboardSnapshot
import com.example.data.repository.CajaRetainedPrizeByAdminSummary
import com.example.data.repository.formatNetCurrency
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Prominent Caja Dashboard panel tracking money retained from Administrators
 * corresponding to unpaid winning prizes from already-collected draws that were
 * required back from Sellers.
 */
@Composable
fun CajaRetainedAdminPrizesPanel(
    snapshot: CajaDashboardSnapshot,
    onOpenDetailDialog: () -> Unit,
    onOpenCajaManagement: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasRetainedInCaja = snapshot.reclaimedRetainedInCajaCount > 0
    val hasReversalPending = snapshot.reclaimedReversalRequestedCount > 0
    val hasHeldByAdmin = snapshot.reclaimedHeldByAdminCount > 0

    val primaryAccent = if (hasReversalPending) RiskAmber else ImperialTeal
    val panelBackground = Brush.linearGradient(
        colors = listOf(
            ImperialTeal.copy(alpha = 0.08f),
            MaterialTheme.colorScheme.surfaceContainerLow
        )
    )

    Surface(
        onClick = onOpenDetailDialog,
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        tonalElevation = 3.dp,
        border = BorderStroke(
            width = if (hasReversalPending) 1.6.dp else 1.2.dp,
            color = primaryAccent.copy(alpha = if (hasRetainedInCaja || hasHeldByAdmin) 0.55f else 0.30f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("caja_dash_retained_admin_prizes_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(panelBackground)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ImperialTeal.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.LockClock,
                            contentDescription = "Dinero retenido al administrador por premios no pagados",
                            tint = ImperialTeal,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "Retenido al Administrador",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Premios de sorteos cobrados no pagados requeridos al vendedor",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    color = if (hasRetainedInCaja) ImperialTeal.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(
                        1.dp,
                        if (hasRetainedInCaja) ImperialTeal.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                    )
                ) {
                    Text(
                        text = if (hasRetainedInCaja) {
                            "${snapshot.reclaimedRetainedInCajaCount} EN CAJA"
                        } else {
                            "SIN RETENCIÓN"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.Black,
                        color = if (hasRetainedInCaja) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Main Hero Amount (Retenido en Depto. de Caja desde Administradores)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "TOTAL RETENIDO EN CAJA (DE ADMINS)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatNetCurrency("C$", snapshot.reclaimedRetainedInCajaAmount),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = 28.sp
                    ),
                    color = if (hasRetainedInCaja) ImperialTeal else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("caja_dash_retained_admin_prizes_amount")
                )
                val cutoffNote = buildString {
                    append("Custodia activa en Caja (no se oculta por corte a Gerencia)")
                    if (snapshot.hasDeliveryToManagementCutoff && snapshot.reclaimedRetainedPostCutoffCount > 0) {
                        append(" • ${snapshot.reclaimedRetainedPostCutoffCount} mov. post-corte")
                    }
                }
                Text(
                    text = boldAmountsAndCounts(
                        text = cutoffNote,
                        fontWeight = FontWeight.ExtraBold,
                        highlightColor = MaterialTheme.colorScheme.onSurface
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 3-Column Custody Breakdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RetainedMiniMetricTile(
                    label = "En Depto. Caja",
                    amount = snapshot.reclaimedHeldInCajaDirectAmount,
                    count = snapshot.reclaimedHeldInCajaDirectCount,
                    accent = ImperialTeal,
                    modifier = Modifier.weight(1f)
                )
                RetainedMiniMetricTile(
                    label = "Solic. Reversión",
                    amount = snapshot.reclaimedReversalRequestedAmount,
                    count = snapshot.reclaimedReversalRequestedCount,
                    accent = if (hasReversalPending) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                    highlight = hasReversalPending,
                    modifier = Modifier.weight(1f)
                )
                RetainedMiniMetricTile(
                    label = "En Poder Admin",
                    amount = snapshot.reclaimedHeldByAdminAmount,
                    count = snapshot.reclaimedHeldByAdminCount,
                    accent = BurnishedGold,
                    modifier = Modifier.weight(1f)
                )
            }

            // Optional per-admin breakdown (up to top 3)
            if (snapshot.reclaimedRetainedByAdminBreakdown.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "DESGLOSE POR ADMINISTRADOR",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            letterSpacing = 0.4.sp
                        )
                        val visibleAdmins = snapshot.reclaimedRetainedByAdminBreakdown.take(3)
                        visibleAdmins.forEach { adminRow ->
                            RetainedByAdminRow(summary = adminRow)
                        }
                        val remaining = snapshot.reclaimedRetainedByAdminBreakdown.size - visibleAdmins.size
                        if (remaining > 0) {
                            Text(
                                text = "+$remaining administrador(es) más en el detalle",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ImperialTeal
                            )
                        }
                    }
                }
            }

            // Reversal pending alert or pending seller payment info strip
            if (hasReversalPending) {
                Surface(
                    color = RiskRedContainer.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Gavel,
                            contentDescription = "Solicitudes de reversión pendientes",
                            tint = RiskRed,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = boldAmountsAndCounts(
                                text = "${snapshot.reclaimedReversalRequestedCount} premio(s) (${formatNetCurrency("C$", snapshot.reclaimedReversalRequestedAmount)}) esperando autorización de reversión de Gerencia/Dueño.",
                                fontWeight = FontWeight.Black,
                                highlightColor = DeepInkText
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = DeepInkText
                        )
                    }
                }
            } else if (snapshot.reclaimedPendingSellerPaymentCount > 0) {
                Surface(
                    color = RiskAmberContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = "Premios requeridos pendientes de pago por vendedor",
                            tint = BurnishedGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = boldAmountsAndCounts(
                                text = "Además: ${snapshot.reclaimedPendingSellerPaymentCount} premio(s) (${formatNetCurrency("C$", snapshot.reclaimedPendingSellerPaymentAmount)}) facturado(s) al vendedor aún por cobrar.",
                                fontWeight = FontWeight.Black,
                                highlightColor = DeepInkText
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepInkText
                        )
                    }
                }
            }

            // Action Buttons (min 48.dp touch target)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onOpenDetailDialog,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("caja_dash_retained_view_detail_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = "Ver detalle de premios retenidos",
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Ver detalle", fontWeight = FontWeight.Bold, maxLines = 1)
                }
                FilledTonalButton(
                    onClick = onOpenCajaManagement,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = ImperialTeal.copy(alpha = 0.16f),
                        contentColor = ImperialTeal
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("caja_dash_retained_manage_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = "Gestionar premios retenidos en Caja",
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Ir a Caja (C$)", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun RetainedMiniMetricTile(
    label: String,
    amount: Double,
    count: Int,
    accent: Color,
    highlight: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (highlight) {
            RiskRedContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
        },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = if (highlight) 0.55f else 0.25f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatNetCurrency("C$", amount),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$count bol.",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun RetainedByAdminRow(
    summary: CajaRetainedPrizeByAdminSummary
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
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(ImperialTeal.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = ImperialTeal,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = summary.adminName,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "Caja: ${formatNetCurrency("C$", summary.totalRetainedInCajaAmount)} (${summary.totalRetainedInCajaCount})",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 11.sp
                ),
                color = ImperialTeal
            )
            if (summary.heldByAdminPendingCajaCount > 0) {
                Text(
                    text = "Admin: ${formatNetCurrency("C$", summary.heldByAdminPendingCajaAmount)} (${summary.heldByAdminPendingCajaCount})",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp
                    ),
                    color = BurnishedGold
                )
            }
        }
    }
}

/**
 * Interactive detail popup listing every unpaid winning prize from collected draws
 * currently retained in Caja or still held by an Administrator.
 */
@Composable
fun CajaRetainedAdminPrizesDialog(
    snapshot: CajaDashboardSnapshot,
    timeZone: TimeZone,
    onInspectTicket: (ReclaimedPendingPrizeEntity) -> Unit,
    onOpenCajaManagement: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf("ALL") }

    val allActiveItems = remember(snapshot) {
        (snapshot.reclaimedRetainedInCajaItems + snapshot.reclaimedHeldByAdminItems)
            .sortedByDescending { it.updatedAt }
    }
    val filteredItems = remember(allActiveItems, selectedFilter) {
        when (selectedFilter) {
            "CAJA" -> allActiveItems.filter { it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA }
            "REVERSAL" -> allActiveItems.filter { it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA }
            "ADMIN" -> allActiveItems.filter {
                it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN ||
                    it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC ||
                    it.statusEnum == ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM
            }
            else -> allActiveItems
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_dash_retained_detail_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.LockClock,
                    contentDescription = "Premios retenidos al administrador",
                    tint = ImperialTeal,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "Premios Retenidos a Admins",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Sorteos cobrados con premios no pagados requeridos al vendedor",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Split summary header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = ImperialTeal.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.35f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = "Retenido en Caja (${snapshot.reclaimedRetainedInCajaCount})",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Bold,
                                color = ImperialTeal
                            )
                            Text(
                                text = formatNetCurrency("C$", snapshot.reclaimedRetainedInCajaAmount),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Black
                                ),
                                color = ImperialTeal
                            )
                        }
                    }
                    Surface(
                        color = BurnishedGoldContainer.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, BurnishedGold.copy(alpha = 0.4f)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Text(
                                text = "En Poder Admin (${snapshot.reclaimedHeldByAdminCount})",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText
                            )
                            Text(
                                text = formatNetCurrency("C$", snapshot.reclaimedHeldByAdminAmount),
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Black
                                ),
                                color = DeepInkText
                            )
                        }
                    }
                }

                // Filter chips
                val filters = listOf(
                    "ALL" to "Todos (${allActiveItems.size})",
                    "CAJA" to "En Caja (${snapshot.reclaimedHeldInCajaDirectCount})",
                    "REVERSAL" to "Solic. Rev. (${snapshot.reclaimedReversalRequestedCount})",
                    "ADMIN" to "En Admin (${snapshot.reclaimedHeldByAdminCount})"
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(filters, key = { it.first }) { (code, label) ->
                        FilterChip(
                            selected = selectedFilter == code,
                            onClick = { selectedFilter = code },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selectedFilter == code) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("caja_dash_retained_filter_$code")
                        )
                    }
                }

                if (filteredItems.isEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = RiskGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "No hay premios retenidos en esta categoría.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    ) {
                        items(filteredItems, key = { it.id }) { prize ->
                            RetainedPrizeDetailCard(
                                prize = prize,
                                timeZone = timeZone,
                                onClick = { onInspectTicket(prize) }
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onOpenCajaManagement,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("caja_dash_retained_dialog_manage_btn")
            ) {
                Text("Gestionar en Caja")
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("caja_dash_retained_dialog_close_btn")
            ) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
private fun RetainedPrizeDetailCard(
    prize: ReclaimedPendingPrizeEntity,
    timeZone: TimeZone,
    onClick: () -> Unit
) {
    val (accent, badgeLabel) = when (prize.statusEnum) {
        ReclaimedPrizeCustodyStatus.HELD_BY_CAJA -> ImperialTeal to "EN CAJA"
        ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA -> RiskRed to "SOLIC. REVERSIÓN"
        ReclaimedPrizeCustodyStatus.HELD_BY_ADMIN -> BurnishedGold to "EN ADMIN"
        ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC -> RiskGreen to "AUTORIZ. → ADMIN"
        ReclaimedPrizeCustodyStatus.RETURN_INVOICE_PENDING_SELLER_CONFIRM -> InfoBlue to "DEV. POR CONFIRMAR"
        ReclaimedPrizeCustodyStatus.PENDING_SELLER_PAYMENT -> RiskAmber to "PEND. VENDEDOR"
        else -> MaterialTheme.colorScheme.onSurfaceVariant to prize.statusEnum.labelEs
    }
    val dateLabel = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply {
        this.timeZone = timeZone
    }.format(Date(prize.updatedAt))

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_dash_retained_item_${prize.shortFolio}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = accent,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = prize.winningNumber,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Black
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = prize.shortFolio,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = formatNetCurrency("C$", prize.prizeAmount),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Black
                    ),
                    color = accent
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = "${prize.drawName} (${prize.drawDateDisplay}) • ${prize.boothName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Admin: ${prize.adminName} • Vendedor: ${prize.sellerName} • Fact.: ${prize.sourceInvoiceFolio}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
