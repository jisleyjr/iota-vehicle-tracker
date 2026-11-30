package com.example.data.payments

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import com.example.data.model.Vehicle
import com.example.data.repository.VehicleRepository
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RecurringPaymentGeneratorTest {
    private val zone: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun futureStartCreatesNothing() = runBlocking {
        val db = newDb()
        try {
            val repository = VehicleRepository.create(db, zone)
            val vehicleId = insertVehicle(db)
            val start = utc(2024, 6, 15)
            repository.insertRecurringPayment(schedule(vehicleId, start, dayOfMonth = 15), utc(2024, 6, 1))

            assertTrue(repository.getPaymentsForVehicle(vehicleId).isEmpty())
            assertEquals(start, repository.getRecurringPaymentsForVehicle(vehicleId).single().nextDueDate)
        } finally {
            db.close()
        }
    }

    @Test
    fun dueTodayIsCreatedOnceAcrossRepeatedResume() = runBlocking {
        val db = newDb()
        try {
            val repository = VehicleRepository.create(db, zone)
            val generator = RecurringPaymentGenerator(db, zone)
            val vehicleId = insertVehicle(db)
            val start = utc(2024, 6, 15)
            val id = repository.insertRecurringPayment(
                schedule(vehicleId, start, dayOfMonth = 15, amount = 80.0, note = "Loan"),
                start
            ).toInt()

            generator.catchUp(start)
            generator.catchUp(start)

            val payment = repository.getPaymentsForVehicle(vehicleId).single()
            assertEquals(PaymentType.PAYMENT, payment.type)
            assertEquals(80.0, payment.amount, 0.0)
            assertEquals(start, payment.date)
            assertEquals(start, payment.originalDueDate)
            assertEquals(id, payment.recurringId)
            assertEquals("Loan", payment.note)
            assertTrue(payment.transferId.isNotBlank())
            assertEquals(utc(2024, 7, 15), repository.getRecurringPaymentsForVehicle(vehicleId).single().nextDueDate)
        } finally {
            db.close()
        }
    }

    @Test
    fun missedPeriodsMonthEndsAndLeapDayAreInsertedOnce() = runBlocking {
        val db = newDb()
        try {
            val repository = VehicleRepository.create(db, zone)
            val vehicleId = insertVehicle(db)
            val start = utc(2024, 1, 31)
            repository.insertRecurringPayment(
                schedule(vehicleId, start, dayOfMonth = 31, amount = 50.0),
                utc(2024, 3, 31)
            )
            repository.catchUpRecurringPayments(utc(2024, 3, 31))

            val payments = repository.getPaymentsForVehicle(vehicleId).sortedBy { it.originalDueDate }
            assertEquals(
                listOf(utc(2024, 1, 31), utc(2024, 2, 29), utc(2024, 3, 31)),
                payments.map { it.originalDueDate }
            )
            assertEquals(payments.map { it.originalDueDate }, payments.map { it.date })
            assertEquals(utc(2024, 4, 30), repository.getRecurringPaymentsForVehicle(vehicleId).single().nextDueDate)
        } finally {
            db.close()
        }
    }

    @Test
    fun nonLeapFebruaryAndAYearlyLeapDayAreStored() = runBlocking {
        val db = newDb()
        try {
            val repository = VehicleRepository.create(db, zone)
            val monthlyVehicle = insertVehicle(db, "Honda", "Civic")
            val yearlyVehicle = insertVehicle(db, "Toyota", "Camry")
            repository.insertRecurringPayment(
                schedule(
                    yearlyVehicle,
                    utc(2024, 2, 29),
                    dayOfMonth = 29,
                    frequency = RecurringFrequency.YEARLY,
                    type = RecurringPaymentType.INSURANCE
                ),
                utc(2028, 3, 1)
            )
            repository.insertRecurringPayment(
                schedule(monthlyVehicle, utc(2023, 1, 31), dayOfMonth = 31),
                utc(2023, 4, 15)
            )

            assertEquals(
                listOf(utc(2023, 3, 31), utc(2023, 2, 28), utc(2023, 1, 31)),
                repository.getPaymentsForVehicle(monthlyVehicle).map { it.originalDueDate }
            )
            val yearly = repository.getPaymentsForVehicle(yearlyVehicle)
            assertEquals(5, yearly.size)
            assertTrue(yearly.all { it.type == PaymentType.INSURANCE })
            assertEquals(utc(2024, 2, 29), yearly.minOf { it.originalDueDate!! })
            assertEquals(utc(2028, 2, 29), yearly.maxOf { it.originalDueDate!! })
            assertEquals(utc(2029, 2, 28), repository.getRecurringPaymentsForVehicle(yearlyVehicle).single().nextDueDate)
        } finally {
            db.close()
        }
    }

    @Test
    fun hiddenTabsAreGeneratedAndStoppingKeepsHistory() = runBlocking {
        val db = newDb()
        try {
            val repository = VehicleRepository.create(db, zone)
            val hiddenId = insertVehicle(db, hidden = true)
            val start = utc(2024, 1, 15)
            val scheduleId = repository.insertRecurringPayment(
                schedule(hiddenId, start, dayOfMonth = 15, amount = 30.0),
                start
            ).toInt()
            assertEquals(1, repository.getPaymentsForVehicle(hiddenId).size)
            assertTrue(db.vehicleDao().getVehicleById(hiddenId)!!.paymentsHidden)

            repository.stopRecurringPayment(scheduleId)
            repository.catchUpRecurringPayments(utc(2024, 4, 15))

            val schedule = repository.getRecurringPaymentsForVehicle(hiddenId).single()
            assertTrue(!schedule.active)
            assertEquals(1, repository.getPaymentsForVehicle(hiddenId).size)
            assertEquals(30.0, repository.sumPayments(hiddenId), 0.0)
            assertEquals(utc(2024, 2, 15), schedule.nextDueDate)
        } finally {
            db.close()
        }
    }

    @Test
    fun editingOrDeletingAnAutoEntryIsPreservedOnTheNextCatchUp() = runBlocking {
        val db = newDb()
        try {
            val repository = VehicleRepository.create(db, zone)
            val vehicleId = insertVehicle(db)
            val start = utc(2024, 5, 10)
            repository.insertRecurringPayment(
                schedule(vehicleId, start, dayOfMonth = 10, amount = 40.0),
                start
            )
            val created = repository.getPaymentsForVehicle(vehicleId).single()
            val nextDue = repository.getRecurringPaymentsForVehicle(vehicleId).single().nextDueDate

            repository.updatePayment(
                created.copy(
                    amount = 55.0,
                    date = utc(2024, 5, 12),
                    note = "paid early",
                    originalDueDate = utc(2024, 1, 1),
                    recurringId = null,
                    transferId = "replaced"
                )
            )
            repository.catchUpRecurringPayments(start)

            val edited = repository.getPaymentsForVehicle(vehicleId).single()
            assertEquals(created.id, edited.id)
            assertEquals(55.0, edited.amount, 0.0)
            assertEquals(utc(2024, 5, 12), edited.date)
            assertEquals(start, edited.originalDueDate)
            assertEquals(created.recurringId, edited.recurringId)
            assertEquals(created.transferId, edited.transferId)
            assertEquals("paid early", edited.note)
            assertEquals(nextDue, repository.getRecurringPaymentsForVehicle(vehicleId).single().nextDueDate)

            repository.deletePayment(edited)
            repository.catchUpRecurringPayments(start)
            assertTrue(repository.getPaymentsForVehicle(vehicleId).isEmpty())
            assertEquals(nextDue, repository.getRecurringPaymentsForVehicle(vehicleId).single().nextDueDate)
            assertNull(db.paymentDao().getPaymentById(edited.id))
        } finally {
            db.close()
        }
    }

    @Test
    fun changingTheScheduleAmountDoesNotRewriteEntriesAlreadyCreated() = runBlocking {
        val db = newDb()
        try {
            val repository = VehicleRepository.create(db, zone)
            val vehicleId = insertVehicle(db)
            val start = utc(2024, 1, 31)
            val scheduleId = repository.insertRecurringPayment(
                schedule(vehicleId, start, dayOfMonth = 31, amount = 100.0),
                utc(2024, 2, 29)
            ).toInt()
            val existing = repository.getPaymentsForVehicle(vehicleId).map { it.id to it.amount }.toSet()
            assertEquals(setOf(100.0), existing.map { it.second }.toSet())

            val stored = repository.getRecurringPaymentsForVehicle(vehicleId).single()
            repository.updateRecurringPayment(stored.copy(amount = 250.0), utc(2024, 2, 29))
            repository.catchUpRecurringPayments(utc(2024, 3, 31))

            val payments = repository.getPaymentsForVehicle(vehicleId).sortedBy { it.originalDueDate }
            assertEquals(listOf(100.0, 100.0, 250.0), payments.map { it.amount })
            assertEquals(existing, payments.take(2).map { it.id to it.amount }.toSet())
            assertEquals(scheduleId, payments.last().recurringId)
        } finally {
            db.close()
        }
    }

    private fun newDb() = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        AppDatabase::class.java
    ).allowMainThreadQueries().build()

    private suspend fun insertVehicle(
        db: AppDatabase,
        make: String = "Toyota",
        model: String = "Camry",
        hidden: Boolean = false
    ): Int {
        return db.vehicleDao().insertVehicle(
            Vehicle(make = make, model = model, year = 2021, paymentsHidden = hidden)
        ).toInt()
    }

    private fun schedule(
        vehicleId: Int,
        start: Long,
        dayOfMonth: Int,
        amount: Double = 20.0,
        frequency: RecurringFrequency = RecurringFrequency.MONTHLY,
        type: RecurringPaymentType = RecurringPaymentType.PAYMENT,
        note: String? = null
    ) = RecurringPayment(
        vehicleId = vehicleId,
        type = type,
        amount = amount,
        frequency = frequency,
        dayOfMonth = dayOfMonth,
        startDate = start,
        nextDueDate = start,
        note = note,
        transferId = "schedule-$vehicleId-$start-$frequency"
    )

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
