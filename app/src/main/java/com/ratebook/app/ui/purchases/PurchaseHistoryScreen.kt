package com.ratebook.app.ui.purchases

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.ratebook.app.domain.models.Product
import com.ratebook.app.domain.models.PurchaseRecord
import com.ratebook.app.domain.usecases.LatestPurchaseResolver
import com.ratebook.app.domain.usecases.PriceFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PurchaseHistoryScreen(
    product: Product?,
    history: List<PurchaseRecord>,
    onBack: () -> Unit,
    onAddPurchase: (Long) -> Unit,
    onInvalidatePurchase: (recordId: Long, reason: String) -> Unit
) {
    var recordToInvalidate by remember { mutableStateOf<PurchaseRecord?>(null) }
    var invalidationReason by remember { mutableStateOf("") }

    val latestValid = remember(history) { LatestPurchaseResolver.resolveLatest(history) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(product?.name ?: "Purchase History") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            if (product != null) {
                FloatingActionButton(
                    onClick = { onAddPurchase(product.id) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Purchase")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            if (product != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = buildString {
                                append(product.name)
                                if (product.brandOrGrade.isNotBlank()) append(" · ${product.brandOrGrade}")
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (product.packSize.isNotBlank()) {
                            Text("Pack size: ${product.packSize}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (product.aliases.isNotBlank()) {
                            Text("Aliases: ${product.aliases}", style = MaterialTheme.typography.bodySmall)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (latestValid != null) {
                            Text(
                                text = "Latest: ${PriceFormatter.paiseWithUnit(latestValid.costPaise, latestValid.unit)} (${PriceFormatter.formatDate(latestValid.purchaseDateEpochDay)})",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (latestValid.isDemo) {
                                Text(
                                    text = "Illustrative demo price",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        } else {
                            Text("No valid purchase recorded yet")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Purchase History (${history.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 84.dp)
            ) {
                items(history, key = { it.id }) { record ->
                    HistoryRowCard(
                        record = record,
                        isLatest = latestValid?.id == record.id,
                        onMarkIncorrect = {
                            invalidationReason = ""
                            recordToInvalidate = record
                        }
                    )
                }
            }
        }
    }

    val target = recordToInvalidate
    if (target != null) {
        AlertDialog(
            onDismissRequest = { recordToInvalidate = null },
            icon = { Icon(Icons.Default.Warning, contentDescription = null) },
            title = { Text("Mark Purchase Incorrect") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "The original record (${PriceFormatter.paiseWithUnit(target.costPaise, target.unit)} on ${PriceFormatter.formatDate(target.purchaseDateEpochDay)}) will be preserved for audit and excluded from latest-price calculation."
                    )
                    OutlinedTextField(
                        value = invalidationReason,
                        onValueChange = { invalidationReason = it },
                        label = { Text("Reason (required)") },
                        placeholder = { Text("e.g. Wrong unit or typo") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onInvalidatePurchase(target.id, invalidationReason.trim())
                        recordToInvalidate = null
                    },
                    enabled = invalidationReason.trim().isNotEmpty()
                ) {
                    Text("Mark Incorrect")
                }
            },
            dismissButton = {
                TextButton(onClick = { recordToInvalidate = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun HistoryRowCard(
    record: PurchaseRecord,
    isLatest: Boolean,
    onMarkIncorrect: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (record.isInvalidated) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            }
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = PriceFormatter.paiseWithUnit(record.costPaise, record.unit),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (record.isInvalidated) TextDecoration.LineThrough else null
                    )
                    Text(
                        text = PriceFormatter.formatDate(record.purchaseDateEpochDay),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (isLatest) {
                        Text(
                            text = "LATEST",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (record.supplierName.isNotBlank()) {
                        Text(
                            text = record.supplierName,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (record.invoiceRef.isNotBlank()) {
                        Text(
                            text = "Inv: ${record.invoiceRef}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (record.isInvalidated) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Marked incorrect: ${record.invalidationReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onMarkIncorrect) {
                        Text("Mark Incorrect")
                    }
                }
            }
        }
    }
}
