package com.example.data.db

import androidx.room.TypeConverter
import com.example.data.model.MaintenanceType
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPaymentType

class Converters {
    @TypeConverter
    fun maintenanceTypeToString(type: MaintenanceType): String = type.name

    @TypeConverter
    fun maintenanceTypeFromString(value: String): MaintenanceType = MaintenanceType.fromStorage(value)

    @TypeConverter
    fun paymentTypeToString(type: PaymentType): String = type.name

    @TypeConverter
    fun paymentTypeFromString(value: String): PaymentType = PaymentType.valueOf(value)

    @TypeConverter
    fun recurringPaymentTypeToString(type: RecurringPaymentType): String = type.name

    @TypeConverter
    fun recurringPaymentTypeFromString(value: String): RecurringPaymentType =
        RecurringPaymentType.valueOf(value)

    @TypeConverter
    fun recurringFrequencyToString(frequency: RecurringFrequency): String = frequency.name

    @TypeConverter
    fun recurringFrequencyFromString(value: String): RecurringFrequency = RecurringFrequency.valueOf(value)
}
