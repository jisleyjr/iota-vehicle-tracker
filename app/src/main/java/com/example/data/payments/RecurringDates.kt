package com.example.data.payments

import com.example.data.model.RecurringFrequency
import java.util.Calendar
import java.util.TimeZone

data class RecurringPlan(
    val dueDateMillis: List<Long>,
    val nextDueDateMillis: Long
)

/**
 * Calendar-day schedule math. The anchor is the start date's month, and each period keeps
 * [dayOfMonth], clamped to that month's length. A monthly January 31 schedule is February's
 * last day and then March 31, including across leap years, because the day is not taken from
 * the clamped previous month.
 */
object RecurringDates {
    const val MAX_PERIODS = 2400

    fun plan(
        startDateMillis: Long,
        nextDueDateMillis: Long,
        dayOfMonth: Int,
        frequency: RecurringFrequency,
        todayMillis: Long,
        zone: TimeZone = TimeZone.getDefault()
    ): RecurringPlan {
        require(dayOfMonth in 1..31) { "dayOfMonth must be from 1 to 31" }
        val today = toCivilDate(todayMillis, zone)
        val nextDue = toCivilDate(nextDueDateMillis, zone)
        if (nextDue > today) {
            return RecurringPlan(emptyList(), nextDueDateMillis)
        }
        val start = toCivilDate(startDateMillis, zone)
        val due = ArrayList<Long>()
        var upcoming: CivilDate? = null
        var index = 0
        while (index < MAX_PERIODS) {
            val occurrence = occurrence(
                anchorYear = start.year,
                anchorMonth = start.month,
                periodIndex = index,
                dayOfMonth = dayOfMonth,
                monthStep = frequency.monthStep
            )
            if (occurrence > today) {
                upcoming = occurrence
                break
            }
            if (occurrence >= start && occurrence >= nextDue) {
                due.add(toMillis(occurrence, zone))
            }
            index++
        }
        check(upcoming != null) {
            "Recurring schedule has no future occurrence within $MAX_PERIODS periods"
        }
        return RecurringPlan(due, toMillis(upcoming, zone))
    }

    fun endOfDayMillis(millis: Long, zone: TimeZone = TimeZone.getDefault()): Long {
        val calendar = Calendar.getInstance(zone)
        calendar.timeInMillis = millis
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        calendar.add(Calendar.DAY_OF_MONTH, 1)
        return calendar.timeInMillis - 1
    }

    internal fun occurrence(
        anchorYear: Int,
        anchorMonth: Int,
        periodIndex: Int,
        dayOfMonth: Int,
        monthStep: Int
    ): CivilDate {
        val totalMonths = anchorYear * 12 + (anchorMonth - 1) + periodIndex * monthStep
        val year = totalMonths / 12
        val month = totalMonths % 12 + 1
        return CivilDate(year, month, minOf(dayOfMonth, daysInMonth(year, month)))
    }

    internal fun toCivilDate(millis: Long, zone: TimeZone): CivilDate {
        val calendar = Calendar.getInstance(zone)
        calendar.timeInMillis = millis
        return CivilDate(
            year = calendar.get(Calendar.YEAR),
            month = calendar.get(Calendar.MONTH) + 1,
            day = calendar.get(Calendar.DAY_OF_MONTH)
        )
    }

    internal fun toMillis(date: CivilDate, zone: TimeZone): Long {
        val calendar = Calendar.getInstance(zone)
        calendar.clear()
        calendar.set(Calendar.YEAR, date.year)
        calendar.set(Calendar.MONTH, date.month - 1)
        calendar.set(Calendar.DAY_OF_MONTH, date.day)
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun daysInMonth(year: Int, month: Int): Int {
        return when (month) {
            1, 3, 5, 7, 8, 10, 12 -> 31
            4, 6, 9, 11 -> 30
            2 -> if (isLeapYear(year)) 29 else 28
            else -> error("Month must be 1..12")
        }
    }

    private fun isLeapYear(year: Int): Boolean {
        return year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)
    }
}

internal data class CivilDate(val year: Int, val month: Int, val day: Int) : Comparable<CivilDate> {
    override fun compareTo(other: CivilDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }
}
