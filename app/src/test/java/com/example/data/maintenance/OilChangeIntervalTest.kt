package com.example.data.maintenance

import com.example.data.model.Maintenance
import com.example.data.model.MaintenanceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OilChangeIntervalTest {

    @Test
    fun oneOilChangeHasNoMilesEvenAfterAnotherService() {
        val maintenance = listOf(
            oil(id = 1, odometer = 30000.0, date = 1),
            service(id = 2, type = MaintenanceType.REPAIR, odometer = 35000.0, date = 2)
        )

        assertTrue(oilChangeIntervalMiles(maintenance).isEmpty())
    }

    @Test
    fun twoOilChangesShowTheDifferenceOnTheEarlierOne() {
        val miles = oilChangeIntervalMiles(
            listOf(
                oil(id = 1, odometer = 30000.0, date = 1),
                oil(id = 2, odometer = 35000.0, date = 2)
            )
        )

        assertEquals(5000.0, miles[1]!!, 0.001)
        assertNull(miles[2])
    }

    @Test
    fun threeOilChangesIgnoreAnUnrelatedServiceBetweenThem() {
        val miles = oilChangeIntervalMiles(
            listOf(
                oil(id = 1, odometer = 20000.0, date = 1),
                service(id = 2, type = MaintenanceType.TIRE_ROTATION, odometer = 50000.0, date = 2),
                oil(id = 3, odometer = 26000.0, date = 3),
                oil(id = 4, odometer = 31000.0, date = 4)
            )
        )

        assertEquals(6000.0, miles[1]!!, 0.001)
        assertEquals(5000.0, miles[3]!!, 0.001)
        assertNull(miles[4])
        assertNull(miles[2])
    }

    @Test
    fun editingAReadingUpdatesTheAffectedIntervals() {
        val before = listOf(
            oil(id = 1, odometer = 30000.0, date = 1),
            oil(id = 2, odometer = 35000.0, date = 2),
            oil(id = 3, odometer = 42000.0, date = 3)
        )

        val original = oilChangeIntervalMiles(before)
        assertEquals(5000.0, original[1]!!, 0.001)
        assertEquals(7000.0, original[2]!!, 0.001)

        val edited = oilChangeIntervalMiles(
            before.map { record ->
                if (record.id == 2) record.copy(odometer = 36000.0) else record
            }
        )
        assertEquals(6000.0, edited[1]!!, 0.001)
        assertEquals(6000.0, edited[2]!!, 0.001)
        assertNull(edited[3])
    }

    @Test
    fun deletingTheLaterOilChangeRecalculatesFromTheRemainingRecords() {
        val records = listOf(
            oil(id = 1, odometer = 30000.0, date = 1),
            oil(id = 2, odometer = 35000.0, date = 2),
            oil(id = 3, odometer = 42000.0, date = 3)
        )

        val afterDelete = oilChangeIntervalMiles(records.filter { it.id != 3 })

        assertEquals(5000.0, afterDelete[1]!!, 0.001)
        assertNull(afterDelete[2])
        assertNull(afterDelete[3])
    }

    @Test
    fun eachVehicleUsesItsOwnOilChangeHistory() {
        val miles = oilChangeIntervalMiles(
            listOf(
                oil(id = 1, vehicleId = 1, odometer = 10000.0, date = 1),
                oil(id = 2, vehicleId = 2, odometer = 40000.0, date = 2),
                oil(id = 3, vehicleId = 1, odometer = 18000.0, date = 3),
                oil(id = 4, vehicleId = 2, odometer = 41000.0, date = 4)
            )
        )

        assertEquals(8000.0, miles[1]!!, 0.001)
        assertEquals(1000.0, miles[2]!!, 0.001)
        assertNull(miles[3])
        assertNull(miles[4])
    }

    @Test
    fun aLowerLaterReadingOmitsOnlyThatPair() {
        val onlyLower = oilChangeIntervalMiles(
            listOf(
                oil(id = 1, odometer = 35000.0, date = 1),
                oil(id = 2, odometer = 30000.0, date = 2)
            )
        )
        assertTrue(onlyLower.isEmpty())

        val withFollowing = oilChangeIntervalMiles(
            listOf(
                oil(id = 1, odometer = 40000.0, date = 1),
                oil(id = 2, odometer = 35000.0, date = 2),
                oil(id = 3, odometer = 50000.0, date = 3)
            )
        )
        assertNull(withFollowing[1])
        assertEquals(15000.0, withFollowing[2]!!, 0.001)
        assertNull(withFollowing[3])
    }

    @Test
    fun consecutiveOilChangesFollowDateThenOdometerThenRecordId() {
        val miles = oilChangeIntervalMiles(
            listOf(
                oil(id = 5, odometer = 30000.0, date = 10),
                oil(id = 4, odometer = 30000.0, date = 10),
                oil(id = 9, odometer = 28000.0, date = 10),
                oil(id = 1, odometer = 27000.0, date = 9)
            )
        )

        assertEquals(1000.0, miles[1]!!, 0.001)
        assertEquals(2000.0, miles[9]!!, 0.001)
        assertEquals(0.0, miles[4]!!, 0.001)
        assertNull(miles[5])
    }

    private fun oil(
        id: Int,
        odometer: Double,
        date: Long,
        vehicleId: Int = 1
    ) = service(id, MaintenanceType.OIL_CHANGE, odometer, date, vehicleId)

    private fun service(
        id: Int,
        type: MaintenanceType,
        odometer: Double,
        date: Long,
        vehicleId: Int = 1
    ) = Maintenance(
        id = id,
        vehicleId = vehicleId,
        type = type,
        title = type.label,
        cost = 40.0,
        odometer = odometer,
        date = date
    )
}
