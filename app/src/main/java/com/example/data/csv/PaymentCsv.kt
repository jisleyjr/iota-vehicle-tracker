package com.example.data.csv

import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPaymentType

/**
 * One logged payment row from a payments CSV.
 *
 * [scheduleTransferId] and [originalDueDateMillis] are both set for a generated entry and both
 * empty for a manual entry. The schedule id is the schedule's stable transfer id, not its Room id.
 */
data class PaymentEntryDraft(
    val transferId: String,
    val type: PaymentType,
    val amount: Double,
    val dateMillis: Long,
    val note: String?,
    val scheduleTransferId: String?,
    val originalDueDateMillis: Long?
)

/** One recurring schedule row from a payments CSV. */
data class PaymentScheduleDraft(
    val transferId: String,
    val type: RecurringPaymentType,
    val amount: Double,
    val frequency: RecurringFrequency,
    val dayOfMonth: Int,
    val startDateMillis: Long,
    val nextDueDateMillis: Long,
    val active: Boolean,
    val note: String?
)

/**
 * Transfer ids and generated occurrences already stored for any vehicle.
 * Transfer ids are unique per table, so a second import of the same file skips those rows.
 * [occurrences] pairs a schedule transfer id with the original due date so a generated bill is
 * not imported again under a new transfer id.
 */
data class PaymentCsvExisting(
    val paymentTransferIds: Set<String> = emptySet(),
    val scheduleTransferIds: Set<String> = emptySet(),
    val occurrences: Set<Pair<String, Long>> = emptySet()
)

enum class PaymentCsvSection {
    PAYMENT,
    SCHEDULE
}

enum class PaymentCsvRowKind {
    NEW,
    DUPLICATE,
    INVALID
}

data class PaymentCsvRow(
    val rowNumber: Int,
    val section: PaymentCsvSection,
    val kind: PaymentCsvRowKind,
    val label: String,
    val reason: String?,
    val payment: PaymentEntryDraft? = null,
    val schedule: PaymentScheduleDraft? = null
)

data class PaymentCsvPreview(
    val rows: List<PaymentCsvRow>
) {
    val newCount: Int get() = rows.count { it.kind == PaymentCsvRowKind.NEW }
    val duplicateCount: Int get() = rows.count { it.kind == PaymentCsvRowKind.DUPLICATE }
    val invalidCount: Int get() = rows.count { it.kind == PaymentCsvRowKind.INVALID }

    fun statusLabel(): String {
        val duplicates = if (duplicateCount == 1) "1 duplicate" else "$duplicateCount duplicates"
        val invalid = if (invalidCount == 1) "1 invalid" else "$invalidCount invalid"
        return "$newCount new · $duplicates · $invalid"
    }

    fun importablePayments(): List<PaymentEntryDraft> {
        return rows.mapNotNull { row ->
            if (row.kind == PaymentCsvRowKind.NEW) row.payment else null
        }
    }

    fun importableSchedules(): List<PaymentScheduleDraft> {
        return rows.mapNotNull { row ->
            if (row.kind == PaymentCsvRowKind.NEW) row.schedule else null
        }
    }
}

sealed class PaymentCsvParseResult {
    data class Ok(val preview: PaymentCsvPreview) : PaymentCsvParseResult()
    data class Error(val message: String) : PaymentCsvParseResult()
}

/** How many rows a single import transaction inserted. */
data class PaymentImportInsert(
    val payments: Int,
    val schedules: Int
)

data class PaymentImportCommit(
    val paymentsImported: Int,
    val schedulesImported: Int,
    val duplicates: Int,
    val invalid: Int
) {
    fun message(): String {
        val payments = if (paymentsImported == 1) "1 payment" else "$paymentsImported payments"
        val schedules = if (schedulesImported == 1) "1 schedule" else "$schedulesImported schedules"
        val skippedDuplicates = if (duplicates == 1) "1 duplicate" else "$duplicates duplicates"
        val skippedInvalid = if (invalid == 1) "1 invalid" else "$invalid invalid"
        return "Imported $payments and $schedules, skipped $skippedDuplicates and $skippedInvalid"
    }
}
