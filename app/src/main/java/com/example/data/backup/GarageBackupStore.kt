package com.example.data.backup

import androidx.room.withTransaction
import com.example.data.db.AppDatabase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class GarageBackupStore(private val database: AppDatabase) {
    private val backupDao = database.backupDao()

    fun observeCounts(): Flow<GarageBackupCounts> {
        val core = combine(
            backupDao.observeVehicleCount(),
            backupDao.observeFillUpCount(),
            backupDao.observeMaintenanceCount(),
            backupDao.observePaymentCount()
        ) { vehicles, fillUps, serviceLogs, payments ->
            GarageBackupCounts(
                vehicles = vehicles,
                fillUps = fillUps,
                serviceLogs = serviceLogs,
                payments = payments
            )
        }
        return combine(
            core,
            backupDao.observeTireSetCount(),
            backupDao.observeScheduleCount()
        ) { counts, tireSets, schedules ->
            counts.copy(tireSets = tireSets, schedules = schedules)
        }
    }

    suspend fun snapshot(appVersion: String, exportedAt: Long): GarageBackup {
        return GarageBackup(
            formatVersion = GarageBackupJson.FORMAT_VERSION,
            dbSchemaVersion = GarageBackupJson.SCHEMA_VERSION,
            exportedAt = exportedAt,
            appVersion = appVersion,
            vehicles = backupDao.vehicles(),
            tireSets = backupDao.tireSets(),
            fillUps = backupDao.fillUps(),
            maintenance = backupDao.maintenance(),
            recurringPayments = backupDao.recurringPayments(),
            payments = backupDao.payments()
        )
    }

    suspend fun restoreJson(text: String): Result<GarageBackup> {
        return when (val parsed = GarageBackupJson.parse(text)) {
            is GarageBackupParseResult.Error -> Result.failure(IllegalArgumentException(parsed.message))
            is GarageBackupParseResult.Ok -> {
                restore(parsed.backup)
                Result.success(parsed.backup)
            }
        }
    }

    suspend fun restore(backup: GarageBackup) {
        database.withTransaction {
            backupDao.deleteAllPayments()
            backupDao.deleteAllSchedules()
            backupDao.deleteAllMaintenance()
            backupDao.deleteAllFillUps()
            backupDao.deleteAllTireSets()
            backupDao.deleteAllVehicles()

            if (backup.vehicles.isNotEmpty()) backupDao.insertVehicles(backup.vehicles)
            if (backup.tireSets.isNotEmpty()) backupDao.insertTireSets(backup.tireSets)
            if (backup.fillUps.isNotEmpty()) backupDao.insertFillUps(backup.fillUps)
            if (backup.maintenance.isNotEmpty()) backupDao.insertMaintenance(backup.maintenance)
            if (backup.recurringPayments.isNotEmpty()) backupDao.insertSchedules(backup.recurringPayments)
            if (backup.payments.isNotEmpty()) backupDao.insertPayments(backup.payments)

            resetSqliteSequences()
        }
    }

    private fun resetSqliteSequences() {
        val sqlite = database.openHelper.writableDatabase
        try {
            sqlite.execSQL("DELETE FROM sqlite_sequence")
        } catch (_: Exception) {
            // sqlite_sequence is created on the first AUTOINCREMENT insert.
        }
        fun bump(table: String, maxId: Int?) {
            if (maxId != null && maxId > 0) {
                sqlite.execSQL(
                    "INSERT INTO sqlite_sequence(name, seq) VALUES (?, ?)",
                    arrayOf<Any>(table, maxId)
                )
            }
        }
        bump("vehicles", backupMaxId("vehicles"))
        bump("tire_sets", backupMaxId("tire_sets"))
        bump("fill_ups", backupMaxId("fill_ups"))
        bump("maintenance", backupMaxId("maintenance"))
        bump("recurring_payments", backupMaxId("recurring_payments"))
        bump("payments", backupMaxId("payments"))
    }

    private fun backupMaxId(table: String): Int? {
        database.openHelper.writableDatabase.query("SELECT MAX(id) FROM $table").use { cursor ->
            if (!cursor.moveToFirst() || cursor.isNull(0)) return null
            return cursor.getInt(0)
        }
    }
}
