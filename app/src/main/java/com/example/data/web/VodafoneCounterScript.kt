package com.example.data.web

import org.json.JSONObject

object VodafoneCounterScript {

    /**
     * Builds the JavaScript snippet evaluated inside the WebView to locate and read the
     * total-numbers counter positioned BELOW the phone numbers grid, OR any dynamic/live-changing
     * numeric counter (such as a population clock).
     */
    fun buildExtractCounterJs(
        customSelector: String,
        waitForLiveMutation: Boolean = false,
    ): String {
        val escapedSelector = JSONObject.quote(customSelector.trim())
        val waitFlag = if (waitForLiveMutation) "true" else "false"
        return """
        (function() {
            var customSel = $escapedSelector;
            var waitForMutation = $waitFlag;
            function normalizeText(t) {
                if (!t) return "";
                return t.replace(/[\u00a0\u2009\u202f]/g, " ").replace(/\s+/g, " ").trim();
            }
            function toLatinDigits(t) {
                return t.replace(/[٠-٩]/g, function(d) { return String(d.charCodeAt(0) - 1632); })
                        .replace(/[۰-۹]/g, function(d) { return String(d.charCodeAt(0) - 1776); })
                        .replace(/\u066c/g, ",");
            }
            function buildCssPath(el) {
                if (!el || el.nodeType !== 1) return "";
                function isUsableClass(c) {
                    return c && !c.startsWith("ng-") && !c.startsWith("_") &&
                        c.indexOf(":") === -1 && c.indexOf("[") === -1 && c.indexOf("/") === -1 &&
                        c.length < 28;
                }
                function exactNthPath(targetEl) {
                    var segs = [];
                    var cur = targetEl;
                    while (cur && cur.nodeType === 1 && cur !== document.body && segs.length < 14) {
                        var tag = cur.tagName.toLowerCase();
                        var parent = cur.parentElement;
                        if (parent) {
                            var siblings = Array.prototype.filter.call(parent.children, function(ch) {
                                return ch.tagName === cur.tagName;
                            });
                            if (siblings.length > 1) {
                                tag += ":nth-of-type(" + (siblings.indexOf(cur) + 1) + ")";
                            }
                        }
                        segs.unshift(tag);
                        cur = parent;
                    }
                    return segs.length ? ("body > " + segs.join(" > ")) : "";
                }
                if (el.id) {
                    var byId = "#" + CSS.escape(el.id);
                    try {
                        if (document.querySelector(byId) === el) return byId;
                    } catch (e) {}
                }
                var parts = [];
                var cur = el;
                while (cur && cur.nodeType === 1 && cur !== document.body && parts.length < 8) {
                    var tag = cur.tagName.toLowerCase();
                    if (cur.id) {
                        var anchor = "#" + CSS.escape(cur.id);
                        var testAnchor = [anchor].concat(parts).join(" > ");
                        try {
                            if (parts.length === 0 && document.querySelector(anchor) === el) return anchor;
                            if (document.querySelector(testAnchor) === el) return testAnchor;
                        } catch (e) {}
                    }
                    var cls = (cur.className && typeof cur.className === "string")
                        ? cur.className.trim().split(/\s+/).filter(isUsableClass).slice(0, 2)
                        : [];
                    var seg = tag + (cls.length ? "." + cls.map(function(c) { return CSS.escape(c); }).join(".") : "");
                    var parent = cur.parentElement;
                    if (parent) {
                        var siblings = Array.prototype.filter.call(parent.children, function(ch) {
                            return ch.tagName === cur.tagName;
                        });
                        if (siblings.length > 1) {
                            var idx = siblings.indexOf(cur) + 1;
                            seg += ":nth-of-type(" + idx + ")";
                        }
                    }
                    parts.unshift(seg);
                    cur = parent;
                }
                var candidate = parts.join(" > ");
                try {
                    if (candidate && document.querySelector(candidate) === el) {
                        return candidate;
                    }
                } catch (e) {}
                return exactNthPath(el) || candidate;
            }
            function isVisible(el) {
                if (!el) return false;
                var style = window.getComputedStyle(el);
                if (style.display === "none" || style.visibility === "hidden" || parseFloat(style.opacity || "1") === 0) {
                    return false;
                }
                var rect = el.getBoundingClientRect();
                return rect.width > 0 && rect.height > 0;
            }

            if (customSel && customSel.length > 0) {
                var target = null;
                try { target = document.querySelector(customSel); } catch (e) {}
                if (target) {
                    var txt = normalizeText(target.textContent || target.innerText || "");
                    if (txt.length > 0) {
                        return JSON.stringify({
                            found: true,
                            waiting: false,
                            rawText: txt,
                            source: "CUSTOM_SELECTOR",
                            selector: customSel
                        });
                    }
                }
                return JSON.stringify({
                    found: false,
                    waiting: true,
                    rawText: "",
                    source: "CUSTOM_SELECTOR",
                    selector: customSel
                });
            }

            // 0. Vodafone eShop lines footer counter (used for Vodafone Flex auto mode)
            var vfFooterNodes = document.querySelectorAll("vf-lines-pool div.lines-count-footer span.lines-numbers, div.lines-count-footer span.lines-numbers");
            for (var v = vfFooterNodes.length - 1; v >= 0; v--) {
                var vfEl = vfFooterNodes[v];
                if (!isVisible(vfEl)) continue;
                var vfTxt = normalizeText(vfEl.textContent || vfEl.innerText || "");
                if (vfTxt.length > 0 && /\d/.test(vfTxt)) {
                    return JSON.stringify({
                        found: true,
                        waiting: false,
                        rawText: vfTxt,
                        source: "VODAFONE_FOOTER_COUNTER",
                        selector: buildCssPath(vfEl)
                    });
                }
            }

            // 1. Locate bottom Y coordinate of visible 010xxxxxxxx number cards purely as spatial landmark
            var phoneRegex = /\b01[0125][\s-]?\d{4}[\s-]?\d{4}\b|\b01[0125]\d{8}\b/;
            var maxNumberBottom = -1;
            var allEls = document.querySelectorAll("div, span, p, a, h1, h2, h3, h4, strong, b, label");
            for (var i = 0; i < allEls.length; i++) {
                var el = allEls[i];
                if (el.children.length > 3) continue;
                var rawTc = normalizeText(el.textContent || "");
                if (rawTc.length < 11 || rawTc.length > 36 || !phoneRegex.test(rawTc)) continue;
                if (!isVisible(el)) continue;
                var t = normalizeText(el.innerText || rawTc);
                if (t.length >= 11 && t.length <= 28 && phoneRegex.test(t)) {
                    var r = el.getBoundingClientRect();
                    var absBottom = r.bottom + window.scrollY;
                    if (absBottom > maxNumberBottom) {
                        maxNumberBottom = absBottom;
                    }
                }
            }

            // 2. Scan labeled / pagination counter elements (Vodafone & general e-commerce)
            var rangeOfRe = /(?:\d+\s*[-–—toإلى]+\s*\d+|showing|displaying|عرض)\s*(?:of|from|out\s+of|من|\/)\s*([\d,٠-٩]+)/i;
            var ofRe = /(?:^|\s)(?:of|out\s+of|من)\s+([\d,٠-٩]+)\b/i;
            var pageOnlyRe = /\b(?:page|صفحة)\s*\d+\s*(?:of|من)\s*\d+/i;
            var labelTotalRe = /(?:total|count|results?|numbers?|available|items?|إجمالي|العدد|نتيجة|أرقام|رقم)\s*[:\-]?\s*([\d,٠-٩]+)|([\d,٠-٩]+)\s*(?:numbers?|results?|available|items?|lines?|أرقام|رقم|نتيجة)/i;
            var priceRe = /\b(egp|le|usd|ج\.?م|جنيه)\b/i;

            var candidateSelectors = "[class*='paginat'], [class*='count'], [class*='total'], [class*='result'], [class*='footer'], [class*='summary'], nav, p, span, div, strong, b, small, li";
            var nodes = document.querySelectorAll(candidateSelectors);
            var best = null;

            for (var j = 0; j < nodes.length; j++) {
                var node = nodes[j];
                if (node.children.length > 6) continue;

                var preText = normalizeText(node.textContent || "");
                if (!preText || preText.length > 140) continue;
                if (!/\d|[٠-٩]/.test(preText)) continue;
                if (phoneRegex.test(preText)) continue;

                var preScore = 0;
                if (rangeOfRe.test(preText)) {
                    preScore = 110;
                } else if (ofRe.test(preText) && !pageOnlyRe.test(preText)) {
                    preScore = 90;
                } else if (labelTotalRe.test(preText)) {
                    preScore = 75;
                } else {
                    continue;
                }

                if (!isVisible(node)) continue;
                var text = normalizeText(node.innerText || preText);
                if (!text || text.length > 100) continue;
                if (phoneRegex.test(text)) continue;
                if (priceRe.test(text) && !rangeOfRe.test(text)) continue;

                var score = 0;
                if (rangeOfRe.test(text)) {
                    score += 110;
                } else if (ofRe.test(text) && !pageOnlyRe.test(text)) {
                    score += 90;
                } else if (labelTotalRe.test(text)) {
                    score += 75;
                } else {
                    continue;
                }

                var rect = node.getBoundingClientRect();
                var absTop = rect.top + window.scrollY;
                if (maxNumberBottom > 0) {
                    if (absTop >= maxNumberBottom - 30) {
                        score += 70;
                    } else {
                        score -= 60;
                    }
                }

                var clsStr = ((node.className || "") + " " + (node.id || "")).toLowerCase();
                if (/paginat|total|count|result|number|footer|summary/.test(clsStr)) {
                    score += 25;
                }
                score -= node.children.length * 6;
                score -= Math.floor(text.length / 15);

                if (!best || score > best.score) {
                    best = {
                        score: score,
                        rawText: text,
                        selector: buildCssPath(node),
                        belowNumbers: maxNumberBottom > 0 && absTop >= maxNumberBottom - 30
                    };
                }
            }

            if (best && best.score >= 45) {
                return JSON.stringify({
                    found: true,
                    waiting: false,
                    rawText: best.rawText,
                    source: best.belowNumbers ? "DOM_BELOW_NUMBERS" : "PAGINATION_COUNTER",
                    selector: best.selector
                });
            }

            // 3. Smart Live Clock & Dynamic Changing Counter Detector (e.g. population clocks, live tickers)
            window.__vfLiveSnapshots = window.__vfLiveSnapshots || {};
            if (Object.keys(window.__vfLiveSnapshots).length > 500) {
                window.__vfLiveSnapshots = {};
            }
            window.__vfLivePollCount = (window.__vfLivePollCount || 0) + 1;

            var clockSelector = "span, div, p, h1, h2, h3, h4, strong, b, td, [id*='clock'], [id*='count'], [id*='pop'], [class*='clock'], [class*='count'], [class*='pop'], [class*='ticker'], [class*='live'], [class*='odo'], [class*='metric'], [class*='stat'], [class*='num']";
            var clockNodes = document.querySelectorAll(clockSelector);
            var seenPaths = {};
            var liveBest = null;
            var changedCandidate = null;
            var timeOrDateNoise = /\d{1,2}:\d{2}|\d{4}[-\/]\d{1,2}[-\/]\d{1,2}|\d{1,2}[-\/]\d{1,2}[-\/]\d{2,4}|%|[$€£¥]/;

            for (var k = 0; k < clockNodes.length; k++) {
                var cNode = clockNodes[k];
                if (cNode.children.length > 20) continue;
                var rawC = normalizeText(cNode.textContent || "");
                if (!rawC || rawC.length > 32) continue;
                var latinC = toLatinDigits(rawC);
                if (phoneRegex.test(latinC) || priceRe.test(latinC) || timeOrDateNoise.test(latinC)) continue;

                // Must be predominantly an integer counter (with commas or spaces, e.g. 8,234,567,890)
                if (!/^\d{1,3}(?:[,\s]\d{3})+$|^\d{2,15}$/.test(latinC)) continue;
                var numericStr = latinC.replace(/[,\s]/g, "");
                var numericVal = parseInt(numericStr, 10);
                if (isNaN(numericVal) || numericVal < 10 || numericVal > 9007199254740991) continue;

                if (cNode.querySelector && cNode.querySelector("p, table, ul, ol, h1, h2, h3, article")) continue;
                if (!isVisible(cNode)) continue;

                // Avoid picking an outer 1-child wrapper whose child has the exact same text
                if (cNode.children.length === 1) {
                    var childTxt = normalizeText(cNode.children[0].textContent || "");
                    if (childTxt === rawC) continue;
                }

                var cPath = buildCssPath(cNode);
                if (!cPath || seenPaths[cPath]) continue;
                seenPaths[cPath] = true;

                var prevObserved = window.__vfLiveSnapshots[cPath];
                var changedLive = (prevObserved !== undefined && prevObserved !== numericVal);
                window.__vfLiveSnapshots[cPath] = numericVal;

                var cScore = 0;
                if (changedLive) cScore += 260;

                var compStyle = window.getComputedStyle(cNode);
                var fontPx = parseFloat(compStyle.fontSize || "14") || 14;
                if (fontPx >= 40) cScore += 100;
                else if (fontPx >= 28) cScore += 75;
                else if (fontPx >= 22) cScore += 45;
                else if (fontPx >= 18) cScore += 20;

                var metaAttr = ((cNode.className || "") + " " + (cNode.id || "")).toLowerCase();
                if (/clock|counter|pop|ticker|live|odo|digit|metric|stat|count|total|value|num/.test(metaAttr)) {
                    cScore += 75;
                }

                var hasSeparator = /[,\s]/.test(latinC);
                if (numericVal >= 100000 && hasSeparator) cScore += 65;
                else if (numericVal >= 1000 && hasSeparator) cScore += 35;
                else if (numericVal >= 1900 && numericVal <= 2100 && !hasSeparator && !changedLive) cScore -= 90;

                var parentText = "";
                if (cNode.parentElement) {
                    parentText = normalizeText(cNode.parentElement.textContent || "").slice(0, 140).toLowerCase();
                }
                if (/population|clock|current|live|births|deaths|subscribers|views|visitors|سكان|ساعة|مباشر|الحالي|عداد/.test(parentText)) {
                    cScore += 45;
                }

                var tag = cNode.tagName.toLowerCase();
                if (tag === "a" || tag === "small" || (cNode.closest && cNode.closest("nav, footer"))) {
                    cScore -= 45;
                }
                cScore -= Math.min(cNode.children.length, 12);

                var item = {
                    score: cScore,
                    rawText: rawC,
                    selector: cPath,
                    changedLive: changedLive
                };
                if (changedLive && (!changedCandidate || item.score > changedCandidate.score)) {
                    changedCandidate = item;
                }
                if (!liveBest || item.score > liveBest.score) {
                    liveBest = item;
                }
            }

            if (changedCandidate) {
                return JSON.stringify({
                    found: true,
                    waiting: false,
                    rawText: changedCandidate.rawText,
                    source: "LIVE_CHANGING_COUNTER",
                    selector: changedCandidate.selector
                });
            }

            if (waitForMutation && window.__vfLivePollCount <= 2) {
                return JSON.stringify({
                    found: false,
                    waiting: true,
                    rawText: "",
                    source: "WAITING_LIVE_MUTATION",
                    selector: ""
                });
            }

            if (liveBest && liveBest.score >= 85) {
                return JSON.stringify({
                    found: true,
                    waiting: false,
                    rawText: liveBest.rawText,
                    source: "LIVE_CLOCK_COUNTER",
                    selector: liveBest.selector
                });
            }

            return JSON.stringify({
                found: false,
                waiting: true,
                rawText: "",
                source: maxNumberBottom > 0 ? "NUMBERS_LOADED_NO_COUNTER" : "PAGE_LOADING",
                selector: ""
            });
        })();
        """.trimIndent()
    }

