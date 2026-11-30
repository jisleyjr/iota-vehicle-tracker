package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.Payment
import com.example.data.model.RecurringPayment
import kotlinx.coroutines.flow.Flow

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments WHERE vehicleId = :vehicleId ORDER BY date DESC, id DESC")
    fun observePayments(vehicleId: Int): Flow<List<Payment>>

    @Query("SELECT * FROM payments WHERE vehicleId = :vehicleId ORDER BY date DESC, id DESC")
    suspend fun getPaymentsForVehicle(vehicleId: Int): List<Payment>

    @Query("SELECT * FROM payments WHERE id = :paymentId LIMIT 1")
    suspend fun getPaymentById(paymentId: Int): Payment?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayment(payment: Payment): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGeneratedPayment(payment: Payment): Long

    @Update
    suspend fun updatePayment(payment: Payment)

    @Delete
    suspend fun deletePayment(payment: Payment)

    @Query("SELECT COALESCE(SUM(amount), 0) FROM payments WHERE vehicleId = :vehicleId")
    suspend fun sumAmounts(vehicleId: Int): Double

    @Query(
        """
        SELECT * FROM recurring_payments
        WHERE vehicleId = :vehicleId
        ORDER BY startDate DESC, id DESC
        """
    )
    fun observeSchedules(vehicleId: Int): Flow<List<RecurringPayment>>

    @Query(
        """
        SELECT * FROM recurring_payments
        WHERE vehicleId = :vehicleId
        ORDER BY startDate DESC, id DESC
        """
    )
    suspend fun getSchedulesForVehicle(vehicleId: Int): List<RecurringPayment>

    @Query("SELECT * FROM recurring_payments WHERE id = :scheduleId LIMIT 1")
    suspend fun getScheduleById(scheduleId: Int): RecurringPayment?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSchedule(schedule: RecurringPayment): Long

    @Update
    suspend fun updateSchedule(schedule: RecurringPayment)

    @Query("UPDATE recurring_payments SET active = 0 WHERE id = :scheduleId")
    suspend fun stopSchedule(scheduleId: Int)

    @Query("UPDATE recurring_payments SET active = 0 WHERE vehicleId = :vehicleId AND active = 1")
    suspend fun stopActiveSchedulesForVehicle(vehicleId: Int)

    @Query("UPDATE recurring_payments SET nextDueDate = :nextDueDate WHERE id = :scheduleId")
    suspend fun updateNextDueDate(scheduleId: Int, nextDueDate: Long)

    @Query(
        """
        SELECT * FROM recurring_payments
        WHERE active = 1 AND nextDueDate <= :inclusiveThroughMillis
        ORDER BY id ASC
        """
    )
    suspend fun findDueSchedules(inclusiveThroughMillis: Long): List<RecurringPayment>
}
