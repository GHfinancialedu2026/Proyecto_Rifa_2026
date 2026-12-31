package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.CajaAdminInvoiceEntity
import com.example.data.local.CajaAdminInvoiceStatus
import com.example.data.repository.AdminFactGenPendEngine
import com.example.data.repository.formatNetCurrency
import com.example.ui.components.CompactFilterPill
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Internal sub-menu inside Departamento de Caja -> Cobro Admins. */
enum class CajaAdminBillingInnerTab(val labelEs: String) {
    COBRO("Cobro"),
    FACTURAS("Facturas")
}

/** Date filter options at the top of Cobro Admins -> Facturas. */
enum class CajaAdminInvoiceDateFilter(val labelEs: String, val icon: ImageVector) {
    TODAY("Hoy", Icons.Default.Today),
    INTERVAL("Intervalo", Icons.Default.DateRange),
    ALL("Todas", Icons.Default.AllInclusive)
}

/** Invoice categories inside Cobro Admins -> Facturas. */
enum class CajaAdminInvoiceCategory(val labelEs: String) {
    GENERADAS("Generadas"),
    PAGADAS("Pagadas"),
    ELIMINADAS("Eliminadas")
}

/**
 * Top switcher rendered inside Departamento de Caja -> Cobro Admins so users can move cleanly
 * between billing (`Cobro`) and the centralized invoices hub (`Facturas`).
 */
