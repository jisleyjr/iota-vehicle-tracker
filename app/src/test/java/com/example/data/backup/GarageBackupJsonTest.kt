package com.example.data.backup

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
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GarageBackupJsonTest {

    @Test
    fun roundTripPreservesAllSixTablesIncludingNullableFieldsAndEnums() {
        val original = sampleBackup()
        val json = GarageBackupJson.write(original)
        val parsed = GarageBackupJson.parse(json)
        assertTrue(parsed is GarageBackupParseResult.Ok)
        val restored = (parsed as GarageBackupParseResult.Ok).backup

        assertEquals(1, restored.formatVersion)
        assertEquals(6, restored.dbSchemaVersion)
        assertEquals(original.exportedAt, restored.exportedAt)
        assertEquals(original.appVersion, restored.appVersion)
        assertEquals(original.vehicles, restored.vehicles)
        assertEquals(original.tireSets, restored.tireSets)
        assertEquals(original.fillUps, restored.fillUps)
        assertEquals(original.maintenance, restored.maintenance)
        assertEquals(original.recurringPayments, restored.recurringPayments)
        assertEquals(original.payments, restored.payments)

        val hidden = restored.vehicles.single { it.id == 2 }
        assertTrue(hidden.paymentsHidden)
        assertNull(restored.tireSets.single { it.id == 11 }.brand)
        assertNull(restored.fillUps.single { it.id == 21 }.odometer)
        assertEquals(MaintenanceType.TIRE_SWAP, restored.maintenance.single { it.id == 31 }.type)
        assertEquals(10, restored.maintenance.single { it.id == 31 }.tireSetId)
        assertNull(restored.maintenance.single { it.id == 32 }.hours)
        assertNull(restored.maintenance.single { it.id == 32 }.description)
        assertEquals("sched-transfer", restored.recurringPayments.single().transferId)
        assertEquals(40, restored.payments.single { it.id == 51 }.recurringId)
        assertEquals("pay-transfer", restored.payments.single { it.id == 50 }.transferId)
        assertNull(restored.payments.single { it.id == 50 }.recurringId)
    }

    @Test
    fun suggestedFileNameUsesBackupDate() {
        assertEquals(
            "vehicle-tracker-backup-2026-12-24.json",
            GarageBackupJson.suggestedFileName(exportedAt = 1_798_070_400_000L)
        )
    }

    @Test
    fun rejectsCorruptJson() {
        val result = GarageBackupJson.parse("{not json")
        assertTrue(result is GarageBackupParseResult.Error)
        assertTrue((result as GarageBackupParseResult.Error).message.contains("valid", ignoreCase = true))
    }

    @Test
    fun rejectsUnsupportedFormatVersion() {
        val json = JSONObject(GarageBackupJson.write(sampleBackup()))
            .put("formatVersion", 99)
            .toString()
        val result = GarageBackupJson.parse(json)
        assertTrue(result is GarageBackupParseResult.Error)
        assertTrue((result as GarageBackupParseResult.Error).message.contains("format", ignoreCase = true))
    }

    @Test
    fun rejectsBadEnums() {
        val root = JSONObject(GarageBackupJson.write(sampleBackup()))
        root.getJSONArray("payments").getJSONObject(0).put("type", "NOT_A_TYPE")
        val result = GarageBackupJson.parse(root.toString())
        assertTrue(result is GarageBackupParseResult.Error)
        assertTrue((result as GarageBackupParseResult.Error).message.contains("type", ignoreCase = true))
    }

    @Test
    fun rejectsBrokenVehicleForeignKey() {
        val root = JSONObject(GarageBackupJson.write(sampleBackup()))
        root.getJSONArray("fillUps").getJSONObject(0).put("vehicleId", 999)
        val result = GarageBackupJson.parse(root.toString())
        assertTrue(result is GarageBackupParseResult.Error)
        assertTrue((result as GarageBackupParseResult.Error).message.contains("vehicle", ignoreCase = true))
    }

    @Test
    fun rejectsBrokenTireSetAndRecurringForeignKeys() {
        val tireRoot = JSONObject(GarageBackupJson.write(sampleBackup()))
        tireRoot.getJSONArray("maintenance").getJSONObject(0).put("tireSetId", 404)
        val tireResult = GarageBackupJson.parse(tireRoot.toString())
        assertTrue(tireResult is GarageBackupParseResult.Error)
        assertTrue((tireResult as GarageBackupParseResult.Error).message.contains("tire", ignoreCase = true))

        val recurringRoot = JSONObject(GarageBackupJson.write(sampleBackup()))
        recurringRoot.getJSONArray("payments").getJSONObject(1).put("recurringId", 404)
        val recurringResult = GarageBackupJson.parse(recurringRoot.toString())
        assertTrue(recurringResult is GarageBackupParseResult.Error)
        assertTrue(
            (recurringResult as GarageBackupParseResult.Error).message.contains("schedule", ignoreCase = true) ||
                recurringResult.message.contains("recurring", ignoreCase = true)
        )
    }

    @Test
    fun rejectsDuplicateTransferIdsAndOccurrencePairs() {
        val transferRoot = JSONObject(GarageBackupJson.write(sampleBackup()))
        transferRoot.getJSONArray("payments").getJSONObject(1).put("transferId", "pay-transfer")
        val transferResult = GarageBackupJson.parse(transferRoot.toString())
        assertTrue(transferResult is GarageBackupParseResult.Error)
        assertTrue((transferResult as GarageBackupParseResult.Error).message.contains("transfer", ignoreCase = true))

        val occurrenceRoot = JSONObject(GarageBackupJson.write(sampleBackup()))
        val payments = occurrenceRoot.getJSONArray("payments")
        val duplicate = JSONObject(payments.getJSONObject(1).toString())
            .put("id", 99)
            .put("transferId", "another-transfer")
        payments.put(duplicate)
        val occurrenceResult = GarageBackupJson.parse(occurrenceRoot.toString())
        assertTrue(occurrenceResult is GarageBackupParseResult.Error)
        assertTrue(
            (occurrenceResult as GarageBackupParseResult.Error).message.contains("due", ignoreCase = true) ||
                occurrenceResult.message.contains("occurrence", ignoreCase = true)
        )
    }

    private fun sampleBackup() = GarageBackup(
        formatVersion = 1,
        dbSchemaVersion = 6,
        exportedAt = 1_798_070_400_000L,
        appVersion = "1.0",
        vehicles = listOf(
            Vehicle(id = 1, make = "Toyota", model = "Camry", year = 2021, licensePlate = "CAM4219"),
            Vehicle(
                id = 2,
                make = "Subaru",
                model = "Outback",
                year = 2018,
                licensePlate = "8FKR392",
                paymentsHidden = true
            )
        ),
        tireSets = listOf(
            TireSet(
                id = 10,
                vehicleId = 1,
                name = "Summer",
                brand = "Michelin",
                size = "225/45R18",
                purchaseDate = 1_743_552_000_000L
            ),
            TireSet(id = 11, vehicleId = 1, name = "Spare", brand = null, size = null, purchaseDate = null)
        ),
        fillUps = listOf(
            FillUp(
                id = 20,
                vehicleId = 1,
                tripMiles = 312.0,
                gallons = 9.4,
                pricePerGallon = 3.49,
                odometer = 84210.0,
                date = 1_756_771_200_000L
            ),
            FillUp(
                id = 21,
                vehicleId = 1,
                tripMiles = 100.0,
                gallons = 4.0,
                pricePerGallon = 3.10,
                odometer = null,
                date = 1_756_857_600_000L
            )
        ),
        maintenance = listOf(
            Maintenance(
                id = 31,
                vehicleId = 1,
                title = "Mounted summer tires",
                cost = 0.0,
                odometer = 70000.0,
                date = 1_743_465_600_000L,
                hours = 0.5,
                type = MaintenanceType.TIRE_SWAP,
                description = "After winter storage",
                tireSetId = 10
            ),
            Maintenance(
                id = 32,
                vehicleId = 1,
                title = "Oil change",
                cost = 64.5,
                odometer = 83000.0,
                date = 1_752_278_400_000L,
                hours = null,
                type = MaintenanceType.OIL_CHANGE,
                description = null,
                tireSetId = null
            )
        ),
        recurringPayments = listOf(
            RecurringPayment(
                id = 40,
                vehicleId = 1,
                type = RecurringPaymentType.INSURANCE,
                amount = 125.0,
                frequency = RecurringFrequency.MONTHLY,
                dayOfMonth = 1,
                startDate = 1_748_736_000_000L,
                nextDueDate = 1_764_547_200_000L,
                active = true,
                note = "Full coverage",
                transferId = "sched-transfer"
            )
        ),
        payments = listOf(
            Payment(
                id = 50,
                vehicleId = 1,
                type = PaymentType.DOWN_PAYMENT,
                amount = 3000.0,
                date = 1_736_899_200_000L,
                note = "Dealer",
                recurringId = null,
                originalDueDate = null,
                transferId = "pay-transfer"
            ),
            Payment(
                id = 51,
                vehicleId = 1,
                type = PaymentType.INSURANCE,
                amount = 125.0,
                date = 1_761_955_200_000L,
                note = "Full coverage",
                recurringId = 40,
                originalDueDate = 1_761_955_200_000L,
                transferId = "ins-transfer"
            )
        )
    )
}
