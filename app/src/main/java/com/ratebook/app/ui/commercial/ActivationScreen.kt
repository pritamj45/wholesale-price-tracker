package com.ratebook.app.ui.commercial

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ratebook.app.commercial.BrandConfig

@Composable
fun ActivationScreen(
    deviceCode: String,
    errorMessage: String?,
    onActivate: (String) -> Unit,
    onExplorePlans: () -> Unit,
    onDeviceCodeCopied: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activationKeyInput by remember { mutableStateOf("") }

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column {
                    Text(
                        text = BrandConfig.COMPANY_NAME,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "${BrandConfig.PRODUCT_NAME} Activation",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "This device is not authorized yet. Please contact ${BrandConfig.COMPANY_NAME} for an activation key.",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                    Text(
                        text = "RateBook works 100% offline. Share the Device Code below with ${BrandConfig.COMPANY_NAME} to receive your device-bound activation key.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Your Device Code",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = deviceCode,
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold
                        )
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(deviceCode))
                            onDeviceCodeCopied()
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy Device Code")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(deviceCode))
                            onDeviceCodeCopied()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Copy Device Code")
                    }
                }
            }

            OutlinedTextField(
                value = activationKeyInput,
                onValueChange = { activationKeyInput = it },
                label = { Text("Activation Key") },
                placeholder = { Text("Paste NXL1.... key") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Button(
                onClick = { onActivate(activationKeyInput) },
                enabled = activationKeyInput.trim().isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Activate RateBook")
            }

            if (BrandConfig.hasConfiguredContacts()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    BrandConfig.supportEmail?.let {
                        Text("Support: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    BrandConfig.supportPhone?.let {
                        Text("Phone: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    BrandConfig.websiteUrl?.let {
                        Text("Website: $it", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            TextButton(
                onClick = onExplorePlans,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Explore Plans & Pricing")
            }
        }
    }
}
