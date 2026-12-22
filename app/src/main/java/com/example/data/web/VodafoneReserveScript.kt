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
 * 6. On the "الملخص" page, scroll to "بتشتري لمين؟", select "لنفسي" via native <select>
 *    (including hidden styled selects) or open the custom "إختر" dropdown and click "لنفسي",
 *    then verify selection before finishing.
 */
object VodafoneReserveScript {

    const val POST_CARD_CLICK_DELAY_MS = 2_000L
    const val PRE_MYSELF_CLICK_DELAY_MS = 2_000L

    const val STAGE_START = "START"
    const val STAGE_AFTER_LINE_CHOSEN = "AFTER_LINE_CHOSEN"
    const val STAGE_AFTER_PLAN_CHOSEN = "AFTER_PLAN_CHOSEN"

    fun buildReserveNumberJs(
        phoneNumber: String,
        attemptNonce: Long = 0L,
        postCardClickDelayMs: Long = POST_CARD_CLICK_DELAY_MS,
        resumeStage: String = STAGE_START,
        preMyselfClickDelayMs: Long = PRE_MYSELF_CLICK_DELAY_MS,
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
        val preMyselfDelay = preMyselfClickDelayMs.coerceAtLeast(0L)

        return """
        (function() {
            var fullNum = $escapedDigits;
            var short9 = $escapedShort9Digits;
            var short8 = $escapedShort8Digits;
            var attemptKey = $attemptKey;
            var resumeStage = $escapedResumeStage;
            var requiredDelayMs = $delayMs;
            var preMyselfDelayMs = $preMyselfDelay;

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

            // Step 6: On the summary page, scroll to "بتشتري لمين؟" and select "لنفسي"
            var whoLabel = findBuyingForWhoLabel();
            if (!whoLabel) {
                if (state.scrollDownCount < 6) {
                    state.scrollDownCount++;
                    try { window.scrollBy({ top: 320, behavior: "smooth" }); } catch (e) { window.scrollBy(0, 320); }
                }
                return makeResponse("WAITING_BUYING_FOR_WHO", 0, "waiting_buying_for_who");
            }

            var whoCard = findBuyingForWhoCard(whoLabel);

            // Check if "لنفسي" is already selected & verified
            if (isMyselfConfirmedInDom(whoLabel, whoCard)) {
                state.whoDropdownClicked = true;
                state.myselfClicked = true;
                state.myselfSelected = true;
                return makeResponse("DONE", 0, "myself_verified");
            }

            // Always try native <select> first (even visually hidden/opacity:0 behind a custom wrapper)
            // so we NEVER accidentally open an unclickable native Android picker dialog!
            var nativeSelect = findAnyNativeSelectForMyself(whoLabel, whoCard);
            if (nativeSelect) {
                try { whoLabel.scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
                if (!state.whoDropdownClicked) {
                    state.whoDropdownClicked = true;
                    state.whoDropdownClickedAt = Date.now();
                    return makeResponse("DROPDOWN_OPENED_WAITING_DELAY", preMyselfDelayMs, "waiting_pre_myself_delay_native");
                }
                var nativeElapsed = Date.now() - state.whoDropdownClickedAt;
                if (nativeElapsed < preMyselfDelayMs) {
                    return makeResponse("DROPDOWN_OPENED_WAITING_DELAY", Math.max(0, preMyselfDelayMs - nativeElapsed), "waiting_pre_myself_delay_native");
                }
                var selRes = selectNativeOption(nativeSelect);
                if (selRes.found && selRes.applied) {
                    state.myselfClicked = true;
                    state.myselfClickedAt = Date.now();
                    if (selRes.alreadySelected || isMyselfConfirmedInDom(whoLabel, whoCard)) {
                        state.myselfSelected = true;
                        return makeResponse("DONE", 0, "native_select_myself_verified");
                    }
                    return makeResponse("VERIFYING_MYSELF_SELECTION", 0, "native_select_myself_applied");
                }
            }

            var dropdownInfo = findCustomDropdownUnderLabel(whoLabel, whoCard);
            var dropdownEl = dropdownInfo.el;

            // Never treat a <select> as a custom dropdown toggle to click!
            if (dropdownEl && (dropdownEl.tagName === "SELECT" || (dropdownEl.querySelector && dropdownEl.querySelector("select")))) {
                var innerSelect = dropdownEl.tagName === "SELECT" ? dropdownEl : dropdownEl.querySelector("select");
                if (!state.whoDropdownClicked) {
                    state.whoDropdownClicked = true;
                    state.whoDropdownClickedAt = Date.now();
                    return makeResponse("DROPDOWN_OPENED_WAITING_DELAY", preMyselfDelayMs, "waiting_pre_myself_delay_inner");
                }
                var innerElapsed = Date.now() - state.whoDropdownClickedAt;
                if (innerElapsed < preMyselfDelayMs) {
                    return makeResponse("DROPDOWN_OPENED_WAITING_DELAY", Math.max(0, preMyselfDelayMs - innerElapsed), "waiting_pre_myself_delay_inner");
                }
                var innerRes = selectNativeOption(innerSelect);
                if (innerRes.found && innerRes.applied) {
                    state.myselfClicked = true;
                    state.myselfClickedAt = Date.now();
                    return makeResponse(isMyselfConfirmedInDom(whoLabel, whoCard) ? "DONE" : "VERIFYING_MYSELF_SELECTION", 0, "inner_select_applied");
                }
            }

            // Wait 2 seconds after opening "إختر" before clicking "لنفسي"
            var openMyselfOpt = findMyselfOptionInPopup(dropdownEl, whoLabel);
            if (openMyselfOpt) {
                if (!state.whoDropdownClicked) {
                    state.whoDropdownClicked = true;
                    state.whoDropdownClickedAt = Date.now();
                    return makeResponse("DROPDOWN_OPENED_WAITING_DELAY", preMyselfDelayMs, "waiting_pre_myself_delay");
                }
                var elapsedSinceOpen = Date.now() - state.whoDropdownClickedAt;
                if (elapsedSinceOpen < preMyselfDelayMs) {
                    return makeResponse("DROPDOWN_OPENED_WAITING_DELAY", Math.max(0, preMyselfDelayMs - elapsedSinceOpen), "waiting_pre_myself_delay");
                }
                var pickedNow = dispatchTapClick(openMyselfOpt, false, false);
                if (pickedNow) {
                    state.myselfClicked = true;
                    state.myselfClickedAt = Date.now();
                    if (isMyselfConfirmedInDom(whoLabel, whoCard)) {
                        state.myselfSelected = true;
                        return makeResponse("DONE", 0, "myself_option_verified");
                    }
                    return makeResponse("VERIFYING_MYSELF_SELECTION", 0, "myself_option_clicked");
                }
            }

            // If we just clicked "لنفسي" wait briefly for Angular/UI to reflect it before retrying
            if (state.myselfClicked) {
                if (Date.now() - state.myselfClickedAt < 1200) {
                    return makeResponse("VERIFYING_MYSELF_SELECTION", 0, "verifying_myself");
                }
                state.myselfClicked = false;
            }

            // If dropdown was already clicked, wait the full 2 seconds first and avoid rapidly re-clicking and closing it!
            if (state.whoDropdownClicked) {
                var sinceOpen = Date.now() - state.whoDropdownClickedAt;
                if (sinceOpen < preMyselfDelayMs) {
                    return makeResponse("DROPDOWN_OPENED_WAITING_DELAY", Math.max(0, preMyselfDelayMs - sinceOpen), "waiting_pre_myself_delay");
                }
                if (sinceOpen > (preMyselfDelayMs + 2600) && state.whoDropdownClicks < 3 && dropdownEl) {
                    state.whoDropdownClickedAt = Date.now();
                    state.whoDropdownClicks++;
                    dispatchSimpleClick(dropdownEl);
                    return makeResponse("DROPDOWN_OPENED_WAITING_DELAY", preMyselfDelayMs, "who_dropdown_reclicked");
                }
                return makeResponse("DROPDOWN_OPENED_WAITING_OPTION", 0, "waiting_myself_option");
            }

            // Open the custom "إختر" dropdown with a single clean click (no mousedown+click double-toggle!)
            try { whoLabel.scrollIntoView({ behavior: "smooth", block: "center" }); } catch (e) {}
            if (!dropdownEl) {
                return makeResponse("WAITING_BUYING_FOR_WHO", 0, "waiting_who_dropdown");
            }
            var opened = dispatchSimpleClick(dropdownEl);
            if (!opened) {
                return makeResponse("WAITING_BUYING_FOR_WHO", 0, "who_dropdown_click_failed");
            }
            state.whoDropdownClicked = true;
            state.whoDropdownClickedAt = Date.now();
            state.whoDropdownClicks++;
            return makeResponse("DROPDOWN_OPENED_WAITING_DELAY", preMyselfDelayMs, "who_dropdown_clicked");
        })();
        """.trimIndent()
    }
}
