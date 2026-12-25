package com.example.data.backup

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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

object GarageBackupJson {
    const val FORMAT_VERSION = 1
    const val SCHEMA_VERSION = AppDatabase.SCHEMA_VERSION

    fun suggestedFileName(exportedAt: Long, zone: TimeZone = TimeZone.getTimeZone("UTC")): String {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }
        return "vehicle-tracker-backup-${format.format(Date(exportedAt))}.json"
    }

    fun write(backup: GarageBackup): String {
        val root = JSONObject()
        root.put("formatVersion", backup.formatVersion)
        root.put("dbSchemaVersion", backup.dbSchemaVersion)
        root.put("exportedAt", backup.exportedAt)
        root.put("exportedAtIso", isoUtc(backup.exportedAt))
        root.put("appVersion", backup.appVersion)
        root.put("vehicles", JSONArray().also { array ->
            backup.vehicles.forEach { array.put(vehicleJson(it)) }
        })
        root.put("tireSets", JSONArray().also { array ->
            backup.tireSets.forEach { array.put(tireSetJson(it)) }
        })
        root.put("fillUps", JSONArray().also { array ->
            backup.fillUps.forEach { array.put(fillUpJson(it)) }
        })
        root.put("maintenance", JSONArray().also { array ->
            backup.maintenance.forEach { array.put(maintenanceJson(it)) }
        })
        root.put("recurringPayments", JSONArray().also { array ->
            backup.recurringPayments.forEach { array.put(scheduleJson(it)) }
        })
        root.put("payments", JSONArray().also { array ->
            backup.payments.forEach { array.put(paymentJson(it)) }
        })
        return root.toString(2)
    }

    fun parse(text: String): GarageBackupParseResult {
        return try {
            GarageBackupParseResult.Ok(parseBackup(text))
        } catch (error: BackupFormatException) {
            GarageBackupParseResult.Error(error.message ?: "This file is not a valid backup.")
        } catch (error: JSONException) {
            GarageBackupParseResult.Error("This file is not a valid backup.")
        } catch (error: Exception) {
            GarageBackupParseResult.Error(error.message ?: "This file is not a valid backup.")
        }
    }

    private fun parseBackup(text: String): GarageBackup {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) {
            throw BackupFormatException("This file is not a valid backup.")
        }
        val root = try {
            JSONObject(trimmed)
        } catch (error: JSONException) {
            throw BackupFormatException("This file is not a valid backup.")
        }

        val formatVersion = root.requireInt("formatVersion")
        if (formatVersion != FORMAT_VERSION) {
            throw BackupFormatException(
                "This backup format ($formatVersion) is not supported."
            )
        }
        val dbSchemaVersion = root.requireInt("dbSchemaVersion")
        if (dbSchemaVersion != SCHEMA_VERSION) {
            throw BackupFormatException(
                "This backup uses database schema v$dbSchemaVersion, but this app needs v$SCHEMA_VERSION."
            )
        }
        val exportedAt = root.requireTimestamp("exportedAt")
        val appVersion = root.requireString("appVersion")

        val vehicles = root.requireArray("vehicles").mapObjects { vehicleFrom(it) }
        val tireSets = root.requireArray("tireSets").mapObjects { tireSetFrom(it) }
        val fillUps = root.requireArray("fillUps").mapObjects { fillUpFrom(it) }
        val maintenance = root.requireArray("maintenance").mapObjects { maintenanceFrom(it) }
        val recurringPayments = root.requireArray("recurringPayments").mapObjects { scheduleFrom(it) }
        val payments = root.requireArray("payments").mapObjects { paymentFrom(it) }

        validate(
            vehicles = vehicles,
            tireSets = tireSets,
            fillUps = fillUps,
            maintenance = maintenance,
            recurringPayments = recurringPayments,
            payments = payments
        )

        return GarageBackup(
            formatVersion = formatVersion,
            dbSchemaVersion = dbSchemaVersion,
            exportedAt = exportedAt,
            appVersion = appVersion,
            vehicles = vehicles,
            tireSets = tireSets,
            fillUps = fillUps,
            maintenance = maintenance,
            recurringPayments = recurringPayments,
            payments = payments
        )
    }

    private fun validate(
        vehicles: List<Vehicle>,
        tireSets: List<TireSet>,
        fillUps: List<FillUp>,
        maintenance: List<Maintenance>,
        recurringPayments: List<RecurringPayment>,
        payments: List<Payment>
    ) {
        val vehicleIds = uniqueIds("vehicle", vehicles.map { it.id })
        val tireSetIds = uniqueIds("tire set", tireSets.map { it.id })
        uniqueIds("fill-up", fillUps.map { it.id })
        uniqueIds("service log", maintenance.map { it.id })
        val scheduleIds = uniqueIds("schedule", recurringPayments.map { it.id })
        uniqueIds("payment", payments.map { it.id })

        tireSets.forEach { set ->
            if (set.vehicleId !in vehicleIds) {
                throw BackupFormatException("Tire set ${set.id} refers to missing vehicle ${set.vehicleId}.")
            }
        }
        fillUps.forEach { fillUp ->
            if (fillUp.vehicleId !in vehicleIds) {
                throw BackupFormatException("Fill-up ${fillUp.id} refers to missing vehicle ${fillUp.vehicleId}.")
            }
        }
        maintenance.forEach { record ->
            if (record.vehicleId !in vehicleIds) {
                throw BackupFormatException(
                    "Service log ${record.id} refers to missing vehicle ${record.vehicleId}."
                )
            }
            val tireSetId = record.tireSetId
            if (tireSetId != null && tireSetId !in tireSetIds) {
                throw BackupFormatException(
                    "Service log ${record.id} refers to missing tire set $tireSetId."
                )
            }
        }
        recurringPayments.forEach { schedule ->
            if (schedule.vehicleId !in vehicleIds) {
                throw BackupFormatException(
                    "Schedule ${schedule.id} refers to missing vehicle ${schedule.vehicleId}."
                )
            }
        }
        payments.forEach { payment ->
            if (payment.vehicleId !in vehicleIds) {
                throw BackupFormatException(
                    "Payment ${payment.id} refers to missing vehicle ${payment.vehicleId}."
                )
            }
            val recurringId = payment.recurringId
            if (recurringId != null && recurringId !in scheduleIds) {
                throw BackupFormatException(
                    "Payment ${payment.id} refers to missing schedule $recurringId."
                )
            }
        }

        uniqueTransferIds("schedule", recurringPayments.map { it.transferId })
        uniqueTransferIds("payment", payments.map { it.transferId })

        val occurrences = mutableSetOf<Pair<Int, Long>>()
        payments.forEach { payment ->
            val recurringId = payment.recurringId
            val due = payment.originalDueDate
            if (recurringId != null && due != null && !occurrences.add(recurringId to due)) {
                throw BackupFormatException(
                    "Two payments share the same schedule occurrence for due date $due."
                )
            }
        }
    }

    private fun uniqueIds(label: String, ids: List<Int>): Set<Int> {
        val seen = mutableSetOf<Int>()
        ids.forEach { id ->
            if (id <= 0) {
                throw BackupFormatException("A $label is missing a valid id.")
            }
            if (!seen.add(id)) {
                throw BackupFormatException("Two ${label}s share id $id.")
            }
        }
        return seen
    }

    private fun uniqueTransferIds(label: String, ids: List<String>) {
        val seen = mutableSetOf<String>()
        ids.forEach { id ->
            if (id.isBlank()) {
                throw BackupFormatException("A $label is missing a transfer id.")
            }
            if (!seen.add(id)) {
                throw BackupFormatException("Two ${label}s share transfer id $id.")
            }
        }
    }

    private fun vehicleFrom(obj: JSONObject) = Vehicle(
        id = obj.requirePositiveId("vehicle"),
        make = obj.requireString("make"),
        model = obj.requireString("model"),
        year = obj.requireInt("year"),
        licensePlate = obj.requireString("licensePlate"),
        paymentsHidden = obj.requireBoolean("paymentsHidden")
    )

    private fun tireSetFrom(obj: JSONObject) = TireSet(
        id = obj.requirePositiveId("tire set"),
        vehicleId = obj.requireInt("vehicleId"),
        name = obj.requireString("name"),
        brand = obj.optionalString("brand"),
        size = obj.optionalString("size"),
        purchaseDate = obj.optionalLong("purchaseDate")
    )

    private fun fillUpFrom(obj: JSONObject) = FillUp(
        id = obj.requirePositiveId("fill-up"),
        vehicleId = obj.requireInt("vehicleId"),
        tripMiles = obj.requireDouble("tripMiles"),
        gallons = obj.requireDouble("gallons"),
        pricePerGallon = obj.requireDouble("pricePerGallon"),
        odometer = obj.optionalDouble("odometer"),
        date = obj.requireLong("date")
    )

    private fun maintenanceFrom(obj: JSONObject) = Maintenance(
        id = obj.requirePositiveId("service log"),
        vehicleId = obj.requireInt("vehicleId"),
        title = obj.requireString("title"),
        cost = obj.requireDouble("cost"),
        odometer = obj.requireDouble("odometer"),
        date = obj.requireLong("date"),
        hours = obj.optionalDouble("hours"),
        type = obj.requireEnum("type", MaintenanceType.entries, "service type"),
        description = obj.optionalString("description"),
        tireSetId = obj.optionalInt("tireSetId")
    )

    private fun scheduleFrom(obj: JSONObject) = RecurringPayment(
        id = obj.requirePositiveId("schedule"),
        vehicleId = obj.requireInt("vehicleId"),
        type = obj.requireEnum("type", RecurringPaymentType.entries, "schedule type"),
        amount = obj.requireDouble("amount"),
        frequency = obj.requireEnum("frequency", RecurringFrequency.entries, "frequency"),
        dayOfMonth = obj.requireInt("dayOfMonth"),
        startDate = obj.requireLong("startDate"),
        nextDueDate = obj.requireLong("nextDueDate"),
        active = obj.requireBoolean("active"),
        note = obj.optionalString("note"),
        transferId = obj.requireString("transferId")
    )

    private fun paymentFrom(obj: JSONObject) = Payment(
        id = obj.requirePositiveId("payment"),
        vehicleId = obj.requireInt("vehicleId"),
        type = obj.requireEnum("type", PaymentType.entries, "payment type"),
        amount = obj.requireDouble("amount"),
        date = obj.requireLong("date"),
        note = obj.optionalString("note"),
        recurringId = obj.optionalInt("recurringId"),
        originalDueDate = obj.optionalLong("originalDueDate"),
        transferId = obj.requireString("transferId")
    )

    private fun vehicleJson(vehicle: Vehicle) = JSONObject()
        .put("id", vehicle.id)
        .put("make", vehicle.make)
        .put("model", vehicle.model)
        .put("year", vehicle.year)
        .put("licensePlate", vehicle.licensePlate)
        .put("paymentsHidden", vehicle.paymentsHidden)

    private fun tireSetJson(set: TireSet) = JSONObject()
        .put("id", set.id)
        .put("vehicleId", set.vehicleId)
        .put("name", set.name)
        .putNullable("brand", set.brand)
        .putNullable("size", set.size)
        .putNullable("purchaseDate", set.purchaseDate)

    private fun fillUpJson(fillUp: FillUp) = JSONObject()
        .put("id", fillUp.id)
        .put("vehicleId", fillUp.vehicleId)
        .put("tripMiles", fillUp.tripMiles)
        .put("gallons", fillUp.gallons)
        .put("pricePerGallon", fillUp.pricePerGallon)
        .putNullable("odometer", fillUp.odometer)
        .put("date", fillUp.date)

    private fun maintenanceJson(record: Maintenance) = JSONObject()
        .put("id", record.id)
        .put("vehicleId", record.vehicleId)
        .put("title", record.title)
        .put("cost", record.cost)
        .put("odometer", record.odometer)
        .put("date", record.date)
        .putNullable("hours", record.hours)
        .put("type", record.type.name)
        .putNullable("description", record.description)
        .putNullable("tireSetId", record.tireSetId)

    private fun scheduleJson(schedule: RecurringPayment) = JSONObject()
        .put("id", schedule.id)
        .put("vehicleId", schedule.vehicleId)
        .put("type", schedule.type.name)
        .put("amount", schedule.amount)
        .put("frequency", schedule.frequency.name)
        .put("dayOfMonth", schedule.dayOfMonth)
        .put("startDate", schedule.startDate)
        .put("nextDueDate", schedule.nextDueDate)
        .put("active", schedule.active)
        .putNullable("note", schedule.note)
        .put("transferId", schedule.transferId)

    private fun paymentJson(payment: Payment) = JSONObject()
        .put("id", payment.id)
        .put("vehicleId", payment.vehicleId)
        .put("type", payment.type.name)
        .put("amount", payment.amount)
        .put("date", payment.date)
        .putNullable("note", payment.note)
        .putNullable("recurringId", payment.recurringId)
        .putNullable("originalDueDate", payment.originalDueDate)
        .put("transferId", payment.transferId)

    private fun isoUtc(millis: Long): String {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return format.format(Date(millis))
    }
}

