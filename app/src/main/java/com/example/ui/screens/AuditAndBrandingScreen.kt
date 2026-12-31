package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.repository.HrManagementEngine
import com.example.ui.components.ReceiptImageHelper
import com.example.ui.components.SectionHeader
import com.example.ui.components.DockableSubmenuLayout
import com.example.ui.components.SubmenuNavItem
import com.example.ui.components.SystemDateRangeCalendarRow
import com.example.ui.components.SystemTitledPanel
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun AuditAndBrandingScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val actor = uiState.currentUser ?: return
    val isExecutive = actor.roleEnum.isExecutive

    var subTab by remember { mutableIntStateOf(0) } // 0=Auditoría, 1=Marca/Recibos/Loyalty, 2=Mantenimiento
    var auditSearch by remember { mutableStateOf("") }
    var auditStartDateKey by remember { mutableStateOf("") }
    var auditEndDateKey by remember { mutableStateOf("") }
    val auditTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }

    var brandNameInput by remember(uiState.systemPrefs.customBrandName) { mutableStateOf(uiState.systemPrefs.customBrandName) }
    var customLogoUri by remember(uiState.systemPrefs.customLogoUri) { mutableStateOf(uiState.systemPrefs.customLogoUri) }
    var customBgUri by remember(uiState.systemPrefs.customBackgroundUri) { mutableStateOf(uiState.systemPrefs.customBackgroundUri) }

    // Receipt & Printer Customization State
    var receiptHeader by remember(uiState.systemPrefs.receiptHeaderText) { mutableStateOf(uiState.systemPrefs.receiptHeaderText) }
    var receiptFooter by remember(uiState.systemPrefs.receiptFooterText) { mutableStateOf(uiState.systemPrefs.receiptFooterText) }
    var receiptFontFamily by remember(uiState.systemPrefs.receiptFontFamily) { mutableStateOf(uiState.systemPrefs.receiptFontFamily) }
    var receiptFontSize by remember(uiState.systemPrefs.receiptFontSizeSp) { mutableIntStateOf(uiState.systemPrefs.receiptFontSizeSp) }
    var autoCutPrinter by remember(uiState.systemPrefs.autoCutPrinter) { mutableStateOf(uiState.systemPrefs.autoCutPrinter) }

    // Loyalty & Marketing Config State
    var loyaltyPtsTxt by remember(uiState.systemPrefs.loyaltyPointsPerTicket) { mutableStateOf(uiState.systemPrefs.loyaltyPointsPerTicket.toString()) }
    var loyaltyRedeemTxt by remember(uiState.systemPrefs.loyaltyRedeemThreshold) { mutableStateOf(uiState.systemPrefs.loyaltyRedeemThreshold.toString()) }

    val context = LocalContext.current
    var showFactoryResetDialog by remember { mutableStateOf(false) }
    var factoryResetConfirmText by remember { mutableStateOf("") }

    // Play-Policy Compliant Zero-Permission Android Photo Picker with Internal Persistence
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            customLogoUri = ReceiptImageHelper.persistPickedImageToInternalStorage(
                context = context,
                sourceUri = uri,
                folderName = "brand_assets"
            ).getOrDefault(uri.toString())
        }
    }
    val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            customBgUri = ReceiptImageHelper.persistPickedImageToInternalStorage(
                context = context,
                sourceUri = uri,
                folderName = "brand_assets"
            ).getOrDefault(uri.toString())
        }
    }

    val filteredLogs = remember(uiState.scopedAuditLogs, auditSearch, auditStartDateKey, auditEndDateKey, auditTimeZone) {
        val startMs = if (auditStartDateKey.isBlank()) null else HrManagementEngine.parseDateKeyToStartMillis(auditStartDateKey, auditTimeZone)
        val endMs = if (auditEndDateKey.isBlank()) null else HrManagementEngine.parseDateKeyToEndMillis(auditEndDateKey, auditTimeZone)
        uiState.scopedAuditLogs.filter { log ->
            val matchesDate = (startMs == null || log.createdAt >= startMs) && (endMs == null || log.createdAt <= endMs)
            val matchesQuery = auditSearch.isBlank() ||
                log.action.contains(auditSearch, ignoreCase = true) ||
                log.actorName.contains(auditSearch, ignoreCase = true) ||
                log.entityType.contains(auditSearch, ignoreCase = true)
            matchesDate && matchesQuery
        }
    }

    val auditSubmenuItems = remember(isExecutive) {
        if (!isExecutive) emptyList()
        else listOf(
            SubmenuNavItem("0", "Auditoría", Icons.Default.VerifiedUser, "audit_tab_logs"),
            SubmenuNavItem("1", "Marca/Rec.", Icons.Default.Palette, "audit_tab_branding"),
            SubmenuNavItem("2", "Mantenim.", Icons.Default.Build, "audit_tab_maintenance")
        )
    }

    DockableSubmenuLayout(
        screenKey = "audit",
        screenTitle = "Auditoría y Sistema",
        items = auditSubmenuItems,
        selectedKey = subTab.toString(),
        onSelect = { key -> subTab = key.toIntOrNull() ?: 0 }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (subTab == 0 || !isExecutive) {
            item {
                SectionHeader(
                    title = "Panel de Auditoría en Tiempo Real",
                    subtitle = "Bitácora inmutable con cifrado E2EE AES-256-GCM y firma SHA-256 (${filteredLogs.size} eventos)"
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SystemDateRangeCalendarRow(
                        startDateKey = auditStartDateKey,
                        endDateKey = auditEndDateKey,
                        onStartDateSelected = { auditStartDateKey = it },
                        onEndDateSelected = { auditEndDateKey = it },
                        timeZone = auditTimeZone,
                        clearable = true,
                        startTestTag = "audit_start_date_picker_btn",
                        endTestTag = "audit_end_date_picker_btn"
                    )
                    OutlinedTextField(
                        value = auditSearch,
                        onValueChange = { auditSearch = it },
                        placeholder = { Text("Filtrar por acción, usuario o entidad...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            items(filteredLogs, key = { it.id }) { log ->
                val plainDetails = remember(log.detailsEnc) { viewModel.decryptField(log.detailsEnc) }
                val ts = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(log.createdAt))
                val isClockTamperEvent = log.action == "CLOCK_TIME_ALTERED" ||
                    log.action == "TIMEZONE_ALTERED" ||
                    log.action == "CLOCK_DRIFT_DETECTED" ||
                    log.action == "POS_SALE_BLOCKED_UNVERIFIED_SERVER_TIME" ||
                    log.action == "TICKET_DELETE_BLOCKED_UNVERIFIED_SERVER_TIME"
                val isClockReviewedEvent = log.action == "CLOCK_TAMPER_ALERT_REVIEWED"
                val isDisconnectEvent = log.action == "SELLER_INTERNET_DISCONNECTED" ||
                    log.action == "POS_SALE_BLOCKED_NO_INTERNET" ||
                    log.action == "TICKET_DELETE_BLOCKED_NO_INTERNET"
                val isRestoredEvent = log.action == "SELLER_INTERNET_RESTORED"
                val badgeBg = when {
                    isClockTamperEvent -> RestrictedPurple.copy(alpha = 0.18f)
                    isDisconnectEvent -> RiskRedContainer
                    isClockReviewedEvent || isRestoredEvent -> RiskGreenContainer
                    else -> MidnightNavy.copy(alpha = 0.14f)
                }
                val badgeFg = when {
                    isClockTamperEvent -> RestrictedPurple
                    isDisconnectEvent -> RiskRed
                    isClockReviewedEvent || isRestoredEvent -> RiskGreen
                    else -> MaterialTheme.colorScheme.primary
                }
                OutlinedCard(
                    border = when {
                        isClockTamperEvent -> BorderStroke(1.2.dp, RestrictedPurple.copy(alpha = 0.65f))
                        isDisconnectEvent -> BorderStroke(1.dp, RiskRed.copy(alpha = 0.55f))
                        else -> CardDefaults.outlinedCardBorder()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    when {
                                        isClockTamperEvent -> {
                                            Icon(
                                                imageVector = Icons.Default.GppMaybe,
                                                contentDescription = null,
                                                tint = badgeFg,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        isClockReviewedEvent -> {
                                            Icon(
                                                imageVector = Icons.Default.VerifiedUser,
                                                contentDescription = null,
                                                tint = badgeFg,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                        isDisconnectEvent || isRestoredEvent -> {
                                            Icon(
                                                imageVector = if (isDisconnectEvent) Icons.Default.WifiOff else Icons.Default.Wifi,
                                                contentDescription = null,
                                                tint = badgeFg,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = log.action,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = badgeFg
                                    )
                                }
                            }
                            Text(ts, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(plainDetails, style = MaterialTheme.typography.bodySmall)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${log.actorName} (${log.actorRole})", style = MaterialTheme.typography.labelSmall, color = ImperialTeal)
                            Text("SHA256: ${log.integrityHash}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        } else if (subTab == 1) {
            // 1. Visual Branding & Login Screen Customization
            item {
                SectionHeader(
                    title = "Personalización Visual y Pantalla de Login",
                    subtitle = "Personalice marca, logo e imagen de fondo sin recompilar el APK"
                )
            }

            item {
                Box(
                    modifier = Modifier.fillMaxWidth().height(140.dp).clip(MaterialTheme.shapes.large)
                ) {
                    if (customBgUri.isNotBlank()) {
                        AsyncImage(
                            model = Uri.parse(customBgUri),
                            contentDescription = "Vista previa de fondo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_login_hero_1795555643822),
                            contentDescription = "Fondo predeterminado",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x44071626), Color(0xDF071626)))))
                    Row(
                        modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(shape = CircleShape, color = MidnightNavy, border = BorderStroke(2.dp, BurnishedGoldLight), modifier = Modifier.size(48.dp)) {
                            if (customLogoUri.isNotBlank()) {
                                AsyncImage(model = Uri.parse(customLogoUri), contentDescription = "Logo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            } else {
                                Image(painter = painterResource(id = R.drawable.img_app_icon_fg_1795555643954), contentDescription = "Logo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                        Column {
                            Text(brandNameInput.ifBlank { "Proyecto Rifa" }, style = MaterialTheme.typography.titleLarge, color = Color.White)
                            Text("Vista previa en vivo de pantalla de Login", style = MaterialTheme.typography.labelSmall, color = BurnishedGoldLight)
                        }
                    }
                }
            }

            item {
                SystemTitledPanel(
                    title = "Identidad Visual de Marca",
                    icon = Icons.Default.Palette,
                    headerColor = MaterialTheme.colorScheme.primary,
                    bodyPadding = PaddingValues(14.dp),
                    bodySpacing = 10.dp
                ) {
                    OutlinedTextField(
                        value = brandNameInput,
                        onValueChange = { brandNameInput = it },
                        label = { Text("Nombre de Marca Visible") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("branding_name_input")
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { logoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.weight(1f).testTag("pick_logo_btn")
                        ) { Text("Elegir Logo") }
                        OutlinedButton(
                            onClick = { bgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            modifier = Modifier.weight(1f).testTag("pick_bg_btn")
                        ) { Text("Elegir Fondo") }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                brandNameInput = "Proyecto Rifa"; customLogoUri = ""; customBgUri = ""
                                viewModel.updateBranding("Proyecto Rifa", "", "")
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Restaurar") }
                        Button(
                            onClick = { viewModel.updateBranding(brandNameInput, customLogoUri, customBgUri) },
                            modifier = Modifier.weight(1f).testTag("save_branding_btn")
                        ) { Text("Guardar Marca") }
                    }
                }
            }

            // 2. Receipt & Thermal Printer Customization (Header/Footer/Font/Size/Auto-Cut/Test Print)
            item {
                SectionHeader(
                    title = "Personalización de Recibos e Impresora Térmica",
                    subtitle = "Encabezado, pie legal, tipografía, tamaño, corte automático y prueba de impresión"
                )
            }

            item {
                SystemTitledPanel(
                    title = "Configuración de Boleto e Impresora",
                    icon = Icons.Default.Print,
                    headerColor = MaterialTheme.colorScheme.primary,
                    bodyPadding = PaddingValues(14.dp),
                    bodySpacing = 10.dp
                ) {
                    OutlinedTextField(value = receiptHeader, onValueChange = { receiptHeader = it }, label = { Text("Encabezado del Boleto") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = receiptFooter, onValueChange = { receiptFooter = it }, label = { Text("Pie de Página / Términos Legales") }, modifier = Modifier.fillMaxWidth())
                    Text("Tipografía y Tamaño (${receiptFontSize}sp):", style = MaterialTheme.typography.labelLarge)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(com.example.data.local.ReceiptPrintFont.entries) { fontOption ->
                            FilterChip(
                                selected = receiptFontFamily == fontOption.key,
                                onClick = { receiptFontFamily = fontOption.key },
                                label = {
                                    Text(
                                        text = fontOption.labelEs,
                                        fontFamily = resolveReceiptComposeFontFamily(fontOption.key)
                                    )
                                }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(10, 12, 14, 16, 18).forEach { sz ->
                            FilterChip(selected = receiptFontSize == sz, onClick = { receiptFontSize = sz }, label = { Text("${sz}sp") })
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Corte Automático de Boleto (Auto-Cut)", style = MaterialTheme.typography.bodySmall)
                        Switch(checked = autoCutPrinter, onCheckedChange = { autoCutPrinter = it })
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Impresora del dispositivo: ${uiState.systemPrefs.printerConfig.displayName}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${uiState.systemPrefs.printerConfig.connectionType.labelEs} • ${uiState.systemPrefs.printerConfig.shortSpecSummary}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.emitPrinterTestPrint(context) },
                            modifier = Modifier.weight(1f).testTag("printer_test_print_btn")
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Prueba Impr.")
                        }
                        Button(
                            onClick = {
                                viewModel.updateReceiptConfig(receiptHeader, receiptFooter, receiptFontSize, receiptFontFamily, autoCutPrinter)
                            },
                            modifier = Modifier.weight(1f).testTag("save_receipt_config_btn")
                        ) { Text("Guardar Recibo") }
                    }
                }
            }

            // 3. Marketing, Loyalty Points & Closing-Soon Push Campaigns
            item {
                SectionHeader(
                    title = "Marketing, Fidelización y Campañas Push",
                    subtitle = "Puntos canjeables por boletos gratis y avisos 'Sorteo por Cerrar'"
                )
            }

            item {
                SystemTitledPanel(
                    title = "Reglas de Puntos y Campañas",
                    icon = Icons.Default.Campaign,
                    headerColor = MaterialTheme.colorScheme.primary,
                    bodyPadding = PaddingValues(14.dp),
                    bodySpacing = 10.dp
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = loyaltyPtsTxt, onValueChange = { loyaltyPtsTxt = it.filter(Char::isDigit) }, label = { Text("Pts por Boleto") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = loyaltyRedeemTxt, onValueChange = { loyaltyRedeemTxt = it.filter(Char::isDigit) }, label = { Text("Pts Boleto Gratis") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Button(
                        onClick = {
                            viewModel.updateLoyaltyConfig(
                                loyaltyPtsTxt.toIntOrNull() ?: 10,
                                loyaltyRedeemTxt.toIntOrNull() ?: 50
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_loyalty_btn")
                    ) { Text("Guardar Reglas de Fidelidad") }

                    val openDraws = uiState.scopedDraws.filter { !it.isClosed }
                    if (openDraws.isNotEmpty()) {
                        Text("Enviar Notificación Push 'Sorteo por Cerrar':", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(openDraws) { d ->
                                FilledTonalButton(onClick = { viewModel.triggerClosingSoonCampaign(d.name) }) {
                                    Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(d.name)
                                }
                            }
                        }
                    }
                }
            }

            // 4. Security: Inactivity Session Timeout
            item {
                SystemTitledPanel(
                    title = "Seguridad • Tiempo Límite de Inactividad (${uiState.systemPrefs.inactivityTimeoutMinutes} min)",
                    icon = Icons.Default.LockClock,
                    headerColor = MaterialTheme.colorScheme.primary,
                    bodyPadding = PaddingValues(14.dp),
                    bodySpacing = 8.dp
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(5, 10, 15, 30, 60).forEach { min ->
                            FilterChip(
                                selected = uiState.systemPrefs.inactivityTimeoutMinutes == min,
                                onClick = { viewModel.setInactivityTimeoutMinutes(min) },
                                label = { Text("${min}m") }
                            )
                        }
                    }
                }
            }
        } else {
            // SUB-TAB 2: System Maintenance Module (>6m Archive, Cache Purge, DB Reindex, Integrity Check, Diagnostic Logs)
            item {
                SectionHeader(
                    title = "Módulo de Mantenimiento y Optimización",
                    subtitle = "Archivado histórico >6 meses, purga de caché, reindexación e integridad SHA-256"
                )
            }

            item {
                SystemTitledPanel(
                    title = "Herramientas de Mantenimiento del Sistema",
                    icon = Icons.Default.Build,
                    headerColor = MaterialTheme.colorScheme.primary,
                    bodyPadding = PaddingValues(14.dp),
                    bodySpacing = 10.dp
                ) {
                    Button(
                        onClick = { viewModel.runSystemMaintenance("ARCHIVE_6M") },
                        modifier = Modifier.fillMaxWidth().testTag("maint_archive_6m_btn")
                    ) {
                        Icon(Icons.Default.Archive, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Archivar y Migrar Datos > 6 Meses")
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = { viewModel.runSystemMaintenance("CACHE_PURGE") },
                            modifier = Modifier.weight(1f).testTag("maint_cache_purge_btn")
                        ) { Text("Purgar Caché") }
                        FilledTonalButton(
                            onClick = { viewModel.runSystemMaintenance("DB_REINDEX") },
                            modifier = Modifier.weight(1f).testTag("maint_db_reindex_btn")
                        ) { Text("Reindexar BD") }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { viewModel.runSystemMaintenance("INTEGRITY_CHECK") },
                            modifier = Modifier.weight(1f).testTag("maint_integrity_btn")
                        ) { Text("Verificar Integridad") }
                        OutlinedButton(
                            onClick = { viewModel.runSystemMaintenance("DIAGNOSTIC_LOG") },
                            modifier = Modifier.weight(1f).testTag("maint_diagnostic_btn")
                        ) { Text("Log Diagnóstico") }
                    }
                }
            }

            if (isExecutive) {
                item {
                    SystemTitledPanel(
                        title = "Restablecimiento de Fábrica",
                        icon = Icons.Default.DeleteForever,
                        headerColor = MaterialTheme.colorScheme.error,
                        bodyPadding = PaddingValues(14.dp),
                        bodySpacing = 10.dp
                    ) {
                        Text(
                            "Elimina todos los usuarios y registros del sistema (ventas, boletos, premios, facturas, descuentos, préstamos, nómina, auditoría, datos externos y preferencias) dejando únicamente el catálogo base sin usuarios.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = {
                                factoryResetConfirmText = ""
                                showFactoryResetDialog = true
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("maint_factory_reset_btn")
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Limpiar BD y Dejar de Fábrica", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (uiState.scopedMaintenanceLogs.isNotEmpty()) {
                item {
                    SectionHeader(title = "Historial de Mantenimiento y Diagnóstico", subtitle = "Firmas de integridad de cada operación")
                }
                items(uiState.scopedMaintenanceLogs, key = { it.id }) { m ->
                    val ts = SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(m.createdAt))
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(m.operation, style = MaterialTheme.typography.labelLarge, color = ImperialTeal)
                                Text(ts, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(m.summary, style = MaterialTheme.typography.bodySmall)
                            Text("Checksum: ${m.checksumHash} • Ejecutado por ${m.actorName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        }
    }

    if (showFactoryResetDialog) {
        val confirmNormalized = factoryResetConfirmText.trim().uppercase(Locale.ROOT)
        val isConfirmedWord = confirmNormalized == "FABRICA" || confirmNormalized == "BORRAR"
        AlertDialog(
            onDismissRequest = { showFactoryResetDialog = false },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Confirmar Restablecimiento de Fábrica") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Esta acción es irreversible. Se borrarán todos los usuarios, bases de datos, imágenes de marca y preferencias. El sistema volverá al asistente inicial de Dueño sin usuarios creados.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = factoryResetConfirmText,
                        onValueChange = { factoryResetConfirmText = it },
                        label = { Text("Escriba FABRICA o BORRAR") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("maint_factory_reset_confirm_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val word = factoryResetConfirmText
                        showFactoryResetDialog = false
                        factoryResetConfirmText = ""
                        viewModel.factoryResetAllData(word)
                    },
                    enabled = isConfirmedWord,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("maint_factory_reset_confirm_btn")
                ) {
                    Text("Restablecer Ahora")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showFactoryResetDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}
