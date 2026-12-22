package com.example.data.web

import org.json.JSONObject

/**
 * Builds JavaScript evaluated inside the live Vodafone eShop WebView to paste a selected phone
 * number into the search/filter box and click its matching "اختر هذا الخط" button.
 */
object VodafoneReserveScript {

    fun buildReserveNumberJs(phoneNumber: String): String {
        val digits = phoneNumber.filter { it.isDigit() }
        val escapedDigits = JSONObject.quote(digits)
        val escapedShortDigits = JSONObject.quote(
            if (digits.length == 11 && digits.startsWith("01")) digits.substring(3) else digits
        )

        return """
        (function() {
            var fullNum = $escapedDigits;
            var shortNum = $escapedShortDigits;
            if (!fullNum) {
                return JSON.stringify({ status: "INVALID_NUMBER", inputFilled: false, buttonClicked: false, detail: "" });
            }

            function norm(t) {
                return (t || "")
                    .replace(/[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF\u00AD]/g, "")
                    .replace(/[\u00a0\u2009\u202f]/g, " ")
                    .replace(/\s+/g, " ")
                    .trim();
            }

            function digitsOnly(t) {
                return (t || "").replace(/[^\d]/g, "");
            }

            function isVisible(el) {
                if (!el) return false;
                var style = window.getComputedStyle(el);
                if (!style || style.display === "none" || style.visibility === "hidden" || parseFloat(style.opacity || "1") === 0) {
                    return false;
                }
                var rect = el.getBoundingClientRect();
                return rect.width > 0 && rect.height > 0;
            }

            function isChooseLineText(rawText) {
                var t = norm(rawText).toLowerCase();
                if (!t || t.length > 48) return false;
                return t.indexOf("اختر هذا الخط") !== -1 ||
                    t.indexOf("اختيار هذا الخط") !== -1 ||
                    t.indexOf("اختار هذا الخط") !== -1 ||
                    t.indexOf("إختر هذا الخط") !== -1 ||
                    t.indexOf("اختر الخط") !== -1 ||
                    t.indexOf("choose this line") !== -1 ||
                    t.indexOf("select this line") !== -1 ||
                    t.indexOf("choose this number") !== -1 ||
                    t.indexOf("select this number") !== -1;
            }

            function containerHasNumber(el) {
                var cur = el;
                for (var depth = 0; cur && cur !== document.body && depth < 10; depth++) {
                    var textDigits = digitsOnly(cur.textContent || "");
                    if (textDigits.indexOf(fullNum) !== -1 || (shortNum.length >= 8 && textDigits.indexOf(shortNum) !== -1)) {
                        // Avoid matching the whole pool container when multiple cards exist
                        var otherBtnCount = cur.querySelectorAll("button, a[role='button']").length;
                        if (otherBtnCount <= 4 || depth <= 4) {
                            return true;
                        }
                    }
                    cur = cur.parentElement;
                }
                return false;
            }

            function safeClick(el) {
                try { el.scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
                try { el.focus(); } catch (e) {}
                try { el.click(); return true; } catch (e) {}
                try {
                    el.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true, view: window }));
                    return true;
                } catch (e) {}
                return false;
            }

            function setNativeInputValue(input, val) {
                var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value");
                if (setter && setter.set) {
                    setter.set.call(input, val);
                } else {
                    input.value = val;
                }
                input.dispatchEvent(new Event("focus", { bubbles: true }));
                input.dispatchEvent(new Event("input", { bubbles: true }));
                input.dispatchEvent(new Event("change", { bubbles: true }));
                input.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true }));
                input.dispatchEvent(new KeyboardEvent("keyup", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true }));
            }

            function findBestChooseButton() {
                var root = document.querySelector("vf-lines-pool") || document;
                var candidates = root.querySelectorAll("button, a, [role='button'], input[type='button'], input[type='submit']");
                var allMatchingBtns = [];
                var cardMatchedBtns = [];
                for (var i = 0; i < candidates.length; i++) {
                    var el = candidates[i];
                    if (el.disabled || !isVisible(el)) continue;
                    var label = el.tagName === "INPUT" ? (el.value || "") : (el.textContent || el.innerText || el.getAttribute("aria-label") || "");
                    if (!isChooseLineText(label)) continue;
                    allMatchingBtns.push(el);
                    if (containerHasNumber(el)) {
                        cardMatchedBtns.push(el);
                    }
                }
                if (cardMatchedBtns.length > 0) return cardMatchedBtns[0];
                if (allMatchingBtns.length === 1) return allMatchingBtns[0];
                return null;
            }

            function findNumberCardElement() {
                var root = document.querySelector("vf-lines-pool") || document;
                var nodes = root.querySelectorAll("p, span, div, a, button, li, label, strong");
                var best = null;
                for (var i = 0; i < nodes.length; i++) {
                    var el = nodes[i];
                    if (el.children.length > 3 || !isVisible(el)) continue;
                    var raw = norm(el.textContent || "");
                    if (raw.length < 8 || raw.length > 36) continue;
                    var d = digitsOnly(raw);
                    if (d === fullNum || (shortNum.length >= 8 && d.indexOf(shortNum) !== -1 && d.length <= 12)) {
                        best = el;
                        break;
                    }
                }
                return best;
            }

            function findBestSearchInput() {
                var inputs = document.querySelectorAll("input");
                var best = null;
                var bestScore = -1;
                var kwRe = /رقم|بحث|ابحث|أبحث|ابحث عن|خط|موبايل|010|search|number|phone|mobile|line|msisdn|digit|filter/i;

                for (var i = 0; i < inputs.length; i++) {
                    var inp = inputs[i];
                    var type = (inp.getAttribute("type") || "text").toLowerCase();
                    if (type === "hidden" || type === "checkbox" || type === "radio" || type === "submit" || type === "button" || type === "password" || type === "email" || type === "file") {
                        continue;
                    }
                    if (inp.disabled || inp.readOnly || !isVisible(inp)) continue;

                    var meta = norm(
                        (inp.getAttribute("placeholder") || "") + " " +
                        (inp.getAttribute("aria-label") || "") + " " +
                        (inp.getAttribute("name") || "") + " " +
                        (inp.getAttribute("id") || "") + " " +
                        (inp.className || "")
                    );
                    var score = 0;
                    if (kwRe.test(meta)) score += 60;
                    if (inp.closest && inp.closest("vf-lines-pool, #red-panel, #flex-panel, [class*='line'], [class*='search'], [class*='filter']")) score += 45;
                    if (type === "tel" || type === "search" || type === "number") score += 25;
                    var maxLen = inp.maxLength || -1;
                    if (maxLen === 11 || maxLen === 8) score += 25;
                    if (score <= 0) {
                        var rect = inp.getBoundingClientRect();
                        if (rect.width >= 120 && type === "text") score += 10;
                    }
                    if (score > bestScore) {
                        bestScore = score;
                        best = inp;
                    }
                }
                return bestScore >= 10 ? best : null;
            }

            // 1. Try clicking "اختر هذا الخط" if the matching card or single filtered result is already visible
            var alreadyBtn = findBestChooseButton();
            if (alreadyBtn) {
                var clickedNow = safeClick(alreadyBtn);
                return JSON.stringify({
                    status: clickedNow ? "CLICKED" : "WAITING_PAGE",
                    inputFilled: true,
                    buttonClicked: clickedNow,
                    detail: "choose_button_found"
                });
            }

            // 2. Paste the number into the dedicated search/filter input if not already filled
            var inputFilled = false;
            var input = findBestSearchInput();
            if (input) {
                var expectedValue = (input.maxLength === 8) ? shortNum : fullNum;
                var currentDigits = digitsOnly(input.value || "");
                var alreadyFilled = currentDigits === digitsOnly(expectedValue) || currentDigits === fullNum;
                if (!alreadyFilled) {
                    try { input.scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
                    try { input.focus(); } catch (e) {}
                    setNativeInputValue(input, expectedValue);
                    // Trigger an adjacent explicit search icon/button if present (never the choose-line button)
                    var wrapper = input.parentElement;
                    if (wrapper) {
                        var nearbyBtns = wrapper.querySelectorAll("button, [role='button']");
                        for (var b = 0; b < nearbyBtns.length; b++) {
                            var nb = nearbyBtns[b];
                            if (nb.disabled || !isVisible(nb)) continue;
                            var nbText = norm(nb.textContent || nb.getAttribute("aria-label") || "");
                            if (!isChooseLineText(nbText) && /بحث|search|go|apply|تطبيق|ابحث/i.test(nbText)) {
                                safeClick(nb);
                                break;
                            }
                        }
                    }
                }
                inputFilled = true;
            }

            // 3. Re-check after filling in case filtering is synchronous
            var postFillBtn = findBestChooseButton();
            if (postFillBtn) {
                var clickedAfter = safeClick(postFillBtn);
                return JSON.stringify({
                    status: clickedAfter ? "CLICKED" : "INPUT_FILLED_WAITING_BUTTON",
                    inputFilled: inputFilled,
                    buttonClicked: clickedAfter,
                    detail: "clicked_after_fill"
                });
            }

            // 4. If the number card itself is visible, select it once per attempt token so "اختر هذا الخط" appears
            var numCard = findNumberCardElement();
            if (numCard) {
                var clickKey = "__vfReserveCardClicked_" + fullNum;
                if (!window[clickKey]) {
                    window[clickKey] = true;
                    safeClick(numCard);
                }
                return JSON.stringify({
                    status: "CARD_MATCHED_WAITING_BUTTON",
                    inputFilled: inputFilled,
                    buttonClicked: false,
                    detail: "card_selected"
                });
            }

            return JSON.stringify({
                status: inputFilled ? "INPUT_FILLED_WAITING_BUTTON" : "WAITING_PAGE",
                inputFilled: inputFilled,
                buttonClicked: false,
                detail: inputFilled ? "waiting_result" : "waiting_input"
            });
        })();
        """.trimIndent()
    }
}
