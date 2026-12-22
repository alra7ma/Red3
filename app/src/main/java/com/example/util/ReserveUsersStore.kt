package com.example.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

enum class PaymentProofOption(val label: String) {
    DOCUMENTS("تقديم أحد المستندات"),
    DEPOSIT("دفع مبلغ التأمين"),
    ;

    companion object {
        fun fromStored(raw: String?): PaymentProofOption =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DOCUMENTS
    }
}

data class ReserveUserProfile(
    val id: String = UUID.randomUUID().toString(),
    val nationalId: String,
    val firstName: String,
    val lastName: String,
    val paymentProofOption: PaymentProofOption = PaymentProofOption.DOCUMENTS,
) {
    val fullName: String
        get() = listOf(firstName.trim(), lastName.trim()).filter { it.isNotEmpty() }.joinToString(" ")

    fun maskedNationalId(): String {
        val clean = nationalId.filter { it.isDigit() }
        return if (clean.length <= 4) clean else "•".repeat(clean.length - 4) + clean.takeLast(4)
    }
}

data class ReserveUsersPinBackup(
    val saltBase64: String,
    val hashBase64: String,
)

/**
 * Persists line-reservation user profiles (National ID, first name, last name) encrypted with
 * Android Keystore AES-256-GCM via [SecurePrefsCrypto], locked behind a salted multi-round SHA-256 PIN.
 */
class ReserveUsersStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasPin(): Boolean {
        val salt = prefs.getString(KEY_PIN_SALT, null)
        val hash = prefs.getString(KEY_PIN_HASH, null)
        return !salt.isNullOrBlank() && !hash.isNullOrBlank()
    }

    fun hasAnyData(): Boolean = hasPin() || loadUsers().isNotEmpty()

    fun exportPinBackup(): ReserveUsersPinBackup? {
        val salt = prefs.getString(KEY_PIN_SALT, null)?.takeIf { it.isNotBlank() } ?: return null
        val hash = prefs.getString(KEY_PIN_HASH, null)?.takeIf { it.isNotBlank() } ?: return null
        return ReserveUsersPinBackup(saltBase64 = salt, hashBase64 = hash)
    }

    fun restorePinBackup(pinBackup: ReserveUsersPinBackup): Boolean {
        val salt = pinBackup.saltBase64.trim()
        val hash = pinBackup.hashBase64.trim()
        if (salt.isEmpty() || hash.isEmpty()) return false
        val valid = runCatching {
            Base64.decode(salt, Base64.NO_WRAP).isNotEmpty() &&
                Base64.decode(hash, Base64.NO_WRAP).isNotEmpty()
        }.getOrDefault(false)
        if (!valid) return false
        prefs.edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash)
            .apply()
        return true
    }

    fun setPin(pin: String): Boolean {
        val clean = pin.trim()
        if (!isValidPin(clean)) return false
        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.encodeToString(saltBytes, Base64.NO_WRAP)
        val hashB64 = computePinHashBase64(clean, saltBytes)
        prefs.edit()
            .putString(KEY_PIN_SALT, saltB64)
            .putString(KEY_PIN_HASH, hashB64)
            .apply()
        return true
    }

    fun verifyPin(pin: String): Boolean {
        val clean = pin.trim()
        if (clean.isEmpty()) return false
        val saltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val storedHashB64 = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return runCatching {
            val saltBytes = Base64.decode(saltB64, Base64.NO_WRAP)
            val storedBytes = Base64.decode(storedHashB64, Base64.NO_WRAP)
            val candidateBytes = Base64.decode(computePinHashBase64(clean, saltBytes), Base64.NO_WRAP)
            MessageDigest.isEqual(storedBytes, candidateBytes)
        }.getOrDefault(false)
    }

    fun changePin(currentPin: String, newPin: String): Boolean {
        if (!verifyPin(currentPin)) return false
        return setPin(newPin)
    }

    fun loadUsers(): List<ReserveUserProfile> {
        val stored = prefs.getString(KEY_USERS_JSON_ENC, "").orEmpty()
        val rawJson = when (val res = SecurePrefsCrypto.decryptDetailed(stored)) {
            is SecurePrefsCrypto.DecryptResult.Success -> res.text
            is SecurePrefsCrypto.DecryptResult.LegacyPlaintext -> res.text
            SecurePrefsCrypto.DecryptResult.Empty,
            SecurePrefsCrypto.DecryptResult.Failure -> return emptyList()
        }
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val nationalId = obj.optString("nationalId").filter { it.isDigit() }
                    val firstName = obj.optString("firstName").trim()
                    val lastName = obj.optString("lastName").trim()
                    if (nationalId.isNotEmpty() && (firstName.isNotEmpty() || lastName.isNotEmpty())) {
                        add(
                            ReserveUserProfile(
                                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                                nationalId = nationalId,
                                firstName = firstName,
                                lastName = lastName,
                                paymentProofOption = PaymentProofOption.fromStored(
                                    obj.optString("paymentProofOption"),
                                ),
                            ),
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveUsers(users: List<ReserveUserProfile>) {
        val arr = JSONArray()
        users.forEach { user ->
            arr.put(
                JSONObject()
                    .put("id", user.id)
                    .put("nationalId", user.nationalId.filter { it.isDigit() })
                    .put("firstName", user.firstName.trim())
                    .put("lastName", user.lastName.trim())
                    .put("paymentProofOption", user.paymentProofOption.name),
            )
        }
        val encrypted = SecurePrefsCrypto.encrypt(arr.toString())
        prefs.edit().putString(KEY_USERS_JSON_ENC, encrypted).apply()
    }

    fun upsertUser(user: ReserveUserProfile): List<ReserveUserProfile> {
        val current = loadUsers().toMutableList()
        val existingIdx = current.indexOfFirst { it.id == user.id }
        if (existingIdx >= 0) {
            current[existingIdx] = user
        } else {
            current.add(user)
        }
        saveUsers(current)
        return current
    }

    fun deleteUser(userId: String): List<ReserveUserProfile> {
        val updated = loadUsers().filterNot { it.id == userId }
        saveUsers(updated)
        return updated
    }

    fun registerChangeListener(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterChangeListener(listener: android.content.SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private const val PREFS_NAME = "red3_reserve_users_secure"
        private const val KEY_USERS_JSON_ENC = "users_json_enc"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val HASH_ROUNDS = 12_000

        const val NATIONAL_ID_LENGTH = 14
        const val MIN_PIN_LENGTH = 4
        const val MAX_PIN_LENGTH = 8

        /**
         * Merges [incoming] users into [existing], preserving existing entries and skipping any
         * incoming user whose `id` or normalized `nationalId` is already present.
         */
        fun mergeUsers(
            existing: List<ReserveUserProfile>,
            incoming: List<ReserveUserProfile>,
        ): List<ReserveUserProfile> {
            val result = existing.toMutableList()
            val seenIds = existing.mapTo(HashSet()) { it.id }
            val seenNationalIds = existing.mapTo(HashSet()) { it.nationalId.filter { ch -> ch.isDigit() } }
            incoming.forEach { user ->
                val cleanNationalId = user.nationalId.filter { ch -> ch.isDigit() }
                if (user.id !in seenIds && cleanNationalId !in seenNationalIds) {
                    result.add(user)
                    seenIds.add(user.id)
                    seenNationalIds.add(cleanNationalId)
                }
            }
            return result
        }

        /**
         * Combines user lists from multiple backups ordered oldest → newest so newer edits
         * override older records sharing the same `id` or normalized `nationalId`.
         */
        fun combineBatchUsers(
            batchesOldestToNewest: List<List<ReserveUserProfile>>,
        ): List<ReserveUserProfile> {
            val result = mutableListOf<ReserveUserProfile>()
            batchesOldestToNewest.forEach { batch ->
                batch.forEach { user ->
                    val cleanNationalId = user.nationalId.filter { ch -> ch.isDigit() }
                    val existingIdx = result.indexOfFirst {
                        it.id == user.id || it.nationalId.filter { ch -> ch.isDigit() } == cleanNationalId
                    }
                    if (existingIdx >= 0) {
                        result[existingIdx] = user
                    } else {
                        result.add(user)
                    }
                }
            }
            return result
        }

        fun isValidPin(pin: String): Boolean =
            pin.length in MIN_PIN_LENGTH..MAX_PIN_LENGTH && pin.all { it.isDigit() }

        fun isValidNationalId(nationalId: String): Boolean {
            val clean = nationalId.filter { it.isDigit() }
            return clean.length == NATIONAL_ID_LENGTH
        }

        private fun computePinHashBase64(pin: String, salt: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256")
            var current = salt + ":".toByteArray(Charsets.UTF_8) + pin.toByteArray(Charsets.UTF_8)
            repeat(HASH_ROUNDS) {
                digest.reset()
                digest.update(current)
                digest.update(salt)
                current = digest.digest()
            }
            return Base64.encodeToString(current, Base64.NO_WRAP)
        }
    }
}
