package com.example.vip

enum class ExtractionMode(
    val arabicTitle: String,
    val badge: String,
) {
    BATCH28_UPWARD_SCROLL(
        arabicTitle = "سحب جميع الأرقام تلقائيًا (دفعات ٢٨ رقمًا)",
        badge = "٢٨×دفعات <p>",
    ),
}

object VipBatchScrollScript {
    const val BATCH_SIZE = 28
    const val STAGNANT_SCROLL_LIMIT = 10

    fun buildCountParagraphsJs(): String = """
        (function() {
            var ps = document.querySelectorAll('p');
            var seen = {};
            var count = 0;
            for (var i = 0; i < ps.length; i++) {
                var txt = (ps[i].innerText || ps[i].textContent || '').replace(/[^\d]/g, '');
                var matches = txt.match(/010\d{8}/g);
                if (matches) {
                    for (var j = 0; j < matches.length; j++) {
                        if (!seen[matches[j]]) {
                            seen[matches[j]] = true;
                            count++;
                        }
                    }
                }
            }
            return JSON.stringify({
                paragraphs: ps.length,
                detected: count
            });
        })();
    """.trimIndent()

    fun buildBatch28ScrollJs(): String = """
        (function() {
            if (window.__vipBatchRunning) return;
            window.__vipBatchRunning = true;
            window.__vipStopRequested = false;

            var bridge = window.VipExtractorBridge;
            var collected = new Map();
            var stagnantLimit = $STAGNANT_SCROLL_LIMIT;
            var batchSize = $BATCH_SIZE;
            var stagnant = 0;
            var scrollCount = 0;

            function sleep(ms) {
                return new Promise(function(resolve) { setTimeout(resolve, ms); });
            }

            function collectParagraphs() {
                var added = 0;
                var ps = document.querySelectorAll('p');
                for (var i = 0; i < ps.length; i++) {
                    var p = ps[i];
                    var rawText = (p.innerText || p.textContent || '');
                    var compact = rawText.replace(/[-.\s\u200B-\u200F\u202A-\u202E\uFEFF\u00AD]/g, '');
                    var matches = compact.match(/010\d{8}/g);
                    if (matches && matches.length > 0) {
                        var key = matches.join(',');
                        if (!collected.has(key)) {
                            collected.set(key, '<p>' + rawText + '</p>');
                            added++;
                        }
                    }
                }
                return { added: added, paragraphs: ps.length };
            }

            function __scrollOverNumbersUpward() {
                var listContainer = null;
                var allEls = document.querySelectorAll('*');
                for (var i = 0; i < allEls.length; i++) {
                    var el = allEls[i];
                    if (el.scrollHeight > el.clientHeight + 40 && el.querySelectorAll('p').length >= 3) {
                        listContainer = el;
                        break;
                    }
                }
                var stepPx = Math.max(window.innerHeight * 0.78, 460);
                if (listContainer) {
                    var nextTop = listContainer.scrollTop + stepPx;
                    listContainer.scrollTop = nextTop;
                }
                window.scrollBy(0, stepPx);
            }

            async function waitBatchSettle(prevCount) {
                for (var t = 0; t < 10; t++) {
                    if (window.__vipStopRequested) return;
                    await sleep(320);
                    collectParagraphs();
                    if (collected.size >= prevCount + batchSize) return;
                }
            }

            (async function run() {
                try {
                    collectParagraphs();
                    var batch = 1;
                    while (!window.__vipStopRequested && stagnant < stagnantLimit) {
                        scrollCount++;
                        var before = collected.size;
                        __scrollOverNumbersUpward();
                        await waitBatchSettle(before);
                        var stats = collectParagraphs();
                        if (collected.size > before) {
                            stagnant = 0;
                            batch = Math.max(1, Math.floor(collected.size / batchSize) + 1);
                        } else {
                            stagnant++;
                        }
                        if (bridge && bridge.onProgress) {
                            bridge.onProgress(
                                batch,
                                scrollCount,
                                stagnant,
                                collected.size,
                                'الدفعة ' + batch + ' • سحبة ' + scrollCount + ' (ثبات ' + stagnant + '/' + stagnantLimit + ') • تم رصد ' + collected.size + ' رقم حتى الآن'
                            );
                        }
                        if (scrollCount >= 220) break;
                    }
                    collectParagraphs();
                    var htmlChunks = Array.from(collected.values()).join('\n');
                    var reason = window.__vipStopRequested
                        ? 'تم إيقاف السحب يدويًا'
                        : 'اكتمل السحب وتوقف بعد ثبات ' + stagnantLimit + ' سحبات متتالية';
                    if (bridge && bridge.onFinished) {
                        bridge.onFinished(htmlChunks, collected.size, reason);
                    }
                } catch (err) {
                    if (bridge && bridge.onError) {
                        bridge.onError(String(err));
                    }
                } finally {
                    window.__vipBatchRunning = false;
                }
            })();
        })();
    """.trimIndent()

    fun buildStopJs(): String = """
        (function() {
            window.__vipStopRequested = true;
        })();
    """.trimIndent()
}
