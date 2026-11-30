package com.example.data.model

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class RecurringPaymentType {
    PAYMENT,
    INSURANCE;

    fun toPaymentType(): PaymentType = when (this) {
        PAYMENT -> PaymentType.PAYMENT
        INSURANCE -> PaymentType.INSURANCE
    }
}

enum class RecurringFrequency {
    MONTHLY,
    EVERY_6_MONTHS,
    YEARLY;

    val monthStep: Int
        get() = when (this) {
            MONTHLY -> 1
            EVERY_6_MONTHS -> 6
            YEARLY -> 12
        }
}

@Entity(
    tableName = "recurring_payments",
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
        Index(value = ["transferId"], unique = true)
    ]
)
data class RecurringPayment(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val vehicleId: Int,
    val type: RecurringPaymentType,
    val amount: Double,
    val frequency: RecurringFrequency,
    val dayOfMonth: Int,
    val startDate: Long,
    val nextDueDate: Long,
    val active: Boolean = true,
    val note: String? = null,
    val transferId: String = newTransferId()
)
