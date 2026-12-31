package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.data.repository.AdminFactGenPendEngine
import com.example.data.repository.AdminPendingCollectionEngine
import com.example.data.repository.AdminProjectionsEngine
import com.example.data.repository.BoothCollectionOverview
import com.example.data.repository.CajaAdminCollectionEngine
import com.example.data.repository.CajaAdminOverview
import com.example.data.repository.CajaDashboardEngine
import com.example.data.repository.CajaDashboardPeriod
import com.example.data.repository.CollectionInvoiceEngine
import com.example.data.repository.DeletedBillingDiscountReport
import com.example.data.repository.DeletedPendingInvoiceReport
import com.example.data.repository.FactGenPendCategory
import com.example.data.repository.FactGenPendDateRangePreset
import com.example.data.repository.ReclaimedMovementReportFilter
import com.example.data.repository.ReclaimedPrizeMovementReportEngine
import com.example.data.repository.RotatorCollectionEngine
import com.example.data.repository.RotatorCollectionWorkspace
import com.example.data.repository.SellerWinnersSearchEngine
import com.example.security.SecurityConstants
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.viewmodel.MainUiState
import com.example.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class RecaudacionesDatePreset(val labelEs: String) {
    TODAY("Hoy"),
    WEEK("Semana"),
    DAYS_15("15 Días"),
    DAYS_30("30 Días"),
    CUSTOM("Intervalo")
}

private enum class RecaudacionesInternalSubmenu(val labelEs: String) {
    RECAUDACIONES("Recaudaciones"),
    PREMIOS_REQUERIDOS("Premios Requeridos")
}

private enum class ReclaimedPrizesInnerView(val labelEs: String) {
    CUSTODIA("Custodia y Devolución"),
    FACTURAS_DEVOLUCION("Facturas Devolución"),
    REPORTE_MOVIMIENTOS("Reporte Movimientos")
}

