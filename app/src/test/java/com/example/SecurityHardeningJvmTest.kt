package com.example

import com.example.data.web.TurboCheckoutJsHelper
import com.example.util.PatternLockHelper
import com.example.util.SecurePrefsCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class SecurityHardeningJvmTest {

    @Test
    fun `pattern lock uses pbkdf2_v1 and maintains legacy sha256 verification compatibility`() {
        val dots = listOf(0, 1, 2, 5, 8)
        val newHash = PatternLockHelper.hashPattern(dots)
        assertTrue(newHash.startsWith("pbkdf2_v1:"))
        assertEquals(3, newHash.split(':').size)
        assertTrue(PatternLockHelper.verifyPattern(dots, newHash))
        assertFalse(PatternLockHelper.verifyPattern(listOf(0, 1, 4, 7), newHash))

        val salt = ByteArray(16) { (it + 1).toByte() }
        val patternKey = "0-1-2-5-8"
        val md = MessageDigest.getInstance("SHA-256")
        var current = salt + patternKey.toByteArray(Charsets.UTF_8)
        repeat(10_000) {
            md.reset()
            md.update(salt)
            md.update(current)
            current = md.digest()
        }
        val legacyHash = "${salt.joinToString("") { "%02x".format(it) }}:${current.joinToString("") { "%02x".format(it) }}"
        assertTrue(PatternLockHelper.verifyPattern(dots, legacyHash))
        assertFalse(PatternLockHelper.verifyPattern(listOf(0, 3, 6, 7), legacyHash))
    }

    @Test
    fun `escapeJsString neutralizes backticks dollar signs line separators and control characters`() {
        val malicious = "a`b\${alert(1)}\u2028\u2029\b\u000C\u0007'\"\\"
        val escaped = TurboCheckoutJsHelper.escapeJsString(malicious)

        assertFalse(escaped.contains('`'))
        assertFalse(escaped.contains('$'))
        assertFalse(escaped.contains('\u2028'))
        assertFalse(escaped.contains('\u2029'))
        assertFalse(escaped.contains('\u0007'))
        assertTrue(escaped.contains("\\u0060"))
        assertTrue(escaped.contains("\\u0024"))
        assertTrue(escaped.contains("\\u2028"))
        assertTrue(escaped.contains("\\u2029"))
        assertTrue(escaped.contains("\\b"))
        assertTrue(escaped.contains("\\f"))
        assertTrue(escaped.contains("\\u0007"))
    }

    @Test
    fun `secure prefs crypto safely handles blanks legacy json and corrupted ciphertext`() {
        assertEquals("", SecurePrefsCrypto.encrypt(""))
        assertEquals("", SecurePrefsCrypto.decrypt(""))
        assertEquals(SecurePrefsCrypto.DecryptResult.Empty, SecurePrefsCrypto.decryptDetailed(""))
        assertEquals(SecurePrefsCrypto.DecryptResult.Empty, SecurePrefsCrypto.decryptDetailed("   "))

        val legacyJson = """[{"id":"default","fullName":"Ali"}]"""
        assertEquals(legacyJson, SecurePrefsCrypto.decrypt(legacyJson))
        assertEquals(
            SecurePrefsCrypto.DecryptResult.LegacyPlaintext(legacyJson),
            SecurePrefsCrypto.decryptDetailed(legacyJson),
        )

        assertEquals("", SecurePrefsCrypto.decrypt("enc_gcm_v1:not_valid_base64!!!"))
        assertEquals(
            SecurePrefsCrypto.DecryptResult.Failure,
            SecurePrefsCrypto.decryptDetailed("enc_gcm_v1:not_valid_base64!!!"),
        )
        assertEquals(
            SecurePrefsCrypto.DecryptResult.Failure,
            SecurePrefsCrypto.decryptDetailed("enc_gcm_v1:AAAA"),
        )
    }

    @Test
    fun `auto next checkout step blocks final order confirmation keywords`() {
        val script = TurboCheckoutJsHelper.buildClickNextCheckoutStepJs()
        val blockedSection = script.substringAfter("var blockedKeywords = [").substringBefore("];")
        assertTrue(blockedSection.contains("'تأكيد الحجز'"))
        assertTrue(blockedSection.contains("'تأكيد الطلب'"))
        assertTrue(blockedSection.contains("'تأكيد'"))
        assertTrue(blockedSection.contains("'confirm order'"))
        assertTrue(blockedSection.contains("'confirm booking'"))
        assertTrue(blockedSection.contains("'place order'"))
        assertTrue(blockedSection.contains("'submit'"))

        val mediumSection = script.substringAfter("var mediumKeywords = [").substringBefore("];")
        assertFalse(mediumSection.contains("'تأكيد'"))
        assertFalse(mediumSection.contains("'confirm'"))
    }
}
