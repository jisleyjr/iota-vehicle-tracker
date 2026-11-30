package com.example.data.payments

import com.example.data.model.RecurringFrequency
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurringDatesTest {
    private val zone: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun monthlyJanuary31ClampsFebruaryThenReturnsToMarch31() {
        val start = utc(2024, 1, 31)
        val plan = plan(start, start, dayOfMonth = 31, RecurringFrequency.MONTHLY, utc(2024, 3, 31))

        assertEquals(listOf(utc(2024, 1, 31), utc(2024, 2, 29), utc(2024, 3, 31)), plan.dueDateMillis)
        assertEquals(utc(2024, 4, 30), plan.nextDueDateMillis)
    }

    @Test
    fun monthlyJanuary31InANonLeapYearUsesFebruary28() {
        val start = utc(2023, 1, 31)
        val plan = plan(start, start, dayOfMonth = 31, RecurringFrequency.MONTHLY, utc(2023, 4, 15))

        assertEquals(listOf(utc(2023, 1, 31), utc(2023, 2, 28), utc(2023, 3, 31)), plan.dueDateMillis)
        assertEquals(utc(2023, 4, 30), plan.nextDueDateMillis)
    }

    @Test
    fun yearlyLeapDayClampsThenReturnsOnTheNextLeapDay() {
        val start = utc(2024, 2, 29)
        val plan = plan(start, start, dayOfMonth = 29, RecurringFrequency.YEARLY, utc(2028, 3, 1))

        assertEquals(
            listOf(
                utc(2024, 2, 29),
                utc(2025, 2, 28),
                utc(2026, 2, 28),
                utc(2027, 2, 28),
                utc(2028, 2, 29)
            ),
            plan.dueDateMillis
        )
        assertEquals(utc(2029, 2, 28), plan.nextDueDateMillis)
    }

    @Test
    fun centuryYear1900IsNotALeapDay() {
        val start = utc(1896, 2, 29)
        val plan = plan(start, start, dayOfMonth = 29, RecurringFrequency.YEARLY, utc(1900, 3, 1))

        assertEquals(
            listOf(utc(1896, 2, 29), utc(1897, 2, 28), utc(1898, 2, 28), utc(1899, 2, 28), utc(1900, 2, 28)),
            plan.dueDateMillis
        )
        assertEquals(utc(1901, 2, 28), plan.nextDueDateMillis)
    }

    @Test
    fun everySixMonthsKeepsTheOriginalDay() {
        val start = utc(2024, 1, 31)
        val plan = plan(start, start, dayOfMonth = 31, RecurringFrequency.EVERY_6_MONTHS, utc(2025, 2, 1))

        assertEquals(listOf(utc(2024, 1, 31), utc(2024, 7, 31), utc(2025, 1, 31)), plan.dueDateMillis)
        assertEquals(utc(2025, 7, 31), plan.nextDueDateMillis)
    }

    @Test
    fun futureStartInsertsNothingAndKeepsTheStoredDueDate() {
        val start = utc(2024, 6, 15)
        val plan = plan(start, start, dayOfMonth = 15, RecurringFrequency.MONTHLY, utc(2024, 6, 1))

        assertTrue(plan.dueDateMillis.isEmpty())
        assertEquals(start, plan.nextDueDateMillis)
    }

    @Test
    fun dueTodayIsIncludedAndTheNextDueDateIsTheFollowingPeriod() {
        val start = utc(2024, 6, 15)
        val plan = plan(start, start, dayOfMonth = 15, RecurringFrequency.MONTHLY, utc(2024, 6, 15))

        assertEquals(listOf(start), plan.dueDateMillis)
        assertEquals(utc(2024, 7, 15), plan.nextDueDateMillis)
    }

    @Test
    fun repeatingThePlanAfterTheDueDateAdvancesDoesNotEmitTheSameOccurrence() {
        val start = utc(2024, 6, 15)
        val first = plan(start, start, dayOfMonth = 15, RecurringFrequency.MONTHLY, utc(2024, 6, 15))
        val second = plan(start, first.nextDueDateMillis, dayOfMonth = 15, RecurringFrequency.MONTHLY, utc(2024, 6, 15))

        assertTrue(second.dueDateMillis.isEmpty())
        assertEquals(first.nextDueDateMillis, second.nextDueDateMillis)
    }

    @Test
    fun missedPeriodsBeforeTheStoredNextDueDateStaySkipped() {
        val start = utc(2023, 1, 31)
        val plan = plan(start, utc(2023, 3, 31), dayOfMonth = 31, RecurringFrequency.MONTHLY, utc(2023, 4, 15))

        assertEquals(listOf(utc(2023, 3, 31)), plan.dueDateMillis)
        assertEquals(utc(2023, 4, 30), plan.nextDueDateMillis)
    }

    @Test
    fun anOccurrenceBeforeTheStartDateIsNotEmitted() {
        val start = utc(2024, 1, 31)
        val plan = plan(start, start, dayOfMonth = 15, RecurringFrequency.MONTHLY, utc(2024, 3, 20))

        assertEquals(listOf(utc(2024, 2, 15), utc(2024, 3, 15)), plan.dueDateMillis)
        assertEquals(utc(2024, 4, 15), plan.nextDueDateMillis)
    }

    private fun plan(
        start: Long,
        nextDue: Long,
        dayOfMonth: Int,
        frequency: RecurringFrequency,
        today: Long
    ): RecurringPlan {
        return RecurringDates.plan(start, nextDue, dayOfMonth, frequency, today, zone)
    }

    private fun utc(year: Int, month: Int, day: Int): Long {
        return Calendar.getInstance(zone).apply {
            clear()
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
}
