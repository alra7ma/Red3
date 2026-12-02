package com.example

import com.example.data.web.TurboCheckoutJsHelper
import com.example.model.CheckoutAutofillProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurboCheckoutTest {

    @Test
    fun `checkout profile counts configured non-blank fields accurately`() {
        val empty = CheckoutAutofillProfile()
        assertFalse(empty.hasAnyField)
        assertEquals(0, empty.configuredFieldCount)

        val partial = CheckoutAutofillProfile(
            fullName = "أحمد محمد",
            nationalId = "29501011234567",
            phoneNumber = "01012345678",
            email = "  ",
            notes = "",
        )
        assertTrue(partial.hasAnyField)
        assertEquals(3, partial.configuredFieldCount)
    }

    @Test
    fun `js string escaper neutralizes quotes newlines and html brackets`() {
        val raw = "O'Brien \"Test\"\n<script>\\end"
        val escaped = TurboCheckoutJsHelper.escapeJsString(raw)

        assertFalse(escaped.contains("\n"))
        assertFalse(escaped.contains("<"))
        assertFalse(escaped.contains(">"))
        assertTrue(escaped.contains("\\'"))
        assertTrue(escaped.contains("\\\""))
        assertTrue(escaped.contains("\\\\"))
    }

    @Test
    fun `smart form fill script embeds trimmed fields and angular-safe events`() {
        val profile = CheckoutAutofillProfile(
            fullName = "  كريم علي  ",
            nationalId = "29805051234567",
            phoneNumber = "01099887766",
            email = "karim@example.com",
            notes = "القاهرة",
        )
        val script = TurboCheckoutJsHelper.buildSmartFormFillJs(profile)

        assertTrue(script.contains("كريم علي"))
        assertTrue(script.contains("29805051234567"))
        assertTrue(script.contains("01099887766"))
        assertTrue(script.contains("karim@example.com"))
        assertTrue(script.contains("dispatchEvent(new Event('input'"))
        assertTrue(script.contains("HTMLInputElement.prototype"))
    }

    @Test
    fun `active element insert script escapes value safely`() {
        val script = TurboCheckoutJsHelper.buildInsertIntoActiveElementJs("010'555")
        assertTrue(script.contains("010\\'555"))
        assertTrue(script.contains("document.activeElement"))
    }
}
