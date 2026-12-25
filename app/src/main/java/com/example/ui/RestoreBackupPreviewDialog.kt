package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.backup.GarageBackup

data class PendingBackupRestore(
    val fileName: String,
    val backup: GarageBackup
)

@Composable
fun RestoreBackupPreviewDialog(
    fileName: String,
    backup: GarageBackup,
    restoring: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val counts = backup.counts
    AlertDialog(
        onDismissRequest = { if (!restoring) onDismiss() },
        modifier = Modifier.testTag("restore_backup_dialog"),
        title = { Text("Restore this backup?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = fileName,
                    fontWeight = FontWeight.SemiBold
                )
                Text("Backup date: ${formatBackupDate(backup.exportedAt)}")
                Text("${counts.vehicles} vehicles")
                Text("${counts.fillUps} fill-ups")
                Text("${counts.serviceLogs} service logs")
                Text("${counts.payments} payments")
                if (counts.tireSets > 0 || counts.schedules > 0) {
                    Text("${counts.tireSets} tire sets · ${counts.schedules} schedules")
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Restoring replaces all current data on this device. This cannot be undone.",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .testTag("restore_replace_warning")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = !restoring,
                modifier = Modifier.testTag("confirm_restore_button"),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(if (restoring) "Restoring…" else "Replace data")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !restoring,
                modifier = Modifier.testTag("cancel_restore_button")
            ) {
                Text("Cancel")
            }
        }
    )
}
