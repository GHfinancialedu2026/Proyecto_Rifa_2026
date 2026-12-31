package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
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
import com.example.data.local.CajaAdminInvoiceEntity
import com.example.data.local.CajaAdminInvoiceStatus
import com.example.data.local.CompensationType
import com.example.data.repository.CajaAdminOverview
import com.example.ui.components.CompactFilterPill
import com.example.ui.components.CompactSearchField
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Caja Department -> Administrator Billing & Dual-Verification section.
 * Supports both Commission (%) and Fixed-Pay Administrators with full accounting metrics,
 * optional unpaid tickets & active loan deduction toggles, uncollected finished draws balance,
 * active draws sales, and 3-step dual-verification invoicing.
 */
fun LazyListScope.cajaAdminCollectionItems(
    overviews: List<CajaAdminOverview>,
    selectedAdminId: String?,
    onSelectAdmin: (String) -> Unit,
    typeFilter: String, // "ALL", "COMMISSION", "FIXED"
    onTypeFilterChange: (String) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    pendingCajaConfirmInvoices: List<CajaAdminInvoiceEntity>,
    onOpenDiscountsScreen: (CajaAdminOverview) -> Unit,
    onGenerateInvoice: (
        overview: CajaAdminOverview,
        includeReclaimed: Boolean,
        includeLoan: Boolean,
        sendImmediately: Boolean,
        adjustment: Double,
        notes: String
    ) -> Unit,
    onSendInvoiceToAdmin: (CajaAdminInvoiceEntity) -> Unit,
    onRequestConfirmInvoiceInCaja: (CajaAdminInvoiceEntity) -> Unit,
    onRequestDeleteInvoice: (CajaAdminInvoiceEntity) -> Unit,
    onOpenInvoicesMenu: (String?) -> Unit,
    timeZone: TimeZone
) {
    val filteredOverviews = overviews.filter { ov ->
        val matchesType = when (typeFilter) {
            "COMMISSION" -> ov.isCommissionAdmin
            "FIXED" -> !ov.isCommissionAdmin
            else -> true
        }
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val matchesSearch = q.isBlank() ||
            ov.admin.fullName.lowercase(Locale.ROOT).contains(q) ||
            ov.admin.username.lowercase(Locale.ROOT).contains(q)
        matchesType && matchesSearch
    }

    val activeOverview = filteredOverviews.firstOrNull { it.admin.id == selectedAdminId }
        ?: filteredOverviews.firstOrNull()

    // 1. Priority banner when an Admin has validated an invoice awaiting Caja final receipt confirmation
    if (pendingCajaConfirmInvoices.isNotEmpty()) {
        item(key = "caja_admin_pending_confirm_banner") {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = RiskGreen.copy(alpha = 0.12f)),
                border = BorderStroke(1.5.dp, RiskGreen),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("caja_admin_pending_confirm_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, tint = RiskGreen)
                        Text(
                            text = "${pendingCajaConfirmInvoices.size} Factura(s) Validadas por Admin — Confirmar Recibo en Caja",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskGreen
                        )
                    }
                    pendingCajaConfirmInvoices.forEach { inv ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "${inv.invoiceFolio} • ${inv.adminName}",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Total validado: ${formatMoney(inv.finalTotalRequiredByCaja)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = RiskGreen,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                                Button(
                                    onClick = { onRequestConfirmInvoiceInCaja(inv) },
                                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("caja_banner_confirm_inv_${inv.id}")
                                ) {
                                    Text("Confirmar", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 2. Compact Filter Bar (Admin Type + Search)
    item(key = "caja_admin_filters_card") {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val commCount = overviews.count { it.isCommissionAdmin }
                    val fixedCount = overviews.count { !it.isCommissionAdmin }
                    CompactFilterPill(
                        label = "Todos (${overviews.size})",
                        selected = typeFilter == "ALL",
                        onClick = { onTypeFilterChange("ALL") },
                        modifier = Modifier.testTag("caja_admin_filter_ALL")
                    )
                    CompactFilterPill(
                        label = "Comisión ($commCount)",
                        selected = typeFilter == "COMMISSION",
                        onClick = { onTypeFilterChange("COMMISSION") },
                        modifier = Modifier.testTag("caja_admin_filter_COMMISSION")
                    )
                    CompactFilterPill(
                        label = "Pago Fijo ($fixedCount)",
                        selected = typeFilter == "FIXED",
                        onClick = { onTypeFilterChange("FIXED") },
                        modifier = Modifier.testTag("caja_admin_filter_FIXED")
                    )
                }
                CompactSearchField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = "Buscar administrador por nombre o usuario",
                    inputTestTag = "caja_admin_search_input"
                )
            }
        }
    }

    if (filteredOverviews.isEmpty()) {
        item(key = "caja_admin_empty") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "No se encontraron administradores para el filtro seleccionado.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(20.dp)
                )
            }
        }
        return
    }

    // 3. Horizontal Admin Selector Carousel
    item(key = "caja_admin_selector_carousel") {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(filteredOverviews, key = { it.admin.id }) { ov ->
                val isSelected = ov.admin.id == activeOverview?.admin?.id
                val accent = if (ov.isCommissionAdmin) ImperialTeal else MaterialTheme.colorScheme.primary
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .width(210.dp)
                        .clickable { onSelectAdmin(ov.admin.id) }
                        .testTag("caja_admin_chip_${ov.admin.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = accent.copy(alpha = 0.18f)
                            ) {
                                Text(
                                    text = if (ov.isCommissionAdmin) "Comisión %" else "Pago Fijo",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (ov.activeOpenCajaInvoice != null) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = RiskAmber.copy(alpha = 0.2f)
                                ) {
                                    Text(
                                        text = "Fact. Abierta",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskAmber,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = ov.admin.fullName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${ov.boothsCount} puestos • ${ov.collectedDrawsCount} sort. cobr.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatMoney(ov.baseNetToCajaWithoutReclaimedOrLoan),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (ov.baseNetToCajaWithoutReclaimedOrLoan > 0.005) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    // 4. Complete Selected Admin Dashboard & Billing Panel
    if (activeOverview != null) {
        item(key = "caja_admin_detail_panel_${activeOverview.admin.id}") {
            CajaSelectedAdminDetailCard(
                overview = activeOverview,
                timeZone = timeZone,
                onOpenDiscountsScreen = { onOpenDiscountsScreen(activeOverview) },
                onGenerateInvoice = onGenerateInvoice,
                onSendInvoiceToAdmin = onSendInvoiceToAdmin,
                onRequestConfirmInvoiceInCaja = onRequestConfirmInvoiceInCaja,
                onRequestDeleteInvoice = onRequestDeleteInvoice,
                onOpenInvoicesMenu = onOpenInvoicesMenu
            )
        }
    }
}

@Composable
private fun CajaSelectedAdminDetailCard(
    overview: CajaAdminOverview,
    timeZone: TimeZone,
    onOpenDiscountsScreen: () -> Unit,
    onGenerateInvoice: (CajaAdminOverview, Boolean, Boolean, Boolean, Double, String) -> Unit,
    onSendInvoiceToAdmin: (CajaAdminInvoiceEntity) -> Unit,
    onRequestConfirmInvoiceInCaja: (CajaAdminInvoiceEntity) -> Unit,
    onRequestDeleteInvoice: (CajaAdminInvoiceEntity) -> Unit,
    onOpenInvoicesMenu: (String?) -> Unit
) {
    var includeReclaimedPrizes by remember(overview.admin.id) {
        mutableStateOf(overview.reclaimedPrizesTotalAmount > 0.005)
    }
    var includeAdminLoan by remember(overview.admin.id) {
        mutableStateOf(overview.dueAdminLoanSummary != null)
    }
    var cajaNotes by remember(overview.admin.id) { mutableStateOf("") }

    val computedTotal = overview.computeFinalTotalRequired(
        includeReclaimedPrizes = includeReclaimedPrizes,
        includeAdminLoan = includeAdminLoan,
        cajaAdjustment = 0.0
    )

    val dateTimeFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Card A: Admin Identity & Structure
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("caja_admin_overview_card")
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = overview.admin.fullName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "@${overview.admin.username} • ${overview.compensationLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (overview.isCommissionAdmin) ImperialTeal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = if (overview.isCommissionAdmin) "Comisión %" else "Pago Fijo",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (overview.isCommissionAdmin) ImperialTeal else MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }

                // Structure KPIs (Puestos, Vendedores Comisión, Vendedores Pago Fijo)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MiniStatBox("Puestos", "${overview.boothsCount}", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    MiniStatBox("Vend. Comisión", "${overview.commissionSellersCount}", ImperialTeal, Modifier.weight(1f))
                    MiniStatBox("Vend. Pago Fijo", "${overview.fixedSellersCount}", RiskAmber, Modifier.weight(1f))
                }

                HorizontalDivider()

                // Collected Sales & Prizes pending delivery to Caja
                Text(
                    text = "SORTEOS COBRADOS PENDIENTES DE ENTREGAR A CAJA (${overview.collectedDrawsCount} sorteos • ${overview.pendingCollectionInvoices.size} cobros)",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )

                MetricLine("Total Venta Cobrada", formatMoney(overview.collectedSalesTotal), ImperialTeal)
                MetricLine("(-) Total Premios Cobrados", "-${formatMoney(overview.collectedPrizesTotal)}", RiskRed)

                if (overview.isCommissionAdmin) {
                    MetricLine(
                        "(-) Comisión por Venta Admin (${"%.1f".format(Locale.US, overview.adminCommissionPct)}%)",
                        "-${formatMoney(overview.adminCommissionAmount)}",
                        RiskRed
                    )
                    MetricLine(
                        "(-) Comisión Total Vendedores por Comisión",
                        "-${formatMoney(overview.commissionSellersTotalAmount)}",
                        RiskRed
                    )
                    MetricLine(
                        "(-) Comisión Total Gastos Operativos (${"%.1f".format(Locale.US, overview.operationalExpensePct)}%)",
                        "-${formatMoney(overview.operationalExpenseCommissionAmount)}",
                        RiskRed
                    )
                    if (overview.verifiedUnsettledDiscountsTotal > 0.005) {
                        MetricLine(
                            "Descuentos Verificados por Caja (informativo)",
                            formatMoney(overview.verifiedUnsettledDiscountsTotal),
                            RiskGreen
                        )
                    }
                } else {
                    MetricLine(
                        "(-) Comisión Total Vendedores por Comisión",
                        "-${formatMoney(overview.commissionSellersTotalAmount)}",
                        RiskRed
                    )
                    MetricLine(
                        "(-) Descuentos Verificados por Caja",
                        "-${formatMoney(overview.verifiedUnsettledDiscountsTotal)}",
                        RiskRed
                    )
                    if (overview.fixedSalarySellerDiscountsTotal > 0.005) {
                        MetricLine(
                            "(-) Otros Descuentos Vendedores Pago Fijo",
                            "-${formatMoney(overview.fixedSalarySellerDiscountsTotal)}",
                            RiskRed
                        )
                    }
                }

                // Discounts summary & popup access (shown always for Fixed-Pay, and for Commission if any exist)
                if (!overview.isCommissionAdmin || overview.totalManagedDiscountsCount > 0) {
                    val totalCount = overview.totalManagedDiscountsCount
                    val totalAmt = overview.totalManagedDiscountsAmount
                    val verifiedCount = overview.approvedUnsettledDiscounts.size
                    val verifiedAmt = overview.approvedUnsettledTotal
                    val unverifiedCount = overview.unapprovedPendingDiscounts.size
                    val unverifiedAmt = overview.unapprovedPendingTotal
                    val deletedCount = overview.deletedDiscountsHistory.size
                    val deletedAmt = overview.deletedDiscountsTotal

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RiskAmber.copy(alpha = 0.08f),
                        border = BorderStroke(1.25.dp, RiskAmber.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_admin_discounts_summary_panel")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Descuentos Pendientes por Validar",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = "Total descuentos: $totalCount (${formatMoney(totalAmt)})",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                FilledTonalButton(
                                    onClick = onOpenDiscountsScreen,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("caja_admin_open_op_discounts_btn")
                                ) {
                                    Icon(Icons.Default.Discount, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Ver Descuentos", fontWeight = FontWeight.Bold)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                DiscountPanelCounterBox(
                                    label = "Verificados",
                                    count = verifiedCount,
                                    amount = verifiedAmt,
                                    accent = RiskGreen,
                                    modifier = Modifier.weight(1f)
                                )
                                DiscountPanelCounterBox(
                                    label = "Sin verificar",
                                    count = unverifiedCount,
                                    amount = unverifiedAmt,
                                    accent = RiskAmber,
                                    modifier = Modifier.weight(1f)
                                )
                                DiscountPanelCounterBox(
                                    label = "Eliminados",
                                    count = deletedCount,
                                    amount = deletedAmt,
                                    accent = RiskRed,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider()
                MetricLine(
                    "Subtotal Base para Depto. de Caja",
                    formatMoney(overview.baseNetToCajaWithoutReclaimedOrLoan),
                    MaterialTheme.colorScheme.onSurface,
                    bold = true
                )

                // Optional Reclaimed Unpaid Winning Tickets Toggle
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Tickets No Pagados Requeridos a Vendedores (${overview.reclaimedPrizesHeldByAdmin.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Monto en poder del Admin: ${formatMoney(overview.reclaimedPrizesTotalAmount)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = ImperialTeal,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (includeReclaimedPrizes) "Se suma a la factura" else "Excluido de esta factura",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = includeReclaimedPrizes,
                            enabled = overview.reclaimedPrizesTotalAmount > 0.005 && overview.activeOpenCajaInvoice == null,
                            onCheckedChange = { includeReclaimedPrizes = it },
                            modifier = Modifier.testTag("caja_admin_toggle_reclaimed_prizes")
                        )
                    }
                }

                // Active Admin Loan Due Today or Overdue
                val dueLoan = overview.dueAdminLoanSummary
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (dueLoan != null) RiskRed.copy(alpha = 0.09f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = if (dueLoan != null) BorderStroke(1.dp, RiskRed.copy(alpha = 0.4f)) else null,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = "Cuota de Préstamo Activo del Administrador",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            if (dueLoan != null) {
                                Text(
                                    text = "${formatMoney(dueLoan.amount)} • ${dueLoan.detailSummary}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = RiskRed,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = if (dueLoan.isOverdue) "VENCIDA (vence ${dueLoan.dueDateLabel})" else "VENCE HOY (${dueLoan.dueDateLabel})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskRed
                                )
                            } else {
                                Text(
                                    text = "Sin cuotas vencidas ni para el día actual.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (dueLoan != null) {
                            Switch(
                                checked = includeAdminLoan,
                                enabled = overview.activeOpenCajaInvoice == null,
                                onCheckedChange = { includeAdminLoan = it },
                                modifier = Modifier.testTag("caja_admin_toggle_loan_deduction")
                            )
                        }
                    }
                }

                // Informative Monitoring Panel: Uncollected Finished Balance & Active Draws Sales
                val isPositiveUncollected = overview.uncollectedFinishedBalance >= 0.0
                val balanceAccent = if (isPositiveUncollected) RiskGreen else RiskRed
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ImperialTeal.copy(alpha = 0.09f),
                    border = BorderStroke(2.dp, ImperialTeal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_admin_cash_control_panel")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            color = ImperialTeal,
                            contentColor = Color.White,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = "Control de efectivo en puestos",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "CONTROL DE EFECTIVO EN PUESTOS (INFORMATIVO)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.2.dp, balanceAccent.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    MetricLine(
                                        "Balance Sorteos Finalizados NO Cobrados (${overview.uncollectedFinishedDrawsCount})",
                                        formatMoney(overview.uncollectedFinishedBalance),
                                        balanceAccent,
                                        bold = true
                                    )
                                    Text(
                                        text = "Incluye deducción de premios y descuentos por comisión (vendedores y administrador).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = ImperialTeal.copy(alpha = 0.08f),
                                            border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.35f)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                                Text(
                                                    text = "Ventas",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ImperialTeal
                                                )
                                                Text(
                                                    text = formatMoney(overview.uncollectedFinishedSalesTotal),
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.ExtraBold
                                                    ),
                                                    color = ImperialTeal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = RiskRed.copy(alpha = 0.08f),
                                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.35f)),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                                                Text(
                                                    text = "(-) Premios",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = RiskRed
                                                )
                                                Text(
                                                    text = "-${formatMoney(overview.uncollectedFinishedPrizesTotal)}",
                                                    style = MaterialTheme.typography.labelMedium.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontWeight = FontWeight.ExtraBold
                                                    ),
                                                    color = RiskRed,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }

                                    // Commission Discounts Breakdown (Commission Sellers + Commission Admin)
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = RiskAmber.copy(alpha = 0.09f),
                                        border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.45f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("caja_admin_uncollected_commissions_box")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = "DESCUENTOS POR COMISIÓN (SORTEOS NO COBRADOS)",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = RiskAmber
                                            )
                                            MetricLine(
                                                "(-) Vendedores por Comisión",
                                                "-${formatMoney(overview.uncollectedFinishedSellerCommissionTotal)}",
                                                RiskRed
                                            )
                                            if (overview.isCommissionAdmin) {
                                                val totalAdminPct = overview.admin.commissionPct.coerceIn(0.0, 100.0) +
                                                    overview.admin.operationalExpensePct.coerceIn(0.0, 100.0)
                                                MetricLine(
                                                    "(-) Admin por Comisión (${"%.1f".format(Locale.US, totalAdminPct)}%)",
                                                    "-${formatMoney(overview.uncollectedFinishedAdminCommissionTotal)}",
                                                    RiskRed
                                                )
                                                if (overview.admin.operationalExpensePct > 0.005) {
                                                    Text(
                                                        text = "Venta ${"%.1f".format(Locale.US, overview.admin.commissionPct)}%: -${formatMoney(overview.uncollectedFinishedAdminCommissionAmount)}  •  G. Op. ${"%.1f".format(Locale.US, overview.admin.operationalExpensePct)}%: -${formatMoney(overview.uncollectedFinishedAdminOpExpenseAmount)}",
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = JetBrainsMonoFontFamily
                                                        ),
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            } else {
                                                MetricLine(
                                                    "(-) Admin por Comisión (Pago Fijo)",
                                                    formatMoney(0.0),
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(
                                thickness = 1.dp,
                                color = ImperialTeal.copy(alpha = 0.35f)
                            )

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.2.dp, ImperialTeal.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    MetricLine(
                                        "Venta Total en Sorteos Activos (${overview.activeDrawsCount})",
                                        formatMoney(overview.activeDrawsSalesTotal),
                                        ImperialTeal,
                                        bold = true
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card B: Active Open Invoice OR Generate New Invoice Panel
        val openInvoice = overview.activeOpenCajaInvoice
        if (openInvoice != null) {
            CajaActiveOpenInvoiceCard(
                invoice = openInvoice,
                formattedCreated = dateTimeFmt.format(Date(openInvoice.createdAt)),
                onSendToAdmin = { onSendInvoiceToAdmin(openInvoice) },
                onConfirmInCaja = { onRequestConfirmInvoiceInCaja(openInvoice) },
                onDeleteInvoice = { onRequestDeleteInvoice(openInvoice) },
                onOpenInvoicesMenu = { onOpenInvoicesMenu(openInvoice.adminId) }
            )
        } else {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("caja_admin_generate_invoice_card")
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
                        Text(
                            text = "TOTAL A FACTURAR AL ADMIN",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = formatMoney(computedTotal),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = RiskGreen
                        )
                    }

                    OutlinedTextField(
                        value = cajaNotes,
                        onValueChange = { cajaNotes = it },
                        singleLine = true,
                        label = { Text("Observación Caja") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_admin_notes_input")
                    )

                    val canBill = overview.hasBillablePendingCash || computedTotal > 0.005
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = canBill,
                            onClick = {
                                onGenerateInvoice(
                                    overview,
                                    includeReclaimedPrizes,
                                    includeAdminLoan,
                                    false,
                                    0.0,
                                    cajaNotes
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("caja_admin_generate_only_btn")
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Generar", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            enabled = canBill,
                            onClick = {
                                onGenerateInvoice(
                                    overview,
                                    includeReclaimedPrizes,
                                    includeAdminLoan,
                                    true,
                                    0.0,
                                    cajaNotes
                                )
                            },
                            modifier = Modifier
                                .weight(1.35f)
                                .heightIn(min = 48.dp)
                                .testTag("caja_admin_generate_and_send_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Generar y Enviar", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!canBill) {
                        Text(
                            text = "Este administrador no tiene efectivo cobrado, tickets no pagados ni cuotas vencidas pendientes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Compact shortcut to centralized Facturas menu (invoice details live strictly there)
        Surface(
            onClick = { onOpenInvoicesMenu(overview.admin.id) },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("caja_go_to_invoices_menu_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Ver facturas en menú Facturas",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Detalle, impresión y eliminación agrupadas por categoría y administrador",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Ir a menú Facturas",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun CajaActiveOpenInvoiceCard(
    invoice: CajaAdminInvoiceEntity,
    formattedCreated: String,
    onSendToAdmin: () -> Unit,
    onConfirmInCaja: () -> Unit,
    onDeleteInvoice: () -> Unit,
    onOpenInvoicesMenu: () -> Unit
) {
    val statusColor = when (invoice.statusEnum) {
        CajaAdminInvoiceStatus.ADMIN_CONFIRMED_PENDING_CAJA -> RiskGreen
        CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA -> RiskRed
        CajaAdminInvoiceStatus.SENT_TO_ADMIN -> RiskAmber
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = statusColor.copy(alpha = 0.08f)),
        border = BorderStroke(1.5.dp, statusColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_active_open_invoice_card")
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FACTURA ACTIVA ${invoice.invoiceFolio}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = statusColor
                    )
                    Text(
                        text = invoice.statusEnum.labelEs,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Creada: $formattedCreated",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = formatMoney(invoice.finalTotalRequiredByCaja),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = statusColor
                )
            }

            // Dual-verification progress chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VerificationStepChip("1. Enviada", invoice.sentToAdminAt != null, Modifier.weight(1f))
                VerificationStepChip("2. Admin OK", invoice.adminValidatedAt != null, Modifier.weight(1f))
                VerificationStepChip("3. Caja OK", invoice.cajaConfirmedAt != null, Modifier.weight(1f))
            }

            // Primary workflow button
            when (invoice.statusEnum) {
                CajaAdminInvoiceStatus.GENERATED_PENDING_SEND -> {
                    Button(
                        onClick = onSendToAdmin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("caja_send_invoice_to_admin_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Enviar Factura al Admin para Validar", fontWeight = FontWeight.Bold)
                    }
                }
                CajaAdminInvoiceStatus.SENT_TO_ADMIN -> {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = RiskAmber.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Esperando validación de información y entrega por parte de ${invoice.adminName}.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = RiskAmber,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
                CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA -> {
                    Button(
                        onClick = onOpenInvoicesMenu,
                        colors = ButtonDefaults.buttonColors(containerColor = RiskRed, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("caja_review_discount_changes_btn")
                    ) {
                        Icon(Icons.Default.Discount, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Verificar Cambios de Descuento y Reenviar", fontWeight = FontWeight.Bold)
                    }
                }
                CajaAdminInvoiceStatus.ADMIN_CONFIRMED_PENDING_CAJA -> {
                    Button(
                        onClick = onConfirmInCaja,
                        colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("caja_confirm_receipt_btn")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Confirmar Recibo en Caja y Cancelar Factura", fontWeight = FontWeight.Bold)
                    }
                }
                CajaAdminInvoiceStatus.PAID_CONFIRMED,
                CajaAdminInvoiceStatus.DELETED -> Unit
            }

            // Secondary actions: Jump to Facturas menu + Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenInvoicesMenu,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("caja_open_invoice_go_facturas_btn")
                ) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ver en Facturas", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onDeleteInvoice,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                    border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("caja_open_invoice_delete_btn")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Eliminar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Reusable Administrator-side verification panel so an Administrator sees incoming
 * Caja invoices, can inspect/print the receipt, and validate information to advance
 * the dual-verification handover.
 */
@Composable
fun AdminCajaPendingInvoicesSection(
    invoices: List<CajaAdminInvoiceEntity>,
    timeZone: TimeZone,
    onViewOrPrintInvoice: (CajaAdminInvoiceEntity) -> Unit,
    onValidateInvoice: (CajaAdminInvoiceEntity, String) -> Unit
) {
    val actionable = remember(invoices) {
        invoices.filter {
            it.statusEnum == CajaAdminInvoiceStatus.SENT_TO_ADMIN ||
                it.statusEnum == CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA ||
                it.statusEnum == CajaAdminInvoiceStatus.ADMIN_CONFIRMED_PENDING_CAJA
        }
    }
    if (actionable.isEmpty()) return

    var validatingInvoice by remember { mutableStateOf<CajaAdminInvoiceEntity?>(null) }
    var validationNote by remember { mutableStateOf("") }
    val dateTimeFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)),
        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_incoming_caja_invoices_panel")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = "FACTURAS DEL DEPARTAMENTO DE CAJA (${actionable.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Verifique la información, imprima su comprobante y valide la entrega.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            actionable.forEach { inv ->
                val needsValidation = inv.statusEnum == CajaAdminInvoiceStatus.SENT_TO_ADMIN
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (needsValidation) RiskAmber else RiskGreen),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = inv.invoiceFolio,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = inv.statusEnum.labelEs,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (needsValidation) RiskAmber else RiskGreen
                                )
                                Text(
                                    text = "Emitida: ${dateTimeFmt.format(Date(inv.createdAt))} por ${inv.createdByName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = formatMoney(inv.finalTotalRequiredByCaja),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = RiskGreen
                            )
                        }

                        Text(
                            text = "Ventas: ${formatMoney(inv.collectedSalesTotal)} • Premios: ${formatMoney(inv.collectedPrizesTotal)} • Sorteos: ${inv.includedDrawsCount}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val needsValidation = inv.statusEnum == CajaAdminInvoiceStatus.SENT_TO_ADMIN
                        val pendingCajaReview = inv.statusEnum == CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onViewOrPrintInvoice(inv) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_caja_inv_print_${inv.id}")
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                val canProposeDiscount = needsValidation && inv.adminCompEnum == CompensationType.FIXED
                                Text(if (canProposeDiscount) "Abrir / Descuento" else "Ver / Imprimir")
                            }
                            if (needsValidation) {
                                Button(
                                    onClick = {
                                        validatingInvoice = inv
                                        validationNote = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_caja_inv_validate_${inv.id}")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Pagar Factura", fontWeight = FontWeight.Bold)
                                }
                            } else if (pendingCajaReview) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = RiskAmber.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                        Text(
                                            text = "Esperando Caja",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = RiskAmber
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

    val target = validatingInvoice
    if (target != null) {
        AlertDialog(
            onDismissRequest = { validatingInvoice = null },
            title = { Text("Validar Factura de Caja", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Confirma que los datos de la factura ${target.invoiceFolio} por ${formatMoney(target.finalTotalRequiredByCaja)} son correctos y que entrega el efectivo al Departamento de Caja.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = validationNote,
                        onValueChange = { validationNote = it },
                        label = { Text("Nota de conformidad (opcional)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_validate_caja_inv_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onValidateInvoice(target, validationNote)
                        validatingInvoice = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                    modifier = Modifier.testTag("admin_validate_caja_inv_confirm_btn")
                ) {
                    Text("Confirmar Validación")
                }
            },
            dismissButton = {
                TextButton(onClick = { validatingInvoice = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun VerificationStepChip(label: String, done: Boolean, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (done) RiskGreen.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(1.dp, if (done) RiskGreen else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.Schedule,
                contentDescription = null,
                tint = if (done) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (done) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MiniStatBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.1f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MetricLine(
    label: String,
    value: String,
    valueColor: Color,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold
            ),
            color = valueColor
        )
    }
}

@Composable
private fun DiscountPanelCounterBox(
    label: String,
    count: Int,
    amount: Double,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = accent,
                maxLines = 1
            )
            Text(
                text = formatMoney(amount),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

