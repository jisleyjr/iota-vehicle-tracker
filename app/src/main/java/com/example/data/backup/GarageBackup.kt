package com.example.data.backup

import com.example.data.model.FillUp
import com.example.data.model.Maintenance
import com.example.data.model.Payment
import com.example.data.model.RecurringPayment
import com.example.data.model.TireSet
import com.example.data.model.Vehicle

data class GarageBackup(
    val formatVersion: Int,
    val dbSchemaVersion: Int,
    val exportedAt: Long,
    val appVersion: String,
    val vehicles: List<Vehicle>,
    val tireSets: List<TireSet>,
    val fillUps: List<FillUp>,
    val maintenance: List<Maintenance>,
    val recurringPayments: List<RecurringPayment>,
    val payments: List<Payment>
) {
    val counts: GarageBackupCounts
        get() = GarageBackupCounts(
            vehicles = vehicles.size,
            fillUps = fillUps.size,
            serviceLogs = maintenance.size,
            payments = payments.size,
            tireSets = tireSets.size,
            schedules = recurringPayments.size
        )
}

data class GarageBackupCounts(
    val vehicles: Int = 0,
    val fillUps: Int = 0,
    val serviceLogs: Int = 0,
    val payments: Int = 0,
    val tireSets: Int = 0,
    val schedules: Int = 0
)

sealed class GarageBackupParseResult {
    data class Ok(val backup: GarageBackup) : GarageBackupParseResult()
    data class Error(val message: String) : GarageBackupParseResult()
}
