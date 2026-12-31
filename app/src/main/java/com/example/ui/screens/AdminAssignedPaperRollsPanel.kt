package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AdminPaperRollAssignmentEntity
import com.example.data.local.BoothEntity
import com.example.data.local.BoothPaperRollConfigEntity
import com.example.data.repository.AdminPaperStockSummary
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Panel displayed inside Administrator → Administración de Rollos showing:
 * - For Fixed-Salary Internal Administrators: stock assigned by Caja for distribution to booths.
 * - For Commission-based Administrators (Comisión por venta): their own internal paper roll stock
 *   with an option to add internal rolls (covered by their operating commission) and distribute to booths.
 */
@Composable
fun InternalAdminAssignedRollsPanel(
    stockSummary: AdminPaperStockSummary,
    booths: List<BoothEntity>,
    isCommissionAdmin: Boolean = false,
    commissionPct: Double = 0.0,
    onOpenAddInternalRollsDialog: (() -> Unit)? = null,
    onOpenDistributeDialog: (preferredBatch: AdminPaperRollAssignmentEntity?) -> Unit
) {
    var showBatchesExpanded by remember { mutableStateOf(false) }
    var showDistributionsExpanded by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }

    val availableRolls = stockSummary.availableRollsToDistribute
    val headerColor = if (availableRolls > 0) ImperialTeal else MaterialTheme.colorScheme.secondary

    SystemTitledPanel(
        title = if (isCommissionAdmin) {
            "Rollos Internos del Administrador (Por Comisión)"
        } else {
            "Rollos Asignados al Administrador por Caja"
        },
        subtitle = if (isCommissionAdmin) {
            "Comisión ${"%.1f".format(commissionPct)}% cubre gastos operativos (renta, rollos, marcadores) • Agregue y distribuya a sus puestos"
        } else {
            "Stock disponible para distribuir a sus puestos internos"
        },
        icon = Icons.Default.Inventory2,
        headerColor = headerColor,
        headerTrailing = { onHdr ->
            Surface(
                color = onHdr.copy(alpha = 0.2f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "$availableRolls disp.",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = onHdr,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        },
        modifier = Modifier.testTag("admin_assigned_rolls_stock_panel")
    ) {
        // Key Stock Counters Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssignedStockPill(
                label = "Por Distribuir",
                value = "$availableRolls",
                accent = if (availableRolls > 0) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            AssignedStockPill(
                label = if (isCommissionAdmin) "Agregados" else "Asignados Caja",
                value = "${stockSummary.totalAssignedRolls}",
                accent = ImperialTeal,
                modifier = Modifier.weight(1f)
            )
            AssignedStockPill(
                label = "Distribuidos",
                value = "${stockSummary.totalDistributedRolls}",
                accent = InfoBlue,
                modifier = Modifier.weight(1f)
            )
        }

        if (stockSummary.totalAssignedRolls > 0) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Costo prom./rollo: ${formatMoney(stockSummary.weightedAvgUnitCost)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = BurnishedGold
                        )
                        Text(
                            text = "Stock restante: ${formatMoney(stockSummary.remainingStockCost)} • Consumido en puestos: ${formatMoney(stockSummary.actualConsumedCostInBooths)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            Text(
                text = if (isCommissionAdmin) {
                    "Aún no ha registrado rollos internos. Use 'Agregar Rollos Internos' para ingresar su inventario propio y distribuirlo a sus puestos."
                } else {
                    "Caja aún no le ha asignado lotes de rollos térmicos. Cuando Caja le asigne rollos, aparecerán aquí para distribuirlos a sus puestos."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Commission-based Administrator primary button to add their own internal rolls
        if (isCommissionAdmin && onOpenAddInternalRollsDialog != null) {
            Button(
                onClick = onOpenAddInternalRollsDialog,
                colors = com.example.ui.components.createActionButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_add_internal_rolls_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Agregar Rollos Internos", fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }

        // Primary Action Row: Distribute to Booth + Toggle Batch Details
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { onOpenDistributeDialog(null) },
                enabled = availableRolls > 0 && booths.isNotEmpty(),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("admin_distribute_rolls_to_booth_btn")
            ) {
                Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Distribuir a Puesto", maxLines = 1)
            }
            if (stockSummary.assignments.isNotEmpty()) {
                OutlinedButton(
                    onClick = { showBatchesExpanded = !showBatchesExpanded },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_toggle_assigned_batches_btn")
                ) {
                    Icon(
                        imageVector = if (showBatchesExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Lotes (${stockSummary.assignments.size})", maxLines = 1)
                }
            }
        }

        // Expandable Batches Detail List
        if (showBatchesExpanded && stockSummary.assignments.isNotEmpty()) {
            HorizontalDivider()
            Text(
                text = if (isCommissionAdmin) {
                    "Detalle de Lotes de Rollos Internos:"
                } else {
                    "Detalle de Lotes Asignados por Caja:"
                },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            stockSummary.assignments.forEach { batch ->
                val rem = batch.remainingRollsToDistribute
                val isSelfBatch = batch.assignedByRole == com.example.data.local.UserRole.ADMINISTRATOR.name
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.2.dp,
                        if (rem > 0) ImperialTeal.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_assigned_batch_card_${batch.id.take(8)}")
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = batch.paperTypeDetail.ifBlank { "Rollo Térmico" },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${"%.1f".format(batch.rollWidthCm)}×${"%.0f".format(batch.rollLengthCm)} cm • Costo: ${formatMoney(batch.unitCostPerRoll)}/rollo",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = BurnishedGold
                                )
                            }
                            Surface(
                                color = if (rem > 0) RiskGreenContainer else MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(7.dp)
                            ) {
                                Text(
                                    text = "$rem/${batch.quantityRolls} disp.",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (rem > 0) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${if (isSelfBatch) "Ingreso interno por" else "Asignado por"} ${batch.assignedByName} • ${dateFmt.format(Date(batch.createdAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (rem > 0 && booths.isNotEmpty()) {
                                FilledTonalButton(
                                    onClick = { onOpenDistributeDialog(batch) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .testTag("admin_distribute_from_batch_${batch.id.take(8)}")
                                ) {
                                    Text("Distribuir", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Distribution History
        if (stockSummary.distributions.isNotEmpty()) {
            TextButton(
                onClick = { showDistributionsExpanded = !showDistributionsExpanded },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_toggle_distributions_history_btn")
            ) {
                Icon(
                    imageVector = if (showDistributionsExpanded) Icons.Default.ExpandLess else Icons.Default.History,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (showDistributionsExpanded) {
                        "Ocultar historial de distribuciones (${stockSummary.distributions.size})"
                    } else {
                        "Ver historial de distribuciones a puestos (${stockSummary.distributions.size})"
                    },
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (showDistributionsExpanded) {
                stockSummary.distributions.take(15).forEach { dist ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${dist.boothName} (${dist.boothCode}) • +${dist.quantityRolls} rollo(s)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${dist.paperTypeDetail} • ${dateFmt.format(Date(dist.createdAt))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = formatMoney(dist.totalCost),
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            fontWeight = FontWeight.Bold,
                            color = ImperialTeal
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                }
            }
        }
    }
}

@Composable
private fun AssignedStockPill(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Dialog allowing an Internal Administrator to distribute rolls from their Caja-assigned stock
 * directly into one of their booths.
 */
@Composable
fun DistributeAdminRollsToBoothDialog(
    stockSummary: AdminPaperStockSummary,
    booths: List<BoothEntity>,
    configsByBoothId: Map<String, BoothPaperRollConfigEntity>,
    preferredBatch: AdminPaperRollAssignmentEntity?,
    onDismiss: () -> Unit,
    onConfirm: (
        targetBooth: BoothEntity,
        quantityRolls: Int,
        preferredAssignmentId: String?,
        minRollsThreshold: Double,
        notes: String
    ) -> Unit
) {
    var selectedBoothId by remember(booths) { mutableStateOf(booths.firstOrNull()?.id ?: "") }
    val availableTotal = stockSummary.availableRollsToDistribute
    val maxForScope = preferredBatch?.remainingRollsToDistribute?.takeIf { it > 0 } ?: availableTotal
    var qtyText by remember(maxForScope) { mutableStateOf(minOf(5, maxForScope).coerceAtLeast(1).toString()) }
    var minThresholdText by remember { mutableStateOf("2.0") }
    var notesText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val selectedBooth = booths.firstOrNull { it.id == selectedBoothId }
    val selectedBoothConfig = selectedBooth?.let { configsByBoothId[it.id] }
    val parsedQty = qtyText.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
    val unitCostPreview = preferredBatch?.unitCostPerRoll ?: stockSummary.weightedAvgUnitCost
    val estCostPreview = parsedQty * unitCostPreview

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.LocalShipping, contentDescription = null, tint = ImperialTeal) },
        title = {
            Column {
                Text("Distribuir Rollos a Puesto", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = if (preferredBatch != null) {
                        "Lote: ${preferredBatch.paperTypeDetail} (${preferredBatch.remainingRollsToDistribute} disp.)"
                    } else {
                        "Stock disponible del Administrador: $availableTotal rollo(s)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Seleccione el Puesto destino:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    booths.forEach { b ->
                        val isSel = b.id == selectedBoothId
                        val cfg = configsByBoothId[b.id]
                        val remRolls = if (cfg != null && cfg.rollLengthCm > 0.0) {
                            ((cfg.totalAssignedCm - cfg.totalConsumedCm).coerceAtLeast(0.0)) / cfg.rollLengthCm
                        } else null
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSel) ImperialTeal.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(if (isSel) 1.6.dp else 1.dp, if (isSel) ImperialTeal else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedBoothId = b.id; validationError = null }
                                .testTag("distribute_select_booth_${b.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RadioButton(selected = isSel, onClick = { selectedBoothId = b.id; validationError = null })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${b.name} (${b.displayBoothCode})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(
                                        text = if (remRolls != null) {
                                            "Saldo actual: ${"%.2f".format(remRolls)} rollos"
                                        } else {
                                            "Sin configurar aún (se configurará automáticamente)"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { ch -> ch.isDigit() }; validationError = null },
                    label = { Text("Cantidad de Rollos a Distribuir (Máx. $availableTotal)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("distribute_rolls_qty_input")
                )

                if (selectedBoothConfig == null) {
                    OutlinedTextField(
                        value = minThresholdText,
                        onValueChange = { minThresholdText = it; validationError = null },
                        label = { Text("Mínimo de Rollos para Alerta del Puesto") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("distribute_rolls_min_threshold_input")
                    )
                }

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Notas de entrega (Opcional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("distribute_rolls_notes_input")
                )

                if (parsedQty > 0 && parsedQty <= availableTotal) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, RiskGreen),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Stock restante del Admin tras entrega: ${availableTotal - parsedQty} rollo(s)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText
                            )
                            Text(
                                text = "Valor transferido al puesto: ${formatMoney(estCostPreview)} (${formatMoney(unitCostPreview)}/rollo)",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = DeepInkText.copy(alpha = 0.85f)
                            )
                        }
                    }
                }

                validationError?.let { err ->
                    Text(err, style = MaterialTheme.typography.labelSmall, color = RiskRed, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val b = selectedBooth
                    val qty = qtyText.trim().toIntOrNull()
                    val minT = minThresholdText.replace(',', '.').trim().toDoubleOrNull() ?: 2.0
                    when {
                        b == null -> validationError = "Seleccione un puesto destino."
                        qty == null || qty <= 0 -> validationError = "Ingrese una cantidad mayor que 0."
                        qty > availableTotal -> validationError = "No puede distribuir más de $availableTotal rollo(s) disponibles."
                        minT < 0.0 -> validationError = "El mínimo de alerta debe ser >= 0."
                        else -> onConfirm(b, qty, preferredBatch?.id, minT, notesText.trim())
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_distribute_rolls_to_booth_btn")
            ) {
                Text("Confirmar Distribución")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        }
    )
}

/**
 * Dialog allowing a Commission-based Administrator (Comisión por venta) to add their own
 * internal thermal paper rolls (covered by their operating commission) into their stock
 * for subsequent distribution to their booths.
 */
@Composable
fun AddInternalPaperRollsByAdminDialog(
    commissionPct: Double,
    onDismiss: () -> Unit,
    onConfirm: (
        quantityRolls: Int,
        rollWidthCm: Double,
        rollLengthCm: Double,
        unitCostPerRoll: Double,
        paperTypeDetail: String,
        notes: String
    ) -> Unit
) {
    var qtyText by remember { mutableStateOf("10") }
    var widthText by remember { mutableStateOf("5.8") }
    var lengthText by remember { mutableStateOf("3000") }
    var unitCostText by remember { mutableStateOf("0.00") }
    var detailText by remember { mutableStateOf("Papel Térmico 58mm Alta Densidad") }
    var notesText by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val parsedQty = qtyText.trim().toIntOrNull()?.coerceAtLeast(0) ?: 0
    val parsedLength = lengthText.replace(',', '.').trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val parsedUnitCost = unitCostText.replace(',', '.').trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val totalMetersPreview = (parsedQty * parsedLength) / 100.0
    val totalCostPreview = parsedQty * parsedUnitCost

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.AddCircleOutline, contentDescription = null, tint = BurnishedGold) },
        title = {
            Column {
                Text("Agregar Rollos Internos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    text = "Admin por Comisión (${"%.1f".format(commissionPct)}%) • Stock propio para distribuir a puestos",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = BurnishedGoldContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, BurnishedGold),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Como Administrador por Comisión por venta, sus gastos operativos (renta, rollos, marcadores) están cubiertos por su comisión. Agregue aquí sus rollos internos para llevar control y distribuirlos a sus puestos.",
                        style = MaterialTheme.typography.bodySmall,
                        color = DeepInkText,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Text(
                    text = "Formatos rápidos de rollo térmico:",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssistChip(
                        onClick = { widthText = "5.8"; lengthText = "1500"; detailText = "Papel Térmico 58mm × 15m" },
                        label = { Text("5.8×1500cm", maxLines = 1) }
                    )
                    AssistChip(
                        onClick = { widthText = "5.8"; lengthText = "3000"; detailText = "Papel Térmico 58mm × 30m" },
                        label = { Text("5.8×3000cm", maxLines = 1) }
                    )
                    AssistChip(
                        onClick = { widthText = "8.0"; lengthText = "3000"; detailText = "Papel Térmico 80mm × 30m" },
                        label = { Text("8.0×3000cm", maxLines = 1) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it.filter { ch -> ch.isDigit() }; validationError = null },
                        label = { Text("Cant. Rollos") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_add_internal_rolls_qty_input")
                    )
                    OutlinedTextField(
                        value = unitCostText,
                        onValueChange = { unitCostText = it; validationError = null },
                        label = { Text("Costo ref./Rollo (C$)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("admin_add_internal_rolls_cost_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthText,
                        onValueChange = { widthText = it; validationError = null },
                        label = { Text("Ancho (cm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_add_internal_rolls_width_input")
                    )
                    OutlinedTextField(
                        value = lengthText,
                        onValueChange = { lengthText = it; validationError = null },
                        label = { Text("Largo/rollo (cm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier
                            .weight(1.25f)
                            .testTag("admin_add_internal_rolls_length_input")
                    )
                }

                OutlinedTextField(
                    value = detailText,
                    onValueChange = { detailText = it; validationError = null },
                    label = { Text("Detalle / Especificación del Rollo") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_add_internal_rolls_detail_input")
                )

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Notas / Compra propia (Opcional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_add_internal_rolls_notes_input")
                )

                if (parsedQty > 0) {
                    Surface(
                        color = RiskGreenContainer.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, RiskGreen),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Stock a incorporar: +$parsedQty rollo(s) • ${"%.1f".format(totalMetersPreview)} metros",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText
                            )
                            if (parsedUnitCost > 0.0) {
                                Text(
                                    text = "Costo referencial interno: ${formatMoney(totalCostPreview)} (${formatMoney(parsedUnitCost)}/rollo • No afecta Gastos Caja)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.85f)
                                )
                            } else {
                                Text(
                                    text = "Disponible inmediatamente para distribuir a sus puestos desde 'Distribuir a Puesto'.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                validationError?.let { err ->
                    Text(err, style = MaterialTheme.typography.labelSmall, color = RiskRed, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = qtyText.trim().toIntOrNull()
                    val w = widthText.replace(',', '.').trim().toDoubleOrNull()
                    val l = lengthText.replace(',', '.').trim().toDoubleOrNull()
                    val cost = unitCostText.replace(',', '.').trim().toDoubleOrNull() ?: 0.0
                    when {
                        qty == null || qty <= 0 -> validationError = "Ingrese una cantidad de rollos mayor que 0."
                        w == null || w < 3.0 || w > 15.0 -> validationError = "El ancho debe estar entre 3.0 y 15.0 cm."
                        l == null || l < 50.0 -> validationError = "El largo por rollo debe ser al menos 50 cm."
                        cost < 0.0 -> validationError = "El costo referencial no puede ser negativo."
                        else -> onConfirm(qty, w, l, cost, detailText.trim(), notesText.trim())
                    }
                },
                colors = com.example.ui.components.createActionButtonColors(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("admin_confirm_add_internal_rolls_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Agregar al Stock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar")
            }
        }
    )
}
