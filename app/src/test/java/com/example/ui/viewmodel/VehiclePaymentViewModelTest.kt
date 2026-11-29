package com.example.ui.viewmodel

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.Maintenance
import com.example.data.model.MaintenanceType
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPaymentType
import com.example.data.model.Vehicle
import com.example.data.repository.VehicleRepository
import java.util.Calendar
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VehiclePaymentViewModelTest {
    private val zone: TimeZone = TimeZone.getTimeZone("UTC")

    @Test
    fun selectedVehicleExposesPaymentsSchedulesAndOwnershipCost() {
        val previousZone = TimeZone.getDefault()
        TimeZone.setDefault(zone)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val repository = VehicleRepository.create(db, zone)
        val vehicleId = runBlocking {
            db.vehicleDao().insertVehicle(
                Vehicle(make = "Toyota", model = "Camry", year = 2021, licensePlate = "CAM4219")
            ).toInt()
        }
        val viewModel = VehicleViewModel(repository)
        viewModel.selectVehicle(vehicleId)
        val jobs = listOf(
            CoroutineScope(Dispatchers.Main).launch { viewModel.payments.collect {} },
            CoroutineScope(Dispatchers.Main).launch { viewModel.recurringPayments.collect {} },
            CoroutineScope(Dispatchers.Main).launch { viewModel.ownershipCost.collect {} },
            CoroutineScope(Dispatchers.Main).launch { viewModel.fillUps.collect {} },
            CoroutineScope(Dispatchers.Main).launch { viewModel.maintenanceList.collect {} }
        )
        try {
            viewModel.addPayment(PaymentType.PAYMENT, 100.0, utc(2024, 3, 2), null)
            viewModel.addPayment(PaymentType.INSURANCE, 25.0, utc(2024, 3, 2), "policy")
            viewModel.addFillUp(400.0, 10.0, 3.0, 1000.0, utc(2024, 3, 1))
            viewModel.addMaintenance(
                Maintenance(
                    vehicleId = vehicleId,
                    type = MaintenanceType.REPAIR,
                    title = "Install",
                    cost = 5.0,
                    odometer = 1100.0,
                    date = utc(2024, 3, 1)
                )
            )
            awaitIdle {
                val cost = viewModel.ownershipCost.value
                cost.paidToDate == 125.0 && cost.totalCost == 160.0 && viewModel.payments.value.size == 2
            }

            val sameDay = viewModel.payments.value.filter { it.date == utc(2024, 3, 2) }
            assertEquals(sameDay.sortedByDescending { it.id }, sameDay)
            assertEquals(
                setOf(PaymentType.PAYMENT, PaymentType.INSURANCE),
                sameDay.map { it.type }.toSet()
            )
            val cost = viewModel.ownershipCost.value
            assertEquals(125.0, cost.paidToDate, 0.0)
            assertEquals(25.0, cost.insuranceTotal, 0.0)
            assertEquals(100.0, cost.paymentsExcludingInsurance, 0.0)
            assertEquals(160.0, cost.totalCost, 0.0)
            assertEquals(40.0, cost.centsPerMile!!, 0.0)

            val fillUp = viewModel.fillUps.value.single()
            viewModel.updateFillUp(fillUp, 400.0, 10.0, 3.0, 88000.0, fillUp.date)
            awaitIdle { viewModel.fillUps.value.single().odometer == 88000.0 }
            assertEquals(40.0, viewModel.ownershipCost.value.centsPerMile!!, 0.0)

            val today = Calendar.getInstance(zone)
            val start = utc(
                today.get(Calendar.YEAR),
                today.get(Calendar.MONTH) + 1,
                today.get(Calendar.DAY_OF_MONTH)
            )
            viewModel.addRecurringPayment(
                type = RecurringPaymentType.INSURANCE,
                amount = 25.0,
                frequency = RecurringFrequency.MONTHLY,
                dayOfMonth = today.get(Calendar.DAY_OF_MONTH),
                startDate = start,
                note = "Auto",
                todayMillis = start
            )
            awaitIdle { viewModel.payments.value.count { it.recurringId != null } == 1 }
            val generated = viewModel.payments.value.single { it.recurringId != null }
            assertEquals(PaymentType.INSURANCE, generated.type)
            assertEquals(start, generated.originalDueDate)
            assertEquals("Auto", generated.note)
            assertTrue(viewModel.recurringPayments.value.single().active)
            assertEquals(start, viewModel.recurringPayments.value.single().startDate)
        } finally {
            jobs.forEach { it.cancel() }
            ShadowLooper.idleMainLooper()
            db.close()
            TimeZone.setDefault(previousZone)
        }
    }

    private fun awaitIdle(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("Timed out waiting for payment state")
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
