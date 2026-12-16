package com.example.vip

enum class ExtractionMode(
    val arabicTitle: String,
    val badge: String,
) {
    BATCH28_UPWARD_SCROLL(
        arabicTitle = "بدء الفرز الفوري",
        badge = "دفعات ٢٨",
    ),
}

object VipBatchScrollScript {
    const val BATCH_SIZE = 28
    const val STAGNANT_SCROLL_LIMIT = 10
    const val PRE_SCROLL_DELAY_MS = 3_000L

    fun buildCountParagraphsJs(): String = """
        (function() {
            var ps = document.querySelectorAll('p');
            var seen = Object.create(null);
            var count = 0;
            var re = /(?:^|[^\d])(010(?:[-.\s\u00A0]*\d){8})(?=[^\d]|$)/g;
            for (var i = 0; i < ps.length; i++) {
                var raw = (ps[i].textContent || ps[i].innerText || '')
                    .replace(/[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF\u00AD]/g, '');
                re.lastIndex = 0;
                var m;
                while ((m = re.exec(raw)) !== null) {
                    var num = m[1].replace(/[-.\s\u00A0]/g, '');
                    if (num.length === 11 && !seen[num]) {
                        seen[num] = true;
                        count++;
                    }
                }
            }
            return JSON.stringify({
                paragraphs: ps.length,
                detected: count
            });
        })();
    """.trimIndent()

