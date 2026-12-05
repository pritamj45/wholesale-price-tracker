package com.ratebook.app.ui.commercial

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ratebook.app.commercial.AssessmentBackup
import com.ratebook.app.commercial.AssessmentDevices
import com.ratebook.app.commercial.AssessmentUsers
import com.ratebook.app.commercial.BrandConfig
import com.ratebook.app.commercial.CommercialPlan
import com.ratebook.app.commercial.NeedsAssessmentAnswers
import com.ratebook.app.commercial.NeedsAssessmentEngine
import com.ratebook.app.commercial.PlanAvailability
import com.ratebook.app.commercial.PricingCatalog
import com.ratebook.app.commercial.ReleaseMetadata

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlansScreen(
    releaseMetadata: ReleaseMetadata,
    onBack: () -> Unit,
    onSummaryCopied: () -> Unit
) {
    var answers by remember { mutableStateOf(NeedsAssessmentAnswers()) }
    val recommendation = remember(answers) { NeedsAssessmentEngine.recommend(answers) }
    var enquiryPlan by remember { mutableStateOf<CommercialPlan?>(null) }
    var showEnquiryDialog by remember { mutableStateOf(false) }

    @Suppress("DEPRECATION")
    val clipboard = LocalClipboardManager.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Plans & Pricing") },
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = BrandConfig.ATTRIBUTION,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Choose the RateBook plan that fits your wholesale shop.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            PricingCatalog.plans.forEach { plan ->
                PlanCard(
                    plan = plan,
                    onSelect = {
                        enquiryPlan = plan
                        showEnquiryDialog = true
                    }
                )
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Which RateBook plan is right for your business?",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "1. How many people need to use RateBook?",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssessmentUsers.entries.forEach { option ->
                            FilterChip(
                                selected = answers.users == option,
                                onClick = { answers = answers.copy(users = option) },
                                label = { Text(option.label) }
                            )
                        }
                    }

                    Text(
                        text = "2. Would you like your purchase records backed up automatically?",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssessmentBackup.entries.forEach { option ->
                            FilterChip(
                                selected = answers.backup == option,
                                onClick = { answers = answers.copy(backup = option) },
                                label = { Text(option.label) }
                            )
                        }
                    }

                    Text(
                        text = "3. Do multiple employees or devices need to access the same purchase records?",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssessmentDevices.entries.forEach { option ->
                            FilterChip(
                                selected = answers.devices == option,
                                onClick = { answers = answers.copy(devices = option) },
                                label = { Text(option.label) }
                            )
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = recommendation.headline,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = recommendation.whyItFits,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "Availability: ${recommendation.availabilityNote}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (recommendation.notNeededFeatures.isNotEmpty()) {
                                Text(
                                    text = "Not needed right now: ${recommendation.notNeededFeatures.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    enquiryPlan = recommendation.recommendedPlan
                                    showEnquiryDialog = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (recommendation.isCustomQuotation) {
                                        "Prepare Custom Quotation Summary"
                                    } else {
                                        "Prepare ${recommendation.recommendedPlan?.name ?: ""} Summary"
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showEnquiryDialog) {
        val summaryText = remember(enquiryPlan, answers, releaseMetadata) {
            NeedsAssessmentEngine.formatEnquirySummary(
                selectedPlan = enquiryPlan,
                answers = answers,
                versionName = releaseMetadata.versionName,
                buildNumber = releaseMetadata.buildNumber
            )
        }
        AlertDialog(
            onDismissRequest = { showEnquiryDialog = false },
            title = { Text("Plan Enquiry Summary") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = summaryText,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (BrandConfig.hasConfiguredContacts()) {
                        BrandConfig.supportEmail?.let { Text("Support Email: $it", style = MaterialTheme.typography.bodySmall) }
                        BrandConfig.supportPhone?.let { Text("Support Phone: $it", style = MaterialTheme.typography.bodySmall) }
                        BrandConfig.websiteUrl?.let { Text("Website: $it", style = MaterialTheme.typography.bodySmall) }
                    }
                    Text(
                        text = "Note: RateBook works offline. Copying this summary does not automatically send an enquiry.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    clipboard.setText(AnnotatedString(summaryText))
                    showEnquiryDialog = false
                    onSummaryCopied()
                }) {
                    Text("Copy Summary")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEnquiryDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun PlanCard(
    plan: CommercialPlan,
    onSelect: () -> Unit
) {
    val border = if (plan.isSubtlyHighlighted) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        null
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Surface(
            border = border,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = plan.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Surface(
                        color = when (plan.availability) {
                            PlanAvailability.AVAILABLE_NOW -> MaterialTheme.colorScheme.primaryContainer
                            PlanAvailability.COMING_SOON -> MaterialTheme.colorScheme.secondaryContainer
                            PlanAvailability.PLANNED_ENQUIRY_ONLY -> MaterialTheme.colorScheme.surfaceVariant
                        },
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            text = plan.availability.badgeLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = plan.statusSubtext,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )

                Text(
                    text = plan.initialPriceDisplay,
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${plan.paymentModel} · ${plan.licenceScope}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = plan.targetCustomer,
                    style = MaterialTheme.typography.bodyMedium
                )

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    plan.features.forEach { feature ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                            Text(text = feature, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                Text(
                    text = "Renewal / Maintenance: ${plan.renewalDisplay}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                plan.additionalChargesNote?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (plan.availability == PlanAvailability.AVAILABLE_NOW) {
                    Button(onClick = onSelect, modifier = Modifier.fillMaxWidth()) {
                        Text(plan.actionLabel)
                    }
                } else {
                    OutlinedButton(onClick = onSelect, modifier = Modifier.fillMaxWidth()) {
                        Text(plan.actionLabel)
                    }
                }
            }
        }
    }
}
