package com.example.data.csv

import com.example.data.model.Payment
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test

class PaymentCsvWriterTest {
    private lateinit var originalZone: TimeZone
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalZone = TimeZone.getDefault()
        originalLocale = Locale.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("America/Chicago"))
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalZone)
        Locale.setDefault(originalLocale)
    }

    @Test
    fun writesBothSectionsAndKeepsTransferIdsAndScheduleLinks() {
        val schedule = schedule(
            id = 7,
            transferId = "sched-1",
            type = RecurringPaymentType.INSURANCE,
            amount = 125.0,
            frequency = RecurringFrequency.MONTHLY,
            dayOfMonth = 1,
            startDate = localMidnight(2026, 6, 1),
            nextDueDate = localMidnight(2026, 12, 1),
            active = true,
            note = "Full coverage"
        )
        val stopped = schedule(
            id = 8,
            transferId = "sched-2",
            type = RecurringPaymentType.PAYMENT,
            amount = 498.0,
            frequency = RecurringFrequency.EVERY_6_MONTHS,
            dayOfMonth = 15,
            startDate = localMidnight(2026, 1, 15),
            nextDueDate = localMidnight(2026, 7, 15),
            active = false,
            note = "Line \"one\"\nLine two, still"
        )
        val csv = PaymentCsvWriter.write(
            payments = listOf(
                Payment(
                    vehicleId = 1,
                    type = PaymentType.DOWN_PAYMENT,
                    amount = 3000.0,
                    date = localMidnight(2026, 1, 15),
                    note = "Dealer, cash",
                    transferId = "pay-down"
                ),
                Payment(
                    vehicleId = 1,
                    type = PaymentType.INSURANCE,
                    amount = 125.5,
                    date = localMidnight(2026, 11, 20),
                    note = "Full coverage",
                    recurringId = 7,
                    originalDueDate = localMidnight(2026, 11, 1),
                    transferId = "pay-auto"
                )
            ),
            schedules = listOf(schedule, stopped)
        )

        assertEquals(
            """
            payments
            transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date
            pay-down,Down payment,3000,01/15/2026,"Dealer, cash",,
            pay-auto,Insurance,125.5,11/20/2026,Full coverage,sched-1,11/01/2026
            schedules
            transfer_id,type,amount,frequency,day_of_month,start_date,next_due_date,active,note
            sched-1,Insurance,125,Monthly,1,06/01/2026,12/01/2026,true,Full coverage
            sched-2,Payment,498,Every 6 months,15,01/15/2026,07/15/2026,false,"Line ""one""
            Line two, still"
            """.trimIndent() + "\n",
            csv
        )
        assertFalse(csv.contains("trip,gallons"))
        assertEquals(FillUpCsvWriter.HEADER, "trip,gallons,price,date")
        assertEquals(
            ServiceLogCsvWriter.HEADER,
            "date,type,title,description,cost,odometer,hours,tire_set"
        )
    }

    @Test
    fun writesHeadersWhenTheVehicleHasNoPayments() {
        val csv = PaymentCsvWriter.write(emptyList(), emptyList())
        assertEquals(
            """
            payments
            transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date
            schedules
            transfer_id,type,amount,frequency,day_of_month,start_date,next_due_date,active,note
            """.trimIndent() + "\n",
            csv
        )
    }

    @Test
    fun suggestsAPerVehicleFileNameAndSummary() {
        assertEquals(
            "toyota-camry-2021-payments.csv",
            PaymentCsvWriter.suggestedFileName("Toyota", "Camry", 2021)
        )
        assertEquals(
            "1 payment · 1 schedule · sections: payments, schedules",
            PaymentCsvWriter.summaryLabel(1, 1)
        )
        assertEquals(
            "2 payments · 0 schedules · sections: payments, schedules",
            PaymentCsvWriter.summaryLabel(2, 0)
        )
    }

    private fun schedule(
        id: Int,
        transferId: String,
        type: RecurringPaymentType,
        amount: Double,
        frequency: RecurringFrequency,
        dayOfMonth: Int,
        startDate: Long,
        nextDueDate: Long,
        active: Boolean,
        note: String?
    ) = RecurringPayment(
        id = id,
        vehicleId = 1,
        type = type,
        amount = amount,
        frequency = frequency,
        dayOfMonth = dayOfMonth,
        startDate = startDate,
        nextDueDate = nextDueDate,
        active = active,
        note = note,
        transferId = transferId
    )

    private fun localMidnight(year: Int, month: Int, day: Int): Long {
        return Calendar.getInstance().apply {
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
