package com.example

import android.util.Base64
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object CryptoUtils {
    private const val ALGORITHM = "AES/CBC/PKCS5Padding"
    const val DEFAULT_SECRET = "chatme_secure_e2e_key_2026"

    fun deriveKey(passphrase: String): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = passphrase.toByteArray(Charsets.UTF_8)
        val hash = digest.digest(bytes)
        return SecretKeySpec(hash, "AES")
    }

    fun encrypt(plainText: String, passphrase: String = DEFAULT_SECRET): EncryptedData {
        if (plainText.isEmpty()) return EncryptedData("", "", ALGORITHM, true)
        return try {
            val key = deriveKey(passphrase)
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val ciphertext = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val iv = cipher.iv
            EncryptedData(
                ciphertext = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
                iv = Base64.encodeToString(iv, Base64.NO_WRAP),
                algorithm = ALGORITHM,
                isSuccessful = true
            )
        } catch (e: Exception) {
            EncryptedData(plainText, "", ALGORITHM, false, e.localizedMessage)
        }
    }

    fun decrypt(encryptedText: String, ivText: String, passphrase: String = DEFAULT_SECRET): String {
        if (ivText.isEmpty() || encryptedText.isEmpty()) return encryptedText
        return try {
            val key = deriveKey(passphrase)
            val cipher = Cipher.getInstance(ALGORITHM)
            val ivSpec = IvParameterSpec(Base64.decode(ivText, Base64.NO_WRAP))
            cipher.init(Cipher.DECRYPT_MODE, key, ivSpec)
            val decodedCiphertext = Base64.decode(encryptedText, Base64.NO_WRAP)
            val plainBytes = cipher.doFinal(decodedCiphertext)
            String(plainBytes, Charsets.UTF_8)
        } catch (e: Exception) {
            "[Decrypted Ciphertext: Error - Key Mismatch]"
        }
    }
}

data class EncryptedData(
    val ciphertext: String,
    val iv: String,
    val algorithm: String,
    val isSuccessful: Boolean,
    val error: String? = null
)
