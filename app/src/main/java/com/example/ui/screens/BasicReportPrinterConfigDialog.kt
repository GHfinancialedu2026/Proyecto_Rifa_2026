package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.DiscoveredPrinterDevice
import com.example.data.local.PrinterConnectionType
import com.example.data.local.ThermalPrinterConfig
import com.example.data.local.ThermalRollSize
import com.example.printing.ThermalPrinterManager
import com.example.ui.theme.*
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch

/**
 * Basic Report Printer Configuration module shared across ALL departments.
 * Allows selecting connection mode (Bluetooth, Wi-Fi/LAN TCP, Android System Print, or None),
 * discovering Bluetooth/network printers, setting paper roll width, copies, feed lines, and auto-cut,
 * testing connection, printing a test report, and persisting globally.
 */
@Composable
fun BasicReportPrinterConfigScreen(
    departmentLabel: String,
    currentConfig: ThermalPrinterConfig,
    viewModel: MainViewModel
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("basic_report_printer_config_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            color = MaterialTheme.colorScheme.background,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
        ) {
            BasicReportPrinterConfigForm(
                departmentLabel = departmentLabel,
                currentConfig = currentConfig,
                viewModel = viewModel,
                isDialogMode = false,
                onDismiss = null
            )
        }
    }
}

@Composable
fun BasicReportPrinterConfigDialog(
    departmentLabel: String,
    currentConfig: ThermalPrinterConfig,
    viewModel: MainViewModel,
    onDismiss: () -> Unit
) {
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
                .widthIn(max = 540.dp)
                .fillMaxHeight(0.88f)
                .testTag("basic_report_printer_config_dialog")
        ) {
            BasicReportPrinterConfigForm(
                departmentLabel = departmentLabel,
                currentConfig = currentConfig,
                viewModel = viewModel,
                isDialogMode = true,
                onDismiss = onDismiss
            )
        }
    }
}

