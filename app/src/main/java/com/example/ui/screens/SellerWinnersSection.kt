package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.local.*
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.SellerTicketsSearchEngine
import com.example.data.repository.SellerWinnersSearchEngine
import com.example.data.repository.SellerWinnersTabMode
import com.example.data.repository.TicketNumberIdCodec
import com.example.data.repository.WinningTicketGroup
import com.example.ui.components.SectionHeader
import com.example.ui.components.SystemTitledPanel
import com.example.ui.components.formatMoney
import com.example.ui.components.formatTimestampEs
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.TimeZone

fun LazyListScope.sellerWinnersItems(
    uiState: MainUiState,
    viewModel: MainViewModel,
    myBooth: BoothEntity?,
    permittedDraws: List<DrawEntity>,
    serverNowMillis: Long
) {
    item {
        SellerWinnersContent(
            uiState = uiState,
            viewModel = viewModel,
            myBooth = myBooth,
            permittedDraws = permittedDraws,
            serverNowMillis = serverNowMillis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SellerWinnersContent(
    uiState: MainUiState,
    viewModel: MainViewModel,
    myBooth: BoothEntity?,
    permittedDraws: List<DrawEntity>,
    serverNowMillis: Long
) {
    val tenantTickets = remember(uiState.tickets, uiState.activeTenantId) {
        uiState.tickets.filter { it.tenantId == uiState.activeTenantId }
    }
    val tenantDailyRegistry = remember(uiState.dailyDrawRegistry, uiState.activeTenantId) {
        uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId }
    }
    val tenantFinishedRecords = remember(uiState.finishedDrawRecords, uiState.activeTenantId) {
        uiState.finishedDrawRecords.filter { it.tenantId == uiState.activeTenantId }
    }
    val tenantBooths = remember(uiState.booths, uiState.activeTenantId) {
        uiState.booths.filter { it.tenantId == uiState.activeTenantId }
    }

    val tenantDraws = remember(uiState.scopedDraws, permittedDraws, tenantTickets, myBooth?.id) {
        val boothTicketDrawIds = if (myBooth != null) {
            tenantTickets
                .filter { it.boothId == myBooth.id }
                .map { it.drawId }
                .toSet()
        } else {
            emptySet()
        }
        val combined = (permittedDraws + uiState.scopedDraws.filter { it.id in boothTicketDrawIds })
            .distinctBy { it.id }
        RestrictedNumberValidator.sortDrawsByCutoffAscending(combined)
    }

    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }

    val defaultDrawId = remember(tenantDraws, serverNowMillis / 60_000L, effectiveTimeZone.id) {
        // Prefer a draw that already has a winning number declared today, else nearest closing draw
        tenantDraws.lastOrNull { !it.winningNumber.isNullOrBlank() }?.id
            ?: RestrictedNumberValidator.selectNearestClosingActiveDraw(tenantDraws, serverNowMillis, effectiveTimeZone)?.id
            ?: tenantDraws.firstOrNull()?.id
            ?: ""
    }

    var selectedDateMillis by remember(myBooth?.id) {
        mutableLongStateOf(SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis))
    }
    var selectedDrawId by remember(myBooth?.id, tenantDraws.size) {
        mutableStateOf(defaultDrawId)
    }
    LaunchedEffect(tenantDraws) {
        if (selectedDrawId.isBlank() && tenantDraws.isNotEmpty()) {
            selectedDrawId = defaultDrawId
        }
    }

    var appliedDateMillis by remember(myBooth?.id) {
        mutableLongStateOf(SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis))
    }
    var appliedDrawId by remember(myBooth?.id, tenantDraws.size) {
        mutableStateOf(defaultDrawId)
    }
    LaunchedEffect(defaultDrawId) {
        if (appliedDrawId.isBlank() && defaultDrawId.isNotBlank()) {
            appliedDrawId = defaultDrawId
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var drawMenuExpanded by remember { mutableStateOf(false) }
    var activeTabMode by remember { mutableStateOf(SellerWinnersTabMode.PENDING) }
    var inspectedTicketFolio by remember { mutableStateOf<String?>(null) }
    var inspectedVerifiedViaQr by remember { mutableStateOf(false) }
    var inspectedQrRawPayload by remember { mutableStateOf("") }
    var inspectedPrevalidatedNumberId by remember { mutableStateOf("") }
    var showQrWinnerScanner by remember { mutableStateOf(false) }
    var qrWinnerLookupError by remember { mutableStateOf<String?>(null) }
    var directPhysicalCodeInput by remember { mutableStateOf("") }
    var directVerifyError by remember { mutableStateOf<String?>(null) }
    var showAllBoothPendingDialog by remember { mutableStateOf(false) }
    var showDeclareLocalWinnerDialog by remember { mutableStateOf(false) }

    val allBoothPendingWinners = remember(
        myBooth,
        uiState.scopedDraws,
        tenantTickets,
        uiState.users,
        tenantDailyRegistry,
        tenantFinishedRecords,
        serverNowMillis / 5_000L,
        effectiveTimeZone.id
    ) {
        SellerWinnersSearchEngine.findAllPendingWinningTicketsForBooth(
            booth = myBooth,
            draws = uiState.scopedDraws,
            allTenantTickets = tenantTickets,
            allUsers = uiState.users,
            dailyRegistry = tenantDailyRegistry,
            finishedRecords = tenantFinishedRecords,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
    }
    val allBoothPendingTotalPrize = remember(allBoothPendingWinners) {
        allBoothPendingWinners.sumOf { it.prizeAmount }
    }

    val searchResult = remember(
        myBooth,
        appliedDateMillis,
        appliedDrawId,
        uiState.scopedDraws,
        tenantTickets,
        uiState.users,
        tenantDailyRegistry,
        tenantFinishedRecords,
        serverNowMillis / 5_000L,
        effectiveTimeZone.id
    ) {
        SellerWinnersSearchEngine.searchBoothWinnersByDateAndDraw(
            booth = myBooth,
            selectedDateMillis = appliedDateMillis,
            drawId = appliedDrawId,
            draws = uiState.scopedDraws,
            allTenantTickets = tenantTickets,
            allUsers = uiState.users,
            dailyRegistry = tenantDailyRegistry,
            finishedRecords = tenantFinishedRecords,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
    }

    // Live-resolve inspected winning ticket from either current search results or direct tenant QR lookup
    val inspectedTicket = remember(
        inspectedTicketFolio,
        searchResult,
        tenantTickets,
        uiState.scopedDraws,
        tenantBooths,
        uiState.users,
        tenantDailyRegistry,
        tenantFinishedRecords,
        myBooth?.id,
        effectiveTimeZone.id
    ) {
        val folio = inspectedTicketFolio ?: return@remember null
        (searchResult.pendingTickets + searchResult.paidTickets)
            .firstOrNull { it.folioUuid == folio }
            ?: SellerWinnersSearchEngine.findWinningTicketByQrOrFolio(
                rawInput = folio,
                currentBooth = myBooth,
                draws = uiState.scopedDraws,
                booths = tenantBooths,
                allTenantTickets = tenantTickets,
                allUsers = uiState.users,
                dailyRegistry = tenantDailyRegistry,
                finishedRecords = tenantFinishedRecords,
                serverNowMillis = serverNowMillis,
                timeZone = effectiveTimeZone
            ).getOrNull()
    }

    val selectedDrawObj = tenantDraws.firstOrNull { it.id == selectedDrawId }
    val selectedDateDisplay = remember(selectedDateMillis, effectiveTimeZone.id) {
        SellerTicketsSearchEngine.displayDateOf(selectedDateMillis, effectiveTimeZone)
    }
    val todayStart = remember(serverNowMillis / 60_000L) {
        SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis)
    }
    val yesterdayStart = remember(todayStart) { todayStart - 86_400_000L }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("seller_winners_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionHeader(
            title = stringResource(R.string.winners_screen_title),
            subtitle = "Consulta de premios del puesto por Fecha y Sorteo • Escaneo QR y pago"
        )

        if (myBooth == null) {
            OutlinedCard(
                border = BorderStroke(1.dp, RiskAmber),
                colors = CardDefaults.outlinedCardColors(containerColor = RiskAmberContainer.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.StoreMallDirectory, contentDescription = null, tint = RiskAmber)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Sin puesto asignado",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Debes tener un puesto asignado para consultar y pagar boletos ganadores.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            return
        }

        // --- 0. OPCIÓN RÁPIDA: VER LISTADO EMERGENTE DE TODOS LOS BOLETOS PENDIENTES POR PAGAR DEL PUESTO ---
        AllBoothPendingWinnersTriggerCard(
            pendingCount = allBoothPendingWinners.size,
            totalPendingPrize = allBoothPendingTotalPrize,
            onClick = { showAllBoothPendingDialog = true }
        )

        // --- 0.5 OPCIÓN: REGISTRAR NÚMERO GANADOR DE SORTEOS LOCALES VENDIDOS DEL PUESTO ---
        RegisterLocalBoothWinnerTriggerCard(
            boothName = myBooth.name,
            onClick = { showDeclareLocalWinnerDialog = true }
        )

        // --- 1. PANEL DE BÚSQUEDA (Estilo Tickets + Escaneo QR Ganador) ---
        SystemTitledPanel(
            title = "Búsqueda y Verificación de Boletos Ganadores",
            icon = Icons.Default.EmojiEvents,
            headerColor = MaterialTheme.colorScheme.primary,
            bodyPadding = PaddingValues(14.dp),
            bodySpacing = 10.dp,
            modifier = Modifier.testTag("winners_search_panel")
        ) {
                // Date Picker Field + Quick Date Chips
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Fecha del sorteo",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = SellerTicketsSearchEngine.dayKeyOf(selectedDateMillis, effectiveTimeZone) ==
                                    SellerTicketsSearchEngine.dayKeyOf(todayStart, effectiveTimeZone),
                                onClick = {
                                    selectedDateMillis = todayStart
                                    appliedDateMillis = todayStart
                                },
                                label = { Text("Hoy", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("winners_date_today_chip")
                            )
                            FilterChip(
                                selected = SellerTicketsSearchEngine.dayKeyOf(selectedDateMillis, effectiveTimeZone) ==
                                    SellerTicketsSearchEngine.dayKeyOf(yesterdayStart, effectiveTimeZone),
                                onClick = {
                                    selectedDateMillis = yesterdayStart
                                    appliedDateMillis = yesterdayStart
                                },
                                label = { Text("Ayer", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("winners_date_yesterday_chip")
                            )
                        }
                    }

                    OutlinedCard(
                        onClick = { showDatePicker = true },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("winners_date_picker_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = "Seleccionar fecha",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = selectedDateDisplay,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                            Text(
                                text = "Cambiar fecha",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Draw Selector Dropdown
                ExposedDropdownMenuBox(
                    expanded = drawMenuExpanded,
                    onExpandedChange = { drawMenuExpanded = it },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedTextField(
                        value = selectedDrawObj?.let { "${it.name} • Cierre ${it.cutoffTime}" } ?: "Seleccionar sorteo",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Sorteo") },
                        leadingIcon = {
                            if (selectedDrawObj != null) {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(selectedDrawObj.colorHex))
                                )
                            } else {
                                Icon(Icons.Default.EmojiEvents, contentDescription = null)
                            }
                        },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = drawMenuExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                            .testTag("winners_draw_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = drawMenuExpanded,
                        onDismissRequest = { drawMenuExpanded = false }
                    ) {
                        tenantDraws.forEach { draw ->
                            val dateKeyPreview = SellerTicketsSearchEngine.dayKeyOf(selectedDateMillis, effectiveTimeZone)
                            val todayKey = SellerTicketsSearchEngine.dayKeyOf(serverNowMillis, effectiveTimeZone)
                            val drawWinner = SellerWinnersSearchEngine.resolveWinningNumberForDrawOnDate(
                                draw = draw,
                                targetDateKey = dateKeyPreview,
                                dailyRegistry = tenantDailyRegistry,
                                finishedRecords = tenantFinishedRecords,
                                todayKey = todayKey
                            )
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color(draw.colorHex))
                                        )
                                        Text(
                                            text = "${draw.name} • ${draw.cutoffTime}" +
                                                (drawWinner?.let { " • Gan. #$it" } ?: ""),
                                            fontWeight = if (draw.id == selectedDrawId) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                },
                                onClick = {
                                    selectedDrawId = draw.id
                                    appliedDrawId = draw.id
                                    drawMenuExpanded = false
                                },
                                modifier = Modifier.testTag("winners_draw_opt_${draw.id}")
                            )
                        }
                    }
                }

                // Action Buttons Row: Buscar + Escanear QR
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            appliedDateMillis = selectedDateMillis
                            appliedDrawId = selectedDrawId
                        },
                        enabled = selectedDrawId.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("winners_search_btn")
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.tickets_search_button),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Button(
                        onClick = {
                            qrWinnerLookupError = null
                            showQrWinnerScanner = true
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MidnightNavy,
                            contentColor = BurnishedGoldLight
                        ),
                        border = BorderStroke(1.5.dp, BurnishedGold),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(50.dp)
                            .testTag("winners_scan_qr_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = stringResource(R.string.winners_scan_qr_button),
                            tint = BurnishedGoldLight,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Escanear QR",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // Direct Verification Strip: Enter Winning Number Unique Code from Printed Physical Ticket (or read physical QR)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Verificar boleto ganador con factura física (Código único del número ganador)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = directPhysicalCodeInput,
                            onValueChange = {
                                directPhysicalCodeInput = it
                                directVerifyError = null
                            },
                            label = {
                                Text(
                                    text = "Código único del nº ganador",
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            placeholder = { Text("Ej: NUM-A4F8-2C19") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.ConfirmationNumber,
                                    contentDescription = null,
                                    tint = if (directVerifyError != null) RiskRed else MidnightNavy
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = BurnishedGoldContainer.copy(alpha = 0.78f),
                                unfocusedContainerColor = BurnishedGoldContainer.copy(alpha = 0.52f),
                                errorContainerColor = RiskRedContainer.copy(alpha = 0.55f),
                                focusedBorderColor = BurnishedGold,
                                unfocusedBorderColor = BurnishedGold,
                                focusedLabelColor = DeepInkText,
                                unfocusedLabelColor = DeepInkText,
                                focusedTextColor = DeepInkText,
                                unfocusedTextColor = DeepInkText,
                                cursorColor = MidnightNavy
                            ),
                            isError = directVerifyError != null,
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("winners_direct_number_id_input")
                        )
                        Button(
                            onClick = {
                                val verification = SellerWinnersSearchEngine.verifyPhysicalWinnerCode(
                                    rawCode = directPhysicalCodeInput,
                                    currentBooth = myBooth,
                                    draws = uiState.scopedDraws,
                                    booths = tenantBooths,
                                    allTenantTickets = tenantTickets,
                                    allUsers = uiState.users,
                                    dailyRegistry = tenantDailyRegistry,
                                    finishedRecords = tenantFinishedRecords,
                                    serverNowMillis = serverNowMillis,
                                    timeZone = effectiveTimeZone
                                )
                                verification.onSuccess { res ->
                                    val matchedWinner = res.ticket
                                    directVerifyError = null
                                    directPhysicalCodeInput = ""
                                    if (matchedWinner.belongsToCurrentBooth) {
                                        val ticketDayStart = SellerFinishedDrawsEngine.startOfDayMillis(matchedWinner.createdAt)
                                        selectedDateMillis = ticketDayStart
                                        appliedDateMillis = ticketDayStart
                                        selectedDrawId = matchedWinner.drawId
                                        appliedDrawId = matchedWinner.drawId
                                        activeTabMode = if (matchedWinner.isPrizePaid) {
                                            SellerWinnersTabMode.PAID
                                        } else {
                                            SellerWinnersTabMode.PENDING
                                        }
                                    }
                                    inspectedVerifiedViaQr = res.verifiedViaQr
                                    inspectedQrRawPayload = res.rawQrPayload
                                    inspectedPrevalidatedNumberId = res.manualWinningNumberId
                                    inspectedTicketFolio = matchedWinner.folioUuid
                                }.onFailure { err ->
                                    directVerifyError = err.message ?: "No se encontró coincidencia con un boleto ganador."
                                }
                            },
                            enabled = directPhysicalCodeInput.trim().length >= 4,
                            colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                            modifier = Modifier
                                .heightIn(min = 52.dp)
                                .testTag("winners_direct_verify_btn")
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = "Verificar código", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Verificar", fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!directVerifyError.isNullOrBlank()) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, RiskRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("winners_direct_verify_error")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RiskRed, modifier = Modifier.size(18.dp))
                                Text(
                                    text = directVerifyError.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                }
        }

        // --- 2. PANEL SUPERIOR DE RESUMEN (Pendientes por Pagar vs Pagados y Totales de Premio) ---
        val activeDraw = searchResult.draw
        if (activeDraw != null) {
            ElevatedCard(
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                ),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("winners_summary_panel")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Draw Info + Official Winning Number Badge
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
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(activeDraw.colorHex)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.EmojiEvents,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = activeDraw.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Fecha: ${searchResult.dateDisplay} • Cierre ${activeDraw.cutoffTime} • ${activeDraw.payoutMultiplier.toInt()}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            color = if (searchResult.winningNumber != null) BurnishedGoldContainer else RiskAmberContainer,
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(
                                1.dp,
                                if (searchResult.winningNumber != null) BurnishedGold else RiskAmber.copy(alpha = 0.5f)
                            )
                        ) {
                            Text(
                                text = searchResult.winningNumber?.let { "GANADOR #$it" } ?: "SIN GANADOR",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp
                                ),
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText,
                                modifier = Modifier
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                                    .testTag("winners_official_number_badge")
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // Contributors Row (when winning tickets exist)
                    if (searchResult.contributors.isNotEmpty()) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.testTag("winners_summary_contributors")
                        ) {
                            Text(
                                text = "Vendedor / Rotador con boletos ganadores en ${searchResult.boothName} (${searchResult.boothCode}):",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(searchResult.contributors, key = { it.userId }) { contributor ->
                                    val isRotator = contributor.role == UserRole.ROTATOR
                                    Surface(
                                        color = if (isRotator) BurnishedGoldContainer else MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isRotator) BurnishedGold else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isRotator) Icons.Default.SwapHoriz else Icons.Default.Person,
                                                contentDescription = null,
                                                tint = if (isRotator) DeepInkText else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = contributor.fullName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isRotator) DeepInkText else MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "${contributor.roleLabel} • ${contributor.pendingCount} pend. / ${contributor.paidCount} pag.",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = if (isRotator) DeepInkText.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // KPI Cards Row: Pendientes por Pagar (Cantidad + Total Premio) vs Pagados (Cantidad + Total Premio)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("winners_summary_counts"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val pendingLabel = if (searchResult.pendingCount == 1) "1 boleto" else "${searchResult.pendingCount} boletos"
                        val paidLabel = if (searchResult.paidCount == 1) "1 boleto" else "${searchResult.paidCount} boletos"
                        Surface(
                            onClick = { activeTabMode = SellerWinnersTabMode.PENDING },
                            color = RiskAmberContainer.copy(alpha = 0.68f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                width = if (activeTabMode == SellerWinnersTabMode.PENDING) 1.6.dp else 1.dp,
                                color = RiskAmber.copy(alpha = if (activeTabMode == SellerWinnersTabMode.PENDING) 0.9f else 0.55f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("winners_kpi_pending_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Pendientes por Pagar",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DeepInkText
                                )
                                Text(
                                    text = pendingLabel,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = RiskAmber
                                )
                                Text(
                                    text = "Premio: ${formatMoney(searchResult.pendingPrizeTotal)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = DeepInkText
                                )
                            }
                        }
                        Surface(
                            onClick = { activeTabMode = SellerWinnersTabMode.PAID },
                            color = RiskGreenContainer.copy(alpha = 0.68f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                width = if (activeTabMode == SellerWinnersTabMode.PAID) 1.6.dp else 1.dp,
                                color = RiskGreen.copy(alpha = if (activeTabMode == SellerWinnersTabMode.PAID) 0.9f else 0.50f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("winners_kpi_paid_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Boletos Pagados",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DeepInkText
                                )
                                Text(
                                    text = paidLabel,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = RiskGreen
                                )
                                Text(
                                    text = "Premio: ${formatMoney(searchResult.paidPrizeTotal)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- 3. SELECTOR: PENDIENTES POR PAGAR vs PAGADOS ---
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val pendingSelected = activeTabMode == SellerWinnersTabMode.PENDING
            Surface(
                onClick = { activeTabMode = SellerWinnersTabMode.PENDING },
                shape = RoundedCornerShape(10.dp),
                color = if (pendingSelected) RiskAmber else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (pendingSelected) RiskAmber else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("winners_tab_pending")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.PendingActions,
                        contentDescription = null,
                        tint = if (pendingSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${stringResource(R.string.winners_pending_tab)} (${searchResult.pendingCount})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (pendingSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val paidSelected = activeTabMode == SellerWinnersTabMode.PAID
            Surface(
                onClick = { activeTabMode = SellerWinnersTabMode.PAID },
                shape = RoundedCornerShape(10.dp),
                color = if (paidSelected) RiskGreen else MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, if (paidSelected) RiskGreen else MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("winners_tab_paid")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = null,
                        tint = if (paidSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${stringResource(R.string.winners_paid_tab)} (${searchResult.paidCount})",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (paidSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // --- 4. LISTA DE BOLETOS GANADORES (Estilo tabla Tickets) ---
        val displayedList = if (activeTabMode == SellerWinnersTabMode.PENDING) {
            searchResult.pendingTickets
        } else {
            searchResult.paidTickets
        }

        if (displayedList.isEmpty()) {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("winners_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (searchResult.winningNumber == null) {
                            Icons.Default.HourglassEmpty
                        } else if (activeTabMode == SellerWinnersTabMode.PENDING) {
                            Icons.Default.EmojiEvents
                        } else {
                            Icons.Default.Verified
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = when {
                            searchResult.winningNumber == null ->
                                "Aún no hay número ganador oficial para este sorteo y fecha"
                            activeTabMode == SellerWinnersTabMode.PENDING ->
                                "No hay boletos ganadores pendientes por pagar"
                            else ->
                                "No hay boletos ganadores pagados en esta búsqueda"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Puesto ${myBooth.name} (${myBooth.displayBoothCode}) • Fecha ${searchResult.dateDisplay}" +
                            (searchResult.draw?.let { " • ${it.name}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MidnightNavy, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ID / Hora Venta",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1.3f)
                )
                Text(
                    text = "Nº / Apuesta",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(0.85f)
                )
                Text(
                    text = "Premio / Estado",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1.05f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                displayedList.forEach { winner ->
                    SellerWinnerListRowCard(
                        ticket = winner,
                        timeZone = effectiveTimeZone,
                        onClick = {
                            inspectedVerifiedViaQr = false
                            inspectedQrRawPayload = ""
                            inspectedPrevalidatedNumberId = ""
                            inspectedTicketFolio = winner.folioUuid
                        }
                    )
                }
            }
        }
    }

    // --- Material 3 Date Picker Dialog ---
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(selectedDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utc ->
                            val localStart = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utc)
                            selectedDateMillis = localStart
                            appliedDateMillis = localStart
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("winners_date_picker_confirm")
                ) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // --- QR Scanner Dialog for Winning Tickets (QR scan validates embedded number ID; manual input requires winning number unique ID) ---
    if (showQrWinnerScanner) {
        QrTicketScannerDialog(
            lookupError = qrWinnerLookupError,
            onClearError = { qrWinnerLookupError = null },
            title = stringResource(R.string.winners_scan_qr_title),
            subtitle = "Escanea el QR del boleto para validar y pagar, o ingresa el ID único del número ganador",
            manualInputLabel = stringResource(R.string.winners_number_id_input_label),
            manualDividerLabel = "o ingrese manualmente el ID único del número ganador",
            onQrScanned = { rawQr ->
                val lookup = SellerWinnersSearchEngine.findWinningTicketByQrPayload(
                    rawQrPayload = rawQr,
                    currentBooth = myBooth,
                    draws = uiState.scopedDraws,
                    booths = tenantBooths,
                    allTenantTickets = tenantTickets,
                    allUsers = uiState.users,
                    dailyRegistry = tenantDailyRegistry,
                    finishedRecords = tenantFinishedRecords,
                    serverNowMillis = serverNowMillis,
                    timeZone = effectiveTimeZone
                )
                lookup.onSuccess { qrResult ->
                    val matchedWinner = qrResult.ticket
                    qrWinnerLookupError = null
                    showQrWinnerScanner = false
                    if (matchedWinner.belongsToCurrentBooth) {
                        val ticketDayStart = SellerFinishedDrawsEngine.startOfDayMillis(matchedWinner.createdAt)
                        selectedDateMillis = ticketDayStart
                        appliedDateMillis = ticketDayStart
                        selectedDrawId = matchedWinner.drawId
                        appliedDrawId = matchedWinner.drawId
                        activeTabMode = if (matchedWinner.isPrizePaid) {
                            SellerWinnersTabMode.PAID
                        } else {
                            SellerWinnersTabMode.PENDING
                        }
                    }
                    inspectedVerifiedViaQr = true
                    inspectedQrRawPayload = rawQr
                    inspectedPrevalidatedNumberId = ""
                    inspectedTicketFolio = matchedWinner.folioUuid
                }.onFailure { err ->
                    qrWinnerLookupError = err.message ?: "No se pudo validar el código QR escaneado."
                }
            },
            onCodeSubmitted = { enteredCode ->
                val lookup = SellerWinnersSearchEngine.verifyPhysicalWinnerCode(
                    rawCode = enteredCode,
                    currentBooth = myBooth,
                    draws = uiState.scopedDraws,
                    booths = tenantBooths,
                    allTenantTickets = tenantTickets,
                    allUsers = uiState.users,
                    dailyRegistry = tenantDailyRegistry,
                    finishedRecords = tenantFinishedRecords,
                    serverNowMillis = serverNowMillis,
                    timeZone = effectiveTimeZone
                )
                lookup.onSuccess { res ->
                    val matchedWinner = res.ticket
                    qrWinnerLookupError = null
                    showQrWinnerScanner = false
                    if (matchedWinner.belongsToCurrentBooth) {
                        val ticketDayStart = SellerFinishedDrawsEngine.startOfDayMillis(matchedWinner.createdAt)
                        selectedDateMillis = ticketDayStart
                        appliedDateMillis = ticketDayStart
                        selectedDrawId = matchedWinner.drawId
                        appliedDrawId = matchedWinner.drawId
                        activeTabMode = if (matchedWinner.isPrizePaid) {
                            SellerWinnersTabMode.PAID
                        } else {
                            SellerWinnersTabMode.PENDING
                        }
                    }
                    inspectedVerifiedViaQr = res.verifiedViaQr
                    inspectedQrRawPayload = res.rawQrPayload
                    inspectedPrevalidatedNumberId = res.manualWinningNumberId
                    inspectedTicketFolio = matchedWinner.folioUuid
                }.onFailure { err ->
                    qrWinnerLookupError = err.message ?: "No se pudo validar el código único del número ganador."
                }
            },
            onDismiss = {
                showQrWinnerScanner = false
                qrWinnerLookupError = null
            }
        )
    }

    // --- Winning Ticket Inspection & Mark-as-Paid Dialog ---
    if (inspectedTicket != null) {
        val isOnlineAllowed = !uiState.isBlockedByNoInternet
        SellerWinnerDetailPayoutDialog(
            ticket = inspectedTicket,
            isInternetConnected = isOnlineAllowed,
            verifiedViaQr = inspectedVerifiedViaQr,
            initialWinningNumberIdInput = inspectedPrevalidatedNumberId,
            customerDisplayName = remember(inspectedTicket.customerNameEnc) {
                viewModel.decryptField(inspectedTicket.customerNameEnc)
                    .takeIf { it.isNotBlank() && it != "[Cifrado E2EE]" }
                    ?: "Venta Anónima"
            },
            onRequestQrScan = {
                inspectedTicketFolio = null
                inspectedVerifiedViaQr = false
                inspectedQrRawPayload = ""
                inspectedPrevalidatedNumberId = ""
                qrWinnerLookupError = null
                showQrWinnerScanner = true
            },
            onConfirmMarkPaid = { payoutNote, winningNumberIdInput ->
                if (isOnlineAllowed) {
                    viewModel.markWinningTicketAsPaid(
                        qrOrFolio = inspectedTicket.folioUuid,
                        payoutNote = payoutNote,
                        winningNumberUniqueIdInput = winningNumberIdInput,
                        verifiedViaQrScan = inspectedVerifiedViaQr,
                        qrRawPayload = inspectedQrRawPayload,
                        onSuccess = {
                            activeTabMode = SellerWinnersTabMode.PAID
                        }
                    )
                } else {
                    viewModel.refreshConnectivityNow()
                }
            },
            onUpdatePayoutNote = { updatedNote ->
                if (isOnlineAllowed) {
                    viewModel.updateWinningTicketPayoutNote(
                        folioUuid = inspectedTicket.folioUuid,
                        payoutNote = updatedNote
                    )
                } else {
                    viewModel.refreshConnectivityNow()
                }
            },
            onDismiss = {
                inspectedTicketFolio = null
                inspectedVerifiedViaQr = false
                inspectedQrRawPayload = ""
                inspectedPrevalidatedNumberId = ""
            }
        )
    }

    // --- Popup Dialog: All Pending-Payout Winning Tickets of the Booth (All Dates & Draws) ---
    val activeDialogBooth = myBooth
    if (showAllBoothPendingDialog && activeDialogBooth != null) {
        AllBoothPendingWinningTicketsDialog(
            booth = activeDialogBooth,
            pendingTickets = allBoothPendingWinners,
            totalPendingPrize = allBoothPendingTotalPrize,
            onSelectTicket = { chosenTicket ->
                showAllBoothPendingDialog = false
                val ticketDayStart = SellerFinishedDrawsEngine.startOfDayMillis(chosenTicket.createdAt)
                selectedDateMillis = ticketDayStart
                appliedDateMillis = ticketDayStart
                selectedDrawId = chosenTicket.drawId
                appliedDrawId = chosenTicket.drawId
                activeTabMode = SellerWinnersTabMode.PENDING
                inspectedVerifiedViaQr = false
                inspectedQrRawPayload = ""
                inspectedPrevalidatedNumberId = ""
                inspectedTicketFolio = chosenTicket.folioUuid
            },
            onDismiss = { showAllBoothPendingDialog = false }
        )
    }

    // --- Popup Dialog: Register Winning Number for Local Sold Draws of this Booth ---
    if (showDeclareLocalWinnerDialog && activeDialogBooth != null) {
        DeclareLocalBoothWinnerDialog(
            booth = activeDialogBooth,
            scopedDraws = uiState.scopedDraws,
            tenantTickets = tenantTickets,
            dailyRegistry = tenantDailyRegistry,
            finishedRecords = tenantFinishedRecords,
            initialDateMillis = selectedDateMillis,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone,
            onConfirm = { chosenDraw, chosenDateMillis, winningNum ->
                viewModel.declareBoothLocalWinningNumberForDate(
                    booth = activeDialogBooth,
                    draw = chosenDraw,
                    winningNumber = winningNum,
                    targetDateMillis = chosenDateMillis,
                    onSuccess = {
                        showDeclareLocalWinnerDialog = false
                        val dayStart = SellerFinishedDrawsEngine.startOfDayMillis(chosenDateMillis)
                        selectedDateMillis = dayStart
                        appliedDateMillis = dayStart
                        selectedDrawId = chosenDraw.id
                        appliedDrawId = chosenDraw.id
                        activeTabMode = SellerWinnersTabMode.PENDING
                    }
                )
            },
            onDismiss = { showDeclareLocalWinnerDialog = false }
        )
    }
}

@Composable
private fun SellerWinnerListRowCard(
    ticket: WinningTicketGroup,
    timeZone: TimeZone,
    onClick: () -> Unit
) {
    val saleTimeStr = remember(ticket.createdAt, timeZone.id) {
        SellerTicketsSearchEngine.displayTimeOf(ticket.createdAt, timeZone)
    }
    val isRotator = ticket.sellerRole == UserRole.ROTATOR

    OutlinedCard(
        border = BorderStroke(
            width = 1.dp,
            color = if (ticket.isPrizePaid) RiskGreen.copy(alpha = 0.50f) else RiskAmber.copy(alpha = 0.65f)
        ),
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (ticket.isPrizePaid) {
                RiskGreenContainer.copy(alpha = 0.14f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clickable(onClick = onClick)
            .testTag("winner_row_${ticket.shortTicketId}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Column 1: ID + Sale Time + Seller/Rotator
                Column(
                    modifier = Modifier.weight(1.3f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = ticket.shortTicketId,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(4.dp)
                        ) {
                            Text(
                                text = saleTimeStr,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isRotator) Icons.Default.SwapHoriz else Icons.Default.Person,
                            contentDescription = null,
                            tint = if (isRotator) BurnishedGold else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "${ticket.sellerName} (${ticket.sellerRoleLabel})",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Column 2: Winning Number + Bet Amount
                Column(
                    modifier = Modifier.weight(0.85f),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        color = BurnishedGoldContainer,
                        shape = RoundedCornerShape(5.dp),
                        border = BorderStroke(1.dp, BurnishedGold)
                    ) {
                        Text(
                            text = "Nº ${ticket.winningNumber}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = DeepInkText,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                    Text(
                        text = formatMoney(ticket.winningBetAmount),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Column 3: Total Prize + Paid/Pending Badge
                Column(
                    modifier = Modifier.weight(1.05f),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = formatMoney(ticket.prizeAmount),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = if (ticket.isPrizePaid) RiskGreen else RiskAmber
                    )
                    Surface(
                        color = if (ticket.isPrizePaid) RiskGreenContainer else RiskAmberContainer,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = if (ticket.isPrizePaid) "PAGADO" else "PENDIENTE",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = if (ticket.isPrizePaid) RiskGreen else RiskAmber,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (ticket.isPrizeReclaimedByAdmin) {
                val listCustodyEnum = ReclaimedPrizeCustodyStatus.entries.firstOrNull {
                    it.name == ticket.prizeReclaimedStatus
                }
                val listStatusLabel = listCustodyEnum?.labelEs ?: "Retenido por el Administrador"
                Surface(
                    color = RiskRedContainer.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, RiskRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("winner_reclaimed_badge_${ticket.shortTicketId}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = listStatusLabel,
                            tint = RiskRed,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = buildString {
                                append(listStatusLabel)
                                if (ticket.prizeReclaimedByAdminName.isNotBlank()) {
                                    append(" (${ticket.prizeReclaimedByAdminName})")
                                }
                                append(" • Vendedor no cuenta con este dinero")
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed,
                            maxLines = 2
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (ticket.isPrizePaid) {
                    val paidInfo = buildString {
                        append("Pagado por ")
                        append(ticket.prizePaidByName.ifBlank { "Usuario" })
                        ticket.prizePaidAt?.let {
                            append(" • ")
                            append(formatTimestampEs(it))
                        }
                        if (ticket.prizePaidNote.isNotBlank()) {
                            append(" • Reg: ")
                            append(ticket.prizePaidNote)
                        }
                    }
                    Text(
                        text = paidInfo,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = RiskGreen,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Text(
                        text = "Pendiente de pago • Tocar para cambiar a Pagado y agregar registro",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = RiskAmber,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Ver detalle del boleto ganador",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun SellerWinnerDetailPayoutDialog(
    ticket: WinningTicketGroup,
    isInternetConnected: Boolean,
    verifiedViaQr: Boolean,
    initialWinningNumberIdInput: String,
    customerDisplayName: String,
    onRequestQrScan: () -> Unit,
    onConfirmMarkPaid: (payoutNote: String, winningNumberIdInput: String) -> Unit,
    onUpdatePayoutNote: (payoutNote: String) -> Unit,
    onDismiss: () -> Unit
) {
    var payoutNote by remember(ticket.folioUuid, ticket.prizePaidNote, ticket.isPrizePaid) {
        mutableStateOf(
            if (!ticket.isPrizePaid && ticket.prizePaidNote.isBlank()) {
                "Entregado en efectivo"
            } else {
                ticket.prizePaidNote
            }
        )
    }
    var isEditingPaidNote by remember(ticket.folioUuid) { mutableStateOf(false) }
    var winningNumberIdInput by remember(ticket.folioUuid, initialWinningNumberIdInput) {
        mutableStateOf(initialWinningNumberIdInput)
    }
    var numberIdValidationError by remember(ticket.folioUuid) { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 540.dp)
                .heightIn(max = 740.dp)
                .testTag("winner_detail_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header
                Surface(color = MidnightNavy, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (ticket.isPrizePaid) RiskGreen.copy(alpha = 0.28f) else BurnishedGold.copy(alpha = 0.28f),
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (ticket.isPrizePaid) Icons.Default.Verified else Icons.Default.EmojiEvents,
                                            contentDescription = null,
                                            tint = BurnishedGoldLight,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "ID Boleto ${ticket.shortTicketId}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "${ticket.drawName} • ${ticket.drawDateDisplay}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = BurnishedGoldLight,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("winner_detail_close_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar detalle de boleto ganador",
                                    tint = Color.White
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.5.dp)
                                .background(BurnishedGold)
                        )
                    }
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Prize Total Highlight Card
                    Surface(
                        color = if (ticket.isPrizePaid) RiskGreenContainer else BurnishedGoldContainer,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, if (ticket.isPrizePaid) RiskGreen else BurnishedGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("winner_detail_prize_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = if (ticket.isPrizePaid) "PREMIO PAGADO" else "PREMIO PENDIENTE DE PAGO",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (ticket.isPrizePaid) RiskGreen else DeepInkText
                                )
                                Text(
                                    text = "Nº Ganador #${ticket.winningNumber} • Multiplicador ${ticket.payoutMultiplier.toInt()}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.8f)
                                )
                            }
                            Text(
                                text = formatMoney(ticket.prizeAmount),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = if (ticket.isPrizePaid) RiskGreen else DeepInkText
                            )
                        }
                    }

                    // Reclaimed Cash Custody Alert Banner (when Admin required the unpaid prize cash from Seller)
                    val reclaimedCustodyEnum = ReclaimedPrizeCustodyStatus.entries.firstOrNull {
                        it.name == ticket.prizeReclaimedStatus
                    }
                    if (ticket.isPrizeReclaimedByAdmin) {
                        Surface(
                            color = RiskRedContainer.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.5.dp, RiskRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("winner_detail_reclaimed_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AccountBalanceWallet,
                                        contentDescription = "Dinero requerido por Administrador",
                                        tint = RiskRed,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = (reclaimedCustodyEnum?.labelEs ?: "Retenido por el Administrador").uppercase(),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = RiskRed
                                    )
                                }
                                Text(
                                    text = "El vendedor NO cuenta con este dinero en mano. Gestionado por ${ticket.prizeReclaimedByAdminName.ifBlank { "Administrador" }}${if (ticket.prizeReclaimedInvoiceFolio.isNotBlank()) " en factura ${ticket.prizeReclaimedInvoiceFolio}" else ""}.",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DeepInkText
                                )
                                if (reclaimedCustodyEnum != null) {
                                    Text(
                                        text = "Estado actual: ${reclaimedCustodyEnum.labelEs}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskRed
                                    )
                                }
                                Text(
                                    text = "Si pagas este premio al cliente, podrás descontar exactamente ${formatMoney(ticket.prizeAmount)} en el apartado de Descuentos de tu próxima factura de cobro.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.88f)
                                )
                            }
                        }
                    }

                    // Metadata Info Card (shows ONLY Ticket ID; sold number unique ID is strictly hidden)
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WinnerDetailRow("ID del Boleto", ticket.shortTicketId)
                            WinnerDetailRow("ID Número Vendido", "Oculto (ver boleto físico)")
                            WinnerDetailRow("Puesto", "${ticket.boothName} (${ticket.boothCode})")
                            WinnerDetailRow("Vendido por", "${ticket.sellerName} (${ticket.sellerRoleLabel})")
                            WinnerDetailRow("Fecha / Hora Venta", formatTimestampEs(ticket.createdAt))
                            WinnerDetailRow("Cliente", customerDisplayName)
                            WinnerDetailRow("Método de Pago", ticket.paymentMethod.labelEs)
                            WinnerDetailRow("Total Boleto", formatMoney(ticket.ticketTotalBet))
                            WinnerDetailRow(
                                "Efectivo del Premio",
                                when {
                                    ticket.isPrizeReclaimedByAdmin ->
                                        "${reclaimedCustodyEnum?.labelEs ?: "Retenido por el Administrador"} (${ticket.prizeReclaimedByAdminName.ifBlank { "Admin" }}) • Vendedor sin dinero"
                                    reclaimedCustodyEnum == ReclaimedPrizeCustodyStatus.SETTLED_VIA_SELLER_DISCOUNT ->
                                        "Descontado en Factura (${ticket.prizeReclaimedInvoiceFolio})"
                                    reclaimedCustodyEnum == ReclaimedPrizeCustodyStatus.RETURNED_TO_SELLER ->
                                        "Revertido y devuelto al Vendedor"
                                    else -> "En caja del Puesto / Vendedor"
                                }
                            )
                        }
                    }

                    // Played Numbers Breakdown (Highlighting Winning Lines)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Números del Boleto (${ticket.allItems.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        ticket.allItems.forEach { item ->
                            val isWinningLine = item.number.trim().padStart(2, '0') == ticket.winningNumber
                            Surface(
                                color = if (isWinningLine) {
                                    RiskGreenContainer.copy(alpha = 0.65f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                },
                                shape = RoundedCornerShape(8.dp),
                                border = if (isWinningLine) BorderStroke(1.dp, RiskGreen) else null,
                                modifier = Modifier.fillMaxWidth()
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
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (isWinningLine) {
                                            Icon(
                                                imageVector = Icons.Default.EmojiEvents,
                                                contentDescription = "Número ganador",
                                                tint = RiskGreen,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = "Nº ${item.number.padStart(2, '0')}",
                                            style = MaterialTheme.typography.titleSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = if (isWinningLine) RiskGreen else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (isWinningLine) {
                                            Text(
                                                text = "GANADOR",
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                                fontWeight = FontWeight.ExtraBold,
                                                color = RiskGreen
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (isWinningLine) {
                                            "${formatMoney(item.amount)} → ${formatMoney(item.amount * ticket.payoutMultiplier)}"
                                        } else {
                                            formatMoney(item.amount)
                                        },
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = if (isWinningLine) FontWeight.ExtraBold else FontWeight.Medium
                                        ),
                                        color = if (isWinningLine) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Status & Payment Section
                    if (ticket.isPrizePaid) {
                        Surface(
                            color = RiskGreenContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, RiskGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("winner_paid_record_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, tint = RiskGreen, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Registro de Pago Guardado (Finanzas Actualizadas)",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskGreen
                                    )
                                }
                                ticket.prizePaidAt?.let { paidTs ->
                                    Text(
                                        text = "Fecha/Hora de pago: ${formatTimestampEs(paidTs)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DeepInkText
                                    )
                                }
                                if (ticket.prizePaidByName.isNotBlank()) {
                                    Text(
                                        text = "Pagado por: ${ticket.prizePaidByName} (${ticket.prizePaidByRole?.labelEs ?: "Puesto"})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DeepInkText
                                    )
                                }
                                if (ticket.prizePaidNote.isNotBlank()) {
                                    Text(
                                        text = "Registro / Observación: ${ticket.prizePaidNote}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        color = DeepInkText
                                    )
                                }
                                Text(
                                    text = "Regla general: el estado de este número ganador es definitivo y no puede modificarse porque ya no está en 'Pendiente de Pago'.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.85f)
                                )
                                if (ticket.belongsToCurrentBooth) {
                                    Spacer(Modifier.height(4.dp))
                                    if (!isEditingPaidNote) {
                                        if (ticket.prizePaidNote.isBlank()) {
                                            Button(
                                                onClick = { isEditingPaidNote = true },
                                                enabled = isInternetConnected,
                                                colors = com.example.ui.components.createActionButtonColors(),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("winner_edit_paid_note_btn")
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "Agregar Registro de Pago",
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { isEditingPaidNote = true },
                                                enabled = isInternetConnected,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("winner_edit_paid_note_btn")
                                            ) {
                                                Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = "Editar Registro de Pago",
                                                    style = MaterialTheme.typography.labelLarge
                                                )
                                            }
                                        }
                                    } else {
                                        OutlinedTextField(
                                            value = payoutNote,
                                            onValueChange = { payoutNote = it },
                                            label = { Text("Registro / Observación de pago") },
                                            placeholder = { Text("Ej: Entregado a cliente con cédula / efectivo de caja") },
                                            singleLine = false,
                                            maxLines = 2,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("winner_paid_note_edit_input")
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    payoutNote = ticket.prizePaidNote
                                                    isEditingPaidNote = false
                                                },
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Text("Cancelar")
                                            }
                                            Button(
                                                onClick = {
                                                    onUpdatePayoutNote(payoutNote)
                                                    isEditingPaidNote = false
                                                },
                                                enabled = isInternetConnected && payoutNote.isNotBlank(),
                                                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                                modifier = Modifier
                                                    .weight(1.3f)
                                                    .heightIn(min = 48.dp)
                                                    .testTag("winner_save_paid_note_btn")
                                            ) {
                                                Text("Guardar Registro")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (!ticket.canChangeStatus) {
                        Surface(
                            color = RiskRedContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RiskRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("winner_status_locked_notice")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = RiskRed, modifier = Modifier.size(18.dp))
                                Text(
                                    text = "Regla general: Solo se puede cambiar el estado de un número ganador si su estado actual es 'Pendiente de Pago' (estado actual: ${ticket.prizePayoutStatus.labelEs}).",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepInkText
                                )
                            }
                        }
                    } else {
                        if (!ticket.belongsToCurrentBooth) {
                            Surface(
                                color = RiskRedContainer,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, RiskRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Block, contentDescription = null, tint = RiskRed, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Este boleto pertenece al puesto '${ticket.boothName}' (${ticket.boothCode}). Solo el vendedor o rotador asignado a ese puesto puede cambiar su estado a Pagado.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText
                                    )
                                }
                            }
                        }

                        if (!isInternetConnected) {
                            Surface(
                                color = RiskRedContainer,
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, RiskRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.WifiOff, contentDescription = null, tint = RiskRed, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = stringResource(R.string.winners_internet_blocked_msg),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = RiskRed
                                    )
                                }
                            }
                        }

                        // Status transition indicator: Pendiente de Pago -> Pagado
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(color = RiskAmberContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "Pendiente de Pago",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepInkText,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ArrowForward,
                                    contentDescription = "Cambiar estado a Pagado",
                                    tint = RiskGreen,
                                    modifier = Modifier
                                        .padding(horizontal = 8.dp)
                                        .size(18.dp)
                                )
                                Surface(color = RiskGreenContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = "Pagado",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = RiskGreen,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }

                        // Verification Gate: Either QR Scan Verified OR Manual Winning Number Unique ID from physical ticket
                        if (verifiedViaQr) {
                            Surface(
                                color = RiskGreenContainer.copy(alpha = 0.72f),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, RiskGreen),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("winner_qr_verified_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = RiskGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = stringResource(R.string.winners_qr_verified_title),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = RiskGreen
                                        )
                                        Text(
                                            text = stringResource(R.string.winners_qr_verified_subtitle),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = DeepInkText
                                        )
                                    }
                                }
                            }
                        } else {
                            val trimmedInput = winningNumberIdInput.trim()
                            val isTicketIdMistake = trimmedInput.isNotBlank() &&
                                TicketNumberIdCodec.isTicketFolioOrQrCode(trimmedInput, ticket.folioUuid, ticket.qrCodeHash)
                            val isManualCodeMatched = trimmedInput.isNotBlank() &&
                                !isTicketIdMistake &&
                                ticket.winningLineSaleIds.any { saleId ->
                                    TicketNumberIdCodec.matchesSoldNumberUniqueId(trimmedInput, saleId)
                                }
                            val effectiveError = numberIdValidationError ?: if (isTicketIdMistake) {
                                "No ingrese el ID/Folio del boleto. Ingrese el código único del número ganador impreso en la factura física."
                            } else {
                                null
                            }

                            Surface(
                                color = when {
                                    effectiveError != null -> RiskRedContainer.copy(alpha = 0.35f)
                                    isManualCodeMatched -> RiskGreenContainer.copy(alpha = 0.45f)
                                    else -> BurnishedGoldContainer.copy(alpha = 0.42f)
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(
                                    width = 1.5.dp,
                                    color = when {
                                        effectiveError != null -> RiskRed
                                        isManualCodeMatched -> RiskGreen
                                        else -> BurnishedGold
                                    }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Paso requerido: ingrese el ID único del número ganador (boleto físico)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = DeepInkText
                                    )
                                    OutlinedTextField(
                                        value = winningNumberIdInput,
                                        onValueChange = {
                                            winningNumberIdInput = it
                                            numberIdValidationError = null
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(R.string.winners_number_id_input_label),
                                                fontWeight = FontWeight.Bold
                                            )
                                        },
                                        placeholder = { Text(stringResource(R.string.winners_number_id_input_placeholder)) },
                                        supportingText = {
                                            Text(
                                                text = when {
                                                    effectiveError != null -> effectiveError
                                                    isManualCodeMatched -> "Código único del número ganador verificado — coincide con el boleto ganador."
                                                    else -> stringResource(R.string.winners_number_id_helper)
                                                },
                                                color = when {
                                                    effectiveError != null -> RiskRed
                                                    isManualCodeMatched -> RiskGreen
                                                    else -> DeepInkText.copy(alpha = 0.85f)
                                                },
                                                fontWeight = if (isManualCodeMatched || effectiveError != null) FontWeight.Bold else FontWeight.Medium
                                            )
                                        },
                                        isError = effectiveError != null,
                                        leadingIcon = {
                                            Icon(
                                                imageVector = if (isManualCodeMatched) Icons.Default.VerifiedUser else Icons.Default.ConfirmationNumber,
                                                contentDescription = null,
                                                tint = when {
                                                    effectiveError != null -> RiskRed
                                                    isManualCodeMatched -> RiskGreen
                                                    else -> MidnightNavy
                                                }
                                            )
                                        },
                                        trailingIcon = if (isManualCodeMatched) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = "Código único del número ganador verificado",
                                                    tint = RiskGreen
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedContainerColor = if (isManualCodeMatched) RiskGreenContainer.copy(alpha = 0.72f) else BurnishedGoldContainer.copy(alpha = 0.85f),
                                            unfocusedContainerColor = if (isManualCodeMatched) RiskGreenContainer.copy(alpha = 0.55f) else BurnishedGoldContainer.copy(alpha = 0.68f),
                                            errorContainerColor = RiskRedContainer.copy(alpha = 0.65f),
                                            focusedBorderColor = if (isManualCodeMatched) RiskGreen else MidnightNavy,
                                            unfocusedBorderColor = if (isManualCodeMatched) RiskGreen else BurnishedGold,
                                            focusedLabelColor = DeepInkText,
                                            unfocusedLabelColor = DeepInkText,
                                            focusedTextColor = DeepInkText,
                                            unfocusedTextColor = DeepInkText,
                                            cursorColor = MidnightNavy
                                        ),
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("winner_number_unique_id_input")
                                    )
                                }
                            }

                            Button(
                                onClick = onRequestQrScan,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MidnightNavy,
                                    contentColor = Color.White
                                ),
                                border = BorderStroke(1.5.dp, BurnishedGold),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .testTag("winner_detail_scan_qr_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.QrCodeScanner,
                                    contentDescription = null,
                                    tint = BurnishedGoldLight,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Escanear QR del Boleto Físico",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }

                        OutlinedTextField(
                            value = payoutNote,
                            onValueChange = { payoutNote = it },
                            label = { Text("Agregar Registro / Observación de pago") },
                            placeholder = { Text("Entregado en efectivo") },
                            singleLine = false,
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("winner_payout_note_input")
                        )

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(
                                listOf(
                                    "Entregado en efectivo",
                                    "Verificado con cédula",
                                    "Pagado en puesto"
                                )
                            ) { quickLabel ->
                                AssistChip(
                                    onClick = {
                                        payoutNote = when {
                                            payoutNote.contains(quickLabel, ignoreCase = true) -> payoutNote
                                            payoutNote.isBlank() -> quickLabel
                                            else -> "$payoutNote • $quickLabel"
                                        }
                                    },
                                    label = { Text(quickLabel, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (!verifiedViaQr) {
                                    val candidate = winningNumberIdInput.trim()
                                    if (candidate.isBlank()) {
                                        numberIdValidationError = "Debe ingresar el ID único del número ganador impreso en el boleto físico (ej: NUM-XXXX-XXXX)."
                                        return@Button
                                    }
                                    if (TicketNumberIdCodec.isTicketFolioOrQrCode(candidate, ticket.folioUuid, ticket.qrCodeHash)) {
                                        numberIdValidationError = "No ingrese el ID/Folio ni el código QR del boleto. Ingrese el ID único del NÚMERO ganador impreso en el boleto físico."
                                        return@Button
                                    }
                                    val matchesWinningLine = ticket.winningLineSaleIds.any { saleId ->
                                        TicketNumberIdCodec.matchesSoldNumberUniqueId(candidate, saleId)
                                    }
                                    if (!matchesWinningLine) {
                                        numberIdValidationError = "ID único del número ganador incorrecto. Verifique el código impreso junto al Nº ${ticket.winningNumber} en el boleto físico."
                                        return@Button
                                    }
                                    numberIdValidationError = null
                                }
                                onConfirmMarkPaid(payoutNote, winningNumberIdInput.trim())
                            },
                            enabled = ticket.canChangeStatus && ticket.belongsToCurrentBooth && isInternetConnected,
                            colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("winner_mark_paid_confirm_btn")
                        ) {
                            Icon(
                                imageVector = if (isInternetConnected) Icons.Default.Payments else Icons.Default.WifiOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isInternetConnected) {
                                    stringResource(R.string.winners_mark_paid_action)
                                } else {
                                    "Bloqueado (Sin Internet)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("winner_detail_dismiss_btn")
                    ) {
                        Text("Cerrar")
                    }
                }
            }
        }
    }
}

@Composable
private fun WinnerDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private data class BoothLocalSoldDrawOption(
    val draw: DrawEntity,
    val ticketCount: Int,
    val totalSold: Double,
    val existingWinner: String?
)

@Composable
private fun RegisterLocalBoothWinnerTriggerCard(
    boothName: String,
    onClick: () -> Unit
) {
    ElevatedCard(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = ActionCreateGreen
        ),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .testTag("winners_open_declare_local_btn")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.2f),
                shape = CircleShape,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Agregar número ganador local",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Agregar Número Ganador Local",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "Selecciona fecha y sorteo local finalizado vendido en $boothName para registrar el número ganador (00–99)",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.88f)
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = "Abrir registro de ganador local",
                tint = Color.White
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeclareLocalBoothWinnerDialog(
    booth: BoothEntity,
    scopedDraws: List<DrawEntity>,
    tenantTickets: List<TicketSaleEntity>,
    dailyRegistry: List<DailyDrawRegistryEntity>,
    finishedRecords: List<FinishedDrawRecordEntity>,
    initialDateMillis: Long,
    serverNowMillis: Long,
    timeZone: TimeZone,
    onConfirm: (draw: DrawEntity, targetDateMillis: Long, winningNumber: String) -> Unit,
    onDismiss: () -> Unit
) {
    val todayStart = remember(serverNowMillis / 60_000L) {
        SellerFinishedDrawsEngine.startOfDayMillis(serverNowMillis)
    }
    val yesterdayStart = remember(todayStart) { todayStart - 86_400_000L }
    val todayKey = remember(serverNowMillis / 60_000L, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, timeZone)
    }

    var targetDateMillis by remember(initialDateMillis) {
        mutableLongStateOf(initialDateMillis.coerceAtMost(todayStart))
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var drawMenuExpanded by remember { mutableStateOf(false) }
    var winningNumberInput by remember { mutableStateOf("") }

    val targetDateKey = remember(targetDateMillis, timeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(targetDateMillis, timeZone)
    }
    val targetDateDisplay = remember(targetDateMillis, timeZone.id) {
        SellerTicketsSearchEngine.displayDateOf(targetDateMillis, timeZone)
    }
    val isFutureDate = targetDateKey > todayKey

    val boothCodeNorm = remember(booth.boothCode) { booth.boothCode.trim() }

    val boothTicketsForDate = remember(tenantTickets, booth.id, boothCodeNorm, targetDateKey, timeZone.id) {
        tenantTickets.filter { t ->
            if (t.isVoided || t.isPosDraft || t.amount <= 0.0) return@filter false
            val matchesBooth = t.boothId == booth.id ||
                (boothCodeNorm.isNotBlank() && t.boothCode.equals(boothCodeNorm, ignoreCase = true))
            matchesBooth && DailyDrawRegistryBuilder.dayKeyOf(t.createdAt, timeZone) == targetDateKey
        }
    }

    val soldLocalDrawsEvaluation = remember(
        scopedDraws,
        boothTicketsForDate,
        finishedRecords,
        dailyRegistry,
        booth.id,
        targetDateKey,
        todayKey,
        serverNowMillis / 30_000L,
        timeZone.id
    ) {
        val ticketsByDraw = boothTicketsForDate.groupBy { it.drawId }
        val finishedByDraw = finishedRecords
            .filter { it.boothId == booth.id && it.shiftDayKey == targetDateKey && it.totalSold > 0.0 }
            .groupBy { it.drawId }

        val soldDrawIds = (ticketsByDraw.keys + finishedByDraw.keys).toSet()
        val allSoldDraws = RestrictedNumberValidator.sortDrawsByCutoffAscending(
            scopedDraws.filter { it.id in soldDrawIds }
        )
        val (finalizedDraws, stillOpenDraws) = allSoldDraws.partition { draw ->
            DailyDrawRegistryBuilder.isLocalDrawFinalizedForWinnerDeclaration(
                draw = draw,
                targetDateKey = targetDateKey,
                serverNowMillis = serverNowMillis,
                timeZone = timeZone
            )
        }

        val options = finalizedDraws.map { draw ->
            val drawLines = ticketsByDraw[draw.id].orEmpty()
            val drawSnapshots = finishedByDraw[draw.id].orEmpty()
            val folioCount = if (drawLines.isNotEmpty()) {
                drawLines.map { it.ticketFolioUuid }.distinct().size
            } else {
                drawSnapshots.sumOf { it.playCount }
            }
            val totalSold = if (drawLines.isNotEmpty()) {
                drawLines.sumOf { it.amount }
            } else {
                drawSnapshots.sumOf { it.totalSold }
            }
            val existingWinner = SellerWinnersSearchEngine.resolveWinningNumberForDrawOnDate(
                draw = draw,
                targetDateKey = targetDateKey,
                dailyRegistry = dailyRegistry,
                finishedRecords = drawSnapshots,
                todayKey = todayKey
            ) ?: drawLines.firstNotNullOfOrNull { line ->
                line.declaredWinningNumber?.trim()?.takeIf(String::isNotBlank)?.padStart(2, '0')
            }
            BoothLocalSoldDrawOption(
                draw = draw,
                ticketCount = folioCount,
                totalSold = totalSold,
                existingWinner = existingWinner
            )
        }
        options to stillOpenDraws.size
    }
    val soldLocalDrawsOnDate = soldLocalDrawsEvaluation.first
    val openSoldDrawsCountOnDate = soldLocalDrawsEvaluation.second

    var selectedDrawId by remember(targetDateKey, soldLocalDrawsOnDate) {
        mutableStateOf(
            soldLocalDrawsOnDate.firstOrNull { it.existingWinner.isNullOrBlank() }?.draw?.id
                ?: soldLocalDrawsOnDate.firstOrNull()?.draw?.id
                ?: ""
        )
    }
    val selectedOption = soldLocalDrawsOnDate.firstOrNull { it.draw.id == selectedDrawId }
        ?: soldLocalDrawsOnDate.firstOrNull()

    val normalizedPreviewNum = remember(winningNumberInput) {
        val digits = winningNumberInput.filter { it.isDigit() }
        if (digits.isBlank()) null else digits.padStart(2, '0').takeLast(2)
    }

    val previewMatchStats = remember(selectedOption, normalizedPreviewNum, boothTicketsForDate) {
        val opt = selectedOption ?: return@remember null
        val winNum = normalizedPreviewNum ?: return@remember null
        val mult = opt.draw.payoutMultiplier.coerceAtLeast(1.0)
        val matchingLines = boothTicketsForDate.filter { t ->
            t.drawId == opt.draw.id &&
                t.number.filter { it.isDigit() }.padStart(2, '0').takeLast(2) == winNum
        }
        val folios = matchingLines.map { it.ticketFolioUuid }.distinct().size
        val prize = matchingLines.sumOf { it.amount * mult }
        folios to prize
    }

    val isSelectedOptionFinalized = selectedOption != null &&
        DailyDrawRegistryBuilder.isLocalDrawFinalizedForWinnerDeclaration(
            draw = selectedOption.draw,
            targetDateKey = targetDateKey,
            serverNowMillis = serverNowMillis,
            timeZone = timeZone
        )
    val canSubmit = !isFutureDate &&
        isSelectedOptionFinalized &&
        normalizedPreviewNum != null &&
        normalizedPreviewNum.toIntOrNull() in 0..99

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .testTag("winners_declare_local_dialog")
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.EmojiEvents,
                            contentDescription = null,
                            tint = ImperialTeal,
                            modifier = Modifier.size(24.dp)
                        )
                        Column {
                            Text(
                                text = "Registrar Ganador Local",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Puesto: ${booth.name} (${booth.displayBoothCode})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                HorizontalDivider()

                // 1. Selector de Fecha
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "1. Fecha del sorteo",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = targetDateKey == todayKey,
                                onClick = { targetDateMillis = todayStart },
                                label = { Text("Hoy", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("declare_local_today_chip")
                            )
                            FilterChip(
                                selected = targetDateKey == DailyDrawRegistryBuilder.dayKeyOf(yesterdayStart, timeZone),
                                onClick = { targetDateMillis = yesterdayStart },
                                label = { Text("Ayer", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.testTag("declare_local_yesterday_chip")
                            )
                        }
                    }
                    OutlinedCard(
                        onClick = { showDatePicker = true },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("declare_local_date_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = "Seleccionar fecha",
                                    tint = ImperialTeal,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = targetDateDisplay,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }
                            Text(
                                text = "Cambiar fecha",
                                style = MaterialTheme.typography.labelMedium,
                                color = ImperialTeal,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // 2. Selector de Sorteo Local Finalizado y Vendido del Puesto
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "2. Sorteo local finalizado del puesto",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (soldLocalDrawsOnDate.isEmpty()) {
                        Surface(
                            color = RiskAmberContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("declare_local_no_sold_draws")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = RiskAmber, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (openSoldDrawsCountOnDate > 0) {
                                        "Hay $openSoldDrawsCountOnDate sorteo(s) con ventas en ${booth.name} el $targetDateDisplay que aún siguen abiertos. Solo puedes agregar número ganador a sorteos locales finalizados."
                                    } else {
                                        "No hay sorteos locales finalizados con ventas registradas en ${booth.name} para el $targetDateDisplay. Selecciona otra fecha."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText
                                )
                            }
                        }
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = drawMenuExpanded,
                            onExpandedChange = { drawMenuExpanded = it },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = selectedOption?.let { opt ->
                                    "${opt.draw.name} • ${opt.draw.cutoffTime}" +
                                        (opt.existingWinner?.let { " (Gan. #$it)" } ?: "")
                                } ?: "Seleccionar sorteo finalizado",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Sorteo finalizado (${soldLocalDrawsOnDate.size})") },
                                leadingIcon = {
                                    if (selectedOption != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(Color(selectedOption.draw.colorHex))
                                        )
                                    } else {
                                        Icon(Icons.Default.EmojiEvents, contentDescription = null)
                                    }
                                },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = drawMenuExpanded) },
                                singleLine = true,
                                modifier = Modifier
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .fillMaxWidth()
                                    .testTag("declare_local_draw_dropdown")
                            )
                            ExposedDropdownMenu(
                                expanded = drawMenuExpanded,
                                onDismissRequest = { drawMenuExpanded = false }
                            ) {
                                soldLocalDrawsOnDate.forEach { opt ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(12.dp)
                                                        .clip(CircleShape)
                                                        .background(Color(opt.draw.colorHex))
                                                )
                                                Column {
                                                    Text(
                                                        text = "${opt.draw.name} • Cierre ${opt.draw.cutoffTime}" +
                                                            (opt.existingWinner?.let { " • Gan. #$it" } ?: ""),
                                                        fontWeight = if (opt.draw.id == selectedOption?.draw?.id) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                    Text(
                                                        text = "${opt.ticketCount} boleto(s) • Vendido ${formatMoney(opt.totalSold)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            selectedDrawId = opt.draw.id
                                            drawMenuExpanded = false
                                        },
                                        modifier = Modifier.testTag("declare_local_draw_opt_${opt.draw.id}")
                                    )
                                }
                            }
                        }

                        selectedOption?.let { opt ->
                            Text(
                                text = "Ventas del puesto en este sorteo: ${opt.ticketCount} boleto(s) • Total ${formatMoney(opt.totalSold)} • Pago ${opt.draw.payoutMultiplier.toInt()}x",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 3. Campo Número Ganador (00–99)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "3. Número ganador (00–99)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = winningNumberInput,
                        onValueChange = { raw ->
                            winningNumberInput = raw.filter { it.isDigit() }.take(2)
                        },
                        label = { Text("Número ganador (ej: 07, 45)") },
                        leadingIcon = {
                            Icon(Icons.Default.Dialpad, contentDescription = null, tint = ImperialTeal)
                        },
                        supportingText = {
                            if (normalizedPreviewNum != null && previewMatchStats != null) {
                                val (matchedCount, matchedPrize) = previewMatchStats
                                Text(
                                    text = if (matchedCount > 0) {
                                        "Nº $normalizedPreviewNum → $matchedCount boleto(s) ganador(es) en este puesto • Premio est. ${formatMoney(matchedPrize)}"
                                    } else {
                                        "Nº $normalizedPreviewNum → Sin boletos ganadores en este puesto para esta fecha"
                                    },
                                    color = if (matchedCount > 0) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (matchedCount > 0) FontWeight.SemiBold else FontWeight.Normal
                                )
                            } else {
                                Text("Ingresa 2 dígitos entre 00 y 99.")
                            }
                        },
                        enabled = selectedOption != null && !isFutureDate,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("declare_local_number_input")
                    )
                }

                if (isFutureDate) {
                    Surface(
                        color = RiskRedContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No se puede registrar número ganador para una fecha futura.",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        onClick = {
                            val opt = selectedOption ?: return@Button
                            val win = normalizedPreviewNum ?: return@Button
                            onConfirm(opt.draw, targetDateMillis, win)
                        },
                        enabled = canSubmit,
                        colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                        modifier = Modifier
                            .weight(1.25f)
                            .heightIn(min = 48.dp)
                            .testTag("declare_local_confirm_btn")
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Guardar Ganador", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = SellerFinishedDrawsEngine.localMillisToUtcPickerMillis(targetDateMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utc ->
                            targetDateMillis = SellerFinishedDrawsEngine.utcPickerMillisToLocalDayStart(utc)
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("declare_local_date_picker_confirm")
                ) {
                    Text("Aplicar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancelar")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}
