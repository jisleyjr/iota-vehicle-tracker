package com.example.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.CustomDialogEnvelope
import com.example.EmptyLogsState
import com.example.data.model.Payment
import com.example.data.model.PaymentType
import com.example.data.model.RecurringFrequency
import com.example.data.model.RecurringPayment
import com.example.data.model.RecurringPaymentType
import com.example.data.payments.OwnershipCost
import com.example.data.payments.formatCentsPerMile
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PaymentDraft(
    val type: PaymentType,
    val amount: Double,
    val date: Long,
    val note: String?
)

data class NewScheduleDraft(
    val type: RecurringPaymentType,
    val amount: Double,
    val frequency: RecurringFrequency,
    val dayOfMonth: Int,
    val startDate: Long,
    val note: String?
)

data class ScheduleEditDraft(
    val type: RecurringPaymentType,
    val amount: Double,
    val frequency: RecurringFrequency,
    val dayOfMonth: Int,
    val note: String?
)

internal fun parsePositiveFiniteAmount(text: String): Double? {
    val value = text.trim().toDoubleOrNull() ?: return null
    if (!value.isFinite() || value <= 0.0) return null
    return value
}

internal fun PaymentType.displayName(): String = when (this) {
    PaymentType.PURCHASE -> "Purchase"
    PaymentType.DOWN_PAYMENT -> "Down payment"
    PaymentType.PAYMENT -> "Payment"
    PaymentType.INSURANCE -> "Insurance"
    PaymentType.OTHER -> "Other"
}

internal fun PaymentType.recurringType(): RecurringPaymentType? = when (this) {
    PaymentType.PAYMENT -> RecurringPaymentType.PAYMENT
    PaymentType.INSURANCE -> RecurringPaymentType.INSURANCE
    PaymentType.PURCHASE, PaymentType.DOWN_PAYMENT, PaymentType.OTHER -> null
}

internal fun RecurringPaymentType.displayName(): String = when (this) {
    RecurringPaymentType.PAYMENT -> "Payment"
    RecurringPaymentType.INSURANCE -> "Insurance"
}

internal fun RecurringFrequency.displayName(): String = when (this) {
    RecurringFrequency.MONTHLY -> "Monthly"
    RecurringFrequency.EVERY_6_MONTHS -> "Every 6 months"
    RecurringFrequency.YEARLY -> "Yearly"
}

internal fun formatOwnershipCents(centsPerMile: Double?): String {
    val formatted = formatCentsPerMile(centsPerMile)
    return if (centsPerMile == null) formatted else "$formatted¢"
}

@Composable
fun OwnershipCostRow(
    cost: OwnershipCost,
    onTotalCostClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .background(
                color = MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp)
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        CostFigure(
            title = "Total cost",
            value = formatPaymentCurrency(cost.totalCost),
            modifier = Modifier
                .weight(1f)
                .testTag("total_cost_tile")
                .clickable(
                    onClickLabel = "Open cost breakdown",
                    role = Role.Button,
                    onClick = onTotalCostClick
                ),
            emphasize = true
        )
        CostFigure(
            title = "¢/mile",
            value = formatOwnershipCents(cost.centsPerMile),
            valueTag = "cents_per_mile_value",
            modifier = Modifier
                .weight(1f)
                .testTag("cents_per_mile_tile")
        )
        CostFigure(
            title = "Paid to date",
            value = formatPaymentCurrency(cost.paidToDate),
            modifier = Modifier
                .weight(1f)
                .testTag("paid_to_date_tile")
        )
    }
}

@Composable
private fun CostFigure(
    title: String,
    value: String,
    modifier: Modifier = Modifier,
    valueTag: String? = null,
    emphasize: Boolean = false
) {
    Column(
        modifier = modifier
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title.uppercase(),
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = if (emphasize) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onBackground
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = if (valueTag == null) Modifier else Modifier.testTag(valueTag)
        )
    }
}

@Composable
fun CostBreakdownDialog(
    vehicleLabel: String,
    cost: OwnershipCost,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .padding(16.dp)
                .testTag("cost_breakdown_dialog"),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cost breakdown",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = vehicleLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    androidx.compose.material3.IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                BreakdownLine("Payments", formatPaymentCurrency(cost.paymentsExcludingInsurance), "breakdown_payments")
                BreakdownLine("Insurance", formatPaymentCurrency(cost.insuranceTotal), "breakdown_insurance")
                BreakdownLine("Fuel", formatPaymentCurrency(cost.fuelTotal), "breakdown_fuel")
                BreakdownLine("Service", formatPaymentCurrency(cost.maintenanceTotal), "breakdown_service")
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                BreakdownLine("Total", formatPaymentCurrency(cost.totalCost), "breakdown_total", emphasize = true)
                BreakdownLine("Miles", formatTripMiles(cost.milesDriven), "breakdown_miles")
                BreakdownLine("¢/mi", formatOwnershipCents(cost.centsPerMile), "breakdown_cents")
            }
        }
    }
}

