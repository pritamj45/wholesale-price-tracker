package com.ratebook.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ratebook.app.domain.models.CsvImportPreview
import com.ratebook.app.domain.models.CsvRowStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    lastBackupMillis: Long,
    appLockEnabled: Boolean,
    hasDemoData: Boolean,
    csvPreview: CsvImportPreview?,
    onExportProductsCsv: () -> Unit,
    onExportPurchasesCsv: () -> Unit,
    onImportPurchasesCsv: () -> Unit,
    onConfirmCsvImport: () -> Unit,
    onDismissCsvPreview: () -> Unit,
    onToggleAppLock: (Boolean) -> Unit,
    onLoadDemoData: () -> Unit,
    onClearDemoData: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sevenDaysMillis = 7L * 24L * 60L * 60L * 1000L
    val isBackupOverdue = lastBackupMillis == 0L ||
        (System.currentTimeMillis() - lastBackupMillis) > sevenDaysMillis

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Data & Settings",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (isBackupOverdue) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                }
            )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "Backup Status",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                val backupText = if (lastBackupMillis == 0L) {
                    "No backup exported yet. Export your CSV backup so purchase records stay safe if you change phones."
                } else {
                    val fmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
                    val formatted = fmt.format(Date(lastBackupMillis))
                    if (isBackupOverdue) {
                        "Last backup: $formatted (over 7 days ago — please back up soon)"
                    } else {
                        "Last backup: $formatted"
                    }
                }
                Text(text = backupText, style = MaterialTheme.typography.bodyMedium)
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "CSV Backup & Restore",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "100% offline. Files are saved under your control via Android Storage Access Framework.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onExportPurchasesCsv, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Purchase History CSV")
                }
                OutlinedButton(onClick = onExportProductsCsv, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Products CSV")
                }
                OutlinedButton(onClick = onImportPurchasesCsv, modifier = Modifier.fillMaxWidth()) {
                    Text("Import Purchases CSV (Preview & Validate)")
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Illustrative Demo Dataset (20 Products)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Load 20 sample wholesale grocery items (dals, rice, oils, packaged goods) with multi-supplier history. Demo prices are illustrative and can be removed anytime without affecting your real records.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onLoadDemoData,
                        enabled = !hasDemoData
                    ) {
                        Text(if (hasDemoData) "Demo Loaded" else "Load Demo Data")
                    }
                    OutlinedButton(
                        onClick = onClearDemoData,
                        enabled = hasDemoData
                    ) {
                        Text("Remove Demo Data")
                    }
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Optional App Lock",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Use your phone's fingerprint, face, or PIN when opening RateBook.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = appLockEnabled,
                    onCheckedChange = onToggleAppLock
                )
            }
        }
    }

    if (csvPreview != null) {
        AlertDialog(
            onDismissRequest = onDismissCsvPreview,
            title = { Text("CSV Import Preview") },
            text = {
                Column {
                    Text(
                        text = "Ready to import: ${csvPreview.validCount} | Duplicates skipped: ${csvPreview.duplicateCount} | Errors: ${csvPreview.errorCount}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(csvPreview.rows) { row ->
                            val statusLabel = when (row.status) {
                                CsvRowStatus.VALID_NEW -> "NEW"
                                CsvRowStatus.DUPLICATE_SKIP -> "DUPLICATE"
                                CsvRowStatus.ERROR -> "ERROR"
                            }
                            Text(
                                text = "Line ${row.lineNumber}: ${row.productName} [$statusLabel] — ${row.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = when (row.status) {
                                    CsvRowStatus.ERROR -> MaterialTheme.colorScheme.error
                                    CsvRowStatus.DUPLICATE_SKIP -> MaterialTheme.colorScheme.onSurfaceVariant
                                    CsvRowStatus.VALID_NEW -> MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmCsvImport,
                    enabled = csvPreview.validCount > 0
                ) {
                    Text("Import ${csvPreview.validCount} Rows")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissCsvPreview) {
                    Text("Cancel")
                }
            }
        )
    }
}
