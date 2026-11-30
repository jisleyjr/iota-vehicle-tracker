package com.example.data.csv

import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPaymentType
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

object PaymentCsvParser {
    private val paymentColumns = PaymentCsvWriter.PAYMENTS_HEADER.split(',')
    private val scheduleColumns = PaymentCsvWriter.SCHEDULES_HEADER.split(',')

    fun parse(
        csvText: String,
        existing: PaymentCsvExisting = PaymentCsvExisting()
    ): PaymentCsvParseResult {
        val source = csvText.removePrefix("\uFEFF")
        if (source.isBlank()) {
            return PaymentCsvParseResult.Error("The CSV file is empty.")
        }
        val records = try {
            readRecords(source).filter { record -> record.any { it.isNotBlank() } }
        } catch (error: IllegalArgumentException) {
            return PaymentCsvParseResult.Error(error.message ?: "The CSV file could not be read.")
        }
        if (records.isEmpty()) {
            return PaymentCsvParseResult.Error("The CSV file is empty.")
        }
        if (sectionName(records.first()) != PaymentCsvWriter.PAYMENTS_SECTION) {
            return PaymentCsvParseResult.Error(
                "This is not a payments CSV. Expected the payments section, then the schedules section."
            )
        }
        if (records.size < 2 || !headersMatch(records[1], paymentColumns)) {
            return PaymentCsvParseResult.Error(
                "Missing payments header: ${PaymentCsvWriter.PAYMENTS_HEADER}"
            )
        }
        val scheduleIndex = records.indexOfFirst { sectionName(it) == PaymentCsvWriter.SCHEDULES_SECTION }
        if (scheduleIndex < 0) {
            return PaymentCsvParseResult.Error("Missing schedules section.")
        }
        val scheduleHeader = records.getOrNull(scheduleIndex + 1)
        if (scheduleHeader == null || !headersMatch(scheduleHeader, scheduleColumns)) {
            return PaymentCsvParseResult.Error(
                "Missing schedules header: ${PaymentCsvWriter.SCHEDULES_HEADER}"
            )
        }

        val paymentRecords = records.subList(2, scheduleIndex)
        val scheduleRecords = records.subList(scheduleIndex + 2, records.size)
        var rowNumber = 0
        val numberedPayments = paymentRecords.map { cells ->
            rowNumber += 1
            rowNumber to cells
        }
        val numberedSchedules = scheduleRecords.map { cells ->
            rowNumber += 1
            rowNumber to cells
        }

        val seenSchedules = existing.scheduleTransferIds.toMutableSet()
        val scheduleRows = numberedSchedules.map { (number, cells) ->
            classifySchedule(number, cells, existing.scheduleTransferIds, seenSchedules)
        }
        val knownSchedules = seenSchedules
        val seenPayments = existing.paymentTransferIds.toMutableSet()
        val seenOccurrences = existing.occurrences.toMutableSet()
        val paymentRows = numberedPayments.map { (number, cells) ->
            classifyPayment(
                number,
                cells,
                existing.paymentTransferIds,
                knownSchedules,
                seenPayments,
                seenOccurrences
            )
        }
        return PaymentCsvParseResult.Ok(PaymentCsvPreview(paymentRows + scheduleRows))
    }

