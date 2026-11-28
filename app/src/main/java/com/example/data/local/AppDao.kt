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

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getUserById(id: String): UserEntity?

    @Query("SELECT COUNT(*) FROM users WHERE (administratorId = :adminId OR createdByUserId = :adminId) AND (role = 'SELLER' OR role = 'ROTATOR')")
    suspend fun countSellersCreatedByAdmin(adminId: String): Int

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

    @Query("SELECT * FROM number_rules WHERE tenantId = :tenantId")
    fun observeNumberRulesByTenant(tenantId: String): Flow<List<NumberRuleEntity>>

    @Query("SELECT * FROM number_rules")
    fun observeAllNumberRules(): Flow<List<NumberRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNumberRule(rule: NumberRuleEntity)

    @Query("UPDATE number_rules SET isRestricted = 0 WHERE tenantId = :tenantId AND number = :number")
    suspend fun unrestrictNumberAcrossTenant(tenantId: String, number: String)

    // --- Booths ---
    @Query("SELECT * FROM booths WHERE tenantId = :tenantId ORDER BY createdAt ASC")
    fun observeBoothsByTenant(tenantId: String): Flow<List<BoothEntity>>

    @Query("SELECT * FROM booths ORDER BY createdAt ASC")
    fun observeAllBooths(): Flow<List<BoothEntity>>

    @Query("SELECT COUNT(*) FROM booths WHERE adminId = :adminId")
    suspend fun countBoothsByAdmin(adminId: String): Int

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

    // --- Promotions ---
    @Query("SELECT * FROM promotions ORDER BY createdAt DESC")
    fun observeAllPromotions(): Flow<List<PromotionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPromotion(promo: PromotionEntity)

    @Update
    suspend fun updatePromotion(promo: PromotionEntity)

    @Query("DELETE FROM promotions WHERE id = :promoId")
    suspend fun deletePromotionById(promoId: String)

    // --- Seller Persistent Customer Database ---
    @Query("SELECT * FROM customers ORDER BY createdAt DESC")
    fun observeAllCustomers(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers WHERE uniqueCode = :code LIMIT 1")
    suspend fun getCustomerByCode(code: String): CustomerEntity?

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
}
