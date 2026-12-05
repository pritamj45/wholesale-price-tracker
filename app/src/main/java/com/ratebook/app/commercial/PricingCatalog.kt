package com.ratebook.app.commercial

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class PlanId(val code: String) {
    BASIC("basic"),
    BASIC_GO("basic_go"),
    PRO("pro"),
    BUSINESS("business")
}

enum class PlanAvailability(val badgeLabel: String) {
    AVAILABLE_NOW("AVAILABLE NOW"),
    COMING_SOON("COMING SOON"),
    PLANNED_ENQUIRY_ONLY("PLANNED — ENQUIRY ONLY")
}

data class CommercialPlan(
    val id: PlanId,
    val name: String,
    val initialPriceRupees: Int,
    val initialPriceDisplay: String,
    val paymentModel: String,
    val renewalDisplay: String,
    val additionalChargesNote: String? = null,
    val licenceScope: String,
    val targetCustomer: String,
    val availability: PlanAvailability,
    val statusSubtext: String,
    val isSubtlyHighlighted: Boolean = false,
    val features: List<String>,
    val actionLabel: String
)

object PricingCatalog {
    val plans: List<CommercialPlan> = listOf(
        CommercialPlan(
            id = PlanId.BASIC,
            name = "Basic",
            initialPriceRupees = 2999,
            initialPriceDisplay = "₹2,999",
            paymentModel = "One-time purchase",
            renewalDisplay = "₹999/year optional maintenance from Year 2",
            licenceScope = "1 user · 1 device",
            targetCustomer = "A shop owner who wants fast offline purchase-price lookup and reliable local history.",
            availability = PlanAvailability.AVAILABLE_NOW,
            statusSubtext = "AVAILABLE NOW — Best to get started",
            features = listOf(
                "Unlimited product catalogue & purchase entries",
                "Instant product, brand & local alias search",
                "Latest purchase price, date & supplier-wise history",
                "100% offline operation & local SQLite storage",
                "Manual CSV backup, export & safe restore",
                "Optional device PIN / biometric app lock",
                "Offline app & records continue working even if maintenance is not renewed"
            ),
            actionLabel = "Select Basic"
        ),
        CommercialPlan(
            id = PlanId.BASIC_GO,
            name = "Basic Go",
            initialPriceRupees = 3999,
            initialPriceDisplay = "Starting at ₹3,999",
            paymentModel = "Initial licence (up to 2 named users)",
            renewalDisplay = "₹999/year maintenance + ₹1,000/additional user/year",
            additionalChargesNote = "More than 5 users: custom quotation. Single licensed device only (not multi-device sync).",
            licenceScope = "2+ named users · 1 licensed device",
            targetCustomer = "Small shops where two or more employees record purchases on the same licensed device.",
            availability = PlanAvailability.COMING_SOON,
            statusSubtext = "COMING SOON — For multiple users on one device",
            features = listOf(
                "Everything in Basic",
                "Up to 2 named user profiles on one licensed device",
                "Shared local purchase records on the shop phone",
                "User identification & entry-level activity attribution"
            ),
            actionLabel = "Register Interest"
        ),
        CommercialPlan(
            id = PlanId.PRO,
            name = "Pro",
            initialPriceRupees = 4999,
            initialPriceDisplay = "₹4,999",
            paymentModel = "First-year price",
            renewalDisplay = "₹1,999/year proposed annual renewal",
            licenceScope = "1 user · 1 device",
            targetCustomer = "A merchant who wants automated Google Drive backup and extra convenience.",
            availability = PlanAvailability.COMING_SOON,
            statusSubtext = "Recommended for merchants who need automated backup — Coming Soon",
            isSubtlyHighlighted = true,
            features = listOf(
                "Everything in Basic",
                "Automated Google Drive backup (daily or weekly)",
                "Backup health status & failure notifications",
                "Restore assistance & additional purchase reports",
                "Priority support"
            ),
            actionLabel = "Register Interest"
        ),
        CommercialPlan(
            id = PlanId.BUSINESS,
            name = "Business",
            initialPriceRupees = 9999,
            initialPriceDisplay = "Starting at ₹9,999",
            paymentModel = "Initial deployment & first-year licence",
            renewalDisplay = "Starting at ₹2,999/year renewal",
            additionalChargesNote = "Hosting, infrastructure & >5 user capacity are estimated and billed separately.",
            licenceScope = "Up to 5 users · Multiple devices",
            targetCustomer = "Established wholesalers whose staff need shared centralised records across devices.",
            availability = PlanAvailability.PLANNED_ENQUIRY_ONLY,
            statusSubtext = "PLANNED — CONTACT US",
            features = listOf(
                "Everything in Pro",
                "Centralised server-based purchase database",
                "Multiple employee accounts across devices",
                "User roles, permissions & employee activity audit",
                "Centralised backup management & business support"
            ),
            actionLabel = "Request Quotation"
        )
    )

    fun planById(id: PlanId): CommercialPlan = plans.first { it.id == id }
}

enum class AssessmentUsers(val label: String) {
    JUST_ME("Just me"),
    TWO_TO_FIVE("2–5 people"),
    MORE_THAN_FIVE("More than 5 people")
}

enum class AssessmentBackup(val label: String) {
    MANUAL_OK("Manual backup is sufficient"),
    AUTO_BACKUP("I want automatic backup")
}

enum class AssessmentDevices(val label: String) {
    ONE_DEVICE("No, one device is sufficient"),
    SHARED_MULTI_DEVICE("Yes, we need shared records across devices")
}

