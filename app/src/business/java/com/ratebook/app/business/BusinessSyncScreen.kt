package com.ratebook.app.business

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

/**
 * Business LAN Pairing & Manual Refresh Screen (Business flavor only).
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
    onCompletePairing: (qrJson: String, username: String, password: String, deviceName: String) -> Unit
) {
    var editableUrl by remember(serverUrl) { mutableStateOf(serverUrl) }
    var qrJson by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var deviceName by remember { mutableStateOf("Android-Counter") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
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
                        "Server identity/generation changed. Please re-pair using updated QR payload.",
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
            Button(
                onClick = onRefreshNow,
                enabled = !requiresRepairing
            ) {
                Text("Refresh Data & Permissions")
            }
        }

        Text("Device Pairing (QR Payload + Staff Login)", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = qrJson,
            onValueChange = { qrJson = it },
            label = { Text("QR Pairing JSON") },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = username,
            onValueChange = { username = it },
            label = { Text("Staff Username") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Staff Password") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedTextField(
            value = deviceName,
            onValueChange = { deviceName = it },
            label = { Text("Device Name") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Button(
            onClick = { onCompletePairing(qrJson, username, password, deviceName) },
            modifier = Modifier.fillMaxWidth(),
            enabled = qrJson.isNotBlank() && username.isNotBlank() && password.isNotBlank()
        ) {
            Text("Complete QR Pairing")
        }
    }
}
