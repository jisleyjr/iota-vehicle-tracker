package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.CustomDialogEnvelope
import com.example.data.csv.PaymentCsvPreview
import com.example.data.csv.PaymentCsvRow
import com.example.data.csv.PaymentCsvRowKind
import com.example.data.csv.PaymentCsvSection
import com.example.data.csv.PaymentCsvWriter
import com.example.data.csv.importButtonLabel

data class PendingPaymentCsvImport(
    val vehicleId: Int,
    val vehicleLabel: String,
    val fileName: String,
    val preview: PaymentCsvPreview
)

@Composable
fun ImportPaymentCsvPreviewDialog(
    vehicleLabel: String,
    fileName: String,
    preview: PaymentCsvPreview,
    onDismiss: () -> Unit,
    onImport: () -> Unit
) {
    CustomDialogEnvelope(
        title = "Import Payments (CSV)",
        subtitle = vehicleLabel,
        onDismiss = onDismiss,
        onSave = onImport,
        saveButtonText = importButtonLabel(preview.newCount),
        saveEnabled = preview.newCount > 0,
        saveButtonTag = "import_payment_rows_button"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("import_payment_preview_dialog")
        ) {
            FileChip(fileName)
            Spacer(modifier = Modifier.height(10.dp))
            StatusPill(preview.statusLabel())
            Spacer(modifier = Modifier.height(12.dp))
            PreviewRows(preview.rows)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Payments: ${PaymentCsvWriter.PAYMENTS_HEADER}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline
            )
            Text(
                text = "Schedules: ${PaymentCsvWriter.SCHEDULES_HEADER}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

@Composable
private fun FileChip(fileName: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Outlined.Description,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = fileName,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun StatusPill(label: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("payment_import_status"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondary)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            color = MaterialTheme.colorScheme.secondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun PreviewRows(rows: List<PaymentCsvRow>) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 300.dp)
            .verticalScroll(rememberScrollState())
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        rows.forEachIndexed { index, row ->
            if (index > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
            }
            PreviewRow(row)
        }
    }
}

@Composable
private fun PreviewRow(row: PaymentCsvRow) {
    val background = when (row.kind) {
        PaymentCsvRowKind.INVALID -> MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
        PaymentCsvRowKind.DUPLICATE -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f)
        PaymentCsvRowKind.NEW -> Color.Transparent
    }
    val section = if (row.section == PaymentCsvSection.SCHEDULE) "Schedule" else "Payment"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(background)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = "$section ${row.rowNumber}: ${row.label}",
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (row.reason != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (row.kind == PaymentCsvRowKind.DUPLICATE) {
                    Text(
                        text = "Duplicate",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = row.reason,
                    fontSize = 11.sp,
                    color = if (row.kind == PaymentCsvRowKind.INVALID) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}
