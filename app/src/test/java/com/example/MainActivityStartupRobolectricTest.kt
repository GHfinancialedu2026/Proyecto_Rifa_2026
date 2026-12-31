package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.local.AppDatabase
import com.example.data.local.ExternalCollectionDatabase
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MainActivityStartupRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivityRendersInitialSetupScreenCleanly() {
        composeRule.waitUntil(timeoutMillis = 15_000L) {
            runCatching {
                composeRule.onNodeWithTag("setup_bootstrap_key_input").fetchSemanticsNode()
                true
            }.getOrDefault(false)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("setup_bootstrap_key_input").assertIsDisplayed()
        composeRule.onNodeWithTag("setup_create_owner_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun migration25To26IsIdempotentForBothLegacyAndCurrentV25Schemas() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(25) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE users (id TEXT NOT NULL PRIMARY KEY)")
                        db.execSQL("CREATE TABLE booth_paper_roll_configs (boothId TEXT NOT NULL PRIMARY KEY)")
                        db.execSQL("CREATE TABLE collection_invoices (id TEXT NOT NULL PRIMARY KEY)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.use { openHelper ->
            val db = openHelper.writableDatabase
            // Pass 1: upgrades a Turn-6 v25 schema missing the newer columns and tables
            AppDatabase.MIGRATION_25_26.migrate(db)
            // Pass 2: upgrades a Turn-7 v25 schema that already has those columns and tables
            AppDatabase.MIGRATION_25_26.migrate(db)

            assertTrue(hasColumn(db, "users", "maxRotatorsQuota"))
            assertTrue(hasColumn(db, "users", "monthlyFixedSalary"))
            assertTrue(hasColumn(db, "booth_paper_roll_configs", "unitCostPerRoll"))
            assertTrue(hasColumn(db, "booth_paper_roll_configs", "paperTypeDetail"))
            assertTrue(hasColumn(db, "collection_invoices", "sellerConfirmationAcknowledged"))
            assertTrue(hasTable(db, "admin_paper_roll_assignments"))
            assertTrue(hasTable(db, "admin_paper_roll_distributions"))
        }
    }

    @Test
    fun migration26To27CreatesAdminUtileriaExpensesTableIdempotently() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(26) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.use { openHelper ->
            val db = openHelper.writableDatabase
            AppDatabase.MIGRATION_26_27.migrate(db)
            AppDatabase.MIGRATION_26_27.migrate(db)

            assertTrue(hasTable(db, "admin_utileria_expenses"))
            assertTrue(hasColumn(db, "admin_utileria_expenses", "adminId"))
            assertTrue(hasColumn(db, "admin_utileria_expenses", "boothId"))
            assertTrue(hasColumn(db, "admin_utileria_expenses", "expenseDateKey"))
            assertTrue(hasColumn(db, "admin_utileria_expenses", "itemType"))
            assertTrue(hasColumn(db, "admin_utileria_expenses", "amount"))
            assertTrue(hasColumn(db, "admin_utileria_expenses", "description"))
        }
    }

    @Test
    fun migration27To28AddsInvoiceDiscountsTableAndColumnsIdempotently() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(27) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE collection_invoices (id TEXT NOT NULL PRIMARY KEY)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.use { openHelper ->
            val db = openHelper.writableDatabase
            AppDatabase.MIGRATION_27_28.migrate(db)
            AppDatabase.MIGRATION_27_28.migrate(db)
            AppDatabase.MIGRATION_28_29.migrate(db)
            AppDatabase.MIGRATION_28_29.migrate(db)

            assertTrue(hasColumn(db, "collection_invoices", "adminDiscountAmount"))
            assertTrue(hasColumn(db, "collection_invoices", "adminDiscountDetail"))
            assertTrue(hasTable(db, "collection_invoice_discounts"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "discountDateKey"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "discountType"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "amount"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "detail"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "boothName"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "detailedByRole"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "evaluationStatus"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "evaluatedByName"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "evaluationNote"))
        }
    }

    @Test
    fun externalMigration3To4And4To5AreIdempotent() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE collection_invoices (id TEXT NOT NULL PRIMARY KEY)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.use { openHelper ->
            val db = openHelper.writableDatabase
            ExternalCollectionDatabase.MIGRATION_3_4.migrate(db)
            ExternalCollectionDatabase.MIGRATION_3_4.migrate(db)
            ExternalCollectionDatabase.MIGRATION_4_5.migrate(db)
            ExternalCollectionDatabase.MIGRATION_4_5.migrate(db)
            ExternalCollectionDatabase.MIGRATION_5_6.migrate(db)
            ExternalCollectionDatabase.MIGRATION_5_6.migrate(db)
            assertTrue(hasColumn(db, "collection_invoices", "sellerConfirmationAcknowledged"))
            assertTrue(hasColumn(db, "collection_invoices", "adminDiscountAmount"))
            assertTrue(hasColumn(db, "collection_invoices", "adminDiscountDetail"))
            assertTrue(hasTable(db, "collection_invoice_discounts"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "evaluationStatus"))
            assertTrue(hasColumn(db, "collection_invoice_discounts", "evaluationNote"))
        }
    }

    private fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0 && cursor.getString(nameIdx).equals(column, ignoreCase = true)) {
                    return true
                }
            }
        }
        return false
    }

    private fun hasTable(db: SupportSQLiteDatabase, table: String): Boolean {
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table)).use { cursor ->
            return cursor.moveToFirst()
        }
    }
}
