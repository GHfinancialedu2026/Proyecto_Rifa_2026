package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.repository.AdminCajaAccountingSummary
import com.example.data.repository.AdminPendingCollectionsSummary
import com.example.data.repository.AdminTreasuryRequirementBreakdown
import com.example.data.repository.CollectionInvoiceEngine
import com.example.data.repository.DeletedPendingInvoiceReport
import com.example.ui.components.AdminCompensationChip
import com.example.ui.components.ColoredSubmenuChip
import com.example.ui.components.DockableSubmenuLayout
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatMetricCard
import com.example.ui.components.SubmenuNavItem
import com.example.ui.components.formatMoney
import com.example.ui.components.panelHeaderContentColor
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Dedicated "Caja" workspace for the Administrator department (`AppSection.ADMIN_CAJA`):
 * 1. Full management of Administrator collections & cash on hand ready to deliver to the Caja department.
 * 2. Complete itemized detail of ALL discounts (Admin-declared and Seller-declared) across booths.
 * 3. For Commission-based Administrators (`CompensationType.PERCENTAGE`): transparent earnings card
 *    calculating total generated Pay (`commissionPct`) and Operating Expenses (`operationalExpensePct`)
 *    directly from total sales of collected draws (`sorteos cobrados`), including Admin discount offset.
 */
