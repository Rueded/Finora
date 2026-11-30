package com.example.aiexpensetracker.utils

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object EncryptionHelper {
    private const val SECRET_KEY = "MySuperSecretKey_ChangeThis123"
    private const val ALGORITHM = "AES/CBC/PKCS5Padding"
    private const val V2_PREFIX = "v2:"

    private fun getKey(): SecretKeySpec {
        val sha = MessageDigest.getInstance("SHA-256")
        val key = sha.digest(SECRET_KEY.toByteArray(Charsets.UTF_8))
        return SecretKeySpec(key, "AES")
    }

    private fun legacyZeroIv(): IvParameterSpec = IvParameterSpec(ByteArray(16))

    /**
     * Encrypts using a fresh random 16-byte IV per payload (`v2:<iv_b64>:<cipher_b64>`).
     */
    fun encrypt(data: String): String {
        return try {
            val ivBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, getKey(), IvParameterSpec(ivBytes))
            val encryptedBytes = cipher.doFinal(data.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(ivBytes, Base64.NO_WRAP)
            val cipherB64 = Base64.encodeToString(encryptedBytes, Base64.NO_WRAP)
            "$V2_PREFIX$ivB64:$cipherB64"
        } catch (e: Exception) {
            e.printStackTrace()
            ""
        }
    }

    /**
     * Decrypts both `v2:` random-IV payloads and legacy fixed-IV payloads seamlessly.
     */
    fun decrypt(encryptedData: String): String {
        return try {
            if (encryptedData.startsWith(V2_PREFIX)) {
                val payload = encryptedData.removePrefix(V2_PREFIX)
                val parts = payload.split(":", limit = 2)
                if (parts.size != 2) return ""
                val ivBytes = Base64.decode(parts[0], Base64.NO_WRAP)
                val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
                val cipher = Cipher.getInstance(ALGORITHM)
                cipher.init(Cipher.DECRYPT_MODE, getKey(), IvParameterSpec(ivBytes))
                String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            } else {
                val cipher = Cipher.getInstance(ALGORITHM)
                cipher.init(Cipher.DECRYPT_MODE, getKey(), legacyZeroIv())
                val decodedBytes = Base64.decode(encryptedData, Base64.NO_WRAP)
                String(cipher.doFinal(decodedBytes), Charsets.UTF_8)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            ""
        }
    }
}
