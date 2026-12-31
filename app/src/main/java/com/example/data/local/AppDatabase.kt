package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TenantEntity::class,
        RaffleNameEntity::class,
        UserEntity::class,
        DrawEntity::class,
        NumberRuleEntity::class,
        BoothEntity::class,
        PromotionEntity::class,
        CustomerEntity::class,
        TicketSaleEntity::class,
        CashHandoverEntity::class,
        CashierExpenseEntity::class,
        SupplyInventoryEntity::class,
        SubstituteShiftEntity::class,
        AttendanceLogEntity::class,
        PerformanceEvalEntity::class,
        PayrollReceiptEntity::class,
        InternalLoanEntity::class,
        FraudAnomalyAlertEntity::class,
        SystemMaintenanceLogEntity::class,
        AuditLogEntity::class,
        FinishedDrawRecordEntity::class,
        DailyDrawRegistryEntity::class,
        AdminDrawModificationNotificationEntity::class,
        DrawChangeHistoryEntity::class,
        BoothChangeHistoryEntity::class,
        DeletedTicketReportEntity::class,
        WinningNumberSaleEntity::class,
        ExecutiveWinningDrawSummaryEntity::class,
        RotatorBoothAssignmentEntity::class,
        SellerNonWorkedShiftEntity::class,
        BoothPaperRollConfigEntity::class,
        PaperRollConsumptionLogEntity::class,
        AdminPaperRollAssignmentEntity::class,
        AdminPaperRollDistributionLogEntity::class,
        AdminUtileriaExpenseEntity::class,
        CollectionInvoiceEntity::class,
        CollectionInvoiceDiscountEntity::class,
        ReclaimedPendingPrizeEntity::class,
        ReclaimedPrizeReturnInvoiceEntity::class,
        RotatorCashCollectionEntity::class,
        DeletedCollectionInvoiceEntity::class,
        DeletedRotatorCashCollectionEntity::class,
        AdminBoothMessageEntity::class,
        HrHolidayEntity::class,
        HrBenefitOverrideEntity::class,
        HrContractLiquidationEntity::class,
        HrUserChangeHistoryEntity::class,
        HrPayrollRunEntity::class,
        HrBenefitSettlementEntity::class,
        HrStaffAbsenceEntity::class,
        HrLoanFundMovementEntity::class,
        CajaLoanFundRequestEntity::class,
        AdminPayrollVerificationEntity::class,
        CajaAdminInvoiceEntity::class,
        CajaInitialFundingInvoiceEntity::class
    ],
    version = 54,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE booths ADD COLUMN drawSalesLimitsCsv TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN assignedBoothId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE users ADD COLUMN assignedBoothName TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    UPDATE users
                    SET assignedBoothId = COALESCE((SELECT b.id FROM booths b WHERE b.assignedSellerId = users.id ORDER BY b.createdAt DESC LIMIT 1), ''),
                        assignedBoothName = COALESCE((SELECT b.name FROM booths b WHERE b.assignedSellerId = users.id ORDER BY b.createdAt DESC LIMIT 1), '')
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `finished_draw_records` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `drawId` TEXT NOT NULL,
                        `drawName` TEXT NOT NULL,
                        `drawColorHex` INTEGER NOT NULL,
                        `cutoffTime` TEXT NOT NULL,
                        `payoutMultiplier` REAL NOT NULL,
                        `raffleName` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `sellerId` TEXT NOT NULL,
                        `sellerName` TEXT NOT NULL,
                        `sellerRole` TEXT NOT NULL,
                        `shiftDayKey` TEXT NOT NULL,
                        `shiftDateMillis` INTEGER NOT NULL,
                        `totalSold` REAL NOT NULL,
                        `playCount` INTEGER NOT NULL,
                        `winningNumber` TEXT,
                        `equivalentPrize` REAL NOT NULL,
                        `winningPlayCount` INTEGER NOT NULL,
                        `collectionStatus` TEXT NOT NULL,
                        `finalizedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_draw_registry` (
                        `id` TEXT NOT NULL,
                        `dailyIdentifier` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `drawId` TEXT NOT NULL,
                        `drawName` TEXT NOT NULL,
                        `drawColorHex` INTEGER NOT NULL,
                        `cutoffTime` TEXT NOT NULL,
                        `payoutMultiplier` REAL NOT NULL,
                        `maxTotalRiskCap` REAL NOT NULL,
                        `drawDateKey` TEXT NOT NULL,
                        `drawDateMillis` INTEGER NOT NULL,
                        `winningNumber` TEXT,
                        `declaredByUserId` TEXT,
                        `declaredByName` TEXT,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `admin_draw_modification_notifications` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `drawId` TEXT NOT NULL,
                        `dailyIdentifier` TEXT NOT NULL,
                        `drawName` TEXT NOT NULL,
                        `drawColorHex` INTEGER NOT NULL,
                        `drawDateKey` TEXT NOT NULL,
                        `drawDateMillis` INTEGER NOT NULL,
                        `previousWinningNumber` TEXT,
                        `newWinningNumber` TEXT NOT NULL,
                        `modifiedCount` INTEGER NOT NULL,
                        `skippedNonPendingCount` INTEGER NOT NULL,
                        `modifiedByOwnerId` TEXT NOT NULL,
                        `modifiedByOwnerName` TEXT NOT NULL,
                        `isRead` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `draw_change_history` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `drawId` TEXT NOT NULL,
                        `actionType` TEXT NOT NULL,
                        `actorUserId` TEXT NOT NULL,
                        `actorName` TEXT NOT NULL,
                        `actorRole` TEXT NOT NULL,
                        `drawName` TEXT NOT NULL,
                        `colorHex` INTEGER NOT NULL,
                        `cutoffTime` TEXT NOT NULL,
                        `payoutMultiplier` REAL NOT NULL,
                        `maxTotalRiskCap` REAL NOT NULL,
                        `maxRestrictedPerBuyer` REAL NOT NULL,
                        `previousDrawName` TEXT,
                        `previousCutoffTime` TEXT,
                        `previousPayoutMultiplier` REAL,
                        `previousMaxTotalRiskCap` REAL,
                        `previousMaxRestrictedPerBuyer` REAL,
                        `previousColorHex` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `booth_change_history` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `actionType` TEXT NOT NULL,
                        `actorUserId` TEXT NOT NULL,
                        `actorName` TEXT NOT NULL,
                        `actorRole` TEXT NOT NULL,
                        `raffleName` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `location` TEXT NOT NULL,
                        `assignedSellerName` TEXT NOT NULL,
                        `salesLimit` REAL NOT NULL,
                        `permittedDrawNames` TEXT NOT NULL,
                        `capModeLabel` TEXT NOT NULL,
                        `salesRegimeLabel` TEXT NOT NULL,
                        `physicalPrintEnabled` INTEGER NOT NULL,
                        `isSuspended` INTEGER NOT NULL,
                        `previousRaffleName` TEXT,
                        `previousBoothName` TEXT,
                        `previousLocation` TEXT,
                        `previousAssignedSellerName` TEXT,
                        `previousSalesLimit` REAL,
                        `previousPermittedDrawNames` TEXT,
                        `previousCapModeLabel` TEXT,
                        `previousSalesRegimeLabel` TEXT,
                        `previousPhysicalPrintEnabled` INTEGER,
                        `previousIsSuspended` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE booths ADD COLUMN boothCode TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    UPDATE booths
                    SET boothCode = 'PST-' || UPPER(SUBSTR(REPLACE(id, '-', ''), 1, 6))
                    WHERE boothCode = ''
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN boothCode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN boothName TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    UPDATE ticket_sales
                    SET boothCode = COALESCE((SELECT b.boothCode FROM booths b WHERE b.id = ticket_sales.boothId LIMIT 1), ''),
                        boothName = COALESCE((SELECT b.name FROM booths b WHERE b.id = ticket_sales.boothId LIMIT 1), '')
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `deleted_ticket_reports` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `ticketFolioUuid` TEXT NOT NULL,
                        `shortTicketId` TEXT NOT NULL,
                        `qrCodeHash` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `drawId` TEXT NOT NULL,
                        `drawName` TEXT NOT NULL,
                        `drawDateKey` TEXT NOT NULL,
                        `originalSellerId` TEXT NOT NULL,
                        `originalSellerName` TEXT NOT NULL,
                        `originalSellerRole` TEXT NOT NULL,
                        `deletedByUserId` TEXT NOT NULL,
                        `deletedByName` TEXT NOT NULL,
                        `deletedByRole` TEXT NOT NULL,
                        `numbersCount` INTEGER NOT NULL,
                        `numbersSummary` TEXT NOT NULL,
                        `totalAmount` REAL NOT NULL,
                        `currency` TEXT NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `originalSoldAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN declaredWinningNumber TEXT")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizeAmount REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizePayoutStatus TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("UPDATE ticket_sales SET prizePayoutStatus = 'PAID' WHERE isPrizePaid = 1")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `winning_number_sales` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `ticketSaleId` TEXT NOT NULL,
                        `ticketFolioUuid` TEXT NOT NULL,
                        `qrCodeHash` TEXT NOT NULL,
                        `drawId` TEXT NOT NULL,
                        `drawName` TEXT NOT NULL,
                        `drawDateKey` TEXT NOT NULL,
                        `drawDateMillis` INTEGER NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `sellerId` TEXT NOT NULL,
                        `sellerName` TEXT NOT NULL,
                        `sellerRole` TEXT NOT NULL,
                        `winningNumber` TEXT NOT NULL,
                        `betAmount` REAL NOT NULL,
                        `payoutMultiplier` REAL NOT NULL,
                        `prizeAmount` REAL NOT NULL,
                        `payoutStatus` TEXT NOT NULL,
                        `paidAt` INTEGER,
                        `saleCreatedAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `executive_winning_draw_summaries` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `dailyIdentifier` TEXT NOT NULL,
                        `drawId` TEXT NOT NULL,
                        `drawName` TEXT NOT NULL,
                        `drawColorHex` INTEGER NOT NULL,
                        `cutoffTime` TEXT NOT NULL,
                        `drawDateKey` TEXT NOT NULL,
                        `drawDateMillis` INTEGER NOT NULL,
                        `winningNumber` TEXT NOT NULL,
                        `payoutMultiplier` REAL NOT NULL,
                        `winningTicketCount` INTEGER NOT NULL,
                        `winningPlayLinesCount` INTEGER NOT NULL,
                        `pendingPayoutTicketCount` INTEGER NOT NULL,
                        `totalWinningBetAmount` REAL NOT NULL,
                        `totalPrizeAmount` REAL NOT NULL,
                        `internalBoothsWithWinnerCount` INTEGER NOT NULL,
                        `totalInternalBoothsCount` INTEGER NOT NULL,
                        `updatedByUserId` TEXT NOT NULL,
                        `updatedByName` TEXT NOT NULL,
                        `updatedByRole` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizePaidAmount REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizePaidByUserId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizePaidByName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizePaidByRole TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizePaidNote TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE ticket_sales SET prizePaidAmount = prizeAmount WHERE isPrizePaid = 1 AND prizeAmount > 0.0")
                db.execSQL("ALTER TABLE winning_number_sales ADD COLUMN paidByUserId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE winning_number_sales ADD COLUMN paidByName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE winning_number_sales ADD COLUMN paidByRole TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE winning_number_sales ADD COLUMN paidNote TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cash_handovers ADD COLUMN pendingPrizesAmount REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE cash_handovers ADD COLUMN pendingPrizesTicketCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN originalPrinted INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN originalPrintedAt INTEGER")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN lastPrintError TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN printAttemptCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE ticket_sales SET originalPrinted = physicalPrinted")
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE customers ADD COLUMN createdByUserId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN createdByUserName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN createdByBoothId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN createdByBoothCode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE customers ADD COLUMN createdByBoothName TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    UPDATE customers
                    SET createdByUserId = sellerId,
                        createdByUserName = COALESCE((SELECT u.fullName FROM users u WHERE u.id = customers.sellerId LIMIT 1), ''),
                        createdByBoothId = COALESCE((SELECT b.id FROM booths b WHERE b.assignedSellerId = customers.sellerId ORDER BY b.createdAt DESC LIMIT 1), ''),
                        createdByBoothCode = COALESCE((SELECT b.boothCode FROM booths b WHERE b.assignedSellerId = customers.sellerId ORDER BY b.createdAt DESC LIMIT 1), ''),
                        createdByBoothName = COALESCE((SELECT b.name FROM booths b WHERE b.assignedSellerId = customers.sellerId ORDER BY b.createdAt DESC LIMIT 1), '')
                    WHERE createdByUserId = ''
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `rotator_booth_assignments` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `previousSellerId` TEXT NOT NULL,
                        `previousSellerName` TEXT NOT NULL,
                        `rotatorId` TEXT NOT NULL,
                        `rotatorName` TEXT NOT NULL,
                        `allDraws` INTEGER NOT NULL,
                        `targetDrawIdsCsv` TEXT NOT NULL,
                        `targetDrawNames` TEXT NOT NULL,
                        `startDateKey` TEXT NOT NULL,
                        `endDateKey` TEXT NOT NULL,
                        `ratePerDraw` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `completedAt` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `seller_non_worked_shifts` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `assignmentId` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `sellerId` TEXT NOT NULL,
                        `sellerName` TEXT NOT NULL,
                        `rotatorId` TEXT NOT NULL,
                        `rotatorName` TEXT NOT NULL,
                        `drawId` TEXT NOT NULL,
                        `drawName` TEXT NOT NULL,
                        `cutoffTime` TEXT NOT NULL,
                        `shiftDateKey` TEXT NOT NULL,
                        `shiftDateMillis` INTEGER NOT NULL,
                        `sellerShiftWageDeduction` REAL NOT NULL,
                        `rotatorRatePerDraw` REAL NOT NULL,
                        `rotatorSalesTotal` REAL NOT NULL,
                        `rotatorTicketCount` INTEGER NOT NULL,
                        `rotatorSoldInDraw` INTEGER NOT NULL,
                        `rotatorEarnedAmount` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `booth_paper_roll_configs` (
                        `boothId` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `rollWidthCm` REAL NOT NULL,
                        `rollLengthCm` REAL NOT NULL,
                        `assignedRollsCount` INTEGER NOT NULL,
                        `minRollsThreshold` REAL NOT NULL,
                        `totalAssignedCm` REAL NOT NULL,
                        `totalConsumedCm` REAL NOT NULL,
                        `lastRestockedAt` INTEGER NOT NULL,
                        `lastRestockedByUserId` TEXT NOT NULL,
                        `lastRestockedByName` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`boothId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `paper_roll_consumption_logs` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `sellerId` TEXT NOT NULL,
                        `sellerName` TEXT NOT NULL,
                        `documentType` TEXT NOT NULL,
                        `referenceId` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `printedCm` REAL NOT NULL,
                        `copiesCount` INTEGER NOT NULL,
                        `remainingCmAfter` REAL NOT NULL,
                        `remainingRollsAfter` REAL NOT NULL,
                        `triggeredEmergencyAlert` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `collection_invoices` (
                        `id` TEXT NOT NULL,
                        `invoiceFolio` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `isExternalRental` INTEGER NOT NULL,
                        `storagePartition` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `sellerId` TEXT NOT NULL,
                        `sellerName` TEXT NOT NULL,
                        `sellerCompensationType` TEXT NOT NULL,
                        `sellerCommissionPct` REAL NOT NULL,
                        `lastCollectedDrawDate` TEXT NOT NULL,
                        `lastCollectedDrawName` TEXT NOT NULL,
                        `pendingDrawsCount` INTEGER NOT NULL,
                        `includedDrawsSummary` TEXT NOT NULL,
                        `includedDrawKeysCsv` TEXT NOT NULL,
                        `includedDrawDetailsCsv` TEXT NOT NULL,
                        `totalSales` REAL NOT NULL,
                        `totalPrizes` REAL NOT NULL,
                        `sellerCommissionAmount` REAL NOT NULL,
                        `rawBalanceAfterCommission` REAL NOT NULL,
                        `isNegativeBalance` INTEGER NOT NULL,
                        `adminNegativeCoverAmount` REAL NOT NULL,
                        `sellerDiscountAmount` REAL NOT NULL,
                        `sellerDiscountDetail` TEXT NOT NULL,
                        `finalPayableAmount` REAL NOT NULL,
                        `adminCashInflowAmount` REAL NOT NULL,
                        `adminCashOutflowAmount` REAL NOT NULL,
                        `cashDirection` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `sellerPaidAt` INTEGER,
                        `sellerPaidByUserId` TEXT NOT NULL,
                        `sellerPaidByName` TEXT NOT NULL,
                        `sellerConfirmedZeroReceipt` INTEGER NOT NULL,
                        `adminConfirmedAt` INTEGER,
                        `adminConfirmedByUserId` TEXT NOT NULL,
                        `adminConfirmedByName` TEXT NOT NULL,
                        `deliveredToTreasuryAt` INTEGER,
                        `deliveredToTreasuryByUserId` TEXT NOT NULL,
                        `deliveredToTreasuryByName` TEXT NOT NULL,
                        `linkedHandoverId` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reclaimed_pending_prizes` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `isExternalRental` INTEGER NOT NULL,
                        `storagePartition` TEXT NOT NULL,
                        `ticketFolioUuid` TEXT NOT NULL,
                        `shortFolio` TEXT NOT NULL,
                        `qrCodeHash` TEXT NOT NULL,
                        `drawId` TEXT NOT NULL,
                        `drawName` TEXT NOT NULL,
                        `drawDateKey` TEXT NOT NULL,
                        `drawDateDisplay` TEXT NOT NULL,
                        `winningNumber` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `sellerId` TEXT NOT NULL,
                        `sellerName` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `sourceInvoiceId` TEXT NOT NULL,
                        `sourceInvoiceFolio` TEXT NOT NULL,
                        `prizeAmount` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `requestedByCajaUserId` TEXT NOT NULL,
                        `requestedByCajaUserName` TEXT NOT NULL,
                        `reversalRequestedAt` INTEGER,
                        `reversalRequestReason` TEXT NOT NULL,
                        `authorizedByExecUserId` TEXT NOT NULL,
                        `authorizedByExecUserName` TEXT NOT NULL,
                        `authorizedByExecRole` TEXT NOT NULL,
                        `reversalAuthorizedAt` INTEGER,
                        `reversalDecisionNote` TEXT NOT NULL,
                        `returnedToSellerAt` INTEGER,
                        `returnedToSellerByAdminId` TEXT NOT NULL,
                        `returnedToSellerByAdminName` TEXT NOT NULL,
                        `discountedInInvoiceId` TEXT NOT NULL,
                        `discountedInInvoiceFolio` TEXT NOT NULL,
                        `discountedAt` INTEGER,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE collection_invoices ADD COLUMN reclaimedPendingPrizesAmount REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE collection_invoices ADD COLUMN reclaimedPendingPrizesCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE collection_invoices ADD COLUMN reclaimedPendingPrizeFoliosCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE collection_invoices ADD COLUMN sellerDiscountedReclaimedPrizeIdsCsv TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN isPrizeReclaimedByAdmin INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizeReclaimedStatus TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizeReclaimedByAdminName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizeReclaimedInvoiceFolio TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE ticket_sales ADD COLUMN prizeReclaimedAt INTEGER")

                db.execSQL("ALTER TABLE winning_number_sales ADD COLUMN isPrizeReclaimedByAdmin INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE winning_number_sales ADD COLUMN prizeReclaimedStatus TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE winning_number_sales ADD COLUMN prizeReclaimedByAdminName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE winning_number_sales ADD COLUMN prizeReclaimedInvoiceFolio TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE winning_number_sales ADD COLUMN prizeReclaimedAt INTEGER")
            }
        }

        val MIGRATION_23_24 = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE collection_invoices ADD COLUMN sellerConfirmationAcknowledged INTEGER NOT NULL DEFAULT 0")
            }
        }

        private fun addColumnIfMissing(
            db: SupportSQLiteDatabase,
            tableName: String,
            columnName: String,
            columnDefinition: String
        ) {
            var exists = false
            db.query("PRAGMA table_info(`$tableName`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0 && cursor.getString(nameIdx).equals(columnName, ignoreCase = true)) {
                        exists = true
                        break
                    }
                }
            }
            if (!exists) {
                db.execSQL("ALTER TABLE `$tableName` ADD COLUMN `$columnName` $columnDefinition")
            }
        }

        private fun ensureV25AndV26Schema(db: SupportSQLiteDatabase) {
            addColumnIfMissing(db, "users", "maxRotatorsQuota", "INTEGER NOT NULL DEFAULT 1")
            addColumnIfMissing(db, "users", "monthlyFixedSalary", "REAL NOT NULL DEFAULT 0.0")
            addColumnIfMissing(db, "booth_paper_roll_configs", "unitCostPerRoll", "REAL NOT NULL DEFAULT 0.0")
            addColumnIfMissing(db, "booth_paper_roll_configs", "paperTypeDetail", "TEXT NOT NULL DEFAULT ''")
            addColumnIfMissing(db, "collection_invoices", "sellerConfirmationAcknowledged", "INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `admin_paper_roll_assignments` (
                    `id` TEXT NOT NULL,
                    `tenantId` TEXT NOT NULL,
                    `adminId` TEXT NOT NULL,
                    `adminName` TEXT NOT NULL,
                    `isExternalAdmin` INTEGER NOT NULL,
                    `assignedByUserId` TEXT NOT NULL,
                    `assignedByName` TEXT NOT NULL,
                    `assignedByRole` TEXT NOT NULL,
                    `rollWidthCm` REAL NOT NULL,
                    `rollLengthCm` REAL NOT NULL,
                    `paperTypeDetail` TEXT NOT NULL,
                    `quantityRolls` INTEGER NOT NULL,
                    `distributedRolls` INTEGER NOT NULL,
                    `unitCostPerRoll` REAL NOT NULL,
                    `totalCost` REAL NOT NULL,
                    `notes` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `admin_paper_roll_distributions` (
                    `id` TEXT NOT NULL,
                    `tenantId` TEXT NOT NULL,
                    `assignmentId` TEXT NOT NULL,
                    `adminId` TEXT NOT NULL,
                    `adminName` TEXT NOT NULL,
                    `boothId` TEXT NOT NULL,
                    `boothCode` TEXT NOT NULL,
                    `boothName` TEXT NOT NULL,
                    `quantityRolls` INTEGER NOT NULL,
                    `rollWidthCm` REAL NOT NULL,
                    `rollLengthCm` REAL NOT NULL,
                    `unitCostPerRoll` REAL NOT NULL,
                    `totalCost` REAL NOT NULL,
                    `paperTypeDetail` TEXT NOT NULL,
                    `notes` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
        }

        val MIGRATION_24_25 = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureV25AndV26Schema(db)
            }
        }

        val MIGRATION_25_26 = object : Migration(25, 26) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureV25AndV26Schema(db)
            }
        }

        val MIGRATION_26_27 = object : Migration(26, 27) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `admin_utileria_expenses` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `expenseDateKey` TEXT NOT NULL,
                        `expenseDateMillis` INTEGER NOT NULL,
                        `itemType` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `description` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_27_28 = object : Migration(27, 28) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "collection_invoices", "adminDiscountAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "adminDiscountDetail", "TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `collection_invoice_discounts` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `isExternalRental` INTEGER NOT NULL,
                        `storagePartition` TEXT NOT NULL,
                        `invoiceId` TEXT NOT NULL,
                        `invoiceFolio` TEXT NOT NULL,
                        `discountDateKey` TEXT NOT NULL,
                        `discountDateMillis` INTEGER NOT NULL,
                        `discountType` TEXT NOT NULL,
                        `discountTypeLabel` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `detail` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `sellerId` TEXT NOT NULL,
                        `sellerName` TEXT NOT NULL,
                        `detailedByUserId` TEXT NOT NULL,
                        `detailedByName` TEXT NOT NULL,
                        `detailedByRole` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_28_29 = object : Migration(28, 29) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "collection_invoice_discounts", "evaluationStatus", "TEXT NOT NULL DEFAULT 'PENDING_REVIEW'")
                addColumnIfMissing(db, "collection_invoice_discounts", "evaluatedByUserId", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "collection_invoice_discounts", "evaluatedByName", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "collection_invoice_discounts", "evaluatedAt", "INTEGER")
                addColumnIfMissing(db, "collection_invoice_discounts", "evaluationNote", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_29_30 = object : Migration(29, 30) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "draws", "cajaPaymentStatus", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "finished_draw_records", "cajaPaymentStatus", "TEXT NOT NULL DEFAULT 'PENDING_CAJA_PAYMENT'")
                addColumnIfMissing(db, "finished_draw_records", "paidToCajaAt", "INTEGER")
                db.execSQL(
                    "UPDATE finished_draw_records SET cajaPaymentStatus = 'NOT_APPLICABLE' WHERE tenantId != 'tenant_internal_hq'"
                )
                addColumnIfMissing(db, "daily_draw_registry", "cajaPaymentStatus", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "daily_draw_registry", "paidToCajaAt", "INTEGER")
                // Backfill all existing internal draws that already have recorded sales to "Pendiente de pagar a Caja"
                db.execSQL(
                    """
                    UPDATE draws
                    SET cajaPaymentStatus = 'PENDING_CAJA_PAYMENT'
                    WHERE tenantId = 'tenant_internal_hq'
                      AND (
                        EXISTS (
                            SELECT 1 FROM ticket_sales ts
                            WHERE ts.drawId = draws.id
                              AND ts.tenantId = 'tenant_internal_hq'
                              AND ts.isVoided = 0
                              AND ts.amount > 0
                        )
                        OR EXISTS (
                            SELECT 1 FROM finished_draw_records fdr
                            WHERE fdr.drawId = draws.id
                              AND fdr.tenantId = 'tenant_internal_hq'
                              AND fdr.totalSold > 0
                        )
                      )
                    """.trimIndent()
                )
                // Backfill all existing internal daily_draw_registry entries that have recorded sales
                db.execSQL(
                    """
                    UPDATE daily_draw_registry
                    SET cajaPaymentStatus = 'PENDING_CAJA_PAYMENT'
                    WHERE tenantId = 'tenant_internal_hq'
                      AND EXISTS (
                        SELECT 1 FROM finished_draw_records fdr
                        WHERE fdr.drawId = daily_draw_registry.drawId
                          AND fdr.shiftDayKey = daily_draw_registry.drawDateKey
                          AND fdr.tenantId = 'tenant_internal_hq'
                          AND fdr.totalSold > 0
                      )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_30_31 = object : Migration(30, 31) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "number_rules", "restrictionSource", "TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "UPDATE number_rules SET restrictionSource = 'OWNER' WHERE isRestricted = 1 AND restrictionSource = ''"
                )
            }
        }

        val MIGRATION_31_32 = object : Migration(31, 32) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "users", "whatsappContact", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_32_33 = object : Migration(32, 33) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "users", "fixedSalaryPeriod", "TEXT NOT NULL DEFAULT 'STANDARD'")
                addColumnIfMissing(db, "users", "biweeklyFixedSalary", "REAL NOT NULL DEFAULT 0.0")
            }
        }

        val MIGRATION_33_34 = object : Migration(33, 34) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "booths", "qrPrintEnabled", "INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_34_35 = object : Migration(34, 35) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "booths", "raffleNamePrintEnabled", "INTEGER NOT NULL DEFAULT 1")
            }
        }

        val MIGRATION_35_36 = object : Migration(35, 36) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "collection_invoices", "sellerOwnSales", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "rotatorSalesAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "rotatorPrizesPaidAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "rotatorMovementDeductionAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "rotatorMovementDetail", "TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `rotator_cash_collections` (
                        `id` TEXT NOT NULL,
                        `collectionFolio` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `isExternalRental` INTEGER NOT NULL,
                        `storagePartition` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `rotatorId` TEXT NOT NULL,
                        `rotatorName` TEXT NOT NULL,
                        `rotatorUsername` TEXT NOT NULL,
                        `boothIdsCsv` TEXT NOT NULL,
                        `boothNamesSummary` TEXT NOT NULL,
                        `includedDrawsCount` INTEGER NOT NULL,
                        `includedDrawKeysCsv` TEXT NOT NULL,
                        `includedDrawDetailsCsv` TEXT NOT NULL,
                        `collectedSaleFoliosCsv` TEXT NOT NULL,
                        `collectedPaidPrizeFoliosCsv` TEXT NOT NULL,
                        `paidPrizeDetailsCsv` TEXT NOT NULL,
                        `totalSoldTicketsCount` INTEGER NOT NULL,
                        `paidWinningTicketsCount` INTEGER NOT NULL,
                        `voidedTicketsCount` INTEGER NOT NULL,
                        `voidedTicketsAmount` REAL NOT NULL,
                        `totalSales` REAL NOT NULL,
                        `totalPrizesPaid` REAL NOT NULL,
                        `netCollectedAmount` REAL NOT NULL,
                        `adminCashInflowAmount` REAL NOT NULL,
                        `adminCashOutflowAmount` REAL NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_36_37 = object : Migration(36, 37) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "collection_invoices", "sellerOwnPrizes", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "rotatorPrizesAssumedBySellerAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "rotatorPrizesAssumedDetail", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_37_38 = object : Migration(37, 38) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `deleted_collection_invoices` (
                        `id` TEXT NOT NULL,
                        `reportFolio` TEXT NOT NULL,
                        `invoiceId` TEXT NOT NULL,
                        `invoiceFolio` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `isExternalRental` INTEGER NOT NULL,
                        `storagePartition` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `sellerId` TEXT NOT NULL,
                        `sellerName` TEXT NOT NULL,
                        `sellerCompensationLabel` TEXT NOT NULL,
                        `pendingDrawsCount` INTEGER NOT NULL,
                        `includedDrawsSummary` TEXT NOT NULL,
                        `includedDrawDetailsCsv` TEXT NOT NULL,
                        `totalSales` REAL NOT NULL,
                        `totalPrizes` REAL NOT NULL,
                        `sellerCommissionAmount` REAL NOT NULL,
                        `adminDiscountAmount` REAL NOT NULL,
                        `adminDiscountDetail` TEXT NOT NULL,
                        `reclaimedPendingPrizesAmount` REAL NOT NULL,
                        `reclaimedPendingPrizesCount` INTEGER NOT NULL,
                        `reclaimedPendingPrizeFoliosCsv` TEXT NOT NULL,
                        `adminNegativeCoverAmount` REAL NOT NULL,
                        `finalPayableAmount` REAL NOT NULL,
                        `revertedDiscountsCount` INTEGER NOT NULL,
                        `revertedDiscountsTotal` REAL NOT NULL,
                        `revertedReclaimedPrizesCount` INTEGER NOT NULL,
                        `revertedReclaimedPrizesTotal` REAL NOT NULL,
                        `restoredDrawsCount` INTEGER NOT NULL,
                        `deletedByUserId` TEXT NOT NULL,
                        `deletedByName` TEXT NOT NULL,
                        `deletedByRole` TEXT NOT NULL,
                        `deletionReason` TEXT NOT NULL,
                        `invoiceCreatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_38_39 = object : Migration(38, 39) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "rotator_cash_collections", "collectionStatus", "TEXT NOT NULL DEFAULT 'PAID'")
                addColumnIfMissing(db, "rotator_cash_collections", "rotatorPaidAt", "INTEGER")
                addColumnIfMissing(db, "rotator_cash_collections", "rotatorPaidByUserId", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "rotator_cash_collections", "rotatorPaidByName", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "rotator_cash_collections", "adminConfirmedAt", "INTEGER")
                addColumnIfMissing(db, "rotator_cash_collections", "adminConfirmedByUserId", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "rotator_cash_collections", "adminConfirmedByName", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_39_40 = object : Migration(39, 40) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "rotator_cash_collections", "rotatorCompensationType", "TEXT NOT NULL DEFAULT 'FIXED'")
                addColumnIfMissing(db, "rotator_cash_collections", "commissionPct", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "rotator_cash_collections", "commissionDeductionAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "rotator_cash_collections", "baseNetBeforeRotatorDiscounts", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "rotator_cash_collections", "rotatorExpenseDiscountsCsv", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "rotator_cash_collections", "rotatorExpenseDiscountTotal", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "rotator_cash_collections", "rotatorModifiedDeliveryAmount", "REAL")
                addColumnIfMissing(db, "rotator_cash_collections", "rotatorDeliveryModificationNote", "TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `deleted_rotator_cash_collections` (
                        `id` TEXT NOT NULL,
                        `auditFolio` TEXT NOT NULL,
                        `originalCollectionId` TEXT NOT NULL,
                        `originalCollectionFolio` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `isExternalRental` INTEGER NOT NULL,
                        `storagePartition` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `rotatorId` TEXT NOT NULL,
                        `rotatorName` TEXT NOT NULL,
                        `rotatorUsername` TEXT NOT NULL,
                        `boothNamesSummary` TEXT NOT NULL,
                        `includedDrawsCount` INTEGER NOT NULL,
                        `includedDrawDetailsCsv` TEXT NOT NULL,
                        `totalSales` REAL NOT NULL,
                        `totalPrizesPaid` REAL NOT NULL,
                        `commissionPct` REAL NOT NULL,
                        `commissionDeductionAmount` REAL NOT NULL,
                        `rotatorExpenseDiscountTotal` REAL NOT NULL,
                        `rotatorExpenseDiscountsCsv` TEXT NOT NULL,
                        `netCollectedAmount` REAL NOT NULL,
                        `previousStatus` TEXT NOT NULL,
                        `deletedByUserId` TEXT NOT NULL,
                        `deletedByName` TEXT NOT NULL,
                        `deletedByRole` TEXT NOT NULL,
                        `deletionReason` TEXT NOT NULL,
                        `originalCreatedAt` INTEGER NOT NULL,
                        `deletedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_40_41 = object : Migration(40, 41) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `reclaimed_prize_return_invoices` (
                        `id` TEXT NOT NULL,
                        `returnInvoiceFolio` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `isExternalRental` INTEGER NOT NULL,
                        `storagePartition` TEXT NOT NULL,
                        `reclaimedPrizeId` TEXT NOT NULL,
                        `sourceCollectionInvoiceId` TEXT NOT NULL,
                        `sourceCollectionInvoiceFolio` TEXT NOT NULL,
                        `ticketFolioUuid` TEXT NOT NULL,
                        `shortFolio` TEXT NOT NULL,
                        `winningNumber` TEXT NOT NULL,
                        `drawId` TEXT NOT NULL,
                        `drawName` TEXT NOT NULL,
                        `drawDateKey` TEXT NOT NULL,
                        `drawDateDisplay` TEXT NOT NULL,
                        `boothId` TEXT NOT NULL,
                        `boothCode` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `sellerId` TEXT NOT NULL,
                        `sellerName` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `prizeAmount` REAL NOT NULL,
                        `previousCustodyStatus` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `reasonNote` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `sellerConfirmedAt` INTEGER,
                        `sellerConfirmedByUserId` TEXT NOT NULL,
                        `sellerConfirmedByName` TEXT NOT NULL,
                        `sellerConfirmationNote` TEXT NOT NULL,
                        `adminConfirmationAcknowledged` INTEGER NOT NULL,
                        `cancelledAt` INTEGER,
                        `cancelledByUserId` TEXT NOT NULL,
                        `cancelledByName` TEXT NOT NULL,
                        `cancellationReason` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_41_42 = object : Migration(41, 42) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `admin_booth_messages` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `targetAllBooths` INTEGER NOT NULL,
                        `targetBoothIdsCsv` TEXT NOT NULL,
                        `targetBoothNamesSummary` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `isPriority` INTEGER NOT NULL,
                        `acknowledgedByUserIdsCsv` TEXT NOT NULL,
                        `acknowledgedDetailsCsv` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_42_43 = object : Migration(42, 43) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE users ADD COLUMN startDateMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE users SET startDateMillis = createdAt WHERE startDateMillis = 0")
                db.execSQL("ALTER TABLE users ADD COLUMN isLiquidated INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE users ADD COLUMN liquidatedAt INTEGER")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_holidays` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `year` INTEGER NOT NULL,
                        `dateKey` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `payMultiplier` REAL NOT NULL,
                        `appliesToFixedSalary` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdByUserId` TEXT NOT NULL,
                        `createdByName` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_benefit_overrides` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `year` INTEGER NOT NULL,
                        `aguinaldoOverrideAmount` REAL,
                        `vacacionesOverrideAmount` REAL,
                        `vacacionesDaysTaken` REAL NOT NULL,
                        `notes` TEXT NOT NULL,
                        `updatedByUserId` TEXT NOT NULL,
                        `updatedByName` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_contract_liquidations` (
                        `id` TEXT NOT NULL,
                        `folioNumber` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `userFullName` TEXT NOT NULL,
                        `userIdNumber` TEXT NOT NULL,
                        `userWhatsapp` TEXT NOT NULL,
                        `userRole` TEXT NOT NULL,
                        `compensationType` TEXT NOT NULL,
                        `boothName` TEXT NOT NULL,
                        `hireDateMillis` INTEGER NOT NULL,
                        `terminationDateMillis` INTEGER NOT NULL,
                        `seniorityDays` INTEGER NOT NULL,
                        `motive` TEXT NOT NULL,
                        `pendingSalaryAmount` REAL NOT NULL,
                        `holidayPayAmount` REAL NOT NULL,
                        `aguinaldoAmount` REAL NOT NULL,
                        `vacacionesAmount` REAL NOT NULL,
                        `indemnizacionAmount` REAL NOT NULL,
                        `loanDeductionAmount` REAL NOT NULL,
                        `otherDeductionsAmount` REAL NOT NULL,
                        `grossLiquidationTotal` REAL NOT NULL,
                        `netLiquidationTotal` REAL NOT NULL,
                        `notes` TEXT NOT NULL,
                        `processedByUserId` TEXT NOT NULL,
                        `processedByName` TEXT NOT NULL,
                        `processedByRole` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_user_change_history` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `targetUserId` TEXT NOT NULL,
                        `targetUsername` TEXT NOT NULL,
                        `targetFullName` TEXT NOT NULL,
                        `targetRole` TEXT NOT NULL,
                        `changeType` TEXT NOT NULL,
                        `changesSummary` TEXT NOT NULL,
                        `actorUserId` TEXT NOT NULL,
                        `actorName` TEXT NOT NULL,
                        `actorRole` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_payroll_runs` (
                        `id` TEXT NOT NULL,
                        `folioNumber` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `periodLabel` TEXT NOT NULL,
                        `startDateKey` TEXT NOT NULL,
                        `endDateKey` TEXT NOT NULL,
                        `employeeCount` INTEGER NOT NULL,
                        `totalGrossEarned` REAL NOT NULL,
                        `totalDeductions` REAL NOT NULL,
                        `totalNetPayable` REAL NOT NULL,
                        `totalAguinaldoReserve` REAL NOT NULL,
                        `totalVacacionesReserve` REAL NOT NULL,
                        `totalIndemnizacionReserve` REAL NOT NULL,
                        `totalLiquidationCajaReserve` REAL NOT NULL,
                        `breakdownSummary` TEXT NOT NULL,
                        `createdByUserId` TEXT NOT NULL,
                        `createdByName` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_43_44 = object : Migration(43, 44) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "hr_payroll_runs", "category", "TEXT NOT NULL DEFAULT 'OPERATIONAL'")
                addColumnIfMissing(db, "hr_payroll_runs", "totalCajaDeducted", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "hr_payroll_runs", "linkedCashierExpenseId", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "hr_payroll_runs", "notes", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "hr_payroll_runs", "updatedByUserId", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "hr_payroll_runs", "updatedByName", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "hr_payroll_runs", "updatedAt", "INTEGER")
                db.execSQL(
                    "UPDATE hr_payroll_runs SET totalCajaDeducted = totalNetPayable + totalLiquidationCajaReserve WHERE totalCajaDeducted = 0.0"
                )
            }
        }

        val MIGRATION_44_45 = object : Migration(44, 45) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_benefit_settlements` (
                        `id` TEXT NOT NULL,
                        `folioNumber` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `userFullName` TEXT NOT NULL,
                        `userRole` TEXT NOT NULL,
                        `benefitType` TEXT NOT NULL,
                        `periodStartDateKey` TEXT NOT NULL,
                        `periodEndDateKey` TEXT NOT NULL,
                        `periodStartMillis` INTEGER NOT NULL,
                        `periodEndMillis` INTEGER NOT NULL,
                        `daysSettled` INTEGER NOT NULL,
                        `averageMonthlyPay` REAL NOT NULL,
                        `averageDailyPay` REAL NOT NULL,
                        `aguinaldoAmount` REAL NOT NULL,
                        `vacacionesAmount` REAL NOT NULL,
                        `totalAmount` REAL NOT NULL,
                        `notes` TEXT NOT NULL,
                        `linkedCashierExpenseId` TEXT NOT NULL,
                        `processedByUserId` TEXT NOT NULL,
                        `processedByName` TEXT NOT NULL,
                        `processedByRole` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_45_46 = object : Migration(45, 46) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_staff_absences` (
                        `id` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `username` TEXT NOT NULL,
                        `userFullName` TEXT NOT NULL,
                        `userRole` TEXT NOT NULL,
                        `absenceDateKey` TEXT NOT NULL,
                        `absenceDateMillis` INTEGER NOT NULL,
                        `dailySalaryDeduction` REAL NOT NULL,
                        `reason` TEXT NOT NULL,
                        `recordedByUserId` TEXT NOT NULL,
                        `recordedByName` TEXT NOT NULL,
                        `recordedByRole` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_46_47 = object : Migration(46, 47) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE internal_loans ADD COLUMN folioNumber TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE internal_loans ADD COLUMN paymentFrequency TEXT NOT NULL DEFAULT 'BIWEEKLY'")
                db.execSQL("ALTER TABLE internal_loans ADD COLUMN repaymentMode TEXT NOT NULL DEFAULT 'AMORTIZED'")
                db.execSQL("ALTER TABLE internal_loans ADD COLUMN durationPeriods INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE internal_loans ADD COLUMN totalCapitalPaid REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE internal_loans ADD COLUMN totalInterestPaid REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE internal_loans ADD COLUMN lastPaymentAt INTEGER")
                db.execSQL("ALTER TABLE internal_loans ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `hr_loan_fund_movements` (
                        `id` TEXT NOT NULL,
                        `folioNumber` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `loanId` TEXT NOT NULL,
                        `loanFolio` TEXT NOT NULL,
                        `userId` TEXT NOT NULL,
                        `userFullName` TEXT NOT NULL,
                        `userRole` TEXT NOT NULL,
                        `movementType` TEXT NOT NULL,
                        `isInflow` INTEGER NOT NULL,
                        `amount` REAL NOT NULL,
                        `capitalPortion` REAL NOT NULL,
                        `interestPortion` REAL NOT NULL,
                        `balanceAfter` REAL NOT NULL,
                        `periodLabel` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `actorUserId` TEXT NOT NULL,
                        `actorName` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_47_48 = object : Migration(47, 48) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_number_rules_tenant_draw` ON `number_rules` (`tenantId`, `drawId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_ticket_sales_tenant_draw_created` ON `ticket_sales` (`tenantId`, `drawId`, `createdAt`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_ticket_sales_folio` ON `ticket_sales` (`ticketFolioUuid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_ticket_sales_qr` ON `ticket_sales` (`qrCodeHash`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_ticket_sales_booth_shift` ON `ticket_sales` (`boothId`, `shiftState`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `idx_ticket_sales_seller_created` ON `ticket_sales` (`sellerId`, `createdAt`)")
            }
        }

        val MIGRATION_48_49 = object : Migration(48, 49) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `caja_loan_fund_requests` (
                        `id` TEXT NOT NULL,
                        `folioNumber` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `requestedByUserId` TEXT NOT NULL,
                        `requestedByName` TEXT NOT NULL,
                        `requestedByRole` TEXT NOT NULL,
                        `targetEmployeeId` TEXT NOT NULL,
                        `targetEmployeeName` TEXT NOT NULL,
                        `targetEmployeeRole` TEXT NOT NULL,
                        `requestedAmount` REAL NOT NULL,
                        `loanFundBalanceAtRequest` REAL NOT NULL,
                        `shortfallAmount` REAL NOT NULL,
                        `reason` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `resolvedByUserId` TEXT NOT NULL,
                        `resolvedByName` TEXT NOT NULL,
                        `resolutionNote` TEXT NOT NULL,
                        `linkedDebitFolio` TEXT NOT NULL,
                        `resolvedAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_49_50 = object : Migration(49, 50) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `admin_payroll_verifications` (
                        `id` TEXT NOT NULL,
                        `folioNumber` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `administratorId` TEXT NOT NULL,
                        `administratorName` TEXT NOT NULL,
                        `employeeId` TEXT NOT NULL,
                        `employeeName` TEXT NOT NULL,
                        `employeeUsername` TEXT NOT NULL,
                        `employeeRole` TEXT NOT NULL,
                        `boothLabel` TEXT NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `periodStartDateKey` TEXT NOT NULL,
                        `periodEndDateKey` TEXT NOT NULL,
                        `periodLabel` TEXT NOT NULL,
                        `workedDrawsCount` INTEGER NOT NULL,
                        `nonWorkedDrawsCount` INTEGER NOT NULL,
                        `grossSalary` REAL NOT NULL,
                        `holidayBonus` REAL NOT NULL,
                        `nonWorkedDeductions` REAL NOT NULL,
                        `loanDeduction` REAL NOT NULL,
                        `netPayAmount` REAL NOT NULL,
                        `detailBreakdown` TEXT NOT NULL,
                        `adminMessageNote` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `sellerConfirmedAt` INTEGER NOT NULL,
                        `sellerConfirmationNote` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_50_51 = object : Migration(50, 51) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "collection_invoices", "loanInstallmentDeductionAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "loanInstallmentDeductionDetail", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_51_52 = object : Migration(51, 52) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `caja_admin_invoices` (
                        `id` TEXT NOT NULL,
                        `invoiceFolio` TEXT NOT NULL,
                        `tenantId` TEXT NOT NULL,
                        `adminId` TEXT NOT NULL,
                        `adminName` TEXT NOT NULL,
                        `adminUsername` TEXT NOT NULL,
                        `adminCompensationType` TEXT NOT NULL,
                        `adminCommissionPct` REAL NOT NULL,
                        `adminOperationalExpensePct` REAL NOT NULL,
                        `boothsCount` INTEGER NOT NULL,
                        `commissionSellersCount` INTEGER NOT NULL,
                        `fixedSellersCount` INTEGER NOT NULL,
                        `includedCollectionInvoiceIdsCsv` TEXT NOT NULL,
                        `includedCollectionInvoiceFoliosCsv` TEXT NOT NULL,
                        `includedDrawsCount` INTEGER NOT NULL,
                        `collectedSalesTotal` REAL NOT NULL,
                        `collectedPrizesTotal` REAL NOT NULL,
                        `adminSalesCommissionAmount` REAL NOT NULL,
                        `commissionSellersTotalAmount` REAL NOT NULL,
                        `operationalExpenseCommissionAmount` REAL NOT NULL,
                        `operationalExpenseDiscountsTotal` REAL NOT NULL,
                        `fixedSalarySellerDiscountsTotal` REAL NOT NULL,
                        `includeReclaimedPrizes` INTEGER NOT NULL,
                        `includedReclaimedPrizeIdsCsv` TEXT NOT NULL,
                        `includedReclaimedPrizesCount` INTEGER NOT NULL,
                        `reclaimedPrizesAvailableAmount` REAL NOT NULL,
                        `reclaimedPrizesIncludedAmount` REAL NOT NULL,
                        `includeAdminLoanDeduction` INTEGER NOT NULL,
                        `includedAdminLoanId` TEXT NOT NULL,
                        `includedAdminLoanFolio` TEXT NOT NULL,
                        `includedAdminLoanInstallmentNumber` INTEGER NOT NULL,
                        `adminLoanDueAmount` REAL NOT NULL,
                        `adminLoanDeductedAmount` REAL NOT NULL,
                        `adminLoanDeductionDetail` TEXT NOT NULL,
                        `uncollectedFinishedDrawsBalance` REAL NOT NULL,
                        `activeDrawsSalesTotal` REAL NOT NULL,
                        `baseNetRequiredByCaja` REAL NOT NULL,
                        `cajaAdjustmentAmount` REAL NOT NULL,
                        `finalTotalRequiredByCaja` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdByUserId` TEXT NOT NULL,
                        `createdByName` TEXT NOT NULL,
                        `createdByRole` TEXT NOT NULL,
                        `cajaNotes` TEXT NOT NULL,
                        `sentToAdminAt` INTEGER,
                        `sentToAdminByName` TEXT NOT NULL,
                        `adminValidatedAt` INTEGER,
                        `adminValidatedByUserId` TEXT NOT NULL,
                        `adminValidatedByName` TEXT NOT NULL,
                        `adminValidationNote` TEXT NOT NULL,
                        `cajaConfirmedAt` INTEGER,
                        `cajaConfirmedByUserId` TEXT NOT NULL,
                        `cajaConfirmedByName` TEXT NOT NULL,
                        `cajaConfirmationNote` TEXT NOT NULL,
                        `linkedHandoverId` TEXT NOT NULL,
                        `digitalSignatureHash` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_52_53 = object : Migration(52, 53) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `caja_initial_funding_invoices` (
                        `id` TEXT NOT NULL,
                        `invoiceFolio` TEXT NOT NULL,
                        `receiptFolio` TEXT NOT NULL DEFAULT '',
                        `tenantId` TEXT NOT NULL,
                        `fundingDateKey` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `concept` TEXT NOT NULL DEFAULT 'Fondeo de Caja Inicial',
                        `deliveryMethod` TEXT NOT NULL DEFAULT 'Efectivo (C$)',
                        `managerUserId` TEXT NOT NULL,
                        `managerName` TEXT NOT NULL,
                        `managerRole` TEXT NOT NULL DEFAULT 'MANAGEMENT',
                        `createdByUserId` TEXT NOT NULL,
                        `createdByName` TEXT NOT NULL,
                        `createdByRole` TEXT NOT NULL,
                        `issuerNotes` TEXT NOT NULL DEFAULT '',
                        `status` TEXT NOT NULL DEFAULT 'PENDING_VALIDATION',
                        `validatedAt` INTEGER,
                        `validatedByUserId` TEXT NOT NULL DEFAULT '',
                        `validatedByName` TEXT NOT NULL DEFAULT '',
                        `validatedByRole` TEXT NOT NULL DEFAULT '',
                        `validationNote` TEXT NOT NULL DEFAULT '',
                        `previousCajaBalance` REAL NOT NULL DEFAULT 0.0,
                        `newCajaBalance` REAL NOT NULL DEFAULT 0.0,
                        `cancelledAt` INTEGER,
                        `cancelledByName` TEXT NOT NULL DEFAULT '',
                        `cancellationReason` TEXT NOT NULL DEFAULT '',
                        `digitalSignatureHash` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_53_54 = object : Migration(53, 54) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE booths ADD COLUMN monthlyRentAmount REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE booths ADD COLUMN monthlyElectricityAmount REAL NOT NULL DEFAULT 0.0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "prueba2_secure_ledger.db"
                )
                    .addMigrations(
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17,
                        MIGRATION_17_18,
                        MIGRATION_18_19,
                        MIGRATION_19_20,
                        MIGRATION_20_21,
                        MIGRATION_21_22,
                        MIGRATION_22_23,
                        MIGRATION_23_24,
                        MIGRATION_24_25,
                        MIGRATION_25_26,
                        MIGRATION_26_27,
                        MIGRATION_27_28,
                        MIGRATION_28_29,
                        MIGRATION_29_30,
                        MIGRATION_30_31,
                        MIGRATION_31_32,
                        MIGRATION_32_33,
                        MIGRATION_33_34,
                        MIGRATION_34_35,
                        MIGRATION_35_36,
                        MIGRATION_36_37,
                        MIGRATION_37_38,
                        MIGRATION_38_39,
                        MIGRATION_39_40,
                        MIGRATION_40_41,
                        MIGRATION_41_42,
                        MIGRATION_42_43,
                        MIGRATION_43_44,
                        MIGRATION_44_45,
                        MIGRATION_45_46,
                        MIGRATION_46_47,
                        MIGRATION_47_48,
                        MIGRATION_48_49,
                        MIGRATION_49_50,
                        MIGRATION_50_51,
                        MIGRATION_51_52,
                        MIGRATION_52_53,
                        MIGRATION_53_54
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