@Composable
fun FinanceAndCashierScreen(
    uiState: MainUiState,
    viewModel: MainViewModel,
    forcedSubTab: Int? = null,
    onRequestSubTabSwitch: ((Int) -> Unit)? = null
) {
    val actor = uiState.currentUser ?: return
    val isOwner = actor.roleEnum == UserRole.OWNER
    val isAdmin = actor.roleEnum == UserRole.ADMINISTRATOR
    val isExecutive = actor.roleEnum.isExecutive
    val canAccessRecaudaciones = isAdmin || actor.roleEnum == UserRole.CASHIER || isExecutive
    val canAssignRollsToAdmins = actor.roleEnum == UserRole.CASHIER || isExecutive

    // 13=Dashboard Caja, 3=Cobro Puestos (Admin), 4=Recaudaciones & Facturas, 0=Caja (C$), 5=Rollos Admins (Caja/Dir), 1=Gastos/Insumos, 2=Admin %
    var internalSubTab by remember(actor.id) { mutableIntStateOf(if (isAdmin) 3 else 13) }
    var cajaDashboardPeriod by remember(actor.id) { mutableStateOf(CajaDashboardPeriod.ALL) }
    var showCajaRetainedPrizesDialog by remember { mutableStateOf(false) }
    val subTab = forcedSubTab ?: internalSubTab
    val switchSubTab: (Int) -> Unit = { target ->
        if (onRequestSubTabSwitch != null) {
            onRequestSubTabSwitch(target)
        } else {
            internalSubTab = target
        }
    }
    var showHandoverDialog by remember { mutableStateOf(false) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var showSupplyDialog by remember { mutableStateOf(false) }
    var showAssignAdminRollsDialog by remember { mutableStateOf(false) }
    var preselectedAdminForRolls by remember { mutableStateOf<UserEntity?>(null) }
    var dateIntervalDays by remember { mutableIntStateOf(30) }
    var selectedAdminBoothId by remember(actor.id) { mutableStateOf<String?>(null) }
    var invoiceStatusFilter by remember { mutableStateOf("ALL") }
    var generateDialogOverview by remember { mutableStateOf<BoothCollectionOverview?>(null) }
    var reportDialogInvoice by remember { mutableStateOf<CollectionInvoiceEntity?>(null) }
    var deletingPendingInvoice by remember { mutableStateOf<CollectionInvoiceEntity?>(null) }
    var deletedInvoiceReport by remember { mutableStateOf<DeletedPendingInvoiceReport?>(null) }
    var showBoothCashLimitDialog by remember { mutableStateOf(false) }
    var reclaimedPrizesFilter by remember { mutableStateOf("ALL") }
    var cajaReversalDialogItem by remember { mutableStateOf<ReclaimedPendingPrizeEntity?>(null) }
    var execReversalDecisionDialog by remember { mutableStateOf<Pair<ReclaimedPendingPrizeEntity, Boolean>?>(null) }
    var rotatorSearchQuery by remember(actor.id) { mutableStateOf("") }
    var selectedRotatorId by remember(actor.id) { mutableStateOf<String?>(null) }
    var confirmCollectRotatorWorkspace by remember { mutableStateOf<RotatorCollectionWorkspace?>(null) }
    var viewingRotatorReceipt by remember { mutableStateOf<RotatorCashCollectionEntity?>(null) }
    var revokingRotatorInvoice by remember { mutableStateOf<RotatorCashCollectionEntity?>(null) }
    var deletingRotatorInvoice by remember { mutableStateOf<RotatorCashCollectionEntity?>(null) }
    var pendingCollectionSortByAmount by remember(actor.id) { mutableStateOf(true) }
    var cajaLoanAuditStartDateKey by remember(actor.id) { mutableStateOf("") }
    var cajaLoanAuditEndDateKey by remember(actor.id) { mutableStateOf("") }
    var showCajaDirectTransferToLoansDialog by remember { mutableStateOf(false) }
    var viewingCajaLoanDebitReport by remember { mutableStateOf<com.example.data.repository.CajaToLoanFundDebitReport?>(null) }
    val printContext = LocalContext.current
    var selectedCajaBillingAdminId by remember(actor.id) { mutableStateOf<String?>(null) }
    var cajaBillingAdminTypeFilter by remember(actor.id) { mutableStateOf("ALL") }
    var cajaBillingAdminSearch by remember(actor.id) { mutableStateOf("") }
    var cajaAdminBillingInnerTab by remember(actor.id) { mutableStateOf(CajaAdminBillingInnerTab.COBRO) }
    var cajaAdminInvoiceCategory by remember(actor.id) { mutableStateOf(CajaAdminInvoiceCategory.GENERADAS) }
    var cajaAdminInvoiceDateFilter by remember(actor.id) { mutableStateOf(CajaAdminInvoiceDateFilter.ALL) }
    var cajaAdminInvoicesSelectedAdminId by remember(actor.id) { mutableStateOf("ALL") }
    var viewingAdminDiscountsAdminId by remember(actor.id) { mutableStateOf<String?>(null) }
    var viewingCajaAdminInvoiceReport by remember { mutableStateOf<CajaAdminInvoiceEntity?>(null) }
    var deletedDiscountReportFromDialog by remember { mutableStateOf<DeletedBillingDiscountReport?>(null) }
    var deletingCajaAdminInvoice by remember { mutableStateOf<CajaAdminInvoiceEntity?>(null) }
    var confirmingCajaAdminInvoice by remember { mutableStateOf<CajaAdminInvoiceEntity?>(null) }
    var showCreateInitialFundingDialog by remember { mutableStateOf(false) }
    var viewingInitialFundingReport by remember { mutableStateOf<Pair<CajaInitialFundingInvoiceEntity, CajaInitialFundingReportMode>?>(null) }
    var validatingInitialFundingInvoice by remember { mutableStateOf<CajaInitialFundingInvoiceEntity?>(null) }
    var cancellingInitialFundingInvoice by remember { mutableStateOf<CajaInitialFundingInvoiceEntity?>(null) }
    var initialFundingStatusFilter by remember(actor.id) { mutableStateOf("ALL") }
    var initialFundingDatePreset by remember(actor.id) { mutableStateOf("ALL") }
    var initialFundingManagerFilter by remember(actor.id) { mutableStateOf("ALL") }
    var initialFundingSearch by remember(actor.id) { mutableStateOf("") }

    val activeTimeZone = remember(uiState.authoritativeTimeZoneId) {
        TimeZone.getTimeZone(uiState.authoritativeTimeZoneId)
    }
    val serverNowMillis = uiState.serverClock.currentServerMillis()
    var cajaAdminInvoiceInterval by remember(actor.id, activeTimeZone.id) {
        mutableStateOf(currentBiMonthlyInterval(serverNowMillis, activeTimeZone))
    }
    val todayDayKey = remember(serverNowMillis / 60_000L, activeTimeZone.id) {
        AdminFactGenPendEngine.formatDayKey(serverNowMillis, activeTimeZone)
    }

    var factGenPendCategory by remember(actor.id) { mutableStateOf(FactGenPendCategory.PENDING_PAYMENT) }
    var factGenPendBoothId by remember(actor.id) { mutableStateOf<String?>(null) }
    var factGenPendDatePreset by remember(actor.id) { mutableStateOf(FactGenPendDateRangePreset.LAST_30_DAYS) }
    var factGenPendCustomStartDay by remember(actor.id) { mutableStateOf(todayDayKey) }
    var factGenPendCustomEndDay by remember(actor.id) { mutableStateOf(todayDayKey) }
    var factGenPendSearchQuery by remember(actor.id) { mutableStateOf("") }
    var showFactGenPendStartPicker by remember { mutableStateOf(false) }
    var showFactGenPendEndPicker by remember { mutableStateOf(false) }
    var recaudacionesDatePreset by remember(actor.id) { mutableStateOf(RecaudacionesDatePreset.DAYS_30) }
    var recaudacionesCustomStartDay by remember(actor.id) {
        mutableStateOf(AdminProjectionsEngine.shiftDaysKey(serverNowMillis, -14, activeTimeZone))
    }
    var recaudacionesCustomEndDay by remember(actor.id) { mutableStateOf(todayDayKey) }
    var showRecaudacionesStartPicker by remember { mutableStateOf(false) }
    var showRecaudacionesEndPicker by remember { mutableStateOf(false) }
    var showReclaimedPrizesHistoryDialog by remember { mutableStateOf(false) }
    var recaudacionesSubmenu by remember(actor.id) { mutableStateOf(RecaudacionesInternalSubmenu.RECAUDACIONES) }
    var reclaimedInnerView by remember(actor.id) { mutableStateOf(ReclaimedPrizesInnerView.CUSTODIA) }
    var movementReportFilter by remember(actor.id) { mutableStateOf(ReclaimedMovementReportFilter.ALL) }
    var movementReportSearch by remember(actor.id) { mutableStateOf("") }
    var creatingReturnInvoiceForPrize by remember { mutableStateOf<ReclaimedPendingPrizeEntity?>(null) }
    var inspectingReclaimedPrizeTicket by remember { mutableStateOf<ReclaimedPendingPrizeEntity?>(null) }
    var viewingReturnInvoice by remember { mutableStateOf<ReclaimedPrizeReturnInvoiceEntity?>(null) }
    var cancellingReturnInvoice by remember { mutableStateOf<ReclaimedPrizeReturnInvoiceEntity?>(null) }
    var pendingDiscountWarningInvoice by remember { mutableStateOf<CollectionInvoiceEntity?>(null) }
    var reviewingDiscountInvoice by remember { mutableStateOf<CollectionInvoiceEntity?>(null) }
    var pendingRotatorDiscountWarningInvoice by remember { mutableStateOf<RotatorCashCollectionEntity?>(null) }
    var cajaDescuentosDateRange by remember(actor.id) { mutableStateOf(CajaDiscountDateRange.INTERVAL) }
    var cajaDescuentosInnerTab by remember(actor.id) { mutableStateOf(CajaDescuentosInnerTab.DESCUENTOS) }

    val requestFactGenPendAcceptPayment: (CollectionInvoiceEntity) -> Unit = { inv ->
        if (inv.sellerDiscountAmount > 0.005 || inv.adminDiscountAmount > 0.005) {
            pendingDiscountWarningInvoice = inv
        } else {
            viewModel.adminAcceptCollectionInvoice(inv.id)
        }
    }

    val requestConfirmRotatorPayment: (RotatorCashCollectionEntity) -> Unit = { inv ->
        if (inv.rotatorExpenseDiscountTotal > 0.005 || inv.rotatorModifiedDeliveryAmount != null) {
            pendingRotatorDiscountWarningInvoice = inv
        } else {
            viewModel.adminConfirmRotatorPayment(
                invoiceId = inv.id,
                onConfirmed = { confirmed -> viewingRotatorReceipt = confirmed }
            )
        }
    }

    // Admin Booth Overviews for the top horizontal swipeable strip & bottom withdrawal panel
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
        if (!isAdmin) {
            emptyList()
        } else {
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
    }
    LaunchedEffect(adminBoothOverviews) {
        if (selectedAdminBoothId == null || adminBoothOverviews.none { it.booth.id == selectedAdminBoothId }) {
            selectedAdminBoothId = adminBoothOverviews.firstOrNull()?.booth?.id
        }
    }

    val adminPendingCollectionDashboard = remember(
        isAdmin,
        uiState.activeTenantId,
        adminBoothOverviews,
        uiState.scopedDraws,
        uiState.tickets,
        uiState.dailyDrawRegistry,
        serverNowMillis / 30_000L,
        activeTimeZone.id
    ) {
        if (!isAdmin) {
            null
        } else {
            AdminPendingCollectionEngine.buildDashboard(
                tenantId = uiState.activeTenantId,
                boothOverviews = adminBoothOverviews,
                draws = uiState.scopedDraws,
                tickets = uiState.tickets,
                dailyRegistry = uiState.dailyDrawRegistry,
                serverNowMillis = serverNowMillis,
                timeZone = activeTimeZone
            )
        }
    }

    val factGenPendBoothOptions = remember(
        isAdmin,
        uiState.scopedBooths,
        uiState.scopedCollectionInvoices,
        uiState.scopedDeletedCollectionInvoices
    ) {
        if (!isAdmin) {
            emptyList()
        } else {
            AdminFactGenPendEngine.buildBoothFilterOptions(
                scopedBooths = uiState.scopedBooths,
                invoices = uiState.scopedCollectionInvoices,
                deletedInvoices = uiState.scopedDeletedCollectionInvoices
            )
        }
    }

    val factGenPendResult = remember(
        isAdmin,
        uiState.scopedCollectionInvoices,
        uiState.scopedDeletedCollectionInvoices,
        uiState.scopedRotatorCashCollections,
        factGenPendCategory,
        factGenPendBoothId,
        factGenPendDatePreset,
        factGenPendCustomStartDay,
        factGenPendCustomEndDay,
        factGenPendSearchQuery,
        serverNowMillis / 30_000L,
        activeTimeZone.id
    ) {
        if (!isAdmin) {
            null
        } else {
            AdminFactGenPendEngine.filterAndOrganize(
                invoices = uiState.scopedCollectionInvoices,
                deletedInvoices = uiState.scopedDeletedCollectionInvoices,
                rotatorInvoices = uiState.scopedRotatorCashCollections,
                category = factGenPendCategory,
                selectedBoothId = factGenPendBoothId,
                datePreset = factGenPendDatePreset,
                customStartDayKey = factGenPendCustomStartDay,
                customEndDayKey = factGenPendCustomEndDay,
                searchQuery = factGenPendSearchQuery,
                serverNowMillis = serverNowMillis,
                timeZone = activeTimeZone
            )
        }
    }

    // Admin / Recaudación "Cobro Rotador" candidates and selected rotator workspace
    val rotatorCollectionCandidates = remember(
        actor.id,
        actor.role,
        uiState.activeTenantId,
        uiState.users,
        uiState.scopedBooths,
        uiState.booths,
        uiState.scopedDraws,
        uiState.tickets,
        uiState.winningNumberSales,
        uiState.scopedDeletedTicketReports,
        uiState.scopedRotatorBoothAssignments,
        uiState.dailyDrawRegistry,
        uiState.finishedDrawRecords,
        uiState.scopedRotatorCashCollections,
        rotatorSearchQuery,
        serverNowMillis / 30_000L,
        activeTimeZone.id
    ) {
        if (!canAccessRecaudaciones) {
            emptyList()
        } else {
            RotatorCollectionEngine.buildRotatorCandidateList(
                actor = actor,
                tenantId = uiState.activeTenantId,
                users = uiState.users,
                scopedBooths = uiState.scopedBooths,
                allBooths = uiState.booths,
                draws = uiState.scopedDraws,
                tickets = uiState.tickets,
                winningNumberSales = uiState.winningNumberSales,
                deletedTicketReports = uiState.scopedDeletedTicketReports,
                assignments = uiState.scopedRotatorBoothAssignments,
                dailyRegistry = uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId },
                finishedRecords = uiState.finishedDrawRecords.filter { it.tenantId == uiState.activeTenantId },
                pastCollections = uiState.scopedRotatorCashCollections,
                searchQuery = rotatorSearchQuery,
                serverNowMillis = serverNowMillis,
                timeZone = activeTimeZone
            )
        }
    }
    LaunchedEffect(rotatorCollectionCandidates) {
        if (selectedRotatorId == null || rotatorCollectionCandidates.none { it.rotatorId == selectedRotatorId }) {
            selectedRotatorId = rotatorCollectionCandidates.firstOrNull()?.rotatorId
        }
    }
    val selectedRotatorWorkspace = remember(
        selectedRotatorId,
        actor.id,
        uiState.activeTenantId,
        uiState.users,
        uiState.scopedBooths,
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
        activeTimeZone.id
    ) {
        val targetId = selectedRotatorId ?: return@remember null
        if (!canAccessRecaudaciones) return@remember null
        RotatorCollectionEngine.buildRotatorCollectionWorkspace(
            rotatorId = targetId,
            actor = actor,
            tenantId = uiState.activeTenantId,
            users = uiState.users,
            scopedBooths = uiState.scopedBooths,
            allBooths = uiState.booths,
            draws = uiState.scopedDraws,
            tickets = uiState.tickets,
            winningNumberSales = uiState.winningNumberSales,
            deletedTicketReports = uiState.scopedDeletedTicketReports,
            assignments = uiState.scopedRotatorBoothAssignments,
            dailyRegistry = uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId },
            finishedRecords = uiState.finishedDrawRecords.filter { it.tenantId == uiState.activeTenantId },
            pastCollections = uiState.scopedRotatorCashCollections,
            deletedCollections = uiState.scopedDeletedRotatorCashCollections,
            serverNowMillis = serverNowMillis,
            timeZone = activeTimeZone
        )
    }
    val pendingRotatorsToCollectCount = remember(rotatorCollectionCandidates) {
        rotatorCollectionCandidates.count { it.pendingDrawsCount > 0 || kotlin.math.abs(it.pendingNetToCollect) > 0.005 }
    }

    val adminBoothCashLimit = uiState.systemPrefs.boothUncollectedLimitForAdmin(actor.id)
    val boothSpecificCashLimits = uiState.systemPrefs.boothSpecificUncollectedCashLimits
    val customBoothLimitsCount = remember(adminBoothOverviews, boothSpecificCashLimits) {
        adminBoothOverviews.count { boothSpecificCashLimits.containsKey(it.booth.id) }
    }
    val exceededBoothCashAlerts = remember(adminBoothOverviews, adminBoothCashLimit, boothSpecificCashLimits) {
        if (!isAdmin) emptyList()
        else CollectionInvoiceEngine.evaluateBoothCashLimitAlerts(
            overviews = adminBoothOverviews,
            maxUncollectedCashLimit = adminBoothCashLimit,
            perBoothLimitOverrides = boothSpecificCashLimits
        )
    }

    val (recaudacionesStartKey, recaudacionesEndKey) = remember(
        recaudacionesDatePreset,
        recaudacionesCustomStartDay,
        recaudacionesCustomEndDay,
        serverNowMillis / 60_000L,
        activeTimeZone.id
    ) {
        when (recaudacionesDatePreset) {
            RecaudacionesDatePreset.TODAY -> todayDayKey to todayDayKey
            RecaudacionesDatePreset.WEEK -> AdminProjectionsEngine.shiftDaysKey(serverNowMillis, -6, activeTimeZone) to todayDayKey
            RecaudacionesDatePreset.DAYS_15 -> AdminProjectionsEngine.shiftDaysKey(serverNowMillis, -14, activeTimeZone) to todayDayKey
            RecaudacionesDatePreset.DAYS_30 -> AdminProjectionsEngine.shiftDaysKey(serverNowMillis, -29, activeTimeZone) to todayDayKey
            RecaudacionesDatePreset.CUSTOM -> {
                val s = recaudacionesCustomStartDay.ifBlank { todayDayKey }
                val e = recaudacionesCustomEndDay.ifBlank { todayDayKey }
                if (s <= e) s to e else e to s
            }
        }
    }
    val recaudacionesRangeStartMs = remember(recaudacionesStartKey, activeTimeZone.id) {
        AdminProjectionsEngine.dayStartMillis(recaudacionesStartKey, activeTimeZone)
    }
    val recaudacionesRangeEndMs = remember(recaudacionesEndKey, activeTimeZone.id) {
        AdminProjectionsEngine.dayEndMillis(recaudacionesEndKey, activeTimeZone)
    }
    val recaudacionesFilteredInvoices = remember(
        uiState.scopedCollectionInvoices,
        recaudacionesRangeStartMs,
        recaudacionesRangeEndMs
    ) {
        uiState.scopedCollectionInvoices.filter { inv ->
            inv.createdAt in recaudacionesRangeStartMs..recaudacionesRangeEndMs
        }
    }
    val recaudacionesFilteredReclaimedPrizes = remember(
        uiState.scopedReclaimedPendingPrizes,
        recaudacionesRangeStartMs,
        recaudacionesRangeEndMs
    ) {
        uiState.scopedReclaimedPendingPrizes.filter { item ->
            item.createdAt in recaudacionesRangeStartMs..recaudacionesRangeEndMs
        }
    }
    val recaudacionesFilteredReturnInvoices = remember(
        uiState.scopedReclaimedPrizeReturnInvoices,
        recaudacionesRangeStartMs,
        recaudacionesRangeEndMs
    ) {
        uiState.scopedReclaimedPrizeReturnInvoices.filter { inv ->
            inv.createdAt in recaudacionesRangeStartMs..recaudacionesRangeEndMs
        }
    }
    val reclaimedMovementReportSnapshot = remember(
        recaudacionesFilteredReclaimedPrizes,
        recaudacionesFilteredReturnInvoices,
        movementReportFilter,
        movementReportSearch
    ) {
        ReclaimedPrizeMovementReportEngine.buildMovementReport(
            reclaimedPrizes = recaudacionesFilteredReclaimedPrizes,
            returnInvoices = recaudacionesFilteredReturnInvoices,
            filter = movementReportFilter,
            searchQuery = movementReportSearch
        )
    }
    val adminCajaAccounting = remember(recaudacionesFilteredInvoices) {
        CollectionInvoiceEngine.computeAdminCajaAccounting(recaudacionesFilteredInvoices)
    }

    // Accounting Segregation Calculations (excluding voided tickets)
    val validTickets = remember(uiState.scopedTickets) { uiState.scopedTickets.filter { !it.isVoided } }
    val activeTransitTotal = remember(validTickets) {
        validTickets.filter { it.shiftStateEnum == ShiftAccountingState.ACTIVE_TRANSIT }.sumOf { it.amount }
    }
    val closedReceivableTotal = remember(validTickets) {
        validTickets.filter { it.shiftStateEnum == ShiftAccountingState.CLOSED_RECEIVABLE }.sumOf { it.amount }
    }
    val settledCashTotal = remember(validTickets) {
        validTickets.filter { it.shiftStateEnum == ShiftAccountingState.SETTLED }.sumOf { it.amount }
    }
    val unclaimedSubExpenses = remember(uiState.scopedSubstituteShifts) {
        uiState.scopedSubstituteShifts.filter { !it.expensesClaimedInCashier }.sumOf { it.totalLogisticalExpenses }
    }
    val undeductedCashierExpenses = remember(uiState.scopedCashierExpenses) {
        uiState.scopedCashierExpenses.filter { !it.deductedInHandover }.sumOf { it.amount }
    }
    val pendingHandoverSummary = remember(
        uiState.scopedBooths,
        validTickets,
        uiState.scopedDraws,
        uiState.dailyDrawRegistry,
        uiState.finishedDrawRecords,
        uiState.scopedHandovers,
        actor.id,
        actor.role,
        uiState.activeTenantId,
        uiState.authoritativeTimeZoneId
    ) {
        SellerWinnersSearchEngine.evaluatePendingPrizesForHandover(
            booths = uiState.scopedBooths,
            tickets = validTickets,
            draws = uiState.scopedDraws,
            dailyRegistry = uiState.dailyDrawRegistry.filter { it.tenantId == uiState.activeTenantId },
            finishedRecords = uiState.finishedDrawRecords.filter { it.tenantId == uiState.activeTenantId },
            existingHandovers = uiState.scopedHandovers,
            actorRole = actor.roleEnum,
            actorUserId = actor.id,
            serverNowMillis = serverNowMillis,
            timeZone = activeTimeZone
        )
    }

    val pendingReclaimedReversalBadge = uiState.pendingExecReversalRequestsCount
    val activeReclaimedInCajaCount = remember(uiState.scopedReclaimedPendingPrizes) {
        uiState.scopedReclaimedPendingPrizes.count {
            it.statusEnum == ReclaimedPrizeCustodyStatus.HELD_BY_CAJA ||
                it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA ||
                it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_AUTHORIZED_BY_EXEC
        }
    }

    val pendingRotatorConfirmCount = remember(uiState.scopedRotatorCashCollections) {
        uiState.scopedRotatorCashCollections.count { it.isAwaitingAdminConfirm }
    }

    val pendingPrizeReturnNoticesCount = uiState.unacknowledgedAdminConfirmedPrizeReturnInvoices.size +
        uiState.pendingSellerPrizeReturnInvoices.size

    val cajaAdminOverviews: List<CajaAdminOverview> = remember(
        isAdmin,
        uiState.activeTenantId,
        uiState.users,
        uiState.booths,
        uiState.draws,
        uiState.tickets,
        uiState.dailyDrawRegistry,
        uiState.finishedDrawRecords,
        uiState.scopedCollectionInvoices,
        uiState.scopedCollectionInvoiceDiscounts,
        uiState.scopedAdminUtileriaExpenses,
        uiState.scopedReclaimedPendingPrizes,
        uiState.scopedRotatorCashCollections,
        uiState.winningNumberSales,
        uiState.scopedLoans,
        uiState.scopedHrLoanFundMovements,
        uiState.scopedPayrollReceipts,
        uiState.scopedCajaAdminInvoices,
        uiState.fraudAlerts,
        serverNowMillis / 60_000L,
        activeTimeZone.id
    ) {
        if (isAdmin) emptyList()
        else CajaAdminCollectionEngine.buildAllAdminOverviews(
            tenantId = uiState.activeTenantId,
            users = uiState.users,
            booths = uiState.booths,
            draws = uiState.draws,
            tickets = uiState.tickets,
            dailyRegistry = uiState.dailyDrawRegistry,
            persistedFinishedRecords = uiState.finishedDrawRecords,
            collectionInvoices = uiState.scopedCollectionInvoices,
            collectionDiscounts = uiState.scopedCollectionInvoiceDiscounts,
            adminUtileriaExpenses = uiState.scopedAdminUtileriaExpenses,
            reclaimedPendingPrizes = uiState.scopedReclaimedPendingPrizes,
            rotatorCashCollections = uiState.scopedRotatorCashCollections,
            winningNumberSales = uiState.winningNumberSales,
            loans = uiState.scopedLoans,
            loanFundMovements = uiState.scopedHrLoanFundMovements,
            payrollReceipts = uiState.scopedPayrollReceipts,
            cajaAdminInvoices = uiState.scopedCajaAdminInvoices,
            serverNowMillis = serverNowMillis,
            timeZone = activeTimeZone,
            fraudAlerts = uiState.fraudAlerts
        )
    }

    val cajaAdminBillingBadgeCount = remember(cajaAdminOverviews, uiState.pendingCajaConfirmAdminInvoices.size) {
        uiState.pendingCajaConfirmAdminInvoices.size +
            cajaAdminOverviews.count { it.hasBillablePendingCash && it.activeOpenCajaInvoice == null }
    }

    val activeDiscountsScreenOverview = remember(viewingAdminDiscountsAdminId, cajaAdminOverviews) {
        viewingAdminDiscountsAdminId?.let { targetId ->
            cajaAdminOverviews.firstOrNull { it.admin.id == targetId }
        }
    }
    if (!isAdmin && activeDiscountsScreenOverview != null) {
        CajaAdminOperationalDiscountsScreen(
            overview = activeDiscountsScreenOverview,
            serverNowMillis = serverNowMillis,
            timeZone = activeTimeZone,
            canEvaluateDiscounts = actor.roleEnum in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER),
            onEvaluateDiscount = { discountId, status, note ->
                viewModel.evaluateCollectionInvoiceDiscount(
                    discountId = discountId,
                    status = status,
                    note = note
                )
            },
            onDeleteDiscount = { discountId, reason, onDeleted ->
                viewModel.deleteCollectionInvoiceDiscountByCaja(
                    discountId = discountId,
                    reason = reason,
                    onDeleted = onDeleted
                )
            },
            onRestoreDeletedDiscount = { deletedRow ->
                viewModel.restoreDeletedDiscountToPendingReviewByCaja(
                    adminId = activeDiscountsScreenOverview.admin.id,
                    adminName = activeDiscountsScreenOverview.admin.fullName,
                    deletedRow = deletedRow
                )
            },
            onPrintDeletedReport = { report ->
                viewModel.printDeletedDiscountReport(
                    printContext = printContext,
                    report = report
                )
            },
            onPrintReport = { periodLabel, filteredRows ->
                viewModel.printCajaAdminOperationalDiscountsReport(
                    printContext = printContext,
                    adminName = activeDiscountsScreenOverview.admin.fullName,
                    periodLabel = periodLabel,
                    rows = filteredRows
                )
            },
            onBack = { viewingAdminDiscountsAdminId = null }
        )
    }

    val financeTabs = remember(
        isAdmin,
        canAccessRecaudaciones,
        canAssignRollsToAdmins,
        uiState.pendingAdminConfirmInvoices.size,
        uiState.pendingAdminDiscountReviewInvoices.size,
        uiState.pendingAdminDeliveryInvoices.size,
        exceededBoothCashAlerts.size,
        adminPendingCollectionDashboard?.boothsWithPendingCount,
        uiState.pendingGeneratedAdminInvoices.size,
        pendingRotatorConfirmCount,
        pendingRotatorsToCollectCount,
        pendingReclaimedReversalBadge,
        pendingPrizeReturnNoticesCount,
        activeReclaimedInCajaCount,
        uiState.scopedAdminPaperRollAssignments.size,
        uiState.scopedCollectionInvoiceDiscounts,
        uiState.scopedCollectionInvoices,
        uiState.users,
        cajaAdminBillingBadgeCount,
        uiState.pendingCajaInitialFundingInvoices.size
    ) {
        buildList {
            if (isAdmin) {
                val badgeTotal = uiState.pendingAdminConfirmInvoices.size +
                    uiState.pendingAdminDiscountReviewInvoices.size +
                    exceededBoothCashAlerts.size
                add(Triple(3, if (badgeTotal > 0) "Cobro Puestos ($badgeTotal)" else "Cobro Puestos", "finance_tab_booth_collection"))
                add(
                    Triple(
                        7,
                        if (pendingRotatorsToCollectCount > 0) "Cobro Rotador ($pendingRotatorsToCollectCount)" else "Cobro Rotador",
                        "finance_tab_rotator_collection"
                    )
                )
                val factGenPendBadge = uiState.pendingGeneratedAdminInvoices.size +
                    uiState.pendingAdminDiscountReviewInvoices.size +
                    uiState.pendingAdminConfirmInvoices.size +
                    pendingRotatorConfirmCount
                add(
                    Triple(
                        9,
                        if (factGenPendBadge > 0) "Facturas Generadas ($factGenPendBadge)" else "Facturas Generadas",
                        "finance_tab_fact_gen_pend"
                    )
                )
                val pendingBoothsCount = adminPendingCollectionDashboard?.boothsWithPendingCount ?: 0
                add(
                    Triple(
                        8,
                        if (pendingBoothsCount > 0) "Pendiente de cobro ($pendingBoothsCount)" else "Pendiente de cobro",
                        "finance_tab_pending_collections"
                    )
                )
                val delivBadge = uiState.pendingAdminDeliveryInvoices.size + pendingReclaimedReversalBadge + pendingPrizeReturnNoticesCount
                add(Triple(4, if (delivBadge > 0) "Recaudaciones ($delivBadge)" else "Recaudaciones", "finance_tab_recaudaciones"))
            } else {
                add(Triple(13, "Dashboard", "finance_tab_caja_dashboard"))
                add(
                    Triple(
                        11,
                        if (cajaAdminBillingBadgeCount > 0) "Cobro Admins ($cajaAdminBillingBadgeCount)" else "Cobro Admins",
                        "finance_tab_caja_admin_billing"
                    )
                )
                val initFundBadge = uiState.pendingCajaInitialFundingInvoices.size
                add(
                    Triple(
                        12,
                        if (initFundBadge > 0) "Caja Inicial ($initFundBadge)" else "Caja Inicial",
                        "finance_tab_caja_initial_funding"
                    )
                )
                if (canAccessRecaudaciones) {
                    add(
                        Triple(
                            7,
                            if (pendingRotatorsToCollectCount > 0) "Cobro Rotador ($pendingRotatorsToCollectCount)" else "Cobro Rotador",
                            "finance_tab_rotator_collection"
                        )
                    )
                    val delivBadge = uiState.pendingAdminDeliveryInvoices.size + pendingReclaimedReversalBadge + pendingPrizeReturnNoticesCount
                    add(Triple(4, if (delivBadge > 0) "Recaudaciones ($delivBadge)" else "Recaudaciones", "finance_tab_recaudaciones"))
                }
                val pendingFixedDiscountsCount = filterFixedPayCajaDiscounts(
                    discounts = uiState.scopedCollectionInvoiceDiscounts,
                    users = uiState.users,
                    collectionInvoices = uiState.scopedCollectionInvoices
                ).count { it.evaluationStatusEnum == InvoiceDiscountEvaluationStatus.PENDING_REVIEW }
                add(
                    Triple(
                        6,
                        if (pendingFixedDiscountsCount > 0) "Descuentos ($pendingFixedDiscountsCount)" else "Descuentos",
                        "finance_tab_invoice_discounts"
                    )
                )
                val cajaBadge = if (isExecutive) pendingReclaimedReversalBadge else activeReclaimedInCajaCount
                add(Triple(0, if (cajaBadge > 0) "Caja (C$) ($cajaBadge)" else "Caja (C$)", "finance_tab_vault"))
                val pendingHrLoanReqsCount = uiState.pendingCajaLoanFundRequests.size
                add(
                    Triple(
                        10,
                        if (pendingHrLoanReqsCount > 0) "Giros RRHH ($pendingHrLoanReqsCount)" else "Giros RRHH",
                        "finance_tab_hr_loan_transfers"
                    )
                )
                if (canAssignRollsToAdmins) {
                    val availableAdminRolls = uiState.scopedAdminPaperRollAssignments.sumOf { it.remainingRollsToDistribute }
                    add(
                        Triple(
                            5,
                            if (availableAdminRolls > 0) "Rollos Admins ($availableAdminRolls)" else "Rollos Admins",
                            "finance_tab_admin_paper_rolls"
                        )
                    )
                }
                add(Triple(1, "Gastos/Papel", "finance_tab_supplies"))
                if (isExecutive) {
                    add(Triple(2, "Admin %", "finance_tab_admin_pct"))
                }
            }
        }
    }

    val financeSubmenuItems = remember(financeTabs) {
        financeTabs.map { (tabId, label, tag) ->
            val tabIcon = when (tabId) {
                13 -> Icons.Default.Dashboard
                11 -> Icons.Default.RequestQuote
                12 -> Icons.Default.Payments
                3 -> Icons.Default.PointOfSale
                9 -> Icons.Default.ReceiptLong
                8 -> Icons.Default.HourglassTop
                7 -> Icons.Default.SwapHoriz
                4 -> Icons.Default.AccountBalance
                6 -> Icons.Default.Percent
                0 -> Icons.Default.AccountBalanceWallet
                10 -> Icons.Default.Savings
                5 -> Icons.Default.Inventory2
                1 -> Icons.Default.Receipt
                2 -> Icons.Default.Tune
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

    val contentBody: @Composable () -> Unit = {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        if ((isAdmin || isExecutive) && uiState.activeSellerNegativeCajaAlerts.isNotEmpty()) {
            item(key = "admin_seller_negative_caja_priority_solid_red") {
                val overviewsMap = remember(adminBoothOverviews) {
                    adminBoothOverviews.associateBy { it.booth.id }
                }
                val boothsMap = remember(uiState.booths) { uiState.booths.associateBy { it.id } }
                val usersMap = remember(uiState.users) { uiState.users.associateBy { it.id } }
                AdminSellerNegativeCajaPriorityPanel(
                    alerts = uiState.activeSellerNegativeCajaAlerts,
                    overviewsByBoothId = overviewsMap,
                    boothsById = boothsMap,
                    usersById = usersMap,
                    timeZone = activeTimeZone,
                    coveringInvoicesByAlertId = uiState.coveringPayoutInvoicesByNegativeAlertId,
                    canForceClose = isExecutive,
                    onCoverBoothInCobros = { boothId ->
                        selectedAdminBoothId = boothId
                        if (isAdmin) {
                            switchSubTab(3)
                        }
                    },
                    onResolveAlert = { alert -> viewModel.resolveFraudAlert(alert) }
                )
            }
        }

        if (isAdmin && uiState.pendingAdminDiscountReviewInvoices.isNotEmpty()) {
            item(key = "admin_pending_discount_review_alert_cross_tab") {
                AdminPendingDiscountReviewAlertBanner(
                    pendingDiscountInvoices = uiState.pendingAdminDiscountReviewInvoices,
                    onReviewDiscountInvoice = { reviewingDiscountInvoice = it },
                    onViewInvoiceReport = { reportDialogInvoice = it }
                )
            }
        }

        if (isAdmin && subTab != 3 && uiState.pendingAdminConfirmInvoices.isNotEmpty()) {
            item(key = "admin_pending_confirm_alert_cross_tab") {
                AdminPendingConfirmationAlertBanner(
                    pendingConfirmInvoices = uiState.pendingAdminConfirmInvoices,
                    onAcceptInvoicePayment = requestFactGenPendAcceptPayment,
                    onSelectBooth = { boothId ->
                        selectedAdminBoothId = boothId
                        switchSubTab(3)
                    },
                    onViewInvoiceReport = { reportDialogInvoice = it },
                    onNavigateToCobroTab = { switchSubTab(3) }
                )
            }
        }

        if (isAdmin && subTab != 3 && exceededBoothCashAlerts.isNotEmpty()) {
            item(key = "admin_cash_limit_alert_cross_tab") {
                AdminBoothCashLimitAlertPanel(
                    alerts = exceededBoothCashAlerts,
                    configuredLimit = adminBoothCashLimit,
                    onSelectAndCollectBooth = { ov ->
                        selectedAdminBoothId = ov.booth.id
                        switchSubTab(3)
                        if (ov.pendingDrawsCount > 0 && ov.activeOpenInvoice == null) {
                            generateDialogOverview = ov
                        }
                    }
                )
            }
        }

        if (isAdmin && uiState.scopedCajaAdminInvoices.any { it.isOpen }) {
            item(key = "admin_incoming_caja_invoices_in_recaudaciones") {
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

        if (subTab == 13 && !isAdmin) {
            val dashboardSnapshot = CajaDashboardEngine.buildSnapshot(
                uiState = uiState,
                period = cajaDashboardPeriod,
                serverNowMillis = serverNowMillis,
                timeZone = activeTimeZone
            )
            cajaDashboardItems(
                snapshot = dashboardSnapshot,
                selectedPeriod = cajaDashboardPeriod,
                serverNowMillis = serverNowMillis,
                timeZone = activeTimeZone,
                onSelectPeriod = { cajaDashboardPeriod = it },
                onNavigateToSubTab = { targetTab -> switchSubTab(targetTab) },
                onOpenRetainedPrizesDetail = { showCajaRetainedPrizesDialog = true },
                onPrintSummary = {
                    val lines = CajaDashboardEngine.buildPrintableReportLines(
                        snapshot = dashboardSnapshot,
                        actorName = actor.fullName,
                        serverNowMillis = serverNowMillis,
                        timeZone = activeTimeZone
                    )
                    viewModel.printGeneralReport(
                        printContext = printContext,
                        title = "DASHBOARD DE CAJA",
                        subtitle = "Corte ${cajaDashboardPeriod.reportTitle} • ${actor.fullName}",
                        lines = lines,
                        footer = "Resumen Financiero Oficial — Departamento de Caja"
                    )
                }
            )
        } else if (subTab == 11 && !isAdmin) {
            val openGeneratedCount = uiState.scopedCajaAdminInvoices.count { it.isOpen }
            item(key = "caja_admin_billing_inner_tab_bar_item") {
                CajaAdminBillingInnerTabBar(
                    selectedTab = cajaAdminBillingInnerTab,
                    generatedInvoicesCount = openGeneratedCount,
                    onSelectTab = { cajaAdminBillingInnerTab = it }
                )
            }
            if (cajaAdminBillingInnerTab == CajaAdminBillingInnerTab.FACTURAS) {
                val availableAdminsForFilter = cajaAdminOverviews.map { it.admin.id to it.admin.fullName }
                cajaAdminInvoicesMenuItems(
                    allInvoices = uiState.scopedCajaAdminInvoices,
                    availableAdmins = availableAdminsForFilter,
                    selectedDateFilter = cajaAdminInvoiceDateFilter,
                    selectedInterval = cajaAdminInvoiceInterval,
                    nowMillis = serverNowMillis,
                    selectedCategory = cajaAdminInvoiceCategory,
                    selectedAdminId = cajaAdminInvoicesSelectedAdminId,
                    timeZone = activeTimeZone,
                    onSelectDateFilter = { cajaAdminInvoiceDateFilter = it },
                    onSelectInterval = { cajaAdminInvoiceInterval = it },
                    onSelectCategory = { cajaAdminInvoiceCategory = it },
                    onSelectAdminId = { cajaAdminInvoicesSelectedAdminId = it },
                    onViewInvoiceDetail = { inv -> viewingCajaAdminInvoiceReport = inv },
                    onSendInvoiceToAdmin = { inv ->
                        viewModel.sendCajaAdminInvoiceToAdmin(inv.id)
                    },
                    onConfirmInvoiceInCaja = { inv -> confirmingCajaAdminInvoice = inv },
                    onDeleteInvoice = { inv -> deletingCajaAdminInvoice = inv }
                )
            } else {
                cajaAdminCollectionItems(
                    overviews = cajaAdminOverviews,
                    selectedAdminId = selectedCajaBillingAdminId,
                    onSelectAdmin = { selectedCajaBillingAdminId = it },
                    typeFilter = cajaBillingAdminTypeFilter,
                    onTypeFilterChange = { cajaBillingAdminTypeFilter = it },
                    searchQuery = cajaBillingAdminSearch,
                    onSearchQueryChange = { cajaBillingAdminSearch = it },
                    pendingCajaConfirmInvoices = uiState.pendingCajaConfirmAdminInvoices,
                    onOpenDiscountsScreen = { ov -> viewingAdminDiscountsAdminId = ov.admin.id },
                    onGenerateInvoice = { ov, incReclaimed, incLoan, sendNow, adj, notes ->
                        viewModel.generateCajaAdminInvoice(
                            overview = ov,
                            includeReclaimedPrizes = incReclaimed,
                            includeAdminLoan = incLoan,
                            sendImmediately = sendNow,
                            cajaAdjustment = adj,
                            cajaNotes = notes,
                            onCreated = {
                                cajaAdminInvoicesSelectedAdminId = "ALL"
                                cajaAdminInvoiceCategory = CajaAdminInvoiceCategory.GENERADAS
                                cajaAdminBillingInnerTab = CajaAdminBillingInnerTab.FACTURAS
                            }
                        )
                    },
                    onSendInvoiceToAdmin = { inv ->
                        viewModel.sendCajaAdminInvoiceToAdmin(inv.id)
                    },
                    onRequestConfirmInvoiceInCaja = { inv -> confirmingCajaAdminInvoice = inv },
                    onRequestDeleteInvoice = { inv -> deletingCajaAdminInvoice = inv },
                    onOpenInvoicesMenu = { adminFilterId ->
                        cajaAdminInvoicesSelectedAdminId = adminFilterId?.ifBlank { "ALL" } ?: "ALL"
                        cajaAdminInvoiceCategory = CajaAdminInvoiceCategory.GENERADAS
                        cajaAdminBillingInnerTab = CajaAdminBillingInnerTab.FACTURAS
                    },
                    timeZone = activeTimeZone
                )
            }
        } else if (subTab == 12 && !isAdmin) {
            cajaInitialFundingItems(
                allInvoices = uiState.scopedCajaInitialFundingInvoices,
                currentCajaBalance = uiState.systemPrefs.capitalBancaBalance,
                statusFilter = initialFundingStatusFilter,
                onStatusFilterChange = { initialFundingStatusFilter = it },
                dateRangePreset = initialFundingDatePreset,
                onDateRangePresetChange = { initialFundingDatePreset = it },
                selectedManagerId = initialFundingManagerFilter,
                onSelectedManagerIdChange = { initialFundingManagerFilter = it },
                searchQuery = initialFundingSearch,
                onSearchQueryChange = { initialFundingSearch = it },
                serverNowMillis = serverNowMillis,
                timeZone = activeTimeZone,
                onOpenCreateDialog = { showCreateInitialFundingDialog = true },
                onRequestValidateInvoice = { inv -> validatingInitialFundingInvoice = inv },
                onRequestCancelInvoice = { inv -> cancellingInitialFundingInvoice = inv },
                onViewInvoiceReport = { inv ->
                    viewingInitialFundingReport = inv to CajaInitialFundingReportMode.INVOICE
                },
                onViewReceiptReport = { inv ->
                    viewingInitialFundingReport = inv to CajaInitialFundingReportMode.RECEIPT
                },
                onPrintHistory = { periodLabel, filtered ->
                    viewModel.printCajaInitialFundingHistoryReport(
                        printContext = printContext,
                        periodLabel = periodLabel,
                        invoices = filtered
                    )
                }
            )
        } else if (subTab == 3 && isAdmin) {
            adminBoothCollectionItems(
                boothOverviews = adminBoothOverviews,
                selectedBoothId = selectedAdminBoothId,
                onSelectBooth = { selectedAdminBoothId = it },
                onOpenGenerateInvoice = { generateDialogOverview = it },
                onAcceptInvoicePayment = requestFactGenPendAcceptPayment,
                onDeletePendingInvoice = { inv -> deletingPendingInvoice = inv },
                onViewInvoiceReport = { reportDialogInvoice = it },
                pendingConfirmInvoices = uiState.pendingAdminConfirmInvoices,
                pendingGeneratedInvoices = uiState.pendingGeneratedAdminInvoices,
                maxBoothUncollectedCashLimit = adminBoothCashLimit,
                boothSpecificCashLimits = boothSpecificCashLimits,
                customBoothLimitsCount = customBoothLimitsCount,
                exceededCashLimitAlerts = exceededBoothCashAlerts,
                onOpenConfigureCashLimit = { showBoothCashLimitDialog = true },
                onGoCollectExceededBooth = { ov ->
                    selectedAdminBoothId = ov.booth.id
                    if (ov.pendingDrawsCount > 0 && ov.activeOpenInvoice == null) {
                        generateDialogOverview = ov
                    }
                },
                viewerRole = actor.roleEnum,
                timeZone = activeTimeZone
            )
        } else if (subTab == 9 && isAdmin && factGenPendResult != null) {
            adminFactGenPendItems(
                result = factGenPendResult,
                boothOptions = factGenPendBoothOptions,
                selectedCategory = factGenPendCategory,
                onSelectCategory = { factGenPendCategory = it },
                selectedBoothId = factGenPendBoothId,
                onSelectBoothId = { factGenPendBoothId = it },
                selectedDatePreset = factGenPendDatePreset,
                onSelectDatePreset = { factGenPendDatePreset = it },
                customStartDayKey = factGenPendCustomStartDay,
                customEndDayKey = factGenPendCustomEndDay,
                onOpenPickStartDate = { showFactGenPendStartPicker = true },
                onOpenPickEndDate = { showFactGenPendEndPicker = true },
                searchQuery = factGenPendSearchQuery,
                onSearchQueryChange = { factGenPendSearchQuery = it },
                onClearFilters = {
                    factGenPendCategory = FactGenPendCategory.PENDING_PAYMENT
                    factGenPendBoothId = null
                    factGenPendDatePreset = FactGenPendDateRangePreset.LAST_30_DAYS
                    factGenPendCustomStartDay = todayDayKey
                    factGenPendCustomEndDay = todayDayKey
                    factGenPendSearchQuery = ""
                },
                viewerRole = actor.roleEnum,
                timeZone = activeTimeZone,
                onAcceptInvoicePayment = requestFactGenPendAcceptPayment,
                onDeletePendingInvoice = { inv -> deletingPendingInvoice = inv },
                onViewInvoiceReport = { reportDialogInvoice = it },
                onViewDeletedReport = { deletedInvoiceReport = it },
                onConfirmRotatorPayment = requestConfirmRotatorPayment,
                onRevokeRotatorPayment = { inv -> revokingRotatorInvoice = inv },
                onViewRotatorReceipt = { inv -> viewingRotatorReceipt = inv }
            )
        } else if (subTab == 8 && isAdmin && adminPendingCollectionDashboard != null) {
            adminPendingCollectionItems(
                dashboard = adminPendingCollectionDashboard,
                sortByHighestAmount = pendingCollectionSortByAmount,
                onToggleSortMode = { pendingCollectionSortByAmount = it },
                onSelectBoothToCollect = { row ->
                    selectedAdminBoothId = row.boothId
                    switchSubTab(3)
                }
            )
        } else if (subTab == 7 && canAccessRecaudaciones) {
            adminRotatorCollectionItems(
                candidates = rotatorCollectionCandidates,
                selectedRotatorId = selectedRotatorId,
                selectedWorkspace = selectedRotatorWorkspace,
                searchQuery = rotatorSearchQuery,
                onSearchQueryChange = { rotatorSearchQuery = it },
                onSelectRotator = { selectedRotatorId = it },
                canCollectCash = isAdmin || isExecutive,
                onRequestCollectCash = { ws -> confirmCollectRotatorWorkspace = ws },
                onSendRotatorInvoice = { ws ->
                    viewModel.requestRotatorCashInvoice(
                        workspace = ws,
                        onCreated = { created -> viewingRotatorReceipt = created }
                    )
                },
                onConfirmRotatorPayment = requestConfirmRotatorPayment,
                onRevokeRotatorPayment = { inv -> revokingRotatorInvoice = inv },
                onPrintLivePendingReport = { ctx, ws -> viewModel.printLiveRotatorPendingReport(ctx, ws) },
                onViewAuditReceipt = { rec -> viewingRotatorReceipt = rec },
                onPrintAuditReceipt = { ctx, rec -> viewModel.printRotatorCollectionReport(ctx, rec) },
                onDeleteRotatorInvoice = { inv -> deletingRotatorInvoice = inv },
                onPrintDeletedRotatorAudit = { ctx, del -> viewModel.printDeletedRotatorCollectionReport(ctx, del) },
                timeZone = activeTimeZone
            )
        } else if (subTab == 4 && canAccessRecaudaciones) {
            item(key = "recaudaciones_date_filter_panel") {
                val daysCount = AdminProjectionsEngine.daysBetweenInclusive(
                    recaudacionesStartKey,
                    recaudacionesEndKey,
                    activeTimeZone
                )
                SystemTitledPanel(
                    title = "Filtro de Búsqueda por Fecha",
                    subtitle = "${AdminFactGenPendEngine.formatDisplayDate(recaudacionesStartKey)} – ${AdminFactGenPendEngine.formatDisplayDate(recaudacionesEndKey)} ($daysCount día(s)) • ${recaudacionesFilteredInvoices.size} factura(s)",
                    icon = Icons.Default.DateRange,
                    headerColor = MaterialTheme.colorScheme.primary
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recaudaciones_date_presets_row")
                    ) {
                        items(RecaudacionesDatePreset.entries, key = { it.name }) { preset ->
                            val presetIcon = when (preset) {
                                RecaudacionesDatePreset.TODAY -> Icons.Default.Today
                                RecaudacionesDatePreset.WEEK -> Icons.Default.DateRange
                                RecaudacionesDatePreset.DAYS_15 -> Icons.Default.CalendarViewWeek
                                RecaudacionesDatePreset.DAYS_30 -> Icons.Default.CalendarMonth
                                RecaudacionesDatePreset.CUSTOM -> Icons.Default.EditCalendar
                            }
                            ColoredSubmenuChip(
                                selected = recaudacionesDatePreset == preset,
                                onClick = { recaudacionesDatePreset = preset },
                                label = preset.labelEs,
                                icon = presetIcon,
                                modifier = Modifier.testTag("recaudaciones_date_preset_${preset.name.lowercase(Locale.ROOT)}")
                            )
                        }
                    }

                    if (recaudacionesDatePreset == RecaudacionesDatePreset.CUSTOM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showRecaudacionesStartPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("recaudaciones_pick_start_btn")
                            ) {
                                Icon(Icons.Default.CalendarToday, contentDescription = "Fecha desde", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Desde: ${AdminFactGenPendEngine.formatDisplayDate(recaudacionesCustomStartDay)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1
                                )
                            }
                            OutlinedButton(
                                onClick = { showRecaudacionesEndPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("recaudaciones_pick_end_btn")
                            ) {
                                Icon(Icons.Default.Event, contentDescription = "Fecha hasta", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Hasta: ${AdminFactGenPendEngine.formatDisplayDate(recaudacionesCustomEndDay)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            item(key = "recaudaciones_internal_submenu_bar") {
                val returnableInAdminCount = recaudacionesFilteredReclaimedPrizes.count {
                    it.statusEnum.canAdminIssueReturnInvoice
                }
                val premiosBadge = returnableInAdminCount +
                    uiState.pendingSellerPrizeReturnInvoices.size +
                    uiState.unacknowledgedAdminConfirmedPrizeReturnInvoices.size +
                    pendingReclaimedReversalBadge
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("recaudaciones_internal_submenu_row")
                ) {
                    items(RecaudacionesInternalSubmenu.entries, key = { it.name }) { sub ->
                        val label = when (sub) {
                            RecaudacionesInternalSubmenu.RECAUDACIONES -> sub.labelEs
                            RecaudacionesInternalSubmenu.PREMIOS_REQUERIDOS ->
                                if (premiosBadge > 0) "${sub.labelEs} ($premiosBadge)" else sub.labelEs
                        }
                        val icon = when (sub) {
                            RecaudacionesInternalSubmenu.RECAUDACIONES -> Icons.Default.AccountBalance
                            RecaudacionesInternalSubmenu.PREMIOS_REQUERIDOS -> Icons.Default.EmojiEvents
                        }
                        ColoredSubmenuChip(
                            selected = recaudacionesSubmenu == sub,
                            onClick = { recaudacionesSubmenu = sub },
                            label = label,
                            icon = icon,
                            modifier = Modifier.testTag("recaudaciones_submenu_${sub.name.lowercase()}")
                        )
                    }
                }
            }

            if (uiState.unacknowledgedAdminConfirmedPrizeReturnInvoices.isNotEmpty() ||
                uiState.pendingSellerPrizeReturnInvoices.isNotEmpty()
            ) {
                item(key = "recaudaciones_prize_return_notifications") {
                    AdminReclaimedPrizeReturnNotificationBanner(
                        unacknowledgedConfirmed = uiState.unacknowledgedAdminConfirmedPrizeReturnInvoices,
                        pendingSellerConfirm = uiState.pendingSellerPrizeReturnInvoices,
                        onViewInvoice = { viewingReturnInvoice = it },
                        onAcknowledgeConfirmed = { inv ->
                            viewModel.acknowledgeAdminPrizeReturnConfirmation(inv.id)
                        },
                        onOpenReturnInvoicesSubtab = {
                            recaudacionesSubmenu = RecaudacionesInternalSubmenu.PREMIOS_REQUERIDOS
                            reclaimedInnerView = ReclaimedPrizesInnerView.FACTURAS_DEVOLUCION
                        }
                    )
                }
            }

            if (recaudacionesSubmenu == RecaudacionesInternalSubmenu.RECAUDACIONES) {
                adminRecaudacionesAndAccountingItems(
                    allScopedInvoices = recaudacionesFilteredInvoices,
                    accounting = adminCajaAccounting,
                    actor = actor,
                    adminsInScope = uiState.users.filter { it.tenantId == uiState.activeTenantId && it.roleEnum == UserRole.ADMINISTRATOR },
                    selectedStatusFilter = invoiceStatusFilter,
                    onSelectStatusFilter = { invoiceStatusFilter = it },
                    onAcceptPayment = requestFactGenPendAcceptPayment,
                    onDeletePendingInvoice = if (isAdmin || isExecutive) {
                        { inv -> deletingPendingInvoice = inv }
                    } else null,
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
            } else {
                // Dedicated Submenu: Premios Requeridos (Custodia & Devolución + Facturas Devolución + Reporte Movimientos)
                item(key = "reclaimed_prizes_inner_views_row") {
                    val pendingRetCount = recaudacionesFilteredReturnInvoices.count { it.isPendingSellerConfirm }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reclaimed_prizes_inner_views_row")
                    ) {
                        items(ReclaimedPrizesInnerView.entries, key = { it.name }) { viewOpt ->
                            val lbl = when (viewOpt) {
                                ReclaimedPrizesInnerView.CUSTODIA ->
                                    "${viewOpt.labelEs} (${recaudacionesFilteredReclaimedPrizes.size})"
                                ReclaimedPrizesInnerView.FACTURAS_DEVOLUCION ->
                                    if (pendingRetCount > 0) "${viewOpt.labelEs} ($pendingRetCount)"
                                    else "${viewOpt.labelEs} (${recaudacionesFilteredReturnInvoices.size})"
                                ReclaimedPrizesInnerView.REPORTE_MOVIMIENTOS ->
                                    "${viewOpt.labelEs} (${reclaimedMovementReportSnapshot.allRows.size})"
                            }
                            val ic = when (viewOpt) {
                                ReclaimedPrizesInnerView.CUSTODIA -> Icons.Default.EmojiEvents
                                ReclaimedPrizesInnerView.FACTURAS_DEVOLUCION -> Icons.Default.ReceiptLong
                                ReclaimedPrizesInnerView.REPORTE_MOVIMIENTOS -> Icons.Default.Assessment
                            }
                            FilterChip(
                                selected = reclaimedInnerView == viewOpt,
                                onClick = { reclaimedInnerView = viewOpt },
                                leadingIcon = {
                                    Icon(ic, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("reclaimed_inner_view_${viewOpt.name.lowercase()}")
                            )
                        }
                    }
                }

                when (reclaimedInnerView) {
                    ReclaimedPrizesInnerView.CUSTODIA -> {
                        item(key = "recaudaciones_reclaimed_prizes_independent_summary") {
                            val periodDisplay = "${AdminFactGenPendEngine.formatDisplayDate(recaudacionesStartKey)} – ${AdminFactGenPendEngine.formatDisplayDate(recaudacionesEndKey)}"
                            RecaudacionesReclaimedPrizesIndependentPanel(
                                filteredPrizes = recaudacionesFilteredReclaimedPrizes,
                                allScopedPrizesCount = uiState.scopedReclaimedPendingPrizes.size,
                                periodDisplayLabel = periodDisplay,
                                onOpenHistory = { showReclaimedPrizesHistoryDialog = true }
                            )
                        }
                        reclaimedPendingPrizesManagementItems(
                            reclaimedPrizes = recaudacionesFilteredReclaimedPrizes,
                            actor = actor,
                            selectedFilter = reclaimedPrizesFilter,
                            onSelectFilter = { reclaimedPrizesFilter = it },
                            onRequestReversalClick = { item -> cajaReversalDialogItem = item },
                            onExecDecideReversalClick = { item, approve -> execReversalDecisionDialog = item to approve },
                            onAdminReturnToSellerClick = { item -> creatingReturnInvoiceForPrize = item },
                            timeZone = activeTimeZone,
                            keyPrefix = "rec_tab_reclaimed",
                            onInspectTicketClick = { item -> inspectingReclaimedPrizeTicket = item }
                        )
                    }
                    ReclaimedPrizesInnerView.FACTURAS_DEVOLUCION -> {
                        reclaimedPrizeReturnInvoicesListItems(
                            returnInvoices = recaudacionesFilteredReturnInvoices,
                            canAdminCancel = isAdmin || isExecutive,
                            timeZone = activeTimeZone,
                            onViewInvoice = { viewingReturnInvoice = it },
                            onRequestCancelInvoice = { cancellingReturnInvoice = it }
                        )
                    }
                    ReclaimedPrizesInnerView.REPORTE_MOVIMIENTOS -> {
                        val periodDisplay = "${AdminFactGenPendEngine.formatDisplayDate(recaudacionesStartKey)} – ${AdminFactGenPendEngine.formatDisplayDate(recaudacionesEndKey)}"
                        reclaimedPrizeMovementReportItems(
                            snapshot = reclaimedMovementReportSnapshot,
                            periodLabel = periodDisplay,
                            selectedFilter = movementReportFilter,
                            onSelectFilter = { movementReportFilter = it },
                            searchQuery = movementReportSearch,
                            onSearchQueryChange = { movementReportSearch = it },
                            canAdminCancel = isAdmin || isExecutive,
                            timeZone = activeTimeZone,
                            onPrintReport = { ctx ->
                                viewModel.printReclaimedPrizeMovementReport(
                                    printContext = ctx,
                                    snapshot = reclaimedMovementReportSnapshot,
                                    periodLabel = periodDisplay
                                )
                            },
                            onViewReturnInvoice = { viewingReturnInvoice = it },
                            onCancelReturnInvoice = { cancellingReturnInvoice = it }
                        )
                    }
                }
            }
        } else if (subTab == 6 && !isAdmin) {
            val fixedBoothIds = uiState.booths.filter { b ->
                val adm = uiState.users.firstOrNull { it.id == b.adminId }
                adm?.roleEnum == UserRole.ADMINISTRATOR && adm.compEnum == CompensationType.FIXED
            }.map { it.id }.toSet()
            val fixedDiscountsCount = uiState.scopedCollectionInvoiceDiscounts
                .filter {
                    it.invoiceId == CajaAdminCollectionEngine.CAJA_FIXED_DISCOUNT_INVOICE_ID &&
                        it.boothId in fixedBoothIds
                }
                .distinctBy { "${it.boothId}|${it.discountType}" }
                .size
            item(key = "caja_descuentos_inner_tab_bar_item") {
                CajaDescuentosInnerTabBar(
                    selectedTab = cajaDescuentosInnerTab,
                    fixedDiscountsCount = fixedDiscountsCount,
                    onSelectTab = { cajaDescuentosInnerTab = it }
                )
            }
            if (cajaDescuentosInnerTab == CajaDescuentosInnerTab.DESCUENTOS) {
                cajaDescuentosMenuItems(
                    discounts = uiState.scopedCollectionInvoiceDiscounts,
                    users = uiState.users,
                    collectionInvoices = uiState.scopedCollectionInvoices,
                    selectedRange = cajaDescuentosDateRange,
                    onSelectRange = { cajaDescuentosDateRange = it },
                    canEvaluateCaja = actor.roleEnum == UserRole.CASHIER || actor.roleEnum.isExecutive,
                    onEvaluateDiscount = { discountId, status, note ->
                        viewModel.evaluateCollectionInvoiceDiscount(
                            discountId = discountId,
                            status = status,
                            note = note
                        )
                    },
                    timeZone = activeTimeZone,
                    nowMillis = serverNowMillis
                )
            } else {
                cajaDescuentosFijosMenuItems(
                    allDiscounts = uiState.scopedCollectionInvoiceDiscounts,
                    booths = uiState.booths,
                    users = uiState.users,
                    auditLogs = uiState.auditLogs,
                    canManageFixedDiscounts = actor.roleEnum == UserRole.CASHIER || actor.roleEnum.isExecutive,
                    timeZone = activeTimeZone,
                    nowMillis = serverNowMillis,
                    decryptAuditDetails = { enc -> viewModel.decryptField(enc) },
                    onCreateFixedDiscount = { booth, admin, type, amount, detail ->
                        viewModel.createCajaFixedBoothDiscount(
                            booth = booth,
                            admin = admin,
                            type = type,
                            amount = amount,
                            detail = detail
                        )
                    },
                    onModifyFixedDiscountAmount = { discountId, newAmount, reason, onModified ->
                        viewModel.modifyCajaFixedBoothDiscountAmount(
                            discountId = discountId,
                            newAmount = newAmount,
                            reason = reason,
                            onModified = onModified
                        )
                    },
                    onPayFixedDiscountMonthly = { fixedDiscountId, yearMonthKey, paymentDateMillis, note ->
                        viewModel.payCajaFixedBoothDiscountMonthly(
                            fixedDiscountId = fixedDiscountId,
                            yearMonthKey = yearMonthKey,
                            paymentDateMillis = paymentDateMillis,
                            note = note
                        )
                    },
                    onPrintModificationReport = { report ->
                        viewModel.printFixedDiscountModificationReport(
                            printContext = printContext,
                            report = report
                        )
                    },
                    onPrintAuditLog = { log, decryptedDetails ->
                        viewModel.printGeneralReport(
                            printContext = printContext,
                            title = "AUDITORÍA DESCUENTO FIJO",
                            subtitle = log.action,
                            lines = listOf(
                                "Acción: ${log.action}",
                                "Por: ${log.actorName} (${log.actorRole})",
                                "--------------------------------",
                                decryptedDetails
                            ),
                            footer = "Registro permanente de auditoría — Depto. de Caja"
                        )
                    }
                )
            }
        } else if (subTab == 10 && !isAdmin) {
            cajaLoanTransfersAuditItems(
                uiState = uiState,
                viewModel = viewModel,
                timeZone = activeTimeZone,
                startDateKey = cajaLoanAuditStartDateKey,
                endDateKey = cajaLoanAuditEndDateKey,
                onStartDateChange = { cajaLoanAuditStartDateKey = it },
                onEndDateChange = { cajaLoanAuditEndDateKey = it },
                canApproveInCaja = actor.roleEnum in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER, UserRole.HR),
                keyPrefix = "caja_dept_hr_loan_audit",
                onOpenDirectTransferDialog = { showCajaDirectTransferToLoansDialog = true },
                onTransferApprovedReport = { report -> viewingCajaLoanDebitReport = report }
            )
        } else if (subTab == 0 && !isAdmin) {
            // Pending RRHH Préstamos Debit Requests & Quick Audit Link inside Caja (C$)
            item(key = "caja_hr_loan_transfers_banner") {
                val totalTransferredToLoans = remember(uiState.scopedHrLoanFundMovements) {
                    com.example.data.repository.HrManagementEngine.roundMoney(
                        uiState.scopedHrLoanFundMovements
                            .filter { it.movementTypeEnum == HrLoanFundMovementType.FUND_DEPOSIT_CAJA }
                            .sumOf { it.amount }
                    )
                }
                CajaPendingHrLoanRequestsBanner(
                    pendingRequests = uiState.pendingCajaLoanFundRequests,
                    totalTransferredToLoans = totalTransferredToLoans,
                    onOpenGirosAuditTab = { switchSubTab(10) }
                )
            }

            // Cash Holding Threshold Alerts for Supervising Admins
            cashThresholdAlertsItems(uiState = uiState)

            // Córdobas (C$) Official Cash Reconciliation Card
            cordobasCashReconciliationItem(uiState = uiState)

            // Pending Unpaid Prizes Requirement for Admin → Caja Handover
            pendingPrizesHandoverCardItem(
                summary = pendingHandoverSummary,
                actorRole = actor.roleEnum,
                onDeliverToCajaClick = { showHandoverDialog = true }
            )

            // Dedicated Caja Department Section: Reclaimed Pending Prizes Custody & Reversal Authorizations
            reclaimedPendingPrizesManagementItems(
                reclaimedPrizes = uiState.scopedReclaimedPendingPrizes,
                actor = actor,
                selectedFilter = reclaimedPrizesFilter,
                onSelectFilter = { reclaimedPrizesFilter = it },
                onRequestReversalClick = { item -> cajaReversalDialogItem = item },
                onExecDecideReversalClick = { item, approve -> execReversalDecisionDialog = item to approve },
                onAdminReturnToSellerClick = { item -> creatingReturnInvoiceForPrize = item },
                timeZone = activeTimeZone,
                keyPrefix = "caja_tab_reclaimed",
                onInspectTicketClick = { item -> inspectingReclaimedPrizeTicket = item }
            )

            // Corporate Internal Draws — "Estado Caja Corporativa" Control Panel
            if (uiState.activeTenantId == SecurityConstants.TENANT_INTERNAL) {
                internalDrawsCajaPaymentStatusItems(
                    internalFinishedRecords = uiState.scopedFinishedDrawRecords,
                    timeZone = activeTimeZone,
                    keyPrefix = "caja_dept_draws"
                )
            }

            // Segregated Accounting Overview
            item {
                SectionHeader(
                    title = "Segregación Contable de Sorteos",
                    subtitle = "Separación automática: Tránsito (abiertos) vs. Cuentas por Cobrar (cerrados)"
                )
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatMetricCard(
                        title = "En Tránsito",
                        value = formatMoney(activeTransitTotal),
                        subtitle = "Sorteos abiertos",
                        icon = Icons.Default.SyncAlt,
                        accentColor = InfoBlue,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Por Cobrar",
                        value = formatMoney(closedReceivableTotal),
                        subtitle = "Cerrados sin recaudar",
                        icon = Icons.Default.PendingActions,
                        accentColor = RiskAmber,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatMetricCard(
                        title = "Recaudado",
                        value = formatMoney(settledCashTotal),
                        subtitle = "Cierre liquidado",
                        icon = Icons.Default.Verified,
                        accentColor = RiskGreen,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Capital Banca",
                        value = formatMoney(uiState.systemPrefs.capitalBancaBalance),
                        subtitle = "Caja chica operativa",
                        icon = Icons.Default.AccountBalance,
                        accentColor = BurnishedGold,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (unclaimedSubExpenses > 0.0 || undeductedCashierExpenses > 0.0) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = RiskAmberContainer,
                        border = BorderStroke(1.dp, RiskAmber),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (unclaimedSubExpenses > 0.0) {
                                Text(
                                    "• Viáticos/Comida/Transporte Suplentes (deducibles en Caja, no salario): ${formatMoney(unclaimedSubExpenses)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText
                                )
                            }
                            if (undeductedCashierExpenses > 0.0) {
                                Text(
                                    "• Suministros y Servicios Caja pendientes de deducción en entrega a Gerencia/Dueño: ${formatMoney(undeductedCashierExpenses)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DeepInkText
                                )
                            }
                        }
                    }
                }
            }

            item {
                SectionHeader(
                    title = "Actas y Recibos Inalterables de Entrega",
                    subtitle = "Firma digital criptográfica + gesto Swipe para liberar fondos",
                    action = {
                        Button(
                            onClick = { showHandoverDialog = true },
                            modifier = Modifier.testTag("open_handover_dialog_btn")
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Registrar")
                        }
                    }
                )
            }

            if (uiState.scopedHandovers.isEmpty()) {
                item {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "No hay entregas ni cierres de caja registrados aún.",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            items(uiState.scopedHandovers, key = { it.id }) { h ->
                val notesPlain = remember(h.notesEnc) { viewModel.decryptField(h.notesEnc) }
                val ts = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(h.createdAt))
                val canApprove = h.statusEnum == ApprovalStatus.LOCKED_PENDING && (
                    isExecutive || (h.typeEnum == HandoverType.ADMIN_TO_CASHIER && actor.roleEnum == UserRole.CASHIER)
                )

                val badgeColor = when (h.statusEnum) {
                    ApprovalStatus.APPROVED -> RiskGreen
                    ApprovalStatus.REJECTED -> RiskRed
                    ApprovalStatus.LOCKED_PENDING -> RiskAmber
                }
                SystemTitledPanel(
                    title = h.typeEnum.labelEs,
                    subtitle = "Por ${h.fromUserName} • $ts • Moneda Oficial: C$",
                    icon = Icons.Default.SwapHoriz,
                    headerColor = badgeColor,
                    bodyPadding = PaddingValues(14.dp),
                    bodySpacing = 8.dp,
                    headerTrailing = { onHdr ->
                        Surface(
                            color = onHdr.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(1.dp, onHdr.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = h.statusEnum.labelEs,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = onHdr,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = if (h.typeEnum == HandoverType.ADMIN_TO_CASHIER) {
                                "Recaud.: ${com.example.data.repository.formatNetCurrency(h.currencyEnum.symbol, h.grossAmount)}"
                            } else {
                                "Bruto: ${com.example.data.repository.formatNetCurrency(h.currencyEnum.symbol, h.grossAmount)}"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text("Puesto: -${com.example.data.repository.formatNetMoneyNumber(h.boothDeductions)}", style = MaterialTheme.typography.bodySmall)
                        Text("Supl/Serv: -${com.example.data.repository.formatNetMoneyNumber(h.substituteExpenses + h.supplyUtilityDeductions)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (h.pendingPrizesAmount > 0.0) {
                        Surface(
                            color = BurnishedGoldContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, BurnishedGold),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("handover_pending_prizes_badge_${h.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Premios Pend. de Pago incluidos (${h.pendingPrizesTicketCount} bol.):",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepInkText
                                )
                                Text(
                                    text = "+${com.example.data.repository.formatNetCurrency(h.currencyEnum.symbol, h.pendingPrizesAmount)}",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = MidnightNavy
                                )
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Total Neto: ${com.example.data.repository.formatNetCurrency(h.currencyEnum.symbol, h.netAmount)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = ImperialTeal
                        )
                        if (h.digitalSignatureHash.isNotBlank()) {
                            Text("Firma: ${h.digitalSignatureHash}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (notesPlain.isNotBlank()) {
                        Text("Notas (E2EE): $notesPlain", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    if (canApprove) {
                        SwipeToConfirmBar(
                            label = "Deslizar para Aprobar y Firmar",
                            confirmColor = RiskGreen,
                            onConfirmed = { viewModel.approveOrRejectHandover(h, approve = true) },
                            onRejected = { viewModel.approveOrRejectHandover(h, approve = false) },
                            testTagPrefix = "approve_handover_${h.id}"
                        )
                    }
                }
            }
        } else if (subTab == 5 && canAssignRollsToAdmins) {
            cajaAdminPaperRollsSectionItems(
                uiState = uiState,
                canAssign = canAssignRollsToAdmins,
                onOpenAssignDialog = { preselected ->
                    preselectedAdminForRolls = preselected
                    showAssignAdminRollsDialog = true
                }
            )
        } else if (subTab == 1 && !isAdmin) {
            if (canAssignRollsToAdmins) {
                item(key = "gastos_papel_assign_admin_rolls_shortcut") {
                    SystemTitledPanel(
                        title = "Asignación de Rollos a Administradores (Costo Operativo)",
                        subtitle = "Registre cantidad, detalles y costo/rollo para evaluar su consumo en gastos operativos internos",
                        icon = Icons.Default.ReceiptLong,
                        headerColor = ImperialTeal
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    preselectedAdminForRolls = null
                                    showAssignAdminRollsDialog = true
                                },
                                colors = createActionButtonColors(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("gastos_papel_assign_rolls_shortcut_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Asignar Rollos")
                            }
                            OutlinedButton(
                                onClick = { switchSubTab(5) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("gastos_papel_open_admin_rolls_tab_btn")
                            ) {
                                Text("Ver Evaluación")
                            }
                        }
                    }
                }
            }
            cashierExpensesAndSuppliesItems(
                uiState = uiState,
                onOpenExpenseDialog = { showExpenseDialog = true },
                onOpenSupplyDialog = { showSupplyDialog = true }
            )
        } else if (subTab == 2 && isExecutive) {
            // Percentage-Based Administrator Monitoring Dashboard (Exclusively for Management & Owner)
            item {
                SectionHeader(
                    title = "Monitoreo de Administradores por Porcentaje",
                    subtitle = "Volumen por puesto, comisiones calculadas y % deducible de gastos operativos"
                )
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf(1 to "Hoy", 7 to "7 Días", 30 to "30 Días", 365 to "Historial Completo")) { (days, label) ->
                        FilterChip(
                            selected = dateIntervalDays == days,
                            onClick = { dateIntervalDays = days },
                            label = { Text(label) }
                        )
                    }
                }
            }

            val cutoffMs = System.currentTimeMillis() - dateIntervalDays * 86_400_000L
            val intervalTickets = validTickets.filter { it.createdAt >= cutoffMs }
            val admins = if (actor.roleEnum == UserRole.ADMINISTRATOR) {
                listOf(actor)
            } else {
                uiState.scopedUsers.filter { it.roleEnum == UserRole.ADMINISTRATOR || it.roleEnum == UserRole.OWNER }
            }

            items(admins, key = { it.id }) { admin ->
                val adminBooths = uiState.scopedBooths.filter { it.adminId == admin.id }
                val boothIds = adminBooths.map { it.id }.toSet()
                val adminTickets = intervalTickets.filter { it.boothId in boothIds }
                val grossVolume = adminTickets.sumOf { it.amount }
                val commissionEarned = grossVolume * (admin.commissionPct / 100.0)
                val deductibleAllowance = grossVolume * (admin.operationalExpensePct / 100.0)
                val adminDeclaredDiscounts = uiState.scopedCollectionInvoiceDiscounts
                    .filter {
                        it.adminId == admin.id &&
                            it.detailedByRole == UserRole.ADMINISTRATOR.name &&
                            it.createdAt >= cutoffMs
                    }
                    .sumOf { it.amount }
                val netDeductibleAllowance = deductibleAllowance - adminDeclaredDiscounts

                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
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
                                Text(admin.fullName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${adminBooths.size} puestos • Com. ${admin.commissionPct}% • Gastos Op ${admin.operationalExpensePct}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            RoleChip(role = admin.roleEnum, isExternal = admin.isExternalRental)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Volumen: ${formatMoney(grossVolume)}", style = MaterialTheme.typography.labelLarge)
                            Text("Comisión: ${formatMoney(commissionEarned)}", style = MaterialTheme.typography.labelLarge, color = RiskGreen)
                        }
                        Text(
                            text = "Fondo Deducible Operativo (${admin.operationalExpensePct}%): ${formatMoney(deductibleAllowance)} • Límite Retención Efectivo: ${formatMoney(admin.cashHoldingLimit)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = BurnishedGold
                        )
                        if (admin.compEnum == CompensationType.PERCENTAGE) {
                            Text(
                                text = "Desc. Declarados Admin: -${formatMoney(adminDeclaredDiscounts)} • Saldo Neto Gastos Op.: ${formatMoney(netDeductibleAllowance)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (netDeductibleAllowance >= 0.0) ImperialTeal else RiskRed
                            )
                        }
                        if (adminBooths.isNotEmpty()) {
                            HorizontalDivider()
                            adminBooths.forEach { b ->
                                val bVol = adminTickets.filter { it.boothId == b.id }.sumOf { it.amount }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("• ${b.name}", style = MaterialTheme.typography.bodySmall)
                                    Text(formatMoney(bVol), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    if (forcedSubTab != null) {
        contentBody()
    } else {
        DockableSubmenuLayout(
            screenKey = if (isAdmin) "admin_recaudaciones" else "finance",
            screenTitle = if (isAdmin) "Recaudaciones" else "Caja y Finanzas",
            items = financeSubmenuItems,
            selectedKey = subTab.toString(),
            onSelect = { key -> switchSubTab(key.toIntOrNull() ?: if (isAdmin) 3 else 0) }
        ) {
            contentBody()
        }
    }

    if (showCajaDirectTransferToLoansDialog) {
        HrTransferCajaToLoanFundDialog(
            cajaBalance = uiState.systemPrefs.capitalBancaBalance,
            loanFundBalance = uiState.systemPrefs.loanFundBalance,
            onDismiss = { showCajaDirectTransferToLoansDialog = false },
            onConfirm = { amount, reason ->
                viewModel.transferCajaToLoanFund(amount = amount, reason = reason) { report ->
                    showCajaDirectTransferToLoansDialog = false
                    viewingCajaLoanDebitReport = report
                }
            }
        )
    }

    viewingCajaLoanDebitReport?.let { report ->
        HrCajaLoanDebitReportDialog(
            report = report,
            timeZone = activeTimeZone,
            viewModel = viewModel,
            onDismiss = { viewingCajaLoanDebitReport = null }
        )
    }

    // Dialog: Handover Creation (Córdobas C$ Exclusively + Pending Unpaid Prizes + Supply/Utility Auto-Deduction + Petty Cash)
    if (showHandoverDialog) {
        val availableTypes = buildList {
            add(HandoverType.ADMIN_TO_CASHIER)
            if (actor.roleEnum in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) {
                add(HandoverType.CASHIER_TO_MANAGEMENT)
                add(HandoverType.CASHIER_TO_HR)
            }
            if (isExecutive) {
                add(HandoverType.PETTY_CASH_ALLOCATION)
                add(HandoverType.MGMT_TO_OWNER)
            }
            if (isOwner) add(HandoverType.OWNER_CAPITAL_ALLOCATION)
        }
        val requiredPendingAmount = pendingHandoverSummary.remainingPendingPrizesToDeliver
        val requiredPendingCount = pendingHandoverSummary.totalPendingTicketsCount
        val defaultCollectionGross = remember(closedReceivableTotal, pendingHandoverSummary) {
            if (closedReceivableTotal > 0.0) {
                (closedReceivableTotal - pendingHandoverSummary.totalPaidPrizeAmount - requiredPendingAmount)
                    .coerceAtLeast(0.0)
            } else if (requiredPendingAmount > 0.0) {
                0.0
            } else {
                1000.0
            }
        }
        var selectedType by remember { mutableStateOf(availableTypes.first()) }
        var grossTxt by remember { mutableStateOf("${kotlin.math.round(defaultCollectionGross).toLong()}") }
        var pendingPrizesTxt by remember {
            mutableStateOf(if (requiredPendingAmount > 0.0) "${kotlin.math.round(requiredPendingAmount).toLong()}" else "0")
        }
        var boothDedTxt by remember { mutableStateOf("0") }
        var subExpTxt by remember { mutableStateOf(unclaimedSubExpenses.toInt().toString()) }
        var supplyUtilTxt by remember { mutableStateOf(undeductedCashierExpenses.toInt().toString()) }
        var notesTxt by remember {
            mutableStateOf(
                if (requiredPendingAmount > 0.0) {
                    "Recaudación de puestos + ${com.example.data.repository.formatNetCordobas(requiredPendingAmount)} de premios Pendientes de Pago ($requiredPendingCount bol.)"
                } else ""
            )
        }

        val parsedGross = grossTxt.toDoubleOrNull() ?: 0.0
        val parsedBoothDed = if (selectedType == HandoverType.ADMIN_TO_CASHIER) boothDedTxt.toDoubleOrNull() ?: 0.0 else 0.0
        val parsedSubExp = if (selectedType == HandoverType.ADMIN_TO_CASHIER) subExpTxt.toDoubleOrNull() ?: 0.0 else 0.0
        val parsedSupplyUtil = if (selectedType == HandoverType.MGMT_TO_OWNER || selectedType == HandoverType.CASHIER_TO_MANAGEMENT) supplyUtilTxt.toDoubleOrNull() ?: 0.0 else 0.0
        val parsedPendingPrizes = if (selectedType == HandoverType.ADMIN_TO_CASHIER) pendingPrizesTxt.toDoubleOrNull() ?: 0.0 else 0.0
        val netCollectionPreview = (parsedGross - parsedBoothDed - parsedSubExp - parsedSupplyUtil).coerceAtLeast(0.0)
        val totalDeliverPreview = netCollectionPreview + parsedPendingPrizes
        val missingRequiredPending = selectedType == HandoverType.ADMIN_TO_CASHIER &&
            requiredPendingAmount > 0.01 &&
            parsedPendingPrizes + 0.01 < requiredPendingAmount

        AlertDialog(
            onDismissRequest = { showHandoverDialog = false },
            title = { Text("Registrar Movimiento de Caja (C$)") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    availableTypes.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedType == t, onClick = { selectedType = t })
                            Text(t.labelEs, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Surface(color = RiskGreenContainer, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "Moneda Oficial Única: Córdobas (C$ / NIO)",
                            style = MaterialTheme.typography.labelSmall,
                            color = RiskGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    OutlinedTextField(
                        value = grossTxt,
                        onValueChange = { grossTxt = it.filter { c -> c.isDigit() || c == '.' } },
                        label = {
                            Text(
                                if (selectedType == HandoverType.ADMIN_TO_CASHIER) {
                                    "Recaudación de Dinero en Puestos (C$)"
                                } else {
                                    "Monto Bruto (C$)"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("handover_gross_input")
                    )
                    if (selectedType == HandoverType.ADMIN_TO_CASHIER) {
                        Surface(
                            color = if (missingRequiredPending) RiskRedContainer.copy(alpha = 0.45f) else BurnishedGoldContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.2.dp, if (missingRequiredPending) RiskRed else BurnishedGold),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Premios Pendientes de Pago a Entregar a Caja",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = DeepInkText
                                )
                                OutlinedTextField(
                                    value = pendingPrizesTxt,
                                    onValueChange = { pendingPrizesTxt = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Premios Pendientes de Pago (C$)") },
                                    supportingText = {
                                        Text(
                                            text = if (missingRequiredPending) {
                                                "Normativa: Debe incluir al menos ${formatMoney(requiredPendingAmount)} ($requiredPendingCount boleto(s) sin pagar)."
                                            } else if (requiredPendingAmount > 0.0) {
                                                "Requerido de puestos: ${formatMoney(requiredPendingAmount)} ($requiredPendingCount bol. sin pagar)."
                                            } else {
                                                "Sin premios pendientes por requerir actualmente."
                                            },
                                            color = if (missingRequiredPending) RiskRed else DeepInkText.copy(alpha = 0.85f)
                                        )
                                    },
                                    isError = missingRequiredPending,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = BurnishedGoldContainer.copy(alpha = 0.85f),
                                        unfocusedContainerColor = BurnishedGoldContainer.copy(alpha = 0.65f),
                                        errorContainerColor = RiskRedContainer.copy(alpha = 0.6f),
                                        focusedBorderColor = MidnightNavy,
                                        unfocusedBorderColor = BurnishedGold,
                                        focusedTextColor = DeepInkText,
                                        unfocusedTextColor = DeepInkText
                                    ),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("handover_pending_prizes_input")
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = boothDedTxt,
                                onValueChange = { boothDedTxt = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Gastos Puesto (C$)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = subExpTxt,
                                onValueChange = { subExpTxt = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Viát. Suplentes (C$)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Recaudación neta puestos:", style = MaterialTheme.typography.labelSmall)
                                    Text(formatMoney(netCollectionPreview), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily))
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("(+) Premios Pend. de Pago:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                    Text(formatMoney(parsedPendingPrizes), style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold), color = BurnishedGold)
                                }
                                HorizontalDivider()
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Total a Entregar a Caja:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold)
                                    Text(formatMoney(totalDeliverPreview), style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold), color = ImperialTeal)
                                }
                            }
                        }
                    }
                    if (selectedType == HandoverType.MGMT_TO_OWNER || selectedType == HandoverType.CASHIER_TO_MANAGEMENT) {
                        OutlinedTextField(
                            value = supplyUtilTxt,
                            onValueChange = { supplyUtilTxt = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Ded. Suministros y Servicios (C$)") },
                            singleLine = true
                        )
                    }
                    OutlinedTextField(
                        value = notesTxt,
                        onValueChange = { notesTxt = it },
                        label = { Text("Observaciones / Acta Formal (E2EE)") }
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !missingRequiredPending && (parsedGross + parsedPendingPrizes > 0.0),
                    onClick = {
                        viewModel.submitCashHandover(
                            type = selectedType,
                            grossAmount = parsedGross,
                            boothDeductions = parsedBoothDed,
                            substituteExpenses = parsedSubExp,
                            supplyUtilityDeductions = parsedSupplyUtil,
                            pendingPrizesAmount = parsedPendingPrizes,
                            pendingPrizesTicketCount = if (parsedPendingPrizes > 0.0) requiredPendingCount else 0,
                            notes = notesTxt
                        )
                        showHandoverDialog = false
                    },
                    modifier = Modifier.testTag("confirm_submit_handover_btn")
                ) { Text("Registrar") }
            },
            dismissButton = { TextButton(onClick = { showHandoverDialog = false }) { Text("Cancelar") } }
        )
    }

    // Dialog: Direct Cashier Supply Purchase / Utility Payment (Córdobas C$ Exclusively)
    if (showExpenseDialog) {
        var category by remember { mutableStateOf("SUPPLY") }
        var desc by remember { mutableStateOf("") }
        var invRef by remember { mutableStateOf("") }
        var amtTxt by remember { mutableStateOf("150") }

        AlertDialog(
            onDismissRequest = { showExpenseDialog = false },
            title = { Text("Registrar Compra de Insumo / Servicio (C$)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = category == "SUPPLY", onClick = { category = "SUPPLY" }, label = { Text("Suministro / Papel") })
                        FilterChip(selected = category == "UTILITY", onClick = { category = "UTILITY" }, label = { Text("Servicio (Luz/Int)") })
                    }
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Descripción (Ej: 20 rollos 58mm / Internet)") }, singleLine = true)
                    OutlinedTextField(value = invRef, onValueChange = { invRef = it }, label = { Text("Nº Factura / Recibo") }, singleLine = true)
                    OutlinedTextField(value = amtTxt, onValueChange = { amtTxt = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Monto (C$)") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.recordCashierExpense(category, desc, invRef, amtTxt.toDoubleOrNull() ?: 0.0)
                    showExpenseDialog = false
                }) { Text("Guardar Egreso") }
            },
            dismissButton = { TextButton(onClick = { showExpenseDialog = false }) { Text("Cancelar") } }
        )
    }

    // Dialog: Booth Supplies & Thermal Paper Inventory
    if (showSupplyDialog) {
        val boothOptions = listOf("WAREHOUSE" to "Bodega Central") + uiState.scopedBooths.map { it.id to it.name }
        var selectedBoothId by remember { mutableStateOf(boothOptions.first().first) }
        var itemName by remember { mutableStateOf("Rollo Papel Térmico 58mm") }
        var category by remember { mutableStateOf("PAPER_58MM") }
        var stockTxt by remember { mutableStateOf("20") }
        var assignedTxt by remember { mutableStateOf("4") }
        var minTxt by remember { mutableStateOf("5") }

        AlertDialog(
            onDismissRequest = { showSupplyDialog = false },
            title = { Text("Inventario de Insumos y Papel Térmico") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = itemName, onValueChange = { itemName = it }, label = { Text("Nombre del Insumo") }, singleLine = true)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("PAPER_58MM", "PAPER_80MM", "PRINTER", "TERMINAL", "SUPPLIES")) { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value = stockTxt, onValueChange = { stockTxt = it.filter(Char::isDigit) }, label = { Text("Stock") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = assignedTxt, onValueChange = { assignedTxt = it.filter(Char::isDigit) }, label = { Text("Rollos Asig.") }, modifier = Modifier.weight(1f), singleLine = true)
                        OutlinedTextField(value = minTxt, onValueChange = { minTxt = it.filter(Char::isDigit) }, label = { Text("Mín.") }, modifier = Modifier.weight(1f), singleLine = true)
                    }
                    Text("Asignar a Bodega o Puesto:", style = MaterialTheme.typography.labelLarge)
                    boothOptions.forEach { (id, name) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = selectedBoothId == id, onClick = { selectedBoothId = id })
                            Text(name, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val bName = boothOptions.firstOrNull { it.first == selectedBoothId }?.second ?: "Bodega Central"
                    viewModel.upsertSupplyInventory(
                        boothId = selectedBoothId,
                        boothName = bName,
                        itemName = itemName,
                        category = category,
                        stockQty = stockTxt.toIntOrNull() ?: 0,
                        assignedRollsQty = assignedTxt.toIntOrNull() ?: 0,
                        lowStockThreshold = minTxt.toIntOrNull() ?: 5
                    )
                    showSupplyDialog = false
                }) { Text("Guardar Inventario") }
            },
            dismissButton = { TextButton(onClick = { showSupplyDialog = false }) { Text("Cancelar") } }
        )
    }

    generateDialogOverview?.let { overview ->
        AdminGenerateCollectionInvoiceDialog(
            overview = overview,
            existingReclaimedPrizes = uiState.scopedReclaimedPendingPrizes,
            isCommissionAdmin = actor.roleEnum == UserRole.ADMINISTRATOR && actor.compEnum == CompensationType.PERCENTAGE,
            adminOperationalExpensePct = actor.operationalExpensePct,
            internalLoans = uiState.scopedLoans,
            loanFundMovements = uiState.scopedHrLoanFundMovements,
            payrollReceipts = uiState.scopedPayrollReceipts,
            existingDiscounts = uiState.scopedCollectionInvoiceDiscounts,
            serverNowMillis = serverNowMillis,
            timeZone = activeTimeZone,
            onConfirmGenerate = { coverAmt, selectedReclaimedPrizes, adminDiscounts ->
                viewModel.generateCollectionInvoice(
                    overview = overview,
                    adminNegativeCoverAmount = coverAmt,
                    selectedReclaimedPrizes = selectedReclaimedPrizes,
                    adminDiscounts = adminDiscounts
                )
                generateDialogOverview = null
            },
            onDismiss = { generateDialogOverview = null }
        )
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
            serverNowMillis = serverNowMillis,
            onAdminSubmitDiscountChanges = if (isAdmin && actor.compEnum == CompensationType.FIXED && liveInv.adminCompEnum == CompensationType.FIXED) {
                { drafts, chosenBooth ->
                    viewModel.adminSubmitCajaInvoiceDiscountChanges(
                        cajaInvoice = liveInv,
                        drafts = drafts,
                        booth = chosenBooth,
                        onSubmitted = { updated -> viewingCajaAdminInvoiceReport = updated }
                    )
                }
            } else null,
            onAdminPayInvoice = if (isAdmin) {
                {
                    viewModel.adminValidateCajaInvoice(
                        invoiceId = liveInv.id,
                        onValidated = { updated -> viewingCajaAdminInvoiceReport = updated }
                    )
                }
            } else null,
            onCajaApproveDiscount = if (!isAdmin) {
                { discountId ->
                    viewModel.evaluateCollectionInvoiceDiscount(
                        discountId = discountId,
                        status = InvoiceDiscountEvaluationStatus.APPROVED,
                        note = "Aprobado desde revisión de factura ${liveInv.invoiceFolio}"
                    )
                }
            } else null,
            onCajaDeleteDiscount = if (!isAdmin) {
                { discountId, reason ->
                    viewModel.deleteCollectionInvoiceDiscountByCaja(
                        discountId = discountId,
                        reason = reason,
                        onDeleted = { report -> deletedDiscountReportFromDialog = report }
                    )
                }
            } else null,
            onCajaVerifyAndResendInvoice = if (!isAdmin) {
                { approvedTotal, note ->
                    viewModel.cajaReviewAndResendInvoice(
                        invoiceId = liveInv.id,
                        approvedExtraDiscountsTotal = approvedTotal,
                        reviewNote = note,
                        onResent = { updated -> viewingCajaAdminInvoiceReport = updated }
                    )
                }
            } else null,
            onPrint = { target ->
                viewModel.printCajaAdminInvoiceReceipt(printContext, target)
            },
            onDismiss = { viewingCajaAdminInvoiceReport = null }
        )
    }

    deletedDiscountReportFromDialog?.let { report ->
        DeletedBillingDiscountReportDialog(
            report = report,
            timeZone = activeTimeZone,
            onPrint = {
                viewModel.printDeletedDiscountReport(
                    printContext = printContext,
                    report = report
                )
            },
            onDismiss = { deletedDiscountReportFromDialog = null }
        )
    }

    deletingCajaAdminInvoice?.let { inv ->
        var deleteReason by remember(inv.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { deletingCajaAdminInvoice = null },
            title = { Text("Eliminar Factura ${inv.invoiceFolio}", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "¿Desea eliminar la factura generada para ${inv.adminName} (${formatMoney(inv.finalTotalRequiredByCaja)})? Pasará a la categoría Eliminadas y podrá volver a generar una nueva factura con los montos actualizados.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = deleteReason,
                        onValueChange = { deleteReason = it },
                        label = { Text("Motivo de eliminación (opcional)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_delete_admin_inv_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                    onClick = {
                        viewModel.deleteCajaAdminInvoice(
                            invoiceId = inv.id,
                            reason = deleteReason,
                            onDeleted = {
                                if (viewingCajaAdminInvoiceReport?.id == inv.id) {
                                    viewingCajaAdminInvoiceReport = null
                                }
                                deletingCajaAdminInvoice = null
                                cajaAdminInvoiceCategory = CajaAdminInvoiceCategory.ELIMINADAS
                                cajaAdminBillingInnerTab = CajaAdminBillingInnerTab.FACTURAS
                            }
                        )
                    },
                    modifier = Modifier.testTag("caja_delete_admin_inv_confirm_btn")
                ) {
                    Text("Eliminar Factura")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingCajaAdminInvoice = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    confirmingCajaAdminInvoice?.let { inv ->
        var confirmNote by remember(inv.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { confirmingCajaAdminInvoice = null },
            title = { Text("Confirmar Recibo en Caja", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Factura ${inv.invoiceFolio} • ${inv.adminName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Monto verificado a ingresar a Caja: ${formatMoney(inv.finalTotalRequiredByCaja)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskGreen
                    )
                    Text(
                        text = "Al confirmar, se liquidarán las recaudaciones vinculadas, la custodia de premios no pagados incluidos y la cuota de préstamo si fue deducida.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = confirmNote,
                        onValueChange = { confirmNote = it },
                        label = { Text("Nota de recepción en Caja (opcional)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_confirm_admin_inv_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                    onClick = {
                        viewModel.cajaConfirmCajaAdminInvoice(
                            invoice = inv,
                            confirmationNote = confirmNote,
                            onConfirmed = { confirmed ->
                                confirmingCajaAdminInvoice = null
                                cajaAdminInvoiceCategory = CajaAdminInvoiceCategory.PAGADAS
                                cajaAdminBillingInnerTab = CajaAdminBillingInnerTab.FACTURAS
                                viewingCajaAdminInvoiceReport = confirmed
                            }
                        )
                    },
                    modifier = Modifier.testTag("caja_confirm_admin_inv_confirm_btn")
                ) {
                    Text("Confirmar y Cancelar")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmingCajaAdminInvoice = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showCreateInitialFundingDialog) {
        val tenantManagers = remember(uiState.users, uiState.activeTenantId) {
            uiState.users.filter {
                it.tenantId == uiState.activeTenantId &&
                    it.isActive &&
                    it.roleEnum in listOf(UserRole.MANAGEMENT, UserRole.OWNER)
            }
        }
        CreateCajaInitialFundingDialog(
            actor = actor,
            availableManagers = tenantManagers,
            onConfirmCreate = { manager, amount, concept, method, notes, validateNow ->
                viewModel.createCajaInitialFundingInvoice(
                    manager = manager,
                    amount = amount,
                    concept = concept,
                    deliveryMethod = method,
                    issuerNotes = notes,
                    validateImmediately = validateNow,
                    onCreated = { created ->
                        showCreateInitialFundingDialog = false
                        viewingInitialFundingReport = created to if (created.isValidatedConfirmed) {
                            CajaInitialFundingReportMode.RECEIPT
                        } else {
                            CajaInitialFundingReportMode.INVOICE
                        }
                    }
                )
            },
            onDismiss = { showCreateInitialFundingDialog = false }
        )
    }

    viewingInitialFundingReport?.let { (inv, mode) ->
        CajaInitialFundingReportDialog(
            invoice = inv,
            initialMode = mode,
            timeZone = activeTimeZone,
            onPrintInvoice = { target ->
                viewModel.printCajaInitialFundingInvoiceReport(printContext, target)
            },
            onPrintReceipt = { target ->
                viewModel.printCajaInitialFundingReceiptReport(printContext, target)
            },
            onDismiss = { viewingInitialFundingReport = null }
        )
    }

    validatingInitialFundingInvoice?.let { inv ->
        var validationNote by remember(inv.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { validatingInitialFundingInvoice = null },
            title = { Text("Validar Factura Caja Inicial", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${inv.invoiceFolio} • Gerente: ${inv.managerName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Monto a acreditar en Caja Inicial: ${formatMoney(inv.amount)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskGreen
                    )
                    Text(
                        text = "Al validar, el monto ingresará al saldo de Caja Operativa y se generará el Reporte Oficial de Recibido.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = validationNote,
                        onValueChange = { validationNote = it },
                        label = { Text("Nota de recibido conforme (opcional)") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_init_validate_note_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RiskGreen),
                    onClick = {
                        viewModel.validateCajaInitialFundingInvoice(
                            invoiceId = inv.id,
                            validationNote = validationNote,
                            onValidated = { updated ->
                                validatingInitialFundingInvoice = null
                                viewingInitialFundingReport = updated to CajaInitialFundingReportMode.RECEIPT
                            }
                        )
                    },
                    modifier = Modifier.testTag("caja_init_validate_confirm_btn")
                ) {
                    Text("Validar y Emitir Recibido", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { validatingInitialFundingInvoice = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    cancellingInitialFundingInvoice?.let { inv ->
        var cancelReason by remember(inv.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancellingInitialFundingInvoice = null },
            title = { Text("Anular Factura ${inv.invoiceFolio}", fontWeight = FontWeight.ExtraBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "¿Desea anular esta factura pendiente de Caja Inicial por ${formatMoney(inv.amount)}?",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = cancelReason,
                        onValueChange = { cancelReason = it },
                        label = { Text("Motivo de anulación") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("caja_init_cancel_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                    onClick = {
                        viewModel.cancelCajaInitialFundingInvoice(
                            invoiceId = inv.id,
                            reason = cancelReason,
                            onCancelled = { cancellingInitialFundingInvoice = null }
                        )
                    },
                    modifier = Modifier.testTag("caja_init_cancel_confirm_btn")
                ) {
                    Text("Anular Factura")
                }
            },
            dismissButton = {
                TextButton(onClick = { cancellingInitialFundingInvoice = null }) {
                    Text("Cerrar")
                }
            }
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

    if (showFactGenPendStartPicker) {
        FactGenPendDatePickerDialog(
            title = "Fecha inicial (Desde)",
            initialDayKey = factGenPendCustomStartDay,
            onDateSelected = { picked ->
                factGenPendCustomStartDay = picked
                factGenPendDatePreset = FactGenPendDateRangePreset.CUSTOM
            },
            onDismiss = { showFactGenPendStartPicker = false }
        )
    }

    if (showFactGenPendEndPicker) {
        FactGenPendDatePickerDialog(
            title = "Fecha final (Hasta)",
            initialDayKey = factGenPendCustomEndDay,
            onDateSelected = { picked ->
                factGenPendCustomEndDay = picked
                factGenPendDatePreset = FactGenPendDateRangePreset.CUSTOM
            },
            onDismiss = { showFactGenPendEndPicker = false }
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

    cajaReversalDialogItem?.let { item ->
        CajaRequestPrizeReversalDialog(
            item = item,
            onConfirmSendRequest = { reason ->
                viewModel.cajaRequestReclaimedPrizeReversal(item.id, reason)
                cajaReversalDialogItem = null
            },
            onDismiss = { cajaReversalDialogItem = null }
        )
    }

    execReversalDecisionDialog?.let { (item, approve) ->
        ExecDecidePrizeReversalDialog(
            item = item,
            approve = approve,
            onConfirmDecision = { note ->
                viewModel.executiveDecideReclaimedPrizeReversal(
                    reclaimedPrizeId = item.id,
                    approve = approve,
                    note = note
                )
                execReversalDecisionDialog = null
            },
            onDismiss = { execReversalDecisionDialog = null }
        )
    }

    if (showBoothCashLimitDialog && isAdmin) {
        AdminBoothCashLimitConfigDialog(
            currentLimit = adminBoothCashLimit,
            booths = adminBoothOverviews,
            boothSpecificLimits = boothSpecificCashLimits,
            onConfirmSave = { newDefaultLimit, boothOverrides ->
                viewModel.updateAdminBoothUncollectedCashLimit(
                    defaultLimit = newDefaultLimit,
                    boothSpecificLimits = boothOverrides
                )
                showBoothCashLimitDialog = false
            },
            onDismiss = { showBoothCashLimitDialog = false }
        )
    }

    if (showAssignAdminRollsDialog && canAssignRollsToAdmins) {
        val eligibleAdmins = uiState.scopedUsers.filter { it.roleEnum == UserRole.ADMINISTRATOR }
        AssignPaperRollsToAdminDialog(
            admins = eligibleAdmins,
            preselectedAdmin = preselectedAdminForRolls,
            onDismiss = {
                showAssignAdminRollsDialog = false
                preselectedAdminForRolls = null
            },
            onConfirm = { targetAdmin, qty, widthCm, lengthCm, unitCost, detail, notes ->
                viewModel.assignPaperRollsToAdmin(
                    targetAdmin = targetAdmin,
                    quantityRolls = qty,
                    rollWidthCm = widthCm,
                    rollLengthCm = lengthCm,
                    unitCostPerRoll = unitCost,
                    paperTypeDetail = detail,
                    notes = notes,
                    onSuccess = {
                        showAssignAdminRollsDialog = false
                        preselectedAdminForRolls = null
                    }
                )
            }
        )
    }

    confirmCollectRotatorWorkspace?.let { ws ->
        AdminConfirmRotatorCollectionDialog(
            workspace = ws,
            onConfirmCollect = { notes ->
                viewModel.collectRotatorCash(
                    workspace = ws,
                    notes = notes,
                    onCollected = { savedRecord ->
                        confirmCollectRotatorWorkspace = null
                        viewingRotatorReceipt = savedRecord
                    }
                )
            },
            onDismiss = { confirmCollectRotatorWorkspace = null }
        )
    }

    viewingRotatorReceipt?.let { record ->
        RotatorCollectionReceiptDialog(
            record = record,
            timeZone = activeTimeZone,
            onPrintReport = { ctx, rec -> viewModel.printRotatorCollectionReport(ctx, rec) },
            onDismiss = { viewingRotatorReceipt = null },
            onConfirmPayment = if (record.isAwaitingAdminConfirm && (isAdmin || isExecutive)) {
                {
                    viewModel.adminConfirmRotatorPayment(
                        invoiceId = record.id,
                        onConfirmed = { confirmed -> viewingRotatorReceipt = confirmed }
                    )
                }
            } else null,
            onRevokePayment = if (record.isAwaitingAdminConfirm && (isAdmin || isExecutive)) {
                {
                    viewingRotatorReceipt = null
                    revokingRotatorInvoice = record
                }
            } else null
        )
    }

    revokingRotatorInvoice?.let { inv ->
        var revokeReason by remember(inv.id) { mutableStateOf("") }
        val declaredDiscounts = remember(inv.rotatorExpenseDiscountsCsv) { inv.parsedExpenseDiscounts }
        AlertDialog(
            onDismissRequest = { revokingRotatorInvoice = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Undo, contentDescription = null, tint = RiskRed)
                    Text(
                        text = "Revocar Pago del Rotador",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.42f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Folio: ${inv.collectionFolio}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = MidnightNavy
                            )
                            Text(
                                text = "Rotador: ${inv.rotatorName}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Subtotal base factura:", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    formatMoney(inv.effectiveBaseNetBeforeDiscounts),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (declaredDiscounts.isNotEmpty()) {
                                HorizontalDivider(color = RiskRed.copy(alpha = 0.25f))
                                Text(
                                    text = "Detalle de descuentos a revocar (-${formatMoney(inv.rotatorExpenseDiscountTotal)}):",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                                declaredDiscounts.forEach { d ->
                                    val det = if (d.detail.isNotBlank()) " — ${d.detail}" else ""
                                    Text(
                                        text = "• ${d.category.labelEs}$det: -${formatMoney(d.amount)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = DeepInkText
                                    )
                                }
                            }
                            HorizontalDivider(color = RiskRed.copy(alpha = 0.25f))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Monto enviado con descuentos:", style = MaterialTheme.typography.labelSmall)
                                Text(
                                    formatMoney(inv.netCollectedAmount),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.Bold,
                                    color = RiskRed
                                )
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Se restaurará a Pendiente por:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                Text(
                                    formatMoney(inv.effectiveBaseNetBeforeDiscounts),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MidnightNavy
                                )
                            }
                        }
                    }
                    Text(
                        text = "Al revocar el pago, se anulan los descuentos declarados y la factura vuelve al Rotador en estado Pendiente por su subtotal base para que vuelva a liquidar correctamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = revokeReason,
                        onValueChange = { revokeReason = it },
                        label = { Text("Motivo de revocación (obligatorio)") },
                        placeholder = { Text("Ej.: Descuento no autorizado o sin comprobante") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_revoke_rotator_payment_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.adminRevokeRotatorPayment(
                            invoiceId = inv.id,
                            reason = revokeReason.trim(),
                            onRevoked = { revokingRotatorInvoice = null }
                        )
                    },
                    enabled = revokeReason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_confirm_revoke_rotator_payment_btn")
                ) {
                    Text("Revocar Pago", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { revokingRotatorInvoice = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    deletingRotatorInvoice?.let { inv ->
        var deleteReason by remember(inv.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { deletingRotatorInvoice = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = RiskRed)
                    Text(
                        text = "Eliminar Factura Rotador",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = RiskRed
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = RiskRedContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Folio: ${inv.collectionFolio}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                fontWeight = FontWeight.ExtraBold,
                                color = MidnightNavy
                            )
                            Text(
                                text = "Rotador: ${inv.rotatorName} • Monto: ${formatMoney(inv.netCollectedAmount)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Estado actual: ${inv.collectionStatusEnum.labelEs}",
                                style = MaterialTheme.typography.labelSmall,
                                color = RiskRed
                            )
                        }
                    }
                    Text(
                        text = "Se guardará un registro permanente en el historial de auditoría y los ${inv.includedDrawsCount} sorteo(s) incluidos volverán a estado pendiente de cobro.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = deleteReason,
                        onValueChange = { deleteReason = it },
                        label = { Text("Motivo de eliminación (obligatorio)") },
                        placeholder = { Text("Ej.: Error en descuentos o re-liquidación") },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_delete_rotator_invoice_reason_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteRotatorCashCollectionInvoice(
                            invoiceId = inv.id,
                            reason = deleteReason.trim(),
                            onDeleted = { deletingRotatorInvoice = null }
                        )
                    },
                    enabled = deleteReason.trim().length >= 3,
                    colors = ButtonDefaults.buttonColors(containerColor = RiskRed),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_confirm_delete_rotator_invoice_btn")
                ) {
                    Text("Eliminar y Auditar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingRotatorInvoice = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showRecaudacionesStartPicker) {
        FactGenPendDatePickerDialog(
            title = "Fecha inicial (Desde)",
            initialDayKey = recaudacionesCustomStartDay,
            onDateSelected = { pickedKey ->
                recaudacionesCustomStartDay = pickedKey
                if (recaudacionesCustomStartDay > recaudacionesCustomEndDay) {
                    recaudacionesCustomEndDay = pickedKey
                }
                recaudacionesDatePreset = RecaudacionesDatePreset.CUSTOM
            },
            onDismiss = { showRecaudacionesStartPicker = false }
        )
    }

    if (showRecaudacionesEndPicker) {
        FactGenPendDatePickerDialog(
            title = "Fecha final (Hasta)",
            initialDayKey = recaudacionesCustomEndDay,
            onDateSelected = { pickedKey ->
                recaudacionesCustomEndDay = pickedKey
                if (recaudacionesCustomEndDay < recaudacionesCustomStartDay) {
                    recaudacionesCustomStartDay = pickedKey
                }
                recaudacionesDatePreset = RecaudacionesDatePreset.CUSTOM
            },
            onDismiss = { showRecaudacionesEndPicker = false }
        )
    }

    if (showReclaimedPrizesHistoryDialog) {
        val periodDisplay = "${AdminFactGenPendEngine.formatDisplayDate(recaudacionesStartKey)} – ${AdminFactGenPendEngine.formatDisplayDate(recaudacionesEndKey)}"
        AdminReclaimedPrizesHistoryDialog(
            periodPrizes = recaudacionesFilteredReclaimedPrizes,
            allScopedPrizes = uiState.scopedReclaimedPendingPrizes,
            periodDisplayLabel = periodDisplay,
            timeZone = activeTimeZone,
            onInspectTicketClick = { item -> inspectingReclaimedPrizeTicket = item },
            onDismiss = { showReclaimedPrizesHistoryDialog = false }
        )
    }

    if (showCajaRetainedPrizesDialog && !isAdmin) {
        val retainedSnapshot = CajaDashboardEngine.buildSnapshot(
            uiState = uiState,
            period = cajaDashboardPeriod,
            serverNowMillis = serverNowMillis,
            timeZone = activeTimeZone
        )
        CajaRetainedAdminPrizesDialog(
            snapshot = retainedSnapshot,
            timeZone = activeTimeZone,
            onInspectTicket = { prize -> inspectingReclaimedPrizeTicket = prize },
            onOpenCajaManagement = {
                showCajaRetainedPrizesDialog = false
                switchSubTab(0)
            },
            onDismiss = { showCajaRetainedPrizesDialog = false }
        )
    }

    pendingRotatorDiscountWarningInvoice?.let { rotInv ->
        FactGenPendRotatorDiscountWarningDialog(
            invoice = rotInv,
            onConfirmPayment = {
                pendingRotatorDiscountWarningInvoice = null
                viewModel.adminConfirmRotatorPayment(
                    invoiceId = rotInv.id,
                    onConfirmed = { confirmed -> viewingRotatorReceipt = confirmed }
                )
            },
            onDismiss = { pendingRotatorDiscountWarningInvoice = null }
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
            canSellerConfirm = isExecutive && retInv.isPendingSellerConfirm,
            canAdminCancel = (isAdmin || isExecutive) && retInv.isPendingSellerConfirm,
            onPrintInvoice = { ctx, inv -> viewModel.printReclaimedPrizeReturnInvoice(ctx, inv) },
            onSellerConfirm = if (isExecutive && retInv.isPendingSellerConfirm) {
                {
                    viewingReturnInvoice = null
                    viewModel.sellerConfirmReclaimedPrizeReturnInvoice(
                        returnInvoiceId = retInv.id,
                        confirmationNote = "Confirmado por ${actor.roleEnum.labelEs}"
                    )
                }
            } else null,
            onAdminCancel = if ((isAdmin || isExecutive) && retInv.isPendingSellerConfirm) {
                {
                    viewingReturnInvoice = null
                    cancellingReturnInvoice = retInv
                }
            } else null,
            onDismiss = { viewingReturnInvoice = null }
        )
    }

    cancellingReturnInvoice?.let { retInv ->
        CancelReclaimedPrizeReturnInvoiceDialog(
            invoice = retInv,
            onConfirmCancel = { reason ->
                cancellingReturnInvoice = null
                viewModel.adminCancelReclaimedPrizeReturnInvoice(
                    returnInvoiceId = retInv.id,
                    cancellationReason = reason
                )
            },
            onDismiss = { cancellingReturnInvoice = null }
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
                    showReclaimedPrizesHistoryDialog = false
                    creatingReturnInvoiceForPrize = prize
                }
            } else null,
            onDismiss = { inspectingReclaimedPrizeTicket = null }
        )
    }
}
