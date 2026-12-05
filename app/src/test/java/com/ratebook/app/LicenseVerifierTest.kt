package com.ratebook.app

import com.ratebook.app.licensing.LicenseVerificationResult
import com.ratebook.app.licensing.LicenseVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class LicenseVerifierTest {

    private fun generateTestKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        return kpg.generateKeyPair()
    }

    private fun signPayload(payload: String, keyPair: KeyPair): String {
        val payloadBytes = payload.toByteArray(Charsets.UTF_8)
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initSign(keyPair.private)
        sig.update(payloadBytes)
        val sigBytes = sig.sign()
        val enc = Base64.getUrlEncoder().withoutPadding()
        return "NXL1.${enc.encodeToString(payloadBytes)}.${enc.encodeToString(sigBytes)}"
    }

    @Test
    fun `valid basic entitlement passes verification for matching device`() {
        val kp = generateTestKeyPair()
        val token = signPayload(
            "v1|nxl-k1|ratebook|com.ratebook.app|NXL-RB-0001|ABCD-1234-EF56-7890|basic|2026-12-05|1",
            kp
        )

        val result = LicenseVerifier.verify(
            token = token,
            expectedDeviceCode = "abcd-1234-ef56-7890",
            publicKey = kp.public
        )
        assertTrue(result is LicenseVerificationResult.Valid)
        val valid = result as LicenseVerificationResult.Valid
        assertEquals("NXL-RB-0001", valid.entitlement.licenceId)
        assertEquals("basic", valid.entitlement.planId)
    }

    @Test
    fun `wrong device code is rejected`() {
        val kp = generateTestKeyPair()
        val token = signPayload(
            "v1|nxl-k1|ratebook|com.ratebook.app|NXL-RB-0001|ABCD-1234-EF56-7890|basic|2026-12-05|1",
            kp
        )
        val result = LicenseVerifier.verify(
            token = token,
            expectedDeviceCode = "9999-9999-9999-9999",
            publicKey = kp.public
        )
        assertTrue(result is LicenseVerificationResult.Invalid)
    }

    @Test
    fun `modified entitlement payload fails signature verification`() {
        val kp = generateTestKeyPair()
        val token = signPayload(
            "v1|nxl-k1|ratebook|com.ratebook.app|NXL-RB-0001|ABCD-1234-EF56-7890|basic|2026-12-05|1",
            kp
        )
        val parts = token.split(".")
        val tamperedPayload = Base64.getUrlEncoder().withoutPadding().encodeToString(
            "v1|nxl-k1|ratebook|com.ratebook.app|NXL-RB-9999|ABCD-1234-EF56-7890|basic|2026-12-05|1".toByteArray()
        )
        val tamperedToken = "${parts[0]}.$tamperedPayload.${parts[2]}"

        val result = LicenseVerifier.verify(
            token = tamperedToken,
            expectedDeviceCode = "ABCD-1234-EF56-7890",
            publicKey = kp.public
        )
        assertTrue(result is LicenseVerificationResult.Invalid)
    }

    @Test
    fun `unsupported plan is rejected in this offline release`() {
        val kp = generateTestKeyPair()
        val token = signPayload(
            "v1|nxl-k1|ratebook|com.ratebook.app|NXL-RB-0002|ABCD-1234-EF56-7890|pro|2026-12-05|1",
            kp
        )
        val result = LicenseVerifier.verify(
            token = token,
            expectedDeviceCode = "ABCD-1234-EF56-7890",
            publicKey = kp.public
        )
        assertTrue(result is LicenseVerificationResult.Invalid)
    }

    @Test
    fun `production embedded public key verifies token signed by offline private key`() {
        val productionSignedToken =
            "NXL1.djF8bnhsLWsxfHJhdGVib29rfGNvbS5yYXRlYm9vay5hcHB8TlhMLVJCLTAwMDF8RUI5QS0zRDgyLURBNTktQzZBMnxiYXNpY3wyMDI2LTEyLTA2fDE.MEYCIQDMFJfArBl-Bcgwxdk3MoCEgFzVGocmrCz4YL07GTS9NgIhAJIN0PhgDUlYFnp6xIR_fD-xn5tFLST5dFHQVX4TC3eU"
        val result = LicenseVerifier.verify(
            token = productionSignedToken,
            expectedDeviceCode = "EB9A-3D82-DA59-C6A2"
        )
        assertTrue(result is LicenseVerificationResult.Valid)
        assertEquals("NXL-RB-0001", (result as LicenseVerificationResult.Valid).entitlement.licenceId)
    }
}