private class BackupFormatException(message: String) : Exception(message)

private fun JSONObject.putNullable(key: String, value: Any?): JSONObject {
    if (value == null) put(key, JSONObject.NULL) else put(key, value)
    return this
}

private fun JSONObject.requireArray(key: String): JSONArray {
    if (!has(key) || isNull(key)) {
        throw BackupFormatException("Backup is missing $key.")
    }
    return try {
        getJSONArray(key)
    } catch (error: JSONException) {
        throw BackupFormatException("Backup field $key must be a list.")
    }
}

private fun JSONObject.requireString(key: String): String {
    if (!has(key) || isNull(key)) {
        throw BackupFormatException("Backup is missing $key.")
    }
    val value = opt(key)
    if (value !is String) {
        throw BackupFormatException("Backup field $key must be text.")
    }
    return value
}

private fun JSONObject.optionalString(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val value = opt(key)
    if (value !is String) {
        throw BackupFormatException("Backup field $key must be text.")
    }
    return value
}

private fun JSONObject.requireBoolean(key: String): Boolean {
    if (!has(key) || isNull(key)) {
        throw BackupFormatException("Backup is missing $key.")
    }
    val value = opt(key)
    if (value is Boolean) return value
    throw BackupFormatException("Backup field $key must be true or false.")
}

