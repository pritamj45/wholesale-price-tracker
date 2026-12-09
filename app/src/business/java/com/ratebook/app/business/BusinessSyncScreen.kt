package com.ratebook.app.business

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Gate 4D: Business LAN Pairing & Manual Refresh Screen (Business flavor only).
 * No Admin user/device/license/backup/Excel management UI is exposed on mobile in v1.
 */
@Composable
fun BusinessSyncScreen(
    serverUrl: String,
    currentRole: String,
    lastSyncedVersion: Long,
    requiresRepairing: Boolean,
    onUpdateServerUrl: (String) -> Unit,
    onTestConnection: () -> Unit,
    onRefreshNow: () -> Unit,
    onScanQrPair: () -> Unit
) {
    var editableUrl by remember(serverUrl) { mutableStateOf(serverUrl) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("RateBook Business Sync", style = MaterialTheme.typography.headlineSmall)

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Role: $currentRole", style = MaterialTheme.typography.titleMedium)
                Text("Last Synced Version: $lastSyncedVersion")
                if (requiresRepairing) {
                    Text(
                        "Server identity/generation changed. Please scan the updated QR code.",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        OutlinedTextField(
            value = editableUrl,
            onValueChange = { editableUrl = it },
            label = { Text("Server URL (LAN HTTPS)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                onUpdateServerUrl(editableUrl)
                onTestConnection()
            }) {
                Text("Test Connection")
            }
            OutlinedButton(onClick = onScanQrPair) {
                Text("Scan QR / Re-Pair")
            }
        }

        Button(
            onClick = onRefreshNow,
            modifier = Modifier.fillMaxWidth(),
            enabled = !requiresRepairing
        ) {
            Text("Refresh Data & Permissions")
        }
    }
}
