package com.example.data.web

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONObject

data class WebViewThemeSpec(
    val isDark: Boolean,
    val isOled: Boolean,
    val backgroundArgb: Int,
    val backgroundHex: String,
    val surfaceHex: String,
    val surfaceHighHex: String,
    val outlineHex: String,
    val textPrimaryHex: String,
    val textSecondaryHex: String,
    val accentHex: String,
) {
    companion object {
        fun from(
            isDark: Boolean,
            isOled: Boolean,
            background: Color,
            surface: Color,
            surfaceVariant: Color,
            outline: Color,
            onBackground: Color,
            onSurfaceVariant: Color,
            primary: Color,
        ): WebViewThemeSpec = WebViewThemeSpec(
            isDark = isDark,
            isOled = isOled,
            backgroundArgb = background.toArgb(),
            backgroundHex = background.toHexRgb(),
            surfaceHex = surface.toHexRgb(),
            surfaceHighHex = surfaceVariant.toHexRgb(),
            outlineHex = outline.toHexRgb(),
            textPrimaryHex = onBackground.toHexRgb(),
            textSecondaryHex = onSurfaceVariant.toHexRgb(),
            accentHex = primary.toHexRgb(),
        )
    }
}

private fun Color.toHexRgb(): String {
    val rgb = toArgb() and 0x00FFFFFF
    return String.format("#%06X", rgb)
}

object WebViewThemeScript {