@Composable
fun CajaAdminBillingInnerTabBar(
    selectedTab: CajaAdminBillingInnerTab,
    generatedInvoicesCount: Int,
    onSelectTab: (CajaAdminBillingInnerTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("caja_admin_billing_inner_tab_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CajaAdminBillingInnerTab.entries.forEach { tab ->
                val isSelected = selectedTab == tab
                val label = if (tab == CajaAdminBillingInnerTab.FACTURAS && generatedInvoicesCount > 0) {
                    "Facturas ($generatedInvoicesCount)"
                } else {
                    tab.labelEs
                }
                val icon = if (tab == CajaAdminBillingInnerTab.COBRO) {
                    Icons.Default.Payments
                } else {
                    Icons.Default.ReceiptLong
                }
                Surface(
                    onClick = { onSelectTab(tab) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    contentColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("caja_admin_inner_tab_${tab.name.lowercase(Locale.ROOT)}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = boldAmountsAndCounts(
                                text = label,
                                fontWeight = FontWeight.Black,
                                highlightColor = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Centralized "Facturas" menu inside Departamento de Caja -> Cobro Admins.
 * Displays invoices grouped by category (`Generadas`, `Pagadas`, `Eliminadas`) and ordered
 * alphabetically by Administrator, exposing full invoice detail viewing and safe deletion
 * of unpaid generated invoices.
 */
internal fun LazyListScope.cajaAdminInvoicesMenuItems(
    allInvoices: List<CajaAdminInvoiceEntity>,
    availableAdmins: List<Pair<String, String>>,
    selectedDateFilter: CajaAdminInvoiceDateFilter,
    selectedInterval: BiMonthlyInterval,
    nowMillis: Long,
    selectedCategory: CajaAdminInvoiceCategory,
    selectedAdminId: String,
    timeZone: TimeZone,
    onSelectDateFilter: (CajaAdminInvoiceDateFilter) -> Unit,
    onSelectInterval: (BiMonthlyInterval) -> Unit,
    onSelectCategory: (CajaAdminInvoiceCategory) -> Unit,
    onSelectAdminId: (String) -> Unit,
    onViewInvoiceDetail: (CajaAdminInvoiceEntity) -> Unit,
    onSendInvoiceToAdmin: (CajaAdminInvoiceEntity) -> Unit,
    onConfirmInvoiceInCaja: (CajaAdminInvoiceEntity) -> Unit,
    onDeleteInvoice: (CajaAdminInvoiceEntity) -> Unit
) {
    val dateRangeBounds = computeInvoiceDateBounds(
        filter = selectedDateFilter,
        interval = selectedInterval,
        nowMillis = nowMillis,
        timeZone = timeZone
    )
    val dateScopedInvoices = if (dateRangeBounds == null) {
        allInvoices
    } else {
        allInvoices.filter { inv ->
            val ts = if (inv.createdAt > 0L) inv.createdAt else inv.updatedAt
            ts in dateRangeBounds.first..dateRangeBounds.second
        }
    }
    val dateRangeDisplayLabel = when (selectedDateFilter) {
        CajaAdminInvoiceDateFilter.ALL -> "Todas las fechas"
        CajaAdminInvoiceDateFilter.TODAY -> {
            val dayKey = AdminFactGenPendEngine.formatDayKey(nowMillis, timeZone)
            "Hoy • ${AdminFactGenPendEngine.formatDisplayDate(dayKey)}"
        }
        CajaAdminInvoiceDateFilter.INTERVAL -> {
            val startKey = AdminFactGenPendEngine.formatDayKey(dateRangeBounds!!.first, timeZone)
            val endKey = AdminFactGenPendEngine.formatDayKey(dateRangeBounds.second, timeZone)
            "${AdminFactGenPendEngine.formatDisplayDate(startKey)} – ${AdminFactGenPendEngine.formatDisplayDate(endKey)}"
        }
    }

    val generadasAll = dateScopedInvoices.filter { it.isOpen }
    val pagadasAll = dateScopedInvoices.filter { it.isConfirmedPaid }
    val eliminadasAll = dateScopedInvoices.filter { it.isDeleted }

    val generadasTotal = generadasAll.sumOf { it.finalTotalRequiredByCaja }
    val pagadasTotal = pagadasAll.sumOf { it.finalTotalRequiredByCaja }
    val eliminadasTotal = eliminadasAll.sumOf { it.finalTotalRequiredByCaja }

    val categoryInvoices = when (selectedCategory) {
        CajaAdminInvoiceCategory.GENERADAS -> generadasAll
        CajaAdminInvoiceCategory.PAGADAS -> pagadasAll
        CajaAdminInvoiceCategory.ELIMINADAS -> eliminadasAll
    }

    // Build complete alphabetically ordered administrator list (tenant admins + any invoice admin)
    val orderedAdmins = buildMap {
        availableAdmins.forEach { (id, name) ->
            if (id.isNotBlank() && name.isNotBlank()) put(id, name)
        }
        allInvoices.forEach { inv ->
            val key = inv.adminId.ifBlank { inv.adminName }
            if (key.isNotBlank() && !containsKey(key)) {
                put(key, inv.adminName.ifBlank { "Sin Administrador" })
            }
        }
    }.entries
        .sortedBy { it.value.lowercase(Locale.ROOT) }
        .map { it.key to it.value }

    val activeAdminFilter = if (selectedAdminId == "ALL" || orderedAdmins.any { it.first == selectedAdminId }) {
        selectedAdminId
    } else {
        "ALL"
    }

    val filteredInvoices = if (activeAdminFilter == "ALL") {
        categoryInvoices
    } else {
        categoryInvoices.filter { inv ->
            inv.adminId == activeAdminFilter || (inv.adminId.isBlank() && inv.adminName == activeAdminFilter)
        }
    }

    // Group strictly ordered alphabetically by Administrator, newest invoices first within each Admin
    val groupedByAdmin = filteredInvoices
        .groupBy { it.adminName.ifBlank { "Sin Administrador" } }
        .toList()
        .sortedBy { it.first.lowercase(Locale.ROOT) }
        .map { (adminName, list) ->
            adminName to list.sortedWith(
                compareByDescending<CajaAdminInvoiceEntity> { it.updatedAt }
                    .thenByDescending { it.createdAt }
            )
        }

    // 0. Compact Date Filter at the very top: Hoy / Intervalo (01-15 / 16-30/31) / Todas
    item(key = "caja_invoices_date_filter_card") {
        CajaAdminInvoicesDateFilterCard(
            selectedDateFilter = selectedDateFilter,
            selectedInterval = selectedInterval,
            rangeDisplayLabel = dateRangeDisplayLabel,
            timeZone = timeZone,
            onSelectDateFilter = onSelectDateFilter,
            onSelectInterval = onSelectInterval
        )
    }

    // 1. Primary Category Selector with Icons (Generadas / Pagadas / Eliminadas)
    item(key = "caja_invoices_summary_strip") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CajaInvoiceCategorySummaryTile(
                label = "Generadas",
                icon = Icons.Default.PendingActions,
                count = generadasAll.size,
                total = generadasTotal,
                accent = RiskAmber,
                isSelected = selectedCategory == CajaAdminInvoiceCategory.GENERADAS,
                onClick = { onSelectCategory(CajaAdminInvoiceCategory.GENERADAS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("caja_invoices_summary_GENERADAS")
            )
            CajaInvoiceCategorySummaryTile(
                label = "Pagadas",
                icon = Icons.Default.CheckCircle,
                count = pagadasAll.size,
                total = pagadasTotal,
                accent = RiskGreen,
                isSelected = selectedCategory == CajaAdminInvoiceCategory.PAGADAS,
                onClick = { onSelectCategory(CajaAdminInvoiceCategory.PAGADAS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("caja_invoices_summary_PAGADAS")
            )
            CajaInvoiceCategorySummaryTile(
                label = "Eliminadas",
                icon = Icons.Default.DeleteOutline,
                count = eliminadasAll.size,
                total = eliminadasTotal,
                accent = RiskRed,
                isSelected = selectedCategory == CajaAdminInvoiceCategory.ELIMINADAS,
                onClick = { onSelectCategory(CajaAdminInvoiceCategory.ELIMINADAS) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("caja_invoices_summary_ELIMINADAS")
            )
        }
    }

    // 2. Large Horizontal Scrollable Admin Carousel (First option: Todos) with clear left/right cues
    item(key = "caja_invoices_filter_card") {
        CajaAdminInvoicesAdminCarousel(
            orderedAdmins = orderedAdmins,
            categoryInvoices = categoryInvoices,
            selectedCategoryLabel = selectedCategory.labelEs,
            filteredCount = filteredInvoices.size,
            activeAdminFilter = activeAdminFilter,
            onSelectAdminId = onSelectAdminId
        )
    }

    // 3. Empty State
    if (groupedByAdmin.isEmpty()) {
        item(key = "caja_invoices_empty_${selectedCategory.name}") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "No hay facturas en ${selectedCategory.labelEs}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (activeAdminFilter != "ALL") {
                            "Este administrador no tiene facturas en ${selectedCategory.labelEs}. Selecciona 'Todos' para ver las demás."
                        } else {
                            "Las facturas aparecerán aquí agrupadas por Administrador."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    // 4. Grouped Sections ordered by Administrator
    groupedByAdmin.forEach { (adminName, adminInvoices) ->
        val adminSubtotal = adminInvoices.sumOf { it.finalTotalRequiredByCaja }
        val groupKey = adminName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "_")

        item(key = "caja_invoices_admin_hdr_${selectedCategory.name}_$groupKey") {
            CajaInvoiceAdminGroupHeader(
                adminName = adminName,
                count = adminInvoices.size,
                subtotal = adminSubtotal,
                category = selectedCategory
            )
        }

        items(
            items = adminInvoices,
            key = { "caja_inv_row_${selectedCategory.name}_${it.id}" }
        ) { inv ->
            CajaInvoiceMenuCard(
                invoice = inv,
                timeZone = timeZone,
                onViewDetail = { onViewInvoiceDetail(inv) },
                onSendToAdmin = { onSendInvoiceToAdmin(inv) },
                onConfirmInCaja = { onConfirmInvoiceInCaja(inv) },
                onDelete = { onDeleteInvoice(inv) }
            )
        }
    }
}

@Composable
private fun CajaInvoiceCategorySummaryTile(
    label: String,
    icon: ImageVector,
    count: Int,
    total: Double,
    accent: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (isSelected) 1.8.dp else 1.dp,
            color = if (isSelected) accent else accent.copy(alpha = 0.30f)
        ),
        modifier = modifier.heightIn(min = 84.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = if (isSelected) 0.22f else 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = accent,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.16f)
                ) {
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Black
                        ),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = formatNetCurrency("C$", total),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CajaInvoiceAdminGroupHeader(
    adminName: String,
    count: Int,
    subtotal: Double,
    category: CajaAdminInvoiceCategory
) {
    val accent = when (category) {
        CajaAdminInvoiceCategory.GENERADAS -> RiskAmber
        CajaAdminInvoiceCategory.PAGADAS -> RiskGreen
        CajaAdminInvoiceCategory.ELIMINADAS -> RiskRed
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Column {
                    Text(
                        text = adminName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = boldAmountsAndCounts(
                            text = "$count factura(s) • ${category.labelEs}",
                            fontWeight = FontWeight.Black,
                            highlightColor = MaterialTheme.colorScheme.onSurface
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = formatNetCurrency("C$", subtotal),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Black
                ),
                color = accent
            )
        }
    }
}

@Composable
private fun CajaInvoiceMenuCard(
    invoice: CajaAdminInvoiceEntity,
    timeZone: TimeZone,
    onViewDetail: () -> Unit,
    onSendToAdmin: () -> Unit,
    onConfirmInCaja: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }
    val statusColor = when (invoice.statusEnum) {
        CajaAdminInvoiceStatus.PAID_CONFIRMED -> RiskGreen
        CajaAdminInvoiceStatus.ADMIN_CONFIRMED_PENDING_CAJA -> ImperialTeal
        CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA -> RiskRed
        CajaAdminInvoiceStatus.SENT_TO_ADMIN -> RiskAmber
        CajaAdminInvoiceStatus.GENERATED_PENDING_SEND -> MaterialTheme.colorScheme.primary
        CajaAdminInvoiceStatus.DELETED -> RiskRed
    }
    val shortBadge = when (invoice.statusEnum) {
        CajaAdminInvoiceStatus.GENERATED_PENDING_SEND -> "POR ENVIAR"
        CajaAdminInvoiceStatus.SENT_TO_ADMIN -> "ENVIADA"
        CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA -> "VERIFICAR DESC."
        CajaAdminInvoiceStatus.ADMIN_CONFIRMED_PENDING_CAJA -> "VALIDADA ADMIN"
        CajaAdminInvoiceStatus.PAID_CONFIRMED -> "PAGADA"
        CajaAdminInvoiceStatus.DELETED -> "ELIMINADA"
    }

    Card(
        onClick = onViewDetail,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (invoice.isDeleted) {
                RiskRedContainer.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(1.2.dp, statusColor.copy(alpha = 0.45f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_invoices_card_${invoice.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = invoice.invoiceFolio,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = shortBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.Black,
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = invoice.statusEnum.labelEs,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (invoice.isDeleted) {
                            "Emitida: ${dateFmt.format(Date(invoice.createdAt))} • Eliminada: ${dateFmt.format(Date(invoice.updatedAt))}"
                        } else if (invoice.isConfirmedPaid && invoice.cajaConfirmedAt != null) {
                            "Pagada: ${dateFmt.format(Date(invoice.cajaConfirmedAt))}"
                        } else {
                            "Generada: ${dateFmt.format(Date(invoice.createdAt))}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.width(8.dp))

                Text(
                    text = formatNetCurrency("C$", invoice.finalTotalRequiredByCaja),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Black
                    ),
                    color = statusColor
                )
            }

            if (invoice.isDeleted && invoice.cajaConfirmationNote.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RiskRedContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = invoice.cajaConfirmationNote,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = DeepInkText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            // Action Buttons (all >= 48.dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onViewDetail,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("caja_invoices_detail_btn_${invoice.id}")
                ) {
                    Icon(Icons.Default.Visibility, contentDescription = "Ver detalle de factura", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Ver Detalle", fontWeight = FontWeight.Bold, maxLines = 1)
                }

                if (invoice.isDeletable) {
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("caja_invoices_delete_btn_${invoice.id}")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Eliminar factura generada", modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Eliminar", fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            if (invoice.statusEnum == CajaAdminInvoiceStatus.GENERATED_PENDING_SEND) {
                Button(
                    onClick = onSendToAdmin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("caja_invoices_send_btn_${invoice.id}")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Enviar al Admin para Validar", fontWeight = FontWeight.Bold)
                }
            } else if (invoice.statusEnum == CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA) {
                Button(
                    onClick = onViewDetail,
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed, contentColor = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("caja_invoices_review_discounts_btn_${invoice.id}")
                ) {
                    Icon(Icons.Default.Discount, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Verificar Descuentos y Reenviar", fontWeight = FontWeight.Bold)
                }
            } else if (invoice.statusEnum == CajaAdminInvoiceStatus.ADMIN_CONFIRMED_PENDING_CAJA) {
                Button(
                    onClick = onConfirmInCaja,
                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("caja_invoices_confirm_btn_${invoice.id}")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Confirmar Recibo y Marcar Pagada", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CajaAdminInvoicesAdminCarousel(
    orderedAdmins: List<Pair<String, String>>,
    categoryInvoices: List<CajaAdminInvoiceEntity>,
    selectedCategoryLabel: String,
    filteredCount: Int,
    activeAdminFilter: String,
    onSelectAdminId: (String) -> Unit
) {
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()
    var viewportWidthPx by remember { mutableIntStateOf(0) }

    val canScrollLeft by remember { derivedStateOf { scrollState.value > 0 } }
    val canScrollRight by remember { derivedStateOf { scrollState.value < scrollState.maxValue } }
    val isScrollable by remember { derivedStateOf { scrollState.maxValue > 0 } }
    val scrollStepPx = (viewportWidthPx * 0.72f).toInt().coerceAtLeast(220)

    val containerBg = MaterialTheme.colorScheme.surfaceContainerLow

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerBg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_invoices_admin_carousel_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Header row with title + clear left/right swipe hint
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Groups,
                        contentDescription = "Administradores",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Administradores (${orderedAdmins.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (orderedAdmins.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("caja_invoices_admin_swipe_hint")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Deslice",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }

            // Carousel body: Left arrow + scrolling cards with edge fade + Right arrow
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isScrollable) {
                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                scrollState.animateScrollTo((scrollState.value - scrollStepPx).coerceAtLeast(0))
                            }
                        },
                        enabled = canScrollLeft,
                        modifier = Modifier.testTag("caja_invoices_admin_scroll_left")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronLeft,
                            contentDescription = "Desplazar administradores a la izquierda",
                            tint = if (canScrollLeft) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .onSizeChanged { viewportWidthPx = it.width }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(scrollState)
                            .padding(horizontal = if (isScrollable) 2.dp else 10.dp)
                            .testTag("caja_invoices_admin_scroll_filter"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CajaAdminSelectorTile(
                            name = "Todos",
                            initials = null,
                            invoiceCount = categoryInvoices.size,
                            selected = activeAdminFilter == "ALL",
                            onClick = { onSelectAdminId("ALL") },
                            modifier = Modifier.testTag("caja_invoices_admin_pill_ALL")
                        )
                        orderedAdmins.forEach { (adminId, adminName) ->
                            val countForAdmin = categoryInvoices.count { inv ->
                                inv.adminId == adminId || (inv.adminId.isBlank() && inv.adminName == adminId)
                            }
                            CajaAdminSelectorTile(
                                name = adminName,
                                initials = adminInitials(adminName),
                                invoiceCount = countForAdmin,
                                selected = activeAdminFilter == adminId,
                                onClick = { onSelectAdminId(adminId) },
                                modifier = Modifier.testTag("caja_invoices_admin_pill_$adminId")
                            )
                        }
                    }

                    // Left fade gradient cue when scrolled right
                    if (canScrollLeft) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .width(22.dp)
                                .height(64.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(containerBg, containerBg.copy(alpha = 0f))
                                    )
                                )
                        )
                    }

                    // Right fade gradient cue when more cards exist to the right
                    if (canScrollRight) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .width(26.dp)
                                .height(64.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        colors = listOf(containerBg.copy(alpha = 0f), containerBg)
                                    )
                                )
                        )
                    }
                }

                if (isScrollable) {
                    IconButton(
                        onClick = {
                            coroutineScope.launch {
                                scrollState.animateScrollTo(
                                    (scrollState.value + scrollStepPx).coerceAtMost(scrollState.maxValue)
                                )
                            }
                        },
                        enabled = canScrollRight,
                        modifier = Modifier.testTag("caja_invoices_admin_scroll_right")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Desplazar administradores a la derecha",
                            tint = if (canScrollRight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
            }

            // Slim horizontal scroll-position indicator track
            if (isScrollable && viewportWidthPx > 0) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        .testTag("caja_invoices_admin_scroll_track")
                ) {
                    val totalContentPx = (viewportWidthPx + scrollState.maxValue).toFloat().coerceAtLeast(1f)
                    val thumbFraction = (viewportWidthPx.toFloat() / totalContentPx).coerceIn(0.22f, 0.85f)
                    val progress = (scrollState.value.toFloat() / scrollState.maxValue.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    val thumbWidth = maxWidth * thumbFraction
                    val offsetX = (maxWidth - thumbWidth) * progress
                    Box(
                        modifier = Modifier
                            .offset(x = offsetX)
                            .width(thumbWidth)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }

            // Summary caption
            Text(
                text = boldAmountsAndCounts(
                    text = "Orden: Administrador (A–Z) • $filteredCount en $selectedCategoryLabel",
                    fontWeight = FontWeight.ExtraBold,
                    highlightColor = MaterialTheme.colorScheme.onSurface
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
    }
}

@Composable
private fun CajaAdminSelectorTile(
    name: String,
    initials: String?,
    invoiceCount: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val subColor = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.86f) else MaterialTheme.colorScheme.onSurfaceVariant
    val avatarBg = if (selected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
    val avatarTint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val countLabel = if (invoiceCount == 1) "1 factura" else "$invoiceCount facturas"

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        tonalElevation = if (selected) 3.dp else 1.dp,
        shadowElevation = if (selected) 2.dp else 0.dp,
        border = BorderStroke(width = if (selected) 2.dp else 1.dp, color = borderColor),
        modifier = modifier
            .widthIn(min = 128.dp, max = 220.dp)
            .heightIn(min = 60.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(avatarBg)
            ) {
                if (initials == null) {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = "Todos los administradores",
                        tint = avatarTint,
                        modifier = Modifier.size(19.dp)
                    )
                } else {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        color = avatarTint,
                        maxLines = 1
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = boldAmountsAndCounts(
                        text = countLabel,
                        fontWeight = FontWeight.Black,
                        highlightColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = subColor,
                    maxLines = 1
                )
            }
        }
    }
}

private fun adminInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase(Locale.ROOT)
        else -> "${parts[0].first()}${parts[1].first()}".uppercase(Locale.ROOT)
    }
}

private fun computeInvoiceDateBounds(
    filter: CajaAdminInvoiceDateFilter,
    interval: BiMonthlyInterval,
    nowMillis: Long,
    timeZone: TimeZone
): Pair<Long, Long>? {
    if (filter == CajaAdminInvoiceDateFilter.ALL) return null
    val startCal: Calendar
    val endCal: Calendar
    if (filter == CajaAdminInvoiceDateFilter.TODAY) {
        startCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        endCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
    } else {
        val startDay = if (interval.isFirstHalf) 1 else 16
        val endDay = if (interval.isFirstHalf) 15 else lastDayOfMonth(interval.year, interval.month, timeZone)
        startCal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, interval.year)
            set(Calendar.MONTH, interval.month)
            set(Calendar.DAY_OF_MONTH, startDay)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        endCal = Calendar.getInstance(timeZone).apply {
            set(Calendar.YEAR, interval.year)
            set(Calendar.MONTH, interval.month)
            set(Calendar.DAY_OF_MONTH, endDay)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }
    }
    return startCal.timeInMillis to endCal.timeInMillis
}

@Composable
private fun CajaAdminInvoicesDateFilterCard(
    selectedDateFilter: CajaAdminInvoiceDateFilter,
    selectedInterval: BiMonthlyInterval,
    rangeDisplayLabel: String,
    timeZone: TimeZone,
    onSelectDateFilter: (CajaAdminInvoiceDateFilter) -> Unit,
    onSelectInterval: (BiMonthlyInterval) -> Unit
) {
    val monthLabel = remember(selectedInterval.year, selectedInterval.month, timeZone.id) {
        monthYearLabelEs(selectedInterval.year, selectedInterval.month, timeZone)
    }
    val monthLastDay = remember(selectedInterval.year, selectedInterval.month, timeZone.id) {
        lastDayOfMonth(selectedInterval.year, selectedInterval.month, timeZone)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_invoices_date_filter_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterList,
                        contentDescription = "Filtro de fecha",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Filtrar por fecha",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = rangeDisplayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("caja_invoices_date_filter_row"),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CajaAdminInvoiceDateFilter.entries.forEach { option ->
                    val isSelected = selectedDateFilter == option
                    val accent = MaterialTheme.colorScheme.primary
                    Surface(
                        onClick = { onSelectDateFilter(option) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .heightIn(min = 38.dp)
                            .testTag("caja_invoices_date_filter_${option.name.lowercase(Locale.ROOT)}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = option.icon,
                                contentDescription = option.labelEs,
                                tint = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = option.labelEs,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (selectedDateFilter == CajaAdminInvoiceDateFilter.INTERVAL) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_invoices_bimonthly_bar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { onSelectInterval(shiftBiMonthlyInterval(selectedInterval, -1)) },
                            modifier = Modifier.testTag("caja_invoices_interval_prev")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = "Quincena anterior",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = monthLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CompactFilterPill(
                                    label = "01–15",
                                    selected = selectedInterval.isFirstHalf,
                                    onClick = { onSelectInterval(selectedInterval.copy(isFirstHalf = true)) },
                                    modifier = Modifier.testTag("caja_invoices_interval_first_half")
                                )
                                CompactFilterPill(
                                    label = "16–$monthLastDay",
                                    selected = !selectedInterval.isFirstHalf,
                                    onClick = { onSelectInterval(selectedInterval.copy(isFirstHalf = false)) },
                                    modifier = Modifier.testTag("caja_invoices_interval_second_half")
                                )
                            }
                        }

                        IconButton(
                            onClick = { onSelectInterval(shiftBiMonthlyInterval(selectedInterval, 1)) },
                            modifier = Modifier.testTag("caja_invoices_interval_next")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Quincena siguiente",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}