@Composable
fun AdminCajaManagementScreen(
    uiState: MainUiState,
    viewModel: MainViewModel,
    onOpenGOperatDiscounts: () -> Unit = {}
) {
    val actor = uiState.currentUser ?: return
    val isCommissionAdmin = actor.compEnum == CompensationType.PERCENTAGE
    val activeTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }

    // 0 = Caja y Entrega, 1 = Detalle de Descuentos, 2 = Recaudación y Facturas, 3 = Sorteos Caja
    var selectedSubTab by remember(actor.id) { mutableIntStateOf(0) }
    var invoiceStatusFilter by remember(actor.id) { mutableStateOf("ALL") }
    var reclaimedPrizesFilter by remember(actor.id) { mutableStateOf("ALL") }

    var reportDialogInvoice by remember { mutableStateOf<CollectionInvoiceEntity?>(null) }
    var viewingCajaAdminInvoiceReport by remember { mutableStateOf<CajaAdminInvoiceEntity?>(null) }
    val printContext = LocalContext.current
    var deletingPendingInvoice by remember { mutableStateOf<CollectionInvoiceEntity?>(null) }
    var deletedInvoiceReport by remember { mutableStateOf<DeletedPendingInvoiceReport?>(null) }
    var showDeliveredHistoryDialog by remember { mutableStateOf(false) }
    var pendingDiscountWarningInvoice by remember { mutableStateOf<CollectionInvoiceEntity?>(null) }
    var reviewingDiscountInvoice by remember { mutableStateOf<CollectionInvoiceEntity?>(null) }
    var inspectingReclaimedPrizeTicket by remember { mutableStateOf<ReclaimedPendingPrizeEntity?>(null) }
    var creatingReturnInvoiceForPrize by remember { mutableStateOf<ReclaimedPendingPrizeEntity?>(null) }
    var viewingReturnInvoice by remember { mutableStateOf<ReclaimedPrizeReturnInvoiceEntity?>(null) }

    val requestAcceptInvoicePayment: (CollectionInvoiceEntity) -> Unit = { inv ->
        if (inv.sellerDiscountAmount > 0.005 || inv.adminDiscountAmount > 0.005) {
            pendingDiscountWarningInvoice = inv
        } else {
            viewModel.adminAcceptCollectionInvoice(inv.id)
        }
    }

    val serverNowMillis = uiState.serverClock.currentServerMillis()
    val adminBoothOverviews = remember(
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
        uiState.winningNumberSales,
        serverNowMillis / 30_000L,
        activeTimeZone.id
    ) {
        uiState.scopedBooths.map { booth ->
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
                serverNowMillis = serverNowMillis,
                timeZone = activeTimeZone
            )
        }
    }
    val pendingCollectionsSummary = remember(adminBoothOverviews) {
        CollectionInvoiceEngine.computeAdminPendingCollectionsSummary(adminBoothOverviews)
    }

    val adminInvoices = remember(uiState.scopedCollectionInvoices, actor.id) {
        uiState.scopedCollectionInvoices.filter { it.adminId == actor.id }
    }
    val adminDiscounts = remember(uiState.scopedCollectionInvoiceDiscounts, actor.id) {
        uiState.scopedCollectionInvoiceDiscounts.filter {
            it.adminId == actor.id &&
                !com.example.data.repository.CajaAdminCollectionEngine.isCajaFixedCatalogOrPayment(it.invoiceId)
        }
    }
    val accounting = remember(adminInvoices) {
        CollectionInvoiceEngine.computeAdminCajaAccounting(adminInvoices)
    }
    val pendingDeliveryBreakdown = remember(actor, accounting.pendingDeliveryInvoices) {
        CollectionInvoiceEngine.computeAdminTreasuryRequirement(
            admin = actor,
            invoices = accounting.pendingDeliveryInvoices
        )
    }

    // Confirmed collected invoices (PAYMENT_RECEIVED + DELIVERED_TO_TREASURY)
    val allCollectedConfirmedInvoices = remember(accounting.pendingDeliveryInvoices, accounting.deliveredInvoices) {
        accounting.pendingDeliveryInvoices + accounting.deliveredInvoices
    }
    var commissionScopeFilter by remember(actor.id, accounting.pendingDeliveryInvoices.isNotEmpty(), allCollectedConfirmedInvoices.isNotEmpty()) {
        mutableStateOf(
            when {
                accounting.pendingDeliveryInvoices.isNotEmpty() -> "PENDING_DELIVERY"
                allCollectedConfirmedInvoices.isNotEmpty() -> "ALL_COLLECTED"
                else -> "PENDING_DELIVERY"
            }
        )
    }
    val selectedCommissionInvoices = remember(
        commissionScopeFilter,
        allCollectedConfirmedInvoices,
        accounting.pendingDeliveryInvoices,
        accounting.deliveredInvoices
    ) {
        when (commissionScopeFilter) {
            "PENDING_DELIVERY" -> accounting.pendingDeliveryInvoices
            "DELIVERED" -> accounting.deliveredInvoices
            else -> allCollectedConfirmedInvoices
        }
    }
    val commissionMainPanelBreakdown = remember(actor, selectedCommissionInvoices) {
        CollectionInvoiceEngine.computeAdminTreasuryRequirement(
            admin = actor,
            invoices = selectedCommissionInvoices
        )
    }

    val internalAdminFinishedRecords = remember(uiState.scopedFinishedDrawRecords) {
        uiState.scopedFinishedDrawRecords.filter { it.isInternalCorporate && it.totalSold > 0.0 }
    }
    val pendingCajaDrawsCount = remember(internalAdminFinishedRecords) {
        internalAdminFinishedRecords.count { it.isPendingCajaPayment }
    }

    val subTabs = remember(
        actor.isExternalRental,
        accounting.pendingDeliveryInvoices.size,
        uiState.pendingAdminValidationCajaInvoices.size,
        adminDiscounts.size,
        adminInvoices.size,
        pendingCajaDrawsCount
    ) {
        val summaryBadgeCount = accounting.pendingDeliveryInvoices.size + uiState.pendingAdminValidationCajaInvoices.size
        buildList {
            add(
                Triple(
                    0,
                    if (summaryBadgeCount > 0) {
                        "Caja y Entrega ($summaryBadgeCount)"
                    } else {
                        "Caja y Entrega"
                    },
                    "admin_caja_tab_summary"
                )
            )
            add(Triple(2, "Facturas (${adminInvoices.size})", "admin_caja_tab_invoices"))
            if (!actor.isExternalRental) {
                add(Triple(3, "Sorteos Caja ($pendingCajaDrawsCount)", "admin_caja_tab_draws_status"))
            }
        }
    }

    val adminCajaSubmenuItems = remember(subTabs) {
        subTabs.map { (tabId, label, tag) ->
            val tabIcon = when (tabId) {
                0 -> Icons.Default.AccountBalanceWallet
                2 -> Icons.Default.Description
                3 -> Icons.Default.ConfirmationNumber
                else -> Icons.Default.Dashboard
            }
            SubmenuNavItem(
                key = tabId.toString(),
                label = label,
                icon = tabIcon,
                testTag = tag
            )
        }
    }

    DockableSubmenuLayout(
        screenKey = "admin_caja",
        screenTitle = "Caja Admin",
        items = adminCajaSubmenuItems,
        selectedKey = selectedSubTab.toString(),
        onSelect = { key -> selectedSubTab = key.toIntOrNull() ?: 0 },
        modifier = Modifier
            .fillMaxSize()
            .testTag("admin_caja_management_screen"),
        pinnedHeaderUnderTopSubmenu = {
            if (isCommissionAdmin && selectedSubTab == 0) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        CommissionAdminPinnedDeliveryHeroPanel(
                            breakdown = commissionMainPanelBreakdown,
                            modifier = Modifier.testTag("admin_caja_pinned_delivery_hero")
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("admin_caja_scrollable_details"),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.activeDiscountDeletedAlerts.isNotEmpty()) {
                item(key = "admin_caja_deleted_discount_priority_banner") {
                    val bannerDateFmt = remember(activeTimeZone) {
                        SimpleDateFormat("dd/MM/yyyy hh:mm a", Locale.US).apply { timeZone = activeTimeZone }
                    }
                    AdminDeletedDiscountsPriorityBanner(
                        alerts = uiState.activeDiscountDeletedAlerts,
                        dateFmt = bannerDateFmt,
                        onAcknowledge = { alert -> viewModel.resolveFraudAlert(alert) }
                    )
                }
            }
            if (uiState.scopedCajaAdminInvoices.any { it.isOpen }) {
                item(key = "admin_caja_incoming_caja_invoices") {
                    AdminCajaPendingInvoicesSection(
                        invoices = uiState.scopedCajaAdminInvoices,
                        timeZone = activeTimeZone,
                        onViewOrPrintInvoice = { inv -> viewingCajaAdminInvoiceReport = inv },
                        onValidateInvoice = { inv, note ->
                            viewModel.adminValidateCajaInvoice(
                                invoiceId = inv.id,
                                validationNote = note
                            )
                        }
                    )
                }
            }

            if (uiState.pendingAdminDiscountReviewInvoices.isNotEmpty()) {
                item(key = "admin_caja_pending_discount_review_alert") {
                    AdminPendingDiscountReviewAlertBanner(
                        pendingDiscountInvoices = uiState.pendingAdminDiscountReviewInvoices,
                        onReviewDiscountInvoice = { reviewingDiscountInvoice = it },
                        onViewInvoiceReport = { reportDialogInvoice = it }
                    )
                }
            }

            if (uiState.pendingAdminConfirmInvoices.isNotEmpty() && selectedSubTab != 2) {
            item(key = "admin_caja_pending_confirm_alert") {
                AdminPendingConfirmationAlertBanner(
                    pendingConfirmInvoices = uiState.pendingAdminConfirmInvoices,
                    onAcceptInvoicePayment = requestAcceptInvoicePayment,
                    onSelectBooth = { selectedSubTab = 2 },
                    onViewInvoiceReport = { reportDialogInvoice = it }
                )
            }
        }

        when (selectedSubTab) {
            0 -> {
                if (isCommissionAdmin) {
                    item(key = "admin_caja_commission_main_panel") {
                        CommissionAdminCajaDeliveryMainPanel(
                            actor = actor,
                            accounting = accounting,
                            pendingCollections = pendingCollectionsSummary,
                            selectedScope = commissionScopeFilter,
                            onSelectScope = { commissionScopeFilter = it },
                            allCollectedCount = allCollectedConfirmedInvoices.size,
                            pendingDeliveryCount = accounting.pendingDeliveryInvoices.size,
                            deliveredCount = accounting.deliveredInvoices.size,
                            breakdown = commissionMainPanelBreakdown,
                            pendingDeliveryBreakdown = pendingDeliveryBreakdown,
                            onOpenDeliveredHistory = { showDeliveredHistoryDialog = true },
                            onDeliverToCaja = {
                                viewModel.deliverCollectionInvoicesToTreasury(
                                    targetAdminId = actor.id,
                                    targetAdminName = actor.fullName,
                                    invoicesToDeliver = accounting.pendingDeliveryInvoices
                                )
                            }
                        )
                    }
                } else {
                    item(key = "admin_caja_cash_on_hand_hero") {
                        AdminCajaCashOnHandHeroCard(
                            actor = actor,
                            accounting = accounting,
                            treasuryBreakdown = pendingDeliveryBreakdown,
                            onDeliverToCaja = {
                                viewModel.deliverCollectionInvoicesToTreasury(
                                    targetAdminId = actor.id,
                                    targetAdminName = actor.fullName,
                                    invoicesToDeliver = accounting.pendingDeliveryInvoices
                                )
                            }
                        )
                    }
                }

                item(key = "admin_caja_discounts_preview") {
                    AdminCajaDiscountsOverviewCard(
                        discounts = adminDiscounts,
                        timeZone = activeTimeZone,
                        onOpenFullDiscountsTab = onOpenGOperatDiscounts
                    )
                }

                if (uiState.scopedReclaimedPendingPrizes.isNotEmpty()) {
                    reclaimedPendingPrizesManagementItems(
                        reclaimedPrizes = uiState.scopedReclaimedPendingPrizes,
                        actor = actor,
                        selectedFilter = reclaimedPrizesFilter,
                        onSelectFilter = { reclaimedPrizesFilter = it },
                        onRequestReversalClick = {},
                        onExecDecideReversalClick = { _, _ -> },
                        onAdminReturnToSellerClick = { item -> creatingReturnInvoiceForPrize = item },
                        timeZone = activeTimeZone,
                        keyPrefix = "admin_caja_menu_reclaimed",
                        onInspectTicketClick = { item -> inspectingReclaimedPrizeTicket = item }
                    )
                }
            }

            2 -> {
                adminRecaudacionesAndAccountingItems(
                    allScopedInvoices = adminInvoices,
                    accounting = accounting,
                    actor = actor,
                    adminsInScope = listOf(actor),
                    selectedStatusFilter = invoiceStatusFilter,
                    onSelectStatusFilter = { invoiceStatusFilter = it },
                    onAcceptPayment = requestAcceptInvoicePayment,
                    onDeletePendingInvoice = { inv -> deletingPendingInvoice = inv },
                    onDeliverToTreasury = { admId, admName, invs ->
                        viewModel.deliverCollectionInvoicesToTreasury(
                            targetAdminId = admId,
                            targetAdminName = admName,
                            invoicesToDeliver = invs
                        )
                    },
                    onViewReport = { reportDialogInvoice = it },
                    timeZone = activeTimeZone
                )
            }

            3 -> {
                if (!actor.isExternalRental) {
                    internalDrawsCajaPaymentStatusItems(
                        internalFinishedRecords = internalAdminFinishedRecords,
                        timeZone = activeTimeZone,
                        keyPrefix = "admin_caja_draws"
                    )
                }
            }
        }
        }
    }

    reportDialogInvoice?.let { inv ->
        CollectionInvoiceReportDialog(
            invoice = inv,
            viewerRole = actor.roleEnum,
            timeZone = activeTimeZone,
            onPrintReport = { ctx, invoice -> viewModel.printCollectionInvoiceReport(ctx, invoice) },
            onDismiss = { reportDialogInvoice = null }
        )
    }

    viewingCajaAdminInvoiceReport?.let { inv ->
        val liveInv = uiState.scopedCajaAdminInvoices.firstOrNull { it.id == inv.id } ?: inv
        val linkedDiscounts = uiState.scopedCollectionInvoiceDiscounts.filter { it.invoiceId == liveInv.id }
        CajaAdminInvoiceReportDialog(
            invoice = liveInv,
            timeZone = activeTimeZone,
            viewerRole = actor.roleEnum,
            linkedDiscounts = linkedDiscounts,
            assignedBooths = uiState.scopedBooths.filter { it.adminId == actor.id },
            existingDiscounts = uiState.scopedCollectionInvoiceDiscounts,
            serverNowMillis = uiState.serverClock.currentServerMillis(),
            onAdminSubmitDiscountChanges = if (actor.compEnum == CompensationType.FIXED && liveInv.adminCompEnum == CompensationType.FIXED) {
                { drafts, chosenBooth ->
                    viewModel.adminSubmitCajaInvoiceDiscountChanges(
                        cajaInvoice = liveInv,
                        drafts = drafts,
                        booth = chosenBooth,
                        onSubmitted = { updated -> viewingCajaAdminInvoiceReport = updated }
                    )
                }
            } else null,
            onAdminPayInvoice = {
                viewModel.adminValidateCajaInvoice(
                    invoiceId = liveInv.id,
                    onValidated = { updated -> viewingCajaAdminInvoiceReport = updated }
                )
            },
            onPrint = { target ->
                viewModel.printCajaAdminInvoiceReceipt(printContext, target)
            },
            onDismiss = { viewingCajaAdminInvoiceReport = null }
        )
    }

    deletingPendingInvoice?.let { pendingInv ->
        ConfirmDeleteUnpaidInvoiceDialog(
            invoice = pendingInv,
            onConfirmDelete = { reason ->
                viewModel.deleteUnpaidPendingCollectionInvoice(
                    invoiceId = pendingInv.id,
                    deletionReason = reason,
                    onDeleted = { report ->
                        deletingPendingInvoice = null
                        if (reportDialogInvoice?.id == pendingInv.id) {
                            reportDialogInvoice = null
                        }
                        deletedInvoiceReport = report
                    }
                )
            },
            onDismiss = { deletingPendingInvoice = null }
        )
    }

    deletedInvoiceReport?.let { report ->
        DeletedPendingInvoiceReportDialog(
            report = report,
            timeZone = activeTimeZone,
            onPrintReport = { ctx, r -> viewModel.printDeletedInvoiceReport(ctx, r) },
            onDismiss = { deletedInvoiceReport = null }
        )
    }

    if (showDeliveredHistoryDialog) {
        AdminDeliveredToCajaHistoryDialog(
            actor = actor,
            deliveredInvoices = accounting.deliveredInvoices,
            timeZone = activeTimeZone,
            onViewInvoiceReport = { inv -> reportDialogInvoice = inv },
            onDismiss = { showDeliveredHistoryDialog = false }
        )
    }

    pendingDiscountWarningInvoice?.let { inv ->
        val discountsForInvoice = remember(inv.id, uiState.scopedCollectionInvoiceDiscounts) {
            uiState.scopedCollectionInvoiceDiscounts.filter { it.invoiceId == inv.id }
        }
        FactGenPendDiscountWarningConfirmDialog(
            invoice = inv,
            invoiceDiscounts = discountsForInvoice,
            onConfirmPayment = {
                viewModel.adminAcceptCollectionInvoice(inv.id)
                pendingDiscountWarningInvoice = null
            },
            onDismiss = {
                pendingDiscountWarningInvoice = null
            }
        )
    }

    reviewingDiscountInvoice?.let { inv ->
        val discountsForInvoice = remember(inv.id, uiState.scopedCollectionInvoiceDiscounts) {
            uiState.scopedCollectionInvoiceDiscounts.filter { it.invoiceId == inv.id }
        }
        AdminReviewSellerDiscountDialog(
            invoice = inv,
            invoiceDiscounts = discountsForInvoice,
            onResendValidatedInvoice = { acceptedIds, note ->
                viewModel.adminResolveSellerInvoiceDiscountAndResend(
                    invoiceId = inv.id,
                    acceptedDiscountIds = acceptedIds,
                    adminNote = note
                )
                reviewingDiscountInvoice = null
            },
            onDismiss = { reviewingDiscountInvoice = null }
        )
    }

    creatingReturnInvoiceForPrize?.let { prize ->
        CreateReclaimedPrizeReturnInvoiceDialog(
            prize = prize,
            onConfirmCreate = { reason ->
                creatingReturnInvoiceForPrize = null
                viewModel.adminCreateReclaimedPrizeReturnInvoice(
                    reclaimedPrizeId = prize.id,
                    reasonNote = reason,
                    onCreated = { created -> viewingReturnInvoice = created }
                )
            },
            onInspectTicket = { inspectingReclaimedPrizeTicket = prize },
            onDismiss = { creatingReturnInvoiceForPrize = null }
        )
    }

    viewingReturnInvoice?.let { retInv ->
        ReclaimedPrizeReturnInvoiceDetailDialog(
            invoice = retInv,
            timeZone = activeTimeZone,
            canSellerConfirm = false,
            canAdminCancel = retInv.isPendingSellerConfirm,
            onPrintInvoice = { ctx, inv -> viewModel.printReclaimedPrizeReturnInvoice(ctx, inv) },
            onAdminCancel = if (retInv.isPendingSellerConfirm) {
                {
                    viewingReturnInvoice = null
                    viewModel.adminCancelReclaimedPrizeReturnInvoice(
                        returnInvoiceId = retInv.id,
                        cancellationReason = "Anulada por Administrador desde Caja"
                    )
                }
            } else null,
            onDismiss = { viewingReturnInvoice = null }
        )
    }

    inspectingReclaimedPrizeTicket?.let { prize ->
        val ticketLines = remember(prize.ticketFolioUuid, uiState.tickets) {
            uiState.tickets.filter { it.ticketFolioUuid == prize.ticketFolioUuid && !it.isPosDraft }
        }
        val draw = remember(prize.drawId, uiState.scopedDraws) {
            uiState.scopedDraws.firstOrNull { it.id == prize.drawId }
        }
        val relatedReturns = remember(prize.id, uiState.scopedReclaimedPrizeReturnInvoices) {
            uiState.scopedReclaimedPrizeReturnInvoices.filter { it.reclaimedPrizeId == prize.id }
        }
        val customerDisplayName = remember(ticketLines) {
            val enc = ticketLines.firstOrNull()?.customerNameEnc.orEmpty()
            if (enc.isBlank()) "Venta Anónima"
            else viewModel.decryptField(enc).takeIf { it.isNotBlank() && it != "[Cifrado E2EE]" } ?: "Venta Anónima"
        }
        val sellerRoleLabel = remember(prize.sellerId, uiState.users) {
            uiState.users.firstOrNull { it.id == prize.sellerId }?.roleEnum?.labelEs.orEmpty()
        }
        val canReturnPrize = (
            (actor.roleEnum == UserRole.ADMINISTRATOR && prize.adminId == actor.id) ||
                actor.roleEnum.isExecutive
            ) && prize.statusEnum.canAdminIssueReturnInvoice

        ReclaimedPrizeTicketDetailDialog(
            prize = prize,
            ticketLines = ticketLines,
            draw = draw,
            relatedReturnInvoices = relatedReturns,
            customerDisplayName = customerDisplayName,
            sellerRoleLabel = sellerRoleLabel,
            timeZone = activeTimeZone,
            canAdminReturnToSeller = canReturnPrize,
            onReturnPrizeClick = if (canReturnPrize) {
                {
                    inspectingReclaimedPrizeTicket = null
                    creatingReturnInvoiceForPrize = prize
                }
            } else null,
            onDismiss = { inspectingReclaimedPrizeTicket = null }
        )
    }
}

