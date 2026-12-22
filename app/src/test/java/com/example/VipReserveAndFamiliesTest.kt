package com.example

import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import com.example.data.web.VodafoneReserveScript
import com.example.ui.theme.RedCounterTheme
import com.example.ui.vip.FamiliesTabScreen
import com.example.ui.vip.RegistryTabScreen
import com.example.ui.vip.StatsTabScreen
import com.example.ui.vip.VaultTabScreen
import com.example.vip.SpecAnalyzer
import com.example.vip.VipVaultEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VipReserveAndFamiliesTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `registry card shows reserve button without making card itself clickable`() {
        val analysis = SpecAnalyzer.analyzeHtml("<p>01043333506</p>")
        var reserved: String? = null
        composeRule.setContent {
            RedCounterTheme {
                RegistryTabScreen(
                    analysisResult = analysis,
                    onReserveNumber = { reserved = it },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("registry_card_01043333506").performScrollTo().assertHasNoClickAction()
        composeRule.onNodeWithTag("registry_reserve_01043333506").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("01043333506", reserved)
    }

    @Test
    fun `families tab wraps pair in its own box with registry-style buttons including reserve`() {
        val analysis = SpecAnalyzer.analyzeHtml(
            """
            <p>01022223300</p>
            <p>01022223301</p>
            """.trimIndent()
        )
        var reserved: String? = null
        var starred: String? = null
        composeRule.setContent {
            RedCounterTheme {
                FamiliesTabScreen(
                    analysisResult = analysis,
                    onToggleStar = { starred = it.number },
                    onReserveNumber = { reserved = it },
                )
            }
        }
        composeRule.waitForIdle()

        val prefix = "family_pair_1_01022223300"
        composeRule.onNode(hasText("سلسلة بفارق 1")).assertIsDisplayed()
        composeRule.onNode(hasText("سلسلة بفارق 1 (0)")).assertDoesNotExist()
        composeRule.onNode(hasText("زوج بفارق 1 (1)")).assertIsDisplayed()
        composeRule.onNode(hasText("رقمان")).assertIsDisplayed()
        composeRule.onNodeWithTag("${prefix}_box").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("${prefix}_card_01022223300").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("${prefix}_card_01022223301").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("${prefix}_copy_01022223300").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("${prefix}_star_01022223300").performScrollTo().performClick()
        composeRule.onNodeWithTag("${prefix}_reserve_01022223301").performScrollTo().performClick()
        assertEquals("01022223300", starred)
        assertEquals("01022223301", reserved)
    }

    @Test
    fun `stats detail view shows reserve button next to each number`() {
        val analysis = SpecAnalyzer.analyzeHtml("<p>01043333506</p>")
        var reserved: String? = null
        composeRule.setContent {
            RedCounterTheme {
                StatsTabScreen(
                    analysisResult = analysis,
                    onReserveNumber = { reserved = it },
                    onCopiedReport = {},
                )
            }
        }
        composeRule.waitForIdle()

        // Open GROUP_1 row (index 8) or GROUP_2 (index 9) depending on rule classification
        val targetRow = listOf(8, 9, 10, 5, 6, 7).first { idx ->
            analysis.statsTable20.firstOrNull { it.index == idx }?.count ?: 0 > 0
        }
        composeRule.onNodeWithTag("stats_row_$targetRow").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stats_reserve_01043333506").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("01043333506", reserved)
    }

    @Test
    fun `vault shows reserve button only for available numbers and hides it for unavailable ones`() {
        val analysis = SpecAnalyzer.analyzeHtml("<p>01043333506</p>")
        val entries = listOf(
            VipVaultEntry(number = "01043333506", savedAtMs = 1L),
            VipVaultEntry(number = "01099998888", savedAtMs = 2L),
        )
        var reservedPair: Pair<String, String>? = null
        composeRule.setContent {
            RedCounterTheme {
                VaultTabScreen(
                    vaultEntries = entries,
                    analysisResult = analysis,
                    onUpdateNote = { _, _ -> },
                    onRemoveEntry = {},
                    onReserveNumber = { num, src -> reservedPair = num to src },
                    onCopied = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("vault_reserve_btn_01043333506").performScrollTo().assertIsDisplayed().performClick()
        assertEquals("01043333506", reservedPair?.first)
        composeRule.onNodeWithTag("vault_reserve_btn_01099998888").assertDoesNotExist()
    }

    @Test
    fun `stats chain and pair rows render each group in its own box with reserve button`() {
        val analysis = SpecAnalyzer.analyzeHtml(
            """
            <p>01022223300</p>
            <p>01022223400</p>
            <p>01022223500</p>
            <p>01022224000</p>
            <p>01022224100</p>
            <p>01022224200</p>
            <p>01039991722</p>
            <p>01039991766</p>
            <p>01039991822</p>
            <p>01039991866</p>
            """.trimIndent()
        )
        var reserved: String? = null
        var starred: String? = null
        composeRule.setContent {
            RedCounterTheme {
                StatsTabScreen(
                    analysisResult = analysis,
                    onToggleStar = { starred = it.number },
                    onReserveNumber = { reserved = it },
                    onCopiedReport = {},
                )
            }
        }
        composeRule.waitForIdle()

        // Row 22 = سلسلة بفارق 100
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("stats_row_22"))
        composeRule.onNodeWithTag("stats_row_22").performClick()
        composeRule.waitForIdle()

        val chain1Prefix = "stats_chain_100_01022223300"
        val chain2Prefix = "stats_chain_100_01022224000"
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("${chain1Prefix}_box"))
        composeRule.onNodeWithTag("${chain1Prefix}_box").assertIsDisplayed()
        composeRule.onAllNodes(hasText("3 أرقام"))[0].assertIsDisplayed()
        composeRule.onNode(hasText("طول 3", substring = true)).assertDoesNotExist()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("${chain1Prefix}_card_01022223300"))
        composeRule.onNodeWithTag("${chain1Prefix}_card_01022223300").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("${chain1Prefix}_copy_01022223300"))
        composeRule.onNodeWithTag("${chain1Prefix}_copy_01022223300").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("${chain1Prefix}_star_01022223300"))
        composeRule.onNodeWithTag("${chain1Prefix}_star_01022223300").performClick()
        assertEquals("01022223300", starred)

        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("${chain2Prefix}_box"))
        composeRule.onNodeWithTag("${chain2Prefix}_box").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("${chain2Prefix}_reserve_01022224200"))
        composeRule.onNodeWithTag("${chain2Prefix}_reserve_01022224200").performClick()
        assertEquals("01022224200", reserved)

        // Return to Stats list and open Row 23 = زوج بفارق 100
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("stats_detail_back_button"))
        composeRule.onNodeWithTag("stats_detail_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("stats_row_23"))
        composeRule.onNodeWithTag("stats_row_23").performClick()
        composeRule.waitForIdle()

        // Header shows 2 (number of pairs) instead of 4 (number of individual lines)
        composeRule.onNode(hasText("2")).assertIsDisplayed()
        composeRule.onNode(hasText("4")).assertDoesNotExist()

        val pair1Prefix = "stats_pair_100_01039991722"
        val pair2Prefix = "stats_pair_100_01039991766"
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("${pair1Prefix}_box"))
        composeRule.onNodeWithTag("${pair1Prefix}_box").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("${pair1Prefix}_card_01039991822"))
        composeRule.onNodeWithTag("${pair1Prefix}_card_01039991822").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("${pair2Prefix}_box"))
        composeRule.onNodeWithTag("${pair2Prefix}_box").assertIsDisplayed()
        composeRule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("${pair2Prefix}_reserve_01039991866"))
        composeRule.onNodeWithTag("${pair2Prefix}_reserve_01039991866").performClick()
        assertEquals("01039991866", reserved)
    }

    @Test
    fun `families scope toggle switches between accepted only and all unique numbers`() {
        val base = SpecAnalyzer.analyzeHtml(
            """
            <p>01022223300</p>
            <p>01022223301</p>
            """.trimIndent()
        )
        // Mark the second number as rejected while keeping it in analyzedNumbers
        val mixed = base.copy(
            analyzedNumbers = base.analyzedNumbers.map { item ->
                if (item.number == "01022223301") {
                    item.copy(acceptanceStatus = com.example.vip.AcceptanceStatus.REJECTED)
                } else {
                    item
                }
            }
        )
        composeRule.setContent {
            RedCounterTheme {
                FamiliesTabScreen(analysisResult = mixed)
            }
        }
        composeRule.waitForIdle()

        // Default: accepted only -> rejected number excluded, so pair does not exist
        composeRule.onNode(hasText("من المقبولة فقط")).assertIsDisplayed()
        composeRule.onNodeWithTag("family_pair_1_01022223300_box").assertDoesNotExist()

        // Toggle to all unique numbers -> pair appears
        composeRule.onNodeWithTag("family_scope_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("من كل الأرقام")).assertIsDisplayed()
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasTestTag("family_pair_1_01022223300_box"))
        composeRule.onNodeWithTag("family_pair_1_01022223300_box").assertIsDisplayed()

        // Toggle back to accepted only -> pair disappears again
        composeRule.onAllNodes(hasScrollToNodeAction())[0].performScrollToNode(hasTestTag("family_scope_toggle"))
        composeRule.onNodeWithTag("family_scope_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasText("من المقبولة فقط")).assertIsDisplayed()
        composeRule.onNodeWithTag("family_pair_1_01022223300_box").assertDoesNotExist()
    }

    @Test
    fun `reserve script sanitizes digits and stops at WAITING_USER_MYSELF after opening dropdown`() {
        val js = VodafoneReserveScript.buildReserveNumberJs(
            phoneNumber = "010 4333-3506",
            attemptNonce = 7L,
            resumeStage = VodafoneReserveScript.STAGE_AFTER_PLAN_CHOSEN,
        )
        assertTrue(js.contains("01043333506"))
        assertTrue(js.contains("043333506"))
        assertTrue(js.contains("43333506"))
        assertTrue(js.contains("01043333506_7"))
        assertTrue(js.contains("2000"))
        assertTrue(js.contains("عدد الخطوط"))
        assertTrue(js.contains("CARD_CLICKED_WAITING_DELAY"))
        assertTrue(js.contains("اختر هذا الخط"))
        assertTrue(js.contains("isFixedOrSticky"))
        assertTrue(js.contains("اختار باقه"))
        assertTrue(js.contains("red+ essential"))
        assertTrue(js.contains("بتشتري لمين"))
        assertTrue(js.contains("لنفسي"))
        assertTrue(js.contains("AFTER_PLAN_CHOSEN"))
        assertTrue(js.contains("queryAllDeep"))
        assertTrue(js.contains("isMyselfConfirmedInDom"))
        assertTrue(js.contains("WAITING_USER_MYSELF"))
        assertTrue(js.contains("who_dropdown_clicked"))
        assertTrue(!js.contains("DROPDOWN_OPENED_WAITING_DELAY"))
        assertTrue(!js.contains("VERIFYING_MYSELF_SELECTION"))
    }

    @Test
    fun `fill user details script embeds escaped profile fields excludes factory serial and selects payment proof after next`() {
        val js = VodafoneReserveScript.buildFillUserDetailsJs(
            nationalId = "2990101-1234567",
            firstName = "أحمد",
            lastName = "محمد",
            paymentProofOption = "DEPOSIT",
            attemptNonce = 42L,
        )
        assertTrue(js.contains("29901011234567"))
        assertTrue(js.contains("أحمد"))
        assertTrue(js.contains("محمد"))
        assertTrue(js.contains("DEPOSIT"))
        assertTrue(js.contains("fill_42"))
        assertTrue(js.contains("المصنع"))
        assertTrue(js.contains("el.maxLength === 14"))
        assertTrue(js.contains("الرقم القومي"))
        assertTrue(js.contains("الاسم الاول"))
        assertTrue(js.contains("الاسم الاخير"))
        assertTrue(js.contains("fieldsFilledAt"))
        assertTrue(js.contains("preNextDelayMs = 1200"))
        assertTrue(!js.contains("scrollBy(0, 360)"))
        assertTrue(!js.contains("scrollBy(0, 280)"))
        assertTrue(!js.contains("nextBtn.scrollIntoView"))
        assertTrue(js.contains("التالي"))
        assertTrue(js.contains("NEXT_CLICKED_WAITING_PAYMENT"))
        assertTrue(js.contains("بيانات دعم الدفع"))
        assertTrue(js.contains("تقديم احد المستندات"))
        assertTrue(js.contains("دفع مبلغ التامين"))
        assertTrue(js.contains("VERIFYING_PAYMENT_OPTION"))
        assertTrue(js.contains("paymentSelected"))
        assertTrue(js.contains("اقر علي مشاركه بياناتي"))
        assertTrue(js.contains("فوداوفن"))
        assertTrue(js.contains("WAITING_CONSENT_CHECKBOX"))
        assertTrue(js.contains("VERIFYING_CONSENT_CHECKBOX"))
        assertTrue(js.contains("consentChecked"))
        assertTrue(js.contains("الذهاب للدفع"))
        assertTrue(js.contains("WAITING_GO_TO_PAYMENT"))
        assertTrue(js.contains("goToPaymentClicked"))
        assertTrue(js.contains("queryAllDeep"))
    }

    @Test
    fun `reserve users store enforces pin lock and manages encrypted user profiles`() {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val store = com.example.util.ReserveUsersStore(context)
        context.getSharedPreferences("red3_reserve_users_secure", android.content.Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        assertTrue(!store.hasPin())
        assertTrue(!com.example.util.ReserveUsersStore.isValidPin("123"))
        assertTrue(com.example.util.ReserveUsersStore.isValidPin("1234"))
        assertTrue(!com.example.util.ReserveUsersStore.isValidNationalId("12345"))
        assertTrue(com.example.util.ReserveUsersStore.isValidNationalId("29901011234567"))

        assertTrue(store.setPin("2580"))
        assertTrue(store.hasPin())
        assertTrue(store.verifyPin("2580"))
        assertTrue(!store.verifyPin("0000"))
        assertTrue(!store.changePin("9999", "1357"))
        assertTrue(store.changePin("2580", "1357"))
        assertTrue(!store.verifyPin("2580"))
        assertTrue(store.verifyPin("1357"))

        val u1 = com.example.util.ReserveUserProfile(
            id = "u1",
            nationalId = "29901011234567",
            firstName = "أحمد",
            lastName = "علي",
            paymentProofOption = com.example.util.PaymentProofOption.DOCUMENTS,
        )
        val u2 = com.example.util.ReserveUserProfile(
            id = "u2",
            nationalId = "30002027654321",
            firstName = "سارة",
            lastName = "حسن",
            paymentProofOption = com.example.util.PaymentProofOption.DEPOSIT,
        )
        assertEquals("••••••••••4567", u1.maskedNationalId())
        assertEquals("أحمد علي", u1.fullName)
        assertEquals(
            com.example.util.PaymentProofOption.DOCUMENTS,
            com.example.util.PaymentProofOption.fromStored(null),
        )
        assertEquals(
            com.example.util.PaymentProofOption.DEPOSIT,
            com.example.util.PaymentProofOption.fromStored("DEPOSIT"),
        )

        store.upsertUser(u1)
        store.upsertUser(u2)
        val loaded = store.loadUsers()
        assertEquals(2, loaded.size)
        assertEquals("29901011234567", loaded[0].nationalId)
        assertEquals(com.example.util.PaymentProofOption.DOCUMENTS, loaded[0].paymentProofOption)
        assertEquals("سارة حسن", loaded[1].fullName)
        assertEquals(com.example.util.PaymentProofOption.DEPOSIT, loaded[1].paymentProofOption)

        val updated = u1.copy(
            firstName = "محمود",
            paymentProofOption = com.example.util.PaymentProofOption.DEPOSIT,
        )
        store.upsertUser(updated)
        val reloadedU1 = store.loadUsers().first { it.id == "u1" }
        assertEquals("محمود علي", reloadedU1.fullName)
        assertEquals(com.example.util.PaymentProofOption.DEPOSIT, reloadedU1.paymentProofOption)

        store.deleteUser("u1")
        val afterDelete = store.loadUsers()
        assertEquals(1, afterDelete.size)
        assertEquals("u2", afterDelete[0].id)
    }

    @Test
    fun `reserve back navigation steps back only during active reserve flow`() {
        assertEquals(
            com.example.ui.screens.ReserveBackAction.EXIT_TO_APP,
            com.example.ui.screens.resolveReserveBackAction(
                isReserveFlowActive = false,
                isUserPickerOpen = false,
                canWebViewGoBack = true,
            ),
        )
        assertEquals(
            com.example.ui.screens.ReserveBackAction.EXIT_TO_APP,
            com.example.ui.screens.resolveReserveBackAction(
                isReserveFlowActive = false,
                isUserPickerOpen = true,
                canWebViewGoBack = true,
            ),
        )
        assertEquals(
            com.example.ui.screens.ReserveBackAction.DISMISS_USER_PICKER,
            com.example.ui.screens.resolveReserveBackAction(
                isReserveFlowActive = true,
                isUserPickerOpen = true,
                canWebViewGoBack = true,
            ),
        )
        assertEquals(
            com.example.ui.screens.ReserveBackAction.WEBVIEW_GO_BACK,
            com.example.ui.screens.resolveReserveBackAction(
                isReserveFlowActive = true,
                isUserPickerOpen = false,
                canWebViewGoBack = true,
            ),
        )
        assertEquals(
            com.example.ui.screens.ReserveBackAction.EXIT_TO_APP,
            com.example.ui.screens.resolveReserveBackAction(
                isReserveFlowActive = true,
                isUserPickerOpen = false,
                canWebViewGoBack = false,
            ),
        )
    }
}
