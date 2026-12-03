package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class DebtKind(val arabicLabel: String) {
    LENT("سلّفت (ليا)"),
    REPAID_TO_ME("رجّعلي"),
    BORROWED("استلفت (عليا)"),
    I_REPAID("سدّدت")
}

@Entity(
    tableName = "people",
    indices = [
        Index(value = ["name"])
    ]
)
data class PersonEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String = "",
    val notes: String = "",
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "debt_entries",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["personId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["personId"]),
        Index(value = ["entryDate"]),
        Index(value = ["walletId"])
    ]
)
data class DebtEntryEntity(
    @PrimaryKey val id: String,
    val personId: String,
    val kind: DebtKind,
    val amountMinorUnits: Long,
    val currencyCode: String = "EGP",
    val entryDate: Long,
    val walletId: String = DefaultWallets.CASH,
    val note: String = "",
    val affectsBalance: Boolean = true,
    val dueDate: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
