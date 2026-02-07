package com.example.qrprescriptionapp

import android.util.Base64
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object Crypto {
    private const val ITER = 120_000      // PBKDF2 iterations
    private const val KEY_LEN = 256       // bits
    private val rng = SecureRandom()

    /** Encrypts text with passphrase (e.g., Patient ID) -> JSON payload string for QR */
    fun encryptToQrPayload(plainText: String, passphrase: String): String {
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val iv = ByteArray(12).also { rng.nextBytes(it) }   // 12 bytes for GCM
        val key = deriveKey(passphrase, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val json = JSONObject().apply {
            put("alg", "AES-GCM")
            put("s", b64(salt))
            put("iv", b64(iv))
            put("ct", b64(ct))
        }
        return json.toString()
    }

    /** Decrypts JSON payload from QR using the same passphrase */
    fun decryptFromQrPayload(payload: String, passphrase: String): String {
        val obj = JSONObject(payload)
        val salt = b64d(obj.getString("s"))
        val iv = b64d(obj.getString("iv"))
        val ct = b64d(obj.getString("ct"))

        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val pt = cipher.doFinal(ct)
        return String(pt, Charsets.UTF_8)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITER, KEY_LEN)
        val secret = skf.generateSecret(spec).encoded
        return SecretKeySpec(secret, "AES")
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun b64d(s: String) = Base64.decode(s, Base64.NO_WRAP)
    fun decryptToPlainText(encrypted: String, patientId: String): String {
        return try {
            decryptFromQrPayload(encrypted, patientId)
        } catch (e: Exception) {
            "Decryption failed: ${e.message}"
        }
    }


}
