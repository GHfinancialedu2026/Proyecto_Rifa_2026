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
import com.example.data.repository.AdminBoothMessagingEngine
import com.example.data.repository.AdminProjectionGoalConfig
import com.example.data.repository.AdminProjectionsEngine
import com.example.data.repository.AdminProjectionsReport
import com.example.data.repository.BoothCollectionOverview
import com.example.data.repository.CajaAdminCollectionEngine
import com.example.data.repository.CajaAdminOperationalDiscountRow
import com.example.data.repository.CajaAdminOverview
import com.example.data.repository.CajaInitialFundingEngine
import com.example.data.repository.CajaToLoanFundDebitReport
import com.example.data.repository.DeletedBillingDiscountReport
import com.example.data.repository.HrLiquidationPreview
import com.example.data.repository.HrManagementEngine
import com.example.data.repository.HrPayrollRunComputation
import com.example.data.repository.LoanCreationResult
import com.example.data.repository.LoanPaymentKind
import com.example.data.repository.LoanPaymentReceiptData
import com.example.data.repository.formatNetCurrency
import com.example.data.repository.ProjectionGoalBasis
import com.example.data.repository.CartLineItem
import com.example.data.repository.ClockIntegrityState
import com.example.data.repository.ClockTamperEvent
import com.example.data.repository.ClockTamperMonitor
import com.example.data.repository.CollectionInvoiceEngine
import com.example.data.repository.CollectionInvoiceRepository
import com.example.data.repository.ConnectivityStatus
import com.example.data.repository.DeletedPendingInvoiceReport
import com.example.data.repository.DrawDateReplicationTarget
import com.example.data.repository.MultiDrawDirectInvoiceRequest
import com.example.data.repository.MultiDrawSaleReceiptResult
import com.example.data.repository.NetworkConnectivityMonitor
import com.example.data.repository.OperationsExtendedRepository
import com.example.data.repository.PaperRollConsumptionEngine
import com.example.data.repository.PendingPayoutInCollectedDrawTicket
import com.example.data.repository.PrizeValidationResult
import com.example.data.repository.Prueba2Repository
import com.example.data.repository.ReclaimedPrizeMovementReportEngine
import com.example.data.repository.ReclaimedPrizeMovementReportSnapshot
import com.example.data.repository.RestrictedNumberValidator
import com.example.data.repository.RotatorAssignmentEngine
import com.example.data.repository.RotatorCollectionEngine
import com.example.data.repository.RotatorCollectionWorkspace
import com.example.data.repository.ScannedInternalTicket
import com.example.data.repository.SellerNegativeCajaAlertEngine
import com.example.data.repository.ServerClockState
import com.example.data.repository.ServerTimeSync
import com.example.data.repository.formatNetCordobas
import com.example.data.repository.TicketReceiptResult
import com.example.security.CryptoVault
import com.example.security.SecurityConstants
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.TimeZone

/**
 * Result of validating a draw's finalization strictly against the internet time server
 * (never relying on the local device wall clock).
 */
