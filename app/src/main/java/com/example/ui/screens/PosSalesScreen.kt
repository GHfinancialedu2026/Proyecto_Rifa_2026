package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.*
import com.example.data.repository.CartLineItem
import com.example.data.repository.DailyDrawRegistryBuilder
import com.example.data.repository.DrawLiveStatus
import com.example.data.repository.PaperRollConsumptionEngine
import com.example.data.repository.PosDraftRecoveryEngine
import com.example.data.repository.RecoveredPosDraft
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.RotatorAssignmentEngine
import com.example.data.repository.ServerClockState
import com.example.data.repository.SellerFinanzasEngine
import com.example.data.repository.SellerTicketsSearchEngine
import com.example.printing.ThermalPrinterManager
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import java.util.Locale
import java.util.TimeZone
import java.util.UUID


@Composable
fun PosSalesScreen(
    uiState: MainUiState,
    viewModel: MainViewModel,
    onSwitchToRotatorGestion: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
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
    var posViewingPrizeReturnInvoice by remember { mutableStateOf<ReclaimedPrizeReturnInvoiceEntity?>(null) }
    var posConfirmingPrizeReturnInvoice by remember { mutableStateOf<ReclaimedPrizeReturnInvoiceEntity?>(null) }

    // Authoritative live internet server clock ticker & locked timezone.
    // Rule: Draw finalization and shift-end matrix loading strictly validate verified internet server time,
    // NEVER relying on the local device clock.
    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val isPosSaleInFlight by viewModel.isPosSaleInFlight.collectAsStateWithLifecycle()
    var verifiedOnlineServerMillis by remember(uiState.serverClock) {
        mutableStateOf(uiState.serverClock.strictOnlineServerMillis())
    }
    var serverNowMillis by remember {
        mutableLongStateOf(uiState.serverClock.strictOnlineServerMillis() ?: uiState.serverClock.currentServerMillis())
    }
    LaunchedEffect(uiState.serverClock) {
        if (!uiState.serverClock.isSyncedWithServer) {
            viewModel.refreshServerTime()
        }
        var unsyncedTicks = 0
        while (true) {
            val strictOnline = uiState.serverClock.strictOnlineServerMillis()
            verifiedOnlineServerMillis = strictOnline
            serverNowMillis = strictOnline ?: uiState.serverClock.currentServerMillis()
            if (strictOnline == null) {
                unsyncedTicks++
                if (unsyncedTicks % 3 == 0) {
                    viewModel.refreshServerTime()
                }
            } else {
                unsyncedTicks = 0
            }
            // Coarse 5-second tick at screen level (1s countdown is isolated inside PosDrawCountdownPill)
            delay(5_000L)
        }
    }

    val drawsById = remember(uiState.scopedDraws) { uiState.scopedDraws.associateBy { it.id } }
    val todayDateKey = remember(serverNowMillis / 30_000L, effectiveTimeZone.id) {
        RotatorAssignmentEngine.dayKeyOf(serverNowMillis, effectiveTimeZone)
    }

    // General Rule Booth Resolution:
    // - SELLER: permanently assigned titular booth (BoothEntity.assignedSellerId)
    // - ROTATOR: ONLY booths with a live, non-expired manual assignment from the Administrator
    val resolvedBoothAndAssignment = remember(
        user,
        uiState.scopedBooths,
        uiState.rotatorBoothAssignments,
        drawsById,
        serverNowMillis / 5_000L,
        effectiveTimeZone.id
    ) {
        RotatorAssignmentEngine.resolveActiveBoothForUser(
            user = user,
            tenantBooths = uiState.scopedBooths,
            assignments = uiState.rotatorBoothAssignments,
            drawsById = drawsById,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
    }
    val myBooth = resolvedBoothAndAssignment.first
    val activeRotatorAssignment = resolvedBoothAndAssignment.second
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

    val drawAuthById = remember(
        user,
        myBooth,
        permittedDraws,
        todayDateKey,
        uiState.scopedBooths,
        uiState.rotatorBoothAssignments,
        drawsById,
        serverNowMillis / 5_000L,
        effectiveTimeZone.id
    ) {
        permittedDraws.associate { d ->
            d.id to RotatorAssignmentEngine.authorizeUserSale(
                user = user,
                preferredBooth = myBooth,
                draw = d,
                targetDateKey = todayDateKey,
                tenantBooths = uiState.scopedBooths,
                assignments = uiState.rotatorBoothAssignments,
                drawsById = drawsById,
                serverNowMillis = serverNowMillis,
                timeZone = effectiveTimeZone
            )
        }
    }

    val sellerCoveredAssignmentsToday = remember(
        user,
        myBooth,
        uiState.rotatorBoothAssignments,
        drawsById,
        todayDateKey,
        serverNowMillis / 5_000L,
        effectiveTimeZone.id
    ) {
        if (user.roleEnum != UserRole.SELLER || myBooth == null) emptyList()
        else uiState.rotatorBoothAssignments.filter { a ->
            a.boothId == myBooth.id &&
                a.isActiveStatus &&
                todayDateKey >= a.startDateKey &&
                todayDateKey <= a.endDateKey &&
                !RotatorAssignmentEngine.isAssignmentExpired(
                    assignment = a,
                    drawsById = drawsById,
                    boothPermittedDrawIds = myBooth.permittedDrawIds,
                    serverNowMillis = serverNowMillis,
                    timeZone = effectiveTimeZone
                )
        }
    }

    val activeRotatorSellerLock = remember(
        user,
        myBooth,
        uiState.rotatorBoothAssignments,
        uiState.scopedDraws,
        serverNowMillis / 5_000L,
        effectiveTimeZone.id
    ) {
        RotatorAssignmentEngine.findBlockingRotatorAssignmentForSellerNow(
            seller = user,
            booth = myBooth,
            assignments = uiState.rotatorBoothAssignments,
            draws = uiState.scopedDraws,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
    }

    // Automatic Shift-End Verification, Archiving & Rotator Expiration Reversion:
    // Strictly requires verified internet server time (never local device clock) to finalize draws.
    // Deliberately excludes uiState.tickets.size so adding numbers to a POS cart never triggers full-DB syncs.
    val finishedDrawSyncKey = remember(
        user.id,
        myBooth?.id,
        uiState.scopedDraws,
        uiState.rotatorBoothAssignments.size,
        verifiedOnlineServerMillis?.div(15_000L),
        effectiveTimeZone.id
    ) {
        val onlineNow = verifiedOnlineServerMillis
        val finishedSignature = uiState.scopedDraws
            .filter { draw ->
                draw.isClosed ||
                    draw.isAutoBlocked ||
                    draw.winningNumber != null ||
                    (onlineNow != null && !RestrictedNumberValidator.isDrawSellingOpen(draw, onlineNow, effectiveTimeZone))
            }
            .joinToString(",") { "${it.id}:${it.winningNumber.orEmpty()}:${it.isClosed}:${it.isAutoBlocked}" }
        "${user.id}|${myBooth?.id.orEmpty()}|${onlineNow != null}|${uiState.rotatorBoothAssignments.size}|$finishedSignature"
    }
    LaunchedEffect(finishedDrawSyncKey) {
        if (verifiedOnlineServerMillis != null) {
            viewModel.syncFinishedDrawRecords()
            viewModel.syncRotatorAssignmentsLifecycle()
        }
    }

    val authorizedPermittedDraws = remember(permittedDraws, drawAuthById) {
        permittedDraws.filter { drawAuthById[it.id]?.authorized == true }
    }
    val nearestActiveDraw = remember(authorizedPermittedDraws, uiState.serverClock, verifiedOnlineServerMillis, effectiveTimeZone.id) {
        RestrictedNumberValidator.selectNearestClosingActiveDrawByServerClock(authorizedPermittedDraws, uiState.serverClock)
    }

    // Automatically select the active authorized draw whose closing time is closest to expiring once a booth is assigned,
    // without losing the seller's active selection when the list refreshes.
    var selectedDrawId by remember(user.id, myBooth?.id) {
        mutableStateOf(
            RestrictedNumberValidator.selectNearestClosingActiveDrawByServerClock(
                authorizedPermittedDraws,
                uiState.serverClock
            )?.id ?: ""
        )
    }
    val selectedDraw = permittedDraws.firstOrNull { it.id == selectedDrawId }
    val selectedDrawAuth = selectedDraw?.let { drawAuthById[it.id] }

    // Automatic Shift-End Sales Matrix Popup is hosted globally in GlobalSellerShiftFinishedMatrixHost
    // (MainActivity.kt) so it triggers automatically over ANY screen, POS sub-tab, or open modal.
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
        RestrictedNumberValidator.computeDrawLiveStatusWithServerClock(it, uiState.serverClock)
    } ?: DrawLiveStatus.CLOSED
    val isSelectedDrawOpen = isBoothActive &&
        selectedDraw != null &&
        selectedDrawStatus != DrawLiveStatus.CLOSED &&
        (selectedDrawAuth?.authorized == true)

    val rulesMap = remember(uiState.scopedNumberRules, selectedDraw) {
        if (selectedDraw == null) emptyMap()
        else uiState.scopedNumberRules.filter { it.drawId == selectedDraw.id }.associateBy { it.number }
    }
    val restrictedList = remember(rulesMap) {
        rulesMap.values.filter { it.isRestricted }.map { it.number }.sorted()
    }

    // Quick Sale, Integrated Numeric Keypad & Voice Entry State
    var quickModeLockAmount by remember { mutableStateOf(true) }
    var quickModeRangeEnabled by remember { mutableStateOf(false) }
    var activeKeypadField by remember { mutableStateOf(PosKeypadField.NUMBER) }
    var numberInput by remember { mutableStateOf("") } // 2 digits by default; supports range "00-99" when quickModeRangeEnabled = true
    var amountInput by remember { mutableStateOf("10") }
    var saleDenialDialogTitle by remember { mutableStateOf("Venta Denegada") }
    var saleDenialDialogMessage by remember { mutableStateOf<String?>(null) }
    val showSaleDenialPopup: (String, String) -> Unit = { title, message ->
        saleDenialDialogTitle = title
        saleDenialDialogMessage = message
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    // Optional Customer + Loyalty + Multi-Currency State
    var selectedCustomerId by remember { mutableStateOf<String?>(null) }
    val selectedCustomer = uiState.scopedCustomers.firstOrNull { it.id == selectedCustomerId }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var selectedPayment by remember { mutableStateOf(PaymentMethod.CASH) }
    val officialCurrency = CurrencyCode.NIO
    var redeemLoyaltyFree by remember { mutableStateOf(false) }
    var activeDraftFolioUuid by remember(user.id, myBooth?.id) {
        mutableStateOf(UUID.randomUUID().toString())
    }
    val manuallyDiscardedDraftFolios = remember(user.id, myBooth?.id) {
        mutableStateListOf<String>()
    }
    var recoveredDraftInfo by remember(user.id, myBooth?.id) {
        mutableStateOf<RecoveredPosDraft?>(null)
    }
    var isHydratingRecoveredDraft by remember(user.id, myBooth?.id) {
        mutableStateOf(false)
    }
    var printingUnprintedFolioUuid by remember { mutableStateOf<String?>(null) }
    val sellerActiveDraftTickets = remember(uiState.tickets, user.id) {
        uiState.tickets.filter { t ->
            t.isPosDraft && !t.isVoided && t.sellerId == user.id
        }
    }
    val sellerFinalizedFolioUuids = remember(uiState.tickets, user.id) {
        uiState.tickets
            .asSequence()
            .filter { t -> !t.isPosDraft && t.sellerId == user.id && t.ticketFolioUuid.isNotBlank() }
            .map { it.ticketFolioUuid }
            .toSet()
    }
    val activeDraftRows = remember(sellerActiveDraftTickets, activeDraftFolioUuid, selectedDraw?.id) {
        val drawId = selectedDraw?.id ?: return@remember emptyList()
        sellerActiveDraftTickets
            .filter { t ->
                t.ticketFolioUuid == activeDraftFolioUuid && t.drawId == drawId
            }
            .sortedBy { it.createdAt }
    }
    val cart = remember(activeDraftRows) {
        activeDraftRows.map { CartLineItem(number = it.number, amount = it.amount) }
    }

    // Automatically recover an interrupted, unfinalized POS sale persisted in Room when the seller reopens the app.
    // Scoped strictly to sellerActiveDraftTickets so historical finalized tickets are never scanned on Main thread.
    LaunchedEffect(
        user.id,
        myBooth?.id,
        sellerActiveDraftTickets,
        sellerFinalizedFolioUuids,
        isPosSaleInFlight,
        permittedDraws,
        drawAuthById,
        hasAssignedBooth,
        isBoothActive,
        todayDateKey,
        effectiveTimeZone.id
    ) {
        val boothId = myBooth?.id ?: return@LaunchedEffect
        if (!hasAssignedBooth || !isBoothActive || permittedDraws.isEmpty()) return@LaunchedEffect
        if (isPosSaleInFlight) return@LaunchedEffect
        if (sellerActiveDraftTickets.isEmpty()) {
            val activeRecovered = recoveredDraftInfo
            if (activeRecovered != null) {
                if (activeDraftFolioUuid == activeRecovered.folioUuid) {
                    activeDraftFolioUuid = UUID.randomUUID().toString()
                }
                recoveredDraftInfo = null
            }
            if (activeDraftFolioUuid in sellerFinalizedFolioUuids) {
                activeDraftFolioUuid = UUID.randomUUID().toString()
            }
            return@LaunchedEffect
        }

        val openAuthorizedDrawIds = permittedDraws
            .filter { draw ->
                drawAuthById[draw.id]?.authorized == true &&
                    RestrictedNumberValidator.isDrawSellingOpen(draw, serverNowMillis, effectiveTimeZone)
            }
            .map { it.id }
            .toSet()

        val result = PosDraftRecoveryEngine.resolve(
            tickets = sellerActiveDraftTickets,
            sellerId = user.id,
            boothId = boothId,
            todayDateKey = todayDateKey,
            openAuthorizedDrawIds = openAuthorizedDrawIds,
            timeZone = effectiveTimeZone,
            ignoredFolios = manuallyDiscardedDraftFolios.toSet() + sellerFinalizedFolioUuids
        )

        if (result.expiredDraftFolios.isNotEmpty()) {
            result.expiredDraftFolios.forEach { expiredFolio ->
                if (expiredFolio !in manuallyDiscardedDraftFolios) {
                    manuallyDiscardedDraftFolios.add(expiredFolio)
                }
                viewModel.discardPosDraftFolio(expiredFolio)
            }
            if (result.expiredTodayDrawIds.isNotEmpty()) {
                android.widget.Toast.makeText(
                    context,
                    "Se descartó una venta inconclusa porque el sorteo ya superó su hora de cierre.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }

        val draft = result.recoverableDraft
        if (draft != null && activeDraftRows.isEmpty() && draft.folioUuid != activeDraftFolioUuid) {
            isHydratingRecoveredDraft = true
            try {
                activeDraftFolioUuid = draft.folioUuid
                selectedDrawId = draft.drawId
                val restoredCustomerId = draft.customerId?.takeIf { cid ->
                    uiState.scopedCustomers.any { it.id == cid }
                }
                val decryptedName = viewModel.decryptField(draft.customerNameEnc).trim()
                val decryptedPhone = viewModel.decryptField(draft.customerPhoneEnc).trim()
                selectedCustomerId = restoredCustomerId
                customerName = if (restoredCustomerId != null) {
                    ""
                } else {
                    decryptedName.takeUnless {
                        it.equals("Venta Anónima", ignoreCase = true) ||
                            it.equals("Cliente General", ignoreCase = true)
                    }.orEmpty()
                }
                customerPhone = if (restoredCustomerId != null) "" else decryptedPhone
                selectedPayment = draft.paymentMethod
                redeemLoyaltyFree = draft.isLoyaltyFreeTicket
                recoveredDraftInfo = draft
            } finally {
                isHydratingRecoveredDraft = false
            }
        } else {
            val activeRecovered = recoveredDraftInfo
            if (activeRecovered != null) {
                val stillExists = sellerActiveDraftTickets.any {
                    it.ticketFolioUuid == activeRecovered.folioUuid
                } && activeRecovered.folioUuid !in sellerFinalizedFolioUuids
                if (!stillExists) {
                    if (activeDraftFolioUuid == activeRecovered.folioUuid) {
                        activeDraftFolioUuid = UUID.randomUUID().toString()
                    }
                    recoveredDraftInfo = null
                }
            }
            if (activeDraftFolioUuid in sellerFinalizedFolioUuids) {
                activeDraftFolioUuid = UUID.randomUUID().toString()
            }
        }
    }

    // Persist checkout metadata (customer, WhatsApp, payment method, loyalty toggle) on active draft lines
    LaunchedEffect(
        activeDraftFolioUuid,
        activeDraftRows.isNotEmpty(),
        selectedCustomerId,
        customerName,
        customerPhone,
        selectedPayment,
        redeemLoyaltyFree,
        isHydratingRecoveredDraft
    ) {
        if (activeDraftRows.isEmpty() || isHydratingRecoveredDraft) return@LaunchedEffect
        delay(350L)
        viewModel.syncPosDraftCheckoutMetadata(
            draftFolioUuid = activeDraftFolioUuid,
            customer = selectedCustomer,
            customerName = customerName,
            customerPhone = customerPhone,
            paymentMethod = selectedPayment,
            useLoyaltyFreeTicket = redeemLoyaltyFree
        )
    }

    // Clear unfinalized real-time draft & selection immediately if booth is unassigned, covered by rotator, or draw closes
    LaunchedEffect(hasAssignedBooth, isBoothActive, permittedDraws, drawAuthById, serverNowMillis, effectiveTimeZone.id, selectedDrawId) {
        if (!hasAssignedBooth || !isBoothActive) {
            if (activeDraftRows.isNotEmpty()) {
                manuallyDiscardedDraftFolios.add(activeDraftFolioUuid)
                viewModel.discardPosDraftFolio(activeDraftFolioUuid)
                activeDraftFolioUuid = UUID.randomUUID().toString()
                recoveredDraftInfo = null
            }
            if (selectedDrawId.isNotEmpty()) selectedDrawId = ""
            return@LaunchedEffect
        }
        val currentSelected = permittedDraws.firstOrNull { it.id == selectedDrawId }
        val isCurrentAuthorized = currentSelected != null && (drawAuthById[currentSelected.id]?.authorized == true)
        val isCurrentSelectable = currentSelected != null &&
            isCurrentAuthorized &&
            RestrictedNumberValidator.isDrawSellingOpen(currentSelected, serverNowMillis, effectiveTimeZone)
        if (!isCurrentSelectable) {
            val nextOpenId = nearestActiveDraw?.id.orEmpty()
            if (selectedDrawId != nextOpenId) {
                if (activeDraftRows.isNotEmpty() && currentSelected != null) {
                    val denialText = drawAuthById[currentSelected.id]?.denialReason
                        ?: "El sorteo ${currentSelected.name} (${currentSelected.cutoffTime}) superó su hora de cierre y fue deshabilitado."
                    showSaleDenialPopup(
                        if (!isCurrentAuthorized) "Turno No Autorizado" else "Sorteo Cerrado",
                        denialText
                    )
                    manuallyDiscardedDraftFolios.add(activeDraftFolioUuid)
                    viewModel.discardPosDraftFolio(activeDraftFolioUuid)
                    activeDraftFolioUuid = UUID.randomUUID().toString()
                    recoveredDraftInfo = null
                }
                selectedDrawId = nextOpenId
            }
        }
    }

    // Sub-tab auxiliary states
    var customerSearch by remember { mutableStateOf("") }
    var showNewCustomerDialog by remember { mutableStateOf(false) }
    var showThemePaletteDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showConnectivityStatusDialog by remember { mutableStateOf(false) }
    var showQrReplicateScanner by remember { mutableStateOf(false) }
    var showMultiDrawFutureSalesDialog by remember { mutableStateOf(false) }
    var showPrizeQrScanner by remember { mutableStateOf(false) }
    var prizeQrScannerError by remember { mutableStateOf<String?>(null) }
    var prizeQrInput by remember { mutableStateOf("") }
    var inquiryDateDays by remember { mutableIntStateOf(7) }
    var inquiryShiftDrawId by remember { mutableStateOf("") }
    var msgSearchQuery by remember { mutableStateOf("") }
    var msgCategoryFilter by remember { mutableStateOf<AdminMessageCategory?>(null) }
    var msgOnlyUnread by remember { mutableStateOf(false) }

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

    val regime = myBooth?.salesRegimeEnum ?: SalesRegime.CONDITIONAL
    val cartValidation = remember(cart, rulesMap, regime) {
        if (cart.isEmpty()) null
        else if (regime == SalesRegime.CONDITIONAL) RestrictedNumberValidator.validateCart(cart, rulesMap)
        else null
    }
    val highValueCompanionValidation = remember(cart) {
        if (cart.isEmpty()) null
        else RestrictedNumberValidator.validateHighValueCompanionRule(cart)
    }

    // Voice-Command Ticket Entry Launcher (Supports Bluetooth headsets & system mic)
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            val defaultAmt = amountInput.toDoubleOrNull()?.takeIf { it > 0.0 } ?: 10.0
            val parsed = RestrictedNumberValidator.parseVoiceTicketCommand(spoken, defaultAmt)
            if (parsed.isEmpty()) {
                showSaleDenialPopup(
                    "Venta Denegada",
                    "Voz '$spoken' no reconocida. Ejemplo: '15 con 20' o '10 al 15 con 5'."
                )
            } else if (selectedDraw == null) {
                showSaleDenialPopup(
                    "Venta Denegada",
                    "Seleccione un sorteo activo antes de agregar números."
                )
            } else {
                val targetDraftFolio = if (
                    activeDraftFolioUuid in manuallyDiscardedDraftFolios ||
                    activeDraftFolioUuid in sellerFinalizedFolioUuids
                ) {
                    UUID.randomUUID().toString().also { activeDraftFolioUuid = it }
                } else {
                    activeDraftFolioUuid
                }
                viewModel.addPosEntriesInRealTime(
                    draw = selectedDraw,
                    booth = myBooth,
                    draftFolioUuid = targetDraftFolio,
                    candidates = parsed,
                    customer = selectedCustomer,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    paymentMethod = selectedPayment,
                    onResult = { addResult ->
                        if (addResult.hasRejections) {
                            val addedPrefix = if (addResult.addedLines.isNotEmpty()) {
                                "Agregados y vendidos en tiempo real: ${addResult.addedLines.size}. No agregados:\n"
                            } else {
                                ""
                            }
                            showSaleDenialPopup(
                                "Venta Denegada",
                                addedPrefix + addResult.rejectionSummaryMessage.orEmpty()
                            )
                        } else {
                            android.widget.Toast.makeText(
                                context,
                                "Voz validada: '$spoken' (${addResult.addedLines.size} líneas).",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onError = { err ->
                        showSaleDenialPopup("Venta Denegada", err)
                    }
                )
            }
        }
    }

    val myPromos = remember(uiState.scopedPromotions, myBooth) {
        if (myBooth == null) emptyList()
        else uiState.scopedPromotions.filter { it.targetBoothId == myBooth.id && it.isActive }
    }
    val physicalPrintEffective = myBooth?.physicalPrintEnabled ?: true

    // Triple Rapid Swipe-Up Gesture State -> Exclusively Opens Personal Seller 00-99 Number Matrix by Draw
    // Strictly available ONLY on the Sales tab (posSubTab == 0) via 3 rapid consecutive upward flicks
    val isSalesScreen = posSubTab == 0
    val currentIsSalesScreen by rememberUpdatedState(isSalesScreen)
    val density = LocalDensity.current
    val swipeUpThresholdPx = with(density) { 64.dp.toPx() }
    val downwardResetThresholdPx = with(density) { 36.dp.toPx() }
    val maxFastSwipeDurationMs = 360L
    val doubleSwipeTracker = remember {
        DoubleSwipeUpTracker(
            requiredSwipes = 3,
            windowMs = 650L,
            totalSequenceWindowMs = 1500L,
            debounceMs = 70L
        )
    }
    var doubleSwipeCount by remember { mutableIntStateOf(0) }
    var showSellerMatrixSheet by remember { mutableStateOf(false) }
    val currentMatrixOpen by rememberUpdatedState(showSellerMatrixSheet)

    LaunchedEffect(posSubTab) {
        if (posSubTab != 0) {
            showSellerMatrixSheet = false
            doubleSwipeCount = 0
            doubleSwipeTracker.reset()
        }
    }

    LaunchedEffect(doubleSwipeCount) {
        if (doubleSwipeCount in 1..2) {
            delay(700L)
            doubleSwipeCount = 0
            doubleSwipeTracker.reset()
        }
    }

    val onSwipeUpGesture: () -> Unit = {
        if (currentIsSalesScreen && !currentMatrixOpen) {
            val result = doubleSwipeTracker.registerSwipeUp(System.currentTimeMillis())
            if (result.triggered) {
                doubleSwipeCount = 0
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                showSellerMatrixSheet = true
            } else {
                doubleSwipeCount = result.swipeCount
                if (result.swipeCount >= 2) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
            }
        }
    }
    val currentOnSwipeUpGesture by rememberUpdatedState(onSwipeUpGesture)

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
    val unprintedRawTickets = remember(uiState.tickets, uiState.activeTenantId, myBooth?.id, user.id) {
        val boothId = myBooth?.id
        uiState.tickets.filter { t ->
            t.tenantId == uiState.activeTenantId &&
                !t.isVoided &&
                !t.isPosDraft &&
                !t.originalPrinted &&
                (boothId.isNullOrBlank() || t.boothId == boothId || t.sellerId == user.id)
        }
    }
    val unprintedOriginalInvoices = remember(
        unprintedRawTickets,
        drawsById,
        uiState.booths,
        uiState.users,
        myBooth?.id,
        user.id
    ) {
        if (unprintedRawTickets.isEmpty()) return@remember emptyList()
        val boothsById = uiState.booths.associateBy { it.id }
        val usersById = uiState.users.associateBy { it.id }
        ThermalPrinterManager.buildUnprintedOriginalInvoices(
            tickets = unprintedRawTickets,
            drawsById = drawsById,
            boothsById = boothsById,
            usersById = usersById,
            filterBoothId = myBooth?.id,
            filterSellerId = user.id
        )
    }
    val unprintedCount = unprintedOriginalInvoices.size
    val unprintedPairs = remember(unprintedOriginalInvoices) {
        unprintedOriginalInvoices.map { it.folioUuid to it.createdAt }
    }
    val persistedUnprintedWatermark = remember(uiState.systemPrefs, user.id) {
        uiState.systemPrefs.silencedUnprintedAlertWatermarkForUser(user.id)
    }
    var sessionDismissedUnprintedWatermark by remember(user.id) {
        mutableStateOf(UnprintedAlertSilenceWatermark())
    }
    var showUnprintedSalesAlertDialog by remember(user.id) { mutableStateOf(false) }
    var dontShowUnprintedAgainChecked by remember(user.id) { mutableStateOf(false) }

    // Show pending unprinted invoices message ONCE on the Sales screen (posSubTab == 0),
    // respecting the user's "No volver a mostrar" choice until a brand-new unprinted invoice is generated.
    LaunchedEffect(
        posSubTab,
        unprintedPairs,
        persistedUnprintedWatermark,
        sessionDismissedUnprintedWatermark,
        uiState.sellerUnreadPriorityAdminMessages.size
    ) {
        if (unprintedPairs.isEmpty()) {
            showUnprintedSalesAlertDialog = false
        } else if (
            posSubTab == 0 &&
            !showUnprintedSalesAlertDialog &&
            uiState.sellerUnreadPriorityAdminMessages.isEmpty() &&
            persistedUnprintedWatermark.hasNewUnprintedInvoices(unprintedPairs) &&
            sessionDismissedUnprintedWatermark.hasNewUnprintedInvoices(unprintedPairs)
        ) {
            dontShowUnprintedAgainChecked = false
            showUnprintedSalesAlertDialog = true
        }
    }

    val canAccessFinanzas = remember(user.role, user.compensationType) {
        SellerFinanzasEngine.isFinanzasAvailableForUser(user)
    }
    LaunchedEffect(canAccessFinanzas, posSubTab) {
        if ((!canAccessFinanzas && posSubTab == 10) || posSubTab == 2 || posSubTab == 3) {
            posSubTab = 0
        }
    }

    val unreadAdminMessagesCount = uiState.sellerUnreadAdminMessagesCount
    val sellerMenuController = LocalMenuLayoutController.current
    val baseSellerNavItems = buildList {
        add(Triple(0, "Venta", Icons.Default.PointOfSale))
        add(
            Triple(
                13,
                "Mensajes",
                if (unreadAdminMessagesCount > 0) Icons.Default.MarkEmailUnread else Icons.Default.Forum
            )
        )
        add(Triple(6, "Ganadores", Icons.Default.EmojiEvents))
        add(Triple(4, "Sorteos", Icons.Default.ConfirmationNumber))
        add(Triple(5, "Tickets", Icons.Default.ReceiptLong))
        add(Triple(8, "No Impresas", Icons.Default.PrintDisabled))
        add(Triple(9, "Caja", Icons.Default.AccountBalanceWallet))
        if (canAccessFinanzas) {
            add(Triple(10, "Finanzas", Icons.Default.AccountBalance))
        }
        if (user.roleEnum == UserRole.SELLER) {
            add(Triple(12, "Rotador", Icons.Default.SwapHoriz))
        }
        add(Triple(1, "Clientes", Icons.Default.People))
        add(Triple(11, "Promociones", Icons.Default.LocalOffer))
        add(Triple(7, "Impresora", Icons.Default.Print))
    }
    val sellerSavedOrder = sellerMenuController.layout.submenuOrders["seller_pos"].orEmpty()
    val sellerNavItems = remember(baseSellerNavItems, sellerSavedOrder) {
        applyCustomOrder(baseSellerNavItems, sellerSavedOrder) { it.first.toString() }
    }
    val activeSectionItem = sellerNavItems.firstOrNull { it.first == posSubTab }
    val activeSectionLabel = activeSectionItem?.second ?: "Venta"
    val activeSectionIcon = activeSectionItem?.third ?: Icons.Default.PointOfSale

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Top Colored Header Panel: Top-Left Dropdown Navigation Menu + Booth Name + Assigned Admin + Connectivity, Theme & Logout Icons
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
                                modifier = Modifier.size(40.dp),
                                contentAlignment = Alignment.Center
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
                                if (unreadAdminMessagesCount > 0) {
                                    Surface(
                                        color = RiskRed,
                                        shape = CircleShape,
                                        border = BorderStroke(1.5.dp, MidnightNavy),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .testTag("pos_nav_menu_unread_msg_badge")
                                    ) {
                                        Text(
                                            text = if (unreadAdminMessagesCount > 9) "9+" else "$unreadAdminMessagesCount",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 0.dp)
                                        )
                                    }
                                }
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
                                    text = "Sesión activa",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider()
                            val navTags = mapOf(
                                0 to "pos_tab_sell",
                                13 to "pos_tab_messages",
                                6 to "pos_tab_winners",
                                4 to "pos_tab_draws",
                                5 to "pos_tab_tickets",
                                8 to "pos_tab_unprinted",
                                9 to "pos_tab_caja",
                                10 to "pos_tab_finanzas",
                                12 to "pos_tab_rotator",
                                1 to "pos_tab_customers",
                                11 to "pos_tab_promotions",
                                7 to "pos_tab_printer"
                            )
                            val sellerItemsByKey = remember(sellerNavItems) {
                                sellerNavItems.associateBy { it.first.toString() }
                            }
                            val sellerBaseKeys = remember(sellerNavItems) {
                                sellerNavItems.map { it.first.toString() }
                            }
                            val sellerLabelsByKey = remember(sellerNavItems) {
                                sellerNavItems.associate { it.first.toString() to it.second }
                            }
                            val sellerMenuDragState = rememberMenuBarDragState(
                                keys = sellerBaseKeys,
                                labels = sellerLabelsByKey,
                                isHorizontal = false,
                                currentDock = MenuDockPosition.LEFT,
                                allowDockRelocation = false,
                                barTitle = "Menú Vendedor",
                                onReorder = { newOrder ->
                                    sellerMenuController.onReorderSubmenu("seller_pos", newOrder)
                                },
                                onRelocateDock = {},
                                onBannerChanged = {}
                            )
                            val displayedSellerNavItems = remember(
                                sellerMenuDragState.draggingKey,
                                sellerMenuDragState.workingKeys,
                                sellerItemsByKey,
                                sellerNavItems
                            ) {
                                if (sellerMenuDragState.isDragging && sellerMenuDragState.workingKeys.isNotEmpty()) {
                                    sellerMenuDragState.workingKeys.mapNotNull { sellerItemsByKey[it] }
                                } else {
                                    sellerNavItems
                                }
                            }
                            Column(
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        sellerMenuDragState.updateContentContainerCoords(coords)
                                    }
                                    .pointerInput(sellerMenuDragState) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = { localOffset ->
                                                sellerMenuDragState.onDragStart(localOffset, haptic)
                                            },
                                            onDragEnd = { sellerMenuDragState.onDragEnd() },
                                            onDragCancel = { sellerMenuDragState.onDragCancel() },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                sellerMenuDragState.onDrag(dragAmount, haptic)
                                            }
                                        )
                                    }
                            ) {
                                displayedSellerNavItems.forEach { (tabIdx, label, icon) ->
                                    val itemKey = tabIdx.toString()
                                    key(itemKey) {
                                        val isCurrent = posSubTab == tabIdx
                                        val isBeingDragged = sellerMenuDragState.draggingKey == itemKey
                                        val dragScale by animateFloatAsState(
                                            targetValue = if (isBeingDragged) 1.04f else 1f,
                                            animationSpec = spring(stiffness = 500f),
                                            label = "seller_menu_drag_scale"
                                        )
                                        val dragTranslation = sellerMenuDragState.visualTranslationFor(itemKey)
                                        val activeContentColor = MaterialTheme.colorScheme.onPrimary
                                        Box(
                                            modifier = Modifier
                                                .zIndex(if (isBeingDragged) 20f else 0f)
                                                .onGloballyPositioned { coords ->
                                                    sellerMenuDragState.updateItemSlotBounds(itemKey, coords)
                                                }
                                                .graphicsLayer {
                                                    scaleX = dragScale
                                                    scaleY = dragScale
                                                    translationY = dragTranslation.y
                                                    shadowElevation = if (isBeingDragged) 10.dp.toPx() else 0f
                                                    alpha = if (sellerMenuDragState.isDragging && !isBeingDragged) 0.72f else 1f
                                                }
                                        ) {
                                            DropdownMenuItem(
                                                text = {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Text(
                                                            text = label,
                                                            fontWeight = if (isCurrent || isBeingDragged) FontWeight.ExtraBold else FontWeight.Medium,
                                                            color = if (isCurrent) activeContentColor else MaterialTheme.colorScheme.onSurface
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
                                                        if (tabIdx == 9 && (
                                                                uiState.pendingSellerCollectionInvoices.isNotEmpty() ||
                                                                uiState.unacknowledgedSellerConfirmedInvoices.isNotEmpty() ||
                                                                uiState.pendingSellerPrizeReturnInvoices.isNotEmpty()
                                                            )
                                                        ) {
                                                            val cajaNoticeCount =
                                                                uiState.pendingSellerCollectionInvoices.size +
                                                                uiState.unacknowledgedSellerConfirmedInvoices.size +
                                                                uiState.pendingSellerPrizeReturnInvoices.size
                                                            Surface(
                                                                color = if (
                                                                    uiState.unacknowledgedSellerConfirmedInvoices.isNotEmpty() ||
                                                                    uiState.pendingSellerPrizeReturnInvoices.isNotEmpty()
                                                                ) RiskGreen else RiskAmber,
                                                                shape = RoundedCornerShape(10.dp)
                                                            ) {
                                                                Text(
                                                                    text = "$cajaNoticeCount",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = Color.White,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                                )
                                                            }
                                                        }
                                                        if (tabIdx == 13 && unreadAdminMessagesCount > 0) {
                                                            Surface(
                                                                color = RiskRed,
                                                                shape = RoundedCornerShape(10.dp)
                                                            ) {
                                                                Text(
                                                                    text = "$unreadAdminMessagesCount",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = Color.White,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                                                )
                                                            }
                                                        }
                                                        if (tabIdx == 11 && myPromos.isNotEmpty()) {
                                                            Surface(
                                                                color = BurnishedGold,
                                                                shape = RoundedCornerShape(10.dp)
                                                            ) {
                                                                Text(
                                                                    text = "${myPromos.size}",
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
                                                            isCurrent -> activeContentColor
                                                            tabIdx == 8 && unprintedCount > 0 -> RiskRed
                                                            tabIdx == 13 && unreadAdminMessagesCount > 0 -> RiskRed
                                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                        }
                                                    )
                                                },
                                                trailingIcon = if (isCurrent) {
                                                    {
                                                        Icon(
                                                            imageVector = Icons.Default.Check,
                                                            contentDescription = "Sección actual",
                                                            tint = activeContentColor,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                } else null,
                                                onClick = {
                                                    if (!sellerMenuDragState.shouldIgnoreClick()) {
                                                        posSubTab = tabIdx
                                                        navMenuExpanded = false
                                                    }
                                                },
                                                modifier = Modifier
                                                    .then(
                                                        when {
                                                            isCurrent -> Modifier.background(MaterialTheme.colorScheme.primary)
                                                            isBeingDragged -> Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                                                            else -> Modifier
                                                        }
                                                    )
                                                    .testTag(navTags[tabIdx] ?: "pos_tab_$tabIdx")
                                            )
                                        }
                                    }
                                }
                            }
                            if (user.roleEnum.isStandardSeller) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Cambiar Mi Contraseña",
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = ImperialTeal
                                        )
                                    },
                                    onClick = {
                                        navMenuExpanded = false
                                        showChangePasswordDialog = true
                                    },
                                    modifier = Modifier.testTag("pos_nav_change_password_item")
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Ver Matrices",
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.GridView,
                                        contentDescription = null,
                                        tint = ImperialTeal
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
                            HorizontalDivider()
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
                            // Active Highlighted Menu Pill + Assigned Raffle Name Row
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    color = BurnishedGold,
                                    shape = RoundedCornerShape(7.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.testTag("pos_header_active_menu_badge")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    ) {
                                        Icon(
                                            imageVector = activeSectionIcon,
                                            contentDescription = null,
                                            tint = DeepInkText,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = activeSectionLabel.uppercase(),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = 0.4.sp
                                            ),
                                            color = DeepInkText,
                                            maxLines = 1
                                        )
                                    }
                                }
                                if (onSwitchToRotatorGestion != null) {
                                    Surface(
                                        color = Color.White.copy(alpha = 0.22f),
                                        shape = RoundedCornerShape(7.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(7.dp))
                                            .clickable(onClick = onSwitchToRotatorGestion)
                                            .testTag("pos_header_switch_rotator_gestion_btn")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ManageAccounts,
                                                contentDescription = "Ir a Gestión del Rotador",
                                                tint = Color.White,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "GESTIÓN",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold
                                                ),
                                                color = Color.White,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.weight(1f, fill = false)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ConfirmationNumber,
                                        contentDescription = null,
                                        tint = AdminIntTealLight,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Text(
                                        text = assignedRaffleName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = AdminIntTealLight,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("pos_header_raffle_name")
                                    )
                                }
                            }
                            // Booth Name Row (without Booth ID code)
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
                                if (myBooth != null && user.roleEnum == UserRole.ROTATOR && activeRotatorAssignment != null) {
                                    Surface(
                                        color = RiskAmber.copy(alpha = 0.28f),
                                        shape = RoundedCornerShape(4.dp),
                                        border = BorderStroke(0.75.dp, BurnishedGoldLight)
                                    ) {
                                        Text(
                                            text = "ROTADOR",
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = BurnishedGoldLight,
                                            fontWeight = FontWeight.ExtraBold,
                                            maxLines = 1,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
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
            val alertHeader = notificationHeaderColor(SystemNotificationKind.ALERT)
            val onAlertHeader = panelHeaderContentColor(alertHeader)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(alertHeader)
                    .padding(vertical = 6.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.global_paused_banner),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = onAlertHeader
                )
            }
        }

        // Priority Admin Orientation / Message Banner (pinned at top when Seller has unread Admin messages)
        val latestUnreadAdminMsg = remember(uiState.sellerAdminMessagesHistory, user.id) {
            uiState.sellerAdminMessagesHistory.firstOrNull { !it.isAcknowledgedBy(user.id) }
        }
        if (latestUnreadAdminMsg != null && posSubTab != 13) {
            val catColor = adminMessageCategoryColor(latestUnreadAdminMsg.categoryEnum)
            Surface(
                color = catColor.copy(alpha = 0.09f),
                border = BorderStroke(1.8.dp, catColor),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("seller_unread_admin_message_banner")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(catColor)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = adminMessageCategoryIcon(latestUnreadAdminMsg.categoryEnum),
                                contentDescription = "Mensaje del administrador sin leer",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "MENSAJE DEL ADMIN • ${latestUnreadAdminMsg.categoryEnum.labelEs.uppercase()}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (unreadAdminMessagesCount > 1) {
                            Surface(color = Color.White.copy(alpha = 0.22f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "+${unreadAdminMessagesCount - 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = latestUnreadAdminMsg.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = latestUnreadAdminMsg.body,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { posSubTab = 13 },
                            colors = ButtonDefaults.buttonColors(containerColor = catColor, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("seller_unread_admin_msg_open_btn")
                        ) {
                            Text("Ver", fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }

        // Priority Message Banner for Seller when Admin confirms their paid invoice ("Pago Recibido" -> Green confirmation)
        val priorityConfirmedForSeller = uiState.unacknowledgedSellerConfirmedInvoices.firstOrNull()
        if (priorityConfirmedForSeller != null && posSubTab != 9) {
            val confirmHeader = notificationHeaderColor(SystemNotificationKind.CONFIRMATION_SUCCESS)
            val onConfirmHeader = panelHeaderContentColor(confirmHeader)
            Surface(
                color = notificationBodyTintColor(SystemNotificationKind.CONFIRMATION_SUCCESS),
                border = BorderStroke(1.8.dp, confirmHeader),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("seller_priority_payment_confirmed_banner")
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(confirmHeader)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MarkEmailRead,
                                contentDescription = "Mensaje de prioridad pago confirmado",
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "MENSAJE DE PRIORIDAD • PAGO CONFIRMADO",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (uiState.unacknowledgedSellerConfirmedInvoices.size > 1) {
                            Surface(color = Color.White.copy(alpha = 0.22f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "+${uiState.unacknowledgedSellerConfirmedInvoices.size - 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Tu factura ${priorityConfirmedForSeller.invoiceFolio} (${formatMoney(priorityConfirmedForSeller.finalPayableAmount)}) ya fue confirmada por ${priorityConfirmedForSeller.adminConfirmedByName.ifBlank { priorityConfirmedForSeller.adminName }}.",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = DeepInkText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(
                                onClick = { posSubTab = 9 },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                border = BorderStroke(1.2.dp, RiskGreen),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("seller_priority_confirmed_open_caja_btn")
                            ) {
                                Text("Caja", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = RiskGreen)
                            }
                            Button(
                                onClick = { viewModel.acknowledgeSellerConfirmedInvoice(priorityConfirmedForSeller.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .testTag("seller_priority_confirmed_dismiss_btn")
                            ) {
                                Text("OK", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }

        val myBoothPaperStatus = remember(myBooth?.id, myBooth?.name, uiState.scopedBoothPaperRollConfigs, uiState.scopedPaperRollConsumptionLogs) {
            myBooth?.let { b ->
                val cfg = uiState.scopedBoothPaperRollConfigs.firstOrNull { it.boothId == b.id }
                if (cfg != null) {
                    PaperRollConsumptionEngine.computeBoothPaperStatus(
                        boothId = b.id,
                        boothName = b.name,
                        config = cfg,
                        logs = uiState.scopedPaperRollConsumptionLogs
                    )
                } else null
            }
        }
        if (myBoothPaperStatus != null && myBoothPaperStatus.isAtOrBelowMinimum && posSubTab != 7) {
            val alertHeader = notificationHeaderColor(SystemNotificationKind.ALERT)
            val onAlertHeader = panelHeaderContentColor(alertHeader)
            Surface(
                onClick = { posSubTab = 7 },
                color = alertHeader,
                border = BorderStroke(1.2.dp, alertHeader),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pos_low_paper_emergency_strip")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = "Alerta de rollos de papel",
                        tint = onAlertHeader,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (myBoothPaperStatus.isDepleted) {
                            "Rollo agotado (0 cm) • Emergencia enviada al Administrador (ventas activas)"
                        } else {
                            "Papel mínimo (${"%.2f".format(myBoothPaperStatus.remainingRolls)} rollos) • Alerta enviada al Administrador"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = onAlertHeader,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (uiState.pendingSellerCollectionInvoices.isNotEmpty() && posSubTab != 9) {
            val firstInv = uiState.pendingSellerCollectionInvoices.first()
            val blinkTransition = rememberInfiniteTransition(label = "seller_pending_invoice_strip_blink")
            val noticeHeader by blinkTransition.animateColor(
                initialValue = Color(0xFFFF3D00),
                targetValue = Color(0xFFBF360C),
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 500, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "seller_pending_invoice_strip_color"
            )
            val onNoticeHeader = Color.White
            Surface(
                onClick = { posSubTab = 9 },
                color = noticeHeader,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pos_pending_collection_invoice_strip")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Factura de cobro pendiente en Caja",
                        tint = onNoticeHeader,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (firstInv.isNegativeBalance) {
                            "Factura ${firstInv.invoiceFolio} en C$ 0 (Saldo negativo cubierto) • Ir a Caja"
                        } else {
                            "Nueva factura de cobro ${firstInv.invoiceFolio} (${formatMoney(firstInv.finalPayableAmount)}) • Toca para pagar en Caja"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = onNoticeHeader,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (uiState.pendingSellerPrizeReturnInvoices.isNotEmpty() && posSubTab != 9) {
            SellerPendingPrizeReturnBanner(
                pendingReturnInvoices = uiState.pendingSellerPrizeReturnInvoices,
                onGoToCajaToConfirm = { posSubTab = 9 },
                onInspectFirstInvoice = { posViewingPrizeReturnInvoice = it },
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        if (uiState.isBlockedByNoInternet) {
            val alertHeader = notificationHeaderColor(SystemNotificationKind.ALERT)
            val onAlertHeader = panelHeaderContentColor(alertHeader)
            Surface(
                color = alertHeader,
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
                        tint = onAlertHeader,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.internet_offline_block_banner),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = onAlertHeader,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = onAlertHeader.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .clickable { viewModel.refreshConnectivityNow() }
                            .testTag("pos_no_internet_retry_btn")
                    ) {
                        Text(
                            text = "Verificar",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = onAlertHeader,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        if (uiState.isClockTamperedForActiveUser) {
            val alertHeader = notificationHeaderColor(SystemNotificationKind.ALERT)
            val onAlertHeader = panelHeaderContentColor(alertHeader)
            Surface(
                color = alertHeader,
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
                        tint = onAlertHeader,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.clock_tamper_warning_banner),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = onAlertHeader,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(swipeUpThresholdPx, downwardResetThresholdPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial
                        )
                        if (!currentIsSalesScreen || currentMatrixOpen) return@awaitEachGesture
                        val pointerId = down.id
                        val startPos = down.position
                        val downTimeMs = down.uptimeMillis
                        var firedThisGesture = false
                        var cancelledByDownward = false

                        while (true) {
                            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                            if (!change.pressed) break

                            val dx = change.position.x - startPos.x
                            val dy = change.position.y - startPos.y
                            val elapsedMs = change.uptimeMillis - downTimeMs

                            if (dy >= downwardResetThresholdPx && dy > abs(dx)) {
                                cancelledByDownward = true
                                if (doubleSwipeCount > 0) {
                                    doubleSwipeCount = 0
                                    doubleSwipeTracker.reset()
                                }
                            }

                            if (!firedThisGesture &&
                                !cancelledByDownward &&
                                elapsedMs <= maxFastSwipeDurationMs &&
                                -dy >= swipeUpThresholdPx &&
                                -dy >= abs(dx) * 1.35f
                            ) {
                                firedThisGesture = true
                                currentOnSwipeUpGesture()
                            }
                        }
                    }
                }
                .testTag("pos_sales_gesture_container")
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = if (isSalesScreen) 8.dp else 12.dp,
                    end = 16.dp,
                    bottom = navBarBottomPadding + 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(if (isSalesScreen) 8.dp else 12.dp)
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
                                    text = when {
                                        !hasAssignedBooth && user.roleEnum == UserRole.ROTATOR -> "Sin Asignación de Rotador Vigente"
                                        !hasAssignedBooth -> "Acceso a Ventas Denegado"
                                        else -> "Puesto Suspendido"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = RiskRed
                                )
                                Text(
                                    text = when {
                                        !hasAssignedBooth && user.roleEnum == UserRole.ROTATOR ->
                                            "Regla General: Como Rotador/Suplente (${user.fullName}) solo puedes crear ventas en un puesto cuando tu Administrador te asigne manualmente para sorteos y fechas específicos."
                                        !hasAssignedBooth ->
                                            "Tu cuenta de ${user.roleEnum.labelEs} (${user.fullName}) no tiene un puesto de venta asignado, por lo que no puedes vender en ningún sorteo."
                                        else ->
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
                                                text = when {
                                                    !hasAssignedBooth && user.roleEnum == UserRole.ROTATOR ->
                                                        "Solicita a $assignedAdminName que te asigne temporalmente a un puesto (Puestos → Rotador) indicando sorteo(s) y fechas. Al vencer la vigencia el puesto regresará automáticamente al vendedor titular."
                                                    !hasAssignedBooth ->
                                                        "Solicita a $assignedAdminName que te asigne un puesto de venta. En cuanto se te asigne, la opción de vender se habilitará automáticamente."
                                                    else ->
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
                                            text = if (user.roleEnum == UserRole.ROTATOR) {
                                                "Esperando asignación manual del Administrador"
                                            } else {
                                                "Esperando asignación de puesto (habilitación automática)"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (activeRotatorSellerLock != null) {
                    item(key = "pos_rotator_active_seller_lock_card") {
                        val asg = activeRotatorSellerLock.assignment
                        val activeDraw = activeRotatorSellerLock.activeDraw
                        val vigencia = RotatorAssignmentEngine.formatVigenciaRange(asg.startDateKey, asg.endDateKey)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = RiskRedContainer.copy(alpha = 0.55f)),
                            border = BorderStroke(1.5.dp, RiskRed.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp)
                                .testTag("pos_rotator_active_seller_lock_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(RiskRed.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Block,
                                        contentDescription = null,
                                        tint = RiskRed,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                                Text(
                                    text = "Venta y Eliminación Bloqueadas por Rotador Activo",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = activeRotatorSellerLock.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.3f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "Rotador en turno: ${asg.rotatorName}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Puesto: ${myBooth?.name.orEmpty()} • Sorteo activo: ${activeDraw.name} (cierre ${activeDraw.cutoffTime})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "Vigencia asignada: $vigencia • Cobertura: ${if (asg.allDraws) "Todos los sorteos" else asg.targetDrawNames.ifBlank { "Sorteo(s) asignados" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Button(
                                    onClick = { posSubTab = 12 },
                                    colors = ButtonDefaults.buttonColors(containerColor = MidnightNavy),
                                    modifier = Modifier.testTag("pos_rotator_lock_open_report_btn")
                                ) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Ver Movimientos del Rotador")
                                }
                            }
                        }
                    }
                } else {
                // Active Temporary Rotator Coverage Banner (shown to Rotator)
                if (user.roleEnum == UserRole.ROTATOR && activeRotatorAssignment != null) {
                    item(key = "pos_rotator_coverage_banner") {
                        val vig = RotatorAssignmentEngine.formatVigenciaRange(
                            activeRotatorAssignment.startDateKey,
                            activeRotatorAssignment.endDateKey
                        )
                        val isFutureStart = todayDateKey < activeRotatorAssignment.startDateKey
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isFutureStart) RiskAmberContainer else ImperialTeal.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, if (isFutureStart) RiskAmber else ImperialTeal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pos_rotator_coverage_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    tint = if (isFutureStart) DeepInkText else ImperialTeal,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (isFutureStart) {
                                            "Asignación Programada (Inicia ${RotatorAssignmentEngine.displayDateKey(activeRotatorAssignment.startDateKey)})"
                                        } else {
                                            "Cobertura Temporal de Rotador • ${activeRotatorAssignment.targetDrawNames}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isFutureStart) DeepInkText else ImperialTeal
                                    )
                                    Text(
                                        text = "Vigencia: $vig • Titular: ${activeRotatorAssignment.previousSellerName} • Ganancia por sorteo vendido: ${formatMoney(activeRotatorAssignment.ratePerDraw)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Active Rotator Coverage Notice for Titular Seller (explains covered draws & automatic reversion)
                if (user.roleEnum == UserRole.SELLER && sellerCoveredAssignmentsToday.isNotEmpty()) {
                    item(key = "pos_seller_covered_by_rotator_banner") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RiskAmberContainer,
                            border = BorderStroke(1.dp, RiskAmber),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pos_seller_covered_by_rotator_banner")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = DeepInkText, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Rotador Asignado Temporalmente en Tu Puesto",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepInkText
                                    )
                                }
                                sellerCoveredAssignmentsToday.forEach { cov ->
                                    val vig = RotatorAssignmentEngine.formatVigenciaRange(cov.startDateKey, cov.endDateKey)
                                    Text(
                                        text = "• ${cov.rotatorName} cubre ${cov.targetDrawNames} (Vigencia: $vig). Al finalizar volverás automáticamente al puesto.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepInkText
                                    )
                                }
                            }
                        }
                    }
                }

                // Recovered Unfinished Sale Banner (shown when app reopens with an active persisted draft)
                val activeRecoveredBanner = recoveredDraftInfo
                if (activeRecoveredBanner != null && activeDraftRows.isNotEmpty()) {
                    item(key = "pos_recovered_draft_banner") {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ImperialTeal.copy(alpha = 0.14f),
                            border = BorderStroke(1.5.dp, ImperialTeal),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pos_recovered_draft_banner")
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
                                        imageVector = Icons.Default.Restore,
                                        contentDescription = null,
                                        tint = ImperialTeal,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Venta inconclusa recuperada",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "${selectedDraw?.name ?: "Sorteo activo"} • ${activeDraftRows.size} línea(s) • ${com.example.data.repository.formatNetCurrency(officialCurrency.symbol, activeDraftRows.sumOf { it.amount })}. Continúe con la facturación o descarte el borrador.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { recoveredDraftInfo = null },
                                        colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 42.dp)
                                            .testTag("pos_recovered_draft_continue_btn")
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Continuar", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            manuallyDiscardedDraftFolios.add(activeDraftFolioUuid)
                                            viewModel.discardPosDraftFolio(activeDraftFolioUuid)
                                            activeDraftFolioUuid = UUID.randomUUID().toString()
                                            recoveredDraftInfo = null
                                            selectedCustomerId = null
                                            customerName = ""
                                            customerPhone = ""
                                            selectedPayment = PaymentMethod.CASH
                                            redeemLoyaltyFree = false
                                        },
                                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.7f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 42.dp)
                                            .testTag("pos_recovered_draft_discard_btn")
                                    ) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Descartar", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // Pending unprinted invoices alert is now shown ONCE via a dedicated dismissible dialog
                // (pos_unprinted_sales_alert_dialog) with a persistent "No volver a mostrar" option until
                // a new unprinted invoice is generated, keeping the Sales screen uncluttered.
                // Draw Selector (Sorted by cutoff hour ascending; automatically scrolls to & highlights the selected active draw)
                item {
                    LazyRow(
                        state = drawRowState,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(permittedDraws, key = { it.id }) { draw ->
                            val drawColor = Color(draw.colorHex)
                            val isOpen = RestrictedNumberValidator.isDrawSellingOpenByServerClock(draw, uiState.serverClock)
                            val drawAuth = drawAuthById[draw.id]
                            val isAuthorizedForDraw = drawAuth?.authorized == true
                            val isChipEnabled = isOpen && isAuthorizedForDraw
                            val isSelected = isChipEnabled && selectedDraw?.id == draw.id
                            FilterChip(
                                selected = isSelected,
                                enabled = isChipEnabled,
                                onClick = {
                                    if (isOpen && isAuthorizedForDraw) {
                                        if (selectedDrawId != draw.id) {
                                            if (activeDraftRows.isNotEmpty()) {
                                                manuallyDiscardedDraftFolios.add(activeDraftFolioUuid)
                                                viewModel.discardPosDraftFolio(activeDraftFolioUuid)
                                            }
                                            activeDraftFolioUuid = UUID.randomUUID().toString()
                                            recoveredDraftInfo = null
                                            selectedDrawId = draw.id
                                        }
                                    }
                                },
                                label = {
                                    Text(
                                        text = if (isOpen && !isAuthorizedForDraw && user.roleEnum == UserRole.SELLER) {
                                            "${draw.name} • Rotador"
                                        } else {
                                            "${draw.name} • ${draw.cutoffTime}"
                                        },
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = {
                                    Box(
                                        Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(if (isChipEnabled) drawColor else drawColor.copy(alpha = 0.35f))
                                    )
                                },
                                trailingIcon = when {
                                    isOpen && !isAuthorizedForDraw -> {
                                        {
                                            Icon(
                                                imageVector = Icons.Default.SwapHoriz,
                                                contentDescription = "Sorteo reservado o cubierto por Rotador",
                                                tint = RiskAmber,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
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
                                    disabledTrailingIconColor = if (isOpen && !isAuthorizedForDraw) RiskAmber else RiskRed
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = isChipEnabled,
                                    selected = isSelected,
                                    selectedBorderColor = drawColor,
                                    selectedBorderWidth = 2.dp,
                                    disabledBorderColor = if (isOpen && !isAuthorizedForDraw) RiskAmber.copy(alpha = 0.65f) else RiskRed.copy(alpha = 0.45f)
                                ),
                                modifier = Modifier.testTag("pos_draw_${draw.id}")
                            )
                        }
                    }
                }

                // Automatic Cutoff / Rotator Authorization Lockout Banner when selected draw expired, covered, or zero active draws remain
                if (!isSelectedDrawOpen) {
                    item {
                        val blockedByRotatorRule = selectedDraw != null && selectedDrawAuth?.authorized == false
                        val allBlockedByRotatorToday = selectedDraw == null &&
                            permittedDraws.any { RestrictedNumberValidator.isDrawSellingOpen(it, serverNowMillis, effectiveTimeZone) } &&
                            authorizedPermittedDraws.isEmpty()
                        val firstBlockedReason = selectedDrawAuth?.denialReason
                            ?: permittedDraws.firstNotNullOfOrNull { d ->
                                if (RestrictedNumberValidator.isDrawSellingOpen(d, serverNowMillis, effectiveTimeZone)) {
                                    drawAuthById[d.id]?.denialReason
                                } else null
                            }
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
                                    Icon(
                                        imageVector = if (blockedByRotatorRule || allBlockedByRotatorToday) Icons.Default.SwapHoriz else Icons.Default.TimerOff,
                                        contentDescription = null,
                                        tint = RiskRed
                                    )
                                    Text(
                                        text = when {
                                            blockedByRotatorRule || allBlockedByRotatorToday ->
                                                if (user.roleEnum == UserRole.ROTATOR) {
                                                    "SIN SORTEO AUTORIZADO HOY PARA ROTADOR"
                                                } else {
                                                    "TURNO CUBIERTO POR ROTADOR ASIGNADO"
                                                }
                                            selectedDraw != null ->
                                                "VENTA BLOQUEADA AUTOMÁTICAMENTE (${selectedDraw.name} • Cierre ${selectedDraw.cutoffTime})"
                                            else ->
                                                "SIN SORTEOS ACTIVOS EN HORARIO PERMITIDO"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = RiskRed,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = when {
                                        !firstBlockedReason.isNullOrBlank() && (blockedByRotatorRule || allBlockedByRotatorToday) ->
                                            firstBlockedReason
                                        nearestActiveDraw != null ->
                                            "El horario límite fue superado. Seleccione el sorteo activo más próximo a cerrar: ${nearestActiveDraw.name} (${nearestActiveDraw.cutoffTime})."
                                        else ->
                                            "Todos los sorteos asignados han superado su hora de cierre o están cerrados. No se permiten ventas hasta el próximo sorteo activo."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText
                                )
                                if (nearestActiveDraw != null) {
                                    Button(
                                        onClick = {
                                            if (activeDraftRows.isNotEmpty()) {
                                                manuallyDiscardedDraftFolios.add(activeDraftFolioUuid)
                                                viewModel.discardPosDraftFolio(activeDraftFolioUuid)
                                            }
                                            activeDraftFolioUuid = UUID.randomUUID().toString()
                                            recoveredDraftInfo = null
                                            selectedDrawId = nearestActiveDraw.id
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
                    item {
                        val todayDayBounds = remember(todayDateKey, effectiveTimeZone.id) {
                            DailyDrawRegistryBuilder.dayBoundsMillis(serverNowMillis, effectiveTimeZone)
                        }
                        val selectedDrawShiftSalesToday = remember(
                            uiState.tickets,
                            uiState.activeTenantId,
                            selectedDraw.id,
                            myBooth?.id,
                            myBooth?.boothCode,
                            user.id,
                            todayDayBounds
                        ) {
                            val (todayStartMs, todayEndMs) = todayDayBounds
                            val targetBoothCode = myBooth?.boothCode?.trim().orEmpty()
                            // Tickets are ordered DESC by createdAt: stop scanning immediately once older than todayStartMs
                            uiState.tickets
                                .asSequence()
                                .takeWhile { it.createdAt >= todayStartMs }
                                .filter { t ->
                                    t.createdAt < todayEndMs &&
                                        t.tenantId == uiState.activeTenantId &&
                                        !t.isVoided &&
                                        !t.isLoyaltyFreeTicket &&
                                        t.drawId == selectedDraw.id &&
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
                                    PosDrawCountdownPill(
                                        draw = selectedDraw,
                                        liveStatus = liveStatus,
                                        serverClock = uiState.serverClock,
                                        timeZone = effectiveTimeZone
                                    )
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
                                            else -> {
                                                val annotated = restrictedList.joinToString(", ") { num ->
                                                    val origin = rulesMap[num]?.restrictionOriginLabelEs ?: "Dueño"
                                                    "$num ($origin)"
                                                }
                                                "Restringidos Activos: $annotated"
                                            }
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
                        val sanitizedNumberInput = PosKeypadInputReducer.sanitizeNumberForMode(
                            current = numberInput,
                            rangeModeEnabled = quickModeRangeEnabled
                        )
                        val parsedNums = RestrictedNumberValidator.parseQuickEntryNumbers(sanitizedNumberInput)
                        if (parsedNums.isEmpty() || amt <= 0.0) {
                            showSaleDenialPopup(
                                "Venta Denegada",
                                if (quickModeRangeEnabled) {
                                    "Ingrese uno o varios números (00-99 o rango 10-15) y un monto mayor a 0."
                                } else {
                                    "Ingrese un número de 2 dígitos (00-99) y un monto mayor a 0."
                                }
                            )
                        } else if (selectedDraw == null) {
                            showSaleDenialPopup(
                                "Venta Denegada",
                                "Seleccione un sorteo activo antes de agregar números."
                            )
                        } else {
                            val candidates = parsedNums.map { CartLineItem(it, amt) }
                            val targetDraftFolio = if (
                                activeDraftFolioUuid in manuallyDiscardedDraftFolios ||
                                activeDraftFolioUuid in sellerFinalizedFolioUuids
                            ) {
                                UUID.randomUUID().toString().also { activeDraftFolioUuid = it }
                            } else {
                                activeDraftFolioUuid
                            }
                            viewModel.addPosEntriesInRealTime(
                                draw = selectedDraw,
                                booth = myBooth,
                                draftFolioUuid = targetDraftFolio,
                                candidates = candidates,
                                customer = selectedCustomer,
                                customerName = customerName,
                                customerPhone = customerPhone,
                                paymentMethod = selectedPayment,
                                onResult = { addResult ->
                                    if (addResult.hasRejections) {
                                        val addedPrefix = if (addResult.addedLines.isNotEmpty()) {
                                            "Se agregaron y vendieron ${addResult.addedLines.size} número(s). No se agregaron:\n"
                                        } else {
                                            ""
                                        }
                                        showSaleDenialPopup(
                                            "Venta Denegada",
                                            addedPrefix + addResult.rejectionSummaryMessage.orEmpty()
                                        )
                                    }
                                    if (addResult.addedLines.isNotEmpty()) {
                                        numberInput = ""
                                        if (!quickModeLockAmount) amountInput = ""
                                        if (quickModeRangeEnabled) quickModeRangeEnabled = false
                                        activeKeypadField = PosKeypadField.NUMBER
                                    }
                                },
                                onError = { err ->
                                    showSaleDenialPopup("Venta Denegada", err)
                                }
                            )
                        }
                    }

                    val launchVoiceEntry: () -> Unit = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("es", "NI"))
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Diga números y monto (Ej: '15 con 20' o '10 al 15 con 5')")
                        }
                        runCatching { voiceLauncher.launch(intent) }.onFailure {
                            showSaleDenialPopup(
                                "Voz No Disponible",
                                "Reconocimiento de voz no disponible en este dispositivo."
                            )
                        }
                    }

                    ElevatedCard(shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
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

                            // Quick Sale Default Amount Lock + Range 00-99 Mode Toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Switch(
                                        checked = quickModeLockAmount,
                                        onCheckedChange = { quickModeLockAmount = it },
                                        modifier = Modifier.testTag("pos_lock_amount_switch")
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.pos_lock_amount_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Switch(
                                        checked = quickModeRangeEnabled,
                                        onCheckedChange = { enabled ->
                                            quickModeRangeEnabled = enabled
                                            if (!enabled) {
                                                numberInput = PosKeypadInputReducer.sanitizeNumberForMode(
                                                    current = numberInput,
                                                    rangeModeEnabled = false
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("pos_range_mode_switch")
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.pos_range_mode_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        viewModel.clearScannedTicketForReplication()
                                        showQrReplicateScanner = true
                                    },
                                    enabled = isBoothActive && !uiState.systemPrefs.globalOperationsPaused,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = ImperialTeal.copy(alpha = 0.16f),
                                        contentColor = ImperialTeal
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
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
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { showMultiDrawFutureSalesDialog = true },
                                    enabled = isBoothActive && !uiState.systemPrefs.globalOperationsPaused,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = BurnishedGold.copy(alpha = 0.22f),
                                        contentColor = DeepInkText
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("pos_multi_draw_future_sale_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.EventRepeat,
                                        contentDescription = "Vender en otros sorteos activos y fechas futuras",
                                        tint = MidnightNavy,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.pos_multi_draw_future_button),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MidnightNavy,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            PosNumericKeypad(
                                numberInput = numberInput,
                                amountInput = amountInput,
                                currencySymbol = officialCurrency.symbol,
                                activeField = activeKeypadField,
                                enabled = isSelectedDrawOpen,
                                rangeModeEnabled = quickModeRangeEnabled,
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
                                    Column {
                                        Text("Factura Digital (${cart.size} líneas)", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Validado y vendido en tiempo real",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RiskGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = com.example.data.repository.formatNetCurrency(officialCurrency.symbol, cart.sumOf { it.amount }),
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

                                activeDraftRows.forEach { draftRow ->
                                    val isRest = rulesMap[draftRow.number]?.isRestricted == true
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
                                                text = "#${draftRow.number}",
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
                                            Text(com.example.data.repository.formatNetCurrency(officialCurrency.symbol, draftRow.amount), style = MaterialTheme.typography.labelLarge)
                                            IconButton(
                                                onClick = {
                                                    viewModel.removePosDraftLine(
                                                        draw = selectedDraw,
                                                        booth = myBooth,
                                                        draftFolioUuid = activeDraftFolioUuid,
                                                        ticketSaleId = draftRow.id,
                                                        onError = { err ->
                                                            showSaleDenialPopup("Acción Denegada", err)
                                                        }
                                                    )
                                                },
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

                                val deleteActiveDraftInvoice: () -> Unit = {
                                    if (activeDraftRows.isNotEmpty()) {
                                        manuallyDiscardedDraftFolios.add(activeDraftFolioUuid)
                                        viewModel.discardPosDraftFolio(activeDraftFolioUuid)
                                    }
                                    activeDraftFolioUuid = UUID.randomUUID().toString()
                                    recoveredDraftInfo = null
                                    selectedCustomerId = null
                                    customerName = ""
                                    customerPhone = ""
                                    selectedPayment = PaymentMethod.CASH
                                    redeemLoyaltyFree = false
                                    android.widget.Toast.makeText(
                                        context,
                                        "Factura eliminada y cupos liberados.",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }

                                val isBlockedByHighValueRule = highValueCompanionValidation != null &&
                                    !highValueCompanionValidation.isValid
                                if (isBlockedByHighValueRule && highValueCompanionValidation != null) {
                                    Surface(
                                        color = RiskRedContainer,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.2.dp, RiskRed.copy(alpha = 0.65f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pos_high_value_rule_warning")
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
                                                    imageVector = Icons.Default.Block,
                                                    contentDescription = "Cobro e impresión bloqueados",
                                                    tint = RiskRed,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                                Text(
                                                    text = "Cobro e impresión bloqueados (Nº > C$ 40)",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = RiskRed
                                                )
                                            }
                                            Text(
                                                text = highValueCompanionValidation.message,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                color = DeepInkText
                                            )
                                            OutlinedButton(
                                                onClick = deleteActiveDraftInvoice,
                                                border = BorderStroke(1.2.dp, RiskRed),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = RiskRed,
                                                    containerColor = Color.White.copy(alpha = 0.72f)
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(min = 48.dp)
                                                    .testTag("pos_delete_draft_invoice_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.DeleteForever,
                                                    contentDescription = "Eliminar factura actual",
                                                    tint = RiskRed,
                                                    modifier = Modifier.size(19.dp)
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Text(
                                                    text = "Eliminar Factura",
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                val canCheckout = !isPosSaleInFlight &&
                                    !isBlockedNoInternet &&
                                    !isBlockedByHighValueRule &&
                                    activeDraftRows.isNotEmpty() &&
                                    (cartValidation == null || cartValidation.isValid)
                                Button(
                                    enabled = canCheckout,
                                    onClick = {
                                        if (isBlockedNoInternet) {
                                            viewModel.refreshConnectivityNow()
                                        } else if (isBlockedByHighValueRule && highValueCompanionValidation != null) {
                                            showSaleDenialPopup(
                                                "Cobro e Impresión Bloqueados",
                                                highValueCompanionValidation.message
                                            )
                                        } else if (selectedDraw != null) {
                                            val finalizedFolio = activeDraftFolioUuid
                                            viewModel.finalizeRealTimePosInvoice(
                                                draw = selectedDraw,
                                                booth = myBooth,
                                                draftFolioUuid = finalizedFolio,
                                                fallbackCart = cart,
                                                customer = selectedCustomer,
                                                customerName = customerName,
                                                customerPhone = customerPhone,
                                                paymentMethod = selectedPayment,
                                                currency = officialCurrency,
                                                useLoyaltyFreeTicket = redeemLoyaltyFree,
                                                printContext = context,
                                                onSuccess = {
                                                    if (finalizedFolio !in manuallyDiscardedDraftFolios) {
                                                        manuallyDiscardedDraftFolios.add(finalizedFolio)
                                                    }
                                                    if (activeDraftFolioUuid == finalizedFolio) {
                                                        activeDraftFolioUuid = UUID.randomUUID().toString()
                                                    }
                                                    recoveredDraftInfo = null
                                                    selectedCustomerId = null
                                                    customerName = ""
                                                    customerPhone = ""
                                                    selectedPayment = PaymentMethod.CASH
                                                    redeemLoyaltyFree = false
                                                },
                                                onError = { err ->
                                                    showSaleDenialPopup("Venta Denegada", err)
                                                }
                                            )
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = when {
                                            isBlockedNoInternet || isBlockedByHighValueRule -> RiskRed
                                            else -> RiskGreen
                                        }
                                    ),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("pos_emit_ticket_btn")
                                ) {
                                    if (isPosSaleInFlight) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                    } else {
                                        Icon(
                                            imageVector = when {
                                                isBlockedNoInternet -> Icons.Default.WifiOff
                                                isBlockedByHighValueRule -> Icons.Default.Lock
                                                else -> Icons.Default.ReceiptLong
                                            },
                                            contentDescription = null
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        when {
                                            isPosSaleInFlight -> "Emitiendo Factura..."
                                            isBlockedNoInternet -> "Venta Bloqueada (Sin Internet)"
                                            isBlockedByHighValueRule -> "Cobro e Impresión Bloqueados (Nº > C$ 40)"
                                            redeemLoyaltyFree -> "Emitir Boleto Canjeado (GRATIS)"
                                            else -> "Cobrar e Imprimir (${com.example.data.repository.formatNetCurrency(officialCurrency.symbol, cart.sumOf { it.amount })})"
                                        }
                                    )
                                }

                                if (!isBlockedByHighValueRule && activeDraftRows.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = deleteActiveDraftInvoice,
                                        border = BorderStroke(1.dp, RiskRed.copy(alpha = 0.55f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskRed),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("pos_delete_draft_invoice_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Eliminar factura en curso",
                                            tint = RiskRed,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Eliminar Factura",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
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
                    },
                    timeZone = effectiveTimeZone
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

            9 -> {
                sellerCajaItems(
                    uiState = uiState,
                    viewModel = viewModel,
                    myBooth = myBooth,
                    serverNowMillis = serverNowMillis,
                    timeZone = effectiveTimeZone,
                    onOpenWinners = { posSubTab = 6 }
                )
            }

            10 -> {
                if (canAccessFinanzas) {
                    sellerFinanzasItems(
                        uiState = uiState,
                        user = user,
                        myBooth = myBooth,
                        permittedDraws = permittedDraws,
                        assignedAdminName = assignedAdminName,
                        serverNowMillis = serverNowMillis,
                        timeZone = effectiveTimeZone
                    )
                }
            }

            11 -> {
                sellerPromotionsItems(
                    uiState = uiState,
                    viewModel = viewModel,
                    myBooth = myBooth,
                    timeZone = effectiveTimeZone
                )
            }

            12 -> {
                sellerRotatorMovementItems(
                    uiState = uiState,
                    viewModel = viewModel,
                    user = user,
                    myBooth = myBooth,
                    serverNowMillis = serverNowMillis,
                    timeZone = effectiveTimeZone
                )
            }

            13 -> {
                sellerAdminMessagesHistoryItems(
                    messages = uiState.sellerAdminMessagesHistory,
                    currentUserId = user.id,
                    assignedAdminName = assignedAdminName,
                    searchQuery = msgSearchQuery,
                    onSearchChange = { msgSearchQuery = it },
                    selectedCategory = msgCategoryFilter,
                    onSelectCategory = { msgCategoryFilter = it },
                    onlyUnread = msgOnlyUnread,
                    onToggleOnlyUnread = { msgOnlyUnread = it },
                    timeZone = effectiveTimeZone,
                    onAcknowledgeMessage = { msgId -> viewModel.acknowledgeAdminBoothMessage(msgId) },
                    onAcknowledgeAll = { viewModel.acknowledgeAllAdminBoothMessages() },
                    payrollVerifications = uiState.scopedAdminPayrollVerifications,
                    onConfirmPayrollVerification = { verif ->
                        viewModel.confirmSellerPayrollVerification(
                            verificationId = verif.id,
                            confirmationNote = "Dato confirmado por el vendedor"
                        )
                    },
                    onReportPayrollObservation = { verif, obs ->
                        viewModel.reportSellerPayrollObservation(
                            verificationId = verif.id,
                            observationNote = obs
                        )
                    }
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
        }
    }

    posViewingPrizeReturnInvoice?.let { viewingInv ->
        ReclaimedPrizeReturnInvoiceDetailDialog(
            invoice = viewingInv,
            timeZone = effectiveTimeZone,
            canSellerConfirm = viewingInv.statusEnum == ReclaimedPrizeReturnInvoiceStatus.PENDING_SELLER_CONFIRM,
            canAdminCancel = false,
            onPrintInvoice = { printCtx, inv ->
                viewModel.printReclaimedPrizeReturnInvoice(printCtx, inv)
            },
            onSellerConfirm = {
                posViewingPrizeReturnInvoice = null
                posConfirmingPrizeReturnInvoice = viewingInv
            },
            onDismiss = { posViewingPrizeReturnInvoice = null }
        )
    }

    posConfirmingPrizeReturnInvoice?.let { confirmingInv ->
        SellerConfirmPrizeReturnDialog(
            invoice = confirmingInv,
            onConfirmReceipt = { note ->
                viewModel.sellerConfirmReclaimedPrizeReturnInvoice(
                    returnInvoiceId = confirmingInv.id,
                    confirmationNote = note
                )
                posConfirmingPrizeReturnInvoice = null
            },
            onDismiss = { posConfirmingPrizeReturnInvoice = null }
        )
    }

    // Personal Seller 00-99 Number Matrix by Draw (Opened via menu or 3 rapid upward swipes on Sales screen)
    if (showSellerMatrixSheet) {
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

    // Multi-Draw & Future Dates Direct Sales Modal (Other Active Draws + Future Dates + Combined Total Checkout)
    if (showMultiDrawFutureSalesDialog && myBooth != null && isBoothActive) {
        val allTenantTicketsForMulti = remember(uiState.tickets, uiState.activeTenantId) {
            uiState.tickets.filter { it.tenantId == uiState.activeTenantId }
        }
        val allTenantRegistryForMulti = remember(uiState.dailyDrawRegistry, uiState.activeTenantId) {
            uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId }
        }
        MultiDrawFutureSalesDialog(
            currentUser = user,
            booth = myBooth,
            tenantBooths = uiState.scopedBooths,
            rotatorAssignments = uiState.rotatorBoothAssignments,
            currentSelectedDrawId = selectedDrawId,
            currentPosCart = cart,
            tenantDraws = uiState.scopedDraws,
            tenantNumberRules = uiState.scopedNumberRules,
            tenantTickets = allTenantTicketsForMulti,
            dailyRegistryEntries = allTenantRegistryForMulti,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone,
            globalOperationsPaused = uiState.systemPrefs.globalOperationsPaused,
            isInternetConnected = !uiState.isBlockedByNoInternet,
            selectedCustomer = selectedCustomer,
            initialPaymentMethod = selectedPayment,
            onConfirmMultiInvoices = { requests, chosenPayment ->
                selectedPayment = chosenPayment
                viewModel.executeMultiDrawDirectSales(
                    invoiceRequests = requests,
                    booth = myBooth,
                    paymentMethod = chosenPayment,
                    customer = selectedCustomer,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    printContext = context,
                    onSuccess = {
                        showMultiDrawFutureSalesDialog = false
                    },
                    onError = { err ->
                        showSaleDenialPopup("Venta Denegada", err)
                    }
                )
            },
            onDismiss = { showMultiDrawFutureSalesDialog = false }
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
            currentUser = user,
            tenantBooths = uiState.scopedBooths,
            rotatorAssignments = uiState.rotatorBoothAssignments,
            onLoadIntoPosCart = { targetDraw, normalizedItems ->
                if (activeDraftRows.isNotEmpty()) {
                    manuallyDiscardedDraftFolios.add(activeDraftFolioUuid)
                    viewModel.discardPosDraftFolio(activeDraftFolioUuid)
                }
                val newDraftFolio = UUID.randomUUID().toString()
                activeDraftFolioUuid = newDraftFolio
                recoveredDraftInfo = null
                selectedDrawId = targetDraw.id
                viewModel.addPosEntriesInRealTime(
                    draw = targetDraw,
                    booth = myBooth,
                    draftFolioUuid = newDraftFolio,
                    candidates = normalizedItems,
                    customer = selectedCustomer,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    paymentMethod = selectedPayment,
                    onResult = { addResult ->
                        if (addResult.hasRejections) {
                            showSaleDenialPopup(
                                "Venta Denegada",
                                "Boleto QR ${scannedTicket.qrCodeHash} cargado parcialmente (${addResult.addedLines.size}/${normalizedItems.size} líneas en ${targetDraw.name}). No agregados:\n${addResult.rejectionSummaryMessage.orEmpty()}"
                            )
                        } else {
                            android.widget.Toast.makeText(
                                context,
                                "Boleto QR ${scannedTicket.qrCodeHash} validado (${addResult.addedLines.size} líneas) para ${targetDraw.name}.",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onError = { err ->
                        showSaleDenialPopup("Venta Denegada", err)
                    }
                )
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
                    printContext = context,
                    onError = { err ->
                        showSaleDenialPopup("Venta Denegada", err)
                    }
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

    // Dialog: Create New Persistent Customer Profile (Auto-generated Easy Globally Unique Code CL-XXXX)
    if (showNewCustomerDialog) {
        var newName by remember { mutableStateOf("") }
        var newPhone by remember { mutableStateOf("") }
        val boothSummaryLabel = if (myBooth != null) {
            "${myBooth.name} (${myBooth.displayBoothCode})"
        } else {
            "Sin puesto asignado"
        }

        AlertDialog(
            onDismissRequest = { showNewCustomerDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, tint = ImperialTeal)
                    Text("Registrar Nuevo Cliente", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = ImperialTeal.copy(alpha = 0.10f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Código de Cliente único automático (CL-XXXX)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = ImperialTeal
                            )
                            Text(
                                text = "Se registrará con tu usuario (${user.fullName}) y puesto ($boothSummaryLabel).",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Nombre Completo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_customer_name_input")
                    )
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it },
                        label = { Text("Teléfono / WhatsApp (Opcional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_customer_phone_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createCustomer(newName, newPhone)
                        showNewCustomerDialog = false
                    },
                    enabled = newName.trim().length >= 2,
                    colors = createActionButtonColors(),
                    modifier = Modifier.testTag("save_new_customer_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Guardar Cliente")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewCustomerDialog = false }) { Text("Cancelar") }
            }
        )
    }

    // Popup Modal: Newly Registered Customer Details Confirmation
    val createdCustomer = uiState.lastCreatedCustomer
    if (createdCustomer != null) {
        val createdName = remember(createdCustomer.nameEnc) { viewModel.decryptField(createdCustomer.nameEnc) }
        val createdPhone = remember(createdCustomer.phoneEnc) { viewModel.decryptField(createdCustomer.phoneEnc) }
        val createdDateText = remember(createdCustomer.createdAt, effectiveTimeZone.id) {
            java.text.SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.getDefault()).apply {
                timeZone = effectiveTimeZone
            }.format(java.util.Date(createdCustomer.createdAt))
        }
        val creatorNameText = createdCustomer.createdByUserName.ifBlank { user.fullName }
        val boothLinkedText = if (createdCustomer.createdByBoothName.isNotBlank()) {
            if (createdCustomer.createdByBoothCode.isNotBlank()) {
                "${createdCustomer.createdByBoothName} (${createdCustomer.createdByBoothCode})"
            } else {
                createdCustomer.createdByBoothName
            }
        } else {
            "Sin puesto asignado"
        }

        AlertDialog(
            onDismissRequest = { viewModel.dismissLastCreatedCustomer() },
            modifier = Modifier.testTag("customer_created_confirmation_dialog"),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = RiskGreenContainer,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Cliente registrado exitosamente",
                                tint = RiskGreen,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Cliente Registrado",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = "Guardado en la base de datos interna",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Highlighted Auto-Generated Customer Code
                    Surface(
                        color = ImperialTeal.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.5.dp, ImperialTeal),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp, horizontal = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "CÓDIGO DE CLIENTE",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = ImperialTeal
                            )
                            Text(
                                text = createdCustomer.uniqueCode,
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = ImperialTeal,
                                modifier = Modifier.testTag("created_customer_code_value")
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            CustomerCreatedDetailRow("Nombre:", createdName)
                            CustomerCreatedDetailRow("Teléfono:", createdPhone.ifBlank { "No registrado" })
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            CustomerCreatedDetailRow("Creado por:", creatorNameText)
                            CustomerCreatedDetailRow("Puesto vinculado:", boothLinkedText)
                            CustomerCreatedDetailRow("Fecha de creación:", createdDateText)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.dismissLastCreatedCustomer() },
                    modifier = Modifier.testTag("created_customer_accept_btn")
                ) {
                    Text("Aceptar")
                }
            },
            dismissButton = {
                FilledTonalButton(
                    onClick = {
                        selectedCustomerId = createdCustomer.id
                        viewModel.dismissLastCreatedCustomer()
                        posSubTab = 0
                    },
                    modifier = Modifier.testTag("created_customer_use_pos_btn")
                ) {
                    Text("Usar en POS")
                }
            }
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
                    if (receipt.printRaffleNameEnabled && receipt.raffleName.isNotBlank()) {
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
                        code = receipt.qrVerificationCode
                    )
                    HorizontalDivider()
                    receipt.items.forEach { item ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Nº ${item.number.padStart(2, '0')}", fontFamily = receiptFont, fontSize = soldLineFontSize, fontWeight = FontWeight.Bold)
                            Text(com.example.data.repository.formatNetCurrency(receipt.currency.symbol, item.amount), fontFamily = receiptFont, fontSize = soldLineFontSize, fontWeight = FontWeight.Bold)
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
                            text = if (receipt.isLoyaltyFreeTicket) "CANJE GRATIS" else com.example.data.repository.formatNetCurrency(receipt.currency.symbol, receipt.totalAmount),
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

    // Shared System-Wide Theme Palette Configuration Panel (Persisted Across Sessions in DataStore)
    if (showThemePaletteDialog) {
        AppThemePickerDialog(
            currentThemeKey = uiState.systemPrefs.sellerThemeKey,
            onSelectPalette = { palette ->
                viewModel.updateSellerTheme(palette.name, palette.labelEs)
            },
            onDismiss = { showThemePaletteDialog = false }
        )
    }

    // Seller & Rotator Self-Service Password Change (Preserves Username Strictly)
    if (showChangePasswordDialog && user.roleEnum.isStandardSeller) {
        SellerChangePasswordDialog(
            user = user,
            onDismiss = { showChangePasswordDialog = false },
            onSubmit = { currentPw, newPw, confirmPw, onError ->
                viewModel.changeOwnSellerPassword(
                    currentPassword = currentPw,
                    newPassword = newPw,
                    confirmPassword = confirmPw,
                    onSuccess = {
                        showChangePasswordDialog = false
                        android.widget.Toast.makeText(
                            context,
                            "Contraseña de @${user.username} actualizada de forma segura.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    },
                    onError = onError
                )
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

    // Red Prohibition Popup Modal: Displayed whenever a sale or number entry is denied
    val denialMsg = saleDenialDialogMessage
    if (denialMsg != null) {
        AlertDialog(
            onDismissRequest = { saleDenialDialogMessage = null },
            containerColor = RiskRedContainer,
            titleContentColor = RiskRed,
            textContentColor = DeepInkText,
            modifier = Modifier.testTag("pos_sale_denial_dialog"),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = RiskRed,
                        shadowElevation = 3.dp,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Block,
                                contentDescription = "Venta prohibida o denegada",
                                tint = Color.White,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = saleDenialDialogTitle.uppercase(Locale.getDefault()),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = RiskRed
                        )
                        Text(
                            text = "Operación restringida por control del sistema",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = RiskRed.copy(alpha = 0.85f)
                        )
                    }
                }
            },
            text = {
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, RiskRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = RiskRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Motivo de la denegación:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = RiskRed
                            )
                        }
                        Text(
                            text = denialMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = DeepInkText,
                            modifier = Modifier.testTag("pos_sale_denial_dialog_message")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { saleDenialDialogMessage = null },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RiskRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("pos_sale_denial_dismiss_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Entendido", fontWeight = FontWeight.ExtraBold)
                }
            }
        )
    }

    // One-time Sales Screen Alert for Pending Unprinted Invoices with persistent "No volver a mostrar" option
    if (showUnprintedSalesAlertDialog && unprintedCount > 0) {
        val latestUnprinted = unprintedOriginalInvoices.firstOrNull()
        val dismissUnprintedDialog: () -> Unit = {
            sessionDismissedUnprintedWatermark = UnprintedAlertSilenceWatermark.fromCurrentInvoices(unprintedPairs)
            if (dontShowUnprintedAgainChecked) {
                viewModel.silenceUnprintedInvoicesAlert(user.id, unprintedOriginalInvoices)
            }
            showUnprintedSalesAlertDialog = false
        }
        AlertDialog(
            onDismissRequest = dismissUnprintedDialog,
            modifier = Modifier.testTag("pos_unprinted_sales_alert_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Default.PrintDisabled,
                    contentDescription = "Facturas pendientes por imprimir",
                    tint = RiskAmber,
                    modifier = Modifier.size(30.dp)
                )
            },
            title = {
                Text(
                    text = "$unprintedCount factura(s) pendiente(s) por imprimir",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (latestUnprinted != null) {
                        Surface(
                            color = RiskAmberContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, RiskAmber),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Última factura sin imprimir",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepInkText.copy(alpha = 0.78f)
                                )
                                Text(
                                    text = "Fac #${latestUnprinted.shortFolio} • ${latestUnprinted.drawName}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText
                                )
                                Text(
                                    text = "${latestUnprinted.numbersCount} núm. • ${com.example.data.repository.formatNetCurrency(latestUnprinted.currency.symbol, latestUnprinted.totalAmount)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }

                    // Persistent Opt-Out Option until a brand-new unprinted invoice is generated
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { dontShowUnprintedAgainChecked = !dontShowUnprintedAgainChecked }
                            .testTag("pos_unprinted_dont_show_again_row")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Checkbox(
                                checked = dontShowUnprintedAgainChecked,
                                onCheckedChange = { dontShowUnprintedAgainChecked = it },
                                modifier = Modifier.testTag("pos_unprinted_dont_show_again_checkbox")
                            )
                            Text(
                                text = "No volver a mostrar hasta que se genere una nueva factura sin imprimir",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Direct Recovery Actions
                    if (latestUnprinted != null) {
                        val isPrintingThis = printingUnprintedFolioUuid == latestUnprinted.folioUuid
                        Button(
                            enabled = printingUnprintedFolioUuid == null,
                            onClick = {
                                dismissUnprintedDialog()
                                printingUnprintedFolioUuid = latestUnprinted.folioUuid
                                viewModel.printOriginalUnprintedTicket(
                                    printContext = context,
                                    folioUuid = latestUnprinted.folioUuid
                                ) { _, msg ->
                                    printingUnprintedFolioUuid = null
                                    android.widget.Toast.makeText(
                                        context,
                                        msg,
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MidnightNavy,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pos_unprinted_direct_print_btn")
                        ) {
                            if (isPrintingThis) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Print,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isPrintingThis) "Imprimiendo..." else "Imprimir Original",
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            },
            confirmButton = {
                OutlinedButton(
                    onClick = {
                        dismissUnprintedDialog()
                        posSubTab = 8
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pos_unprinted_open_tab_btn")
                ) {
                    Text("Ver ($unprintedCount)", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = dismissUnprintedDialog,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("pos_unprinted_dismiss_btn")
                ) {
                    Text("Cerrar", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Priority Admin Message & Payroll Verification Overlays for standard Sellers (Rotators mount them in RotatorPortalScreen)
    if (user.roleEnum == UserRole.SELLER) {
        GlobalSellerAdminPriorityMessageHost(
            uiState = uiState,
            viewModel = viewModel,
            onOpenMessagesHistory = { posSubTab = 13 }
        )
        GlobalSellerPayrollVerificationHost(
            uiState = uiState,
            viewModel = viewModel
        )
    }
}

@Composable
private fun CustomerCreatedDetailRow(
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}

@Composable
private fun PosDrawCountdownPill(
    draw: DrawEntity,
    liveStatus: DrawLiveStatus,
    serverClock: ServerClockState,
    timeZone: TimeZone
) {
    var localTickMillis by remember(serverClock, draw.id) {
        mutableLongStateOf(serverClock.strictOnlineServerMillis() ?: serverClock.currentServerMillis())
    }
    LaunchedEffect(serverClock, draw.id) {
        while (true) {
            localTickMillis = serverClock.strictOnlineServerMillis() ?: serverClock.currentServerMillis()
            delay(1_000L)
        }
    }
    val remainingMs = RestrictedNumberValidator.remainingMillisUntilCutoff(
        draw,
        localTickMillis,
        timeZone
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