    fun buildBatch28ScrollJs(
        targetCount: Long? = null,
        liteMode: Boolean = false,
        preScrollDelayMs: Long = PRE_SCROLL_DELAY_MS,
    ): String {
        val normalizedTarget = targetCount?.takeIf { it > 0L } ?: 0L
        val normalizedPreDelay = preScrollDelayMs.coerceAtLeast(0L)
        val liteFlag = if (liteMode) "true" else "false"
        return """
        (function() {
            if (window.__vipBatchRunning) return;
            window.__vipBatchRunning = true;
            window.__vipStopRequested = false;
            window.__vipTargetCount = $normalizedTarget;
            var preScrollDelayMs = $normalizedPreDelay;
            var isLiteMode = $liteFlag;
            if (typeof window.__vipInFlightRequests !== 'number') {
                window.__vipInFlightRequests = 0;
            }

            var bridge = window.VipExtractorBridge;
            var collectedChunks = new Map();
            var uniqueNumbers = new Set();
            var stagnantLimit = $STAGNANT_SCROLL_LIMIT;
            var batchSize = $BATCH_SIZE;
            var stagnant = 0;
            var scrollCount = 0;
            var lastParagraphCount = 0;
            var observer = null;
            var mutationScanTimer = null;
            var wakeResolver = null;
            var cachedScrollTarget = null;
            var watchedParagraphs = [];
            var isVirtualizedList = false;
            var rollingLatencyMs = 28;
            var lastSpeedLabel = isLiteMode ? 'وضع خفيف فائق' : 'توربو';

            function computeAdaptiveThrottleMs() {
                if (isLiteMode) {
                    if (rollingLatencyMs <= 45) return 2;
                    return 4;
                }
                if (rollingLatencyMs <= 32) return 4;
                if (rollingLatencyMs <= 95) return 6;
                return 10;
            }

            function updateSpeedMetrics(sampleMs, gainedCount) {
                var clamped = Math.max(4, Math.min(450, sampleMs));
                if (gainedCount > 0) {
                    rollingLatencyMs = Math.round(rollingLatencyMs * 0.65 + clamped * 0.35);
                } else {
                    rollingLatencyMs = Math.round(rollingLatencyMs * 0.78 + Math.min(clamped, 180) * 0.22);
                }
                if (hasActiveNetworkOrLoader()) {
                    lastSpeedLabel = 'انتظار الشبكة';
                } else if (rollingLatencyMs <= 35) {
                    lastSpeedLabel = 'توربو فائق';
                } else if (rollingLatencyMs <= 105) {
                    lastSpeedLabel = 'تكيّفي سريع';
                } else {
                    lastSpeedLabel = 'تكيّفي دقيق';
                }
            }

            function wakeWaiter() {
                if (wakeResolver) {
                    var r = wakeResolver;
                    wakeResolver = null;
                    r();
                }
            }

            // Idempotent network in-flight tracker (fetch + XHR) so we never wait blindly when no API call is running
            if (!window.__vipNetHooked) {
                window.__vipNetHooked = true;
                try {
                    if (typeof window.fetch === 'function') {
                        window.__vipOrigFetch = window.fetch;
                        window.fetch = function() {
                            window.__vipInFlightRequests++;
                            return window.__vipOrigFetch.apply(this, arguments).then(
                                function(res) {
                                    window.__vipInFlightRequests = Math.max(0, window.__vipInFlightRequests - 1);
                                    if (window.__vipInFlightRequests === 0) setTimeout(wakeWaiter, 12);
                                    return res;
                                },
                                function(err) {
                                    window.__vipInFlightRequests = Math.max(0, window.__vipInFlightRequests - 1);
                                    if (window.__vipInFlightRequests === 0) setTimeout(wakeWaiter, 12);
                                    throw err;
                                }
                            );
                        };
                    }
                } catch (e) {}
                try {
                    window.__vipOrigXhrSend = XMLHttpRequest.prototype.send;
                    XMLHttpRequest.prototype.send = function() {
                        if (!this.__vipTracked) {
                            this.__vipTracked = true;
                            window.__vipInFlightRequests++;
                            var done = false;
                            var onEnd = function() {
                                if (done) return;
                                done = true;
                                window.__vipInFlightRequests = Math.max(0, window.__vipInFlightRequests - 1);
                                if (window.__vipInFlightRequests === 0) setTimeout(wakeWaiter, 12);
                            };
                            this.addEventListener('loadend', onEnd, { once: true });
                            this.addEventListener('abort', onEnd, { once: true });
                            this.addEventListener('error', onEnd, { once: true });
                        }
                        return window.__vipOrigXhrSend.apply(this, arguments);
                    };
                } catch (e) {}
            }

            window.__vipUnhookNetwork = function() {
                try {
                    if (window.__vipOrigFetch) {
                        window.fetch = window.__vipOrigFetch;
                        window.__vipOrigFetch = null;
                    }
                } catch (e) {}
                try {
                    if (window.__vipOrigXhrSend) {
                        XMLHttpRequest.prototype.send = window.__vipOrigXhrSend;
                        window.__vipOrigXhrSend = null;
                    }
                } catch (e) {}
                window.__vipInFlightRequests = 0;
                window.__vipNetHooked = false;
            };

            function injectFastStyle() {
                try {
                    if (!document.getElementById('__vip_fast_scroll_style')) {
                        var host = document.head || document.documentElement;
                        if (host) {
                            var fastStyle = document.createElement('style');
                            fastStyle.id = '__vip_fast_scroll_style';
                            fastStyle.textContent = isLiteMode
                                ? 'html, body, * { scroll-behavior: auto !important; animation-duration: 0.001s !important; transition-duration: 0.001s !important; box-shadow: none !important; text-shadow: none !important; filter: none !important; backdrop-filter: none !important; background-image: none !important; } img, svg, video, picture { visibility: hidden !important; }'
                                : 'html, body, * { scroll-behavior: auto !important; animation-duration: 0.001s !important; transition-duration: 0.001s !important; }';
                            host.appendChild(fastStyle);
                        }
                    }
                } catch (e) {}
            }
            injectFastStyle();

            function hasReachedTarget() {
                var t = Number(window.__vipTargetCount || 0);
                return t > 0 && uniqueNumbers.size >= t;
            }

            window.__vipSetTargetCount = function(val) {
                var n = Number(val || 0);
                window.__vipTargetCount = (n > 0 ? n : 0);
                if (hasReachedTarget()) {
                    wakeWaiter();
                }
            };

            function sleepOrWake(ms) {
                if (window.__vipStopRequested || hasReachedTarget()) {
                    return Promise.resolve();
                }
                return new Promise(function(resolve) {
                    var done = false;
                    var timer = setTimeout(finish, ms);
                    function finish() {
                        if (done) return;
                        done = true;
                        clearTimeout(timer);
                        if (wakeResolver === finish) {
                            wakeResolver = null;
                        }
                        resolve();
                    }
                    wakeResolver = finish;
                });
            }

            function stripInvisible(str) {
                return (str || '').replace(/[\u200B-\u200F\u202A-\u202E\u2066-\u2069\uFEFF\u00AD]/g, '');
            }

            var NUM_RE = /(?:^|[^\d])(010(?:[-.\s\u00A0]*\d){8})(?=[^\d]|$)/g;

            function extractNumbersFromText(raw) {
                if (!raw || (raw.indexOf('010') === -1 && raw.indexOf('01') === -1)) return [];
                var clean = stripInvisible(raw);
                NUM_RE.lastIndex = 0;
                var nums = [];
                var m;
                while ((m = NUM_RE.exec(clean)) !== null) {
                    var digits = m[1].replace(/[-.\s\u00A0]/g, '');
                    if (digits.length === 11) {
                        nums.push(digits);
                    }
                }
                return nums;
            }

            function sanitizeParagraphHtml(p) {
                var html = (p.innerHTML || '');
                if (!html) {
                    var txt = (p.textContent || '').replace(/</g, '&lt;').replace(/>/g, '&gt;');
                    return '<p>' + txt + '</p>';
                }
                if (html.indexOf('<') === -1) {
                    return '<p>' + html + '</p>';
                }
                var plain = html
                    .replace(/<svg\b[\s\S]*?<\/svg>/gi, '')
                    .replace(/<!--[\s\S]*?-->/g, '')
                    .replace(/<br\s*\/?>/gi, ' ')
                    .replace(/<[^>]+>/g, '')
                    .replace(/</g, '&lt;')
                    .replace(/>/g, '&gt;');
                return '<p>' + plain + '</p>';
            }

            function detectVirtualized() {
                if (isVirtualizedList) return true;
                if (document.querySelector('cdk-virtual-scroll-viewport, [class*="virtual"], [data-virtual]')) {
                    isVirtualizedList = true;
                    return true;
                }
                for (var i = 0; i < watchedParagraphs.length; i++) {
                    if (!watchedParagraphs[i].isConnected) {
                        isVirtualizedList = true;
                        return true;
                    }
                }
                return false;
            }

            function collectParagraphs(forceAll) {
                var addedUnique = 0;
                var ps = document.getElementsByTagName('p');
                if (lastParagraphCount > 0 && ps.length + 8 < lastParagraphCount) {
                    isVirtualizedList = true;
                }
                lastParagraphCount = ps.length;
                for (var i = 0; i < ps.length; i++) {
                    var p = ps[i];
                    var raw = p.textContent || '';
                    if (!forceAll && p.__vipScannedLen === raw.length) {
                        continue;
                    }
                    p.__vipScannedLen = raw.length;
                    var nums = extractNumbersFromText(raw);
                    if (nums.length > 0) {
                        if (watchedParagraphs.length < 24 && !p.__vipWatched) {
                            p.__vipWatched = true;
                            watchedParagraphs.push(p);
                        }
                        var chunkKey = nums.join(',');
                        if (!collectedChunks.has(chunkKey)) {
                            collectedChunks.set(chunkKey, sanitizeParagraphHtml(p));
                        }
                        for (var j = 0; j < nums.length; j++) {
                            if (!uniqueNumbers.has(nums[j])) {
                                uniqueNumbers.add(nums[j]);
                                addedUnique++;
                            }
                        }
                    }
                }
                if (addedUnique > 0) {
                    wakeWaiter();
                }
                return { added: addedUnique, paragraphs: ps.length, total: uniqueNumbers.size };
            }

            function scheduleMutationCollect() {
                if (mutationScanTimer !== null) return;
                mutationScanTimer = setTimeout(function() {
                    mutationScanTimer = null;
                    collectParagraphs(false);
                }, computeAdaptiveThrottleMs());
            }

            function findScrollableTargets() {
                var targets = [];
                var seen = new Set();
                if (cachedScrollTarget && document.contains(cachedScrollTarget) &&
                    cachedScrollTarget.scrollHeight > cachedScrollTarget.clientHeight + 16) {
                    targets.push(cachedScrollTarget);
                    seen.add(cachedScrollTarget);
                } else {
                    var ps = document.getElementsByTagName('p');
                    for (var i = 0; i < ps.length; i++) {
                        if (extractNumbersFromText(ps[i].textContent || '').length === 0) continue;
                        var cur = ps[i].parentElement;
                        while (cur && cur !== document.documentElement) {
                            if (!seen.has(cur)) {
                                seen.add(cur);
                                var cs = window.getComputedStyle(cur);
                                var ov = cs ? (cs.overflowY || cs.overflow || '') : '';
                                if ((ov === 'auto' || ov === 'scroll' || ov === 'overlay') &&
                                    cur.scrollHeight > cur.clientHeight + 16) {
                                    targets.push(cur);
                                    if (!cachedScrollTarget) cachedScrollTarget = cur;
                                }
                            }
                            cur = cur.parentElement;
                        }
                        if (targets.length > 0) break;
                    }
                    if (targets.length === 0) {
                        var all = document.querySelectorAll('div, section, main, ul, [class*="scroll"], [class*="list"]');
                        var best = null;
                        var bestCount = 0;
                        for (var k = 0; k < all.length; k++) {
                            var el = all[k];
                            if (el.scrollHeight > el.clientHeight + 24) {
                                var pCount = el.getElementsByTagName('p').length;
                                if (pCount >= 2 && (!best || pCount <= bestCount)) {
                                    best = el;
                                    bestCount = pCount;
                                }
                            }
                        }
                        if (best) {
                            targets.push(best);
                            cachedScrollTarget = best;
                        }
                    }
                }
                var docEl = document.scrollingElement || document.documentElement;
                if (docEl && !seen.has(docEl)) {
                    targets.push(docEl);
                }
                return targets;
            }

            function isNearBottom(el) {
                if (!el) return false;
                return (el.scrollTop + el.clientHeight) >= (el.scrollHeight - 64);
            }

            function hasActiveLoader() {
                return document.querySelector('.spinner, .loader, [class*="spinner"], [class*="loader"], [role="progressbar"], [aria-busy="true"]') !== null;
            }

            function hasActiveNetworkOrLoader() {
                return (window.__vipInFlightRequests > 0) || hasActiveLoader();
            }

            function clickLoadMoreIfPresent() {
                if (hasActiveNetworkOrLoader()) return false;
                var btns = document.querySelectorAll('button, a[role="button"]');
                for (var i = 0; i < btns.length; i++) {
                    var b = btns[i];
                    if (b.disabled || b.offsetParent === null) continue;
                    var t = (b.textContent || '').trim().toLowerCase();
                    if (t === 'load more' || t === 'show more' || t.indexOf('عرض المزيد') !== -1 || t.indexOf('المزيد') !== -1) {
                        if (t.length <= 24) {
                            b.click();
                            return true;
                        }
                    }
                }
                return false;
            }

            function __scrollOverNumbersUpward() {
                var targets = findScrollableTargets();
                var vh = Math.max(window.innerHeight || 640, 480);
                var stepPx = Math.max(Math.round(vh * 0.92), 580);
                var allowDirectJump = (scrollCount >= 2) && !detectVirtualized();
                var moved = false;

                for (var i = 0; i < targets.length; i++) {
                    var el = targets[i];
                    var prevTop = el.scrollTop;
                    var maxTop = Math.max(0, el.scrollHeight - el.clientHeight);
                    if (maxTop > 0) {
                        if (prevTop >= maxTop - 12) {
                            el.scrollTop = Math.max(0, maxTop - 96);
                            el.scrollTop = maxTop;
                        } else if (allowDirectJump) {
                            el.scrollTop = maxTop;
                        } else {
                            el.scrollTop = Math.min(maxTop, prevTop + stepPx);
                        }
                        if (Math.abs(el.scrollTop - prevTop) > 2) moved = true;
                        try { el.dispatchEvent(new Event('scroll', { bubbles: true })); } catch (e) {}
                    }
                }

                var winPrevY = window.scrollY || window.pageYOffset || 0;
                if (allowDirectJump) {
                    var docMax = Math.max(
                        document.body ? document.body.scrollHeight : 0,
                        document.documentElement ? document.documentElement.scrollHeight : 0
                    );
                    window.scrollTo(0, docMax);
                } else {
                    window.scrollBy(0, stepPx);
                }
                var winNewY = window.scrollY || window.pageYOffset || 0;
                if (Math.abs(winNewY - winPrevY) > 2) moved = true;

                try {
                    window.dispatchEvent(new Event('scroll'));
                    document.dispatchEvent(new Event('scroll'));
                } catch (e) {}

                if (!moved || targets.some(isNearBottom)) {
                    clickLoadMoreIfPresent();
                }
                return { targets: targets, moved: moved };
            }

            async function waitBeforeScrollDelay(totalMs) {
                if (totalMs <= 0) return;
                var startedAt = Date.now();
                var lastSec = -1;
                while (!window.__vipStopRequested) {
                    var elapsed = Date.now() - startedAt;
                    var remaining = totalMs - elapsed;
                    if (remaining <= 0) break;
                    var remSec = Math.ceil(remaining / 1000);
                    if (remSec !== lastSec && bridge && bridge.onProgress) {
                        lastSec = remSec;
                        bridge.onProgress(
                            1,
                            0,
                            0,
                            uniqueNumbers.size,
                            document.getElementsByTagName('p').length,
                            'جاري تجهيز الصفحة قبل السحب (' + remSec + ' ث)…'
                        );
                    }
                    await new Promise(function(resolve) {
                        var done = false;
                        var timer = setTimeout(finish, Math.min(200, remaining));
                        var prevWake = wakeResolver;
                        function finish() {
                            if (done) return;
                            done = true;
                            clearTimeout(timer);
                            if (wakeResolver === finish) {
                                wakeResolver = prevWake || null;
                            }
                            resolve();
                        }
                        wakeResolver = finish;
                    });
                }
            }

            async function waitForInitialNumbers() {
                for (var attempt = 0; attempt < 300; attempt++) {
                    if (window.__vipStopRequested || hasReachedTarget()) return;
                    injectFastStyle();
                    collectParagraphs(false);
                    if (uniqueNumbers.size > 0 || hasReachedTarget()) return;
                    if (attempt === 0 || attempt === 3 || attempt === 10 || attempt === 22 || attempt === 40) {
                        __scrollOverNumbersUpward();
                    }
                    if (attempt % 15 === 0 && bridge && bridge.onProgress) {
                        bridge.onProgress(
                            1,
                            0,
                            0,
                            0,
                            lastParagraphCount,
                            'جاري التمرير وتهيئة القائمة…'
                        );
                    }
                    await sleepOrWake(30);
                }
            }

            async function waitBatchSettle(prevUniqueCount, scrollInfo) {
                var startedAt = Date.now();
                var atBottom = scrollInfo.targets.some(isNearBottom);
                if (!atBottom && scrollInfo.moved && !hasActiveNetworkOrLoader()) {
                    var fastGapMs = rollingLatencyMs <= 35 ? 4 : 7;
                    await sleepOrWake(fastGapMs);
                    collectParagraphs(false);
                    updateSpeedMetrics(Date.now() - startedAt, uniqueNumbers.size - prevUniqueCount);
                    return;
                }

                var hasGoal = Number(window.__vipTargetCount || 0) > 0;
                var nearTarget = hasNearTargetTolerance();
                var adaptiveCeiling = Math.max(48, Math.min(260, Math.round(rollingLatencyMs * 2.2) + stagnant * 16));
                var maxWaitMs = hasActiveNetworkOrLoader()
                    ? 960
                    : (nearTarget && stagnant >= 1
                        ? 48
                        : (hasGoal
                            ? adaptiveCeiling
                            : (stagnant >= 2 ? 40 : Math.min(130, adaptiveCeiling))));
                var gainIdleWindowMs = rollingLatencyMs <= 40 ? 12 : 20;
                var pollStepMs = rollingLatencyMs <= 40 ? 10 : 16;
                var deadline = Date.now() + maxWaitMs;
                var lastGainSeenAt = 0;

                while (!window.__vipStopRequested && !hasReachedTarget()) {
                    var remaining = deadline - Date.now();
                    if (remaining <= 0) break;
                    await sleepOrWake(Math.min(pollStepMs, remaining));
                    collectParagraphs(false);
                    if (hasReachedTarget() || window.__vipStopRequested) {
                        updateSpeedMetrics(Date.now() - startedAt, uniqueNumbers.size - prevUniqueCount);
                        return;
                    }

                    var gained = uniqueNumbers.size - prevUniqueCount;
                    if (gained >= batchSize) {
                        updateSpeedMetrics(Date.now() - startedAt, gained);
                        return;
                    }
                    if (gained > 0) {
                        if (lastGainSeenAt === 0) {
                            lastGainSeenAt = Date.now();
                        } else if ((Date.now() - lastGainSeenAt) >= gainIdleWindowMs && !hasActiveNetworkOrLoader()) {
                            updateSpeedMetrics(Date.now() - startedAt, gained);
                            return;
                        }
                    } else if (hasActiveNetworkOrLoader() && remaining < 80) {
                        deadline = Math.min(deadline + 300, Date.now() + 720);
                    }
                }
                updateSpeedMetrics(Date.now() - startedAt, uniqueNumbers.size - prevUniqueCount);
            }

            function reportProgress(batch) {
                if (window.__vipStopRequested) return;
                if (bridge && bridge.onProgress) {
                    var activeTarget = Number(window.__vipTargetCount || 0);
                    var speedSuffix = ' • ' + lastSpeedLabel + ' (' + rollingLatencyMs + 'ms)';
                    var statusMsg = activeTarget > 0
                        ? ('تم رصد ' + uniqueNumbers.size + ' / ' + activeTarget + speedSuffix)
                        : ('تم رصد ' + uniqueNumbers.size + ' • ثبات ' + stagnant + '/' + stagnantLimit + speedSuffix);
                    bridge.onProgress(
                        batch,
                        scrollCount,
                        stagnant,
                        uniqueNumbers.size,
                        lastParagraphCount,
                        statusMsg
                    );
                }
            }

            var finishedEmitted = false;
            function finishOnce(reason) {
                if (finishedEmitted) return;
                finishedEmitted = true;
                if (mutationScanTimer !== null) {
                    clearTimeout(mutationScanTimer);
                    mutationScanTimer = null;
                }
                if (observer) {
                    try { observer.disconnect(); } catch (e) {}
                }
                window.__vipSetTargetCount = null;
                window.__vipForceStopNow = null;
                window.__vipBatchRunning = false;
                if (typeof window.__vipUnhookNetwork === 'function') {
                    window.__vipUnhookNetwork();
                }
                var fastStyleNode = document.getElementById('__vip_fast_scroll_style');
                if (fastStyleNode && isLiteMode) {
                    try { fastStyleNode.remove(); } catch (e) {}
                }
                collectParagraphs(true);
                var htmlChunks = Array.from(collectedChunks.values()).join('\n');
                if (bridge && bridge.onFinished) {
                    bridge.onFinished(htmlChunks, uniqueNumbers.size, reason);
                }
            }

            function buildSuccessOrStopReason(stoppedManually) {
                var activeTarget = Number(window.__vipTargetCount || 0);
                if (hasReachedTarget()) {
                    return 'نجح الاستخراج: اكتمل الوصول لعدد العداد (' + uniqueNumbers.size + '/' + activeTarget + ' رقمًا)';
                }
                if (hasNearTargetTolerance()) {
                    var diff = activeTarget - uniqueNumbers.size;
                    return 'نجح الاستخراج: تم رصد ' + uniqueNumbers.size + ' من ' + activeTarget + ' رقمًا في العداد (بفارق ' + diff + ')';
                }
                if (stoppedManually) {
                    return 'تم إيقاف الاستخراج فورًا';
                }
                if (uniqueNumbers.size === 0) {
                    return 'لم يتم العثور على أرقام 010xxxxxxxx بعد اكتمال التحميل';
                }
                return 'اكتمل السحب وتوقف بعد ثبات ' + stagnantLimit + ' سحبات متتالية';
            }

            window.__vipForceStopNow = function() {
                window.__vipStopRequested = true;
                wakeWaiter();
                finishOnce(buildSuccessOrStopReason(true));
            };

            function hasTargetGoal() {
                return Number(window.__vipTargetCount || 0) > 0;
            }

            function hasNearTargetTolerance() {
                var t = Number(window.__vipTargetCount || 0);
                return t > 0 && uniqueNumbers.size > 0 && uniqueNumbers.size >= (t - 2);
            }

            (async function run() {
                try {
                    for (var w = 0; w < 50 && !document.body && !window.__vipStopRequested; w++) {
                        await sleepOrWake(16);
                    }
                    if (window.__vipStopRequested) {
                        finishOnce(buildSuccessOrStopReason(true));
                        return;
                    }
                    injectFastStyle();
                    if (typeof MutationObserver !== 'undefined' && document.body) {
                        observer = new MutationObserver(scheduleMutationCollect);
                        observer.observe(document.body, { childList: true, subtree: true });
                    }

                    await waitBeforeScrollDelay(preScrollDelayMs);
                    if (window.__vipStopRequested) {
                        finishOnce(buildSuccessOrStopReason(true));
                        return;
                    }
                    __scrollOverNumbersUpward();
                    await waitForInitialNumbers();
                    if (window.__vipStopRequested) {
                        finishOnce(buildSuccessOrStopReason(true));
                        return;
                    }
                    collectParagraphs(false);
                    var batch = Math.max(1, Math.floor(uniqueNumbers.size / batchSize) + 1);
                    reportProgress(batch);

                    while (!window.__vipStopRequested && !hasReachedTarget() && (hasTargetGoal() || stagnant < stagnantLimit)) {
                        scrollCount++;
                        var before = uniqueNumbers.size;
                        var scrollInfo = __scrollOverNumbersUpward();
                        await waitBatchSettle(before, scrollInfo);
                        if (window.__vipStopRequested) break;
                        collectParagraphs(false);

                        if (hasReachedTarget()) {
                            batch = Math.max(1, Math.floor(uniqueNumbers.size / batchSize) + 1);
                            reportProgress(batch);
                            break;
                        }

                        if (uniqueNumbers.size > before) {
                            stagnant = 0;
                            batch = Math.max(1, Math.floor(uniqueNumbers.size / batchSize) + 1);
                        } else {
                            stagnant++;
                        }
                        if (hasTargetGoal() || stagnant > 0 || scrollCount % 2 === 1 || uniqueNumbers.size - before >= batchSize) {
                            reportProgress(batch);
                        }
                        if (hasNearTargetTolerance() && stagnant >= 2 && !hasActiveNetworkOrLoader()) {
                            break;
                        }
                        if (scrollCount >= 5000) break;
                    }

                    finishOnce(buildSuccessOrStopReason(window.__vipStopRequested));
                } catch (err) {
                    if (mutationScanTimer !== null) {
                        clearTimeout(mutationScanTimer);
                        mutationScanTimer = null;
                    }
                    if (observer) {
                        try { observer.disconnect(); } catch (e) {}
                    }
                    window.__vipSetTargetCount = null;
                    window.__vipForceStopNow = null;
                    window.__vipBatchRunning = false;
                    if (!finishedEmitted && bridge && bridge.onError) {
                        bridge.onError(String(err));
                    }
                }
            })();
        })();
    """.trimIndent()
    }

    fun buildUpdateTargetCountJs(targetCount: Long?): String {
        val normalized = targetCount?.takeIf { it > 0L } ?: 0L
        return """
            (function() {
                window.__vipTargetCount = $normalized;
                if (typeof window.__vipSetTargetCount === 'function') {
                    window.__vipSetTargetCount($normalized);
                }
            })();
        """.trimIndent()
    }

    fun buildStopJs(): String = """
        (function() {
            window.__vipStopRequested = true;
            var res = "stopped_idle";
            if (typeof window.__vipForceStopNow === 'function') {
                window.__vipForceStopNow();
                res = "stopped_running";
            }
            if (typeof window.__vipUnhookNetwork === 'function') {
                window.__vipUnhookNetwork();
            }
            return res;
        })();
    """.trimIndent()
}
