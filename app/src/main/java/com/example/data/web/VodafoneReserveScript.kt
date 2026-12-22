package com.example.data.web

import org.json.JSONObject

/**
 * Builds JavaScript evaluated inside the live Vodafone eShop WebView to execute the full
 * automated reservation flow:
 * 1. Paste the target phone number into the "الرقم يشمل" search/filter input.
 * 2. Click the matching line chip/card located above the "عدد الخطوط" counter.
 * 3. Wait 2 seconds (2000ms) after selecting the line.
 * 4. Click the sticky "إختر هذا الخط" button at the bottom of the page.
 * 5. Wait for the "الباقات" page and click "إختار باقة" (preferring RED+ ESSENTIAL).
 * 6. On the "الملخص" page, scroll to "بتشتري لمين؟", click "إختر" once, then STOP and return
 *    WAITING_USER_MYSELF so the user selects "لنفسي" manually and taps "إتمام العملية".
 * 7. [buildFillUserDetailsJs] fills National ID, first name, and last name from the chosen user profile.
 */
object VodafoneReserveScript {

    const val POST_CARD_CLICK_DELAY_MS = 2_000L
    const val PRE_NEXT_CLICK_DELAY_MS = 1_200L

    const val STAGE_START = "START"
    const val STAGE_AFTER_LINE_CHOSEN = "AFTER_LINE_CHOSEN"
    const val STAGE_AFTER_PLAN_CHOSEN = "AFTER_PLAN_CHOSEN"