    private fun classifySchedule(
        rowNumber: Int,
        cells: List<String>,
        existingIds: Set<String>,
        seenIds: MutableSet<String>
    ): PaymentCsvRow {
        if (cells.size != scheduleColumns.size) {
            return invalid(
                rowNumber,
                PaymentCsvSection.SCHEDULE,
                cells.getOrNull(1)?.trim().orEmpty().ifBlank { "Schedule" },
                "Wrong number of fields"
            )
        }
        val transferId = cells[0].trim()
        val typeRaw = cells[1].trim()
        val amountRaw = cells[2].trim()
        val frequencyRaw = cells[3].trim()
        val dayRaw = cells[4].trim()
        val startRaw = cells[5].trim()
        val nextRaw = cells[6].trim()
        val activeRaw = cells[7].trim()
        val note = cells[8].trim().ifEmpty { null }
        val label = scheduleLabel(typeRaw, frequencyRaw, amountRaw)
        val problems = mutableListOf<String>()
        if (transferId.isEmpty()) problems += "Transfer id is missing"
        val type = parseScheduleType(typeRaw)
        if (typeRaw.isEmpty()) {
            problems += "Type is missing"
        } else if (type == null) {
            problems += "Schedule type must be Payment or Insurance"
        }
        val amount = parseAmount(amountRaw)
        amount.problem?.let { problems += it }
        val frequency = parseFrequency(frequencyRaw)
        if (frequencyRaw.isEmpty()) {
            problems += "Frequency is missing"
        } else if (frequency == null) {
            problems += "Frequency must be Monthly, Every 6 months, or Yearly"
        }
        val day = dayRaw.toIntOrNull()
        if (dayRaw.isEmpty()) {
            problems += "Day of month is missing"
        } else if (day == null || day !in 1..31) {
            problems += "Day of month must be from 1 to 31"
        }
        val start = parseDate(startRaw, "Start date")
        start.problem?.let { problems += it }
        val next = parseDate(nextRaw, "Next due date")
        next.problem?.let { problems += it }
        val active = parseActive(activeRaw)
        if (activeRaw.isEmpty()) {
            problems += "Active is missing"
        } else if (active == null) {
            problems += "Active must be true or false"
        }
        if (problems.isNotEmpty()) {
            return invalid(rowNumber, PaymentCsvSection.SCHEDULE, label, problems.joinToString("; "))
        }
        if (!seenIds.add(transferId)) {
            val reason = if (transferId in existingIds) "Already imported" else "Matches an earlier row"
            return duplicate(rowNumber, PaymentCsvSection.SCHEDULE, label, reason)
        }
        return PaymentCsvRow(
            rowNumber = rowNumber,
            section = PaymentCsvSection.SCHEDULE,
            kind = PaymentCsvRowKind.NEW,
            label = label,
            reason = null,
            schedule = PaymentScheduleDraft(
                transferId = transferId,
                type = type!!,
                amount = amount.value!!,
                frequency = frequency!!,
                dayOfMonth = day!!,
                startDateMillis = start.instant!!,
                nextDueDateMillis = next.instant!!,
                active = active!!,
                note = note
            )
        )
    }

    private fun classifyPayment(
        rowNumber: Int,
        cells: List<String>,
        existingIds: Set<String>,
        knownSchedules: Set<String>,
        seenIds: MutableSet<String>,
        seenOccurrences: MutableSet<Pair<String, Long>>
    ): PaymentCsvRow {
        if (cells.size != paymentColumns.size) {
            return invalid(
                rowNumber,
                PaymentCsvSection.PAYMENT,
                cells.getOrNull(1)?.trim().orEmpty().ifBlank { "Payment" },
                "Wrong number of fields"
            )
        }
        val transferId = cells[0].trim()
        val typeRaw = cells[1].trim()
        val amountRaw = cells[2].trim()
        val dateRaw = cells[3].trim()
        val note = cells[4].trim().ifEmpty { null }
        val scheduleTransferId = cells[5].trim()
        val dueRaw = cells[6].trim()
        val label = paymentLabel(typeRaw, amountRaw, dateRaw)
        val problems = mutableListOf<String>()
        if (transferId.isEmpty()) problems += "Transfer id is missing"
        val type = parsePaymentType(typeRaw)
        if (typeRaw.isEmpty()) {
            problems += "Type is missing"
        } else if (type == null) {
            problems += "Type must be Purchase, Down payment, Payment, Insurance, or Other"
        }
        val amount = parseAmount(amountRaw)
        amount.problem?.let { problems += it }
        val date = parseDate(dateRaw, "Date")
        date.problem?.let { problems += it }
        val due = if (dueRaw.isEmpty()) null else parseDate(dueRaw, "Original due date")
        if (scheduleTransferId.isEmpty() && dueRaw.isNotEmpty()) {
            problems += "Original due date requires a schedule transfer id"
        } else if (scheduleTransferId.isNotEmpty() && dueRaw.isEmpty()) {
            problems += "Generated payments need an original due date"
        } else if (scheduleTransferId.isNotEmpty()) {
            if (scheduleTransferId !in knownSchedules) {
                problems += "Unknown schedule transfer id"
            }
            due?.problem?.let { problems += it }
        }
        if (problems.isNotEmpty()) {
            return invalid(rowNumber, PaymentCsvSection.PAYMENT, label, problems.joinToString("; "))
        }
        if (!seenIds.add(transferId)) {
            val reason = if (transferId in existingIds) "Already imported" else "Matches an earlier row"
            return duplicate(rowNumber, PaymentCsvSection.PAYMENT, label, reason)
        }
        val dueMillis = due?.instant
        if (scheduleTransferId.isNotEmpty() && dueMillis != null) {
            if (!seenOccurrences.add(scheduleTransferId to dueMillis)) {
                return invalid(
                    rowNumber,
                    PaymentCsvSection.PAYMENT,
                    label,
                    "An entry for this schedule and due date already exists"
                )
            }
        }
        return PaymentCsvRow(
            rowNumber = rowNumber,
            section = PaymentCsvSection.PAYMENT,
            kind = PaymentCsvRowKind.NEW,
            label = label,
            reason = null,
            payment = PaymentEntryDraft(
                transferId = transferId,
                type = type!!,
                amount = amount.value!!,
                dateMillis = date.instant!!,
                note = note,
                scheduleTransferId = scheduleTransferId.ifEmpty { null },
                originalDueDateMillis = dueMillis
            )
        )
    }

