package com.ratebook.app.business

import android.util.Base64
import okhttp3.CertificatePinner
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Builds an OkHttpClient enforcing SPKI public-key pinning (current + next pins)
 * alongside standard TLS hostname/SAN verification (no permissive custom HostnameVerifier).
 */
object PinnedLanHttpClient {
    fun hexSha256ToOkHttpPin(hexSha256: String): String {
        val clean = hexSha256.trim().lowercase()
        require(clean.length == 64) { "Expected 64-char hex SPKI SHA-256 pin" }
        val bytes = ByteArray(32) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return "sha256/" + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    fun create(
        serverUrl: String,
        spkiPinHex: String,
        nextSpkiPinHex: String? = null
    ): OkHttpClient {
        val host = serverUrl.toHttpUrl().host
        val pinnerBuilder = CertificatePinner.Builder()
            .add(host, hexSha256ToOkHttpPin(spkiPinHex))
        if (!nextSpkiPinHex.isNullOrBlank()) {
            pinnerBuilder.add(host, hexSha256ToOkHttpPin(nextSpkiPinHex))
        }
        return OkHttpClient.Builder()
            .certificatePinner(pinnerBuilder.build())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
