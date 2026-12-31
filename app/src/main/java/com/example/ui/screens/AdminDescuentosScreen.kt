package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.CajaAdminCollectionEngine
import com.example.ui.components.CompactFilterPill
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Dedicated "Descuentos Admin" workspace in the Administrator Department (`AppSection.ADMIN_DESCUENTOS`).
 * Allows an Administrator to submit discounts to Caja to be deducted from billing (either as a general
 * billing discount or attached directly to an open generated Caja invoice for validation before payment),
 * review submitted discount statuses, and read priority deletion reports sent by Caja.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminDescuentosScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val actor = uiState.currentUser ?: return
    if (actor.compEnum != CompensationType.FIXED) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(20.dp)
                .testTag("admin_descuentos_restricted"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.2.dp, RiskRed.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Acceso restringido",
                        tint = RiskRed,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "Solo Administradores de Salario Fijo",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "La opción para agregar descuentos a Caja y a facturas generadas está disponible únicamente para Administradores de tipo Salario Fijo. Los Administradores por comisión no tienen habilitada esta función.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }
    val activeTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val dateFmt = remember(activeTimeZone) {
        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { this.timeZone = activeTimeZone }
    }

    var selectedType by remember(actor.id) { mutableStateOf(InvoiceDiscountType.ENERGIA) }
    var amountText by remember(actor.id) { mutableStateOf("") }
    var detailText by remember(actor.id) { mutableStateOf("") }
    var selectedBoothId by remember(actor.id) { mutableStateOf<String?>(null) }
    var applyToOpenInvoice by remember(actor.id) { mutableStateOf(false) }
    var filterMode by remember(actor.id) { mutableStateOf("ALL") } // ALL, PENDING, APPROVED, OBSERVED

    val openSentInvoice = remember(uiState.scopedCajaAdminInvoices) {
        uiState.scopedCajaAdminInvoices.firstOrNull {
            it.statusEnum == CajaAdminInvoiceStatus.SENT_TO_ADMIN
        }
    }
    val adminBillingDiscounts = remember(uiState.scopedCollectionInvoiceDiscounts, actor.id) {
        uiState.scopedCollectionInvoiceDiscounts
            .filter {
                it.adminId == actor.id &&
                    it.detailedByRole == UserRole.ADMINISTRATOR.name &&
                    !CajaAdminCollectionEngine.isCajaFixedCatalogOrPayment(it.invoiceId)
            }
            .sortedByDescending { it.discountDateMillis }
    }
    val deletedAlerts = uiState.activeDiscountDeletedAlerts

    val nowMs = uiState.serverClock.currentServerMillis()
    val currentYearMonth = remember(nowMs, activeTimeZone.id) {
        com.example.data.repository.BoothMonthlyUtilitiesEngine.yearMonthKeyOf(nowMs, activeTimeZone)
    }
    val adminAssignedBooths = remember(uiState.scopedBooths, actor.id) {
        uiState.scopedBooths
            .filter { it.adminId == actor.id }
            .sortedBy { it.name.lowercase(Locale.US) }
    }
    val isUtilityTypeSelected = com.example.data.repository.BoothMonthlyUtilitiesEngine.isUtilityType(selectedType)
    val paidBoothReasonsForSelectedType = remember(
        uiState.scopedCollectionInvoiceDiscounts,
        adminAssignedBooths,
        selectedType,
        currentYearMonth,
        activeTimeZone.id
    ) {
        if (!isUtilityTypeSelected) emptyMap()
        else adminAssignedBooths.mapNotNull { booth ->
            val existing = com.example.data.repository.BoothMonthlyUtilitiesEngine.findMonthlyUtilityPayment(
                discounts = uiState.scopedCollectionInvoiceDiscounts,
                boothId = booth.id,
                type = selectedType,
                yearMonthKey = currentYearMonth,
                timeZone = activeTimeZone
            )
            if (existing != null) {
                val who = existing.detailedByName.ifBlank { "otro usuario" }
                booth.id to "Pagado por $who"
            } else null
        }.toMap()
    }
    LaunchedEffect(selectedType, paidBoothReasonsForSelectedType) {
        if (isUtilityTypeSelected && selectedBoothId != null && selectedBoothId in paidBoothReasonsForSelectedType) {
            selectedBoothId = null
        }
    }

    val filteredDiscounts = remember(adminBillingDiscounts, filterMode) {
        when (filterMode) {
            "PENDING" -> adminBillingDiscounts.filter { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.PENDING_REVIEW }
            "APPROVED" -> adminBillingDiscounts.filter { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.APPROVED }
            "OBSERVED" -> adminBillingDiscounts.filter { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.OBSERVED }
            else -> adminBillingDiscounts
        }
    }

    val pendingTotal = remember(adminBillingDiscounts) {
        adminBillingDiscounts.filter { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.PENDING_REVIEW }.sumOf { it.amount }
    }
    val approvedTotal = remember(adminBillingDiscounts) {
        adminBillingDiscounts.filter { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.APPROVED }.sumOf { it.amount }
    }

    val selectedBooth = adminAssignedBooths.firstOrNull { it.id == selectedBoothId }
    val selectedBoothLockedForUtility = isUtilityTypeSelected && (selectedBooth == null || selectedBooth.id in paidBoothReasonsForSelectedType)
    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val canSubmit = parsedAmount > 0.005 && detailText.trim().length >= 3 && !selectedBoothLockedForUtility

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("admin_descuentos_screen"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Priority alerts for discounts deleted by Caja
        if (deletedAlerts.isNotEmpty()) {
            item(key = "admin_descuentos_deleted_alerts") {
                AdminDeletedDiscountsPriorityBanner(
                    alerts = deletedAlerts,
                    dateFmt = dateFmt,
                    onAcknowledge = { alert -> viewModel.resolveFraudAlert(alert) }
                )
            }
        }

        // KPI Header
        item(key = "admin_descuentos_kpis") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RiskAmber.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Pendientes Caja",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatMoney(pendingTotal),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = RiskAmber
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RiskGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.45f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = "Aprobados Caja",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatMoney(approvedTotal),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = RiskGreen
                        )
                    }
                }
            }
        }

        // Form Card: Submit a new discount to Caja
        item(key = "admin_descuentos_form_card") {
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_descuentos_form_card")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Discount,
                            contentDescription = "Agregar descuento a Caja",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column {
                            Text(
                                text = "Agregar Descuento a Caja",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "Envía un descuento para que Caja lo verifique y descuente de tu facturación.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Destination selector if there is an open generated invoice from Caja
                    if (openSentInvoice != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RiskAmber.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Aplicar a factura ${openSentInvoice.invoiceFolio}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskAmber
                                    )
                                    Text(
                                        text = "Se enviará a Caja para validar cambios antes de pagar.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = applyToOpenInvoice,
                                    onCheckedChange = { applyToOpenInvoice = it },
                                    modifier = Modifier.testTag("admin_descuento_apply_open_invoice_switch")
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InvoiceDiscountType.UTILERIA_TYPES.forEach { dt ->
                            CompactFilterPill(
                                label = dt.labelEs,
                                selected = selectedType == dt,
                                onClick = { selectedType = dt },
                                modifier = Modifier.testTag("admin_descuento_type_${dt.name.lowercase(Locale.ROOT)}")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it == '.' }
                            if (clean.count { it == '.' } <= 1) amountText = clean
                        },
                        label = { Text("Monto del descuento (C$)") },
                        prefix = { Text("C$ ") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_descuento_amount_input")
                    )

                    OutlinedTextField(
                        value = detailText,
                        onValueChange = { detailText = it },
                        label = { Text("Motivo / Detalle del descuento") },
                        placeholder = { Text("Ej: Pago recibo de luz puesto central...") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_descuento_detail_input")
                    )

                    if (adminAssignedBooths.isNotEmpty() || isUtilityTypeSelected) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (isUtilityTypeSelected) {
                                    "Seleccione el puesto asignado para ${selectedType.labelEs} (${com.example.data.repository.BoothMonthlyUtilitiesEngine.monthLabelEs(currentYearMonth)} • 01–${com.example.data.repository.BoothMonthlyUtilitiesEngine.daysInMonth(currentYearMonth)}):"
                                } else {
                                    "Puesto asignado (opcional):"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isUtilityTypeSelected && selectedBooth == null) RiskAmber else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (adminAssignedBooths.isEmpty()) {
                                Text(
                                    text = "No tienes puestos asignados para registrar ${selectedType.labelEs}.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RiskRed
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (!isUtilityTypeSelected) {
                                        CompactFilterPill(
                                            label = "General Facturación",
                                            selected = selectedBoothId == null,
                                            onClick = { selectedBoothId = null }
                                        )
                                    }
                                    adminAssignedBooths.forEach { booth ->
                                        val lockedReason = paidBoothReasonsForSelectedType[booth.id]
                                        val isLocked = lockedReason != null
                                        FilterChip(
                                            selected = !isLocked && selectedBoothId == booth.id,
                                            enabled = !isLocked,
                                            onClick = {
                                                if (!isLocked) {
                                                    selectedBoothId = booth.id
                                                    if (isUtilityTypeSelected) {
                                                        val suggested = com.example.data.repository.BoothMonthlyUtilitiesEngine.configuredAmountFor(booth, selectedType)
                                                        if (suggested > 0.005) {
                                                            amountText = if (suggested % 1.0 == 0.0) suggested.toInt().toString() else "%.2f".format(Locale.US, suggested)
                                                        }
                                                    }
                                                }
                                            },
                                            leadingIcon = if (isLocked) {
                                                {
                                                    Icon(
                                                        imageVector = Icons.Default.Lock,
                                                        contentDescription = "Puesto ya pagado este mes",
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            } else null,
                                            label = {
                                                val tag = if (isLocked) " (Pagado)" else ""
                                                Text("${booth.boothCode.ifBlank { booth.name }}$tag", maxLines = 1)
                                            },
                                            modifier = Modifier
                                                .heightIn(min = 40.dp)
                                                .testTag("admin_descuento_booth_${booth.id}")
                                        )
                                    }
                                }
                                if (isUtilityTypeSelected && paidBoothReasonsForSelectedType.isNotEmpty()) {
                                    Text(
                                        text = "🔒 Los puestos marcados como (Pagado) ya tienen un registro de ${selectedType.labelEs} este mes (01–${com.example.data.repository.BoothMonthlyUtilitiesEngine.daysInMonth(currentYearMonth)}) y no pueden volver a seleccionarse.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskAmber
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val chosenBooth = adminAssignedBooths.firstOrNull { it.id == selectedBoothId }
                            if (applyToOpenInvoice && openSentInvoice != null) {
                                viewModel.adminSubmitCajaInvoiceDiscountChanges(
                                    cajaInvoice = openSentInvoice,
                                    drafts = listOf(
                                        InvoiceDiscountDraft(
                                            type = selectedType,
                                            amount = parsedAmount,
                                            detail = detailText.trim()
                                        )
                                    ),
                                    booth = chosenBooth,
                                    onSubmitted = {
                                        amountText = ""
                                        detailText = ""
                                        applyToOpenInvoice = false
                                    }
                                )
                            } else {
                                viewModel.submitAdminDirectCajaDiscount(
                                    type = selectedType,
                                    amount = parsedAmount,
                                    detail = detailText.trim(),
                                    booth = chosenBooth,
                                    onSubmitted = {
                                        amountText = ""
                                        detailText = ""
                                    }
                                )
                            }
                        },
                        enabled = canSubmit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("admin_descuento_submit_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (applyToOpenInvoice && openSentInvoice != null) {
                                "Enviar Descuento en Factura a Validar"
                            } else {
                                "Enviar Descuento a Caja"
                            },
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // Compact Status Filter Row for Admin's submitted discounts
        item(key = "admin_descuentos_filter_row") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "ALL" to "Todos (${adminBillingDiscounts.size})",
                    "PENDING" to "Pendientes",
                    "APPROVED" to "Aprobados",
                    "OBSERVED" to "Revisar"
                ).forEach { (key, label) ->
                    CompactFilterPill(
                        label = label,
                        selected = filterMode == key,
                        onClick = { filterMode = key },
                        modifier = Modifier.testTag("admin_descuentos_filter_$key")
                    )
                }
            }
        }

        if (filteredDiscounts.isEmpty()) {
            item(key = "admin_descuentos_empty") {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Sin descuentos registrados",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Agrega un descuento arriba para que Caja lo revise y aplique en tu facturación.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredDiscounts, key = { it.id }) { disc ->
                val statusColor = when (disc.evaluationStatusEnum) {
                    InvoiceDiscountEvaluationStatus.APPROVED -> RiskGreen
                    InvoiceDiscountEvaluationStatus.OBSERVED -> RiskRed
                    InvoiceDiscountEvaluationStatus.PENDING_REVIEW -> RiskAmber
                }
                val statusLabel = when (disc.evaluationStatusEnum) {
                    InvoiceDiscountEvaluationStatus.APPROVED -> "Aprobado por Caja"
                    InvoiceDiscountEvaluationStatus.OBSERVED -> "Revisar"
                    InvoiceDiscountEvaluationStatus.PENDING_REVIEW -> "Pendiente Caja"
                }
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_descuento_item_${disc.id.take(8)}")
                ) {
                    Column(
                        modifier = Modifier.padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = disc.discountTypeLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = disc.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "-${formatMoney(disc.amount)}",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = RiskRed
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${disc.invoiceFolio} • ${disc.boothName.ifBlank { "General" }}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = statusColor.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = statusColor,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = dateFmt.format(Date(disc.discountDateMillis)),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (disc.evaluationNote.isNotBlank()) {
                                Text(
                                    text = disc.evaluationNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
fun AdminDeletedDiscountsPriorityBanner(
    alerts: List<FraudAnomalyAlertEntity>,
    dateFmt: SimpleDateFormat,
    onAcknowledge: (FraudAnomalyAlertEntity) -> Unit
) {
    if (alerts.isEmpty()) return
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RiskRedContainer.copy(alpha = 0.85f),
        border = BorderStroke(1.8.dp, RiskRed),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_deleted_discounts_priority_banner")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(RiskRed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PriorityHigh,
                        contentDescription = "Notificación prioritaria",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = "PRIORIDAD • DESCUENTOS ELIMINADOS POR CAJA (${alerts.size})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Black,
                        color = RiskRed
                    )
                    Text(
                        text = "Revise el detalle de eliminación enviado por el Departamento de Caja.",
                        style = MaterialTheme.typography.labelSmall,
                        color = DeepInkText
                    )
                }
            }
            alerts.forEach { alert ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = alert.message,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateFmt.format(Date(alert.createdAt)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = { onAcknowledge(alert) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("admin_ack_deleted_discount_alert_${alert.id.take(8)}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircleOutline,
                                    contentDescription = "Marcar entendido",
                                    tint = RiskGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Entendido", color = RiskGreen, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
