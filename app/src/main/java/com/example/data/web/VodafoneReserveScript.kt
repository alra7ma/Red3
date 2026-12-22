package com.example.data.web

import org.json.JSONObject

/**
 * Builds JavaScript evaluated inside the live Vodafone eShop WebView to:
 * 1. Paste the target phone number into the search/filter input.
 * 2. Click the matching line chip/card located above the "عدد الخطوط" counter.
 * 3. Wait 2 seconds (2000ms) after selecting the line.
 * 4. Click the sticky "إختر هذا الخط" button at the bottom of the page.
 */
object VodafoneReserveScript {

    const val POST_CARD_CLICK_DELAY_MS = 2_000L

    fun buildReserveNumberJs(
        phoneNumber: String,
        attemptNonce: Long = 0L,
        postCardClickDelayMs: Long = POST_CARD_CLICK_DELAY_MS,
    ): String {
        val digits = phoneNumber.filter { it.isDigit() }
        val short9Digits = if (digits.length == 11 && digits.startsWith("01")) digits.substring(2) else digits
        val short8Digits = if (digits.length == 11 && digits.startsWith("01")) digits.substring(3) else digits
        val escapedDigits = JSONObject.quote(digits)
        val escapedShort9Digits = JSONObject.quote(short9Digits)
        val escapedShort8Digits = JSONObject.quote(short8Digits)
        val attemptKey = JSONObject.quote("${digits}_$attemptNonce")
        val delayMs = postCardClickDelayMs.coerceAtLeast(0L)

        return """
        (function() {
            var fullNum = $escapedDigits;
            var short9 = $escapedShort9Digits;
            var short8 = $escapedShort8Digits;
            var attemptKey = $attemptKey;
            var requiredDelayMs = $delayMs;

            if (!fullNum) {
                return JSON.stringify({
                    status: "INVALID_NUMBER",
                    inputFilled: false,
                    cardClicked: false,
                    buttonClicked: false,
                    remainingMs: 0,
                    detail: ""
                });
            }

            if (!window.__vfReserveStates) {
                window.__vfReserveStates = {};
            }
            if (!window.__vfReserveStates[attemptKey]) {
                window.__vfReserveStates[attemptKey] = {
                    inputFilled: false,
                    cardClicked: false,
                    cardClickedAt: 0,
                    buttonClicked: false
                };
            }
            var state = window.__vfReserveStates[attemptKey];

            function norm(t) {
                return (t || "")
                    .replace(/[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF\u00AD\u0640]/g, "")
                    .replace(/[\u064B-\u065F\u0670]/g, "")
                    .replace(/[\u00a0\u2009\u202f]/g, " ")
                    .replace(/\s+/g, " ")
                    .trim();
            }

            function normArabic(t) {
                return norm(t)
                    .toLowerCase()
                    .replace(/[إأآٱ]/g, "ا")
                    .replace(/ى/g, "ي")
                    .replace(/ة/g, "ه");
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

            function isDisabled(el) {
                if (!el) return true;
                if (el.disabled === true) return true;
                var ariaDis = (el.getAttribute("aria-disabled") || "").toLowerCase();
                if (ariaDis === "true") return true;
                var cls = typeof el.className === "string" ? el.className : "";
                if (/\bdisabled\b/i.test(cls)) return true;
                var style = window.getComputedStyle(el);
                if (style && style.pointerEvents === "none") return true;
                return false;
            }

            function matchesTargetNumber(textDigits) {
                if (!textDigits) return false;
                if (textDigits.indexOf(fullNum) !== -1) return true;
                if (short9.length >= 8 && textDigits.indexOf(short9) !== -1) return true;
                if (short8.length >= 8 && textDigits.indexOf(short8) !== -1) return true;
                return false;
            }

            function isValueAlreadyTarget(currentDigits) {
                if (!currentDigits) return false;
                if (currentDigits === fullNum) return true;
                if (short9.length >= 8 && currentDigits === short9) return true;
                if (short8.length >= 8 && currentDigits === short8) return true;
                if (currentDigits.length >= 8 && fullNum.length >= currentDigits.length && fullNum.slice(-currentDigits.length) === currentDigits) {
                    return true;
                }
                return false;
            }

            function isChooseLineText(rawText) {
                var t = normArabic(rawText);
                if (!t || t.length > 48) return false;
                return t.indexOf("اختر هذا الخط") !== -1 ||
                    t.indexOf("اختيار هذا الخط") !== -1 ||
                    t.indexOf("اختار هذا الخط") !== -1 ||
                    t.indexOf("اختر الخط") !== -1 ||
                    t.indexOf("choose this line") !== -1 ||
                    t.indexOf("select this line") !== -1 ||
                    t.indexOf("choose this number") !== -1 ||
                    t.indexOf("select this number") !== -1;
            }

            function isCounterText(rawText) {
                var t = normArabic(rawText);
                if (!t || t.length > 64) return false;
                return t.indexOf("عدد الخطوط") !== -1 ||
                    t.indexOf("number of lines") !== -1 ||
                    t.indexOf("lines count") !== -1;
            }

            function isFixedOrSticky(el) {
                var cur = el;
                for (var i = 0; cur && cur !== document.body && i < 5; i++) {
                    var pos = (window.getComputedStyle(cur).position || "").toLowerCase();
                    if (pos === "fixed" || pos === "sticky") return true;
                    cur = cur.parentElement;
                }
                return false;
            }

            function dispatchTapClick(el, shouldScroll) {
                if (!el) return false;
                if (shouldScroll) {
                    try { el.scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
                }
                try { el.focus(); } catch (e) {}
                try {
                    if (typeof PointerEvent === "function") {
                        el.dispatchEvent(new PointerEvent("pointerdown", { bubbles: true, cancelable: true, view: window }));
                    }
                } catch (e) {}
                try {
                    el.dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true, view: window }));
                } catch (e) {}
                try {
                    if (typeof PointerEvent === "function") {
                        el.dispatchEvent(new PointerEvent("pointerup", { bubbles: true, cancelable: true, view: window }));
                    }
                } catch (e) {}
                try {
                    el.dispatchEvent(new MouseEvent("mouseup", { bubbles: true, cancelable: true, view: window }));
                } catch (e) {}
                try {
                    el.click();
                    return true;
                } catch (e) {}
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

            function findBestSearchInput() {
                var inputs = document.querySelectorAll("input");
                var best = null;
                var bestScore = -1;
                var kwRe = /رقم|يشمل|بحث|ابحث|أبحث|خط|موبايل|010|search|number|phone|mobile|line|msisdn|digit|filter/i;

                for (var i = 0; i < inputs.length; i++) {
                    var inp = inputs[i];
                    var type = (inp.getAttribute("type") || "text").toLowerCase();
                    if (type === "hidden" || type === "checkbox" || type === "radio" || type === "submit" || type === "button" || type === "password" || type === "email" || type === "file") {
                        continue;
                    }
                    if (inp.disabled || inp.readOnly || !isVisible(inp)) continue;

                    var parentText = inp.parentElement ? norm(inp.parentElement.textContent || "").slice(0, 80) : "";
                    var meta = norm(
                        (inp.getAttribute("placeholder") || "") + " " +
                        (inp.getAttribute("aria-label") || "") + " " +
                        (inp.getAttribute("name") || "") + " " +
                        (inp.getAttribute("id") || "") + " " +
                        (inp.className || "") + " " +
                        parentText
                    );
                    var score = 0;
                    if (kwRe.test(meta)) score += 60;
                    if (inp.closest && inp.closest("vf-lines-pool, #red-panel, #flex-panel, [class*='line'], [class*='search'], [class*='filter']")) score += 45;
                    if (type === "tel" || type === "search" || type === "number") score += 25;
                    var maxLen = inp.maxLength || -1;
                    if (maxLen === 11 || maxLen === 9 || maxLen === 8) score += 25;
                    if (score <= 0) {
                        var rect = inp.getBoundingClientRect();
                        if (rect.width >= 100 && type === "text") score += 10;
                    }
                    if (score > bestScore) {
                        bestScore = score;
                        best = inp;
                    }
                }
                return bestScore >= 10 ? best : null;
            }

            function findCounterElement() {
                var nodes = document.querySelectorAll("p, span, div, label, strong, h2, h3, h4, h5");
                var best = null;
                var bestArea = Infinity;
                for (var i = 0; i < nodes.length; i++) {
                    var el = nodes[i];
                    if (el.children.length > 4 || !isVisible(el)) continue;
                    var raw = norm(el.textContent || "");
                    if (!isCounterText(raw)) continue;
                    var rect = el.getBoundingClientRect();
                    var area = rect.width * rect.height;
                    if (area > 0 && area < bestArea) {
                        bestArea = area;
                        best = el;
                    }
                }
                return best;
            }

            function countDistinctPhoneNumbers(el) {
                var text = el ? (el.textContent || "") : "";
                var matches = text.match(/01[0125]\d{8}/g);
                if (!matches) return 0;
                var seen = {};
                var count = 0;
                for (var i = 0; i < matches.length; i++) {
                    if (!seen[matches[i]]) {
                        seen[matches[i]] = true;
                        count++;
                    }
                }
                return count;
            }

            function resolveClickableLineChip(textEl) {
                if (!textEl) return null;
                var clickableRe = /\b(chip|card|sim|line|number|item|option|pill|selectable)\b/i;
                var best = textEl;
                var cur = textEl;
                for (var depth = 0; cur && cur !== document.body && cur !== document.documentElement && depth < 5; depth++) {
                    if (cur.tagName === "VF-LINES-POOL" || cur.tagName === "FORM" || cur.tagName === "MAIN") break;
                    if (cur.querySelector && cur.querySelector("input[type='text'], input[type='tel'], input[type='search'], input[type='number'], input:not([type])")) break;
                    if (isCounterText(cur.textContent || "")) break;
                    if (countDistinctPhoneNumbers(cur) > 1) break;

                    var tag = cur.tagName;
                    var role = (cur.getAttribute("role") || "").toLowerCase();
                    var cls = typeof cur.className === "string" ? cur.className : "";
                    var cursor = (window.getComputedStyle(cur).cursor || "").toLowerCase();
                    var hasTab = cur.hasAttribute("tabindex");

                    if (tag === "BUTTON" || tag === "A" || tag === "LABEL" || tag === "LI" ||
                        role === "button" || role === "radio" || role === "option" ||
                        hasTab || cursor === "pointer" || clickableRe.test(cls)) {
                        best = cur;
                        if (tag === "BUTTON" || tag === "A" || tag === "LABEL" || role === "button" || role === "radio") {
                            break;
                        }
                    }
                    cur = cur.parentElement;
                }
                return best;
            }

            function findLineChipAboveCounter() {
                var counterEl = findCounterElement();
                var counterRect = counterEl ? counterEl.getBoundingClientRect() : null;
                var nodes = document.querySelectorAll("button, a, label, li, p, span, div, strong");
                var bestEl = null;
                var bestScore = -1e9;

                for (var i = 0; i < nodes.length; i++) {
                    var el = nodes[i];
                    if (el.tagName === "INPUT" || el.tagName === "TEXTAREA" || el.tagName === "SELECT") continue;
                    if (el.children.length > 4 || !isVisible(el)) continue;
                    if (el.closest && el.closest("input, select, textarea, nav, header, footer")) continue;

                    var raw = norm(el.textContent || "");
                    if (raw.length < 8 || raw.length > 42) continue;
                    if (isCounterText(raw) || isChooseLineText(raw)) continue;

                    var d = digitsOnly(raw);
                    if (d.length < 8 || d.length > 13) continue;
                    if (!matchesTargetNumber(d)) continue;

                    var rect = el.getBoundingClientRect();
                    var score = 0;
                    if (d === fullNum) score += 200;
                    else if (d.indexOf(fullNum) !== -1) score += 160;
                    else score += 100;

                    if (el.closest && el.closest("vf-lines-pool")) score += 80;
                    if (el.tagName === "BUTTON" || el.tagName === "LABEL" || el.getAttribute("role") === "button") score += 40;

                    if (counterRect) {
                        var isAboveCounter = rect.top < counterRect.bottom && rect.bottom <= counterRect.bottom + 24;
                        if (isAboveCounter) {
                            var gap = Math.max(0, counterRect.top - rect.bottom);
                            score += 500 - Math.min(gap, 400);
                        } else {
                            score -= 200;
                        }
                    }

                    if (score > bestScore) {
                        bestScore = score;
                        bestEl = el;
                    }
                }
                return resolveClickableLineChip(bestEl);
            }

            function findBottomChooseButton() {
                var candidates = document.querySelectorAll("button, a, [role='button'], input[type='button'], input[type='submit'], [class*='btn'], [class*='button']");
                var viewportH = window.innerHeight || document.documentElement.clientHeight || 800;
                var best = null;
                var bestScore = -1e9;

                for (var i = 0; i < candidates.length; i++) {
                    var el = candidates[i];
                    if (!isVisible(el) || isDisabled(el)) continue;
                    var label = el.tagName === "INPUT" ? (el.value || "") : (el.textContent || el.innerText || el.getAttribute("aria-label") || "");
                    if (!isChooseLineText(label)) continue;

                    var rect = el.getBoundingClientRect();
                    var normalizedLabel = normArabic(label);
                    var score = 0;
                    if (isFixedOrSticky(el)) score += 250;
                    if (rect.bottom >= viewportH * 0.55) score += 150;
                    if (normalizedLabel === "اختر هذا الخط") score += 60;
                    if (el.tagName === "BUTTON") score += 30;
                    score += Math.min(rect.bottom, 2000) / 20;

                    if (score > bestScore) {
                        bestScore = score;
                        best = el;
                    }
                }
                return best;
            }

            if (state.buttonClicked) {
                return JSON.stringify({
                    status: "CLICKED",
                    inputFilled: true,
                    cardClicked: true,
                    buttonClicked: true,
                    remainingMs: 0,
                    detail: "already_clicked"
                });
            }

            // Step 1: Paste the number into the dedicated search/filter input once per attempt
            if (!state.inputFilled) {
                var input = findBestSearchInput();
                if (!input) {
                    return JSON.stringify({
                        status: "WAITING_PAGE",
                        inputFilled: false,
                        cardClicked: false,
                        buttonClicked: false,
                        remainingMs: 0,
                        detail: "waiting_input"
                    });
                }
                var expectedValue = fullNum;
                if (input.maxLength === 8) {
                    expectedValue = short8;
                } else if (input.maxLength === 9) {
                    expectedValue = short9;
                }
                var currentDigits = digitsOnly(input.value || "");
                var alreadyFilled = isValueAlreadyTarget(currentDigits);
                state.inputFilled = true;
                if (!alreadyFilled) {
                    try { input.scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
                    try { input.focus(); } catch (e) {}
                    setNativeInputValue(input, expectedValue);
                    var wrapper = input.parentElement;
                    if (wrapper) {
                        var nearbyBtns = wrapper.querySelectorAll("button, [role='button']");
                        for (var b = 0; b < nearbyBtns.length; b++) {
                            var nb = nearbyBtns[b];
                            if (isDisabled(nb) || !isVisible(nb)) continue;
                            var nbText = norm(nb.textContent || nb.getAttribute("aria-label") || "");
                            if (!isChooseLineText(nbText) && /بحث|search|go|apply|تطبيق|ابحث/i.test(nbText)) {
                                dispatchTapClick(nb, false);
                                break;
                            }
                        }
                    }
                    return JSON.stringify({
                        status: "INPUT_FILLED_WAITING_CARD",
                        inputFilled: true,
                        cardClicked: false,
                        buttonClicked: false,
                        remainingMs: 0,
                        detail: "input_filled"
                    });
                }
            }

            // Step 2: Click the line chip/card located above the "عدد الخطوط" counter
            if (!state.cardClicked) {
                var lineChip = findLineChipAboveCounter();
                if (!lineChip) {
                    return JSON.stringify({
                        status: "INPUT_FILLED_WAITING_CARD",
                        inputFilled: true,
                        cardClicked: false,
                        buttonClicked: false,
                        remainingMs: 0,
                        detail: "waiting_line_card"
                    });
                }
                var tappedCard = dispatchTapClick(lineChip, true);
                if (!tappedCard) {
                    return JSON.stringify({
                        status: "INPUT_FILLED_WAITING_CARD",
                        inputFilled: true,
                        cardClicked: false,
                        buttonClicked: false,
                        remainingMs: 0,
                        detail: "line_card_click_failed"
                    });
                }
                state.cardClicked = true;
                state.cardClickedAt = Date.now();
                return JSON.stringify({
                    status: "CARD_CLICKED_WAITING_DELAY",
                    inputFilled: true,
                    cardClicked: true,
                    buttonClicked: false,
                    remainingMs: requiredDelayMs,
                    detail: "card_clicked"
                });
            }

            // Step 3: Wait 2 seconds after clicking the line chip
            var elapsedMs = Date.now() - state.cardClickedAt;
            if (elapsedMs < requiredDelayMs) {
                return JSON.stringify({
                    status: "CARD_CLICKED_WAITING_DELAY",
                    inputFilled: true,
                    cardClicked: true,
                    buttonClicked: false,
                    remainingMs: Math.max(0, requiredDelayMs - elapsedMs),
                    detail: "waiting_post_card_delay"
                });
            }

            // Step 4: Click the "إختر هذا الخط" button anchored at the bottom of the page
            var bottomBtn = findBottomChooseButton();
            if (!bottomBtn) {
                return JSON.stringify({
                    status: "WAITING_BOTTOM_BUTTON",
                    inputFilled: true,
                    cardClicked: true,
                    buttonClicked: false,
                    remainingMs: 0,
                    detail: "waiting_bottom_choose_button"
                });
            }
            var clickedBottom = dispatchTapClick(bottomBtn, !isFixedOrSticky(bottomBtn));
            if (clickedBottom) {
                state.buttonClicked = true;
            }
            return JSON.stringify({
                status: clickedBottom ? "CLICKED" : "WAITING_BOTTOM_BUTTON",
                inputFilled: true,
                cardClicked: true,
                buttonClicked: clickedBottom,
                remainingMs: 0,
                detail: clickedBottom ? "bottom_choose_clicked" : "bottom_choose_click_failed"
            });
        })();
        """.trimIndent()
    }
}
