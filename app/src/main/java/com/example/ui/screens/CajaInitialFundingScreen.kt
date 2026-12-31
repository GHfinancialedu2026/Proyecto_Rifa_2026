package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CajaInitialFundingInvoiceEntity
import com.example.data.local.CajaInitialFundingStatus
import com.example.data.local.UserEntity
import com.example.data.local.UserRole
import com.example.ui.components.CompactFilterPill
import com.example.ui.components.CompactSearchField
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Caja Department -> "Caja Inicial" submenu section.
 * Allows receiving initial cash from Management (Gerencia/Dueño) with:
 * - New Initial Cash Invoice creation (selecting Manager, amount, concept, delivery method)
 * - Pending Invoice Validation workflow (validating credits Caja balance & issues Receipt Folio)
 * - Printable Invoice Report (`FCI-...`) and Receipt Report (`RCI-...`)
 * - Complete filterable & printable History of Cash Entries from Management to Caja.
 */
fun LazyListScope.cajaInitialFundingItems(
    allInvoices: List<CajaInitialFundingInvoiceEntity>,
    currentCajaBalance: Double,
    statusFilter: String, // "ALL", "PENDING", "CONFIRMED", "CANCELLED"
    onStatusFilterChange: (String) -> Unit,
    dateRangePreset: String, // "ALL", "TODAY", "7D", "30D"
    onDateRangePresetChange: (String) -> Unit,
    selectedManagerId: String, // "ALL" or managerUserId
    onSelectedManagerIdChange: (String) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onOpenCreateDialog: () -> Unit,
    onRequestValidateInvoice: (CajaInitialFundingInvoiceEntity) -> Unit,
    onRequestCancelInvoice: (CajaInitialFundingInvoiceEntity) -> Unit,
    onViewInvoiceReport: (CajaInitialFundingInvoiceEntity) -> Unit,
    onViewReceiptReport: (CajaInitialFundingInvoiceEntity) -> Unit,
    onPrintHistory: (periodLabel: String, filtered: List<CajaInitialFundingInvoiceEntity>) -> Unit
) {
    val dateKeyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { this.timeZone = timeZone }
    val dateTimeFmt = SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }

    val minDateKey = when (dateRangePreset) {
        "TODAY" -> dateKeyFmt.format(Date(serverNowMillis))
        "7D" -> {
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = serverNowMillis
                add(Calendar.DAY_OF_YEAR, -6)
            }
            dateKeyFmt.format(cal.time)
        }
        "30D" -> {
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = serverNowMillis
                add(Calendar.DAY_OF_YEAR, -29)
            }
            dateKeyFmt.format(cal.time)
        }
        else -> ""
    }
    val periodLabel = when (dateRangePreset) {
        "TODAY" -> "Hoy"
        "7D" -> "Últimos 7 días"
        "30D" -> "Últimos 30 días"
        else -> "Historial Completo"
    }

    val pendingAll = allInvoices.filter { it.isPendingValidation }
    val confirmedAll = allInvoices.filter { it.isValidatedConfirmed }
    val totalConfirmedAll = confirmedAll.sumOf { it.amount }
    val totalPendingAll = pendingAll.sumOf { it.amount }

    val distinctManagers = allInvoices
        .distinctBy { it.managerUserId }
        .map { it.managerUserId to it.managerName }

    val filteredHistory = allInvoices.filter { inv ->
        val matchesStatus = when (statusFilter) {
            "PENDING" -> inv.isPendingValidation
            "CONFIRMED" -> inv.isValidatedConfirmed
            "CANCELLED" -> inv.isCancelled
            else -> true
        }
        val matchesDate = minDateKey.isBlank() || inv.fundingDateKey >= minDateKey
        val matchesManager = selectedManagerId == "ALL" || inv.managerUserId == selectedManagerId
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        val matchesSearch = q.isBlank() ||
            inv.invoiceFolio.lowercase(Locale.ROOT).contains(q) ||
            inv.receiptFolio.lowercase(Locale.ROOT).contains(q) ||
            inv.managerName.lowercase(Locale.ROOT).contains(q) ||
            inv.concept.lowercase(Locale.ROOT).contains(q) ||
            inv.validatedByName.lowercase(Locale.ROOT).contains(q)
        matchesStatus && matchesDate && matchesManager && matchesSearch
    }

    // 1. Hero KPI Summary & Primary Action Button
    item(key = "caja_init_funding_hero") {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("caja_init_funding_hero_card")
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
                            text = "CAJA INICIAL — RECEPCIÓN DE GERENCIA",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Emisión de factura, validación de recepción en Caja y comprobante de recibido.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    InitFundingKpiBox(
                        label = "Recibido Caja Inicial",
                        value = formatMoney(totalConfirmedAll),
                        sub = "${confirmedAll.size} entrada(s)",
                        accent = RiskGreen,
                        modifier = Modifier.weight(1f)
                    )
                    InitFundingKpiBox(
                        label = "Por Validar",
                        value = formatMoney(totalPendingAll),
                        sub = "${pendingAll.size} factura(s)",
                        accent = RiskAmber,
                        modifier = Modifier.weight(1f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Saldo Actual en Caja Operativa (Capital Banca):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = formatMoney(currentCajaBalance),
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = ImperialTeal
                        )
                    }
                }

                Button(
                    onClick = onOpenCreateDialog,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("caja_init_funding_new_btn")
                ) {
                    Icon(Icons.Default.AddCard, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Nueva Entrada / Factura Caja Inicial", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    // 2. Priority Section: Pending Invoices Awaiting Validation
    if (pendingAll.isNotEmpty()) {
        item(key = "caja_init_funding_pending_banner") {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = RiskAmber.copy(alpha = 0.1f)),
                border = BorderStroke(1.5.dp, RiskAmber),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("caja_init_funding_pending_section")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.PendingActions, contentDescription = null, tint = RiskAmber)
                        Text(
                            text = "FACTURAS PENDIENTES DE VALIDACIÓN (${pendingAll.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskAmber
                        )
                    }
                    pendingAll.forEach { inv ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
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
                                            text = "Gerente: ${inv.managerName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${inv.concept} • ${dateTimeFmt.format(Date(inv.createdAt))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = formatMoney(inv.amount),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = RiskAmber
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { onRequestValidateInvoice(inv) },
                                        colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                        modifier = Modifier
                                            .weight(1.3f)
                                            .heightIn(min = 48.dp)
                                            .testTag("caja_init_validate_btn_${inv.id}")
                                    ) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Validar y Recibir", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { onViewInvoiceReport(inv) },
                                        modifier = Modifier
                                            .weight(0.95f)
                                            .heightIn(min = 48.dp)
                                            .testTag("caja_init_pending_print_${inv.id}")
                                    ) {
                                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Factura")
                                    }
                                    IconButton(
                                        onClick = { onRequestCancelInvoice(inv) },
                                        modifier = Modifier.testTag("caja_init_cancel_btn_${inv.id}")
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Anular factura", tint = RiskRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 3. History Filter Controls & Print History Button
    item(key = "caja_init_funding_history_header") {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "HISTORIAL DE ENTRADAS DE GERENCIA",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = boldAmountsAndCounts(
                                text = "${filteredHistory.size} registro(s) • Confirmado: ${formatMoney(filteredHistory.filter { it.isValidatedConfirmed }.sumOf { it.amount })}",
                                fontWeight = FontWeight.Black,
                                highlightColor = MaterialTheme.colorScheme.onSurface
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    FilledTonalButton(
                        enabled = filteredHistory.isNotEmpty(),
                        onClick = { onPrintHistory(periodLabel, filteredHistory) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("caja_init_print_history_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Imprimir", fontWeight = FontWeight.Bold)
                    }
                }

                // Status filters
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "ALL" to "Todas (${allInvoices.size})",
                        "CONFIRMED" to "Recibidas (${confirmedAll.size})",
                        "PENDING" to "Pendientes (${pendingAll.size})",
                        "CANCELLED" to "Anuladas (${allInvoices.count { it.isCancelled }})"
                    ).forEach { (key, label) ->
                        CompactFilterPill(
                            label = label,
                            selected = statusFilter == key,
                            onClick = { onStatusFilterChange(key) },
                            modifier = Modifier.testTag("caja_init_status_filter_$key")
                        )
                    }
                }

                // Date presets
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "ALL" to "Todo",
                        "TODAY" to "Hoy",
                        "7D" to "7 días",
                        "30D" to "30 días"
                    ).forEach { (key, label) ->
                        CompactFilterPill(
                            label = label,
                            selected = dateRangePreset == key,
                            onClick = { onDateRangePresetChange(key) },
                            modifier = Modifier.testTag("caja_init_date_filter_$key")
                        )
                    }
                }

                // Manager filter if more than 1 manager exists
                if (distinctManagers.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CompactFilterPill(
                            label = "Todos Gerentes",
                            selected = selectedManagerId == "ALL",
                            onClick = { onSelectedManagerIdChange("ALL") }
                        )
                        distinctManagers.forEach { (mgrId, mgrName) ->
                            CompactFilterPill(
                                label = mgrName,
                                selected = selectedManagerId == mgrId,
                                onClick = { onSelectedManagerIdChange(mgrId) }
                            )
                        }
                    }
                }

                CompactSearchField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = "Buscar folio, gerente, concepto o validador",
                    inputTestTag = "caja_init_history_search"
                )
            }
        }
    }

    // 4. History Items
    if (filteredHistory.isEmpty()) {
        item(key = "caja_init_funding_empty") {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Sin entradas registradas",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Registre una nueva factura de Caja Inicial desde Gerencia para comenzar el historial.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    } else {
        items(filteredHistory, key = { it.id }) { inv ->
            val badgeColor = when (inv.statusEnum) {
                CajaInitialFundingStatus.VALIDATED_CONFIRMED -> RiskGreen
                CajaInitialFundingStatus.PENDING_VALIDATION -> RiskAmber
                CajaInitialFundingStatus.CANCELLED -> RiskRed
            }
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("caja_init_history_card_${inv.id}")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = badgeColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = inv.statusEnum.labelEs,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = inv.invoiceFolio,
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Gerente: ${inv.managerName}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = inv.concept,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatMoney(inv.amount),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = badgeColor
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Emitida: ${dateTimeFmt.format(Date(inv.createdAt))} (${inv.createdByName})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = inv.deliveryMethod,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (inv.isValidatedConfirmed) {
                        Text(
                            text = "Recibo ${inv.receiptFolio} • Validado por ${inv.validatedByName} • Saldo Caja: ${formatMoney(inv.previousCajaBalance)} → ${formatMoney(inv.newCajaBalance)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = RiskGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else if (inv.isCancelled && inv.cancellationReason.isNotBlank()) {
                        Text(
                            text = "Anulada por ${inv.cancelledByName}: ${inv.cancellationReason}",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskRed
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onViewInvoiceReport(inv) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("caja_init_card_invoice_${inv.id}")
                        ) {
                            Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ver Factura")
                        }
                        if (inv.isValidatedConfirmed) {
                            Button(
                                onClick = { onViewReceiptReport(inv) },
                                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("caja_init_card_receipt_${inv.id}")
                            ) {
                                Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Recibido", fontWeight = FontWeight.Bold)
                            }
                        } else if (inv.isPendingValidation) {
                            Button(
                                onClick = { onRequestValidateInvoice(inv) },
                                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                modifier = Modifier
                                    .weight(1.1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Validar", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Dialog for issuing a new Caja Initial Funding Invoice from Management (Gerencia / Dueño).
 */
@Composable
fun CreateCajaInitialFundingDialog(
    actor: UserEntity,
    availableManagers: List<UserEntity>,
    onConfirmCreate: (
        manager: UserEntity,
        amount: Double,
        concept: String,
        deliveryMethod: String,
        notes: String,
        validateImmediately: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val selectableManagers = remember(availableManagers, actor) {
        val list = availableManagers.filter { it.roleEnum in listOf(UserRole.MANAGEMENT, UserRole.OWNER) }
        if (list.isNotEmpty()) list else listOf(actor)
    }
    var selectedManagerId by remember(selectableManagers) {
        mutableStateOf(
            selectableManagers.firstOrNull { it.id == actor.id }?.id
                ?: selectableManagers.firstOrNull { it.roleEnum == UserRole.MANAGEMENT }?.id
                ?: selectableManagers.first().id
        )
    }
    var amountText by remember { mutableStateOf("") }
    var conceptText by remember { mutableStateOf("Fondeo de Caja Inicial — Operaciones del Día") }
    var deliveryMethod by remember { mutableStateOf("Efectivo (C$)") }
    var notesText by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedManager = selectableManagers.firstOrNull { it.id == selectedManagerId } ?: selectableManagers.first()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Recibir Dinero para Caja Inicial", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Gerente / Dirección que entrega el dinero:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    selectableManagers.forEach { mgr ->
                        FilterChip(
                            selected = mgr.id == selectedManager.id,
                            onClick = { selectedManagerId = mgr.id },
                            label = { Text("${mgr.fullName} (${mgr.roleEnum.labelEs})") },
                            modifier = Modifier.testTag("caja_init_select_mgr_${mgr.id}")
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorMsg = null
                    },
                    singleLine = true,
                    label = { Text("Monto Caja Inicial (C$)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_init_amount_input")
                )

                OutlinedTextField(
                    value = conceptText,
                    onValueChange = { conceptText = it },
                    singleLine = true,
                    label = { Text("Concepto") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_init_concept_input")
                )

                Text(
                    text = "Medio de Entrega:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Efectivo (C$)", "Transferencia Bancaria", "Cheque").forEach { m ->
                        FilterChip(
                            selected = deliveryMethod == m,
                            onClick = { deliveryMethod = m },
                            label = { Text(m) }
                        )
                    }
                }

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Observaciones (opcional)") },
                    minLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("caja_init_notes_input")
                )

                errorMsg?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = RiskRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = {
                        val amt = amountText.replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (amt <= 0.0) {
                            errorMsg = "Ingrese un monto válido mayor a C$ 0.00."
                            return@OutlinedButton
                        }
                        onConfirmCreate(selectedManager, amt, conceptText, deliveryMethod, notesText, false)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("caja_init_create_pending_btn")
                ) {
                    Text("Emitir Factura")
                }
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                    onClick = {
                        val amt = amountText.replace(",", ".").toDoubleOrNull() ?: 0.0
                        if (amt <= 0.0) {
                            errorMsg = "Ingrese un monto válido mayor a C$ 0.00."
                            return@Button
                        }
                        onConfirmCreate(selectedManager, amt, conceptText, deliveryMethod, notesText, true)
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("caja_init_create_and_validate_btn")
                ) {
                    Text("Recibir y Validar", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun InitFundingKpiBox(
    label: String,
    value: String,
    sub: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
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
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