    fun buildApplyThemeJs(spec: WebViewThemeSpec): String {
        if (!spec.isDark) {
            return buildClearThemeJs()
        }
        val bg = spec.backgroundHex
        val surface = spec.surfaceHex
        val surfaceHigh = spec.surfaceHighHex
        val outline = spec.outlineHex
        val text = spec.textPrimaryHex
        val textSec = spec.textSecondaryHex
        val accent = spec.accentHex
        val css = """
            :root, html, body {
                background-color: $bg !important;
                color: $text !important;
                color-scheme: dark !important;
            }
            ::placeholder {
                color: $textSec !important;
                opacity: 0.88 !important;
            }
            [data-rc-bg="page"]:not([data-vf-highlighted="1"]) {
                background-color: $bg !important;
            }
            [data-rc-bg="surface"]:not([data-vf-highlighted="1"]) {
                background-color: $surface !important;
            }
            [data-rc-bg="elevated"]:not([data-vf-highlighted="1"]) {
                background-color: $surfaceHigh !important;
            }
            [data-rc-no-grad="1"]:not([data-vf-highlighted="1"]) {
                background-image: none !important;
            }
            [data-rc-fg="primary"]:not([data-vf-highlighted="1"]) {
                color: $text !important;
            }
            [data-rc-fg="secondary"]:not([data-vf-highlighted="1"]) {
                color: $textSec !important;
            }
            [data-rc-bd="1"]:not([data-vf-highlighted="1"]) {
                border-color: $outline !important;
            }
            input:not([type="checkbox"]):not([type="radio"]):not([type="range"]):not([type="submit"]):not([type="button"]),
            textarea,
            select {
                background-color: $surfaceHigh !important;
                color: $text !important;
                border-color: $outline !important;
            }
            select option {
                background-color: $surface !important;
                color: $text !important;
            }
            hr {
                border-color: $outline !important;
            }
            a[data-rc-link="1"] {
                color: $accent !important;
            }
            svg[data-rc-svg-fg="1"],
            svg[data-rc-svg-fg="1"] path,
            svg[data-rc-svg-fg="1"] circle,
            svg[data-rc-svg-fg="1"] rect,
            svg[data-rc-svg-fg="1"] polygon {
                fill: $text !important;
            }
            svg[data-rc-svg-stroke="1"],
            svg[data-rc-svg-stroke="1"] path,
            svg[data-rc-svg-stroke="1"] circle,
            svg[data-rc-svg-stroke="1"] rect,
            svg[data-rc-svg-stroke="1"] line,
            svg[data-rc-svg-stroke="1"] polyline {
                stroke: $text !important;
            }
            ::-webkit-scrollbar {
                background-color: $bg !important;
            }
            ::-webkit-scrollbar-thumb {
                background-color: $outline !important;
            }
        """.trimIndent()
        val quotedCss = JSONObject.quote(css)

        return """
        (function() {
            var cssText = $quotedCss;
            var root = document.documentElement;
            if (!root) return "NO_ROOT";
            root.style.colorScheme = "dark";
            root.setAttribute("data-rc-theme", "${if (spec.isOled) "oled" else "dark"}");

            var meta = document.getElementById("__rc_theme_meta");
            var head = document.head || root;
            if (!meta) {
                meta = document.createElement("meta");
                meta.id = "__rc_theme_meta";
                meta.name = "color-scheme";
                head.appendChild(meta);
            }
            meta.content = "dark";

            var styleEl = document.getElementById("__rc_theme_style");
            if (!styleEl) {
                styleEl = document.createElement("style");
                styleEl.id = "__rc_theme_style";
                head.appendChild(styleEl);
            }
            if (styleEl.textContent !== cssText) {
                styleEl.textContent = cssText;
            }

            function parseRgba(value) {
                if (!value) return null;
                var m = value.match(/rgba?\(\s*([\d.]+)[,\s]+([\d.]+)[,\s]+([\d.]+)(?:[,\s\/]+([\d.]+))?\s*\)/i);
                if (!m) return null;
                return {
                    r: parseFloat(m[1]),
                    g: parseFloat(m[2]),
                    b: parseFloat(m[3]),
                    a: m[4] === undefined ? 1 : parseFloat(m[4])
                };
            }

            function lum(c) {
                return (0.2126 * c.r + 0.7152 * c.g + 0.0722 * c.b) / 255.0;
            }

            function isNeutral(c) {
                return (Math.max(c.r, c.g, c.b) - Math.min(c.r, c.g, c.b)) <= 40;
            }

            function hasLightNonNeutralAncestor(el) {
                var cur = el.parentElement;
                var depth = 0;
                while (cur && depth < 4) {
                    if (cur.hasAttribute("data-rc-bg")) return false;
                    var bg = parseRgba(window.getComputedStyle(cur).backgroundColor);
                    if (bg && bg.a >= 0.45 && lum(bg) >= 0.58 && !isNeutral(bg)) {
                        return true;
                    }
                    cur = cur.parentElement;
                    depth++;
                }
                return false;
            }

            function scan() {
                if (!document.body || root.getAttribute("data-rc-theme") === null) return;
                var vw = window.innerWidth || 360;
                var vh = window.innerHeight || 640;
                var nodes = document.querySelectorAll("body, main, header, footer, nav, aside, section, article, div, form, ul, ol, li, table, thead, tbody, tr, td, th, fieldset, dialog, p, span, h1, h2, h3, h4, h5, h6, a, label, strong, b, small, button, input, select, textarea, svg");
                var limit = Math.min(nodes.length, 2500);
                for (var i = 0; i < limit; i++) {
                    var el = nodes[i];
                    if (el.getAttribute("data-vf-highlighted") === "1") continue;
                    var tag = el.tagName.toLowerCase();
                    if (tag === "svg") {
                        var rectSvg = el.getBoundingClientRect();
                        if (rectSvg.width > 0 && rectSvg.height > 0 && rectSvg.width <= 52 && rectSvg.height <= 52) {
                            var sStyle = window.getComputedStyle(el);
                            var fCol = parseRgba(sStyle.fill);
                            if (fCol && fCol.a >= 0.5 && isNeutral(fCol) && lum(fCol) <= 0.30) {
                                el.setAttribute("data-rc-svg-fg", "1");
                            }
                            var stCol = parseRgba(sStyle.stroke);
                            if (stCol && stCol.a >= 0.5 && isNeutral(stCol) && lum(stCol) <= 0.30) {
                                el.setAttribute("data-rc-svg-stroke", "1");
                            }
                        }
                        continue;
                    }
                    var cs = window.getComputedStyle(el);
                    var bg = parseRgba(cs.backgroundColor);
                    if (bg && bg.a >= 0.40 && isNeutral(bg) && lum(bg) >= 0.62) {
                        var isStructural = (tag === "body" || tag === "main" || tag === "header" || tag === "footer" || tag === "nav");
                        var rect = !isStructural ? el.getBoundingClientRect() : null;
                        var isFullPage = isStructural || (rect && rect.width >= vw * 0.92 && rect.height >= vh * 0.55);
                        var bgKind = isFullPage ? "page" : (lum(bg) >= 0.88 ? "surface" : "elevated");
                        if (el.getAttribute("data-rc-bg") !== bgKind) {
                            el.setAttribute("data-rc-bg", bgKind);
                        }
                    }
                    var bgImg = cs.backgroundImage;
                    if (bgImg && bgImg !== "none" && bgImg.indexOf("url(") === -1 && /gradient/i.test(bgImg)) {
                        var gMatch = bgImg.match(/rgba?\(\s*([\d.]+)[,\s]+([\d.]+)[,\s]+([\d.]+)(?:[,\s\/]+([\d.]+))?\s*\)/i);
                        if (gMatch) {
                            var gc = { r: parseFloat(gMatch[1]), g: parseFloat(gMatch[2]), b: parseFloat(gMatch[3]), a: 1 };
                            if (isNeutral(gc) && lum(gc) >= 0.72) {
                                el.setAttribute("data-rc-no-grad", "1");
                                if (!el.hasAttribute("data-rc-bg")) {
                                    el.setAttribute("data-rc-bg", "surface");
                                }
                            }
                        }
                    }
                    var fg = parseRgba(cs.color);
                    if (fg && fg.a >= 0.45 && isNeutral(fg) && lum(fg) <= 0.45) {
                        if (!hasLightNonNeutralAncestor(el)) {
                            var fgKind = lum(fg) <= 0.25 ? "primary" : "secondary";
                            if (el.getAttribute("data-rc-fg") !== fgKind) {
                                el.setAttribute("data-rc-fg", fgKind);
                            }
                        }
                    } else if (tag === "a" && fg && fg.a >= 0.5 && lum(fg) <= 0.35 && !hasLightNonNeutralAncestor(el)) {
                        el.setAttribute("data-rc-link", "1");
                    }
                    var bt = parseFloat(cs.borderTopWidth) || 0;
                    var bb = parseFloat(cs.borderBottomWidth) || 0;
                    var bl = parseFloat(cs.borderLeftWidth) || 0;
                    var br = parseFloat(cs.borderRightWidth) || 0;
                    if (bt >= 0.5 || bb >= 0.5 || bl >= 0.5 || br >= 0.5) {
                        var bc = parseRgba(cs.borderTopColor || cs.borderBottomColor || cs.borderLeftColor || cs.borderRightColor);
                        if (bc && bc.a >= 0.2 && isNeutral(bc) && lum(bc) >= 0.65) {
                            el.setAttribute("data-rc-bd", "1");
                        }
                    }
                }
            }

            if (document.readyState === "loading" && !window.__rcThemeDclBound) {
                window.__rcThemeDclBound = true;
                document.addEventListener("DOMContentLoaded", function() {
                    window.__rcThemeDclBound = false;
                    scan();
                }, { once: true });
            }
            scan();

            if (!window.__rcThemeObserver && typeof MutationObserver !== "undefined") {
                var timer = null;
                window.__rcThemeObserver = new MutationObserver(function() {
                    if (timer) return;
                    timer = setTimeout(function() {
                        timer = null;
                        scan();
                    }, 180);
                });
                window.__rcThemeObserver.observe(root, { childList: true, subtree: true });
            }
            return "DARK_APPLIED";
        })();
        """.trimIndent()
    }

    private fun buildClearThemeJs(): String = """
        (function() {
            var root = document.documentElement;
            if (root) {
                root.style.colorScheme = "light";
                root.removeAttribute("data-rc-theme");
            }
            var styleEl = document.getElementById("__rc_theme_style");
            if (styleEl) styleEl.remove();
            var meta = document.getElementById("__rc_theme_meta");
            if (meta) meta.remove();
            if (window.__rcThemeObserver) {
                window.__rcThemeObserver.disconnect();
                window.__rcThemeObserver = null;
            }
            var tagged = document.querySelectorAll("[data-rc-bg],[data-rc-fg],[data-rc-bd],[data-rc-no-grad],[data-rc-link],[data-rc-svg-fg],[data-rc-svg-stroke]");
            for (var i = 0; i < tagged.length; i++) {
                var el = tagged[i];
                el.removeAttribute("data-rc-bg");
                el.removeAttribute("data-rc-fg");
                el.removeAttribute("data-rc-bd");
                el.removeAttribute("data-rc-no-grad");
                el.removeAttribute("data-rc-link");
                el.removeAttribute("data-rc-svg-fg");
                el.removeAttribute("data-rc-svg-stroke");
            }
            return "LIGHT_CLEARED";
        })();
    """.trimIndent()
}
