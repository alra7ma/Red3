package com.example

import android.content.Intent
import com.example.util.InternalLaunchGuard
import com.example.util.InternalLaunchGuard.attachInternalToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndHardeningTest {

    @Test
    fun `internal launch guard blocks untrusted phishing URLs and non-https schemes`() {
        val spoofingIntent = Intent()

        assertNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(spoofingIntent, "http://vodafone.com.eg"))
        assertNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(spoofingIntent, "javascript:alert(1)"))
        assertNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(spoofingIntent, "file:///etc/passwd"))
        assertNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(spoofingIntent, "https://evil-vodafone.com/phish"))

        assertEquals(
            "https://eshop.vodafone.com.eg/shop/home",
            InternalLaunchGuard.sanitizeExternalNavigationUrl(
                spoofingIntent,
                "https://eshop.vodafone.com.eg/shop/home",
            ),
        )

        assertEquals(
            "https://stats.example.org/live",
            InternalLaunchGuard.sanitizeExternalNavigationUrl(
                spoofingIntent,
                "https://stats.example.org/live",
                knownCounterUrls = setOf("https://stats.example.org/live"),
            ),
        )

        val internalIntent = Intent().attachInternalToken()
        assertTrue(InternalLaunchGuard.hasValidInternalToken(internalIntent))
        assertNotNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(internalIntent, "https://custom.domain/counter"))
        assertNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(internalIntent, "javascript:alert(1)"))
    }
}
