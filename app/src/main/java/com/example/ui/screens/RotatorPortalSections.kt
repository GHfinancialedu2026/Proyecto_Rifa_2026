package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import com.example.data.local.*
import com.example.data.repository.*
import com.example.ui.components.SectionHeader
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

// =========================================================================
// 1. MOVIMIENTOS TAB (Draws, Sales, Booths, Dates, Prizes Paid, Voids)
// =========================================================================

@Composable
fun RotatorMovimientosTab(
    workspace: RotatorCollectionWorkspace,
    timeZone: TimeZone
) {
    var searchQuery by remember { mutableStateOf("") }
    var viewMode by remember { mutableStateOf("DRAWS") } // DRAWS | LOG
    var typeFilter by remember { mutableStateOf("ALL") } // ALL | SALE | PRIZE_PAYOUT | TICKET_VOID
    var selectedBoothFilter by remember { mutableStateOf<String?>(null) }

    val timeFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    val allDraws = remember(workspace.pendingDrawRows, workspace.activeOpenDrawRows, workspace.collectedDrawRows) {
        (workspace.pendingDrawRows + workspace.activeOpenDrawRows + workspace.collectedDrawRows).sortedWith(
            compareByDescending<RotatorCollectionDrawRow> { it.dateKey }
                .thenBy { it.cutoffTime }
                .thenBy { it.drawName.lowercase(Locale.US) }
        )
    }

    val filteredDraws = remember(allDraws, searchQuery, selectedBoothFilter) {
        val q = searchQuery.trim().lowercase(Locale.US)
        allDraws.filter { row ->
            val matchBooth = selectedBoothFilter == null || row.boothName == selectedBoothFilter
            val matchQuery = q.isBlank() ||
                row.drawName.lowercase(Locale.US).contains(q) ||
                row.boothName.lowercase(Locale.US).contains(q) ||
                row.displayDate.contains(q) ||
                row.collectedFolio.lowercase(Locale.US).contains(q)
            matchBooth && matchQuery
        }
    }

    val filteredMovements = remember(workspace.allMovements, searchQuery, typeFilter, selectedBoothFilter) {
        val q = searchQuery.trim().lowercase(Locale.US)
        workspace.allMovements.filter { m ->
            val matchType = when (typeFilter) {
                "SALE" -> m.type == RotatorActivityType.SALE
                "PRIZE_PAYOUT" -> m.type == RotatorActivityType.PRIZE_PAYOUT
                "TICKET_VOID" -> m.type == RotatorActivityType.TICKET_VOID
                else -> true
            }
            val matchBooth = selectedBoothFilter == null || m.drawName.contains(selectedBoothFilter!!, ignoreCase = true)
            val matchQuery = q.isBlank() ||
                m.drawName.lowercase(Locale.US).contains(q) ||
                m.folioShort.lowercase(Locale.US).contains(q) ||
                m.summary.lowercase(Locale.US).contains(q) ||
                m.detailNote.lowercase(Locale.US).contains(q)
            matchType && matchBooth && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("rotator_movimientos_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "Detalle de Movimientos",
                subtitle = "Sorteos operados, ventas por puesto, fechas y premios pagados."
            )
        }

        // Historical KPI summary strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RotatorMiniMetricCard(
                    label = "Ventas Totales",
                    value = formatMoney(workspace.totalHistoricalSales),
                    accentColor = ImperialTeal,
                    modifier = Modifier.weight(1f)
                )
                RotatorMiniMetricCard(
                    label = "Premios Pagados",
                    value = formatMoney(workspace.totalHistoricalPrizesPaid),
                    accentColor = RiskRed,
                    modifier = Modifier.weight(1f)
                )
                RotatorMiniMetricCard(
                    label = "Sorteos",
                    value = "${allDraws.size}",
                    accentColor = MidnightNavy,
                    modifier = Modifier.weight(0.75f)
                )
            }
        }

        // Search + View Switcher
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Buscar por sorteo, puesto, fecha o folio") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Buscar") },
                trailingIcon = {
                    if (searchQuery.isNotBlank()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpiar búsqueda")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rotator_movimientos_search")
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = viewMode == "DRAWS",
                    onClick = { viewMode = "DRAWS" },
                    label = { Text("Por Sorteo (${filteredDraws.size})") },
                    leadingIcon = { Icon(Icons.Default.ViewList, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rotator_mov_mode_draws")
                )
                FilterChip(
                    selected = viewMode == "LOG",
                    onClick = { viewMode = "LOG" },
                    label = { Text("Bitácora (${filteredMovements.size})") },
                    leadingIcon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("rotator_mov_mode_log")
                )
            }
        }

        if (workspace.coveredBoothNames.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedBoothFilter == null,
                        onClick = { selectedBoothFilter = null },
                        label = { Text("Todos los puestos") }
                    )
                    workspace.coveredBoothNames.forEach { bName ->
                        FilterChip(
                            selected = selectedBoothFilter == bName,
                            onClick = { selectedBoothFilter = if (selectedBoothFilter == bName) null else bName },
                            label = { Text(bName) }
                        )
                    }
                }
            }
        }

        if (viewMode == "LOG") {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "Todos",
                        "SALE" to "Ventas",
                        "PRIZE_PAYOUT" to "Premios Pagados",
                        "TICKET_VOID" to "Eliminados"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = typeFilter == key,
                            onClick = { typeFilter = key },
                            label = { Text(label) }
                        )
                    }
                }
            }

            if (filteredMovements.isEmpty()) {
                item {
                    RotatorEmptyStateCard(
                        icon = Icons.Default.ReceiptLong,
                        title = "Sin movimientos registrados",
                        subtitle = "Aquí aparecerán tus ventas, premios pagados y boletos anulados."
                    )
                }
            } else {
                items(filteredMovements, key = { it.id }) { mov ->
                    val (badgeBg, badgeFg, typeLabel) = when (mov.type) {
                        RotatorActivityType.SALE -> Triple(RiskGreenContainer, RiskGreen, "VENTA")
                        RotatorActivityType.PRIZE_PAYOUT -> Triple(RiskRedContainer, RiskRed, "PREMIO PAGADO")
                        RotatorActivityType.TICKET_VOID -> Triple(RiskAmberContainer, DeepInkText, "ANULADO")
                    }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = typeLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = badgeFg,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = "#${mov.folioShort} • ${timeFmt.format(Date(mov.timestamp))}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = mov.drawName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (mov.type == RotatorActivityType.PRIZE_PAYOUT) {
                                        "-${formatMoney(mov.amount)}"
                                    } else {
                                        formatMoney(mov.amount)
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = badgeFg
                                )
                            }
                            Text(
                                text = mov.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = mov.detailNote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            if (filteredDraws.isEmpty()) {
                item {
                    RotatorEmptyStateCard(
                        icon = Icons.Default.EventNote,
                        title = "Sin sorteos vendidos todavía",
                        subtitle = "Cuando vendas boletos o pagues premios en un puesto asignado, verás el desglose completo aquí."
                    )
                }
            } else {
                items(filteredDraws, key = { it.rowKey }) { row ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            1.dp,
                            if (row.isPendingCollection) RiskAmber.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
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
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(Color(row.drawColorHex))
                                    )
                                    Column {
                                        Text(
                                            text = "${row.drawName}${if (row.cutoffTime.isNotBlank()) " (${row.cutoffTime})" else ""}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${row.displayDate} • ${row.boothName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(
                                    color = when {
                                        !row.isDrawFinished -> MaterialTheme.colorScheme.secondaryContainer
                                        row.isPendingCollection -> RiskAmberContainer
                                        else -> RiskGreenContainer
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text(
                                        text = when {
                                            !row.isDrawFinished -> "En curso"
                                            row.isPendingCollection -> "En Caja"
                                            else -> "Facturado"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            !row.isDrawFinished -> MaterialTheme.colorScheme.onSecondaryContainer
                                            row.isPendingCollection -> DeepInkText
                                            else -> RiskGreen
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Ventas (${row.ticketCount} bol.): ${formatMoney(row.totalSales)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = ImperialTeal,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Prm. Pag.: -${formatMoney(row.totalPrizesPaid)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (row.totalPrizesPaid > 0.0) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (!row.winningNumber.isNullOrBlank()) "Ganador: N° ${row.winningNumber}" else "Sin número ganador aún",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Neto: ${formatMoney(row.netCash)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = if (row.netCash < -0.005) RiskRed else MidnightNavy
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 2. CONTABILIDAD / CAJA TAB (Cash in Hand + Pay Required Invoices)
// =========================================================================

@Composable
fun RotatorContabilidadTab(
    workspace: RotatorCollectionWorkspace,
    onPayRequiredInvoice: (RotatorCashCollectionEntity) -> Unit,
    onSubmitCajaPayment: () -> Unit,
    onViewInvoiceReceipt: (RotatorCashCollectionEntity) -> Unit,
    onPrintLivePendingReport: (Context) -> Unit,
    timeZone: TimeZone
) {
    val context = LocalContext.current
    val timeFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val isNegative = workspace.pendingNetToCollect < -0.005

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("rotator_contabilidad_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Mi Contabilidad y Caja",
                subtitle = "Control del efectivo disponible para entregar al Administrador y pago de facturas requeridas."
            )
        }

        // Hero Caja Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MidnightNavy),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rotator_caja_hero_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "EFECTIVO EN CAJA (SORTEOS TERMINADOS)",
                                style = MaterialTheme.typography.labelSmall,
                                color = BurnishedGoldLight,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isNegative) {
                                    "-${formatMoney(abs(workspace.pendingNetToCollect))}"
                                } else {
                                    formatMoney(workspace.pendingNetToCollect)
                                },
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = if (isNegative) RiskRedContainer else Color.White
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(
                                    text = "Admin Asignado",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                                Text(
                                    text = workspace.adminName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = Color.White.copy(alpha = 0.16f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Ventas terminadas", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
                            Text(
                                text = formatMoney(workspace.pendingTotalSales),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = RiskGreenContainer
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Premios pagados", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
                            Text(
                                text = "-${formatMoney(workspace.pendingTotalPrizesPaid)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = RiskRedContainer
                            )
                        }
                    }

                    if (workspace.isCommissionRotator) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Comisión automática (${"%.1f".format(Locale.US, workspace.rotatorCommissionPct)}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = BurnishedGoldLight,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "-${formatMoney(workspace.pendingCommissionDeduction)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = BurnishedGoldLight
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onSubmitCajaPayment,
                            enabled = workspace.hasPendingCashToCollect,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BurnishedGold,
                                contentColor = MidnightNavy
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("rotator_submit_caja_payment_btn")
                        ) {
                            Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pagar Caja / Descuentos", fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        OutlinedButton(
                            onClick = { onPrintLivePendingReport(context) },
                            enabled = workspace.hasPendingCashToCollect,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("rotator_print_live_caja_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = "Imprimir estado de caja", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        if (workspace.activeOpenDrawRows.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rotator_caja_active_open_draws_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Schedule,
                            contentDescription = "Sorteos en curso",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${workspace.activeOpenDrawRows.size} sorteo(s) activo(s) en curso (${formatMoney(workspace.activeOpenTotalSales)})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = "Solo se factura efectivo de sorteos ya terminados. Al finalizar pasarán automáticamente a tu caja cobrable.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }

        // Priority section: Invoices required by Admin awaiting Rotator payment
        if (workspace.awaitingRotatorPaymentInvoices.isNotEmpty()) {
            item {
                Text(
                    text = "Facturas Requeridas por el Administrador (${workspace.awaitingRotatorPaymentInvoices.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = RiskRed
                )
            }
            items(workspace.awaitingRotatorPaymentInvoices, key = { "req_${it.id}" }) { inv ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = RiskAmberContainer.copy(alpha = 0.45f)),
                    border = BorderStroke(1.5.dp, RiskAmber),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rotator_required_invoice_card_${inv.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    text = "Requerida por ${inv.adminName} • ${timeFmt.format(Date(inv.createdAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatMoney(inv.netCollectedAmount),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = DeepInkText
                            )
                        }
                        Text(
                            text = "${inv.includedDrawsCount} sorteo(s) • Puesto(s): ${inv.boothNamesSummary.ifBlank { "—" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepInkText
                        )
                        if (inv.commissionDeductionAmount > 0.005) {
                            Text(
                                text = "Comisión automática aplicada (${"%.1f".format(Locale.US, inv.commissionPct)}%): -${formatMoney(inv.commissionDeductionAmount)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (inv.notes.contains("Pago revocado", ignoreCase = true)) {
                            Surface(
                                color = RiskRedContainer.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = "Pago revocado",
                                        tint = RiskRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = inv.notes,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskRed
                                    )
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onPayRequiredInvoice(inv) },
                                colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("rotator_pay_invoice_btn_${inv.id}")
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Pagar / Descuentos", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = { onViewInvoiceReceipt(inv) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Detalle")
                            }
                        }
                    }
                }
            }
        }

        // Sent payments awaiting Admin confirmation
        if (workspace.awaitingAdminConfirmInvoices.isNotEmpty()) {
            item {
                Text(
                    text = "Pagos Enviados (Pendientes de Confirmación Admin)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = ImperialTeal
                )
            }
            items(workspace.awaitingAdminConfirmInvoices, key = { "sent_${it.id}" }) { inv ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = ImperialTeal.copy(alpha = 0.08f)),
                    border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onViewInvoiceReceipt(inv) }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = inv.collectionFolio,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = MidnightNavy
                            )
                            Text(
                                text = "Enviado a ${inv.adminName} • ${inv.rotatorPaidAt?.let { timeFmt.format(Date(it)) } ?: ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (inv.rotatorExpenseDiscountTotal > 0.005 || inv.rotatorModifiedDeliveryAmount != null) {
                                val tags = buildList {
                                    if (inv.rotatorExpenseDiscountTotal > 0.005) {
                                        add("Desc: -${formatMoney(inv.rotatorExpenseDiscountTotal)}")
                                    }
                                    if (inv.rotatorModifiedDeliveryAmount != null) {
                                        add("Entrega ajustada")
                                    }
                                }.joinToString(" • ")
                                Text(
                                    text = tags,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = ImperialTeal,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatMoney(inv.netCollectedAmount),
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
                                color = ImperialTeal
                            )
                            Text(
                                text = "Por confirmar",
                                style = MaterialTheme.typography.labelSmall,
                                color = ImperialTeal,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Breakdown of draws currently sitting in live Caja
        item {
            Text(
                text = "Desglose de Sorteos en Caja Actual (${workspace.pendingDrawRows.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MidnightNavy
            )
        }
        if (workspace.pendingDrawRows.isEmpty()) {
            item {
                RotatorEmptyStateCard(
                    icon = Icons.Default.Verified,
                    title = "Caja al día",
                    subtitle = "No tienes efectivo pendiente por liquidar en este momento."
                )
            }
        } else {
            items(workspace.pendingDrawRows, key = { "caja_${it.rowKey}" }) { d ->
                Card(
                    shape = RoundedCornerShape(10.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${d.drawName} • ${d.boothName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${d.displayDate} • ${d.ticketCount} bol. • Vta ${formatMoney(d.totalSales)} • Prm -${formatMoney(d.totalPrizesPaid)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatMoney(d.netCash),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (d.netCash < -0.005) RiskRed else RiskGreen
                        )
                    }
                }
            }
        }
    }
}

// =========================================================================
// 3. FACTURACIÓN TAB (Paid vs Pending Invoices History)
// =========================================================================

@Composable
fun RotatorFacturacionTab(
    workspace: RotatorCollectionWorkspace,
    onPayRequiredInvoice: (RotatorCashCollectionEntity) -> Unit,
    onViewInvoiceReceipt: (RotatorCashCollectionEntity) -> Unit,
    onPrintInvoiceReceipt: (Context, RotatorCashCollectionEntity) -> Unit,
    timeZone: TimeZone
) {
    val context = LocalContext.current
    var filterTab by remember { mutableStateOf("ALL") } // ALL | PENDING | PAID
    val timeFmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    val filteredInvoices = remember(workspace.pastCollections, filterTab) {
        when (filterTab) {
            "PENDING" -> workspace.pendingPaymentInvoices
            "PAID" -> workspace.paidInvoices
            else -> workspace.pastCollections
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("rotator_facturacion_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "Facturación al Administrador",
                subtitle = "Historial de facturas pagadas y facturas pendientes por liquidar."
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RotatorMiniMetricCard(
                    label = "Pendiente (${workspace.pendingPaymentInvoices.size})",
                    value = formatMoney(workspace.totalPendingInvoicesAmount),
                    accentColor = RiskAmber,
                    modifier = Modifier.weight(1f)
                )
                RotatorMiniMetricCard(
                    label = "Pagadas (${workspace.paidInvoices.size})",
                    value = formatMoney(workspace.totalPaidInvoicesAmount),
                    accentColor = RiskGreen,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = filterTab == "ALL",
                    onClick = { filterTab = "ALL" },
                    label = { Text("Todas (${workspace.pastCollections.size})") },
                    modifier = Modifier.testTag("rotator_fact_filter_all")
                )
                FilterChip(
                    selected = filterTab == "PENDING",
                    onClick = { filterTab = "PENDING" },
                    label = { Text("Pendientes (${workspace.pendingPaymentInvoices.size})") },
                    modifier = Modifier.testTag("rotator_fact_filter_pending")
                )
                FilterChip(
                    selected = filterTab == "PAID",
                    onClick = { filterTab = "PAID" },
                    label = { Text("Pagadas (${workspace.paidInvoices.size})") },
                    modifier = Modifier.testTag("rotator_fact_filter_paid")
                )
            }
        }

        if (filteredInvoices.isEmpty()) {
            item {
                RotatorEmptyStateCard(
                    icon = Icons.Default.Description,
                    title = "Sin facturas en esta vista",
                    subtitle = "Las facturas emitidas por tu Administrador y tus pagos entregados aparecerán aquí con su comprobante."
                )
            }
        } else {
            items(filteredInvoices, key = { it.id }) { inv ->
                val (statusBg, statusFg) = when (inv.collectionStatusEnum) {
                    RotatorCollectionStatus.PAID -> RiskGreenContainer to RiskGreen
                    RotatorCollectionStatus.PAYMENT_SENT_PENDING_CONFIRM -> ImperialTeal.copy(alpha = 0.14f) to ImperialTeal
                    RotatorCollectionStatus.PENDING_ROTATOR_PAYMENT -> RiskAmberContainer to DeepInkText
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.dp,
                        if (inv.isPendingRotatorPayment) RiskAmber else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rotator_invoice_item_${inv.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = inv.collectionFolio,
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MidnightNavy
                                )
                                Text(
                                    text = "${timeFmt.format(Date(inv.createdAt))} • Admin: ${inv.adminName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(color = statusBg, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = inv.collectionStatusEnum.shortLabelEs,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = "${inv.includedDrawsCount} sorteo(s) • Puesto(s): ${inv.boothNamesSummary.ifBlank { "—" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Ventas: ${formatMoney(inv.totalSales)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ImperialTeal
                            )
                            Text(
                                text = "Premios: -${formatMoney(inv.totalPrizesPaid)}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = RiskRed
                            )
                            Text(
                                text = if (inv.netCollectedAmount < -0.005) {
                                    "-${formatMoney(abs(inv.netCollectedAmount))}"
                                } else {
                                    formatMoney(inv.netCollectedAmount)
                                },
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = if (inv.netCollectedAmount < -0.005) RiskRed else MidnightNavy
                            )
                        }

                        if (inv.commissionDeductionAmount > 0.005 || inv.rotatorExpenseDiscountTotal > 0.005 || inv.rotatorModifiedDeliveryAmount != null) {
                            val deductionSummary = buildList {
                                if (inv.commissionDeductionAmount > 0.005) {
                                    add("Comisión (${"%.1f".format(Locale.US, inv.commissionPct)}%): -${formatMoney(inv.commissionDeductionAmount)}")
                                }
                                if (inv.rotatorExpenseDiscountTotal > 0.005) {
                                    add("Descuentos: -${formatMoney(inv.rotatorExpenseDiscountTotal)}")
                                }
                                if (inv.rotatorModifiedDeliveryAmount != null) {
                                    add("Entrega modificada")
                                }
                            }.joinToString(" • ")
                            Text(
                                text = deductionSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = ImperialTeal,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (inv.isPendingRotatorPayment) {
                                Button(
                                    onClick = { onPayRequiredInvoice(inv) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Text("Pagar Factura", fontWeight = FontWeight.Bold)
                                }
                            }
                            OutlinedButton(
                                onClick = { onViewInvoiceReceipt(inv) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Detalle")
                            }
                            OutlinedButton(
                                onClick = { onPrintInvoiceReceipt(context, inv) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Print, contentDescription = "Imprimir factura", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 4. GANANCIAS TAB (Commission / Rate Earnings by Draw + Date Interval Search)
// =========================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RotatorGananciasTab(
    rotator: UserEntity,
    tenantId: String,
    tickets: List<TicketSaleEntity>,
    winningNumberSales: List<WinningNumberSaleEntity>,
    booths: List<BoothEntity>,
    draws: List<DrawEntity>,
    assignments: List<RotatorBoothAssignmentEntity>,
    nonWorkedShifts: List<SellerNonWorkedShiftEntity>,
    serverNowMillis: Long,
    timeZone: TimeZone
) {
    var preset by remember { mutableStateOf(RotatorDateRangePreset.LAST_30_DAYS) }
    var customStartKey by remember {
        mutableStateOf(RotatorPortalEngine.shiftDaysKey(serverNowMillis, -14, timeZone))
    }
    var customEndKey by remember {
        mutableStateOf(RotatorPortalEngine.dayKeyOf(serverNowMillis, timeZone))
    }
    var selectedBoothId by remember { mutableStateOf<String?>(null) }
    var pickingDateTarget by remember { mutableStateOf<String?>(null) } // "START" | "END"

    val report = remember(
        rotator, tenantId, tickets, winningNumberSales, booths, draws, assignments, nonWorkedShifts,
        preset, customStartKey, customEndKey, selectedBoothId, serverNowMillis / 30_000L, timeZone.id
    ) {
        RotatorPortalEngine.buildRotatorEarningsReport(
            rotator = rotator,
            tenantId = tenantId,
            tickets = tickets,
            winningNumberSales = winningNumberSales,
            booths = booths,
            draws = draws,
            assignments = assignments,
            nonWorkedShifts = nonWorkedShifts,
            preset = preset,
            customStartDateKey = customStartKey,
            customEndDateKey = customEndKey,
            boothIdFilter = selectedBoothId,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    if (pickingDateTarget != null) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = serverNowMillis)
        DatePickerDialog(
            onDismissRequest = { pickingDateTarget = null },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            val pickedKey = RotatorPortalEngine.dayKeyOf(utcMillis, TimeZone.getTimeZone("UTC"))
                            if (pickingDateTarget == "START") {
                                customStartKey = pickedKey
                                if (customEndKey < pickedKey) customEndKey = pickedKey
                            } else {
                                customEndKey = pickedKey
                                if (customStartKey > pickedKey) customStartKey = pickedKey
                            }
                            preset = RotatorDateRangePreset.CUSTOM
                        }
                        pickingDateTarget = null
                    }
                ) { Text("Aplicar") }
            },
            dismissButton = {
                TextButton(onClick = { pickingDateTarget = null }) { Text("Cancelar") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("rotator_ganancias_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionHeader(
                title = "Ganancias por Sorteo Vendido",
                subtitle = if (report.compensationType == CompensationType.PERCENTAGE) {
                    "Régimen por Comisión (${"%.1f".format(Locale.US, report.commissionPercentage)}% sobre tus ventas). Filtra por intervalo de fecha."
                } else {
                    "Régimen de Tarifa / Salario Fijo. Consulta tus sorteos cubiertos y pagos por intervalo de fecha."
                }
            )
        }

        // Date interval presets
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RotatorDateRangePreset.entries.forEach { p ->
                    FilterChip(
                        selected = preset == p,
                        onClick = { preset = p },
                        label = { Text(p.labelEs) },
                        modifier = Modifier.testTag("rotator_earnings_preset_${p.name.lowercase(Locale.US)}")
                    )
                }
            }
        }

        // Custom date pickers row
        if (preset == RotatorDateRangePreset.CUSTOM) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { pickingDateTarget = "START" },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("rotator_earnings_start_date_btn")
                    ) {
                        Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Desde: ${RotatorPortalEngine.displayDateKey(customStartKey)}", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { pickingDateTarget = "END" },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("rotator_earnings_end_date_btn")
                    ) {
                        Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Hasta: ${RotatorPortalEngine.displayDateKey(customEndKey)}", maxLines = 1)
                    }
                }
            }
        }

        // Booth filter chips if more than 1 booth
        if (report.availableBooths.size > 1) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = selectedBoothId == null,
                        onClick = { selectedBoothId = null },
                        label = { Text("Todos los puestos") }
                    )
                    report.availableBooths.forEach { (bId, bName) ->
                        FilterChip(
                            selected = selectedBoothId == bId,
                            onClick = { selectedBoothId = if (selectedBoothId == bId) null else bId },
                            label = { Text(bName) }
                        )
                    }
                }
            }
        }

        // Hero Earnings Summary Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = RiskGreenContainer.copy(alpha = 0.55f)),
                border = BorderStroke(1.5.dp, RiskGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rotator_earnings_summary_card")
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (report.compensationType == CompensationType.PERCENTAGE) {
                                    "GANANCIA POR COMISIÓN (${"%.1f".format(Locale.US, report.commissionPercentage)}%)"
                                } else {
                                    "GANANCIA POR TURNOS CUBIERTOS"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskGreen
                            )
                            Text(
                                text = formatMoney(report.totalEarnedAmount),
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = DeepInkText
                            )
                        }
                        Surface(
                            color = MidnightNavy,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${report.totalDrawsCount} sorteos",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Text(
                        text = "Período: ${report.rangeLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = DeepInkText.copy(alpha = 0.8f)
                    )
                    HorizontalDivider(color = RiskGreen.copy(alpha = 0.3f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Total Vendido: ${formatMoney(report.totalSales)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = ImperialTeal
                        )
                        Text(
                            text = "Boletos: ${report.totalTicketsCount}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = DeepInkText
                        )
                    }
                }
            }
        }

        if (report.rows.isEmpty()) {
            item {
                RotatorEmptyStateCard(
                    icon = Icons.Default.TrendingUp,
                    title = "Sin ventas en este intervalo",
                    subtitle = "Prueba ampliar el rango de fechas o seleccionar 'Todo' para consultar tus ganancias históricas."
                )
            }
        } else {
            items(report.rows, key = { it.rowKey }) { row ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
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
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(row.drawColorHex))
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "${row.drawName}${if (row.cutoffTime.isNotBlank()) " (${row.cutoffTime})" else ""}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${row.displayDate} • ${row.boothName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Venta: ${formatMoney(row.totalSales)} (${row.ticketCount} bol.) • ${row.calculationLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ImperialTeal
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = formatMoney(row.earnedAmount),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = RiskGreen
                            )
                            Text(
                                text = "Ganancia",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// =========================================================================
// 5. CALENDARIO TAB (Monthly Grid + Assigned Dates, Booths & Shifts)
// =========================================================================

@Composable
fun RotatorCalendarioTab(
    rotatorId: String,
    assignments: List<RotatorBoothAssignmentEntity>,
    booths: List<BoothEntity>,
    draws: List<DrawEntity>,
    users: List<UserEntity>,
    serverNowMillis: Long,
    timeZone: TimeZone
) {
    val initialCal = remember(serverNowMillis, timeZone.id) {
        Calendar.getInstance(timeZone).apply { timeInMillis = serverNowMillis }
    }
    var displayYear by remember { mutableIntStateOf(initialCal.get(Calendar.YEAR)) }
    var displayMonth by remember { mutableIntStateOf(initialCal.get(Calendar.MONTH)) }
    var selectedDateKey by remember {
        mutableStateOf(RotatorPortalEngine.dayKeyOf(serverNowMillis, timeZone))
    }

    val snapshot = remember(
        rotatorId, displayYear, displayMonth, assignments, booths, draws, users, serverNowMillis / 60_000L, timeZone.id
    ) {
        RotatorPortalEngine.buildRotatorCalendarMonth(
            rotatorId = rotatorId,
            year = displayYear,
            monthZeroBased = displayMonth,
            assignments = assignments,
            booths = booths,
            draws = draws,
            users = users,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    }

    val selectedDayCell = remember(snapshot, selectedDateKey) {
        snapshot.dayCells.firstOrNull { it.dateKey == selectedDateKey }
    }

    fun shiftMonth(delta: Int) {
        val c = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, delta)
        }
        displayYear = c.get(Calendar.YEAR)
        displayMonth = c.get(Calendar.MONTH)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("rotator_calendario_list"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Calendario de Asignaciones",
                subtitle = "Consulta qué fechas, puestos y turnos te asignó el Administrador para cubrir al vendedor titular."
            )
        }

        // Monthly Calendar Card
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.2.dp, MidnightNavy.copy(alpha = 0.25f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rotator_calendar_grid_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Month navigation header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { shiftMonth(-1) },
                            modifier = Modifier.testTag("rotator_cal_prev_month")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Mes anterior")
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = snapshot.monthTitleEs,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MidnightNavy
                            )
                            Text(
                                text = "${snapshot.activeTodayCount} activo(s) hoy • ${snapshot.upcomingCount} próximo(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = ImperialTeal
                            )
                        }
                        IconButton(
                            onClick = { shiftMonth(1) },
                            modifier = Modifier.testTag("rotator_cal_next_month")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Mes siguiente")
                        }
                    }

                    // Weekday headers (L M X J V S D)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("L", "M", "X", "J", "V", "S", "D").forEach { wd ->
                            Text(
                                text = wd,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Calendar weeks
                    snapshot.dayCells.chunked(7).forEach { week ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            week.forEach { cell ->
                                if (cell.dayOfMonth == null || cell.dateKey == null) {
                                    Spacer(modifier = Modifier.weight(1f).height(44.dp))
                                } else {
                                    val isSelected = cell.dateKey == selectedDateKey
                                    val cellBg = when {
                                        isSelected -> MidnightNavy
                                        cell.hasActiveNow -> RiskGreenContainer
                                        cell.hasUpcoming -> ImperialTeal.copy(alpha = 0.16f)
                                        cell.hasAssignments -> MaterialTheme.colorScheme.surfaceVariant
                                        else -> Color.Transparent
                                    }
                                    val dayFg = when {
                                        isSelected -> Color.White
                                        cell.hasActiveNow -> RiskGreen
                                        cell.isToday -> ImperialTeal
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    val dotColor = when {
                                        cell.hasActiveNow -> if (isSelected) BurnishedGoldLight else RiskGreen
                                        cell.hasUpcoming -> if (isSelected) BurnishedGoldLight else ImperialTeal
                                        cell.hasAssignments -> if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                                        else -> Color.Transparent
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(cellBg)
                                            .then(
                                                if (cell.isToday && !isSelected) {
                                                    Modifier.background(Color.Transparent)
                                                } else Modifier
                                            )
                                            .clickable { selectedDateKey = cell.dateKey }
                                            .testTag("rotator_cal_day_${cell.dateKey}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = "${cell.dayOfMonth}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = if (cell.isToday || cell.hasAssignments || isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                                color = dayFg
                                            )
                                            if (cell.hasAssignments) {
                                                Spacer(Modifier.height(2.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .size(6.dp)
                                                        .clip(CircleShape)
                                                        .background(dotColor)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CalendarLegendChip("Activo hoy", RiskGreen)
                        CalendarLegendChip("Próximo", ImperialTeal)
                        CalendarLegendChip("Finalizado", MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Selected Day Assignment Preview
        item {
            val dayLabel = RotatorPortalEngine.displayDateKey(selectedDateKey)
            val dayAssignments = selectedDayCell?.assignments.orEmpty()
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = ImperialTeal.copy(alpha = 0.08f)),
                border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Turnos para el $dayLabel",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MidnightNavy
                    )
                    if (dayAssignments.isEmpty()) {
                        Text(
                            text = "No tienes asignaciones programadas para esta fecha.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        dayAssignments.forEach { a ->
                            Text(
                                text = "• ${a.boothName}${if (a.boothLocation.isNotBlank()) " (${a.boothLocation})" else ""} — Cubrir a ${a.replacedSellerName}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText
                            )
                            Text(
                                text = "  Turnos/Sorteos: ${a.drawsSummaryLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ImperialTeal
                            )
                        }
                    }
                }
            }
        }

        // Full Assignment Agenda
        item {
            Text(
                text = "Agenda Completa de Asignaciones (${snapshot.allAssignments.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MidnightNavy
            )
        }

        if (snapshot.allAssignments.isEmpty()) {
            item {
                RotatorEmptyStateCard(
                    icon = Icons.Default.CalendarMonth,
                    title = "Sin asignaciones registradas",
                    subtitle = "Cuando el Administrador te asigne un puesto y turno, aparecerá aquí y marcado en tu calendario."
                )
            }
        } else {
            items(snapshot.allAssignments, key = { it.assignmentId }) { item ->
                val (badgeBg, badgeFg) = when (item.status) {
                    RotatorAssignmentTimelineStatus.ACTIVE_NOW -> RiskGreenContainer to RiskGreen
                    RotatorAssignmentTimelineStatus.UPCOMING -> ImperialTeal.copy(alpha = 0.14f) to ImperialTeal
                    RotatorAssignmentTimelineStatus.COMPLETED -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
                    RotatorAssignmentTimelineStatus.REVOKED -> RiskRedContainer to RiskRed
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        1.2.dp,
                        if (item.status == RotatorAssignmentTimelineStatus.ACTIVE_NOW) RiskGreen else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Storefront, contentDescription = null, tint = MidnightNavy, modifier = Modifier.size(18.dp))
                                Text(
                                    text = item.boothName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    text = item.status.labelEs,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        if (item.boothLocation.isNotBlank()) {
                            Text(
                                text = "Ubicación: ${item.boothLocation}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Fechas: ${item.startDisplayDate} al ${item.endDisplayDate}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MidnightNavy
                            )
                            if (item.ratePerDraw > 0.0) {
                                Text(
                                    text = "${formatMoney(item.ratePerDraw)}/sorteo",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = RiskGreen
                                )
                            }
                        }

                        Text(
                            text = "Cubre a: ${item.replacedSellerName} • Asignó: ${item.adminName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Turnos / Sorteos: ${item.drawsSummaryLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepInkText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }

                        if (item.notes.isNotBlank()) {
                            Text(
                                text = "Nota: ${item.notes}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarLegendChip(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun RotatorMiniMetricCard(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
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
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun RotatorEmptyStateCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
