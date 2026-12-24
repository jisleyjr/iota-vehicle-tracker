package com.example.ui.viewmodel

import com.example.data.backup.GarageBackup
import com.example.data.backup.GarageBackupCounts
import com.example.data.backup.GarageBackupParseResult
import com.example.data.csv.ServiceImport
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.csv.ExistingFillUp
import com.example.data.csv.FillUpCsvParseResult
import com.example.data.csv.FillUpCsvPreview
import com.example.data.csv.FillUpCsvParser
import com.example.data.csv.PaymentCsvPreview
import com.example.data.csv.PaymentImportCommit
import com.example.data.csv.importResultMessage
import com.example.data.maintenance.OilChangeStatus
import com.example.data.maintenance.TireSetDeleteResult
import com.example.data.maintenance.computeOilChangeStatus
import com.example.data.maintenance.currentlyMountedTireSetId
import com.example.data.maintenance.latestOdometer
import com.example.data.maintenance.tireSetDeleteResult
import com.example.data.maintenance.tireSetMileages
import com.example.data.maintenance.TireSetMileage
import com.example.data.model.Vehicle
import com.example.data.model.sortedForGarage
import com.example.data.model.FillUp
import com.example.data.model.Maintenance
import com.example.data.model.Payment
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import com.example.data.model.TireSet
import com.example.data.payments.CostCalculator
import com.example.data.payments.OwnershipCost
import com.example.data.repository.VehicleRepository
import com.example.BuildConfig
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class ReadyFillUpImport(
    val vehicleId: Int,
    val vehicleLabel: String,
    val preview: FillUpCsvPreview
)

data class ReadyPaymentImport(
    val vehicleId: Int,
    val vehicleLabel: String,
    val preview: PaymentCsvPreview
)

data class ImportCommitResult(
    val imported: Int,
    val duplicatesSkipped: Int
) {
    fun message(): String = importResultMessage(imported, duplicatesSkipped)
}

data class VehicleStats(
    val averageMpg: Double = 0.0,
    val totalFuelSpent: Double = 0.0,
    val totalMaintenanceCost: Double = 0.0,
    val overallTotalSpent: Double = 0.0,
    val latestOdometer: Double = 0.0
)

@OptIn(ExperimentalCoroutinesApi::class)
class VehicleViewModel(private val repository: VehicleRepository) : ViewModel() {