private fun JSONObject.requireInt(key: String): Int {
    val number = requireLong(key)
    if (number < Int.MIN_VALUE || number > Int.MAX_VALUE) {
        throw BackupFormatException("Backup field $key is out of range.")
    }
    return number.toInt()
}

private fun JSONObject.optionalInt(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    return requireInt(key)
}

private fun JSONObject.requirePositiveId(label: String): Int {
    val id = requireInt("id")
    if (id <= 0) {
        throw BackupFormatException("A $label is missing a valid id.")
    }
    return id
}

private fun JSONObject.requireLong(key: String): Long {
    if (!has(key) || isNull(key)) {
        throw BackupFormatException("Backup is missing $key.")
    }
    return when (val value = opt(key)) {
        is Int -> value.toLong()
        is Long -> value
        is Number -> {
            val asDouble = value.toDouble()
            if (asDouble % 1.0 != 0.0) {
                throw BackupFormatException("Backup field $key must be a whole number.")
            }
            asDouble.toLong()
        }
        else -> throw BackupFormatException("Backup field $key must be a number.")
    }
}

private fun JSONObject.optionalLong(key: String): Long? {
    if (!has(key) || isNull(key)) return null
    return requireLong(key)
}

private fun JSONObject.requireDouble(key: String): Double {
    if (!has(key) || isNull(key)) {
        throw BackupFormatException("Backup is missing $key.")
    }
    return when (val value = opt(key)) {
        is Number -> value.toDouble()
        else -> throw BackupFormatException("Backup field $key must be a number.")
    }
}

