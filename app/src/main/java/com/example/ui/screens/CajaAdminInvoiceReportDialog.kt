package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Discount
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.CajaAdminInvoiceEntity
import com.example.data.local.CajaAdminInvoiceStatus
import com.example.data.local.CollectionInvoiceDiscountEntity
import com.example.data.local.InvoiceDiscountDraft
import com.example.data.local.InvoiceDiscountEvaluationStatus
import com.example.data.local.InvoiceDiscountType
import com.example.data.local.UserRole
import com.example.ui.components.CompactFilterPill
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Printable & verifiable receipt dialog for a Caja -> Administrator invoice,
 * displaying the full accounting breakdown, dual-verification audit trail,
 * and physical signature blocks ("Firma Administrador" & "Firma Depto. de Caja").
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CajaAdminInvoiceReportDialog(
    invoice: CajaAdminInvoiceEntity,
    timeZone: TimeZone,
    onPrint: (CajaAdminInvoiceEntity) -> Unit,
    onDismiss: () -> Unit,
    viewerRole: UserRole = UserRole.CASHIER,
    linkedDiscounts: List<CollectionInvoiceDiscountEntity> = emptyList(),
    assignedBooths: List<com.example.data.local.BoothEntity> = emptyList(),
    existingDiscounts: List<CollectionInvoiceDiscountEntity> = emptyList(),
    serverNowMillis: Long = System.currentTimeMillis(),
    onAdminSubmitDiscountChanges: ((List<InvoiceDiscountDraft>, com.example.data.local.BoothEntity?) -> Unit)? = null,
    onAdminPayInvoice: (() -> Unit)? = null,
    onCajaApproveDiscount: ((discountId: String) -> Unit)? = null,
    onCajaDeleteDiscount: ((discountId: String, reason: String) -> Unit)? = null,
    onCajaVerifyAndResendInvoice: ((approvedTotal: Double, note: String) -> Unit)? = null
) {
    val dateTimeFmt = remember(timeZone) {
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

    val isAdminViewer = viewerRole == UserRole.ADMINISTRATOR
    val isCajaViewer = viewerRole == UserRole.CASHIER || viewerRole.isExecutive
    val isFixedPayAdminInvoice = invoice.adminCompEnum == com.example.data.local.CompensationType.FIXED
    val adminCanAddDiscount = isAdminViewer && isFixedPayAdminInvoice && invoice.statusEnum == CajaAdminInvoiceStatus.SENT_TO_ADMIN && onAdminSubmitDiscountChanges != null
    val adminCanEditOrPay = isAdminViewer && invoice.statusEnum == CajaAdminInvoiceStatus.SENT_TO_ADMIN
    val waitingCajaReview = invoice.statusEnum == CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA

    var showDiscountEditor by remember(invoice.id) { mutableStateOf(false) }
    var draftType by remember(invoice.id) { mutableStateOf(InvoiceDiscountType.ENERGIA) }
    var draftAmountText by remember(invoice.id) { mutableStateOf("") }
    var draftDetailText by remember(invoice.id) { mutableStateOf("") }
    var selectedUtilityBoothId by remember(invoice.id) { mutableStateOf<String?>(null) }
    val draftDiscounts = remember(invoice.id) { mutableStateListOf<InvoiceDiscountDraft>() }
    var deletingDiscountForReason by remember(invoice.id) { mutableStateOf<CollectionInvoiceDiscountEntity?>(null) }
    var deleteDiscountReason by remember(invoice.id) { mutableStateOf("") }
    var cajaReviewNote by remember(invoice.id) { mutableStateOf("") }

    val currentYearMonth = remember(serverNowMillis, timeZone.id) {
        com.example.data.repository.BoothMonthlyUtilitiesEngine.yearMonthKeyOf(serverNowMillis, timeZone)
    }
    val isDraftUtility = com.example.data.repository.BoothMonthlyUtilitiesEngine.isUtilityType(draftType)
    val lockedUtilityBooths = remember(existingDiscounts, assignedBooths, draftType, currentYearMonth, timeZone.id) {
        if (!isDraftUtility) emptyMap()
        else assignedBooths.mapNotNull { b ->
            val paid = com.example.data.repository.BoothMonthlyUtilitiesEngine.findMonthlyUtilityPayment(
                discounts = existingDiscounts,
                boothId = b.id,
                type = draftType,
                yearMonthKey = currentYearMonth,
                timeZone = timeZone
            )
            if (paid != null) b.id to (paid.detailedByName.ifBlank { "otro usuario" }) else null
        }.toMap()
    }
    LaunchedEffect(draftType, lockedUtilityBooths) {
        if (isDraftUtility && selectedUtilityBoothId != null && selectedUtilityBoothId in lockedUtilityBooths) {
            selectedUtilityBoothId = null
        }
    }
    val selectedUtilityBooth = assignedBooths.firstOrNull { it.id == selectedUtilityBoothId }
    val draftUtilityMissingBooth = isDraftUtility && (selectedUtilityBooth == null || selectedUtilityBooth.id in lockedUtilityBooths)
    val pendingDraftAmount = draftAmountText.toDoubleOrNull()?.takeIf { it > 0.005 } ?: 0.0
    val hasPendingAdminChanges = draftDiscounts.isNotEmpty() || (pendingDraftAmount > 0.005 && !draftUtilityMissingBooth)
    val pendingLinkedDiscountsCount = linkedDiscounts.count { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.PENDING_REVIEW }
    val approvedLinkedTotal = linkedDiscounts
        .filter { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.APPROVED }
        .sumOf { it.amount }
    val previewCajaTotal = com.example.data.repository.CajaAdminCollectionEngine.roundMoney(
        (invoice.baseNetRequiredByCaja +
            (if (invoice.includeReclaimedPrizes) invoice.reclaimedPrizesIncludedAmount else 0.0) +
            (if (invoice.includeAdminLoanDeduction) invoice.adminLoanDeductedAmount else 0.0) -
            approvedLinkedTotal).coerceAtLeast(0.0)
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.9f)
                .testTag("caja_admin_invoice_report_dialog")
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "FACTURA DE RETIRO CAJA",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            )
                            Text(
                                text = invoice.invoiceFolio,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("caja_invoice_report_close_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cerrar vista previa",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Status pill & Admin Identity
                    Surface(
                        color = statusColor.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Verified,
                                contentDescription = null,
                                tint = statusColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = invoice.statusEnum.labelEs,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = statusColor
                                )
                                Text(
                                    text = if (invoice.isDeleted) {
                                        "Emitida: ${dateTimeFmt.format(Date(invoice.createdAt))} • Eliminada: ${dateTimeFmt.format(Date(invoice.updatedAt))}"
                                    } else {
                                        "Emitida: ${dateTimeFmt.format(Date(invoice.createdAt))} por ${invoice.createdByName}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (invoice.isDeleted && invoice.cajaConfirmationNote.isNotBlank()) {
                                    Text(
                                        text = invoice.cajaConfirmationNote,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskRed
                                    )
                                }
                            }
                        }
                    }

                    // Admin Metadata Card
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ReceiptInfoRow("Administrador", invoice.adminName)
                            ReceiptInfoRow(
                                "Tipo de Admin",
                                if (invoice.isCommissionAdmin) {
                                    "Comisión (${"%.1f".format(Locale.US, invoice.adminCommissionPct)}%)"
                                } else {
                                    "Pago Fijo"
                                }
                            )
                            ReceiptInfoRow("Puestos a cargo", "${invoice.boothsCount}")
                            ReceiptInfoRow(
                                "Vendedores",
                                "${invoice.commissionSellersCount} Comisión • ${invoice.fixedSellersCount} Pago Fijo"
                            )
                            ReceiptInfoRow("Sorteos cobrados incluidos", "${invoice.includedDrawsCount}")
                            if (invoice.includedCollectionInvoiceFoliosCsv.isNotBlank()) {
                                ReceiptInfoRow("Folios cobro", invoice.includedCollectionInvoiceFoliosCsv)
                            }
                        }
                    }

                    // Financial Breakdown
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "DETALLE CONTABLE DE LIQUIDACIÓN",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            ReceiptMoneyRow("Ventas cobradas pendientes", invoice.collectedSalesTotal, ImperialTeal)
                            ReceiptMoneyRow("(-) Premios de sorteos cobrados", -invoice.collectedPrizesTotal, RiskRed)

                            if (invoice.isCommissionAdmin) {
                                ReceiptMoneyRow(
                                    "(-) Comisión Admin (${"%.1f".format(Locale.US, invoice.adminCommissionPct)}%)",
                                    -invoice.adminSalesCommissionAmount,
                                    RiskRed
                                )
                                ReceiptMoneyRow(
                                    "(-) Comisión Vendedores Comisión",
                                    -invoice.commissionSellersTotalAmount,
                                    RiskRed
                                )
                                ReceiptMoneyRow(
                                    "(-) Comisión Gastos Op. (${"%.1f".format(Locale.US, invoice.adminOperationalExpensePct)}%)",
                                    -invoice.operationalExpenseCommissionAmount,
                                    RiskRed
                                )
                            } else {
                                ReceiptMoneyRow(
                                    "(-) Comisión Vendedores Comisión",
                                    -invoice.commissionSellersTotalAmount,
                                    RiskRed
                                )
                                ReceiptMoneyRow(
                                    "(-) Descuentos Gastos Operativos",
                                    -invoice.operationalExpenseDiscountsTotal,
                                    RiskRed
                                )
                                if (invoice.fixedSalarySellerDiscountsTotal > 0.005) {
                                    ReceiptMoneyRow(
                                        "(-) Otros descuentos vendedores fijos",
                                        -invoice.fixedSalarySellerDiscountsTotal,
                                        RiskRed
                                    )
                                }
                            }

                            HorizontalDivider()
                            ReceiptMoneyRow(
                                "Subtotal Base para Caja",
                                invoice.baseNetRequiredByCaja,
                                MaterialTheme.colorScheme.onSurface,
                                bold = true
                            )

                            ReceiptMoneyRow(
                                if (invoice.includeReclaimedPrizes) {
                                    "(+) Tickets no pagados (${invoice.includedReclaimedPrizesCount} incluidos)"
                                } else {
                                    "Tickets no pagados (NO incluidos)"
                                },
                                if (invoice.includeReclaimedPrizes) invoice.reclaimedPrizesIncludedAmount else 0.0,
                                if (invoice.includeReclaimedPrizes) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (invoice.adminLoanDueAmount > 0.005) {
                                ReceiptMoneyRow(
                                    if (invoice.includeAdminLoanDeduction) {
                                        "(+) Cuota Préstamo Admin (${invoice.includedAdminLoanFolio} #${invoice.includedAdminLoanInstallmentNumber})"
                                    } else {
                                        "Cuota Préstamo Admin (Excluida)"
                                    },
                                    if (invoice.includeAdminLoanDeduction) invoice.adminLoanDeductedAmount else 0.0,
                                    if (invoice.includeAdminLoanDeduction) RiskAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (kotlin.math.abs(invoice.cajaAdjustmentAmount) > 0.005) {
                                ReceiptMoneyRow(
                                    "Ajuste Depto. de Caja",
                                    invoice.cajaAdjustmentAmount,
                                    if (invoice.cajaAdjustmentAmount >= 0.0) ImperialTeal else RiskRed
                                )
                            }

                            HorizontalDivider(thickness = 1.5.dp, color = MaterialTheme.colorScheme.primary)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "TOTAL A ENTREGAR A CAJA",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = formatMoney(invoice.finalTotalRequiredByCaja),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = RiskGreen
                                )
                            }
                        }
                    }

                    // Linked Discounts Section (Admin-added changes on this generated invoice)
                    if (linkedDiscounts.isNotEmpty() || waitingCajaReview) {
                        Surface(
                            color = if (waitingCajaReview) RiskAmber.copy(alpha = 0.1f) else MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, if (waitingCajaReview) RiskAmber else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("caja_invoice_linked_discounts_section")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (waitingCajaReview) {
                                        "DESCUENTOS PROPUESTOS — POR VERIFICAR CAJA (${linkedDiscounts.size})"
                                    } else {
                                        "DESCUENTOS APLICADOS EN ESTA FACTURA (${linkedDiscounts.size})"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (waitingCajaReview) RiskAmber else MaterialTheme.colorScheme.primary
                                )
                                if (linkedDiscounts.isEmpty()) {
                                    Text(
                                        text = invoice.adminValidationNote.ifBlank { "Sin descuentos adicionales registrados." },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                linkedDiscounts.forEach { d ->
                                    val dc = when (d.evaluationStatusEnum) {
                                        InvoiceDiscountEvaluationStatus.APPROVED -> RiskGreen
                                        InvoiceDiscountEvaluationStatus.OBSERVED -> RiskRed
                                        InvoiceDiscountEvaluationStatus.PENDING_REVIEW -> RiskAmber
                                    }
                                    val dLbl = when (d.evaluationStatusEnum) {
                                        InvoiceDiscountEvaluationStatus.APPROVED -> "Aprobado"
                                        InvoiceDiscountEvaluationStatus.OBSERVED -> "Revisar"
                                        InvoiceDiscountEvaluationStatus.PENDING_REVIEW -> "Pendiente Caja"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, dc.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(9.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(d.discountTypeLabel, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold)
                                                    if (d.detail.isNotBlank()) {
                                                        Text(d.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                }
                                                Column(horizontalAlignment = Alignment.End) {
                                                    Text("-${formatMoney(d.amount)}", style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily), fontWeight = FontWeight.ExtraBold, color = RiskRed)
                                                    Text(dLbl, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = dc)
                                                }
                                            }
                                            if (isCajaViewer && (onCajaApproveDiscount != null || onCajaDeleteDiscount != null) && !invoice.isConfirmedPaid && !invoice.isDeleted) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    if (onCajaDeleteDiscount != null) {
                                                        OutlinedButton(
                                                            onClick = {
                                                                deletingDiscountForReason = d
                                                                deleteDiscountReason = ""
                                                            },
                                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                                                            border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.65f)),
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .heightIn(min = 48.dp)
                                                                .testTag("caja_inv_delete_disc_${d.id.take(8)}")
                                                        ) {
                                                            Icon(Icons.Default.Delete, contentDescription = "Eliminar descuento", modifier = Modifier.size(15.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Eliminar")
                                                        }
                                                    }
                                                    if (onCajaApproveDiscount != null && d.evaluationStatusEnum != InvoiceDiscountEvaluationStatus.APPROVED) {
                                                        Button(
                                                            onClick = { onCajaApproveDiscount(d.id) },
                                                            colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .heightIn(min = 48.dp)
                                                                .testTag("caja_inv_approve_disc_${d.id.take(8)}")
                                                        ) {
                                                            Icon(Icons.Default.CheckCircle, contentDescription = "Aprobar descuento", modifier = Modifier.size(15.dp))
                                                            Spacer(Modifier.width(4.dp))
                                                            Text("Aprobar")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                if (isCajaViewer && waitingCajaReview && onCajaVerifyAndResendInvoice != null) {
                                    HorizontalDivider()
                                    ReceiptMoneyRow(
                                        "Nuevo total con descuentos aprobados",
                                        previewCajaTotal,
                                        RiskGreen,
                                        bold = true
                                    )
                                    OutlinedTextField(
                                        value = cajaReviewNote,
                                        onValueChange = { cajaReviewNote = it },
                                        label = { Text("Nota de verificación de Caja (opcional)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = {
                                            onCajaVerifyAndResendInvoice(approvedLinkedTotal, cajaReviewNote.trim())
                                        },
                                        enabled = pendingLinkedDiscountsCount == 0,
                                        colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("caja_inv_verify_resend_btn")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (pendingLinkedDiscountsCount == 0) {
                                                "Reenviar Factura Actualizada al Admin"
                                            } else {
                                                "Verifique $pendingLinkedDiscountsCount descuento(s) pendiente(s)"
                                            },
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Administrator Option: Add discount to the generated invoice (blocks Pay until Caja validates)
                    if (adminCanAddDiscount) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.2.dp, if (hasPendingAdminChanges) RiskAmber else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_invoice_add_discount_panel")
                        ) {
                            Column(
                                modifier = Modifier.padding(11.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showDiscountEditor = !showDiscountEditor },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("admin_invoice_toggle_add_discount_btn")
                                ) {
                                    Icon(Icons.Default.Discount, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (showDiscountEditor) "Ocultar formulario de descuento" else "Agregar descuento a la factura generada",
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                if (showDiscountEditor) {
                                    Text(
                                        text = "Si agrega un descuento, NO podrá pagar la factura aún; deberá enviarla para que Caja verifique el cambio y se la reenvíe actualizada.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskAmber,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        InvoiceDiscountType.UTILERIA_TYPES.forEach { dt ->
                                            CompactFilterPill(
                                                label = dt.labelEs,
                                                selected = draftType == dt,
                                                onClick = { draftType = dt }
                                            )
                                        }
                                    }
                                    if (isDraftUtility) {
                                        Text(
                                            text = "Puesto asignado para ${draftType.labelEs} (${com.example.data.repository.BoothMonthlyUtilitiesEngine.monthLabelEs(currentYearMonth)}):",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (draftUtilityMissingBooth) RiskAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (assignedBooths.isEmpty()) {
                                            Text(
                                                text = "No tienes puestos asignados para aplicar ${draftType.labelEs}.",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RiskRed
                                            )
                                        } else {
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                assignedBooths.forEach { b ->
                                                    val paidBy = lockedUtilityBooths[b.id]
                                                    val locked = paidBy != null
                                                    FilterChip(
                                                        selected = !locked && selectedUtilityBoothId == b.id,
                                                        enabled = !locked,
                                                        onClick = {
                                                            if (!locked) {
                                                                selectedUtilityBoothId = b.id
                                                                val sug = com.example.data.repository.BoothMonthlyUtilitiesEngine.configuredAmountFor(b, draftType)
                                                                if (sug > 0.005 && draftAmountText.isBlank()) {
                                                                    draftAmountText = if (sug % 1.0 == 0.0) sug.toInt().toString() else "%.2f".format(Locale.US, sug)
                                                                }
                                                            }
                                                        },
                                                        label = { Text(if (locked) "${b.name} (Pagado)" else b.name, maxLines = 1) },
                                                        modifier = Modifier.heightIn(min = 40.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = draftAmountText,
                                        onValueChange = { raw ->
                                            val clean = raw.filter { it.isDigit() || it == '.' }
                                            if (clean.count { it == '.' } <= 1) draftAmountText = clean
                                        },
                                        enabled = !draftUtilityMissingBooth,
                                        label = { Text("Monto del descuento (C$)") },
                                        prefix = { Text("C$ ") },
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_invoice_draft_discount_amount")
                                    )
                                    OutlinedTextField(
                                        value = draftDetailText,
                                        onValueChange = { draftDetailText = it },
                                        enabled = !draftUtilityMissingBooth,
                                        label = { Text("Motivo / Detalle del descuento") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("admin_invoice_draft_discount_detail")
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            if (pendingDraftAmount > 0.005 && !draftUtilityMissingBooth) {
                                                draftDiscounts.add(
                                                    InvoiceDiscountDraft(
                                                        type = draftType,
                                                        amount = pendingDraftAmount,
                                                        detail = draftDetailText.trim().ifBlank { draftType.labelEs }
                                                    )
                                                )
                                                draftAmountText = ""
                                                draftDetailText = ""
                                            }
                                        },
                                        enabled = pendingDraftAmount > 0.005 && !draftUtilityMissingBooth,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("admin_invoice_draft_discount_add_btn")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Añadir descuento a la solicitud", fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (draftDiscounts.isNotEmpty()) {
                                    draftDiscounts.forEachIndexed { idx, dr ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${dr.type.labelEs}: ${dr.detail}",
                                                style = MaterialTheme.typography.bodySmall,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = "-${formatMoney(dr.amount)}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = RiskRed
                                            )
                                            IconButton(onClick = { draftDiscounts.removeAt(idx) }) {
                                                Icon(Icons.Default.Close, contentDescription = "Quitar descuento", tint = RiskRed, modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Informative Snapshot Card
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "RESUMEN INFORMATIVO AL CORTE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            ReceiptMoneyRow(
                                "Balance sorteos finalizados NO cobrados",
                                invoice.uncollectedFinishedDrawsBalance,
                                MaterialTheme.colorScheme.onSurface
                            )
                            ReceiptMoneyRow(
                                "Venta total en sorteos activos",
                                invoice.activeDrawsSalesTotal,
                                ImperialTeal
                            )
                        }
                    }

                    // Dual-Verification Audit Trail
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "VERIFICACIÓN DUAL DE TRASPASO",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                            ReceiptInfoRow(
                                "1. Envío de Caja",
                                invoice.sentToAdminAt?.let { "${dateTimeFmt.format(Date(it))} (${invoice.sentToAdminByName})" }
                                    ?: "Pendiente de envío"
                            )
                            ReceiptInfoRow(
                                "2. Validación Admin",
                                invoice.adminValidatedAt?.let { "${dateTimeFmt.format(Date(it))} (${invoice.adminValidatedByName})" }
                                    ?: "Pendiente de validación"
                            )
                            if (invoice.adminValidationNote.isNotBlank()) {
                                ReceiptInfoRow("Nota Admin", invoice.adminValidationNote)
                            }
                            ReceiptInfoRow(
                                "3. Confirmación Caja",
                                invoice.cajaConfirmedAt?.let { "${dateTimeFmt.format(Date(it))} (${invoice.cajaConfirmedByName})" }
                                    ?: "Pendiente de confirmación"
                            )
                            if (invoice.cajaNotes.isNotBlank()) {
                                ReceiptInfoRow("Obs. Caja", invoice.cajaNotes)
                            }
                            if (invoice.cajaConfirmationNote.isNotBlank()) {
                                ReceiptInfoRow("Nota Cierre Caja", invoice.cajaConfirmationNote)
                            }
                            if (invoice.digitalSignatureHash.isNotBlank()) {
                                ReceiptInfoRow("Sello Digital", invoice.digitalSignatureHash.take(24))
                            }
                        }
                    }

                    // Physical Signature Block for Printed Receipt
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "CONSTANCIA DE RECIBIDO CONFORME (PARA FIRMAR AL IMPRIMIR)",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Spacer(Modifier.height(22.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Firma Administrador",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = invoice.adminName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Spacer(Modifier.height(22.dp))
                                    HorizontalDivider(color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = "Firma Depto. de Caja",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = invoice.cajaConfirmedByName.ifBlank { invoice.createdByName },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Action Bar
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("caja_invoice_report_cancel_btn")
                    ) {
                        Text("Cerrar")
                    }
                    Button(
                        onClick = { onPrint(invoice) },
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("caja_invoice_report_print_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Print,
                            contentDescription = "Imprimir recibo de factura",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Imprimir Recibo", fontWeight = FontWeight.Bold)
                    }
                }

                // Role-specific primary workflow button directly inside the invoice dialog
                if (adminCanEditOrPay) {
                    if (isFixedPayAdminInvoice && hasPendingAdminChanges && onAdminSubmitDiscountChanges != null) {
                        Button(
                            onClick = {
                                val finalList = buildList {
                                    addAll(draftDiscounts)
                                    if (pendingDraftAmount > 0.005 && !draftUtilityMissingBooth) {
                                        add(
                                            InvoiceDiscountDraft(
                                                type = draftType,
                                                amount = pendingDraftAmount,
                                                detail = draftDetailText.trim().ifBlank { draftType.labelEs }
                                            )
                                        )
                                    }
                                }
                                onAdminSubmitDiscountChanges(finalList, selectedUtilityBooth)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = RiskAmber, contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp)
                                .heightIn(min = 48.dp)
                                .testTag("admin_invoice_send_discount_changes_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Enviar Cambios a Validar a Caja", fontWeight = FontWeight.ExtraBold)
                        }
                    } else if ((!isFixedPayAdminInvoice || !hasPendingAdminChanges) && onAdminPayInvoice != null) {
                        Button(
                            onClick = onAdminPayInvoice,
                            colors = ButtonDefaults.buttonColors(containerColor = RiskGreen, contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp)
                                .heightIn(min = 48.dp)
                                .testTag("admin_invoice_pay_btn")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pagar Factura (${formatMoney(invoice.finalTotalRequiredByCaja)})", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                } else if (isAdminViewer && waitingCajaReview) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = RiskAmber.copy(alpha = 0.16f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp)
                    ) {
                        Text(
                            text = "Pago bloqueado: esperando que Caja verifique los cambios de descuento y reenvíe la factura actualizada.",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = RiskAmber,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }

    deletingDiscountForReason?.let { targetDisc ->
        val valid = deleteDiscountReason.trim().length >= 3
        AlertDialog(
            onDismissRequest = { deletingDiscountForReason = null },
            title = { Text("Eliminar Descuento", fontWeight = FontWeight.ExtraBold, color = RiskRed) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${targetDisc.discountTypeLabel} (-${formatMoney(targetDisc.amount)}) • Se enviará reporte prioritario al Administrador.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = deleteDiscountReason,
                        onValueChange = { deleteDiscountReason = it },
                        label = { Text("Motivo de eliminación") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCajaDeleteDiscount?.invoke(targetDisc.id, deleteDiscountReason.trim())
                        deletingDiscountForReason = null
                    },
                    enabled = valid,
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed)
                ) {
                    Text("Eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingDiscountForReason = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun ReceiptInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
private fun ReceiptMoneyRow(
    label: String,
    amount: Double,
    color: Color,
    bold: Boolean = false
) {
    val formatted = if (amount < -0.005) {
        "-${formatMoney(kotlin.math.abs(amount))}"
    } else {
        formatMoney(amount)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp)
        )
        Text(
            text = formatted,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Bold
            ),
            color = color
        )
    }
}