    private fun invalid(
        rowNumber: Int,
        section: PaymentCsvSection,
        label: String,
        reason: String
    ) = PaymentCsvRow(rowNumber, section, PaymentCsvRowKind.INVALID, label, reason)

    private fun duplicate(
        rowNumber: Int,
        section: PaymentCsvSection,
        label: String,
        reason: String
    ) = PaymentCsvRow(rowNumber, section, PaymentCsvRowKind.DUPLICATE, label, reason)

    private fun paymentLabel(type: String, amount: String, date: String): String {
        return "${type.ifBlank { "Payment" }} · ${amount.ifBlank { "—" }} · ${date.ifBlank { "—" }}"
    }

    private fun scheduleLabel(type: String, frequency: String, amount: String): String {
        return "${type.ifBlank { "Schedule" }} · ${frequency.ifBlank { "—" }} · ${amount.ifBlank { "—" }}"
    }

    private fun sectionName(record: List<String>): String? {
        val name = record.firstOrNull()?.trim()?.lowercase(Locale.US) ?: return null
        if (name != PaymentCsvWriter.PAYMENTS_SECTION && name != PaymentCsvWriter.SCHEDULES_SECTION) {
            return null
        }
        if (record.drop(1).any { it.isNotBlank() }) return null
        return name
    }

    private fun headersMatch(record: List<String>, expected: List<String>): Boolean {
        if (record.size != expected.size) return false
        return record.map { it.trim().lowercase(Locale.US) } == expected
    }

    private data class AmountField(val value: Double?, val problem: String?)

    private data class DateField(val instant: Long?, val problem: String?)

    private fun parseAmount(raw: String): AmountField {
        if (raw.isBlank()) return AmountField(null, "Amount is missing")
        val text = raw.trim().removePrefix("$").trim().replace(",", "")
        val value = text.toDoubleOrNull()
        if (value == null || !value.isFinite()) {
            return AmountField(null, "Amount is not a valid number")
        }
        if (value <= 0.0) return AmountField(null, "Amount must be greater than zero")
        return AmountField(value, null)
    }

    private fun parsePaymentType(raw: String): PaymentType? {
        return when (normalizeToken(raw)) {
            "purchase" -> PaymentType.PURCHASE
            "down payment" -> PaymentType.DOWN_PAYMENT
            "payment" -> PaymentType.PAYMENT
            "insurance" -> PaymentType.INSURANCE
            "other" -> PaymentType.OTHER
            else -> null
        }
    }

    private fun parseScheduleType(raw: String): RecurringPaymentType? {
        return when (parsePaymentType(raw)) {
            PaymentType.PAYMENT -> RecurringPaymentType.PAYMENT
            PaymentType.INSURANCE -> RecurringPaymentType.INSURANCE
            else -> null
        }
    }

