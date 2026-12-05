package com.ratebook.app.licensing

import com.ratebook.app.commercial.BrandConfig
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

data class VerifiedEntitlement(
    val schemaVersion: String,
    val keyId: String,
    val productId: String,
    val packageId: String,
    val licenceId: String,
    val deviceCode: String,
    val planId: String,
    val issueDate: String,
    val entitlementVersion: String
)

sealed class LicenseVerificationResult {
    data class Valid(val entitlement: VerifiedEntitlement) : LicenseVerificationResult()
    data class Invalid(val reason: String) : LicenseVerificationResult()
}

object LicenseVerifier {

    const val TOKEN_PREFIX = "NXL1"
    const val ACTIVE_KEY_ID = "nxl-k1"
    const val SUPPORTED_PLAN_BASIC = "basic"

    // NEXOLVE ECDSA P-256 Public Verification Key ONLY (X.509 SPKI Base64).
    // Private signing key is strictly offline and never stored in this repository.
    private const val NEXOLVE_PUBLIC_KEY_SPKI_B64 =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAElE5rn8ksaRuTiVvdL5RgvSJmO5ec7DsPkVU5BMWouR7kqoZsOnHT9jwzmiFFvezv2PM2KGFd1mZjEf4HxMC9Cg=="

    fun defaultPublicKey(): PublicKey {
        val spkiBytes = Base64.getDecoder().decode(NEXOLVE_PUBLIC_KEY_SPKI_B64)
        val keySpec = X509EncodedKeySpec(spkiBytes)
        return KeyFactory.getInstance("EC").generatePublic(keySpec)
    }

    fun verify(
        token: String,
        expectedDeviceCode: String,
        expectedPackageId: String = "com.ratebook.app",
        publicKey: PublicKey = defaultPublicKey()
    ): LicenseVerificationResult {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            return LicenseVerificationResult.Invalid("Enter an activation key.")
        }

        val parts = trimmed.split(".")
        if (parts.size != 3 || parts[0] != TOKEN_PREFIX) {
            return LicenseVerificationResult.Invalid("Invalid activation key format.")
        }

        val payloadBytes = decodeBase64Url(parts[1])
            ?: return LicenseVerificationResult.Invalid("Corrupted activation payload.")
        val signatureBytes = decodeBase64Url(parts[2])
            ?: return LicenseVerificationResult.Invalid("Corrupted activation signature.")

        val signatureValid = try {
            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initVerify(publicKey)
            sig.update(payloadBytes)
            sig.verify(signatureBytes)
        } catch (_: Exception) {
            false
        }

        if (!signatureValid) {
            return LicenseVerificationResult.Invalid("Activation key signature is invalid.")
        }

        val payloadString = String(payloadBytes, Charsets.UTF_8)
        val fields = payloadString.split("|")
        if (fields.size != 9) {
            return LicenseVerificationResult.Invalid("Unsupported entitlement payload.")
        }

        val schemaVersion = fields[0]
        val keyId = fields[1]
        val productId = fields[2]
        val packageId = fields[3]
        val licenceId = fields[4]
        val deviceCode = fields[5].trim().uppercase()
        val planId = fields[6].trim().lowercase()
        val issueDate = fields[7].trim()
        val entitlementVersion = fields[8].trim()

        if (schemaVersion != "v1" || entitlementVersion != "1") {
            return LicenseVerificationResult.Invalid("Unsupported entitlement version.")
        }
        if (keyId != ACTIVE_KEY_ID) {
            return LicenseVerificationResult.Invalid("Unrecognized signing key identifier.")
        }
        if (productId != BrandConfig.PRODUCT_ID || packageId != expectedPackageId) {
            return LicenseVerificationResult.Invalid("Activation key is not issued for RateBook.")
        }
        if (licenceId.isBlank() || issueDate.isBlank()) {
            return LicenseVerificationResult.Invalid("Incomplete licence metadata.")
        }
        if (deviceCode != expectedDeviceCode.trim().uppercase()) {
            return LicenseVerificationResult.Invalid(
                "This activation key is bound to another device."
            )
        }
        if (planId != SUPPORTED_PLAN_BASIC) {
            return LicenseVerificationResult.Invalid(
                "Plan '$planId' is not supported in this offline release."
            )
        }

        return LicenseVerificationResult.Valid(
            VerifiedEntitlement(
                schemaVersion = schemaVersion,
                keyId = keyId,
                productId = productId,
                packageId = packageId,
                licenceId = licenceId,
                deviceCode = deviceCode,
                planId = planId,
                issueDate = issueDate,
                entitlementVersion = entitlementVersion
            )
        )
    }

    private fun decodeBase64Url(raw: String): ByteArray? = try {
        Base64.getUrlDecoder().decode(raw)
    } catch (_: Exception) {
        null
    }
}
