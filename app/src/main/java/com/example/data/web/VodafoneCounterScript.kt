package com.example.data.web

import org.json.JSONObject

object VodafoneCounterScript {

    /**
     * Builds the JavaScript snippet evaluated inside the WebView to locate and read the
     * total-numbers counter for Vodafone Red and Vodafone Flex pages.
     */
    fun buildExtractCounterJs(customSelector: String): String {
        val escapedSelector = JSONObject.quote(customSelector.trim())
        return """
        (function() {
            var customSel = $escapedSelector;
            function normalizeText(t) {
                if (!t) return "";
                return t.replace(/[\u00a0\u2009\u202f]/g, " ").replace(/\s+/g, " ").trim();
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

            // 2. Scan labeled / pagination counter elements on Vodafone page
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

                if (!rangeOfRe.test(preText) && !(ofRe.test(preText) && !pageOnlyRe.test(preText)) && !labelTotalRe.test(preText)) {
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
     * Strictly collects <p> elements from the rendered Vodafone page so Kotlin SpecAnalyzer
     * can classify them accurately.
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
}