data class NeedsAssessmentAnswers(
    val users: AssessmentUsers = AssessmentUsers.JUST_ME,
    val backup: AssessmentBackup = AssessmentBackup.MANUAL_OK,
    val devices: AssessmentDevices = AssessmentDevices.ONE_DEVICE
)

data class AssessmentRecommendation(
    val recommendedPlan: CommercialPlan?,
    val isCustomQuotation: Boolean,
    val headline: String,
    val whyItFits: String,
    val notNeededFeatures: List<String>,
    val availabilityNote: String
)

object NeedsAssessmentEngine {

    fun recommend(answers: NeedsAssessmentAnswers): AssessmentRecommendation {
        if (answers.users == AssessmentUsers.MORE_THAN_FIVE) {
            return AssessmentRecommendation(
                recommendedPlan = PricingCatalog.planById(PlanId.BUSINESS),
                isCustomQuotation = true,
                headline = "Custom Quotation Required (>5 Users)",
                whyItFits = "Your business has more than 5 users, which exceeds the 5-user starting capacity of Business.",
                notNeededFeatures = emptyList(),
                availabilityNote = "Business deployments are planned and available via custom enquiry."
            )
        }

        if (answers.devices == AssessmentDevices.SHARED_MULTI_DEVICE) {
            val business = PricingCatalog.planById(PlanId.BUSINESS)
            return AssessmentRecommendation(
                recommendedPlan = business,
                isCustomQuotation = false,
                headline = "Recommended: Business (${business.initialPriceDisplay})",
                whyItFits = "You need shared purchase records across multiple devices, which requires a centralised server.",
                notNeededFeatures = emptyList(),
                availabilityNote = "PLANNED — ENQUIRY ONLY. Hosting and infrastructure are quoted separately."
            )
        }

        if (answers.users == AssessmentUsers.TWO_TO_FIVE && answers.backup == AssessmentBackup.AUTO_BACKUP) {
            return AssessmentRecommendation(
                recommendedPlan = null,
                isCustomQuotation = true,
                headline = "Custom Enquiry (Multi-User + Automatic Backup)",
                whyItFits = "Basic Go covers multiple users on one device with manual backup, while Pro covers single-user automatic backup. Contact NEXOLVE for the right upcoming package.",
                notNeededFeatures = listOf("Centralised multi-device server"),
                availabilityNote = "Both multi-user local profiles and automated backup are upcoming capabilities."
            )
        }

        if (answers.users == AssessmentUsers.TWO_TO_FIVE) {
            val basicGo = PricingCatalog.planById(PlanId.BASIC_GO)
            return AssessmentRecommendation(
                recommendedPlan = basicGo,
                isCustomQuotation = false,
                headline = "Recommended: Basic Go (${basicGo.initialPriceDisplay})",
                whyItFits = "2–5 staff can share one licensed shop phone with user-wise entry attribution and manual CSV backup.",
                notNeededFeatures = listOf("Automated cloud backup", "Centralised multi-device server"),
                availabilityNote = "COMING SOON — Register interest, or start on Basic (₹2,999) today for single-owner use."
            )
        }

        if (answers.backup == AssessmentBackup.AUTO_BACKUP) {
            val pro = PricingCatalog.planById(PlanId.PRO)
            return AssessmentRecommendation(
                recommendedPlan = pro,
                isCustomQuotation = false,
                headline = "Recommended: Pro (${pro.initialPriceDisplay})",
                whyItFits = "You are a single merchant who wants automated Google Drive backup on one device.",
                notNeededFeatures = listOf("Multi-user seats", "Centralised multi-device server"),
                availabilityNote = "COMING SOON — Automated Google Drive backup is not yet live; Basic (₹2,999) is available now with manual CSV backup."
            )
        }

        val basic = PricingCatalog.planById(PlanId.BASIC)
        return AssessmentRecommendation(
            recommendedPlan = basic,
            isCustomQuotation = false,
            headline = "Recommended: Basic (${basic.initialPriceDisplay})",
            whyItFits = "Basic gives you fast offline lookup, supplier history, and manual CSV backup on one device at the lowest cost.",
            notNeededFeatures = listOf("Automated cloud backup", "Multi-user seats", "Centralised multi-device server"),
            availabilityNote = "AVAILABLE NOW — Ready for immediate offline activation."
        )
    }

    fun formatEnquirySummary(
        selectedPlan: CommercialPlan?,
        answers: NeedsAssessmentAnswers?,
        versionName: String,
        buildNumber: Int,
        date: LocalDate = LocalDate.now()
    ): String = buildString {
        appendLine("${BrandConfig.COMPANY_NAME} — ${BrandConfig.PRODUCT_NAME} Plan Enquiry")
        appendLine("Date: ${date.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH))}")
        appendLine("App Version: $versionName (Build $buildNumber)")
        appendLine()
        if (selectedPlan != null) {
            appendLine("Selected Plan: ${selectedPlan.name} (${selectedPlan.availability.badgeLabel})")
            appendLine("Initial Price: ${selectedPlan.initialPriceDisplay} (${selectedPlan.paymentModel})")
            appendLine("Renewal / Maintenance: ${selectedPlan.renewalDisplay}")
            selectedPlan.additionalChargesNote?.let { appendLine("Notes: $it") }
        } else {
            appendLine("Selected Plan: Custom Quotation / Enquiry")
        }
        if (answers != null) {
            appendLine()
            appendLine("Business Needs:")
            appendLine("- Users: ${answers.users.label}")
            appendLine("- Backup: ${answers.backup.label}")
            appendLine("- Shared Devices: ${answers.devices.label}")
        }
        appendLine()
        appendLine("Note: Prepared offline in RateBook. Please share this summary with your NEXOLVE representative.")
    }
}
