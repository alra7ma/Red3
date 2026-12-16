package com.example.util

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.Security
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts sensitive preferences (such as checkout autofill profiles containing national IDs
 * and phone numbers) using an Android Keystore AES-256-GCM key.
 * Falls back safely only when the AndroidKeyStore provider is absent (JVM / Robolectric tests)
 * and exposes detailed decryption status so callers never overwrite locked profiles with defaults.
 */
object SecurePrefsCrypto {

    sealed class DecryptResult {
        data object Empty : DecryptResult()
        data class LegacyPlaintext(val text: String) : DecryptResult()
        data class Success(val text: String) : DecryptResult()
        data object Failure : DecryptResult()
    }

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "red3_checkout_profile_aes_key"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val PREFIX_GCM_V1 = "enc_gcm_v1:"
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128

    fun encrypt(plaintext: String): String {
        if (plaintext.isBlank()) return ""
        val hasKeyStoreProvider = Security.getProvider(ANDROID_KEYSTORE) != null
        if (!hasKeyStoreProvider) return plaintext
        val secretKey = getOrCreateKey()
            ?: throw IllegalStateException("AndroidKeyStore key unavailable for sensitive data encryption")
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            PREFIX_GCM_V1 + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrElse { err ->
            throw IllegalStateException("Failed to encrypt sensitive preference data", err)
        }
    }

    fun decryptDetailed(stored: String): DecryptResult {
        if (stored.isBlank()) return DecryptResult.Empty
        if (!stored.startsWith(PREFIX_GCM_V1)) {
            return DecryptResult.LegacyPlaintext(stored)
        }
        val secretKey = getOrCreateKey() ?: return DecryptResult.Failure
        return runCatching {
            val payloadB64 = stored.removePrefix(PREFIX_GCM_V1)
            val combined = Base64.decode(payloadB64, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH_BYTES) return DecryptResult.Failure
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH_BYTES)
            val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            DecryptResult.Success(String(cipher.doFinal(cipherBytes), Charsets.UTF_8))
        }.getOrDefault(DecryptResult.Failure)
    }

    fun decrypt(stored: String): String = when (val res = decryptDetailed(stored)) {
        is DecryptResult.Success -> res.text
        is DecryptResult.LegacyPlaintext -> res.text
        DecryptResult.Empty, DecryptResult.Failure -> ""
    }

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return@runCatching existing

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE,
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        keyGenerator.generateKey()
    }.getOrNull()
}
