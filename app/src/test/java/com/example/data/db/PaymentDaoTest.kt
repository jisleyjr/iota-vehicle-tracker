package com.example.data.db

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.Payment
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import com.example.data.model.Vehicle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PaymentDaoTest {

    @Test
    fun paymentsSortNewestFirstWithIdTiebreakAndStayOnTheirVehicle() = runBlocking {
        val db = newDb()
        try {
            val vehicles = db.vehicleDao()
            val payments = db.paymentDao()
            val camry = vehicles.insertVehicle(Vehicle(make = "Toyota", model = "Camry", year = 2021)).toInt()
            val outback = vehicles.insertVehicle(Vehicle(make = "Subaru", model = "Outback", year = 2018)).toInt()
            assertFalse(vehicles.getVehicleById(camry)!!.paymentsHidden)

            val older = payments.insertPayment(manual(camry, amount = 10.0, date = 100L, transferId = "older")).toInt()
            val sameDayLater = payments.insertPayment(manual(camry, amount = 11.0, date = 100L, transferId = "later")).toInt()
            payments.insertPayment(manual(camry, amount = 12.0, date = 200L, transferId = "newest"))
            payments.insertPayment(manual(outback, amount = 99.0, date = 300L, transferId = "other"))

            val camryRows = payments.observePayments(camry).first()
            assertEquals(listOf(200L, 100L, 100L), camryRows.map { it.date })
            assertEquals(sameDayLater, camryRows[1].id)
            assertEquals(older, camryRows[2].id)
            assertEquals(listOf(99.0), payments.getPaymentsForVehicle(outback).map { it.amount })
            assertEquals(33.0, payments.sumAmounts(camry), 0.0)
            assertEquals(99.0, payments.sumAmounts(outback), 0.0)
        } finally {
            db.close()
        }
    }

    @Test
    fun deletingAVehicleCascadesPaymentsAndSchedulesOnly() = runBlocking {
        val db = newDb()
        try {
            val vehicles = db.vehicleDao()
            val payments = db.paymentDao()
            val camry = vehicles.insertVehicle(Vehicle(make = "Toyota", model = "Camry", year = 2021)).toInt()
            val outback = vehicles.insertVehicle(Vehicle(make = "Subaru", model = "Outback", year = 2018)).toInt()
            payments.insertSchedule(schedule(camry, transferId = "sched-camry"))
            payments.insertPayment(manual(camry, amount = 5.0, date = 1L, transferId = "pay-camry"))
            payments.insertSchedule(schedule(outback, transferId = "sched-outback"))
            payments.insertPayment(manual(outback, amount = 8.0, date = 2L, transferId = "pay-outback"))

            vehicles.deleteVehicle(vehicles.getVehicleById(camry)!!)

            assertTrue(payments.getPaymentsForVehicle(camry).isEmpty())
            assertTrue(payments.getSchedulesForVehicle(camry).isEmpty())
            assertEquals(1, payments.getPaymentsForVehicle(outback).size)
            assertEquals(1, payments.getSchedulesForVehicle(outback).size)
        } finally {
            db.close()
        }
    }

    @Test
    fun occurrencePairIsUniqueAndManualPaymentsWithEmptyPairAreNot() = runBlocking {
        val db = newDb()
        try {
            val payments = db.paymentDao()
            val vehicleId = db.vehicleDao().insertVehicle(Vehicle(make = "Toyota", model = "Camry", year = 2021)).toInt()
            payments.insertPayment(
                manual(vehicleId, amount = 1.0, date = 5L, transferId = "manual-1")
            )
            payments.insertPayment(
                manual(vehicleId, amount = 1.0, date = 5L, transferId = "manual-2")
            )
            payments.insertPayment(
                Payment(
                    vehicleId = vehicleId,
                    type = PaymentType.PAYMENT,
                    amount = 40.0,
                    date = 10L,
                    recurringId = 4,
                    originalDueDate = 10L,
                    transferId = "auto-1"
                )
            )
            payments.insertPayment(
                Payment(
                    vehicleId = vehicleId,
                    type = PaymentType.PAYMENT,
                    amount = 40.0,
                    date = 11L,
                    recurringId = 4,
                    originalDueDate = 11L,
                    transferId = "auto-2"
                )
            )
            try {
                payments.insertPayment(
                    Payment(
                        vehicleId = vehicleId,
                        type = PaymentType.PAYMENT,
                        amount = 40.0,
                        date = 99L,
                        recurringId = 4,
                        originalDueDate = 10L,
                        transferId = "auto-1-again"
                    )
                )
                fail("Expected a duplicate occurrence to be rejected")
            } catch (error: Throwable) {
                assertTrue(error is SQLiteConstraintException || error.cause is SQLiteConstraintException)
            }
            assertEquals(4, payments.getPaymentsForVehicle(vehicleId).size)
        } finally {
            db.close()
        }
    }

    @Test
    fun findDueSchedulesIncludesEveryVehicleThroughTodayAndSkipsInactive() = runBlocking {
        val db = newDb()
        try {
            val payments = db.paymentDao()
            val vehicles = db.vehicleDao()
            val visible = vehicles.insertVehicle(Vehicle(make = "Toyota", model = "Camry", year = 2021)).toInt()
            val hidden = vehicles.insertVehicle(
                Vehicle(make = "Subaru", model = "Outback", year = 2018, paymentsHidden = true)
            ).toInt()
            val dueVisible = payments.insertSchedule(
                schedule(visible, nextDueDate = 100L, transferId = "due-visible")
            ).toInt()
            val dueHidden = payments.insertSchedule(
                schedule(hidden, nextDueDate = 100L, transferId = "due-hidden")
            ).toInt()
            payments.insertSchedule(schedule(visible, nextDueDate = 250L, transferId = "future"))
            val stopped = payments.insertSchedule(
                schedule(visible, nextDueDate = 50L, transferId = "stopped")
            ).toInt()
            payments.stopSchedule(stopped)

            val due = payments.findDueSchedules(200L).map { it.id }.toSet()
            assertEquals(setOf(dueVisible, dueHidden), due)
            assertFalse(payments.getScheduleById(stopped)!!.active)
        } finally {
            db.close()
        }
    }

    private fun newDb() = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        AppDatabase::class.java
    ).allowMainThreadQueries().build()

    private fun manual(vehicleId: Int, amount: Double, date: Long, transferId: String) = Payment(
        vehicleId = vehicleId,
        type = PaymentType.PAYMENT,
        amount = amount,
        date = date,
        transferId = transferId
    )

    private fun schedule(vehicleId: Int, nextDueDate: Long = 1L, transferId: String) = RecurringPayment(
        vehicleId = vehicleId,
        type = RecurringPaymentType.PAYMENT,
        amount = 10.0,
        frequency = RecurringFrequency.MONTHLY,
        dayOfMonth = 1,
        startDate = nextDueDate,
        nextDueDate = nextDueDate,
        transferId = transferId
    )
}