    fun buildReserveNumberJs(
        phoneNumber: String,
        attemptNonce: Long = 0L,
        postCardClickDelayMs: Long = POST_CARD_CLICK_DELAY_MS,
        resumeStage: String = STAGE_START,
    ): String {
        val digits = phoneNumber.filter { it.isDigit() }
        val short9Digits = if (digits.length == 11 && digits.startsWith("01")) digits.substring(2) else digits
        val short8Digits = if (digits.length == 11 && digits.startsWith("01")) digits.substring(3) else digits
        val escapedDigits = JSONObject.quote(digits)
        val escapedShort9Digits = JSONObject.quote(short9Digits)
        val escapedShort8Digits = JSONObject.quote(short8Digits)
        val attemptKey = JSONObject.quote("${digits}_$attemptNonce")
        val escapedResumeStage = JSONObject.quote(resumeStage)
        val delayMs = postCardClickDelayMs.coerceAtLeast(0L)

        return """
        (function() {
            var fullNum = $escapedDigits;
            var short9 = $escapedShort9Digits;
            var short8 = $escapedShort8Digits;
            var attemptKey = $attemptKey;
            var resumeStage = $escapedResumeStage;
            var requiredDelayMs = $delayMs;

            if (!fullNum) {
                return JSON.stringify({
                    status: "INVALID_NUMBER",
                    inputFilled: false,
                    cardClicked: false,
                    buttonClicked: false,
                    planClicked: false,
                    whoDropdownClicked: false,
                    myselfClicked: false,
                    myselfSelected: false,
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
                    buttonClicked: false,
                    planClicked: false,
                    whoDropdownClicked: false,
                    whoDropdownClickedAt: 0,
                    whoDropdownClicks: 0,
                    myselfClicked: false,
                    myselfClickedAt: 0,
                    scrollDownCount: 0,
                    myselfSelected: false
                };
            }
            var state = window.__vfReserveStates[attemptKey];

            if (resumeStage === "AFTER_LINE_CHOSEN" || resumeStage === "AFTER_PLAN_CHOSEN") {
                state.inputFilled = true;
                state.cardClicked = true;
                state.buttonClicked = true;
            }
            if (resumeStage === "AFTER_PLAN_CHOSEN") {
                state.planClicked = true;
            }

            function queryAllDeep(selector, root) {
                var results = [];
                var visited = [];
                function walk(node) {
                    if (!node || visited.indexOf(node) !== -1) return;
                    visited.push(node);
                    try {
                        if (node.querySelectorAll) {
                            var matched = node.querySelectorAll(selector);
                            for (var i = 0; i < matched.length; i++) {
                                results.push(matched[i]);
                            }
                            var all = node.querySelectorAll("*");
                            for (var j = 0; j < all.length; j++) {
                                if (all[j].shadowRoot) {
                                    walk(all[j].shadowRoot);
                                }
                            }
                        }
                    } catch (e) {}
                }
                walk(root || document);
                return results;
            }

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

            function isVisibleAllowZeroOpacity(el) {
                if (!el) return false;
                var style = window.getComputedStyle(el);
                if (!style || style.display === "none" || style.visibility === "hidden") {
                    return false;
                }
                var rect = el.getBoundingClientRect();
                return rect.width > 0 && rect.height > 0;
            }

            function isDisabled(el, ignorePointerEvents) {
                if (!el) return true;
                if (el.disabled === true) return true;
                var ariaDis = (el.getAttribute("aria-disabled") || "").toLowerCase();
                if (ariaDis === "true") return true;
                var cls = typeof el.className === "string" ? el.className : "";
                if (/\bdisabled\b/i.test(cls)) return true;
                if (!ignorePointerEvents) {
                    var style = window.getComputedStyle(el);
                    if (style && style.pointerEvents === "none") return true;
                }
                return false;
            }

            function makeResponse(status, remainingMs, detail) {
                return JSON.stringify({
                    status: status,
                    inputFilled: state.inputFilled,
                    cardClicked: state.cardClicked,
                    buttonClicked: state.buttonClicked,
                    planClicked: state.planClicked,
                    whoDropdownClicked: state.whoDropdownClicked,
                    myselfClicked: state.myselfClicked,
                    myselfSelected: state.myselfSelected,
                    remainingMs: remainingMs || 0,
                    detail: detail || ""
                });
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

            function isChoosePlanText(rawText) {
                var t = normArabic(rawText);
                if (!t || t.length > 40) return false;
                return t.indexOf("اختار باقه") !== -1 ||
                    t.indexOf("اختر باقه") !== -1 ||
                    t.indexOf("اختيار باقه") !== -1 ||
                    t.indexOf("اختار الباقه") !== -1 ||
                    t.indexOf("اختر الباقه") !== -1 ||
                    t.indexOf("choose plan") !== -1 ||
                    t.indexOf("select plan") !== -1 ||
                    t.indexOf("choose package") !== -1 ||
                    t.indexOf("select package") !== -1;
            }

            function isBuyingForWhoText(rawText) {
                var t = normArabic(rawText);
                if (!t || t.length > 64) return false;
                return t.indexOf("بتشتري لمين") !== -1 ||
                    t.indexOf("بتشتري لمن") !== -1 ||
                    t.indexOf("who are you buying for") !== -1;
            }

            function isMyselfOptionText(rawText) {
                var t = normArabic(rawText);
                if (!t || t.length > 40) return false;
                if (t.indexOf("بتشتري لمين") !== -1 || t.indexOf("لغيري") !== -1 || t.indexOf("لشخص اخر") !== -1) {
                    return false;
                }
                return t === "لنفسي" ||
                    t === "myself" ||
                    t === "for myself" ||
                    t.indexOf("لنفسي") !== -1 ||
                    t.indexOf("for myself") !== -1;
            }

            function isMyselfOptionValue(rawVal) {
                var v = (rawVal || "").toLowerCase().trim();
                return v === "myself" || v === "self" || v === "me" || v === "for_myself" || v === "formyself";
            }

            function isSelectPlaceholderText(rawText) {
                var t = normArabic(rawText);
                if (!t || t.length > 20) return false;
                return t === "اختر" || t === "اختار" || t === "select" || t === "choose";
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

            function dispatchSimpleClick(el) {
                if (!el) return false;
                try {
                    el.click();
                    return true;
                } catch (e) {}
                try {
                    el.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true, composed: true, view: window }));
                    return true;
                } catch (e) {}
                return false;
            }

            function dispatchTapClick(el, shouldScroll, shouldFocus) {
                if (!el) return false;
                if (shouldScroll) {
                    try { el.scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
                }
                if (shouldFocus !== false) {
                    try { el.focus(); } catch (e) {}
                }
                try {
                    if (typeof PointerEvent === "function") {
                        el.dispatchEvent(new PointerEvent("pointerdown", { bubbles: true, cancelable: true, composed: true, view: window }));
                    }
                } catch (e) {}
                try {
                    el.dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true, composed: true, view: window }));
                } catch (e) {}
                try {
                    if (typeof PointerEvent === "function") {
                        el.dispatchEvent(new PointerEvent("pointerup", { bubbles: true, cancelable: true, composed: true, view: window }));
                    }
                } catch (e) {}
                try {
                    el.dispatchEvent(new MouseEvent("mouseup", { bubbles: true, cancelable: true, composed: true, view: window }));
                } catch (e) {}
                return dispatchSimpleClick(el);
            }

            function setNativeInputValue(input, val) {
                var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "value");
                if (setter && setter.set) {
                    setter.set.call(input, val);
                } else {
                    input.value = val;
                }
                input.dispatchEvent(new Event("focus", { bubbles: true, composed: true }));
                input.dispatchEvent(new Event("input", { bubbles: true, composed: true }));
                input.dispatchEvent(new Event("change", { bubbles: true, composed: true }));
                input.dispatchEvent(new KeyboardEvent("keydown", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true, composed: true }));
                input.dispatchEvent(new KeyboardEvent("keyup", { key: "Enter", code: "Enter", keyCode: 13, which: 13, bubbles: true, composed: true }));
            }

            function selectNativeOption(selectEl) {
                if (!selectEl || !selectEl.options) return { found: false, alreadySelected: false, applied: false };
                var opts = selectEl.options;
                for (var oi = 0; oi < opts.length; oi++) {
                    var opt = opts[oi];
                    var optLabel = opt.text || opt.label || opt.textContent || "";
                    if (isMyselfOptionText(optLabel) || isMyselfOptionValue(opt.value)) {
                        if (selectEl.selectedIndex === oi) {
                            return { found: true, alreadySelected: true, applied: true };
                        }
                        try {
                            selectEl.focus();
                        } catch (e) {}
                        try {
                            opt.selected = true;
                            selectEl.selectedIndex = oi;
                        } catch (e) {}
                        try {
                            var selSetter = Object.getOwnPropertyDescriptor(window.HTMLSelectElement.prototype, "value");
                            if (selSetter && selSetter.set) {
                                selSetter.set.call(selectEl, opt.value);
                            } else {
                                selectEl.value = opt.value;
                            }
                        } catch (e) {
                            selectEl.value = opt.value;
                        }
                        selectEl.dispatchEvent(new Event("input", { bubbles: true, composed: true }));
                        selectEl.dispatchEvent(new Event("change", { bubbles: true, composed: true }));
                        selectEl.dispatchEvent(new Event("blur", { bubbles: true, composed: true }));
                        return { found: true, alreadySelected: false, applied: true };
                    }
                }
                return { found: false, alreadySelected: false, applied: false };
            }

            function findBestSearchInput() {
                var inputs = queryAllDeep("input");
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
                var nodes = queryAllDeep("p, span, div, label, strong, h2, h3, h4, h5");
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
                var nodes = queryAllDeep("button, a, label, li, p, span, div, strong");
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
                var candidates = queryAllDeep("button, a, [role='button'], input[type='button'], input[type='submit'], [class*='btn'], [class*='button']");
                var viewportH = window.innerHeight || document.documentElement.clientHeight || 800;
                var best = null;
                var bestScore = -1e9;

                for (var i = 0; i < candidates.length; i++) {
                    var el = candidates[i];
                    if (!isVisible(el) || isDisabled(el, false)) continue;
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

            function countPlanButtonsInside(el) {
                if (!el || !el.querySelectorAll) return 0;
                var btns = el.querySelectorAll("button, a, [role='button']");
                var c = 0;
                for (var i = 0; i < btns.length; i++) {
                    if (isChoosePlanText(btns[i].textContent || btns[i].innerText || "")) c++;
                }
                return c;
            }

            function findBestChoosePlanButton() {
                var candidates = queryAllDeep("button, a, [role='button'], input[type='button'], input[type='submit'], [class*='btn'], [class*='button']");
                var best = null;
                var bestScore = -1e9;

                for (var i = 0; i < candidates.length; i++) {
                    var el = candidates[i];
                    if (!isVisible(el) || isDisabled(el, false)) continue;
                    var label = el.tagName === "INPUT" ? (el.value || "") : (el.textContent || el.innerText || el.getAttribute("aria-label") || "");
                    if (!isChoosePlanText(label)) continue;

                    var score = 100 - Math.min(i, 40);
                    if (el.tagName === "BUTTON") score += 40;
                    var cur = el.parentElement;
                    for (var depth = 0; cur && cur !== document.body && depth < 7; depth++) {
                        if (countPlanButtonsInside(cur) > 1) break;
                        var cardText = normArabic(cur.textContent || "");
                        if (cardText.indexOf("red+ essential") !== -1 ||
                            cardText.indexOf("red essential+") !== -1 ||
                            cardText.indexOf("red essential") !== -1) {
                            score += 300;
                            break;
                        }
                        if (cardText.indexOf("369") !== -1 && cardText.indexOf("288") !== -1) {
                            score += 220;
                            break;
                        }
                        cur = cur.parentElement;
                    }
                    if (score > bestScore) {
                        bestScore = score;
                        best = el;
                    }
                }
                return best;
            }

            function findBuyingForWhoLabel() {
                var nodes = queryAllDeep("h1, h2, h3, h4, h5, h6, p, span, div, label, strong");
                var best = null;
                var bestArea = Infinity;
                for (var i = 0; i < nodes.length; i++) {
                    var el = nodes[i];
                    if (el.children.length > 4 || !isVisible(el)) continue;
                    if (!isBuyingForWhoText(el.textContent || "")) continue;
                    var rect = el.getBoundingClientRect();
                    var area = rect.width * rect.height;
                    if (area > 0 && area < bestArea) {
                        bestArea = area;
                        best = el;
                    }
                }
                return best;
            }

            function findBuyingForWhoCard(labelEl) {
                if (!labelEl) return null;
                var cur = labelEl.parentElement;
                var best = labelEl.parentElement;
                for (var depth = 0; cur && cur !== document.body && depth < 5; depth++) {
                    var text = normArabic(cur.textContent || "");
                    if (text.indexOf("خطه الاسعار") !== -1 || text.indexOf("ارقام red family") !== -1 || text.indexOf("ادخل الرقم القومي") !== -1) {
                        break;
                    }
                    best = cur;
                    if (cur.querySelector && cur.querySelector("select, [role='combobox'], [aria-haspopup], button, [class*='select'], [class*='dropdown']")) {
                        break;
                    }
                    cur = cur.parentElement;
                }
                return best;
            }

            // Includes hidden/opacity-0 styled <select> elements so we NEVER accidentally open an unclickable native Android picker!
            function findAnyNativeSelectForMyself(labelEl, cardEl) {
                var scopes = [];
                if (cardEl) scopes.push(cardEl);
                scopes.push(document);
                var labelRect = labelEl ? labelEl.getBoundingClientRect() : null;
                for (var s = 0; s < scopes.length; s++) {
                    var selects = queryAllDeep("select", scopes[s]);
                    for (var i = 0; i < selects.length; i++) {
                        var sel = selects[i];
                        if (sel.disabled) continue;
                        if (s === 1 && labelRect) {
                            var r = sel.getBoundingClientRect();
                            if (r.width > 0 && r.height > 0 && (r.top < labelRect.top - 40 || r.top > labelRect.bottom + 260)) {
                                continue;
                            }
                        }
                        var opts = sel.options || [];
                        for (var o = 0; o < opts.length; o++) {
                            var optLabel = opts[o].text || opts[o].label || opts[o].textContent || "";
                            if (isMyselfOptionText(optLabel) || isMyselfOptionValue(opts[o].value)) {
                                return sel;
                            }
                        }
                    }
                }
                return null;
            }

            function resolveDropdownWrapper(el, labelEl) {
                if (!el) return null;
                var best = el;
                var cur = el;
                for (var depth = 0; cur && cur !== document.body && depth < 5; depth++) {
                    if (cur === labelEl || isBuyingForWhoText(cur.textContent || "")) break;
                    var tag = cur.tagName;
                    var role = (cur.getAttribute("role") || "").toLowerCase();
                    var cls = typeof cur.className === "string" ? cur.className : "";
                    var cursor = (window.getComputedStyle(cur).cursor || "").toLowerCase();
                    if (tag === "BUTTON" || tag === "SELECT" || role === "combobox" || role === "button" ||
                        cur.hasAttribute("aria-haspopup") || cur.hasAttribute("tabindex") ||
                        /\b(select|dropdown|picker|trigger|input|field|box)\b/i.test(cls) ||
                        cursor === "pointer") {
                        best = cur;
                        if (tag === "BUTTON" || tag === "SELECT" || role === "combobox" || cur.hasAttribute("aria-haspopup")) {
                            break;
                        }
                    }
                    cur = cur.parentElement;
                }
                return best;
            }

            function findCustomDropdownUnderLabel(labelEl, cardEl) {
                var labelRect = labelEl ? labelEl.getBoundingClientRect() : null;
                var scope = cardEl || document;
                var nodes = queryAllDeep("button, [role='combobox'], [role='listbox'], [role='button'], [aria-haspopup], input, a, div, span, p, label", scope);
                var best = null;
                var bestScore = -1e9;

                for (var i = 0; i < nodes.length; i++) {
                    var el = nodes[i];
                    if (el === labelEl || (labelEl && labelEl.contains(el))) continue;
                    if (el.children.length > 5 || !isVisible(el) || isDisabled(el, true)) continue;
                    if (el.tagName === "INPUT" && el.readOnly !== true && (el.type === "text" || el.type === "tel" || el.type === "number")) {
                        continue;
                    }
                    var raw = norm(el.tagName === "INPUT" ? (el.value || el.placeholder || "") : (el.textContent || el.innerText || ""));
                    var normText = normArabic(raw);
                    if (isBuyingForWhoText(raw) || isChooseLineText(raw) || isChoosePlanText(raw)) continue;
                    if (normText === "اضف" || normText === "تغيير" || normText === "تعديل") continue;

                    var rect = el.getBoundingClientRect();
                    if (labelRect) {
                        var isBelow = rect.top >= labelRect.top - 10 && rect.top <= labelRect.bottom + 200;
                        if (!isBelow && !cardEl) continue;
                    }

                    var isPlaceholder = isSelectPlaceholderText(raw);
                    var isAlreadyMyself = isMyselfOptionText(raw);
                    var role = (el.getAttribute("role") || "").toLowerCase();
                    var cls = typeof el.className === "string" ? el.className : "";
                    var isControl = el.tagName === "BUTTON" || role === "combobox" || el.hasAttribute("aria-haspopup") || /\b(select|dropdown|picker)\b/i.test(cls);

                    if (!isPlaceholder && !isAlreadyMyself && !isControl) continue;

                    var score = 0;
                    if (isPlaceholder) score += 260;
                    if (isAlreadyMyself) score += 220;
                    if (isControl) score += 120;
                    if (labelRect) {
                        var dy = Math.abs(rect.top - labelRect.bottom);
                        score += Math.max(0, 120 - dy);
                    }
                    if (score > bestScore) {
                        bestScore = score;
                        best = el;
                    }
                }
                return {
                    rawText: best ? norm(best.tagName === "INPUT" ? (best.value || "") : (best.textContent || best.innerText || "")) : "",
                    el: resolveDropdownWrapper(best, labelEl)
                };
            }

            function resolveClickableMyselfOption(el, labelEl, triggerEl) {
                if (!el) return null;
                var best = el;
                var cur = el;
                for (var depth = 0; cur && cur !== document.body && depth < 4; depth++) {
                    if (cur === labelEl || cur === triggerEl) break;
                    var text = normArabic(cur.textContent || "");
                    if (text.length > 48 || text.indexOf("لغيري") !== -1 || text.indexOf("لشخص اخر") !== -1 || isBuyingForWhoText(text)) {
                        break;
                    }
                    var tag = cur.tagName;
                    var role = (cur.getAttribute("role") || "").toLowerCase();
                    var cls = typeof cur.className === "string" ? cur.className : "";
                    var cursor = (window.getComputedStyle(cur).cursor || "").toLowerCase();
                    if (tag === "LI" || tag === "BUTTON" || tag === "A" || tag === "LABEL" ||
                        role === "option" || role === "menuitem" || role === "radio" ||
                        /\b(option|item|menu-item|dropdown-item|select-option|ng-option|mat-option)\b/i.test(cls) ||
                        cursor === "pointer") {
                        best = cur;
                        if (tag === "LI" || tag === "BUTTON" || tag === "LABEL" || role === "option" || role === "menuitem") {
                            break;
                        }
                    }
                    cur = cur.parentElement;
                }
                return best;
            }

            function findMyselfOptionInPopup(triggerEl, labelEl) {
                var triggerRect = triggerEl ? triggerEl.getBoundingClientRect() : null;
                var nodes = queryAllDeep("li, [role='option'], [role='menuitem'], [role='radio'], button, a, label, div, span, p, input[type='radio']");
                var best = null;
                var bestScore = -1e9;

                for (var i = 0; i < nodes.length; i++) {
                    var el = nodes[i];
                    if (el.tagName === "INPUT" && el.type === "radio") {
                        var assocLabel = "";
                        if (el.id) {
                            var lbl = document.querySelector("label[for='" + el.id + "']");
                            if (lbl) assocLabel = lbl.textContent || "";
                        }
                        if (!assocLabel && el.parentElement) assocLabel = el.parentElement.textContent || "";
                        if (isMyselfOptionText(assocLabel) && isVisibleAllowZeroOpacity(el)) {
                            return el;
                        }
                        continue;
                    }
                    if (el.children.length > 4 || !isVisibleAllowZeroOpacity(el) || isDisabled(el, true)) continue;
                    if (labelEl && (el === labelEl || labelEl.contains(el))) continue;
                    if (triggerEl && el === triggerEl) continue;

                    var raw = norm(el.textContent || el.innerText || "");
                    if (!isMyselfOptionText(raw)) continue;

                    // Ignore the closed trigger text if it already shows placeholder-replaced text
                    if (triggerEl && triggerEl.contains(el)) {
                        var insidePopup = el.closest && el.closest("[role='listbox'], [role='menu'], ul, .dropdown-menu, .ng-dropdown-panel, .cdk-overlay-pane, [class*='options'], [class*='menu']");
                        if (!insidePopup) continue;
                    }

                    var normText = normArabic(raw);
                    var score = 0;
                    if (normText === "لنفسي") score += 260;
                    else score += 120;

                    var role = (el.getAttribute("role") || "").toLowerCase();
                    if (el.tagName === "LI" || role === "option" || role === "menuitem" || role === "radio") score += 180;
                    if (el.tagName === "BUTTON" || el.tagName === "LABEL" || el.tagName === "A") score += 90;
                    if (el.closest && el.closest("[role='listbox'], [role='menu'], [class*='dropdown'], [class*='menu'], [class*='option'], [class*='list'], .cdk-overlay-pane, .ng-dropdown-panel, ul")) score += 150;
                    if (el.children.length === 0) score += 40;
                    if (triggerRect) {
                        var rect = el.getBoundingClientRect();
                        if (rect.top >= triggerRect.top - 10) score += 60;
                    }
                    if (score > bestScore) {
                        bestScore = score;
                        best = el;
                    }
                }
                return resolveClickableMyselfOption(best, labelEl, triggerEl);
            }

            function isMyselfConfirmedInDom(whoLabel, whoCard) {
                var sel = findAnyNativeSelectForMyself(whoLabel, whoCard);
                if (sel && sel.selectedIndex >= 0 && sel.options && sel.options[sel.selectedIndex]) {
                    var selectedText = sel.options[sel.selectedIndex].text || sel.options[sel.selectedIndex].label || sel.options[sel.selectedIndex].textContent || "";
                    if (isMyselfOptionText(selectedText) || isMyselfOptionValue(sel.options[sel.selectedIndex].value)) {
                        return true;
                    }
                }
                var info = findCustomDropdownUnderLabel(whoLabel, whoCard);
                if (info.rawText && isMyselfOptionText(info.rawText)) {
                    return true;
                }
                var bodyText = normArabic(document.body ? (document.body.innerText || document.body.textContent || "") : "");
                if (bodyText.indexOf("ادخل الرقم القومي") !== -1 && (!info.rawText || !isSelectPlaceholderText(info.rawText))) {
                    return true;
                }
                return false;
            }

            if (state.myselfSelected) {
                return makeResponse("DONE", 0, "already_done");
            }

            // Step 1: Paste the number into the dedicated search/filter input once per attempt
            if (!state.inputFilled) {
                var input = findBestSearchInput();
                if (!input) {
                    return makeResponse("WAITING_PAGE", 0, "waiting_input");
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
                            if (isDisabled(nb, false) || !isVisible(nb)) continue;
                            var nbText = norm(nb.textContent || nb.getAttribute("aria-label") || "");
                            if (!isChooseLineText(nbText) && /بحث|search|go|apply|تطبيق|ابحث/i.test(nbText)) {
                                dispatchTapClick(nb, false, true);
                                break;
                            }
                        }
                    }
                    return makeResponse("INPUT_FILLED_WAITING_CARD", 0, "input_filled");
                }
            }

            // Step 2: Click the line chip/card located above the "عدد الخطوط" counter
            if (!state.cardClicked) {
                var lineChip = findLineChipAboveCounter();
                if (!lineChip) {
                    return makeResponse("INPUT_FILLED_WAITING_CARD", 0, "waiting_line_card");
                }
                var tappedCard = dispatchTapClick(lineChip, true, true);
                if (!tappedCard) {
                    return makeResponse("INPUT_FILLED_WAITING_CARD", 0, "line_card_click_failed");
                }
                state.cardClicked = true;
                state.cardClickedAt = Date.now();
                return makeResponse("CARD_CLICKED_WAITING_DELAY", requiredDelayMs, "card_clicked");
            }

            // Step 3: Wait 2 seconds after clicking the line chip
            if (!state.buttonClicked) {
                var elapsedMs = Date.now() - state.cardClickedAt;
                if (elapsedMs < requiredDelayMs) {
                    return makeResponse("CARD_CLICKED_WAITING_DELAY", Math.max(0, requiredDelayMs - elapsedMs), "waiting_post_card_delay");
                }

                // Step 4: Click the "إختر هذا الخط" button anchored at the bottom of the page
                var bottomBtn = findBottomChooseButton();
                if (!bottomBtn) {
                    return makeResponse("WAITING_BOTTOM_BUTTON", 0, "waiting_bottom_choose_button");
                }
                var clickedBottom = dispatchTapClick(bottomBtn, !isFixedOrSticky(bottomBtn), true);
                if (!clickedBottom) {
                    return makeResponse("WAITING_BOTTOM_BUTTON", 0, "bottom_choose_click_failed");
                }
                state.buttonClicked = true;
                return makeResponse("LINE_CHOSEN_WAITING_PLAN", 0, "bottom_choose_clicked");
            }

            // Step 5: Wait for the "الباقات" page and click "إختار باقة"
            if (!state.planClicked) {
                if (findBuyingForWhoLabel()) {
                    state.planClicked = true;
                } else {
                    var planBtn = findBestChoosePlanButton();
                    if (!planBtn) {
                        return makeResponse("WAITING_PLAN_BUTTON", 0, "waiting_plan_button");
                    }
                    var clickedPlan = dispatchTapClick(planBtn, true, true);
                    if (!clickedPlan) {
                        return makeResponse("WAITING_PLAN_BUTTON", 0, "plan_button_click_failed");
                    }
                    state.planClicked = true;
                    return makeResponse("PLAN_CLICKED_WAITING_SUMMARY", 0, "plan_clicked");
                }
            }

            // Step 6: On the summary page, scroll to "بتشتري لمين؟", click "إختر" once, then stop
            // and let the user manually pick "لنفسي" and tap "إتمام العملية".
            var whoLabel = findBuyingForWhoLabel();
            if (!whoLabel) {
                if (state.scrollDownCount < 6) {
                    state.scrollDownCount++;
                    try { window.scrollBy({ top: 320, behavior: "smooth" }); } catch (e) { window.scrollBy(0, 320); }
                }
                return makeResponse("WAITING_BUYING_FOR_WHO", 0, "waiting_buying_for_who");
            }

            if (state.whoDropdownClicked) {
                return makeResponse("WAITING_USER_MYSELF", 0, "waiting_user_myself");
            }

            var whoCard = findBuyingForWhoCard(whoLabel);
            try { whoLabel.scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}

            // If "لنفسي" is already selected, immediately prompt the user to tap "إتمام العملية"
            if (isMyselfConfirmedInDom(whoLabel, whoCard)) {
                state.whoDropdownClicked = true;
                return makeResponse("WAITING_USER_MYSELF", 0, "already_myself_ready");
            }

            var dropdownInfo = findCustomDropdownUnderLabel(whoLabel, whoCard);
            var dropdownEl = dropdownInfo.el;
            if (dropdownEl) {
                dispatchSimpleClick(dropdownEl);
                state.whoDropdownClicked = true;
                return makeResponse("WAITING_USER_MYSELF", 0, "who_dropdown_clicked");
            }

            var nativeSelect = findAnyNativeSelectForMyself(whoLabel, whoCard);
            if (nativeSelect) {
                dispatchSimpleClick(nativeSelect);
                state.whoDropdownClicked = true;
                return makeResponse("WAITING_USER_MYSELF", 0, "native_select_ready");
            }

            return makeResponse("WAITING_BUYING_FOR_WHO", 0, "waiting_who_dropdown");
        })();
        """.trimIndent()
    }

