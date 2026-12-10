package com.ratebook.app.business

import android.util.Base64
import okhttp3.CertificatePinner
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Builds an OkHttpClient enforcing SPKI public-key pinning (current + next pins)
 * for self-signed LAN certificates alongside strict TLS validity and SAN/hostname verification.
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

    fun computeSpkiSha256Hex(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun create(
        serverUrl: String,
        spkiPinHex: String,
        nextSpkiPinHex: String? = null
    ): OkHttpClient {
        val host = serverUrl.toHttpUrl().host
        val allowedPins = buildSet {
            val primary = spkiPinHex.trim().lowercase()
            require(primary.length == 64) { "Expected 64-char hex SPKI SHA-256 pin" }
            add(primary)
            val next = nextSpkiPinHex?.trim()?.lowercase()
            if (!next.isNullOrEmpty()) {
                require(next.length == 64) { "Expected 64-char hex next SPKI SHA-256 pin" }
                add(next)
            }
        }

        val pinnerBuilder = CertificatePinner.Builder()
            .add(host, hexSha256ToOkHttpPin(spkiPinHex))
        if (!nextSpkiPinHex.isNullOrBlank()) {
            pinnerBuilder.add(host, hexSha256ToOkHttpPin(nextSpkiPinHex))
        }

        val spkiTrustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                throw CertificateException("Client certificates not trusted")
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                if (chain.isNullOrEmpty()) {
                    throw CertificateException("Empty server certificate chain")
                }
                val leaf = chain[0]
                leaf.checkValidity()
                val actualPin = computeSpkiSha256Hex(leaf)
                if (actualPin !in allowedPins) {
                    throw CertificateException("Server SPKI pin mismatch")
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf<TrustManager>(spkiTrustManager), SecureRandom())
        }

        return OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, spkiTrustManager)
            .certificatePinner(pinnerBuilder.build())
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
