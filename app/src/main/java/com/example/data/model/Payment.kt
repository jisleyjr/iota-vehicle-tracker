package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

enum class PaymentType {
    PURCHASE,
    DOWN_PAYMENT,
    PAYMENT,
    INSURANCE,
    OTHER
}

fun newTransferId(): String = UUID.randomUUID().toString()

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = Vehicle::class,
            parentColumns = ["id"],
            childColumns = ["vehicleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["vehicleId"]),
        Index(value = ["recurringId"]),
        Index(value = ["transferId"], unique = true),
        Index(value = ["recurringId", "originalDueDate"], unique = true)
    ]
)
data class Payment(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val vehicleId: Int,
    val type: PaymentType,
    val amount: Double,
    val date: Long,
    val note: String? = null,
    val recurringId: Int? = null,
    val originalDueDate: Long? = null,
    val transferId: String = newTransferId()
)
