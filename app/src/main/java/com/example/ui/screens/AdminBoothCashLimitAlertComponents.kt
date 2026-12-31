package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.BoothCashLimitAlert
import com.example.data.repository.BoothCollectionOverview
import com.example.ui.components.SystemNotificationKind
import com.example.ui.components.formatMoney
import com.example.ui.components.notificationBodyTintColor
import com.example.ui.components.notificationHeaderColor
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import java.util.Locale

private fun formatLimitInput(value: Double): String =
    kotlin.math.round(value).toLong().toString()

/**
 * Compact configuration bar in Administrator Caja showing the currently configured default
 * maximum uncollected cash limit per booth (default C$ 5,000.00), count of booths with
 * custom per-booth limits, and one-tap access to configure both.
 */
@Composable
fun AdminBoothCashLimitConfigBar(
    configuredLimit: Double,
    customBoothLimitsCount: Int,
    exceededCount: Int,
    onOpenConfigure: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val headerColor = if (exceededCount > 0) notificationHeaderColor(SystemNotificationKind.ALERT) else MaterialTheme.colorScheme.primary
    val onHeader = panelHeaderContentColor(headerColor)
    val valueAccentColor = if (exceededCount > 0) {
        if (isDark) AlertSoftRose else AlertSoftRoseAccentText
    } else {
        headerColor
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.8.dp, headerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_booth_cash_limit_config_bar")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Colored top header separating header from body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
                            .size(28.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(onHeader.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (exceededCount > 0) Icons.Default.WarningAmber else Icons.Default.AccountBalanceWallet,
                            contentDescription = "Tope Máximo de Caja en un Puesto",
                            tint = onHeader,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = "Tope Máximo de Caja en un Puesto",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onHeader,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Surface(
                    color = onHeader.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (exceededCount > 0) "$exceededCount sobre tope" else "En rango",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        fontWeight = FontWeight.ExtraBold,
                        color = onHeader,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }

            // Panel body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = formatMoney(configuredLimit),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = valueAccentColor
                    )
                    Text(
                        text = if (customBoothLimitsCount > 0) {
                            "$customBoothLimitsCount puesto(s) con tope individual • Sorteos no cobrados"
                        } else {
                            "Límite general en sorteos no cobrados"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(
                    onClick = onOpenConfigure,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 42.dp)
                        .testTag("admin_configure_booth_cash_limit_btn")
                ) {
                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tope", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/**
 * Prominent alert panel loaded in Administrator Caja listing every assigned booth that has
 * exceeded its configured uncollected cash limit (individual or general) so the Admin can
 * go collect and retrieve the cash.
 */
@Composable
fun AdminBoothCashLimitAlertPanel(
    alerts: List<BoothCashLimitAlert>,
    configuredLimit: Double,
    onSelectAndCollectBooth: (BoothCollectionOverview) -> Unit
) {
    if (alerts.isEmpty()) return

    val alertCardBg = notificationBodyTintColor(SystemNotificationKind.ALERT)
    val alertHeaderColor = notificationHeaderColor(SystemNotificationKind.ALERT)
    val onAlertHeader = panelHeaderContentColor(alertHeaderColor)
    val alertBorder = alertHeaderColor
    val hasMixedLimits = alerts.any { kotlin.math.abs(it.configuredLimit - configuredLimit) >= 0.01 }
    var showAllExpanded by remember(alerts.size) { mutableStateOf(false) }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = alertCardBg),
        border = BorderStroke(1.9.dp, alertBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_booth_cash_limit_alert_panel")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Soft Rose (Rosa suave) header band separating header from alert body
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(alertHeaderColor)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(onAlertHeader.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Alerta de tope de dinero superado",
                        tint = onAlertHeader,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (alerts.size == 1) {
                            "ALERTA: 1 Puesto por Cobrar"
                        } else {
                            "ALERTA: ${alerts.size} Puestos por Cobrar"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onAlertHeader,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            alerts.size > 1 && !showAllExpanded -> "Desliza o toca Ver todas para revisar los ${alerts.size} puestos"
                            hasMixedLimits -> "Superaron su tope asignado • Acude a retirar el efectivo"
                            else -> "Superaron el tope de ${formatMoney(configuredLimit)} • Acude a retirar el efectivo"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = onAlertHeader.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (alerts.size > 1) {
                    Surface(
                        onClick = { showAllExpanded = !showAllExpanded },
                        color = onAlertHeader.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, onAlertHeader.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .testTag("admin_alerts_toggle_expand_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = if (showAllExpanded) "Compactar" else "Ver todas (${alerts.size})",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = onAlertHeader
                            )
                            Icon(
                                imageVector = if (showAllExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (showAllExpanded) "Compactar alertas" else "Ver todas las alertas",
                                tint = onAlertHeader,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {

            // Alert Items:
            // - Single alert -> full width
            // - Multiple alerts (compact mode) -> horizontally swipeable LazyRow with visible next-card peek & 1/N index
            // - Multiple alerts (expanded mode) -> full vertical list of all alerts
            if (alerts.size == 1) {
                AdminBoothCashLimitAlertItemCard(
                    alert = alerts.first(),
                    indexLabel = null,
                    alertBorder = alertBorder,
                    onSelectAndCollectBooth = onSelectAndCollectBooth,
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (showAllExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    alerts.forEachIndexed { idx, alert ->
                        AdminBoothCashLimitAlertItemCard(
                            alert = alert,
                            indexLabel = "${idx + 1}/${alerts.size}",
                            alertBorder = alertBorder,
                            onSelectAndCollectBooth = onSelectAndCollectBooth,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_booth_cash_limit_alerts_carousel")
                ) {
                    items(
                        count = alerts.size,
                        key = { idx -> alerts[idx].overview.booth.id }
                    ) { idx ->
                        val alert = alerts[idx]
                        AdminBoothCashLimitAlertItemCard(
                            alert = alert,
                            indexLabel = "${idx + 1}/${alerts.size}",
                            alertBorder = alertBorder,
                            onSelectAndCollectBooth = onSelectAndCollectBooth,
                            modifier = Modifier.width(284.dp)
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun AdminBoothCashLimitAlertItemCard(
    alert: BoothCashLimitAlert,
    indexLabel: String?,
    alertBorder: Color,
    onSelectAndCollectBooth: (BoothCollectionOverview) -> Unit,
    modifier: Modifier = Modifier
) {
    val ov = alert.overview
    val hasActiveInvoice = ov.activeOpenInvoice != null

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, alertBorder.copy(alpha = 0.45f)),
        modifier = modifier
            .clickable { onSelectAndCollectBooth(ov) }
            .testTag("admin_cash_limit_alert_row_${ov.booth.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (indexLabel != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                shape = RoundedCornerShape(5.dp)
                            ) {
                                Text(
                                    text = indexLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.sp
                                    ),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Surface(
                            color = RiskRed,
                            shape = RoundedCornerShape(5.dp)
                        ) {
                            Text(
                                text = ov.booth.displayBoothCode,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = ov.booth.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "Vendedor: ${ov.sellerDisplayName} • ${ov.pendingDrawsCount} sorteo(s) sin cobrar",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    color = RiskRed.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = if (alert.excessAmount > 0.0) "+${formatMoney(alert.excessAmount)}" else "En tope",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily
                        ),
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Por cobrar: ${formatMoney(alert.uncollectedCashAmount)}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = RiskRed,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Tope: ${formatMoney(alert.configuredLimit)} • Venta: ${formatMoney(ov.totalPendingSales)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Button(
                    onClick = { onSelectAndCollectBooth(ov) },
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("admin_alert_go_collect_${ov.booth.id}")
                ) {
                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (hasActiveInvoice) "Ver Cobro" else "Ir a Cobrar",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * Dialog allowing the Administrator to configure:
 * 1. The general default maximum uncollected cash threshold (default C$ 5,000.00), and
 * 2. Optional individual per-booth custom thresholds for any assigned booth.
 */
@Composable
fun AdminBoothCashLimitConfigDialog(
    currentLimit: Double,
    booths: List<BoothCollectionOverview>,
    boothSpecificLimits: Map<String, Double>,
    onConfirmSave: (defaultLimit: Double, boothOverrides: Map<String, Double?>) -> Unit,
    onDismiss: () -> Unit
) {
    var defaultAmountText by remember(currentLimit) {
        mutableStateOf(formatLimitInput(currentLimit))
    }
    val hasExistingPerBoothOverrides = remember(booths, boothSpecificLimits) {
        booths.any { boothSpecificLimits.containsKey(it.booth.id) }
    }
    var useCustomPerBooth by remember(hasExistingPerBoothOverrides) {
        mutableStateOf(hasExistingPerBoothOverrides)
    }
    val perBoothInputs = remember(booths, boothSpecificLimits) {
        mutableStateMapOf<String, String>().apply {
            booths.forEach { ov ->
                val custom = boothSpecificLimits[ov.booth.id]
                put(ov.booth.id, custom?.let(::formatLimitInput) ?: "")
            }
        }
    }

    val parsedDefault = defaultAmountText.replace(",", ".").toDoubleOrNull()
    val isDefaultValid = parsedDefault != null && parsedDefault >= 1.0
    val arePerBoothInputsValid = !useCustomPerBooth || booths.all { ov ->
        val raw = perBoothInputs[ov.booth.id].orEmpty().trim()
        if (raw.isEmpty()) true
        else {
            val parsed = raw.replace(",", ".").toDoubleOrNull()
            parsed != null && parsed >= 1.0
        }
    }
    val canSave = isDefaultValid && arePerBoothInputsValid
    val presets = listOf(2500.0, 5000.0, 8000.0, 10000.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("admin_booth_cash_limit_dialog"),
        icon = {
            Icon(
                imageVector = Icons.Default.AccountBalanceWallet,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = "Tope Máximo de Caja en un Puesto",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Define el monto máximo de dinero en sorteos no cobrados por puesto (por defecto C$ 5,000). También puedes asignar un tope distinto para cada puesto.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 1. General Default Limit (defaults to 5000)
                OutlinedTextField(
                    value = defaultAmountText,
                    onValueChange = { raw ->
                        val filtered = raw.filter { it.isDigit() || it == '.' || it == ',' }
                        if (filtered.count { it == '.' || it == ',' } <= 1) {
                            defaultAmountText = filtered
                        }
                    },
                    label = { Text("Tope máximo general por defecto") },
                    prefix = { Text("C$ ", fontWeight = FontWeight.Bold) },
                    singleLine = true,
                    isError = defaultAmountText.isNotBlank() && !isDefaultValid,
                    supportingText = {
                        if (defaultAmountText.isNotBlank() && !isDefaultValid) {
                            Text("Ingresa un monto válido mayor o igual a C$ 1.00")
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_booth_cash_limit_input")
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(presets) { preset ->
                        val selected = parsedDefault != null && kotlin.math.abs(parsedDefault - preset) < 0.01
                        FilterChip(
                            selected = selected,
                            onClick = { defaultAmountText = preset.toLong().toString() },
                            label = {
                                Text(
                                    text = "C$ ${"%,.0f".format(preset)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            modifier = Modifier.testTag("admin_booth_limit_preset_${preset.toLong()}")
                        )
                    }
                }

                // 2. Per-Booth Custom Limits Toggle & Editor List
                if (booths.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { useCustomPerBooth = !useCustomPerBooth }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Asignar topes diferentes por puesto",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Deja vacío cualquier puesto para usar el tope general",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = useCustomPerBooth,
                                onCheckedChange = { useCustomPerBooth = it },
                                modifier = Modifier.testTag("admin_toggle_custom_per_booth_limits")
                            )
                        }
                    }

                    if (useCustomPerBooth) {
                        val defaultPlaceholder = if (isDefaultValid && parsedDefault != null) {
                            "General: ${formatMoney(parsedDefault)}"
                        } else {
                            "Usa tope general"
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            booths.forEach { ov ->
                                val rawVal = perBoothInputs[ov.booth.id].orEmpty()
                                val parsedBoothVal = rawVal.replace(",", ".").toDoubleOrNull()
                                val isBoothError = rawVal.isNotBlank() && (parsedBoothVal == null || parsedBoothVal < 1.0)
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (rawVal.isNotBlank()) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                        else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(5.dp)
                                            ) {
                                                Text(
                                                    text = ov.booth.displayBoothCode,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 10.sp
                                                    ),
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = ov.booth.name,
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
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
                                            }
                                        }
                                        OutlinedTextField(
                                            value = rawVal,
                                            onValueChange = { txt ->
                                                val filtered = txt.filter { it.isDigit() || it == '.' || it == ',' }
                                                if (filtered.count { it == '.' || it == ',' } <= 1) {
                                                    perBoothInputs[ov.booth.id] = filtered
                                                }
                                            },
                                            placeholder = {
                                                Text(
                                                    text = defaultPlaceholder,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            },
                                            prefix = { Text("C$ ", fontWeight = FontWeight.Bold) },
                                            trailingIcon = if (rawVal.isNotEmpty()) {
                                                {
                                                    IconButton(
                                                        onClick = { perBoothInputs[ov.booth.id] = "" },
                                                        modifier = Modifier.testTag("clear_booth_limit_${ov.booth.id}")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Close,
                                                            contentDescription = "Usar tope general",
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            } else null,
                                            singleLine = true,
                                            isError = isBoothError,
                                            supportingText = if (isBoothError) {
                                                { Text("Mínimo C$ 1.00") }
                                            } else null,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("admin_booth_custom_limit_input_${ov.booth.id}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (parsedDefault != null && canSave) {
                        val overrides = LinkedHashMap<String, Double?>()
                        booths.forEach { ov ->
                            if (useCustomPerBooth) {
                                val raw = perBoothInputs[ov.booth.id].orEmpty().trim()
                                overrides[ov.booth.id] = raw.replace(",", ".").toDoubleOrNull()?.takeIf { it >= 1.0 }
                            } else {
                                overrides[ov.booth.id] = null
                            }
                        }
                        onConfirmSave(parsedDefault, overrides)
                    }
                },
                enabled = canSave,
                modifier = Modifier.testTag("admin_save_booth_cash_limit_btn")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (useCustomPerBooth) "Guardar Topes" else "Guardar Tope")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
