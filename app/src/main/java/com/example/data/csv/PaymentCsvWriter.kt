package com.example.data.csv

import com.example.data.model.Payment
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Per-vehicle payments CSV. Fill-up and service files are separate and are not written here.
 *
 * The file has no version row. The section names and their headers identify it, the same way the
 * fill-up and service CSVs are identified by their headers. Sections are always both present:
 *
 * ```
 * payments
 * transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date
 * schedules
 * transfer_id,type,amount,frequency,day_of_month,start_date,next_due_date,active,note
 * ```
 *
 * Payment `type` is Purchase, Down payment, Payment, Insurance, or Other. Schedule `type` is
 * Payment or Insurance. `frequency` is Monthly, Every 6 months, or Yearly. Dates are `MM/dd/yyyy`.
 * `active` is true or false. `transfer_id` is the stable id stored on the row. A generated payment
 * repeats its schedule's transfer id and the original due date so a later import does not ask
 * catch-up to create that occurrence again. Notes are quoted when they contain a comma, quote,
 * or line break.
 */
object PaymentCsvWriter {
    const val PAYMENTS_SECTION = "payments"
    const val SCHEDULES_SECTION = "schedules"
    const val PAYMENTS_HEADER =
        "transfer_id,type,amount,date,note,schedule_transfer_id,original_due_date"
    const val SCHEDULES_HEADER =
        "transfer_id,type,amount,frequency,day_of_month,start_date,next_due_date,active,note"

    fun write(payments: List<Payment>, schedules: List<RecurringPayment>): String {
        val schedulesById = schedules.associateBy { it.id }
        return buildString {
            appendLine(PAYMENTS_SECTION)
            appendLine(PAYMENTS_HEADER)
            for (payment in payments) {
                val schedule = payment.recurringId?.let { schedulesById[it] }
                if (payment.recurringId != null && schedule == null) {
                    error(
                        "Payment ${payment.transferId} is linked to schedule ${payment.recurringId}, " +
                            "which is not in this export"
                    )
                }
                val fields = listOf(
                    payment.transferId,
                    payment.type.toCsvLabel(),
                    number(payment.amount),
                    formatDay(payment.date),
                    payment.note.orEmpty(),
                    schedule?.transferId.orEmpty(),
                    if (schedule == null) "" else payment.originalDueDate?.let(::formatDay).orEmpty()
                )
                appendLine(fields.joinToString(",") { escape(it) })
            }
            appendLine(SCHEDULES_SECTION)
            appendLine(SCHEDULES_HEADER)
            for (schedule in schedules) {
                val fields = listOf(
                    schedule.transferId,
                    schedule.type.toCsvLabel(),
                    number(schedule.amount),
                    schedule.frequency.toCsvLabel(),
                    schedule.dayOfMonth.toString(),
                    formatDay(schedule.startDate),
                    formatDay(schedule.nextDueDate),
                    if (schedule.active) "true" else "false",
                    schedule.note.orEmpty()
                )
                appendLine(fields.joinToString(",") { escape(it) })
            }
        }
    }

    fun suggestedFileName(make: String, model: String, year: Int): String {
        val slug = "${make.trim()}-${model.trim()}-$year"
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .ifBlank { "vehicle" }
        return "$slug-payments.csv"
    }

    fun summaryLabel(paymentCount: Int, scheduleCount: Int): String {
        val payments = if (paymentCount == 1) "1 payment" else "$paymentCount payments"
        val schedules = if (scheduleCount == 1) "1 schedule" else "$scheduleCount schedules"
        return "$payments · $schedules · sections: payments, schedules"
    }

    private fun PaymentType.toCsvLabel(): String = when (this) {
        PaymentType.PURCHASE -> "Purchase"
        PaymentType.DOWN_PAYMENT -> "Down payment"
        PaymentType.PAYMENT -> "Payment"
        PaymentType.INSURANCE -> "Insurance"
        PaymentType.OTHER -> "Other"
    }

    private fun RecurringPaymentType.toCsvLabel(): String = when (this) {
        RecurringPaymentType.PAYMENT -> "Payment"
        RecurringPaymentType.INSURANCE -> "Insurance"
    }

    private fun RecurringFrequency.toCsvLabel(): String = when (this) {
        RecurringFrequency.MONTHLY -> "Monthly"
        RecurringFrequency.EVERY_6_MONTHS -> "Every 6 months"
        RecurringFrequency.YEARLY -> "Yearly"
    }

    private fun number(value: Double): String {
        if (!value.isFinite()) return "0"
        val text = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
        return if (text == "-0") "0" else text
    }

    private fun formatDay(millis: Long): String {
        val format = SimpleDateFormat("MM/dd/yyyy", Locale.US)
        return format.format(Date(millis))
    }

    private fun escape(value: String): String {
        if (value.none { it == ',' || it == '"' || it == '\r' || it == '\n' }) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }
}
