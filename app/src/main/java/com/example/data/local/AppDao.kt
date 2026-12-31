package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // --- Tenants ---
    @Query("SELECT * FROM tenants ORDER BY isInternal DESC, createdAt ASC")
    fun observeAllTenants(): Flow<List<TenantEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTenant(tenant: TenantEntity)

    @Query("UPDATE tenants SET isActive = :isActive WHERE tenantId = :tenantId")
    suspend fun updateTenantStatus(tenantId: String, isActive: Boolean)

    // --- Official Raffle Names Catalog (No Deletion Allowed) ---
    @Query("SELECT * FROM raffle_names ORDER BY createdAt ASC")
    fun observeAllRaffleNames(): Flow<List<RaffleNameEntity>>

    @Query("SELECT * FROM raffle_names WHERE id = :id LIMIT 1")
    suspend fun getRaffleNameById(id: String): RaffleNameEntity?

    @Query("SELECT * FROM raffle_names WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getRaffleNameByName(name: String): RaffleNameEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRaffleName(raffle: RaffleNameEntity)

    @Update
    suspend fun updateRaffleName(raffle: RaffleNameEntity)

    @Query("UPDATE users SET assignedRaffleName = :newName WHERE assignedRaffleId = :raffleId")
    suspend fun propagateRaffleNameToUsers(raffleId: String, newName: String)

    @Query("UPDATE booths SET raffleName = :newName WHERE raffleId = :raffleId")
    suspend fun propagateRaffleNameToBooths(raffleId: String, newName: String)

    // --- Users ---
    @Query("SELECT COUNT(*) FROM users WHERE role = 'OWNER'")
    fun observeOwnerCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM users WHERE role = 'OWNER'")
    suspend fun getOwnerCount(): Int

    @Query("SELECT * FROM users ORDER BY createdAt ASC")
    fun observeAllUsers(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE tenantId = :tenantId ORDER BY createdAt ASC")
    fun observeUsersByTenant(tenantId: String): Flow<List<UserEntity>>

    @Query("SELECT * FROM users WHERE LOWER(username) = LOWER(:username) LIMIT 1")
    suspend fun getUserByUsername(username: String): UserEntity?

    @Query(
        """
        SELECT * FROM users
        WHERE TRIM(idNumber) != ''
          AND (:excludeUserId = '' OR id != :excludeUserId)
          AND UPPER(REPLACE(REPLACE(REPLACE(TRIM(idNumber), '-', ''), ' ', ''), '.', '')) = :normalizedId
        LIMIT 1
        """
    )
    suspend fun getUserByNormalizedIdNumber(normalizedId: String, excludeUserId: String = ""): UserEntity?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getUserById(id: String): UserEntity?

    @Query("SELECT COUNT(*) FROM users WHERE (administratorId = :adminId OR createdByUserId = :adminId) AND (role = 'SELLER' OR role = 'ROTATOR') AND isLiquidated = 0")
    suspend fun countSellersCreatedByAdmin(adminId: String): Int

    @Query(
        """
        SELECT COUNT(*) FROM users
        WHERE role = 'SELLER'
          AND isLiquidated = 0
          AND (
              administratorId = :adminId
              OR createdByUserId = :adminId
              OR id IN (SELECT assignedSellerId FROM booths WHERE adminId = :adminId AND assignedSellerId != '')
          )
        """
    )
    suspend fun countRegularSellersCreatedByAdmin(adminId: String): Int

    @Query("SELECT COUNT(*) FROM users WHERE (administratorId = :adminId OR createdByUserId = :adminId) AND role = 'ROTATOR' AND isLiquidated = 0")
    suspend fun countRotatorsCreatedByAdmin(adminId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserEntity)

    @Update
    suspend fun updateUser(user: UserEntity)

    @Query("DELETE FROM users WHERE id = :userId")
    suspend fun deleteUserById(userId: String)

    // --- Draws & Number Rules ---
    @Query("SELECT * FROM draws WHERE tenantId = :tenantId ORDER BY createdAt ASC")
    fun observeDrawsByTenant(tenantId: String): Flow<List<DrawEntity>>

    @Query("SELECT * FROM draws ORDER BY createdAt ASC")
    fun observeAllDraws(): Flow<List<DrawEntity>>

    @Query("SELECT * FROM draws WHERE tenantId = :tenantId ORDER BY createdAt ASC")
    suspend fun getDrawsByTenantOnce(tenantId: String): List<DrawEntity>

    @Query("SELECT * FROM draws WHERE id = :drawId LIMIT 1")
    suspend fun getDrawById(drawId: String): DrawEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDraw(draw: DrawEntity)

    @Update
    suspend fun updateDraw(draw: DrawEntity)

    @Query("DELETE FROM draws WHERE id = :drawId")
    suspend fun deleteDrawById(drawId: String)

    @Query("DELETE FROM number_rules WHERE drawId = :drawId")
    suspend fun deleteNumberRulesByDraw(drawId: String)

    @Query("SELECT * FROM number_rules WHERE tenantId = :tenantId AND drawId = :drawId")
    suspend fun getNumberRulesByTenantAndDrawOnce(tenantId: String, drawId: String): List<NumberRuleEntity>

    @Query("SELECT * FROM number_rules WHERE tenantId = :tenantId")
    fun observeNumberRulesByTenant(tenantId: String): Flow<List<NumberRuleEntity>>

    @Query("SELECT * FROM number_rules")
    fun observeAllNumberRules(): Flow<List<NumberRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNumberRule(rule: NumberRuleEntity)

    @Query("UPDATE number_rules SET isRestricted = 0, restrictionSource = '' WHERE tenantId = :tenantId AND number = :number")
    suspend fun unrestrictNumberAcrossTenant(tenantId: String, number: String)

    // --- Booths ---
    @Query("SELECT * FROM booths WHERE tenantId = :tenantId ORDER BY createdAt ASC")
    fun observeBoothsByTenant(tenantId: String): Flow<List<BoothEntity>>

    @Query("SELECT * FROM booths ORDER BY createdAt ASC")
    fun observeAllBooths(): Flow<List<BoothEntity>>

    @Query("SELECT COUNT(*) FROM booths WHERE adminId = :adminId")
    suspend fun countBoothsByAdmin(adminId: String): Int

    @Query("SELECT COUNT(*) FROM booths WHERE adminId = :adminId AND assignedSellerId != ''")
    suspend fun countOccupiedBoothsByAdmin(adminId: String): Int

    @Query("SELECT * FROM booths WHERE id = :boothId LIMIT 1")
    suspend fun getBoothById(boothId: String): BoothEntity?

    @Query("SELECT * FROM booths WHERE UPPER(boothCode) = UPPER(:boothCode) LIMIT 1")
    suspend fun getBoothByCode(boothCode: String): BoothEntity?

    @Query("SELECT boothCode FROM booths WHERE boothCode != ''")
    suspend fun getAllBoothCodes(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBooth(booth: BoothEntity)

    @Update
    suspend fun updateBooth(booth: BoothEntity)

    @Query("DELETE FROM booths WHERE id = :boothId")
    suspend fun deleteBoothById(boothId: String)

    @Query("SELECT * FROM booths WHERE tenantId = :tenantId ORDER BY createdAt ASC")
    suspend fun getBoothsByTenantOnce(tenantId: String): List<BoothEntity>

    @Query("SELECT id FROM booths WHERE tenantId = :tenantId AND adminId = :adminId")
    suspend fun getAdminBoothIdsOnce(tenantId: String, adminId: String): List<String>

    // --- Promotions ---
    @Query("SELECT * FROM promotions ORDER BY createdAt DESC")
    fun observeAllPromotions(): Flow<List<PromotionEntity>>

    @Query("SELECT * FROM promotions WHERE targetBoothId = :boothId AND isActive = 1 AND sellerPrintEnabled = 1")
    suspend fun getActivePromotionsForBoothOnce(boothId: String): List<PromotionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPromotion(promo: PromotionEntity)

    @Update
    suspend fun updatePromotion(promo: PromotionEntity)

    @Query("DELETE FROM promotions WHERE id = :promoId")
    suspend fun deletePromotionById(promoId: String)

    // --- Seller Persistent Customer Database ---
    @Query("SELECT * FROM customers ORDER BY createdAt DESC")
    fun observeAllCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE UPPER(uniqueCode) = UPPER(:code) LIMIT 1")
    suspend fun getCustomerByCode(code: String): CustomerEntity?

    @Query("SELECT uniqueCode FROM customers")
    suspend fun getAllCustomerUniqueCodes(): List<String>

    @Query("SELECT * FROM customers WHERE referralCode = :refCode LIMIT 1")
    suspend fun getCustomerByReferralCode(refCode: String): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomer(customer: CustomerEntity)

    @Update
    suspend fun updateCustomer(customer: CustomerEntity)

    // --- Ticket Sales ---
    @Query("SELECT * FROM ticket_sales ORDER BY createdAt DESC")
    fun observeAllTickets(): Flow<List<TicketSaleEntity>>

    @Query("SELECT * FROM ticket_sales WHERE tenantId = :tenantId ORDER BY createdAt DESC")
    fun observeTicketsByTenant(tenantId: String): Flow<List<TicketSaleEntity>>

    @Query("SELECT * FROM ticket_sales WHERE tenantId = :tenantId AND drawId = :drawId AND isVoided = 0 AND createdAt >= :startMillis AND createdAt < :endMillis")
    suspend fun getActiveTicketsForDrawInRange(tenantId: String, drawId: String, startMillis: Long, endMillis: Long): List<TicketSaleEntity>

    @Query("SELECT * FROM ticket_sales WHERE ticketFolioUuid = :folioUuid AND isVoided = 0 AND qrCodeHash LIKE 'DRAFT-POS-%' ORDER BY createdAt ASC")
    suspend fun getPosDraftTicketsByFolio(folioUuid: String): List<TicketSaleEntity>

    @Query("SELECT COUNT(*) FROM ticket_sales WHERE ticketFolioUuid = :folioUuid AND qrCodeHash NOT LIKE 'DRAFT-POS-%'")
    suspend fun countFinalizedTicketsByFolio(folioUuid: String): Int

    @Query("SELECT * FROM ticket_sales WHERE id = :ticketSaleId LIMIT 1")
    suspend fun getTicketById(ticketSaleId: String): TicketSaleEntity?

    @Query(
        "SELECT COALESCE(SUM(amount), 0.0) FROM ticket_sales " +
            "WHERE tenantId = :tenantId AND isVoided = 0 " +
            "AND qrCodeHash NOT LIKE 'DRAFT-POS-%' " +
            "AND paymentMethod = 'CASH' " +
            "AND shiftState != 'SETTLED' " +
            "AND boothId IN (:boothIds)"
    )
    suspend fun sumUncollectedCashForBooths(tenantId: String, boothIds: List<String>): Double

    @Query(
        "SELECT COUNT(*) FROM fraud_alerts " +
            "WHERE tenantId = :tenantId AND isResolved = 0 AND category = :category AND sellerId = :sellerId"
    )
    suspend fun countUnresolvedFraudAlertsByCategoryAndSeller(tenantId: String, category: String, sellerId: String): Int

    @Query("SELECT * FROM ticket_sales WHERE qrCodeHash = :code OR ticketFolioUuid = :code")
    suspend fun getTicketsByQrOrFolio(code: String): List<TicketSaleEntity>

    @Query("SELECT * FROM ticket_sales WHERE UPPER(qrCodeHash) = UPPER(:code) OR UPPER(ticketFolioUuid) = UPPER(:code) OR UPPER(ticketFolioUuid) LIKE UPPER(:code) || '%' ORDER BY createdAt ASC")
    suspend fun findTicketsByQrOrFolioCaseInsensitive(code: String): List<TicketSaleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTickets(tickets: List<TicketSaleEntity>)

    @Update
    suspend fun updateTickets(tickets: List<TicketSaleEntity>)

    @Query("UPDATE ticket_sales SET shiftState = :newState WHERE drawId = :drawId AND shiftState = :oldState AND isVoided = 0")
    suspend fun transitionTicketsShiftState(drawId: String, oldState: String, newState: String)

    @Query("UPDATE ticket_sales SET shiftState = 'SETTLED' WHERE tenantId = :tenantId AND shiftState = 'CLOSED_RECEIVABLE' AND isVoided = 0")
    suspend fun settleClosedReceivables(tenantId: String)

    @Query("UPDATE ticket_sales SET isVoided = 1 WHERE ticketFolioUuid = :folioUuid")
    suspend fun voidTicketFolio(folioUuid: String)

    @Query("DELETE FROM ticket_sales WHERE id = :ticketSaleId")
    suspend fun deleteTicketById(ticketSaleId: String)

    @Query("DELETE FROM ticket_sales WHERE ticketFolioUuid = :folioUuid AND qrCodeHash LIKE 'DRAFT-POS-%'")
    suspend fun deletePosDraftTicketsByFolio(folioUuid: String)

    @Query("UPDATE ticket_sales SET reprintCount = reprintCount + 1 WHERE ticketFolioUuid = :folioUuid")
    suspend fun incrementReprintCount(folioUuid: String)

    @Query("UPDATE ticket_sales SET originalPrinted = 1, physicalPrinted = 1, originalPrintedAt = :printedAt, lastPrintError = '', printAttemptCount = printAttemptCount + 1 WHERE ticketFolioUuid = :folioUuid")
    suspend fun markOriginalTicketPrinted(folioUuid: String, printedAt: Long)

    @Query("UPDATE ticket_sales SET originalPrinted = 0, lastPrintError = :errorMsg, printAttemptCount = printAttemptCount + 1 WHERE ticketFolioUuid = :folioUuid")
    suspend fun recordOriginalTicketPrintFailure(folioUuid: String, errorMsg: String)

    @Query(
        "UPDATE ticket_sales " +
            "SET isPrizePaid = 1, prizePaidAt = :paidAt, prizePayoutStatus = 'PAID' " +
            "WHERE ticketFolioUuid = :folioUuid AND isVoided = 0 AND isPrizePaid = 0 AND prizePayoutStatus = 'PENDING_PAYOUT'"
    )
    suspend fun markPrizePaid(folioUuid: String, paidAt: Long)

    @Query("UPDATE ticket_sales SET prizePaidNote = :note WHERE ticketFolioUuid = :folioUuid")
    suspend fun updateTicketPrizePaidNote(folioUuid: String, note: String)

    @Query("SELECT COUNT(*) FROM ticket_sales WHERE tenantId = :tenantId AND createdAt < :cutoffTs")
    suspend fun countTicketsOlderThan(tenantId: String, cutoffTs: Long): Int

    @Query("DELETE FROM ticket_sales WHERE tenantId = :tenantId AND createdAt < :cutoffTs")
    suspend fun deleteTicketsOlderThan(tenantId: String, cutoffTs: Long)

    // --- Cash Handovers & Direct Cashier Expenses ---
    @Query("SELECT * FROM cash_handovers ORDER BY createdAt DESC")
    fun observeAllHandovers(): Flow<List<CashHandoverEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHandover(handover: CashHandoverEntity)

    @Update
    suspend fun updateHandover(handover: CashHandoverEntity)

    @Query("SELECT * FROM cashier_expenses ORDER BY createdAt DESC")
    fun observeAllCashierExpenses(): Flow<List<CashierExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashierExpense(expense: CashierExpenseEntity)

    @Query("SELECT * FROM cashier_expenses WHERE id = :id LIMIT 1")
    suspend fun getCashierExpenseById(id: String): CashierExpenseEntity?

    @Query("DELETE FROM cashier_expenses WHERE id = :id")
    suspend fun deleteCashierExpenseById(id: String)

    @Query("UPDATE cashier_expenses SET deductedInHandover = 1 WHERE tenantId = :tenantId AND deductedInHandover = 0")
    suspend fun markCashierExpensesDeducted(tenantId: String)

    // --- Supplies & Thermal Paper Inventory ---
    @Query("SELECT * FROM supply_inventory ORDER BY updatedAt DESC")
    fun observeAllSupplies(): Flow<List<SupplyInventoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupply(supply: SupplyInventoryEntity)

    // --- Substitute Shifts ---
    @Query("SELECT * FROM substitute_shifts ORDER BY createdAt DESC")
    fun observeAllSubstituteShifts(): Flow<List<SubstituteShiftEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubstituteShift(shift: SubstituteShiftEntity)

    @Query("UPDATE substitute_shifts SET expensesClaimedInCashier = 1 WHERE tenantId = :tenantId AND expensesClaimedInCashier = 0")
    suspend fun markSubstituteExpensesClaimed(tenantId: String)

    // --- Biometric Attendance & Performance Evals ---
    @Query("SELECT * FROM attendance_logs ORDER BY checkInTs DESC")
    fun observeAllAttendanceLogs(): Flow<List<AttendanceLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAttendanceLog(log: AttendanceLogEntity)

    @Update
    suspend fun updateAttendanceLog(log: AttendanceLogEntity)

    @Query("SELECT * FROM performance_evals ORDER BY createdAt DESC")
    fun observeAllPerformanceEvals(): Flow<List<PerformanceEvalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPerformanceEval(eval: PerformanceEvalEntity)

    // --- Payroll Receipts ---
    @Query("SELECT * FROM payroll_receipts ORDER BY createdAt DESC")
    fun observeAllPayrollReceipts(): Flow<List<PayrollReceiptEntity>>

    @Query("SELECT COUNT(*) FROM payroll_receipts WHERE employeeId = :employeeId AND drawScopeKey = :drawScopeKey AND status = 'LIQUIDADO'")
    suspend fun countSettledPayrollForScope(employeeId: String, drawScopeKey: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayrollReceipt(receipt: PayrollReceiptEntity)

    @Update
    suspend fun updatePayrollReceipt(receipt: PayrollReceiptEntity)

    // --- Internal Loans ---
    @Query("SELECT * FROM internal_loans ORDER BY createdAt DESC")
    fun observeAllInternalLoans(): Flow<List<InternalLoanEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInternalLoan(loan: InternalLoanEntity)

    @Update
    suspend fun updateInternalLoan(loan: InternalLoanEntity)

    // --- Fraud / Operational Risk Alerts ---
    @Query("SELECT * FROM fraud_alerts ORDER BY isResolved ASC, createdAt DESC")
    fun observeAllFraudAlerts(): Flow<List<FraudAnomalyAlertEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFraudAlert(alert: FraudAnomalyAlertEntity)

    @Query("SELECT * FROM fraud_alerts WHERE id = :id LIMIT 1")
    suspend fun getFraudAlertById(id: String): FraudAnomalyAlertEntity?

    @Update
    suspend fun updateFraudAlert(alert: FraudAnomalyAlertEntity)

    // --- System Maintenance Logs ---
    @Query("SELECT * FROM maintenance_logs ORDER BY createdAt DESC LIMIT 50")
    fun observeAllMaintenanceLogs(): Flow<List<SystemMaintenanceLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMaintenanceLog(log: SystemMaintenanceLogEntity)

    // --- Audit Logs ---
    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 200")
    fun observeRecentAuditLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT COUNT(*) FROM audit_logs WHERE tenantId = :tenantId")
    suspend fun countAuditLogs(tenantId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    // --- Finished Draw Shift Snapshots (Sellers & Rotators with Sales) ---
    @Query("SELECT * FROM finished_draw_records ORDER BY shiftDateMillis DESC, finalizedAt DESC")
    fun observeAllFinishedDrawRecords(): Flow<List<FinishedDrawRecordEntity>>

    @Query("SELECT * FROM finished_draw_records WHERE tenantId = :tenantId ORDER BY shiftDateMillis DESC, finalizedAt DESC")
    suspend fun getFinishedDrawRecordsByTenant(tenantId: String): List<FinishedDrawRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFinishedDrawRecords(records: List<FinishedDrawRecordEntity>)

    @Query("UPDATE finished_draw_records SET collectionStatus = 'COLLECTED' WHERE tenantId = :tenantId AND collectionStatus != 'COLLECTED'")
    suspend fun markFinishedDrawRecordsCollectedForTenant(tenantId: String)

    @Query("UPDATE finished_draw_records SET collectionStatus = 'COLLECTED' WHERE tenantId = :tenantId AND adminId = :adminId AND collectionStatus != 'COLLECTED'")
    suspend fun markFinishedDrawRecordsCollectedForAdmin(tenantId: String, adminId: String)

    @Query("UPDATE finished_draw_records SET cajaPaymentStatus = 'PAID_TO_CAJA', paidToCajaAt = :paidAt WHERE tenantId = :tenantId AND cajaPaymentStatus != 'PAID_TO_CAJA'")
    suspend fun markFinishedDrawRecordsPaidToCajaForTenant(tenantId: String, paidAt: Long)

    @Query("UPDATE finished_draw_records SET cajaPaymentStatus = 'PAID_TO_CAJA', paidToCajaAt = :paidAt WHERE tenantId = :tenantId AND adminId = :adminId AND cajaPaymentStatus != 'PAID_TO_CAJA'")
    suspend fun markFinishedDrawRecordsPaidToCajaForAdmin(tenantId: String, adminId: String, paidAt: Long)

    // --- Automatic Daily Draw Registry (Owner & Management) ---
    @Query("SELECT * FROM daily_draw_registry ORDER BY drawDateMillis DESC, cutoffTime ASC, createdAt DESC")
    fun observeAllDailyDrawRegistry(): Flow<List<DailyDrawRegistryEntity>>

    @Query("SELECT * FROM daily_draw_registry WHERE tenantId = :tenantId ORDER BY drawDateMillis DESC, cutoffTime ASC")
    suspend fun getDailyDrawRegistryByTenant(tenantId: String): List<DailyDrawRegistryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyDrawRegistryEntries(entries: List<DailyDrawRegistryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyDrawRegistryEntry(entry: DailyDrawRegistryEntity)

    @Query("DELETE FROM daily_draw_registry WHERE drawId = :drawId")
    suspend fun deleteDailyDrawRegistryByDraw(drawId: String)

    // --- Administrator Draw Modification Notifications (Owner Winning Number Edits) ---
    @Query("SELECT * FROM admin_draw_modification_notifications ORDER BY isRead ASC, createdAt DESC")
    fun observeAllAdminDrawNotifications(): Flow<List<AdminDrawModificationNotificationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAdminDrawNotifications(notifications: List<AdminDrawModificationNotificationEntity>)

    @Query("UPDATE admin_draw_modification_notifications SET isRead = 1 WHERE id = :notificationId")
    suspend fun markAdminDrawNotificationRead(notificationId: String)

    @Query("UPDATE admin_draw_modification_notifications SET isRead = 1 WHERE adminId = :adminId AND isRead = 0")
    suspend fun markAllAdminDrawNotificationsRead(adminId: String)

    // --- Draw Creation & Modification History ---
    @Query("SELECT * FROM draw_change_history ORDER BY createdAt DESC")
    fun observeAllDrawChangeHistory(): Flow<List<DrawChangeHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDrawChangeHistory(entry: DrawChangeHistoryEntity)

    // --- Booth Creation & Modification History ---
    @Query("SELECT * FROM booth_change_history ORDER BY createdAt DESC")
    fun observeAllBoothChangeHistory(): Flow<List<BoothChangeHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBoothChangeHistory(entry: BoothChangeHistoryEntity)

    // --- Deleted Ticket Reports ---
    @Query("SELECT * FROM deleted_ticket_reports ORDER BY deletedAt DESC")
    fun observeAllDeletedTicketReports(): Flow<List<DeletedTicketReportEntity>>

    @Query("SELECT * FROM deleted_ticket_reports WHERE boothId = :boothId AND drawId = :drawId AND drawDateKey = :drawDateKey ORDER BY deletedAt DESC")
    suspend fun getDeletedTicketReportsForBoothDrawDate(
        boothId: String,
        drawId: String,
        drawDateKey: String
    ): List<DeletedTicketReportEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDeletedTicketReport(report: DeletedTicketReportEntity)

    // --- Internal Winning Number Sales (Pendiente de Pago / Pagado) ---
    @Query("SELECT * FROM winning_number_sales ORDER BY drawDateMillis DESC, saleCreatedAt DESC")
    fun observeAllWinningNumberSales(): Flow<List<WinningNumberSaleEntity>>

    @Query("SELECT * FROM winning_number_sales WHERE drawId = :drawId AND drawDateKey = :drawDateKey ORDER BY saleCreatedAt DESC")
    suspend fun getWinningNumberSalesByDrawAndDate(
        drawId: String,
        drawDateKey: String
    ): List<WinningNumberSaleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWinningNumberSales(records: List<WinningNumberSaleEntity>)

    @Query("DELETE FROM winning_number_sales WHERE id IN (:ids) AND payoutStatus = 'PENDING_PAYOUT'")
    suspend fun deleteWinningNumberSalesByIds(ids: List<String>)

    @Query("UPDATE winning_number_sales SET payoutStatus = 'PAID', paidAt = :paidAt, updatedAt = :updatedAt WHERE ticketFolioUuid = :folioUuid AND payoutStatus = 'PENDING_PAYOUT'")
    suspend fun markWinningNumberSalesPaidByFolio(folioUuid: String, paidAt: Long, updatedAt: Long)

    @Query(
        "UPDATE winning_number_sales " +
            "SET payoutStatus = 'PAID', paidAt = :paidAt, paidByUserId = :paidByUserId, " +
            "paidByName = :paidByName, paidByRole = :paidByRole, paidNote = :paidNote, updatedAt = :updatedAt " +
            "WHERE ticketFolioUuid = :folioUuid AND payoutStatus = 'PENDING_PAYOUT'"
    )
    suspend fun markWinningNumberSalesPaidWithDetailsByFolio(
        folioUuid: String,
        paidAt: Long,
        paidByUserId: String,
        paidByName: String,
        paidByRole: String,
        paidNote: String,
        updatedAt: Long
    )

    @Query("UPDATE winning_number_sales SET paidNote = :paidNote, updatedAt = :updatedAt WHERE ticketFolioUuid = :folioUuid")
    suspend fun updateWinningNumberSalesPaidNoteByFolio(
        folioUuid: String,
        paidNote: String,
        updatedAt: Long
    )

    // --- Executive Winning Draw Summaries (Owner & Management) ---
    @Query("SELECT * FROM executive_winning_draw_summaries ORDER BY drawDateMillis DESC, cutoffTime ASC, updatedAt DESC")
    fun observeAllExecutiveWinningDrawSummaries(): Flow<List<ExecutiveWinningDrawSummaryEntity>>

    @Query("SELECT * FROM executive_winning_draw_summaries WHERE id = :id LIMIT 1")
    suspend fun getExecutiveWinningDrawSummaryById(id: String): ExecutiveWinningDrawSummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExecutiveWinningDrawSummary(summary: ExecutiveWinningDrawSummaryEntity)

    // --- Manual Temporary Rotator Booth Assignments ---
    @Query("SELECT * FROM rotator_booth_assignments ORDER BY createdAt DESC")
    fun observeAllRotatorBoothAssignments(): Flow<List<RotatorBoothAssignmentEntity>>

    @Query("SELECT * FROM rotator_booth_assignments WHERE tenantId = :tenantId ORDER BY createdAt DESC")
    suspend fun getRotatorBoothAssignmentsByTenant(tenantId: String): List<RotatorBoothAssignmentEntity>

    @Query("SELECT * FROM rotator_booth_assignments WHERE id = :id LIMIT 1")
    suspend fun getRotatorBoothAssignmentById(id: String): RotatorBoothAssignmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRotatorBoothAssignment(assignment: RotatorBoothAssignmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRotatorBoothAssignments(assignments: List<RotatorBoothAssignmentEntity>)

    // --- Seller Non-Worked Shifts & Rotator Sold-Draw Earnings (HR / RRHH) ---
    @Query("SELECT * FROM seller_non_worked_shifts ORDER BY shiftDateMillis DESC, cutoffTime ASC, createdAt DESC")
    fun observeAllSellerNonWorkedShifts(): Flow<List<SellerNonWorkedShiftEntity>>

    @Query("SELECT * FROM seller_non_worked_shifts WHERE tenantId = :tenantId ORDER BY shiftDateMillis DESC, cutoffTime ASC")
    suspend fun getSellerNonWorkedShiftsByTenant(tenantId: String): List<SellerNonWorkedShiftEntity>

    @Query("SELECT * FROM seller_non_worked_shifts WHERE assignmentId = :assignmentId")
    suspend fun getSellerNonWorkedShiftsByAssignment(assignmentId: String): List<SellerNonWorkedShiftEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSellerNonWorkedShifts(shifts: List<SellerNonWorkedShiftEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSellerNonWorkedShift(shift: SellerNonWorkedShiftEntity)

    // --- Booth Thermal Paper Roll Inventory & Print Consumption Logs ---
    @Query("SELECT * FROM booth_paper_roll_configs ORDER BY boothName ASC")
    fun observeAllBoothPaperRollConfigs(): Flow<List<BoothPaperRollConfigEntity>>

    @Query("SELECT * FROM booth_paper_roll_configs WHERE boothId = :boothId LIMIT 1")
    suspend fun getBoothPaperRollConfigByBoothId(boothId: String): BoothPaperRollConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBoothPaperRollConfig(config: BoothPaperRollConfigEntity)

    @Query("SELECT * FROM paper_roll_consumption_logs ORDER BY createdAt DESC LIMIT 500")
    fun observeAllPaperRollConsumptionLogs(): Flow<List<PaperRollConsumptionLogEntity>>

    @Query("SELECT * FROM paper_roll_consumption_logs WHERE boothId = :boothId ORDER BY createdAt DESC LIMIT 200")
    suspend fun getPaperRollConsumptionLogsByBooth(boothId: String): List<PaperRollConsumptionLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPaperRollConsumptionLog(log: PaperRollConsumptionLogEntity)

    // --- Caja -> Administrator Paper Roll Assignments & Admin -> Booth Distributions ---
    @Query("SELECT * FROM admin_paper_roll_assignments ORDER BY createdAt DESC")
    fun observeAllAdminPaperRollAssignments(): Flow<List<AdminPaperRollAssignmentEntity>>

    @Query("SELECT * FROM admin_paper_roll_assignments WHERE adminId = :adminId ORDER BY createdAt ASC")
    suspend fun getAdminPaperRollAssignmentsByAdmin(adminId: String): List<AdminPaperRollAssignmentEntity>

    @Query("SELECT * FROM admin_paper_roll_assignments WHERE id = :id LIMIT 1")
    suspend fun getAdminPaperRollAssignmentById(id: String): AdminPaperRollAssignmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdminPaperRollAssignment(assignment: AdminPaperRollAssignmentEntity)

    @Query("SELECT * FROM admin_paper_roll_distributions ORDER BY createdAt DESC LIMIT 500")
    fun observeAllAdminPaperRollDistributions(): Flow<List<AdminPaperRollDistributionLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAdminPaperRollDistribution(log: AdminPaperRollDistributionLogEntity)

    // --- Commission Administrator Utilería (Operating Expense Ledger) ---
    @Query("SELECT * FROM admin_utileria_expenses ORDER BY expenseDateKey DESC, createdAt DESC")
    fun observeAllAdminUtileriaExpenses(): Flow<List<AdminUtileriaExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAdminUtileriaExpense(expense: AdminUtileriaExpenseEntity)

    @Query("DELETE FROM admin_utileria_expenses WHERE id = :id")
    suspend fun deleteAdminUtileriaExpenseById(id: String)

    @Query("SELECT * FROM fraud_alerts WHERE tenantId = :tenantId AND category = :category AND boothId = :boothId AND isResolved = 0 ORDER BY createdAt DESC")
    suspend fun getUnresolvedAlertsByCategoryAndBooth(tenantId: String, category: String, boothId: String): List<FraudAnomalyAlertEntity>

    // --- Corporate Internal Collection Invoices (External users isolated in ExternalCollectionDatabase) ---
    @Query("SELECT * FROM collection_invoices ORDER BY createdAt DESC")
    fun observeAllCollectionInvoices(): Flow<List<CollectionInvoiceEntity>>

    @Query("SELECT * FROM collection_invoices WHERE id = :id LIMIT 1")
    suspend fun getCollectionInvoiceById(id: String): CollectionInvoiceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollectionInvoice(invoice: CollectionInvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollectionInvoices(invoices: List<CollectionInvoiceEntity>)

    @Query("DELETE FROM collection_invoices WHERE id = :id")
    suspend fun deleteCollectionInvoiceById(id: String)

    @Query("UPDATE finished_draw_records SET collectionStatus = 'COLLECTED' WHERE tenantId = :tenantId AND boothId = :boothId AND drawId = :drawId AND shiftDayKey = :shiftDayKey")
    suspend fun markFinishedDrawRecordCollectedForBoothDrawDay(
        tenantId: String,
        boothId: String,
        drawId: String,
        shiftDayKey: String
    )

    @Query("UPDATE finished_draw_records SET collectionStatus = 'PENDING' WHERE tenantId = :tenantId AND boothId = :boothId AND drawId = :drawId AND shiftDayKey = :shiftDayKey")
    suspend fun markFinishedDrawRecordPendingForBoothDrawDay(
        tenantId: String,
        boothId: String,
        drawId: String,
        shiftDayKey: String
    )

    @Query("UPDATE finished_draw_records SET cajaPaymentStatus = 'PAID_TO_CAJA', paidToCajaAt = :paidAt WHERE tenantId = :tenantId AND boothId = :boothId AND drawId = :drawId AND shiftDayKey = :shiftDayKey")
    suspend fun markFinishedDrawRecordPaidToCajaForBoothDrawDay(
        tenantId: String,
        boothId: String,
        drawId: String,
        shiftDayKey: String,
        paidAt: Long
    )

    // --- Reclaimed Pending Prizes (Premios Pendientes por Pagar Requeridos por Administrador) ---
    @Query("SELECT * FROM reclaimed_pending_prizes ORDER BY createdAt DESC")
    fun observeAllReclaimedPendingPrizes(): Flow<List<ReclaimedPendingPrizeEntity>>

    @Query("SELECT * FROM reclaimed_pending_prizes WHERE id = :id LIMIT 1")
    suspend fun getReclaimedPendingPrizeById(id: String): ReclaimedPendingPrizeEntity?

    @Query("SELECT * FROM reclaimed_pending_prizes WHERE sourceInvoiceId = :invoiceId")
    suspend fun getReclaimedPendingPrizesByInvoice(invoiceId: String): List<ReclaimedPendingPrizeEntity>

    @Query("SELECT * FROM reclaimed_pending_prizes WHERE ticketFolioUuid = :folioUuid")
    suspend fun getReclaimedPendingPrizesByFolio(folioUuid: String): List<ReclaimedPendingPrizeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReclaimedPendingPrize(item: ReclaimedPendingPrizeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReclaimedPendingPrizes(items: List<ReclaimedPendingPrizeEntity>)

    @Query("DELETE FROM reclaimed_pending_prizes WHERE sourceInvoiceId = :invoiceId")
    suspend fun deleteReclaimedPendingPrizesByInvoice(invoiceId: String)

    // --- Independent Reclaimed Prize Return Invoices (Facturas de Devolución de Premios Requeridos) ---
    @Query("SELECT * FROM reclaimed_prize_return_invoices ORDER BY createdAt DESC")
    fun observeAllReclaimedPrizeReturnInvoices(): Flow<List<ReclaimedPrizeReturnInvoiceEntity>>

    @Query("SELECT * FROM reclaimed_prize_return_invoices WHERE id = :id LIMIT 1")
    suspend fun getReclaimedPrizeReturnInvoiceById(id: String): ReclaimedPrizeReturnInvoiceEntity?

    @Query("SELECT * FROM reclaimed_prize_return_invoices WHERE reclaimedPrizeId = :reclaimedPrizeId ORDER BY createdAt DESC")
    suspend fun getReclaimedPrizeReturnInvoicesByPrizeId(reclaimedPrizeId: String): List<ReclaimedPrizeReturnInvoiceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertReclaimedPrizeReturnInvoice(item: ReclaimedPrizeReturnInvoiceEntity)

    @Query(
        "UPDATE ticket_sales " +
            "SET isPrizeReclaimedByAdmin = :reclaimed, " +
            "prizeReclaimedStatus = :status, " +
            "prizeReclaimedByAdminName = :adminName, " +
            "prizeReclaimedInvoiceFolio = :invoiceFolio, " +
            "prizeReclaimedAt = :reclaimedAt " +
            "WHERE ticketFolioUuid = :folioUuid AND isVoided = 0"
    )
    suspend fun updateTicketPrizeReclaimStatus(
        folioUuid: String,
        reclaimed: Boolean,
        status: String,
        adminName: String,
        invoiceFolio: String,
        reclaimedAt: Long?
    )

    @Query(
        "UPDATE winning_number_sales " +
            "SET isPrizeReclaimedByAdmin = :reclaimed, " +
            "prizeReclaimedStatus = :status, " +
            "prizeReclaimedByAdminName = :adminName, " +
            "prizeReclaimedInvoiceFolio = :invoiceFolio, " +
            "prizeReclaimedAt = :reclaimedAt, " +
            "updatedAt = :updatedAt " +
            "WHERE ticketFolioUuid = :folioUuid"
    )
    suspend fun updateWinningNumberSalePrizeReclaimStatus(
        folioUuid: String,
        reclaimed: Boolean,
        status: String,
        adminName: String,
        invoiceFolio: String,
        reclaimedAt: Long?,
        updatedAt: Long
    )

    // --- Independent Collection Invoice Discounts Registry (Admin & Seller) ---
    @Query("SELECT * FROM collection_invoice_discounts ORDER BY discountDateMillis DESC, createdAt DESC")
    fun observeAllCollectionInvoiceDiscounts(): Flow<List<CollectionInvoiceDiscountEntity>>

    @Query("SELECT * FROM collection_invoice_discounts WHERE id = :id LIMIT 1")
    suspend fun getCollectionInvoiceDiscountById(id: String): CollectionInvoiceDiscountEntity?

    @Query("SELECT * FROM collection_invoice_discounts WHERE invoiceId = :invoiceId ORDER BY createdAt ASC")
    suspend fun getCollectionInvoiceDiscountsByInvoice(invoiceId: String): List<CollectionInvoiceDiscountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollectionInvoiceDiscount(item: CollectionInvoiceDiscountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCollectionInvoiceDiscounts(items: List<CollectionInvoiceDiscountEntity>)

    @Query("DELETE FROM collection_invoice_discounts WHERE invoiceId = :invoiceId")
    suspend fun deleteCollectionInvoiceDiscountsByInvoice(invoiceId: String)

    @Query("DELETE FROM collection_invoice_discounts WHERE id = :id")
    suspend fun deleteCollectionInvoiceDiscountById(id: String)

    // --- Rotator Cash Collections ("Cobro Rotador" Audit Records) ---
    @Query("SELECT * FROM rotator_cash_collections ORDER BY createdAt DESC")
    fun observeAllRotatorCashCollections(): Flow<List<RotatorCashCollectionEntity>>

    @Query("SELECT * FROM rotator_cash_collections WHERE id = :id LIMIT 1")
    suspend fun getRotatorCashCollectionById(id: String): RotatorCashCollectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRotatorCashCollection(item: RotatorCashCollectionEntity)

    @Query("DELETE FROM rotator_cash_collections WHERE id = :id")
    suspend fun deleteRotatorCashCollectionById(id: String)

    // --- Deleted Rotator Invoices Audit History ---
    @Query("SELECT * FROM deleted_rotator_cash_collections ORDER BY deletedAt DESC")
    fun observeAllDeletedRotatorCashCollections(): Flow<List<DeletedRotatorCashCollectionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeletedRotatorCashCollection(item: DeletedRotatorCashCollectionEntity)

    // --- Deleted Unpaid Collection Invoices ("Fact GenPend" Audit History) ---
    @Query("SELECT * FROM deleted_collection_invoices ORDER BY deletedAt DESC")
    fun observeAllDeletedCollectionInvoices(): Flow<List<DeletedCollectionInvoiceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeletedCollectionInvoice(item: DeletedCollectionInvoiceEntity)

    // --- Administrator Priority Messages & Orientations to Booths / Sellers ---
    @Query("SELECT * FROM admin_booth_messages ORDER BY createdAt DESC")
    fun observeAllAdminBoothMessages(): Flow<List<AdminBoothMessageEntity>>

    @Query("SELECT * FROM admin_booth_messages WHERE id = :id LIMIT 1")
    suspend fun getAdminBoothMessageById(id: String): AdminBoothMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdminBoothMessage(item: AdminBoothMessageEntity)

    @Query("DELETE FROM admin_booth_messages WHERE id = :id")
    suspend fun deleteAdminBoothMessageById(id: String)

    // --- HR Holidays (Annual Fixed-Salary Holiday Calendar) ---
    @Query("SELECT * FROM hr_holidays ORDER BY dateKey ASC")
    fun observeAllHrHolidays(): Flow<List<HrHolidayEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHrHoliday(item: HrHolidayEntity)

    @Query("DELETE FROM hr_holidays WHERE id = :id")
    suspend fun deleteHrHolidayById(id: String)

    // --- HR Benefit Overrides (Editable Aguinaldo & Vacaciones) ---
    @Query("SELECT * FROM hr_benefit_overrides ORDER BY updatedAt DESC")
    fun observeAllHrBenefitOverrides(): Flow<List<HrBenefitOverrideEntity>>

    @Query("SELECT * FROM hr_benefit_overrides WHERE tenantId = :tenantId AND userId = :userId AND year = :year LIMIT 1")
    suspend fun getHrBenefitOverride(tenantId: String, userId: String, year: Int): HrBenefitOverrideEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHrBenefitOverride(item: HrBenefitOverrideEntity)

    // --- HR Contract Liquidations & Liquidated Users Registry ---
    @Query("SELECT * FROM hr_contract_liquidations ORDER BY createdAt DESC")
    fun observeAllHrContractLiquidations(): Flow<List<HrContractLiquidationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHrContractLiquidation(item: HrContractLiquidationEntity)

    // --- HR User Modification & Deletion Audit History ---
    @Query("SELECT * FROM hr_user_change_history ORDER BY createdAt DESC")
    fun observeAllHrUserChangeHistory(): Flow<List<HrUserChangeHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHrUserChangeHistory(item: HrUserChangeHistoryEntity)

    // --- HR Batch Payroll Runs (Weekly / Biweekly / Monthly) ---
    @Query("SELECT * FROM hr_payroll_runs ORDER BY createdAt DESC")
    fun observeAllHrPayrollRuns(): Flow<List<HrPayrollRunEntity>>

    @Query("SELECT * FROM hr_payroll_runs WHERE id = :id LIMIT 1")
    suspend fun getHrPayrollRunById(id: String): HrPayrollRunEntity?

    @Query("SELECT * FROM hr_payroll_runs WHERE tenantId = :tenantId AND category = :category ORDER BY startDateKey DESC")
    suspend fun getHrPayrollRunsForTenantAndCategory(tenantId: String, category: String): List<HrPayrollRunEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHrPayrollRun(item: HrPayrollRunEntity)

    @Query("DELETE FROM hr_payroll_runs WHERE id = :id")
    suspend fun deleteHrPayrollRunById(id: String)

    // --- HR Benefit Settlements (Aguinaldo & Vacaciones partial/annual liquidations) ---
    @Query("SELECT * FROM hr_benefit_settlements ORDER BY periodEndDateKey DESC, createdAt DESC")
    fun observeAllHrBenefitSettlements(): Flow<List<HrBenefitSettlementEntity>>

    @Query("SELECT * FROM hr_benefit_settlements WHERE tenantId = :tenantId AND userId = :userId ORDER BY periodEndDateKey DESC, createdAt DESC")
    suspend fun getHrBenefitSettlementsForUser(tenantId: String, userId: String): List<HrBenefitSettlementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHrBenefitSettlement(item: HrBenefitSettlementEntity)

    // --- HR Staff Absences (Management-recorded absences for Administrators & Cashiers) ---
    @Query("SELECT * FROM hr_staff_absences ORDER BY absenceDateKey DESC, createdAt DESC")
    fun observeAllHrStaffAbsences(): Flow<List<HrStaffAbsenceEntity>>

    @Query("SELECT * FROM hr_staff_absences WHERE tenantId = :tenantId AND userId = :userId AND absenceDateKey = :absenceDateKey LIMIT 1")
    suspend fun getHrStaffAbsenceForDate(tenantId: String, userId: String, absenceDateKey: String): HrStaffAbsenceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHrStaffAbsence(item: HrStaffAbsenceEntity)

    @Query("DELETE FROM hr_staff_absences WHERE id = :id")
    suspend fun deleteHrStaffAbsenceById(id: String)

    // --- HR Loan Petty Cash Movements (Caja Chica de Préstamos) ---
    @Query("SELECT * FROM hr_loan_fund_movements ORDER BY createdAt DESC")
    fun observeAllHrLoanFundMovements(): Flow<List<HrLoanFundMovementEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHrLoanFundMovement(item: HrLoanFundMovementEntity)

    // --- Cross-Department Debit Requests: RRHH Préstamos -> Departamento de Caja ---
    @Query("SELECT * FROM caja_loan_fund_requests ORDER BY createdAt DESC")
    fun observeAllCajaLoanFundRequests(): Flow<List<CajaLoanFundRequestEntity>>

    @Query("SELECT * FROM caja_loan_fund_requests WHERE id = :id LIMIT 1")
    suspend fun getCajaLoanFundRequestById(id: String): CajaLoanFundRequestEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCajaLoanFundRequest(item: CajaLoanFundRequestEntity)

    @Update
    suspend fun updateCajaLoanFundRequest(item: CajaLoanFundRequestEntity)

    // --- Admin Nómina Payment Verifications (Admin -> Seller/Rotator confirmation flow) ---
    @Query("SELECT * FROM admin_payroll_verifications ORDER BY updatedAt DESC, createdAt DESC")
    fun observeAllAdminPayrollVerifications(): Flow<List<AdminPayrollVerificationEntity>>

    @Query("SELECT * FROM admin_payroll_verifications WHERE id = :id LIMIT 1")
    suspend fun getAdminPayrollVerificationById(id: String): AdminPayrollVerificationEntity?

    @Query(
        "SELECT * FROM admin_payroll_verifications " +
            "WHERE tenantId = :tenantId AND administratorId = :administratorId " +
            "AND employeeId = :employeeId AND periodStartDateKey = :startDateKey " +
            "AND periodEndDateKey = :endDateKey LIMIT 1"
    )
    suspend fun findAdminPayrollVerificationForPeriod(
        tenantId: String,
        administratorId: String,
        employeeId: String,
        startDateKey: String,
        endDateKey: String
    ): AdminPayrollVerificationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAdminPayrollVerification(item: AdminPayrollVerificationEntity)

    @Update
    suspend fun updateAdminPayrollVerification(item: AdminPayrollVerificationEntity)

    // --- Caja Department -> Administrator Collection Invoices (Dual Verification) ---
    @Query("SELECT * FROM caja_admin_invoices ORDER BY updatedAt DESC, createdAt DESC")
    fun observeAllCajaAdminInvoices(): Flow<List<CajaAdminInvoiceEntity>>

    @Query("SELECT * FROM caja_admin_invoices WHERE id = :id LIMIT 1")
    suspend fun getCajaAdminInvoiceById(id: String): CajaAdminInvoiceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCajaAdminInvoice(item: CajaAdminInvoiceEntity)

    @Update
    suspend fun updateCajaAdminInvoice(item: CajaAdminInvoiceEntity)

    @Query("DELETE FROM caja_admin_invoices WHERE id = :id")
    suspend fun deleteCajaAdminInvoiceById(id: String)

    // --- Caja Initial Funding Invoices (Management -> Caja) ---
    @Query("SELECT * FROM caja_initial_funding_invoices ORDER BY createdAt DESC, updatedAt DESC")
    fun observeAllCajaInitialFundingInvoices(): Flow<List<CajaInitialFundingInvoiceEntity>>

    @Query("SELECT * FROM caja_initial_funding_invoices WHERE id = :id LIMIT 1")
    suspend fun getCajaInitialFundingInvoiceById(id: String): CajaInitialFundingInvoiceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCajaInitialFundingInvoice(item: CajaInitialFundingInvoiceEntity)

    @Update
    suspend fun updateCajaInitialFundingInvoice(item: CajaInitialFundingInvoiceEntity)

    @Query("DELETE FROM caja_initial_funding_invoices WHERE id = :id")
    suspend fun deleteCajaInitialFundingInvoiceById(id: String)
}
