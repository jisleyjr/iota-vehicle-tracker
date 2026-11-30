package com.example.data.csv

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.Payment
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import com.example.data.model.Vehicle
import com.example.data.repository.VehicleRepository
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PaymentCsvImportTest {
    private val zone: TimeZone = TimeZone.getTimeZone("UTC")
    private lateinit var originalZone: TimeZone
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalZone = TimeZone.getDefault()
        originalLocale = Locale.getDefault()
        TimeZone.setDefault(zone)
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        TimeZone.setDefault(originalZone)
        Locale.setDefault(originalLocale)
    }

    @Test
    fun roundTripKeepsEditedAutoEntriesAndCatchUpDoesNotDuplicateThem() = runBlocking {
        val source = newDb()
        val destination = newDb()
        try {
            val sourceRepository = VehicleRepository.create(source, zone)
            val vehicleId = insertVehicle(source)
            val start = utc(2024, 1, 15)
            val today = utc(2024, 3, 20)
            sourceRepository.insertRecurringPayment(
                RecurringPayment(
                    vehicleId = vehicleId,
                    type = RecurringPaymentType.INSURANCE,
                    amount = 125.0,
                    frequency = RecurringFrequency.MONTHLY,
                    dayOfMonth = 15,
                    startDate = start,
                    nextDueDate = start,
                    note = "Line \"one\"\nLine two, still",
                    transferId = "sched-1"
                ),
                today
            )
            val february = sourceRepository.getPaymentsForVehicle(vehicleId)
                .single { it.originalDueDate == utc(2024, 2, 15) }
            sourceRepository.updatePayment(february.copy(date = utc(2024, 2, 20), note = "edited"))
            sourceRepository.insertPayment(
                Payment(
                    vehicleId = vehicleId,
                    type = PaymentType.PURCHASE,
                    amount = 3000.0,
                    date = start,
                    note = "Cash",
                    transferId = "pay-cash"
                )
            )
            sourceRepository.insertPayment(
                Payment(
                    vehicleId = vehicleId,
                    type = PaymentType.PURCHASE,
                    amount = 3000.0,
                    date = start,
                    note = "Cash copy",
                    transferId = "pay-cash-2"
                )
            )
            val payments = sourceRepository.getPaymentsForVehicle(vehicleId)
            val schedules = sourceRepository.getRecurringPaymentsForVehicle(vehicleId)
            val csv = PaymentCsvWriter.write(payments, schedules)
            val again = sourceRepository.previewPaymentImport(vehicleId, csv)
            assertEquals(0, again.newCount)
            assertEquals(payments.size + schedules.size, again.duplicateCount)
            val skipped = sourceRepository.commitPaymentImport(vehicleId, again, today)
            assertEquals(0, skipped.paymentsImported)
            assertEquals(0, skipped.schedulesImported)
            assertEquals(payments.size, sourceRepository.getPaymentsForVehicle(vehicleId).size)

            val destinationRepository = VehicleRepository.create(destination, zone)
            val destinationId = insertVehicle(destination, model = "Corolla")
            val preview = destinationRepository.previewPaymentImport(destinationId, csv)
            assertEquals(0, preview.invalidCount)
            assertEquals(0, preview.duplicateCount)
            assertEquals(payments.size, preview.importablePayments().size)
            val imported = destinationRepository.commitPaymentImport(destinationId, preview, today)
            assertEquals(payments.size, imported.paymentsImported)
            assertEquals(1, imported.schedulesImported)

            val copied = destinationRepository.getPaymentsForVehicle(destinationId)
            val copiedSchedule = destinationRepository.getRecurringPaymentsForVehicle(destinationId).single()
            assertEquals(payments.map { it.transferId }.toSet(), copied.map { it.transferId }.toSet())
            assertEquals(true, copiedSchedule.active)
            assertEquals("sched-1", copiedSchedule.transferId)
            assertEquals(schedules.single().nextDueDate, copiedSchedule.nextDueDate)
            assertEquals("Line \"one\"\nLine two, still", copiedSchedule.note)
            val edited = copied.single { it.transferId == february.transferId }
            assertEquals("edited", edited.note)
            assertEquals(utc(2024, 2, 20), edited.date)
            assertEquals(utc(2024, 2, 15), edited.originalDueDate)
            assertEquals(copiedSchedule.id, edited.recurringId)
            assertEquals(
                listOf("Cash", "Cash copy"),
                copied.filter { it.transferId.startsWith("pay-cash") }.map { it.note }.sortedBy { it }
            )
            assertEquals(sourceRepository.sumPayments(vehicleId), destinationRepository.sumPayments(destinationId), 0.0)

            destination.paymentDao().updateNextDueDate(copiedSchedule.id, start)
            destinationRepository.catchUpRecurringPayments(today)
            val afterCatchUp = destinationRepository.getPaymentsForVehicle(destinationId)
            assertEquals(copied.map { it.transferId }.toSet(), afterCatchUp.map { it.transferId }.toSet())
            assertEquals("edited", afterCatchUp.single { it.transferId == february.transferId }.note)
            assertEquals(
                utc(2024, 4, 15),
                destinationRepository.getRecurringPaymentsForVehicle(destinationId).single().nextDueDate
            )
            assertEquals(sourceRepository.sumPayments(vehicleId), destinationRepository.sumPayments(destinationId), 0.0)

            val second = destinationRepository.previewPaymentImport(destinationId, csv)
            assertEquals(0, second.newCount)
            val secondCommit = destinationRepository.commitPaymentImport(destinationId, second, today)
            assertEquals(0, secondCommit.paymentsImported)
            assertEquals(payments.size, destinationRepository.getPaymentsForVehicle(destinationId).size)
        } finally {
            source.close()
            destination.close()
        }
    }

    @Test
    fun stoppedScheduleStaysStoppedAndDoesNotRegenerate() = runBlocking {
        val source = newDb()
        val destination = newDb()
        try {
            val sourceRepository = VehicleRepository.create(source, zone)
            val vehicleId = insertVehicle(source)
            val start = utc(2024, 1, 15)
            val today = utc(2024, 2, 20)
            val scheduleId = sourceRepository.insertRecurringPayment(
                RecurringPayment(
                    vehicleId = vehicleId,
                    type = RecurringPaymentType.PAYMENT,
                    amount = 40.0,
                    frequency = RecurringFrequency.MONTHLY,
                    dayOfMonth = 15,
                    startDate = start,
                    nextDueDate = start,
                    active = true,
                    transferId = "sched-stopped"
                ),
                today
            ).toInt()
            sourceRepository.stopRecurringPayment(scheduleId)
            val before = sourceRepository.getPaymentsForVehicle(vehicleId).size
            assertTrue(before > 0)
            val csv = PaymentCsvWriter.write(
                sourceRepository.getPaymentsForVehicle(vehicleId),
                sourceRepository.getRecurringPaymentsForVehicle(vehicleId)
            )
            val destinationRepository = VehicleRepository.create(destination, zone)
            val destinationId = insertVehicle(destination, model = "Corolla")
            val preview = destinationRepository.previewPaymentImport(destinationId, csv)
            destinationRepository.commitPaymentImport(destinationId, preview, utc(2025, 1, 15))
            val schedule = destinationRepository.getRecurringPaymentsForVehicle(destinationId).single()
            assertEquals(false, schedule.active)
            assertEquals(before, destinationRepository.getPaymentsForVehicle(destinationId).size)
            assertEquals(
                sourceRepository.sumPayments(vehicleId),
                destinationRepository.sumPayments(destinationId),
                0.0
            )
        } finally {
            source.close()
            destination.close()
        }
    }

    @Test
    fun commitLeavesInvalidRowsOut() = runBlocking {
        val db = newDb()
        try {
            val repository = VehicleRepository.create(db, zone)
            val vehicleId = insertVehicle(db)
            val csv = """
                payments
                transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date
                bad,Registration,10,01/02/2024,,,
                good,Other,12,01/02/2024,,,
                schedules
                transfer_id,type,amount,frequency,day_of_month,start_date,next_due_date,active,note
                bad-sched,Payment,10,Weekly,1,01/01/2024,02/01/2024,true,
            """.trimIndent()
            val preview = repository.previewPaymentImport(vehicleId, csv)
            assertEquals(1, preview.newCount)
            assertEquals(2, preview.invalidCount)
            val committed = repository.commitPaymentImport(vehicleId, preview, utc(2024, 6, 1))
            assertEquals(1, committed.paymentsImported)
            assertEquals(0, committed.schedulesImported)
            assertEquals(12.0, repository.sumPayments(vehicleId), 0.0)
            assertTrue(repository.getRecurringPaymentsForVehicle(vehicleId).isEmpty())
            assertEquals("good", repository.getPaymentsForVehicle(vehicleId).single().transferId)
        } finally {
            db.close()
        }
    }

    @Test
    fun unknownScheduleReferenceRollsBackTheTransaction() = runBlocking {
        val db = newDb()
        try {
            val vehicleId = insertVehicle(db)
            val start = utc(2024, 6, 1)
            val failure = runCatching {
                db.paymentDao().importNewPayments(
                    vehicleId,
                    listOf(
                        PaymentScheduleDraft(
                            transferId = "sched-1",
                            type = RecurringPaymentType.PAYMENT,
                            amount = 40.0,
                            frequency = RecurringFrequency.MONTHLY,
                            dayOfMonth = 1,
                            startDateMillis = start,
                            nextDueDateMillis = utc(2024, 7, 1),
                            active = true,
                            note = null
                        )
                    ),
                    listOf(
                        PaymentEntryDraft(
                            transferId = "pay-1",
                            type = PaymentType.PAYMENT,
                            amount = 40.0,
                            dateMillis = start,
                            note = null,
                            scheduleTransferId = "missing",
                            originalDueDateMillis = start
                        )
                    )
                )
            }
            assertTrue(failure.isFailure)
            assertTrue(db.paymentDao().allSchedules().isEmpty())
            assertTrue(db.paymentDao().paymentTransferIds().isEmpty())
        } finally {
            db.close()
        }
    }

    @Test
    fun importingTheSamePreviewTwiceInsertsOnce() = runBlocking {
        val db = newDb()
        try {
            val repository = VehicleRepository.create(db, zone)
            val vehicleId = insertVehicle(db)
            val csv = """
                payments
                transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date
                pay-1,Payment,40,06/01/2024,Note,,
                schedules
                transfer_id,type,amount,frequency,day_of_month,start_date,next_due_date,active,note
                sched-1,Payment,40,Monthly,1,06/01/2024,07/01/2024,true,Note
            """.trimIndent()
            val today = utc(2024, 1, 1)
            val preview = repository.previewPaymentImport(vehicleId, csv)
            assertEquals(2, preview.newCount)
            val counts = List(2) {
                async { repository.commitPaymentImport(vehicleId, preview, today) }
            }.awaitAll()
            assertEquals(listOf(0, 1), counts.map { it.paymentsImported }.sorted())
            assertEquals(listOf(0, 1), counts.map { it.schedulesImported }.sorted())
            assertEquals(1, repository.getPaymentsForVehicle(vehicleId).size)
            assertEquals(1, repository.getRecurringPaymentsForVehicle(vehicleId).size)
            assertEquals(40.0, repository.sumPayments(vehicleId), 0.0)
        } finally {
            db.close()
        }
    }

    private fun newDb() = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        AppDatabase::class.java
    ).build()

    private suspend fun insertVehicle(db: AppDatabase, model: String = "Camry"): Int {
        return db.vehicleDao().insertVehicle(
            Vehicle(make = "Toyota", model = model, year = 2021)
        ).toInt()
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
