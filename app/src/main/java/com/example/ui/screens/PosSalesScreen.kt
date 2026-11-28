package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.*
import com.example.data.repository.CartLineItem
import com.example.data.repository.DrawLiveStatus
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.SellerTicketsSearchEngine
import com.example.printing.ThermalPrinterManager
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.TimeZone

@Composable
fun PosSalesScreen(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val user = uiState.currentUser ?: return

    // Strict RBAC route guard: POS & offline ticket sales are strictly exclusive to Sellers & Rotators
    if (!user.roleEnum.isStandardSeller) {
        Box(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            ElevatedCard(modifier = Modifier.fillMaxWidth().widthIn(max = 460.dp)) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = RiskRed, modifier = Modifier.size(40.dp))
                    Text("Acceso POS Restringido", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "La interfaz de ventas POS y el modo offline están restringidos exclusivamente a Vendedores y Rotadores/Suplentes.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        return
    }

    var posSubTab by remember { mutableIntStateOf(0) } // 0=Venta, 6=Ganadores, 5=Tickets, 8=No Impresas, 7=Impresora, 1=Clientes, 2=Promos/QR, 3=Mi Sorteo, 4=Sorteos

    // Authoritative live server clock ticker & locked timezone (exempting authorized Offline users)
    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    var serverNowMillis by remember { mutableLongStateOf(uiState.serverClock.currentServerMillis()) }
    LaunchedEffect(uiState.serverClock) {
        while (true) {
            serverNowMillis = uiState.serverClock.currentServerMillis()
            delay(1_000L)
        }
    }

    // Strict Booth Assignment Check: Sellers & Rotators MUST have an assigned booth to sell in any draw
    val myBooth = remember(uiState.scopedBooths, user) {
        uiState.scopedBooths.firstOrNull { it.assignedSellerId == user.id && !it.isSuspended }
            ?: uiState.scopedBooths.firstOrNull { it.assignedSellerId == user.id }
    }
    val hasAssignedBooth = myBooth != null
    val isBoothActive = myBooth != null && !myBooth.isSuspended

    val permittedDraws = remember(uiState.scopedDraws, myBooth) {
        val filtered = when {
            myBooth == null -> emptyList()
            myBooth.permittedDrawIds.isNotEmpty() -> uiState.scopedDraws.filter { it.id in myBooth.permittedDrawIds }
            else -> uiState.scopedDraws
        }
        RestrictedNumberValidator.sortDrawsByCutoffAscending(filtered)
    }

    // Automatic Shift-End Verification & Archiving for Seller / Rotator:
    // Whenever any draw finishes (cutoff expires, closed, auto-blocked, or winning number declared),
    // verify if the seller/rotator has valid sales (> 0) and persist the complete finished draw snapshot.
    val finishedDrawSyncKey = remember(
        user.id,
        myBooth?.id,
        uiState.scopedDraws,
        uiState.tickets.size,
        serverNowMillis / 5_000L,
        effectiveTimeZone.id
    ) {
        val finishedSignature = uiState.scopedDraws
            .filter { draw ->
                draw.isClosed ||
                    draw.isAutoBlocked ||
                    draw.winningNumber != null ||
                    !RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, effectiveTimeZone)
            }
            .joinToString(",") { "${it.id}:${it.winningNumber.orEmpty()}:${it.isClosed}:${it.isAutoBlocked}" }
        "${user.id}|${myBooth?.id.orEmpty()}|${uiState.tickets.size}|$finishedSignature"
    }
    LaunchedEffect(finishedDrawSyncKey) {
        viewModel.syncFinishedDrawRecords(serverNowMillis)
    }

    val nearestActiveDraw = remember(permittedDraws, serverNowMillis, effectiveTimeZone.id) {
        RestrictedNumberValidator.selectNearestClosingActiveDraw(permittedDraws, serverNowMillis, effectiveTimeZone)
    }

    // Automatically select the active draw whose closing time is closest to expiring once a booth is assigned,
    // without losing the seller's active selection when the list refreshes.
    var selectedDrawId by remember(user.id, myBooth?.id) {
        mutableStateOf(
            RestrictedNumberValidator.selectNearestClosingActiveDraw(
                permittedDraws,
                uiState.serverClock.currentServerMillis(),
                effectiveTimeZone
            )?.id ?: ""
        )
    }
    val selectedDraw = permittedDraws.firstOrNull { it.id == selectedDrawId }
    val drawRowState = rememberLazyListState()
    LaunchedEffect(selectedDraw?.id, permittedDraws, posSubTab) {
        if (posSubTab == 0) {
            val selectedIndex = permittedDraws.indexOfFirst { it.id == selectedDraw?.id }
            if (selectedIndex >= 0) {
                drawRowState.animateScrollToItem(selectedIndex)
            }
        }
    }
    val selectedDrawStatus = selectedDraw?.let {
        RestrictedNumberValidator.computeDrawLiveStatus(it, serverNowMillis, effectiveTimeZone)
    } ?: DrawLiveStatus.CLOSED
    val isSelectedDrawOpen = isBoothActive && selectedDraw != null && selectedDrawStatus != DrawLiveStatus.CLOSED

    val rulesMap = remember(uiState.scopedNumberRules, selectedDraw) {
        if (selectedDraw == null) emptyMap()
        else uiState.scopedNumberRules.filter { it.drawId == selectedDraw.id }.associateBy { it.number }
    }
    val restrictedList = remember(rulesMap) {
        rulesMap.values.filter { it.isRestricted }.map { it.number }.sorted()
    }

    // Quick Sale, Integrated Numeric Keypad & Voice Entry State
    var quickModeLockAmount by remember { mutableStateOf(true) }
    var activeKeypadField by remember { mutableStateOf(PosKeypadField.NUMBER) }
    var numberInput by remember { mutableStateOf("") } // Supports single "15", list "05,14", or range "10-15"
    var amountInput by remember { mutableStateOf("10") }
    var posInlineWarning by remember { mutableStateOf<String?>(null) }
    var posInlineWarningIsError by remember { mutableStateOf(false) }

    // Optional Customer + Loyalty + Multi-Currency State
    var selectedCustomerId by remember { mutableStateOf<String?>(null) }
    val selectedCustomer = uiState.scopedCustomers.firstOrNull { it.id == selectedCustomerId }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var selectedPayment by remember { mutableStateOf(PaymentMethod.CASH) }
    val officialCurrency = CurrencyCode.NIO
    var redeemLoyaltyFree by remember { mutableStateOf(false) }
    var cart by remember { mutableStateOf<List<CartLineItem>>(emptyList()) }

    // Clear cart & selection immediately if booth is unassigned; auto-select open draw as soon as assigned
    LaunchedEffect(hasAssignedBooth, isBoothActive, permittedDraws, serverNowMillis, effectiveTimeZone.id, selectedDrawId) {
        if (!hasAssignedBooth || !isBoothActive) {
            if (cart.isNotEmpty()) cart = emptyList()
            if (selectedDrawId.isNotEmpty()) selectedDrawId = ""
            return@LaunchedEffect
        }
        val currentSelected = permittedDraws.firstOrNull { it.id == selectedDrawId }
        val isCurrentSelectable = currentSelected != null &&
            RestrictedNumberValidator.isDrawSellingOpen(currentSelected, serverNowMillis, effectiveTimeZone)
        if (!isCurrentSelectable) {
            val nextOpenId = nearestActiveDraw?.id.orEmpty()
            if (selectedDrawId != nextOpenId) {
                if (cart.isNotEmpty() && currentSelected != null) {
                    posInlineWarning = "El sorteo ${currentSelected.name} (${currentSelected.cutoffTime}) superó su hora de cierre y fue deshabilitado."
                    cart = emptyList()
                }
                selectedDrawId = nextOpenId
            }
        }
    }

    // Sub-tab auxiliary states
    var customerSearch by remember { mutableStateOf("") }
    var showNewCustomerDialog by remember { mutableStateOf(false) }
    var showThemePaletteDialog by remember { mutableStateOf(false) }
    var showConnectivityStatusDialog by remember { mutableStateOf(false) }
    var showQrReplicateScanner by remember { mutableStateOf(false) }
    var showPrizeQrScanner by remember { mutableStateOf(false) }
    var prizeQrScannerError by remember { mutableStateOf<String?>(null) }
    var prizeQrInput by remember { mutableStateOf("") }
    var inquiryDateDays by remember { mutableIntStateOf(7) }
    var inquiryShiftDrawId by remember { mutableStateOf("") }

    // Close the QR scanner automatically as soon as a valid internal ticket is loaded into the replication popup
    LaunchedEffect(uiState.scannedTicketForReplication) {
        if (uiState.scannedTicketForReplication != null) {
            showQrReplicateScanner = false
        }
    }

    // Automatically notify seller and switch to 'No Impresas' (posSubTab = 8) when a ticket fails to print
    LaunchedEffect(uiState.unprintedTicketsRedirectNotice) {
        val notice = uiState.unprintedTicketsRedirectNotice
        if (!notice.isNullOrBlank()) {
            android.widget.Toast.makeText(context, notice, android.widget.Toast.LENGTH_LONG).show()
            posSubTab = 8
            viewModel.consumeUnprintedTicketsRedirectNotice()
        }
    }

    val todayShiftDayKey = remember(serverNowMillis / 60_000L, effectiveTimeZone.id) {
        DailyDrawRegistryBuilder.dayKeyOf(serverNowMillis, effectiveTimeZone)
    }
    val existingDrawShiftTickets = remember(
        uiState.tickets,
        uiState.activeTenantId,
        selectedDraw?.id,
        todayShiftDayKey,
        effectiveTimeZone.id
    ) {
        val drawId = selectedDraw?.id ?: return@remember emptyList()
        uiState.tickets.filter { t ->
            t.tenantId == uiState.activeTenantId &&
                !t.isVoided &&
                t.drawId == drawId &&
                DailyDrawRegistryBuilder.dayKeyOf(t.createdAt, effectiveTimeZone) == todayShiftDayKey
        }
    }

    val regime = myBooth?.salesRegimeEnum ?: SalesRegime.CONDITIONAL
    val cartValidation = remember(cart, rulesMap, regime) {
        if (cart.isEmpty()) null
        else if (regime == SalesRegime.CONDITIONAL) RestrictedNumberValidator.validateCart(cart, rulesMap)
        else null
    }

    // Voice-Command Ticket Entry Launcher (Supports Bluetooth headsets & system mic)
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            val defaultAmt = amountInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 10.0
            val parsed = RestrictedNumberValidator.parseVoiceTicketCommand(spoken, defaultAmt)
            if (parsed.isEmpty()) {
                posInlineWarningIsError = true
                posInlineWarning = "Voz '$spoken' no reconocida. Ejemplo: '15 con 20' o '10 al 15 con 5'."
            } else {
                val batchResult = RestrictedNumberValidator.filterAndValidateEntriesForCart(
                    currentCart = cart,
                    candidates = parsed,
                    draw = selectedDraw,
                    booth = myBooth,
                    rulesMap = rulesMap,
                    existingDrawShiftTickets = existingDrawShiftTickets,
                    selectedCustomer = selectedCustomer,
                    globalOperationsPaused = uiState.systemPrefs.globalOperationsPaused,
                    serverNowMillis = serverNowMillis,
                    timeZone = effectiveTimeZone
                )
                cart = batchResult.updatedCart
                if (batchResult.hasRejections) {
                    posInlineWarningIsError = true
                    val addedPrefix = if (batchResult.addedItems.isNotEmpty()) {
                        "Agregados: ${batchResult.addedItems.size}. No agregados:\n"
                    } else {
                        ""
                    }
                    posInlineWarning = addedPrefix + batchResult.rejectionSummaryMessage.orEmpty()
                } else {
                    posInlineWarningIsError = false
                    posInlineWarning = "Voz agregada: '$spoken' (${batchResult.addedItems.size} líneas)."
                }
            }
        }
    }

    val myPromos = remember(uiState.scopedPromotions, myBooth) {
        if (myBooth == null) emptyList()
        else uiState.scopedPromotions.filter { it.targetBoothId == myBooth.id && it.isActive }
    }
    val physicalPrintEffective = uiState.systemPrefs.globalPhysicalPrintEnabled && (myBooth?.physicalPrintEnabled ?: true)

    // Double Swipe-Up Gesture State -> Opens Personal Seller 00-99 Number Matrix by Draw
    // Strictly available ONLY on the Sales tab (posSubTab == 0)
    val isSalesScreen = posSubTab == 0
    val currentIsSalesScreen by rememberUpdatedState(isSalesScreen)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val overscrollThresholdPx = with(density) { 44.dp.toPx() }
    val doubleSwipeTracker = remember { DoubleSwipeUpTracker(windowMs = 1800L) }
    var doubleSwipeCount by remember { mutableIntStateOf(0) }
    var showSellerMatrixSheet by remember { mutableStateOf(false) }

    LaunchedEffect(posSubTab) {
        if (posSubTab != 0) {
            showSellerMatrixSheet = false
            doubleSwipeCount = 0
            doubleSwipeTracker.reset()
        }
    }

    LaunchedEffect(doubleSwipeCount) {
        if (doubleSwipeCount == 1) {
            delay(1850L)
            doubleSwipeCount = 0
            doubleSwipeTracker.reset()
        }
    }

    val onSwipeUpGesture: () -> Unit = {
        if (currentIsSalesScreen) {
            val result = doubleSwipeTracker.registerSwipeUp(System.currentTimeMillis())
            if (result.triggered) {
                doubleSwipeCount = 0
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showSellerMatrixSheet = true
            } else {
                doubleSwipeCount = result.swipeCount
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    val matrixNestedScrollConnection = remember(overscrollThresholdPx) {
        object : NestedScrollConnection {
            private var overscrollUpPx = 0f
            private var firedInDrag = false

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!currentIsSalesScreen) {
                    overscrollUpPx = 0f
                    return Offset.Zero
                }
                if (source == NestedScrollSource.UserInput) {
                    if (available.y < 0f && !firedInDrag) {
                        overscrollUpPx += -available.y
                        if (overscrollUpPx >= overscrollThresholdPx) {
                            firedInDrag = true
                            onSwipeUpGesture()
                        }
                    } else if (available.y > 0f) {
                        overscrollUpPx = 0f
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                overscrollUpPx = 0f
                firedInDrag = false
                return Velocity.Zero
            }
        }
    }

    var navMenuExpanded by remember { mutableStateOf(false) }
    BackHandler(enabled = posSubTab != 0) {
        posSubTab = 0
    }

    val assignedAdminId = myBooth?.adminId?.ifBlank { user.administratorId } ?: user.administratorId
    val assignedAdminName = remember(uiState.users, assignedAdminId) {
        uiState.users.firstOrNull { it.id == assignedAdminId }?.fullName ?: "Sin asignar"
    }
    val assignedRaffleName = remember(myBooth, user) {
        myBooth?.raffleName?.ifBlank { user.assignedRaffleName }?.ifBlank { "Sin rifa asignada" }
            ?: "Sin rifa asignada"
    }
    val unprintedOriginalInvoices = remember(
        uiState.tickets,
        uiState.scopedDraws,
        uiState.booths,
        uiState.users,
        myBooth?.id,
        user.id,
        uiState.activeTenantId
    ) {
        val tenantTickets = uiState.tickets.filter { it.tenantId == uiState.activeTenantId }
        val drawsById = uiState.scopedDraws.associateBy { it.id }
        val boothsById = uiState.booths.associateBy { it.id }
        val usersById = uiState.users.associateBy { it.id }
        ThermalPrinterManager.buildUnprintedOriginalInvoices(
            tickets = tenantTickets,
            drawsById = drawsById,
            boothsById = boothsById,
            usersById = usersById,
            filterBoothId = myBooth?.id,
            filterSellerId = user.id
        )
    }
    val unprintedCount = unprintedOriginalInvoices.size

    val sellerNavItems = listOf(
        Triple(0, "Venta", Icons.Default.PointOfSale),
        Triple(6, "Ganadores", Icons.Default.EmojiEvents),
        Triple(5, "Tickets", Icons.Default.ReceiptLong),
        Triple(8, "No Impresas", Icons.Default.PrintDisabled),
        Triple(7, "Impresora", Icons.Default.Print),
        Triple(1, "Clientes", Icons.Default.People),
        Triple(2, "QR / Res.", Icons.Default.QrCodeScanner),
        Triple(3, "Mi Sorteo", Icons.Default.History),
        Triple(4, "Sorteos", Icons.Default.ConfirmationNumber)
    )
    val activeSectionLabel = sellerNavItems.firstOrNull { it.first == posSubTab }?.second ?: "Venta"
    val inactivityMins = uiState.inactivityRemainingSeconds / 60
    val inactivitySecs = uiState.inactivityRemainingSeconds % 60
    val inactivityTimerLabel = "%02d:%02d".format(inactivityMins, inactivitySecs)

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Top Colored Header Panel: Top-Left Dropdown Navigation Menu + Booth Name + Assigned Admin + Theme & Logout Icons
        Surface(
            color = MidnightNavy,
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pos_seller_header_frame")
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Top-Left Collapsible Dropdown Navigation Menu
                    Box {
                        IconButton(
                            onClick = { navMenuExpanded = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pos_nav_menu_btn")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = "Abrir menú de navegación del vendedor",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = navMenuExpanded,
                            onDismissRequest = { navMenuExpanded = false },
                            modifier = Modifier.testTag("pos_nav_dropdown_menu")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = user.fullName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Sesión activa • $inactivityTimerLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (uiState.inactivityRemainingSeconds < 60) RiskRed else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider()
                            val navTags = mapOf(
                                0 to "pos_tab_sell",
                                6 to "pos_tab_winners",
                                5 to "pos_tab_tickets",
                                8 to "pos_tab_unprinted",
                                7 to "pos_tab_printer",
                                1 to "pos_tab_customers",
                                2 to "pos_tab_promos",
                                3 to "pos_tab_history",
                                4 to "pos_tab_draws"
                            )
                            sellerNavItems.forEach { (tabIdx, label, icon) ->
                                val isCurrent = posSubTab == tabIdx
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = label,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isCurrent) ImperialTeal else MaterialTheme.colorScheme.onSurface
                                            )
                                            if (tabIdx == 8 && unprintedCount > 0) {
                                                Surface(
                                                    color = RiskRed,
                                                    shape = RoundedCornerShape(10.dp)
                                                ) {
                                                    Text(
                                                        text = "$unprintedCount",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                    )
                                                }
                                            }
                                        }
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = when {
                                                isCurrent -> ImperialTeal
                                                tabIdx == 8 && unprintedCount > 0 -> RiskRed
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                    },
                                    trailingIcon = if (isCurrent) {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Sección actual",
                                                tint = ImperialTeal,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        posSubTab = tabIdx
                                        navMenuExpanded = false
                                    },
                                    modifier = Modifier.testTag(navTags[tabIdx] ?: "pos_tab_$tabIdx")
                                )
                            }
                            HorizontalDivider()
                            if (isSalesScreen) {
                                DropdownMenuItem(
                                    text = { Text("Mi Matriz 00–99") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.GridView,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    },
                                    onClick = {
                                        navMenuExpanded = false
                                        doubleSwipeCount = 0
                                        doubleSwipeTracker.reset()
                                        showSellerMatrixSheet = true
                                    },
                                    modifier = Modifier.testTag("pos_nav_matrix_item")
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Cerrar Sesión", color = RiskRed) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = null,
                                        tint = RiskRed
                                    )
                                },
                                onClick = {
                                    navMenuExpanded = false
                                    viewModel.logout(timedOut = false)
                                },
                                modifier = Modifier.testTag("pos_nav_logout_item")
                            )
                        }
                    }

                    // Booth Uploaded Logo, Assigned Raffle Name, Booth Name, Active Section & Assigned Administrator
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = SlateTeal,
                            border = BorderStroke(
                                width = 1.5.dp,
                                color = if (myBooth?.customLogoUri?.isNotBlank() == true) BurnishedGold else BurnishedGoldLight.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("pos_header_booth_logo")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                BoothLogoImage(
                                    logoData = myBooth?.customLogoUri.orEmpty(),
                                    contentDescription = if (myBooth != null) "Logo del puesto ${myBooth.name}" else "Puesto sin asignar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Storefront,
                                        contentDescription = "Puesto de venta",
                                        tint = BurnishedGoldLight,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            // Assigned Raffle Name Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ConfirmationNumber,
                                    contentDescription = null,
                                    tint = AdminIntTealLight,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = assignedRaffleName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = AdminIntTealLight,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false).testTag("pos_header_raffle_name")
                                )
                                Surface(
                                    color = ImperialTeal.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = activeSectionLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            // Booth Name + Unique Booth ID Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = myBooth?.name ?: "Puesto sin asignar",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .testTag("pos_header_booth_name")
                                )
                                if (myBooth != null) {
                                    Surface(
                                        color = Color.White.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(4.dp)
                                    ) {
                                        Text(
                                            text = myBooth.displayBoothCode,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = BurnishedGoldLight,
                                            maxLines = 1,
                                            modifier = Modifier
                                                .padding(horizontal = 5.dp, vertical = 1.dp)
                                                .testTag("pos_header_booth_code")
                                        )
                                    }
                                }
                            }
                            // Assigned Administrator Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AdminPanelSettings,
                                    contentDescription = null,
                                    tint = BurnishedGoldLight,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Admin: $assignedAdminName",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = BurnishedGoldLight,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false).testTag("pos_header_admin_name")
                                )
                                if (user.isOfflineMode) {
                                    Surface(
                                        color = RiskAmber.copy(alpha = 0.25f),
                                        shape = RoundedCornerShape(4.dp),
                                        border = BorderStroke(0.75.dp, BurnishedGold)
                                    ) {
                                        Text(
                                            text = "OFFLINE",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = BurnishedGoldLight,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Connectivity Status Icon, Theme Palette Icon & Logout Icon inside Top Panel
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val isOnline = uiState.isInternetConnected
                        val isOfflineExempt = !uiState.requiresInternetForOperations
                        IconButton(
                            onClick = { showConnectivityStatusDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pos_connectivity_status_btn")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = when {
                                    isOnline -> RiskGreen.copy(alpha = 0.24f)
                                    isOfflineExempt -> RiskAmber.copy(alpha = 0.28f)
                                    else -> RiskRed
                                },
                                border = BorderStroke(
                                    width = 1.2.dp,
                                    color = when {
                                        isOnline -> CashierEmeraldLight
                                        isOfflineExempt -> BurnishedGoldLight
                                        else -> RiskRedContainer
                                    }
                                ),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isOnline) Icons.Default.Wifi else Icons.Default.WifiOff,
                                        contentDescription = when {
                                            isOnline -> "Conectado a internet (${uiState.connectivityTransport})"
                                            isOfflineExempt -> "Sin internet (Modo Offline autorizado)"
                                            else -> "Sin conexión a internet"
                                        },
                                        tint = when {
                                            isOnline -> CashierEmeraldLight
                                            isOfflineExempt -> BurnishedGoldLight
                                            else -> Color.White
                                        },
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { showThemePaletteDialog = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("pos_theme_palette_btn")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Palette,
                                    contentDescription = "Configurar paleta de temas",
                                    tint = BurnishedGoldLight,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.logout(timedOut = false) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("logout_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = "Cerrar sesión",
                                tint = CrispLightText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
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

        if (uiState.systemPrefs.globalOperationsPaused) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(RiskRed)
                    .padding(vertical = 6.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.global_paused_banner),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }
        }

        if (uiState.isBlockedByNoInternet) {
            Surface(
                color = RiskRed,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pos_no_internet_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WifiOff,
                        contentDescription = "Sin conexión a internet",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.internet_offline_block_banner),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .clickable { viewModel.refreshConnectivityNow() }
                            .testTag("pos_no_internet_retry_btn")
                    ) {
                        Text(
                            text = "Verificar",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (uiState.isClockTamperedForActiveUser) {
            Surface(
                color = RestrictedPurple,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pos_clock_tamper_banner")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GppMaybe,
                        contentDescription = "Alerta de alteración de hora o zona horaria",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.clock_tamper_warning_banner),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .nestedScroll(matrixNestedScrollConnection)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 12.dp,
                    end = 16.dp,
                    bottom = if (isSalesScreen) 84.dp else 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
        when (posSubTab) {
            0 -> {
                if (!hasAssignedBooth || !isBoothActive) {
                    item {
                        ElevatedCard(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pos_unassigned_booth_lock_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    color = RiskRedContainer,
                                    shape = CircleShape,
                                    border = BorderStroke(1.5.dp, RiskRed),
                                    modifier = Modifier.size(64.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (!hasAssignedBooth) Icons.Default.Storefront else Icons.Default.Lock,
                                            contentDescription = "Acceso a ventas bloqueado",
                                            tint = RiskRed,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = if (!hasAssignedBooth) {
                                        "Acceso a Ventas Denegado"
                                    } else {
                                        "Puesto Suspendido"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                                Text(
                                    text = if (!hasAssignedBooth) {
                                        "Tu cuenta de ${user.roleEnum.labelEs} (${user.fullName}) no tiene un puesto de venta asignado, por lo que no puedes vender en ningún sorteo."
                                    } else {
                                        "Tu puesto '${myBooth?.name.orEmpty()}' se encuentra suspendido temporalmente y no permite realizar ventas."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Surface(
                                    shape = MaterialTheme.shapes.medium,
                                    color = RiskAmberContainer,
                                    border = BorderStroke(1.dp, RiskAmber),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AdminPanelSettings,
                                            contentDescription = "Administrador a cargo",
                                            tint = DeepInkText,
                                            modifier = Modifier.size(24.dp)
                                        )
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "Contacta a tu Administrador",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = DeepInkText
                                            )
                                            Text(
                                                text = if (!hasAssignedBooth) {
                                                    "Solicita a $assignedAdminName que te asigne un puesto de venta. En cuanto se te asigne, la opción de vender se habilitará automáticamente."
                                                } else {
                                                    "Solicita a $assignedAdminName que reactive tu puesto para reanudar las ventas automáticamente."
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = DeepInkText
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Esperando asignación de puesto (habilitación automática)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                // Quick Alert Banner when there are Unprinted Original Invoices waiting
                if (unprintedCount > 0) {
                    item(key = "pos_unprinted_alert_strip") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RiskAmberContainer,
                            border = BorderStroke(1.dp, RiskAmber),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { posSubTab = 8 }
                                .testTag("pos_unprinted_alert_strip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PrintDisabled, contentDescription = null, tint = DeepInkText, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "$unprintedCount factura(s) no impresa(s) • Toca para imprimir original",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepInkText
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = null, tint = DeepInkText)
                            }
                        }
                    }
                }
                // Draw Selector (Sorted by cutoff hour ascending; automatically scrolls to & highlights the selected active draw)
                item {
                    LazyRow(
                        state = drawRowState,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(permittedDraws, key = { it.id }) { draw ->
                            val drawColor = Color(draw.colorHex)
                            val isOpen = RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, effectiveTimeZone)
                            val isSelected = isOpen && selectedDraw?.id == draw.id
                            FilterChip(
                                selected = isSelected,
                                enabled = isOpen,
                                onClick = {
                                    if (RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, effectiveTimeZone)) {
                                        selectedDrawId = draw.id
                                        cart = emptyList()
                                        posInlineWarning = null
                                    }
                                },
                                label = {
                                    Text(
                                        text = "${draw.name} • ${draw.cutoffTime}",
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(if (isOpen) drawColor else drawColor.copy(alpha = 0.35f))
                                    )
                                },
                                trailingIcon = when {
                                    !isOpen -> {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.Lock,
                                                contentDescription = "Sorteo cerrado y deshabilitado",
                                                tint = RiskRed,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    isSelected -> {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Sorteo en curso seleccionado",
                                                tint = drawColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    else -> null
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = drawColor.copy(alpha = 0.28f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    disabledLabelColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.50f),
                                    disabledTrailingIconColor = RiskRed
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = isOpen,
                                    selected = isSelected,
                                    selectedBorderColor = drawColor,
                                    selectedBorderWidth = 2.dp,
                                    disabledBorderColor = RiskRed.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.testTag("pos_draw_${draw.id}")
                            )
                        }
                    }
                }

                // Automatic Cutoff Lockout Banner when selected draw expired or zero active draws remain
                if (!isSelectedDrawOpen) {
                    item {
                        Surface(
                            color = RiskRedContainer,
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.5.dp, RiskRed),
                            modifier = Modifier.fillMaxWidth().testTag("pos_cutoff_lock_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.TimerOff, contentDescription = null, tint = RiskRed)
                                    Text(
                                        text = if (selectedDraw != null) {
                                            "VENTA BLOQUEADA AUTOMÁTICAMENTE (${selectedDraw.name} • Cierre ${selectedDraw.cutoffTime})"
                                        } else {
                                            "SIN SORTEOS ACTIVOS EN HORARIO PERMITIDO"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = RiskRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = if (nearestActiveDraw != null) {
                                        "El horario límite fue superado. Seleccione el sorteo activo más próximo a cerrar: ${nearestActiveDraw.name} (${nearestActiveDraw.cutoffTime})."
                                    } else {
                                        "Todos los sorteos asignados han superado su hora de cierre o están cerrados. No se permiten ventas hasta el próximo sorteo activo."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText
                                )
                                if (nearestActiveDraw != null) {
                                    Button(
                                        onClick = {
                                            selectedDrawId = nearestActiveDraw.id
                                            cart = emptyList()
                                            posInlineWarning = null
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                                        modifier = Modifier.testTag("pos_jump_nearest_draw_btn")
                                    ) {
                                        Text("Ir a ${nearestActiveDraw.name} (${nearestActiveDraw.cutoffTime})")
                                    }
                                }
                            }
                        }
                    }
                }

                // Localized Active Draw Color Banner + Dynamic Status + Compact Countdown + Shift Max Sales Cap + Restricted Numbers
                if (selectedDraw != null) {
                    val drawColor = Color(selectedDraw.colorHex)
                    val liveStatus = selectedDrawStatus
                    val statusColor = when (liveStatus) {
                        DrawLiveStatus.ACTIVE -> RiskGreen
                        DrawLiveStatus.CLOSING_SOON -> RiskAmber
                        DrawLiveStatus.CLOSED -> RiskRed
                    }
                    val remainingMs = RestrictedNumberValidator.remainingMillisUntilCutoff(
                        selectedDraw,
                        serverNowMillis,
                        effectiveTimeZone
                    ) ?: 0L
                    val countdownText = RestrictedNumberValidator.formatCountdownHms(remainingMs)
                    val isUrgentOrClosed = liveStatus == DrawLiveStatus.CLOSED || remainingMs <= 15L * 60L * 1000L
                    val countdownPillColor = when {
                        liveStatus == DrawLiveStatus.CLOSED -> RiskRed
                        isUrgentOrClosed -> RiskRed
                        liveStatus == DrawLiveStatus.CLOSING_SOON -> CountdownVibrantAmber
                        else -> CountdownVibrantOrange
                    }
                    val isCountdownRed = countdownPillColor == RiskRed
                    item {
                        val countdownBlinkAlpha = if (isCountdownRed) {
                            val infiniteTransition = rememberInfiniteTransition(label = "pos_red_countdown_blink")
                            val animatedAlpha by infiniteTransition.animateFloat(
                                initialValue = 1f,
                                targetValue = 0.18f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 480, easing = FastOutSlowInEasing),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "pos_red_countdown_alpha"
                            )
                            animatedAlpha
                        } else {
                            1f
                        }
                        val todayDayKey = remember(serverNowMillis / 60_000L, effectiveTimeZone.id) {
                            SellerTicketsSearchEngine.dayKeyOf(serverNowMillis, effectiveTimeZone)
                        }
                        val selectedDrawShiftSalesToday = remember(
                            uiState.tickets,
                            uiState.activeTenantId,
                            selectedDraw.id,
                            myBooth?.id,
                            myBooth?.boothCode,
                            user.id,
                            todayDayKey,
                            effectiveTimeZone.id
                        ) {
                            val targetBoothCode = myBooth?.boothCode?.trim().orEmpty()
                            uiState.tickets
                                .asSequence()
                                .filter { t ->
                                    t.tenantId == uiState.activeTenantId &&
                                        !t.isVoided &&
                                        !t.isLoyaltyFreeTicket &&
                                        t.drawId == selectedDraw.id &&
                                        SellerTicketsSearchEngine.dayKeyOf(t.createdAt, effectiveTimeZone) == todayDayKey &&
                                        if (myBooth != null) {
                                            t.boothId == myBooth.id ||
                                                (targetBoothCode.isNotBlank() && t.boothCode.equals(targetBoothCode, ignoreCase = true))
                                        } else {
                                            t.sellerId == user.id
                                        }
                                }
                                .sumOf { it.amount }
                        }
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = drawColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.5.dp, drawColor),
                            modifier = Modifier.fillMaxWidth().testTag("pos_draw_info_panel")
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(Modifier.size(14.dp).clip(CircleShape).background(drawColor))
                                        Text(selectedDraw.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    }
                                    Surface(color = statusColor, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = liveStatus.labelEs,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }

                                // Assigned Booth Local Draw Sales Cap + Per-Number Limit + Compact Eye-Catching Countdown Pill
                                val boothLocalDrawCap = myBooth?.localSalesCapForDraw(selectedDraw.id) ?: 0.0
                                val boothPerNumberLimit = myBooth?.salesLimit ?: 0.0
                                val isBoothTempCap = myBooth?.isLimitTemporary == true
                                val regimeColor = when (regime) {
                                    SalesRegime.CONDITIONAL -> RestrictedPurple
                                    SalesRegime.FREE_CAPPED -> InfoBlue
                                    SalesRegime.FREE_UNLIMITED -> RiskGreen
                                }
                                val regimeIcon = when (regime) {
                                    SalesRegime.CONDITIONAL -> Icons.Default.Shield
                                    SalesRegime.FREE_CAPPED -> Icons.Default.Speed
                                    SalesRegime.FREE_UNLIMITED -> Icons.Default.AllInclusive
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AccountBalanceWallet,
                                            contentDescription = "Tope de premio local del sorteo asignado al puesto",
                                            tint = drawColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Column {
                                            Text(
                                                text = "Tope Premio Puesto: ${formatMoney(boothLocalDrawCap)}${if (isBoothTempCap) " (Temp.)" else ""}",
                                                style = MaterialTheme.typography.labelMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (isBoothTempCap) RiskAmber else MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.testTag("pos_draw_max_cap")
                                            )
                                            Text(
                                                text = "Máx. Nº/Boleto: ${formatMoney(boothPerNumberLimit)}${if (isBoothTempCap) " (Temp.)" else ""} • Cierre ${selectedDraw.cutoffTime}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.testTag("pos_booth_per_number_cap")
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        color = countdownPillColor,
                                        shape = RoundedCornerShape(8.dp),
                                        border = if (isCountdownRed) BorderStroke(1.2.dp, Color.White.copy(alpha = 0.8f)) else null,
                                        modifier = Modifier
                                            .graphicsLayer { alpha = countdownBlinkAlpha }
                                            .testTag("pos_draw_countdown_value")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Timer,
                                                contentDescription = "Tiempo restante del sorteo",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = countdownText,
                                                style = MaterialTheme.typography.labelLarge.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 13.sp,
                                                    letterSpacing = 0.5.sp
                                                ),
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                // Booth Sales Regime + Booth Cap Mode (Estático / Dinámico)
                                val boothCapMode = myBooth?.capModeEnum ?: CapMode.DYNAMIC
                                val capModeColor = if (boothCapMode == CapMode.DYNAMIC) ImperialTeal else BurnishedGold
                                val capModeIcon = if (boothCapMode == CapMode.DYNAMIC) Icons.Default.TrendingUp else Icons.Default.Lock
                                Surface(
                                    color = regimeColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, regimeColor.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("pos_booth_sales_regime")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = regimeIcon,
                                            contentDescription = "Régimen de venta del puesto",
                                            tint = regimeColor,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Régimen: ${regime.labelEs}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = regimeColor,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Surface(
                                            color = capModeColor.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(6.dp),
                                            border = BorderStroke(1.dp, capModeColor.copy(alpha = 0.5f)),
                                            modifier = Modifier.testTag("pos_booth_cap_mode")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                                            ) {
                                                Icon(
                                                    imageVector = capModeIcon,
                                                    contentDescription = "Modalidad de tope del puesto",
                                                    tint = capModeColor,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = boothCapMode.labelEs,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 10.sp
                                                    ),
                                                    color = capModeColor,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Text(
                                        text = when {
                                            regime != SalesRegime.CONDITIONAL ->
                                                "Venta libre activa en este puesto (independiente de restricciones macro del sorteo)"
                                            restrictedList.isEmpty() ->
                                                "Números Restringidos Activos: Ninguno"
                                            else ->
                                                "Restringidos Activos: ${restrictedList.joinToString(", ")}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            regime != SalesRegime.CONDITIONAL -> regimeColor
                                            restrictedList.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
                                            else -> RestrictedPurple
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.55f)),
                                        modifier = Modifier.testTag("pos_draw_shift_sales_badge")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            horizontalAlignment = Alignment.End
                                        ) {
                                            Text(
                                                text = "Vendido turno",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = RiskGreen,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = formatMoney(selectedDrawShiftSalesToday),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    fontSize = 16.sp
                                                ),
                                                color = RiskGreen,
                                                maxLines = 1,
                                                modifier = Modifier.testTag("pos_draw_shift_sales_amount")
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Quick Sale Mode + Integrated Numeric Keypad + Sequential Range + Voice Command Entry Card
                item {
                    val addCurrentEntryToCart: () -> Unit = {
                        val amt = amountInput.toDoubleOrNull() ?: 0.0
                        val parsedNums = RestrictedNumberValidator.parseQuickEntryNumbers(numberInput)
                        if (parsedNums.isEmpty() || amt <= 0.0) {
                            posInlineWarningIsError = true
                            posInlineWarning = "Ingrese uno o varios números (00-99 o rango 10-15) y un monto > 0."
                        } else {
                            val candidates = parsedNums.map { CartLineItem(it, amt) }
                            val batchResult = RestrictedNumberValidator.filterAndValidateEntriesForCart(
                                currentCart = cart,
                                candidates = candidates,
                                draw = selectedDraw,
                                booth = myBooth,
                                rulesMap = rulesMap,
                                existingDrawShiftTickets = existingDrawShiftTickets,
                                selectedCustomer = selectedCustomer,
                                globalOperationsPaused = uiState.systemPrefs.globalOperationsPaused,
                                serverNowMillis = serverNowMillis,
                                timeZone = effectiveTimeZone
                            )
                            cart = batchResult.updatedCart
                            if (batchResult.hasRejections) {
                                posInlineWarningIsError = true
                                val addedPrefix = if (batchResult.addedItems.isNotEmpty()) {
                                    "Se agregaron ${batchResult.addedItems.size} número(s). No se agregaron:\n"
                                } else {
                                    ""
                                }
                                posInlineWarning = addedPrefix + batchResult.rejectionSummaryMessage.orEmpty()
                            } else {
                                posInlineWarningIsError = false
                                posInlineWarning = null
                            }
                            if (batchResult.addedItems.isNotEmpty()) {
                                numberInput = ""
                                if (!quickModeLockAmount) amountInput = ""
                                activeKeypadField = PosKeypadField.NUMBER
                            }
                        }
                    }

                    val launchVoiceEntry: () -> Unit = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("es", "NI"))
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Diga números y monto (Ej: '15 con 20' o '10 al 15 con 5')")
                        }
                        runCatching { voiceLauncher.launch(intent) }.onFailure {
                            posInlineWarning = "Reconocimiento de voz no disponible en este dispositivo."
                        }
                    }

                    ElevatedCard(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Venta Rápida / Teclado / Voz",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        color = RiskGreenContainer,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier.testTag("pos_official_currency_badge")
                                    ) {
                                        Text(
                                            text = "C$",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskGreen,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                        )
                                    }
                                    Surface(
                                        color = if (physicalPrintEffective) RiskGreenContainer else MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = if (physicalPrintEffective) "Imp. ON" else "Digital",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (physicalPrintEffective) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            // Quick Sale Default Amount Lock + QR Scan Ticket Replication Button right alongside it
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = quickModeLockAmount,
                                        onCheckedChange = { quickModeLockAmount = it },
                                        modifier = Modifier.testTag("pos_lock_amount_switch")
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Fijar Monto", style = MaterialTheme.typography.labelMedium)
                                }
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.clearQrLookupError()
                                        showQrReplicateScanner = true
                                    },
                                    enabled = isBoothActive && !uiState.systemPrefs.globalOperationsPaused,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = ImperialTeal.copy(alpha = 0.16f),
                                        contentColor = ImperialTeal
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("pos_scan_qr_replicate_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QrCodeScanner,
                                        contentDescription = "Escanear QR para replicar boleto",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.pos_scan_qr_button),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }

                            PosNumericKeypad(
                                numberInput = numberInput,
                                amountInput = amountInput,
                                currencySymbol = officialCurrency.symbol,
                                activeField = activeKeypadField,
                                enabled = isSelectedDrawOpen,
                                onSelectField = { activeKeypadField = it },
                                onNumberChange = { numberInput = it },
                                onAmountChange = { amountInput = it },
                                onPresetAmountSelected = { amt ->
                                    amountInput = amt
                                    activeKeypadField = PosKeypadField.NUMBER
                                },
                                onVoiceClick = launchVoiceEntry,
                                onAddClick = addCurrentEntryToCart
                            )

                            if (posInlineWarning != null) {
                                Surface(
                                    color = if (posInlineWarningIsError) RiskRedContainer else RiskAmberContainer,
                                    border = if (posInlineWarningIsError) BorderStroke(1.2.dp, RiskRed) else null,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("pos_inline_validation_banner")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (posInlineWarningIsError) Icons.Default.Block else Icons.Default.Info,
                                            contentDescription = null,
                                            tint = if (posInlineWarningIsError) RiskRed else DeepInkText,
                                            modifier = Modifier
                                                .padding(top = 1.dp)
                                                .size(18.dp)
                                        )
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            if (posInlineWarningIsError) {
                                                Text(
                                                    text = "Número no agregado a la factura",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = RiskRed
                                                )
                                            }
                                            Text(
                                                text = posInlineWarning.orEmpty(),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (posInlineWarningIsError) FontWeight.SemiBold else FontWeight.Normal,
                                                color = DeepInkText
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                posInlineWarning = null
                                                posInlineWarningIsError = false
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Cerrar aviso",
                                                tint = DeepInkText,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Active Cart, Live P0 Rule Validation & Optional Customer/Loyalty Checkout
                if (cart.isNotEmpty()) {
                    item {
                        ElevatedCard(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.fillMaxWidth()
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
                                    Text("Boleto Actual (${cart.size} líneas)", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "${officialCurrency.symbol} ${"%.2f".format(cart.sumOf { it.amount })}",
                                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = ImperialTeal
                                    )
                                }

                                // Live P0 Restricted Bundling Status Indicator
                                if (cartValidation != null) {
                                    Surface(
                                        color = if (cartValidation.isValid) RiskGreenContainer else RiskRedContainer,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                if (cartValidation.isValid) Icons.Default.Verified else Icons.Default.GppBad,
                                                contentDescription = null,
                                                tint = if (cartValidation.isValid) RiskGreen else RiskRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = cartValidation.message,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = DeepInkText
                                            )
                                        }
                                    }
                                }

                                cart.forEachIndexed { idx, line ->
                                    val isRest = rulesMap[line.number]?.isRestricted == true
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "#${line.number}",
                                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                                            )
                                            if (isRest) {
                                                Surface(color = RestrictedPurple, shape = RoundedCornerShape(4.dp)) {
                                                    Text(
                                                        "RESTRINGIDO",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("${officialCurrency.symbol} ${"%.2f".format(line.amount)}", style = MaterialTheme.typography.labelLarge)
                                            IconButton(
                                                onClick = { cart = cart.filterIndexed { i, _ -> i != idx } },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Quitar número", tint = RiskRed)
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider()

                                // Optional Customer Binding (Anonymous by default OR linked by CLI-XXXX)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (selectedCustomer != null) {
                                            "Cliente: ${viewModel.decryptField(selectedCustomer.nameEnc)} (${selectedCustomer.uniqueCode} • ${selectedCustomer.loyaltyPoints} pts)"
                                        } else {
                                            "Cliente: Venta Anónima (Opcional)"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selectedCustomer != null) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (selectedCustomer != null) {
                                        TextButton(onClick = {
                                            selectedCustomerId = null
                                            redeemLoyaltyFree = false
                                        }) { Text("Anónimo") }
                                    } else {
                                        TextButton(onClick = { posSubTab = 1 }) { Text("Elegir CLI") }
                                    }
                                }

                                if (selectedCustomer == null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = customerName,
                                            onValueChange = { customerName = it },
                                            label = { Text("Nombre (Opcional)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = customerPhone,
                                            onValueChange = { customerPhone = it },
                                            label = { Text("WhatsApp (Opcional)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                } else {
                                    val threshold = uiState.systemPrefs.loyaltyRedeemThreshold
                                    val canRedeem = selectedCustomer.loyaltyPoints >= threshold
                                    if (canRedeem) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Canjear $threshold pts por Boleto Gratis", style = MaterialTheme.typography.labelMedium, color = RiskGreen)
                                            Switch(
                                                checked = redeemLoyaltyFree,
                                                onCheckedChange = { redeemLoyaltyFree = it },
                                                modifier = Modifier.testTag("pos_redeem_loyalty_switch")
                                            )
                                        }
                                    }
                                }

                                // Payment Method Selector
                                Text("Método de Pago", style = MaterialTheme.typography.labelLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    PaymentMethod.entries.forEach { method ->
                                        FilterChip(
                                            selected = selectedPayment == method,
                                            onClick = { selectedPayment = method },
                                            label = { Text(method.labelEs) },
                                            modifier = Modifier.weight(1f).testTag("pay_method_${method.name}")
                                        )
                                    }
                                }

                                val isBlockedNoInternet = uiState.isBlockedByNoInternet
                                if (isBlockedNoInternet) {
                                    Surface(
                                        color = RiskRedContainer,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pos_checkout_no_internet_notice")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.WifiOff,
                                                contentDescription = null,
                                                tint = RiskRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = stringResource(R.string.internet_sale_blocked_msg),
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = RiskRed
                                            )
                                        }
                                    }
                                }

                                val canCheckout = !isBlockedNoInternet &&
                                    isSelectedDrawOpen &&
                                    (cartValidation == null || cartValidation.isValid)
                                Button(
                                    enabled = canCheckout,
                                    onClick = {
                                        if (isBlockedNoInternet) {
                                            viewModel.refreshConnectivityNow()
                                        } else if (selectedDraw != null && RestrictedNumberValidator.isDrawSellingOpen(selectedDraw, serverNowMillis, effectiveTimeZone)) {
                                            viewModel.executeTicketSale(
                                                draw = selectedDraw,
                                                booth = myBooth,
                                                cart = cart,
                                                customer = selectedCustomer,
                                                customerName = customerName,
                                                customerPhone = customerPhone,
                                                paymentMethod = selectedPayment,
                                                currency = officialCurrency,
                                                useLoyaltyFreeTicket = redeemLoyaltyFree,
                                                printContext = context
                                            )
                                            cart = emptyList()
                                            redeemLoyaltyFree = false
                                            posInlineWarning = null
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (!isBlockedNoInternet) RiskGreen else RiskRed
                                    ),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("pos_emit_ticket_btn")
                                ) {
                                    Icon(
                                        imageVector = if (!isBlockedNoInternet) Icons.Default.ReceiptLong else Icons.Default.WifiOff,
                                        contentDescription = null
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        when {
                                            isBlockedNoInternet -> "Venta Bloqueada (Sin Internet)"
                                            redeemLoyaltyFree -> "Emitir Boleto Canjeado (GRATIS)"
                                            else -> "Cobrar y Emitir (${officialCurrency.symbol} ${"%.2f".format(cart.sumOf { it.amount })})"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }

            1 -> {
                sellerCustomerDbItems(
                    uiState = uiState,
                    viewModel = viewModel,
                    searchQuery = customerSearch,
                    onSearchChange = { customerSearch = it },
                    onOpenNewCustomer = { showNewCustomerDialog = true },
                    onSelectForPos = { c ->
                        selectedCustomerId = c.id
                        posSubTab = 0
                    }
                )
            }

            2 -> {
                // Prize Validation Engine (Winning Number Unique ID OR Scanned QR -> Paid)
                prizeValidationItems(
                    qrCodeInput = prizeQrInput,
                    onQrCodeChange = { prizeQrInput = it },
                    lastValidation = uiState.lastPrizeValidation,
                    onValidate = { markPaid ->
                        viewModel.validateAndPayPrize(
                            inputCode = prizeQrInput,
                            markAsPaid = markPaid,
                            verifiedViaQrScan = false
                        )
                    },
                    onDismissValidation = { viewModel.dismissPrizeValidation() },
                    onScanQrClick = {
                        prizeQrScannerError = null
                        showPrizeQrScanner = true
                    }
                )

                // Dedicated Seller Promotions Section
                item {
                    Spacer(Modifier.height(6.dp))
                    SectionHeader(
                        title = "Promociones del Puesto",
                        subtitle = "Active o desactive la impresión en sus boletos"
                    )
                }
                if (myPromos.isEmpty()) {
                    item {
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Sin promociones activas asignadas a su puesto.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(myPromos) { promo ->
                        ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(promo.title, style = MaterialTheme.typography.titleMedium)
                                    Text(promo.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = promo.sellerPrintEnabled,
                                    onCheckedChange = { viewModel.togglePromotionSellerPrint(promo, it) },
                                    modifier = Modifier.testTag("promo_print_toggle_${promo.id}")
                                )
                            }
                        }
                    }
                }

                // Official Draw Results
                item {
                    Spacer(Modifier.height(6.dp))
                    SectionHeader(
                        title = "Resultados Oficiales de Sorteos",
                        subtitle = "Un número restringido ganador libera su restricción automáticamente"
                    )
                }
                val sortedOfficialDraws = RestrictedNumberValidator.sortDrawsByCutoffAscending(uiState.scopedDraws)
                items(sortedOfficialDraws, key = { it.id }) { draw ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier.size(42.dp).clip(CircleShape).background(Color(draw.colorHex)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = draw.winningNumber ?: "--",
                                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = Color.White
                                    )
                                }
                                Column {
                                    Text(draw.name, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        if (draw.winningNumber != null) "Oficial Cerrado" else "Abierto • Cierre ${draw.cutoffTime}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (draw.winningNumber != null) {
                                Surface(color = RiskGreenContainer, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        "GANADOR ${draw.winningNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskGreen,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            3 -> {
                salesInquiryDetailedGridItems(
                    uiState = uiState,
                    viewModel = viewModel,
                    user = user,
                    selectedDateDays = inquiryDateDays,
                    onDateDaysChange = { inquiryDateDays = it },
                    selectedShiftDrawId = inquiryShiftDrawId,
                    onShiftDrawChange = { inquiryShiftDrawId = it }
                )
            }

            5 -> {
                sellerTicketsHistoryItems(
                    uiState = uiState,
                    viewModel = viewModel,
                    myBooth = myBooth,
                    permittedDraws = permittedDraws,
                    serverNowMillis = serverNowMillis
                )
            }

            6 -> {
                sellerWinnersItems(
                    uiState = uiState,
                    viewModel = viewModel,
                    myBooth = myBooth,
                    permittedDraws = permittedDraws,
                    serverNowMillis = serverNowMillis
                )
            }

            7 -> {
                sellerPrinterConfigItems(
                    uiState = uiState,
                    viewModel = viewModel,
                    myBooth = myBooth,
                    unprintedCount = unprintedCount,
                    onOpenUnprinted = { posSubTab = 8 },
                    onSavedAndReturnToSales = { posSubTab = 0 }
                )
            }

            8 -> {
                sellerUnprintedInvoicesItems(
                    unprintedInvoices = unprintedOriginalInvoices,
                    printerConfig = uiState.systemPrefs.printerConfig,
                    viewModel = viewModel,
                    onOpenPrinterConfig = { posSubTab = 7 }
                )
            }

            else -> {
                sellerFinishedDrawsHistoryItems(
                    uiState = uiState,
                    myBooth = myBooth,
                    permittedDraws = permittedDraws,
                    serverNowMillis = serverNowMillis,
                    onPrintReport = { title, subtitle, lines, footer ->
                        viewModel.printGeneralReport(
                            printContext = context,
                            title = title,
                            subtitle = subtitle,
                            lines = lines,
                            footer = footer
                        )
                    }
                )
            }
        }
        }

            // Bottom Double Swipe-Up Handle for Personal 00-99 Number Matrix by Draw
            // Strictly visible ONLY on the Sales screen (posSubTab == 0)
            if (isSalesScreen) {
                SellerMatrixSwipeBar(
                    swipeCount = doubleSwipeCount,
                    onSwipeUpDetected = onSwipeUpGesture,
                    onDirectOpenClick = {
                        doubleSwipeCount = 0
                        doubleSwipeTracker.reset()
                        showSellerMatrixSheet = true
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                )
            }
        }
    }

    // Personal Seller 00-99 Number Matrix by Draw (Available strictly on Sales screen)
    if (showSellerMatrixSheet && isSalesScreen) {
        SellerNumberMatrixSheet(
            seller = user,
            draws = permittedDraws,
            initialDrawId = selectedDrawId,
            allScopedTickets = uiState.scopedTickets,
            allScopedNumberRules = uiState.scopedNumberRules,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone,
            onDismiss = { showSellerMatrixSheet = false }
        )
    }

    // QR Code Scanner Modal for Replicating Internal User Tickets
    if (showQrReplicateScanner && isBoothActive) {
        QrTicketScannerDialog(
            lookupError = uiState.qrLookupError,
            onClearError = { viewModel.clearQrLookupError() },
            onCodeSubmitted = { code -> viewModel.lookupTicketForQrReplication(code) },
            onDismiss = {
                showQrReplicateScanner = false
                viewModel.clearQrLookupError()
            }
        )
    }

    // QR Code Scanner Modal for Prize Verification & Immediate Payout (QR / Res. tab)
    if (showPrizeQrScanner) {
        QrTicketScannerDialog(
            lookupError = prizeQrScannerError,
            onClearError = { prizeQrScannerError = null },
            title = stringResource(R.string.winners_scan_qr_title),
            subtitle = "Escanea el QR del boleto para validar el premio y pagarlo de inmediato",
            manualInputLabel = stringResource(R.string.winners_number_id_input_label),
            manualDividerLabel = "o ingrese el ID único del número ganador",
            onQrScanned = { rawQr ->
                showPrizeQrScanner = false
                prizeQrScannerError = null
                viewModel.validateAndPayPrize(
                    inputCode = rawQr,
                    markAsPaid = true,
                    verifiedViaQrScan = true
                )
            },
            onCodeSubmitted = { manualNumberId ->
                showPrizeQrScanner = false
                prizeQrScannerError = null
                prizeQrInput = manualNumberId
                viewModel.validateAndPayPrize(
                    inputCode = manualNumberId,
                    markAsPaid = false,
                    verifiedViaQrScan = false
                )
            },
            onDismiss = {
                showPrizeQrScanner = false
                prizeQrScannerError = null
            }
        )
    }

    // Popup Window: Replicate Scanned Internal Ticket (Single or Multiple Active Draws Today + Full Charge Summary)
    val scannedTicket = uiState.scannedTicketForReplication
    if (scannedTicket != null && myBooth != null && isBoothActive) {
        val allTenantTickets = remember(uiState.tickets, uiState.activeTenantId) {
            uiState.tickets.filter { it.tenantId == uiState.activeTenantId }
        }
        val allTenantDailyRegistry = remember(uiState.dailyDrawRegistry, uiState.activeTenantId) {
            uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId }
        }
        ReplicatedTicketCheckoutPopup(
            sourceTicket = scannedTicket,
            booth = myBooth,
            currentSelectedDrawId = selectedDrawId,
            tenantDraws = uiState.scopedDraws,
            tenantNumberRules = uiState.scopedNumberRules,
            tenantTickets = allTenantTickets,
            dailyRegistryEntries = allTenantDailyRegistry,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone,
            globalOperationsPaused = uiState.systemPrefs.globalOperationsPaused,
            isInternetConnected = !uiState.isBlockedByNoInternet,
            selectedCustomer = selectedCustomer,
            initialPaymentMethod = selectedPayment,
            onLoadIntoPosCart = { targetDraw, normalizedItems ->
                selectedDrawId = targetDraw.id
                val targetRulesMap = uiState.scopedNumberRules
                    .filter { it.drawId == targetDraw.id }
                    .associateBy { it.number }
                val targetShiftTickets = allTenantTickets.filter { t ->
                    !t.isVoided &&
                        t.drawId == targetDraw.id &&
                        DailyDrawRegistryBuilder.dayKeyOf(t.createdAt, effectiveTimeZone) == todayShiftDayKey
                }
                val batchResult = RestrictedNumberValidator.filterAndValidateEntriesForCart(
                    currentCart = emptyList(),
                    candidates = normalizedItems,
                    draw = targetDraw,
                    booth = myBooth,
                    rulesMap = targetRulesMap,
                    existingDrawShiftTickets = targetShiftTickets,
                    selectedCustomer = selectedCustomer,
                    globalOperationsPaused = uiState.systemPrefs.globalOperationsPaused,
                    serverNowMillis = serverNowMillis,
                    timeZone = effectiveTimeZone
                )
                cart = batchResult.updatedCart
                if (batchResult.hasRejections) {
                    posInlineWarningIsError = true
                    posInlineWarning = "Boleto QR ${scannedTicket.qrCodeHash} cargado parcialmente (${batchResult.addedItems.size}/${normalizedItems.size} líneas en ${targetDraw.name}). No agregados:\n${batchResult.rejectionSummaryMessage.orEmpty()}"
                } else {
                    posInlineWarningIsError = false
                    posInlineWarning = "Boleto QR ${scannedTicket.qrCodeHash} cargado al carrito (${batchResult.addedItems.size} líneas) para ${targetDraw.name}."
                }
                viewModel.clearScannedTicketForReplication()
            },
            onConfirmMultiDrawSale = { targetSelections, chosenPayment ->
                selectedPayment = chosenPayment
                viewModel.executeMultiDrawReplicatedSale(
                    sourceTicket = scannedTicket,
                    targetSelections = targetSelections,
                    booth = myBooth,
                    paymentMethod = chosenPayment,
                    customer = selectedCustomer,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    printContext = context
                )
            },
            onDismiss = { viewModel.clearScannedTicketForReplication() }
        )
    }

    // Multi-Draw Emitted Tickets Confirmation Receipt Modal (read-only sale detail; closes via 'Listo')
    val multiReceipt = uiState.lastMultiDrawReceipt
    if (multiReceipt != null) {
        MultiDrawSaleReceiptDialog(
            result = multiReceipt,
            prefs = uiState.systemPrefs,
            liveTickets = uiState.tickets,
            onDismiss = {
                val unprintedFailedCount = multiReceipt.receipts.count { rec ->
                    val liveRow = uiState.tickets.firstOrNull { it.ticketFolioUuid == rec.folioUuid }
                    liveRow != null && !liveRow.originalPrinted && liveRow.lastPrintError.isNotBlank()
                }
                viewModel.dismissLastMultiDrawReceipt()
                if (unprintedFailedCount > 0) {
                    val msg = if (unprintedFailedCount == 1) {
                        "1 boleto no se imprimió. Redirigiendo al menú de 'No Impresas'."
                    } else {
                        "$unprintedFailedCount boletos no se imprimieron. Redirigiendo al menú de 'No Impresas'."
                    }
                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                    posSubTab = 8
                }
            }
        )
    }

    // Dialog: Create New Persistent Customer Profile (CLI-XXXX + Referral Code)
    if (showNewCustomerDialog) {
        var newName by remember { mutableStateOf("") }
        var newPhone by remember { mutableStateOf("") }
        var newRefBy by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showNewCustomerDialog = false },
            title = { Text("Registrar Cliente Frecuente (E2EE)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Nombre Completo") }, singleLine = true)
                    OutlinedTextField(value = newPhone, onValueChange = { newPhone = it }, label = { Text("Teléfono / WhatsApp") }, singleLine = true)
                    OutlinedTextField(value = newRefBy, onValueChange = { newRefBy = it.uppercase() }, label = { Text("Código Referido (Opcional, ej: REF-1234)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.createCustomer(newName, newPhone, newRefBy)
                    showNewCustomerDialog = false
                }) { Text("Guardar Cliente") }
            },
            dismissButton = { TextButton(onClick = { showNewCustomerDialog = false }) { Text("Cancelar") } }
        )
    }

    // Digital Receipt Modal with Customized Header/Footer/Font + WhatsApp PNG Screenshot Share + Single-State Reprint
    val receipt = uiState.lastReceipt
    if (receipt != null) {
        val prefs = uiState.systemPrefs
        val receiptFont = resolveReceiptComposeFontFamily(prefs.receiptFontFamily)
        val baseLineFontSize = prefs.receiptFontSizeSp.coerceIn(10, 24).sp
        val soldLineFontSize = prefs.printerConfig.soldItemFontSizeSp.coerceIn(12, 28).sp
        val totalLineFontSize = maxOf(
            prefs.receiptFontSizeSp.coerceIn(10, 24) + 5,
            prefs.printerConfig.soldItemFontSizeSp.coerceIn(12, 28) + 3
        ).coerceIn(20, 32).sp

        AlertDialog(
            onDismissRequest = { viewModel.dismissLastReceipt() },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ImperialTeal.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, ImperialTeal.copy(alpha = 0.5f)),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            BoothLogoImage(
                                logoData = receipt.boothCustomLogoUri,
                                contentDescription = "Logo personalizado del puesto ${receipt.boothName}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Storefront,
                                    contentDescription = "Puesto ${receipt.boothName}",
                                    tint = ImperialTeal,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                    Column {
                        Text("${prefs.customBrandName} • ${receipt.drawName}", style = MaterialTheme.typography.titleMedium)
                        ClassificationBadge(
                            isExternal = receipt.boothIsExternal,
                            companyName = receipt.boothExternalCompany
                        )
                    }
                }
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                ) {
                    if (receipt.boothCustomLogoUri.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.size(width = 128.dp, height = 68.dp).testTag("receipt_custom_booth_logo")
                        ) {
                            BoothLogoImage(
                                logoData = receipt.boothCustomLogoUri,
                                contentDescription = "Logo impreso del puesto ${receipt.boothName}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(6.dp)
                            ) {}
                        }
                    }
                    if (receipt.raffleName.isNotBlank()) {
                        Text(
                            "Rifa: ${receipt.raffleName}",
                            fontFamily = receiptFont,
                            fontSize = baseLineFontSize,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        "Puesto: ${receipt.boothName} • ${receipt.sellerName} • #Fac ${receipt.folioUuid.take(8).uppercase()}",
                        fontFamily = receiptFont,
                        fontSize = (prefs.receiptFontSizeSp - 1).coerceAtLeast(9).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (receipt.customerCode.isNotBlank()) {
                        Text(
                            "Cliente: ${receipt.customerDisplayName} (${receipt.customerCode})",
                            fontFamily = receiptFont,
                            fontSize = (prefs.receiptFontSizeSp - 1).coerceAtLeast(9).sp
                        )
                    }
                    if (prefs.receiptHeaderText.isNotBlank()) {
                        Text(
                            text = prefs.receiptHeaderText.trim(),
                            fontFamily = receiptFont,
                            fontSize = baseLineFontSize,
                            fontWeight = FontWeight.Bold,
                            color = ImperialTeal
                        )
                    }
                    if (receipt.reprintCount > 0) {
                        Surface(color = RiskAmberContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                "REIMPRESO #${receipt.reprintCount} • ESTADO ÚNICO VÁLIDO",
                                fontFamily = receiptFont,
                                fontSize = (prefs.receiptFontSizeSp - 1).coerceAtLeast(9).sp,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    QrCodeVerificationBox(
                        code = receipt.qrVerificationCode,
                        qrPayload = receipt.physicalQrPayload
                    )
                    HorizontalDivider()
                    receipt.items.forEach { item ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Nº ${item.number.padStart(2, '0')}", fontFamily = receiptFont, fontSize = soldLineFontSize, fontWeight = FontWeight.Bold)
                            Text("${receipt.currency.symbol} ${"%.2f".format(item.amount)}", fontFamily = receiptFont, fontSize = soldLineFontSize, fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "TOTAL",
                            fontFamily = receiptFont,
                            fontSize = totalLineFontSize,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (receipt.isLoyaltyFreeTicket) "CANJE GRATIS" else "${receipt.currency.symbol} ${"%.2f".format(receipt.totalAmount)}",
                            fontFamily = receiptFont,
                            fontSize = totalLineFontSize,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskGreen
                        )
                    }
                    Text(
                        text = "Pago: ${receipt.paymentMethod.labelEs}",
                        fontFamily = receiptFont,
                        fontSize = (prefs.receiptFontSizeSp - 1).coerceAtLeast(9).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (receipt.royaltyCode.isNotBlank()) {
                        Text("Código Regalía: ${receipt.royaltyCode}", style = MaterialTheme.typography.labelSmall, color = BurnishedGold)
                    }
                    if (receipt.appliedPromotions.isNotEmpty()) {
                        Surface(color = BurnishedGoldContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "Promos: ${receipt.appliedPromotions.joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText,
                                modifier = Modifier.padding(6.dp)
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = ImperialTeal,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = stringResource(R.string.ticket_digital_number_id_notice),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    if (prefs.printerConfig.printFooter && prefs.receiptFooterText.isNotBlank()) {
                        Text(prefs.receiptFooterText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val liveFolioRow = uiState.tickets.firstOrNull { it.ticketFolioUuid == receipt.folioUuid }
                    val isOriginalPrintedNow = liveFolioRow?.originalPrinted ?: false
                    val livePrintErr = liveFolioRow?.lastPrintError.orEmpty()
                    Surface(
                        color = if (isOriginalPrintedNow) RiskGreenContainer else RiskAmberContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isOriginalPrintedNow) Icons.Default.CheckCircle else Icons.Default.PrintDisabled,
                                contentDescription = null,
                                tint = if (isOriginalPrintedNow) RiskGreen else DeepInkText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isOriginalPrintedNow) {
                                    "Impresión automática completada (${prefs.printerConfig.displayName} • ${prefs.printerConfig.shortSpecSummary})."
                                } else {
                                    "Impresión automática pendiente${if (livePrintErr.isNotBlank()) ": $livePrintErr" else ""}. Guardado en 'No Impresas'."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepInkText
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        ReceiptImageHelper.shareReceiptAsPngScreenshot(context, receipt, prefs)
                            .onFailure {
                                // Fallback to text share if FileProvider unavailable
                                val shareText = "Boleto ${prefs.customBrandName} • ${receipt.drawName} • Folio ${receipt.folioUuid.take(8)} • QR ${receipt.qrVerificationCode}"
                                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }, "Compartir Comprobante"))
                            }
                    },
                    modifier = Modifier.testTag("share_whatsapp_image_btn")
                ) {
                    Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("WhatsApp PNG")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissLastReceipt() }) { Text("Cerrar") }
            }
        )
    }

    // Seller/Vendor In-App Theme Palette Configuration Panel (Persisted Across Sessions in DataStore)
    if (showThemePaletteDialog) {
        val currentPalette = SellerThemePalette.fromKey(uiState.systemPrefs.sellerThemeKey)
        AlertDialog(
            onDismissRequest = { showThemePaletteDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("Paleta de Temas del Terminal", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Personalización visual persistente para Vendedores y Rotadores",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SellerThemePalette.entries.forEach { palette ->
                        val isSelected = currentPalette == palette
                        Surface(
                            onClick = {
                                viewModel.updateSellerTheme(palette.name, palette.labelEs)
                                showThemePaletteDialog = false
                            },
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("seller_theme_opt_${palette.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Live 3-dot palette swatch
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Surface(
                                        shape = CircleShape,
                                        color = palette.previewBg,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        modifier = Modifier.size(20.dp)
                                    ) {}
                                    Box(
                                        Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(palette.previewPrimary)
                                    )
                                    Box(
                                        Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(palette.previewAccent)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = palette.labelEs,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = palette.subtitleEs,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Tema activo",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showThemePaletteDialog = false }) { Text("Listo") }
            }
        )
    }

    if (showConnectivityStatusDialog) {
        val isOnline = uiState.isInternetConnected
        val isOfflineExempt = !uiState.requiresInternetForOperations
        val accentColor = when {
            isOnline -> RiskGreen
            isOfflineExempt -> RiskAmber
            else -> RiskRed
        }
        val containerColor = when {
            isOnline -> RiskGreenContainer
            isOfflineExempt -> RiskAmberContainer
            else -> RiskRedContainer
        }
        AlertDialog(
            onDismissRequest = { showConnectivityStatusDialog = false },
            modifier = Modifier.testTag("pos_connectivity_status_dialog"),
            icon = {
                Icon(
                    imageVector = if (isOnline) Icons.Default.Wifi else Icons.Default.WifiOff,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = {
                Text(
                    text = when {
                        isOnline -> "Conexión a Internet Activa"
                        isOfflineExempt -> "Modo Offline Autorizado"
                        else -> "Sin Conexión a Internet"
                    },
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = containerColor,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Estado: ${if (isOnline) "Conectado (${uiState.connectivityTransport})" else "Desconectado"}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = accentColor
                            )
                            Text(
                                text = when {
                                    isOnline ->
                                        "La venta y eliminación de boletos están habilitadas en tiempo real."
                                    isOfflineExempt ->
                                        "Tu usuario es de tipo Offline autorizado, por lo que no aplica el bloqueo sin internet y puedes continuar vendiendo y eliminando boletos localmente."
                                    else ->
                                        "Se requiere conexión activa a internet para vender o eliminar boletos. Las operaciones permanecerán bloqueadas hasta restablecer la conexión y se notificó al Administrador en la bitácora de auditoría."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = DeepInkText
                            )
                        }
                    }
                    Surface(
                        color = if (uiState.isClockTamperedForActiveUser) RiskRedContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            val serverTimeSynced = uiState.serverClock.isSyncedWithServer
                            Text(
                                text = if (isOfflineExempt) {
                                    "Hora del Sistema: Reloj Local (Usuario Offline)"
                                } else {
                                    "Hora del Servidor en Línea: ${if (serverTimeSynced) "Sincronizada" else "Pendiente de verificación"}"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (uiState.isClockTamperedForActiveUser) RiskRed else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Zona horaria validada: ${uiState.authoritativeTimeZoneId}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (uiState.isClockTamperedForActiveUser) {
                                Text(
                                    text = "Se detectó alteración en la hora o zona horaria local. El evento fue reportado para auditoría en Administrador, Gerencia y Dueño.",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.refreshConnectivityNow()
                        showConnectivityStatusDialog = false
                    },
                    modifier = Modifier.testTag("pos_connectivity_dialog_verify_btn")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Verificar conexión")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConnectivityStatusDialog = false }) {
                    Text("Cerrar")
                }
            }
        )
    }
}
