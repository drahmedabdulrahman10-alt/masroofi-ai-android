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
        CategoryRuleEntity::class,
        PersonEntity::class,
        DebtEntryEntity::class
    ],
    version = 4,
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

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `people` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `phone` TEXT NOT NULL, `notes` TEXT NOT NULL, `isArchived` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_people_name` ON `people` (`name`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `debt_entries` (`id` TEXT NOT NULL, `personId` TEXT NOT NULL, `kind` TEXT NOT NULL, `amountMinorUnits` INTEGER NOT NULL, `currencyCode` TEXT NOT NULL, `entryDate` INTEGER NOT NULL, `walletId` TEXT NOT NULL, `note` TEXT NOT NULL, `affectsBalance` INTEGER NOT NULL, `dueDate` INTEGER, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`personId`) REFERENCES `people`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_debt_entries_personId` ON `debt_entries` (`personId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_debt_entries_entryDate` ON `debt_entries` (`entryDate`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_debt_entries_walletId` ON `debt_entries` (`walletId`)"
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
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .build()
        }
    }
}
