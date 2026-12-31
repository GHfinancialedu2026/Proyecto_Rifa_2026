package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import com.example.ui.screens.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.foundation.verticalScroll
import com.example.data.local.CompensationType
import com.example.data.local.MenuDockPosition
import com.example.data.local.ReclaimedPrizeCustodyStatus
import com.example.data.local.UserRole
import com.example.data.repository.CollectionInvoiceEngine
import com.example.ui.components.AppThemePickerDialog
import com.example.ui.components.LocalMenuLayoutController
import com.example.ui.components.MenuDragAutoScrollEffect
import com.example.ui.components.MenuDragBannerState
import com.example.ui.components.MenuDragFloatingFeedbackBanner
import com.example.ui.components.MenuLayoutController
import com.example.ui.components.RoleChip
import com.example.ui.components.SystemNotificationKind
import com.example.ui.components.applyCustomOrder
import com.example.ui.components.formatMoney
import com.example.ui.components.notificationHeaderColor
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.components.rememberMenuBarDragState
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.Locale
import java.util.TimeZone

enum class AppSection(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val cajaSubTab: Int? = null,
    val hrSubTab: Int? = null
) {
    DASHBOARD("dashboard", "Riesgo", Icons.Default.GridView),
    POS("pos", "POS", Icons.Default.PointOfSale),
    OPERATIONS("operations", "Gestión", Icons.Default.ManageAccounts),
    ADMIN_MESSAGES("admin_messages", "Mensajes", Icons.Default.Campaign),
    FINANCE("finance", "Caja", Icons.Default.AccountBalance),
    CAJA_DASHBOARD("caja_dashboard", "Dashboard", Icons.Default.Dashboard, cajaSubTab = 13),
    CAJA_VAULT("caja_vault", "Caja (C$)", Icons.Default.AccountBalanceWallet, cajaSubTab = 0),
    CAJA_COBRO_ADMINS("caja_cobro_admins", "Cobro Admins", Icons.Default.RequestQuote, cajaSubTab = 11),
    CAJA_INICIAL("caja_inicial", "Caja Inicial", Icons.Default.Payments, cajaSubTab = 12),
    CAJA_COBRO_ROTADOR("caja_cobro_rotador", "Cobro Rotador", Icons.Default.SwapHoriz, cajaSubTab = 7),
    CAJA_RECAUDACIONES("caja_recaudaciones", "Recaudaciones", Icons.Default.AccountBalance, cajaSubTab = 4),
    CAJA_DESCUENTOS("caja_descuentos", "Descuentos", Icons.Default.Percent, cajaSubTab = 6),
    CAJA_GIROS_RRHH("caja_giros_rrhh", "Giros RRHH", Icons.Default.Savings, cajaSubTab = 10),
    CAJA_ROLLOS_ADMINS("caja_rollos_admins", "Rollos Admins", Icons.Default.Inventory2, cajaSubTab = 5),
    CAJA_GASTOS_PAPEL("caja_gastos_papel", "Gastos/Papel", Icons.Default.Receipt, cajaSubTab = 1),
    ADMIN_DASHBOARD("admin_dashboard", "Arqueo Caja", Icons.Default.Dashboard),
    ADMIN_BALANCE_GRL("admin_balance_grl", "BalanceGrl", Icons.Default.Assessment),
    ADMIN_CAJA("admin_caja", "Caja", Icons.Default.AccountBalanceWallet),
    ADMIN_DESCUENTOS("admin_descuentos", "Descuentos Admin", Icons.Default.Discount),
    ADMIN_PAGOS("admin_pagos", "Pagos", Icons.Default.HomeWork),
    ADMIN_FINANCES("admin_finances", "Finanzas", Icons.Default.AccountBalance),
    ADMIN_G_OPERAT("admin_g_operat", "Gasto operativo", Icons.Default.ReceiptLong),
    ADMIN_PROJECTIONS("admin_projections", "Proyecciones", Icons.Default.TrendingUp),
    ADMIN_NOMINA("admin_nomina", "Nómina", Icons.Default.Payments),
    HR("hr", "RRHH", Icons.Default.Badge),
    HR_USERS("hr_users", "Usuarios", Icons.Default.People, hrSubTab = 0),
    HR_PAYROLL("hr_payroll", "Nómina", Icons.Default.Payments, hrSubTab = 1),
    HR_INCOME("hr_income", "Ingresos", Icons.Default.TrendingUp, hrSubTab = 2),
    HR_LIQUIDATION("hr_liquidation", "Liquidación", Icons.Default.PersonOff, hrSubTab = 3),
    HR_ANALYTICS("hr_analytics", "Análisis", Icons.Default.Analytics, hrSubTab = 4),
    HR_HOLIDAYS("hr_holidays", "Feriados", Icons.Default.EventAvailable, hrSubTab = 5),
    HR_HISTORY("hr_history", "Bitácora", Icons.Default.HistoryEdu, hrSubTab = 6),
    HR_SUBSTITUTES("hr_substitutes", "Suplentes", Icons.Default.SwapHoriz, hrSubTab = 7),
    HR_ATTENDANCE("hr_attendance", "Asist./Eval.", Icons.Default.FactCheck, hrSubTab = 8),
    HR_LOANS("hr_loans", "Préstamos", Icons.Default.RequestQuote, hrSubTab = 9),
    AUDIT("audit", "Auditoría", Icons.Default.VerifiedUser),
    PRINTER_CONFIG("printer_config", "Impresora", Icons.Default.Print),
    CHANGE_PASSWORD("change_password", "Contraseña", Icons.Default.Key);

    fun labelForRole(role: UserRole): String = when {
        role == UserRole.ADMINISTRATOR && this == FINANCE -> "Recaudaciones"
        else -> label
    }

    fun iconForRole(role: UserRole): ImageVector = when {
        role == UserRole.ADMINISTRATOR && this == FINANCE -> Icons.Default.RequestQuote
        else -> icon
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }
        val app = application
        val vmFactory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return MainViewModel(app) as T
            }
        }
        setContent {
            val vm: MainViewModel = viewModel(factory = vmFactory)
            val uiState by vm.uiState.collectAsStateWithLifecycle()
            Prueba2Theme(
                userRole = uiState.currentUser?.roleEnum,
                isExternalRental = uiState.currentUser?.isExternalRental ?: false,
                sellerThemeKey = uiState.systemPrefs.sellerThemeKey
            ) {
                Prueba2RootApp(uiState = uiState, viewModel = vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Prueba2RootApp(
    uiState: MainUiState,
    viewModel: MainViewModel
) {
    if (uiState.isLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    // 1. First-Run Owner Setup Wizard (auto-locks permanently once Owner exists)
    if (uiState.needsOwnerBootstrap) {
        InitialOwnerSetupScreen(uiState = uiState, viewModel = viewModel)
        return
    }

    // 2. Standard Login Screen
    val user = uiState.currentUser
    if (user == null) {
        LoginScreen(uiState = uiState, viewModel = viewModel)
        return
    }

    val userMenuLayout = remember(uiState.systemPrefs.userMenuLayoutsByUser, user.id) {
        uiState.systemPrefs.menuLayoutForUser(user.id)
    }
    var activeDragBanner by remember { mutableStateOf<MenuDragBannerState?>(null) }

    // 2B. Dedicated Rotator Department (Venta gated by active booth + full Gestión portal)
    if (user.roleEnum == UserRole.ROTATOR) {
        var showRotatorThemeDialog by remember { mutableStateOf(false) }
        val rotatorSnackbarHost = remember { SnackbarHostState() }
        val rotatorMenuController = remember(userMenuLayout, user.id) {
            MenuLayoutController(
                layout = userMenuLayout,
                resolvedMainMenuDock = MenuDockPosition.TOP,
                showMainMenuPositionOption = false,
                onSetSubmenuDock = { dock ->
                    viewModel.updateUserMenuLayout(
                        transform = { it.copy(submenuDock = dock) },
                        feedbackMessage = "Submenú reubicado a: ${dock.labelEs}"
                    )
                },
                onReorderSubmenu = { screenKey, newOrder ->
                    viewModel.updateUserMenuLayout(
                        transform = {
                            val updated = it.submenuOrders.toMutableMap()
                            updated[screenKey] = newOrder
                            it.copy(submenuOrders = updated)
                        },
                        feedbackMessage = "Orden del submenú guardado"
                    )
                },
                onResetLayout = { viewModel.resetUserMenuLayout() },
                onActiveDragBannerChanged = { activeDragBanner = it }
            )
        }
        LaunchedEffect(uiState.statusMessage, uiState.errorMessage) {
            uiState.errorMessage?.let {
                rotatorSnackbarHost.showSnackbar(it)
                viewModel.clearMessages()
            }
            uiState.statusMessage?.let {
                rotatorSnackbarHost.showSnackbar(it)
                viewModel.clearMessages()
            }
        }
        CompositionLocalProvider(LocalMenuLayoutController provides rotatorMenuController) {
            Box(modifier = Modifier.fillMaxSize()) {
                RotatorPortalScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onOpenThemeDialog = { showRotatorThemeDialog = true }
                )
                MenuDragFloatingFeedbackBanner(
                    banner = activeDragBanner,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .zIndex(50f)
                )
                SnackbarHost(
                    hostState = rotatorSnackbarHost,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                        .padding(12.dp)
                )
                if (showRotatorThemeDialog) {
                    AppThemePickerDialog(
                        currentThemeKey = uiState.systemPrefs.sellerThemeKey,
                        onSelectPalette = { palette ->
                            viewModel.updateSellerTheme(palette.name, palette.labelEs)
                        },
                        onDismiss = { showRotatorThemeDialog = false }
                    )
                }
                GlobalSellerShiftFinishedMatrixHost(
                    uiState = uiState,
                    viewModel = viewModel
                )
            }
        }
        return
    }

    // 3. Role-Based Navigation Destinations (POS strictly exclusive to Sellers & Rotators)
    val baseAllowedSections = remember(user.role, user.compensationType) {
        when (user.roleEnum) {
            UserRole.SELLER, UserRole.ROTATOR -> listOf(AppSection.POS)
            UserRole.CASHIER -> listOf(
                AppSection.CAJA_DASHBOARD,
                AppSection.CAJA_VAULT,
                AppSection.CAJA_COBRO_ADMINS,
                AppSection.CAJA_INICIAL,
                AppSection.CAJA_COBRO_ROTADOR,
                AppSection.CAJA_RECAUDACIONES,
                AppSection.CAJA_DESCUENTOS,
                AppSection.CAJA_GIROS_RRHH,
                AppSection.CAJA_ROLLOS_ADMINS,
                AppSection.CAJA_GASTOS_PAPEL,
                AppSection.HR,
                AppSection.PRINTER_CONFIG,
                AppSection.CHANGE_PASSWORD
            )
            UserRole.HR -> listOf(
                AppSection.HR_USERS,
                AppSection.HR_PAYROLL,
                AppSection.HR_INCOME,
                AppSection.HR_LIQUIDATION,
                AppSection.HR_ANALYTICS,
                AppSection.HR_HOLIDAYS,
                AppSection.HR_HISTORY,
                AppSection.HR_SUBSTITUTES,
                AppSection.HR_ATTENDANCE,
                AppSection.HR_LOANS,
                AppSection.PRINTER_CONFIG,
                AppSection.CHANGE_PASSWORD
            )
            UserRole.ADMINISTRATOR -> buildList {
                add(AppSection.ADMIN_BALANCE_GRL)
                add(AppSection.ADMIN_DASHBOARD)
                add(AppSection.FINANCE)
                add(AppSection.OPERATIONS)
                add(AppSection.ADMIN_CAJA)
                if (user.compEnum == CompensationType.FIXED) {
                    add(AppSection.ADMIN_DESCUENTOS)
                }
                add(AppSection.ADMIN_PAGOS)
                add(AppSection.ADMIN_FINANCES)
                add(AppSection.ADMIN_G_OPERAT)
                add(AppSection.ADMIN_PROJECTIONS)
                add(AppSection.ADMIN_NOMINA)
                add(AppSection.ADMIN_MESSAGES)
                add(AppSection.HR)
                add(AppSection.AUDIT)
                add(AppSection.PRINTER_CONFIG)
                add(AppSection.CHANGE_PASSWORD)
            }
            UserRole.MANAGEMENT, UserRole.OWNER -> listOf(
                AppSection.DASHBOARD,
                AppSection.OPERATIONS,
                AppSection.FINANCE,
                AppSection.HR,
                AppSection.AUDIT,
                AppSection.PRINTER_CONFIG,
                AppSection.CHANGE_PASSWORD
            )
        }
    }
    val allowedSections = remember(baseAllowedSections, userMenuLayout.mainMenuOrder) {
        applyCustomOrder(baseAllowedSections, userMenuLayout.mainMenuOrder) { it.route }
    }

    var currentSection by remember(user.id) { mutableStateOf(allowedSections.first()) }
    if (currentSection !in allowedSections) {
        currentSection = allowedSections.first()
    }
    var activePrimarySubmenuTitle by remember(user.id) { mutableStateOf<String?>(null) }
    var activePrimarySubmenuIcon by remember(user.id) { mutableStateOf<ImageVector?>(null) }
    LaunchedEffect(currentSection) {
        activePrimarySubmenuTitle = null
        activePrimarySubmenuIcon = null
    }

    var showGlobalThemeDialog by remember { mutableStateOf(false) }
    var showNegativeCajaPriorityDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = currentSection != allowedSections.first()) {
        currentSection = allowedSections.first()
    }

    val adminRecaudacionesAlertCount = remember(
        user.id,
        user.role,
        uiState.scopedBooths,
        uiState.activeTenantId,
        uiState.users,
        uiState.scopedDraws,
        uiState.booths,
        uiState.tickets,
        uiState.dailyDrawRegistry,
        uiState.finishedDrawRecords,
        uiState.scopedCollectionInvoices,
        uiState.scopedRotatorCashCollections,
        uiState.scopedReclaimedPrizeReturnInvoices,
        uiState.fraudAlerts,
        uiState.winningNumberSales,
        uiState.systemPrefs.adminBoothUncollectedCashLimits,
        uiState.systemPrefs.boothSpecificUncollectedCashLimits,
        uiState.authoritativeTimeZoneId,
        uiState.cajaLoanFundRequests,
        uiState.pendingExecReversalRequestsCount,
        uiState.activeSellerNegativeCajaAlerts
    ) {
        val pendingCajaLoanReqs = if (user.roleEnum in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER, UserRole.HR)) {
            uiState.pendingCajaLoanFundRequests.size
        } else 0
        if (user.roleEnum.isExecutive) {
            uiState.pendingExecReversalRequestsCount + uiState.activeSellerNegativeCajaAlerts.size + pendingCajaLoanReqs
        } else if (user.roleEnum == UserRole.CASHIER || user.roleEnum == UserRole.HR) {
            pendingCajaLoanReqs
        } else if (user.roleEnum != UserRole.ADMINISTRATOR) {
            0
        } else {
            val tz = TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
            val nowMs = uiState.serverClock.currentServerMillis()
            val overviews = uiState.scopedBooths.map { booth ->
                CollectionInvoiceEngine.buildBoothOverview(
                    booth = booth,
                    tenantId = uiState.activeTenantId,
                    users = uiState.users,
                    draws = uiState.scopedDraws,
                    booths = uiState.booths,
                    tickets = uiState.tickets,
                    dailyRegistry = uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId },
                    persistedFinishedRecords = uiState.finishedDrawRecords.filter { it.tenantId == uiState.activeTenantId },
                    invoices = uiState.scopedCollectionInvoices,
                    rotatorCashCollections = uiState.scopedRotatorCashCollections,
                    winningNumberSales = uiState.winningNumberSales,
                    serverNowMillis = nowMs,
                    timeZone = tz
                )
            }
            val limit = uiState.systemPrefs.boothUncollectedLimitForAdmin(user.id)
            val limitAlerts = CollectionInvoiceEngine.evaluateBoothCashLimitAlerts(
                overviews = overviews,
                maxUncollectedCashLimit = limit,
                perBoothLimitOverrides = uiState.systemPrefs.boothSpecificUncollectedCashLimits
            ).size
            val pendingConfirmCount = uiState.pendingAdminConfirmInvoices.size +
                uiState.pendingAdminDiscountReviewInvoices.size +
                uiState.scopedRotatorCashCollections.count { it.isAwaitingAdminConfirm } +
                uiState.unacknowledgedAdminConfirmedPrizeReturnInvoices.size +
                uiState.activeSellerNegativeCajaAlerts.size
            limitAlerts + pendingConfirmCount
        }
    }

    val adminCajaHandoverBadgeCount = remember(
        user.role,
        uiState.pendingAdminDeliveryInvoices.size,
        uiState.pendingAdminValidationCajaInvoices.size,
        uiState.scopedReclaimedPendingPrizes
    ) {
        if (user.roleEnum != UserRole.ADMINISTRATOR) {
            0
        } else {
            val authorizedReturns = uiState.scopedReclaimedPendingPrizes.count {
                it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC
            }
            uiState.pendingAdminDeliveryInvoices.size +
                uiState.pendingAdminValidationCajaInvoices.size +
                authorizedReturns
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(uiState.statusMessage, uiState.errorMessage) {
        val msg = uiState.errorMessage ?: uiState.statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            viewModel.clearMessages()
        }
    }

    // Detect any touch interaction across the workspace to reset the Inactivity Session Watchdog
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(user.id) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        viewModel.registerUserInteraction()
                    }
                }
            }
    ) {
        val autoDefaultMainDock = if (user.roleEnum == UserRole.CASHIER || user.roleEnum == UserRole.HR) {
            MenuDockPosition.BOTTOM
        } else if (maxWidth >= 600.dp) {
            MenuDockPosition.LEFT
        } else {
            MenuDockPosition.BOTTOM
        }
        val effectiveMainDock = if (user.roleEnum == UserRole.CASHIER) {
            MenuDockPosition.BOTTOM
        } else {
            userMenuLayout.mainMenuDock ?: autoDefaultMainDock
        }
        val showMainMenu = allowedSections.size > 1
        val adminUnreadCount = if (user.roleEnum == UserRole.ADMINISTRATOR) uiState.totalAdminUnreadNotificationsCount else 0
        val rollAlertsCount = if (user.roleEnum == UserRole.ADMINISTRATOR) uiState.activePaperRollEmergencyAlerts.size else 0
        val cajaSectionBadges = remember(
            user.role,
            uiState.scopedCajaAdminInvoices,
            uiState.pendingCajaInitialFundingInvoices.size,
            uiState.pendingAdminDeliveryInvoices.size,
            uiState.scopedCollectionInvoiceDiscounts,
            uiState.scopedCollectionInvoices,
            uiState.pendingCajaLoanFundRequests.size,
            uiState.scopedAdminPaperRollAssignments,
            uiState.scopedLoans,
            uiState.scopedHrLoanFundMovements,
            uiState.scopedPayrollReceipts,
            uiState.users,
            uiState.booths,
            uiState.scopedRotatorBoothAssignments,
            uiState.authoritativeTimeZoneId,
            uiState.activeDiscountDeletedAlerts.size
        ) {
            when (user.roleEnum) {
                UserRole.CASHIER -> buildMap {
                    val cobroAdminsOpen = uiState.scopedCajaAdminInvoices.count { it.isOpen }
                    if (cobroAdminsOpen > 0) put(AppSection.CAJA_COBRO_ADMINS, cobroAdminsOpen)
                    if (uiState.pendingCajaInitialFundingInvoices.isNotEmpty()) {
                        put(AppSection.CAJA_INICIAL, uiState.pendingCajaInitialFundingInvoices.size)
                    }
                    if (uiState.pendingAdminDeliveryInvoices.isNotEmpty()) {
                        put(AppSection.CAJA_RECAUDACIONES, uiState.pendingAdminDeliveryInvoices.size)
                    }
                    val pendingFixedDiscountsCount = com.example.ui.screens.filterFixedPayCajaDiscounts(
                        discounts = uiState.scopedCollectionInvoiceDiscounts,
                        users = uiState.users,
                        collectionInvoices = uiState.scopedCollectionInvoices
                    ).count {
                        it.evaluationStatusEnum == com.example.data.local.InvoiceDiscountEvaluationStatus.PENDING_REVIEW
                    }
                    if (pendingFixedDiscountsCount > 0) {
                        put(AppSection.CAJA_DESCUENTOS, pendingFixedDiscountsCount)
                    }
                    if (uiState.pendingCajaLoanFundRequests.isNotEmpty()) {
                        put(AppSection.CAJA_GIROS_RRHH, uiState.pendingCajaLoanFundRequests.size)
                    }
                    val adminRolls = uiState.scopedAdminPaperRollAssignments.sumOf { it.remainingRollsToDistribute }
                    if (adminRolls > 0) put(AppSection.CAJA_ROLLOS_ADMINS, adminRolls)
                }
                UserRole.HR -> buildMap {
                    val tz = TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
                    val nowMs = uiState.serverClock.currentServerMillis()
                    val todayCobranza = com.example.data.repository.HrLoanEngine.computeDailyCollectionSummary(
                        loans = uiState.scopedLoans,
                        movements = uiState.scopedHrLoanFundMovements,
                        receipts = uiState.scopedPayrollReceipts,
                        users = uiState.users,
                        booths = uiState.booths,
                        rotatorAssignments = uiState.scopedRotatorBoothAssignments,
                        serverNowMillis = nowMs,
                        timeZone = tz
                    ).totalInstallmentsCount
                    val loansBadge = uiState.pendingCajaLoanFundRequests.size + todayCobranza
                    if (loansBadge > 0) put(AppSection.HR_LOANS, loansBadge)
                }
                UserRole.ADMINISTRATOR -> buildMap {
                    val deletedCount = uiState.activeDiscountDeletedAlerts.size
                    if (deletedCount > 0 && user.compEnum == CompensationType.FIXED) {
                        put(AppSection.ADMIN_DESCUENTOS, deletedCount)
                    }
                }
                else -> emptyMap()
            }
        }

        val mainMenuController = remember(userMenuLayout, effectiveMainDock, showMainMenu, user.id, user.role) {
            MenuLayoutController(
                layout = userMenuLayout,
                resolvedMainMenuDock = effectiveMainDock,
                showMainMenuPositionOption = showMainMenu && user.roleEnum != UserRole.CASHIER,
                onSetMainMenuDock = { dock ->
                    viewModel.updateUserMenuLayout(
                        transform = { it.copy(mainMenuDock = dock) },
                        feedbackMessage = if (dock == null) "Menú principal en posición automática" else "Menú principal reubicado a: ${dock.labelEs}"
                    )
                },
                onSetSubmenuDock = { dock ->
                    viewModel.updateUserMenuLayout(
                        transform = { it.copy(submenuDock = dock) },
                        feedbackMessage = "Submenú reubicado a: ${dock.labelEs}"
                    )
                },
                onReorderMainMenu = { newOrder ->
                    viewModel.updateUserMenuLayout(
                        transform = { it.copy(mainMenuOrder = newOrder) },
                        feedbackMessage = "Orden del menú principal guardado"
                    )
                },
                onReorderSubmenu = { screenKey, newOrder ->
                    viewModel.updateUserMenuLayout(
                        transform = {
                            val updated = it.submenuOrders.toMutableMap()
                            updated[screenKey] = newOrder
                            it.copy(submenuOrders = updated)
                        },
                        feedbackMessage = "Orden del submenú guardado"
                    )
                },
                onResetLayout = { viewModel.resetUserMenuLayout() },
                onActiveDragBannerChanged = { activeDragBanner = it },
                onActivePrimaryScreenChanged = { title, icon ->
                    activePrimarySubmenuTitle = title
                    activePrimarySubmenuIcon = icon
                }
            )
        }

        CompositionLocalProvider(LocalMenuLayoutController provides mainMenuController) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = if (user.roleEnum.isStandardSeller) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets,
            topBar = {
                if (!user.roleEnum.isStandardSeller) {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                titleContentColor = MaterialTheme.colorScheme.onPrimary,
                                actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            title = {
                                val scheme = MaterialTheme.colorScheme
                                val activeScreenTitle = activePrimarySubmenuTitle
                                    ?: currentSection.labelForRole(user.roleEnum)
                                val activeScreenIcon = activePrimarySubmenuIcon
                                    ?: currentSection.iconForRole(user.roleEnum)

                                Column(
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    AnimatedContent(
                                        targetState = activeScreenTitle to activeScreenIcon,
                                        transitionSpec = {
                                            (fadeIn(tween(180)) + slideInVertically(tween(180)) { -it / 4 }) togetherWith
                                                (fadeOut(tween(140)) + slideOutVertically(tween(140)) { it / 4 })
                                        },
                                        label = "topbar_selected_screen_heading"
                                    ) { (screenTitle, screenIcon) ->
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = scheme.primaryContainer,
                                            border = BorderStroke(
                                                width = 1.25.dp,
                                                color = scheme.secondary.copy(alpha = 0.9f)
                                            ),
                                            shadowElevation = 2.dp,
                                            modifier = Modifier.testTag("topbar_selected_screen_badge")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(7.dp),
                                                    color = scheme.secondary
                                                ) {
                                                    Icon(
                                                        imageVector = screenIcon,
                                                        contentDescription = null,
                                                        tint = scheme.onSecondary,
                                                        modifier = Modifier
                                                            .padding(4.dp)
                                                            .size(15.dp)
                                                    )
                                                }
                                                Text(
                                                    text = screenTitle,
                                                    style = MaterialTheme.typography.headlineSmall.copy(
                                                        fontWeight = FontWeight.ExtraBold,
                                                        letterSpacing = (-0.25).sp,
                                                        lineHeight = 24.sp
                                                    ),
                                                    color = scheme.onPrimaryContainer,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.testTag("topbar_selected_screen_title")
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append(user.fullName)
                                            if (user.assignedRaffleName.isNotBlank()) {
                                                append(" • ")
                                                append(user.assignedRaffleName)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onPrimary.copy(alpha = 0.88f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("topbar_user_subtitle")
                                    )
                                }
                            },
                            actions = {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                                ) {
                                    RoleChip(role = user.roleEnum, isExternal = user.isExternalRental)
                                }
                                IconButton(
                                    onClick = { showGlobalThemeDialog = true },
                                    modifier = Modifier.testTag("global_theme_picker_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Palette,
                                        contentDescription = "Tema de colores"
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.logout(timedOut = false) },
                                    modifier = Modifier.testTag("logout_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Logout,
                                        contentDescription = "Cerrar sesión"
                                    )
                                }
                            }
                        )
                        if (user.roleEnum == UserRole.ADMINISTRATOR) {
                            val isCommissionAdmin = user.compEnum == CompensationType.PERCENTAGE
                            val monthlySalary = if (user.monthlyFixedSalary > 0.0) user.monthlyFixedSalary else (user.dailyWage * 30.0)
                            val paymentTypeLabel = if (isCommissionAdmin) {
                                "Tipo Comisión"
                            } else if (user.isBiweeklyFixedSalary) {
                                "Pago Fijo Quincenal"
                            } else {
                                "Pago Fijo"
                            }
                            val rateOrSalaryLabel = if (isCommissionAdmin) {
                                "Comisión: ${"%.1f".format(Locale.US, user.commissionPct)}%"
                            } else if (user.isBiweeklyFixedSalary && user.biweeklyFixedSalary > 0.0) {
                                "Salario: ${formatMoney(user.biweeklyFixedSalary)}"
                            } else if (monthlySalary > 0.0) {
                                "Salario: ${formatMoney(monthlySalary)}"
                            } else {
                                "Sin comisión %"
                            }
                            val opExpenseLabel = "Gastos Op.: ${"%.1f".format(Locale.US, user.operationalExpensePct)}%"

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.primary)
                                    .horizontalScroll(rememberScrollState())
                                    .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                                    .testTag("admin_topbar_compensation_strip"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isCommissionAdmin) Icons.Default.Percent else Icons.Default.Payments,
                                            contentDescription = "Tipo de pago",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = paymentTypeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            maxLines = 1
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = rateOrSalaryLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = opExpenseLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(MaterialTheme.colorScheme.secondary)
                        )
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
                                    color = onAlertHeader
                                )
                            }
                        }
                        val negativeCajaAlerts = uiState.activeSellerNegativeCajaAlerts
                        if (negativeCajaAlerts.isNotEmpty() && (user.roleEnum == UserRole.ADMINISTRATOR || user.roleEnum.isExecutive)) {
                            val boothsMap = remember(uiState.booths) { uiState.booths.associateBy { it.id } }
                            val usersMap = remember(uiState.users) { uiState.users.associateBy { it.id } }
                            GlobalAdminNegativeCajaPriorityBar(
                                alerts = negativeCajaAlerts,
                                boothsById = boothsMap,
                                usersById = usersMap,
                                coveringInvoicesByAlertId = uiState.coveringPayoutInvoicesByNegativeAlertId,
                                canForceClose = user.roleEnum.isExecutive,
                                onCloseAlert = { alert -> viewModel.resolveFraudAlert(alert) },
                                onClick = { showNegativeCajaPriorityDialog = true }
                            )
                        }
                        val paperEmergencies = uiState.activePaperRollEmergencyAlerts
                        if (paperEmergencies.isNotEmpty() && (user.roleEnum == UserRole.ADMINISTRATOR || user.roleEnum.isExecutive)) {
                            val alertHeader = notificationHeaderColor(SystemNotificationKind.ALERT)
                            val onAlertHeader = panelHeaderContentColor(alertHeader)
                            Surface(
                                onClick = { currentSection = AppSection.OPERATIONS },
                                color = alertHeader,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("global_admin_paper_roll_emergency_bar")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.WarningAmber,
                                        contentDescription = "Emergencia de rollos",
                                        tint = onAlertHeader,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "EMERGENCIA ROLLOS (${paperEmergencies.size}): Puesto en mínimo de papel. Toque para reabastecer en Gestión → Rollos.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = onAlertHeader,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        if (showMainMenu && effectiveMainDock == MenuDockPosition.TOP) {
                            MainMenuHorizontalBar(
                                sections = allowedSections,
                                currentSection = currentSection,
                                userRole = user.roleEnum,
                                adminUnreadCount = adminUnreadCount,
                                adminRecaudacionesAlertCount = adminRecaudacionesAlertCount,
                                adminCajaHandoverBadgeCount = adminCajaHandoverBadgeCount,
                                rollAlertsCount = rollAlertsCount,
                                cajaSectionBadges = cajaSectionBadges,
                                isBottomBar = false,
                                onSelectSection = { currentSection = it },
                                onReorderSections = { newOrder -> mainMenuController.onReorderMainMenu(newOrder) },
                                onDockDragged = { dock -> mainMenuController.onSetMainMenuDock(dock) },
                                onBannerChanged = { activeDragBanner = it }
                            )
                        }
                    }
                }
            },
            bottomBar = {
                if (showMainMenu && effectiveMainDock == MenuDockPosition.BOTTOM) {
                    MainMenuHorizontalBar(
                        sections = allowedSections,
                        currentSection = currentSection,
                        userRole = user.roleEnum,
                        adminUnreadCount = adminUnreadCount,
                        adminRecaudacionesAlertCount = adminRecaudacionesAlertCount,
                        adminCajaHandoverBadgeCount = adminCajaHandoverBadgeCount,
                        rollAlertsCount = rollAlertsCount,
                        cajaSectionBadges = cajaSectionBadges,
                        isBottomBar = true,
                        onSelectSection = { currentSection = it },
                        onReorderSections = { newOrder -> mainMenuController.onReorderMainMenu(newOrder) },
                        onDockDragged = { dock -> mainMenuController.onSetMainMenuDock(dock) },
                        onBannerChanged = { activeDragBanner = it }
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showMainMenu && effectiveMainDock == MenuDockPosition.LEFT) {
                    MainMenuVerticalRail(
                        sections = allowedSections,
                        currentSection = currentSection,
                        userRole = user.roleEnum,
                        adminUnreadCount = adminUnreadCount,
                        adminRecaudacionesAlertCount = adminRecaudacionesAlertCount,
                        adminCajaHandoverBadgeCount = adminCajaHandoverBadgeCount,
                        rollAlertsCount = rollAlertsCount,
                        cajaSectionBadges = cajaSectionBadges,
                        isRightEdge = false,
                        onSelectSection = { currentSection = it },
                        onReorderSections = { newOrder -> mainMenuController.onReorderMainMenu(newOrder) },
                        onDockDragged = { dock -> mainMenuController.onSetMainMenuDock(dock) },
                        onBannerChanged = { activeDragBanner = it }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    when (currentSection) {
                        AppSection.DASHBOARD -> DashboardAndRiskScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.POS -> PosSalesScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.OPERATIONS -> OperationsAndUsersScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.ADMIN_MESSAGES -> AdminBoothMessagesScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.FINANCE -> FinanceAndCashierScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.CAJA_DASHBOARD,
                        AppSection.CAJA_VAULT,
                        AppSection.CAJA_COBRO_ADMINS,
                        AppSection.CAJA_INICIAL,
                        AppSection.CAJA_COBRO_ROTADOR,
                        AppSection.CAJA_RECAUDACIONES,
                        AppSection.CAJA_DESCUENTOS,
                        AppSection.CAJA_GIROS_RRHH,
                        AppSection.CAJA_ROLLOS_ADMINS,
                        AppSection.CAJA_GASTOS_PAPEL -> FinanceAndCashierScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            forcedSubTab = currentSection.cajaSubTab,
                            onRequestSubTabSwitch = { targetTab ->
                                val targetSection = AppSection.entries.firstOrNull { it.cajaSubTab == targetTab }
                                if (targetSection != null && targetSection in allowedSections) {
                                    currentSection = targetSection
                                }
                            }
                        )
                        AppSection.ADMIN_BALANCE_GRL -> AdminBalanceGrlScreen(
                            uiState = uiState,
                            onOpenAdminCaja = { currentSection = AppSection.ADMIN_CAJA },
                            onOpenCollections = { currentSection = AppSection.FINANCE }
                        )
                        AppSection.ADMIN_DASHBOARD -> AdminSellerDashboardScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            onOpenCollections = { currentSection = AppSection.FINANCE }
                        )
                        AppSection.ADMIN_CAJA -> AdminCajaManagementScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            onOpenGOperatDiscounts = { currentSection = AppSection.ADMIN_G_OPERAT }
                        )
                        AppSection.ADMIN_DESCUENTOS -> AdminDescuentosScreen(
                            uiState = uiState,
                            viewModel = viewModel
                        )
                        AppSection.ADMIN_PAGOS -> AdminPagosScreen(
                            uiState = uiState,
                            viewModel = viewModel
                        )
                        AppSection.ADMIN_FINANCES -> AdminFinancesScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            onOpenProjections = { currentSection = AppSection.ADMIN_PROJECTIONS }
                        )
                        AppSection.ADMIN_G_OPERAT -> AdminGOperatScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.ADMIN_PROJECTIONS -> AdminProjectionsScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.ADMIN_NOMINA -> AdminNominaScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.HR -> HrPayrollScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.HR_USERS,
                        AppSection.HR_PAYROLL,
                        AppSection.HR_INCOME,
                        AppSection.HR_LIQUIDATION,
                        AppSection.HR_ANALYTICS,
                        AppSection.HR_HOLIDAYS,
                        AppSection.HR_HISTORY,
                        AppSection.HR_SUBSTITUTES,
                        AppSection.HR_ATTENDANCE,
                        AppSection.HR_LOANS -> HrPayrollScreen(
                            uiState = uiState,
                            viewModel = viewModel,
                            forcedSubTab = currentSection.hrSubTab,
                            onRequestSubTabSwitch = { targetTab ->
                                val targetSection = AppSection.entries.firstOrNull { it.hrSubTab == targetTab }
                                if (targetSection != null && targetSection in allowedSections) {
                                    currentSection = targetSection
                                }
                            }
                        )
                        AppSection.AUDIT -> AuditAndBrandingScreen(uiState = uiState, viewModel = viewModel)
                        AppSection.PRINTER_CONFIG -> BasicReportPrinterConfigScreen(
                            departmentLabel = user.roleEnum.labelEs,
                            currentConfig = uiState.systemPrefs.printerConfig,
                            viewModel = viewModel
                        )
                        AppSection.CHANGE_PASSWORD -> DepartmentChangePasswordScreen(
                            user = user,
                            viewModel = viewModel
                        )
                    }
                }

                if (showMainMenu && effectiveMainDock == MenuDockPosition.RIGHT) {
                    MainMenuVerticalRail(
                        sections = allowedSections,
                        currentSection = currentSection,
                        userRole = user.roleEnum,
                        adminUnreadCount = adminUnreadCount,
                        adminRecaudacionesAlertCount = adminRecaudacionesAlertCount,
                        adminCajaHandoverBadgeCount = adminCajaHandoverBadgeCount,
                        rollAlertsCount = rollAlertsCount,
                        cajaSectionBadges = cajaSectionBadges,
                        isRightEdge = true,
                        onSelectSection = { currentSection = it },
                        onReorderSections = { newOrder -> mainMenuController.onReorderMainMenu(newOrder) },
                        onDockDragged = { dock -> mainMenuController.onSetMainMenuDock(dock) },
                        onBannerChanged = { activeDragBanner = it }
                    )
                }
            }
        }
        } // end CompositionLocalProvider

        MenuDragFloatingFeedbackBanner(
            banner = activeDragBanner,
            modifier = Modifier
                .align(Alignment.Center)
                .zIndex(50f)
        )

        if (showGlobalThemeDialog) {
            AppThemePickerDialog(
                currentThemeKey = uiState.systemPrefs.sellerThemeKey,
                onSelectPalette = { palette ->
                    viewModel.updateSellerTheme(palette.name, palette.labelEs)
                },
                onDismiss = { showGlobalThemeDialog = false }
            )
        }

        val activeNegAlerts = uiState.activeSellerNegativeCajaAlerts
        if (showNegativeCajaPriorityDialog && activeNegAlerts.isNotEmpty()) {
            val boothsMap = remember(uiState.booths) { uiState.booths.associateBy { it.id } }
            val usersMap = remember(uiState.users) { uiState.users.associateBy { it.id } }
            val tz = remember(uiState.authoritativeTimeZoneId) {
                TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
            }
            SellerNegativeCajaPriorityDialog(
                alerts = activeNegAlerts,
                boothsById = boothsMap,
                usersById = usersMap,
                timeZone = tz,
                coveringInvoicesByAlertId = uiState.coveringPayoutInvoicesByNegativeAlertId,
                canForceClose = user.roleEnum.isExecutive,
                onGoToRecaudaciones = {
                    showNegativeCajaPriorityDialog = false
                    currentSection = if (user.roleEnum == UserRole.CASHIER) AppSection.CAJA_RECAUDACIONES else AppSection.FINANCE
                },
                onResolveAlert = { alert ->
                    viewModel.resolveFraudAlert(alert)
                    if (activeNegAlerts.size <= 1) {
                        showNegativeCajaPriorityDialog = false
                    }
                },
                onDismiss = { showNegativeCajaPriorityDialog = false }
            )
        }

        // Global Shift-End Sales Matrix host: automatically opens over ANY screen/sub-tab/dialog
        // whenever a seller/rotator draw finishes (strictly validated with internet server time).
        if (user.roleEnum.isStandardSeller) {
            GlobalSellerShiftFinishedMatrixHost(
                uiState = uiState,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun MainMenuHorizontalBar(
    sections: List<AppSection>,
    currentSection: AppSection,
    userRole: UserRole,
    adminUnreadCount: Int,
    adminRecaudacionesAlertCount: Int,
    adminCajaHandoverBadgeCount: Int,
    rollAlertsCount: Int,
    cajaSectionBadges: Map<AppSection, Int>,
    isBottomBar: Boolean,
    onSelectSection: (AppSection) -> Unit,
    onReorderSections: (List<String>) -> Unit,
    onDockDragged: (MenuDockPosition) -> Unit,
    onBannerChanged: (MenuDragBannerState?) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val isScrollable = sections.size >= 6
    val scrollState = rememberScrollState()
    val sectionsByRoute = remember(sections) { sections.associateBy { it.route } }
    val baseKeys = remember(sections) { sections.map { it.route } }
    val labelsByKey = remember(sections, userRole) {
        sections.associate { it.route to it.labelForRole(userRole) }
    }
    val currentDock = if (isBottomBar) MenuDockPosition.BOTTOM else MenuDockPosition.TOP
    val dragState = rememberMenuBarDragState(
        keys = baseKeys,
        labels = labelsByKey,
        isHorizontal = true,
        currentDock = currentDock,
        allowDockRelocation = userRole != UserRole.CASHIER,
        barTitle = "Menú Principal",
        onReorder = onReorderSections,
        onRelocateDock = onDockDragged,
        onBannerChanged = onBannerChanged
    )

    if (isScrollable) {
        MenuDragAutoScrollEffect(
            dragState = dragState,
            scrollState = scrollState,
            isHorizontal = true
        )
    }

    val displayedSections = remember(dragState.draggingKey, dragState.workingKeys, sectionsByRoute, sections) {
        if (dragState.isDragging && dragState.workingKeys.isNotEmpty()) {
            dragState.workingKeys.mapNotNull { sectionsByRoute[it] }
        } else {
            sections
        }
    }

    Surface(
        color = scheme.surfaceContainer,
        tonalElevation = 3.dp,
        shadowElevation = if (isBottomBar) 6.dp else 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(if (isBottomBar) "main_menu_dock_bottom" else "main_menu_dock_top")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (isBottomBar) {
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isBottomBar) Modifier.windowInsetsPadding(WindowInsets.navigationBars) else Modifier)
                    .onGloballyPositioned { coords -> dragState.updateViewportBounds(coords) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (isScrollable) Modifier.horizontalScroll(scrollState, enabled = !dragState.isDragging)
                            else Modifier
                        )
                        .onGloballyPositioned { coords -> dragState.updateContentContainerCoords(coords) }
                        .pointerInput(dragState) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { localOffset -> dragState.onDragStart(localOffset, haptic) },
                                onDragEnd = { dragState.onDragEnd() },
                                onDragCancel = { dragState.onDragCancel() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragState.onDrag(dragAmount, haptic)
                                }
                            )
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    displayedSections.forEach { sec ->
                        key(sec.route) {
                            val isBeingDragged = dragState.draggingKey == sec.route
                            val scale by animateFloatAsState(
                                targetValue = if (isBeingDragged) 1.07f else 1f,
                                animationSpec = spring(stiffness = 500f),
                                label = "main_menu_item_drag_scale"
                            )
                            val translation = dragState.visualTranslationFor(sec.route)
                            val secLabel = sec.labelForRole(userRole)
                            val secIcon = sec.iconForRole(userRole)
                            Box(
                                modifier = Modifier
                                    .then(
                                        if (isScrollable) Modifier.widthIn(min = 76.dp)
                                        else Modifier.weight(1f)
                                    )
                                    .zIndex(if (isBeingDragged) 20f else 0f)
                                    .onGloballyPositioned { coords ->
                                        dragState.updateItemSlotBounds(sec.route, coords)
                                    }
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = translation.x
                                        translationY = if (isBeingDragged) translation.y.coerceIn(-48f, 48f) else 0f
                                        shadowElevation = if (isBeingDragged) 12.dp.toPx() else 0f
                                        alpha = if (dragState.isDragging && !isBeingDragged) 0.78f else 1f
                                    }
                            ) {
                                SolidMainMenuNavItem(
                                    selected = currentSection == sec,
                                    isDragging = isBeingDragged,
                                    label = secLabel,
                                    icon = secIcon,
                                    section = sec,
                                    adminUnreadCount = adminUnreadCount,
                                    adminRecaudacionesAlertCount = adminRecaudacionesAlertCount,
                                    adminCajaHandoverBadgeCount = adminCajaHandoverBadgeCount,
                                    rollAlertsCount = rollAlertsCount,
                                    cajaSectionBadgeCount = cajaSectionBadges[sec] ?: 0,
                                    compactLabel = sections.size >= 5,
                                    onClick = {
                                        if (!dragState.shouldIgnoreClick()) {
                                            onSelectSection(sec)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("nav_${sec.route}")
                                )
                            }
                        }
                    }
                }
            }
            if (!isBottomBar) {
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
private fun MainMenuVerticalRail(
    sections: List<AppSection>,
    currentSection: AppSection,
    userRole: UserRole,
    adminUnreadCount: Int,
    adminRecaudacionesAlertCount: Int,
    adminCajaHandoverBadgeCount: Int,
    rollAlertsCount: Int,
    cajaSectionBadges: Map<AppSection, Int>,
    isRightEdge: Boolean,
    onSelectSection: (AppSection) -> Unit,
    onReorderSections: (List<String>) -> Unit,
    onDockDragged: (MenuDockPosition) -> Unit,
    onBannerChanged: (MenuDragBannerState?) -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val sectionsByRoute = remember(sections) { sections.associateBy { it.route } }
    val baseKeys = remember(sections) { sections.map { it.route } }
    val labelsByKey = remember(sections, userRole) {
        sections.associate { it.route to it.labelForRole(userRole) }
    }
    val currentDock = if (isRightEdge) MenuDockPosition.RIGHT else MenuDockPosition.LEFT
    val dragState = rememberMenuBarDragState(
        keys = baseKeys,
        labels = labelsByKey,
        isHorizontal = false,
        currentDock = currentDock,
        allowDockRelocation = true,
        barTitle = "Menú Principal",
        onReorder = onReorderSections,
        onRelocateDock = onDockDragged,
        onBannerChanged = onBannerChanged
    )

    MenuDragAutoScrollEffect(
        dragState = dragState,
        scrollState = scrollState,
        isHorizontal = false
    )

    val displayedSections = remember(dragState.draggingKey, dragState.workingKeys, sectionsByRoute, sections) {
        if (dragState.isDragging && dragState.workingKeys.isNotEmpty()) {
            dragState.workingKeys.mapNotNull { sectionsByRoute[it] }
        } else {
            sections
        }
    }

    Surface(
        color = scheme.surfaceContainer,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxHeight()
            .testTag(if (isRightEdge) "main_menu_dock_right" else "main_menu_dock_left")
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            if (isRightEdge) {
                VerticalDivider(color = scheme.outlineVariant.copy(alpha = 0.65f))
            }
            Box(
                modifier = Modifier
                    .width(86.dp)
                    .fillMaxHeight()
                    .onGloballyPositioned { coords -> dragState.updateViewportBounds(coords) }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(scrollState, enabled = !dragState.isDragging)
                        .onGloballyPositioned { coords -> dragState.updateContentContainerCoords(coords) }
                        .pointerInput(dragState) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { localOffset -> dragState.onDragStart(localOffset, haptic) },
                                onDragEnd = { dragState.onDragEnd() },
                                onDragCancel = { dragState.onDragCancel() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    dragState.onDrag(dragAmount, haptic)
                                }
                            )
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    displayedSections.forEach { sec ->
                        key(sec.route) {
                            val isBeingDragged = dragState.draggingKey == sec.route
                            val scale by animateFloatAsState(
                                targetValue = if (isBeingDragged) 1.07f else 1f,
                                animationSpec = spring(stiffness = 500f),
                                label = "main_rail_item_drag_scale"
                            )
                            val translation = dragState.visualTranslationFor(sec.route)
                            val secLabel = sec.labelForRole(userRole)
                            val secIcon = sec.iconForRole(userRole)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isBeingDragged) 20f else 0f)
                                    .onGloballyPositioned { coords ->
                                        dragState.updateItemSlotBounds(sec.route, coords)
                                    }
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                        translationX = if (isBeingDragged) translation.x.coerceIn(-48f, 48f) else 0f
                                        translationY = translation.y
                                        shadowElevation = if (isBeingDragged) 12.dp.toPx() else 0f
                                        alpha = if (dragState.isDragging && !isBeingDragged) 0.78f else 1f
                                    }
                            ) {
                                SolidMainMenuNavItem(
                                    selected = currentSection == sec,
                                    isDragging = isBeingDragged,
                                    label = secLabel,
                                    icon = secIcon,
                                    section = sec,
                                    adminUnreadCount = adminUnreadCount,
                                    adminRecaudacionesAlertCount = adminRecaudacionesAlertCount,
                                    adminCajaHandoverBadgeCount = adminCajaHandoverBadgeCount,
                                    rollAlertsCount = rollAlertsCount,
                                    cajaSectionBadgeCount = cajaSectionBadges[sec] ?: 0,
                                    compactLabel = true,
                                    onClick = {
                                        if (!dragState.shouldIgnoreClick()) {
                                            onSelectSection(sec)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("rail_${sec.route}")
                                )
                            }
                        }
                    }
                }
            }
            if (!isRightEdge) {
                VerticalDivider(color = scheme.outlineVariant.copy(alpha = 0.65f))
            }
        }
    }
}

