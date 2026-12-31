package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.*
import com.example.ui.components.DockableSubmenuLayout
import com.example.ui.components.LocalMenuLayoutController
import com.example.ui.components.SubmenuNavItem
import com.example.ui.components.formatMoney
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

enum class RotatorPortalMode {
    HUB,
    GESTION,
    VENTA
}

enum class RotatorGestionMenu(
    val routeKey: String,
    val labelEs: String,
    val icon: ImageVector
) {
    MOVIMIENTOS("movimientos", "Movimientos", Icons.Default.ReceiptLong),
    CONTABILIDAD("contabilidad", "Contabilidad", Icons.Default.AccountBalanceWallet),
    FACTURACION("facturacion", "Facturación", Icons.Default.Description),
    GANANCIAS("ganancias", "Ganancias", Icons.Default.TrendingUp),
    CALENDARIO("calendario", "Calendario", Icons.Default.CalendarMonth),
    MENSAJES("mensajes", "Mensajes", Icons.Default.Forum),
    IMPRESORA("impresora", "Impresora", Icons.Default.Print),
    CONTRASENA("contrasena", "Contraseña", Icons.Default.Key)
}

/**
 * Dedicated Rotator Department ("Departamento del Rotador"):
 * - Shown immediately upon login for `UserRole.ROTATOR`.
 * - Offers two modes:
 *   1. **Venta (POS)**: unlocked ONLY when the Rotator currently has an active unblocked assigned booth.
 *   2. **Gestión**: ALWAYS available with 5 complete menus (Movimientos, Contabilidad, Facturación, Ganancias, Calendario).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RotatorPortalScreen(
    uiState: MainUiState,
    viewModel: MainViewModel,
    onOpenThemeDialog: () -> Unit = {}
) {
    val user = uiState.currentUser ?: return
    if (user.roleEnum != UserRole.ROTATOR) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Acceso exclusivo para usuarios de tipo Rotador.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    val effectiveTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val serverNowMillis = uiState.serverClock.currentServerMillis()

    var portalMode by remember(user.id) { mutableStateOf(RotatorPortalMode.HUB) }
    var activeGestionMenu by remember(user.id) { mutableStateOf(RotatorGestionMenu.MOVIMIENTOS) }
    var invoiceToPay by remember { mutableStateOf<RotatorCashCollectionEntity?>(null) }
    var showSubmitCajaDialog by remember { mutableStateOf(false) }
    var viewingReceipt by remember { mutableStateOf<RotatorCashCollectionEntity?>(null) }

    val accessState = remember(
        user,
        uiState.booths,
        uiState.scopedRotatorBoothAssignments,
        uiState.scopedDraws,
        uiState.systemPrefs.activeSellerBoothSessions,
        serverNowMillis / 30_000L,
        effectiveTimeZone.id
    ) {
        RotatorPortalEngine.evaluateRotatorPortalAccess(
            rotator = user,
            tenantBooths = uiState.booths.filter { it.tenantId == uiState.activeTenantId },
            assignments = uiState.scopedRotatorBoothAssignments,
            draws = uiState.scopedDraws,
            activeSellerBoothSessions = uiState.systemPrefs.activeSellerBoothSessions,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
    }

    val workspace = remember(
        user,
        uiState.activeTenantId,
        uiState.users,
        uiState.booths,
        uiState.scopedDraws,
        uiState.tickets,
        uiState.winningNumberSales,
        uiState.scopedDeletedTicketReports,
        uiState.scopedRotatorBoothAssignments,
        uiState.dailyDrawRegistry,
        uiState.finishedDrawRecords,
        uiState.scopedRotatorCashCollections,
        uiState.scopedDeletedRotatorCashCollections,
        serverNowMillis / 30_000L,
        effectiveTimeZone.id
    ) {
        RotatorCollectionEngine.buildRotatorCollectionWorkspace(
            rotatorId = user.id,
            actor = user,
            tenantId = uiState.activeTenantId,
            users = uiState.users,
            scopedBooths = uiState.booths,
            allBooths = uiState.booths,
            draws = uiState.scopedDraws,
            tickets = uiState.tickets,
            winningNumberSales = uiState.winningNumberSales,
            deletedTicketReports = uiState.scopedDeletedTicketReports,
            assignments = uiState.scopedRotatorBoothAssignments,
            dailyRegistry = uiState.dailyDrawRegistry,
            finishedRecords = uiState.finishedDrawRecords,
            pastCollections = uiState.scopedRotatorCashCollections,
            deletedCollections = uiState.scopedDeletedRotatorCashCollections,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
    }

    val todayCalendarCounts = remember(
        user.id,
        uiState.scopedRotatorBoothAssignments,
        uiState.booths,
        uiState.scopedDraws,
        uiState.users,
        serverNowMillis / 60_000L,
        effectiveTimeZone.id
    ) {
        val cal = Calendar.getInstance(effectiveTimeZone).apply { timeInMillis = serverNowMillis }
        val snap = RotatorPortalEngine.buildRotatorCalendarMonth(
            rotatorId = user.id,
            year = cal.get(Calendar.YEAR),
            monthZeroBased = cal.get(Calendar.MONTH),
            assignments = uiState.scopedRotatorBoothAssignments,
            booths = uiState.booths,
            draws = uiState.scopedDraws,
            users = uiState.users,
            serverNowMillis = serverNowMillis,
            timeZone = effectiveTimeZone
        )
        snap.activeTodayCount to snap.upcomingCount
    }

    BackHandler(enabled = portalMode != RotatorPortalMode.HUB) {
        portalMode = RotatorPortalMode.HUB
    }

    when (portalMode) {
        RotatorPortalMode.VENTA -> {
            if (!accessState.canEnterSalesMode) {
                // Auto-guard if assignment expired or titular seller became active
                RotatorSalesLockedFallback(
                    reason = accessState.salesUnavailableReason,
                    onGoToGestion = { portalMode = RotatorPortalMode.GESTION },
                    onGoToHub = { portalMode = RotatorPortalMode.HUB }
                )
            } else {
                PosSalesScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onSwitchToRotatorGestion = { portalMode = RotatorPortalMode.GESTION }
                )
            }
        }

        RotatorPortalMode.HUB -> {
            RotatorDepartmentHubView(
                rotator = user,
                accessState = accessState,
                workspace = workspace,
                activeTodayShifts = todayCalendarCounts.first,
                upcomingShifts = todayCalendarCounts.second,
                unreadMessagesCount = uiState.sellerUnreadAdminMessagesCount,
                totalMessagesCount = uiState.sellerAdminMessagesHistory.size,
                onEnterVenta = {
                    if (accessState.canEnterSalesMode) {
                        portalMode = RotatorPortalMode.VENTA
                    }
                },
                onEnterGestionMenu = { menu ->
                    activeGestionMenu = menu
                    portalMode = RotatorPortalMode.GESTION
                },
                onOpenThemeDialog = onOpenThemeDialog,
                onLogout = { viewModel.logout() }
            )
        }

        RotatorPortalMode.GESTION -> {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            ) {
                // Branded Gestión Top Bar harmonized with the user's selected theme
                val scheme = MaterialTheme.colorScheme
                Surface(
                    color = scheme.primary,
                    contentColor = scheme.onPrimary,
                    shadowElevation = 3.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = { portalMode = RotatorPortalMode.HUB },
                                modifier = Modifier.testTag("rotator_gestion_back_hub_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Volver al menú principal del rotador",
                                    tint = scheme.onPrimary
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = scheme.primaryContainer,
                                    border = BorderStroke(1.25.dp, scheme.secondary.copy(alpha = 0.9f)),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.testTag("rotator_topbar_selected_screen_badge")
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
                                                imageVector = activeGestionMenu.icon,
                                                contentDescription = null,
                                                tint = scheme.onSecondary,
                                                modifier = Modifier
                                                    .padding(4.dp)
                                                    .size(15.dp)
                                            )
                                        }
                                        Text(
                                            text = activeGestionMenu.labelEs,
                                            style = MaterialTheme.typography.headlineSmall.copy(
                                                fontWeight = FontWeight.ExtraBold,
                                                letterSpacing = (-0.25).sp,
                                                lineHeight = 24.sp
                                            ),
                                            color = scheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("rotator_topbar_selected_screen_title")
                                        )
                                    }
                                }
                                Text(
                                    text = "Gestión • ${user.fullName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onPrimary.copy(alpha = 0.88f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Surface(
                                color = if (accessState.canEnterSalesMode) RiskGreen else scheme.primaryContainer,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable(enabled = accessState.canEnterSalesMode) {
                                        portalMode = RotatorPortalMode.VENTA
                                    }
                                    .testTag("rotator_gestion_to_venta_btn")
                            ) {
                                val ventaContentColor = if (accessState.canEnterSalesMode) Color.White else scheme.onPrimaryContainer
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (accessState.canEnterSalesMode) Icons.Default.PointOfSale else Icons.Default.Lock,
                                        contentDescription = "Ir a Venta",
                                        tint = ventaContentColor,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = if (accessState.canEnterSalesMode) "Venta" else "Sin Puesto",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = ventaContentColor
                                    )
                                }
                            }

                            IconButton(
                                onClick = onOpenThemeDialog,
                                modifier = Modifier.testTag("rotator_gestion_theme_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Palette,
                                    contentDescription = "Tema de colores",
                                    tint = scheme.onPrimary
                                )
                            }

                            IconButton(
                                onClick = { viewModel.logout() },
                                modifier = Modifier.testTag("rotator_gestion_logout_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Cerrar sesión",
                                    tint = scheme.onPrimary
                                )
                            }
                        }
                    }
                }

                // Relocatable Gestión Submenu + Active Content
                val rotatorSubmenuItems = remember(
                    workspace.awaitingRotatorPaymentInvoices.size,
                    workspace.pendingPaymentInvoices.size,
                    todayCalendarCounts.first,
                    uiState.sellerUnreadAdminMessagesCount
                ) {
                    RotatorGestionMenu.entries.map { menu ->
                        val badgeCount = when (menu) {
                            RotatorGestionMenu.CONTABILIDAD -> workspace.awaitingRotatorPaymentInvoices.size
                            RotatorGestionMenu.FACTURACION -> workspace.pendingPaymentInvoices.size
                            RotatorGestionMenu.CALENDARIO -> todayCalendarCounts.first
                            RotatorGestionMenu.MENSAJES -> uiState.sellerUnreadAdminMessagesCount
                            else -> 0
                        }
                        SubmenuNavItem(
                            key = menu.routeKey,
                            label = menu.labelEs,
                            icon = menu.icon,
                            testTag = "rotator_menu_${menu.routeKey}",
                            badgeCount = badgeCount
                        )
                    }
                }

                DockableSubmenuLayout(
                    screenKey = "rotator_gestion",
                    screenTitle = "Gestión Rotador",
                    items = rotatorSubmenuItems,
                    selectedKey = activeGestionMenu.routeKey,
                    onSelect = { key ->
                        activeGestionMenu = RotatorGestionMenu.entries.firstOrNull { it.routeKey == key }
                            ?: RotatorGestionMenu.MOVIMIENTOS
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                ) {
                    when (activeGestionMenu) {
                        RotatorGestionMenu.MOVIMIENTOS -> RotatorMovimientosTab(
                            workspace = workspace,
                            timeZone = effectiveTimeZone
                        )

                        RotatorGestionMenu.CONTABILIDAD -> RotatorContabilidadTab(
                            workspace = workspace,
                            onPayRequiredInvoice = { invoiceToPay = it },
                            onSubmitCajaPayment = { showSubmitCajaDialog = true },
                            onViewInvoiceReceipt = { viewingReceipt = it },
                            onPrintLivePendingReport = { ctx ->
                                viewModel.printLiveRotatorPendingReport(ctx, workspace)
                            },
                            timeZone = effectiveTimeZone
                        )

                        RotatorGestionMenu.FACTURACION -> RotatorFacturacionTab(
                            workspace = workspace,
                            onPayRequiredInvoice = { invoiceToPay = it },
                            onViewInvoiceReceipt = { viewingReceipt = it },
                            onPrintInvoiceReceipt = { ctx, rec ->
                                viewModel.printRotatorCollectionReport(ctx, rec)
                            },
                            timeZone = effectiveTimeZone
                        )

                        RotatorGestionMenu.GANANCIAS -> RotatorGananciasTab(
                            rotator = user,
                            tenantId = uiState.activeTenantId,
                            tickets = uiState.tickets,
                            winningNumberSales = uiState.winningNumberSales,
                            booths = uiState.booths,
                            draws = uiState.scopedDraws,
                            assignments = uiState.scopedRotatorBoothAssignments,
                            nonWorkedShifts = uiState.scopedSellerNonWorkedShifts,
                            serverNowMillis = serverNowMillis,
                            timeZone = effectiveTimeZone
                        )

                        RotatorGestionMenu.CALENDARIO -> RotatorCalendarioTab(
                            rotatorId = user.id,
                            assignments = uiState.scopedRotatorBoothAssignments,
                            booths = uiState.booths,
                            draws = uiState.scopedDraws,
                            users = uiState.users,
                            serverNowMillis = serverNowMillis,
                            timeZone = effectiveTimeZone
                        )

                        RotatorGestionMenu.MENSAJES -> {
                            val assignedAdminLabel = remember(uiState.users, uiState.booths, uiState.scopedRotatorBoothAssignments, user.id, serverNowMillis) {
                                val adminIds = AdminBoothMessagingEngine.resolveAssignedAdminIdsForSeller(
                                    seller = user,
                                    tenantBooths = uiState.booths,
                                    rotatorAssignments = uiState.scopedRotatorBoothAssignments,
                                    serverNowMillis = serverNowMillis,
                                    timeZone = effectiveTimeZone
                                )
                                val names = adminIds.mapNotNull { id ->
                                    uiState.users.firstOrNull { it.id == id }?.fullName?.takeIf { it.isNotBlank() }
                                }
                                if (names.isEmpty()) "Administrador" else names.joinToString(", ")
                            }
                            SellerMessagesHistoryStandaloneView(
                                messages = uiState.sellerAdminMessagesHistory,
                                currentUserId = user.id,
                                assignedAdminName = assignedAdminLabel,
                                timeZone = effectiveTimeZone,
                                onAcknowledgeMessage = { msgId -> viewModel.acknowledgeAdminBoothMessage(msgId) },
                                onAcknowledgeAll = { viewModel.acknowledgeAllAdminBoothMessages() },
                                payrollVerifications = uiState.scopedAdminPayrollVerifications,
                                onConfirmPayrollVerification = { verif ->
                                    viewModel.confirmSellerPayrollVerification(
                                        verificationId = verif.id,
                                        confirmationNote = "Dato confirmado por el rotador"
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

                        RotatorGestionMenu.IMPRESORA -> BasicReportPrinterConfigScreen(
                            departmentLabel = "Departamento del Rotador",
                            currentConfig = uiState.systemPrefs.printerConfig,
                            viewModel = viewModel
                        )

                        RotatorGestionMenu.CONTRASENA -> DepartmentChangePasswordScreen(
                            user = user,
                            viewModel = viewModel
                        )
                    }
                }
            }
        }
    }

    // Dialog 1: Pay an Admin-required invoice (Discounts auto-deducted & recalculated, delivery amount locked)
    invoiceToPay?.let { inv ->
        RotatorInvoicePaymentSettlementDialog(
            dialogKey = inv.id,
            title = "Pagar Factura ${inv.collectionFolio}",
            subtitle = "Factura requerida por el Administrador ${inv.adminName} (${inv.includedDrawsCount} sorteo(s) terminados). Los descuentos declarados se descuentan y recalculan automáticamente en la factura:",
            totalSales = inv.totalSales,
            totalPrizesPaid = inv.totalPrizesPaid,
            commissionPct = inv.commissionPct,
            commissionDeduction = inv.commissionDeductionAmount,
            baseNetBeforeDiscounts = inv.effectiveBaseNetBeforeDiscounts,
            initialDiscounts = inv.parsedExpenseDiscounts,
            confirmButtonLabel = "Enviar Pago",
            confirmButtonTag = "rotator_confirm_pay_invoice_btn",
            confirmContainerColor = ImperialTeal,
            onDismiss = { invoiceToPay = null },
            onConfirm = { discounts, paymentNote ->
                viewModel.rotatorPayCollectionInvoice(
                    invoiceId = inv.id,
                    expenseDiscounts = discounts,
                    modifiedDeliveryAmount = null,
                    deliveryModificationNote = "",
                    paymentNote = paymentNote,
                    onPaid = { updated ->
                        invoiceToPay = null
                        viewingReceipt = updated
                    }
                )
            }
        )
    }

    // Dialog 2: Submit live Caja cash payment to Administrator (Discounts auto-deducted & recalculated, delivery amount locked)
    if (showSubmitCajaDialog) {
        RotatorInvoicePaymentSettlementDialog(
            dialogKey = "caja_${workspace.pendingDrawRows.size}_${workspace.pendingTotalSales}",
            title = "Entregar Caja al Administrador",
            subtitle = "Se generará una factura hacia ${workspace.adminName} por los ${workspace.pendingDrawRows.size} sorteo(s) terminados en caja. Los descuentos declarados se descuentan y recalculan automáticamente en la factura:",
            totalSales = workspace.pendingTotalSales,
            totalPrizesPaid = workspace.pendingTotalPrizesPaid,
            commissionPct = if (workspace.isCommissionRotator) workspace.rotatorCommissionPct else 0.0,
            commissionDeduction = workspace.pendingCommissionDeduction,
            baseNetBeforeDiscounts = workspace.pendingNetToCollect,
            initialDiscounts = emptyList(),
            confirmButtonLabel = "Enviar Pago",
            confirmButtonTag = "rotator_confirm_submit_caja_btn",
            confirmContainerColor = MidnightNavy,
            onDismiss = { showSubmitCajaDialog = false },
            onConfirm = { discounts, paymentNote ->
                viewModel.rotatorSubmitCajaPaymentToAdmin(
                    workspace = workspace,
                    expenseDiscounts = discounts,
                    modifiedDeliveryAmount = null,
                    deliveryModificationNote = "",
                    paymentNote = paymentNote,
                    onSubmitted = { rec ->
                        showSubmitCajaDialog = false
                        viewingReceipt = rec
                    }
                )
            }
        )
    }

    // Dialog 3: Persisted Audit Invoice Receipt Viewer + Printer
    viewingReceipt?.let { rec ->
        RotatorCollectionReceiptDialog(
            record = rec,
            timeZone = effectiveTimeZone,
            onPrintReport = { ctx, item -> viewModel.printRotatorCollectionReport(ctx, item) },
            onDismiss = { viewingReceipt = null }
        )
    }

    // Priority Admin Message & Payroll Verification Overlays for Rotators across HUB, GESTION, and VENTA modes
    GlobalSellerAdminPriorityMessageHost(
        uiState = uiState,
        viewModel = viewModel,
        onOpenMessagesHistory = {
            portalMode = RotatorPortalMode.GESTION
            activeGestionMenu = RotatorGestionMenu.MENSAJES
        }
    )
    GlobalSellerPayrollVerificationHost(
        uiState = uiState,
        viewModel = viewModel
    )
}

/**
 * Interactive settlement dialog allowing a Rotator to:
 * 1. Review Ventas, Premios Pagados, and automatic Commission Deduction
 * 2. Declare categorized expense discounts (Comida, Transporte, Recarga, Otros)
 * 3. Automatically deduct discounts and recalculate the invoice, with the delivery amount locked against manual editing.
 */
