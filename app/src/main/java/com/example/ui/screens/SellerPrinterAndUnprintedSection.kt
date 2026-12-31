package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.*
import com.example.printing.ThermalPrinterManager
import com.example.printing.UnprintedOriginalInvoice
import com.example.ui.components.BoothLogoImage
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun LazyListScope.sellerPrinterConfigItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    myBooth: BoothEntity?,
    unprintedCount: Int,
    onOpenUnprinted: () -> Unit,
    onSavedAndReturnToSales: () -> Unit = {}
) {
    item(key = "seller_printer_config_root") {
        SellerPrinterConfigContent(
            uiState = uiState,
            viewModel = viewModel,
            myBooth = myBooth,
            unprintedCount = unprintedCount,
            onOpenUnprinted = onOpenUnprinted,
            onSavedAndReturnToSales = onSavedAndReturnToSales
        )
    }
}

@Composable
private fun SellerPrinterConfigContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
    myBooth: BoothEntity?,
    unprintedCount: Int,
    onOpenUnprinted: () -> Unit,
    onSavedAndReturnToSales: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = uiState.currentUser ?: return
    val prefs = uiState.systemPrefs
    val savedCfg = prefs.printerConfig

    val boothRaffleName = remember(myBooth, user, prefs.customBrandName) {
        myBooth?.raffleName?.ifBlank { user.assignedRaffleName }?.ifBlank { prefs.customBrandName }
            ?: user.assignedRaffleName.ifBlank { prefs.customBrandName }
    }
    val boothDisplayName = myBooth?.name?.ifBlank { "Puesto POS" } ?: "Puesto POS"
    val boothLogoUri = myBooth?.customLogoUri.orEmpty()
    val boothQrPrintEnabled = myBooth?.qrPrintEnabled ?: true
    val boothRaffleNamePrintEnabled = myBooth?.raffleNamePrintEnabled ?: true

    // Editable printer configuration draft synchronized with DataStore
    var connectionType by remember(savedCfg) { mutableStateOf(savedCfg.connectionType) }
    var printerName by remember(savedCfg) { mutableStateOf(savedCfg.printerName) }
    var btAddress by remember(savedCfg) { mutableStateOf(savedCfg.bluetoothAddress) }
    var netHost by remember(savedCfg) { mutableStateOf(savedCfg.networkHost) }
    var netPortText by remember(savedCfg) { mutableStateOf(savedCfg.networkPort.toString()) }
    var rollType by remember(savedCfg) { mutableStateOf(savedCfg.paperRollType) }
    var rollSize by remember(savedCfg) { mutableStateOf(savedCfg.paperRollSize) }
    var printDensity by remember(savedCfg) { mutableStateOf(savedCfg.printDensity) }
    var printStyle by remember(savedCfg) { mutableStateOf(savedCfg.printStyle) }
    var logoPosition by remember(savedCfg) { mutableStateOf(savedCfg.logoPosition) }
    var logoSize by remember(savedCfg) { mutableStateOf(savedCfg.logoSize) }
    var logoColorMode by remember(savedCfg) { mutableStateOf(savedCfg.logoColorMode) }
    var soldItemFontSizeSp by remember(savedCfg) { mutableIntStateOf(savedCfg.soldItemFontSizeSp) }
    var printFooter by remember(savedCfg) { mutableStateOf(savedCfg.printFooter) }
    var copiesCount by remember(savedCfg) { mutableIntStateOf(savedCfg.copiesCount) }
    var feedLines by remember(savedCfg) { mutableIntStateOf(savedCfg.feedLinesAfterPrint) }
    var autoCut by remember(savedCfg) { mutableStateOf(savedCfg.autoCut) }
    var printLogo by remember(savedCfg) { mutableStateOf(savedCfg.printLogoHeader) }
    var openDrawer by remember(savedCfg) { mutableStateOf(savedCfg.openCashDrawer) }
    var autoPrintOnSale by remember(savedCfg) { mutableStateOf(savedCfg.autoPrintOnSale) }
    var charEncoding by remember(savedCfg) { mutableStateOf(savedCfg.characterEncoding) }
    var ticketIdNoticeText by remember(savedCfg) { mutableStateOf(savedCfg.ticketIdNoticeText) }
    var receiptHeader by remember(prefs.receiptHeaderText) { mutableStateOf(prefs.receiptHeaderText) }
    var receiptFooter by remember(prefs.receiptFooterText) { mutableStateOf(prefs.receiptFooterText) }
    var fontFamily by remember(prefs.receiptFontFamily) { mutableStateOf(ReceiptPrintFont.fromKey(prefs.receiptFontFamily).key) }
    var fontSizeSp by remember(prefs.receiptFontSizeSp) { mutableIntStateOf(prefs.receiptFontSizeSp) }
    var previewAsReprint by remember { mutableStateOf(false) }

    val draftConfig = remember(
        connectionType, printerName, btAddress, netHost, netPortText, rollType, rollSize,
        printDensity, printStyle, logoPosition, logoSize, logoColorMode, soldItemFontSizeSp, printFooter,
        copiesCount, feedLines, autoCut, printLogo, openDrawer, autoPrintOnSale,
        charEncoding, ticketIdNoticeText
    ) {
        ThermalPrinterConfig(
            connectionType = connectionType,
            printerName = printerName.trim(),
            bluetoothAddress = btAddress.trim(),
            networkHost = netHost.trim(),
            networkPort = (netPortText.toIntOrNull() ?: 9100).coerceIn(1, 65535),
            paperRollType = rollType,
            paperRollSize = rollSize,
            printDensity = printDensity,
            printStyle = printStyle,
            logoPosition = logoPosition,
            logoSize = logoSize,
            logoColorMode = logoColorMode,
            soldItemFontSizeSp = soldItemFontSizeSp.coerceIn(10, 22),
            printFooter = printFooter,
            copiesCount = copiesCount.coerceIn(1, 3),
            feedLinesAfterPrint = feedLines.coerceIn(0, 8),
            autoCut = autoCut,
            printQrCode = ImmutableQrPrintSpec.LOCKED_PRINT_QR_ENABLED,
            printLogoHeader = printLogo,
            openCashDrawer = openDrawer,
            autoPrintOnSale = autoPrintOnSale,
            characterEncoding = charEncoding,
            ticketIdNoticeText = ticketIdNoticeText.trim()
        )
    }

    // Discovery states
    var btDevices by remember { mutableStateOf<List<DiscoveredPrinterDevice>>(emptyList()) }
    var btStatusMsg by remember { mutableStateOf<String?>(null) }
    var netDevices by remember { mutableStateOf<List<DiscoveredPrinterDevice>>(emptyList()) }
    var isScanningNet by remember { mutableStateOf(false) }
    var netScanMessage by remember { mutableStateOf<String?>(null) }
    var connectionCheckResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var isTestingConnection by remember { mutableStateOf(false) }

    fun refreshBluetoothList() {
        ThermalPrinterManager.listPairedBluetoothPrinters(context)
            .onSuccess { list ->
                btDevices = list
                btStatusMsg = if (list.isEmpty()) {
                    "No se encontraron impresoras Bluetooth vinculadas (solo se muestran impresoras; audífonos, autos y otros accesorios se ocultan)."
                } else {
                    "${list.size} impresora(s) Bluetooth encontrada(s) (filtro activo: solo impresoras)."
                }
            }
            .onFailure { err ->
                btDevices = emptyList()
                btStatusMsg = err.message
            }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            refreshBluetoothList()
        } else {
            btStatusMsg = "Permiso Bluetooth denegado. Concédalo en Ajustes para listar impresoras inalámbricas."
        }
    }

    LaunchedEffect(connectionType) {
        if (connectionType == PrinterConnectionType.BLUETOOTH && ThermalPrinterManager.hasBluetoothConnectPermission(context)) {
            refreshBluetoothList()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionHeader(
            title = stringResource(R.string.printer_screen_title),
            subtitle = stringResource(R.string.printer_screen_subtitle)
        )

        // Real-Time Booth Paper Roll Consumption & Print History (in cm)
        val boothPaperConfig = remember(uiState.scopedBoothPaperRollConfigs, myBooth?.id) {
            myBooth?.let { b -> uiState.scopedBoothPaperRollConfigs.firstOrNull { it.boothId == b.id } }
        }
        SellerBoothPaperConsumptionCard(
            booth = myBooth,
            config = boothPaperConfig,
            logs = uiState.scopedPaperRollConsumptionLogs
        )

        // Hero Active Printer Status & Quick Test Actions
        ElevatedCard(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.elevatedCardColors(
                containerColor = if (draftConfig.isConfigured) MidnightNavy else MaterialTheme.colorScheme.surfaceVariant
            ),
            modifier = Modifier.fillMaxWidth().testTag("printer_status_hero_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (draftConfig.isConfigured) ImperialTeal.copy(alpha = 0.25f) else RiskAmberContainer,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = when (draftConfig.connectionType) {
                                        PrinterConnectionType.BLUETOOTH -> Icons.Default.BluetoothConnected
                                        PrinterConnectionType.NETWORK_TCP -> Icons.Default.Wifi
                                        PrinterConnectionType.SYSTEM_PRINT -> Icons.Default.Print
                                        PrinterConnectionType.NONE -> Icons.Default.PrintDisabled
                                    },
                                    contentDescription = null,
                                    tint = if (draftConfig.isConfigured) BurnishedGoldLight else RiskAmber
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = draftConfig.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (draftConfig.isConfigured) Color.White else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${draftConfig.connectionType.labelEs} • ${draftConfig.shortSpecSummary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (draftConfig.isConfigured) Color.White.copy(alpha = 0.82f) else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (draftConfig.isConfigured) RiskGreen else RiskAmber
                    ) {
                        Text(
                            text = if (draftConfig.isConfigured) "ACTIVA" else "SIN CONFIG.",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Configuración global del dispositivo: todos los boletos y reportes usarán estos ajustes. 'Imprimir Prueba' emite una factura demo ajena al sistema de rifas.",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (draftConfig.isConfigured) BurnishedGoldLight else MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            isTestingConnection = true
                            connectionCheckResult = null
                            viewModel.testConfiguredPrinter(
                                printContext = context,
                                configOverride = draftConfig
                            ) { ok, msg ->
                                isTestingConnection = false
                                connectionCheckResult = ok to msg
                            }
                        },
                        enabled = !isTestingConnection,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = if (draftConfig.isConfigured) Color.White else MaterialTheme.colorScheme.primary
                        ),
                        border = BorderStroke(
                            1.dp,
                            if (draftConfig.isConfigured) Color.White.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("printer_test_connection_btn")
                    ) {
                        if (isTestingConnection) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(17.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.printer_test_connection_action), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        onClick = {
                            viewModel.printConfiguredTestPage(
                                printContext = context,
                                raffleName = boothRaffleName,
                                boothName = boothDisplayName,
                                boothCustomLogoUri = boothLogoUri,
                                configOverride = draftConfig,
                                fontSizeSpOverride = fontSizeSp,
                                fontFamilyOverride = fontFamily,
                                headerTextOverride = receiptHeader,
                                footerTextOverride = receiptFooter
                            )
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BurnishedGold,
                            contentColor = DeepInkText
                        ),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("printer_test_print_btn")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.printer_test_print_action), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                connectionCheckResult?.let { (ok, msg) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (ok) RiskGreenContainer else RiskRedContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = if (ok) RiskGreen else RiskRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepInkText
                            )
                        }
                    }
                }
            }
        }

        // Shortcut banner if there are unprinted original invoices waiting
        if (unprintedCount > 0) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = RiskAmberContainer,
                border = BorderStroke(1.5.dp, RiskAmber),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenUnprinted)
                    .testTag("printer_open_unprinted_shortcut")
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.PrintDisabled, contentDescription = null, tint = DeepInkText)
                        Column {
                            Text(
                                text = "$unprintedCount factura(s) pendiente(s) de impresión original",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText
                            )
                            Text(
                                text = "Toca aquí para ver las facturas no impresas e imprimir su original.",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = DeepInkText)
                }
            }
        }

        // 1. Connection & Device Selection (Bluetooth / Network Wi-Fi-LAN / System Print)
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "1. Selección de Impresora (Inalámbrica / Red / Sistema)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(PrinterConnectionType.entries) { mode ->
                        FilterChip(
                            selected = connectionType == mode,
                            onClick = { connectionType = mode },
                            label = { Text(mode.labelEs) },
                            leadingIcon = {
                                Icon(
                                    imageVector = when (mode) {
                                        PrinterConnectionType.BLUETOOTH -> Icons.Default.Bluetooth
                                        PrinterConnectionType.NETWORK_TCP -> Icons.Default.Wifi
                                        PrinterConnectionType.SYSTEM_PRINT -> Icons.Default.Print
                                        PrinterConnectionType.NONE -> Icons.Default.Block
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("printer_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = connectionType.descriptionEs,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                when (connectionType) {
                    PrinterConnectionType.BLUETOOTH -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                        !ThermalPrinterManager.hasBluetoothConnectPermission(context)
                                    ) {
                                        btPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                                    } else {
                                        refreshBluetoothList()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("printer_scan_bt_btn")
                            ) {
                                Icon(Icons.Default.BluetoothSearching, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.printer_scan_bluetooth_action))
                            }
                        }

                        btStatusMsg?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        if (btDevices.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                btDevices.forEach { dev ->
                                    val selected = btAddress.equals(dev.addressOrHost, ignoreCase = true)
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) ImperialTeal.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) ImperialTeal else MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                printerName = dev.name
                                                btAddress = dev.addressOrHost
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(dev.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                                Text(dev.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            if (selected) {
                                                Icon(Icons.Default.CheckCircle, contentDescription = "Seleccionada", tint = ImperialTeal)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = printerName,
                            onValueChange = { printerName = it },
                            label = { Text("Nombre de Impresora Bluetooth") },
                            placeholder = { Text("Ej: POS-58 Térmica") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = btAddress,
                            onValueChange = { btAddress = it.uppercase() },
                            label = { Text("Dirección MAC Bluetooth") },
                            placeholder = { Text("Ej: 00:11:22:33:44:55") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("printer_bt_mac_input")
                        )
                    }

                    PrinterConnectionType.NETWORK_TCP -> {
                        val localIp = remember { ThermalPrinterManager.findLocalIpv4Address() }
                        if (!localIp.isNullOrBlank()) {
                            Text(
                                text = "IP local del dispositivo: $localIp",
                                style = MaterialTheme.typography.labelSmall,
                                color = ImperialTeal,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        OutlinedTextField(
                            value = printerName,
                            onValueChange = { printerName = it },
                            label = { Text("Alias / Nombre de Impresora de Red") },
                            placeholder = { Text("Ej: Epson TM-T20 Caja") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = netHost,
                                onValueChange = { netHost = it.trim() },
                                label = { Text("Dirección IP / Host") },
                                placeholder = { Text("192.168.1.100") },
                                singleLine = true,
                                modifier = Modifier.weight(2f).testTag("printer_net_host_input")
                            )
                            OutlinedTextField(
                                value = netPortText,
                                onValueChange = { netPortText = it.filter(Char::isDigit).take(5) },
                                label = { Text("Puerto") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("printer_net_port_input")
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(9100 to "9100 (RAW)", 9101 to "9101", 631 to "631 (IPP)").forEach { (p, lbl) ->
                                FilterChip(
                                    selected = netPortText == p.toString(),
                                    onClick = { netPortText = p.toString() },
                                    label = { Text(lbl) }
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = {
                                isScanningNet = true
                                netScanMessage = "Escaneando red local en puerto ${netPortText.toIntOrNull() ?: 9100}..."
                                scope.launch {
                                    val found = ThermalPrinterManager.scanNetworkPrinters(netPortText.toIntOrNull() ?: 9100)
                                    netDevices = found
                                    isScanningNet = false
                                    netScanMessage = if (found.isEmpty()) {
                                        "No se detectaron impresoras abiertas en el puerto ${netPortText.toIntOrNull() ?: 9100}. Puedes ingresar la IP manualmente."
                                    } else {
                                        "Se encontraron ${found.size} impresora(s) en la red local."
                                    }
                                }
                            },
                            enabled = !isScanningNet,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("printer_scan_net_btn")
                        ) {
                            if (isScanningNet) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.WifiFind, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.printer_scan_network_action))
                        }
                        netScanMessage?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        netDevices.forEach { dev ->
                            val selected = netHost == dev.addressOrHost && netPortText == dev.port.toString()
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) ImperialTeal.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) ImperialTeal else MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    printerName = dev.name
                                    netHost = dev.addressOrHost
                                    netPortText = dev.port.toString()
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(dev.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                        Text(dev.detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (selected) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = "Seleccionada", tint = ImperialTeal)
                                    }
                                }
                            }
                        }
                    }

                    PrinterConnectionType.SYSTEM_PRINT -> {
                        OutlinedTextField(
                            value = printerName,
                            onValueChange = { printerName = it },
                            label = { Text("Nombre Referencial de Impresora Instalada") },
                            placeholder = { Text("Ej: Impresora Wi-Fi Mopria / Android") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    PrinterConnectionType.NONE -> {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RiskAmberContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Modo sin impresora: al pulsar Cobrar y Emitir la venta se registrará normalmente y el comprobante quedará guardado en 'No Impresas' para imprimir su original cuando conecte una impresora.",
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepInkText,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. Thermal Roll Type & Roll Size
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "2. Rollo Térmico y Tamaño del Papel",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text("Tamaño del Rollo:", style = MaterialTheme.typography.labelLarge)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(ThermalRollSize.entries) { sz ->
                        FilterChip(
                            selected = rollSize == sz,
                            onClick = { rollSize = sz },
                            label = { Text("${sz.widthMm} mm (${sz.columnsPerLine} cols)") },
                            modifier = Modifier.testTag("printer_roll_size_${sz.widthMm}")
                        )
                    }
                }
                Text("Tipo de Rollo Térmico:", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThermalRollType.entries.forEach { rt ->
                        val selected = rollType == rt
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) ImperialTeal.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) ImperialTeal else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { rollType = rt }
                                .testTag("printer_roll_type_${rt.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RadioButton(selected = selected, onClick = { rollType = rt })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rt.labelEs, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text(rt.descriptionEs, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. 3 Print Styles + Booth Logo Position + Live Thermal Preview (Rifa / Puesto / Vendedor at start)
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "3. Estilos de Impresión (3 Formatos) y Posición del Logo del Puesto",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Al inicio del boleto se cargan automáticamente el Nombre de la Rifa, Nombre del Puesto y Vendedor junto con el logo asignado a tu puesto.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 3 selectable styles
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ThermalTicketPrintStyle.entries.forEach { st ->
                        val selected = printStyle == st
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MidnightNavy.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) ImperialTeal else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { printStyle = st }
                                .testTag("printer_style_${st.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                RadioButton(selected = selected, onClick = { printStyle = st })
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(st.labelEs, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text(st.descriptionEs, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                // Grouped Booth Logo Configuration Panel (Enable/Disable, Position, Physical Size & Original/Monochrome Mode)
                HorizontalDivider()
                val isLogoActive = printLogo && logoPosition != BoothLogoPosition.HIDDEN
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isLogoActive) ImperialTeal.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("printer_logo_config_group")
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PreviewBoothLogoBadge(
                                logoUri = boothLogoUri,
                                sizeDp = 42,
                                colorMode = logoColorMode
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Configuración del Logo del Puesto",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (isLogoActive) {
                                        "$boothDisplayName • ${logoPosition.shortLabelEs} • ${logoSize.shortLabelEs} • ${logoColorMode.shortLabelEs}"
                                    } else {
                                        "$boothDisplayName • Oculto en impresión física"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isLogoActive,
                                onCheckedChange = { enabled ->
                                    printLogo = enabled
                                    if (enabled && logoPosition == BoothLogoPosition.HIDDEN) {
                                        logoPosition = BoothLogoPosition.TOP_CENTER
                                    } else if (!enabled) {
                                        logoPosition = BoothLogoPosition.HIDDEN
                                    }
                                },
                                modifier = Modifier.testTag("printer_logo_switch")
                            )
                        }

                        AnimatedVisibility(visible = isLogoActive) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                                // 1. Logo Position
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Posición en el Boleto:",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(BoothLogoPosition.entries) { pos ->
                                            FilterChip(
                                                selected = logoPosition == pos,
                                                onClick = {
                                                    logoPosition = pos
                                                    printLogo = pos != BoothLogoPosition.HIDDEN
                                                },
                                                label = { Text(pos.labelEs) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = when (pos) {
                                                            BoothLogoPosition.TOP_CENTER -> Icons.Default.FormatAlignCenter
                                                            BoothLogoPosition.TOP_LEFT -> Icons.Default.FormatAlignLeft
                                                            BoothLogoPosition.TOP_RIGHT -> Icons.Default.FormatAlignRight
                                                            BoothLogoPosition.HIDDEN -> Icons.Default.VisibilityOff
                                                        },
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                modifier = Modifier.testTag("printer_logo_pos_${pos.name.lowercase()}")
                                            )
                                        }
                                    }
                                }

                                // 2. Logo Physical Size
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Tamaño del Logo en Impresión Física (${logoSize.labelEs}):",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(BoothLogoSize.entries) { sz ->
                                            FilterChip(
                                                selected = logoSize == sz,
                                                onClick = { logoSize = sz },
                                                label = { Text(sz.labelEs) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.PhotoSizeSelectLarge,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                modifier = Modifier.testTag("printer_logo_size_${sz.name.lowercase()}")
                                            )
                                        }
                                    }
                                }

                                // 3. Logo Color Mode (Original vs Monochrome)
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "Modo de Color del Logo:",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        BoothLogoColorMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = logoColorMode == mode,
                                                onClick = { logoColorMode = mode },
                                                label = { Text(mode.labelEs) },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = if (mode == BoothLogoColorMode.ORIGINAL) {
                                                            Icons.Default.Palette
                                                        } else {
                                                            Icons.Default.Contrast
                                                        },
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("printer_logo_color_${mode.name.lowercase()}")
                                            )
                                        }
                                    }
                                    Text(
                                        text = logoColorMode.descriptionEs,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Ticket Visual Preview reflecting Style, Logo Position, Roll Width, Font, Sizes, Subtitle, Reprint, Notice & Footer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Vista Previa (${rollSize.widthMm}mm • ${fontSizeSp}sp • Nº ${soldItemFontSizeSp}sp):",
                        style = MaterialTheme.typography.labelLarge,
                        color = ImperialTeal,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = !previewAsReprint,
                            onClick = { previewAsReprint = false },
                            label = { Text("Original") },
                            modifier = Modifier.testTag("printer_preview_original_chip")
                        )
                        FilterChip(
                            selected = previewAsReprint,
                            onClick = { previewAsReprint = true },
                            label = { Text("Reimpreso") },
                            modifier = Modifier.testTag("printer_preview_reprint_chip")
                        )
                    }
                }
                ThermalTicketLivePreviewCard(
                    raffleName = boothRaffleName,
                    boothName = boothDisplayName,
                    sellerName = user.fullName,
                    boothLogoUri = boothLogoUri,
                    config = draftConfig,
                    receiptHeader = receiptHeader,
                    receiptFooter = receiptFooter,
                    fontFamilyKey = fontFamily,
                    fontSizeSp = fontSizeSp,
                    previewAsReprint = previewAsReprint,
                    qrPrintEnabled = boothQrPrintEnabled,
                    raffleNamePrintEnabled = boothRaffleNamePrintEnabled
                )
            }
        }

        // 4. Printing Options for Tickets & Reports
        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "4. Opciones de Impresión de Boletos y Reportes",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )

                Text("Densidad / Contraste Térmico:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrinterDensity.entries.forEach { d ->
                        FilterChip(
                            selected = printDensity == d,
                            onClick = { printDensity = d },
                            label = { Text(d.labelEs) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Copias por boleto:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 2, 3).forEach { c ->
                            FilterChip(
                                selected = copiesCount == c,
                                onClick = { copiesCount = c },
                                label = { Text("${c}x") }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Líneas de espacio después del pie de página ($feedLines lín.):",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Define cuántas líneas en blanco se agregan debajo del pie de página antes de cortar o rasgar el papel.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(0, 1, 2, 3, 4, 5, 6, 8)) { fl ->
                            FilterChip(
                                selected = feedLines == fl,
                                onClick = { feedLines = fl },
                                label = { Text(if (fl == 0) "0 (Sin esp.)" else "$fl lín.") },
                                modifier = Modifier.testTag("printer_post_footer_lines_$fl")
                            )
                        }
                    }
                }

                Text(
                    text = "Tipografía (5 Fuentes) y Tamaño General (${fontSizeSp}sp):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ReceiptPrintFont.entries) { fontOption ->
                        FilterChip(
                            selected = fontFamily == fontOption.key,
                            onClick = { fontFamily = fontOption.key },
                            label = {
                                Text(
                                    text = fontOption.labelEs,
                                    fontFamily = resolveReceiptComposeFontFamily(fontOption.key)
                                )
                            },
                            modifier = Modifier.testTag("printer_font_${fontOption.key.lowercase()}")
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(12, 14, 16, 18, 20, 22)) { sz ->
                        FilterChip(
                            selected = fontSizeSp == sz,
                            onClick = { fontSizeSp = sz },
                            label = { Text("${sz}sp") },
                            modifier = Modifier.testTag("printer_base_font_size_$sz")
                        )
                    }
                }

                // Configurable Size for Sold Number & Sold Amount
                Text(
                    text = "Tamaño de Número y Monto Vendido (${soldItemFontSizeSp}sp):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(
                        listOf(
                            14 to "14sp Normal",
                            16 to "16sp Mediano",
                            18 to "18sp Grande",
                            20 to "20sp Extra",
                            22 to "22sp Jumbo",
                            24 to "24sp Máximo",
                            26 to "26sp Ultra"
                        )
                    ) { (sz, lbl) ->
                        FilterChip(
                            selected = soldItemFontSizeSp == sz,
                            onClick = { soldItemFontSizeSp = sz },
                            label = { Text(lbl) },
                            modifier = Modifier.testTag("printer_sold_item_size_$sz")
                        )
                    }
                }

                // Immediate Inline Print Sample validating 5 fonts, ticket size, roll width, sold item size, post-footer space & enlarged TOTAL
                val sampleFont = remember(fontFamily) { resolveReceiptComposeFontFamily(fontFamily) }
                val sampleFontMeta = remember(fontFamily) { ReceiptPrintFont.fromKey(fontFamily) }
                val sampleTotalSp = maxOf(fontSizeSp + 5, soldItemFontSizeSp + 3).coerceIn(20, 32)
                val hasUnsavedTypographyChanges = fontFamily != ReceiptPrintFont.fromKey(prefs.receiptFontFamily).key ||
                    fontSizeSp != prefs.receiptFontSizeSp ||
                    soldItemFontSizeSp != savedCfg.soldItemFontSizeSp ||
                    rollSize != savedCfg.paperRollSize ||
                    feedLines != savedCfg.feedLinesAfterPrint ||
                    logoSize != savedCfg.logoSize ||
                    logoColorMode != savedCfg.logoColorMode ||
                    logoPosition != savedCfg.logoPosition ||
                    printLogo != savedCfg.printLogoHeader
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFFFDF9),
                    border = BorderStroke(1.2.dp, ImperialTeal.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth().testTag("printer_typography_live_sample")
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
                                text = "VALIDACIÓN EN VIVO • ${sampleFontMeta.labelEs}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ImperialTeal,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (hasUnsavedTypographyChanges) RiskAmberContainer else RiskGreenContainer
                            ) {
                                Text(
                                    text = if (hasUnsavedTypographyChanges) "SIN GUARDAR" else "ACTIVO",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasUnsavedTypographyChanges) DeepInkText else RiskGreen,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "Rollo ${rollSize.widthMm}mm • Texto ${fontSizeSp}sp • Nº/Mto ${soldItemFontSizeSp}sp • Total ${sampleTotalSp}sp • Post-pie ${feedLines} lín.",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF475569)
                        )
                        HorizontalDivider(color = Color(0xFFCBD5E1))
                        Text(
                            text = "Sorteo: Mañana",
                            fontFamily = sampleFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = fontSizeSp.sp,
                            color = Color(0xFF0F172A)
                        )
                        Text(
                            text = "#Fac: 9A4F2C10",
                            fontFamily = sampleFont,
                            fontSize = fontSizeSp.sp,
                            color = Color(0xFF334155)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Nº 07",
                                fontFamily = sampleFont,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = soldItemFontSizeSp.sp,
                                color = Color(0xFF0F172A)
                            )
                            Text(
                                text = "C$ 20.00",
                                fontFamily = sampleFont,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = soldItemFontSizeSp.sp,
                                color = Color(0xFF0F172A)
                            )
                        }
                        HorizontalDivider(color = Color(0xFFCBD5E1))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "TOTAL",
                                fontFamily = sampleFont,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = sampleTotalSp.sp,
                                color = Color(0xFF0D253F)
                            )
                            Text(
                                text = "C$ 20.00",
                                fontFamily = sampleFont,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = sampleTotalSp.sp,
                                color = Color(0xFF0D253F)
                            )
                        }
                        if (printFooter && receiptFooter.isNotBlank()) {
                            Text(
                                text = receiptFooter,
                                fontFamily = sampleFont,
                                fontSize = (fontSizeSp - 2).coerceAtLeast(8).sp,
                                color = Color(0xFF64748B),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = "(Sin pie de página en impresión)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }

                Text("Codificación de Caracteres (Acentos / Ñ):", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("CP850", "CP1252", "UTF-8").forEach { enc ->
                        FilterChip(selected = charEncoding == enc, onClick = { charEncoding = enc }, label = { Text(enc) })
                    }
                }

                HorizontalDivider()
                PrinterToggleRow(
                    title = "Impresión Automática al Cobrar y Emitir",
                    subtitle = "Si falla o no hay impresora, crea la venta y guarda el original en 'No Impresas'.",
                    checked = autoPrintOnSale,
                    onCheckedChange = { autoPrintOnSale = it },
                    tag = "printer_auto_print_switch"
                )
                PrinterToggleRow(
                    title = "Corte Automático de Papel (Auto-Cut)",
                    subtitle = "Envía comando ESC/POS de corte parcial al finalizar.",
                    checked = autoCut,
                    onCheckedChange = { autoCut = it },
                    tag = "printer_autocut_switch"
                )
                Surface(
                    color = if (boothQrPrintEnabled) {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                    } else {
                        RiskAmberContainer.copy(alpha = 0.45f)
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.dp,
                        if (boothQrPrintEnabled) ImperialTeal.copy(alpha = 0.45f) else RiskAmber.copy(alpha = 0.6f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("printer_qr_locked_spec_card")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Configuración QR controlada por el Administrador",
                            tint = if (boothQrPrintEnabled) ImperialTeal else RiskAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (boothQrPrintEnabled) {
                                    "Impresión de QR: Activa • Tamaño Fijo 3×3 cm (${ImmutableQrPrintSpec.LOCKED_PHYSICAL_SIZE_MM}mm)"
                                } else {
                                    "Impresión de QR: Desactivada por el Administrador"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (boothQrPrintEnabled) {
                                    "Habilitada desde Administración → Gestión → Puestos. El QR se imprime en tamaño fijo uniforme de 3×3 cm (${ImmutableQrPrintSpec.LOCKED_THERMAL_DOTS_SIZE} dots) y no puede ser modificado por ningún usuario."
                                } else {
                                    "El Administrador deshabilitó la impresión de QR para este puesto. Solo el Administrador puede reactivarla desde Gestión → Puestos (se conserva el tamaño fijo de 3×3 cm no modificable)."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                PrinterToggleRow(
                    title = "Agregar Pie de Página al Boleto",
                    subtitle = if (printFooter) "El pie de página se imprimirá al final del boleto." else "Desactivado: el boleto se imprimirá sin pie de página.",
                    checked = printFooter,
                    onCheckedChange = { printFooter = it },
                    tag = "printer_footer_switch"
                )
                PrinterToggleRow(
                    title = "Abrir Cajón de Dinero (Pulso RJ11)",
                    subtitle = "Activa el pulso de apertura de gaveta tras imprimir el boleto.",
                    checked = openDrawer,
                    onCheckedChange = { openDrawer = it },
                    tag = "printer_drawer_switch"
                )

                HorizontalDivider()
                OutlinedTextField(
                    value = receiptHeader,
                    onValueChange = { receiptHeader = it },
                    label = { Text("Subtítulo del Boleto (Línea Principal)") },
                    placeholder = { Text("Ej: Comprobante Oficial de Sorteo") },
                    supportingText = {
                        Text("Se imprime en la línea donde antes decía 'Boleto Original'. Si el boleto es reimpreso, la leyenda 'REIMPRESO' aparecerá justo debajo.")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("printer_subtitle_input")
                )
                OutlinedTextField(
                    value = ticketIdNoticeText,
                    onValueChange = { ticketIdNoticeText = it },
                    label = { Text("Leyenda de Cobro / ID del Boleto") },
                    placeholder = { Text(ThermalPrinterConfig.DEFAULT_TICKET_ID_NOTICE) },
                    supportingText = {
                        Text("Editable por el vendedor (por defecto: \"${ThermalPrinterConfig.DEFAULT_TICKET_ID_NOTICE}\"). Déjelo vacío para omitirlo.")
                    },
                    trailingIcon = {
                        if (ticketIdNoticeText.trim() != ThermalPrinterConfig.DEFAULT_TICKET_ID_NOTICE) {
                            IconButton(
                                onClick = { ticketIdNoticeText = ThermalPrinterConfig.DEFAULT_TICKET_ID_NOTICE },
                                modifier = Modifier.testTag("printer_id_notice_reset_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.RestartAlt,
                                    contentDescription = "Restaurar leyenda por defecto"
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("printer_id_notice_input")
                )
                if (printFooter) {
                    OutlinedTextField(
                        value = receiptFooter,
                        onValueChange = { receiptFooter = it },
                        label = { Text("Texto del Pie de Página") },
                        placeholder = { Text("Ej: Conserve su boleto para reclamo de premios.") },
                        modifier = Modifier.fillMaxWidth().testTag("printer_footer_input")
                    )
                }

                Button(
                    onClick = {
                        viewModel.updateThermalPrinterConfig(
                            config = draftConfig,
                            headerText = receiptHeader,
                            footerText = receiptFooter,
                            fontSizeSp = fontSizeSp,
                            fontFamily = fontFamily,
                            onSaved = onSavedAndReturnToSales
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("save_printer_config_btn")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.printer_save_config_action),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun PrinterToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun ThermalTicketLivePreviewCard(
    raffleName: String,
    boothName: String,
    sellerName: String,
    boothLogoUri: String,
    config: ThermalPrinterConfig,
    receiptHeader: String,
    receiptFooter: String,
    fontFamilyKey: String,
    fontSizeSp: Int,
    previewAsReprint: Boolean = false,
    qrPrintEnabled: Boolean = true,
    raffleNamePrintEnabled: Boolean = true
) {
    val previewMaxWidth = when (config.paperRollSize) {
        ThermalRollSize.MM_58 -> 222.dp
        ThermalRollSize.MM_76 -> 262.dp
        ThermalRollSize.MM_80 -> 296.dp
        ThermalRollSize.MM_112 -> 352.dp
    }
    val previewFont = resolveReceiptComposeFontFamily(fontFamilyKey)
    val isExecutive = config.printStyle == ThermalTicketPrintStyle.EXECUTIVE_FRAMED
    val isCompact = config.printStyle == ThermalTicketPrintStyle.COMPACT_EXPRESS
    val effectiveLogoPos = if (config.printLogoHeader) config.logoPosition else BoothLogoPosition.HIDDEN
    val textColor = if (config.printDensity == PrinterDensity.LIGHT) Color(0xFF4B5563) else Color(0xFF0F172A)
    val accentColor = if (isExecutive) Color(0xFF8A5A00) else Color(0xFF0F6B7A)

    // Dynamic typography scaled directly from fontSizeSp (12sp..22sp), soldItemFontSizeSp (14sp..26sp) & enlarged TOTAL line
    val baseSp = fontSizeSp.coerceIn(10, 24).toFloat()
    val headerSp = (baseSp + if (isCompact) 1f else 3f).sp
    val boothSp = baseSp.sp
    val metaSp = (baseSp - 1f).coerceAtLeast(10f).sp
    val footerSp = (baseSp - 2f).coerceAtLeast(9.5f).sp
    val soldItemSp = config.soldItemFontSizeSp.coerceIn(12, 28).sp
    val totalSp = maxOf(baseSp + 5f, config.soldItemFontSizeSp.toFloat() + 3f).coerceIn(20f, 32f).sp

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            color = Color(0xFFFFFDF9),
            shape = RoundedCornerShape(10.dp),
            shadowElevation = 3.dp,
            border = BorderStroke(
                width = if (isExecutive) 2.dp else 1.dp,
                color = if (isExecutive) MidnightNavy else Color(0xFFCBD5E1)
            ),
            modifier = Modifier
                .widthIn(max = previewMaxWidth)
                .fillMaxWidth()
                .testTag("printer_live_ticket_preview")
        ) {
            Column(
                modifier = Modifier.padding(if (isCompact) 10.dp else 14.dp),
                verticalArrangement = Arrangement.spacedBy(if (isCompact) 3.dp else 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isExecutive) {
                    HorizontalDivider(thickness = 2.dp, color = MidnightNavy)
                    HorizontalDivider(thickness = 1.dp, color = BurnishedGold)
                }

                // START OF TICKET: Logo in configured position, size & Original/Monochrome mode + Raffle Name + Booth Name + Seller
                val centerLogoDp = (config.logoSize.previewCenterDp - if (isCompact) 8 else 0).coerceAtLeast(28)
                val sideLogoDp = config.logoSize.previewSideDp
                when (effectiveLogoPos) {
                    BoothLogoPosition.TOP_CENTER -> {
                        PreviewBoothLogoBadge(
                            logoUri = boothLogoUri,
                            sizeDp = centerLogoDp,
                            colorMode = config.logoColorMode
                        )
                        if (raffleNamePrintEnabled && raffleName.isNotBlank()) {
                            Text(
                                text = raffleName.uppercase(),
                                fontFamily = previewFont,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = headerSp,
                                color = textColor,
                                textAlign = TextAlign.Center
                            )
                        }
                        Text(
                            text = "Puesto: $boothName",
                            fontFamily = previewFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = boothSp,
                            color = accentColor,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Vendedor: $sellerName",
                            fontFamily = previewFont,
                            fontSize = metaSp,
                            color = textColor,
                            textAlign = TextAlign.Center
                        )
                    }
                    BoothLogoPosition.TOP_LEFT -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PreviewBoothLogoBadge(
                                logoUri = boothLogoUri,
                                sizeDp = sideLogoDp,
                                colorMode = config.logoColorMode
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                if (raffleNamePrintEnabled && raffleName.isNotBlank()) {
                                    Text(raffleName.uppercase(), fontFamily = previewFont, fontWeight = FontWeight.ExtraBold, fontSize = headerSp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("Puesto: $boothName", fontFamily = previewFont, fontWeight = FontWeight.Bold, fontSize = metaSp, color = accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Vend: $sellerName", fontFamily = previewFont, fontSize = metaSp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    BoothLogoPosition.TOP_RIGHT -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                if (raffleNamePrintEnabled && raffleName.isNotBlank()) {
                                    Text(raffleName.uppercase(), fontFamily = previewFont, fontWeight = FontWeight.ExtraBold, fontSize = headerSp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Text("Puesto: $boothName", fontFamily = previewFont, fontWeight = FontWeight.Bold, fontSize = metaSp, color = accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("Vend: $sellerName", fontFamily = previewFont, fontSize = metaSp, color = textColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            PreviewBoothLogoBadge(
                                logoUri = boothLogoUri,
                                sizeDp = sideLogoDp,
                                colorMode = config.logoColorMode
                            )
                        }
                    }
                    BoothLogoPosition.HIDDEN -> {
                        if (raffleNamePrintEnabled && raffleName.isNotBlank()) {
                            Text(raffleName.uppercase(), fontFamily = previewFont, fontWeight = FontWeight.ExtraBold, fontSize = headerSp, color = textColor, textAlign = TextAlign.Center)
                        }
                        Text("Puesto: $boothName", fontFamily = previewFont, fontWeight = FontWeight.Bold, fontSize = boothSp, color = accentColor, textAlign = TextAlign.Center)
                        Text("Vendedor: $sellerName", fontFamily = previewFont, fontSize = metaSp, color = textColor, textAlign = TextAlign.Center)
                    }
                }

                Text(
                    text = "Sorteo: 11:00",
                    fontFamily = previewFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = metaSp,
                    color = textColor,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "#Fac: 9A4F2C10",
                    fontFamily = previewFont,
                    fontSize = metaSp,
                    color = Color(0xFF334155),
                    textAlign = TextAlign.Center
                )

                if (receiptHeader.isNotBlank()) {
                    Text(
                        text = receiptHeader.trim(),
                        fontFamily = previewFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = metaSp,
                        color = accentColor,
                        textAlign = TextAlign.Center
                    )
                }
                if (previewAsReprint) {
                    Text(
                        text = "** REIMPRESO #1 **",
                        fontFamily = previewFont,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = metaSp,
                        color = RiskAmber,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(
                    thickness = if (isExecutive) 1.5.dp else 1.dp,
                    color = if (isExecutive) MidnightNavy else Color(0xFFCBD5E1)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Nº 07", fontFamily = previewFont, fontWeight = FontWeight.ExtraBold, fontSize = soldItemSp, color = textColor)
                    Text("C$ 20.00", fontFamily = previewFont, fontWeight = FontWeight.ExtraBold, fontSize = soldItemSp, color = textColor)
                }
                Text(
                    text = "  ID Nº: NUM-XXXX-XXXX (solo físico)",
                    fontFamily = previewFont,
                    fontSize = footerSp,
                    color = accentColor,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = Color(0xFFCBD5E1))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "TOTAL",
                        fontFamily = previewFont,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = totalSp,
                        color = textColor
                    )
                    Text(
                        text = "C$ 20.00",
                        fontFamily = previewFont,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = totalSp,
                        color = textColor
                    )
                }

                if (!previewAsReprint && qrPrintEnabled && ImmutableQrPrintSpec.LOCKED_PRINT_QR_ENABLED) {
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = Color(0xFFF1F5F9),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, tint = MidnightNavy, modifier = Modifier.size(18.dp))
                            Text("QR FIJO 3×3 cm", fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = MidnightNavy)
                        }
                    }
                } else if (!previewAsReprint && !qrPrintEnabled) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "(QR desactivado por Administrador)",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 8.5.sp,
                        color = Color(0xFF64748B)
                    )
                }
                if (config.ticketIdNoticeText.isNotBlank()) {
                    Text(
                        text = config.ticketIdNoticeText.trim(),
                        fontFamily = previewFont,
                        fontSize = footerSp,
                        color = Color(0xFF475569),
                        textAlign = TextAlign.Center
                    )
                }
                if (config.printFooter && receiptFooter.isNotBlank()) {
                    Text(
                        text = receiptFooter,
                        fontFamily = previewFont,
                        fontSize = footerSp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )
                }
                val postFooterLines = config.feedLinesAfterPrint.coerceIn(0, 10)
                if (postFooterLines > 0) {
                    Surface(
                        color = Color(0xFFF8FAFC),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((postFooterLines * 10 + 18).coerceAtMost(96).dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "Espacio post-pie: $postFooterLines línea(s)",
                                fontSize = 9.sp,
                                color = Color(0xFF94A3B8)
                            )
                        }
                    }
                }
                Text(
                    text = "${config.paperRollSize.widthMm}mm • ${ReceiptPrintFont.fromKey(fontFamilyKey).shortLabelEs} ${fontSizeSp}sp • Nº ${config.soldItemFontSizeSp}sp • +${postFooterLines} lín. • ${if (config.autoCut) "Corte Auto" else "Corte Manual"}",
                    fontSize = 8.5.sp,
                    color = Color(0xFF94A3B8),
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun PreviewBoothLogoBadge(
    logoUri: String,
    sizeDp: Int,
    colorMode: BoothLogoColorMode = BoothLogoColorMode.ORIGINAL
) {
    val monoFilter = remember(colorMode) {
        if (colorMode == BoothLogoColorMode.MONOCHROME) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
        } else {
            null
        }
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = Modifier.size(sizeDp.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(3.dp)) {
            BoothLogoImage(
                logoData = logoUri,
                contentDescription = "Logo del puesto en vista previa",
                contentScale = ContentScale.Fit,
                colorFilter = monoFilter,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = Icons.Default.Storefront,
                    contentDescription = "Logo por defecto del puesto",
                    tint = if (colorMode == BoothLogoColorMode.MONOCHROME) Color(0xFF0F172A) else ImperialTeal,
                    modifier = Modifier.size((sizeDp * 0.55f).dp)
                )
            }
        }
    }
}

// --- UNPRINTED ORIGINAL INVOICES SECTION ("Facturas No Impresas") ---

fun LazyListScope.sellerUnprintedInvoicesItems(
    unprintedInvoices: List<UnprintedOriginalInvoice>,
    printerConfig: ThermalPrinterConfig,
    viewModel: MainViewModel,
    onOpenPrinterConfig: () -> Unit
) {
    item(key = "unprinted_header") {
        SectionHeader(
            title = stringResource(R.string.unprinted_screen_title),
            subtitle = stringResource(R.string.unprinted_screen_subtitle)
        )
    }

    item(key = "unprinted_summary_and_printer") {
        val context = LocalContext.current
        val totalPendingAmount = remember(unprintedInvoices) { unprintedInvoices.sumOf { it.totalAmount } }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatMetricCard(
                    title = "No Impresas",
                    value = "${unprintedInvoices.size}",
                    subtitle = "Originales pendientes",
                    icon = Icons.Default.PrintDisabled,
                    accentColor = if (unprintedInvoices.isEmpty()) RiskGreen else RiskAmber,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    title = "Total Ventas",
                    value = formatMoney(totalPendingAmount),
                    subtitle = "Ventas ya registradas",
                    icon = Icons.Default.ReceiptLong,
                    accentColor = ImperialTeal,
                    modifier = Modifier.weight(1f)
                )
            }

            // Active Printer Status & Quick Configure Shortcut
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (printerConfig.isConfigured) ImperialTeal.copy(alpha = 0.1f) else RiskRedContainer,
                border = BorderStroke(1.dp, if (printerConfig.isConfigured) ImperialTeal else RiskRed),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (printerConfig.isConfigured) "Impresora activa: ${printerConfig.displayName}" else "Sin impresora configurada",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = DeepInkText
                        )
                        Text(
                            text = if (printerConfig.isConfigured) {
                                "${printerConfig.connectionType.labelEs} • ${printerConfig.shortSpecSummary}"
                            } else {
                                "Configura una impresora Bluetooth, Red Wi-Fi/LAN o Android para imprimir los originales."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = DeepInkText.copy(alpha = 0.8f)
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenPrinterConfig,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("unprinted_open_printer_config_btn")
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Impresora")
                    }
                }
            }

            if (unprintedInvoices.size > 1) {
                Button(
                    onClick = {
                        viewModel.printAllPendingOriginalTickets(
                            printContext = context,
                            folioUuids = unprintedInvoices.map { it.folioUuid }
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MidnightNavy, contentColor = BurnishedGoldLight),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("unprinted_print_all_btn")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${stringResource(R.string.unprinted_print_all_action)} (${unprintedInvoices.size})",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (unprintedInvoices.isEmpty()) {
        item(key = "unprinted_empty_card") {
            ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircleOutline,
                        contentDescription = null,
                        tint = RiskGreen,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = stringResource(R.string.unprinted_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.unprinted_empty_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    } else {
        items(unprintedInvoices, key = { "unprinted_${it.folioUuid}" }) { invoice ->
            UnprintedInvoiceCard(
                invoice = invoice,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun UnprintedInvoiceCard(
    invoice: UnprintedOriginalInvoice,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val dateStr = remember(invoice.createdAt) {
        SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault()).format(Date(invoice.createdAt))
    }

    ElevatedCard(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth().testTag("unprinted_card_${invoice.shortFolio}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "#Fac ${invoice.shortFolio}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            fontFamily = JetBrainsMonoFontFamily
                        )
                        Surface(
                            color = RiskAmberContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "ORIGINAL PENDIENTE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${invoice.drawName} • $dateStr",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = if (invoice.isLoyaltyFreeTicket) "GRATIS" else formatMoney(invoice.totalAmount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = ImperialTeal
                )
            }

            Text(
                text = "Números (${invoice.numbersCount}): ${invoice.numbersSummary}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Puesto: ${invoice.boothName} • Pago: ${invoice.paymentMethod.labelEs} • QR: ${invoice.qrCodeHash}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = RiskRedContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = RiskRed, modifier = Modifier.size(15.dp))
                    Text(
                        text = "${invoice.lastPrintError}${if (invoice.printAttemptCount > 0) " (Intentos: ${invoice.printAttemptCount})" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = DeepInkText
                    )
                }
            }

            Button(
                onClick = {
                    viewModel.printOriginalUnprintedTicket(
                        printContext = context,
                        folioUuid = invoice.folioUuid
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal, contentColor = Color.White),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("print_original_btn_${invoice.shortFolio}")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.unprinted_print_original_action),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