private fun JSONObject.optionalDouble(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    return requireDouble(key)
}

private fun JSONObject.requireTimestamp(key: String): Long {
    if (!has(key) || isNull(key)) {
        throw BackupFormatException("Backup is missing $key.")
    }
    return when (val value = opt(key)) {
        is Number -> value.toLong()
        is String -> parseIsoTimestamp(value)
            ?: throw BackupFormatException("Backup field $key is not a valid timestamp.")
        else -> throw BackupFormatException("Backup field $key must be a timestamp.")
    }
}

private fun parseIsoTimestamp(value: String): Long? {
    val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSSX",
        "yyyy-MM-dd'T'HH:mm:ssX"
    )
    for (pattern in patterns) {
        try {
            val format = SimpleDateFormat(pattern, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }
            return format.parse(value)?.time
        } catch (_: Exception) {
            // Try the next accepted ISO shape.
        }
    }
    return null
}

private fun <T : Enum<T>> JSONObject.requireEnum(key: String, entries: List<T>, label: String): T {
    val raw = requireString(key)
    return entries.find { it.name == raw }
        ?: throw BackupFormatException("Unknown $label: $raw")
}

private fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> {
    val rows = ArrayList<T>(length())
    for (index in 0 until length()) {
        val item = opt(index)
        if (item !is JSONObject) {
            throw BackupFormatException("Backup list entries must be objects.")
        }
        rows += transform(item)
    }
    return rows
}