data class DrawFinalizationValidationResult(
    val isVerifiedOnline: Boolean,
    val isFinalized: Boolean,
    val verifiedServerMillis: Long?,
    val timeZone: TimeZone,
    val message: String? = null,
    val isReadyForMatrixLoad: Boolean = isFinalized
)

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
    val rotatorBoothAssignments: List<RotatorBoothAssignmentEntity> = emptyList(),
    val sellerNonWorkedShifts: List<SellerNonWorkedShiftEntity> = emptyList(),
    val boothPaperRollConfigs: List<BoothPaperRollConfigEntity> = emptyList(),
    val paperRollConsumptionLogs: List<PaperRollConsumptionLogEntity> = emptyList(),
    val adminPaperRollAssignments: List<AdminPaperRollAssignmentEntity> = emptyList(),
    val adminPaperRollDistributions: List<AdminPaperRollDistributionLogEntity> = emptyList(),
    val adminUtileriaExpenses: List<AdminUtileriaExpenseEntity> = emptyList(),
    val internalCollectionInvoices: List<CollectionInvoiceEntity> = emptyList(),
    val externalCollectionInvoices: List<CollectionInvoiceEntity> = emptyList(),
    val internalCollectionInvoiceDiscounts: List<CollectionInvoiceDiscountEntity> = emptyList(),
    val externalCollectionInvoiceDiscounts: List<CollectionInvoiceDiscountEntity> = emptyList(),
    val internalReclaimedPrizes: List<ReclaimedPendingPrizeEntity> = emptyList(),
    val externalReclaimedPrizes: List<ReclaimedPendingPrizeEntity> = emptyList(),
    val internalReclaimedPrizeReturnInvoices: List<ReclaimedPrizeReturnInvoiceEntity> = emptyList(),
    val externalReclaimedPrizeReturnInvoices: List<ReclaimedPrizeReturnInvoiceEntity> = emptyList(),
    val internalRotatorCashCollections: List<RotatorCashCollectionEntity> = emptyList(),
    val externalRotatorCashCollections: List<RotatorCashCollectionEntity> = emptyList(),
    val internalDeletedCollectionInvoices: List<DeletedCollectionInvoiceEntity> = emptyList(),
    val externalDeletedCollectionInvoices: List<DeletedCollectionInvoiceEntity> = emptyList(),
    val internalDeletedRotatorCashCollections: List<DeletedRotatorCashCollectionEntity> = emptyList(),
    val externalDeletedRotatorCashCollections: List<DeletedRotatorCashCollectionEntity> = emptyList(),
    val adminBoothMessages: List<AdminBoothMessageEntity> = emptyList(),
    val hrHolidays: List<HrHolidayEntity> = emptyList(),
    val hrBenefitOverrides: List<HrBenefitOverrideEntity> = emptyList(),
    val hrContractLiquidations: List<HrContractLiquidationEntity> = emptyList(),
    val hrUserChangeHistory: List<HrUserChangeHistoryEntity> = emptyList(),
    val hrPayrollRuns: List<HrPayrollRunEntity> = emptyList(),
    val hrBenefitSettlements: List<HrBenefitSettlementEntity> = emptyList(),
    val hrStaffAbsences: List<HrStaffAbsenceEntity> = emptyList(),
    val hrLoanFundMovements: List<HrLoanFundMovementEntity> = emptyList(),
    val cajaLoanFundRequests: List<CajaLoanFundRequestEntity> = emptyList(),
    val adminPayrollVerifications: List<AdminPayrollVerificationEntity> = emptyList(),
    val cajaAdminInvoices: List<CajaAdminInvoiceEntity> = emptyList(),
    val cajaInitialFundingInvoices: List<CajaInitialFundingInvoiceEntity> = emptyList(),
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
    val lastCreatedCustomer: CustomerEntity? = null,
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
                u.roleEnum == UserRole.SELLER -> tenantBooths.filter { it.assignedSellerId == u.id }
                u.roleEnum == UserRole.ROTATOR -> {
                    val tz = TimeZone.getTimeZone(authoritativeTimeZoneId)
                    val tenantDrawsById = draws.filter { it.tenantId == activeTenantId }.associateBy { it.id }
                    val tenantAssignments = rotatorBoothAssignments.filter { it.tenantId == activeTenantId }
                    RotatorAssignmentEngine.resolveLiveBoothsForRotator(
                        rotatorId = u.id,
                        tenantBooths = tenantBooths,
                        assignments = tenantAssignments,
                        drawsById = tenantDrawsById,
                        serverNowMillis = serverClock.currentServerMillis(),
                        timeZone = tz
                    )
                }
                u.roleEnum == UserRole.ADMINISTRATOR -> tenantBooths.filter { it.adminId == u.id }
                else -> tenantBooths
            }
        }

    val sellerAdminMessagesHistory: List<AdminBoothMessageEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (!u.roleEnum.isStandardSeller) return emptyList()
            val tz = TimeZone.getTimeZone(authoritativeTimeZoneId)
            return AdminBoothMessagingEngine.messagesForSeller(
                seller = u,
                allMessages = adminBoothMessages,
                tenantBooths = booths.filter { it.tenantId == activeTenantId },
                rotatorAssignments = rotatorBoothAssignments.filter { it.tenantId == activeTenantId },
                serverNowMillis = serverClock.currentServerMillis(),
                timeZone = tz
            )
        }

    val sellerUnreadPriorityAdminMessages: List<AdminBoothMessageEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (!u.roleEnum.isStandardSeller) return emptyList()
            return sellerAdminMessagesHistory.filter { it.isPriority && !it.isAcknowledgedBy(u.id) }
        }

    val sellerUnreadAdminMessagesCount: Int
        get() {
            val u = currentUser ?: return 0
            if (!u.roleEnum.isStandardSeller) return 0
            return sellerAdminMessagesHistory.count { !it.isAcknowledgedBy(u.id) }
        }

    val adminSentBoothMessages: List<AdminBoothMessageEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (u.roleEnum != UserRole.ADMINISTRATOR) return emptyList()
            return AdminBoothMessagingEngine.messagesSentByAdmin(u, adminBoothMessages)
        }

    val scopedHrHolidays: List<HrHolidayEntity>
        get() = hrHolidays.filter { it.tenantId == activeTenantId }

    val scopedHrBenefitOverrides: List<HrBenefitOverrideEntity>
        get() = hrBenefitOverrides.filter { it.tenantId == activeTenantId }

    val scopedHrContractLiquidations: List<HrContractLiquidationEntity>
        get() = hrContractLiquidations.filter { it.tenantId == activeTenantId }

    val scopedHrUserChangeHistory: List<HrUserChangeHistoryEntity>
        get() = hrUserChangeHistory.filter { it.tenantId == activeTenantId }

    val scopedHrPayrollRuns: List<HrPayrollRunEntity>
        get() = hrPayrollRuns.filter { it.tenantId == activeTenantId }

    val scopedHrBenefitSettlements: List<HrBenefitSettlementEntity>
        get() = hrBenefitSettlements.filter { it.tenantId == activeTenantId }

    val scopedHrStaffAbsences: List<HrStaffAbsenceEntity>
        get() = hrStaffAbsences.filter { it.tenantId == activeTenantId }

    val scopedHrLoanFundMovements: List<HrLoanFundMovementEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantItems = hrLoanFundMovements.filter { it.tenantId == activeTenantId }
            return when (u.roleEnum) {
                UserRole.SELLER, UserRole.ROTATOR -> tenantItems.filter { it.userId == u.id }
                else -> tenantItems
            }
        }

    val scopedCajaLoanFundRequests: List<CajaLoanFundRequestEntity>
        get() = cajaLoanFundRequests.filter { it.tenantId == activeTenantId }

    val pendingCajaLoanFundRequests: List<CajaLoanFundRequestEntity>
        get() = scopedCajaLoanFundRequests.filter { it.statusEnum == CajaLoanRequestStatus.PENDING }

    val scopedAdminPayrollVerifications: List<AdminPayrollVerificationEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantItems = adminPayrollVerifications.filter { it.tenantId == activeTenantId }
            return when (u.roleEnum) {
                UserRole.ADMINISTRATOR -> tenantItems.filter { it.administratorId == u.id }
                UserRole.SELLER, UserRole.ROTATOR -> tenantItems.filter { it.employeeId == u.id }
                else -> tenantItems
            }
        }

    val pendingSellerPayrollVerifications: List<AdminPayrollVerificationEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (u.roleEnum != UserRole.SELLER && u.roleEnum != UserRole.ROTATOR) return emptyList()
            return scopedAdminPayrollVerifications.filter {
                it.employeeId == u.id && it.statusEnum == AdminPayrollVerificationStatus.AWAITING_SELLER_CONFIRMATION
            }
        }

    val scopedCajaAdminInvoices: List<CajaAdminInvoiceEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantItems = cajaAdminInvoices.filter { it.tenantId == activeTenantId }
            return when (u.roleEnum) {
                UserRole.ADMINISTRATOR -> tenantItems.filter { it.adminId == u.id }
                else -> tenantItems
            }
        }

    val pendingAdminValidationCajaInvoices: List<CajaAdminInvoiceEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (u.roleEnum != UserRole.ADMINISTRATOR) return emptyList()
            return scopedCajaAdminInvoices.filter { it.statusEnum == CajaAdminInvoiceStatus.SENT_TO_ADMIN }
        }

    val pendingCajaConfirmAdminInvoices: List<CajaAdminInvoiceEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (u.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) return emptyList()
            return scopedCajaAdminInvoices.filter {
                it.statusEnum == CajaAdminInvoiceStatus.ADMIN_CONFIRMED_PENDING_CAJA ||
                    it.statusEnum == CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA
            }
        }

    val pendingCajaDiscountReviewInvoices: List<CajaAdminInvoiceEntity>
        get() {
            val u = currentUser ?: return emptyList()
            if (u.roleEnum !in listOf(UserRole.CASHIER, UserRole.MANAGEMENT, UserRole.OWNER)) return emptyList()
            return scopedCajaAdminInvoices.filter {
                it.statusEnum == CajaAdminInvoiceStatus.DISCOUNT_CHANGE_PENDING_CAJA
            }
        }

    val scopedCajaInitialFundingInvoices: List<CajaInitialFundingInvoiceEntity>
        get() = cajaInitialFundingInvoices
            .filter { it.tenantId == activeTenantId }
            .sortedByDescending { it.createdAt }

    val pendingCajaInitialFundingInvoices: List<CajaInitialFundingInvoiceEntity>
        get() = scopedCajaInitialFundingInvoices.filter { it.isPendingValidation }

    val scopedRotatorBoothAssignments: List<RotatorBoothAssignmentEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantItems = rotatorBoothAssignments.filter { it.tenantId == activeTenantId }
            return when (u.roleEnum) {
                UserRole.OWNER, UserRole.MANAGEMENT, UserRole.HR, UserRole.CASHIER -> tenantItems
                UserRole.ADMINISTRATOR -> tenantItems.filter { it.adminId == u.id }
                UserRole.ROTATOR -> tenantItems.filter { it.rotatorId == u.id }
                UserRole.SELLER -> tenantItems.filter { it.previousSellerId == u.id }
            }
        }

    val scopedSellerNonWorkedShifts: List<SellerNonWorkedShiftEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantItems = sellerNonWorkedShifts.filter { it.tenantId == activeTenantId }
            return when (u.roleEnum) {
                UserRole.OWNER, UserRole.MANAGEMENT, UserRole.HR, UserRole.CASHIER -> tenantItems
                UserRole.ADMINISTRATOR -> tenantItems.filter { it.adminId == u.id }
                UserRole.ROTATOR -> tenantItems.filter { it.rotatorId == u.id }
                UserRole.SELLER -> tenantItems.filter { it.sellerId == u.id }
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

    val activeSellerNegativeCajaAlerts: List<FraudAnomalyAlertEntity>
        get() = scopedFraudAlerts.filter {
            it.category == SellerNegativeCajaAlertEngine.ALERT_CATEGORY_SELLER_NEGATIVE_CAJA && !it.isResolved
        }.sortedByDescending { it.createdAt }

    /**
     * Maps each active negative-Caja priority alert ID to the payout invoice generated by the
     * Administrator to send money to the Seller. Once present, the Administrator is allowed to close the red alert.
     */
    val coveringPayoutInvoicesByNegativeAlertId: Map<String, CollectionInvoiceEntity>
        get() = activeSellerNegativeCajaAlerts.mapNotNull { alert ->
            val inv = SellerNegativeCajaAlertEngine.findCoveringPayoutInvoiceForAlert(
                alert = alert,
                invoices = scopedCollectionInvoices
            )
            if (inv != null) alert.id to inv else null
        }.toMap()

    val activePaperRollEmergencyAlerts: List<FraudAnomalyAlertEntity>
        get() = scopedFraudAlerts.filter {
            it.category == PaperRollConsumptionEngine.ALERT_CATEGORY_PAPER_ROLL_LOW && !it.isResolved
        }

    val activeDiscountDeletedAlerts: List<FraudAnomalyAlertEntity>
        get() = scopedFraudAlerts.filter {
            it.category == CajaAdminCollectionEngine.ALERT_CATEGORY_DISCOUNT_DELETED && !it.isResolved
        }.sortedByDescending { it.createdAt }

    val activeInvoiceDiscountChangeAlerts: List<FraudAnomalyAlertEntity>
        get() = scopedFraudAlerts.filter {
            it.category == CajaAdminCollectionEngine.ALERT_CATEGORY_INVOICE_DISCOUNT_CHANGE && !it.isResolved
        }.sortedByDescending { it.createdAt }

    val activeAdminSecurityAndConnectivityAlerts: List<FraudAnomalyAlertEntity>
        get() = (activeDiscountDeletedAlerts + activeInvoiceDiscountChangeAlerts + activeSellerNegativeCajaAlerts + activePaperRollEmergencyAlerts + activeClockTamperAlerts + activeConnectivityAlerts)
            .sortedWith(
                compareByDescending<FraudAnomalyAlertEntity> {
                    it.category == CajaAdminCollectionEngine.ALERT_CATEGORY_DISCOUNT_DELETED ||
                        it.category == SellerNegativeCajaAlertEngine.ALERT_CATEGORY_SELLER_NEGATIVE_CAJA
                }.thenByDescending { it.createdAt }
            )

    val totalAdminUnreadNotificationsCount: Int
        get() = unreadAdminDrawNotificationsCount + activeAdminSecurityAndConnectivityAlerts.size

    val scopedBoothPaperRollConfigs: List<BoothPaperRollConfigEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantConfigs = boothPaperRollConfigs.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isExecutive -> tenantConfigs
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    tenantConfigs.filter { it.boothId in myBoothIds || it.adminId == u.id }
                }
                u.roleEnum.isStandardSeller -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    tenantConfigs.filter { it.boothId in myBoothIds || it.boothId == u.assignedBoothId }
                }
                else -> tenantConfigs
            }
        }

    val scopedPaperRollConsumptionLogs: List<PaperRollConsumptionLogEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantLogs = paperRollConsumptionLogs.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isExecutive -> tenantLogs
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    tenantLogs.filter { it.boothId in myBoothIds || it.adminId == u.id }
                }
                u.roleEnum.isStandardSeller -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    tenantLogs.filter { it.boothId in myBoothIds || it.sellerId == u.id }
                }
                else -> tenantLogs
            }
        }

    val scopedAdminPaperRollAssignments: List<AdminPaperRollAssignmentEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantList = adminPaperRollAssignments.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isExecutive || u.roleEnum == UserRole.CASHIER -> tenantList
                u.roleEnum == UserRole.ADMINISTRATOR -> tenantList.filter { it.adminId == u.id }
                else -> emptyList()
            }
        }

    val scopedAdminPaperRollDistributions: List<AdminPaperRollDistributionLogEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantList = adminPaperRollDistributions.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isExecutive || u.roleEnum == UserRole.CASHIER -> tenantList
                u.roleEnum == UserRole.ADMINISTRATOR -> tenantList.filter { it.adminId == u.id }
                else -> emptyList()
            }
        }

    val scopedAdminUtileriaExpenses: List<AdminUtileriaExpenseEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val tenantList = adminUtileriaExpenses.filter { it.tenantId == activeTenantId }
            return when {
                u.roleEnum.isExecutive -> tenantList
                u.roleEnum == UserRole.ADMINISTRATOR -> tenantList.filter { it.adminId == u.id }
                else -> emptyList()
            }
        }

    /**
     * Scoped collection invoices enforcing strict physical database isolation:
     * - Internal corporate users read ONLY from `internalCollectionInvoices` (`prueba2_secure_ledger.db`).
     * - External rental users (or executives viewing an external tenant) read ONLY from
     *   `externalCollectionInvoices` (`prueba2_external_collections.db`).
     */
    val scopedCollectionInvoices: List<CollectionInvoiceEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val isExternalScope = u.isExternalRental || activeTenantId != SecurityConstants.TENANT_INTERNAL
            val partitionSource = if (isExternalScope) {
                externalCollectionInvoices.filter { it.tenantId == activeTenantId }
            } else {
                internalCollectionInvoices.filter { it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental }
            }
            return when {
                u.roleEnum.isExecutive || u.roleEnum == UserRole.CASHIER -> partitionSource
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter { it.adminId == u.id || it.boothId in myBoothIds }
                }
                u.roleEnum.isStandardSeller -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter {
                        it.sellerId == u.id || it.boothId in myBoothIds || (u.assignedBoothId.isNotBlank() && it.boothId == u.assignedBoothId)
                    }
                }
                else -> emptyList()
            }
        }

    /**
     * Independent persistent registry of ALL collection invoice discounts (both Administrator
     * utility discounts and Seller discounts), enforcing strict internal/external isolation.
     */
    val scopedCollectionInvoiceDiscounts: List<CollectionInvoiceDiscountEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val isExternalScope = u.isExternalRental || activeTenantId != SecurityConstants.TENANT_INTERNAL
            val partitionSource = if (isExternalScope) {
                externalCollectionInvoiceDiscounts.filter { it.tenantId == activeTenantId }
            } else {
                internalCollectionInvoiceDiscounts.filter {
                    it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental
                }
            }
            return when {
                u.roleEnum.isExecutive || u.roleEnum == UserRole.CASHIER -> partitionSource
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter { it.adminId == u.id || it.boothId in myBoothIds }
                }
                u.roleEnum.isStandardSeller -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter {
                        it.sellerId == u.id || it.boothId in myBoothIds || (u.assignedBoothId.isNotBlank() && it.boothId == u.assignedBoothId)
                    }
                }
                else -> emptyList()
            }
        }

    /**
     * Scoped persisted Rotator Cash Collections ("Cobro Rotador") enforcing internal/external isolation.
     */
    val scopedRotatorCashCollections: List<RotatorCashCollectionEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val isExternalScope = u.isExternalRental || activeTenantId != SecurityConstants.TENANT_INTERNAL
            val partitionSource = if (isExternalScope) {
                externalRotatorCashCollections.filter { it.tenantId == activeTenantId }
            } else {
                internalRotatorCashCollections.filter {
                    it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental
                }
            }
            return when {
                u.roleEnum.isExecutive || u.roleEnum == UserRole.CASHIER -> partitionSource
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter { col ->
                        col.adminId == u.id ||
                            col.boothIdsCsv.split(",").any { it.trim() in myBoothIds }
                    }
                }
                u.roleEnum == UserRole.ROTATOR -> partitionSource.filter { it.rotatorId == u.id }
                u.roleEnum == UserRole.SELLER -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter { col ->
                        col.boothIdsCsv.split(",").any { it.trim() in myBoothIds } ||
                            (u.assignedBoothId.isNotBlank() && col.boothIdsCsv.split(",").any { it.trim() == u.assignedBoothId })
                    }
                }
                else -> emptyList()
            }
        }

    /**
     * Scoped persisted deleted unpaid collection invoices ("Fact GenPend" Eliminadas),
     * enforcing strict internal/external tenant isolation and Administrator booth scope.
     */
    val scopedDeletedCollectionInvoices: List<DeletedCollectionInvoiceEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val isExternalScope = u.isExternalRental || activeTenantId != SecurityConstants.TENANT_INTERNAL
            val partitionSource = if (isExternalScope) {
                externalDeletedCollectionInvoices.filter { it.tenantId == activeTenantId }
            } else {
                internalDeletedCollectionInvoices.filter {
                    it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental
                }
            }
            return when {
                u.roleEnum.isExecutive || u.roleEnum == UserRole.CASHIER -> partitionSource
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter { it.adminId == u.id || it.boothId in myBoothIds }
                }
                else -> emptyList()
            }
        }

    /**
     * Scoped persisted deleted Rotator invoices audit trail.
     */
    val scopedDeletedRotatorCashCollections: List<DeletedRotatorCashCollectionEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val isExternalScope = u.isExternalRental || activeTenantId != SecurityConstants.TENANT_INTERNAL
            val partitionSource = if (isExternalScope) {
                externalDeletedRotatorCashCollections.filter { it.tenantId == activeTenantId }
            } else {
                internalDeletedRotatorCashCollections.filter {
                    it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental
                }
            }
            return when {
                u.roleEnum.isExecutive || u.roleEnum == UserRole.CASHIER -> partitionSource
                u.roleEnum == UserRole.ADMINISTRATOR -> partitionSource.filter { it.adminId == u.id }
                u.roleEnum == UserRole.ROTATOR -> partitionSource.filter { it.rotatorId == u.id }
                else -> emptyList()
            }
        }

    /** Invoices awaiting payment/confirmation by the currently logged-in Seller/Rotator. */
    val pendingSellerCollectionInvoices: List<CollectionInvoiceEntity>
        get() = scopedCollectionInvoices.filter { it.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION }

    /** Invoices modified with a Seller discount awaiting Administrator review/resend. */
    val sellerDiscountPendingReviewInvoices: List<CollectionInvoiceEntity>
        get() = scopedCollectionInvoices
            .filter { it.statusEnum == CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW }
            .sortedByDescending { it.createdAt }

    /** Generated invoices currently waiting for Seller payment (for Admin grouped view). */
    val pendingGeneratedAdminInvoices: List<CollectionInvoiceEntity>
        get() = scopedCollectionInvoices
            .filter { it.statusEnum == CollectionInvoiceStatus.PENDING_COLLECTION }
            .sortedByDescending { it.createdAt }

    /** Invoices where a Seller added a discount and the Administrator must accept or delete it before resending. */
    val pendingAdminDiscountReviewInvoices: List<CollectionInvoiceEntity>
        get() = scopedCollectionInvoices
            .filter { it.statusEnum == CollectionInvoiceStatus.DISCOUNT_PENDING_ADMIN_REVIEW }
            .sortedByDescending { it.createdAt }

    /** Invoices paid by Seller awaiting "Aceptar Pago" confirmation by the Administrator. */
    val pendingAdminConfirmInvoices: List<CollectionInvoiceEntity>
        get() = scopedCollectionInvoices
            .filter { it.statusEnum == CollectionInvoiceStatus.PAYMENT_SENT_PENDING_CONFIRM }
            .sortedByDescending { it.sellerPaidAt ?: it.createdAt }

    /** Priority notices for Seller when Admin has confirmed their paid invoice ("Pago Recibido"). */
    val unacknowledgedSellerConfirmedInvoices: List<CollectionInvoiceEntity>
        get() = scopedCollectionInvoices
            .filter {
                (it.statusEnum == CollectionInvoiceStatus.PAYMENT_RECEIVED ||
                    it.statusEnum == CollectionInvoiceStatus.DELIVERED_TO_TREASURY) &&
                    it.adminConfirmedAt != null &&
                    !it.sellerConfirmationAcknowledged
            }
            .sortedByDescending { it.adminConfirmedAt ?: it.createdAt }

    /** Invoices confirmed as "Pago Recibido" by Administrator awaiting delivery to Caja/Finance. */
    val pendingAdminDeliveryInvoices: List<CollectionInvoiceEntity>
        get() = scopedCollectionInvoices.filter { it.statusEnum == CollectionInvoiceStatus.PAYMENT_RECEIVED }

    /**
     * Scoped unpaid winning prizes required from Sellers by Administrators, enforcing strict
     * physical database isolation between corporate internal and external rental environments.
     */
    val scopedReclaimedPendingPrizes: List<ReclaimedPendingPrizeEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val isExternalScope = u.isExternalRental || activeTenantId != SecurityConstants.TENANT_INTERNAL
            val partitionSource = if (isExternalScope) {
                externalReclaimedPrizes.filter { it.tenantId == activeTenantId }
            } else {
                internalReclaimedPrizes.filter { it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental }
            }
            return when {
                u.roleEnum.isExecutive || u.roleEnum == UserRole.CASHIER -> partitionSource
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter { it.adminId == u.id || it.boothId in myBoothIds }
                }
                u.roleEnum.isStandardSeller -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter {
                        it.sellerId == u.id || it.boothId in myBoothIds || (u.assignedBoothId.isNotBlank() && it.boothId == u.assignedBoothId)
                    }
                }
                else -> emptyList()
            }
        }

    /** Scoped independent return invoices for reversed reclaimed prizes (internal vs external isolated). */
    val scopedReclaimedPrizeReturnInvoices: List<ReclaimedPrizeReturnInvoiceEntity>
        get() {
            val u = currentUser ?: return emptyList()
            val isExternalScope = u.isExternalRental || activeTenantId != SecurityConstants.TENANT_INTERNAL
            val partitionSource = if (isExternalScope) {
                externalReclaimedPrizeReturnInvoices.filter { it.tenantId == activeTenantId }
            } else {
                internalReclaimedPrizeReturnInvoices.filter {
                    it.tenantId == SecurityConstants.TENANT_INTERNAL && !it.isExternalRental
                }
            }
            return when {
                u.roleEnum.isExecutive || u.roleEnum == UserRole.CASHIER -> partitionSource
                u.roleEnum == UserRole.ADMINISTRATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter { it.adminId == u.id || it.boothId in myBoothIds }
                }
                u.roleEnum.isStandardSeller || u.roleEnum == UserRole.ROTATOR -> {
                    val myBoothIds = scopedBooths.map { it.id }.toSet()
                    partitionSource.filter {
                        it.sellerId == u.id ||
                            it.boothId in myBoothIds ||
                            (u.assignedBoothId.isNotBlank() && it.boothId == u.assignedBoothId)
                    }
                }
                else -> emptyList()
            }
        }

    /** Independent prize return invoices currently awaiting confirmation by the Seller. */
    val pendingSellerPrizeReturnInvoices: List<ReclaimedPrizeReturnInvoiceEntity>
        get() = scopedReclaimedPrizeReturnInvoices
            .filter { it.isPendingSellerConfirm }
            .sortedByDescending { it.createdAt }

    /** Seller-confirmed prize return invoices awaiting priority acknowledgment by the Administrator. */
    val unacknowledgedAdminConfirmedPrizeReturnInvoices: List<ReclaimedPrizeReturnInvoiceEntity>
        get() = scopedReclaimedPrizeReturnInvoices
            .filter { it.isConfirmedBySeller && !it.adminConfirmationAcknowledged }
            .sortedByDescending { it.sellerConfirmedAt ?: it.updatedAt }

    /** Count of Caja reversal requests currently awaiting Management/Owner authorization. */
    val pendingExecReversalRequestsCount: Int
        get() = scopedReclaimedPendingPrizes.count {
            it.statusEnum == ReclaimedPrizeCustodyStatus.REVERSAL_REQUESTED_BY_CAJA
        }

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
    private val externalCollectionDb = ExternalCollectionDatabase.getInstance(application)
    private val prefsStore = PreferencesStore(application)
    private val cryptoVault = CryptoVault(application)
    val repository = Prueba2Repository(db.appDao(), prefsStore, cryptoVault)
    val extRepository = OperationsExtendedRepository(repository)
    val collectionInvoiceRepo = CollectionInvoiceRepository(repository, externalCollectionDb.externalCollectionDao())
    val connectivityMonitor = NetworkConnectivityMonitor(application)
    val clockTamperMonitor = ClockTamperMonitor(application)
    private val aiRepository: AiProjectionRepository = PlaceholderAiProjectionRepository()

    private val _sessionUser = MutableStateFlow<UserEntity?>(null)
    private val _activeTenantId = MutableStateFlow(SecurityConstants.TENANT_INTERNAL)
    private val _selectedHorizon = MutableStateFlow(ProjectionHorizon.MONTHLY)
    private val _aiReport = MutableStateFlow<FinancialProjectionReport?>(null)
    private val _aiLoading = MutableStateFlow(false)
    private val _remainingSeconds = MutableStateFlow(900)
    /**
     * Exposed as an isolated StateFlow so 1-second watchdog ticks and user taps ONLY recompose
     * the tiny MM:SS timer badge instead of triggering full-app MainUiState recompositions.
     */
    val inactivityRemainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

    private val _isPosSaleInFlight = MutableStateFlow(false)
    val isPosSaleInFlight: StateFlow<Boolean> = _isPosSaleInFlight.asStateFlow()

    private val _sessionExpired = MutableStateFlow(false)
    private val _statusMsg = MutableStateFlow<String?>(null)
    private val _errorMsg = MutableStateFlow<String?>(null)
    private val _lastReceipt = MutableStateFlow<TicketReceiptResult?>(null)
    private val _lastPrizeValidation = MutableStateFlow<PrizeValidationResult?>(null)
    private val _scannedTicketForReplication = MutableStateFlow<ScannedInternalTicket?>(null)
    private val _qrLookupError = MutableStateFlow<String?>(null)
    private val _lastMultiDrawReceipt = MutableStateFlow<MultiDrawSaleReceiptResult?>(null)
    private val _lastCreatedCustomer = MutableStateFlow<CustomerEntity?>(null)
    private val _unprintedTicketsRedirectNotice = MutableStateFlow<String?>(null)
    private val _boundDeviceId = MutableStateFlow("")
    private val _serverClock = MutableStateFlow(
        ServerClockState(authoritativeTimeZoneId = clockTamperMonitor.baselineTimeZoneId)
    )

    private var inactivityJob: Job? = null
    private var offlineReportedForUserId: String? = null
    private var lastTamperReportKey: String = ""
    private var lastTamperReportElapsedMs: Long = 0L
    private var lastInteractionResetElapsedMs: Long = 0L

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
        val sinceSyncMs = currentClock.millisSinceLastSync()
        val isTampered = clockTamperMonitor.integrityState.value.isTampered
        val hasValidServerAnchor = currentClock.isSyncedWithServer && currentClock.strictOnlineServerMillis() != null
        // Blocking network fetch ONLY if never synced, anchor > 15 minutes old, or device clock tampered.
        // Between 2 and 15 minutes, use the monotonic elapsedRealtime server anchor immediately (0ms latency)
        // and refresh the server clock asynchronously in the background.
        val needsBlockingSync = !hasValidServerAnchor || sinceSyncMs > 900_000L || isTampered
        val needsBackgroundRefresh = !needsBlockingSync && sinceSyncMs > 120_000L

        if (needsBlockingSync) {
            val fresh = ServerTimeSync.fetchServerClock(
                lockedTimeZoneId = clockTamperMonitor.baselineTimeZoneId
            )
            if (fresh.isSyncedWithServer) {
                _serverClock.value = fresh
            }
        } else if (needsBackgroundRefresh) {
            refreshServerTime()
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

    /**
     * Strictly resolves a verified online internet server clock (never falling back to the local device clock).
     * When [forceFresh] is true or the cached anchor is missing/stale (> 120s) or device clock tampering was detected,
     * queries the internet time servers directly before returning.
     */
    private suspend fun ensureVerifiedOnlineServerClock(forceFresh: Boolean = false): ServerClockState? {
        val current = _serverClock.value
        val needsSync = forceFresh ||
            !current.isSyncedWithServer ||
            current.strictOnlineServerMillis() == null ||
            current.millisSinceLastSync() > 120_000L ||
            clockTamperMonitor.integrityState.value.isTampered

        if (needsSync) {
            val fresh = ServerTimeSync.fetchServerClock(
                lockedTimeZoneId = clockTamperMonitor.baselineTimeZoneId
            )
            if (fresh.isSyncedWithServer) {
                _serverClock.value = fresh
                checkAndReportClockTamper(fresh)
            }
        }

        val active = _serverClock.value
        return if (active.isSyncedWithServer && active.strictOnlineServerMillis() != null) {
            active
        } else {
            null
        }
    }

    /**
     * Mandatory Ventas (POS) rule:
     * Right before loading the shift-end 00–99 Sales Matrix (1 minute before the draw finishes),
     * validates the official internet server clock (never the local device clock) to confirm whether
     * [draw] has reached the 1-minute pre-finish matrix loading window or has already closed.
     * Archives finished draw snapshots only once the draw has actually finalized at/after cutoff.
     */
    suspend fun validateOnlineServerTimeForShiftMatrix(
        draw: DrawEntity,
        forceFreshFetch: Boolean = true
    ): DrawFinalizationValidationResult {
        val verifiedClock = ensureVerifiedOnlineServerClock(forceFresh = forceFreshFetch)
        if (verifiedClock == null) {
            return DrawFinalizationValidationResult(
                isVerifiedOnline = false,
                isFinalized = false,
                verifiedServerMillis = null,
                timeZone = _serverClock.value.authoritativeTimeZone(),
                message = "No se pudo validar la hora del servidor de internet. Para cargar la matriz de números 1 minuto antes de finalizar el sorteo se requiere la hora del servidor en línea (no la del dispositivo local).",
                isReadyForMatrixLoad = false
            )
        }
        val verifiedServerNow = verifiedClock.strictOnlineServerMillis()
            ?: return DrawFinalizationValidationResult(
                isVerifiedOnline = false,
                isFinalized = false,
                verifiedServerMillis = null,
                timeZone = verifiedClock.authoritativeTimeZone(),
                message = "No se pudo validar la hora del servidor de internet.",
                isReadyForMatrixLoad = false
            )
        val authoritativeTz = verifiedClock.authoritativeTimeZone()
        val isReadyForMatrix = RestrictedNumberValidator.isDrawReadyForShiftMatrixLoadByServerTime(
            draw = draw,
            serverClock = verifiedClock
        )
        val isFinalized = RestrictedNumberValidator.isDrawFinalizedByServerTime(
            draw = draw,
            serverClock = verifiedClock
        )
        if (!isReadyForMatrix) {
            return DrawFinalizationValidationResult(
                isVerifiedOnline = true,
                isFinalized = false,
                verifiedServerMillis = verifiedServerNow,
                timeZone = authoritativeTz,
                message = "Según la hora oficial del servidor de internet, aún falta más de 1 minuto para el cierre del sorteo ${draw.name} (cierre ${draw.cutoffTime}).",
                isReadyForMatrixLoad = false
            )
        }

        if (isFinalized) {
            val tenantId = _activeTenantId.value
            val actor = _sessionUser.value
            if (tenantId.isNotBlank()) {
                runCatching {
                    repository.syncFinishedDrawSnapshots(
                        tenantId = tenantId,
                        serverNowMillis = verifiedServerNow,
                        actor = actor,
                        timeZone = authoritativeTz
                    )
                }
                runCatching {
                    repository.syncDailyDrawRegistry(
                        serverNowMillis = verifiedServerNow,
                        tenantId = tenantId,
                        actor = actor,
                        timeZone = authoritativeTz
                    )
                }
            }
        }
        return DrawFinalizationValidationResult(
            isVerifiedOnline = true,
            isFinalized = isFinalized,
            verifiedServerMillis = verifiedServerNow,
            timeZone = authoritativeTz,
            isReadyForMatrixLoad = true
        )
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
        val executiveWinningDrawSummaries: List<ExecutiveWinningDrawSummaryEntity> = emptyList(),
        val rotatorBoothAssignments: List<RotatorBoothAssignmentEntity> = emptyList(),
        val sellerNonWorkedShifts: List<SellerNonWorkedShiftEntity> = emptyList(),
        val boothPaperRollConfigs: List<BoothPaperRollConfigEntity> = emptyList(),
        val paperRollConsumptionLogs: List<PaperRollConsumptionLogEntity> = emptyList(),
        val adminPaperRollAssignments: List<AdminPaperRollAssignmentEntity> = emptyList(),
        val adminPaperRollDistributions: List<AdminPaperRollDistributionLogEntity> = emptyList(),
        val adminUtileriaExpenses: List<AdminUtileriaExpenseEntity> = emptyList(),
        val internalCollectionInvoices: List<CollectionInvoiceEntity> = emptyList(),
        val externalCollectionInvoices: List<CollectionInvoiceEntity> = emptyList(),
        val internalCollectionInvoiceDiscounts: List<CollectionInvoiceDiscountEntity> = emptyList(),
        val externalCollectionInvoiceDiscounts: List<CollectionInvoiceDiscountEntity> = emptyList(),
        val internalReclaimedPrizes: List<ReclaimedPendingPrizeEntity> = emptyList(),
        val externalReclaimedPrizes: List<ReclaimedPendingPrizeEntity> = emptyList(),
        val internalReclaimedPrizeReturnInvoices: List<ReclaimedPrizeReturnInvoiceEntity> = emptyList(),
        val externalReclaimedPrizeReturnInvoices: List<ReclaimedPrizeReturnInvoiceEntity> = emptyList(),
        val internalRotatorCashCollections: List<RotatorCashCollectionEntity> = emptyList(),
        val externalRotatorCashCollections: List<RotatorCashCollectionEntity> = emptyList(),
        val internalDeletedCollectionInvoices: List<DeletedCollectionInvoiceEntity> = emptyList(),
        val externalDeletedCollectionInvoices: List<DeletedCollectionInvoiceEntity> = emptyList(),
        val internalDeletedRotatorCashCollections: List<DeletedRotatorCashCollectionEntity> = emptyList(),
        val externalDeletedRotatorCashCollections: List<DeletedRotatorCashCollectionEntity> = emptyList(),
        val adminBoothMessages: List<AdminBoothMessageEntity> = emptyList(),
        val hrHolidays: List<HrHolidayEntity> = emptyList(),
        val hrBenefitOverrides: List<HrBenefitOverrideEntity> = emptyList(),
        val hrContractLiquidations: List<HrContractLiquidationEntity> = emptyList(),
        val hrUserChangeHistory: List<HrUserChangeHistoryEntity> = emptyList(),
        val hrPayrollRuns: List<HrPayrollRunEntity> = emptyList(),
        val hrBenefitSettlements: List<HrBenefitSettlementEntity> = emptyList(),
        val hrStaffAbsences: List<HrStaffAbsenceEntity> = emptyList(),
        val hrLoanFundMovements: List<HrLoanFundMovementEntity> = emptyList(),
        val cajaLoanFundRequests: List<CajaLoanFundRequestEntity> = emptyList(),
        val adminPayrollVerifications: List<AdminPayrollVerificationEntity> = emptyList(),
        val cajaAdminInvoices: List<CajaAdminInvoiceEntity> = emptyList(),
        val cajaInitialFundingInvoices: List<CajaInitialFundingInvoiceEntity> = emptyList()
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
        val lastCreatedCustomer: CustomerEntity? = null,
        val unprintedTicketsRedirectNotice: String? = null,
        val connectivity: ConnectivityStatus = ConnectivityStatus(),
        val clockIntegrity: ClockIntegrityState = ClockIntegrityState()
    )

    private fun <T> Flow<T>.resilient(fallback: T): Flow<T> =
        this.catch { emit(fallback) }

    @Suppress("UNCHECKED_CAST")
    private val coreFlow: Flow<CoreBundle> = combine(
        listOf<Flow<Any?>>(
            repository.ownerCount.resilient(0),
            repository.systemPreferences.resilient(SystemPreferences()),
            repository.allTenants.resilient(emptyList()),
            repository.allRaffleNames.resilient(emptyList()),
            repository.allUsers.resilient(emptyList()),
            repository.allDraws.resilient(emptyList()),
            repository.allNumberRules.resilient(emptyList())
        )
    ) { arr ->
        CoreBundle(
            ownerCount = arr[0] as Int,
            prefs = arr[1] as SystemPreferences,
            tenants = arr[2] as List<TenantEntity>,
            raffleNames = arr[3] as List<RaffleNameEntity>,
            users = arr[4] as List<UserEntity>,
            draws = arr[5] as List<DrawEntity>,
            rules = arr[6] as List<NumberRuleEntity>
        )
    }

    private val opsFlow: Flow<OpsBundle> = combine(
        repository.allBooths.resilient(emptyList()),
        repository.allPromotions.resilient(emptyList()),
        repository.allTickets.resilient(emptyList()),
        repository.allHandovers.resilient(emptyList()),
        repository.allSubstituteShifts.resilient(emptyList())
    ) { booths, promos, tickets, handovers, shifts ->
        OpsBundle(booths, promos, tickets, handovers, shifts)
    }.onStart {
        emit(OpsBundle(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))
    }

    private val hrFlow: Flow<HrBundle> = combine(
        repository.allPayrollReceipts.resilient(emptyList()),
        repository.allInternalLoans.resilient(emptyList()),
        repository.recentAuditLogs.resilient(emptyList()),
        repository.allAttendanceLogs.resilient(emptyList()),
        repository.allPerformanceEvals.resilient(emptyList())
    ) { payroll, loans, logs, attendance, evals ->
        HrBundle(payroll, loans, logs, attendance, evals)
    }.onStart {
        emit(HrBundle(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))
    }

    @Suppress("UNCHECKED_CAST")
    private val extFlow: Flow<ExtBundle> = combine(
        listOf<Flow<Any?>>(
            repository.allCustomers.resilient(emptyList()),
            repository.allCashierExpenses.resilient(emptyList()),
            repository.allSupplies.resilient(emptyList()),
            repository.allFraudAlerts.resilient(emptyList()),
            repository.allMaintenanceLogs.resilient(emptyList()),
            repository.allFinishedDrawRecords.resilient(emptyList()),
            repository.allDailyDrawRegistry.resilient(emptyList()),
            repository.allAdminDrawNotifications.resilient(emptyList()),
            repository.allDrawChangeHistory.resilient(emptyList()),
            repository.allBoothChangeHistory.resilient(emptyList()),
            repository.allDeletedTicketReports.resilient(emptyList()),
            repository.allWinningNumberSales.resilient(emptyList()),
            repository.allExecutiveWinningDrawSummaries.resilient(emptyList()),
            repository.allRotatorBoothAssignments.resilient(emptyList()),
            repository.allSellerNonWorkedShifts.resilient(emptyList()),
            repository.allBoothPaperRollConfigs.resilient(emptyList()),
            repository.allPaperRollConsumptionLogs.resilient(emptyList()),
            repository.allAdminPaperRollAssignments.resilient(emptyList()),
            repository.allAdminPaperRollDistributions.resilient(emptyList()),
            repository.allAdminUtileriaExpenses.resilient(emptyList()),
            collectionInvoiceRepo.allInternalCollectionInvoices.resilient(emptyList()),
            collectionInvoiceRepo.allExternalCollectionInvoices.resilient(emptyList()),
            collectionInvoiceRepo.allInternalReclaimedPrizes.resilient(emptyList()),
            collectionInvoiceRepo.allExternalReclaimedPrizes.resilient(emptyList()),
            collectionInvoiceRepo.allInternalCollectionInvoiceDiscounts.resilient(emptyList()),
            collectionInvoiceRepo.allExternalCollectionInvoiceDiscounts.resilient(emptyList()),
            collectionInvoiceRepo.allInternalRotatorCashCollections.resilient(emptyList()),
            collectionInvoiceRepo.allExternalRotatorCashCollections.resilient(emptyList()),
            collectionInvoiceRepo.allInternalDeletedCollectionInvoices.resilient(emptyList()),
            collectionInvoiceRepo.allExternalDeletedCollectionInvoices.resilient(emptyList()),
            collectionInvoiceRepo.allInternalDeletedRotatorCashCollections.resilient(emptyList()),
            collectionInvoiceRepo.allExternalDeletedRotatorCashCollections.resilient(emptyList()),
            collectionInvoiceRepo.allInternalReclaimedPrizeReturnInvoices.resilient(emptyList()),
            collectionInvoiceRepo.allExternalReclaimedPrizeReturnInvoices.resilient(emptyList()),
            repository.allAdminBoothMessages.resilient(emptyList()),
            repository.allHrHolidays.resilient(emptyList()),
            repository.allHrBenefitOverrides.resilient(emptyList()),
            repository.allHrContractLiquidations.resilient(emptyList()),
            repository.allHrUserChangeHistory.resilient(emptyList()),
            repository.allHrPayrollRuns.resilient(emptyList()),
            repository.allHrBenefitSettlements.resilient(emptyList()),
            repository.allHrStaffAbsences.resilient(emptyList()),
            repository.allHrLoanFundMovements.resilient(emptyList()),
            repository.allCajaLoanFundRequests.resilient(emptyList()),
            repository.allAdminPayrollVerifications.resilient(emptyList()),
            repository.allCajaAdminInvoices.resilient(emptyList()),
            repository.allCajaInitialFundingInvoices.resilient(emptyList())
        )
    ) { arr ->
        ExtBundle(
            customers = arr[0] as List<CustomerEntity>,
            cashierExpenses = arr[1] as List<CashierExpenseEntity>,
            supplies = arr[2] as List<SupplyInventoryEntity>,
            fraudAlerts = arr[3] as List<FraudAnomalyAlertEntity>,
            maintenanceLogs = arr[4] as List<SystemMaintenanceLogEntity>,
            finishedDrawRecords = arr[5] as List<FinishedDrawRecordEntity>,
            dailyDrawRegistry = arr[6] as List<DailyDrawRegistryEntity>,
            adminDrawNotifications = arr[7] as List<AdminDrawModificationNotificationEntity>,
            drawChangeHistory = arr[8] as List<DrawChangeHistoryEntity>,
            boothChangeHistory = arr[9] as List<BoothChangeHistoryEntity>,
            deletedTicketReports = arr[10] as List<DeletedTicketReportEntity>,
            winningNumberSales = arr[11] as List<WinningNumberSaleEntity>,
            executiveWinningDrawSummaries = arr[12] as List<ExecutiveWinningDrawSummaryEntity>,
            rotatorBoothAssignments = arr[13] as List<RotatorBoothAssignmentEntity>,
            sellerNonWorkedShifts = arr[14] as List<SellerNonWorkedShiftEntity>,
            boothPaperRollConfigs = arr[15] as List<BoothPaperRollConfigEntity>,
            paperRollConsumptionLogs = arr[16] as List<PaperRollConsumptionLogEntity>,
            adminPaperRollAssignments = arr[17] as List<AdminPaperRollAssignmentEntity>,
            adminPaperRollDistributions = arr[18] as List<AdminPaperRollDistributionLogEntity>,
            adminUtileriaExpenses = arr[19] as List<AdminUtileriaExpenseEntity>,
            internalCollectionInvoices = arr[20] as List<CollectionInvoiceEntity>,
            externalCollectionInvoices = arr[21] as List<CollectionInvoiceEntity>,
            internalReclaimedPrizes = arr[22] as List<ReclaimedPendingPrizeEntity>,
            externalReclaimedPrizes = arr[23] as List<ReclaimedPendingPrizeEntity>,
            internalCollectionInvoiceDiscounts = arr[24] as List<CollectionInvoiceDiscountEntity>,
            externalCollectionInvoiceDiscounts = arr[25] as List<CollectionInvoiceDiscountEntity>,
            internalRotatorCashCollections = arr[26] as List<RotatorCashCollectionEntity>,
            externalRotatorCashCollections = arr[27] as List<RotatorCashCollectionEntity>,
            internalDeletedCollectionInvoices = arr[28] as List<DeletedCollectionInvoiceEntity>,
            externalDeletedCollectionInvoices = arr[29] as List<DeletedCollectionInvoiceEntity>,
            internalDeletedRotatorCashCollections = arr[30] as List<DeletedRotatorCashCollectionEntity>,
            externalDeletedRotatorCashCollections = arr[31] as List<DeletedRotatorCashCollectionEntity>,
            internalReclaimedPrizeReturnInvoices = arr[32] as List<ReclaimedPrizeReturnInvoiceEntity>,
            externalReclaimedPrizeReturnInvoices = arr[33] as List<ReclaimedPrizeReturnInvoiceEntity>,
            adminBoothMessages = arr[34] as List<AdminBoothMessageEntity>,
            hrHolidays = arr[35] as List<HrHolidayEntity>,
            hrBenefitOverrides = arr[36] as List<HrBenefitOverrideEntity>,
            hrContractLiquidations = arr[37] as List<HrContractLiquidationEntity>,
            hrUserChangeHistory = arr[38] as List<HrUserChangeHistoryEntity>,
            hrPayrollRuns = arr[39] as List<HrPayrollRunEntity>,
            hrBenefitSettlements = arr[40] as List<HrBenefitSettlementEntity>,
            hrStaffAbsences = arr[41] as List<HrStaffAbsenceEntity>,
            hrLoanFundMovements = arr[42] as List<HrLoanFundMovementEntity>,
            cajaLoanFundRequests = arr[43] as List<CajaLoanFundRequestEntity>,
            adminPayrollVerifications = arr[44] as List<AdminPayrollVerificationEntity>,
            cajaAdminInvoices = arr[45] as List<CajaAdminInvoiceEntity>,
            cajaInitialFundingInvoices = arr[46] as List<CajaInitialFundingInvoiceEntity>
        )
    }.onStart {
        emit(ExtBundle(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))
    }

    @Suppress("UNCHECKED_CAST")
    private val sessionFlow: Flow<SessionBundle> = combine(
        listOf<Flow<Any?>>(
            _sessionUser,
            _activeTenantId,
            _selectedHorizon,
            _aiReport,
            _aiLoading,
            _sessionExpired,
            _statusMsg,
            _errorMsg,
            _lastReceipt,
            _lastPrizeValidation,
            _serverClock,
            _scannedTicketForReplication,
            _qrLookupError,
            _lastMultiDrawReceipt,
            _lastCreatedCustomer,
            _unprintedTicketsRedirectNotice,
            connectivityMonitor.status,
            clockTamperMonitor.integrityState
        )
    ) { arr ->
        SessionBundle(
            user = arr[0] as UserEntity?,
            activeTenantId = arr[1] as String,
            horizon = arr[2] as ProjectionHorizon,
            aiReport = arr[3] as FinancialProjectionReport?,
            aiLoading = arr[4] as Boolean,
            remainingSec = 900,
            expired = arr[5] as Boolean,
            status = arr[6] as String?,
            error = arr[7] as String?,
            receipt = arr[8] as TicketReceiptResult?,
            prizeValidation = arr[9] as PrizeValidationResult?,
            serverClock = arr[10] as ServerClockState,
            scannedTicketForReplication = arr[11] as ScannedInternalTicket?,
            qrLookupError = arr[12] as String?,
            lastMultiDrawReceipt = arr[13] as MultiDrawSaleReceiptResult?,
            lastCreatedCustomer = arr[14] as CustomerEntity?,
            unprintedTicketsRedirectNotice = arr[15] as String?,
            connectivity = arr[16] as ConnectivityStatus,
            clockIntegrity = arr[17] as ClockIntegrityState
        )
    }

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<MainUiState> = combine(
        listOf<Flow<Any?>>(
            coreFlow,
            opsFlow,
            hrFlow,
            extFlow,
            sessionFlow,
            _boundDeviceId
        )
    ) { arr ->
        val core = arr[0] as CoreBundle
        val ops = arr[1] as OpsBundle
        val hr = arr[2] as HrBundle
        val ext = arr[3] as ExtBundle
        val session = arr[4] as SessionBundle
        val boundDeviceId = arr[5] as String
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
            rotatorBoothAssignments = ext.rotatorBoothAssignments,
            sellerNonWorkedShifts = ext.sellerNonWorkedShifts,
            boothPaperRollConfigs = ext.boothPaperRollConfigs,
            paperRollConsumptionLogs = ext.paperRollConsumptionLogs,
            adminPaperRollAssignments = ext.adminPaperRollAssignments,
            adminPaperRollDistributions = ext.adminPaperRollDistributions,
            adminUtileriaExpenses = ext.adminUtileriaExpenses,
            internalCollectionInvoices = ext.internalCollectionInvoices,
            externalCollectionInvoices = ext.externalCollectionInvoices,
            internalCollectionInvoiceDiscounts = ext.internalCollectionInvoiceDiscounts,
            externalCollectionInvoiceDiscounts = ext.externalCollectionInvoiceDiscounts,
            internalReclaimedPrizes = ext.internalReclaimedPrizes,
            externalReclaimedPrizes = ext.externalReclaimedPrizes,
            internalReclaimedPrizeReturnInvoices = ext.internalReclaimedPrizeReturnInvoices,
            externalReclaimedPrizeReturnInvoices = ext.externalReclaimedPrizeReturnInvoices,
            internalRotatorCashCollections = ext.internalRotatorCashCollections,
            externalRotatorCashCollections = ext.externalRotatorCashCollections,
            internalDeletedCollectionInvoices = ext.internalDeletedCollectionInvoices,
            externalDeletedCollectionInvoices = ext.externalDeletedCollectionInvoices,
            internalDeletedRotatorCashCollections = ext.internalDeletedRotatorCashCollections,
            externalDeletedRotatorCashCollections = ext.externalDeletedRotatorCashCollections,
            adminBoothMessages = ext.adminBoothMessages,
            hrHolidays = ext.hrHolidays,
            hrBenefitOverrides = ext.hrBenefitOverrides,
            hrContractLiquidations = ext.hrContractLiquidations,
            hrUserChangeHistory = ext.hrUserChangeHistory,
            hrPayrollRuns = ext.hrPayrollRuns,
            hrBenefitSettlements = ext.hrBenefitSettlements,
            hrStaffAbsences = ext.hrStaffAbsences,
            hrLoanFundMovements = ext.hrLoanFundMovements,
            cajaLoanFundRequests = ext.cajaLoanFundRequests,
            adminPayrollVerifications = ext.adminPayrollVerifications,
            cajaAdminInvoices = ext.cajaAdminInvoices,
            cajaInitialFundingInvoices = ext.cajaInitialFundingInvoices,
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
            lastCreatedCustomer = session.lastCreatedCustomer,
            unprintedTicketsRedirectNotice = session.unprintedTicketsRedirectNotice,
            deviceId = boundDeviceId,
            serverClock = session.serverClock,
            isInternetConnected = session.connectivity.isConnected,
            connectivityTransport = session.connectivity.transportLabel,
            clockIntegrity = session.clockIntegrity
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = MainUiState()
        )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                _boundDeviceId.value = cryptoVault.getBoundDeviceId()
            }
            runCatching {
                val appliedEpoch = repository.prefs.getFactoryResetEpoch()
                if (appliedEpoch < PreferencesStore.CURRENT_FACTORY_RESET_EPOCH) {
                    performFactoryDatabaseReset(
                        customStatusMessage = "Base de datos limpiada y restablecida de fábrica."
                    )
                } else {
                    repository.ensureDefaultDatabaseSeeded()
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                runCatching {
                    val synced = ServerTimeSync.fetchServerClock(
                        lockedTimeZoneId = clockTamperMonitor.baselineTimeZoneId
                    )
                    if (synced.isSyncedWithServer) {
                        _serverClock.value = synced
                        checkAndReportClockTamper(synced)
                    }
                    // Strictly finalize/sync draws ONLY when verified internet server time is available (never local device clock)
                    val verifiedServerNow = _serverClock.value.strictOnlineServerMillis()
                    if (verifiedServerNow != null) {
                        val authTz = _serverClock.value.authoritativeTimeZone()
                        val tenantId = _activeTenantId.value.ifBlank { SecurityConstants.TENANT_INTERNAL }
                        repository.syncDailyDrawRegistry(
                            serverNowMillis = verifiedServerNow,
                            tenantId = tenantId,
                            actor = _sessionUser.value,
                            timeZone = authTz
                        )
                        repository.syncFinishedDrawSnapshots(
                            tenantId = tenantId,
                            serverNowMillis = verifiedServerNow,
                            actor = _sessionUser.value,
                            timeZone = authTz
                        )
                    }
                }
                delay(5L * 60L * 1000L) // Re-sync authoritative server clock & daily registry every 5 minutes
            }
        }
        // Real-time system clock & timezone tamper observer
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                clockTamperMonitor.events.collect { rawEvent ->
                    runCatching {
                        val activeUser = uiState.value.currentUser ?: _sessionUser.value ?: return@runCatching
                        if (activeUser.isExemptOfflineUser()) return@runCatching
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
            }
        }
        // Real-time connectivity observer
        viewModelScope.launch(Dispatchers.IO) {
            combine(
                _sessionUser,
                repository.allUsers.resilient(emptyList()),
                connectivityMonitor.status
            ) { sessionUser, allUsers, netStatus ->
                val liveUser = sessionUser?.let { cur -> allUsers.firstOrNull { it.id == cur.id } ?: cur }
                liveUser to netStatus
            }
                .catch { /* never crash app on DB/connectivity transient error */ }
                .collect { (user, netStatus) ->
                    runCatching {
                        if (user == null || !user.roleEnum.isStandardSeller || user.isExemptOfflineUser()) {
                            offlineReportedForUserId = null
                            return@runCatching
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
    }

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

    fun dismissLastCreatedCustomer() {
        _lastCreatedCustomer.value = null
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
            val nowElapsed = ServerClockState.safeElapsedRealtime()
            val timeoutSec = uiState.value.systemPrefs.inactivityTimeoutMinutes * 60
            // Throttle redundant resets within 1 second to avoid unnecessary state writes on rapid keypad taps
            if (_remainingSeconds.value != timeoutSec || nowElapsed - lastInteractionResetElapsedMs >= 1_000L) {
                lastInteractionResetElapsedMs = nowElapsed
                _remainingSeconds.value = timeoutSec
            }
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

    fun syncFinishedDrawRecords(@Suppress("UNUSED_PARAMETER") serverNowMillis: Long? = null) {
        val tenantId = _activeTenantId.value
        val actor = _sessionUser.value
        if (tenantId.isBlank()) return
        if (finishedDrawsSyncJob?.isActive == true) return
        finishedDrawsSyncJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                // Rule: Never finalize draws using local device time — require verified internet server time.
                val verifiedClock = ensureVerifiedOnlineServerClock(forceFresh = false) ?: return@runCatching
                val verifiedNow = verifiedClock.strictOnlineServerMillis() ?: return@runCatching
                repository.syncFinishedDrawSnapshots(
                    tenantId = tenantId,
                    serverNowMillis = verifiedNow,
                    actor = actor,
                    timeZone = verifiedClock.authoritativeTimeZone()
                )
            }
        }
    }

    fun syncDailyDrawRegistry(@Suppress("UNUSED_PARAMETER") serverNowMillis: Long? = null) {
        val tenantId = _activeTenantId.value.ifBlank { SecurityConstants.TENANT_INTERNAL }
        val actor = _sessionUser.value
        if (dailyDrawRegistrySyncJob?.isActive == true) return
        dailyDrawRegistrySyncJob = viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                // Rule: Never finalize daily draws using local device time — require verified internet server time.
                val verifiedClock = ensureVerifiedOnlineServerClock(forceFresh = false) ?: return@runCatching
                val verifiedNow = verifiedClock.strictOnlineServerMillis() ?: return@runCatching
                repository.syncDailyDrawRegistry(
                    serverNowMillis = verifiedNow,
                    tenantId = tenantId,
                    actor = actor,
                    timeZone = verifiedClock.authoritativeTimeZone()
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
        val departingUser = _sessionUser.value
        inactivityJob?.cancel()
        offlineReportedForUserId = null
        _sessionUser.value = null
        _lastReceipt.value = null
        _scannedTicketForReplication.value = null
        _qrLookupError.value = null
        _lastMultiDrawReceipt.value = null
        _lastCreatedCustomer.value = null
        _unprintedTicketsRedirectNotice.value = null
        _sessionExpired.value = timedOut
        if (departingUser != null && departingUser.roleEnum == UserRole.SELLER) {
            viewModelScope.launch {
                repository.prefs.clearActiveSellerBoothSessionForSeller(departingUser.id)
                repository.recordAudit(
                    actor = departingUser,
                    tenantId = departingUser.tenantId,
                    action = if (timedOut) "SELLER_SESSION_TIMEOUT" else "SELLER_SESSION_CLOSED",
                    entityType = "SESSION",
                    entityId = departingUser.id,
                    plainDetails = "Sesión de vendedor titular cerrada. Puesto liberado para rotación autorizada."
                )
            }
        }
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
                "Límite de retiro actualizado a ${formatNetCordobas(newLimit)} por Dueño (2FA)."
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
        viewModelScope.launch {
            repository.prefs.setSellerThemeKey(themeKey)
            repository.recordAudit(
                actor, actor.tenantId, "APP_THEME_UPDATED", "PREFERENCES", actor.id,
                "${actor.roleEnum.labelEs} ${actor.username} actualizó paleta de temas a '$themeLabel' ($themeKey)."
            )
            _statusMsg.value = "Tema visual guardado: $themeLabel."
            registerUserInteraction()
        }
    }

    fun silenceUnprintedInvoicesAlert(
        userId: String,
        currentUnprintedInvoices: List<com.example.printing.UnprintedOriginalInvoice>
    ) {
        val cleanUserId = userId.trim()
        if (cleanUserId.isEmpty() || currentUnprintedInvoices.isEmpty()) return
        val watermark = UnprintedAlertSilenceWatermark.fromCurrentInvoices(
            currentUnprintedInvoices.map { it.folioUuid to it.createdAt }
        )
        viewModelScope.launch {
            repository.prefs.setSilencedUnprintedAlertWatermark(cleanUserId, watermark)
            registerUserInteraction()
        }
    }

    fun updateAdminBoothUncollectedCashLimit(
        defaultLimit: Double,
        boothSpecificLimits: Map<String, Double?> = emptyMap()
    ) {
        val actor = uiState.value.currentUser ?: return
        if (actor.roleEnum != UserRole.ADMINISTRATOR && !actor.roleEnum.isExecutive) {
            _errorMsg.value = "Solo Administradores o Dirección pueden configurar el tope máximo por puesto."
            return
        }
        if (!defaultLimit.isFinite() || defaultLimit < 1.0) {
            _errorMsg.value = "Ingresa un tope general válido mayor o igual a C$ 1."
            return
        }
        val invalidOverride = boothSpecificLimits.values.firstOrNull { it != null && (!it.isFinite() || it < 1.0) }
        if (invalidOverride != null) {
            _errorMsg.value = "Cada tope personalizado por puesto debe ser mayor o igual a C$ 1."
            return
        }
        val roundedDefault = kotlin.math.round(defaultLimit * 100.0) / 100.0
        val roundedOverrides = boothSpecificLimits.mapValues { (_, amt) ->
            amt?.let { kotlin.math.round(it * 100.0) / 100.0 }
        }
        val customCount = roundedOverrides.values.count { it != null }
        viewModelScope.launch {
            repository.prefs.updateAdminAndBoothUncollectedCashLimits(
                adminId = actor.id,
                defaultLimit = roundedDefault,
                boothOverrides = roundedOverrides
            )
            repository.recordAudit(
                actor,
                actor.tenantId,
                "ADMIN_BOOTH_CASH_LIMIT_UPDATED",
                "CAJA",
                actor.id,
                "Tope máximo general configurado en ${formatNetCordobas(roundedDefault)} ($customCount puesto(s) con tope personalizado) por ${actor.fullName}."
            )
            _statusMsg.value = if (customCount > 0) {
                "Topes guardados: General ${formatNetCordobas(roundedDefault)} ($customCount personalizado(s))."
            } else {
                "Tope máximo por puesto actualizado a ${formatNetCordobas(roundedDefault)}."
            }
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
        maxRotatorsQuota: Int = 1,
        operationalExpensePct: Double,
        isOfflineMode: Boolean,
        compensationType: CompensationType,
        commissionPct: Double,
        monthlyFixedSalary: Double = 0.0,
        dailyWage: Double,
        shift1Wage: Double,
        shift2Wage: Double,
        shift3Wage: Double,
        goalBonusAmount: Double,
        facialBiometricEnabled: Boolean,
        assignedAdministratorId: String = "",
        assignedRaffleId: String = "",
        whatsappContact: String = "",
        fixedSalaryPeriod: FixedSalaryPeriod = FixedSalaryPeriod.STANDARD,
        biweeklyFixedSalary: Double = 0.0
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.createUser(
                actor = actor,
                username = username,
                fullName = fullName,
                idNumber = idNumber,
                password = password,
                role = role,
                isExternalRental = isExternalRental,
                externalTenantName = externalTenantName,
                maxBoothQuota = maxBoothQuota,
                maxRotatorsQuota = maxRotatorsQuota,
                operationalExpensePct = operationalExpensePct,
                isOfflineMode = isOfflineMode,
                compensationType = compensationType,
                commissionPct = commissionPct,
                monthlyFixedSalary = monthlyFixedSalary,
                dailyWage = dailyWage,
                shift1Wage = shift1Wage,
                shift2Wage = shift2Wage,
                shift3Wage = shift3Wage,
                goalBonusAmount = goalBonusAmount,
                facialBiometricEnabled = facialBiometricEnabled,
                assignedAdministratorId = assignedAdministratorId,
                assignedRaffleId = assignedRaffleId,
                whatsappContact = whatsappContact,
                fixedSalaryPeriod = fixedSalaryPeriod,
                biweeklyFixedSalary = biweeklyFixedSalary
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
        monthlyFixedSalary: Double = target.monthlyFixedSalary,
        shift1Wage: Double,
        shift2Wage: Double,
        shift3Wage: Double,
        goalBonusAmount: Double,
        newPassword: String,
        facialBiometricEnabled: Boolean,
        assignedRaffleId: String = target.assignedRaffleId,
        maxRotatorsQuota: Int = target.maxRotatorsQuota,
        twoFactorCode: String,
        whatsappContact: String = target.whatsappContact,
        fixedSalaryPeriod: FixedSalaryPeriod = target.fixedSalaryPeriodEnum,
        biweeklyFixedSalary: Double = target.biweeklyFixedSalary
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
                monthlyFixedSalary = monthlyFixedSalary,
                shift1Wage = shift1Wage,
                shift2Wage = shift2Wage,
                shift3Wage = shift3Wage,
                goalBonusAmount = goalBonusAmount,
                newPassword = newPassword,
                facialBiometricEnabled = facialBiometricEnabled,
                assignedRaffleId = assignedRaffleId,
                maxRotatorsQuota = maxRotatorsQuota,
                twoFactorCode = twoFactorCode,
                whatsappContact = whatsappContact,
                fixedSalaryPeriod = fixedSalaryPeriod,
                biweeklyFixedSalary = biweeklyFixedSalary
            ).onSuccess {
                _statusMsg.value = "Información de @${it.username} actualizada por Dueño (2FA)."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun changeOwnSellerPassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.changeOwnSellerPassword(
                actor = actor,
                currentPassword = currentPassword,
                newPassword = newPassword,
                confirmPassword = confirmPassword
            ).onSuccess { updatedUser ->
                _sessionUser.value = updatedUser
                _statusMsg.value = "Contraseña de @${updatedUser.username} actualizada con éxito. Su usuario se mantiene igual."
                registerUserInteraction()
                onSuccess()
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo actualizar la contraseña."
                onError(msg)
            }
        }
    }

    fun changeOwnAccountPassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.changeOwnAccountPassword(
                actor = actor,
                currentPassword = currentPassword,
                newPassword = newPassword,
                confirmPassword = confirmPassword
            ).onSuccess { updatedUser ->
                _sessionUser.value = updatedUser
                _statusMsg.value = "Contraseña de @${updatedUser.username} actualizada de forma segura. El usuario no fue modificado."
                registerUserInteraction()
                onSuccess()
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo actualizar la contraseña."
                onError(msg)
            }
        }
    }

    fun toggleUserAccess(target: UserEntity, active: Boolean) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.toggleUserAccess(actor, target, active)
                .onSuccess {
                    _statusMsg.value = if (active) "Acceso habilitado para ${target.username}." else "Usuario ${target.username} suspendido."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateAdminQuota(
        admin: UserEntity,
        newQuota: Int,
        newExpensePct: Double,
        newRotatorsQuota: Int = admin.maxRotatorsQuota
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateAdminQuotaAndExpense(actor, admin, newQuota, newRotatorsQuota, newExpensePct)
                .onSuccess {
                    _statusMsg.value = "Cuota de ${admin.fullName} actualizada: $newQuota puestos, $newRotatorsQuota rotadores, $newExpensePct% gastos."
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
        viewModelScope.launch {
            val verifiedClock = ensureVerifiedOnlineServerClock(forceFresh = true)
            val serverNow = verifiedClock?.strictOnlineServerMillis()
            if (serverNow == null) {
                _errorMsg.value = "No se pudo validar la hora del servidor de internet. Para finalizar el sorteo y declarar ganador se requiere la hora del servidor en línea, no la del dispositivo local."
                return@launch
            }
            repository.declareWinningNumber(actor, draw, winningNumber, serverNow)
                .onSuccess { updatedCount ->
                    val normalized = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
                    val tz = verifiedClock.authoritativeTimeZone()
                    val dateKey = com.example.data.repository.DailyDrawRegistryBuilder.dayKeyOf(serverNow, tz)
                    val negativeFindings = collectionInvoiceRepo.evaluateAndPersistNegativeSellerCajaAlerts(
                        actor = actor,
                        tenantId = draw.tenantId,
                        declaredDrawName = draw.name,
                        declaredDateKey = dateKey,
                        declaredWinningNumber = normalized,
                        serverNowMillis = serverNow,
                        timeZone = tz
                    )
                    val negAlertNote = if (negativeFindings.isNotEmpty()) {
                        " • ALERTA ROJA PRIORITARIA enviada al Administrador por ${negativeFindings.size} vendedor(es) con saldo negativo en Caja."
                    } else ""
                    _statusMsg.value = if (updatedCount > 0) {
                        "Ganador oficial Nº $normalized declarado para ${draw.name}. Se actualizaron $updatedCount registro(s) con el número ganador y premio calculado.$negAlertNote"
                    } else {
                        "Ganador oficial Nº $normalized declarado para ${draw.name}.$negAlertNote"
                    }
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun declareWinningNumberForDate(draw: DrawEntity, winningNumber: String, targetDateMillis: Long) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val verifiedClock = ensureVerifiedOnlineServerClock(forceFresh = true)
            val serverNow = verifiedClock?.strictOnlineServerMillis()
            if (serverNow == null) {
                _errorMsg.value = "No se pudo validar la hora del servidor de internet. Para finalizar el sorteo y declarar ganador se requiere la hora del servidor en línea, no la del dispositivo local."
                return@launch
            }
            repository.declareWinningNumberForDate(actor, draw, winningNumber, targetDateMillis, serverNow)
                .onSuccess { res ->
                    val normalized = winningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
                    val tz = verifiedClock.authoritativeTimeZone()
                    val dateKey = com.example.data.repository.DailyDrawRegistryBuilder.dayKeyOf(
                        targetDateMillis,
                        tz
                    )
                    val negativeFindings = collectionInvoiceRepo.evaluateAndPersistNegativeSellerCajaAlerts(
                        actor = actor,
                        tenantId = draw.tenantId,
                        declaredDrawName = draw.name,
                        declaredDateKey = dateKey,
                        declaredWinningNumber = normalized,
                        serverNowMillis = serverNow,
                        timeZone = tz
                    )
                    val negAlertNote = if (negativeFindings.isNotEmpty()) {
                        " • ALERTA ROJA PRIORITARIA enviada al Admin por ${negativeFindings.size} vendedor(es) con saldo negativo en Caja."
                    } else ""
                    val prizeTxt = formatNetCordobas(res.totalPrizeAmount)
                    val summarySuffix = "Boletos ganadores (Pendiente de Pago): ${res.pendingPayoutTicketCount}/${res.winningTicketCount} • Premio total: $prizeTxt • Puestos internos c/ ganador: ${res.internalBoothsWithWinnerCount}/${res.totalInternalBoothsCount}."
                    _statusMsg.value = if (res.wasModification) {
                        "Ganador de ${draw.name} ($dateKey) modificado a Nº $normalized. $summarySuffix ${res.notifiedAdminsCount} admin(s) notificados.$negAlertNote"
                    } else {
                        "Ganador Nº $normalized asignado a ${draw.name} ($dateKey). $summarySuffix$negAlertNote"
                    }
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun declareBoothLocalWinningNumberForDate(
        booth: BoothEntity,
        draw: DrawEntity,
        winningNumber: String,
        targetDateMillis: Long,
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val state = uiState.value
        val effectiveNow = state.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(state.authoritativeTimeZoneId)
        viewModelScope.launch {
            repository.declareBoothLocalWinningNumberForDate(
                actor = actor,
                booth = booth,
                draw = draw,
                winningNumber = winningNumber,
                targetDateMillis = targetDateMillis,
                serverNowMillis = effectiveNow,
                timeZone = tz
            ).onSuccess { res ->
                val negativeFindings = collectionInvoiceRepo.evaluateAndPersistNegativeSellerCajaAlerts(
                    actor = actor,
                    tenantId = booth.tenantId,
                    declaredDrawName = res.drawName,
                    declaredDateKey = res.dateKey,
                    declaredWinningNumber = res.winningNumber,
                    targetBoothIds = setOf(booth.id),
                    serverNowMillis = effectiveNow,
                    timeZone = tz
                )
                val negAlertNote = if (negativeFindings.isNotEmpty()) {
                    " • ALERTA ROJA enviada al Administrador por saldo negativo en Caja del vendedor."
                } else ""
                val prizeTxt = formatNetCordobas(res.totalPrizeAmount)
                val actionLabel = if (res.wasUpdate) "actualizado" else "registrado"
                _statusMsg.value = "Ganador local Nº ${res.winningNumber} $actionLabel para ${res.drawName} (${res.dateKey}). Boletos ganadores del puesto: ${res.winningTicketsCount} • Premio: $prizeTxt.$negAlertNote"
                registerUserInteraction()
                onSuccess()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun modifyWinningNumberByOwner(entry: DailyDrawRegistryEntity, newWinningNumber: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val verifiedClock = ensureVerifiedOnlineServerClock(forceFresh = true)
            val serverNow = verifiedClock?.strictOnlineServerMillis()
            if (serverNow == null) {
                _errorMsg.value = "No se pudo validar la hora del servidor de internet. Para modificar el ganador de un sorteo finalizado se requiere la hora del servidor en línea."
                return@launch
            }
            repository.modifyWinningNumberByOwner(actor, entry, newWinningNumber, serverNow)
                .onSuccess { res ->
                    val normalized = newWinningNumber.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
                    val tz = verifiedClock.authoritativeTimeZone()
                    val negativeFindings = collectionInvoiceRepo.evaluateAndPersistNegativeSellerCajaAlerts(
                        actor = actor,
                        tenantId = entry.tenantId,
                        declaredDrawName = entry.drawName,
                        declaredDateKey = entry.drawDateKey,
                        declaredWinningNumber = normalized,
                        serverNowMillis = serverNow,
                        timeZone = tz
                    )
                    val negAlertNote = if (negativeFindings.isNotEmpty()) {
                        " • ALERTA ROJA PRIORITARIA enviada al Admin por ${negativeFindings.size} vendedor(es) con saldo negativo en Caja."
                    } else ""
                    val prizeTxt = formatNetCordobas(res.totalPrizeAmount)
                    _statusMsg.value = "Dueño modificó ganador de ${entry.drawName} (${entry.drawDateKey}) a Nº $normalized. Boletos ganadores (Pendiente de Pago): ${res.pendingPayoutTicketCount}/${res.winningTicketCount} • Premio total: $prizeTxt • Puestos internos c/ ganador: ${res.internalBoothsWithWinnerCount}/${res.totalInternalBoothsCount}. ${res.notifiedAdminsCount} admin(s) notificados.$negAlertNote"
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
        physicalPrintEnabled: Boolean,
        qrPrintEnabled: Boolean = true,
        raffleNamePrintEnabled: Boolean = true,
        monthlyRentAmount: Double = 0.0,
        monthlyElectricityAmount: Double = 0.0
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.createBooth(
                actor, raffleId, name, location, receiptIconKey, customLogoUri, assignedSellerId, salesLimit,
                permittedDrawIds, drawSalesLimits, capMode, salesRegime, physicalPrintEnabled, qrPrintEnabled,
                raffleNamePrintEnabled, monthlyRentAmount, monthlyElectricityAmount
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
        physicalPrintEnabled: Boolean,
        qrPrintEnabled: Boolean = booth.qrPrintEnabled,
        raffleNamePrintEnabled: Boolean = booth.raffleNamePrintEnabled,
        monthlyRentAmount: Double = booth.monthlyRentAmount,
        monthlyElectricityAmount: Double = booth.monthlyElectricityAmount
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateBoothByAdmin(
                actor, booth, raffleId, name, location, receiptIconKey, customLogoUri, assignedSellerId, salesLimit,
                permittedDrawIds, drawSalesLimits, capMode, salesRegime, physicalPrintEnabled, qrPrintEnabled,
                raffleNamePrintEnabled, monthlyRentAmount, monthlyElectricityAmount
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
        isSuspended: Boolean,
        qrPrintEnabled: Boolean = booth.qrPrintEnabled,
        raffleNamePrintEnabled: Boolean = booth.raffleNamePrintEnabled
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.updateBoothConfig(
                actor, booth, salesRegime, capMode, physicalPrintEnabled, isSuspended, qrPrintEnabled, raffleNamePrintEnabled
            )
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
                        "Venta ${formatNetCordobas(receipt.totalAmount)} (${receipt.folioUuid.take(8).uppercase()})"
                    }
                )
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    /**
     * Validates and immediately persists (sells in real time) each valid POS entry under [draftFolioUuid].
     * Any rejected numbers are NOT added and their exact reasons are returned via [onResult].
     */
    fun addPosEntriesInRealTime(
        draw: DrawEntity,
        booth: BoothEntity?,
        draftFolioUuid: String,
        candidates: List<CartLineItem>,
        customer: CustomerEntity? = null,
        customerName: String = "",
        customerPhone: String = "",
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        onResult: (Prueba2Repository.RealTimePosAddResult) -> Unit,
        onError: (String) -> Unit
    ) {
        val seller = uiState.value.currentUser ?: return
        val isOnline = seller.isExemptOfflineUser() ||
            connectivityMonitor.status.value.isConnected ||
            connectivityMonitor.refreshNow()
        if (!isOnline) {
            onError("Sin conexión a internet: se requiere conexión activa para validar y vender números en tiempo real.")
            return
        }
        viewModelScope.launch {
            val (authoritativeNow, authoritativeTz) = resolveAuthoritativeTimeForAction(
                actor = seller,
                booth = booth,
                blockedAuditAction = "POS_SALE_BLOCKED_UNVERIFIED_SERVER_TIME",
                actionDescriptionEs = "agregar y validar números en '${draw.name}'"
            ) ?: run {
                onError("No se pudo verificar la hora oficial del servidor para validar el turno.")
                return@launch
            }

            repository.validateAndSellPosEntriesInRealTime(
                seller = seller,
                draw = draw,
                booth = booth,
                draftFolioUuid = draftFolioUuid,
                candidates = candidates,
                customer = customer,
                customerName = customerName,
                customerPhone = customerPhone,
                paymentMethod = paymentMethod,
                serverNowMillis = authoritativeNow,
                timeZone = authoritativeTz
            ).onSuccess { result ->
                if (result.addedLines.isNotEmpty()) {
                    registerUserInteraction()
                }
                onResult(result)
            }.onFailure { err ->
                onError(err.message ?: "No se pudo validar ni agregar el número.")
            }
        }
    }

    /**
     * Removes a single real-time sold draft line from the active POS digital invoice (releasing shift cap).
     */
    fun removePosDraftLine(
        draw: DrawEntity?,
        booth: BoothEntity?,
        draftFolioUuid: String,
        ticketSaleId: String,
        onError: (String) -> Unit
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.removeRealTimePosDraftLine(
                actor = actor,
                draw = draw,
                booth = booth,
                draftFolioUuid = draftFolioUuid,
                ticketSaleId = ticketSaleId
            ).onFailure { err ->
                onError(err.message ?: "No se pudo quitar la línea del boleto.")
            }
        }
    }

    /**
     * Discards an unfinalized real-time POS draft folio when switching draws or clearing a closed draw.
     */
    fun discardPosDraftFolio(draftFolioUuid: String) {
        if (draftFolioUuid.isBlank()) return
        viewModelScope.launch {
            repository.discardRealTimePosDraft(draftFolioUuid)
        }
    }

    /**
     * Persists customer, payment method, and loyalty selection onto active POS draft rows so
     * reopening the app after an unexpected close restores the exact in-progress sale.
     */
    fun syncPosDraftCheckoutMetadata(
        draftFolioUuid: String,
        customer: CustomerEntity?,
        customerName: String,
        customerPhone: String,
        paymentMethod: PaymentMethod,
        useLoyaltyFreeTicket: Boolean
    ) {
        val actor = uiState.value.currentUser ?: return
        if (draftFolioUuid.isBlank()) return
        viewModelScope.launch {
            runCatching {
                repository.updateRealTimePosDraftMetadata(
                    actor = actor,
                    draftFolioUuid = draftFolioUuid,
                    customer = customer,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    paymentMethod = paymentMethod,
                    useLoyaltyFreeTicket = useLoyaltyFreeTicket
                )
            }
        }
    }

    /**
     * Finalizes and emits an active real-time POS invoice whose lines were already validated and sold
     * upon adding, automatically printing the original physical ticket and opening the receipt detail.
     */
    fun finalizeRealTimePosInvoice(
        draw: DrawEntity,
        booth: BoothEntity?,
        draftFolioUuid: String,
        fallbackCart: List<CartLineItem>,
        customer: CustomerEntity? = null,
        customerName: String = "",
        customerPhone: String = "",
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        currency: CurrencyCode = CurrencyCode.NIO,
        useLoyaltyFreeTicket: Boolean = false,
        printContext: Context? = null,
        onSuccess: () -> Unit = {},
        onError: ((String) -> Unit)? = null
    ) {
        val seller = uiState.value.currentUser ?: return
        if (_isPosSaleInFlight.value) return
        val isOnline = seller.isExemptOfflineUser() ||
            connectivityMonitor.status.value.isConnected ||
            connectivityMonitor.refreshNow()
        if (!isOnline) {
            val msg = "Sin conexión a internet: se requiere conexión activa para emitir la factura."
            if (onError != null) onError(msg) else _errorMsg.value = msg
            return
        }
        _isPosSaleInFlight.value = true
        viewModelScope.launch {
            try {
                val (authoritativeNow, authoritativeTz) = resolveAuthoritativeTimeForAction(
                    actor = seller,
                    booth = booth,
                    blockedAuditAction = "POS_SALE_BLOCKED_UNVERIFIED_SERVER_TIME",
                    actionDescriptionEs = "emitir factura en '${draw.name}'"
                ) ?: run {
                    val err = _errorMsg.value
                    if (onError != null && !err.isNullOrBlank()) {
                        _errorMsg.value = null
                        onError(err)
                    }
                    return@launch
                }

                repository.finalizeRealTimePosInvoice(
                    seller = seller,
                    draw = draw,
                    booth = booth,
                    draftFolioUuid = draftFolioUuid,
                    fallbackCart = fallbackCart,
                    customer = customer,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    paymentMethod = paymentMethod,
                    currency = currency,
                    useLoyaltyFreeTicket = useLoyaltyFreeTicket,
                    serverNowMillis = authoritativeNow,
                    timeZone = authoritativeTz
                ).onSuccess { receipt ->
                    _lastReceipt.value = receipt
                    registerUserInteraction()
                    onSuccess()
                    // Dispatch thermal printing asynchronously so receipt presentation & cart reset are instantaneous
                    val baseLabel = if (useLoyaltyFreeTicket) {
                        "Boleto GRATIS (${receipt.folioUuid.take(8).uppercase()})"
                    } else {
                        "Venta ${formatNetCordobas(receipt.totalAmount)} (${receipt.folioUuid.take(8).uppercase()})"
                    }
                    val targetContext = printContext ?: getApplication()
                    viewModelScope.launch(Dispatchers.IO) {
                        autoPrintGeneratedOriginal(
                            actor = seller,
                            receipt = receipt,
                            printContext = targetContext,
                            baseSaleLabel = baseLabel
                        )
                    }
                }.onFailure { err ->
                    val msg = err.message ?: "No se pudo completar la venta."
                    if (onError != null) onError(msg) else _errorMsg.value = msg
                }
            } finally {
                _isPosSaleInFlight.value = false
            }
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
                        val paperSuffix = logPrintedTicketPaper(actor, receipt, prefs, isOriginal = true)
                        _statusMsg.value = "$baseSaleLabel: boleto original impreso en ${cfg.displayName}.$paperSuffix"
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
                val paperSuffix = logPrintedTicketPaper(actor, receipt, prefs, isOriginal = true)
                _statusMsg.value = "$baseSaleLabel e impresión original completada (${cfg.displayName}).$paperSuffix"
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
            "1 boleto (${formatNetCordobas(grandTotalCharged)})"
        } else {
            "$totalCount facturas independientes (${formatNetCordobas(grandTotalCharged)})"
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
                    logPrintedTicketPaper(actor, rec, prefs, isOriginal = true)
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
        printContext: Context? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val seller = uiState.value.currentUser ?: return
        if (!seller.isExemptOfflineUser() && !connectivityMonitor.refreshNow()) {
            val msg = "Sin conexión a internet: se requiere conexión activa para replicar y vender boletos."
            if (onError != null) onError(msg) else _errorMsg.value = msg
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
            ) ?: run {
                val err = _errorMsg.value
                if (onError != null && !err.isNullOrBlank()) {
                    _errorMsg.value = null
                    onError(err)
                }
                return@launch
            }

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
                val msg = err.message ?: "No se pudo replicar la venta."
                if (onError != null) onError(msg) else _errorMsg.value = msg
            }
        }
    }

    fun executeMultiDrawDirectSales(
        invoiceRequests: List<MultiDrawDirectInvoiceRequest>,
        booth: BoothEntity?,
        paymentMethod: PaymentMethod = PaymentMethod.CASH,
        customer: CustomerEntity? = null,
        customerName: String = "",
        customerPhone: String = "",
        printContext: Context? = null,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ) {
        val seller = uiState.value.currentUser ?: return
        if (!seller.isExemptOfflineUser() && !connectivityMonitor.refreshNow()) {
            val msg = "Sin conexión a internet: se requiere conexión activa para vender boletos."
            if (onError != null) onError(msg) else _errorMsg.value = msg
            viewModelScope.launch {
                runCatching {
                    repository.recordNoInternetBlockedAction(
                        actor = seller,
                        booth = booth,
                        action = "POS_SALE_BLOCKED_NO_INTERNET",
                        plainDetails = "Intento de venta multi-sorteo/fechas bloqueado por falta de internet: ${seller.fullName} (${seller.roleEnum.labelEs})."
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
                actionDescriptionEs = "emitir ventas en múltiples sorteos y fechas futuras"
            ) ?: run {
                val err = _errorMsg.value
                if (onError != null && !err.isNullOrBlank()) {
                    _errorMsg.value = null
                    onError(err)
                }
                return@launch
            }

            repository.executeMultiDrawDirectSales(
                seller = seller,
                booth = booth,
                invoiceRequests = invoiceRequests,
                paymentMethod = paymentMethod,
                customer = customer,
                customerName = customerName,
                customerPhone = customerPhone,
                serverNowMillis = authoritativeNow,
                timeZone = authoritativeTz
            ).onSuccess { multiResult ->
                _lastMultiDrawReceipt.value = multiResult
                autoPrintGeneratedOriginalsBatch(
                    actor = seller,
                    receipts = multiResult.receipts,
                    printContext = printContext ?: getApplication(),
                    grandTotalCharged = multiResult.grandTotalCharged
                )
                registerUserInteraction()
                onSuccess?.invoke()
            }.onFailure { err ->
                val msg = err.message ?: "No se pudieron emitir las facturas seleccionadas."
                if (onError != null) onError(msg) else _errorMsg.value = msg
            }
        }
    }

    fun createCustomer(name: String, phone: String) {
        val seller = uiState.value.currentUser ?: return
        val linkedBooth = uiState.value.booths.firstOrNull {
            it.tenantId == seller.tenantId &&
                (it.assignedSellerId == seller.id || (seller.assignedBoothId.isNotBlank() && it.id == seller.assignedBoothId))
        }
        val createdAtMillis = _serverClock.value.currentServerMillis()
        viewModelScope.launch {
            extRepository.createCustomer(
                seller = seller,
                booth = linkedBooth,
                name = name,
                phone = phone,
                createdAtMillis = createdAtMillis
            )
                .onSuccess { c ->
                    _lastCreatedCustomer.value = c
                    _statusMsg.value = "Cliente registrado con código único ${c.uniqueCode}."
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
                                val paperSuffix = logPrintedTicketPaper(actor, receipt, prefs, isOriginal = false)
                                _statusMsg.value = "Reimpresión #${receipt.reprintCount} enviada (${cfg.displayName} • ${cfg.shortSpecSummary}).$paperSuffix"
                            } else {
                                _errorMsg.value = errMsg ?: "No se completó la reimpresión del boleto."
                            }
                        }
                    }
                )
            ) {
                is PrintExecutionResult.Success -> {
                    val paperSuffix = logPrintedTicketPaper(actor, receipt, prefs, isOriginal = false)
                    _statusMsg.value = "Reimpresión #${receipt.reprintCount} impresa (${cfg.displayName} • ${cfg.shortSpecSummary}).$paperSuffix"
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
                    "${type.labelEs} registrado (C$) incluyendo ${formatNetCordobas(pendingPrizesAmount)} de premios Pendientes de Pago."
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
        val state = uiState.value
        val actor = state.currentUser ?: return
        val isNegativeCajaAlert = alert.category == SellerNegativeCajaAlertEngine.ALERT_CATEGORY_SELLER_NEGATIVE_CAJA
        val coveringInvoice = if (isNegativeCajaAlert) {
            SellerNegativeCajaAlertEngine.findCoveringPayoutInvoiceForAlert(
                alert = alert,
                invoices = state.scopedCollectionInvoices
            )
        } else null

        if (isNegativeCajaAlert && actor.roleEnum == UserRole.ADMINISTRATOR && coveringInvoice == null) {
            _errorMsg.value = "Primero debe generar la factura para enviarle el dinero al vendedor antes de cerrar esta alerta roja."
            return
        }

        val resolutionDetail = when {
            isNegativeCajaAlert && coveringInvoice != null ->
                "${actor.fullName} (Factura ${coveringInvoice.invoiceFolio})"
            else -> null
        }

        viewModelScope.launch {
            extRepository.resolveFraudAlert(actor, alert, resolutionDetail)
                .onSuccess {
                    _statusMsg.value = if (isNegativeCajaAlert && coveringInvoice != null) {
                        "Alerta roja de saldo negativo cerrada (Factura ${coveringInvoice.invoiceFolio} generada para envío de dinero al vendedor)."
                    } else if (isNegativeCajaAlert) {
                        "Alerta roja de saldo negativo cerrada y auditada."
                    } else {
                        "Alerta operativa resuelta y auditada."
                    }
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

    private suspend fun performFactoryDatabaseReset(customStatusMessage: String? = null) {
        withContext(Dispatchers.IO) {
            db.clearAllTables()
            externalCollectionDb.clearAllTables()
            runCatching {
                val brandDir = java.io.File(getApplication<Application>().filesDir, "brand_assets")
                if (brandDir.exists()) {
                    brandDir.deleteRecursively()
                }
            }
            repository.prefs.resetAllPreferencesToFactory(PreferencesStore.CURRENT_FACTORY_RESET_EPOCH)
            repository.ensureDefaultDatabaseSeeded()
        }
        inactivityJob?.cancel()
        offlineReportedForUserId = null
        lastTamperReportKey = ""
        lastTamperReportElapsedMs = 0L
        _sessionUser.value = null
        _activeTenantId.value = SecurityConstants.TENANT_INTERNAL
        _aiReport.value = null
        _aiLoading.value = false
        _lastReceipt.value = null
        _lastPrizeValidation.value = null
        _scannedTicketForReplication.value = null
        _qrLookupError.value = null
        _lastMultiDrawReceipt.value = null
        _lastCreatedCustomer.value = null
        _unprintedTicketsRedirectNotice.value = null
        _sessionExpired.value = false
        _errorMsg.value = null
        if (customStatusMessage != null) {
            _statusMsg.value = customStatusMessage
        }
    }

    fun factoryResetAllData(confirmationWord: String, onCompleted: () -> Unit = {}) {
        val actor = uiState.value.currentUser ?: return
        if (!actor.roleEnum.isExecutive) {
            _errorMsg.value = "Solo el Dueño o Ejecutivo puede restablecer la base de datos de fábrica."
            return
        }
        val normalized = confirmationWord.trim().uppercase(java.util.Locale.ROOT)
        if (normalized != "FABRICA" && normalized != "BORRAR") {
            _errorMsg.value = "Escriba FABRICA o BORRAR para confirmar el restablecimiento total."
            return
        }
        viewModelScope.launch {
            runCatching {
                performFactoryDatabaseReset(
                    customStatusMessage = "Base de datos limpiada y restablecida de fábrica."
                )
            }.onSuccess {
                onCompleted()
            }.onFailure { err ->
                _errorMsg.value = "Error al restablecer la base de datos: ${err.message}"
            }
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
                    val testCm = PaperRollConsumptionEngine.measureTestPageLengthCm(effectivePrefs)
                    val paperOutcome = extRepository.recordPhysicalPrintPaperConsumption(
                        actor = actor,
                        boothIdHint = null,
                        documentType = PaperRollConsumptionLogEntity.DOC_TEST_PRINT,
                        referenceId = "PRUEBA",
                        description = "Página de prueba de impresora ($boothName)",
                        printedCm = testCm,
                        copiesCount = 1
                    )
                    val suffix = formatPaperConsumptionSuffix(paperOutcome)
                    _statusMsg.value = "Prueba de impresión completada: ${res.message}$suffix"
                }
                is PrintExecutionResult.DispatchedToSystemDialog -> {
                    extRepository.emitPrinterTestPrint(actor)
                    val testCm = PaperRollConsumptionEngine.measureTestPageLengthCm(effectivePrefs)
                    extRepository.recordPhysicalPrintPaperConsumption(
                        actor = actor,
                        boothIdHint = null,
                        documentType = PaperRollConsumptionLogEntity.DOC_TEST_PRINT,
                        referenceId = "PRUEBA",
                        description = "Página de prueba de impresora ($boothName)",
                        printedCm = testCm,
                        copiesCount = 1
                    )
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
                            val paperSuffix = logPrintedTicketPaper(actor, receipt, prefs, isOriginal = true)
                            val okMsg = "Original del boleto #${folioUuid.take(8).uppercase()} impreso correctamente.$paperSuffix"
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
                    val paperSuffix = logPrintedTicketPaper(actor, receipt, prefs, isOriginal = true)
                    val okMsg = "Original del boleto #${folioUuid.take(8).uppercase()} impreso (${cfg.displayName}).$paperSuffix"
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
                        logPrintedTicketPaper(actor, rec, prefs, isOriginal = true)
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
                        logPrintedTicketPaper(actor, rec, prefs, isOriginal = rec.reprintCount == 0)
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
                            val paperSuffix = logPrintedTicketPaper(actor, effectiveReceipt, prefs, isOriginal = isOriginal)
                            _statusMsg.value = "Boleto #${receipt.folioUuid.take(8).uppercase()} impreso correctamente.$paperSuffix"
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
                    val paperSuffix = logPrintedTicketPaper(actor, effectiveReceipt, prefs, isOriginal = isOriginal)
                    _statusMsg.value = "Boleto #${receipt.folioUuid.take(8).uppercase()} impreso en ${cfg.displayName}.$paperSuffix"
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
                    val reportCm = PaperRollConsumptionEngine.measureReportLengthCm(
                        title = title,
                        subtitle = subtitle,
                        lines = lines,
                        footer = footer,
                        prefs = prefs
                    )
                    val paperOutcome = extRepository.recordPhysicalPrintPaperConsumption(
                        actor = actor,
                        boothIdHint = null,
                        documentType = PaperRollConsumptionLogEntity.DOC_REPORT,
                        referenceId = title.take(24),
                        description = "Reporte: $title (${lines.size} líneas)",
                        printedCm = reportCm,
                        copiesCount = 1
                    )
                    val paperSuffix = formatPaperConsumptionSuffix(paperOutcome)
                    repository.recordAudit(
                        actor = actor,
                        tenantId = actor.tenantId,
                        action = "REPORT_PRINTED",
                        entityType = "PRINTER",
                        entityId = title.take(24),
                        plainDetails = "Reporte '$title' impreso con configuración global (${prefs.printerConfig.displayName} • ${prefs.printerConfig.paperRollSize.widthMm}mm • ${"%.1f".format(reportCm)} cm de rollo)."
                    )
                    _statusMsg.value = "${res.message}$paperSuffix"
                }
                is PrintExecutionResult.DispatchedToSystemDialog -> {
                    val reportCm = PaperRollConsumptionEngine.measureReportLengthCm(
                        title = title,
                        subtitle = subtitle,
                        lines = lines,
                        footer = footer,
                        prefs = prefs
                    )
                    val paperOutcome = extRepository.recordPhysicalPrintPaperConsumption(
                        actor = actor,
                        boothIdHint = null,
                        documentType = PaperRollConsumptionLogEntity.DOC_REPORT,
                        referenceId = title.take(24),
                        description = "Reporte: $title (${lines.size} líneas)",
                        printedCm = reportCm,
                        copiesCount = 1
                    )
                    _statusMsg.value = "${res.message}${formatPaperConsumptionSuffix(paperOutcome)}"
                }
                is PrintExecutionResult.Failure -> {
                    _errorMsg.value = res.reason
                }
            }
            registerUserInteraction()
        }
    }

    private suspend fun logPrintedTicketPaper(
        actor: UserEntity,
        receipt: TicketReceiptResult,
        prefs: SystemPreferences,
        isOriginal: Boolean
    ): String {
        val boothIdHint = uiState.value.tickets
            .firstOrNull { it.ticketFolioUuid == receipt.folioUuid }
            ?.boothId
            ?.takeIf { it.isNotBlank() }
        val printedCm = PaperRollConsumptionEngine.measureTicketLengthCm(
            receipt = receipt,
            prefs = prefs,
            isOriginal = isOriginal
        )
        val shortFolio = receipt.folioUuid.take(8).uppercase()
        val docType = if (isOriginal) {
            PaperRollConsumptionLogEntity.DOC_ORIGINAL_TICKET
        } else {
            PaperRollConsumptionLogEntity.DOC_REPRINT
        }
        val desc = if (isOriginal) {
            "Boleto #$shortFolio (${receipt.drawName} • ${receipt.items.size} núm.)"
        } else {
            "Reimpresión #${receipt.reprintCount} de #$shortFolio (${receipt.drawName})"
        }
        val outcome = extRepository.recordPhysicalPrintPaperConsumption(
            actor = actor,
            boothIdHint = boothIdHint,
            documentType = docType,
            referenceId = shortFolio,
            description = desc,
            printedCm = printedCm,
            copiesCount = prefs.printerConfig.copiesCount.coerceIn(1, 3)
        )
        return formatPaperConsumptionSuffix(outcome)
    }

    private fun formatPaperConsumptionSuffix(
        outcome: OperationsExtendedRepository.PaperPrintConsumptionOutcome
    ): String {
        return when {
            outcome.emergencyAlertTriggered && outcome.isDepleted ->
                " • Papel: ${"%.1f".format(outcome.printedCm)} cm • ¡ROLLO AGOTADO! Emergencia enviada al Administrador."
            outcome.emergencyAlertTriggered ->
                " • Papel: ${"%.1f".format(outcome.printedCm)} cm (restan ${"%.2f".format(outcome.remainingRolls)} rollos) • ¡Alerta de emergencia enviada al Administrador!"
            outcome.isBoothConfigured ->
                " • Papel: ${"%.1f".format(outcome.printedCm)} cm (restan ${"%.2f".format(outcome.remainingRolls)} rollos)"
            else ->
                " • Papel registrado: ${"%.1f".format(outcome.printedCm)} cm"
        }
    }

    fun configureBoothPaperRolls(
        booth: BoothEntity,
        assignedRollsCount: Int,
        rollWidthCm: Double,
        rollLengthCm: Double,
        minRollsThreshold: Double,
        resetConsumptionCounter: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.configureBoothPaperRolls(
                actor = actor,
                booth = booth,
                assignedRollsCount = assignedRollsCount,
                rollWidthCm = rollWidthCm,
                rollLengthCm = rollLengthCm,
                minRollsThreshold = minRollsThreshold,
                resetConsumptionCounter = resetConsumptionCounter
            ).onSuccess { cfg ->
                _statusMsg.value = "Rollos configurados para ${booth.name}: ${cfg.assignedRollsCount} rollo(s) de ${cfg.rollWidthCm}×${cfg.rollLengthCm} cm (Mínimo alerta: ${cfg.minRollsThreshold})."
                registerUserInteraction()
                onSuccess()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo guardar la configuración de rollos."
            }
        }
    }

    fun restockBoothPaperRolls(
        booth: BoothEntity,
        addedRollsCount: Int,
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.restockBoothPaperRolls(
                actor = actor,
                booth = booth,
                addedRollsCount = addedRollsCount
            ).onSuccess { cfg ->
                val remCm = (cfg.totalAssignedCm - cfg.totalConsumedCm).coerceAtLeast(0.0)
                val remRolls = if (cfg.rollLengthCm > 0.0) remCm / cfg.rollLengthCm else 0.0
                _statusMsg.value = "Reabastecidos +$addedRollsCount rollo(s) en ${booth.name}. Disponible ahora: ${"%.2f".format(remRolls)} rollos (${"%.1f".format(remCm)} cm)."
                registerUserInteraction()
                onSuccess()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo reabastecer los rollos."
            }
        }
    }

    fun assignPaperRollsToAdmin(
        targetAdmin: UserEntity,
        quantityRolls: Int,
        rollWidthCm: Double,
        rollLengthCm: Double,
        unitCostPerRoll: Double,
        paperTypeDetail: String,
        notes: String = "",
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.assignPaperRollsToAdmin(
                actor = actor,
                targetAdmin = targetAdmin,
                quantityRolls = quantityRolls,
                rollWidthCm = rollWidthCm,
                rollLengthCm = rollLengthCm,
                unitCostPerRoll = unitCostPerRoll,
                paperTypeDetail = paperTypeDetail,
                notes = notes
            ).onSuccess { assigned ->
                _statusMsg.value = "Caja asignó ${assigned.quantityRolls} rollo(s) a ${assigned.adminName} (${formatNetCordobas(assigned.unitCostPerRoll)}/rollo • Total ${formatNetCordobas(assigned.totalCost)})."
                registerUserInteraction()
                onSuccess()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudieron asignar los rollos al Administrador."
            }
        }
    }

    fun registerInternalPaperRollsByCommissionAdmin(
        quantityRolls: Int,
        rollWidthCm: Double,
        rollLengthCm: Double,
        unitCostPerRoll: Double = 0.0,
        paperTypeDetail: String = "",
        notes: String = "",
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.registerSelfInternalPaperRollsByCommissionAdmin(
                actor = actor,
                quantityRolls = quantityRolls,
                rollWidthCm = rollWidthCm,
                rollLengthCm = rollLengthCm,
                unitCostPerRoll = unitCostPerRoll,
                paperTypeDetail = paperTypeDetail,
                notes = notes
            ).onSuccess { added ->
                _statusMsg.value = "Agregados +${added.quantityRolls} rollo(s) internos al stock del Administrador (${added.paperTypeDetail}) listos para distribuir a sus puestos."
                registerUserInteraction()
                onSuccess()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudieron registrar los rollos internos."
            }
        }
    }

    fun distributeAdminPaperRollsToBooth(
        targetBooth: BoothEntity,
        quantityRolls: Int,
        preferredAssignmentId: String? = null,
        minRollsThresholdForNewConfig: Double = 2.0,
        notes: String = "",
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.distributeAdminPaperRollsToBooth(
                actor = actor,
                targetBooth = targetBooth,
                quantityRolls = quantityRolls,
                preferredAssignmentId = preferredAssignmentId,
                minRollsThresholdForNewConfig = minRollsThresholdForNewConfig,
                notes = notes
            ).onSuccess { dist ->
                _statusMsg.value = "Distribuidos ${dist.quantityRolls} rollo(s) al puesto ${dist.boothName} (${formatNetCordobas(dist.unitCostPerRoll)}/rollo • Total ${formatNetCordobas(dist.totalCost)})."
                registerUserInteraction()
                onSuccess()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudieron distribuir los rollos al puesto."
            }
        }
    }

    fun recordAdminUtileriaExpense(
        booth: BoothEntity,
        expenseDateKey: String,
        expenseDateMillis: Long,
        itemType: UtileriaItemType,
        amount: Double,
        description: String,
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.recordAdminUtileriaExpense(
                actor = actor,
                booth = booth,
                expenseDateKey = expenseDateKey,
                expenseDateMillis = expenseDateMillis,
                itemType = itemType,
                amount = amount,
                description = description
            ).onSuccess { saved ->
                _statusMsg.value = "Utilería registrada: ${saved.itemTypeEnum.labelEs} (${formatNetCordobas(saved.amount)}) para ${saved.boothName}."
                registerUserInteraction()
                onSuccess()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo registrar el gasto de utilería."
            }
        }
    }

    fun deleteAdminUtileriaExpense(
        expense: AdminUtileriaExpenseEntity,
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            extRepository.deleteAdminUtileriaExpense(actor = actor, expense = expense)
                .onSuccess {
                    _statusMsg.value = "Registro de utilería (${expense.itemTypeEnum.labelEs}) eliminado."
                    registerUserInteraction()
                    onSuccess()
                }
                .onFailure { err ->
                    _errorMsg.value = err.message ?: "No se pudo eliminar el registro de utilería."
                }
        }
    }

    fun emitPrinterTestPrint(printContext: Context? = null) {
        val actor = uiState.value.currentUser ?: return
        if (printContext != null) {
            val booth = uiState.value.scopedBooths.firstOrNull { it.assignedSellerId == actor.id }
                ?: uiState.value.scopedBooths.firstOrNull()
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

    fun assignRotatorToBooth(
        booth: BoothEntity,
        rotator: UserEntity,
        allDraws: Boolean,
        selectedDrawId: String? = null,
        selectedDrawIds: List<String> = emptyList(),
        startDateKey: String,
        endDateKey: String,
        ratePerDraw: Double,
        notes: String = "",
        onSuccess: (() -> Unit)? = null
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
            val nowMs = _serverClock.value.currentServerMillis()
            repository.assignRotatorToBooth(
                actor = actor,
                booth = booth,
                rotator = rotator,
                allDraws = allDraws,
                selectedDrawId = selectedDrawId,
                selectedDrawIds = selectedDrawIds,
                startDateKey = startDateKey,
                endDateKey = endDateKey,
                ratePerDraw = ratePerDraw,
                notes = notes,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { assignment ->
                val vig = RotatorAssignmentEngine.formatVigenciaRange(assignment.startDateKey, assignment.endDateKey)
                _statusMsg.value = "Rotador ${rotator.fullName} asignado a '${booth.name}' (${assignment.targetDrawNames} • Vigencia: $vig). Al vencer volverá a ${assignment.previousSellerName}."
                registerUserInteraction()
                onSuccess?.invoke()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun cancelRotatorBoothAssignment(assignment: RotatorBoothAssignmentEntity) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
            val nowMs = _serverClock.value.currentServerMillis()
            repository.cancelRotatorBoothAssignment(
                actor = actor,
                assignment = assignment,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess {
                _statusMsg.value = "Asignación temporal finalizada. '${assignment.boothName}' restituido al vendedor titular ${assignment.previousSellerName}."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun syncRotatorAssignmentsLifecycle(@Suppress("UNUSED_PARAMETER") serverNowMillis: Long? = null) {
        val tenantId = uiState.value.activeTenantId
        if (tenantId.isBlank()) return
        viewModelScope.launch {
            runCatching {
                val verifiedClock = ensureVerifiedOnlineServerClock(forceFresh = false) ?: return@runCatching
                val verifiedNow = verifiedClock.strictOnlineServerMillis() ?: return@runCatching
                repository.syncRotatorAssignmentsLifecycle(
                    tenantId = tenantId,
                    serverNowMillis = verifiedNow,
                    timeZone = verifiedClock.authoritativeTimeZone()
                )
            }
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
                    _statusMsg.value = "Abono de ${formatNetCordobas(paymentAmount)} aplicado al préstamo de ${loan.employeeName}."
                    registerUserInteraction()
                }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun createInternalLoanByHr(
        employee: UserEntity,
        principal: Double,
        interestPct: Double,
        durationPeriods: Int,
        frequency: LoanPaymentFrequency,
        repaymentMode: LoanRepaymentMode,
        notes: String = "",
        debitCajaIfInsufficient: Boolean = false,
        customCajaTransferAmount: Double = 0.0,
        onResult: (LoanCreationResult) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.createInternalLoanByHr(
                actor = actor,
                employee = employee,
                principal = principal,
                interestRatePct = interestPct,
                durationPeriods = durationPeriods,
                frequency = frequency,
                repaymentMode = repaymentMode,
                notes = notes,
                debitCajaIfInsufficient = debitCajaIfInsufficient,
                customCajaTransferAmount = customCajaTransferAmount,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { result ->
                _statusMsg.value = if (result.cajaDebitReport != null) {
                    "Débito de Caja (${formatNetCordobas(result.cajaDebitReport.amountDebited)}) y préstamo ${result.loan.displayFolio} desembolsado para ${employee.fullName}."
                } else {
                    "Préstamo ${result.loan.displayFolio} por ${formatNetCordobas(result.loan.principalAmount)} desembolsado para ${employee.fullName}."
                }
                registerUserInteraction()
                onResult(result)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun transferCajaToLoanFund(
        amount: Double,
        reason: String = "Fondeo para administración de préstamos RRHH",
        onResult: (CajaToLoanFundDebitReport) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tenantId = uiState.value.activeTenantId
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.transferCajaToLoanFund(
                actor = actor,
                tenantId = tenantId,
                amount = amount,
                reason = reason,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { report ->
                _statusMsg.value = "Débito de Caja ${report.folioNumber} por ${formatNetCordobas(report.amountDebited)} acreditado al Fondo de Préstamos."
                registerUserInteraction()
                onResult(report)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun requestCajaDebitForLoanFund(
        requestedAmount: Double,
        targetEmployee: UserEntity?,
        reason: String,
        onCreated: (CajaLoanFundRequestEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tenantId = uiState.value.activeTenantId
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.createCajaLoanFundDebitRequest(
                actor = actor,
                tenantId = tenantId,
                requestedAmount = requestedAmount,
                targetEmployee = targetEmployee,
                reason = reason,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { req ->
                _statusMsg.value = "Solicitud ${req.folioNumber} por ${formatNetCordobas(req.requestedAmount)} enviada al Departamento de Caja."
                registerUserInteraction()
                onCreated(req)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun resolveCajaLoanDebitRequest(
        requestId: String,
        approve: Boolean,
        decisionNote: String = "",
        onApprovedReport: (CajaToLoanFundDebitReport) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.resolveCajaLoanFundDebitRequest(
                actor = actor,
                requestId = requestId,
                approve = approve,
                decisionNote = decisionNote,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { report ->
                if (report != null) {
                    _statusMsg.value = "Giro ${report.folioNumber} por ${formatNetCordobas(report.amountDebited)} transferido de Caja al Fondo de Préstamos RRHH."
                    onApprovedReport(report)
                } else {
                    _statusMsg.value = "Solicitud de débito rechazada en Departamento de Caja."
                }
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun updateUserMenuLayout(
        transform: (UserMenuLayoutPreferences) -> UserMenuLayoutPreferences,
        feedbackMessage: String? = null
    ) {
        val user = uiState.value.currentUser ?: return
        val current = uiState.value.systemPrefs.menuLayoutForUser(user.id)
        val updated = transform(current)
        viewModelScope.launch {
            repository.saveUserMenuLayout(user.id, updated)
            if (!feedbackMessage.isNullOrBlank()) {
                _statusMsg.value = feedbackMessage
            }
            registerUserInteraction()
        }
    }

    fun resetUserMenuLayout() {
        val user = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.resetUserMenuLayout(user.id)
            _statusMsg.value = "Ubicación y orden de menús restablecidos al diseño predeterminado."
            registerUserInteraction()
        }
    }

    fun recordLoanPayment(
        loan: InternalLoanEntity,
        paymentKind: LoanPaymentKind,
        capitalAmount: Double = 0.0,
        interestAmount: Double = 0.0,
        periodLabel: String = "",
        notes: String = "",
        onSuccess: (LoanPaymentReceiptData) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.recordLoanPayment(
                actor = actor,
                loan = loan,
                paymentKind = paymentKind,
                capitalAmount = capitalAmount,
                interestAmount = interestAmount,
                periodLabel = periodLabel,
                notes = notes,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { receipt ->
                _statusMsg.value = if (receipt.isLoanCancelledPayoff) {
                    "Préstamo ${loan.displayFolio} (${loan.employeeName}) CANCELADO en su totalidad. Recibo ${receipt.receiptFolio} listo."
                } else {
                    "${paymentKind.labelEs} aplicado al préstamo ${loan.displayFolio} (${loan.employeeName}). Saldo restante: ${formatNetCordobas(receipt.newRemainingBalance)}."
                }
                registerUserInteraction()
                onSuccess(receipt)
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

    // --- Admin ↔ Seller ↔ Caja Collection Invoices & Admin Cash Accounting ---
    fun generateCollectionInvoice(
        overview: BoothCollectionOverview,
        adminNegativeCoverAmount: Double = 0.0,
        selectedReclaimedPrizes: List<PendingPayoutInCollectedDrawTicket> = emptyList(),
        adminDiscounts: List<InvoiceDiscountDraft> = emptyList()
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
            collectionInvoiceRepo.generateCollectionInvoice(
                actor = actor,
                overview = overview,
                adminNegativeCoverAmount = adminNegativeCoverAmount,
                selectedReclaimedPrizes = selectedReclaimedPrizes,
                adminDiscounts = adminDiscounts,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { inv ->
                val reclaimedNote = if (inv.reclaimedPendingPrizesCount > 0) {
                    " Incluye ${inv.reclaimedPendingPrizesCount} premio(s) pendiente(s) requerido(s) (+${formatNetCordobas(inv.reclaimedPendingPrizesAmount)})."
                } else ""
                val discountNote = if (inv.adminDiscountAmount > 0.0) {
                    " Desc. utilería: -${formatNetCordobas(inv.adminDiscountAmount)}."
                } else ""
                val loanNote = if (inv.loanInstallmentDeductionAmount > 0.005) {
                    " Cuota préstamo deducida de comisión: ${formatNetCordobas(inv.loanInstallmentDeductionAmount)}."
                } else ""
                _statusMsg.value = if (inv.isNegativeBalance) {
                    "Factura ${inv.invoiceFolio} enviada a ${inv.sellerName} en C$ 0 (aporte Admin ${formatNetCordobas(inv.adminNegativeCoverAmount)}). Ya puede cerrar la alerta roja de saldo negativo.$loanNote$discountNote$reclaimedNote"
                } else {
                    "Factura ${inv.invoiceFolio} enviada al Área de Caja de ${inv.sellerName} por ${formatNetCordobas(inv.finalPayableAmount)}.$loanNote$discountNote$reclaimedNote"
                }
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun sellerSubmitInvoiceDiscountForValidation(
        invoiceId: String,
        newManualDiscounts: List<InvoiceDiscountDraft>,
        newDiscountedReclaimedPrizeIds: List<String> = emptyList(),
        sellerManualDiscountType: InvoiceDiscountType? = null,
        discountDetail: String = ""
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
            collectionInvoiceRepo.sellerSubmitInvoiceDiscountForValidation(
                seller = actor,
                invoiceId = invoiceId,
                newManualDiscounts = newManualDiscounts,
                newDiscountedReclaimedPrizeIds = newDiscountedReclaimedPrizeIds,
                sellerManualDiscountType = sellerManualDiscountType,
                discountDetail = discountDetail,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { inv ->
                _statusMsg.value = "Factura ${inv.invoiceFolio} enviada al Administrador para validar descuento. Podrás pagarla cuando el Administrador acepte o elimine el cambio."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun adminResolveSellerInvoiceDiscountAndResend(
        invoiceId: String,
        acceptedDiscountIds: Set<String>,
        adminNote: String = ""
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.adminResolveSellerInvoiceDiscountAndResend(
                admin = actor,
                invoiceId = invoiceId,
                acceptedDiscountIds = acceptedDiscountIds,
                adminNote = adminNote,
                serverNowMillis = nowMs
            ).onSuccess { inv ->
                _statusMsg.value = "Factura ${inv.invoiceFolio} reenviada al vendedor por ${formatNetCordobas(inv.finalPayableAmount)} para que proceda con el pago."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun sellerPayCollectionInvoice(
        invoiceId: String,
        sellerDiscountAmount: Double,
        sellerDiscountDetail: String,
        confirmZeroNegativeReceipt: Boolean,
        discountedReclaimedPrizeIds: List<String> = emptyList(),
        sellerManualDiscountType: InvoiceDiscountType? = null,
        sellerManualDiscounts: List<InvoiceDiscountDraft> = emptyList()
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
            collectionInvoiceRepo.sellerPayOrConfirmInvoice(
                seller = actor,
                invoiceId = invoiceId,
                sellerDiscountAmount = sellerDiscountAmount,
                sellerDiscountDetail = sellerDiscountDetail,
                confirmZeroNegativeReceipt = confirmZeroNegativeReceipt,
                discountedReclaimedPrizeIds = discountedReclaimedPrizeIds,
                sellerManualDiscountType = sellerManualDiscountType,
                sellerManualDiscounts = sellerManualDiscounts,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { inv ->
                _statusMsg.value = "Factura ${inv.invoiceFolio} procesada: ${inv.pendingDrawsCount} sorteo(s) actualizados a Cobrado. Estado: Pendiente por Confirmar por Administrador."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun evaluateCollectionInvoiceDiscount(
        discountId: String,
        status: InvoiceDiscountEvaluationStatus,
        note: String = ""
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.evaluateCollectionInvoiceDiscount(
                actor = actor,
                discountId = discountId,
                status = status,
                note = note,
                serverNowMillis = nowMs
            ).onSuccess { item ->
                _statusMsg.value = "Descuento (${item.discountTypeLabel} • ${item.boothName}) marcado como: ${item.evaluationStatusEnum.labelEs}."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun cajaRequestReclaimedPrizeReversal(
        reclaimedPrizeId: String,
        reason: String
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.cajaRequestReclaimedPrizeReversal(
                actor = actor,
                reclaimedPrizeId = reclaimedPrizeId,
                reason = reason,
                serverNowMillis = nowMs
            ).onSuccess { rec ->
                _statusMsg.value = "Solicitud de reversión enviada a Gerencia/Dueño para el boleto ${rec.shortFolio} (${formatNetCordobas(rec.prizeAmount)})."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun executiveDecideReclaimedPrizeReversal(
        reclaimedPrizeId: String,
        approve: Boolean,
        note: String = ""
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.executiveDecideReclaimedPrizeReversal(
                actor = actor,
                reclaimedPrizeId = reclaimedPrizeId,
                approve = approve,
                note = note,
                serverNowMillis = nowMs
            ).onSuccess { rec ->
                _statusMsg.value = if (approve) {
                    "Salida de Caja AUTORIZADA para premio ${rec.shortFolio} (${formatNetCordobas(rec.prizeAmount)}). Dinero liberado a Administrador ${rec.adminName}."
                } else {
                    "Solicitud de reversión rechazada para premio ${rec.shortFolio}. El dinero permanece en custodia de Caja."
                }
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun adminDeliverReversedPrizeToSeller(reclaimedPrizeId: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.adminDeliverReversedPrizeToSeller(
                actor = actor,
                reclaimedPrizeId = reclaimedPrizeId,
                serverNowMillis = nowMs
            ).onSuccess { rec ->
                _statusMsg.value = "Dinero revertido (${formatNetCordobas(rec.prizeAmount)}) del boleto ${rec.shortFolio} entregado al Vendedor ${rec.sellerName}."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun adminCreateReclaimedPrizeReturnInvoice(
        reclaimedPrizeId: String,
        reasonNote: String = "",
        onCreated: (ReclaimedPrizeReturnInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
            collectionInvoiceRepo.adminCreateReclaimedPrizeReturnInvoice(
                actor = actor,
                reclaimedPrizeId = reclaimedPrizeId,
                reasonNote = reasonNote,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { created ->
                _statusMsg.value = "Factura de devolución ${created.returnInvoiceFolio} generada (${formatNetCordobas(created.prizeAmount)}) y enviada al Vendedor ${created.sellerName} para su confirmación."
                registerUserInteraction()
                onCreated(created)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun sellerConfirmReclaimedPrizeReturnInvoice(
        returnInvoiceId: String,
        confirmationNote: String = "",
        onConfirmed: (ReclaimedPrizeReturnInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.sellerConfirmReclaimedPrizeReturnInvoice(
                seller = actor,
                returnInvoiceId = returnInvoiceId,
                confirmationNote = confirmationNote,
                serverNowMillis = nowMs
            ).onSuccess { confirmed ->
                _statusMsg.value = "Recepción confirmada (${confirmed.returnInvoiceFolio}) • Premio ${formatNetCordobas(confirmed.prizeAmount)} del boleto ${confirmed.shortFolio} devuelto y habilitado para pago."
                registerUserInteraction()
                onConfirmed(confirmed)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun adminCancelReclaimedPrizeReturnInvoice(
        returnInvoiceId: String,
        cancellationReason: String = "",
        onCancelled: (ReclaimedPrizeReturnInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.adminCancelReclaimedPrizeReturnInvoice(
                actor = actor,
                returnInvoiceId = returnInvoiceId,
                cancellationReason = cancellationReason,
                serverNowMillis = nowMs
            ).onSuccess { cancelled ->
                _statusMsg.value = "Factura de devolución ${cancelled.returnInvoiceFolio} anulada. El premio volvió a custodia previa."
                registerUserInteraction()
                onCancelled(cancelled)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun acknowledgeAdminPrizeReturnConfirmation(returnInvoiceId: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            collectionInvoiceRepo.acknowledgeAdminPrizeReturnConfirmation(
                actor = actor,
                returnInvoiceId = returnInvoiceId
            ).onSuccess {
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun printReclaimedPrizeReturnInvoice(
        printContext: Context,
        invoice: ReclaimedPrizeReturnInvoiceEntity
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = ReclaimedPrizeMovementReportEngine.buildReturnInvoicePrintableLines(
            invoice = invoice,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "FACTURA DEVOLUCION PREMIO ${invoice.returnInvoiceFolio}",
            subtitle = "${invoice.boothName} • ${invoice.sellerName}",
            lines = lines,
            footer = "Comprobante Oficial de Devolución de Premio Requerido"
        )
    }

    fun printReclaimedPrizeMovementReport(
        printContext: Context,
        snapshot: ReclaimedPrizeMovementReportSnapshot,
        periodLabel: String
    ) {
        val actor = uiState.value.currentUser ?: return
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = ReclaimedPrizeMovementReportEngine.buildMovementReportPrintableLines(
            snapshot = snapshot,
            periodLabel = periodLabel,
            adminName = actor.fullName,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "REPORTE MOVIMIENTOS PREMIOS REQUERIDOS - DEVOLUCION",
            subtitle = "Periodo: $periodLabel • ${actor.fullName}",
            lines = lines,
            footer = "Reporte Oficial de Facturas de Movimiento de Premios Requeridos y Devolución"
        )
    }

    fun adminAcceptCollectionInvoice(invoiceId: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.adminAcceptInvoicePayment(
                admin = actor,
                invoiceId = invoiceId,
                serverNowMillis = nowMs
            ).onSuccess { inv ->
                if (inv.isNegativeBalance) {
                    collectionInvoiceRepo.autoResolveNegativeCajaAlertsForBooth(
                        tenantId = inv.tenantId,
                        boothId = inv.boothId,
                        resolvedByName = "Cubierto en factura ${inv.invoiceFolio} (${actor.fullName})"
                    )
                }
                _statusMsg.value = "Pago confirmado (${inv.invoiceFolio}) -> Actualizado a Pago Recibido y mensaje de prioridad enviado al Vendedor."
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun acknowledgeSellerConfirmedInvoice(invoiceId: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            collectionInvoiceRepo.acknowledgeSellerConfirmedInvoice(
                seller = actor,
                invoiceId = invoiceId
            ).onSuccess {
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun deliverCollectionInvoicesToTreasury(
        targetAdminId: String,
        targetAdminName: String,
        invoicesToDeliver: List<CollectionInvoiceEntity>,
        deliveryNotes: String = ""
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.deliverAdminCollectionsToTreasury(
                actor = actor,
                targetAdminId = targetAdminId,
                targetAdminName = targetAdminName,
                invoicesToDeliver = invoicesToDeliver,
                deliveryNotes = deliveryNotes,
                serverNowMillis = nowMs
            ).onSuccess { (updatedList, handover) ->
                val targetAdmin = uiState.value.users.firstOrNull { it.id == targetAdminId }
                val fallbackReq = CollectionInvoiceEngine.computeAdminTreasuryRequirement(
                    admin = targetAdmin,
                    invoices = updatedList
                )
                val netDelivered = handover?.netAmount ?: fallbackReq.requiredByCajaAmount
                _statusMsg.value = "${updatedList.size} factura(s) actualizadas a Facturas Entregadas • Total requerido/transferido a Caja: ${formatNetCordobas(netDelivered.coerceAtLeast(0.0))}."
                syncDailyDrawRegistry(nowMs)
                registerUserInteraction()
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun printCollectionInvoiceReport(
        printContext: Context,
        invoice: CollectionInvoiceEntity
    ) {
        val actor = uiState.value.currentUser ?: return
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = CollectionInvoiceEngine.buildPrintableReportLines(
            invoice = invoice,
            viewerRole = actor.roleEnum,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "FACTURA DE COBRO ${invoice.invoiceFolio}",
            subtitle = "${invoice.boothName} (${invoice.boothCode}) • ${invoice.sellerName}",
            lines = lines,
            footer = "Comprobante Oficial de Liquidación de Sorteos"
        )
    }

    fun deleteUnpaidPendingCollectionInvoice(
        invoiceId: String,
        deletionReason: String = "",
        onDeleted: (DeletedPendingInvoiceReport) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
            collectionInvoiceRepo.deleteUnpaidPendingCollectionInvoice(
                actor = actor,
                invoiceId = invoiceId,
                deletionReason = deletionReason,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { report ->
                _statusMsg.value = "Factura pendiente ${report.invoiceFolio} eliminada y revertida. Reporte ${report.reportFolio} generado."
                registerUserInteraction()
                onDeleted(report)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun printDeletedInvoiceReport(
        printContext: Context,
        report: DeletedPendingInvoiceReport
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = CollectionInvoiceEngine.buildDeletedInvoiceReportLines(
            report = report,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "ELIMINACIÓN FACTURA ${report.invoiceFolio}",
            subtitle = "${report.boothName} (${report.boothCode}) • ${report.reportFolio}",
            lines = lines,
            footer = "Reporte Oficial de Reversión de Factura Pendiente por Cobrar"
        )
    }

    fun collectRotatorCash(
        workspace: RotatorCollectionWorkspace,
        notes: String = "",
        onCollected: (RotatorCashCollectionEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tenantId = uiState.value.activeTenantId
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.collectRotatorCash(
                actor = actor,
                tenantId = tenantId,
                workspace = workspace,
                notes = notes,
                serverNowMillis = nowMs
            ).onSuccess { record ->
                _statusMsg.value = "Cobro Rotador ${record.collectionFolio} registrado y recibido: ${formatNetCordobas(record.netCollectedAmount)} de ${record.rotatorName}."
                registerUserInteraction()
                onCollected(record)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun printRotatorCollectionReport(
        printContext: Context,
        record: RotatorCashCollectionEntity
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = RotatorCollectionEngine.buildPrintableDeliveryReportLines(
            record = record,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "ENTREGA ROTADOR ${record.collectionFolio}",
            subtitle = "${record.rotatorName} • Recibe: ${record.adminName}",
            lines = lines,
            footer = "Comprobante Oficial de Cobro y Entrega de Rotador (Auditoría)"
        )
    }

    fun printLiveRotatorPendingReport(
        printContext: Context,
        workspace: RotatorCollectionWorkspace
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val lines = RotatorCollectionEngine.buildPrintableLivePendingReportLines(
            workspace = workspace,
            serverNowMillis = nowMs,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "PENDIENTE ENTREGA ROTADOR",
            subtitle = "${workspace.rotatorName} • Admin: ${workspace.adminName}",
            lines = lines,
            footer = "Estado de Cuenta Pendiente de Entrega del Rotador"
        )
    }

    fun requestRotatorCashInvoice(
        workspace: RotatorCollectionWorkspace,
        notes: String = "",
        onCreated: (RotatorCashCollectionEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tenantId = uiState.value.activeTenantId
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.requestRotatorCashInvoice(
                actor = actor,
                tenantId = tenantId,
                workspace = workspace,
                notes = notes,
                serverNowMillis = nowMs
            ).onSuccess { record ->
                _statusMsg.value = "Factura ${record.collectionFolio} enviada al Rotador ${record.rotatorName} por ${formatNetCordobas(record.netCollectedAmount)}."
                registerUserInteraction()
                onCreated(record)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun rotatorPayCollectionInvoice(
        invoiceId: String,
        expenseDiscounts: List<RotatorInvoiceExpenseDiscount> = emptyList(),
        modifiedDeliveryAmount: Double? = null,
        deliveryModificationNote: String = "",
        paymentNote: String = "",
        onPaid: (RotatorCashCollectionEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.rotatorPayCollectionInvoice(
                actor = actor,
                invoiceId = invoiceId,
                expenseDiscounts = expenseDiscounts,
                modifiedDeliveryAmount = modifiedDeliveryAmount,
                deliveryModificationNote = deliveryModificationNote,
                paymentNote = paymentNote,
                serverNowMillis = nowMs
            ).onSuccess { record ->
                _statusMsg.value = "Pago de factura ${record.collectionFolio} (${formatNetCordobas(record.netCollectedAmount)}) enviado al Administrador ${record.adminName}."
                registerUserInteraction()
                onPaid(record)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun rotatorSubmitCajaPaymentToAdmin(
        workspace: RotatorCollectionWorkspace,
        expenseDiscounts: List<RotatorInvoiceExpenseDiscount> = emptyList(),
        modifiedDeliveryAmount: Double? = null,
        deliveryModificationNote: String = "",
        paymentNote: String = "",
        onSubmitted: (RotatorCashCollectionEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tenantId = uiState.value.activeTenantId
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.rotatorSubmitCajaPaymentToAdmin(
                actor = actor,
                tenantId = tenantId,
                workspace = workspace,
                expenseDiscounts = expenseDiscounts,
                modifiedDeliveryAmount = modifiedDeliveryAmount,
                deliveryModificationNote = deliveryModificationNote,
                paymentNote = paymentNote,
                serverNowMillis = nowMs
            ).onSuccess { record ->
                _statusMsg.value = "Entrega de caja ${record.collectionFolio} (${formatNetCordobas(record.netCollectedAmount)}) remitida al Administrador ${record.adminName}."
                registerUserInteraction()
                onSubmitted(record)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun adminConfirmRotatorPayment(
        invoiceId: String,
        confirmNote: String = "",
        onConfirmed: (RotatorCashCollectionEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.adminConfirmRotatorPayment(
                actor = actor,
                invoiceId = invoiceId,
                confirmNote = confirmNote,
                serverNowMillis = nowMs
            ).onSuccess { record ->
                _statusMsg.value = "Pago de factura Rotador ${record.collectionFolio} confirmado y recibido."
                registerUserInteraction()
                onConfirmed(record)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun adminRevokeRotatorPayment(
        invoiceId: String,
        reason: String,
        onRevoked: (RotatorCashCollectionEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.adminRevokeRotatorPayment(
                actor = actor,
                invoiceId = invoiceId,
                reason = reason,
                serverNowMillis = nowMs
            ).onSuccess { record ->
                _statusMsg.value = "Pago de factura Rotador ${record.collectionFolio} revocado. La factura volvió a Pendiente por ${formatNetCordobas(record.netCollectedAmount)}."
                registerUserInteraction()
                onRevoked(record)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun deleteRotatorCashCollectionInvoice(
        invoiceId: String,
        reason: String,
        onDeleted: (DeletedRotatorCashCollectionEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val nowMs = uiState.value.serverClock.currentServerMillis()
            collectionInvoiceRepo.deleteRotatorCashCollectionInvoice(
                actor = actor,
                invoiceId = invoiceId,
                reason = reason,
                serverNowMillis = nowMs
            ).onSuccess { audit ->
                _statusMsg.value = "Factura Rotador ${audit.originalCollectionFolio} eliminada (Auditoría ${audit.auditFolio}). Sorteos restaurados a pendiente."
                registerUserInteraction()
                onDeleted(audit)
            }.onFailure { _errorMsg.value = it.message }
        }
    }

    fun printDeletedRotatorCollectionReport(
        printContext: Context,
        deleted: DeletedRotatorCashCollectionEntity
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = RotatorCollectionEngine.buildPrintableDeletedRotatorInvoiceLines(
            deleted = deleted,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "AUDITORÍA ELIMINACIÓN ${deleted.originalCollectionFolio}",
            subtitle = "${deleted.rotatorName} • Eliminó: ${deleted.deletedByName}",
            lines = lines,
            footer = "Comprobante Oficial de Auditoría — Factura de Rotador Eliminada"
        )
    }

    fun saveAdminProjectionGoal(
        targetPaymentAmount: Double,
        goalStartDateKey: String,
        goalEndDateKey: String,
        goalBasis: ProjectionGoalBasis
    ) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            val goal = AdminProjectionGoalConfig(
                targetPaymentAmount = targetPaymentAmount.coerceAtLeast(0.0),
                goalStartDateKey = goalStartDateKey.trim(),
                goalEndDateKey = goalEndDateKey.trim(),
                goalBasis = goalBasis
            )
            repository.prefs.saveAdminProjectionGoal(actor.id, goal)
            _statusMsg.value = if (goal.targetPaymentAmount > 0.005) {
                "Meta de proyección guardada: ${formatNetCordobas(goal.targetPaymentAmount)} (${AdminProjectionsEngine.formatDisplayDate(goal.goalStartDateKey)} - ${AdminProjectionsEngine.formatDisplayDate(goal.goalEndDateKey)})."
            } else {
                "Meta de proyección restablecida."
            }
            registerUserInteraction()
        }
    }

    fun printAdminProjectionReport(
        printContext: Context,
        report: AdminProjectionsReport
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val lines = AdminProjectionsEngine.buildPrintableProjectionLines(
            report = report,
            serverNowMillis = nowMs,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "PROYECCIONES • ${report.adminName}",
            subtitle = "${report.rangeStartDisplay} - ${report.rangeEndDisplay}",
            lines = lines,
            footer = "Reporte de Proyecciones y Metas por Puesto"
        )
    }

    // --- Administrator Messages & Orientations to Booths / Sellers ---

    fun sendAdminBoothMessage(
        title: String,
        body: String,
        category: AdminMessageCategory,
        targetAllBooths: Boolean,
        selectedBoothIds: Set<String>,
        isPriority: Boolean = true,
        onSuccess: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.sendAdminBoothMessage(
                actor = actor,
                title = title,
                body = body,
                category = category,
                targetAllBooths = targetAllBooths,
                selectedBoothIds = selectedBoothIds,
                isPriority = isPriority,
                serverNowMillis = nowMs
            ).onSuccess { sent ->
                _statusMsg.value = "Mensaje enviado con prioridad a ${sent.targetBoothNamesSummary}."
                registerUserInteraction()
                onSuccess()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo enviar el mensaje."
            }
        }
    }

    fun acknowledgeAdminBoothMessage(messageId: String) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.acknowledgeAdminBoothMessage(
                messageId = messageId,
                user = actor,
                serverNowMillis = nowMs
            )
            registerUserInteraction()
        }
    }

    fun acknowledgeAllAdminBoothMessages() {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            val count = repository.acknowledgeAllAdminBoothMessagesForUser(
                user = actor,
                serverNowMillis = nowMs,
                timeZone = tz
            )
            if (count > 0) {
                _statusMsg.value = "Se marcaron $count mensaje(s) como leídos."
            }
            registerUserInteraction()
        }
    }

    fun deleteAdminBoothMessage(messageId: String) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.deleteAdminBoothMessage(actor = actor, messageId = messageId)
                .onSuccess {
                    _statusMsg.value = "Mensaje eliminado del historial."
                    registerUserInteraction()
                }
                .onFailure { err ->
                    _errorMsg.value = err.message ?: "No se pudo eliminar el mensaje."
                }
        }
    }

    // --- Extended HR Department Actions ---

    fun updateUserByHrOrExecutive(
        target: UserEntity,
        fullName: String,
        idNumber: String,
        whatsappContact: String,
        role: UserRole,
        compensationType: CompensationType,
        fixedSalaryPeriod: FixedSalaryPeriod,
        commissionPct: Double,
        monthlyFixedSalary: Double,
        biweeklyFixedSalary: Double,
        dailyWage: Double,
        shift1Wage: Double,
        shift2Wage: Double,
        shift3Wage: Double,
        goalBonusAmount: Double,
        salesGoalTarget: Double,
        cashHoldingLimit: Double,
        isActive: Boolean,
        newStartDateMillis: Long?,
        onSaved: (UserEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.updateUserByHrOrExecutive(
                actor = actor,
                target = target,
                fullName = fullName,
                idNumber = idNumber,
                whatsappContact = whatsappContact,
                role = role,
                compensationType = compensationType,
                fixedSalaryPeriod = fixedSalaryPeriod,
                commissionPct = commissionPct,
                monthlyFixedSalary = monthlyFixedSalary,
                biweeklyFixedSalary = biweeklyFixedSalary,
                dailyWage = dailyWage,
                shift1Wage = shift1Wage,
                shift2Wage = shift2Wage,
                shift3Wage = shift3Wage,
                goalBonusAmount = goalBonusAmount,
                salesGoalTarget = salesGoalTarget,
                cashHoldingLimit = cashHoldingLimit,
                isActive = isActive,
                newStartDateMillis = newStartDateMillis,
                serverNowMillis = nowMs
            ).onSuccess { updated ->
                _statusMsg.value = "Información de ${updated.fullName} actualizada y registrada en historial."
                onSaved(updated)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo actualizar el usuario."
            }
        }
    }

    fun updateUserDailyWageByHr(
        target: UserEntity,
        newDailyWage: Double,
        customShift1Wage: Double? = null,
        customShift2Wage: Double? = null,
        customShift3Wage: Double? = null,
        onSaved: (UserEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.updateUserDailyWageByHr(
                actor = actor,
                target = target,
                newDailyWage = newDailyWage,
                customShift1Wage = customShift1Wage,
                customShift2Wage = customShift2Wage,
                customShift3Wage = customShift3Wage,
                serverNowMillis = nowMs
            ).onSuccess { updated ->
                val perDraw = updated.dailyWage / 3.0
                _statusMsg.value = "Salario diario de ${updated.fullName} actualizado a ${com.example.data.repository.formatNetCurrency("C$", updated.dailyWage)} (${com.example.data.repository.formatNetCurrency("C$", perDraw)}/sorteo)."
                onSaved(updated)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo actualizar el salario por día."
            }
        }
    }

    fun saveHrHoliday(
        existingId: String?,
        dateKey: String,
        name: String,
        payMultiplier: Double,
        appliesToFixedSalary: Boolean,
        notes: String,
        onSaved: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tenantId = uiState.value.activeTenantId
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.saveHrHoliday(
                actor = actor,
                tenantId = tenantId,
                existingId = existingId,
                dateKey = dateKey,
                name = name,
                payMultiplier = payMultiplier,
                appliesToFixedSalary = appliesToFixedSalary,
                notes = notes,
                serverNowMillis = nowMs
            ).onSuccess {
                _statusMsg.value = "Día feriado '$name' ($dateKey) guardado."
                onSaved()
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo guardar el feriado."
            }
        }
    }

    fun deleteHrHoliday(holiday: HrHolidayEntity) {
        val actor = uiState.value.currentUser ?: return
        viewModelScope.launch {
            repository.deleteHrHoliday(actor, holiday)
                .onSuccess {
                    _statusMsg.value = "Feriado '${holiday.name}' eliminado."
                    registerUserInteraction()
                }
                .onFailure { err ->
                    _errorMsg.value = err.message ?: "No se pudo eliminar el feriado."
                }
        }
    }

    fun seedDefaultHrHolidaysForYear(year: Int) {
        val actor = uiState.value.currentUser ?: return
        val tenantId = uiState.value.activeTenantId
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.seedDefaultHrHolidaysForYear(actor, tenantId, year, nowMs)
                .onSuccess { count ->
                    _statusMsg.value = if (count > 0) {
                        "Se precargaron $count días feriados para el año $year."
                    } else {
                        "Todos los feriados base del año $year ya están registrados."
                    }
                    registerUserInteraction()
                }
                .onFailure { err ->
                    _errorMsg.value = err.message ?: "No se pudieron precargar feriados."
                }
        }
    }

    fun saveHrBenefitOverride(
        targetUser: UserEntity,
        year: Int,
        aguinaldoOverride: Double?,
        vacacionesOverride: Double?,
        vacacionesDaysTaken: Double,
        notes: String,
        onSaved: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.saveHrBenefitOverride(
                actor = actor,
                targetUser = targetUser,
                year = year,
                aguinaldoOverride = aguinaldoOverride,
                vacacionesOverride = vacacionesOverride,
                vacacionesDaysTaken = vacacionesDaysTaken,
                notes = notes,
                serverNowMillis = nowMs
            ).onSuccess {
                _statusMsg.value = "Prestaciones (Aguinaldo / Vacaciones) actualizadas para ${targetUser.fullName}."
                onSaved()
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudieron guardar los montos de prestaciones."
            }
        }
    }

    fun executeContractLiquidation(
        preview: HrLiquidationPreview,
        notes: String,
        onLiquidated: (HrContractLiquidationEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            repository.executeContractLiquidation(
                actor = actor,
                preview = preview,
                notes = notes,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { record ->
                val fundPaid = record.aguinaldoAmount + record.vacacionesAmount + record.indemnizacionAmount
                _statusMsg.value = "Liquidación ${record.folioNumber} completada para ${record.userFullName}. Préstamos (-${formatNetCurrency("C$", record.loanDeductionAmount)}), Fondo Liq. (-${formatNetCurrency("C$", fundPaid)}) y Nómina actualizados."
                onLiquidated(record)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo completar la liquidación."
            }
        }
    }

    fun shareGeneralReportAsPdf(
        context: Context,
        title: String,
        subtitle: String,
        lines: List<String>,
        footer: String = "",
        filePrefix: String = "reporte_liquidacion"
    ) {
        viewModelScope.launch {
            val prefs = repository.prefs.preferencesFlow.first()
            com.example.ui.components.ReceiptImageHelper.shareGeneralReportAsPdf(
                context = context,
                title = title,
                subtitle = subtitle,
                lines = lines,
                footer = footer,
                prefs = prefs,
                filePrefix = filePrefix
            ).onSuccess {
                _statusMsg.value = "Reporte PDF generado y listo para compartir o firmar."
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo generar el PDF del reporte."
            }
        }
    }

    fun saveHrPayrollRun(
        computation: HrPayrollRunComputation,
        notes: String = "",
        onSaved: (HrPayrollRunEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tenantId = uiState.value.activeTenantId
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            repository.saveHrPayrollRun(
                actor = actor,
                tenantId = tenantId,
                computation = computation,
                notes = notes,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { run ->
                _statusMsg.value = "Nómina ${run.categoryEnum.labelEs} (${run.folioNumber}) guardada. Deducido de Caja: ${formatNetCurrency("C$", run.effectiveTotalCajaDeducted)} • Fondo Liq.: +${formatNetCurrency("C$", run.totalLiquidationCajaReserve)}."
                onSaved(run)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo guardar la nómina."
            }
        }
    }

    fun updateHrPayrollRunByExecutive(
        existingRun: HrPayrollRunEntity,
        newStartDateKey: String,
        newEndDateKey: String,
        newTotalNetPayable: Double,
        newTotalAguinaldoReserve: Double,
        newTotalVacacionesReserve: Double,
        newTotalIndemnizacionReserve: Double,
        newNotes: String,
        onUpdated: (HrPayrollRunEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            repository.updateHrPayrollRunByExecutive(
                actor = actor,
                existingRun = existingRun,
                newStartDateKey = newStartDateKey,
                newEndDateKey = newEndDateKey,
                newTotalNetPayable = newTotalNetPayable,
                newTotalAguinaldoReserve = newTotalAguinaldoReserve,
                newTotalVacacionesReserve = newTotalVacacionesReserve,
                newTotalIndemnizacionReserve = newTotalIndemnizacionReserve,
                newNotes = newNotes,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { updated ->
                _statusMsg.value = "Nómina ${updated.folioNumber} actualizada y saldos de Caja / Fondo Liquidaciones ajustados."
                onUpdated(updated)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo modificar la nómina."
            }
        }
    }

    fun deleteHrPayrollRunByExecutive(
        run: HrPayrollRunEntity,
        reason: String = "",
        onDeleted: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.deleteHrPayrollRunByExecutive(
                actor = actor,
                run = run,
                reason = reason,
                serverNowMillis = nowMs
            ).onSuccess {
                _statusMsg.value = "Nómina ${run.folioNumber} eliminada. Reintegrado a Caja: ${formatNetCurrency("C$", run.effectiveTotalCajaDeducted)}."
                onDeleted()
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo eliminar la nómina."
            }
        }
    }

    fun settleAguinaldoOrVacaciones(
        targetUser: UserEntity,
        benefitType: HrBenefitSettlementType,
        cutoffDateKey: String,
        averageMonthlyPay: Double,
        averageDailyPay: Double,
        aguinaldoAmount: Double,
        vacacionesAmount: Double,
        notes: String = "",
        onSettled: (HrBenefitSettlementEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            repository.settleAguinaldoOrVacaciones(
                actor = actor,
                targetUser = targetUser,
                benefitType = benefitType,
                cutoffDateKey = cutoffDateKey,
                averageMonthlyPay = averageMonthlyPay,
                averageDailyPay = averageDailyPay,
                aguinaldoAmount = aguinaldoAmount,
                vacacionesAmount = vacacionesAmount,
                notes = notes,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { record ->
                val nextStart = HrManagementEngine.nextDayKey(record.periodEndDateKey, tz)
                _statusMsg.value = "${record.benefitTypeEnum.labelEs} liquidado (${record.folioNumber}): ${formatNetCurrency("C$", record.totalAmount)}. Próximo conteo desde ${HrManagementEngine.formatDisplayDateKey(nextStart, tz)}."
                onSettled(record)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo liquidar aguinaldo/vacaciones."
            }
        }
    }

    fun recordStaffAbsenceByManagement(
        targetUser: UserEntity,
        absenceDateKey: String,
        reason: String = "",
        onRecorded: (HrStaffAbsenceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            repository.recordStaffAbsenceByManagement(
                actor = actor,
                targetUser = targetUser,
                absenceDateKey = absenceDateKey,
                reason = reason,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { record ->
                _statusMsg.value = "Falta registrada para ${record.userFullName} (${record.roleEnum.labelEs}) el ${HrManagementEngine.formatDisplayDateKey(record.absenceDateKey, tz)}. Se evaluará en nómina."
                onRecorded(record)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo registrar la falta."
            }
        }
    }

    fun deleteStaffAbsenceByManagement(
        absence: HrStaffAbsenceEntity,
        onDeleted: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.deleteStaffAbsenceByManagement(
                actor = actor,
                absence = absence,
                serverNowMillis = nowMs
            ).onSuccess {
                _statusMsg.value = "Falta del ${absence.absenceDateKey} de ${absence.userFullName} eliminada."
                onDeleted()
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo eliminar la falta."
            }
        }
    }

    fun sendAdminPayrollVerificationMessage(
        employee: UserEntity,
        boothLabel: String,
        frequency: HrPayrollFrequency,
        periodStartDateKey: String,
        periodEndDateKey: String,
        periodLabel: String,
        workedDrawsCount: Int,
        nonWorkedDrawsCount: Int,
        grossSalary: Double,
        holidayBonus: Double,
        nonWorkedDeductions: Double,
        loanDeduction: Double,
        netPayAmount: Double,
        detailBreakdown: String,
        adminMessageNote: String,
        onSent: (AdminPayrollVerificationEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.sendAdminPayrollVerificationMessage(
                actor = actor,
                employee = employee,
                boothLabel = boothLabel,
                frequency = frequency,
                periodStartDateKey = periodStartDateKey,
                periodEndDateKey = periodEndDateKey,
                periodLabel = periodLabel,
                workedDrawsCount = workedDrawsCount,
                nonWorkedDrawsCount = nonWorkedDrawsCount,
                grossSalary = grossSalary,
                holidayBonus = holidayBonus,
                nonWorkedDeductions = nonWorkedDeductions,
                loanDeduction = loanDeduction,
                netPayAmount = netPayAmount,
                detailBreakdown = detailBreakdown,
                adminMessageNote = adminMessageNote,
                serverNowMillis = nowMs
            ).onSuccess { record ->
                _statusMsg.value = "Verificación de pago (${record.folioNumber}) enviada a ${record.employeeName}. En espera de confirmación del vendedor (Pendiente por pagar)."
                onSent(record)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo enviar el mensaje de verificación de pago."
            }
        }
    }

    fun confirmSellerPayrollVerification(
        verificationId: String,
        confirmationNote: String = "",
        onConfirmed: (AdminPayrollVerificationEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.confirmSellerPayrollVerification(
                actor = actor,
                verificationId = verificationId,
                confirmationNote = confirmationNote,
                serverNowMillis = nowMs
            ).onSuccess { record ->
                _statusMsg.value = "Pago confirmado (${record.folioNumber}). Estado actualizado a Desembolsado en Administrador."
                onConfirmed(record)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo confirmar el pago."
            }
        }
    }

    fun reportSellerPayrollObservation(
        verificationId: String,
        observationNote: String,
        onReported: (AdminPayrollVerificationEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.reportSellerPayrollObservation(
                actor = actor,
                verificationId = verificationId,
                observationNote = observationNote,
                serverNowMillis = nowMs
            ).onSuccess { record ->
                _statusMsg.value = "Observación enviada a ${record.administratorName}. El pago permanece en Pendiente por pagar."
                onReported(record)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo enviar la observación."
            }
        }
    }

    // =========================================================================
    // CAJA DEPARTMENT -> ADMINISTRATOR INVOICING & DUAL VERIFICATION
    // =========================================================================

    fun generateCajaAdminInvoice(
        overview: CajaAdminOverview,
        includeReclaimedPrizes: Boolean,
        includeAdminLoan: Boolean,
        sendImmediately: Boolean,
        cajaAdjustment: Double = 0.0,
        cajaNotes: String = "",
        onCreated: (CajaAdminInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tenantId = uiState.value.activeTenantId
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            repository.generateCajaAdminInvoice(
                actor = actor,
                tenantId = tenantId,
                overview = overview,
                includeReclaimedPrizes = includeReclaimedPrizes,
                includeAdminLoan = includeAdminLoan,
                sendImmediately = sendImmediately,
                cajaAdjustment = cajaAdjustment,
                cajaNotes = cajaNotes,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { created ->
                _statusMsg.value = if (sendImmediately) {
                    "Factura ${created.invoiceFolio} generada y enviada a ${created.adminName} para validación."
                } else {
                    "Factura ${created.invoiceFolio} generada. Puede revisarla, imprimirla o enviarla al Administrador."
                }
                onCreated(created)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo generar la factura para el Administrador."
            }
        }
    }

    fun sendCajaAdminInvoiceToAdmin(
        invoiceId: String,
        onSent: (CajaAdminInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.sendCajaAdminInvoiceToAdmin(
                actor = actor,
                invoiceId = invoiceId,
                serverNowMillis = nowMs
            ).onSuccess { updated ->
                _statusMsg.value = "Factura ${updated.invoiceFolio} enviada a ${updated.adminName} para validación."
                onSent(updated)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo enviar la factura al Administrador."
            }
        }
    }

    fun deleteCajaAdminInvoice(
        invoiceId: String,
        reason: String = "",
        onDeleted: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.deleteCajaAdminInvoice(
                actor = actor,
                invoiceId = invoiceId,
                reason = reason,
                serverNowMillis = nowMs
            ).onSuccess { deleted ->
                _statusMsg.value = "Factura ${deleted.invoiceFolio} eliminada correctamente."
                onDeleted()
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo eliminar la factura."
            }
        }
    }

    fun adminValidateCajaInvoice(
        invoiceId: String,
        validationNote: String = "",
        onValidated: (CajaAdminInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.adminValidateCajaInvoice(
                actor = actor,
                invoiceId = invoiceId,
                validationNote = validationNote,
                serverNowMillis = nowMs
            ).onSuccess { updated ->
                _statusMsg.value = "Factura ${updated.invoiceFolio} validada. Pendiente de confirmación final por el Depto. de Caja."
                onValidated(updated)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo validar la factura de Caja."
            }
        }
    }

    fun deleteCollectionInvoiceDiscountByCaja(
        discountId: String,
        reason: String,
        onDeleted: (DeletedBillingDiscountReport) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            collectionInvoiceRepo.deleteCollectionInvoiceDiscountByCaja(
                actor = actor,
                discountId = discountId,
                reason = reason,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { report ->
                _statusMsg.value = "Descuento eliminado (${report.reportFolio}). Notificación prioritaria enviada a ${report.adminName}."
                onDeleted(report)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo eliminar el descuento."
            }
        }
    }

    fun restoreDeletedDiscountToPendingReviewByCaja(
        adminId: String,
        adminName: String,
        deletedRow: com.example.data.repository.CajaAdminDeletedDiscountRow,
        onRestored: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            collectionInvoiceRepo.restoreDeletedDiscountToPendingReviewByCaja(
                actor = actor,
                adminId = adminId,
                adminName = adminName,
                deletedRow = deletedRow,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { restored ->
                _statusMsg.value = "Descuento ${restored.discountTypeLabel} (-${formatNetCordobas(restored.amount)}) movido a 'Sin validar' para verificación."
                onRestored()
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo mover el descuento a verificación."
            }
        }
    }

    fun printDeletedDiscountReport(
        printContext: Context,
        report: DeletedBillingDiscountReport
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = CajaAdminCollectionEngine.buildPrintableDeletedDiscountReportLines(
            report = report,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "REPORTE ELIMINACIÓN DESCUENTO",
            subtitle = "Folio ${report.reportFolio} • ${report.invoiceFolio}",
            lines = lines,
            footer = "Notificación prioritaria registrada para Administrador"
        )
    }

    fun submitAdminDirectCajaDiscount(
        type: InvoiceDiscountType,
        amount: Double,
        detail: String,
        booth: BoothEntity?,
        onSubmitted: (CollectionInvoiceDiscountEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            collectionInvoiceRepo.submitAdminDirectCajaDiscount(
                actor = actor,
                type = type,
                amount = amount,
                detail = detail,
                booth = booth,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { created ->
                _statusMsg.value = "Descuento ${created.discountTypeLabel} (-${formatNetCordobas(created.amount)}) enviado a Caja para revisión."
                onSubmitted(created)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo enviar el descuento a Caja."
            }
        }
    }

    fun recordAdminMonthlyUtilityPayment(
        booth: BoothEntity,
        type: InvoiceDiscountType,
        amount: Double,
        yearMonthKey: String,
        detail: String = "",
        onPaid: (CollectionInvoiceDiscountEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            collectionInvoiceRepo.recordAdminMonthlyUtilityPayment(
                actor = actor,
                booth = booth,
                type = type,
                amount = amount,
                yearMonthKey = yearMonthKey,
                detail = detail,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { created ->
                _statusMsg.value = "Pago mensual de ${created.discountTypeLabel} (${formatNetCordobas(created.amount)}) registrado para ${created.boothName}."
                onPaid(created)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo registrar el pago mensual."
            }
        }
    }

    fun adminSubmitCajaInvoiceDiscountChanges(
        cajaInvoice: CajaAdminInvoiceEntity,
        drafts: List<InvoiceDiscountDraft>,
        booth: BoothEntity?,
        onSubmitted: (CajaAdminInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            val discResult = collectionInvoiceRepo.createPendingDiscountsForCajaAdminInvoice(
                actor = actor,
                cajaInvoice = cajaInvoice,
                drafts = drafts,
                booth = booth,
                serverNowMillis = nowMs,
                timeZone = tz
            )
            if (discResult.isFailure) {
                _errorMsg.value = discResult.exceptionOrNull()?.message
                    ?: "No se pudieron registrar los descuentos propuestos."
                return@launch
            }
            val added = discResult.getOrNull().orEmpty()
            val addedTotal = CajaAdminCollectionEngine.roundMoney(added.sumOf { it.amount })
            val summary = added.joinToString(", ") { "${it.discountTypeLabel} (-${formatNetCordobas(it.amount)})" }
            repository.adminMarkCajaInvoiceDiscountChangePending(
                actor = actor,
                invoiceId = cajaInvoice.id,
                addedDiscountsSummary = summary,
                addedTotal = addedTotal,
                serverNowMillis = nowMs
            ).onSuccess { updated ->
                _statusMsg.value = "Cambios enviados a Caja para validar la factura ${updated.invoiceFolio}. No podrá pagar hasta recibir la factura actualizada."
                onSubmitted(updated)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo enviar la factura a Caja para validar cambios."
            }
        }
    }

    fun cajaReviewAndResendInvoice(
        invoiceId: String,
        approvedExtraDiscountsTotal: Double,
        reviewNote: String = "",
        onResent: (CajaAdminInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.cajaResendUpdatedInvoiceAfterDiscountReview(
                actor = actor,
                invoiceId = invoiceId,
                approvedExtraDiscountsTotal = approvedExtraDiscountsTotal,
                reviewNote = reviewNote,
                serverNowMillis = nowMs
            ).onSuccess { updated ->
                _statusMsg.value = "Factura ${updated.invoiceFolio} verificada y reenviada a ${updated.adminName} (${formatNetCordobas(updated.finalTotalRequiredByCaja)})."
                onResent(updated)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo reenviar la factura actualizada."
            }
        }
    }

    fun createCajaFixedBoothDiscount(
        booth: BoothEntity,
        admin: UserEntity,
        type: InvoiceDiscountType,
        amount: Double,
        detail: String = "",
        onCreated: (CollectionInvoiceDiscountEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            collectionInvoiceRepo.createCajaFixedBoothDiscount(
                actor = actor,
                booth = booth,
                admin = admin,
                type = type,
                amount = amount,
                detail = detail,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { created ->
                _statusMsg.value = "Descuento fijo ${created.discountTypeLabel} (${formatNetCordobas(created.amount)}) agregado al puesto ${booth.name}."
                onCreated(created)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo agregar el descuento fijo."
            }
        }
    }

    fun modifyCajaFixedBoothDiscountAmount(
        discountId: String,
        newAmount: Double,
        reason: String,
        onModified: (com.example.data.repository.FixedDiscountModificationReport) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            collectionInvoiceRepo.modifyCajaFixedBoothDiscountAmount(
                actor = actor,
                discountId = discountId,
                newAmount = newAmount,
                reason = reason,
                serverNowMillis = nowMs
            ).onSuccess { report ->
                _statusMsg.value = "Cantidad actualizada (${formatNetCordobas(report.previousAmount)} → ${formatNetCordobas(report.newAmount)}). Reporte de auditoría ${report.reportFolio} creado."
                onModified(report)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo modificar el descuento fijo."
            }
        }
    }

    fun printFixedDiscountModificationReport(
        printContext: Context,
        report: com.example.data.repository.FixedDiscountModificationReport
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = CajaAdminCollectionEngine.buildPrintableFixedDiscountModificationReportLines(
            report = report,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "AUDITORÍA DESCUENTO FIJO",
            subtitle = "Folio ${report.reportFolio} • ${report.discountTypeLabel}",
            lines = lines,
            footer = "Registro permanente de auditoría — Depto. de Caja"
        )
    }

    fun payCajaFixedBoothDiscountMonthly(
        fixedDiscountId: String,
        yearMonthKey: String,
        paymentDateMillis: Long,
        note: String = "",
        onPaid: (CollectionInvoiceDiscountEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            collectionInvoiceRepo.payCajaFixedBoothDiscountMonthly(
                actor = actor,
                fixedDiscountId = fixedDiscountId,
                yearMonthKey = yearMonthKey,
                paymentDateMillis = paymentDateMillis,
                note = note,
                timeZone = tz
            ).onSuccess { paid ->
                _statusMsg.value = "Pago registrado: ${paid.discountTypeLabel} (${formatNetCordobas(paid.amount)}) • ${paid.boothName} ($yearMonthKey)."
                onPaid(paid)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo registrar el pago mensual del descuento fijo."
            }
        }
    }

    fun cajaConfirmCajaAdminInvoice(
        invoice: CajaAdminInvoiceEntity,
        confirmationNote: String = "",
        onConfirmed: (CajaAdminInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            val includedIds = invoice.includedCollectionInvoiceIds.toSet()
            val matchingCollectionInvoices = uiState.value.scopedCollectionInvoices.filter {
                it.id in includedIds && it.statusEnum == CollectionInvoiceStatus.PAYMENT_RECEIVED
            }
            var handoverId = ""
            if (matchingCollectionInvoices.isNotEmpty()) {
                val deliveryResult = collectionInvoiceRepo.deliverAdminCollectionsToTreasury(
                    actor = actor,
                    targetAdminId = invoice.adminId,
                    targetAdminName = invoice.adminName,
                    invoicesToDeliver = matchingCollectionInvoices,
                    deliveryNotes = "Factura Caja ${invoice.invoiceFolio}. ${confirmationNote.trim()}",
                    serverNowMillis = nowMs,
                    includeReclaimedPrizes = invoice.includeReclaimedPrizes,
                    explicitReclaimedPrizeIds = if (invoice.includeReclaimedPrizes) invoice.includedReclaimedPrizeIds.toSet() else emptySet(),
                    overrideNetAmount = invoice.finalTotalRequiredByCaja
                )
                if (deliveryResult.isFailure) {
                    _errorMsg.value = deliveryResult.exceptionOrNull()?.message
                        ?: "No se pudieron liquidar las facturas cobradas del Administrador."
                    return@launch
                }
                handoverId = deliveryResult.getOrNull()?.second?.id.orEmpty()
            } else if (invoice.includeReclaimedPrizes && invoice.includedReclaimedPrizeIds.isNotEmpty()) {
                // Handle reclaimed-prize-only or loan-only invoice cleanly via handover record
                handoverId = "FCA-${invoice.invoiceFolio}"
            }

            repository.finalizeCajaAdminInvoiceRecord(
                actor = actor,
                invoiceId = invoice.id,
                confirmationNote = confirmationNote,
                linkedHandoverId = handoverId,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { confirmed ->
                _statusMsg.value = "Factura ${confirmed.invoiceFolio} cancelada y verificada en Caja (${formatNetCordobas(confirmed.finalTotalRequiredByCaja)})."
                syncDailyDrawRegistry(nowMs)
                onConfirmed(confirmed)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo confirmar la cancelación de la factura."
            }
        }
    }

    fun printCajaAdminInvoiceReceipt(
        printContext: Context,
        invoice: CajaAdminInvoiceEntity
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = CajaAdminCollectionEngine.buildPrintableInvoiceReceiptLines(
            invoice = invoice,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "FACTURA CAJA ${invoice.invoiceFolio}",
            subtitle = "Admin: ${invoice.adminName} (${if (invoice.isCommissionAdmin) "Comisión" else "Pago Fijo"})",
            lines = lines,
            footer = "Comprobante Oficial de Traspaso — Firmar Recibido Conforme"
        )
    }

    fun printCajaAdminOperationalDiscountsReport(
        printContext: Context,
        adminName: String,
        periodLabel: String,
        rows: List<CajaAdminOperationalDiscountRow>
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = CajaAdminCollectionEngine.buildPrintableOperationalDiscountsLines(
            adminName = adminName,
            periodLabel = periodLabel,
            rows = rows,
            timeZone = tz
        )
        printGeneralReport(
            printContext = printContext,
            title = "DESCUENTOS GASTOS OPERATIVOS",
            subtitle = "$adminName • $periodLabel",
            lines = lines,
            footer = "Auditoría Departamento de Caja"
        )
    }

    // =========================================================================
    // CAJA INITIAL FUNDING FROM MANAGEMENT (INVOICE, VALIDATION & RECEIPT)
    // =========================================================================

    fun createCajaInitialFundingInvoice(
        manager: UserEntity,
        amount: Double,
        concept: String,
        deliveryMethod: String,
        issuerNotes: String,
        validateImmediately: Boolean = false,
        onCreated: (CajaInitialFundingInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val tenantId = uiState.value.activeTenantId
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            repository.createCajaInitialFundingInvoice(
                actor = actor,
                tenantId = tenantId,
                manager = manager,
                amount = amount,
                concept = concept,
                deliveryMethod = deliveryMethod,
                issuerNotes = issuerNotes,
                validateImmediately = validateImmediately,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { created ->
                _statusMsg.value = if (created.isValidatedConfirmed) {
                    "Caja Inicial recibida y validada (${created.receiptFolio}): +${formatNetCordobas(created.amount)}."
                } else {
                    "Factura de Caja Inicial ${created.invoiceFolio} emitida por ${formatNetCordobas(created.amount)}. Pendiente de validación."
                }
                onCreated(created)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo registrar la factura de Caja Inicial."
            }
        }
    }

    fun validateCajaInitialFundingInvoice(
        invoiceId: String,
        validationNote: String = "",
        onValidated: (CajaInitialFundingInvoiceEntity) -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        viewModelScope.launch {
            repository.validateCajaInitialFundingInvoice(
                actor = actor,
                invoiceId = invoiceId,
                validationNote = validationNote,
                serverNowMillis = nowMs,
                timeZone = tz
            ).onSuccess { updated ->
                _statusMsg.value = "Factura ${updated.invoiceFolio} validada. Recibo ${updated.receiptFolio} generado (+${formatNetCordobas(updated.amount)} en Caja)."
                onValidated(updated)
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo validar la factura de Caja Inicial."
            }
        }
    }

    fun cancelCajaInitialFundingInvoice(
        invoiceId: String,
        reason: String = "",
        onCancelled: () -> Unit = {}
    ) {
        val actor = uiState.value.currentUser ?: return
        val nowMs = uiState.value.serverClock.currentServerMillis()
        viewModelScope.launch {
            repository.cancelCajaInitialFundingInvoice(
                actor = actor,
                invoiceId = invoiceId,
                reason = reason,
                serverNowMillis = nowMs
            ).onSuccess { cancelled ->
                _statusMsg.value = "Factura de Caja Inicial ${cancelled.invoiceFolio} anulada."
                onCancelled()
                registerUserInteraction()
            }.onFailure { err ->
                _errorMsg.value = err.message ?: "No se pudo anular la factura de Caja Inicial."
            }
        }
    }

    fun printCajaInitialFundingInvoiceReport(
        printContext: Context,
        invoice: CajaInitialFundingInvoiceEntity
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = CajaInitialFundingEngine.buildInvoiceReportLines(invoice, tz)
        printGeneralReport(
            printContext = printContext,
            title = "FACTURA CAJA INICIAL ${invoice.invoiceFolio}",
            subtitle = "Gerencia: ${invoice.managerName}",
            lines = lines,
            footer = "Comprobante de Factura — Fondeo de Caja Inicial"
        )
    }

    fun printCajaInitialFundingReceiptReport(
        printContext: Context,
        invoice: CajaInitialFundingInvoiceEntity
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = CajaInitialFundingEngine.buildReceiptReportLines(invoice, tz)
        printGeneralReport(
            printContext = printContext,
            title = "RECIBO CAJA INICIAL ${invoice.receiptFolio.ifBlank { invoice.invoiceFolio }}",
            subtitle = "De Gerencia: ${invoice.managerName}",
            lines = lines,
            footer = "Constancia Oficial de Recibido Conforme en Caja"
        )
    }

    fun printCajaInitialFundingHistoryReport(
        printContext: Context,
        periodLabel: String,
        invoices: List<CajaInitialFundingInvoiceEntity>
    ) {
        val tz = TimeZone.getTimeZone(uiState.value.authoritativeTimeZoneId)
        val lines = CajaInitialFundingEngine.buildHistoryReportLines(invoices, periodLabel, tz)
        printGeneralReport(
            printContext = printContext,
            title = "HISTORIAL CAJA INICIAL (GERENCIA)",
            subtitle = periodLabel,
            lines = lines,
            footer = "Auditoría de Entradas de Dinero — Depto. de Caja"
        )
    }
}



