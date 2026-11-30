package com.example.data.db

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.MaintenanceType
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
class PaymentMigrationTest {

    @Test
    fun migrationFrom5To6KeepsGarageDataAndEnforcesPaymentRules() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-5-to-6"
        context.deleteDatabase(name)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        createVersion5Tables(db)
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        val sqlite = helper.writableDatabase
        assertEquals(5, sqlite.version)
        sqlite.execSQL(
            "INSERT INTO vehicles (id, make, model, year, licensePlate) VALUES (?, ?, ?, ?, ?)",
            arrayOf<Any?>(1, "Toyota", "Camry", 2021, "CAM4219")
        )
        sqlite.execSQL(
            "INSERT INTO fill_ups (id, vehicleId, tripMiles, gallons, pricePerGallon, odometer, date) VALUES (?, ?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(7, 1, 312.0, 9.4, 3.49, 84210.0, 1_700_000_000_000L)
        )
        sqlite.execSQL(
            "INSERT INTO fill_ups (id, vehicleId, tripMiles, gallons, pricePerGallon, odometer, date) VALUES (?, ?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(8, 1, 265.0, 8.2, 3.48, null, 1_700_100_000_000L)
        )
        sqlite.execSQL(
            "INSERT INTO tire_sets (id, vehicleId, name, brand, size, purchaseDate) VALUES (?, ?, ?, ?, ?, ?)",
            arrayOf<Any?>(3, 1, "Summer", "Michelin", "225/45R18", 1_690_000_000_000L)
        )
        sqlite.execSQL(
            """
            INSERT INTO maintenance (
                id, vehicleId, title, cost, odometer, date, hours, type, description, tireSetId
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent(),
            arrayOf<Any?>(11, 1, "Mounted summer tires", 40.0, 85100.0, 1_699_500_000_000L, 1.5, "TIRE_SWAP", "Shop", 3)
        )
        sqlite.close()
        helper.close()

        val database = AppDatabase.builder(context, name).allowMainThreadQueries().build()
        try {
            val vehicles = database.vehicleDao()
            val payments = database.paymentDao()
            val camry = vehicles.getVehicleSnapshot().single()
            assertEquals("Toyota", camry.make)
            assertEquals("Camry", camry.model)
            assertEquals(2021, camry.year)
            assertEquals("CAM4219", camry.licensePlate)
            assertFalse(camry.paymentsHidden)

            val fillUps = vehicles.getFillUpSnapshot(1)
            assertEquals(312.0, fillUps.single { it.id == 7 }.tripMiles, 0.001)
            assertEquals(84210.0, fillUps.single { it.id == 7 }.odometer!!, 0.001)
            assertEquals(null, fillUps.single { it.id == 8 }.odometer)

            val tire = vehicles.getTireSetSnapshot(1).single()
            assertEquals("Summer", tire.name)
            assertEquals("Michelin", tire.brand)
            val service = vehicles.getMaintenanceSnapshot(1).single()
            assertEquals(MaintenanceType.TIRE_SWAP, service.type)
            assertEquals("Mounted summer tires", service.title)
            assertEquals(40.0, service.cost, 0.001)
            assertEquals(85100.0, service.odometer, 0.001)
            assertEquals(3, service.tireSetId)
            assertEquals("Shop", service.description)

            assertTrue(payments.getPaymentsForVehicle(1).isEmpty())
            assertTrue(payments.getSchedulesForVehicle(1).isEmpty())

            val otherId = vehicles.insertVehicle(
                Vehicle(make = "Subaru", model = "Outback", year = 2018, licensePlate = "8FKR392")
            ).toInt()
            assertFalse(vehicles.getVehicleById(otherId)!!.paymentsHidden)

            val camryScheduleId = payments.insertSchedule(
                RecurringPayment(
                    vehicleId = 1,
                    type = RecurringPaymentType.INSURANCE,
                    amount = 25.0,
                    frequency = RecurringFrequency.MONTHLY,
                    dayOfMonth = 1,
                    startDate = 10L,
                    nextDueDate = 10L,
                    transferId = "schedule-camry"
                )
            ).toInt()
            payments.insertPayment(
                Payment(
                    vehicleId = 1,
                    type = PaymentType.PAYMENT,
                    amount = 100.0,
                    date = 20L,
                    recurringId = camryScheduleId,
                    originalDueDate = 20L,
                    transferId = "pay-camry"
                )
            )
            payments.insertPayment(
                Payment(
                    vehicleId = otherId,
                    type = PaymentType.PAYMENT,
                    amount = 7.0,
                    date = 30L,
                    transferId = "pay-outback"
                )
            )

            assertEquals(listOf(100.0), payments.observePayments(1).first().map { it.amount })
            assertEquals(listOf(7.0), payments.getPaymentsForVehicle(otherId).map { it.amount })
            assertEquals(100.0, payments.sumAmounts(1), 0.0)
            assertEquals(7.0, payments.sumAmounts(otherId), 0.0)

            try {
                payments.insertPayment(
                    Payment(
                        vehicleId = 1,
                        type = PaymentType.PAYMENT,
                        amount = 100.0,
                        date = 99L,
                        recurringId = camryScheduleId,
                        originalDueDate = 20L,
                        transferId = "pay-camry-duplicate-occurrence"
                    )
                )
                fail("Expected the occurrence unique index to reject a duplicate")
            } catch (error: Throwable) {
                assertTrue(hasConstraint(error))
            }

            payments.insertPayment(
                Payment(vehicleId = 1, type = PaymentType.OTHER, amount = 1.0, date = 1L, transferId = "manual-a")
            )
            payments.insertPayment(
                Payment(vehicleId = 1, type = PaymentType.OTHER, amount = 2.0, date = 1L, transferId = "manual-b")
            )

            vehicles.deleteVehicle(camry)
            assertTrue(payments.getPaymentsForVehicle(1).isEmpty())
            assertTrue(payments.getSchedulesForVehicle(1).isEmpty())
            assertEquals(1, payments.getPaymentsForVehicle(otherId).size)
            assertEquals("Subaru", vehicles.getVehicleSnapshot().single().make)
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }

    private fun hasConstraint(error: Throwable): Boolean {
        var current: Throwable? = error
        while (current != null) {
            if (current is SQLiteConstraintException) return true
            current = current.cause
        }
        return false
    }

    private fun createVersion5Tables(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `vehicles` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `make` TEXT NOT NULL, `model` TEXT NOT NULL, `year` INTEGER NOT NULL, `licensePlate` TEXT NOT NULL)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `fill_ups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `tripMiles` REAL NOT NULL, `gallons` REAL NOT NULL, `pricePerGallon` REAL NOT NULL, `odometer` REAL, `date` INTEGER NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_fill_ups_vehicleId` ON `fill_ups` (`vehicleId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `maintenance` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `title` TEXT NOT NULL, `cost` REAL NOT NULL, `odometer` REAL NOT NULL, `date` INTEGER NOT NULL, `hours` REAL, `type` TEXT NOT NULL, `description` TEXT, `tireSetId` INTEGER, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_maintenance_vehicleId` ON `maintenance` (`vehicleId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_maintenance_tireSetId` ON `maintenance` (`tireSetId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `tire_sets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `name` TEXT NOT NULL, `brand` TEXT, `size` TEXT, `purchaseDate` INTEGER, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_tire_sets_vehicleId` ON `tire_sets` (`vehicleId`)")
    }
}
