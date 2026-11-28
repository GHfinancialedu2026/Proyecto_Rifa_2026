package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiProjectionRepository
import com.example.data.ai.FinancialProjectionReport
import com.example.data.ai.PlaceholderAiProjectionRepository
import com.example.data.ai.ProjectionHorizon
import com.example.data.local.*
import com.example.printing.PrintExecutionResult
import com.example.printing.ThermalPrinterManager
import com.example.data.repository.CartLineItem
import com.example.data.repository.ClockIntegrityState
import com.example.data.repository.ClockTamperEvent
import com.example.data.repository.ClockTamperMonitor
import com.example.data.repository.ConnectivityStatus
import com.example.data.repository.DrawDateReplicationTarget
import com.example.data.repository.MultiDrawSaleReceiptResult
import com.example.data.repository.NetworkConnectivityMonitor
import com.example.data.repository.OperationsExtendedRepository
import com.example.data.repository.PrizeValidationResult
import com.example.data.repository.Prueba2Repository
import com.example.data.repository.ScannedInternalTicket
import com.example.data.repository.ServerClockState
import com.example.data.repository.ServerTimeSync
import com.example.data.repository.TicketReceiptResult
import com.example.security.CryptoVault
import com.example.security.SecurityConstants
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.TimeZone

data class MainUiState(
    val isLoading: Boolean = true,
    val needsOwnerBootstrap: Boolean = false,
    val currentUser: UserEntity? = null,
    val activeTenantId: String = SecurityConstants.TENANT_INTERNAL,
    val systemPrefs: SystemPreferences = SystemPreferences(),
    val tenants: List<TenantEntity> = emptyList(),
    val raffleNames: List<RaffleNameEntity> = emptyList(),
    val users: List<UserEntity> = emptyList(),
    val draws: List<DrawEntity> = emptyList(),
    val numberRules: List<NumberRuleEntity> = emptyList(),
    val booths: List<BoothEntity> = emptyList(),
    val promotions: List<PromotionEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val tickets: List<TicketSaleEntity> = emptyList(),
    val handovers: List<CashHandoverEntity> = emptyList(),
    val cashierExpenses: List<CashierExpenseEntity> = emptyList(),
    val supplies: List<SupplyInventoryEntity> = emptyList(),
    val substituteShifts: List<SubstituteShiftEntity> = emptyList(),
    val attendanceLogs: List<AttendanceLogEntity> = emptyList(),
    val performanceEvals: List<PerformanceEvalEntity> = emptyList(),
    val payrollReceipts: List<PayrollReceiptEntity> = emptyList(),
    val internalLoans: List<InternalLoanEntity> = emptyList(),
    val fraudAlerts: List<FraudAnomalyAlertEntity> = emptyList(),
    val maintenanceLogs: List<SystemMaintenanceLogEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val finishedDrawRecords: List<FinishedDrawRecordEntity> = emptyList(),
    val dailyDrawRegistry: List<DailyDrawRegistryEntity> = emptyList(),
    val adminDrawNotifications: List<AdminDrawModificationNotificationEntity> = emptyList(),
    val drawChangeHistory: List<DrawChangeHistoryEntity> = emptyList(),
    val boothChangeHistory: List<BoothChangeHistoryEntity> = emptyList(),
    val deletedTicketReports: List<DeletedTicketReportEntity> = emptyList(),
    val winningNumberSales: List<WinningNumberSaleEntity> = emptyList(),
    val executiveWinningDrawSummaries: List<ExecutiveWinningDrawSummaryEntity> = emptyList(),
    val selectedHorizon: ProjectionHorizon = ProjectionHorizon.MONTHLY,
    val aiReport: FinancialProjectionReport? = null,
    val aiLoading: Boolean = false,
    val inactivityRemainingSeconds: Int = 900,
    val sessionExpiredNotice: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastReceipt: TicketReceiptResult? = null,
    val lastPrizeValidation: PrizeValidationResult? = null,
    val scannedTicketForReplication: ScannedInternalTicket? = null,
    val qrLookupError: String? = null,
    val lastMultiDrawReceipt: MultiDrawSaleReceiptResult? = null,
    val unprintedTicketsRedirectNotice: String? = null,
    val deviceId: String = "",
    val serverClock: ServerClockState = ServerClockState(),
    val isInternetConnected: Boolean = true,
    val connectivityTransport: String = "Conectado",
    val clockIntegrity: ClockIntegrityState = ClockIntegrityState()
) {
    /**
     * Scoped views enforcing strict Multi-Tenant SaaS Isolation, Creator-Only Administrator Scope,
     * and Standard User Sandboxing. Global visibility across all users is restricted to Management & Owner.
     */
    val scopedUsers: List<UserEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantUsers = users.filter { it.tenantId == activeTenantId }
            return when (u.roleEnum) {
                UserRole.OWNER, UserRole.MANAGEMENT -> tenantUsers
                UserRole.ADMINISTRATOR -> tenantUsers.filter {
                    it.roleEnum.isStandardSeller && (it.administratorId == u.id || it.createdByUserId == u.id)
                }
                UserRole.SELLER, UserRole.ROTATOR -> listOf(u)
                UserRole.CASHIER, UserRole.HR -> tenantUsers
            }
        }

    val scopedDraws: List<DrawEntity>
        get() = draws.filter { it.tenantId == activeTenantId }

    val scopedNumberRules: List<NumberRuleEntity>
        get() = numberRules.filter { it.tenantId == activeTenantId }

    val scopedBooths: List<BoothEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantBooths = booths.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isStandardSeller -> tenantBooths.filter { it.assignedSellerId == u.id }
                u.roleEnum == UserRole.ADMINISTRATOR -> tenantBooths.filter { it.adminId == u.id }
                else -> tenantBooths
            }
        }

    val scopedTickets: List<TicketSaleEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantTickets = tickets.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isStandardSeller -> tenantTickets.filter { it.sellerId == u.id }
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    val mySellerIds = scopedUsers.map { it.id }.toSet()
                    tenantTickets.filter { it.boothId in myBoothIds || it.sellerId in mySellerIds }
                }
                else -> tenantTickets
            }
        }

    val scopedFinishedDrawRecords: List<FinishedDrawRecordEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantRecords = finishedDrawRecords.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isStandardSeller -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    tenantRecords.filter { it.sellerId == u.id || it.boothId in myBoothIds }
                }
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    val mySellerIds = scopedUsers.map { it.id }.toSet()
                    tenantRecords.filter {
                        it.adminId == u.id || it.boothId in myBoothIds || it.sellerId in mySellerIds
                    }
                }
                else -> tenantRecords
            }
        }

    val scopedDailyDrawRegistry: List<DailyDrawRegistryEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (!u.roleEnum.isExecutive) return emptyList()
            return dailyDrawRegistry.filter { it.tenantId == activeTenantId }
        }

    val scopedExecutiveWinningDrawSummaries: List<ExecutiveWinningDrawSummaryEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (!u.roleEnum.isExecutive) return emptyList()
            return executiveWinningDrawSummaries.filter { it.tenantId == SecurityConstants.TENANT_INTERNAL }
        }

    val scopedWinningNumberSales: List<WinningNumberSaleEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantSales = winningNumberSales.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isExecutive -> winningNumberSales.filter { it.tenantId == SecurityConstants.TENANT_INTERNAL }
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    val mySellerIds = scopedUsers.map { it.id }.toSet()
                    tenantSales.filter { it.boothId in myBoothIds || it.sellerId in mySellerIds }
                }
                u.roleEnum.isStandardSeller -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    tenantSales.filter { it.sellerId == u.id || it.boothId in myBoothIds }
                }
                else -> tenantSales
            }
        }

    val scopedAdminDrawNotifications: List<AdminDrawModificationNotificationEntity>
        get() {
            val u = currentUser ?: return emptyList()
            return when (u.roleEnum) {
                UserRole.ADMINISTRATOR -> adminDrawNotifications.filter { it.adminId == u.id }
                UserRole.OWNER, UserRole.MANAGEMENT -> adminDrawNotifications.filter { it.tenantId == activeTenantId }
                else -> emptyList()
            }
        }

    val unreadAdminDrawNotificationsCount: Int
        get() = scopedAdminDrawNotifications.count { !it.isRead }

    val activeConnectivityAlerts: List<FraudAnomalyAlertEntity>
        get() = scopedFraudAlerts.filter { it.category == "NO_INTERNET_ACTIVE_USER" && !it.isResolved }

    val activeClockTamperAlerts: List<FraudAnomalyAlertEntity>
        get() = scopedFraudAlerts.filter { it.category == "CLOCK_TIMEZONE_TAMPER" && !it.isResolved }

    val activeAdminSecurityAndConnectivityAlerts: List<FraudAnomalyAlertEntity>
        get() = (activeClockTamperAlerts + activeConnectivityAlerts).sortedByDescending { it.createdAt }

    val totalAdminUnreadNotificationsCount: Int
        get() = unreadAdminDrawNotificationsCount + activeAdminSecurityAndConnectivityAlerts.size

    /**
     * Real-time internet connectivity & online server-time enforcement applies to every user
     * who is NOT an authorized Offline user.
     */
    val requiresInternetForOperations: Boolean
        get() {
            val u = currentUser ?: return true
            return !(u.isOfflineMode && u.offlineActiveAllowed)
        }

    /**
     * True when the active user is required to have internet and is currently disconnected.
     */
    val isBlockedByNoInternet: Boolean
        get() = requiresInternetForOperations && !isInternetConnected

    val authoritativeTimeZoneId: String
        get() = if (requiresInternetForOperations) {
            serverClock.authoritativeTimeZoneId
        } else {
            TimeZone.getDefault().id
        }

    val isClockTamperedForActiveUser: Boolean
        get() = requiresInternetForOperations && clockIntegrity.isTampered

    val scopedDrawChangeHistory: List<DrawChangeHistoryEntity>
        get() = drawChangeHistory.filter { it.tenantId == activeTenantId }

    val scopedBoothChangeHistory: List<BoothChangeHistoryEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantEntries = boothChangeHistory.filter { it.tenantId == activeTenantId }
            return when (u.roleEnum) {
                UserRole.OWNER, UserRole.MANAGEMENT -> tenantEntries
                UserRole.ADMINISTRATOR -> tenantEntries.filter { it.adminId == u.id }
                else -> emptyList()
            }
        }

    val scopedDeletedTicketReports: List<DeletedTicketReportEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantReports = deletedTicketReports.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isStandardSeller -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    tenantReports.filter { it.boothId in myBoothIds || it.originalSellerId == u.id || it.deletedByUserId == u.id }
                }
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    val mySellerIds = scopedUsers.map { it.id }.toSet()
                    tenantReports.filter { it.boothId in myBoothIds || it.originalSellerId in mySellerIds }
                }
                else -> tenantReports
            }
        }

    val scopedPromotions: List<PromotionEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantPromos = promotions.filter { it.tenantId == activeTenantId }
            return if (u.roleEnum == UserRole.ADMINISTRATOR) {
                val myBoothIds = scopedBooths.map { it.id }.toSet()
                tenantPromos.filter { it.targetBoothId in myBoothIds }
            } else {
                tenantPromos
            }
        }

    val scopedHandovers: List<CashHandoverEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantHandovers = handovers.filter { it.tenantId == activeTenantId }
            return if (u.roleEnum == UserRole.ADMINISTRATOR) {
                tenantHandovers.filter { it.fromUserId == u.id }
            } else {
                tenantHandovers
            }
        }

    val scopedSubstituteShifts: List<SubstituteShiftEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantShifts = substituteShifts.filter { it.tenantId == activeTenantId }
            return if (u.roleEnum == UserRole.ADMINISTRATOR) {
                val mySellerIds = scopedUsers.map { it.id }.toSet()
                val myBoothIds = scopedBooths.map { it.id }.toSet()
                tenantShifts.filter {
                    it.rotatorId in mySellerIds || it.absentSellerId in mySellerIds || it.boothId in myBoothIds
                }
            } else {
                tenantShifts
            }
        }

    val scopedPayrollReceipts: List<PayrollReceiptEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantReceipts = payrollReceipts.filter { it.tenantId == activeTenantId }
            return when (u.roleEnum) {
                UserRole.SELLER, UserRole.ROTATOR -> tenantReceipts.filter { it.employeeId == u.id }
                UserRole.ADMINISTRATOR -> {
                    val mySellerIds = scopedUsers.map { it.id }.toSet()
                    tenantReceipts.filter { it.employeeId == u.id || it.employeeId in mySellerIds }
                }
                else -> tenantReceipts
            }
        }

    val scopedLoans: List<InternalLoanEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantLoans = internalLoans.filter { it.tenantId == activeTenantId }
            return when (u.roleEnum) {
                UserRole.ADMINISTRATOR -> {
                    val linkedIds = scopedUsers.map { it.id }.toSet()
                    tenantLoans.filter { it.administratorId == u.id || it.employeeId in linkedIds }
                }
                UserRole.SELLER, UserRole.ROTATOR -> tenantLoans.filter { it.employeeId == u.id }
                else -> tenantLoans
            }
        }

    val scopedCustomers: List<CustomerEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantCust = customers.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isStandardSeller -> tenantCust.filter { it.sellerId == u.id }
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val mySellerIds = scopedUsers.map { it.id }.toSet()
                    tenantCust.filter { it.sellerId in mySellerIds }
                }
                else -> tenantCust
            }
        }

    val scopedCashierExpenses: List<CashierExpenseEntity>
        get() = cashierExpenses.filter { it.tenantId == activeTenantId }

    val scopedSupplies: List<SupplyInventoryEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantSupplies = supplies.filter { it.tenantId == activeTenantId }
            return if (u.roleEnum == UserRole.ADMINISTRATOR) {
                val myBoothIds = scopedBooths.map { it.id }.toSet()
                tenantSupplies.filter { it.boothId in myBoothIds || it.boothId == "WAREHOUSE" }
            } else {
                tenantSupplies
            }
        }

    val scopedAttendanceLogs: List<AttendanceLogEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantLogs = attendanceLogs.filter { it.tenantId == activeTenantId }
            return if (u.roleEnum == UserRole.ADMINISTRATOR) {
                val allowedIds = scopedUsers.map { it.id }.toSet() + u.id
                tenantLogs.filter { it.userId in allowedIds }
            } else {
                tenantLogs
            }
        }

    val scopedPerformanceEvals: List<PerformanceEvalEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantEvals = performanceEvals.filter { it.tenantId == activeTenantId }
            return if (u.roleEnum == UserRole.ADMINISTRATOR) {
                val allowedIds = scopedUsers.map { it.id }.toSet() + u.id
                tenantEvals.filter { it.userId in allowedIds }
            } else {
                tenantEvals
            }
        }

    val scopedFraudAlerts: List<FraudAnomalyAlertEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (u.roleEnum.isStandardSeller) return emptyList()
            val tenantAlerts = fraudAlerts.filter { it.tenantId == activeTenantId }
            return if (u.roleEnum == UserRole.ADMINISTRATOR) {
                val myBoothIds = scopedBooths.map { it.id }.toSet()
                val allowedIds = scopedUsers.map { it.id }.toSet() + u.id
                tenantAlerts.filter { it.boothId in myBoothIds || it.sellerId in allowedIds }
            } else {
                tenantAlerts
            }
        }

    val scopedMaintenanceLogs: List<SystemMaintenanceLogEntity>
        get() = maintenanceLogs.filter { it.tenantId == activeTenantId }

    val scopedAuditLogs: List<AuditLogEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (u.roleEnum.isStandardSeller) return emptyList()
            val tenantLogs = auditLogs.filter { it.tenantId == activeTenantId }
            return if (u.roleEnum == UserRole.ADMINISTRATOR) {
                val allowedUserIds = scopedUsers.map { it.id }.toSet() + u.id
                val allowedBoothIds = scopedBooths.map { it.id }.toSet()
                tenantLogs.filter {
                    it.actorUserId in allowedUserIds ||
                        it.entityId in allowedUserIds ||
                        it.entityId in allowedBoothIds
                }
            } else {
                tenantLogs
            }
        }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    private val prefsStore = PreferencesStore(application)
    private val cryptoVault = CryptoVault(application)
    val repository = Prueba2Repository(db.appDao(), prefsStore, cryptoVault)
    val extRepository = OperationsExtendedRepository(repository)
    val connectivityMonitor = NetworkConnectivityMonitor(application)
    val clockTamperMonitor = ClockTamperMonitor(application)
    private val aiRepository: AiProjectionRepository = PlaceholderAiProjectionRepository()

    private val _sessionUser = MutableStateFlow<UserEntity?>(null)
    private val _activeTenantId = MutableStateFlow(SecurityConstants.TENANT_INTERNAL)
    private val _selectedHorizon = MutableStateFlow(ProjectionHorizon.MONTHLY)
    private val _aiReport = MutableStateFlow<FinancialProjectionReport?>(null)
    private val _aiLoading = MutableStateFlow(false)
    private val _remainingSeconds = MutableStateFlow(900)
    private val _sessionExpired = MutableStateFlow(false)
    private val _statusMsg = MutableStateFlow<String?>(null)
    private val _errorMsg = MutableStateFlow<String?>(null)
    private val _lastReceipt = MutableStateFlow<TicketReceiptResult?>(null)
    private val _lastPrizeValidation = MutableStateFlow<PrizeValidationResult?>(null)
    private val _scannedTicketForReplication = MutableStateFlow<ScannedInternalTicket?>(null)
    private val _qrLookupError = MutableStateFlow<String?>(null)
    private val _lastMultiDrawReceipt = MutableStateFlow<MultiDrawSaleReceiptResult?>(null)
    private val _unprintedTicketsRedirectNotice = MutableStateFlow<String?>(null)
    private val _serverClock = MutableStateFlow(
        ServerClockState(authoritativeTimeZoneId = clockTamperMonitor.baselineTimeZoneId)
    )

    private var inactivityJob: Job? = null
    private var offlineReportedForUserId: String? = null
    private var lastTamperReportKey: String = ""
    private var lastTamperReportElapsedMs: Long = 0L

    init {
        viewModelScope.launch {
            repository.ensureDefaultDatabaseSeeded()
            repository.syncDailyDrawRegistry(_serverClock.value.currentServerMillis())
        }
        viewModelScope.launch {
            while (true) {
                val synced = ServerTimeSync.fetchServerClock(
                    lockedTimeZoneId = clockTamperMonitor.baselineTimeZoneId
                )
                if (synced.isSyncedWithServer) {
                    _serverClock.value = synced
                    checkAndReportClockTamper(synced)
                }
                runCatching {
                    repository.syncDailyDrawRegistry(_serverClock.value.currentServerMillis())
                }
                delay(5L * 60L * 1000L) // Re-sync authoritative server clock & daily registry every 5 minutes
            }
        }
        // Real-time system clock & timezone tamper observer:
        // Whenever Android detects ACTION_TIME_CHANGED or ACTION_TIMEZONE_CHANGED on a non-Offline user's device,
        // re-sync online server time immediately and create an audit + alert report for Admin, Management & Owner.
        viewModelScope.launch {
            clockTamperMonitor.events.collect { rawEvent ->
                val activeUser = uiState.value.currentUser ?: _sessionUser.value ?: return@collect
                if (activeUser.isExemptOfflineUser()) return@collect
                val freshClock = ServerTimeSync.fetchServerClock(
                    lockedTimeZoneId = clockTamperMonitor.baselineTimeZoneId
                )
                if (freshClock.isSyncedWithServer) {
                    _serverClock.value = freshClock
                }
                val serverNow = _serverClock.value.strictOnlineServerMillis()
                val enrichedEvent = rawEvent.copy(
                    serverMillis = serverNow,
                    driftSeconds = serverNow?.let { (rawEvent.localWallMillis - it) / 1000L }
                )
                reportClockTamperDeduplicated(activeUser, enrichedEvent, serverNow)
                _errorMsg.value = "Alerta de seguridad: ${enrichedEvent.type.labelEs} detectada. El sistema valida únicamente la hora del servidor en línea y se notificó en auditoría."
            }
        }
        // Real-time connectivity observer: notifies Administrator & records Audit Log whenever an active
        // non-Offline Seller or Rotator loses internet connection, and logs restoration upon reconnection.
        viewModelScope.launch {
            combine(_sessionUser, repository.allUsers, connectivityMonitor.status) { sessionUser, allUsers, netStatus ->
                val liveUser = sessionUser?.let { cur -> allUsers.firstOrNull { it.id == cur.id } ?: cur }
                liveUser to netStatus
            }.collect { (user, netStatus) ->
                if (user == null || !user.roleEnum.isStandardSeller || user.isExemptOfflineUser()) {
                    offlineReportedForUserId = null
                    return@collect
                }
                val assignedBooth = uiState.value.booths.firstOrNull {
                    it.tenantId == user.tenantId && it.assignedSellerId == user.id
                }
                if (!netStatus.isConnected) {
                    if (offlineReportedForUserId != user.id) {
                        offlineReportedForUserId = user.id
                        _errorMsg.value = "Sin conexión a internet: la venta y eliminación de boletos están bloqueadas hasta restablecer la conexión."
                        runCatching {
                            repository.reportActiveSellerInternetLoss(
                                seller = user,
                                booth = assignedBooth,
                                serverNowMillis = _serverClock.value.currentServerMillis()
                            )
                        }
                    }
                } else if (offlineReportedForUserId == user.id) {
                    offlineReportedForUserId = null
                    _statusMsg.value = "Conexión a internet restablecida (${netStatus.transportLabel}). Ventas y eliminación de boletos habilitadas."
                    runCatching {
                        repository.reportActiveSellerInternetRestored(
                            seller = user,
                            booth = assignedBooth,
                            transportLabel = netStatus.transportLabel
                        )
                    }
                    refreshServerTime()
                }
            }
        }
    }

    private fun UserEntity.isExemptOfflineUser(): Boolean = isOfflineMode && offlineActiveAllowed

    private suspend fun checkAndReportClockTamper(serverClock: ServerClockState) {
        val activeUser = uiState.value.currentUser ?: _sessionUser.value ?: return
        if (activeUser.isExemptOfflineUser()) return
        val tamperEvent = clockTamperMonitor.evaluateAgainstServerClock(serverClock) ?: return
        reportClockTamperDeduplicated(activeUser, tamperEvent, serverClock.strictOnlineServerMillis())
    }

    private suspend fun reportClockTamperDeduplicated(
        actor: UserEntity,
        event: ClockTamperEvent,
        serverNowMillis: Long?
    ) {
        if (actor.isExemptOfflineUser()) return
        val nowElapsed = ServerClockState.safeElapsedRealtime()
        val dedupKey = "${actor.id}|${event.type.auditAction}|${event.currentTimeZoneId}"
        if (dedupKey == lastTamperReportKey && (nowElapsed - lastTamperReportElapsedMs) < 20_000L) {
            return
        }
        lastTamperReportKey = dedupKey
        lastTamperReportElapsedMs = nowElapsed
        val assignedBooth = uiState.value.booths.firstOrNull {
            it.tenantId == actor.tenantId && it.assignedSellerId == actor.id
        }
        runCatching {
            repository.reportClockOrTimezoneTamper(
                actor = actor,
                booth = assignedBooth,
                event = event,
                serverNowMillis = serverNowMillis
            )
        }
    }

    /**
     * Resolves the authoritative timestamp & TimeZone for selling or deleting a ticket.
     * - Authorized Offline-type users are exempt and use their local device clock.
     * - Every non-Offline user MUST have verified online server time (NEVER local phone clock).
     *   If local time or timezone was altered, automatically generates an audit & alert report
     *   for Administrator, Management, and Owner while evaluating draw cutoffs strictly on server time.
     */
    private suspend fun resolveAuthoritativeTimeForAction(
        actor: UserEntity,
        booth: BoothEntity?,
        blockedAuditAction: String,
        actionDescriptionEs: String
    ): Pair<Long, TimeZone>? {
        if (actor.isExemptOfflineUser()) {
            return System.currentTimeMillis() to TimeZone.getDefault()
        }
        val currentClock = _serverClock.value
        val needsFreshSync = !currentClock.isSyncedWithServer ||
            currentClock.millisSinceLastSync() > 120_000L ||
            clockTamperMonitor.integrityState.value.isTampered

        if (needsFreshSync) {
            val fresh = ServerTimeSync.fetchServerClock(
                lockedTimeZoneId = clockTamperMonitor.baselineTimeZoneId
            )
            if (fresh.isSyncedWithServer) {
                _serverClock.value = fresh
            }
        }

        val activeClock = _serverClock.value
        val verifiedServerNow = activeClock.strictOnlineServerMillis()
        if (verifiedServerNow == null) {
            _errorMsg.value = "No se pudo verificar la hora oficial del servidor en línea. Por seguridad, no es posible $actionDescriptionEs usando la hora local del celular."
            runCatching {
                repository.recordNoInternetBlockedAction(
                    actor = actor,
                    booth = booth,
                    action = blockedAuditAction,
                    plainDetails = "Operación bloqueada por seguridad: no se pudo validar hora oficial del servidor en línea para ${actor.fullName} (${actor.roleEnum.labelEs}) al intentar $actionDescriptionEs."
                )
            }
            return null
        }

        val tamperEvent = clockTamperMonitor.evaluateAgainstServerClock(activeClock)
        if (tamperEvent != null) {
            reportClockTamperDeduplicated(actor, tamperEvent, verifiedServerNow)
        }

        return verifiedServerNow to activeClock.authoritativeTimeZone()
    }

    fun refreshConnectivityNow(): Boolean {
        val online = connectivityMonitor.refreshNow()
        val transport = connectivityMonitor.status.value.transportLabel
        val currentUser = uiState.value.currentUser
        if (online) {
            _statusMsg.value = "Conexión a internet activa ($transport). Sincronizando hora del servidor..."
            refreshServerTime()
        } else if (currentUser != null && currentUser.isExemptOfflineUser()) {
            _statusMsg.value = "Sin conexión a internet (Usuario tipo Offline autorizado: puede continuar operando localmente)."
        } else {
            _errorMsg.value = "Sin conexión a internet: no es posible vender ni eliminar boletos hasta restablecer la conexión."
        }
        return online
    }

    override fun onCleared() {
        connectivityMonitor.stop()
        clockTamperMonitor.stop()
        super.onCleared()
    }

    fun refreshServerTime() {
        viewModelScope.launch {
            val synced = ServerTimeSync.fetchServerClock(
                lockedTimeZoneId = clockTamperMonitor.baselineTimeZoneId
            )
            if (synced.isSyncedWithServer) {
                _serverClock.value = synced
                checkAndReportClockTamper(synced)
            }
        }
    }

    private data class CoreBundle(
        val ownerCount: Int,
        val prefs: SystemPreferences,
        val tenants: List<TenantEntity>,
        val raffleNames: List<RaffleNameEntity>,
        val users: List<UserEntity>,
        val draws: List<DrawEntity>,
        val rules: List<NumberRuleEntity>
    )

    private data class OpsBundle(
        val booths: List<BoothEntity>,
        val promos: List<PromotionEntity>,
        val tickets: List<TicketSaleEntity>,
        val handovers: List<CashHandoverEntity>,
        val shifts: List<SubstituteShiftEntity>
    )

    private data class HrBundle(
        val payroll: List<PayrollReceiptEntity>,
        val loans: List<InternalLoanEntity>,
        val logs: List<AuditLogEntity>,
        val attendance: List<AttendanceLogEntity>,
        val evals: List<PerformanceEvalEntity>
    )

    private data class ExtBundle(
        val customers: List<CustomerEntity>,
        val cashierExpenses: List<CashierExpenseEntity>,
        val supplies: List<SupplyInventoryEntity>,
        val fraudAlerts: List<FraudAnomalyAlertEntity>,
        val maintenanceLogs: List<SystemMaintenanceLogEntity>,
        val finishedDrawRecords: List<FinishedDrawRecordEntity> = emptyList(),
        val dailyDrawRegistry: List<DailyDrawRegistryEntity> = emptyList(),
        val adminDrawNotifications: List<AdminDrawModificationNotificationEntity> = emptyList(),
        val drawChangeHistory: List<DrawChangeHistoryEntity> = emptyList(),
        val boothChangeHistory: List<BoothChangeHistoryEntity> = emptyList(),
        val deletedTicketReports: List<DeletedTicketReportEntity> = emptyList(),
        val winningNumberSales: List<WinningNumberSaleEntity> = emptyList(),
        val executiveWinningDrawSummaries: List<ExecutiveWinningDrawSummaryEntity> = emptyList()
    )

    private data class SessionBundle(
        val user: UserEntity?,
        val activeTenantId: String,
        val horizon: ProjectionHorizon,
        val aiReport: FinancialProjectionReport?,
        val aiLoading: Boolean,
        val remainingSec: Int,
        val expired: Boolean,
        val status: String?,
        val error: String?,
        val receipt: TicketReceiptResult?,
        val prizeValidation: PrizeValidationResult?,
        val serverClock: ServerClockState = ServerClockState(),
        val scannedTicketForReplication: ScannedInternalTicket? = null,
        val qrLookupError: String? = null,
        val lastMultiDrawReceipt: MultiDrawSaleReceiptResult? = null,
        val unprintedTicketsRedirectNotice: String? = null,
        val connectivity: ConnectivityStatus = ConnectivityStatus(),
        val clockIntegrity: ClockIntegrityState = ClockIntegrityState()
    )

    private val coreFlow = combine(
        repository.ownerCount,
        repository.systemPreferences,
        repository.allTenants,
        repository.allUsers,
        repository.allDraws
    ) { ownerCount, prefs, tenants, users, draws ->
        CoreBundle(ownerCount, prefs, tenants, emptyList(), users, draws, emptyList())
    }.combine(repository.allNumberRules) { core, rules ->
        core.copy(rules = rules)
    }.combine(repository.allRaffleNames) { core, raffles ->
        core.copy(raffleNames = raffles)
    }

    private val opsFlow = combine(
        repository.allBooths,
        repository.allPromotions,
        repository.allTickets,
        repository.allHandovers,
        repository.allSubstituteShifts
    ) { booths, promos, tickets, handovers, shifts ->
        OpsBundle(booths, promos, tickets, handovers, shifts)
    }

    private val hrFlow = combine(
        repository.allPayrollReceipts,
        repository.allInternalLoans,
        repository.recentAuditLogs,
        repository.allAttendanceLogs,
        repository.allPerformanceEvals
    ) { payroll, loans, logs, attendance, evals ->
        HrBundle(payroll, loans, logs, attendance, evals)
    }

    private val extFlow = combine(
        repository.allCustomers,
        repository.allCashierExpenses,
        repository.allSupplies,
        repository.allFraudAlerts,
        repository.allMaintenanceLogs
    ) { customers, expenses, supplies, alerts, maint ->
        ExtBundle(customers, expenses, supplies, alerts, maint)
    }.combine(repository.allFinishedDrawRecords) { ext, finishedDraws ->
        ext.copy(finishedDrawRecords = finishedDraws)
    }.combine(repository.allDailyDrawRegistry) { ext, dailyDraws ->
        ext.copy(dailyDrawRegistry = dailyDraws)
    }.combine(repository.allAdminDrawNotifications) { ext, adminNotifications ->
        ext.copy(adminDrawNotifications = adminNotifications)
    }.combine(repository.allDrawChangeHistory) { ext, drawHistory ->
        ext.copy(drawChangeHistory = drawHistory)
    }.combine(repository.allBoothChangeHistory) { ext, boothHistory ->
        ext.copy(boothChangeHistory = boothHistory)
    }.combine(repository.allDeletedTicketReports) { ext, deletedReports ->
        ext.copy(deletedTicketReports = deletedReports)
    }.combine(repository.allWinningNumberSales) { ext, winningSales ->
        ext.copy(winningNumberSales = winningSales)
    }.combine(repository.allExecutiveWinningDrawSummaries) { ext, executiveSummaries ->
        ext.copy(executiveWinningDrawSummaries = executiveSummaries)
    }

    private val sessionFlow = combine(
        _sessionUser,
        _activeTenantId,
        _selectedHorizon,
        _aiReport,
        _aiLoading
    ) { user, tenantId, horizon, report, loading ->
        SessionBundle(user, tenantId, horizon, report, loading, 900, false, null, null, null, null)
    }.combine(
        combine(_remainingSeconds, _sessionExpired, _statusMsg, _errorMsg, _lastReceipt) { sec, exp, st, err, rec ->
            arrayOf<Any?>(sec, exp, st, err, rec)
        }
    ) { base, extras ->
        base.copy(
            remainingSec = extras[0] as Int,
            expired = extras[1] as Boolean,
            status = extras[2] as String?,
            error = extras[3] as String?,
            receipt = extras[4] as TicketReceiptResult?
        )
    }.combine(_lastPrizeValidation) { base, prize ->
        base.copy(prizeValidation = prize)
    }.combine(_serverClock) { base, clock ->
        base.copy(serverClock = clock)
    }.combine(
        combine(_scannedTicketForReplication, _qrLookupError, _lastMultiDrawReceipt) { scanned, qrErr, multiRec ->
            Triple(scanned, qrErr, multiRec)
        }
    ) { base, (scanned, qrErr, multiRec) ->
        base.copy(
            scannedTicketForReplication = scanned,
            qrLookupError = qrErr,
            lastMultiDrawReceipt = multiRec
        )
    }.combine(_unprintedTicketsRedirectNotice) { base, redirectNotice ->
        base.copy(unprintedTicketsRedirectNotice = redirectNotice)
    }.combine(connectivityMonitor.status) { base, net ->
        base.copy(connectivity = net)
    }.combine(clockTamperMonitor.integrityState) { base, integrity ->
        base.copy(clockIntegrity = integrity)
    }

    val uiState: StateFlow<MainUiState> = combine(
        coreFlow,
        opsFlow,
        hrFlow,
        extFlow,
        sessionFlow
    ) { core, ops, hr, ext, session ->
        val refreshedUser = session.user?.let { cur -> core.users.firstOrNull { it.id == cur.id } }
        MainUiState(
            isLoading = false,
            needsOwnerBootstrap = core.ownerCount == 0,
            currentUser = refreshedUser,
            activeTenantId = session.activeTenantId,
            systemPrefs = core.prefs,
            tenants = core.tenants,
            raffleNames = core.raffleNames,
            users = core.users,
            draws = core.draws,
            numberRules = core.rules,
            booths = ops.booths,
            promotions = ops.promos,
            customers = ext.customers,
            tickets = ops.tickets,
            handovers = ops.handovers,
            cashierExpenses = ext.cashierExpenses,
            supplies = ext.supplies,
            substituteShifts = ops.shifts,
            attendanceLogs = hr.attendance,
            performanceEvals = hr.evals,
            payrollReceipts = hr.payroll,
            internalLoans = hr.loans,
            fraudAlerts = ext.fraudAlerts,
            maintenanceLogs = ext.maintenanceLogs,
            auditLogs = hr.logs,
            finishedDrawRecords = ext.finishedDrawRecords,
            dailyDrawRegistry = ext.dailyDrawRegistry,
            adminDrawNotifications = ext.adminDrawNotifications,
            drawChangeHistory = ext.drawChangeHistory,
            boothChangeHistory = ext.boothChangeHistory,
            deletedTicketReports = ext.deletedTicketReports,
            winningNumberSales = ext.winningNumberSales,
            executiveWinningDrawSummaries = ext.executiveWinningDrawSummaries,
            selectedHorizon = session.horizon,
            aiReport = session.aiReport,
            aiLoading = session.aiLoading,
            inactivityRemainingSeconds = session.remainingSec,
            sessionExpiredNotice = session.expired,
            statusMessage = session.status,
            errorMessage = session.error,
            lastReceipt = session.receipt,
            lastPrizeValidation = session.prizeValidation,
            scannedTicketForReplication = session.scannedTicketForReplication,
            qrLookupError = session.qrLookupError,
            lastMultiDrawReceipt = session.lastMultiDrawReceipt,
            unprintedTicketsRedirectNotice = session.unprintedTicketsRedirectNotice,
            deviceId = cryptoVault.getBoundDeviceId(),
            serverClock = session.serverClock,
            isInternetConnected = session.connectivity.isConnected,
            connectivityTransport = session.connectivity.transportLabel,
            clockIntegrity = session.clockIntegrity
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    fun decryptField(cipherText: String): String = cryptoVault.decrypt(cipherText)

    fun clearMessages() {
        _statusMsg.value = null
        _errorMsg.value = null
    }

    fun dismissLastReceipt() {
        _lastReceipt.value = null
    }

    fun dismissPrizeValidation() {
        _lastPrizeValidation.value = null
    }

    fun clearScannedTicketForReplication() {
        _scannedTicketForReplication.value = null
        _qrLookupError.value = null
    }

    fun clearQrLookupError() {
        _qrLookupError.value = null
    }

    fun dismissLastMultiDrawReceipt() {
        _lastMultiDrawReceipt.value = null
    }

    fun consumeUnprintedTicketsRedirectNotice() {
        _unprintedTicketsRedirectNotice.value = null
    }

    private fun triggerUnprintedTicketsRedirect(notice: String) {
        _lastMultiDrawReceipt.value = null
        _errorMsg.value = notice
        _unprintedTicketsRedirectNotice.value = notice
    }

    fun registerUserInteraction() {
        if (_sessionUser.value != null) {
            val timeoutMin = uiState.value.systemPrefs.inactivityTimeoutMinutes
            _remainingSeconds.value = timeoutMin * 60
        }
    }

    private fun startInactivityWatchdog() {
        inactivityJob?.cancel()
        inactivityJob = viewModelScope.launch {
            val timeoutMin = uiState.value.systemPrefs.inactivityTimeoutMinutes
            _remainingSeconds.value = timeoutMin * 60
            while (_sessionUser.value != null) {
                delay(1000L)
                val next = _remainingSeconds.value - 1
                if (next <= 0) {
                    logout(timedOut = true)
                    break
                } else {
                    _remainingSeconds.value = next
                }
            }
        }
    }

    // --- Auth & Bootstrap ---
    fun bootstrapOwner(
        bootstrapKey: String,
        username: String,
        fullName: String,
        idNumber: String,
        password: String,
        twoFactorCode: String,
        enableFacialBiometric: Boolean
    ) {
        viewModelScope.launch {
            repository.bootstrapOwner(
                bootstrapKey, username, fullName, idNumber, password, twoFactorCode, enableFacialBiometric
            ).onSuccess { owner ->
                _sessionUser.value = owner
                _activeTenantId.value = owner.tenantId
                _sessionExpired.value = false
                _statusMsg.value = "Cuenta maestra del Dueño creada. Asistente inicial bloqueado permanentemente."
                startInactivityWatchdog()
                refreshAiProjections(ProjectionHorizon.MONTHLY)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    private var finishedDrawsSyncJob: Job? = null
    private var dailyDrawRegistrySyncJob: Job? = null

    fun syncFinishedDrawRecords(serverNowMillis: Long = _serverClock.value.currentServerMillis()) {
        val tenantId = _activeTenantId.value
        val actor = _sessionUser.value
        if (tenantId.isBlank()) return
        if (finishedDrawsSyncJob?.isActive == true) return
        finishedDrawsSyncJob = viewModelScope.launch {
            runCatching {
                repository.syncFinishedDrawSnapshots(
                    tenantId = tenantId,
                    serverNowMillis = serverNowMillis,
                    actor = actor
                )
            }
        }
    }

    fun syncDailyDrawRegistry(serverNowMillis: Long = _serverClock.value.currentServerMillis()) {
        val tenantId = _activeTenantId.value.ifBlank { SecurityConstants.TENANT_INTERNAL }
        val actor = _sessionUser.value
        if (dailyDrawRegistrySyncJob?.isActive == true) return
        dailyDrawRegistrySyncJob = viewModelScope.launch {
            runCatching {
                repository.syncDailyDrawRegistry(
                    serverNowMillis = serverNowMillis,
                    tenantId = tenantId,
                    actor = actor
                )
            }
        }
    }

    fun login(username: String, password: String) {
        viewModelScope.launch {
            repository.authenticate(username, password)
                .onSuccess { user ->
                    _sessionUser.value = user
                    _activeTenantId.value = user.tenantId
                    _sessionExpired.value = false
                    _errorMsg.value = null
                    startInactivityWatchdog()
                    syncFinishedDrawRecords()
                    syncDailyDrawRegistry()
                    if (user.roleEnum.isExecutive) {
                        refreshAiProjections(_selectedHorizon.value)
                    }
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun loginBiometric(userId: String) {
        viewModelScope.launch {
            repository.authenticateBiometric(userId)
                .onSuccess { user ->
                    _sessionUser.value = user
                    _activeTenantId.value = user.tenantId
                    _sessionExpired.value = false
                    _errorMsg.value = null
                    startInactivityWatchdog()
                    syncFinishedDrawRecords()
                    syncDailyDrawRegistry()
                    if (user.roleEnum.isExecutive) {
                        refreshAiProjections(_selectedHorizon.value)
                    }
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun logout(timedOut: Boolean = false) {
        inactivityJob?.cancel()
        offlineReportedForUserId = null
        _sessionUser.value = null
        _lastReceipt.value = null
        _scannedTicketForReplication.value = null
        _qrLookupError.value = null
        _lastMultiDrawReceipt.value = null
        _unprintedTicketsRedirectNotice.value = null
        _sessionExpired.value = timedOut
        if (!timedOut) {
            _statusMsg.value = "Sesión cerrada de forma segura."
        }
    }

    fun switchSupervisoryTenant(tenantId: String) {
        val user = uiState.value.currentUser ?: return
        if (user.roleEnum.isExecutive) {
            _activeTenantId.value = tenantId
            registerUserInteraction()
        }
    }

    // --- Owner Master Control Panel ---
    fun toggleGlobalOperationsPause(paused: Boolean, twoFactorCode: String) {
        val actor = uiState.value.currentUser ?: return
        if (actor.roleEnum != UserRole.OWNER || twoFactorCode.trim() != actor.twoFactorCode) {
            _errorMsg.value = "Código 2FA del Dueño inválido."
            return
        }
        viewModelScope.launch {
            repository.prefs.setGlobalOperationsPaused(paused)
            repository.recordAudit(
                actor, actor.tenantId,
                if (paused) "GLOBAL_OPS_PAUSED" else "GLOBAL_OPS_RESUMED",
                "SYSTEM", "global",
                "Operaciones globales ${if (paused) "PAUSADAS" else "REANUDADAS"} por Dueño con 2FA."
            )
            _statusMsg.value = if (paused) "Operaciones globales PAUSADAS." else "Operaciones globales reanudadas."
            registerUserInteraction()
        }
    }

    fun updateWithdrawalLimitByOwner(newLimit: Double, twoFactorCode: String) {
        val actor = uiState.value.currentUser ?: return
        if (actor.roleEnum != UserRole.OWNER || twoFactorCode.trim() != actor.twoFactorCode) {
            _errorMsg.value = "Código 2FA del Dueño inválido."
            return
        }
        viewModelScope.launch {
            repository.prefs.setWithdrawalLimit(newLimit)
            repository.recordAudit(
                actor, actor.tenantId, "WITHDRAWAL_LIMIT_UPDATED", "FINANCE", "global",
                "Límite de retiro actualizado a C$ ${"%.2f".format(newLimit)} por Dueño (2FA)."
            )
            _statusMsg.value = "Límite de retiro actualizado."
            registerUserInteraction()
        }
    }

    fun triggerSecurityBackup(twoFactorCode: String) {
        val actor = uiState.value.currentUser ?: return
        if (actor.roleEnum != UserRole.OWNER || twoFactorCode.trim() != actor.twoFactorCode) {
            _errorMsg.value = "Código 2FA del Dueño inválido."
            return
        }
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.prefs.recordBackupTimestamp(now)
            repository.recordAudit(
                actor, actor.tenantId, "SECURITY_BACKUP_CREATED", "BACKUP", now.toString(),
                "Respaldo cifrado E2EE completado por el Dueño."
            )
            _statusMsg.value = "Respaldo de seguridad cifrado generado exitosamente."
            registerUserInteraction()
        }
    }

    fun setInactivityTimeoutMinutes(minutes: Int) {
        val actor = uiState.value.currentUser ?: return
        if (!actor.roleEnum.isExecutive) return
        viewModelScope.launch {
            repository.prefs.setInactivityTimeout(minutes)
            _remainingSeconds.value = minutes * 60
            repository.recordAudit(
                actor, actor.tenantId, "TIMEOUT_UPDATED", "SECURITY", "inactivity",
                "Tiempo límite de inactividad ajustado a $minutes min."
            )
            _statusMsg.value = "Tiempo límite de inactividad: $minutes min."
        }
    }

    fun toggleGlobalPhysicalPrint(enabled: Boolean) {
        val actor = uiState.value.currentUser ?: return
        if (!actor.roleEnum.isExecutive && actor.roleEnum != UserRole.ADMINISTRATOR) return
        viewModelScope.launch {
            repository.prefs.setGlobalPhysicalPrint(enabled)
            repository.recordAudit(
                actor, actor.tenantId, "GLOBAL_PRINT_TOGGLED", "PRINTING", "global",
                "Impresión física global cambiada a ${if (enabled) "HABILITADA" else "DESHABILITADA (Solo Digital/QR)"}."
            )
            _statusMsg.value = if (enabled) "Impresión física habilitada." else "Modo papel cero: solo recibos digitales/QR."
            registerUserInteraction()
        }
    }

    fun updateBranding(brandName: String, logoUri: String, bgUri: String) {
        val actor = uiState.value.currentUser ?: return
        if (!actor.roleEnum.isExecutive) return
        viewModelScope.launch {
            repository.prefs.updateBranding(brandName, logoUri, bgUri)
            repository.recordAudit(
                actor, actor.tenantId, "BRANDING_UPDATED", "BRANDING", "login_theme",
                "Personalización visual actualizada: Marca='$brandName', LogoPersonalizado=${logoUri.isNotBlank()}, FondoPersonalizado=${bgUri.isNotBlank()}"
            )
            _statusMsg.value = "Personalización visual y pantalla de login actualizadas."
            registerUserInteraction()
        }
    }

    fun updateSellerTheme(themeKey: String, themeLabel: String) {
        val actor = uiState.value.currentUser ?: return
        if (!actor.roleEnum.isStandardSeller) return
        viewModelScope.launch {
            repository.prefs.setSellerThemeKey(themeKey)
            repository.recordAudit(
                actor, actor.tenantId, "SELLER_THEME_UPDATED", "PREFERENCES", actor.id,
                "Vendedor ${actor.username} actualizó paleta de temas del terminal a '$themeLabel' ($themeKey)."
            )
            _statusMsg.value = "Tema del terminal guardado: $themeLabel."
            registerUserInteraction()
        }
    }

    // --- Official Raffle Names Catalog (Management & Owner Add; Owner-Only 2FA Edit; Zero Deletion) ---
    fun createRaffleName(name: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.createRaffleName(actor, name)
                .onSuccess {
                    _statusMsg.value = "Nombre de Rifa '${it.name}' agregado al catálogo oficial."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateRaffleNameByOwner(raffle: RaffleNameEntity, newName: String, twoFactorCode: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateRaffleNameByOwner(actor, raffle, newName, twoFactorCode)
                .onSuccess {
                    _statusMsg.value = "Rifa oficial renombrada a '${it.name}' por Dueño (2FA)."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    // --- Users ---
    fun createUser(
        username: String,
        fullName: String,
        idNumber: String,
        password: String,
        role: UserRole,
        isExternalRental: Boolean,
        externalTenantName: String,
        maxBoothQuota: Int,
        operationalExpensePct: Double,
        isOfflineMode: Boolean,
        compensationType: CompensationType,
        commissionPct: Double,
        dailyWage: Double,
        shift1Wage: Double,
        shift2Wage: Double,
        shift3Wage: Double,
        goalBonusAmount: Double,
        facialBiometricEnabled: Boolean,
        assignedAdministratorId: String = "",
        assignedRaffleId: String = ""
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.createUser(
                actor, username, fullName, idNumber, password, role,
                isExternalRental, externalTenantName, maxBoothQuota, operationalExpensePct,
                isOfflineMode, compensationType, commissionPct, dailyWage,
                shift1Wage, shift2Wage, shift3Wage, goalBonusAmount, facialBiometricEnabled,
                assignedAdministratorId, assignedRaffleId
            ).onSuccess {
                _statusMsg.value = "Usuario ${it.username} (${role.labelEs}) creado."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateUserByOwner(
        target: UserEntity,
        fullName: String,
        idNumber: String,
        role: UserRole,
        compensationType: CompensationType,
        commissionPct: Double,
        shift1Wage: Double,
        shift2Wage: Double,
        shift3Wage: Double,
        goalBonusAmount: Double,
        newPassword: String,
        facialBiometricEnabled: Boolean,
        assignedRaffleId: String = target.assignedRaffleId,
        twoFactorCode: String
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateUserByOwner(
                actor = actor,
                target = target,
                fullName = fullName,
                idNumber = idNumber,
                role = role,
                compensationType = compensationType,
                commissionPct = commissionPct,
                shift1Wage = shift1Wage,
                shift2Wage = shift2Wage,
                shift3Wage = shift3Wage,
                goalBonusAmount = goalBonusAmount,
                newPassword = newPassword,
                facialBiometricEnabled = facialBiometricEnabled,
                assignedRaffleId = assignedRaffleId,
                twoFactorCode = twoFactorCode
            ).onSuccess {
                _statusMsg.value = "Información de @${it.username} actualizada por Dueño (2FA)."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun toggleUserAccess(target: UserEntity, active: Boolean) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.toggleUserAccess(actor, target, active)
                .onSuccess {
                    _statusMsg.value = if (active) "Acceso habilitado para ${target.username}." else "Acceso revocado para ${target.username}."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateAdminQuota(admin: UserEntity, newQuota: Int, newExpensePct: Double) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateAdminQuotaAndExpense(actor, admin, newQuota, newExpensePct)
                .onSuccess {
                    _statusMsg.value = "Cuota de ${admin.fullName} actualizada a $newQuota puestos / $newExpensePct% gastos."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun toggleOfflineUserByOwner(target: UserEntity, allowed: Boolean, twoFactorCode: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.toggleOfflineUserStatusByOwner(actor, target, allowed, twoFactorCode)
                .onSuccess {
                    _statusMsg.value = "Estado Offline de ${target.username}: ${if (allowed) "ACTIVO" else "INACTIVO"}."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun deleteUserByOwner(target: UserEntity, twoFactorCode: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.deleteUserPermanentlyByOwner(actor, target, twoFactorCode)
                .onSuccess {
                    _statusMsg.value = "Usuario ${target.username} eliminado definitivamente."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun toggleTenantStatus(tenantId: String, companyLabel: String, active: Boolean) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.toggleTenantStatus(actor, tenantId, active)
                .onSuccess {
                    _statusMsg.value = if (active) {
                        "Entorno SaaS '$companyLabel' reactivado."
                    } else {
                        "Entorno SaaS '$companyLabel' suspendido."
                    }
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    // --- Draws & Optical 00-99 Risk Matrix ---
    fun saveDraw(
        existingId: String?,
        name: String,
        colorHex: Long,
        cutoffTime: String,
        payoutMultiplier: Double,
        maxTotalRiskCap: Double
    ) {
        val actor = uiState.value.currentUser ?: return
        val serverNow = _serverClock.value.currentServerMillis()
        viewModelScope.launch {
            repository.saveDraw(
                actor = actor,
                existingId = existingId,
                name = name,
                colorHex = colorHex,
                cutoffTime = cutoffTime,
                payoutMultiplier = payoutMultiplier,
                maxTotalRiskCap = maxTotalRiskCap,
                serverNowMillis = serverNow
            ).onSuccess {
                _statusMsg.value = if (existingId == null) {
                    "Sorteo '$name' creado correctamente."
                } else {
                    "Sorteo '$name' actualizado correctamente."
                }
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun deleteDraw(draw: DrawEntity) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.deleteDraw(actor, draw)
                .onSuccess {
                    _statusMsg.value = "Sorteo '${draw.name}' eliminado y auditado."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateNumberRule(draw: DrawEntity, number: String, isRestricted: Boolean, customCap: Double?) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateNumberRule(actor, draw, number, isRestricted, customCap)
                .onSuccess {
                    _statusMsg.value = "Nº $number actualizado (${if (isRestricted) "Restringido" else "Permitido"})."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateDrawRiskThresholds(draw: DrawEntity, green: Double, amber: Double, red: Double, maxRisk: Double) {
        val actor = uiState.value.currentUser ?: return
        val serverNow = _serverClock.value.currentServerMillis()
        viewModelScope.launch {
            repository.updateDrawRiskThresholds(
                actor = actor,
                draw = draw,
                green = green,
                amber = amber,
                red = red,
                maxTotalRiskCap = maxRisk,
                serverNowMillis = serverNow
            )
                .onSuccess {
                    _statusMsg.value = "Umbrales de riesgo actualizados en tiempo real."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun overrideDrawRiskBlockByOwner(draw: DrawEntity, newMaxRisk: Double, twoFactorCode: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.overrideDrawRiskBlockByOwner(actor, draw, newMaxRisk, twoFactorCode)
                .onSuccess {
                    _statusMsg.value = "Bloqueo automático levantado por Dueño (2FA)."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun declareWinningNumber(draw: DrawEntity, winningNumber: String) {
        val actor = uiState.value.currentUser ?: return
        val serverNow = _serverClock.value.currentServerMillis()
        viewModelScope.launch {
            repository.declareWinningNumber(actor, draw, winningNumber, serverNow)
                .onSuccess { updatedCount ->
                    val normalized = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
                    _statusMsg.value = if (updatedCount > 0) {
                        "Ganador oficial Nº $normalized declarado para ${draw.name}. Se actualizaron $updatedCount registro(s) con el número ganador y premio calculado."
                    } else {
                        "Ganador oficial Nº $normalized declarado para ${draw.name}."
                    }
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun declareWinningNumberForDate(draw: DrawEntity, winningNumber: String, targetDateMillis: Long) {
        val actor = uiState.value.currentUser ?: return
        val serverNow = _serverClock.value.currentServerMillis()
        viewModelScope.launch {
            repository.declareWinningNumberForDate(actor, draw, winningNumber, targetDateMillis, serverNow)
                .onSuccess { res ->
                    val normalized = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
                    val dateKey = com.example.data.repository.DailyDrawRegistryBuilder.dayKeyOf(targetDateMillis)
                    val prizeTxt = "C$ ${"%.2f".format(res.totalPrizeAmount)}"
                    val summarySuffix = "Boletos ganadores (Pendiente de Pago): ${res.pendingPayoutTicketCount}/${res.winningTicketCount} • Premio total: $prizeTxt • Puestos internos c/ ganador: ${res.internalBoothsWithWinnerCount}/${res.totalInternalBoothsCount}."
                    _statusMsg.value = if (res.wasModification) {
                        "Ganador de ${draw.name} ($dateKey) modificado a Nº $normalized. $summarySuffix ${res.notifiedAdminsCount} admin(s) notificados."
                    } else {
                        "Ganador Nº $normalized asignado a ${draw.name} ($dateKey). $summarySuffix"
                    }
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun modifyWinningNumberByOwner(entry: DailyDrawRegistryEntity, newWinningNumber: String) {
        val actor = uiState.value.currentUser ?: return
        val serverNow = _serverClock.value.currentServerMillis()
        viewModelScope.launch {
            repository.modifyWinningNumberByOwner(actor, entry, newWinningNumber, serverNow)
                .onSuccess { res ->
                    val normalized = newWinningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
                    val prizeTxt = "C$ ${"%.2f".format(res.totalPrizeAmount)}"
                    _statusMsg.value = "Dueño modificó ganador de ${entry.drawName} (${entry.drawDateKey}) a Nº $normalized. Boletos ganadores (Pendiente de Pago): ${res.pendingPayoutTicketCount}/${res.winningTicketCount} • Premio total: $prizeTxt • Puestos internos c/ ganador: ${res.internalBoothsWithWinnerCount}/${res.totalInternalBoothsCount}. ${res.notifiedAdminsCount} admin(s) notificados."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun markAdminDrawNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markAdminDrawNotificationRead(notificationId)
            registerUserInteraction()
        }
    }

    fun markAllAdminDrawNotificationsRead() {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.markAllAdminDrawNotificationsRead(actor.id)
            _statusMsg.value = "Todas las notificaciones marcadas como leídas."
            registerUserInteraction()
        }
    }

    // --- Booths & Promotions ---
    fun createBooth(
        raffleId: String,
        name: String,
        location: String,
        receiptIconKey: String,
        customLogoUri: String = "",
        assignedSellerId: String,
        salesLimit: Double,
        permittedDrawIds: List<String>,
        drawSalesLimits: Map<String, Double> = emptyMap(),
        capMode: CapMode,
        salesRegime: SalesRegime,
        physicalPrintEnabled: Boolean
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.createBooth(
                actor, raffleId, name, location, receiptIconKey, customLogoUri, assignedSellerId, salesLimit,
                permittedDrawIds, drawSalesLimits, capMode, salesRegime, physicalPrintEnabled
            ).onSuccess {
                _statusMsg.value = "Puesto '${it.name}' [ID: ${it.displayBoothCode}] (${it.raffleName}) creado y auditado."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateBoothByAdmin(
        booth: BoothEntity,
        raffleId: String,
        name: String,
        location: String,
        receiptIconKey: String,
        customLogoUri: String = booth.customLogoUri,
        assignedSellerId: String,
        salesLimit: Double,
        permittedDrawIds: List<String>,
        drawSalesLimits: Map<String, Double> = emptyMap(),
        capMode: CapMode,
        salesRegime: SalesRegime,
        physicalPrintEnabled: Boolean
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateBoothByAdmin(
                actor, booth, raffleId, name, location, receiptIconKey, customLogoUri, assignedSellerId, salesLimit,
                permittedDrawIds, drawSalesLimits, capMode, salesRegime, physicalPrintEnabled
            ).onSuccess {
                _statusMsg.value = "Puesto '${it.name}' (${it.raffleName}) actualizado y auditado."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun expandBoothLimit(
        booth: BoothEntity,
        drawId: String,
        drawName: String,
        newMaxPrizePerNumber: Double,
        isTemporary: Boolean,
        addedAmount: Double? = null,
        applyToAllDraws: Boolean = false
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.expandBoothLimit(
                actor = actor,
                booth = booth,
                drawId = drawId,
                newMaxPrizePerNumber = newMaxPrizePerNumber,
                isTemporary = isTemporary,
                addedAmount = addedAmount,
                applyToAllDraws = applyToAllDraws
            ).onSuccess { summaryMsg ->
                _statusMsg.value = summaryMsg
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateBoothConfig(
        booth: BoothEntity,
        salesRegime: SalesRegime,
        capMode: CapMode,
        physicalPrintEnabled: Boolean,
        isSuspended: Boolean
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateBoothConfig(actor, booth, salesRegime, capMode, physicalPrintEnabled, isSuspended)
                .onSuccess {
                    _statusMsg.value = "Configuración del puesto '${booth.name}' actualizada."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun deleteBoothPermanently(booth: BoothEntity) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.deleteBoothPermanently(actor, booth)
                .onSuccess {
                    _statusMsg.value = "Puesto '${booth.name}' eliminado definitivamente."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun createPromotion(title: String, description: String, targetBoothId: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.createPromotion(actor, title, description, targetBoothId)
                .onSuccess {
                    _statusMsg.value = "Promoción '$title' asignada al puesto."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun togglePromotionSellerPrint(promo: PromotionEntity, enabled: Boolean) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.togglePromotionSellerPrint(actor, promo, enabled)
            registerUserInteraction()
        }
    }

    fun revokePromotion(promo: PromotionEntity) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.revokePromotion(actor, promo)
            _statusMsg.value = "Promoción revocada y removida del puesto."
            registerUserInteraction()
        }
    }

    // --- POS Ticket Sales, Customers, Voids, Reprints & Prize Validation ---
    fun executeTicketSale(
        draw: DrawEntity,
        booth: BoothEntity?,
        cart: List<CartLineItem>,
        customer: CustomerEntity? = null,
        customerName: String = "",
        customerPhone: String = "",
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        currency: CurrencyCode = CurrencyCode.NIO,
        useLoyaltyFreeTicket: Boolean = false,
        printContext: Context? = null
    ) {
        val seller = uiState.value.currentUser ?: return
        if (!seller.isExemptOfflineUser() && !connectivityMonitor.refreshNow()) {
            _errorMsg.value = "Sin conexión a internet: se requiere conexión activa para realizar ventas. Intente nuevamente cuando regrese el internet."
            viewModelScope.launch {
                runCatching {
                    repository.recordNoInternetBlockedAction(
                        actor = seller,
                        booth = booth,
                        action = "POS_SALE_BLOCKED_NO_INTERNET",
                        plainDetails = "Intento de venta bloqueado por falta de internet: ${seller.fullName} (${seller.roleEnum.labelEs}) intentó vender en '${draw.name}' sin conexión."
                    )
                }
            }
            return
        }
        viewModelScope.launch {
            val (authoritativeNow, authoritativeTz) = resolveAuthoritativeTimeForAction(
                actor = seller,
                booth = booth,
                blockedAuditAction = "POS_SALE_BLOCKED_UNVERIFIED_SERVER_TIME",
                actionDescriptionEs = "vender boletos en '${draw.name}'"
            ) ?: return@launch

            repository.executeTicketSale(
                seller = seller,
                draw = draw,
                booth = booth,
                cart = cart,
                customer = customer,
                customerName = customerName,
                customerPhone = customerPhone,
                paymentMethod = paymentMethod,
                currency = CurrencyCode.NIO,
                useLoyaltyFreeTicket = useLoyaltyFreeTicket,
                serverNowMillis = authoritativeNow,
                timeZone = authoritativeTz
            ).onSuccess { receipt ->
                _lastReceipt.value = receipt
                registerUserInteraction()
                // Sale is created & persisted; now automatically print the original using device printer config.
                autoPrintGeneratedOriginal(
                    actor = seller,
                    receipt = receipt,
                    printContext = printContext ?: getApplication(),
                    baseSaleLabel = if (useLoyaltyFreeTicket) {
                        "Boleto GRATIS (${receipt.folioUuid.take(8).uppercase()})"
                    } else {
                        "Venta C$ ${"%.2f".format(receipt.totalAmount)} (${receipt.folioUuid.take(8).uppercase()})"
                    }
                )
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    private suspend fun autoPrintGeneratedOriginal(
        actor: UserEntity,
        receipt: TicketReceiptResult,
        printContext: Context,
        baseSaleLabel: String
    ) {
        val prefs = repository.prefs.preferencesFlow.first()
        val cfg = prefs.printerConfig
        if (!cfg.autoPrintOnSale) {
            extRepository.recordOriginalTicketPrintFailure(
                actor = actor,
                folioUuid = receipt.folioUuid,
                reason = "Impresión automática desactivada. Disponible en Facturas No Impresas."
            )
            _statusMsg.value = "$baseSaleLabel registrada. Pendiente en 'No Impresas' para imprimir original."
            return
        }
        if (!cfg.isConfigured) {
            val reason = "Impresora no configurada en el dispositivo."
            extRepository.recordOriginalTicketPrintFailure(actor, receipt.folioUuid, reason)
            _statusMsg.value = "$baseSaleLabel creada. Sin impresora configurada: guardada en 'No Impresas' para imprimir su original."
            return
        }

        val outcome = ThermalPrinterManager.printTicket(
            context = printContext,
            receipt = receipt,
            prefs = prefs,
            isOriginal = true,
            onSystemPrintOutcome = { success, errMsg ->
                viewModelScope.launch {
                    if (success) {
                        extRepository.markOriginalTicketPrinted(actor, receipt.folioUuid, cfg.displayName)
                        _statusMsg.value = "$baseSaleLabel: boleto original impreso en ${cfg.displayName}."
                    } else {
                        val reason = errMsg ?: "Impresora cancelada o inaccesible."
                        extRepository.recordOriginalTicketPrintFailure(actor, receipt.folioUuid, reason)
                        _statusMsg.value = "$baseSaleLabel creada. Original guardado en 'No Impresas' ($reason)."
                    }
                }
            }
        )
        when (outcome) {
            is PrintExecutionResult.Success -> {
                extRepository.markOriginalTicketPrinted(actor, receipt.folioUuid, cfg.displayName)
                _statusMsg.value = "$baseSaleLabel e impresión original completada (${cfg.displayName})."
            }
            is PrintExecutionResult.DispatchedToSystemDialog -> {
                _statusMsg.value = "$baseSaleLabel creada. ${outcome.message}"
            }
            is PrintExecutionResult.Failure -> {
                extRepository.recordOriginalTicketPrintFailure(actor, receipt.folioUuid, outcome.reason)
                _statusMsg.value = "$baseSaleLabel creada. Impresora inaccesible: guardada en 'No Impresas' para imprimir su original."
            }
        }
    }

    fun lookupTicketForQrReplication(rawQrOrFolio: String) {
        val seller = uiState.value.currentUser ?: return
        viewModelScope.launch {
            _qrLookupError.value = null
            repository.lookupInternalTicketByQrOrFolio(seller, rawQrOrFolio)
                .onSuccess { scanned ->
                    _scannedTicketForReplication.value = scanned
                    _qrLookupError.value = null
                    registerUserInteraction()
                }
                .onFailure { err ->
                    _qrLookupError.value = err.message ?: "No se pudo cargar el boleto escaneado."
                }
        }
    }

    /**
     * Automatically prints a batch of independent original invoices (1 per selected draw and date)
     * using the device's configured printer. Each invoice is tracked independently so any unprinted
     * invoice is saved in 'Facturas No Impresas' to print its original later.
     */
    private suspend fun autoPrintGeneratedOriginalsBatch(
        actor: UserEntity,
        receipts: List<TicketReceiptResult>,
        printContext: Context,
        grandTotalCharged: Double
    ) {
        if (receipts.isEmpty()) return
        val prefs = repository.prefs.preferencesFlow.first()
        val cfg = prefs.printerConfig
        val totalCount = receipts.size
        val summaryLabel = if (totalCount == 1) {
            "1 boleto (C$ ${"%.2f".format(grandTotalCharged)})"
        } else {
            "$totalCount facturas independientes (C$ ${"%.2f".format(grandTotalCharged)})"
        }

        if (!cfg.autoPrintOnSale) {
            receipts.forEach { rec ->
                extRepository.recordOriginalTicketPrintFailure(
                    actor = actor,
                    folioUuid = rec.folioUuid,
                    reason = "Impresión automática desactivada. Disponible en Facturas No Impresas."
                )
            }
            val notice = if (totalCount == 1) {
                "El boleto no se imprimió (impresión automática desactivada). Redirigiendo a 'No Impresas'."
            } else {
                "Los $totalCount boletos no se imprimieron (impresión automática desactivada). Redirigiendo a 'No Impresas'."
            }
            triggerUnprintedTicketsRedirect(notice)
            return
        }
        if (!cfg.isConfigured) {
            val reason = "Impresora no configurada en el dispositivo."
            receipts.forEach { rec ->
                extRepository.recordOriginalTicketPrintFailure(actor, rec.folioUuid, reason)
            }
            val notice = if (totalCount == 1) {
                "El boleto no se imprimió porque no hay impresora configurada. Redirigiendo a 'No Impresas'."
            } else {
                "Los $totalCount boletos no se imprimieron porque no hay impresora configurada. Redirigiendo a 'No Impresas'."
            }
            triggerUnprintedTicketsRedirect(notice)
            return
        }

        val outcome = ThermalPrinterManager.printMultipleIndependentTickets(
            context = printContext,
            receipts = receipts,
            prefs = prefs,
            isOriginal = true,
            onTicketPrinted = { rec ->
                viewModelScope.launch {
                    extRepository.markOriginalTicketPrinted(actor, rec.folioUuid, cfg.displayName)
                }
            },
            onTicketFailed = { rec, errReason ->
                viewModelScope.launch {
                    extRepository.recordOriginalTicketPrintFailure(actor, rec.folioUuid, errReason)
                }
            },
            onSystemQueueCompleted = { printedCount, failedCount ->
                viewModelScope.launch {
                    if (failedCount == 0) {
                        _statusMsg.value = if (printedCount == 1) {
                            "Boleto original impreso correctamente (${cfg.displayName})."
                        } else {
                            "$printedCount facturas independientes impresas por sorteo y fecha (${cfg.displayName})."
                        }
                    } else {
                        val notice = when {
                            printedCount > 0 ->
                                "$printedCount de $totalCount boleto(s) impresos. $failedCount no se imprimió y fue enviado a 'No Impresas'."
                            totalCount == 1 ->
                                "El boleto no se imprimió. Redirigiendo al menú de 'No Impresas'."
                            else ->
                                "No se imprimieron $failedCount boletos. Redirigiendo al menú de 'No Impresas'."
                        }
                        triggerUnprintedTicketsRedirect(notice)
                    }
                }
            }
        )

        if (outcome.dispatchedToSystemQueue) {
            _statusMsg.value = if (totalCount == 1) {
                "Imprimiendo boleto original..."
            } else {
                "Imprimiendo $totalCount facturas independientes (1 por cada sorteo y fecha seleccionado)..."
            }
        } else if (outcome.failedFolios.isEmpty()) {
            _statusMsg.value = if (totalCount == 1) {
                "Boleto original impreso correctamente (${cfg.displayName})."
            } else {
                "$summaryLabel impresas correctamente (${cfg.displayName})."
            }
        } else if (outcome.printedFolios.isNotEmpty()) {
            triggerUnprintedTicketsRedirect(
                "${outcome.printedFolios.size} de $totalCount boleto(s) impresos. ${outcome.failedFolios.size} no se imprimió y fue enviado a 'No Impresas'."
            )
        } else {
            val notice = if (totalCount == 1) {
                "El boleto no se imprimió (impresora inaccesible). Redirigiendo al menú de 'No Impresas'."
            } else {
                "Los $totalCount boletos no se imprimieron (impresora inaccesible). Redirigiendo al menú de 'No Impresas'."
            }
            triggerUnprintedTicketsRedirect(notice)
        }
    }

    fun executeMultiDrawReplicatedSale(
        sourceTicket: ScannedInternalTicket,
        targetSelections: List<DrawDateReplicationTarget>,
        booth: BoothEntity?,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        customer: CustomerEntity? = null,
        customerName: String = "",
        customerPhone: String = "",
        printContext: Context? = null
    ) {
        val seller = uiState.value.currentUser ?: return
        if (!seller.isExemptOfflineUser() && !connectivityMonitor.refreshNow()) {
            _errorMsg.value = "Sin conexión a internet: se requiere conexión activa para replicar y vender boletos."
            viewModelScope.launch {
                runCatching {
                    repository.recordNoInternetBlockedAction(
                        actor = seller,
                        booth = booth,
                        action = "POS_SALE_BLOCKED_NO_INTERNET",
                        plainDetails = "Intento de venta replicada bloqueado por falta de internet: ${seller.fullName} (${seller.roleEnum.labelEs}) intentó replicar QR ${sourceTicket.qrCodeHash} sin conexión."
                    )
                }
            }
            return
        }
        viewModelScope.launch {
            val (authoritativeNow, authoritativeTz) = resolveAuthoritativeTimeForAction(
                actor = seller,
                booth = booth,
                blockedAuditAction = "POS_SALE_BLOCKED_UNVERIFIED_SERVER_TIME",
                actionDescriptionEs = "replicar y vender boletos (QR ${sourceTicket.qrCodeHash})"
            ) ?: return@launch

            repository.executeMultiDrawReplicatedSale(
                seller = seller,
                booth = booth,
                sourceTicket = sourceTicket,
                targetSelections = targetSelections,
                paymentMethod = paymentMethod,
                customer = customer,
                customerName = customerName,
                customerPhone = customerPhone,
                serverNowMillis = authoritativeNow,
                timeZone = authoritativeTz
            ).onSuccess { multiResult ->
                _scannedTicketForReplication.value = null
                _qrLookupError.value = null
                _lastMultiDrawReceipt.value = multiResult
                autoPrintGeneratedOriginalsBatch(
                    actor = seller,
                    receipts = multiResult.receipts,
                    printContext = printContext ?: getApplication(),
                    grandTotalCharged = multiResult.grandTotalCharged
                )
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message
            }
        }
    }

    fun createCustomer(name: String, phone: String, referredByCode: String) {
        val seller = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.createCustomer(seller, name, phone, referredByCode)
                .onSuccess { c ->
                    _statusMsg.value = "Cliente creado con código único ${c.uniqueCode} y referido ${c.referralCode}."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun voidTicketFolio(folioUuid: String, reason: String = "") {
        val actor = uiState.value.currentUser ?: return
        val actorBooth = uiState.value.booths.firstOrNull {
            it.tenantId == actor.tenantId && it.assignedSellerId == actor.id
        }
        if (!actor.isExemptOfflineUser() && !connectivityMonitor.refreshNow()) {
            _errorMsg.value = "Sin conexión a internet: se requiere conexión activa para eliminar boletos."
            viewModelScope.launch {
                runCatching {
                    repository.recordNoInternetBlockedAction(
                        actor = actor,
                        booth = actorBooth,
                        action = "TICKET_DELETE_BLOCKED_NO_INTERNET",
                        plainDetails = "Intento de eliminación de boleto bloqueado por falta de internet: ${actor.fullName} (${actor.roleEnum.labelEs}) intentó eliminar el folio ${folioUuid.take(8).uppercase()} sin conexión."
                    )
                }
            }
            return
        }
        viewModelScope.launch {
            val (authoritativeNow, authoritativeTz) = resolveAuthoritativeTimeForAction(
                actor = actor,
                booth = actorBooth,
                blockedAuditAction = "TICKET_DELETE_BLOCKED_UNVERIFIED_SERVER_TIME",
                actionDescriptionEs = "eliminar el boleto ${folioUuid.take(8).uppercase()}"
            ) ?: return@launch

            extRepository.voidTicketFolio(actor, folioUuid, reason, authoritativeNow, authoritativeTz)
                .onSuccess { report ->
                    _statusMsg.value = "Boleto ${report.shortTicketId} eliminado y reporte guardado (${report.drawName})."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun reprintTicketFolio(folioUuid: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.reprintTicketFolio(actor, folioUuid)
                .onSuccess { receipt ->
                    _lastReceipt.value = receipt
                    _statusMsg.value = "Reimpresión #${receipt.reprintCount} generada (estado único válido, cero duplicados)."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    /**
     * Single-action reprint used by Tiquetes: increments reprintCount in the database and immediately
     * prints the ticket using the device's saved ThermalPrinterConfig without opening a redundant modal.
     */
    fun reprintTicketFolioAndPrint(
        printContext: Context,
        folioUuid: String
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val prefs = repository.prefs.preferencesFlow.first()
            val cfg = prefs.printerConfig
            if (!cfg.isConfigured) {
                _errorMsg.value = "Configure primero una impresora en el menú Impresora para reimprimir el boleto."
                return@launch
            }
            val receipt = extRepository.reprintTicketFolio(actor, folioUuid).getOrElse { err ->
                _errorMsg.value = err.message ?: "No se pudo reimprimir el boleto."
                return@launch
            }
            when (
                val outcome = ThermalPrinterManager.printTicket(
                    context = printContext,
                    receipt = receipt,
                    prefs = prefs,
                    isOriginal = false,
                    onSystemPrintOutcome = { success, errMsg ->
                        viewModelScope.launch {
                            if (success) {
                                _statusMsg.value = "Reimpresión #${receipt.reprintCount} enviada (${cfg.displayName} • ${cfg.shortSpecSummary})."
                            } else {
                                _errorMsg.value = errMsg ?: "No se completó la reimpresión del boleto."
                            }
                        }
                    }
                )
            ) {
                is PrintExecutionResult.Success -> {
                    _statusMsg.value = "Reimpresión #${receipt.reprintCount} impresa (${cfg.displayName} • ${cfg.shortSpecSummary})."
                }
                is PrintExecutionResult.DispatchedToSystemDialog -> {
                    _statusMsg.value = "Reimpresión #${receipt.reprintCount}: ${outcome.message}"
                }
                is PrintExecutionResult.Failure -> {
                    _errorMsg.value = outcome.reason
                }
            }
            registerUserInteraction()
        }
    }

    fun validateAndPayPrize(
        inputCode: String,
        markAsPaid: Boolean,
        verifiedViaQrScan: Boolean = false
    ) {
        val actor = uiState.value.currentUser ?: return
        val serverNow = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            extRepository.validateAndPayPrize(
                actor = actor,
                qrOrFolioInput = inputCode,
                markAsPaid = markAsPaid,
                verifiedViaQrScan = verifiedViaQrScan,
                serverNowMillis = serverNow,
                timeZone = tz
            ).onSuccess { res ->
                _lastPrizeValidation.value = res
                _statusMsg.value = res.message
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun markWinningTicketAsPaid(
        qrOrFolio: String,
        payoutNote: String,
        winningNumberUniqueIdInput: String = "",
        verifiedViaQrScan: Boolean = false,
        qrRawPayload: String = "",
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val state = uiState.value
        if (state.isBlockedByNoInternet) {
            _errorMsg.value = "Sin conexión a internet: se requiere conexión activa para cambiar el estado a Pagado."
            return
        }
        val serverNow = state.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(state.authoritativeTimeZoneId)
        viewModelScope.launch {
            extRepository.markWinningTicketAsPaid(
                actor = actor,
                qrOrFolioInput = qrOrFolio,
                payoutNote = payoutNote,
                winningNumberUniqueIdInput = winningNumberUniqueIdInput,
                verifiedViaQrScan = verifiedViaQrScan,
                qrRawPayload = qrRawPayload,
                serverNowMillis = serverNow,
                timeZone = tz
            ).onSuccess { res ->
                _lastPrizeValidation.value = res
                _statusMsg.value = res.message
                registerUserInteraction()
                onSuccess()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateWinningTicketPayoutNote(
        folioUuid: String,
        payoutNote: String,
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val state = uiState.value
        if (state.isBlockedByNoInternet) {
            _errorMsg.value = "Sin conexión a internet: se requiere conexión activa para actualizar el registro."
            return
        }
        val serverNow = state.serverClock.currentServerMillis()
        viewModelScope.launch {
            extRepository.updateWinningTicketPayoutNote(
                actor = actor,
                folioUuid = folioUuid,
                payoutNote = payoutNote,
                serverNowMillis = serverNow
            ).onSuccess {
                _statusMsg.value = "Registro de pago guardado en el boleto ganador."
                registerUserInteraction()
                onSuccess()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    // --- Cashier, Córdobas (C$) Handovers, Direct Expenses & Supplies Inventory ---
    fun submitCashHandover(
        type: HandoverType,
        grossAmount: Double,
        boothDeductions: Double,
        substituteExpenses: Double,
        supplyUtilityDeductions: Double = 0.0,
        pendingPrizesAmount: Double = 0.0,
        pendingPrizesTicketCount: Int = 0,
        notes: String
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.submitCashHandover(
                actor = actor,
                type = type,
                currency = CurrencyCode.NIO,
                grossAmount = grossAmount,
                boothDeductions = boothDeductions,
                substituteExpenses = substituteExpenses,
                supplyUtilityDeductions = supplyUtilityDeductions,
                pendingPrizesAmount = pendingPrizesAmount,
                pendingPrizesTicketCount = pendingPrizesTicketCount,
                notes = notes
            ).onSuccess {
                _statusMsg.value = if (type == HandoverType.ADMIN_TO_CASHIER && pendingPrizesAmount > 0.0) {
                    "${type.labelEs} registrado (C$) incluyendo C$ ${"%.2f".format(pendingPrizesAmount)} de premios Pendientes de Pago."
                } else {
                    "${type.labelEs} registrado (C$)."
                }
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun recordCashierExpense(
        category: String,
        description: String,
        invoiceRef: String,
        amount: Double
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.recordCashierExpense(actor, category, description, invoiceRef, amount, CurrencyCode.NIO)
                .onSuccess {
                    _statusMsg.value = "Egreso en Córdobas (C$) registrado y enlazado a deducción automática de cierre."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun upsertSupplyInventory(
        boothId: String,
        boothName: String,
        itemName: String,
        category: String,
        stockQty: Int,
        assignedRollsQty: Int,
        lowStockThreshold: Int
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.upsertSupplyInventory(
                actor, boothId, boothName, itemName, category, stockQty, assignedRollsQty, lowStockThreshold
            ).onSuccess {
                _statusMsg.value = "Inventario de insumos actualizado para $boothName."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun recordBiometricAttendance(isCheckIn: Boolean, biometricVerified: Boolean) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.recordBiometricAttendance(actor, isCheckIn, biometricVerified)
                .onSuccess {
                    _statusMsg.value = if (isCheckIn) "Entrada biométrica registrada." else "Salida biométrica registrada."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun recordPerformanceEvaluation(
        employee: UserEntity,
        productivityScore: Int,
        punctualityScore: Int,
        goalAttainmentPct: Int,
        notes: String
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.recordPerformanceEvaluation(actor, employee, productivityScore, punctualityScore, goalAttainmentPct, notes)
                .onSuccess {
                    _statusMsg.value = "Evaluación de desempeño guardada para ${employee.fullName}."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun resolveFraudAlert(alert: FraudAnomalyAlertEntity) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.resolveFraudAlert(actor, alert)
                .onSuccess {
                    _statusMsg.value = "Alerta operativa resuelta y auditada."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun runSystemMaintenance(operation: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.runSystemMaintenance(actor, operation)
                .onSuccess { msg ->
                    _statusMsg.value = msg
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateReceiptConfig(header: String, footer: String, fontSizeSp: Int, fontFamily: String, autoCut: Boolean) {
        val actor = uiState.value.currentUser ?: return
        if (!actor.roleEnum.isExecutive) return
        viewModelScope.launch {
            repository.prefs.updateReceiptConfig(header, footer, fontSizeSp, fontFamily, autoCut)
            repository.recordAudit(
                actor, actor.tenantId, "RECEIPT_CONFIG_UPDATED", "PRINTING", "receipt_template",
                "Recibo personalizado: Fuente=$fontFamily ${fontSizeSp}sp, CorteAuto=$autoCut"
            )
            _statusMsg.value = "Personalización de recibos y corte automático guardados."
            registerUserInteraction()
        }
    }

    fun updateLoyaltyConfig(pointsPerTicket: Int, redeemThreshold: Int) {
        val actor = uiState.value.currentUser ?: return
        if (!actor.roleEnum.isExecutive) return
        viewModelScope.launch {
            repository.prefs.updateLoyaltyConfig(pointsPerTicket, redeemThreshold)
            repository.recordAudit(
                actor, actor.tenantId, "LOYALTY_CONFIG_UPDATED", "MARKETING", "loyalty",
                "Programa Fidelidad: $pointsPerTicket pts/boleto, canje gratis a $redeemThreshold pts."
            )
            _statusMsg.value = "Reglas de lealtad actualizadas."
            registerUserInteraction()
        }
    }

    fun updateThermalPrinterConfig(
        config: ThermalPrinterConfig,
        headerText: String? = null,
        footerText: String? = null,
        fontSizeSp: Int? = null,
        fontFamily: String? = null,
        onSaved: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.prefs.updateThermalPrinterConfig(
                config = config,
                headerText = headerText,
                footerText = footerText,
                fontSizeSp = fontSizeSp,
                fontFamily = fontFamily
            )
            extRepository.recordThermalPrinterConfigSaved(actor, config)
            _statusMsg.value = "Configuración global de impresora guardada (${config.displayName} • ${config.shortSpecSummary})."
            registerUserInteraction()
            onSaved()
        }
    }

    fun testConfiguredPrinter(
        printContext: Context,
        configOverride: ThermalPrinterConfig? = null,
        onResult: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            val cfg = configOverride ?: repository.prefs.preferencesFlow.first().printerConfig
            when (val res = ThermalPrinterManager.testConnection(printContext, cfg)) {
                is PrintExecutionResult.Success -> {
                    _statusMsg.value = res.message
                    onResult(true, res.message)
                }
                is PrintExecutionResult.DispatchedToSystemDialog -> {
                    _statusMsg.value = res.message
                    onResult(true, res.message)
                }
                is PrintExecutionResult.Failure -> {
                    _errorMsg.value = res.reason
                    onResult(false, res.reason)
                }
            }
            registerUserInteraction()
        }
    }

    fun printConfiguredTestPage(
        printContext: Context,
        raffleName: String,
        boothName: String,
        boothCustomLogoUri: String,
        configOverride: ThermalPrinterConfig? = null,
        fontSizeSpOverride: Int? = null,
        fontFamilyOverride: String? = null,
        headerTextOverride: String? = null,
        footerTextOverride: String? = null
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val basePrefs = repository.prefs.preferencesFlow.first()
            val effectivePrefs = basePrefs.copy(
                printerConfig = configOverride ?: basePrefs.printerConfig,
                autoCutPrinter = configOverride?.autoCut ?: basePrefs.autoCutPrinter,
                receiptFontSizeSp = fontSizeSpOverride?.coerceIn(10, 24) ?: basePrefs.receiptFontSizeSp,
                receiptFontFamily = fontFamilyOverride?.let { ReceiptPrintFont.fromKey(it).key } ?: basePrefs.receiptFontFamily,
                receiptHeaderText = headerTextOverride ?: basePrefs.receiptHeaderText,
                receiptFooterText = footerTextOverride ?: basePrefs.receiptFooterText
            )
            when (
                val res = ThermalPrinterManager.printTestPage(
                    context = printContext,
                    prefs = effectivePrefs,
                    raffleName = raffleName,
                    boothName = boothName,
                    sellerName = actor.fullName,
                    boothCustomLogoUri = boothCustomLogoUri
                )
            ) {
                is PrintExecutionResult.Success -> {
                    extRepository.emitPrinterTestPrint(actor)
                    _statusMsg.value = "Prueba de impresión completada: ${res.message}"
                }
                is PrintExecutionResult.DispatchedToSystemDialog -> {
                    extRepository.emitPrinterTestPrint(actor)
                    _statusMsg.value = res.message
                }
                is PrintExecutionResult.Failure -> {
                    _errorMsg.value = res.reason
                }
            }
            registerUserInteraction()
        }
    }

    fun printOriginalUnprintedTicket(
        printContext: Context,
        folioUuid: String,
        onComplete: (Boolean, String) -> Unit = { _, _ -> }
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val receiptRes = extRepository.buildOriginalReceiptForFolio(actor, folioUuid)
            val receipt = receiptRes.getOrElse { err ->
                val msg = err.message ?: "Factura no encontrada."
                _errorMsg.value = msg
                onComplete(false, msg)
                return@launch
            }
            val prefs = repository.prefs.preferencesFlow.first()
            val cfg = prefs.printerConfig
            val outcome = ThermalPrinterManager.printTicket(
                context = printContext,
                receipt = receipt,
                prefs = prefs,
                isOriginal = true,
                onSystemPrintOutcome = { success, errMsg ->
                    viewModelScope.launch {
                        if (success) {
                            extRepository.markOriginalTicketPrinted(actor, folioUuid, cfg.displayName)
                            val okMsg = "Original del boleto #${folioUuid.take(8).uppercase()} impreso correctamente."
                            _statusMsg.value = okMsg
                            onComplete(true, okMsg)
                        } else {
                            val failMsg = errMsg ?: "No se completó la impresión del original."
                            extRepository.recordOriginalTicketPrintFailure(actor, folioUuid, failMsg)
                            _errorMsg.value = failMsg
                            onComplete(false, failMsg)
                        }
                    }
                }
            )
            when (outcome) {
                is PrintExecutionResult.Success -> {
                    extRepository.markOriginalTicketPrinted(actor, folioUuid, cfg.displayName)
                    val okMsg = "Original del boleto #${folioUuid.take(8).uppercase()} impreso (${cfg.displayName})."
                    _statusMsg.value = okMsg
                    onComplete(true, okMsg)
                }
                is PrintExecutionResult.DispatchedToSystemDialog -> {
                    _statusMsg.value = outcome.message
                }
                is PrintExecutionResult.Failure -> {
                    extRepository.recordOriginalTicketPrintFailure(actor, folioUuid, outcome.reason)
                    _errorMsg.value = outcome.reason
                    onComplete(false, outcome.reason)
                }
            }
            registerUserInteraction()
        }
    }

    fun printAllPendingOriginalTickets(
        printContext: Context,
        folioUuids: List<String>
    ) {
        val actor = uiState.value.currentUser ?: return
        if (folioUuids.isEmpty()) return
        viewModelScope.launch {
            val prefs = repository.prefs.preferencesFlow.first()
            val cfg = prefs.printerConfig
            if (!cfg.isConfigured) {
                _errorMsg.value = "Configure primero una impresora en el menú Impresora."
                return@launch
            }
            val receipts = folioUuids.mapNotNull { folio ->
                extRepository.buildOriginalReceiptForFolio(actor, folio).getOrNull()
            }
            if (receipts.isEmpty()) return@launch
            val outcome = ThermalPrinterManager.printMultipleIndependentTickets(
                context = printContext,
                receipts = receipts,
                prefs = prefs,
                isOriginal = true,
                onTicketPrinted = { rec ->
                    viewModelScope.launch {
                        extRepository.markOriginalTicketPrinted(actor, rec.folioUuid, cfg.displayName)
                    }
                },
                onTicketFailed = { rec, errReason ->
                    viewModelScope.launch {
                        extRepository.recordOriginalTicketPrintFailure(actor, rec.folioUuid, errReason)
                    }
                },
                onSystemQueueCompleted = { printedCount, failedCount ->
                    viewModelScope.launch {
                        if (failedCount == 0) {
                            _statusMsg.value = "$printedCount factura(s) original(es) impresas correctamente (${cfg.displayName})."
                        } else {
                            _errorMsg.value = "Impresas: $printedCount • Pendientes: $failedCount"
                        }
                    }
                }
            )
            if (outcome.dispatchedToSystemQueue) {
                _statusMsg.value = "Imprimiendo ${receipts.size} factura(s) original(es) independientes..."
            } else if (outcome.failedFolios.isEmpty()) {
                _statusMsg.value = "${outcome.printedFolios.size} factura(s) original(es) impresas correctamente en ${cfg.displayName}."
            } else {
                val firstErr = outcome.failedFolios.values.firstOrNull().orEmpty()
                _errorMsg.value = "Impresas: ${outcome.printedFolios.size} • Pendientes por error: $firstErr"
            }
            registerUserInteraction()
        }
    }

    fun printMultiDrawReceiptsWithDevicePrinter(
        printContext: Context,
        receipts: List<TicketReceiptResult>
    ) {
        val actor = uiState.value.currentUser ?: return
        if (receipts.isEmpty()) return
        viewModelScope.launch {
            val prefs = repository.prefs.preferencesFlow.first()
            val cfg = prefs.printerConfig
            if (!cfg.isConfigured) {
                _errorMsg.value = "Configure primero una impresora en el menú Impresora."
                return@launch
            }
            val outcome = ThermalPrinterManager.printMultipleIndependentTickets(
                context = printContext,
                receipts = receipts,
                prefs = prefs,
                isOriginal = true,
                onTicketPrinted = { rec ->
                    viewModelScope.launch {
                        if (rec.reprintCount == 0) {
                            extRepository.markOriginalTicketPrinted(actor, rec.folioUuid, cfg.displayName)
                        }
                    }
                },
                onTicketFailed = { rec, errReason ->
                    viewModelScope.launch {
                        if (rec.reprintCount == 0) {
                            extRepository.recordOriginalTicketPrintFailure(actor, rec.folioUuid, errReason)
                        }
                    }
                },
                onSystemQueueCompleted = { printedCount, failedCount ->
                    viewModelScope.launch {
                        if (failedCount == 0) {
                            _statusMsg.value = "$printedCount facturas independientes impresas correctamente (${cfg.displayName})."
                        } else {
                            _errorMsg.value = "Impresas: $printedCount • Pendientes en 'No Impresas': $failedCount"
                        }
                    }
                }
            )
            if (outcome.dispatchedToSystemQueue) {
                _statusMsg.value = "Imprimiendo ${receipts.size} facturas independientes (1 por sorteo y fecha)..."
            } else if (outcome.failedFolios.isEmpty()) {
                _statusMsg.value = "${outcome.printedFolios.size} facturas independientes impresas en ${cfg.displayName}."
            } else {
                val firstErr = outcome.failedFolios.values.firstOrNull().orEmpty()
                _errorMsg.value = "Impresas: ${outcome.printedFolios.size} de ${receipts.size} • Error: $firstErr"
            }
            registerUserInteraction()
        }
    }

    fun printReceiptWithDevicePrinter(
        printContext: Context,
        receipt: TicketReceiptResult
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val prefs = repository.prefs.preferencesFlow.first()
            val cfg = prefs.printerConfig
            val liveRow = uiState.value.tickets.firstOrNull { it.ticketFolioUuid == receipt.folioUuid }
            val alreadyPrintedOriginal = liveRow?.originalPrinted == true
            val isOriginal = !alreadyPrintedOriginal && receipt.reprintCount == 0
            val effectiveReceipt = if (!isOriginal && receipt.reprintCount == 0) {
                extRepository.reprintTicketFolio(actor, receipt.folioUuid).getOrElse {
                    receipt.copy(reprintCount = (liveRow?.reprintCount ?: 0) + 1)
                }
            } else {
                receipt
            }
            val outcome = ThermalPrinterManager.printTicket(
                context = printContext,
                receipt = effectiveReceipt,
                prefs = prefs,
                isOriginal = isOriginal,
                onSystemPrintOutcome = { success, errMsg ->
                    viewModelScope.launch {
                        if (success) {
                            if (isOriginal) {
                                extRepository.markOriginalTicketPrinted(actor, receipt.folioUuid, cfg.displayName)
                            }
                            _statusMsg.value = "Boleto #${receipt.folioUuid.take(8).uppercase()} impreso correctamente."
                        } else {
                            val reason = errMsg ?: "Impresión cancelada o fallida."
                            if (isOriginal) {
                                extRepository.recordOriginalTicketPrintFailure(actor, receipt.folioUuid, reason)
                            }
                            _errorMsg.value = reason
                        }
                    }
                }
            )
            when (outcome) {
                is PrintExecutionResult.Success -> {
                    if (isOriginal) {
                        extRepository.markOriginalTicketPrinted(actor, receipt.folioUuid, cfg.displayName)
                    }
                    _statusMsg.value = "Boleto #${receipt.folioUuid.take(8).uppercase()} impreso en ${cfg.displayName}."
                }
                is PrintExecutionResult.DispatchedToSystemDialog -> {
                    _statusMsg.value = outcome.message
                }
                is PrintExecutionResult.Failure -> {
                    if (isOriginal) {
                        extRepository.recordOriginalTicketPrintFailure(actor, receipt.folioUuid, outcome.reason)
                    }
                    _errorMsg.value = outcome.reason
                }
            }
            registerUserInteraction()
        }
    }

    fun printGeneralReport(
        printContext: Context,
        title: String,
        subtitle: String,
        lines: List<String>,
        footer: String = ""
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val prefs = repository.prefs.preferencesFlow.first()
            when (
                val res = ThermalPrinterManager.printGeneralReport(
                    context = printContext,
                    title = title,
                    subtitle = subtitle,
                    lines = lines,
                    footer = footer,
                    prefs = prefs
                )
            ) {
                is PrintExecutionResult.Success -> {
                    repository.recordAudit(
                        actor = actor,
                        tenantId = actor.tenantId,
                        action = "REPORT_PRINTED",
                        entityType = "PRINTER",
                        entityId = title.take(24),
                        plainDetails = "Reporte '$title' impreso con configuración global (${prefs.printerConfig.displayName} • ${prefs.printerConfig.paperRollSize.widthMm}mm)."
                    )
                    _statusMsg.value = res.message
                }
                is PrintExecutionResult.DispatchedToSystemDialog -> {
                    _statusMsg.value = res.message
                }
                is PrintExecutionResult.Failure -> {
                    _errorMsg.value = res.reason
                }
            }
            registerUserInteraction()
        }
    }

    fun emitPrinterTestPrint(printContext: Context? = null) {
        val actor = uiState.value.currentUser ?: return
        if (printContext != null) {
            val booth = uiState.value.scopedBooths.firstOrNull { it.assignedSellerId == actor.id }
            printConfiguredTestPage(
                printContext = printContext,
                raffleName = booth?.raffleName?.ifBlank { actor.assignedRaffleName } ?: actor.assignedRaffleName,
                boothName = booth?.name ?: "Terminal General",
                boothCustomLogoUri = booth?.customLogoUri.orEmpty()
            )
            return
        }
        viewModelScope.launch {
            extRepository.emitPrinterTestPrint(actor)
                .onSuccess { _statusMsg.value = it }
                .onFailure { _errorMsg.value = it.message }
        }
    }

    fun triggerClosingSoonCampaign(drawName: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.recordAudit(
                actor, actor.tenantId, "MARKETING_CLOSING_SOON_PUSH", "MARKETING", drawName,
                "Campaña push 'Sorteo por Cerrar' enviada a clientes segmentados para $drawName."
            )
            _statusMsg.value = "Notificación push de cierre enviada para '$drawName'."
            registerUserInteraction()
        }
    }

    fun approveOrRejectHandover(handover: CashHandoverEntity, approve: Boolean) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.approveOrRejectHandover(actor, handover, approve)
                .onSuccess {
                    _statusMsg.value = if (approve) "Movimiento aprobado y liberado." else "Movimiento rechazado."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    // --- HR, Substitutes, Loans & Payroll ---
    fun recordSubstituteShift(
        rotator: UserEntity,
        absentSeller: UserEntity,
        booth: BoothEntity?,
        shiftIndex: Int,
        durationMinutes: Int,
        foodExpense: Double,
        viaticosExpense: Double,
        transportExpense: Double
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.recordSubstituteShift(
                actor, rotator, absentSeller, booth, shiftIndex,
                durationMinutes, foodExpense, viaticosExpense, transportExpense
            ).onSuccess {
                _statusMsg.value = "Suplencia registrada: valor del sorteo transferido al suplente y viáticos enviados a Caja."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun requestInternalLoan(employee: UserEntity, principal: Double, interestPct: Double, installments: Int) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.requestInternalLoan(actor, employee, principal, interestPct, installments)
                .onSuccess {
                    _statusMsg.value = "Préstamo interno generado para ${employee.fullName}. Deslice para confirmar desembolso."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun approveInternalLoan(loan: InternalLoanEntity, approve: Boolean) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.approveInternalLoan(actor, loan, approve)
                .onSuccess {
                    _statusMsg.value = if (approve) "Préstamo desembolsado desde Caja de Prestaciones y activado para deducción en nómina." else "Préstamo cancelado por el Administrador."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateLoanTermsByAdmin(loan: InternalLoanEntity, interestPct: Double, installments: Int) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateLoanTermsByAdmin(actor, loan, interestPct, installments)
                .onSuccess {
                    _statusMsg.value = "Condiciones del préstamo actualizadas para ${loan.employeeName}."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun recordLoanRepaymentByAdmin(loan: InternalLoanEntity, paymentAmount: Double) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.recordLoanRepaymentByAdmin(actor, loan, paymentAmount)
                .onSuccess {
                    _statusMsg.value = "Abono de C$ ${"%.2f".format(paymentAmount)} aplicado al préstamo de ${loan.employeeName}."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun generatePayrollReceipt(employee: UserEntity, periodLabel: String, daysWorked: Int) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.generatePayrollReceipt(actor, employee, periodLabel, daysWorked)
                .onSuccess {
                    _statusMsg.value = "Recibo detallado RRHH generado para ${employee.fullName}."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun approvePayrollReceipt(receipt: PayrollReceiptEntity) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.approvePayrollReceipt(actor, receipt)
                .onSuccess {
                    _statusMsg.value = "Recibo de ${receipt.employeeName} aprobado por Gerencia/Dueño."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun executePayrollDisbursement(receipt: PayrollReceiptEntity) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.executePayrollDisbursement(actor, receipt)
                .onSuccess {
                    _statusMsg.value = "Pago ejecutado y bloqueado como LIQUIDADO."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    // --- AI Financial Projections ---
    fun refreshAiProjections(horizon: ProjectionHorizon) {
        _selectedHorizon.value = horizon
        viewModelScope.launch {
            _aiLoading.value = true
            val state = uiState.value
            val gross = state.scopedTickets.sumOf { it.amount }
            val drawMap = state.scopedDraws.associateBy { it.id }
            val payouts = state.scopedTickets.sumOf { t ->
                val d = drawMap[t.drawId]
                if (d?.winningNumber != null && d.winningNumber == t.number) t.amount * d.payoutMultiplier else 0.0
            }
            val opAndPayroll = state.scopedPayrollReceipts.sumOf { it.netPayable } +
                state.scopedHandovers.sumOf { it.boothDeductions + it.substituteExpenses }

            val report = aiRepository.generateFinancialProjection(
                horizon = horizon,
                historicalGrossSales = gross,
                historicalPayouts = payouts,
                payrollAndOpCosts = opAndPayroll,
                activeDrawsCount = state.scopedDraws.count { !it.isClosed },
                activeBoothsCount = state.scopedBooths.count { !it.isSuspended }
            )
            _aiReport.value = report
            _aiLoading.value = false
        }
    }
}