    fun buildFillUserDetailsJs(
        nationalId: String,
        firstName: String,
        lastName: String,
        paymentProofOption: String = "DOCUMENTS",
        attemptNonce: Long = 0L,
        preNextClickDelayMs: Long = PRE_NEXT_CLICK_DELAY_MS,
    ): String {
        val escapedNationalId = JSONObject.quote(nationalId.filter { it.isDigit() })
        val escapedFirstName = JSONObject.quote(firstName.trim())
        val escapedLastName = JSONObject.quote(lastName.trim())
        val normalizedOption = if (paymentProofOption.equals("DEPOSIT", ignoreCase = true)) "DEPOSIT" else "DOCUMENTS"
        val escapedOption = JSONObject.quote(normalizedOption)
        val escapedStateKey = JSONObject.quote("fill_${attemptNonce}")
        val nextDelayMs = preNextClickDelayMs.coerceAtLeast(0L)

        return """
        (function() {
            var nationalId = $escapedNationalId;
            var firstName = $escapedFirstName;
            var lastName = $escapedLastName;
            var paymentOption = $escapedOption;
            var stateKey = $escapedStateKey;
            var preNextDelayMs = $nextDelayMs;

            if (!window.__vfFillStates) {
                window.__vfFillStates = {};
            }
            if (!window.__vfFillStates[stateKey]) {
                window.__vfFillStates[stateKey] = {
                    nationalIdFilled: false,
                    firstNameFilled: false,
                    lastNameFilled: false,
                    fieldsFilledAt: 0,
                    nextClicked: false,
                    nextClickedAt: 0,
                    paymentClicked: false,
                    paymentSelected: false,
                    consentClicked: false,
                    consentChecked: false,
                    consentScrollCount: 0,
                    goToPaymentClicked: false,
                    scrollDownCount: 0
                };
            }
            var state = window.__vfFillStates[stateKey];

            function queryAllDeep(selector, root) {
                var results = [];
                var visited = [];
                function walk(node) {
                    if (!node || visited.indexOf(node) !== -1) return;
                    visited.push(node);
                    try {
                        if (node.querySelectorAll) {
                            var matched = node.querySelectorAll(selector);
                            for (var i = 0; i < matched.length; i++) results.push(matched[i]);
                            var all = node.querySelectorAll("*");
                            for (var j = 0; j < all.length; j++) {
                                if (all[j].shadowRoot) walk(all[j].shadowRoot);
                            }
                        }
                    } catch (e) {}
                }
                walk(root || document);
                return results;
            }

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

            function isVisible(el) {
                if (!el) return false;
                var style = window.getComputedStyle(el);
                if (!style || style.display === "none" || style.visibility === "hidden" || parseFloat(style.opacity || "1") === 0) {
                    return false;
                }
                var rect = el.getBoundingClientRect();
                return rect.width > 0 && rect.height > 0;
            }

            function isVisibleAllowZeroOpacity(el) {
                if (!el) return false;
                var style = window.getComputedStyle(el);
                if (!style || style.display === "none" || style.visibility === "hidden") {
                    return false;
                }
                var rect = el.getBoundingClientRect();
                return rect.width > 0 && rect.height > 0;
            }

            function isDisabled(el) {
                if (!el) return true;
                if (el.disabled === true) return true;
                if ((el.getAttribute("aria-disabled") || "").toLowerCase() === "true") return true;
                var cls = typeof el.className === "string" ? el.className : "";
                if (/\bdisabled\b/i.test(cls)) return true;
                return false;
            }

            function isUsableInput(el) {
                if (!el || el.disabled || el.readOnly) return false;
                var type = (el.getAttribute("type") || "text").toLowerCase();
                if (type === "hidden" || type === "checkbox" || type === "radio" || type === "submit" ||
                    type === "button" || type === "password" || type === "file" || type === "email" || type === "search") {
                    return false;
                }
                return isVisible(el);
            }

            function getInputMeta(el) {
                var parts = [
                    el.getAttribute("placeholder") || "",
                    el.getAttribute("aria-label") || "",
                    el.getAttribute("name") || "",
                    el.getAttribute("id") || "",
                    el.className || ""
                ];
                if (el.id) {
                    try {
                        var lbl = document.querySelector("label[for='" + el.id + "']");
                        if (lbl) parts.push(lbl.textContent || "");
                    } catch (e) {}
                }
                var p = el.parentElement;
                for (var d = 0; p && d < 2; d++) {
                    var t = norm(p.textContent || "");
                    if (t.length <= 80) parts.push(t);
                    p = p.parentElement;
                }
                return normArabic(parts.join(" "));
            }

            function setNativeValue(el, value) {
                var proto = el.tagName === "TEXTAREA" ? window.HTMLTextAreaElement.prototype : window.HTMLInputElement.prototype;
                var setter = Object.getOwnPropertyDescriptor(proto, "value");
                try { el.scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
                try { el.focus(); } catch (e) {}
                if (setter && setter.set) {
                    setter.set.call(el, value);
                } else {
                    el.value = value;
                }
                el.dispatchEvent(new Event("input", { bubbles: true, composed: true }));
                el.dispatchEvent(new Event("change", { bubbles: true, composed: true }));
                el.dispatchEvent(new Event("blur", { bubbles: true, composed: true }));
            }

            function dispatchTapClick(el, shouldScroll) {
                if (!el) return false;
                if (shouldScroll) {
                    try { el.scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
                }
                try {
                    if (typeof PointerEvent === "function") {
                        el.dispatchEvent(new PointerEvent("pointerdown", { bubbles: true, cancelable: true, composed: true, view: window }));
                    }
                } catch (e) {}
                try { el.dispatchEvent(new MouseEvent("mousedown", { bubbles: true, cancelable: true, composed: true, view: window })); } catch (e) {}
                try {
                    if (typeof PointerEvent === "function") {
                        el.dispatchEvent(new PointerEvent("pointerup", { bubbles: true, cancelable: true, composed: true, view: window }));
                    }
                } catch (e) {}
                try { el.dispatchEvent(new MouseEvent("mouseup", { bubbles: true, cancelable: true, composed: true, view: window })); } catch (e) {}
                try {
                    el.click();
                    return true;
                } catch (e) {}
                try {
                    el.dispatchEvent(new MouseEvent("click", { bubbles: true, cancelable: true, composed: true, view: window }));
                    return true;
                } catch (e) {}
                return false;
            }

            function makeResponse(status) {
                var allFilled = (!nationalId || state.nationalIdFilled) &&
                    (!firstName || state.firstNameFilled) &&
                    (!lastName || state.lastNameFilled);
                return JSON.stringify({
                    status: status,
                    nationalIdFilled: state.nationalIdFilled,
                    firstNameFilled: state.firstNameFilled,
                    lastNameFilled: state.lastNameFilled,
                    allFilled: allFilled,
                    nextClicked: state.nextClicked,
                    paymentSelected: state.paymentSelected,
                    consentChecked: state.consentChecked,
                    goToPaymentClicked: state.goToPaymentClicked
                });
            }

            function isPaymentHeadingText(rawText) {
                var t = normArabic(rawText);
                return t.indexOf("اثباتات القدره") !== -1 ||
                    t.indexOf("القدره علي الدفع الشهري") !== -1 ||
                    (t.indexOf("بيانات دعم الدفع") !== -1 && t.indexOf("اختار واحد") !== -1);
            }

            function isPaymentSectionOpen() {
                var bodyText = normArabic(document.body ? (document.body.innerText || document.body.textContent || "") : "");
                if (bodyText.indexOf("تقديم احد المستندات") !== -1 || bodyText.indexOf("دفع مبلغ التامين") !== -1) {
                    return true;
                }
                return isPaymentHeadingText(bodyText);
            }

            function matchesTargetPaymentText(rawText) {
                var t = normArabic(rawText);
                if (!t || t.length > 320) return false;
                if (paymentOption === "DEPOSIT") {
                    if (t.indexOf("تقديم احد المستندات") !== -1) return false;
                    return t.indexOf("دفع مبلغ التامين") !== -1 ||
                        (t.indexOf("مبلغ التامين") !== -1 && t.indexOf("250") !== -1);
                } else {
                    if (t.indexOf("دفع مبلغ التامين") !== -1) return false;
                    return t.indexOf("تقديم احد المستندات") !== -1 ||
                        t.indexOf("رخصه السياره") !== -1 ||
                        t.indexOf("بطاقه عضويه النادي") !== -1;
                }
            }

            function findNextButton() {
                var candidates = queryAllDeep("button, a, [role='button'], input[type='button'], input[type='submit']");
                var best = null;
                var bestScore = -1e9;
                for (var i = 0; i < candidates.length; i++) {
                    var el = candidates[i];
                    if (!isVisible(el) || isDisabled(el)) continue;
                    var raw = el.tagName === "INPUT" ? (el.value || "") : (el.textContent || el.innerText || el.getAttribute("aria-label") || "");
                    var t = normArabic(raw);
                    if (t !== "التالي" && t !== "next" && t !== "continue") continue;

                    var score = 100;
                    if (t === "التالي") score += 120;
                    if (el.tagName === "BUTTON") score += 40;
                    var p = el.parentElement;
                    for (var d = 0; p && p !== document.body && d < 5; d++) {
                        var pt = normArabic(p.textContent || "");
                        if (pt.indexOf("رقم قومي ساريه") !== -1 ||
                            pt.indexOf("المستندات التاليه") !== -1 ||
                            pt.indexOf("استلام الشريحه") !== -1) {
                            score += 220;
                            break;
                        }
                        if (pt.indexOf("بيانات دعم الدفع") !== -1) {
                            score += 80;
                        }
                        p = p.parentElement;
                    }
                    if (score > bestScore) {
                        bestScore = score;
                        best = el;
                    }
                }
                return best;
            }

            function findLabelTextForRadio(radioEl) {
                if (!radioEl) return "";
                var parts = [];
                if (radioEl.id) {
                    try {
                        var lbl = document.querySelector("label[for='" + radioEl.id + "']");
                        if (lbl) parts.push(lbl.textContent || lbl.innerText || "");
                    } catch (e) {}
                }
                var ariaLbl = radioEl.getAttribute("aria-label") || "";
                if (ariaLbl) parts.push(ariaLbl);
                var p = radioEl.parentElement;
                for (var d = 0; p && p !== document.body && d < 4; d++) {
                    var txt = norm(p.textContent || p.innerText || "");
                    if (txt.length > 0 && txt.length <= 320) {
                        parts.push(txt);
                        // Stop once we have enough text identifying one option without grabbing both options
                        var nt = normArabic(txt);
                        var hasDocs = nt.indexOf("تقديم احد المستندات") !== -1;
                        var hasDep = nt.indexOf("دفع مبلغ التامين") !== -1;
                        if (hasDocs !== hasDep) {
                            return txt;
                        }
                        if (hasDocs && hasDep) break;
                    }
                    p = p.parentElement;
                }
                return parts.join(" ");
            }

            function findTargetPaymentRadioControl() {
                // 1. Direct scan of native radios and ARIA radios (including opacity:0 styled radios)
                var radios = queryAllDeep("input[type='radio'], [role='radio']");
                for (var i = 0; i < radios.length; i++) {
                    var r = radios[i];
                    if (r.disabled || !isVisibleAllowZeroOpacity(r)) continue;
                    var assocText = findLabelTextForRadio(r);
                    if (matchesTargetPaymentText(assocText)) {
                        return { radio: r, clickTarget: r };
                    }
                }

                // 2. Fallback: find the matching option text node and inspect its wrapper for a radio or clickable row
                var textNodes = queryAllDeep("label, p, span, div, li");
                var bestEl = null;
                var bestArea = Infinity;
                for (var j = 0; j < textNodes.length; j++) {
                    var el = textNodes[j];
                    if (el.children.length > 5 || !isVisible(el)) continue;
                    var raw = norm(el.textContent || el.innerText || "");
                    if (!matchesTargetPaymentText(raw)) continue;
                    var rect = el.getBoundingClientRect();
                    var area = rect.width * rect.height;
                    if (area > 0 && area < bestArea) {
                        bestArea = area;
                        bestEl = el;
                    }
                }
                if (!bestEl) return null;

                var cur = bestEl;
                for (var depth = 0; cur && cur !== document.body && depth < 5; depth++) {
                    var innerRadio = cur.querySelector ? cur.querySelector("input[type='radio'], [role='radio']") : null;
                    if (innerRadio) {
                        return { radio: innerRadio, clickTarget: cur };
                    }
                    var ct = normArabic(cur.textContent || "");
                    if (ct.indexOf("تقديم احد المستندات") !== -1 && ct.indexOf("دفع مبلغ التامين") !== -1) {
                        break;
                    }
                    if (cur.tagName === "LABEL" || cur.getAttribute("role") === "radio") {
                        return { radio: cur, clickTarget: cur };
                    }
                    cur = cur.parentElement;
                }
                return { radio: null, clickTarget: bestEl };
            }

            function isRadioChecked(target) {
                if (!target) return false;
                var r = target.radio;
                if (r) {
                    if (r.tagName === "INPUT" && r.checked === true) return true;
                    if ((r.getAttribute("aria-checked") || "").toLowerCase() === "true") return true;
                    var cls = typeof r.className === "string" ? r.className : "";
                    if (/\b(checked|selected|active)\b/i.test(cls)) return true;
                }
                var c = target.clickTarget;
                if (c) {
                    if ((c.getAttribute("aria-checked") || "").toLowerCase() === "true") return true;
                    var cCls = typeof c.className === "string" ? c.className : "";
                    if (/\b(checked|selected|active)\b/i.test(cCls)) return true;
                }
                return false;
            }

            function isConsentText(rawText) {
                var t = normArabic(rawText);
                if (!t) return false;
                return t.indexOf("اقر علي مشاركه بياناتي") !== -1 ||
                    t.indexOf("لتاكيد الهويه") !== -1 ||
                    (t.indexOf("اشعار الخصوصيه") !== -1 && t.indexOf("الشروط والاحكام") !== -1) ||
                    (t.indexOf("مشاركه بياناتي") !== -1 && (t.indexOf("فوداوفن") !== -1 || t.indexOf("فودافون") !== -1));
            }

            function isGoToPaymentText(rawText) {
                var t = normArabic(rawText);
                if (!t) return false;
                return t === "الذهاب للدفع" ||
                    t.indexOf("الذهاب للدفع") !== -1 ||
                    t === "go to checkout" ||
                    t === "proceed to checkout" ||
                    t === "go to payment" ||
                    t === "proceed to payment";
            }

            function findLabelTextForCheckbox(boxEl) {
                if (!boxEl) return "";
                var parts = [];
                if (boxEl.id) {
                    try {
                        var lbl = document.querySelector("label[for='" + boxEl.id + "']");
                        if (lbl) parts.push(lbl.textContent || lbl.innerText || "");
                    } catch (e) {}
                }
                var ariaLbl = boxEl.getAttribute("aria-label") || "";
                if (ariaLbl) parts.push(ariaLbl);
                var p = boxEl.parentElement;
                for (var d = 0; p && p !== document.body && d < 4; d++) {
                    var txt = norm(p.textContent || p.innerText || "");
                    if (txt.length > 0 && txt.length <= 650) {
                        parts.push(txt);
                        if (isConsentText(txt)) {
                            return txt;
                        }
                    }
                    p = p.parentElement;
                }
                return parts.join(" ");
            }

            function findGoToPaymentButton() {
                var candidates = queryAllDeep("button, a, [role='button'], input[type='button'], input[type='submit']");
                var best = null;
                var bestScore = -1e9;
                for (var i = 0; i < candidates.length; i++) {
                    var el = candidates[i];
                    if (!isVisible(el) || isDisabled(el)) continue;
                    var raw = el.tagName === "INPUT" ? (el.value || "") : (el.textContent || el.innerText || el.getAttribute("aria-label") || "");
                    if (!isGoToPaymentText(raw)) continue;
                    var t = normArabic(raw);
                    var score = 100;
                    if (t === "الذهاب للدفع") score += 200;
                    if (el.tagName === "BUTTON") score += 50;
                    var rect = el.getBoundingClientRect();
                    score += Math.min(Math.max(rect.bottom, 0), 2000) / 40;
                    if (score > bestScore) {
                        bestScore = score;
                        best = el;
                    }
                }
                return best;
            }

            function findConsentCheckboxControl() {
                // 1. Direct scan of native checkboxes and ARIA checkboxes (including opacity:0 styled inputs)
                var boxes = queryAllDeep("input[type='checkbox'], [role='checkbox']");
                for (var i = 0; i < boxes.length; i++) {
                    var b = boxes[i];
                    if (b.disabled || !isVisibleAllowZeroOpacity(b)) continue;
                    var assocText = findLabelTextForCheckbox(b);
                    if (isConsentText(assocText)) {
                        return { box: b, clickTarget: b };
                    }
                }

                // 2. Fallback: find smallest consent text block and inspect ancestors for a checkbox control
                var textNodes = queryAllDeep("label, p, span, div");
                var bestEl = null;
                var bestArea = Infinity;
                for (var j = 0; j < textNodes.length; j++) {
                    var el = textNodes[j];
                    if (el.children.length > 6 || !isVisible(el)) continue;
                    var raw = norm(el.textContent || el.innerText || "");
                    if (raw.length > 650 || !isConsentText(raw)) continue;
                    var rect = el.getBoundingClientRect();
                    var area = rect.width * rect.height;
                    if (area > 0 && area < bestArea) {
                        bestArea = area;
                        bestEl = el;
                    }
                }
                if (bestEl) {
                    var cur = bestEl;
                    for (var depth = 0; cur && cur !== document.body && depth < 5; depth++) {
                        var innerBox = cur.querySelector ? cur.querySelector("input[type='checkbox'], [role='checkbox']") : null;
                        if (innerBox && !innerBox.disabled) {
                            return { box: innerBox, clickTarget: innerBox };
                        }
                        if (cur.tagName === "LABEL" && cur.getAttribute("for")) {
                            var linked = document.getElementById(cur.getAttribute("for"));
                            if (linked && !linked.disabled) {
                                return { box: linked, clickTarget: linked };
                            }
                        }
                        cur = cur.parentElement;
                    }
                }

                // 3. Last fallback: find the single checkbox sitting right above "الذهاب للدفع"
                var payBtn = findGoToPaymentButton();
                if (payBtn) {
                    var container = payBtn.parentElement;
                    for (var cd = 0; container && container !== document.body && cd < 4; cd++) {
                        var nearby = container.querySelectorAll ? container.querySelectorAll("input[type='checkbox'], [role='checkbox']") : [];
                        if (nearby.length === 1 && !nearby[0].disabled) {
                            return { box: nearby[0], clickTarget: nearby[0] };
                        }
                        if (nearby.length > 1) break;
                        container = container.parentElement;
                    }
                }
                return null;
            }

            function isCheckboxChecked(target) {
                if (!target) return false;
                var b = target.box;
                if (b) {
                    if (b.tagName === "INPUT" && b.checked === true) return true;
                    if ((b.getAttribute("aria-checked") || "").toLowerCase() === "true") return true;
                    var cls = typeof b.className === "string" ? b.className : "";
                    if (/\b(checked|selected|active)\b/i.test(cls)) return true;
                }
                var c = target.clickTarget;
                if (c) {
                    if ((c.getAttribute("aria-checked") || "").toLowerCase() === "true") return true;
                    var cCls = typeof c.className === "string" ? c.className : "";
                    if (/\b(checked|selected|active)\b/i.test(cCls)) return true;
                }
                return false;
            }

            if (state.goToPaymentClicked) {
                return makeResponse("DONE");
            }

            // Step 1: Fill National ID, First Name, Last Name (skip if payment section is already open)
            if (!state.nextClicked && !isPaymentSectionOpen()) {
                var inputs = queryAllDeep("input, textarea").filter(isUsableInput);
                var nidInput = null;
                var firstInput = null;
                var lastInput = null;

                for (var i = 0; i < inputs.length; i++) {
                    var el = inputs[i];
                    var meta = getInputMeta(el);
                    if (meta.indexOf("المصنع") !== -1 || meta.indexOf("factory") !== -1 || meta.indexOf("serial") !== -1) {
                        continue;
                    }
                    if (!nidInput && (
                        meta.indexOf("الرقم القومي") !== -1 ||
                        meta.indexOf("رقم البطاقه") !== -1 ||
                        meta.indexOf("national") !== -1 ||
                        meta.indexOf("idnumber") !== -1 ||
                        meta.indexOf("id_number") !== -1 ||
                        /\bnid\b/.test(meta) ||
                        el.maxLength === 14
                    )) {
                        nidInput = el;
                        continue;
                    }
                    if (!firstInput && (
                        meta.indexOf("الاسم الاول") !== -1 ||
                        meta.indexOf("اسمك الاول") !== -1 ||
                        meta.indexOf("first name") !== -1 ||
                        meta.indexOf("firstname") !== -1 ||
                        meta.indexOf("first_name") !== -1 ||
                        /\bfname\b/.test(meta)
                    )) {
                        firstInput = el;
                        continue;
                    }
                    if (!lastInput && (
                        meta.indexOf("الاسم الاخير") !== -1 ||
                        meta.indexOf("اسم العائله") !== -1 ||
                        meta.indexOf("اللقب") !== -1 ||
                        meta.indexOf("last name") !== -1 ||
                        meta.indexOf("lastname") !== -1 ||
                        meta.indexOf("last_name") !== -1 ||
                        meta.indexOf("surname") !== -1 ||
                        meta.indexOf("familyname") !== -1 ||
                        /\blname\b/.test(meta)
                    )) {
                        lastInput = el;
                    }
                }

                if (nidInput && nationalId) {
                    if ((nidInput.value || "").replace(/[^\d]/g, "") !== nationalId) {
                        setNativeValue(nidInput, nationalId);
                    }
                    state.nationalIdFilled = true;
                }
                if (firstInput && firstName) {
                    if (norm(firstInput.value || "") !== norm(firstName)) {
                        setNativeValue(firstInput, firstName);
                    }
                    state.firstNameFilled = true;
                }
                if (lastInput && lastName) {
                    if (norm(lastInput.value || "") !== norm(lastName)) {
                        setNativeValue(lastInput, lastName);
                    }
                    state.lastNameFilled = true;
                }

                var allFilled = (!nationalId || state.nationalIdFilled) &&
                    (!firstName || state.firstNameFilled) &&
                    (!lastName || state.lastNameFilled);
                if (!allFilled) {
                    if (state.scrollDownCount < 4) {
                        state.scrollDownCount++;
                        try { window.scrollBy({ top: 320, behavior: "smooth" }); } catch (e) { window.scrollBy(0, 320); }
                    }
                    return makeResponse("WAITING_FIELDS");
                }

                // Step 2: Do NOT scroll down — wait briefly after filling data, then click "التالى"
                if (state.fieldsFilledAt === 0) {
                    state.fieldsFilledAt = Date.now();
                    return makeResponse("FIELDS_FILLED_WAITING_NEXT");
                }
                if (Date.now() - state.fieldsFilledAt < preNextDelayMs) {
                    return makeResponse("FIELDS_FILLED_WAITING_NEXT");
                }

                var nextBtn = findNextButton();
                if (!nextBtn) {
                    return makeResponse("FIELDS_FILLED_WAITING_NEXT");
                }
                dispatchTapClick(nextBtn, false);
                state.nextClicked = true;
                state.nextClickedAt = Date.now();
                return makeResponse("NEXT_CLICKED_WAITING_PAYMENT");
            } else {
                state.nationalIdFilled = true;
                state.firstNameFilled = true;
                state.lastNameFilled = true;
                state.nextClicked = true;
            }

            // Step 3: Wait for "بيانات دعم الدفع" page/section to open and check the matching option
            if (!state.paymentSelected) {
                if (!isPaymentSectionOpen()) {
                    return makeResponse("WAITING_PAYMENT_SECTION");
                }

                var target = findTargetPaymentRadioControl();
                if (!target) {
                    return makeResponse("WAITING_PAYMENT_SECTION");
                }

                if (isRadioChecked(target)) {
                    state.paymentSelected = true;
                } else if (!state.paymentClicked) {
                    try { (target.clickTarget || target.radio).scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
                    if (target.radio && target.radio.tagName === "INPUT" && target.radio.type === "radio") {
                        try {
                            var chkSetter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "checked");
                            if (chkSetter && chkSetter.set) {
                                chkSetter.set.call(target.radio, true);
                            } else {
                                target.radio.checked = true;
                            }
                        } catch (e) {
                            target.radio.checked = true;
                        }
                        target.radio.dispatchEvent(new Event("input", { bubbles: true, composed: true }));
                        target.radio.dispatchEvent(new Event("change", { bubbles: true, composed: true }));
                        dispatchTapClick(target.radio, false);
                        if (!target.radio.checked && target.clickTarget && target.clickTarget !== target.radio) {
                            dispatchTapClick(target.clickTarget, false);
                        }
                    } else {
                        dispatchTapClick(target.clickTarget || target.radio, false);
                    }
                    state.paymentClicked = true;
                    return makeResponse("VERIFYING_PAYMENT_OPTION");
                } else {
                    // Retry click once more if still unchecked
                    dispatchTapClick(target.clickTarget || target.radio, false);
                    return makeResponse("VERIFYING_PAYMENT_OPTION");
                }
            }

            // Step 4: Check the data-sharing consent checkbox ("أقر على مشاركة بياناتي مع فوداوفن...")
            if (!state.consentChecked) {
                var consentTarget = findConsentCheckboxControl();
                if (!consentTarget) {
                    if (state.consentScrollCount < 6) {
                        state.consentScrollCount++;
                        try { window.scrollBy({ top: 320, behavior: "smooth" }); } catch (e) { window.scrollBy(0, 320); }
                    }
                    return makeResponse("WAITING_CONSENT_CHECKBOX");
                }

                if (isCheckboxChecked(consentTarget)) {
                    state.consentChecked = true;
                } else {
                    try { (consentTarget.box || consentTarget.clickTarget).scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
                    // Click first so native checkbox toggle doesn't flip a pre-set checked=true back to false
                    dispatchTapClick(consentTarget.box || consentTarget.clickTarget, false);
                    if (consentTarget.box && consentTarget.box.tagName === "INPUT" && consentTarget.box.type === "checkbox" && !consentTarget.box.checked) {
                        try {
                            var cbSetter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, "checked");
                            if (cbSetter && cbSetter.set) {
                                cbSetter.set.call(consentTarget.box, true);
                            } else {
                                consentTarget.box.checked = true;
                            }
                        } catch (e) {
                            consentTarget.box.checked = true;
                        }
                        consentTarget.box.dispatchEvent(new Event("input", { bubbles: true, composed: true }));
                        consentTarget.box.dispatchEvent(new Event("change", { bubbles: true, composed: true }));
                    }
                    state.consentClicked = true;
                    return makeResponse("VERIFYING_CONSENT_CHECKBOX");
                }
            }

            // Step 5: Click the "الذهاب للدفع" button at the bottom of the page
            var goToPayBtn = findGoToPaymentButton();
            if (!goToPayBtn) {
                if (state.consentScrollCount < 8) {
                    state.consentScrollCount++;
                    try { window.scrollBy({ top: 320, behavior: "smooth" }); } catch (e) { window.scrollBy(0, 320); }
                }
                return makeResponse("WAITING_GO_TO_PAYMENT");
            }
            dispatchTapClick(goToPayBtn, true);
            state.goToPaymentClicked = true;
            return makeResponse("DONE");
        })();
        """.trimIndent()
    }
}
