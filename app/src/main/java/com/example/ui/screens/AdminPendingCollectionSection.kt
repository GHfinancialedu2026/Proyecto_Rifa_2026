package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.ActiveDrawSalesSummaryItem
import com.example.data.repository.AdminPendingCollectionDashboard
import com.example.data.repository.PendingBoothCollectionRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.boothAccentColor
import com.example.ui.components.formatMoney
import com.example.ui.theme.*

/**
 * Administrator Recaudaciones -> "Pendiente de cobro" section:
 * 1) Total money to collect across all booths with finished uncollected draws (Sales - Prizes).
 * 2) Total live sales across all currently active (open) draws.
 * 3) Ordered list: Nombre Puesto — Total a Recaudar — Estado (Finalizado).
 */
fun LazyListScope.adminPendingCollectionItems(
    dashboard: AdminPendingCollectionDashboard,
    sortByHighestAmount: Boolean,
    onToggleSortMode: (Boolean) -> Unit,
    onSelectBoothToCollect: (PendingBoothCollectionRow) -> Unit
) {
    item(key = "pending_collection_header") {
        SectionHeader(
            title = "Pendiente de cobro",
            subtitle = "Dinero en manos de vendedores de sorteos finalizados sin cobrar y ventas en sorteos activos."
        )
    }

    // 1. Hero KPI Card: Total money to collect from finished uncollected draws
    item(key = "pending_collection_finished_hero") {
        PendingFinishedTotalHeroCard(dashboard = dashboard)
    }

    // 2. Highlight Card: Total sales of currently active draws
    item(key = "pending_collection_active_sales_card") {
        ActiveDrawsSalesSummaryCard(
            totalActiveSales = dashboard.totalActiveDrawsSales,
            activeDraws = dashboard.activeDrawsBreakdown
        )
    }

    // 3. List Header + Sort Chips
    item(key = "pending_collection_list_controls") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Puestos con Sorteos Finalizados (${dashboard.boothsWithPendingCount})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MidnightNavy,
                    modifier = Modifier.weight(1f)
                )
                if (dashboard.pendingBoothRows.size > 1) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = sortByHighestAmount,
                            onClick = { onToggleSortMode(true) },
                            label = { Text("Mayor monto", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("pending_collection_sort_amount")
                        )
                        FilterChip(
                            selected = !sortByHighestAmount,
                            onClick = { onToggleSortMode(false) },
                            label = { Text("A-Z", style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("pending_collection_sort_name")
                        )
                    }
                }
            }

            if (dashboard.pendingBoothRows.isNotEmpty()) {
                // Structured table column header: Nombre Puesto | Total a Recaudar | Estado
                Surface(
                    color = MidnightNavy.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "NOMBRE PUESTO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MidnightNavy,
                            modifier = Modifier.weight(1.35f)
                        )
                        Text(
                            text = "TOTAL RECAUDAR",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MidnightNavy,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "ESTADO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MidnightNavy,
                            textAlign = TextAlign.End,
                            modifier = Modifier.width(86.dp)
                        )
                    }
                }
            }
        }
    }

    // 4. Empty State or Ordered Booth Rows
    if (dashboard.pendingBoothRows.isEmpty()) {
        item(key = "pending_collection_empty_state") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = RiskGreenContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pending_collection_empty_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = RiskGreen.copy(alpha = 0.16f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = "Sin cobros pendientes",
                                tint = RiskGreen
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Sin sorteos finalizados pendientes de cobro",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = DeepInkText
                        )
                        Text(
                            text = "Todos tus puestos tienen sus sorteos finalizados cobrados al día.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    } else {
        val orderedRows = if (sortByHighestAmount) {
            dashboard.pendingBoothRows
        } else {
            dashboard.pendingBoothRows.sortedBy { it.boothName.lowercase() }
        }

        itemsIndexed(
            items = orderedRows,
            key = { _, row -> "pending_booth_row_${row.boothId}" }
        ) { index, row ->
            PendingBoothCollectionListRow(
                row = row,
                boothAccent = boothAccentColor(row.boothId, index),
                onClick = { onSelectBoothToCollect(row) }
            )
        }

        // 5. Consolidated Grand Total Footer Card
        item(key = "pending_collection_grand_total_footer") {
            val totalColor = if (dashboard.totalFinishedToCollect >= 0.0) ImperialTeal else RiskRed
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MidnightNavy.copy(alpha = 0.06f),
                border = BorderStroke(1.2.dp, MidnightNavy.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pending_collection_footer_total")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TOTAL GENERAL A RECAUDAR",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MidnightNavy
                        )
                        Text(
                            text = "${dashboard.boothsWithPendingCount} puesto(s) • ${dashboard.totalFinishedDrawsCount} sorteo(s) finalizados",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = formatMoney(dashboard.totalFinishedToCollect),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = totalColor
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingFinishedTotalHeroCard(
    dashboard: AdminPendingCollectionDashboard
) {
    val heroBrush = Brush.linearGradient(
        colors = listOf(MidnightNavy, ImperialTeal)
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 4.dp,
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pending_collection_finished_total_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroBrush)
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = "Total pendiente de cobro",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "TOTAL PENDIENTE DE COBRO",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                            Text(
                                text = "Sorteos finalizados (Ventas − Premios)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = "${dashboard.boothsWithPendingCount} puesto(s)",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = formatMoney(dashboard.totalFinishedToCollect),
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = if (dashboard.totalFinishedToCollect < -0.005) Color(0xFFFFB4AB) else Color.White,
                    modifier = Modifier.testTag("pending_collection_finished_total_value")
                )

                HorizontalDivider(color = Color.White.copy(alpha = 0.18f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroMetricPill(
                        label = "Ventas Finalizadas",
                        value = formatMoney(dashboard.totalFinishedSales),
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricPill(
                        label = "Premios Finalizados",
                        value = "-${formatMoney(dashboard.totalFinishedPrizes)}",
                        modifier = Modifier.weight(1f)
                    )
                    HeroMetricPill(
                        label = "Sorteos",
                        value = "${dashboard.totalFinishedDrawsCount}",
                        modifier = Modifier.width(74.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroMetricPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color.White.copy(alpha = 0.12f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ActiveDrawsSalesSummaryCard(
    totalActiveSales: Double,
    activeDraws: List<ActiveDrawSalesSummaryItem>
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RiskAmberContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.3.dp, BurnishedGold.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("pending_collection_active_draws_card")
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
                        shape = CircleShape,
                        color = BurnishedGold.copy(alpha = 0.22f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = "Ventas en sorteos activos",
                                tint = MidnightNavy,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Ventas en Sorteos Activos",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MidnightNavy
                        )
                        Text(
                            text = if (activeDraws.isEmpty()) {
                                "Sin ventas registradas en sorteos abiertos en este momento"
                            } else {
                                "${activeDraws.size} sorteo(s) aún abiertos en venta"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepInkText.copy(alpha = 0.78f)
                        )
                    }
                }

                Text(
                    text = formatMoney(totalActiveSales),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = MidnightNavy,
                    modifier = Modifier.testTag("pending_collection_active_sales_value")
                )
            }

            if (activeDraws.isNotEmpty()) {
                HorizontalDivider(color = BurnishedGold.copy(alpha = 0.35f))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    activeDraws.forEach { item ->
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
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(item.drawColorHex))
                                )
                                Column {
                                    Text(
                                        text = item.drawName,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepInkText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Cierre ${item.cutoffTime} • ${item.boothsSellingCount} puesto(s) • ${item.ticketsCount} jugada(s)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = DeepInkText.copy(alpha = 0.72f)
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.75f)
                            ) {
                                Text(
                                    text = formatMoney(item.totalSales),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MidnightNavy,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PendingBoothCollectionListRow(
    row: PendingBoothCollectionRow,
    boothAccent: Color,
    onClick: () -> Unit
) {
    val amountColor = when {
        row.totalToCollect < -0.005 -> RiskRed
        row.totalToCollect > 0.005 -> ImperialTeal
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("pending_collection_booth_row_${row.boothId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Column 1: Nombre Puesto (+ seller / draw count subtitle)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1.35f)
                ) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(34.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(boothAccent)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = row.boothName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = DeepInkText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${row.sellerDisplayName} • ${row.pendingFinishedDrawsCount} sorteo(s)",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Column 2: Total a Recaudar (Ventas - Premios)
                Text(
                    text = formatMoney(row.totalToCollect),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = amountColor,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )

                // Column 3: Estado (Finalizado)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ImperialTeal.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.4f)),
                    modifier = Modifier.width(86.dp)
                ) {
                    Text(
                        text = row.statusLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = ImperialTeal,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)
                    )
                }
            }

            // Transparent breakdown strip: Ventas - Premios (+ optional Active draw indicator / Open invoice badge)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ventas: ${formatMoney(row.finishedUncollectedSales)}  •  Premios: -${formatMoney(row.finishedUncollectedPrizes)}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (row.activeDrawsSales > 0.005) {
                    Text(
                        text = "Activo: ${formatMoney(row.activeDrawsSales)}",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = BurnishedGold
                    )
                } else if (row.hasOpenInvoice) {
                    Text(
                        text = "Factura abierta",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MidnightNavy
                    )
                }
            }
        }
    }
}