@Composable
private fun BasicReportPrinterConfigForm(
    departmentLabel: String,
    currentConfig: ThermalPrinterConfig,
    viewModel: MainViewModel,
    isDialogMode: Boolean,
    onDismiss: (() -> Unit)?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var connectionType by remember(currentConfig) { mutableStateOf(currentConfig.connectionType) }
    var printerName by remember(currentConfig) { mutableStateOf(currentConfig.printerName) }
    var bluetoothAddress by remember(currentConfig) { mutableStateOf(currentConfig.bluetoothAddress) }
    var networkHost by remember(currentConfig) { mutableStateOf(currentConfig.networkHost) }
    var networkPortText by remember(currentConfig) { mutableStateOf(currentConfig.networkPort.toString()) }
    var paperRollSize by remember(currentConfig) { mutableStateOf(currentConfig.paperRollSize) }
    var copiesCount by remember(currentConfig) { mutableIntStateOf(currentConfig.copiesCount.coerceIn(1, 3)) }
    var feedLines by remember(currentConfig) { mutableIntStateOf(currentConfig.feedLinesAfterPrint.coerceIn(0, 6)) }
    var autoCut by remember(currentConfig) { mutableStateOf(currentConfig.autoCut) }

    var discoveredDevices by remember { mutableStateOf<List<DiscoveredPrinterDevice>>(emptyList()) }
    var isScanning by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }

    fun buildDraftConfig(): ThermalPrinterConfig {
        val parsedPort = networkPortText.trim().toIntOrNull()?.coerceIn(1, 65535) ?: 9100
        return currentConfig.copy(
            connectionType = connectionType,
            printerName = printerName.trim(),
            bluetoothAddress = bluetoothAddress.trim(),
            networkHost = networkHost.trim(),
            networkPort = parsedPort,
            paperRollSize = paperRollSize,
            copiesCount = copiesCount,
            feedLinesAfterPrint = feedLines,
            autoCut = autoCut
        )
    }

    fun loadPairedBluetooth() {
        ThermalPrinterManager.listPairedBluetoothPrinters(context)
            .onSuccess { list ->
                discoveredDevices = list
                feedbackIsError = false
                feedbackMessage = if (list.isEmpty()) {
                    "No se encontraron impresoras Bluetooth vinculadas. Vincúlela en los ajustes de Android."
                } else {
                    "${list.size} impresora(s) Bluetooth encontrada(s). Seleccione una."
                }
            }
            .onFailure { err ->
                feedbackIsError = true
                feedbackMessage = err.message ?: "No se pudieron listar impresoras Bluetooth."
            }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            loadPairedBluetooth()
        } else {
            feedbackIsError = true
            feedbackMessage = "Se requiere el permiso de Dispositivos Cercanos (Bluetooth) para detectar impresoras."
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header (shown as full dialog bar in dialog mode, or compact banner in full-screen mode)
        Surface(
            color = if (isDialogMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer,
            contentColor = if (isDialogMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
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
                    Icon(Icons.Default.Print, contentDescription = null)
                    Column {
                        Text(
                            text = "Impresora para Reportes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Configuración Básica • $departmentLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = (if (isDialogMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimaryContainer).copy(alpha = 0.85f)
                        )
                    }
                }
                if (isDialogMode && onDismiss != null) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("basic_printer_close_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar configuración de impresora",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }

        // Body
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                    // Status banner
                    val draft = buildDraftConfig()
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (draft.isConfigured) RiskGreen.copy(alpha = 0.12f) else RiskAmber.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, if (draft.isConfigured) RiskGreen else RiskAmber),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (draft.isConfigured) Icons.Default.CheckCircle else Icons.Default.Info,
                                contentDescription = null,
                                tint = if (draft.isConfigured) RiskGreen else RiskAmber
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = draft.displayName,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = "${connectionType.labelEs} • Rollo ${paperRollSize.widthMm}mm • ${copiesCount} copia(s)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 1. Connection Type
                    Text(
                        text = "1. Tipo de Conexión",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrinterConnectionType.entries.forEach { type ->
                            FilterChip(
                                selected = connectionType == type,
                                onClick = {
                                    connectionType = type
                                    discoveredDevices = emptyList()
                                    feedbackMessage = null
                                },
                                label = { Text(type.labelEs) },
                                modifier = Modifier.testTag("basic_printer_conn_${type.name}")
                            )
                        }
                    }

                    // Connection-specific settings
                    when (connectionType) {
                        PrinterConnectionType.BLUETOOTH -> {
                            OutlinedButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                        !ThermalPrinterManager.hasBluetoothConnectPermission(context)
                                    ) {
                                        btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                    } else {
                                        loadPairedBluetooth()
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("basic_printer_scan_bt_btn")
                            ) {
                                Icon(Icons.Default.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Buscar Impresoras Bluetooth Vinculadas", fontWeight = FontWeight.Bold)
                            }
                            OutlinedTextField(
                                value = printerName,
                                onValueChange = { printerName = it },
                                singleLine = true,
                                label = { Text("Nombre de impresora") },
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = bluetoothAddress,
                                onValueChange = { bluetoothAddress = it },
                                singleLine = true,
                                label = { Text("Dirección MAC Bluetooth (ej. 00:11:22:33:44:55)") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("basic_printer_bt_mac_input")
                            )
                        }
                        PrinterConnectionType.NETWORK_TCP -> {
                            OutlinedButton(
                                enabled = !isScanning,
                                onClick = {
                                    isScanning = true
                                    feedbackMessage = "Escaneando red local en puerto ${networkPortText.toIntOrNull() ?: 9100}..."
                                    feedbackIsError = false
                                    scope.launch {
                                        val port = networkPortText.toIntOrNull()?.coerceIn(1, 65535) ?: 9100
                                        val found = ThermalPrinterManager.scanNetworkPrinters(port = port)
                                        discoveredDevices = found
                                        isScanning = false
                                        feedbackMessage = if (found.isEmpty()) {
                                            "No se detectaron impresoras en la red local. Puede escribir la IP manualmente."
                                        } else {
                                            "${found.size} impresora(s) de red encontrada(s)."
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("basic_printer_scan_net_btn")
                            ) {
                                Icon(Icons.Default.WifiFind, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (isScanning) "Escaneando Red..." else "Buscar Impresoras Wi-Fi / LAN")
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = networkHost,
                                    onValueChange = { networkHost = it },
                                    singleLine = true,
                                    label = { Text("Dirección IP") },
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .testTag("basic_printer_net_host_input")
                                )
                                OutlinedTextField(
                                    value = networkPortText,
                                    onValueChange = { networkPortText = it.filter { ch -> ch.isDigit() } },
                                    singleLine = true,
                                    label = { Text("Puerto") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(0.7f)
                                        .testTag("basic_printer_net_port_input")
                                )
                            }
                            OutlinedTextField(
                                value = printerName,
                                onValueChange = { printerName = it },
                                singleLine = true,
                                label = { Text("Nombre de impresora (opcional)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PrinterConnectionType.SYSTEM_PRINT -> {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Utiliza el servicio de impresión nativo de Android (impresoras Wi-Fi, USB, Mopria o Guardar como PDF) al imprimir cualquier reporte.",
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            OutlinedTextField(
                                value = printerName,
                                onValueChange = { printerName = it },
                                singleLine = true,
                                label = { Text("Etiqueta de impresora (ej. Oficina / Caja)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        PrinterConnectionType.NONE -> {
                            Text(
                                text = "Seleccione Bluetooth, Red Wi-Fi/LAN o Impresora del Dispositivo para habilitar la impresión de reportes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Discovered devices list
                    if (discoveredDevices.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Dispositivos detectados:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            discoveredDevices.forEach { dev ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            printerName = dev.name
                                            if (dev.connectionType == PrinterConnectionType.BLUETOOTH) {
                                                bluetoothAddress = dev.addressOrHost
                                            } else if (dev.connectionType == PrinterConnectionType.NETWORK_TCP) {
                                                networkHost = dev.addressOrHost
                                                networkPortText = dev.port.toString()
                                            }
                                            feedbackIsError = false
                                            feedbackMessage = "Seleccionada: ${dev.name}"
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(dev.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                            Text(dev.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // 2. Basic Paper & Report Settings
                    Text(
                        text = "2. Formato Básico de Reporte",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThermalRollSize.entries.forEach { size ->
                            FilterChip(
                                selected = paperRollSize == size,
                                onClick = { paperRollSize = size },
                                label = { Text("${size.widthMm} mm") },
                                modifier = Modifier.testTag("basic_printer_size_${size.widthMm}")
                            )
                        }
                    }

                    // Copies & Feed Lines
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Copias:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { if (copiesCount > 1) copiesCount-- },
                                        enabled = copiesCount > 1
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "Menos copias")
                                    }
                                    Text(
                                        text = "$copiesCount",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    IconButton(
                                        onClick = { if (copiesCount < 3) copiesCount++ },
                                        enabled = copiesCount < 3
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Más copias")
                                    }
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Avance:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { if (feedLines > 0) feedLines-- },
                                        enabled = feedLines > 0
                                    ) {
                                        Icon(Icons.Default.Remove, contentDescription = "Menos avance")
                                    }
                                    Text(
                                        text = "$feedLines",
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    IconButton(
                                        onClick = { if (feedLines < 6) feedLines++ },
                                        enabled = feedLines < 6
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Más avance")
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Corte automático de papel", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("Envía comando de corte al finalizar reportes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = autoCut,
                            onCheckedChange = { autoCut = it },
                            modifier = Modifier.testTag("basic_printer_autocut_switch")
                        )
                    }

                    // Test Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = draft.isConfigured,
                            onClick = {
                                viewModel.testConfiguredPrinter(
                                    printContext = context,
                                    configOverride = draft,
                                    onResult = { ok, msg ->
                                        feedbackIsError = !ok
                                        feedbackMessage = msg
                                    }
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("basic_printer_test_conn_btn")
                        ) {
                            Text("Probar Conexión", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            enabled = draft.isConfigured,
                            onClick = {
                                viewModel.updateThermalPrinterConfig(config = draft) {
                                    viewModel.printGeneralReport(
                                        printContext = context,
                                        title = "PRUEBA DE IMPRESIÓN DE REPORTES",
                                        subtitle = "Departamento: $departmentLabel",
                                        lines = listOf(
                                            "Impresora: ${draft.displayName}",
                                            "Conexión: ${draft.connectionType.labelEs}",
                                            "Ancho de papel: ${draft.paperRollSize.widthMm} mm",
                                            "Copias configuradas: ${draft.copiesCount}",
                                            "Estado: Operativa para reportes"
                                        ),
                                        footer = "Configuración Básica de Impresora"
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("basic_printer_test_report_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reporte Prueba", fontWeight = FontWeight.Bold)
                        }
                    }

                    feedbackMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (feedbackIsError) RiskRed.copy(alpha = 0.12f) else RiskGreen.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (feedbackIsError) RiskRed else RiskGreen,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

        // Bottom Save Bar
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isDialogMode && onDismiss != null) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                ) {
                    Text("Cancelar")
                }
            }
            Button(
                onClick = {
                    val savedConfig = buildDraftConfig()
                    viewModel.updateThermalPrinterConfig(
                        config = savedConfig,
                        onSaved = {
                            feedbackIsError = false
                            feedbackMessage = "Configuración de impresora guardada (${savedConfig.displayName})."
                            if (isDialogMode) {
                                onDismiss?.invoke()
                            }
                        }
                    )
                },
                modifier = Modifier
                    .weight(1.3f)
                    .heightIn(min = 48.dp)
                    .testTag("basic_printer_save_btn")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Guardar Impresora", fontWeight = FontWeight.Bold)
            }
        }
    }
}
