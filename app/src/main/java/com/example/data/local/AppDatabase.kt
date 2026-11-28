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
        ExecutiveWinningDrawSummaryEntity::class
    ],
    version = 18,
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
                        MIGRATION_17_18
                    )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
