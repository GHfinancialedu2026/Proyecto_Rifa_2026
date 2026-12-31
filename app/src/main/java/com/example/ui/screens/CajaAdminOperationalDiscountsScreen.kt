package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Discount
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.InvoiceDiscountEvaluationStatus
import com.example.data.repository.CajaAdminDeletedDiscountRow
import com.example.data.repository.CajaAdminOperationalDiscountRow
import com.example.data.repository.CajaAdminOverview
import com.example.data.repository.DeletedBillingDiscountReport
import com.example.ui.components.CompactFilterPill
import com.example.ui.components.CompactSearchField
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class DiscountsDialogTab(val label: String) {
    PENDING("Sin validar"),
    APPROVED("Aprobados"),
    DELETED("Eliminados")
}

/**
 * Popup dialog showing unsettled billing discounts grouped into 3 tabs:
 * - Sin validar (pending validation by Caja)
 * - Aprobados (validated by Caja, NOT yet deducted in any confirmed-paid invoice)
 * - Eliminados (deleted by Caja with priority notification sent to the Administrator)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CajaAdminOperationalDiscountsScreen(
    overview: CajaAdminOverview,
    serverNowMillis: Long,
    timeZone: TimeZone,
    canEvaluateDiscounts: Boolean,
    onEvaluateDiscount: (discountId: String, status: InvoiceDiscountEvaluationStatus, note: String) -> Unit,
    onDeleteDiscount: (discountId: String, reason: String, onDeleted: (DeletedBillingDiscountReport) -> Unit) -> Unit = { _, _, _ -> },
    onRestoreDeletedDiscount: (CajaAdminDeletedDiscountRow) -> Unit = {},
    onPrintDeletedReport: (DeletedBillingDiscountReport) -> Unit = {},
    onPrintReport: (periodLabel: String, filteredRows: List<CajaAdminOperationalDiscountRow>) -> Unit,
    onBack: () -> Unit
) {

    var selectedTab by remember { mutableStateOf(DiscountsDialogTab.PENDING) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedBoothFilter by remember { mutableStateOf("ALL") }
    var observingRow by remember { mutableStateOf<CajaAdminOperationalDiscountRow?>(null) }
    var observeReasonInput by remember { mutableStateOf("") }
    var deletingRow by remember { mutableStateOf<CajaAdminOperationalDiscountRow?>(null) }
    var deleteReasonInput by remember { mutableStateOf("") }
    var restoringDeletedRow by remember { mutableStateOf<CajaAdminDeletedDiscountRow?>(null) }
    var latestDeletionReport by remember { mutableStateOf<DeletedBillingDiscountReport?>(null) }

    val dateTimeFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }

    val pendingRows = overview.unapprovedPendingDiscounts
    val approvedRows = overview.approvedUnsettledDiscounts
    val deletedRows = overview.deletedDiscountsHistory

    val activeDiscountRows = when (selectedTab) {
        DiscountsDialogTab.PENDING -> pendingRows
        DiscountsDialogTab.APPROVED -> approvedRows
        DiscountsDialogTab.DELETED -> emptyList()
    }

    val boothsForFilter = remember(selectedTab, activeDiscountRows, deletedRows) {
        when (selectedTab) {
            DiscountsDialogTab.DELETED -> deletedRows
                .map { it.boothLabel.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
                .map { label -> label to label }
            else -> activeDiscountRows
                .filter { it.boothId.isNotBlank() }
                .distinctBy { it.boothId }
                .sortedBy { it.boothCode }
                .map { row -> row.boothId to "${row.boothCode} ${row.boothName}".trim() }
        }
    }

    LaunchedEffect(selectedTab, boothsForFilter) {
        if (selectedBoothFilter != "ALL" && boothsForFilter.none { it.first == selectedBoothFilter }) {
            selectedBoothFilter = "ALL"
        }
    }

    val filteredDiscountRows = remember(activeDiscountRows, searchQuery, selectedBoothFilter) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        activeDiscountRows.filter { row ->
            val matchesBooth = selectedBoothFilter == "ALL" || row.boothId == selectedBoothFilter
            val matchesQuery = q.isBlank() ||
                row.reason.lowercase(Locale.ROOT).contains(q) ||
                row.categoryLabel.lowercase(Locale.ROOT).contains(q) ||
                row.boothName.lowercase(Locale.ROOT).contains(q) ||
                row.boothCode.lowercase(Locale.ROOT).contains(q) ||
                row.invoiceFolio.lowercase(Locale.ROOT).contains(q) ||
                row.sellerName.lowercase(Locale.ROOT).contains(q) ||
                row.detailedByName.lowercase(Locale.ROOT).contains(q) ||
                row.detailedByRoleLabel.lowercase(Locale.ROOT).contains(q)
            matchesBooth && matchesQuery
        }
    }

    val filteredDeletedRows = remember(deletedRows, searchQuery, selectedBoothFilter) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        deletedRows.filter { row ->
            val matchesBooth = selectedBoothFilter == "ALL" || row.boothLabel.trim() == selectedBoothFilter
            val matchesQuery = q.isBlank() ||
                row.reason.lowercase(Locale.ROOT).contains(q) ||
                row.discountTypeLabel.lowercase(Locale.ROOT).contains(q) ||
                row.boothLabel.lowercase(Locale.ROOT).contains(q) ||
                row.invoiceFolio.lowercase(Locale.ROOT).contains(q) ||
                row.reportFolio.lowercase(Locale.ROOT).contains(q) ||
                row.detailedByName.lowercase(Locale.ROOT).contains(q) ||
                row.detailedByRoleLabel.lowercase(Locale.ROOT).contains(q) ||
                row.deletedByName.lowercase(Locale.ROOT).contains(q)
            matchesBooth && matchesQuery
        }
    }

    val activeAccent = when (selectedTab) {
        DiscountsDialogTab.PENDING -> RiskAmber
        DiscountsDialogTab.APPROVED -> RiskGreen
        DiscountsDialogTab.DELETED -> RiskRed
    }
    val activeCount = if (selectedTab == DiscountsDialogTab.DELETED) filteredDeletedRows.size else filteredDiscountRows.size
    val activeSum = if (selectedTab == DiscountsDialogTab.DELETED) {
        filteredDeletedRows.sumOf { it.amount }
    } else {
        filteredDiscountRows.sumOf { it.amount }
    }
    val activePanelTitle = when (selectedTab) {
        DiscountsDialogTab.PENDING -> "Descuentos Sin Validar (Por Aprobar)"
        DiscountsDialogTab.APPROVED -> "Descuentos Aprobados (Aún sin descontar)"
        DiscountsDialogTab.DELETED -> "Descuentos Eliminados por Caja"
    }
    val activePanelDescription = when (selectedTab) {
        DiscountsDialogTab.PENDING -> "Descuentos declarados por Administrador, Rotador y Vendedor (Pago Fijo), aún no descontados. Solo los validados se restan de la factura."
        DiscountsDialogTab.APPROVED -> "Validados por Caja (Admin, Rotador y Vendedor Pago Fijo) y pendientes de descontarse en la próxima factura."
        DiscountsDialogTab.DELETED -> "Registros eliminados por Caja con notificación prioritaria al Admin. Puede mover cualquiera nuevamente a 'Sin validar' para verificarlo."
    }
    val rangeLabel = when (selectedTab) {
        DiscountsDialogTab.PENDING -> "Sin validar (aún no descontados)"
        DiscountsDialogTab.APPROVED -> "Aprobados (pendientes de facturar)"
        DiscountsDialogTab.DELETED -> "Eliminados por Caja"
    }

    val printableRows = remember(selectedTab, filteredDiscountRows, filteredDeletedRows) {
        if (selectedTab == DiscountsDialogTab.DELETED) {
            filteredDeletedRows.map { del ->
                CajaAdminOperationalDiscountRow(
                    id = del.id,
                    sourceLabel = "Eliminado Caja",
                    categoryLabel = del.discountTypeLabel,
                    reason = del.reason,
                    dateKey = "",
                    dateMillis = del.deletedAtMillis,
                    amount = del.amount,
                    boothId = "",
                    boothCode = "",
                    boothName = del.boothLabel,
                    invoiceFolio = del.invoiceFolio,
                    detailedByName = del.deletedByName.ifBlank { del.detailedByName },
                    evaluationStatus = null,
                    evaluationNote = del.reportFolio.takeIf { it.isNotBlank() }?.let { "Reporte $it" }.orEmpty(),
                    discountEntityId = null,
                    isLinkedToPendingInvoice = false,
                    sellerName = "",
                    invoiceId = "",
                    isBillingDiscount = true,
                    isSettledInPaidCajaInvoice = false
                )
            }
        } else {
            filteredDiscountRows
        }
    }

    Dialog(
        onDismissRequest = onBack,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 580.dp)
                .fillMaxHeight(0.88f)
                .testTag("caja_op_discounts_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Dialog Header
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Discount,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Descuentos del Administrador",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${overview.admin.fullName} • Aún no descontados",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onPrintReport(rangeLabel, printableRows) },
                                enabled = printableRows.isNotEmpty(),
                                modifier = Modifier.testTag("caja_op_discounts_print_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Print,
                                    contentDescription = "Imprimir descuentos visibles",
                                    tint = MaterialTheme.colorScheme.onPrimary.copy(
                                        alpha = if (printableRows.isNotEmpty()) 1f else 0.4f
                                    )
                                )
                            }
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("caja_op_discounts_back_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar descuentos",
                                    tint = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                }

                // 3-Option Status Selector Tabs (Sin validar / Aprobados / Eliminados)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val tabConfigs = listOf(
                        Triple(DiscountsDialogTab.PENDING, pendingRows.size, RiskAmber),
                        Triple(DiscountsDialogTab.APPROVED, approvedRows.size, RiskGreen),
                        Triple(DiscountsDialogTab.DELETED, deletedRows.size, RiskRed)
                    )
                    tabConfigs.forEach { (tab, count, accent) ->
                        val isSelected = selectedTab == tab
                        val tag = when (tab) {
                            DiscountsDialogTab.PENDING -> "caja_op_discounts_tab_pending"
                            DiscountsDialogTab.APPROVED -> "caja_op_discounts_tab_approved"
                            DiscountsDialogTab.DELETED -> "caja_op_discounts_tab_deleted"
                        }
                        Surface(
                            onClick = { selectedTab = tab },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$count",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("caja_op_discounts_screen"),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Descriptive Summary Panel with Count & Total Sum for active tab
                    item(key = "op_discounts_summary_panel") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = activeAccent.copy(alpha = 0.08f),
                            border = BorderStroke(1.25.dp, activeAccent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("caja_op_discounts_summary_panel")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = activePanelTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = activeAccent
                                    )
                                    Text(
                                        text = activePanelDescription,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    DiscountKpiTile(
                                        label = "Cantidad",
                                        value = "$activeCount",
                                        sub = "descuento(s)",
                                        accent = activeAccent,
                                        modifier = Modifier.weight(0.8f)
                                    )
                                    DiscountKpiTile(
                                        label = "Sumatoria Total",
                                        value = formatMoney(activeSum),
                                        sub = selectedTab.label,
                                        accent = activeAccent,
                                        modifier = Modifier.weight(1.2f)
                                    )
                                }
                            }
                        }
                    }

                    // Booth Filter (Compact)
                    if (boothsForFilter.isNotEmpty()) {
                        item(key = "op_discounts_booth_filters") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CompactFilterPill(
                                    label = "Todos puestos",
                                    selected = selectedBoothFilter == "ALL",
                                    onClick = { selectedBoothFilter = "ALL" },
                                    modifier = Modifier.testTag("caja_op_discounts_booth_ALL")
                                )
                                boothsForFilter.forEach { (key, label) ->
                                    CompactFilterPill(
                                        label = label,
                                        selected = selectedBoothFilter == key,
                                        onClick = { selectedBoothFilter = key },
                                        modifier = Modifier.testTag("caja_op_discounts_booth_$key")
                                    )
                                }
                            }
                        }
                    }

                    // Compact Search Field
                    item(key = "op_discounts_search") {
                        CompactSearchField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = "Buscar motivo, puesto, folio o responsable",
                            inputTestTag = "caja_op_discounts_search_field"
                        )
                    }

                    if (selectedTab == DiscountsDialogTab.DELETED) {
                        if (filteredDeletedRows.isEmpty()) {
                            item(key = "op_discounts_deleted_empty") {
                                EmptyDiscountsTabCard(
                                    title = "Sin descuentos eliminados",
                                    subtitle = "No hay registros de descuentos eliminados por Caja para este administrador."
                                )
                            }
                        } else {
                            items(filteredDeletedRows, key = { it.id }) { row ->
                                DeletedDiscountHistoryCard(
                                    row = row,
                                    canRestore = canEvaluateDiscounts,
                                    onRestoreToVerify = { restoringDeletedRow = row }
                                )
                            }
                        }
                    } else {
                        if (filteredDiscountRows.isEmpty()) {
                            item(key = "op_discounts_empty") {
                                EmptyDiscountsTabCard(
                                    title = if (selectedTab == DiscountsDialogTab.PENDING) {
                                        "Sin descuentos pendientes por validar"
                                    } else {
                                        "Sin descuentos aprobados pendientes de facturar"
                                    },
                                    subtitle = if (selectedTab == DiscountsDialogTab.PENDING) {
                                        "Todos los descuentos registrados ya fueron aprobados o descontados en facturas anteriores."
                                    } else {
                                        "Apruebe descuentos en la pestaña 'Sin validar' para que se descuenten de la factura actual."
                                    }
                                )
                            }
                        } else {
                            items(filteredDiscountRows, key = { it.id }) { row ->
                                OperationalDiscountHistoryCard(
                                    row = row,
                                    formattedDate = dateTimeFmt.format(Date(row.dateMillis)),
                                    canEvaluate = canEvaluateDiscounts && row.discountEntityId != null,
                                    onApprove = {
                                        row.discountEntityId?.let { id ->
                                            onEvaluateDiscount(id, InvoiceDiscountEvaluationStatus.APPROVED, "Aprobado por Caja")
                                        }
                                    },
                                    onObserve = {
                                        observingRow = row
                                        observeReasonInput = row.evaluationNote
                                    },
                                    onDelete = {
                                        deletingRow = row
                                        deleteReasonInput = ""
                                    }
                                )
                            }
                        }
                    }
                }

                // Dialog Footer
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("caja_op_discounts_close_footer_btn")
                    ) {
                        Text("Cerrar", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    val targetRestore = restoringDeletedRow
    if (targetRestore != null) {
        val declarerText = buildString {
            append(targetRestore.detailedByName.ifBlank { "No especificado" })
            if (targetRestore.detailedByRoleLabel.isNotBlank()) {
                append(" (${targetRestore.detailedByRoleLabel})")
            }
        }
        AlertDialog(
            onDismissRequest = { restoringDeletedRow = null },
            icon = { Icon(Icons.Default.Restore, contentDescription = null, tint = RiskAmber) },
            title = {
                Text(
                    text = "Cambiar a Verificar",
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${targetRestore.discountTypeLabel} (-${formatMoney(targetRestore.amount)})",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed
                    )
                    Text(
                        text = "Declarado por: $declarerText",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "El descuento saldrá de 'Eliminados' y pasará a 'Sin validar' para que Caja pueda volver a revisarlo y aprobarlo o eliminarlo.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        restoringDeletedRow = null
                        onRestoreDeletedDiscount(targetRestore)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskAmber, contentColor = Color.White),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("caja_op_deleted_restore_confirm_btn")
                ) {
                    Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Mover a Verificar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { restoringDeletedRow = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    val targetObserve = observingRow
    if (targetObserve != null && targetObserve.discountEntityId != null) {
        AlertDialog(
            onDismissRequest = { observingRow = null },
            title = { Text("Observar Descuento", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${targetObserve.categoryLabel} • ${formatMoney(targetObserve.amount)} (${targetObserve.boothName})",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = observeReasonInput,
                        onValueChange = { observeReasonInput = it },
                        label = { Text("Motivo de observación de Caja") },
                        minLines = 2,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_op_discount_observe_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEvaluateDiscount(
                            targetObserve.discountEntityId,
                            InvoiceDiscountEvaluationStatus.OBSERVED,
                            observeReasonInput.trim().ifBlank { "Observado por Depto. de Caja" }
                        )
                        observingRow = null
                    },
                    modifier = Modifier.testTag("caja_op_discount_observe_confirm_btn")
                ) {
                    Text("Guardar Observación")
                }
            },
            dismissButton = {
                TextButton(onClick = { observingRow = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    val targetDelete = deletingRow
    if (targetDelete != null && targetDelete.discountEntityId != null) {
        val quickDeleteReasons = listOf(
            "Sin comprobante físico",
            "Duplicado en factura",
            "Monto incorrecto",
            "No corresponde a facturación"
        )
        val validDeleteReason = deleteReasonInput.trim().length >= 3
        AlertDialog(
            onDismissRequest = { deletingRow = null },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = RiskRed) },
            title = { Text("Eliminar Descuento de Factura", fontWeight = FontWeight.ExtraBold, color = RiskRed) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${targetDelete.categoryLabel} (-${formatMoney(targetDelete.amount)}) • Folio ${targetDelete.invoiceFolio}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Al eliminarlo se generará un reporte de eliminación y se enviará una notificación de prioridad al Administrador ${overview.admin.fullName}.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        quickDeleteReasons.forEach { reason ->
                            CompactFilterPill(
                                label = reason,
                                selected = deleteReasonInput.trim() == reason,
                                onClick = { deleteReasonInput = reason }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = deleteReasonInput,
                        onValueChange = { deleteReasonInput = it },
                        label = { Text("Motivo de eliminación (obligatorio)") },
                        placeholder = { Text("Explique por qué se elimina este descuento...") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_op_discount_delete_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val id = targetDelete.discountEntityId
                        val r = deleteReasonInput.trim()
                        deletingRow = null
                        onDeleteDiscount(id, r) { report ->
                            latestDeletionReport = report
                        }
                    },
                    enabled = validDeleteReason,
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed, contentColor = Color.White),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("caja_op_discount_delete_confirm_btn")
                ) {
                    Text("Eliminar y Notificar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { deletingRow = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancelar")
                }
            }
        )
    }

    latestDeletionReport?.let { report ->
        DeletedBillingDiscountReportDialog(
            report = report,
            timeZone = timeZone,
            onPrint = { onPrintDeletedReport(report) },
            onDismiss = { latestDeletionReport = null }
        )
    }
}

@Composable
fun DeletedBillingDiscountReportDialog(
    report: DeletedBillingDiscountReport,
    timeZone: TimeZone,
    onPrint: () -> Unit,
    onDismiss: () -> Unit
) {
    val dateFmt = remember(timeZone) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = timeZone }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = RiskRed) },
        title = {
            Text(
                text = "Reporte de Eliminación (${report.reportFolio})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = RiskRed
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Factura: ${report.invoiceFolio}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                Text("Admin: ${report.adminName}", style = MaterialTheme.typography.bodySmall)
                if (report.sellerName.isNotBlank()) {
                    Text("Vendedor: ${report.sellerName}", style = MaterialTheme.typography.bodySmall)
                }
                Text("Puesto: ${report.boothName}", style = MaterialTheme.typography.bodySmall)
                Text("Descuento: ${report.discountTypeLabel} (-${formatMoney(report.amount)})", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, color = RiskRed)
                if (report.originalDetail.isNotBlank()) {
                    Text("Detalle: ${report.originalDetail}", style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
                Text("Eliminado por: ${report.deletedByName}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                Text("Fecha: ${dateFmt.format(Date(report.deletedAtMillis))}", style = MaterialTheme.typography.labelSmall)
                Text("Motivo: ${report.deletionReason}", style = MaterialTheme.typography.bodySmall, color = RiskRed, fontWeight = FontWeight.Bold)
                if (report.invoiceRecalculated && report.updatedInvoiceTotal != null) {
                    Text("Nuevo total factura: ${formatMoney(report.updatedInvoiceTotal)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.ExtraBold, color = RiskGreen)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = RiskAmber.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Notificación de prioridad enviada al Administrador.",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = RiskAmber,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onPrint,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("deleted_discount_report_print_btn")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Imprimir Reporte")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
private fun DiscountKpiTile(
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

@Composable
private fun OperationalDiscountHistoryCard(
    row: CajaAdminOperationalDiscountRow,
    formattedDate: String,
    canEvaluate: Boolean,
    onApprove: () -> Unit,
    onObserve: () -> Unit,
    onDelete: () -> Unit
) {
    val statusBadgeColor = when (row.evaluationStatus) {
        InvoiceDiscountEvaluationStatus.APPROVED -> RiskGreen
        InvoiceDiscountEvaluationStatus.OBSERVED -> RiskRed
        InvoiceDiscountEvaluationStatus.PENDING_REVIEW -> RiskAmber
        InvoiceDiscountEvaluationStatus.DELETED_BY_CAJA -> RiskRed
        null -> ImperialTeal
    }
    val statusBadgeText = when (row.evaluationStatus) {
        InvoiceDiscountEvaluationStatus.APPROVED -> "Aprobado Caja"
        InvoiceDiscountEvaluationStatus.OBSERVED -> "Observado"
        InvoiceDiscountEvaluationStatus.PENDING_REVIEW -> "Pendiente Revisión"
        InvoiceDiscountEvaluationStatus.DELETED_BY_CAJA -> "Eliminado Caja"
        null -> row.sourceLabel
    }

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_op_discount_card_${row.id}")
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
                            color = statusBadgeColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = statusBadgeText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = statusBadgeColor,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Text(
                            text = row.categoryLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = row.reason.ifBlank { "Sin motivo detallado" },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = formatMoney(row.amount),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = RiskRed
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Puesto: ${if (row.boothCode.isNotBlank()) "${row.boothCode} • " else ""}${row.boothName}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formattedDate,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val declarerRoleAccent = when {
                row.detailedByRoleLabel.contains("Rotador", ignoreCase = true) -> ImperialTeal
                row.detailedByRoleLabel.contains("Vendedor", ignoreCase = true) -> RiskAmber
                else -> MaterialTheme.colorScheme.primary
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = declarerRoleAccent.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, declarerRoleAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Declarado por",
                            tint = declarerRoleAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Declaró: ${row.detailedByName.ifBlank { "—" }}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (row.detailedByRoleLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = declarerRoleAccent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = row.detailedByRoleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = declarerRoleAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (row.invoiceFolio.isNotBlank()) {
                Text(
                    text = "Folio: ${row.invoiceFolio}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (row.evaluationNote.isNotBlank()) {
                Text(
                    text = "Nota Caja: ${row.evaluationNote}",
                    style = MaterialTheme.typography.labelSmall,
                    color = statusBadgeColor,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (row.sellerName.isNotBlank()) {
                Text(
                    text = "Vendedor: ${row.sellerName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (canEvaluate) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("caja_op_discount_delete_btn_${row.id}")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Eliminar descuento", modifier = Modifier.size(16.dp), tint = RiskRed)
                        Spacer(Modifier.width(4.dp))
                        Text("Eliminar", color = RiskRed, fontWeight = FontWeight.Bold)
                    }
                    if (row.evaluationStatus != InvoiceDiscountEvaluationStatus.APPROVED) {
                        Button(
                            onClick = onApprove,
                            colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("caja_op_discount_approve_btn_${row.id}")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Aprobar descuento", modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Aprobar", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDiscountsTabCard(
    title: String,
    subtitle: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DeletedDiscountHistoryCard(
    row: CajaAdminDeletedDiscountRow,
    canRestore: Boolean,
    onRestoreToVerify: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = RiskRed.copy(alpha = 0.05f)),
        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("caja_op_deleted_discount_card_${row.id}")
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
                            color = RiskRed.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = RiskRed,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(Modifier.width(3.dp))
                                Text(
                                    text = "Notif. Prioridad Admin",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                            }
                        }
                        if (row.reportFolio.isNotBlank()) {
                            Text(
                                text = row.reportFolio,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.Bold,
                                color = RiskRed
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = row.discountTypeLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "-${formatMoney(row.amount)}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = RiskRed
                )
            }

            HorizontalDivider(color = RiskRed.copy(alpha = 0.2f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Puesto: ${row.boothLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                if (row.dateLabel.isNotBlank()) {
                    Text(
                        text = row.dateLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (row.invoiceFolio.isNotBlank()) {
                Text(
                    text = "Factura: ${row.invoiceFolio}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            val delDeclarerAccent = when {
                row.detailedByRoleLabel.contains("Rotador", ignoreCase = true) -> ImperialTeal
                row.detailedByRoleLabel.contains("Vendedor", ignoreCase = true) -> RiskAmber
                else -> MaterialTheme.colorScheme.primary
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = delDeclarerAccent.copy(alpha = 0.09f),
                border = BorderStroke(1.dp, delDeclarerAccent.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = "Declarado por",
                            tint = delDeclarerAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Declaró: ${row.detailedByName.ifBlank { "No especificado" }}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (row.detailedByRoleLabel.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = delDeclarerAccent.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = row.detailedByRoleLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = delDeclarerAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (row.deletedByName.isNotBlank()) {
                Text(
                    text = "Eliminó Caja: ${row.deletedByName}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = RiskRed.copy(alpha = 0.1f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Motivo eliminación: ${row.reason}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = RiskRed,
                    modifier = Modifier.padding(8.dp)
                )
            }

            if (canRestore) {
                OutlinedButton(
                    onClick = onRestoreToVerify,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskAmber),
                    border = BorderStroke(1.2.dp, RiskAmber),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("caja_op_deleted_restore_btn_${row.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = "Cambiar de eliminado a verificar",
                        modifier = Modifier.size(18.dp),
                        tint = RiskAmber
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Cambiar a Verificar (Sin validar)",
                        color = RiskAmber,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}