@Composable
private fun RotatorInvoicePaymentSettlementDialog(
    dialogKey: String,
    title: String,
    subtitle: String,
    totalSales: Double,
    totalPrizesPaid: Double,
    commissionPct: Double,
    commissionDeduction: Double,
    baseNetBeforeDiscounts: Double,
    initialDiscounts: List<RotatorInvoiceExpenseDiscount>,
    confirmButtonLabel: String,
    confirmButtonTag: String,
    confirmContainerColor: Color,
    onDismiss: () -> Unit,
    onConfirm: (
        expenseDiscounts: List<RotatorInvoiceExpenseDiscount>,
        paymentNote: String
    ) -> Unit
) {
    var discounts by remember(dialogKey) { mutableStateOf(initialDiscounts) }
    var selectedCategory by remember(dialogKey) { mutableStateOf(RotatorExpenseDiscountCategory.FOOD) }
    var discountAmountText by remember(dialogKey) { mutableStateOf("") }
    var discountDetailText by remember(dialogKey) { mutableStateOf("") }

    val totalDiscounts = remember(discounts) {
        kotlin.math.round(discounts.sumOf { it.amount } * 100.0) / 100.0
    }
    val recalculatedInvoiceTotal = remember(baseNetBeforeDiscounts, totalDiscounts) {
        kotlin.math.round((baseNetBeforeDiscounts - totalDiscounts) * 100.0) / 100.0
    }
    val lockedDeliveryAmountText = remember(recalculatedInvoiceTotal) {
        "${kotlin.math.round(recalculatedInvoiceTotal).toLong()}"
    }
    var paymentNote by remember(dialogKey) { mutableStateOf("") }

    val parsedNewDiscountAmount = discountAmountText.trim().replace(",", ".").toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(title, fontWeight = FontWeight.ExtraBold)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 1. Base Breakdown Box
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Ventas (terminados):", style = MaterialTheme.typography.labelMedium)
                            Text(
                                formatMoney(totalSales),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = ImperialTeal
                            )
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Premios pagados:", style = MaterialTheme.typography.labelMedium)
                            Text(
                                "-${formatMoney(totalPrizesPaid)}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                color = RiskRed
                            )
                        }
                        if (commissionDeduction > 0.005) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Comisión (${"%.1f".format(Locale.US, commissionPct)}%):", style = MaterialTheme.typography.labelMedium)
                                Text(
                                    "-${formatMoney(commissionDeduction)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                    color = RiskRed
                                )
                            }
                        }
                        HorizontalDivider()
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Subtotal Base Factura:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                if (baseNetBeforeDiscounts < -0.005) "-${formatMoney(abs(baseNetBeforeDiscounts))}" else formatMoney(baseNetBeforeDiscounts),
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
                                color = MidnightNavy
                            )
                        }
                        if (totalDiscounts > 0.005) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "(-) Descuentos declarados (${discounts.size}):",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = RiskRed
                                )
                                Text(
                                    text = "-${formatMoney(totalDiscounts)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
                                    color = RiskRed
                                )
                            }
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    text = "Total Factura Recalculado:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (recalculatedInvoiceTotal < -0.005) RiskRed else RiskGreen
                                )
                                Text(
                                    text = if (recalculatedInvoiceTotal < -0.005) {
                                        "-${formatMoney(abs(recalculatedInvoiceTotal))}"
                                    } else {
                                        formatMoney(recalculatedInvoiceTotal)
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
                                    color = if (recalculatedInvoiceTotal < -0.005) RiskRed else RiskGreen
                                )
                            }
                        }
                    }
                }

                // 2. Expense Discounts Section (Comida, Transporte, Recarga, Otros)
                Surface(
                    color = RiskAmberContainer.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RiskAmber.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Cargar Descuentos (Gastos)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MidnightNavy
                            )
                            if (totalDiscounts > 0.005) {
                                Text(
                                    text = "-${formatMoney(totalDiscounts)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold),
                                    color = RiskRed
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RotatorExpenseDiscountCategory.entries.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = cat },
                                    label = { Text(cat.labelEs) },
                                    modifier = Modifier.testTag("rotator_discount_cat_${cat.name.lowercase(Locale.US)}")
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = discountAmountText,
                                onValueChange = { raw ->
                                    if (raw.isEmpty() || raw.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                        discountAmountText = raw
                                    }
                                },
                                label = { Text("Monto C$") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("rotator_discount_amount_input")
                            )
                            OutlinedTextField(
                                value = discountDetailText,
                                onValueChange = { discountDetailText = it },
                                label = { Text("Detalle (opc.)") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1.25f)
                                    .testTag("rotator_discount_detail_input")
                            )
                        }

                        Button(
                            onClick = {
                                if (parsedNewDiscountAmount > 0.005) {
                                    val cleanAmt = kotlin.math.round(parsedNewDiscountAmount * 100.0) / 100.0
                                    discounts = discounts + RotatorInvoiceExpenseDiscount(
                                        category = selectedCategory,
                                        amount = cleanAmt,
                                        detail = discountDetailText.trim()
                                    )
                                    discountAmountText = ""
                                    discountDetailText = ""
                                }
                            },
                            enabled = parsedNewDiscountAmount > 0.005,
                            colors = com.example.ui.components.createActionButtonColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("rotator_add_discount_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Agregar Descuento y Recalcular (${selectedCategory.labelEs})",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (parsedNewDiscountAmount > 0.005) {
                            Text(
                                text = "Toca el botón de arriba para aplicar -${formatMoney(parsedNewDiscountAmount)} y recalcular la factura.",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = SubmenuCopper
                            )
                        }

                        if (discounts.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                discounts.forEach { item ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.category.labelEs + if (item.detail.isNotBlank()) " • ${item.detail}" else "",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "-${formatMoney(item.amount)}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold),
                                                    color = RiskRed
                                                )
                                            }
                                            IconButton(
                                                onClick = { discounts = discounts.filterNot { it.id == item.id } },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("rotator_remove_discount_${item.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Close,
                                                    contentDescription = "Quitar descuento",
                                                    tint = RiskRed,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. System-Recalculated & Locked Delivery Amount Section
                Surface(
                    color = if (recalculatedInvoiceTotal < -0.005) {
                        RiskRedContainer.copy(alpha = 0.35f)
                    } else {
                        RiskGreenContainer.copy(alpha = 0.42f)
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.2.dp,
                        if (recalculatedInvoiceTotal < -0.005) RiskRed else RiskGreen
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Monto Exacto a Entregar:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = DeepInkText
                            )
                            Text(
                                text = if (recalculatedInvoiceTotal < -0.005) {
                                    "-${formatMoney(abs(recalculatedInvoiceTotal))}"
                                } else {
                                    formatMoney(recalculatedInvoiceTotal)
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = if (recalculatedInvoiceTotal < -0.005) RiskRed else RiskGreen
                            )
                        }

                        OutlinedTextField(
                            value = lockedDeliveryAmountText,
                            onValueChange = {},
                            readOnly = true,
                            enabled = false,
                            label = { Text("Monto a Entregar (C$ • Bloqueado)") },
                            singleLine = true,
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = "Monto bloqueado por recálculo automático",
                                    tint = if (recalculatedInvoiceTotal < -0.005) RiskRed else RiskGreen
                                )
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                disabledTextColor = if (recalculatedInvoiceTotal < -0.005) RiskRed else MidnightNavy,
                                disabledBorderColor = if (recalculatedInvoiceTotal < -0.005) RiskRed.copy(alpha = 0.75f) else RiskGreen.copy(alpha = 0.75f),
                                disabledLabelColor = DeepInkText,
                                disabledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rotator_locked_delivery_input")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.VerifiedUser,
                                contentDescription = null,
                                tint = DeepInkText.copy(alpha = 0.75f),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Recalculado automáticamente (Subtotal Base − Descuentos). Campo bloqueado; el Administrador revisará el detalle y podrá confirmar o revocar el pago.",
                                style = MaterialTheme.typography.labelSmall,
                                color = DeepInkText.copy(alpha = 0.82f)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = paymentNote,
                    onValueChange = { paymentNote = it },
                    label = { Text("Referencia / Nota de pago (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        discounts,
                        paymentNote.trim()
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = confirmContainerColor),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(confirmButtonTag)
            ) {
                Text(confirmButtonLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun RotatorDepartmentHubView(
    rotator: UserEntity,
    accessState: RotatorPortalAccessState,
    workspace: RotatorCollectionWorkspace,
    activeTodayShifts: Int,
    upcomingShifts: Int,
    unreadMessagesCount: Int,
    totalMessagesCount: Int,
    onEnterVenta: () -> Unit,
    onEnterGestionMenu: (RotatorGestionMenu) -> Unit,
    onOpenThemeDialog: () -> Unit,
    onLogout: () -> Unit
) {
    val regimeText = if (rotator.compEnum == CompensationType.PERCENTAGE) {
        "Comisión ${"%.1f".format(Locale.US, rotator.commissionPct)}%"
    } else {
        "Tarifa / Salario Fijo"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .widthIn(max = 600.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Branded Header Hero
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MidnightNavy),
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rotator_portal_hub_header")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(MidnightNavy, Color(0xFF102A43), Color(0xFF0E4D58))
                        )
                    )
                    .padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = BurnishedGold.copy(alpha = 0.22f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BurnishedGoldLight.copy(alpha = 0.65f))
                        ) {
                            Text(
                                text = "DEPARTAMENTO DEL ROTADOR",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = BurnishedGoldLight,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Row {
                            IconButton(
                                onClick = onOpenThemeDialog,
                                modifier = Modifier.testTag("rotator_hub_theme_btn")
                            ) {
                                Icon(Icons.Default.Palette, contentDescription = "Tema visual", tint = Color.White)
                            }
                            IconButton(
                                onClick = onLogout,
                                modifier = Modifier.testTag("rotator_hub_logout_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Cerrar sesión", tint = Color.White)
                            }
                        }
                    }

                    Text(
                        text = rotator.fullName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "@${rotator.username} • $regimeText • Admin: ${workspace.adminName}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.82f)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HubHeaderStatPill(
                            label = "En Caja",
                            value = formatMoney(workspace.pendingNetToCollect),
                            modifier = Modifier.weight(1f)
                        )
                        HubHeaderStatPill(
                            label = "Fact. Pend.",
                            value = "${workspace.pendingPaymentInvoices.size}",
                            modifier = Modifier.weight(0.7f)
                        )
                        HubHeaderStatPill(
                            label = "Turnos Próx.",
                            value = "${activeTodayShifts + upcomingShifts}",
                            modifier = Modifier.weight(0.75f)
                        )
                    }
                }
            }
        }

        Text(
            text = "Selecciona tu modo de trabajo",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MidnightNavy
        )

        // MODE CARD 1: VENTA (POS) — strictly gated by active assigned booth
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = if (accessState.canEnterSalesMode) {
                    RiskGreenContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                }
            ),
            border = BorderStroke(
                width = if (accessState.canEnterSalesMode) 2.dp else 1.dp,
                color = if (accessState.canEnterSalesMode) RiskGreen else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rotator_mode_venta_card")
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (accessState.canEnterSalesMode) RiskGreen else MaterialTheme.colorScheme.outline),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (accessState.canEnterSalesMode) Icons.Default.PointOfSale else Icons.Default.Lock,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Venta (Punto de Venta)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MidnightNavy
                            )
                            Text(
                                text = if (accessState.canEnterSalesMode) {
                                    "Puesto activo: ${accessState.primaryActiveBooth?.name ?: "Asignado"}"
                                } else {
                                    "Bloqueado — Sin puesto activo asignado"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (accessState.canEnterSalesMode) RiskGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (accessState.canEnterSalesMode) {
                    if (accessState.activeDrawsSummary.isNotBlank()) {
                        Text(
                            text = "Sorteos habilitados: ${accessState.activeDrawsSummary}",
                            style = MaterialTheme.typography.bodySmall,
                            color = DeepInkText
                        )
                    }
                    Button(
                        onClick = onEnterVenta,
                        colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("rotator_enter_venta_btn")
                    ) {
                        Icon(Icons.Default.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Entrar a Venta", fontWeight = FontWeight.ExtraBold)
                    }
                } else {
                    Text(
                        text = accessState.salesUnavailableReason,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { onEnterGestionMenu(RotatorGestionMenu.CALENDARIO) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("rotator_locked_venta_calendar_btn")
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Revisar mi Calendario de Turnos", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // MODE CARD 2: GESTIÓN DEL ROTADOR — always accessible with all 5 sub-menus
        Card(
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.8.dp, ImperialTeal),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rotator_mode_gestion_card")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(ImperialTeal),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DashboardCustomize,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Gestión del Rotador",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = MidnightNavy
                        )
                        Text(
                            text = "Control total de tus movimientos, caja, facturas, ganancias y calendario.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 5 direct menu tiles inside Gestión card
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    RotatorHubShortcutRow(
                        icon = Icons.Default.ReceiptLong,
                        title = "Movimientos",
                        subtitle = "Sorteos, ventas, puestos, fechas y premios pagados",
                        badgeText = "${workspace.allMovements.size}",
                        onClick = { onEnterGestionMenu(RotatorGestionMenu.MOVIMIENTOS) },
                        testTag = "rotator_hub_shortcut_movimientos"
                    )
                    RotatorHubShortcutRow(
                        icon = Icons.Default.AccountBalanceWallet,
                        title = "Contabilidad y Caja",
                        subtitle = "Efectivo en caja (${formatMoney(workspace.pendingNetToCollect)}) y pago de facturas",
                        badgeText = if (workspace.awaitingRotatorPaymentInvoices.isNotEmpty()) "${workspace.awaitingRotatorPaymentInvoices.size} req." else null,
                        badgeUrgent = workspace.awaitingRotatorPaymentInvoices.isNotEmpty(),
                        onClick = { onEnterGestionMenu(RotatorGestionMenu.CONTABILIDAD) },
                        testTag = "rotator_hub_shortcut_contabilidad"
                    )
                    RotatorHubShortcutRow(
                        icon = Icons.Default.Description,
                        title = "Facturación",
                        subtitle = "Historial de facturas pagadas al Admin y pendientes",
                        badgeText = "${workspace.pastCollections.size}",
                        onClick = { onEnterGestionMenu(RotatorGestionMenu.FACTURACION) },
                        testTag = "rotator_hub_shortcut_facturacion"
                    )
                    RotatorHubShortcutRow(
                        icon = Icons.Default.TrendingUp,
                        title = "Ganancias",
                        subtitle = "Ganancia por sorteos vendidos y búsqueda por fecha",
                        badgeText = if (rotator.compEnum == CompensationType.PERCENTAGE) "${"%.0f".format(Locale.US, rotator.commissionPct)}%" else "Fijo",
                        onClick = { onEnterGestionMenu(RotatorGestionMenu.GANANCIAS) },
                        testTag = "rotator_hub_shortcut_ganancias"
                    )
                    RotatorHubShortcutRow(
                        icon = Icons.Default.CalendarMonth,
                        title = "Calendario de Asignaciones",
                        subtitle = "Fechas, puestos y turnos asignados por el Administrador",
                        badgeText = if (activeTodayShifts > 0) "Hoy: $activeTodayShifts" else "$upcomingShifts próx.",
                        badgeUrgent = activeTodayShifts > 0,
                        onClick = { onEnterGestionMenu(RotatorGestionMenu.CALENDARIO) },
                        testTag = "rotator_hub_shortcut_calendario"
                    )
                    RotatorHubShortcutRow(
                        icon = if (unreadMessagesCount > 0) Icons.Default.MarkEmailUnread else Icons.Default.Forum,
                        title = "Mensajes y Orientaciones",
                        subtitle = "Avisos prioritarios e historial de mensajes del Administrador",
                        badgeText = if (unreadMessagesCount > 0) "$unreadMessagesCount nuevo(s)" else "$totalMessagesCount",
                        badgeUrgent = unreadMessagesCount > 0,
                        onClick = { onEnterGestionMenu(RotatorGestionMenu.MENSAJES) },
                        testTag = "rotator_hub_shortcut_mensajes"
                    )
                    RotatorHubShortcutRow(
                        icon = Icons.Default.Print,
                        title = "Impresora de Reportes",
                        subtitle = "Configuración básica Bluetooth, Wi-Fi/LAN o sistema Android",
                        badgeText = null,
                        onClick = { onEnterGestionMenu(RotatorGestionMenu.IMPRESORA) },
                        testTag = "rotator_hub_shortcut_impresora"
                    )
                    RotatorHubShortcutRow(
                        icon = Icons.Default.Key,
                        title = "Cambiar Contraseña",
                        subtitle = "Actualiza tu clave personal (usuario @${rotator.username} bloqueado)",
                        badgeText = null,
                        onClick = { onEnterGestionMenu(RotatorGestionMenu.CONTRASENA) },
                        testTag = "rotator_hub_shortcut_contrasena"
                    )
                }

                Button(
                    onClick = { onEnterGestionMenu(RotatorGestionMenu.MOVIMIENTOS) },
                    colors = ButtonDefaults.buttonColors(containerColor = MidnightNavy),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("rotator_enter_gestion_btn")
                ) {
                    Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Abrir Gestión Completa", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun HubHeaderStatPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White.copy(alpha = 0.72f),
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RotatorHubShortcutRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeText: String?,
    badgeUrgent: Boolean = false,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = ImperialTeal,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MidnightNavy
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!badgeText.isNullOrBlank()) {
                Surface(
                    color = if (badgeUrgent) RiskRed else ImperialTeal.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (badgeUrgent) Color.White else ImperialTeal,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RotatorSalesLockedFallback(
    reason: String,
    onGoToGestion: () -> Unit,
    onGoToHub: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = MaterialTheme.shapes.large,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = RiskAmber, modifier = Modifier.size(44.dp))
                Text("Modo Venta No Disponible", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
                Text(reason, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(
                    onClick = onGoToGestion,
                    colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Ir a Gestión del Rotador", fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onGoToHub) {
                    Text("Volver al Menú Principal")
                }
            }
        }
    }
}
