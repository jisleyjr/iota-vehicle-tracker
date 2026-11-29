package com.example.data.payments

import androidx.room.withTransaction
import com.example.data.db.AppDatabase
import com.example.data.model.Payment
import java.util.TimeZone

/**
 * Creates logged payments for active schedules. Each schedule is one Room transaction: every
 * occurrence due through today is inserted, then nextDueDate moves to the first future
 * occurrence. A later edit or delete of an Auto entry is left alone because nextDueDate is not
 * rewound and the (recurringId, originalDueDate) unique index ignores a retry.
 */
class RecurringPaymentGenerator(
    private val database: AppDatabase,
    private val zone: TimeZone = TimeZone.getDefault()
) {
    suspend fun catchUp(todayMillis: Long = System.currentTimeMillis()) {
        val through = RecurringDates.endOfDayMillis(todayMillis, zone)
        val due = database.paymentDao().findDueSchedules(through)
        for (schedule in due) {
            database.withTransaction {
                applySchedule(schedule.id, todayMillis)
            }
        }
    }

    private suspend fun applySchedule(scheduleId: Int, todayMillis: Long) {
        val dao = database.paymentDao()
        val current = dao.getScheduleById(scheduleId) ?: return
        if (!current.active) return
        val plan = RecurringDates.plan(
            startDateMillis = current.startDate,
            nextDueDateMillis = current.nextDueDate,
            dayOfMonth = current.dayOfMonth,
            frequency = current.frequency,
            todayMillis = todayMillis,
            zone = zone
        )
        for (due in plan.dueDateMillis) {
            dao.insertGeneratedPayment(
                Payment(
                    vehicleId = current.vehicleId,
                    type = current.type.toPaymentType(),
                    amount = current.amount,
                    date = due,
                    note = current.note,
                    recurringId = current.id,
                    originalDueDate = due
                )
            )
        }
        if (plan.nextDueDateMillis != current.nextDueDate) {
            dao.updateNextDueDate(current.id, plan.nextDueDateMillis)
        }
    }
}
