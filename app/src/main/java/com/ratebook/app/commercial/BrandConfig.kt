package com.ratebook.app.commercial

/**
 * Centralized NEXOLVE company and RateBook product identity.
 * Contact/legal fields remain null until genuine details are configured.
 */
object BrandConfig {
    const val COMPANY_NAME = "NEXOLVE"
    const val COMPANY_TAGLINE = "Solve what's next."
    const val COMPANY_DESCRIPTOR = "Technology · Products · Innovation"
    const val COMPANY_POSITIONING =
        "NEXOLVE builds intelligent, adaptable and practical software solutions that simplify business operations and help people make better decisions."

    const val PRODUCT_ID = "ratebook"
    const val PRODUCT_NAME = "RateBook"
    const val PRODUCT_CATEGORY = "Purchase Price History"
    const val PRODUCT_TAGLINE = "Know your last purchase cost. Before you negotiate."
    const val PRODUCT_DESCRIPTION =
        "RateBook helps wholesale merchants maintain purchase price records, find their latest buying cost and review supplier-wise purchase history. It makes important purchasing information accessible in seconds."
    const val ATTRIBUTION = "RateBook — A product by NEXOLVE"
    const val DEVELOPED_BY = "Developed by NEXOLVE"

    // Optional contact & legal metadata (leave null until real channels exist)
    val supportEmail: String? = "easywaydeal@gmail.com"
    val supportPhone: String? = null
    val websiteUrl: String? = null
    val privacyPolicyUrl: String? = null
    val termsUrl: String? = null

    fun hasConfiguredContacts(): Boolean =
        !supportEmail.isNullOrBlank() || !supportPhone.isNullOrBlank() || !websiteUrl.isNullOrBlank()
}

data class ReleaseMetadata(
    val versionName: String,
    val buildNumber: Int,
    val buildDateUtc: String,
    val releaseDate: String?,
    val commitSha: String,
    val isDebugBuild: Boolean
) {
    companion object {
        fun create(
            versionName: String,
            buildNumber: Int,
            buildDateUtc: String,
            rawReleaseDate: String,
            commitSha: String,
            isDebugBuild: Boolean
        ): ReleaseMetadata = ReleaseMetadata(
            versionName = versionName,
            buildNumber = buildNumber,
            buildDateUtc = buildDateUtc,
            releaseDate = rawReleaseDate.trim().takeIf { it.isNotEmpty() },
            commitSha = commitSha,
            isDebugBuild = isDebugBuild
        )
    }
}
