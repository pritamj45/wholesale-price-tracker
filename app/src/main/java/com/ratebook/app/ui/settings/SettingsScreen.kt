package com.ratebook.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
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
import com.ratebook.app.data.backup.FullBackupData
import com.ratebook.app.domain.models.CsvImportPreview
import com.ratebook.app.domain.models.CsvRowStatus
import com.ratebook.app.ui.theme.RateBookThemeStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    lastBackupMillis: Long,
    appLockEnabled: Boolean,
    themeStyle: RateBookThemeStyle,
    hasDemoData: Boolean,
    deviceCode: String,
    licencePlanLabel: String?,
    csvPreview: CsvImportPreview?,
    fullBackupPreview: FullBackupData?,
    onOpenPlans: () -> Unit,
    onOpenAbout: () -> Unit,
    onExportFullBackup: () -> Unit,
    onRestoreFullBackup: () -> Unit,
    onConfirmFullBackupRestore: () -> Unit,
    onDismissFullBackupPreview: () -> Unit,
    onExportProductsCsv: () -> Unit,
    onExportPurchasesCsv: () -> Unit,
    onDownloadMerchantTemplateCsv: () -> Unit,
    onImportPurchasesCsv: () -> Unit,
    onConfirmCsvImport: () -> Unit,
    onDismissCsvPreview: () -> Unit,
    onSelectThemeStyle: (RateBookThemeStyle) -> Unit,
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

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.elevatedCardColors(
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

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Appearance & Theme",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Switch between bright counter themes or Dark Mode.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RateBookThemeStyle.entries.forEach { style ->
                        FilterChip(
                            selected = themeStyle == style,
                            onClick = { onSelectThemeStyle(style) },
                            label = { Text(style.label) }
                        )
                    }
                }
            }
        }

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Full Backup (.ratebook) & Excel/CSV",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "100% offline. Use Full Backup (.ratebook) to preserve all history, aliases, and audit timestamps with checksum verification, or CSV for Excel exchange.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onExportFullBackup, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Full Backup (.ratebook)")
                }
                OutlinedButton(onClick = onRestoreFullBackup, modifier = Modifier.fillMaxWidth()) {
                    Text("Restore Full Backup (.ratebook)")
                }
                OutlinedButton(onClick = onImportPurchasesCsv, modifier = Modifier.fillMaxWidth()) {
                    Text("Import Merchant / Backup CSV (Preview)")
                }
                OutlinedButton(
                    onClick = onDownloadMerchantTemplateCsv,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Download Sample Excel/CSV Template")
                }
                OutlinedButton(onClick = onExportPurchasesCsv, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Purchase History CSV")
                }
                OutlinedButton(onClick = onExportProductsCsv, modifier = Modifier.fillMaxWidth()) {
                    Text("Export Products CSV")
                }
            }
        }

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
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

        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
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
        ElevatedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Plans, Licence & About",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Licence: ${licencePlanLabel ?: "Not activated"} · Device: $deviceCode",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenPlans,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Plans & Pricing")
                    }
                    OutlinedButton(
                        onClick = onOpenAbout,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("About RateBook")
                    }
                }
            }
        }
    }

    if (fullBackupPreview != null) {
        AlertDialog(
            onDismissRequest = onDismissFullBackupPreview,
            title = { Text("Restore Full Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Integrity checksum verified (Schema v${fullBackupPreview.schemaVersion}).",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Products: ${fullBackupPreview.products.size} | Purchases: ${fullBackupPreview.purchases.size}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Existing records are preserved and missing records will be restored safely.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = onConfirmFullBackupRestore) {
                    Text("Restore Backup")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissFullBackupPreview) {
                    Text("Cancel")
                }
            }
        )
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
