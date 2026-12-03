package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        CategoryRuleEntity::class
    ],
    version = 3,
    exportSchema = true
)
@TypeConverters(RoomConverters::class)
abstract class MasroofiDatabase : RoomDatabase() {

    abstract fun dao(): MasroofiDao

    companion object {
        @Volatile
        private var INSTANCE: MasroofiDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN isRefundOffset INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE transactions ADD COLUMN walletId TEXT NOT NULL DEFAULT 'CASH'"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_transactions_walletId ON transactions(walletId)"
                )
            }
        }

        fun getInstance(context: Context): MasroofiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): MasroofiDatabase {
            return Room.databaseBuilder(
                context,
                MasroofiDatabase::class.java,
                "masroofi_finance.db"
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
        }
    }
}