    /**
     * Highlights a specific CSS selector on the live WebView and scrolls it into view.
     */
    fun buildHighlightJs(selector: String): String {
        val escaped = JSONObject.quote(selector)
        return """
        (function() {
            var old = document.getElementById("__vf_counter_badge");
            if (old) old.remove();
            var prev = document.querySelector("[data-vf-highlighted='1']");
            if (prev) {
                prev.style.outline = "";
                prev.style.backgroundColor = "";
                prev.removeAttribute("data-vf-highlighted");
            }
            var sel = $escaped;
            if (!sel) return "NO_SELECTOR";
            var el = null;
            try { el = document.querySelector(sel); } catch(e) {}
            if (!el) return "NOT_FOUND";
            el.setAttribute("data-vf-highlighted", "1");
            el.style.outline = "3px solid #E60000";
            el.style.outlineOffset = "4px";
            el.style.backgroundColor = "rgba(230, 0, 0, 0.12)";
            el.scrollIntoView({ behavior: "smooth", block: "center" });
            return "OK";
        })();
        """.trimIndent()
    }

    /**
     * Installs or removes tap-to-pick click listener on the live WebView so the user can tap
     * the exact counter element below the numbers to lock its CSS selector.
     */
    fun buildPickerModeJs(enabled: Boolean): String {
        val flag = if (enabled) "true" else "false"
        return """
        (function() {
            window.__vfPickerActive = $flag;
            function normalizeTxt(t) {
                return (t || "").replace(/[\u00a0\u2009\u202f]/g, " ").replace(/\s+/g, " ").trim();
            }
            function toLatinDigits(t) {
                return t.replace(/[٠-٩]/g, function(d) { return String(d.charCodeAt(0) - 1632); })
                        .replace(/[۰-۹]/g, function(d) { return String(d.charCodeAt(0) - 1776); })
                        .replace(/\u066c/g, ",");
            }
            function buildCssPath(el) {
                if (!el || el.nodeType !== 1) return "";
                function isUsableClass(c) {
                    return c && !c.startsWith("ng-") && !c.startsWith("_") &&
                        c.indexOf(":") === -1 && c.indexOf("[") === -1 && c.indexOf("/") === -1 &&
                        c.length < 28;
                }
                function exactNthPath(targetEl) {
                    var segs = [];
                    var cur = targetEl;
                    while (cur && cur.nodeType === 1 && cur !== document.body && segs.length < 14) {
                        var tag = cur.tagName.toLowerCase();
                        var parent = cur.parentElement;
                        if (parent) {
                            var siblings = Array.prototype.filter.call(parent.children, function(ch) {
                                return ch.tagName === cur.tagName;
                            });
                            if (siblings.length > 1) {
                                tag += ":nth-of-type(" + (siblings.indexOf(cur) + 1) + ")";
                            }
                        }
                        segs.unshift(tag);
                        cur = parent;
                    }
                    return segs.length ? ("body > " + segs.join(" > ")) : "";
                }
                if (el.id) {
                    var byId = "#" + CSS.escape(el.id);
                    try {
                        if (document.querySelector(byId) === el) return byId;
                    } catch (e) {}
                }
                var parts = [];
                var cur = el;
                while (cur && cur.nodeType === 1 && cur !== document.body && parts.length < 8) {
                    var tag = cur.tagName.toLowerCase();
                    if (cur.id) {
                        var anchor = "#" + CSS.escape(cur.id);
                        var testAnchor = [anchor].concat(parts).join(" > ");
                        try {
                            if (parts.length === 0 && document.querySelector(anchor) === el) return anchor;
                            if (document.querySelector(testAnchor) === el) return testAnchor;
                        } catch (e) {}
                    }
                    var cls = (cur.className && typeof cur.className === "string")
                        ? cur.className.trim().split(/\s+/).filter(isUsableClass).slice(0, 2)
                        : [];
                    var seg = tag + (cls.length ? "." + cls.map(function(c) { return CSS.escape(c); }).join(".") : "");
                    var parent = cur.parentElement;
                    if (parent) {
                        var siblings = Array.prototype.filter.call(parent.children, function(ch) {
                            return ch.tagName === cur.tagName;
                        });
                        if (siblings.length > 1) {
                            seg += ":nth-of-type(" + (siblings.indexOf(cur) + 1) + ")";
                        }
                    }
                    parts.unshift(seg);
                    cur = parent;
                }
                var candidate = parts.join(" > ");
                try {
                    if (candidate && document.querySelector(candidate) === el) {
                        return candidate;
                    }
                } catch (e) {}
                return exactNthPath(el) || candidate;
            }
            if (!window.__vfPickerInstalled) {
                window.__vfPickerInstalled = true;
                document.addEventListener("click", function(ev) {
                    if (!window.__vfPickerActive) return;
                    ev.preventDefault();
                    ev.stopPropagation();
                    var el = ev.target;
                    if (!el || el.nodeType !== 1) return;
                    var rawTxt = toLatinDigits(normalizeTxt(el.textContent || el.innerText || ""));
                    var phoneRegex = /\b01[0125][\s-]?\d{4}[\s-]?\d{4}\b|\b01[0125]\d{8}\b/;
                    if (!/\d/.test(rawTxt) || rawTxt.length <= 3) {
                        var depth = 0;
                        var probe = el.parentElement;
                        while (probe && probe !== document.body && depth < 5) {
                            var pTxt = toLatinDigits(normalizeTxt(probe.textContent || probe.innerText || ""));
                            if (pTxt.length > 48 || phoneRegex.test(pTxt)) break;
                            if (/\d/.test(pTxt)) {
                                if (/^[\d,\.\s]{2,32}$/.test(pTxt)) {
                                    el = probe;
                                    rawTxt = pTxt;
                                } else if (!/\d/.test(rawTxt)) {
                                    el = probe;
                                    rawTxt = pTxt;
                                    break;
                                }
                            }
                            probe = probe.parentElement;
                            depth++;
                        }
                    }
                    var sel = buildCssPath(el);
                    var txt = normalizeTxt(el.textContent || el.innerText || "");
                    var prev = document.querySelector("[data-vf-highlighted='1']");
                    if (prev) {
                        prev.style.outline = "";
                        prev.style.backgroundColor = "";
                        prev.removeAttribute("data-vf-highlighted");
                    }
                    el.setAttribute("data-vf-highlighted", "1");
                    el.style.outline = "3px solid #00C853";
                    el.style.outlineOffset = "4px";
                    el.style.backgroundColor = "rgba(0, 200, 83, 0.14)";
                    if (window.AndroidCounterBridge && window.AndroidCounterBridge.onElementPicked) {
                        window.AndroidCounterBridge.onElementPicked(sel, txt);
                    }
                }, true);
            }
            return window.__vfPickerActive ? "PICKER_ON" : "PICKER_OFF";
        })();
        """.trimIndent()
    }

