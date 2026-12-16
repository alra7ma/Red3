package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PatternLockHelper {

    const val MIN_PATTERN_DOTS = 4
    private const val PBKDF2_PREFIX = "pbkdf2_v1"
    private const val PBKDF2_ITERATIONS = 210_000
    private const val PBKDF2_KEY_BITS = 256
    private const val LEGACY_HASH_ITERATIONS = 10_000

    /**
     * Returns the intermediate dot index (0..8) on a 3x3 grid if moving straight across
     * row, column, or main diagonal skips a middle dot; otherwise returns null.
     */
    fun intermediateDot(from: Int, to: Int): Int? {
        if (from !in 0..8 || to !in 0..8 || from == to) return null
        val r1 = from / 3
        val c1 = from % 3
        val r2 = to / 3
        val c2 = to % 3
        val dr = r2 - r1
        val dc = c2 - c1
        return if (dr % 2 == 0 && dc % 2 == 0) {
            val midR = (r1 + r2) / 2
            val midC = (c1 + c2) / 2
            midR * 3 + midC
        } else {
            null
        }
    }

    /**
     * Normalizes a list of drawn dots by deduplicating and ensuring valid indices 0..8.
     */
    fun normalizeDots(dots: List<Int>): List<Int> {
        val result = mutableListOf<Int>()
        for (d in dots) {
            if (d !in 0..8 || result.contains(d)) continue
            val last = result.lastOrNull()
            if (last != null) {
                val mid = intermediateDot(last, d)
                if (mid != null && !result.contains(mid)) {
                    result.add(mid)
                }
            }
            result.add(d)
        }
        return result
    }

    fun hashPattern(dots: List<Int>): String {
        val normalized = normalizeDots(dots)
        require(normalized.size >= MIN_PATTERN_DOTS) {
            "Pattern must contain at least $MIN_PATTERN_DOTS dots"
        }
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val saltHex = salt.toHex()
        val digestHex = computePbkdf2Digest(salt, normalized.joinToString("-")).toHex()
        return "$PBKDF2_PREFIX:$saltHex:$digestHex"
    }

    fun verifyPattern(dots: List<Int>, storedHash: String): Boolean {
        if (storedHash.isBlank()) return false
        val normalized = normalizeDots(dots)
        if (normalized.size < MIN_PATTERN_DOTS) return false
        val patternKey = normalized.joinToString("-")
        val parts = storedHash.split(':')
        return when {
            parts.size == 3 && parts[0] == PBKDF2_PREFIX -> {
                val salt = hexToBytes(parts[1]) ?: return false
                val expectedHash = hexToBytes(parts[2]) ?: return false
                val actualHash = computePbkdf2Digest(salt, patternKey)
                MessageDigest.isEqual(actualHash, expectedHash)
            }
            parts.size == 2 -> {
                // Legacy format fallback so previously stored user patterns continue to unlock.
                val salt = hexToBytes(parts[0]) ?: return false
                val expectedHash = hexToBytes(parts[1]) ?: return false
                val actualHash = computeLegacyDigest(salt, patternKey)
                MessageDigest.isEqual(actualHash, expectedHash)
            }
            else -> false
        }
    }

    private fun computePbkdf2Digest(salt: ByteArray, patternKey: String): ByteArray {
        val spec = PBEKeySpec(patternKey.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun computeLegacyDigest(salt: ByteArray, patternKey: String): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        var current = salt + patternKey.toByteArray(Charsets.UTF_8)
        repeat(LEGACY_HASH_ITERATIONS) {
            md.reset()
            md.update(salt)
            md.update(current)
            current = md.digest()
        }
        return current
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0 || hex.isEmpty()) return null
        return runCatching {
            ByteArray(hex.length / 2) { idx ->
                hex.substring(idx * 2, idx * 2 + 2).toInt(16).toByte()
            }
        }.getOrNull()
    }
}
