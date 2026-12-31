package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.AdminCajaAccountingSummary
import com.example.data.repository.AdminTreasuryRequirementBreakdown
import com.example.data.repository.BoothCashLimitAlert
import com.example.data.repository.BoothCollectionOverview
import com.example.data.repository.CollectionInvoiceEngine
import com.example.ui.components.AdminCompensationChip
import com.example.ui.components.SectionHeader
import com.example.ui.components.SystemNotificationKind
import com.example.ui.components.boothAccentColor
import com.example.ui.components.formatMoney
import com.example.ui.components.notificationBodyTintColor
import com.example.ui.components.notificationHeaderColor
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/**
 * Administrator Caja — Booth Collection Workspace:
 * - Top horizontally swipeable strip (LazyRow) of all booths assigned to the Administrator.
 * - Bottom panel showing selected booth withdrawal data:
 *   Nombre del Puesto y Vendedor, Última Fecha y sorteo retirado, Total sorteos Pendientes a Retirar,
 *   Suma Total venta, Premio total, Comisión % (if applicable), and button "Generar Factura de Cobro".
 * - Inline action cards for invoices in "Enviado el Pago" so Admin can tap "Aceptar Pago" immediately.
 */
fun LazyListScope.adminBoothCollectionItems(
    boothOverviews: List<BoothCollectionOverview>,
    selectedBoothId: String?,
    onSelectBooth: (String) -> Unit,
    onOpenGenerateInvoice: (BoothCollectionOverview) -> Unit,
    onAcceptInvoicePayment: (CollectionInvoiceEntity) -> Unit,
    onDeletePendingInvoice: ((CollectionInvoiceEntity) -> Unit)? = null,
    onViewInvoiceReport: (CollectionInvoiceEntity) -> Unit,
    pendingConfirmInvoices: List<CollectionInvoiceEntity>,
    pendingGeneratedInvoices: List<CollectionInvoiceEntity> = emptyList(),
    maxBoothUncollectedCashLimit: Double,
    boothSpecificCashLimits: Map<String, Double> = emptyMap(),
    customBoothLimitsCount: Int,
    exceededCashLimitAlerts: List<BoothCashLimitAlert>,
    onOpenConfigureCashLimit: () -> Unit,
    onGoCollectExceededBooth: (BoothCollectionOverview) -> Unit,
    viewerRole: UserRole,
    timeZone: TimeZone
) {
    // 0. Configurable Max Uncollected Cash Limit per Booth + Priority Payment Confirmation Alert + Exceeded Cash Limit Alerts
    item(key = "admin_booth_cash_limit_config") {
        AdminBoothCashLimitConfigBar(
            configuredLimit = maxBoothUncollectedCashLimit,
            customBoothLimitsCount = customBoothLimitsCount,
            exceededCount = exceededCashLimitAlerts.size,
            onOpenConfigure = onOpenConfigureCashLimit
        )
    }

    // 0b. Priority Alert when Seller has sent payment and awaits Administrator confirmation
    if (pendingConfirmInvoices.isNotEmpty()) {
        item(key = "admin_pending_confirm_priority_alert") {
            AdminPendingConfirmationAlertBanner(
                pendingConfirmInvoices = pendingConfirmInvoices,
                onAcceptInvoicePayment = onAcceptInvoicePayment,
                onSelectBooth = onSelectBooth,
                onViewInvoiceReport = onViewInvoiceReport
            )
        }
    }

    if (exceededCashLimitAlerts.isNotEmpty()) {
        item(key = "admin_booth_cash_limit_alerts") {
            AdminBoothCashLimitAlertPanel(
                alerts = exceededCashLimitAlerts,
                configuredLimit = maxBoothUncollectedCashLimit,
                onSelectAndCollectBooth = onGoCollectExceededBooth
            )
        }
    }

    item {
        SectionHeader(
            title = "Retiro de Dinero por Puesto",
            subtitle = "Desliza horizontalmente para seleccionar un puesto y generar su factura de cobro"
        )
    }

    if (boothOverviews.isEmpty()) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.Store, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = "No tienes puestos asignados en este entorno para gestionar retiros de caja.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    val exceededBoothIds = exceededCashLimitAlerts.map { it.overview.booth.id }.toSet()

    // 1. TOP PANEL: Horizontally swipeable booth strip (left <-> right)
    item {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_caja_booth_carousel")
        ) {
            itemsIndexed(boothOverviews, key = { _, it -> it.booth.id }) { boothIndex, ov ->
                val isSelected = ov.booth.id == selectedBoothId
                val openInv = ov.activeOpenInvoice
                val hasWaitingConfirm = openInv?.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM
                val isOverCashLimit = ov.booth.id in exceededBoothIds
                val customLimit = boothSpecificCashLimits[ov.booth.id]
                val effectiveBoothLimit = customLimit ?: maxBoothUncollectedCashLimit
                val isCustomLimit = customLimit != null
                val boothColor = boothAccentColor(ov.booth.id, boothIndex)
                val chipHeaderColor = boothColor
                val chipOnHeader = panelHeaderContentColor(chipHeaderColor)
                val bgColor = when {
                    isSelected -> chipHeaderColor.copy(alpha = 0.12f)
                    isOverCashLimit -> AlertSoftRose.copy(alpha = 0.16f)
                    else -> MaterialTheme.colorScheme.surface
                }

                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = bgColor,
                    border = BorderStroke(if (isSelected) 2.5.dp else 1.5.dp, chipHeaderColor),
                    tonalElevation = if (isSelected) 5.dp else 1.dp,
                    shadowElevation = if (isSelected) 4.dp else 0.dp,
                    modifier = Modifier
                        .width(214.dp)
                        .clickable { onSelectBooth(ov.booth.id) }
                        .testTag("admin_caja_booth_chip_${ov.booth.id}")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Colored top header matching this booth's distinct color
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(chipHeaderColor)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Puesto seleccionado",
                                        tint = chipOnHeader,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Surface(
                                    color = chipOnHeader.copy(alpha = 0.22f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = ov.booth.displayBoothCode,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = chipOnHeader,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            if (isOverCashLimit) {
                                Surface(color = AlertSoftRose, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = "TOPE",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = DeepInkText,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            } else if (hasWaitingConfirm) {
                                Surface(color = Color.White, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = "CONFIRMAR",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        fontWeight = FontWeight.ExtraBold,
                                        color = chipHeaderColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            } else if (ov.pendingDrawsCount > 0) {
                                Surface(color = chipOnHeader.copy(alpha = 0.22f), shape = CircleShape) {
                                    Text(
                                        text = "${ov.pendingDrawsCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = chipOnHeader,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                        Text(
                            text = ov.booth.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = ov.sellerDisplayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${ov.pendingDrawsCount} pend.",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (ov.pendingDrawsCount > 0) RiskAmber else RiskGreen,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                            Spacer(Modifier.width(6.dp))
                            AutoFitMonospaceText(
                                text = formatMoney(ov.totalPendingSales),
                                color = ImperialTeal,
                                maxFontSize = 12.sp,
                                minFontSize = 9.sp
                            )
                        }
                        // Configured Max Cash Cap for this booth
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_caja_booth_chip_limit_${ov.booth.id}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalanceWallet,
                                    contentDescription = "Tope máximo de caja",
                                    tint = if (isOverCashLimit) RiskRed else if (isCustomLimit) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (isCustomLimit) "Tope (Pers.):" else "Tope caja:",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            AutoFitMonospaceText(
                                text = if (effectiveBoothLimit > 0.0) formatMoney(effectiveBoothLimit) else "Sin tope",
                                color = when {
                                    isOverCashLimit -> RiskRed
                                    effectiveBoothLimit <= 0.0 -> MaterialTheme.colorScheme.onSurfaceVariant
                                    isCustomLimit -> ImperialTeal
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                maxFontSize = 11.sp,
                                minFontSize = 8.5.sp
                            )
                        }
                        }
                    }
                }
            }
        }
    }

    // 2. BOTTOM PANEL: Selected Booth Withdrawal & Invoice Generation Card
    val selectedIndex = boothOverviews.indexOfFirst { it.booth.id == selectedBoothId }.coerceAtLeast(0)
    val selected = boothOverviews[selectedIndex]
    val selectedBoothColor = boothAccentColor(selected.booth.id, selectedIndex)
    val selectedCustomLimit = boothSpecificCashLimits[selected.booth.id]
    val selectedEffectiveCashLimit = selectedCustomLimit ?: maxBoothUncollectedCashLimit
    val selectedIsCustomCashLimit = selectedCustomLimit != null
    val selectedIsOverCashLimit = selected.booth.id in exceededBoothIds
    item(key = "selected_booth_panel_${selected.booth.id}") {
        AdminSelectedBoothWithdrawalPanel(
            overview = selected,
            boothColor = selectedBoothColor,
            effectiveCashLimit = selectedEffectiveCashLimit,
            isCustomCashLimit = selectedIsCustomCashLimit,
            isOverCashLimit = selectedIsOverCashLimit,
            onOpenConfigureCashLimit = onOpenConfigureCashLimit,
            viewerRole = viewerRole,
            timeZone = timeZone,
            onOpenGenerateInvoice = { onOpenGenerateInvoice(selected) },
            onDeletePendingInvoice = onDeletePendingInvoice,
            onViewInvoiceReport = onViewInvoiceReport
        )
    }
}

/**
 * High-priority alert banner shown to the Administrator whenever one or more booths have sent
 * invoice payment and are waiting for Administrator confirmation so the Seller's screen updates
 * immediately to "Pago Recibido".
 */
@Composable
fun AdminPendingConfirmationAlertBanner(
    pendingConfirmInvoices: List<CollectionInvoiceEntity>,
    onAcceptInvoicePayment: (CollectionInvoiceEntity) -> Unit,
    onSelectBooth: (String) -> Unit,
    onViewInvoiceReport: (CollectionInvoiceEntity) -> Unit,
    onNavigateToCobroTab: (() -> Unit)? = null
) {
    if (pendingConfirmInvoices.isEmpty()) return
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val headerColor = notificationHeaderColor(SystemNotificationKind.ALERT)
    val onHeader = panelHeaderContentColor(headerColor)
    val bodyBg = notificationBodyTintColor(SystemNotificationKind.ALERT)
    val accentTextColor = if (isDark) AlertSoftRose else AlertSoftRoseAccentText

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = bodyBg),
        border = BorderStroke(2.dp, headerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_pending_confirm_priority_alert_banner")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Soft Rose (Rosa suave) top header separating alert header from body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(onHeader.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Alerta de confirmación de pago",
                        tint = onHeader,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (pendingConfirmInvoices.size == 1) {
                            "ALERTA: 1 Factura Requiere Confirmación de Pago"
                        } else {
                            "ALERTA: ${pendingConfirmInvoices.size} Facturas Requieren Confirmación"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onHeader,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Confirma el pago recibido para actualizar de inmediato al departamento de Vendedor",
                        style = MaterialTheme.typography.labelSmall,
                        color = onHeader.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                pendingConfirmInvoices.take(3).forEach { inv ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, headerColor.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectBooth(inv.boothId)
                                onNavigateToCobroTab?.invoke()
                            }
                            .testTag("admin_confirm_alert_item_${inv.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "${inv.boothName} • ${inv.invoiceFolio}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Vendedor: ${inv.sellerName} • Monto: ${formatMoney(inv.finalPayableAmount)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val appliedAlertDiscount = if (inv.sellerDiscountAmount > 0.005) {
                                    inv.sellerDiscountAmount
                                } else {
                                    inv.adminDiscountAmount
                                }
                                if (appliedAlertDiscount > 0.005) {
                                    Surface(
                                        color = RiskAmber.copy(alpha = 0.16f),
                                        shape = RoundedCornerShape(6.dp),
                                        border = BorderStroke(1.dp, RiskAmber)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.WarningAmber,
                                                contentDescription = "Factura modificada por descuento",
                                                tint = RiskAmber,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "Con descuento (-${formatMoney(appliedAlertDiscount)}) • Monto modificado",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = { onViewInvoiceReport(inv) },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = "Ver reporte de factura",
                                        tint = accentTextColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Button(
                                    onClick = { onAcceptInvoicePayment(inv) },
                                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .testTag("admin_quick_alert_confirm_btn_${inv.id}")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Confirmar", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                                }
                            }
                        }
                    }
                }
                if (pendingConfirmInvoices.size > 3 || onNavigateToCobroTab != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (pendingConfirmInvoices.size > 3) {
                                "+${pendingConfirmInvoices.size - 3} factura(s) adicionales esperando confirmación"
                            } else {
                                "Al confirmar se enviará un mensaje de prioridad al Vendedor"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = accentTextColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        if (onNavigateToCobroTab != null) {
                            TextButton(
                                onClick = onNavigateToCobroTab,
                                modifier = Modifier.testTag("admin_alert_go_cobro_tab_btn")
                            ) {
                                Text("Ir a Cobro Puestos", fontWeight = FontWeight.ExtraBold, color = headerColor)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Highlighted organized hub in Administrator Cobro Puestos grouping both:
 * 1. Invoices Pending Payment Confirmation (`PAYMENT_SENT_PENDING_CONFIRM`), and
 * 2. Generated Invoices awaiting Seller payment (`PENDING_COLLECTION`).
 */
@Composable
private fun AdminActiveInvoicesGroupedHubCard(
    pendingConfirmInvoices: List<CollectionInvoiceEntity>,
    pendingGeneratedInvoices: List<CollectionInvoiceEntity>,
    viewerRole: UserRole,
    timeZone: TimeZone,
    onAcceptInvoicePayment: (CollectionInvoiceEntity) -> Unit,
    onDeletePendingInvoice: ((CollectionInvoiceEntity) -> Unit)? = null,
    onViewInvoiceReport: (CollectionInvoiceEntity) -> Unit,
    onSelectBooth: (String) -> Unit
) {
    val totalActive = pendingConfirmInvoices.size + pendingGeneratedInvoices.size
    var selectedGroupFilter by remember(pendingConfirmInvoices.size, pendingGeneratedInvoices.size) {
        mutableStateOf(
            when {
                pendingConfirmInvoices.isNotEmpty() && pendingGeneratedInvoices.isNotEmpty() -> "ALL"
                pendingConfirmInvoices.isNotEmpty() -> "CONFIRM"
                pendingGeneratedInvoices.isNotEmpty() -> "GENERATED"
                else -> "ALL"
            }
        )
    }
    var expanded by remember(totalActive > 0) { mutableStateOf(totalActive > 0) }

    val headerColor = when {
        pendingConfirmInvoices.isNotEmpty() -> Color(0xFF1D4ED8)
        pendingGeneratedInvoices.isNotEmpty() -> RiskAmber
        else -> MaterialTheme.colorScheme.primary
    }
    val onHeader = panelHeaderContentColor(headerColor)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(2.dp, headerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_active_invoices_grouped_hub_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Highlighted colored top header separating header from body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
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
                            .size(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(onHeader.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.FactCheck,
                            contentDescription = "Facturas agrupadas por confirmar y generadas",
                            tint = onHeader,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Facturas Por Confirmar y Generadas ($totalActive)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = onHeader,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${pendingConfirmInvoices.size} por confirmar pago • ${pendingGeneratedInvoices.size} generada(s) pendientes",
                            style = MaterialTheme.typography.labelSmall,
                            color = onHeader.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    color = onHeader.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("admin_grouped_hub_toggle_btn")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (expanded) "Ocultar" else "Ver",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = onHeader
                        )
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Ocultar facturas agrupadas" else "Ver facturas agrupadas",
                            tint = onHeader,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(11.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    if (totalActive == 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircleOutline,
                                contentDescription = null,
                                tint = RiskGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Al día: no tienes facturas pendientes de confirmación ni facturas generadas en espera de pago.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        // Organized Filter Chips inside the Grouped Hub
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedGroupFilter == "ALL",
                                    onClick = { selectedGroupFilter = "ALL" },
                                    label = { Text("Todas ($totalActive)", fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.testTag("admin_grouped_filter_all")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = selectedGroupFilter == "CONFIRM",
                                    onClick = { selectedGroupFilter = "CONFIRM" },
                                    leadingIcon = if (pendingConfirmInvoices.isNotEmpty()) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.PriorityHigh,
                                                contentDescription = null,
                                                tint = Color(0xFF1D4ED8),
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    } else null,
                                    label = { Text("Por Confirmar (${pendingConfirmInvoices.size})", fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.testTag("admin_grouped_filter_confirm")
                                )
                            }
                            item {
                                FilterChip(
                                    selected = selectedGroupFilter == "GENERATED",
                                    onClick = { selectedGroupFilter = "GENERATED" },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.ReceiptLong,
                                            contentDescription = null,
                                            tint = RiskAmber,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    label = { Text("Generadas (${pendingGeneratedInvoices.size})", fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.testTag("admin_grouped_filter_generated")
                                )
                            }
                        }

                        // Group 1: Pending Confirmation of Payment
                        if ((selectedGroupFilter == "ALL" || selectedGroupFilter == "CONFIRM") && pendingConfirmInvoices.isNotEmpty()) {
                            Surface(
                                color = Color(0xFF1D4ED8).copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, Color(0xFF1D4ED8).copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Pendientes de Confirmación de Pago (${pendingConfirmInvoices.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF1D4ED8)
                                    )
                                    Text(
                                        text = "Prioridad",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskRed
                                    )
                                }
                            }
                            pendingConfirmInvoices.forEach { inv ->
                                CollectionInvoiceSummaryCard(
                                    invoice = inv,
                                    viewerRole = viewerRole,
                                    timeZone = timeZone,
                                    onAcceptPayment = { onAcceptInvoicePayment(inv) },
                                    onViewReport = { onViewInvoiceReport(inv) }
                                )
                            }
                        }

                        // Group 2: Generated Invoices awaiting Seller payment
                        if ((selectedGroupFilter == "ALL" || selectedGroupFilter == "GENERATED") && pendingGeneratedInvoices.isNotEmpty()) {
                            Surface(
                                color = RiskAmberContainer.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.65f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Facturas Generadas — En Espera de Pago del Vendedor (${pendingGeneratedInvoices.size})",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = DeepInkText,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            pendingGeneratedInvoices.forEach { inv ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    CollectionInvoiceSummaryCard(
                                        invoice = inv,
                                        viewerRole = viewerRole,
                                        timeZone = timeZone,
                                        onAcceptPayment = null,
                                        onDeletePendingInvoice = if (onDeletePendingInvoice != null && inv.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION) {
                                            { onDeletePendingInvoice(inv) }
                                        } else null,
                                        onViewReport = { onViewInvoiceReport(inv) }
                                    )
                                    TextButton(
                                        onClick = { onSelectBooth(inv.boothId) },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier
                                            .align(Alignment.End)
                                            .testTag("admin_grouped_jump_booth_${inv.id}")
                                    ) {
                                        Icon(Icons.Default.Storefront, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Seleccionar puesto ${inv.boothName}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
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

@Composable
private fun AdminSelectedBoothWithdrawalPanel(
    overview: BoothCollectionOverview,
    boothColor: Color,
    effectiveCashLimit: Double,
    isCustomCashLimit: Boolean,
    isOverCashLimit: Boolean,
    onOpenConfigureCashLimit: () -> Unit,
    viewerRole: UserRole,
    timeZone: TimeZone,
    onOpenGenerateInvoice: () -> Unit,
    onDeletePendingInvoice: ((CollectionInvoiceEntity) -> Unit)? = null,
    onViewInvoiceReport: (CollectionInvoiceEntity) -> Unit
) {
    val openInv = overview.activeOpenInvoice
    val unreclaimedCollectedPrizesCount = overview.collectedDrawsPendingPrizes.count { !it.isPrizeReclaimedByAdmin }
    val canGenerate = (overview.pendingDrawsCount > 0 || unreclaimedCollectedPrizesCount > 0) && openInv == null
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val animatedBoothColor by animateColorAsState(targetValue = boothColor, label = "selected_booth_accent")
    val panelHeaderColor = animatedBoothColor
    val panelOnHeader = panelHeaderContentColor(panelHeaderColor)
    val panelBodyBg = if (isDark) Color(0xFF182230) else MaterialTheme.colorScheme.surface
    val panelBorderColor = panelHeaderColor

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = panelBodyBg),
        border = BorderStroke(2.2.dp, panelBorderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_selected_booth_withdrawal_panel")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Colored top header matching the selected booth's exact color to emphasize selection
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(panelHeaderColor)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Storefront, contentDescription = null, tint = panelOnHeader, modifier = Modifier.size(18.dp))
                        Text(
                            text = overview.booth.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = panelOnHeader,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Vendedor: ${overview.sellerDisplayName}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = panelOnHeader.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Código: ${overview.booth.displayBoothCode} • ${overview.sellerCompensationType.labelEs}${if (overview.sellerCompensationType == CompensationType.PERCENTAGE) " (${"%.1f".format(overview.sellerCommissionPct)}%)" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = panelOnHeader.copy(alpha = 0.84f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = panelOnHeader.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(7.dp)
                    ) {
                        Text(
                            text = if (overview.booth.isExternalRental) "EXTERNO" else "INTERNO",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = panelOnHeader,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (isOverCashLimit) {
                        Surface(
                            color = AlertSoftRose,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "TOPE SUPERADO",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {

            // Last Collected Date & Draw (compact inner pill accented with selected booth color)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(9.dp),
                border = BorderStroke(1.2.dp, panelBorderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = panelHeaderColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Column {
                            Text(
                                text = "Última Fecha y Sorteo Retirado",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${overview.lastCollectedDrawDate} • ${overview.lastCollectedDrawName}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        color = if (overview.pendingDrawsCount > 0) RiskAmberContainer else RiskGreenContainer,
                        shape = RoundedCornerShape(7.dp)
                    ) {
                        Text(
                            text = "${overview.pendingDrawsCount} Pend.",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (overview.pendingDrawsCount > 0) DeepInkText else RiskGreen,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Configured Maximum Cash Cap for this Booth (compact interactive pill)
            val uncollectedCashInBooth = overview.rawBalanceAfterCommission.coerceAtLeast(0.0)
            val limitExceededExcess = (uncollectedCashInBooth - effectiveCashLimit).coerceAtLeast(0.0)
            val limitAccent = when {
                isOverCashLimit -> RiskRed
                effectiveCashLimit <= 0.0 -> MaterialTheme.colorScheme.onSurfaceVariant
                isCustomCashLimit -> ImperialTeal
                else -> MaterialTheme.colorScheme.primary
            }
            Surface(
                onClick = onOpenConfigureCashLimit,
                color = if (isOverCashLimit) RiskRedContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(9.dp),
                border = BorderStroke(
                    width = if (isOverCashLimit) 1.3.dp else 1.dp,
                    color = if (isOverCashLimit) RiskRed else panelBorderColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("admin_selected_booth_cash_limit_info")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isOverCashLimit) Icons.Default.WarningAmber else Icons.Default.AccountBalanceWallet,
                            contentDescription = "Tope máximo de caja del puesto",
                            tint = limitAccent,
                            modifier = Modifier.size(17.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = "Tope Máximo de Caja",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOverCashLimit) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Surface(
                                    color = if (isCustomCashLimit) ImperialTeal.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(5.dp)
                                ) {
                                    Text(
                                        text = if (isCustomCashLimit) "Personalizado" else "General",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isCustomCashLimit) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = when {
                                    effectiveCashLimit <= 0.0 -> "Desactivado • Toca para configurar"
                                    isOverCashLimit -> "Superado (+${formatMoney(limitExceededExcess)}) • Sin cobrar: ${formatMoney(uncollectedCashInBooth)}"
                                    else -> "Sin cobrar: ${formatMoney(uncollectedCashInBooth)} de ${formatMoney(effectiveCashLimit)}"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                fontWeight = if (isOverCashLimit) FontWeight.Bold else FontWeight.Normal,
                                color = if (isOverCashLimit) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        color = when {
                            isOverCashLimit -> RiskRed
                            effectiveCashLimit <= 0.0 -> MaterialTheme.colorScheme.surfaceVariant
                            isCustomCashLimit -> ImperialTeal
                            else -> MidnightNavy
                        },
                        shape = RoundedCornerShape(7.dp)
                    ) {
                        AutoFitMonospaceText(
                            text = if (effectiveCashLimit > 0.0) formatMoney(effectiveCashLimit) else "Sin tope",
                            color = if (effectiveCashLimit > 0.0) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxFontSize = 12.sp,
                            minFontSize = 9.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Key Withdrawal Metrics: Pending Draws (compact banner) + Suma Total Venta & Premio Total (2 compact tiles)
            val salesFormatted = formatMoney(overview.totalPendingSales)
            val prizesFormatted = formatMoney(overview.totalPendingPrizes)

            Surface(
                color = if (overview.pendingDrawsCount > 0) RiskAmberContainer.copy(alpha = 0.5f) else RiskGreenContainer.copy(alpha = 0.5f),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = (if (overview.pendingDrawsCount > 0) RiskAmber else RiskGreen).copy(alpha = 0.45f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_caja_pending_draws_metric")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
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
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    (if (overview.pendingDrawsCount > 0) RiskAmber else RiskGreen).copy(alpha = 0.18f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PendingActions,
                                contentDescription = "Sorteos pendientes de cobro",
                                tint = if (overview.pendingDrawsCount > 0) RiskAmber else RiskGreen,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Sorteos Pendientes de Cobro",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (overview.pendingDrawsCount == 1) "1 sorteo pendiente a retirar" else "${overview.pendingDrawsCount} sorteos pendientes a retirar",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        color = if (overview.pendingDrawsCount > 0) RiskAmber else RiskGreen,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        AutoFitMonospaceText(
                            text = "${overview.pendingDrawsCount}",
                            color = Color.White,
                            maxFontSize = 16.sp,
                            minFontSize = 11.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                AdminWithdrawalMoneyTile(
                    title = "Suma Total Venta",
                    value = salesFormatted,
                    subtitle = "Ventas por cobrar",
                    icon = Icons.Default.TrendingUp,
                    accentColor = ImperialTeal,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_caja_total_sales_metric")
                )
                AdminWithdrawalMoneyTile(
                    title = "Premio Total",
                    value = prizesFormatted,
                    subtitle = "Premios ganadores",
                    icon = Icons.Default.EmojiEvents,
                    accentColor = RiskRed,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("admin_caja_total_prizes_metric")
                )
            }

            // Commission Deduction & Net Balance Preview (compact)
            Surface(
                color = if (overview.isNegativeBalance) RiskRedContainer.copy(alpha = 0.65f) else RiskGreenContainer.copy(alpha = 0.6f),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.2.dp, if (overview.isNegativeBalance) RiskRed else RiskGreen),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (overview.hasRotatorMovement && overview.sellerCompensationType == CompensationType.PERCENTAGE) {
                        InvoiceKeyValueRow(
                            label = "Venta Propia Vendedor (Base Com., sin Rotador):",
                            value = formatMoney(overview.sellerOwnPendingSales),
                            valueColor = ImperialTeal
                        )
                    }
                    InvoiceKeyValueRow(
                        label = if (overview.sellerCompensationType == CompensationType.PERCENTAGE) {
                            "Comisión Vendedor (${"%.1f".format(overview.sellerCommissionPct)}%):"
                        } else {
                            "Comisión Vendedor (Salario Fijo):"
                        },
                        value = "-${formatMoney(overview.sellerCommissionAmount)}",
                        valueColor = DeepInkText
                    )
                    if (overview.hasRotatorPrizesAssumedBySeller) {
                        InvoiceKeyValueRow(
                            label = "Pago Premios Vendidos por Rotador:",
                            value = "-${formatMoney(overview.rotatorPendingPrizesAssumedBySeller)}",
                            valueColor = RiskRed,
                            bold = true
                        )
                        if (overview.rotatorPrizesAssumedDetail.isNotBlank()) {
                            Text(
                                text = "Asume vendedor (solo sorteos pendientes): ${overview.rotatorPrizesAssumedDetail}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = DeepInkText.copy(alpha = 0.8f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (overview.hasRotatorMovement) {
                        val rotDedText = if (overview.rotatorNetMovementAmount >= 0.0) {
                            "-${formatMoney(overview.rotatorNetMovementAmount)}"
                        } else {
                            "+${formatMoney(abs(overview.rotatorNetMovementAmount))}"
                        }
                        InvoiceKeyValueRow(
                            label = "Deducción Mov. Rotador:",
                            value = rotDedText,
                            valueColor = RiskRed,
                            bold = true
                        )
                        if (overview.rotatorMovementDetail.isNotBlank()) {
                            Text(
                                text = overview.rotatorMovementDetail,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = DeepInkText.copy(alpha = 0.78f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (overview.isNegativeBalance) "Saldo Negativo (Aporte Admin)" else "Saldo Proyectado Factura",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (overview.isNegativeBalance) RiskRed else RiskGreen
                            )
                            Text(
                                text = if (overview.isNegativeBalance) {
                                    "Agrega ${formatMoney(overview.requiredNegativeCoverAmount)} para dejar en C$ 0"
                                } else if (overview.hasRotatorMovement) {
                                    "Ventas − Premios − Comisión − Mov. Rotador"
                                } else {
                                    "Ventas − Premios − Comisión"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        val projectedText = if (overview.isNegativeBalance) {
                            "-${formatMoney(abs(overview.rawBalanceAfterCommission))}"
                        } else {
                            formatMoney(overview.rawBalanceAfterCommission)
                        }
                        AutoFitMonospaceText(
                            text = projectedText,
                            color = if (overview.isNegativeBalance) RiskRed else RiskGreen,
                            maxFontSize = adaptiveMoneyFontSize(projectedText, baseSize = 17.sp),
                            minFontSize = 11.sp
                        )
                    }
                }
            }

            if (overview.collectedDrawsPendingPrizes.isNotEmpty()) {
                val totalCollectedPendingAmt = overview.collectedDrawsPendingPrizes.sumOf { it.prizeAmount }
                Surface(
                    color = RiskAmberContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, RiskAmber),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = BurnishedGold, modifier = Modifier.size(16.dp))
                            Column {
                                Text(
                                    text = "Premios Pendientes en Sorteos Cobrados (${overview.collectedDrawsPendingPrizes.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText
                                )
                                Text(
                                    text = if (unreclaimedCollectedPrizesCount > 0) {
                                        "$unreclaimedCollectedPrizesCount disponible(s) para agregar a la factura"
                                    } else {
                                        "Todos ya requeridos por Administrador"
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = DeepInkText.copy(alpha = 0.8f)
                                )
                            }
                        }
                        Text(
                            text = formatMoney(totalCollectedPendingAmt),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = RiskRed
                        )
                    }
                }
            }

            // Primary Action: Generate Collection Invoice (compact)
            Button(
                onClick = onOpenGenerateInvoice,
                enabled = canGenerate,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (overview.isNegativeBalance) RiskRed else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 46.dp)
                    .testTag("admin_generate_collection_invoice_btn")
            ) {
                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(7.dp))
                Text(
                    text = when {
                        openInv != null && openInv.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION ->
                            "Factura Pendiente — Gestionar en Fact GenPend"
                        openInv != null -> "Factura Activa en Proceso (${openInv.statusEnum.adminLabelEs})"
                        overview.pendingDrawsCount == 0 && unreclaimedCollectedPrizesCount > 0 ->
                            "Generar Factura ($unreclaimedCollectedPrizesCount prem. pend.)"
                        overview.pendingDrawsCount == 0 -> "Sin Sorteos Pendientes a Retirar"
                        overview.isNegativeBalance -> "Generar Factura Negativa (C$ 0)"
                        else -> "Generar Factura de Cobro (${overview.pendingDrawsCount} sorteos)"
                    },
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            }
        }
    }
}

/**
 * Administrator Recaudaciones, Cash Accounting (Entradas y Salidas), Treasury Handover ("Facturas Entregadas"),
 * and Global Paid Invoice Registry accessible to Admin, Cashier, Owner, and Management.
 */
fun LazyListScope.adminRecaudacionesAndAccountingItems(
    allScopedInvoices: List<CollectionInvoiceEntity>,
    accounting: AdminCajaAccountingSummary,
    actor: UserEntity,
    adminsInScope: List<UserEntity>,
    selectedStatusFilter: String,
    onSelectStatusFilter: (String) -> Unit,
    onAcceptPayment: (CollectionInvoiceEntity) -> Unit,
    onDeletePendingInvoice: ((CollectionInvoiceEntity) -> Unit)? = null,
    onDeliverToTreasury: (adminId: String, adminName: String, invoices: List<CollectionInvoiceEntity>) -> Unit,
    onViewReport: (CollectionInvoiceEntity) -> Unit,
    timeZone: TimeZone
) {
    val isTreasuryOrExec = actor.roleEnum in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)

    item {
        SectionHeader(
            title = if (isTreasuryOrExec) "Recaudaciones y Contabilidad de Administradores" else "Mis Recaudaciones y Contabilidad de Caja",
            subtitle = "Control de Entradas y Salidas de dinero, facturas pendientes de entrega y traspaso a Caja/Finanzas"
        )
    }

    // 1. Administrator Cash Accounting Card (Entradas de Dinero vs Salidas de Dinero)
    item {
        val accHeaderColor = MaterialTheme.colorScheme.primary
        val accOnHeader = panelHeaderContentColor(accHeaderColor)
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.8.dp, accHeaderColor),
            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("admin_caja_accounting_card")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accHeaderColor)
                        .padding(horizontal = 13.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = accOnHeader, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Contabilidad de Caja (Pendiente de Entrega)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = accOnHeader,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Surface(color = accOnHeader.copy(alpha = 0.2f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "${accounting.pendingDeliveryInvoices.size} Fact.",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = accOnHeader,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {

                // Entradas vs Salidas Row
                val inflowText = "+${formatMoney(accounting.pendingDeliveryCashInflow)}"
                val outflowText = "-${formatMoney(accounting.pendingDeliveryCashOutflow)}"
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, RiskGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Entradas de Dinero", style = MaterialTheme.typography.labelSmall, color = DeepInkText, fontWeight = FontWeight.Bold)
                            AutoFitMonospaceText(
                                text = inflowText,
                                color = RiskGreen,
                                maxFontSize = adaptiveMoneyFontSize(inflowText, baseSize = 16.sp),
                                minFontSize = 10.sp
                            )
                            Text("Cobros recibidos", style = MaterialTheme.typography.labelSmall, color = DeepInkText.copy(alpha = 0.75f))
                        }
                    }
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.2.dp, RiskRed),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Salidas de Dinero", style = MaterialTheme.typography.labelSmall, color = DeepInkText, fontWeight = FontWeight.Bold)
                            AutoFitMonospaceText(
                                text = outflowText,
                                color = RiskRed,
                                maxFontSize = adaptiveMoneyFontSize(outflowText, baseSize = 16.sp),
                                minFontSize = 10.sp
                            )
                            Text("Saldos negativos cubiertos", style = MaterialTheme.typography.labelSmall, color = DeepInkText.copy(alpha = 0.75f))
                        }
                    }
                }

                val isSelfCommissionAdmin = actor.roleEnum == UserRole.ADMINISTRATOR &&
                    actor.compEnum == CompensationType.PERCENTAGE
                val selfCommissionReq = if (isSelfCommissionAdmin) {
                    CollectionInvoiceEngine.computeAdminTreasuryRequirement(
                        admin = actor,
                        invoices = accounting.pendingDeliveryInvoices
                    )
                } else null

                if (selfCommissionReq != null) {
                    CommissionAdminTreasuryBreakdownBox(
                        breakdown = selfCommissionReq,
                        headerTitle = "Liquidación Requerida por Caja (Admin Comisión)",
                        modifier = Modifier.testTag("admin_self_commission_treasury_breakdown")
                    )
                } else {
                    // Net Cash Ready to Deliver Banner (Fixed-Salary Admin / General Aggregate)
                    Surface(
                        color = ImperialTeal.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.6.dp, ImperialTeal),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            InvoiceKeyValueRow("Ventas cubiertas:", formatMoney(accounting.pendingDeliverySalesTotal), MaterialTheme.colorScheme.onSurface)
                            InvoiceKeyValueRow("Premios cubiertos:", "-${formatMoney(accounting.pendingDeliveryPrizesTotal)}", RiskRed)
                            if (accounting.pendingDeliveryReclaimedPrizesTotal > 0.0) {
                                InvoiceKeyValueRow("Premios Pend. Requeridos (+):", "+${formatMoney(accounting.pendingDeliveryReclaimedPrizesTotal)}", ImperialTeal, bold = true)
                            }
                            InvoiceKeyValueRow("Comisiones descontadas:", "-${formatMoney(accounting.pendingDeliveryCommissionsTotal)}", BurnishedGold)
                            InvoiceKeyValueRow("Descuentos de puesto (Alquiler/Gastos):", "-${formatMoney(accounting.pendingDeliverySellerDiscountsTotal)}", RiskRed)
                            HorizontalDivider(color = ImperialTeal.copy(alpha = 0.35f))
                            InvoiceKeyValueRow(
                                label = "Neto en Mano Pendiente de Entrega:",
                                value = formatMoney(accounting.pendingDeliveryNetCash),
                                valueColor = if (accounting.pendingDeliveryNetCash >= 0.0) ImperialTeal else RiskRed,
                                bold = true
                            )
                        }
                    }
                }

                // Historical Delivered Summary
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Facturas Entregadas a Caja/Finanzas (${accounting.deliveredInvoices.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Entradas: ${formatMoney(accounting.deliveredCashInflow)} • Salidas: -${formatMoney(accounting.deliveredCashOutflow)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatMoney(accounting.deliveredNetCash),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = RiskGreen
                        )
                    }
                }

                // Action: Transfer Pending Delivery Invoices to General Caja / Finance
                if (accounting.pendingDeliveryInvoices.isNotEmpty()) {
                    if (actor.roleEnum == UserRole.ADMINISTRATOR) {
                        val deliverAmountLabel = if (selfCommissionReq != null) {
                            " (${formatMoney(selfCommissionReq.requiredByCajaAmount)})"
                        } else {
                            ""
                        }
                        Button(
                            onClick = {
                                onDeliverToTreasury(actor.id, actor.fullName, accounting.pendingDeliveryInvoices)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("admin_deliver_collections_to_caja_btn")
                        ) {
                            Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Entregar ${accounting.pendingDeliveryInvoices.size} Factura(s) a Caja$deliverAmountLabel")
                        }
                    } else if (isTreasuryOrExec) {
                        val groupedByAdmin = accounting.pendingDeliveryInvoices.groupBy { it.adminId }
                        groupedByAdmin.forEach { (admId, admInvoices) ->
                            val targetAdmin = adminsInScope.firstOrNull { it.id == admId }
                            val admName = admInvoices.firstOrNull()?.adminName
                                ?: targetAdmin?.fullName
                                ?: "Administrador"
                            val req = CollectionInvoiceEngine.computeAdminTreasuryRequirement(
                                admin = targetAdmin,
                                invoices = admInvoices
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (req.isCommissionAdmin) {
                                    CommissionAdminTreasuryBreakdownBox(
                                        breakdown = req,
                                        headerTitle = "Requerimiento Caja • $admName",
                                        modifier = Modifier.testTag("treasury_commission_breakdown_$admId")
                                    )
                                }
                                Button(
                                    onClick = { onDeliverToTreasury(admId, admName, admInvoices) },
                                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("treasury_require_admin_collections_$admId")
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Requerir y Recibir de $admName (${admInvoices.size} • ${formatMoney(req.requiredByCajaAmount)})")
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }

    // 2. Filterable Registry of Collection Invoices
    item {
        SectionHeader(
            title = "Registro de Facturas de Cobro (${allScopedInvoices.size})",
            subtitle = "Consulta completa para Vendedor, Administrador, Caja, Gerencia y Dueño"
        )
    }

    item {
        val discountReviewCount = allScopedInvoices.count {
            it.statusEnum == CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW
        }
        val filters = buildList {
            add("ALL" to "Todas (${allScopedInvoices.size})")
            if (discountReviewCount > 0) {
                add(CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW.name to "Validar Desc. ($discountReviewCount)")
            }
            add(CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM.name to "Enviado Pago (${accounting.pendingConfirmInvoices.size})")
            add(CollectionInvoiceStatus.PAYMENT_RECEIVED.name to "Pend. Entrega (${accounting.pendingDeliveryInvoices.size})")
            add(CollectionInvoiceStatus.DELIVERED_TO_TREASURY.name to "Entregadas (${accounting.deliveredInvoices.size})")
            add(CollectionInvoiceStatus.PENDING_COLLECTION.name to "Pend. Cobro (${accounting.pendingCollectionInvoices.size})")
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(filters) { (key, label) ->
                FilterChip(
                    selected = selectedStatusFilter == key,
                    onClick = { onSelectStatusFilter(key) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("invoice_registry_filter_$key")
                )
            }
        }
    }

    val filtered = if (selectedStatusFilter == "ALL") {
        allScopedInvoices
    } else {
        allScopedInvoices.filter { it.status == selectedStatusFilter }
    }

    if (filtered.isEmpty()) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "No hay facturas registradas en este estado.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
    } else {
        items(filtered, key = { "reg_${it.id}" }) { inv ->
            val canAccept = inv.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM &&
                (actor.roleEnum.isExecutive || (actor.roleEnum == UserRole.ADMINISTRATOR && inv.adminId == actor.id))
            val canDeleteUnpaid = inv.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION &&
                onDeletePendingInvoice != null &&
                (actor.roleEnum.isExecutive || (actor.roleEnum == UserRole.ADMINISTRATOR && inv.adminId == actor.id))
            CollectionInvoiceSummaryCard(
                invoice = inv,
                viewerRole = actor.roleEnum,
                timeZone = timeZone,
                onAcceptPayment = if (canAccept) { { onAcceptPayment(inv) } } else null,
                onDeletePendingInvoice = if (canDeleteUnpaid) { { onDeletePendingInvoice?.invoke(inv) } } else null,
                onViewReport = { onViewReport(inv) }
            )
        }
    }
}

@Composable
fun CollectionInvoiceSummaryCard(
    invoice: CollectionInvoiceEntity,
    viewerRole: UserRole,
    timeZone: TimeZone,
    onAcceptPayment: (() -> Unit)? = null,
    onDeletePendingInvoice: (() -> Unit)? = null,
    onViewReport: () -> Unit
) {
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val isPendingConfirm = invoice.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val statusColor = when (invoice.statusEnum) {
        CollectionInvoiceStatus.PENDING_COLLECTION -> RiskAmber
        CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW -> if (isDark) Color(0xFFD97706) else Color(0xFFB45309)
        CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM -> if (isDark) Color(0xFF2563EB) else Color(0xFF1D4ED8)
        CollectionInvoiceStatus.PAYMENT_RECEIVED -> RiskGreen
        CollectionInvoiceStatus.DELIVERED_TO_TREASURY -> ImperialTeal
    }
    val onStatusHeader = panelHeaderContentColor(statusColor)

    // Distinct tinted surface + matching header & border color
    val cardContainerColor = when {
        isPendingConfirm && isDark -> Color(0xFF14223D)
        isPendingConfirm -> Color(0xFFF0F6FF)
        else -> MaterialTheme.colorScheme.surface
    }
    val cardBorder = BorderStroke(if (isPendingConfirm) 2.dp else 1.7.dp, statusColor)

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = cardContainerColor),
        border = cardBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isPendingConfirm) 3.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("collection_invoice_card_${invoice.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Colored top header separating header from invoice body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(statusColor)
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${invoice.invoiceFolio} • ${invoice.boothName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onStatusHeader,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Vendedor: ${invoice.sellerName} • ${invoice.pendingDrawsCount} sorteo(s) • ${fmt.format(Date(invoice.createdAt))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = onStatusHeader.copy(alpha = 0.88f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    color = onStatusHeader.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = invoice.statusEnum.labelForRole(viewerRole),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onStatusHeader,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }

            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {

            Surface(
                color = if (isPendingConfirm) MaterialTheme.colorScheme.surface.copy(alpha = 0.78f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Venta", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AutoFitMonospaceText(
                            text = formatMoney(invoice.totalSales),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxFontSize = 12.sp,
                            minFontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Premio", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AutoFitMonospaceText(
                            text = "-${formatMoney(invoice.totalPrizes)}",
                            color = RiskRed,
                            maxFontSize = 12.sp,
                            minFontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Comisión", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AutoFitMonospaceText(
                            text = "-${formatMoney(invoice.sellerCommissionAmount)}",
                            color = BurnishedGold,
                            maxFontSize = 12.sp,
                            minFontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (invoice.sellerDiscountAmount > 0.0) {
                Text(
                    text = "Descuento: -${formatMoney(invoice.sellerDiscountAmount)} (${invoice.sellerDiscountDetail})",
                    style = MaterialTheme.typography.labelSmall,
                    color = RiskRed,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (invoice.isNegativeBalance) {
                Text(
                    text = "Saldo Negativo cubierto Admin: +${formatMoney(invoice.adminNegativeCoverAmount)} → C$ 0 (Salida)",
                    style = MaterialTheme.typography.labelSmall,
                    color = RiskRed,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        invoice.adminCashOutflowAmount > 0.0 -> "Salida Caja Admin: -${formatMoney(invoice.adminCashOutflowAmount)}"
                        else -> "Entrada Caja Admin: +${formatMoney(invoice.adminCashInflowAmount)}"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = if (invoice.adminCashOutflowAmount > 0.0) RiskRed else RiskGreen,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                OutlinedButton(
                    onClick = onViewReport,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .testTag("view_invoice_report_btn_${invoice.id}")
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reporte", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                }
            }

            // Bottom full-width horizontal Confirmar Pago CTA
            if (onAcceptPayment != null) {
                Button(
                    onClick = onAcceptPayment,
                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("admin_accept_payment_btn_${invoice.id}")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Confirmar Pago",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            // Delete unpaid pending invoice CTA (strictly while PENDING_COLLECTION)
            if (onDeletePendingInvoice != null && invoice.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION) {
                OutlinedButton(
                    onClick = onDeletePendingInvoice,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                    border = BorderStroke(1.2.dp, RiskRed.copy(alpha = 0.72f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("admin_delete_pending_invoice_btn_${invoice.id}")
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Eliminar Factura Pendiente",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            }
        }
    }
}

private fun adaptiveMoneyFontSize(text: String, baseSize: TextUnit = 16.sp): TextUnit {
    val len = text.length
    val base = baseSize.value
    val scaled = when {
        len <= 9 -> base
        len <= 11 -> (base - 1.5f).coerceAtLeast(11f)
        len <= 13 -> (base - 3.0f).coerceAtLeast(10.5f)
        len <= 15 -> (base - 4.0f).coerceAtLeast(10f)
        else -> (base - 5.0f).coerceAtLeast(9.5f)
    }
    return scaled.sp
}

@Composable
private fun AutoFitMonospaceText(
    text: String,
    color: Color,
    maxFontSize: TextUnit = 16.sp,
    minFontSize: TextUnit = 9.5.sp,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    modifier: Modifier = Modifier
) {
    var fontSize by remember(text, maxFontSize) { mutableStateOf(maxFontSize) }
    Text(
        text = text,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Clip,
        style = MaterialTheme.typography.titleMedium.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = fontWeight,
            fontSize = fontSize,
            lineHeight = (fontSize.value * 1.2f).sp
        ),
        onTextLayout = { result ->
            if ((result.didOverflowWidth || result.hasVisualOverflow) && fontSize.value > minFontSize.value) {
                fontSize = (fontSize.value - 0.8f).coerceAtLeast(minFontSize.value).sp
            }
        },
        modifier = modifier
    )
}

@Composable
private fun AdminWithdrawalMoneyTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            AutoFitMonospaceText(
                text = value,
                color = accentColor,
                maxFontSize = adaptiveMoneyFontSize(value, baseSize = 15.sp),
                minFontSize = 9.5.sp,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Transparent Caja settlement breakdown for Commission-based Administrators (`CompensationType.PERCENTAGE`):
 * - Caja requires: `Ventas - Premios - Com. Admin - Com. Gastos Operativos - Com. Vendedores por Comisión`
 *   (+ any reclaimed unpaid winning prizes carried for Caja custody).
 * - Discounts declared by the Commission Administrator are subtracted from their configured
 *   Operational Expense Commission (`netOperationalCommissionRemaining`) and NOT deducted again from Caja.
 */
@Composable
internal fun CommissionAdminTreasuryBreakdownBox(
    breakdown: AdminTreasuryRequirementBreakdown,
    headerTitle: String,
    modifier: Modifier = Modifier
) {
    val netOpPositive = breakdown.netOperationalCommissionRemaining >= 0.0
    Surface(
        color = BurnishedGold.copy(alpha = 0.09f),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.5.dp, BurnishedGold),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                AdminCompensationChip(compType = CompensationType.PERCENTAGE)
            }

            InvoiceKeyValueRow(
                label = "Total Ventas:",
                value = formatMoney(breakdown.totalSales),
                valueColor = MaterialTheme.colorScheme.onSurface
            )
            InvoiceKeyValueRow(
                label = "Total Premios:",
                value = "-${formatMoney(breakdown.totalPrizes)}",
                valueColor = RiskRed
            )
            InvoiceKeyValueRow(
                label = "Pago Comisión Admin (${"%.1f".format(breakdown.adminCommissionPct)}%):",
                value = "-${formatMoney(breakdown.adminCommissionAmount)}",
                valueColor = BurnishedGold
            )
            InvoiceKeyValueRow(
                label = "Comisión Gastos Operativos (${"%.1f".format(breakdown.adminOperationalExpensePct)}%):",
                value = "-${formatMoney(breakdown.adminOperationalExpenseCommission)}",
                valueColor = BurnishedGold
            )
            InvoiceKeyValueRow(
                label = "Comisión Vendedores por Comisión:",
                value = "-${formatMoney(breakdown.commissionSellersTotal)}",
                valueColor = BurnishedGold
            )
            if (breakdown.fixedSalarySellerDiscountsTotal > 0.0) {
                InvoiceKeyValueRow(
                    label = "Descuentos Vendedores Pago Fijo:",
                    value = "-${formatMoney(breakdown.fixedSalarySellerDiscountsTotal)}",
                    valueColor = RiskRed
                )
            }
            if (breakdown.reclaimedPendingPrizesTotal > 0.0) {
                InvoiceKeyValueRow(
                    label = "Premios Pend. Requeridos (+):",
                    value = "+${formatMoney(breakdown.reclaimedPendingPrizesTotal)}",
                    valueColor = ImperialTeal,
                    bold = true
                )
            }

            HorizontalDivider(color = BurnishedGold.copy(alpha = 0.4f))

            InvoiceKeyValueRow(
                label = "Total Requerido por Caja:",
                value = formatMoney(breakdown.requiredByCajaAmount),
                valueColor = if (breakdown.rawRequiredBalance >= 0.0) ImperialTeal else RiskRed,
                bold = true
            )

            // Operational Expense Commission Offset Box (Admin & Commission-Seller discounts subtracted from Admin's Op. Commission)
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (netOpPositive) ImperialTeal.copy(alpha = 0.45f) else RiskRed.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "Control de Comisión de Gastos Operativos (Admin)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = ImperialTeal
                    )
                    InvoiceKeyValueRow(
                        label = "Comisión Gastos Op. asignada:",
                        value = formatMoney(breakdown.adminOperationalExpenseCommission),
                        valueColor = MaterialTheme.colorScheme.onSurface
                    )
                    InvoiceKeyValueRow(
                        label = "(-) Descuentos declarados por Admin:",
                        value = "-${formatMoney(breakdown.adminDeclaredDiscountsTotal)}",
                        valueColor = RiskRed
                    )
                    if (breakdown.commissionSellerDiscountsTotal > 0.0) {
                        InvoiceKeyValueRow(
                            label = "(-) Desc. Vendedores por Comisión:",
                            value = "-${formatMoney(breakdown.commissionSellerDiscountsTotal)}",
                            valueColor = RiskRed
                        )
                    }
                    InvoiceKeyValueRow(
                        label = "Saldo Neto Gastos Op. Admin:",
                        value = formatMoney(breakdown.netOperationalCommissionRemaining),
                        valueColor = if (netOpPositive) RiskGreen else RiskRed,
                        bold = true
                    )
                    Text(
                        text = "Los descuentos del administrador y de vendedores por comisión se cubren con la comisión de gastos operativos; los descuentos de vendedores por pago fijo provienen de Caja.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}


