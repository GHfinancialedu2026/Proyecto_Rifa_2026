package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface ExternalCollectionDao {
    @Query("SELECT * FROM collection_invoices ORDER BY createdAt DESC")
    fun observeAllExternalCollectionInvoices(): Flow<List<CollectionInvoiceEntity>>

    @Query("SELECT * FROM collection_invoices WHERE id = :id LIMIT 1")
    suspend fun getExternalCollectionInvoiceById(id: String): CollectionInvoiceEntity?

    @Query("SELECT * FROM collection_invoices WHERE tenantId = :tenantId ORDER BY createdAt DESC")
    suspend fun getExternalCollectionInvoicesByTenant(tenantId: String): List<CollectionInvoiceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExternalCollectionInvoice(invoice: CollectionInvoiceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExternalCollectionInvoices(invoices: List<CollectionInvoiceEntity>)

    @Query("DELETE FROM collection_invoices WHERE id = :id")
    suspend fun deleteExternalCollectionInvoiceById(id: String)

    @Query("SELECT * FROM reclaimed_pending_prizes ORDER BY createdAt DESC")
    fun observeAllExternalReclaimedPendingPrizes(): Flow<List<ReclaimedPendingPrizeEntity>>

    @Query("SELECT * FROM reclaimed_pending_prizes WHERE id = :id LIMIT 1")
    suspend fun getExternalReclaimedPendingPrizeById(id: String): ReclaimedPendingPrizeEntity?

    @Query("SELECT * FROM reclaimed_pending_prizes WHERE sourceInvoiceId = :invoiceId ORDER BY createdAt DESC")
    suspend fun getExternalReclaimedPendingPrizesByInvoice(invoiceId: String): List<ReclaimedPendingPrizeEntity>

    @Query("SELECT * FROM reclaimed_pending_prizes WHERE ticketFolioUuid = :folioUuid ORDER BY createdAt DESC")
    suspend fun getExternalReclaimedPendingPrizesByFolio(folioUuid: String): List<ReclaimedPendingPrizeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExternalReclaimedPendingPrize(item: ReclaimedPendingPrizeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExternalReclaimedPendingPrizes(items: List<ReclaimedPendingPrizeEntity>)

    @Query("DELETE FROM reclaimed_pending_prizes WHERE sourceInvoiceId = :invoiceId")
    suspend fun deleteExternalReclaimedPendingPrizesByInvoice(invoiceId: String)

    @Query("SELECT * FROM collection_invoice_discounts ORDER BY discountDateMillis DESC, createdAt DESC")
    fun observeAllExternalCollectionInvoiceDiscounts(): Flow<List<CollectionInvoiceDiscountEntity>>

    @Query("SELECT * FROM collection_invoice_discounts WHERE id = :id LIMIT 1")
    suspend fun getExternalCollectionInvoiceDiscountById(id: String): CollectionInvoiceDiscountEntity?

    @Query("SELECT * FROM collection_invoice_discounts WHERE invoiceId = :invoiceId ORDER BY createdAt ASC")
    suspend fun getExternalCollectionInvoiceDiscountsByInvoice(invoiceId: String): List<CollectionInvoiceDiscountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExternalCollectionInvoiceDiscount(item: CollectionInvoiceDiscountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExternalCollectionInvoiceDiscounts(items: List<CollectionInvoiceDiscountEntity>)

    @Query("DELETE FROM collection_invoice_discounts WHERE invoiceId = :invoiceId")
    suspend fun deleteExternalCollectionInvoiceDiscountsByInvoice(invoiceId: String)

    @Query("DELETE FROM collection_invoice_discounts WHERE id = :id")
    suspend fun deleteExternalCollectionInvoiceDiscountById(id: String)

    @Query("SELECT * FROM rotator_cash_collections ORDER BY createdAt DESC")
    fun observeAllExternalRotatorCashCollections(): Flow<List<RotatorCashCollectionEntity>>

    @Query("SELECT * FROM rotator_cash_collections WHERE id = :id LIMIT 1")
    suspend fun getExternalRotatorCashCollectionById(id: String): RotatorCashCollectionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExternalRotatorCashCollection(item: RotatorCashCollectionEntity)

    @Query("DELETE FROM rotator_cash_collections WHERE id = :id")
    suspend fun deleteExternalRotatorCashCollectionById(id: String)

    @Query("SELECT * FROM deleted_rotator_cash_collections ORDER BY deletedAt DESC")
    fun observeAllExternalDeletedRotatorCashCollections(): Flow<List<DeletedRotatorCashCollectionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExternalDeletedRotatorCashCollection(item: DeletedRotatorCashCollectionEntity)

    @Query("SELECT * FROM deleted_collection_invoices ORDER BY deletedAt DESC")
    fun observeAllExternalDeletedCollectionInvoices(): Flow<List<DeletedCollectionInvoiceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExternalDeletedCollectionInvoice(item: DeletedCollectionInvoiceEntity)

    @Query("SELECT * FROM reclaimed_prize_return_invoices ORDER BY createdAt DESC")
    fun observeAllExternalReclaimedPrizeReturnInvoices(): Flow<List<ReclaimedPrizeReturnInvoiceEntity>>

    @Query("SELECT * FROM reclaimed_prize_return_invoices WHERE id = :id LIMIT 1")
    suspend fun getExternalReclaimedPrizeReturnInvoiceById(id: String): ReclaimedPrizeReturnInvoiceEntity?

    @Query("SELECT * FROM reclaimed_prize_return_invoices WHERE reclaimedPrizeId = :reclaimedPrizeId ORDER BY createdAt DESC")
    suspend fun getExternalReclaimedPrizeReturnInvoicesByPrizeId(reclaimedPrizeId: String): List<ReclaimedPrizeReturnInvoiceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExternalReclaimedPrizeReturnInvoice(item: ReclaimedPrizeReturnInvoiceEntity)
}

/**
 * Physically separate SQLite Room database dedicated EXCLUSIVELY to external rental
 * Administrators and Sellers so zero external collection activity ever enters the
 * internal corporate database (`prueba2_secure_ledger.db`).
 */
@Database(
    entities = [
        CollectionInvoiceEntity::class,
        CollectionInvoiceDiscountEntity::class,
        ReclaimedPendingPrizeEntity::class,
        ReclaimedPrizeReturnInvoiceEntity::class,
        RotatorCashCollectionEntity::class,
        DeletedCollectionInvoiceEntity::class,
        DeletedRotatorCashCollectionEntity::class
    ],
    version = 13,
    exportSchema = false
)
abstract class ExternalCollectionDatabase : RoomDatabase() {
    abstract fun externalCollectionDao(): ExternalCollectionDao

    companion object {
        @Volatile
        private var INSTANCE: ExternalCollectionDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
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

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "collection_invoices", "sellerConfirmationAcknowledged", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "collection_invoices", "sellerConfirmationAcknowledged", "INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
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

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "collection_invoice_discounts", "evaluationStatus", "TEXT NOT NULL DEFAULT 'PENDING_REVIEW'")
                addColumnIfMissing(db, "collection_invoice_discounts", "evaluatedByUserId", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "collection_invoice_discounts", "evaluatedByName", "TEXT NOT NULL DEFAULT ''")
                addColumnIfMissing(db, "collection_invoice_discounts", "evaluatedAt", "INTEGER")
                addColumnIfMissing(db, "collection_invoice_discounts", "evaluationNote", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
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

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "collection_invoices", "sellerOwnPrizes", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "rotatorPrizesAssumedBySellerAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "rotatorPrizesAssumedDetail", "TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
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

        val MIGRATION_9_10 = object : Migration(9, 10) {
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

        val MIGRATION_10_11 = object : Migration(10, 11) {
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

        val MIGRATION_11_12 = object : Migration(11, 12) {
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

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                addColumnIfMissing(db, "collection_invoices", "loanInstallmentDeductionAmount", "REAL NOT NULL DEFAULT 0.0")
                addColumnIfMissing(db, "collection_invoices", "loanInstallmentDeductionDetail", "TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): ExternalCollectionDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ExternalCollectionDatabase::class.java,
                    "prueba2_external_collections.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
