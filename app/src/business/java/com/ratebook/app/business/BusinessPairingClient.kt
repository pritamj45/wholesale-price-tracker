package com.ratebook.app.business

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class QrPairingPayload(
    val serverUrl: String,
    val businessId: String,
    val serverGeneration: Int,
    val spkiPinSha256: String,
    val nextSpkiPinSha256: String?,
    val pairingToken: String
)

data class PairingAuthResult(
    val accessToken: String,
    val refreshToken: String,
    val deviceId: String,
    val userId: String,
    val role: String,
    val businessId: String
)

class BusinessPairingClient {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    fun parseQrJson(rawJson: String): QrPairingPayload {
        val obj = JSONObject(rawJson)
        return QrPairingPayload(
            serverUrl = obj.getString("server_url").trimEnd('/'),
            businessId = obj.getString("business_id"),
            serverGeneration = obj.getInt("server_generation"),
            spkiPinSha256 = obj.getString("spki_pin_sha256"),
            nextSpkiPinSha256 = if (obj.isNull("next_spki_pin_sha256")) {
                null
            } else {
                obj.optString("next_spki_pin_sha256").takeIf { it.isNotBlank() && it != "null" }
            },
            pairingToken = obj.getString("pairing_token")
        )
    }

    fun testConnection(serverUrl: String, spkiPinHex: String, nextPinHex: String? = null): Boolean {
        val client = PinnedLanHttpClient.create(serverUrl, spkiPinHex, nextPinHex)
        val req = Request.Builder().url("${serverUrl.trimEnd('/')}/health").get().build()
        client.newCall(req).execute().use { resp ->
            return resp.isSuccessful
        }
    }

    fun completePairing(
        qr: QrPairingPayload,
        username: String,
        password: String,
        deviceName: String
    ): PairingAuthResult {
        val client = PinnedLanHttpClient.create(qr.serverUrl, qr.spkiPinSha256, qr.nextSpkiPinSha256)
        val pubPem = DeviceKeystoreIdentity.getPublicKeyPem()
        val sigB64 = DeviceKeystoreIdentity.signChallenge("${qr.pairingToken}:${qr.businessId}:$username")

        val body = JSONObject().apply {
            put("pairing_token", qr.pairingToken)
            put("username", username)
            put("password", password)
            put("device_name", deviceName)
            put("platform", "ANDROID")
            put("public_key_pem", pubPem)
            put("device_signature_b64", sigB64)
        }.toString().toRequestBody(jsonMedia)

        val req = Request.Builder().url("${qr.serverUrl}/api/v1/pairing/complete").post(body).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Pairing failed (${resp.code}): ${resp.body?.string()}")
            }
            val res = JSONObject(resp.body!!.string())
            return PairingAuthResult(
                accessToken = res.getString("access_token"),
                refreshToken = res.getString("refresh_token"),
                deviceId = res.getString("device_id"),
                userId = res.getString("user_id"),
                role = res.getString("role"),
                businessId = res.getString("business_id")
            )
        }
    }
}