    val allVehicles: StateFlow<List<Vehicle>> = repository.allVehicles
        .map { it.sortedForGarage() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val selectedVehicleId = MutableStateFlow<Int?>(null)

    val selectedVehicle: StateFlow<Vehicle?> = combine(allVehicles, selectedVehicleId) { vehicles, id ->
        if (id != null) {
            vehicles.find { it.id == id }
        } else {
            vehicles.firstOrNull()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val payments: StateFlow<List<Payment>> = selectedVehicleId
        .flatMapLatest { id ->
            if (id != null) {
                repository.observePayments(id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recurringPayments: StateFlow<List<RecurringPayment>> = selectedVehicleId
        .flatMapLatest { id ->
            if (id != null) {
                repository.observeRecurringPayments(id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Automatically synchronize selectedVehicleId if selectedVehicle gets mutated or initialized
    init {
        viewModelScope.launch {
            // Wait for the first actual emission from the database to avoid race condition with StateFlow initialValue
            val currentVehicles = repository.allVehicles.first()
            if (currentVehicles.isEmpty() && BuildConfig.DEBUG) {
                addVehicle("Toyota", "Prius", 2022, "DEV-MODE")
            }
        }

        viewModelScope.launch {
            allVehicles.collect { vehicles ->
                val current = selectedVehicleId.value
                if (vehicles.isEmpty()) {
                    selectedVehicleId.value = null
                } else if (current == null || vehicles.none { it.id == current }) {
                    selectedVehicleId.value = vehicles.first().id
                }
            }
        }
    }

    val fillUps: StateFlow<List<FillUp>> = selectedVehicleId
        .flatMapLatest { id ->
            if (id != null) {
                repository.getFillUpsForVehicle(id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val maintenanceList: StateFlow<List<Maintenance>> = selectedVehicleId
        .flatMapLatest { id ->
            if (id != null) {
                repository.getMaintenanceForVehicle(id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val ownershipCost: StateFlow<OwnershipCost> = combine(fillUps, maintenanceList, payments) { fills, maints, pays ->
        CostCalculator.calculate(fills, maints, pays)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OwnershipCost())

    val tireSets: StateFlow<List<TireSet>> = selectedVehicleId
        .flatMapLatest { id ->
            if (id != null) {
                repository.getTireSetsForVehicle(id)
            } else {
                flowOf(emptyList())
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Deriving high-fidelity statistics in real-time
    val selectedVehicleStats: StateFlow<VehicleStats> = combine(fillUps, maintenanceList) { fills, maints ->
        val totalMiles = fills.sumOf { it.tripMiles }
        val totalGallons = fills.sumOf { it.gallons }
        val avgMpg = if (totalGallons > 0) totalMiles / totalGallons else 0.0

        val fuelSpent = fills.sumOf { it.gallons * it.pricePerGallon }
        val maintenanceSpent = maints.sumOf { it.cost }

        val latestOdo = latestOdometer(fills, maints)

        VehicleStats(
            averageMpg = avgMpg,
            totalFuelSpent = fuelSpent,
            totalMaintenanceCost = maintenanceSpent,
            overallTotalSpent = fuelSpent + maintenanceSpent,
            latestOdometer = latestOdo
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VehicleStats())

    val oilChangeStatus: StateFlow<OilChangeStatus> = combine(maintenanceList, selectedVehicleStats) { maintenance, stats ->
        computeOilChangeStatus(maintenance, stats.latestOdometer)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OilChangeStatus.None)

    val tireSetMileage: StateFlow<List<TireSetMileage>> = combine(tireSets, maintenanceList, selectedVehicleStats) { sets, maintenance, stats ->
        tireSetMileages(sets, maintenance, stats.latestOdometer)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mountedTireSetId: StateFlow<Int?> = maintenanceList
        .map { currentlyMountedTireSetId(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun selectVehicle(vehicleId: Int) {
        selectedVehicleId.value = vehicleId
    }

    fun addVehicle(make: String, model: String, year: Int, licensePlate: String, onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch {
            val newlyCreatedId = repository.insertVehicle(
                Vehicle(make = make, model = model, year = year, licensePlate = licensePlate)
            )
            selectedVehicleId.value = newlyCreatedId.toInt()
            onComplete(newlyCreatedId.toInt())
        }
    }

    fun deleteVehicle(vehicle: Vehicle) {
        viewModelScope.launch {
            repository.deleteVehicle(vehicle)
            if (selectedVehicleId.value == vehicle.id) {
                selectedVehicleId.value = allVehicles.value.firstOrNull { it.id != vehicle.id }?.id
            }
        }
    }

    fun addFillUp(tripMiles: Double, gallons: Double, pricePerGallon: Double, odometer: Double?, date: Long) {
        val vehicleId = selectedVehicleId.value ?: return
        viewModelScope.launch {
            repository.insertFillUp(
                FillUp(
                    vehicleId = vehicleId,
                    tripMiles = tripMiles,
                    gallons = gallons,
                    pricePerGallon = pricePerGallon,
                    odometer = odometer,
                    date = date
                )
            )
        }
    }

    fun updateFillUp(
        fillUp: FillUp,
        tripMiles: Double,
        gallons: Double,
        pricePerGallon: Double,
        odometer: Double?,
        date: Long
    ) {
        viewModelScope.launch {
            repository.updateFillUp(
                fillUp.copy(
                    tripMiles = tripMiles,
                    gallons = gallons,
                    pricePerGallon = pricePerGallon,
                    odometer = odometer,
                    date = date
                )
            )
        }
    }

    fun deleteFillUp(fillUp: FillUp) {
        viewModelScope.launch {
            repository.deleteFillUp(fillUp)
        }
    }

    fun addMaintenance(maintenance: Maintenance) {
        val vehicleId = selectedVehicleId.value ?: return
        viewModelScope.launch {
            repository.insertMaintenance(maintenance.copy(id = 0, vehicleId = vehicleId))
        }
    }

    fun updateMaintenance(maintenance: Maintenance) {
        viewModelScope.launch {
            repository.updateMaintenance(maintenance)
        }
    }

    fun deleteMaintenance(maintenance: Maintenance) {
        viewModelScope.launch {
            repository.deleteMaintenance(maintenance)
        }
    }

    fun addTireSet(
        name: String,
        brand: String?,
        size: String?,
        purchaseDate: Long?,
        onComplete: (Int) -> Unit = {}
    ) {
        val vehicleId = selectedVehicleId.value ?: return
        viewModelScope.launch {
            val id = repository.insertTireSet(
                TireSet(
                    vehicleId = vehicleId,
                    name = name.trim(),
                    brand = brand?.trim()?.ifBlank { null },
                    size = size?.trim()?.ifBlank { null },
                    purchaseDate = purchaseDate
                )
            )
            onComplete(id.toInt())
        }
    }

    fun updateTireSet(tireSet: TireSet) {
        viewModelScope.launch {
            repository.updateTireSet(tireSet)
        }
    }

    fun setPaymentsHidden(hidden: Boolean) {
        val vehicleId = selectedVehicleId.value ?: return
        viewModelScope.launch {
            repository.setPaymentsHidden(vehicleId, hidden)
        }
    }

    fun hidePayments(vehicleId: Int, stopSchedules: Boolean) {
        viewModelScope.launch {
            repository.hidePayments(vehicleId, stopSchedules)
        }
    }

    fun showPayments(vehicleId: Int) {
        viewModelScope.launch {
            repository.setPaymentsHidden(vehicleId, false)
        }
    }

    suspend fun hasActiveSchedules(vehicleId: Int): Boolean {
        return repository.getRecurringPaymentsForVehicle(vehicleId).any { it.active }
    }

    fun addPayment(type: PaymentType, amount: Double, date: Long, note: String?) {
        val vehicleId = selectedVehicleId.value ?: return
        viewModelScope.launch {
            repository.insertPayment(
                Payment(
                    vehicleId = vehicleId,
                    type = type,
                    amount = amount,
                    date = date,
                    note = note
                )
            )
        }
    }

    fun updatePayment(payment: Payment) {
        viewModelScope.launch {
            repository.updatePayment(payment)
        }
    }

    fun deletePayment(payment: Payment) {
        viewModelScope.launch {
            repository.deletePayment(payment)
        }
    }

    fun addRecurringPayment(
        type: RecurringPaymentType,
        amount: Double,
        frequency: RecurringFrequency,
        dayOfMonth: Int,
        startDate: Long,
        note: String?,
        todayMillis: Long = System.currentTimeMillis()
    ) {
        val vehicleId = selectedVehicleId.value ?: return
        viewModelScope.launch {
            repository.insertRecurringPayment(
                RecurringPayment(
                    vehicleId = vehicleId,
                    type = type,
                    amount = amount,
                    frequency = frequency,
                    dayOfMonth = dayOfMonth,
                    startDate = startDate,
                    nextDueDate = startDate,
                    note = note
                ),
                todayMillis
            )
        }
    }

    fun updateRecurringPayment(schedule: RecurringPayment, todayMillis: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            repository.updateRecurringPayment(schedule, todayMillis)
        }
    }

    fun stopRecurringPayment(scheduleId: Int) {
        viewModelScope.launch {
            repository.stopRecurringPayment(scheduleId)
        }
    }

    fun catchUpRecurringPayments(todayMillis: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            repository.catchUpRecurringPayments(todayMillis)
        }
    }

    suspend fun sumPayments(vehicleId: Int): Double = repository.sumPayments(vehicleId)

    fun deleteTireSet(tireSet: TireSet, onResult: (TireSetDeleteResult) -> Unit) {
        viewModelScope.launch {
            val references = repository.countTireSetReferences(tireSet.id)
            val result = tireSetDeleteResult(references, tireSet.name)
            if (result is TireSetDeleteResult.Deleted) {
                repository.deleteTireSet(tireSet)
            }
            onResult(result)
        }
    }

    suspend fun previewServiceImport(id: Int, text: String) = repository.previewServiceImport(id, text)

    suspend fun commitServiceImport(preview: ServiceImport) = repository.commitServiceImport(preview)

    suspend fun previewFillUpImport(csvText: String): Result<ReadyFillUpImport> {
        val vehicleId = selectedVehicleId.value
            ?: return Result.failure(IllegalStateException("No vehicle selected"))
        val vehicle = allVehicles.value.find { it.id == vehicleId }
            ?: repository.getVehicleById(vehicleId)
            ?: return Result.failure(IllegalStateException("No vehicle selected"))
        val existing = repository.getFillUpSnapshot(vehicleId).map {
            ExistingFillUp(tripMiles = it.tripMiles, dateMillis = it.date)
        }
        return when (val parsed = FillUpCsvParser.parse(csvText, existing)) {
            is FillUpCsvParseResult.Error -> Result.failure(IllegalArgumentException(parsed.message))
            is FillUpCsvParseResult.Ok -> Result.success(
                ReadyFillUpImport(
                    vehicleId = vehicle.id,
                    vehicleLabel = "${vehicle.year} ${vehicle.make} ${vehicle.model}",
                    preview = parsed.preview
                )
            )
        }
    }

    suspend fun commitFillUpImport(vehicleId: Int, preview: FillUpCsvPreview): Result<ImportCommitResult> {
        return try {
            var imported = 0
            for (draft in preview.importableDrafts()) {
                repository.insertFillUp(
                    FillUp(
                        vehicleId = vehicleId,
                        tripMiles = draft.tripMiles,
                        gallons = draft.gallons,
                        pricePerGallon = draft.pricePerGallon,
                        odometer = null,
                        date = draft.dateMillis
                    )
                )
                imported++
            }
            Result.success(
                ImportCommitResult(
                    imported = imported,
                    duplicatesSkipped = preview.duplicateCount
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importFillUpsFromCsv(csvText: String): Result<Int> {
        val ready = previewFillUpImport(csvText).getOrElse { return Result.failure(it) }
        val committed = commitFillUpImport(ready.vehicleId, ready.preview).getOrElse { return Result.failure(it) }
        return Result.success(committed.imported)
    }

    suspend fun previewPaymentImport(csvText: String): Result<ReadyPaymentImport> {
        val vehicleId = selectedVehicleId.value
            ?: return Result.failure(IllegalStateException("No vehicle selected"))
        val vehicle = allVehicles.value.find { it.id == vehicleId }
            ?: repository.getVehicleById(vehicleId)
            ?: return Result.failure(IllegalStateException("No vehicle selected"))
        return try {
            Result.success(
                ReadyPaymentImport(
                    vehicleId = vehicle.id,
                    vehicleLabel = "${vehicle.year} ${vehicle.make} ${vehicle.model}",
                    preview = repository.previewPaymentImport(vehicle.id, csvText)
                )
            )
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    val garageCounts: StateFlow<GarageBackupCounts> = repository.observeGarageCounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), GarageBackupCounts())

    suspend fun exportGarageBackupJson(exportedAt: Long = System.currentTimeMillis()): Pair<String, String> {
        val backup = repository.snapshotGarageBackup(BuildConfig.VERSION_NAME, exportedAt)
        val json = com.example.data.backup.GarageBackupJson.write(backup)
        val fileName = com.example.data.backup.GarageBackupJson.suggestedFileName(exportedAt)
        return fileName to json
    }

    fun previewGarageBackup(text: String): Result<GarageBackup> {
        return when (val parsed = repository.parseGarageBackup(text)) {
            is GarageBackupParseResult.Error -> Result.failure(IllegalArgumentException(parsed.message))
            is GarageBackupParseResult.Ok -> Result.success(parsed.backup)
        }
    }

    suspend fun restoreGarageBackup(backup: GarageBackup): Result<Unit> {
        return try {
            repository.restoreGarageBackup(backup)
            Result.success(Unit)
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    suspend fun commitPaymentImport(
        vehicleId: Int,
        preview: PaymentCsvPreview,
        todayMillis: Long = System.currentTimeMillis()
    ): Result<PaymentImportCommit> {
        return try {
            Result.success(repository.commitPaymentImport(vehicleId, preview, todayMillis))
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    companion object {
        fun Factory(repository: VehicleRepository): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return VehicleViewModel(repository) as T
            }
        }
    }
}
