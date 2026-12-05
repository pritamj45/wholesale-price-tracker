package com.ratebook.app.ui.commercial

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ratebook.app.commercial.BrandConfig
import com.ratebook.app.commercial.ReleaseMetadata

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    releaseMetadata: ReleaseMetadata,
    licencePlanLabel: String?,
    onBack: () -> Unit,
    onOpenPlans: () -> Unit,
    onRevisitWelcome: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About ${BrandConfig.PRODUCT_NAME}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = BrandConfig.COMPANY_NAME,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = BrandConfig.COMPANY_TAGLINE,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = BrandConfig.COMPANY_POSITIONING,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = BrandConfig.PRODUCT_NAME,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = BrandConfig.PRODUCT_CATEGORY,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "\"${BrandConfig.PRODUCT_TAGLINE}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = BrandConfig.PRODUCT_DESCRIPTION,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = BrandConfig.DEVELOPED_BY,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Release & Build Information",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text("Version: ${releaseMetadata.versionName}", style = MaterialTheme.typography.bodySmall)
                    Text("Build Number: ${releaseMetadata.buildNumber}", style = MaterialTheme.typography.bodySmall)
                    Text("Build Date (UTC): ${releaseMetadata.buildDateUtc}", style = MaterialTheme.typography.bodySmall)
                    releaseMetadata.releaseDate?.let {
                        Text("Release Date: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Platform: Android (Offline-First)", style = MaterialTheme.typography.bodySmall)
                    licencePlanLabel?.let {
                        Text("Active Licence: $it", style = MaterialTheme.typography.bodySmall)
                    }

                    BrandConfig.supportEmail?.let {
                        Text("Support Email: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    BrandConfig.supportPhone?.let {
                        Text("Support Phone: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    BrandConfig.websiteUrl?.let {
                        Text("Website: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    BrandConfig.privacyPolicyUrl?.let {
                        Text("Privacy Policy: $it", style = MaterialTheme.typography.bodySmall)
                    }
                    BrandConfig.termsUrl?.let {
                        Text("Terms & Conditions: $it", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            Button(onClick = onOpenPlans, modifier = Modifier.fillMaxWidth()) {
                Text("View Plans & Pricing")
            }
            OutlinedButton(onClick = onRevisitWelcome, modifier = Modifier.fillMaxWidth()) {
                Text("Revisit Product Introduction")
            }
        }
    }
}
