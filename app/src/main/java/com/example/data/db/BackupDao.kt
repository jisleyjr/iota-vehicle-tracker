package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.FillUp
import com.example.data.model.Maintenance
import com.example.data.model.Payment
import com.example.data.model.RecurringPayment
import com.example.data.model.TireSet
import com.example.data.model.Vehicle
import kotlinx.coroutines.flow.Flow

@Dao
interface BackupDao {
    @Query("SELECT * FROM vehicles ORDER BY id ASC")
    suspend fun vehicles(): List<Vehicle>

    @Query("SELECT * FROM tire_sets ORDER BY id ASC")
    suspend fun tireSets(): List<TireSet>

    @Query("SELECT * FROM fill_ups ORDER BY id ASC")
    suspend fun fillUps(): List<FillUp>

    @Query("SELECT * FROM maintenance ORDER BY id ASC")
    suspend fun maintenance(): List<Maintenance>

    @Query("SELECT * FROM recurring_payments ORDER BY id ASC")
    suspend fun recurringPayments(): List<RecurringPayment>

    @Query("SELECT * FROM payments ORDER BY id ASC")
    suspend fun payments(): List<Payment>

    @Query("SELECT COUNT(*) FROM vehicles")
    fun observeVehicleCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tire_sets")
    fun observeTireSetCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM fill_ups")
    fun observeFillUpCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM maintenance")
    fun observeMaintenanceCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM recurring_payments")
    fun observeScheduleCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM payments")
    fun observePaymentCount(): Flow<Int>

    @Query("DELETE FROM payments")
    suspend fun deleteAllPayments()

    @Query("DELETE FROM recurring_payments")
    suspend fun deleteAllSchedules()

    @Query("DELETE FROM maintenance")
    suspend fun deleteAllMaintenance()

    @Query("DELETE FROM fill_ups")
    suspend fun deleteAllFillUps()

    @Query("DELETE FROM tire_sets")
    suspend fun deleteAllTireSets()

    @Query("DELETE FROM vehicles")
    suspend fun deleteAllVehicles()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertVehicles(vehicles: List<Vehicle>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTireSets(tireSets: List<TireSet>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertFillUps(fillUps: List<FillUp>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMaintenance(records: List<Maintenance>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSchedules(schedules: List<RecurringPayment>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPayments(payments: List<Payment>)
}
