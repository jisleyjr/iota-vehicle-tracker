package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.csv.PaymentEntryDraft
import com.example.data.csv.PaymentImportInsert
import com.example.data.csv.PaymentScheduleDraft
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

    @Query("SELECT * FROM recurring_payments")
    suspend fun allSchedules(): List<RecurringPayment>

    @Query("SELECT transferId FROM payments")
    suspend fun paymentTransferIds(): List<String>

    @Query("SELECT * FROM payments WHERE recurringId IS NOT NULL AND originalDueDate IS NOT NULL")
    suspend fun generatedPayments(): List<Payment>

    /**
     * Inserts accepted schedules, then payments that link to them, in one transaction.
     * Rows whose transfer id was saved by a concurrent import are skipped. A payment that still
     * points at an unknown schedule aborts the whole import.
     */
    @androidx.room.Transaction
    suspend fun importNewPayments(
        vehicleId: Int,
        schedules: List<PaymentScheduleDraft>,
        payments: List<PaymentEntryDraft>
    ): PaymentImportInsert {
        val scheduleIds = allSchedules().associate { it.transferId to it.id }.toMutableMap()
        val knownPayments = paymentTransferIds().toMutableSet()
        val occurrences = generatedPayments().mapNotNull { payment ->
            val recurringId = payment.recurringId ?: return@mapNotNull null
            val due = payment.originalDueDate ?: return@mapNotNull null
            recurringId to due
        }.toMutableSet()
        var scheduleCount = 0
        var paymentCount = 0
        for (draft in schedules) {
            if (draft.transferId in scheduleIds) continue
            val id = insertSchedule(
                RecurringPayment(
                    vehicleId = vehicleId,
                    type = draft.type,
                    amount = draft.amount,
                    frequency = draft.frequency,
                    dayOfMonth = draft.dayOfMonth,
                    startDate = draft.startDateMillis,
                    nextDueDate = draft.nextDueDateMillis,
                    active = draft.active,
                    note = draft.note,
                    transferId = draft.transferId
                )
            ).toInt()
            scheduleIds[draft.transferId] = id
            scheduleCount++
        }
        for (draft in payments) {
            if (!knownPayments.add(draft.transferId)) continue
            val recurringId = draft.scheduleTransferId?.let { transferId ->
                scheduleIds[transferId] ?: error("Unknown schedule transfer id $transferId")
            }
            if (recurringId != null && draft.originalDueDateMillis != null) {
                if (!occurrences.add(recurringId to draft.originalDueDateMillis)) continue
            }
            insertPayment(
                Payment(
                    vehicleId = vehicleId,
                    type = draft.type,
                    amount = draft.amount,
                    date = draft.dateMillis,
                    note = draft.note,
                    recurringId = recurringId,
                    originalDueDate = draft.originalDueDateMillis,
                    transferId = draft.transferId
                )
            )
            paymentCount++
        }
        return PaymentImportInsert(payments = paymentCount, schedules = scheduleCount)
    }
}
