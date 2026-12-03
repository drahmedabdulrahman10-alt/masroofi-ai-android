package com.example

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.platform.app.InstrumentationRegistry
import com.example.data.local.MasroofiDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MasroofiMigrationTest {

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MasroofiDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory()
    )

    @Test
    fun migrate3To4_preservesTransactionsAndCreatesUsableDebtTables() {
        val dbName = "migration_test_3_4.db"

        helper.createDatabase(dbName, 3).use { dbV3 ->
            dbV3.execSQL(
                """
                INSERT INTO categories (id, name, type, iconName, colorHex, isArchived, isDefault, createdAt)
                VALUES ('cat_food_drink', 'أكل وشرب', 'EXPENSE', 'restaurant', 15357964, 0, 1, 1700000000000)
                """.trimIndent()
            )
            dbV3.execSQL(
                """
                INSERT INTO transactions (
                    id, description, amountMinorUnits, currencyCode, type, categoryId,
                    transactionDate, createdAt, updatedAt, notes, source, batchOperationId,
                    isRefundOffset, walletId
                ) VALUES (
                    'tx_v3_1', 'غداء فول وطعمية', 4500, 'EGP', 'EXPENSE', 'cat_food_drink',
                    1730500000000, 1730500000100, 1730500000100, 'ملاحظة', 'MANUAL', NULL,
                    0, 'INSTAPAY'
                )
                """.trimIndent()
            )
        }

        helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            MasroofiDatabase.MIGRATION_3_4
        ).use { dbV4 ->
            dbV4.execSQL("PRAGMA foreign_keys = ON")

            dbV4.query(
                "SELECT id, description, amountMinorUnits, walletId FROM transactions WHERE id = 'tx_v3_1'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("tx_v3_1", cursor.getString(0))
                assertEquals("غداء فول وطعمية", cursor.getString(1))
                assertEquals(4500L, cursor.getLong(2))
                assertEquals("INSTAPAY", cursor.getString(3))
            }

            dbV4.query("SELECT COUNT(*) FROM people").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            dbV4.query("SELECT COUNT(*) FROM debt_entries").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }

            // Verify new tables are usable and FK cascade works on migrated DB
            dbV4.execSQL(
                """
                INSERT INTO people (id, name, phone, notes, isArchived, createdAt, updatedAt)
                VALUES ('p_1', 'أحمد حسن', '01000000000', '', 0, 1730600000000, 1730600000000)
                """.trimIndent()
            )
            dbV4.execSQL(
                """
                INSERT INTO debt_entries (
                    id, personId, kind, amountMinorUnits, currencyCode, entryDate,
                    walletId, note, affectsBalance, dueDate, createdAt, updatedAt
                ) VALUES (
                    'de_1', 'p_1', 'LENT', 25000, 'EGP', 1730600000000,
                    'CASH', 'سلفة سريعة', 1, 1731200000000, 1730600000000, 1730600000000
                )
                """.trimIndent()
            )

            dbV4.query("SELECT kind, amountMinorUnits, dueDate FROM debt_entries WHERE id = 'de_1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("LENT", cursor.getString(0))
                assertEquals(25000L, cursor.getLong(1))
                assertEquals(1731200000000L, cursor.getLong(2))
            }

            dbV4.execSQL("DELETE FROM people WHERE id = 'p_1'")
            dbV4.query("SELECT COUNT(*) FROM debt_entries WHERE personId = 'p_1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun migrate2To4_runsFullChainAndValidatesSchema() {
        val dbName = "migration_test_2_4.db"

        helper.createDatabase(dbName, 2).use { dbV2 ->
            dbV2.execSQL(
                """
                INSERT INTO transactions (
                    id, description, amountMinorUnits, currencyCode, type, categoryId,
                    transactionDate, createdAt, updatedAt, notes, source, batchOperationId,
                    isRefundOffset
                ) VALUES (
                    'tx_v2_1', 'مرتب قديم', 500000, 'EGP', 'INCOME', NULL,
                    1725000000000, 1725000000000, 1725000000000, '', 'MANUAL', NULL,
                    0
                )
                """.trimIndent()
            )
        }

        helper.runMigrationsAndValidate(
            dbName,
            4,
            true,
            MasroofiDatabase.MIGRATION_2_3,
            MasroofiDatabase.MIGRATION_3_4
        ).use { dbV4 ->
            dbV4.query(
                "SELECT id, amountMinorUnits, walletId FROM transactions WHERE id = 'tx_v2_1'"
            ).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("tx_v2_1", cursor.getString(0))
                assertEquals(500000L, cursor.getLong(1))
                assertEquals("CASH", cursor.getString(2))
            }

            dbV4.query("SELECT COUNT(*) FROM people").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            dbV4.query("SELECT COUNT(*) FROM debt_entries").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
    }
}
