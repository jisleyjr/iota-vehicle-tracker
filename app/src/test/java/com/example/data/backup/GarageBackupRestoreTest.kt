package com.example.data.backup

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AppDatabase
import com.example.data.model.FillUp
import com.example.data.model.Maintenance
import com.example.data.model.MaintenanceType
import com.example.data.model.Payment
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import com.example.data.model.TireSet
import com.example.data.model.Vehicle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GarageBackupRestoreTest {

    @Test
    fun snapshotAndRestoreRoundTripKeepsIdsAndForeignKeys() = runBlocking {
        val source = newDb()
        val destination = newDb()
        try {
            seedFullGarage(source)
            val store = GarageBackupStore(source)
            val snapshot = store.snapshot(appVersion = "1.0", exportedAt = 1_798_070_400_000L)
            val json = GarageBackupJson.write(snapshot)
            val parsed = GarageBackupJson.parse(json) as GarageBackupParseResult.Ok

            seedReplacementGarage(destination)
            GarageBackupStore(destination).restore(parsed.backup)

            val restored = GarageBackupStore(destination).snapshot("1.0", 1L)
            assertEquals(snapshot.vehicles, restored.vehicles)
            assertEquals(snapshot.tireSets, restored.tireSets)
            assertEquals(snapshot.fillUps, restored.fillUps)
            assertEquals(snapshot.maintenance, restored.maintenance)
            assertEquals(snapshot.recurringPayments, restored.recurringPayments)
            assertEquals(snapshot.payments, restored.payments)

            val vehicles = destination.vehicleDao()
            val payments = destination.paymentDao()
            val camry = vehicles.getVehicleById(7)!!
            assertEquals("Camry", camry.model)
            assertEquals(1, vehicles.getFillUpSnapshot(7).size)
            assertEquals(8, vehicles.getTireSetSnapshot(7).single().id)
            assertEquals(8, vehicles.getMaintenanceSnapshot(7).single { it.id == 10 }.tireSetId)
            assertEquals(12, payments.getPaymentsForVehicle(7).single { it.id == 14 }.recurringId)
            assertEquals("sched-7", payments.getScheduleById(12)!!.transferId)

            val nextVehicleId = vehicles.insertVehicle(
                Vehicle(make = "Honda", model = "Civic", year = 2016)
            ).toInt()
            assertTrue(nextVehicleId > 7)
        } finally {
            source.close()
            destination.close()
        }
    }

    @Test
    fun invalidBackupsLeaveExistingRowsUntouched() = runBlocking {
        val db = newDb()
        try {
            seedReplacementGarage(db)
            val before = GarageBackupStore(db).snapshot("1.0", 1L)
            val store = GarageBackupStore(db)

            val corrupt = store.restoreJson("{nope")
            assertTrue(corrupt.isFailure)
            assertEquals(before.vehicles, store.snapshot("1.0", 1L).vehicles)

            val unsupported = GarageBackupJson.write(before).replace("\"formatVersion\":1", "\"formatVersion\":9")
                .replace("\"formatVersion\": 1", "\"formatVersion\": 9")
            assertTrue(store.restoreJson(unsupported).isFailure)
            assertEquals(before.fillUps, store.snapshot("1.0", 1L).fillUps)

            val badEnum = GarageBackupJson.write(
                before.copy(
                    payments = before.payments.map { it.copy(type = PaymentType.OTHER) }
                )
            ).replace("OTHER", "NOT_A_TYPE")
            assertTrue(store.restoreJson(badEnum).isFailure)
            assertEquals(before.payments, store.snapshot("1.0", 1L).payments)

            val brokenFk = GarageBackupJson.write(before).replace("\"vehicleId\":3", "\"vehicleId\":99")
                .replace("\"vehicleId\": 3", "\"vehicleId\": 99")
            assertTrue(store.restoreJson(brokenFk).isFailure)
            val after = store.snapshot("1.0", 1L)
            assertEquals(before.vehicles, after.vehicles)
            assertEquals(before.tireSets, after.tireSets)
            assertEquals(before.fillUps, after.fillUps)
            assertEquals(before.maintenance, after.maintenance)
            assertEquals(before.recurringPayments, after.recurringPayments)
            assertEquals(before.payments, after.payments)
        } finally {
            db.close()
        }
    }

    private suspend fun seedFullGarage(db: AppDatabase) {
        val vehicles = db.vehicleDao()
        val payments = db.paymentDao()
        vehicles.insertVehicle(
            Vehicle(id = 7, make = "Toyota", model = "Camry", year = 2021, licensePlate = "CAM4219")
        )
        vehicles.insertTireSet(
            TireSet(id = 8, vehicleId = 7, name = "Summer", brand = "Michelin", size = "225/45R18")
        )
        vehicles.insertFillUp(
            FillUp(
                id = 9,
                vehicleId = 7,
                tripMiles = 200.0,
                gallons = 8.0,
                pricePerGallon = 3.5,
                odometer = 1000.0,
                date = 100L
            )
        )
        vehicles.insertMaintenance(
            Maintenance(
                id = 10,
                vehicleId = 7,
                title = "Mounted summer tires",
                cost = 0.0,
                odometer = 900.0,
                date = 90L,
                type = MaintenanceType.TIRE_SWAP,
                tireSetId = 8
            )
        )
        payments.insertSchedule(
            RecurringPayment(
                id = 12,
                vehicleId = 7,
                type = RecurringPaymentType.PAYMENT,
                amount = 400.0,
                frequency = RecurringFrequency.MONTHLY,
                dayOfMonth = 1,
                startDate = 50L,
                nextDueDate = 150L,
                transferId = "sched-7"
            )
        )
        payments.insertPayment(
            Payment(
                id = 14,
                vehicleId = 7,
                type = PaymentType.PAYMENT,
                amount = 400.0,
                date = 50L,
                recurringId = 12,
                originalDueDate = 50L,
                transferId = "pay-7"
            )
        )
    }

    private suspend fun seedReplacementGarage(db: AppDatabase) {
        val vehicles = db.vehicleDao()
        val payments = db.paymentDao()
        vehicles.insertVehicle(
            Vehicle(id = 3, make = "Subaru", model = "Outback", year = 2018, paymentsHidden = true)
        )
        vehicles.insertFillUp(
            FillUp(
                id = 4,
                vehicleId = 3,
                tripMiles = 10.0,
                gallons = 1.0,
                pricePerGallon = 3.0,
                odometer = null,
                date = 1L
            )
        )
        payments.insertPayment(
            Payment(
                id = 5,
                vehicleId = 3,
                type = PaymentType.OTHER,
                amount = 9.0,
                date = 2L,
                transferId = "old-pay"
            )
        )
    }

    private fun newDb() = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext<Context>(),
        AppDatabase::class.java
    ).allowMainThreadQueries().build()
}