    /**
     * #2: Strictly collects <p> elements ONLY from the rendered page so Kotlin SpecAnalyzer
     * can classify them accurately according to the PDF specification.
     */
    fun buildCollectParagraphsForVipJs(): String = """
        (function() {
            var ps = document.querySelectorAll('p');
            var out = [];
            var lim = Math.min(ps.length, 450);
            for (var i = 0; i < lim; i++) {
                var el = ps[i];
                var txt = (el.textContent || el.innerText || '').trim();
                if (!txt || txt.indexOf('010') === -1 && txt.indexOf('01') === -1) continue;
                el.setAttribute('data-vip-idx', String(i));
                out.push({ idx: i, text: txt });
            }
            return JSON.stringify(out);
        })();
    """.trimIndent()

    /**
     * #2: Applies exact Kotlin SpecAnalyzer group badges onto <p> elements.
     */
    fun buildApplyVipHighlightsJs(itemsJson: String): String {
        val quoted = JSONObject.quote(itemsJson)
        return """
        (function() {
            var items = [];
            try { items = JSON.parse($quoted); } catch(e) { return 0; }
            var oldBadges = document.querySelectorAll('.__vip_live_badge');
            for (var b = 0; b < oldBadges.length; b++) oldBadges[b].remove();
            var prevEls = document.querySelectorAll('[data-vip-styled="1"]');
            for (var p = 0; p < prevEls.length; p++) {
                prevEls[p].style.outline = '';
                prevEls[p].style.borderRadius = '';
                prevEls[p].style.backgroundColor = '';
                prevEls[p].removeAttribute('data-vip-styled');
            }
            var applied = 0;
            for (var i = 0; i < items.length; i++) {
                var item = items[i];
                var el = document.querySelector('p[data-vip-idx="' + item.idx + '"]');
                if (!el) continue;
                el.setAttribute('data-vip-styled', '1');
                el.style.outline = '2px solid ' + item.color;
                el.style.borderRadius = '8px';
                el.style.backgroundColor = item.bg;
                var badge = document.createElement('span');
                badge.className = '__vip_live_badge';
                badge.textContent = item.label;
                badge.style.cssText = 'display:inline-block;margin:0 6px;padding:1px 7px;border-radius:10px;font-size:11px;font-weight:700;color:#FFFFFF;background:' + item.color + ';vertical-align:middle;pointer-events:none;';
                el.appendChild(badge);
                applied++;
            }
            return applied;
        })();
        """.trimIndent()
    }

    fun buildClearVipHighlightsJs(): String = """
        (function() {
            var oldBadges = document.querySelectorAll('.__vip_live_badge');
            for (var b = 0; b < oldBadges.length; b++) oldBadges[b].remove();
            var prevEls = document.querySelectorAll('[data-vip-styled="1"]');
            for (var p = 0; p < prevEls.length; p++) {
                prevEls[p].style.outline = '';
                prevEls[p].style.borderRadius = '';
                prevEls[p].style.backgroundColor = '';
                prevEls[p].removeAttribute('data-vip-styled');
            }
            return 1;
        })();
    """.trimIndent()
}