    private fun parseFrequency(raw: String): RecurringFrequency? {
        return when (normalizeToken(raw)) {
            "monthly" -> RecurringFrequency.MONTHLY
            "every 6 months" -> RecurringFrequency.EVERY_6_MONTHS
            "yearly" -> RecurringFrequency.YEARLY
            else -> null
        }
    }

    private fun parseActive(raw: String): Boolean? {
        return when (raw.trim().lowercase(Locale.US)) {
            "true", "yes", "1" -> true
            "false", "no", "0" -> false
            else -> null
        }
    }

    private fun normalizeToken(raw: String): String {
        return raw.trim().lowercase(Locale.US).replace('_', ' ').replace(Regex("\\s+"), " ")
    }

    private fun parseDate(raw: String, label: String): DateField {
        if (raw.isBlank()) return DateField(null, "$label is missing")
        val instant = parseInstant(raw) ?: return DateField(null, "$label could not be parsed")
        return DateField(localMidnight(instant), null)
    }

    private fun localMidnight(millis: Long): Long {
        val calendar = Calendar.getInstance()
        calendar.timeInMillis = millis
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        return calendar.timeInMillis
    }

    private fun parseInstant(text: String): Long? {
        if (EPOCH.matches(text)) return text.toLongOrNull()
        for (pattern in DATE_PATTERNS) {
            try {
                val format = SimpleDateFormat(pattern.pattern, Locale.US)
                format.isLenient = false
                if (pattern.utc) format.timeZone = TimeZone.getTimeZone("UTC")
                val position = ParsePosition(0)
                val parsed = format.parse(text, position) ?: continue
                if (position.index == text.length) return parsed.time
            } catch (_: IllegalArgumentException) {
                // This runtime does not support the pattern.
            }
        }
        return null
    }

    private fun readRecords(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val fields = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var closed = false
        fun finishField() {
            fields.add(field.toString())
            field.clear()
            closed = false
        }
        fun finishRow() {
            if (fields.isNotEmpty() || field.isNotEmpty() || closed) {
                finishField()
                rows.add(fields.toList())
                fields.clear()
            }
        }
        var index = 0
        while (index < text.length) {
            val character = text[index++]
            when {
                quoted && character == '"' -> {
                    if (text.getOrNull(index) == '"') {
                        field.append('"')
                        index++
                    } else {
                        quoted = false
                        closed = true
                    }
                }
                quoted -> field.append(character)
                character == ',' -> finishField()
                character == '\r' || character == '\n' -> {
                    if (character == '\r' && text.getOrNull(index) == '\n') index++
                    finishRow()
                }
                character == '"' && field.isEmpty() && !closed -> quoted = true
                else -> {
                    if (closed || character == '"') {
                        throw IllegalArgumentException("Malformed CSV quoting")
                    }
                    field.append(character)
                }
            }
        }
        if (quoted) throw IllegalArgumentException("Unclosed quoted field")
        finishRow()
        return rows
    }

    private data class DatePattern(val pattern: String, val utc: Boolean)

    private val EPOCH = Regex("^-?\\d+$")

    private val DATE_PATTERNS = listOf(
        DatePattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", utc = false),
        DatePattern("yyyy-MM-dd'T'HH:mm:ssXXX", utc = false),
        DatePattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", utc = true),
        DatePattern("yyyy-MM-dd'T'HH:mm:ss'Z'", utc = true),
        DatePattern("yyyy-MM-dd'T'HH:mm:ss.SSS", utc = false),
        DatePattern("yyyy-MM-dd'T'HH:mm:ss", utc = false),
        DatePattern("yyyy-MM-dd HH:mm:ss", utc = false),
        DatePattern("MM/dd/yyyy HH:mm:ss", utc = false),
        DatePattern("MM/dd/yyyy", utc = false),
        DatePattern("M/d/yyyy", utc = false),
        DatePattern("yyyy-MM-dd", utc = false),
        DatePattern("yyyy/MM/dd", utc = false)
    )
}