@Composable
private fun AdminCajaCashOnHandHeroCard(
    actor: UserEntity,
    accounting: AdminCajaAccountingSummary,
    treasuryBreakdown: AdminTreasuryRequirementBreakdown,
    onDeliverToCaja: () -> Unit
) {
    val isCommissionAdmin = actor.compEnum == CompensationType.PERCENTAGE
    val pendingInvoicesCount = accounting.pendingDeliveryInvoices.size
    val pendingDrawsCount = accounting.pendingDeliveryInvoices.sumOf { it.pendingDrawsCount }
    val amountToDeliverToCaja = if (isCommissionAdmin) {
        treasuryBreakdown.requiredByCajaAmount
    } else {
        accounting.pendingDeliveryNetCash.coerceAtLeast(0.0)
    }
    val headerColor = ImperialTeal
    val onHeader = panelHeaderContentColor(headerColor)

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(2.dp, headerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_caja_cash_on_hand_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Distinct colored header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerColor)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(onHeader.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = "Dinero en mano para Caja",
                        tint = onHeader,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dinero en Mano para Entregar a Caja",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = onHeader
                    )
                    Text(
                        text = "$pendingInvoicesCount factura(s) confirmada(s) • $pendingDrawsCount sorteo(s) pendiente(s) de entrega",
                        style = MaterialTheme.typography.labelSmall,
                        color = onHeader.copy(alpha = 0.9f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Big hero cash-on-hand highlight
                Surface(
                    color = headerColor.copy(alpha = 0.09f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.2.dp, headerColor.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isCommissionAdmin) {
                                "MONTO A ENTREGAR AL DEPARTAMENTO DE CAJA"
                            } else {
                                "DINERO EN MANO PARA ENTREGAR A CAJA"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = formatMoney(amountToDeliverToCaja),
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = if (amountToDeliverToCaja > 0.0) ImperialTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("admin_caja_cash_on_hand_value")
                        )
                        if (isCommissionAdmin && pendingInvoicesCount > 0) {
                            Text(
                                text = "Efectivo físico recaudado en mano: ${formatMoney(accounting.pendingDeliveryNetCash)} (incluye sus comisiones retenidas)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Inflow & Outflow KPIs
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMetricCard(
                        title = "Entradas (+)",
                        value = formatMoney(accounting.pendingDeliveryCashInflow),
                        subtitle = "Cobrado en mano",
                        icon = Icons.Default.ArrowDownward,
                        accentColor = RiskGreen,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Salidas (-)",
                        value = formatMoney(accounting.pendingDeliveryCashOutflow),
                        subtitle = "Coberturas saldo neg.",
                        icon = Icons.Default.ArrowUpward,
                        accentColor = RiskRed,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Secondary quick status strip
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        InvoiceKeyValueRow(
                            label = "Facturas por confirmar pago:",
                            value = "${accounting.pendingConfirmInvoices.size}",
                            valueColor = if (accounting.pendingConfirmInvoices.isNotEmpty()) RiskAmber else MaterialTheme.colorScheme.onSurface
                        )
                        InvoiceKeyValueRow(
                            label = "Facturas pendientes de cobro:",
                            value = "${accounting.pendingCollectionInvoices.size}",
                            valueColor = MaterialTheme.colorScheme.onSurface
                        )
                        InvoiceKeyValueRow(
                            label = "Ya entregadas a Caja (Histórico):",
                            value = "${accounting.deliveredInvoices.size} • ${formatMoney(accounting.deliveredNetCash)}",
                            valueColor = RiskGreen,
                            bold = true
                        )
                    }
                }

                if (isCommissionAdmin && pendingInvoicesCount > 0) {
                    CommissionAdminTreasuryBreakdownBox(
                        breakdown = treasuryBreakdown,
                        headerTitle = "Liquidación Requerida por Caja (En Mano)",
                        modifier = Modifier.testTag("admin_caja_screen_commission_breakdown")
                    )
                }

                if (pendingInvoicesCount > 0) {
                    Button(
                        onClick = onDeliverToCaja,
                        colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("admin_caja_screen_deliver_btn")
                    ) {
                        Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Entregar $pendingInvoicesCount Factura(s) a Caja • ${formatMoney(amountToDeliverToCaja)}",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else {
                    Surface(
                        color = RiskGreen.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = RiskGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Al día: no tienes dinero en mano pendiente de entregar al departamento de Caja.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Primary Main Panel for Commission-based Administrators (`CompensationType.PERCENTAGE`) inside
 * `Caja → Caja y Entrega`:
 *
 * Displays all required metrics from draws belonging to the Administrator that have been collected:
 * 1. Suma total de venta de sorteos cobrados (`totalSales`)
 * 2. Total de comisión por venta de sorteos cobrados del administrador (`totalAdminSalesCommission`)
 * 3. Total del pago de vendedores por comisión (`commissionSellersTotal`) — noting fixed-salary sellers are funded by Caja
 * 4. Suma total del porcentaje de comisión de gastos operativos (`adminOperationalExpenseCommission`)
 * 5. Total de dinero de pago del administrador por venta (`adminCommissionAmount`)
 * 6. Total de descuentos de vendedores por pago fijo declarados en facturas (`fixedSalarySellerDiscountsTotal`)
 *    — noting commission-seller and Admin discounts are covered by the Admin's operational expense commission
 * 7. Strongly highlighted (size & color) final amount to deliver to Caja:
 *    `Venta total cobrada - Com. vendedores por comisión - Com. gastos operativos - Desc. vendedores pago fijo - (Venta total cobrada × % comisión Admin)`
 */
@Composable
private fun CommissionAdminPinnedDeliveryHeroPanel(
    breakdown: AdminTreasuryRequirementBreakdown,
    modifier: Modifier = Modifier
) {
    val isNegativeResult = breakdown.commissionAdminCajaFormulaRaw < -0.005
    val resultBrush = if (isNegativeResult) {
        Brush.linearGradient(listOf(RiskRed, Color(0xFF7B1624)))
    } else {
        Brush.linearGradient(listOf(ImperialTeal, MidnightNavy))
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(2.2.dp, if (isNegativeResult) RiskRed else BurnishedGold),
        shadowElevation = 5.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("admin_caja_delivery_result_highlight_box")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(resultBrush)
                .padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Surface(
                color = if (isNegativeResult) Color.White.copy(alpha = 0.2f) else BurnishedGold.copy(alpha = 0.25f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, if (isNegativeResult) Color.White.copy(alpha = 0.5f) else BurnishedGold)
            ) {
                Text(
                    text = "CANTIDAD DE DINERO A ENTREGAR A CAJA",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isNegativeResult) Color.White else Color(0xFFFFF3C4),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }

            Text(
                text = if (isNegativeResult) {
                    "-${formatMoney(kotlin.math.abs(breakdown.commissionAdminCajaFormulaRaw))}"
                } else {
                    formatMoney(breakdown.commissionAdminCajaFormulaAmount)
                },
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Black,
                    fontSize = 30.sp
                ),
                color = if (isNegativeResult) Color.White else Color(0xFFFFE082),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("admin_caja_cash_on_hand_value")
            )

            Text(
                text = "Venta cobrada − Com. vend. comisión − Com. gastos op. − Desc. vend. pago fijo − Pago % Admin",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Color.White.copy(alpha = 0.9f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (breakdown.totalPrizes > 0.0) {
                Surface(
                    color = Color.Black.copy(alpha = 0.22f),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Premios: ${formatMoney(breakdown.totalPrizes)} • Saldo descontando premios: ${formatMoney(breakdown.requiredByCajaAmount)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CommissionAdminCajaDeliveryMainPanel(
    actor: UserEntity,
    accounting: AdminCajaAccountingSummary,
    pendingCollections: AdminPendingCollectionsSummary,
    selectedScope: String,
    onSelectScope: (String) -> Unit,
    allCollectedCount: Int,
    pendingDeliveryCount: Int,
    deliveredCount: Int,
    breakdown: AdminTreasuryRequirementBreakdown,
    pendingDeliveryBreakdown: AdminTreasuryRequirementBreakdown,
    onOpenDeliveredHistory: () -> Unit,
    onDeliverToCaja: () -> Unit
) {
    val netOpPositive = breakdown.netOperationalCommissionRemaining >= 0.0
    val headerBrush = Brush.horizontalGradient(listOf(MidnightNavy, ImperialTeal))

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(2.dp, ImperialTeal),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_caja_commission_main_panel_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Bold executive gradient header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBrush)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalanceWallet,
                        contentDescription = "Panel Principal Caja y Entrega",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Liquidación de Caja y Entrega",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Sorteos cobrados de tu administración • ${breakdown.collectedDrawsCount} sorteo(s) en ${breakdown.invoiceCount} factura(s)",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.9f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                AdminCompensationChip(compType = CompensationType.PERCENTAGE)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Scope filter chips: Por Entregar (En Mano) / Todos Cobrados / Entregados
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val options = listOf(
                        Triple("PENDING_DELIVERY", "Por Entregar ($pendingDeliveryCount)", "admin_comm_scope_hand"),
                        Triple("ALL_COLLECTED", "Todos Cobrados ($allCollectedCount)", "admin_comm_scope_all"),
                        Triple("DELIVERED", "Entregados ($deliveredCount)", "admin_comm_scope_delivered")
                    )
                    items(options, key = { it.first }) { (key, label, tag) ->
                        FilterChip(
                            selected = selectedScope == key,
                            onClick = { onSelectScope(key) },
                            label = {
                                Text(
                                    text = label,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selectedScope == key) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag(tag)
                        )
                    }
                }

                // Pending Draws & Total to Collect (venta - premios - comisión pago vendedor)
                // Styled as side-by-side tinted bordered boxes matching the "Entradas y Salidas" boxes
                val isToCollectNegative = pendingCollections.totalToCollectNet < -0.005
                val toCollectFormatted = if (isToCollectNegative) {
                    "-${formatMoney(kotlin.math.abs(pendingCollections.totalToCollectNet))}"
                } else {
                    formatMoney(pendingCollections.totalToCollectNet)
                }
                val toCollectContainerColor = if (isToCollectNegative) {
                    RiskRedContainer.copy(alpha = 0.7f)
                } else {
                    RiskGreenContainer.copy(alpha = 0.7f)
                }
                val toCollectAccentColor = if (isToCollectNegative) RiskRed else RiskGreen

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = RiskAmberContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.2.dp, RiskAmber),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_caja_pending_draws_box")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Sorteos Pend. Cobro",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pendingCollections.totalPendingDrawsCount}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 18.sp
                                    ),
                                    color = BurnishedGold,
                                    maxLines = 1,
                                    modifier = Modifier.testTag("admin_caja_pending_draws_count_value")
                                )
                                Text(
                                    text = if (pendingCollections.boothsWithPendingDrawsCount > 0) {
                                        "En ${pendingCollections.boothsWithPendingDrawsCount} puesto(s) por cobrar"
                                    } else {
                                        "Sin sorteos pendientes"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.75f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Surface(
                            color = toCollectContainerColor,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.2.dp, toCollectAccentColor),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("admin_caja_total_to_collect_box")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = "Total por Recaudar",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = toCollectFormatted,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = if (toCollectFormatted.length > 11) 14.sp else 16.sp
                                    ),
                                    color = toCollectAccentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("admin_caja_total_to_collect_value")
                                )
                                Text(
                                    text = "Venta - Premios - Com. Vend.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepInkText.copy(alpha = 0.75f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    if (pendingCollections.totalPendingDrawsCount > 0) {
                        Text(
                            text = "Por recaudar: Venta ${formatMoney(pendingCollections.totalPendingSales)} − Premios ${formatMoney(pendingCollections.totalPendingPrizes)} − Com. Vend. ${formatMoney(pendingCollections.totalPendingSellerCommission)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 2.dp)
                        )
                    }
                }

                // 1. Suma del total de venta de sorteos cobrados de su administración
                Surface(
                    color = MidnightNavy.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, MidnightNavy.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_caja_collected_sales_total_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Venta Total de Sorteos Cobrados",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = MidnightNavy
                            )
                            Text(
                                text = "Suma total vendida en ${breakdown.collectedDrawsCount} sorteo(s) cobrado(s) de tu administración",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatMoney(breakdown.totalSales),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Black
                            ),
                            color = MidnightNavy,
                            modifier = Modifier.testTag("admin_caja_collected_sales_total")
                        )
                    }
                }

                // 2. Total de comisión por venta de sorteos cobrados del administrador (Pago + Gastos Op.)
                Surface(
                    color = BurnishedGold.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.3.dp, BurnishedGold.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_caja_total_admin_commission_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Total Comisión por Venta del Administrador (${"%.1f".format(breakdown.totalAdminSalesCommissionPct)}%)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = DeepInkText
                            )
                            Text(
                                text = "Pago Admin (${"%.1f".format(breakdown.adminCommissionPct)}%) + Gastos Operativos (${"%.1f".format(breakdown.adminOperationalExpensePct)}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatMoney(breakdown.totalAdminSalesCommission),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = BurnishedGold,
                            modifier = Modifier.testTag("admin_caja_total_admin_commission_value")
                        )
                    }
                }

                // 4 & 5. Side-by-side: Pago del Administrador por Venta & Comisión Gastos Operativos
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminCommissionMetricTile(
                        title = "Pago Admin (${"%.1f".format(breakdown.adminCommissionPct)}%)",
                        value = formatMoney(breakdown.adminCommissionAmount),
                        subtitle = "Pago del Admin por venta",
                        icon = Icons.Default.Payments,
                        accentColor = RiskGreen,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_caja_generated_pay_tile")
                    )
                    AdminCommissionMetricTile(
                        title = "Gastos Op. (${"%.1f".format(breakdown.adminOperationalExpensePct)}%)",
                        value = formatMoney(breakdown.adminOperationalExpenseCommission),
                        subtitle = "Suma % gastos operativos",
                        icon = Icons.Default.BuildCircle,
                        accentColor = ImperialTeal,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_caja_generated_op_tile")
                    )
                }

                // 3. Pago de vendedores por comisión (with note about fixed-salary sellers)
                CommissionPanelDetailRowCard(
                    title = "Pago Vendedores por Comisión",
                    value = formatMoney(breakdown.commissionSellersTotal),
                    note = "Los vendedores con pago fijo los paga el administrador y el dinero lo provee el departamento de Caja.",
                    icon = Icons.Default.Groups,
                    accentColor = BurnishedGold,
                    valueTag = "admin_caja_commission_sellers_total"
                )

                // 6. Descuentos de vendedores por pago fijo (with note about commission sellers & Admin discounts)
                CommissionPanelDetailRowCard(
                    title = "Descuentos Vendedores Pago Fijo",
                    value = formatMoney(breakdown.fixedSalarySellerDiscountsTotal),
                    note = "Declarados en facturas de vendedores con pago fijo. Los descuentos de vendedores por comisión (${formatMoney(breakdown.commissionSellerDiscountsTotal)}) y del Admin (${formatMoney(breakdown.adminDeclaredDiscountsTotal)}) están cubiertos en la comisión de gastos operativos (Saldo neto Op.: ${formatMoney(breakdown.netOperationalCommissionRemaining)}).",
                    icon = Icons.Default.ReceiptLong,
                    accentColor = RiskRed,
                    valueTag = "admin_caja_fixed_seller_discounts_total"
                )

                // Step-by-step arithmetic equation breakdown for full audit transparency
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Desglose del Cálculo de Entrega a Caja",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        InvoiceKeyValueRow(
                            label = "(+) Venta total de sorteos cobrados:",
                            value = formatMoney(breakdown.totalSales),
                            valueColor = MidnightNavy,
                            bold = true
                        )
                        InvoiceKeyValueRow(
                            label = "(-) Pago de comisión vendedores por comisión:",
                            value = "-${formatMoney(breakdown.commissionSellersTotal)}",
                            valueColor = RiskRed
                        )
                        InvoiceKeyValueRow(
                            label = "(-) Total comisión gastos operativos (${"%.1f".format(breakdown.adminOperationalExpensePct)}%):",
                            value = "-${formatMoney(breakdown.adminOperationalExpenseCommission)}",
                            valueColor = RiskRed
                        )
                        InvoiceKeyValueRow(
                            label = "(-) Descuentos vendedores pago fijo:",
                            value = "-${formatMoney(breakdown.fixedSalarySellerDiscountsTotal)}",
                            valueColor = RiskRed
                        )
                        InvoiceKeyValueRow(
                            label = "(-) Pago comisión del Administrador (${"%.1f".format(breakdown.adminCommissionPct)}%):",
                            value = "-${formatMoney(breakdown.adminCommissionAmount)}",
                            valueColor = RiskRed
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        InvoiceKeyValueRow(
                            label = "Control Gastos Op. (Com. Op. − Desc. cubiertos):",
                            value = formatMoney(breakdown.netOperationalCommissionRemaining),
                            valueColor = if (netOpPositive) RiskGreen else RiskRed,
                            bold = true
                        )
                    }
                }

                // Quick status strip: paid invoices total + popup access to Ya entregadas a Caja
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("admin_caja_paid_invoices_total_row"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Total de facturas pagadas:",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$allCollectedCount • ${formatMoney(accounting.totalHistoricalNet)}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = ImperialTeal,
                                modifier = Modifier.testTag("admin_caja_paid_invoices_total")
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        InvoiceKeyValueRow(
                            label = "Facturas por confirmar pago:",
                            value = "${accounting.pendingConfirmInvoices.size}",
                            valueColor = if (accounting.pendingConfirmInvoices.isNotEmpty()) RiskAmber else MaterialTheme.colorScheme.onSurface
                        )
                        InvoiceKeyValueRow(
                            label = "Facturas pendientes de cobro:",
                            value = "${accounting.pendingCollectionInvoices.size}",
                            valueColor = MaterialTheme.colorScheme.onSurface
                        )
                        InvoiceKeyValueRow(
                            label = "Facturas ya entregadas a Caja:",
                            value = "${accounting.deliveredInvoices.size} • ${formatMoney(accounting.deliveredNetCash)}",
                            valueColor = RiskGreen,
                            bold = true
                        )
                        OutlinedButton(
                            onClick = onOpenDeliveredHistory,
                            border = BorderStroke(1.2.dp, RiskGreen),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp)
                                .heightIn(min = 48.dp)
                                .testTag("admin_caja_open_delivered_history_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = "Abrir histórico de facturas ya entregadas a Caja",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Ver Histórico: Ya Entregadas a Caja (${accounting.deliveredInvoices.size})",
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Default.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (accounting.pendingDeliveryInvoices.isNotEmpty()) {
                    Button(
                        onClick = onDeliverToCaja,
                        colors = ButtonDefaults.buttonColors(containerColor = ImperialTeal),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("admin_caja_screen_deliver_btn")
                    ) {
                        Icon(Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Entregar ${accounting.pendingDeliveryInvoices.size} Factura(s) a Caja • ${formatMoney(pendingDeliveryBreakdown.commissionAdminCajaFormulaAmount)}",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                } else {
                    Surface(
                        color = RiskGreen.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RiskGreen.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = RiskGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Al día: no tienes facturas en mano pendientes de entregar al departamento de Caja.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommissionPanelDetailRowCard(
    title: String,
    value: String,
    note: String,
    icon: ImageVector,
    accentColor: Color,
    valueTag: String
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.08f),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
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
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = accentColor,
                    modifier = Modifier.testTag(valueTag)
                )
            }
            Text(
                text = note,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AdminCommissionMetricTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accentColor.copy(alpha = 0.09f),
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                ),
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdminCajaDiscountsOverviewCard(
    discounts: List<CollectionInvoiceDiscountEntity>,
    timeZone: TimeZone,
    onOpenFullDiscountsTab: () -> Unit
) {
    val totalAmount = remember(discounts) { discounts.sumOf { it.amount } }
    val adminAmount = remember(discounts) {
        discounts.filter { !it.detailedByRoleEnum.isStandardSeller }.sumOf { it.amount }
    }
    val sellerAmount = remember(discounts) {
        discounts.filter { it.detailedByRoleEnum.isStandardSeller }.sumOf { it.amount }
    }
    val fmt = remember(timeZone.id) {
        SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_caja_discounts_summary_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionHeader(
                title = "Resumen de Descuentos (${discounts.size})",
                subtitle = "Detalle consolidado de descuentos declarados por Administrador y Vendedores"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatMetricCard(
                    title = "Total Descuentos",
                    value = formatMoney(totalAmount),
                    subtitle = "${discounts.size} registro(s)",
                    icon = Icons.Default.Discount,
                    accentColor = RiskRed,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    title = "Admin / Vendedor",
                    value = formatMoney(adminAmount),
                    subtitle = "Vend: ${formatMoney(sellerAmount)}",
                    icon = Icons.Default.ReceiptLong,
                    accentColor = BurnishedGold,
                    modifier = Modifier.weight(1f)
                )
            }

            if (discounts.isEmpty()) {
                Text(
                    text = "Aún no se registran descuentos en tus facturas de cobro.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                discounts.take(3).forEach { item ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = invoiceDiscountTypeIcon(item.discountTypeEnum),
                                contentDescription = item.discountTypeLabel,
                                tint = ImperialTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.discountTypeLabel} • ${item.boothName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${item.detailedByRoleLabelEs} • ${fmt.format(Date(item.discountDateMillis))}${if (item.detail.isNotBlank()) " • ${item.detail}" else ""}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "-${formatMoney(item.amount)}",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = RiskRed
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onOpenFullDiscountsTab,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("admin_caja_open_discounts_tab_btn")
            ) {
                Icon(Icons.Default.ListAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Ver detalle completo de todos los descuentos (${discounts.size})",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
