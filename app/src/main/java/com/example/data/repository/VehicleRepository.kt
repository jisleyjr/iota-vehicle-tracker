package com.example.data.repository

import com.example.data.csv.ServiceImport
import com.example.data.db.AppDatabase
import com.example.data.db.PaymentDao
import com.example.data.db.VehicleDao
import com.example.data.model.FillUp
import com.example.data.model.Maintenance
import com.example.data.model.Payment
import com.example.data.model.RecurringPayment
import com.example.data.model.TireSet
import com.example.data.model.Vehicle
import com.example.data.payments.RecurringPaymentGenerator
import java.util.TimeZone
import kotlinx.coroutines.flow.Flow

class VehicleRepository(
    private val vehicleDao: VehicleDao,
    private val paymentDao: PaymentDao,
    private val recurringPayments: RecurringPaymentGenerator
) {
    suspend fun previewServiceImport(id: Int, text: String): ServiceImport {
        val vehicle = requireNotNull(vehicleDao.getVehicleById(id)) { "Destination vehicle was deleted" }
        return com.example.data.csv.ServiceImportParser.parse(text, vehicle,
            vehicleDao.getMaintenanceSnapshot(id), vehicleDao.getTireSetSnapshot(id))
    }

    suspend fun commitServiceImport(preview: ServiceImport) = vehicleDao.commitServiceImport(preview)

    val allVehicles: Flow<List<Vehicle>> = vehicleDao.getAllVehicles()

    suspend fun getVehicleById(vehicleId: Int): Vehicle? {
        return vehicleDao.getVehicleById(vehicleId)
    }

    suspend fun insertVehicle(vehicle: Vehicle): Long {
        return vehicleDao.insertVehicle(vehicle)
    }

    suspend fun deleteVehicle(vehicle: Vehicle) {
        vehicleDao.deleteVehicle(vehicle)
    }

    fun getFillUpsForVehicle(vehicleId: Int): Flow<List<FillUp>> {
        return vehicleDao.getFillUpsForVehicle(vehicleId)
    }

    suspend fun getFillUpSnapshot(vehicleId: Int): List<FillUp> {
        return vehicleDao.getFillUpSnapshot(vehicleId)
    }

    suspend fun insertFillUp(fillUp: FillUp): Long {
        return vehicleDao.insertFillUp(fillUp)
    }

    suspend fun updateFillUp(fillUp: FillUp) {
        vehicleDao.updateFillUp(fillUp)
    }

    suspend fun deleteFillUp(fillUp: FillUp) {
        vehicleDao.deleteFillUp(fillUp)
    }

    fun getMaintenanceForVehicle(vehicleId: Int): Flow<List<Maintenance>> {
        return vehicleDao.getMaintenanceForVehicle(vehicleId)
    }

    suspend fun insertMaintenance(maintenance: Maintenance): Long {
        return vehicleDao.insertMaintenance(maintenance)
    }

    suspend fun updateMaintenance(maintenance: Maintenance) {
        vehicleDao.updateMaintenance(maintenance)
    }

    suspend fun deleteMaintenance(maintenance: Maintenance) {
        vehicleDao.deleteMaintenance(maintenance)
    }

    suspend fun countTireSetReferences(tireSetId: Int): Int {
        return vehicleDao.countTireSetReferences(tireSetId)
    }

    fun getTireSetsForVehicle(vehicleId: Int): Flow<List<TireSet>> {
        return vehicleDao.getTireSetsForVehicle(vehicleId)
    }

    suspend fun insertTireSet(tireSet: TireSet): Long {
        return vehicleDao.insertTireSet(tireSet)
    }

    suspend fun updateTireSet(tireSet: TireSet) {
        vehicleDao.updateTireSet(tireSet)
    }

    suspend fun deleteTireSet(tireSet: TireSet) {
        vehicleDao.deleteTireSet(tireSet)
    }

    suspend fun setPaymentsHidden(vehicleId: Int, hidden: Boolean) {
        val vehicle = vehicleDao.getVehicleById(vehicleId) ?: return
        vehicleDao.updateVehicle(vehicle.copy(paymentsHidden = hidden))
    }

    suspend fun hidePayments(vehicleId: Int, stopSchedules: Boolean) {
        if (stopSchedules) {
            paymentDao.stopActiveSchedulesForVehicle(vehicleId)
        }
        setPaymentsHidden(vehicleId, true)
    }

    fun observePayments(vehicleId: Int): Flow<List<Payment>> = paymentDao.observePayments(vehicleId)

    suspend fun getPaymentsForVehicle(vehicleId: Int): List<Payment> =
        paymentDao.getPaymentsForVehicle(vehicleId)

    suspend fun insertPayment(payment: Payment): Long = paymentDao.insertPayment(payment)

    suspend fun updatePayment(payment: Payment) {
        val existing = paymentDao.getPaymentById(payment.id)
            ?: error("Payment ${payment.id} was deleted")
        paymentDao.updatePayment(
            payment.copy(
                vehicleId = existing.vehicleId,
                recurringId = existing.recurringId,
                originalDueDate = existing.originalDueDate,
                transferId = existing.transferId
            )
        )
    }

    suspend fun deletePayment(payment: Payment) {
        paymentDao.deletePayment(payment)
    }

    suspend fun sumPayments(vehicleId: Int): Double = paymentDao.sumAmounts(vehicleId)

    fun observeRecurringPayments(vehicleId: Int): Flow<List<RecurringPayment>> =
        paymentDao.observeSchedules(vehicleId)

    suspend fun getRecurringPaymentsForVehicle(vehicleId: Int): List<RecurringPayment> =
        paymentDao.getSchedulesForVehicle(vehicleId)

    suspend fun insertRecurringPayment(
        schedule: RecurringPayment,
        todayMillis: Long = System.currentTimeMillis()
    ): Long {
        val id = paymentDao.insertSchedule(schedule)
        recurringPayments.catchUp(todayMillis)
        return id
    }

    suspend fun updateRecurringPayment(
        schedule: RecurringPayment,
        todayMillis: Long = System.currentTimeMillis()
    ) {
        val existing = paymentDao.getScheduleById(schedule.id)
            ?: error("Schedule ${schedule.id} was deleted")
        paymentDao.updateSchedule(
            schedule.copy(
                vehicleId = existing.vehicleId,
                transferId = existing.transferId,
                startDate = existing.startDate,
                nextDueDate = existing.nextDueDate
            )
        )
        recurringPayments.catchUp(todayMillis)
    }

    suspend fun stopRecurringPayment(scheduleId: Int) {
        paymentDao.stopSchedule(scheduleId)
    }

    suspend fun catchUpRecurringPayments(todayMillis: Long = System.currentTimeMillis()) {
        recurringPayments.catchUp(todayMillis)
    }

    companion object {
        fun create(
            database: AppDatabase,
            zone: TimeZone = TimeZone.getDefault()
        ): VehicleRepository {
            return VehicleRepository(
                vehicleDao = database.vehicleDao(),
                paymentDao = database.paymentDao(),
                recurringPayments = RecurringPaymentGenerator(database, zone)
            )
        }
    }
}