@Composable
private fun SolidMainMenuNavItem(
    selected: Boolean,
    isDragging: Boolean = false,
    label: String,
    icon: ImageVector,
    section: AppSection,
    adminUnreadCount: Int,
    adminRecaudacionesAlertCount: Int,
    adminCajaHandoverBadgeCount: Int,
    rollAlertsCount: Int,
    cajaSectionBadgeCount: Int = 0,
    compactLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = MaterialTheme.colorScheme
    val containerColor = when {
        selected -> scheme.primary
        isDragging -> scheme.secondaryContainer
        else -> Color.Transparent
    }
    val contentColor = when {
        selected -> scheme.onPrimary
        isDragging -> scheme.onSecondaryContainer
        else -> scheme.onSurfaceVariant
    }

    Surface(
        selected = selected,
        onClick = onClick,
        color = containerColor,
        contentColor = contentColor,
        shape = RoundedCornerShape(14.dp),
        shadowElevation = if (selected || isDragging) 5.dp else 0.dp,
        border = when {
            isDragging -> BorderStroke(2.dp, scheme.primary)
            selected -> BorderStroke(1.5.dp, scheme.secondary)
            else -> null
        },
        modifier = modifier.heightIn(min = 54.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(scheme.secondary)
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (section == AppSection.OPERATIONS && adminUnreadCount > 0) {
                    BadgedBox(badge = { Badge { Text("$adminUnreadCount") } }) {
                        Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(22.dp))
                    }
                } else if (section == AppSection.FINANCE && adminRecaudacionesAlertCount > 0) {
                    BadgedBox(badge = { Badge(containerColor = RiskRed, contentColor = Color.White) { Text("$adminRecaudacionesAlertCount") } }) {
                        Icon(icon, contentDescription = "$label ($adminRecaudacionesAlertCount pendientes)", tint = contentColor, modifier = Modifier.size(22.dp))
                    }
                } else if (section == AppSection.ADMIN_CAJA && adminCajaHandoverBadgeCount > 0) {
                    BadgedBox(badge = { Badge(containerColor = ImperialTeal, contentColor = Color.White) { Text("$adminCajaHandoverBadgeCount") } }) {
                        Icon(icon, contentDescription = "$label ($adminCajaHandoverBadgeCount por entregar)", tint = contentColor, modifier = Modifier.size(22.dp))
                    }
                } else if (section == AppSection.ADMIN_G_OPERAT && rollAlertsCount > 0) {
                    BadgedBox(badge = { Badge(containerColor = RiskRed, contentColor = Color.White) { Text("$rollAlertsCount") } }) {
                        Icon(icon, contentDescription = "$label ($rollAlertsCount alertas de rollos)", tint = contentColor, modifier = Modifier.size(22.dp))
                    }
                } else if (cajaSectionBadgeCount > 0) {
                    BadgedBox(badge = { Badge(containerColor = RiskRed, contentColor = Color.White) { Text("$cajaSectionBadgeCount") } }) {
                        Icon(icon, contentDescription = "$label ($cajaSectionBadgeCount)", tint = contentColor, modifier = Modifier.size(22.dp))
                    }
                } else {
                    Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(22.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = if (compactLabel) 10.5.sp else 11.sp
                    ),
                    color = contentColor,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}