@Composable
private fun BreakdownLine(
    label: String,
    value: String,
    tag: String,
    emphasize: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontWeight = if (emphasize) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = value,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun HidePaymentsDialog(
    hasActiveSchedules: Boolean,
    onHideAndKeep: () -> Unit,
    onHideAndStop: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("hide_payments_dialog"),
        title = { Text("Hide Payments tab?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Your logged payments stay in total cost.")
                if (hasActiveSchedules) {
                    TextButton(
                        onClick = onHideAndKeep,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hide_keep_schedules")
                    ) {
                        Text("Hide and keep schedules")
                    }
                    TextButton(
                        onClick = onHideAndStop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("hide_stop_schedules")
                    ) {
                        Text("Hide and stop schedules")
                    }
                } else {
                    TextButton(
                        onClick = onHideAndKeep,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confirm_hide_payments")
                    ) {
                        Text("Hide")
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("cancel_hide_payments")
                ) {
                    Text("Cancel")
                }
            }
        },
        confirmButton = {}
    )
}

@Composable
fun PaymentsContent(
    payments: List<Payment>,
    schedules: List<RecurringPayment>,
    exportEnabled: Boolean,
    onImportClick: () -> Unit,
    onExportClick: () -> Unit,
    onEditPayment: (Payment) -> Unit,
    onEditSchedule: (RecurringPayment) -> Unit,
    onStopSchedule: (RecurringPayment) -> Unit,
    modifier: Modifier = Modifier
) {
    val orderedSchedules = remember(schedules) {
        schedules.sortedWith(
            compareByDescending<RecurringPayment> { it.active }
                .thenByDescending { it.startDate }
                .thenByDescending { it.id }
        )
    }
    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Payments",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("payments_header")
            )
            com.example.CsvActionsButton(exportEnabled, onImportClick, onExportClick)
        }
        if (payments.isEmpty() && orderedSchedules.isEmpty()) {
            EmptyLogsState(
                title = "No Payments",
                subtitle = "Tap '+ Add Payment' below or choose Import CSV from the CSV menu.",
                icon = Icons.Outlined.Payments
            )
        } else {
            androidx.compose.foundation.lazy.LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 80.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("payments_list")
            ) {
                if (orderedSchedules.isNotEmpty()) {
                    item(key = "schedules-header") {
                        Text(
                            text = "Schedules",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("schedules_header")
                        )
                    }
                    items(
                        count = orderedSchedules.size,
                        key = { "schedule-${orderedSchedules[it].id}" }
                    ) { index ->
                        val schedule = orderedSchedules[index]
                        ScheduleCard(
                            schedule = schedule,
                            onEdit = { onEditSchedule(schedule) },
                            onStop = { onStopSchedule(schedule) }
                        )
                    }
                }
                if (payments.isEmpty()) {
                    item(key = "payments-empty") {
                        EmptyLogsState(
                            title = "No Payments",
                            subtitle = "Logged payments will show up here. A schedule adds them when they are due.",
                            icon = Icons.Outlined.Payments
                        )
                    }
                } else {
                    items(
                        count = payments.size,
                        key = { "payment-${payments[it].id}" }
                    ) { index ->
                        PaymentCard(
                            payment = payments[index],
                            onEdit = { onEditPayment(payments[index]) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PaymentCard(
    payment: Payment,
    onEdit: () -> Unit
) {
    val formattedDate = remember(payment.date) { formatPaymentDate(payment.date) }
    val note = payment.note?.takeIf { it.isNotBlank() }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("payment_card_${payment.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Payments,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = payment.type.displayName(),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = formatPaymentCurrency(payment.amount),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                    TextButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_payment_${payment.id}"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(text = "Edit", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (note == null) formattedDate else "$formattedDate · $note",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.outline,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (payment.recurringId != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Auto",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .testTag("payment_auto_${payment.id}")
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleCard(
    schedule: RecurringPayment,
    onEdit: () -> Unit,
    onStop: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("schedule_card_${schedule.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, top = 10.dp, end = 8.dp, bottom = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = schedule.type.displayName(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatPaymentCurrency(schedule.amount),
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = scheduleSummary(schedule),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.outline,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!schedule.active) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Stopped",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .testTag("schedule_stopped_${schedule.id}")
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("edit_schedule_${schedule.id}"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("Edit", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                if (schedule.active) {
                    TextButton(
                        onClick = onStop,
                        modifier = Modifier.testTag("stop_schedule_${schedule.id}"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text("Stop", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun scheduleSummary(schedule: RecurringPayment): String {
    val note = schedule.note?.takeIf { it.isNotBlank() }
    val status = if (schedule.active) "Next ${formatPaymentDate(schedule.nextDueDate)}" else null
    return listOfNotNull(schedule.frequency.displayName(), status, note).joinToString(" · ")
}

@Composable
fun PaymentFormDialog(
    existing: Payment?,
    onDismiss: () -> Unit,
    onSave: (PaymentDraft) -> Unit,
    onSaveSchedule: (NewScheduleDraft) -> Unit,
    onDelete: (() -> Unit)?,
    initialDateMillis: Long
) {
    var type by remember(existing?.id) { mutableStateOf(existing?.type ?: PaymentType.PAYMENT) }
    var amountText by remember(existing?.id) {
        mutableStateOf(existing?.amount?.let(::formatEditableAmount).orEmpty())
    }
    var note by remember(existing?.id) { mutableStateOf(existing?.note.orEmpty()) }
    var repeat by remember(existing?.id) { mutableStateOf(false) }
    var frequency by remember(existing?.id) { mutableStateOf(RecurringFrequency.MONTHLY) }
    var dateTimestamp by remember(existing?.id) {
        mutableStateOf(startOfDay(existing?.date ?: initialDateMillis))
    }
    var amountError by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val repeatEligible = existing == null && type.recurringType() != null
    val editing = existing != null && onDelete != null

    if (showDeleteConfirm && onDelete != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            modifier = Modifier.testTag("delete_payment_confirm"),
            title = { Text("Delete payment?") },
            text = { Text("Are you sure you want to delete this payment? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = onDelete,
                    modifier = Modifier.testTag("confirm_delete_payment"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.testTag("cancel_delete_payment")
                ) {
                    Text("Cancel")
                }
            }
        )
        return
    }

    CustomDialogEnvelope(
        title = if (editing) "Edit Payment" else "Log Payment",
        subtitle = if (existing?.recurringId != null) "Auto" else null,
        onDismiss = onDismiss,
        saveButtonTag = "save_payment_button",
        onSave = {
            val amount = parsePositiveFiniteAmount(amountText)
            amountError = amount == null
            if (amount != null) {
                val cleanNote = note.trim().ifBlank { null }
                val recurring = if (repeatEligible && repeat) type.recurringType() else null
                if (recurring != null) {
                    onSaveSchedule(
                        NewScheduleDraft(
                            type = recurring,
                            amount = amount,
                            frequency = frequency,
                            dayOfMonth = dayOfMonth(dateTimestamp),
                            startDate = dateTimestamp,
                            note = cleanNote
                        )
                    )
                } else {
                    onSave(
                        PaymentDraft(
                            type = type,
                            amount = amount,
                            date = dateTimestamp,
                            note = cleanNote
                        )
                    )
                }
            }
        }
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
        ) {
            TypeMenu(
                label = "Type",
                value = type.displayName(),
                menuTag = "payment_type_menu",
                options = PaymentType.entries
            ) { selected ->
                type = selected
                if (selected.recurringType() == null) repeat = false
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = it
                    amountError = false
                },
                label = { Text("Amount") },
                isError = amountError,
                supportingText = if (amountError) {
                    { Text("Enter a positive amount") }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_amount_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            PaymentDateRow(
                dateTimestamp = dateTimestamp,
                onDateChange = { dateTimestamp = it }
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (Optional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_note_input")
            )
            if (repeatEligible) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Repeat",
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = repeat,
                        onCheckedChange = { repeat = it },
                        modifier = Modifier.testTag("payment_repeat_switch")
                    )
                }
                if (repeat) {
                    Text(
                        text = "Adds this payment on a schedule, starting on the date above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FrequencyMenu(
                        frequency = frequency,
                        onSelect = { frequency = it }
                    )
                }
            }
            if (editing) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("delete_payment_button"),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = androidx.compose.foundation.BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Delete payment", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun ScheduleFormDialog(
    schedule: RecurringPayment,
    onDismiss: () -> Unit,
    onSave: (ScheduleEditDraft) -> Unit
) {
    var type by remember(schedule.id) { mutableStateOf(schedule.type) }
    var amountText by remember(schedule.id) { mutableStateOf(formatEditableAmount(schedule.amount)) }
    var frequency by remember(schedule.id) { mutableStateOf(schedule.frequency) }
    var dayText by remember(schedule.id) { mutableStateOf(schedule.dayOfMonth.toString()) }
    var note by remember(schedule.id) { mutableStateOf(schedule.note.orEmpty()) }
    var amountError by remember { mutableStateOf(false) }
    var dayError by remember { mutableStateOf(false) }

    CustomDialogEnvelope(
        title = "Edit schedule",
        subtitle = if (schedule.active) {
            "Next ${formatPaymentDate(schedule.nextDueDate)}"
        } else {
            "Stopped"
        },
        onDismiss = onDismiss,
        saveButtonTag = "save_schedule_button",
        onSave = {
            val amount = parsePositiveFiniteAmount(amountText)
            val day = dayText.trim().toIntOrNull()
            amountError = amount == null
            dayError = day == null || day !in 1..31
            if (amount != null && day != null && day in 1..31) {
                onSave(
                    ScheduleEditDraft(
                        type = type,
                        amount = amount,
                        frequency = frequency,
                        dayOfMonth = day,
                        note = note.trim().ifBlank { null }
                    )
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
        ) {
            TypeMenu(
                label = "Type",
                value = type.displayName(),
                menuTag = "schedule_type_menu",
                options = listOf(PaymentType.PAYMENT, PaymentType.INSURANCE)
            ) { selected ->
                type = selected.recurringType() ?: type
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = it
                    amountError = false
                },
                label = { Text("Amount") },
                isError = amountError,
                supportingText = if (amountError) {
                    { Text("Enter a positive amount") }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_amount_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            FrequencyMenu(frequency = frequency, onSelect = { frequency = it })
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = dayText,
                onValueChange = {
                    dayText = it
                    dayError = false
                },
                label = { Text("Day of month") },
                isError = dayError,
                supportingText = if (dayError) {
                    { Text("Enter a day from 1 to 31") }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_day_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (Optional)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("schedule_note_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Starts ${formatPaymentDate(schedule.startDate)}. Changes apply to future payments.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TypeMenu(
    label: String,
    value: String,
    menuTag: String,
    options: List<PaymentType>,
    onSelect: (PaymentType) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(menuTag),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = value,
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.displayName()) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                        modifier = Modifier.testTag("payment_type_${option.name}")
                    )
                }
            }
        }
    }
}

@Composable
private fun FrequencyMenu(
    frequency: RecurringFrequency,
    onSelect: (RecurringFrequency) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Repeats",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { expanded = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_frequency_menu"),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = frequency.displayName(),
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold
                )
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                RecurringFrequency.entries.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option.displayName()) },
                        onClick = {
                            expanded = false
                            onSelect(option)
                        },
                        modifier = Modifier.testTag("payment_frequency_${option.name}")
                    )
                }
            }
        }
    }
}

@Composable
private fun PaymentDateRow(
    dateTimestamp: Long,
    onDateChange: (Long) -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Date: ${formatPaymentDate(dateTimestamp)}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold
        )
        TextButton(
            onClick = {
                val calendar = Calendar.getInstance().apply { timeInMillis = dateTimestamp }
                DatePickerDialog(
                    context,
                    { _, year, month, dayOfMonth ->
                        onDateChange(localMidnight(year, month, dayOfMonth))
                    },
                    calendar.get(Calendar.YEAR),
                    calendar.get(Calendar.MONTH),
                    calendar.get(Calendar.DAY_OF_MONTH)
                ).show()
            },
            modifier = Modifier.testTag("payment_change_date")
        ) {
            Icon(
                imageVector = Icons.Default.CalendarToday,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Change Date")
        }
    }
}

private fun formatPaymentCurrency(amount: Double): String {
    return NumberFormat.getCurrencyInstance(Locale.getDefault()).format(amount)
}

private fun formatPaymentDate(timestamp: Long): String {
    return SimpleDateFormat("MM/dd/yyyy", Locale.getDefault()).format(Date(timestamp))
}

private fun formatTripMiles(miles: Double): String {
    val format = NumberFormat.getNumberInstance(Locale.getDefault())
    format.maximumFractionDigits = 1
    format.minimumFractionDigits = 0
    format.isGroupingUsed = true
    return format.format(miles)
}

private fun formatEditableAmount(value: Double): String {
    val asLong = value.toLong()
    return if (value == asLong.toDouble()) asLong.toString() else value.toString()
}

private fun startOfDay(timestamp: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = timestamp
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun localMidnight(year: Int, month: Int, dayOfMonth: Int): Long {
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, month)
        set(Calendar.DAY_OF_MONTH, dayOfMonth)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun dayOfMonth(timestamp: Long): Int {
    return Calendar.getInstance().apply { timeInMillis = timestamp }.get(Calendar.DAY_OF_MONTH)
}
