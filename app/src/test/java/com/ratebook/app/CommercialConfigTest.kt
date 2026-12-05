package com.ratebook.app

import com.ratebook.app.commercial.AssessmentBackup
import com.ratebook.app.commercial.AssessmentDevices
import com.ratebook.app.commercial.AssessmentUsers
import com.ratebook.app.commercial.BrandConfig
import com.ratebook.app.commercial.NeedsAssessmentAnswers
import com.ratebook.app.commercial.NeedsAssessmentEngine
import com.ratebook.app.commercial.PlanAvailability
import com.ratebook.app.commercial.PlanId
import com.ratebook.app.commercial.PricingCatalog
import com.ratebook.app.commercial.ReleaseMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CommercialConfigTest {

    @Test
    fun `brand and release metadata reflect NEXOLVE and RateBook accurately`() {
        assertEquals("NEXOLVE", BrandConfig.COMPANY_NAME)
        assertEquals("RateBook", BrandConfig.PRODUCT_NAME)
        assertTrue(BrandConfig.hasConfiguredContacts())
        assertEquals("easywaydeal@gmail.com", BrandConfig.supportEmail)
        assertNull(BrandConfig.supportPhone)

        val meta = ReleaseMetadata.create(
            versionName = "1.0.0",
            buildNumber = 2,
            buildDateUtc = "2026-12-05",
            rawReleaseDate = "",
            commitSha = "abc1234",
            isDebugBuild = true
        )
        assertEquals("1.0.0", meta.versionName)
        assertEquals(2, meta.buildNumber)
        assertEquals("2026-12-05", meta.buildDateUtc)
        assertNull(meta.releaseDate)
    }

    @Test
    fun `pricing catalog has 4 plans and only Basic is available now`() {
        assertEquals(4, PricingCatalog.plans.size)
        assertEquals(PlanAvailability.AVAILABLE_NOW, PricingCatalog.planById(PlanId.BASIC).availability)
        assertEquals(PlanAvailability.COMING_SOON, PricingCatalog.planById(PlanId.BASIC_GO).availability)
        assertEquals(PlanAvailability.COMING_SOON, PricingCatalog.planById(PlanId.PRO).availability)
        assertEquals(PlanAvailability.PLANNED_ENQUIRY_ONLY, PricingCatalog.planById(PlanId.BUSINESS).availability)
    }

    @Test
    fun `needs assessment recommends least expensive matching plan`() {
        val basic = NeedsAssessmentEngine.recommend(
            NeedsAssessmentAnswers(AssessmentUsers.JUST_ME, AssessmentBackup.MANUAL_OK, AssessmentDevices.ONE_DEVICE)
        )
        assertEquals(PlanId.BASIC, basic.recommendedPlan?.id)
        assertFalse(basic.isCustomQuotation)

        val basicGo = NeedsAssessmentEngine.recommend(
            NeedsAssessmentAnswers(AssessmentUsers.TWO_TO_FIVE, AssessmentBackup.MANUAL_OK, AssessmentDevices.ONE_DEVICE)
        )
        assertEquals(PlanId.BASIC_GO, basicGo.recommendedPlan?.id)

        val pro = NeedsAssessmentEngine.recommend(
            NeedsAssessmentAnswers(AssessmentUsers.JUST_ME, AssessmentBackup.AUTO_BACKUP, AssessmentDevices.ONE_DEVICE)
        )
        assertEquals(PlanId.PRO, pro.recommendedPlan?.id)

        val business = NeedsAssessmentEngine.recommend(
            NeedsAssessmentAnswers(AssessmentUsers.TWO_TO_FIVE, AssessmentBackup.AUTO_BACKUP, AssessmentDevices.SHARED_MULTI_DEVICE)
        )
        assertEquals(PlanId.BUSINESS, business.recommendedPlan?.id)

        val customCombo = NeedsAssessmentEngine.recommend(
            NeedsAssessmentAnswers(AssessmentUsers.TWO_TO_FIVE, AssessmentBackup.AUTO_BACKUP, AssessmentDevices.ONE_DEVICE)
        )
        assertNull(customCombo.recommendedPlan)
        assertTrue(customCombo.isCustomQuotation)

        val overFive = NeedsAssessmentEngine.recommend(
            NeedsAssessmentAnswers(AssessmentUsers.MORE_THAN_FIVE, AssessmentBackup.MANUAL_OK, AssessmentDevices.ONE_DEVICE)
        )
        assertTrue(overFive.isCustomQuotation)
    }

    @Test
    fun `enquiry summary formats offline text cleanly`() {
        val summary = NeedsAssessmentEngine.formatEnquirySummary(
            selectedPlan = PricingCatalog.planById(PlanId.BASIC),
            answers = NeedsAssessmentAnswers(),
            versionName = "1.0.0",
            buildNumber = 2,
            date = LocalDate.of(2026, 12, 5)
        )
        assertTrue(summary.contains("NEXOLVE — RateBook Plan Enquiry"))
        assertTrue(summary.contains("Basic"))
        assertTrue(summary.contains("₹2,999"))
        assertTrue(summary.contains("1.0.0 (Build 2)"))
    }
}
