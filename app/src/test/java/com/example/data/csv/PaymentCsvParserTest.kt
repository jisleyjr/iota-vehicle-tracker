package com.example.data.csv

import com.example.data.model.Payment
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import com.example.data.model.Vehicle
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PaymentCsvParserTest {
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
    fun roundTripsManualEditedAutoAndStoppedSchedules() {
        val schedule = RecurringPayment(
            id = 4,
            vehicleId = 1,
            type = RecurringPaymentType.INSURANCE,
            amount = 125.0,
            frequency = RecurringFrequency.YEARLY,
            dayOfMonth = 15,
            startDate = midnight(2024, 1, 15),
            nextDueDate = midnight(2027, 1, 15),
            active = false,
            note = "Line \"one\"\nLine two, still",
            transferId = "sched-1"
        )
        val payments = listOf(
            Payment(
                vehicleId = 1,
                type = PaymentType.PURCHASE,
                amount = 19000.0,
                date = midnight(2024, 1, 15),
                note = "Cash",
                transferId = "pay-manual"
            ),
            Payment(
                vehicleId = 1,
                type = PaymentType.INSURANCE,
                amount = 125.0,
                date = midnight(2026, 2, 2),
                note = "edited",
                recurringId = 4,
                originalDueDate = midnight(2026, 1, 15),
                transferId = "pay-auto"
            )
        )
        val preview = parseOk(PaymentCsvWriter.write(payments, listOf(schedule)))

        assertEquals("3 new · 0 duplicates · 0 invalid", preview.statusLabel())
        val importedPayments = preview.importablePayments()
        assertEquals(listOf("pay-manual", "pay-auto"), importedPayments.map { it.transferId })
        assertNull(importedPayments[0].scheduleTransferId)
        assertNull(importedPayments[0].originalDueDateMillis)
        assertEquals("pay-manual", importedPayments[0].transferId)
        assertEquals(PaymentType.PURCHASE, importedPayments[0].type)
        assertEquals(midnight(2024, 1, 15), importedPayments[0].dateMillis)
        assertEquals("sched-1", importedPayments[1].scheduleTransferId)
        assertEquals(midnight(2026, 1, 15), importedPayments[1].originalDueDateMillis)
        assertEquals(midnight(2026, 2, 2), importedPayments[1].dateMillis)
        assertEquals("edited", importedPayments[1].note)
        val importedSchedule = preview.importableSchedules().single()
        assertEquals("sched-1", importedSchedule.transferId)
        assertEquals(RecurringFrequency.YEARLY, importedSchedule.frequency)
        assertFalseActive(importedSchedule.active)
        assertEquals("Line \"one\"\nLine two, still", importedSchedule.note)
        assertEquals(midnight(2027, 1, 15), importedSchedule.nextDueDateMillis)
    }

    @Test
    fun reimportSkipsKnownTransferIdsAndKeepsDistinctManualPayments() {
        val csv = """
            payments
            transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date
            pay-known,Payment,40,02/01/2026,,,
            pay-again,Payment,40,02/01/2026,,,
            pay-known,Payment,40,03/01/2026,,,
            schedules
            transfer_id,type,amount,frequency,day_of_month,start_date,next_due_date,active,note
            sched-known,Payment,40,Monthly,1,02/01/2026,04/01/2026,true,
        """.trimIndent()
        val preview = parseOk(
            csv,
            PaymentCsvExisting(
                paymentTransferIds = setOf("pay-known"),
                scheduleTransferIds = setOf("sched-known")
            )
        )

        assertEquals("1 new · 3 duplicates · 0 invalid", preview.statusLabel())
        assertEquals(listOf("pay-again"), preview.importablePayments().map { it.transferId })
        assertTrue(preview.importableSchedules().isEmpty())
        assertEquals("Already imported", preview.rows[0].reason)
        assertEquals("Already imported", preview.rows[2].reason)
        assertEquals(PaymentCsvRowKind.NEW, preview.rows[1].kind)
        assertEquals("Already imported", preview.rows[3].reason)
    }

    @Test
    fun flagsInvalidRowsAndBrokenScheduleLinks() {
        val csv = """
            payments
            transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date
            ,Purchase,10,01/01/2026,,,
            pay-type,Registration,10,01/01/2026,,,
            pay-zero,Other,0,01/01/2026,,,
            pay-neg,Payment,-5,01/01/2026,,,
            pay-nan,Payment,Infinity,01/01/2026,,,
            pay-text,Payment,abc,01/01/2026,,,
            pay-blank,Payment,,01/01/2026,,,
            pay-date,Payment,10,not-a-date,,,
            pay-nodate,Payment,10,,,,
            pay-orphan,Insurance,10,01/01/2026,,missing-schedule,01/01/2026
            pay-nodue,Insurance,10,01/01/2026,,sched-ok,
            pay-duedate,Insurance,10,01/01/2026,,,01/01/2026
            pay-ok,Down payment,${'$'}10.50,2026-01-02,,,
            schedules
            transfer_id,type,amount,frequency,day_of_month,start_date,next_due_date,active,note
            sched-bad,Purchase,10,Monthly,1,01/01/2026,02/01/2026,true,
            sched-freq,Payment,10,Weekly,1,01/01/2026,02/01/2026,true,
            sched-day,Payment,10,MONTHLY,0,01/01/2026,02/01/2026,true,
            sched-active,Insurance,10,Every 6 months,31,01/31/2026,07/31/2026,maybe,
            sched-ok,Insurance,10,yearly,15,01/15/2026,01/15/2027,false,
        """.trimIndent()
        val preview = parseOk(csv)
        val reasons = preview.rows.associate { it.label.substringBefore(" ·") to it.reason }

        assertEquals("Transfer id is missing", preview.rows[0].reason)
        assertEquals(
            "Type must be Purchase, Down payment, Payment, Insurance, or Other",
            reasons.getValue("Registration")
        )
        assertEquals("Amount must be greater than zero", reasons.getValue("Other"))
        assertEquals("Amount must be greater than zero", preview.rows[3].reason)
        assertEquals("Amount is not a valid number", preview.rows[4].reason)
        assertEquals("Amount is not a valid number", preview.rows[5].reason)
        assertEquals("Amount is missing", preview.rows[6].reason)
        assertEquals("Date could not be parsed", preview.rows[7].reason)
        assertEquals("Date is missing", preview.rows[8].reason)
        assertEquals("Unknown schedule transfer id", preview.rows[9].reason)
        assertEquals("Generated payments need an original due date", preview.rows[10].reason)
        assertEquals("Original due date requires a schedule transfer id", preview.rows[11].reason)
        assertEquals(PaymentCsvRowKind.NEW, preview.rows[12].kind)
        assertEquals(10.5, preview.rows[12].payment!!.amount, 0.0)
        assertEquals(PaymentType.DOWN_PAYMENT, preview.rows[12].payment!!.type)
        assertEquals(midnight(2026, 1, 2), preview.rows[12].payment!!.dateMillis)
        assertEquals("Schedule type must be Payment or Insurance", preview.rows[13].reason)
        assertEquals("Frequency must be Monthly, Every 6 months, or Yearly", preview.rows[14].reason)
        assertEquals("Day of month must be from 1 to 31", preview.rows[15].reason)
        assertEquals("Active must be true or false", preview.rows[16].reason)
        val yearly = preview.importableSchedules().single()
        assertEquals(RecurringFrequency.YEARLY, yearly.frequency)
        assertEquals(RecurringPaymentType.INSURANCE, yearly.type)
        assertEquals(false, yearly.active)
        assertEquals(2, preview.newCount)
        assertEquals(0, preview.duplicateCount)
        assertEquals(16, preview.invalidCount)
    }

    @Test
    fun flagsARepeatedOccurrenceEvenWhenTheTransferIdIsNew() {
        val due = midnight(2026, 3, 1)
        val csv = """
            payments
            transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date
            pay-new,Payment,20,03/01/2026,,sched-1,03/01/2026
            pay-copy,Payment,20,03/05/2026,,sched-1,03/01/2026
            schedules
            transfer_id,type,amount,frequency,day_of_month,start_date,next_due_date,active,note
            sched-1,Payment,20,Monthly,1,01/01/2026,04/01/2026,true,
        """.trimIndent()
        val preview = parseOk(
            csv,
            PaymentCsvExisting(occurrences = setOf("sched-1" to due))
        )
        assertEquals(PaymentCsvRowKind.INVALID, preview.rows[0].kind)
        assertEquals("An entry for this schedule and due date already exists", preview.rows[0].reason)
        assertEquals("An entry for this schedule and due date already exists", preview.rows[1].reason)
        assertEquals(1, preview.newCount)
    }

    @Test
    fun rejectsFillUpAndServiceFiles() {
        val fillUps = PaymentCsvParser.parse(
            "trip,gallons,price,date\n10,2,3.5,01/01/2026\n",
            PaymentCsvExisting()
        )
        val service = PaymentCsvParser.parse(
            ServiceLogCsvWriter.HEADER + "\n",
            PaymentCsvExisting()
        )
        assertTrue(fillUps is PaymentCsvParseResult.Error)
        assertTrue(service is PaymentCsvParseResult.Error)
        assertEquals(
            "This is not a payments CSV. Expected the payments section, then the schedules section.",
            (fillUps as PaymentCsvParseResult.Error).message
        )

        val payments = PaymentCsvWriter.write(emptyList(), emptyList())
        val fillUpResult = FillUpCsvParser.parse(payments, emptyList())
        assertTrue(fillUpResult is FillUpCsvParseResult.Error)
        val vehicle = Vehicle(id = 1, make = "Toyota", model = "Camry", year = 2021)
        val serviceFailure = runCatching {
            ServiceImportParser.parse(payments, vehicle, emptyList(), emptyList())
        }
        assertTrue(serviceFailure.isFailure)
    }

    @Test
    fun rejectsAnEmptyFileAndAMissingSchedulesSection() {
        val empty = PaymentCsvParser.parse(" \n", PaymentCsvExisting())
        assertEquals("The CSV file is empty.", (empty as PaymentCsvParseResult.Error).message)
        val partial = PaymentCsvParser.parse(
            """
            payments
            transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date
            pay-1,Other,5,01/01/2026,,,
            """.trimIndent(),
            PaymentCsvExisting()
        )
        assertEquals("Missing schedules section.", (partial as PaymentCsvParseResult.Error).message)
    }

    private fun parseOk(csv: String, existing: PaymentCsvExisting = PaymentCsvExisting()): PaymentCsvPreview {
        val parsed = PaymentCsvParser.parse(csv, existing)
        assertTrue(parsed.toString(), parsed is PaymentCsvParseResult.Ok)
        return (parsed as PaymentCsvParseResult.Ok).preview
    }

    private fun assertFalseActive(active: Boolean) {
        assertEquals(false, active)
    }

    private fun midnight(year: Int, month: Int, day: Int): Long {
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
