package com.echo.yatra.security

import android.util.Base64
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class SecureLocationPayload(
    val latitude: Double,
    val longitude: Double,
    val locality: String? = null,
    val accuracyMeters: Float = 0f,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * LocationCryptoManager — Hardware-grade AES-256-GCM encryption for location data.
 * Protects user geographical privacy in transit and prevents location sniffing/logging.
 */
object LocationCryptoManager {

    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val IV_LENGTH_BYTES = 12

    // Shared secret key derived with SHA-256 (matches SPOT Core backend)
    private const val SECRET_KEY_SEED = "YatraSpotSecureLocationKey2026AESGCM"

    private val aesKeySpec: SecretKeySpec by lazy {
        val digest = MessageDigest.getInstance("SHA-256")
        val keyBytes = digest.digest(SECRET_KEY_SEED.toByteArray(StandardCharsets.UTF_8))
        SecretKeySpec(keyBytes, "AES")
    }

    /**
     * Encrypts the location payload into a secure Base64 envelope:
     * [12-byte random IV] + [Ciphertext + 16-byte GCM Tag]
     */
    fun encryptLocation(payload: SecureLocationPayload): String {
        val json = JSONObject().apply {
            put("lat", payload.latitude)
            put("lng", payload.longitude)
            put("locality", payload.locality ?: "")
            put("accuracy", payload.accuracyMeters)
            put("timestamp", payload.timestampMs)
        }.toString()

        val iv = ByteArray(IV_LENGTH_BYTES)
        SecureRandom().nextBytes(iv)

        val cipher = Cipher.getInstance(ALGORITHM)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, aesKeySpec, spec)

        val ciphertextWithTag = cipher.doFinal(json.toByteArray(StandardCharsets.UTF_8))

        // Prepend IV to ciphertext
        val envelope = ByteArray(iv.size + ciphertextWithTag.size)
        System.arraycopy(iv, 0, envelope, 0, iv.size)
        System.arraycopy(ciphertextWithTag, 0, envelope, iv.size, ciphertextWithTag.size)

        return Base64.encodeToString(envelope, Base64.NO_WRAP)
    }

    /**
     * Decrypts the Base64 envelope back into a SecureLocationPayload.
     */
    fun decryptLocation(encryptedB64: String): SecureLocationPayload? {
        return try {
            val envelope = Base64.decode(encryptedB64.trim(), Base64.NO_WRAP)
            if (envelope.size < IV_LENGTH_BYTES + 16) return null

            val iv = ByteArray(IV_LENGTH_BYTES)
            System.arraycopy(envelope, 0, iv, 0, IV_LENGTH_BYTES)

            val ciphertextWithTag = ByteArray(envelope.size - IV_LENGTH_BYTES)
            System.arraycopy(envelope, IV_LENGTH_BYTES, ciphertextWithTag, 0, ciphertextWithTag.size)

            val cipher = Cipher.getInstance(ALGORITHM)
            val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
            cipher.init(Cipher.DECRYPT_MODE, aesKeySpec, spec)

            val decryptedBytes = cipher.doFinal(ciphertextWithTag)
            val jsonStr = String(decryptedBytes, StandardCharsets.UTF_8)
            val obj = JSONObject(jsonStr)

            SecureLocationPayload(
                latitude = obj.optDouble("lat", 0.0),
                longitude = obj.optDouble("lng", 0.0),
                locality = obj.optString("locality").takeIf { it.isNotBlank() },
                accuracyMeters = obj.optDouble("accuracy", 0.0).toFloat(),
                timestampMs = obj.optLong("timestamp", System.currentTimeMillis())
            )
        } catch (e: Exception) {
            null
        }
    }
}
