package com.example.data

import com.example.data.local.MonitorSnapshotDao
import com.example.data.local.MonitorSnapshotEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.buildZeroBaselineSnapshot
import com.example.data.local.isZeroBaselineAnchor
import com.example.model.ChangeDirection
import com.example.model.CounterStats
import com.example.model.MonitorPreferences
import com.example.model.MonitorTarget
import kotlin.math.abs

internal object MonitorChainAnalytics {

    suspend fun recalculateCounterChainAndStats(
        snapshotDao: MonitorSnapshotDao,
        settingsStore: SettingsDataStore,
        counterKey: String,
        currentStats: CounterStats,
        deletedTimestampMs: Long?,
    ) {
        val remaining = snapshotDao.getAllByCounterKeyAscOnce(counterKey)
        if (remaining.isEmpty()) {
            settingsStore.resetStats(counterKey)
            return
        }

        var prevValidCount: Long? = null
        var minObserved: Long? = null
        var maxObserved: Long? = null
        var increaseCount = 0
        var decreaseCount = 0
        var lastChangedMs: Long? = null
        var lastSuddenIncreaseMs: Long? = null
        var lastValidSnap: MonitorSnapshotEntity? = null
        var prevWasZero = false
        val toUpdate = mutableListOf<MonitorSnapshotEntity>()

        for (snap in remaining) {
            if (snap.direction == ChangeDirection.ERROR ||
                snap.currentCount == null ||
                snap.currentCount < MonitorTarget.MIN_VALID_COUNT
            ) {
                val isLegacyInvalidLow = snap.currentCount != null && snap.currentCount < MonitorTarget.MIN_VALID_COUNT
                if (isZeroReadingSnapshot(snap)) {
                    prevWasZero = true
                }
                if (isLegacyInvalidLow || snap.previousCount != prevValidCount) {
                    val invalidVal = snap.currentCount
                    val invalidMsg = if (invalidVal != null && invalidVal > 0L) {
                        "قراءة غير صالحة ($invalidVal) — أقل من ${MonitorTarget.MIN_VALID_COUNT}"
                    } else {
                        "قراءة غير صالحة (0)"
                    }
                    toUpdate += snap.copy(
                        previousCount = prevValidCount,
                        currentCount = null,
                        delta = 0L,
                        direction = ChangeDirection.ERROR,
                        errorMessage = snap.errorMessage ?: if (isLegacyInvalidLow) invalidMsg else null,
                    )
                }
            } else {
                val cur = snap.currentCount
                val newPrev = prevValidCount
                val newDir = when {
                    newPrev == null -> ChangeDirection.BASELINE
                    cur > newPrev -> ChangeDirection.INCREASED
                    cur < newPrev -> ChangeDirection.DECREASED
                    else -> ChangeDirection.UNCHANGED
                }
                val newDelta = if (newPrev != null) cur - newPrev else 0L
                val updated = if (
                    newPrev != snap.previousCount ||
                    newDelta != snap.delta ||
                    newDir != snap.direction
                ) {
                    val copy = snap.copy(
                        previousCount = newPrev,
                        delta = newDelta,
                        direction = newDir,
                    )
                    toUpdate += copy
                    copy
                } else {
                    snap
                }

                prevValidCount = cur
                if (minObserved == null || cur < minObserved) minObserved = cur
                if (maxObserved == null || cur > maxObserved) maxObserved = cur
                if (newDir == ChangeDirection.INCREASED) increaseCount++
                if (newDir == ChangeDirection.DECREASED) decreaseCount++
                if (newDir != ChangeDirection.UNCHANGED) {
                    lastChangedMs = updated.timestampMs
                }
                if (!prevWasZero &&
                    newDir == ChangeDirection.INCREASED &&
                    newPrev != null &&
                    newPrev >= MonitorTarget.MIN_VALID_COUNT &&
                    newDelta >= MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong()
                ) {
                    lastSuddenIncreaseMs = updated.timestampMs
                }
                prevWasZero = false
                lastValidSnap = updated
            }
        }

        if (toUpdate.isNotEmpty()) {
            snapshotDao.updateSnapshots(toUpdate)
        }

        val latestAny = remaining.last()
        val rebuiltStats = if (lastValidSnap == null) {
            CounterStats(
                lastKnownCount = null,
                previousCount = null,
                lastDelta = 0L,
                lastDirection = ChangeDirection.ERROR,
                lastRawText = latestAny.rawCounterText,
                lastExtractionSource = latestAny.extractionSource,
                lastCheckTimestampMs = latestAny.timestampMs,
                lastChangedTimestampMs = null,
                lastSuddenIncreaseTimestampMs = null,
                lastAlertTimestampMs = currentStats.lastAlertTimestampMs,
                lastErrorMessage = latestAny.errorMessage,
                totalChecksCount = remaining.size,
                increaseAlertsCount = 0,
                decreaseEventsCount = 0,
                minObservedCount = null,
                maxObservedCount = null,
            )
        } else {
            val hadLaterUnchangedCheck = deletedTimestampMs != null &&
                currentStats.lastCheckTimestampMs != null &&
                currentStats.lastCheckTimestampMs > latestAny.timestampMs &&
                deletedTimestampMs < currentStats.lastCheckTimestampMs &&
                lastValidSnap.currentCount == currentStats.lastKnownCount

            val resolvedLastCheckMs = if (hadLaterUnchangedCheck) {
                currentStats.lastCheckTimestampMs
            } else {
                latestAny.timestampMs
            }

            val resolvedError = if (latestAny.direction == ChangeDirection.ERROR && !hadLaterUnchangedCheck) {
                latestAny.errorMessage
            } else {
                null
            }

            val resolvedDirection = if (latestAny.direction == ChangeDirection.ERROR && !hadLaterUnchangedCheck) {
                ChangeDirection.ERROR
            } else {
                lastValidSnap.direction
            }

            CounterStats(
                lastKnownCount = lastValidSnap.currentCount,
                previousCount = lastValidSnap.previousCount,
                lastDelta = lastValidSnap.delta,
                lastDirection = resolvedDirection,
                lastRawText = lastValidSnap.rawCounterText,
                lastExtractionSource = lastValidSnap.extractionSource,
                lastCheckTimestampMs = resolvedLastCheckMs,
                lastChangedTimestampMs = lastChangedMs ?: lastValidSnap.timestampMs,
                lastSuddenIncreaseTimestampMs = lastSuddenIncreaseMs,
                lastAlertTimestampMs = currentStats.lastAlertTimestampMs,
                lastErrorMessage = resolvedError,
                totalChecksCount = remaining.size,
                increaseAlertsCount = increaseCount,
                decreaseEventsCount = decreaseCount,
                minObservedCount = minObserved,
                maxObservedCount = maxObserved,
            )
        }

        settingsStore.replaceCounterStats(counterKey, rebuiltStats)
    }

    fun computeActiveCounterMetrics(
        snapshotsAsc: List<MonitorSnapshotEntity>,
        suddenThreshold: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    ): ActiveCounterSnapshotMetrics {
        val safeThreshold = suddenThreshold.coerceAtLeast(1L)
        var unchangedCount = 0
        var errorCount = 0
        var smallIncreasesCount = 0
        var hasSuddenIncrease = false
        var decreasedAfterSudden = 0L
        var firstValidTimestampMs: Long? = null
        var lastCompletedCheckTimestampMs: Long? = null

        val latestRealId = snapshotsAsc
            .asSequence()
            .filterNot { it.isZeroBaselineAnchor() }
            .maxWithOrNull(compareBy<MonitorSnapshotEntity> { it.timestampMs }.thenBy { it.id })
            ?.id

        var prevWasZero = false

        for (snap in snapshotsAsc) {
            if (snap.id != latestRealId && !snap.isZeroBaselineAnchor()) {
                when (snap.direction) {
                    ChangeDirection.UNCHANGED -> unchangedCount++
                    ChangeDirection.ERROR -> errorCount++
                    ChangeDirection.INCREASED -> if (snap.delta in 1L..9L) {
                        smallIncreasesCount++
                    }
                    else -> Unit
                }
            }
            if (snap.direction == ChangeDirection.ERROR ||
                snap.currentCount == null ||
                snap.currentCount < MonitorTarget.MIN_VALID_COUNT
            ) {
                if (isZeroReadingSnapshot(snap)) {
                    prevWasZero = true
                }
                continue
            }
            if (firstValidTimestampMs == null) {
                firstValidTimestampMs = snap.timestampMs
            }
            lastCompletedCheckTimestampMs = snap.timestampMs
            val isSudden = !prevWasZero &&
                snap.direction == ChangeDirection.INCREASED &&
                snap.previousCount != null &&
                snap.previousCount >= MonitorTarget.MIN_VALID_COUNT &&
                snap.delta >= safeThreshold
            val isInitialBaseline = snap.direction == ChangeDirection.BASELINE &&
                snap.previousCount == null
            if (isSudden || (!hasSuddenIncrease && isInitialBaseline)) {
                hasSuddenIncrease = true
                decreasedAfterSudden = 0L
            } else if (hasSuddenIncrease &&
                snap.direction == ChangeDirection.DECREASED &&
                snap.delta < 0L
            ) {
                decreasedAfterSudden += abs(snap.delta)
            }
            prevWasZero = false
        }

        return ActiveCounterSnapshotMetrics(
            decreasedSinceLastSuddenIncrease = if (hasSuddenIncrease) decreasedAfterSudden else null,
            unchangedCount = unchangedCount,
            errorCount = errorCount,
            smallIncreasesCount = smallIncreasesCount,
            firstValidTimestampMs = firstValidTimestampMs,
            lastCompletedCheckTimestampMs = lastCompletedCheckTimestampMs,
        )
    }

    fun isAlertAllowedByCooldown(
        lastAlertTimestampMs: Long?,
        nowMs: Long,
        cooldownSeconds: Int,
    ): Boolean {
        if (cooldownSeconds <= 0 || lastAlertTimestampMs == null) return true
        val cooldownMs = cooldownSeconds.toLong() * 1000L
        return (nowMs - lastAlertTimestampMs) >= cooldownMs
    }

    fun shouldTriggerFlashDrop(
        prefs: MonitorPreferences,
        previousCount: Long?,
        direction: ChangeDirection,
        delta: Long,
        previousReadingWasZero: Boolean = false,
        minAlertDelta: Long = MonitorTarget.INCREASE_ALERT_MIN_DELTA.toLong(),
    ): Boolean {
        if (!prefs.flashDropAlertEnabled || previousCount == null || previousCount < MonitorTarget.MIN_VALID_COUNT) return false
        if (previousReadingWasZero) return false
        if (direction != ChangeDirection.INCREASED) return false
        return delta >= minAlertDelta.coerceAtLeast(1L)
    }

    private val INVALID_LOW_PARENS_REGEX = Regex("""\((\d{1,2})\)""")

    fun isZeroReadingFailure(errorMessage: String?): Boolean {
        if (errorMessage.isNullOrBlank()) return false
        if (errorMessage.contains("(0)") ||
            errorMessage.contains("ZERO_COUNT") ||
            errorMessage.contains("LOW_COUNT:")
        ) {
            return true
        }
        if (errorMessage.contains("قراءة غير صالحة") || errorMessage.contains("أظهر الموقع القيمة")) {
            val match = INVALID_LOW_PARENS_REGEX.find(errorMessage)
            val value = match?.groupValues?.getOrNull(1)?.toLongOrNull()
            if (value != null && value < MonitorTarget.MIN_VALID_COUNT) return true
        }
        return false
    }

    fun isZeroReadingSnapshot(snap: MonitorSnapshotEntity): Boolean {
        if (snap.isZeroBaselineAnchor()) return false
        if (snap.currentCount != null && snap.currentCount < MonitorTarget.MIN_VALID_COUNT) return true
        if (snap.direction == ChangeDirection.ERROR) {
            if (isZeroReadingFailure(snap.errorMessage)) return true
            val raw = snap.rawCounterText.trim()
            if (raw == "0" || raw == "ZERO_COUNT" || raw.startsWith("LOW_COUNT:")) return true
            val parsedRaw = raw.toLongOrNull()
            if (parsedRaw != null && parsedRaw < MonitorTarget.MIN_VALID_COUNT) return true
        }
        return false
    }

    fun findPostZeroReadingTimestamps(snapshots: List<MonitorSnapshotEntity>): Set<Long> {
        if (snapshots.isEmpty()) return emptySet()
        val ordered = snapshots
            .asSequence()
            .filterNot { it.isZeroBaselineAnchor() }
            .sortedWith(compareBy<MonitorSnapshotEntity> { it.timestampMs }.thenBy { it.id })
        val excluded = HashSet<Long>()
        var prevWasZero = false
        for (snap in ordered) {
            if (snap.direction == ChangeDirection.ERROR ||
                snap.currentCount == null ||
                snap.currentCount < MonitorTarget.MIN_VALID_COUNT
            ) {
                if (isZeroReadingSnapshot(snap)) {
                    prevWasZero = true
                }
            } else {
                if (prevWasZero) {
                    excluded.add(snap.timestampMs)
                }
                prevWasZero = false
            }
        }
        return excluded
    }

    internal const val BASELINE_ANCHOR_OFFSET = 10L

    fun injectZeroBaselineAnchorForCounter(
        snapshots: List<MonitorSnapshotEntity>,
        counterKey: String,
        ascending: Boolean,
        projectFirstAsIncrease: Boolean = false,
    ): List<MonitorSnapshotEntity> {
        val realSnapshots = snapshots.filterNot { it.isZeroBaselineAnchor() }
        val earliestAnyTs = realSnapshots.minOfOrNull { it.timestampMs }

        val firstValid = realSnapshots
            .filter {
                it.direction != ChangeDirection.ERROR &&
                    (it.currentCount ?: 0L) >= MonitorTarget.MIN_VALID_COUNT
            }
            .minWithOrNull(compareBy<MonitorSnapshotEntity> { it.timestampMs }.thenBy { it.id })

        val anchorCount = firstValid?.currentCount?.let { firstCount ->
            (firstCount - BASELINE_ANCHOR_OFFSET).coerceAtLeast(MonitorTarget.MIN_VALID_COUNT)
        } ?: 0L

        val anchor = buildZeroBaselineSnapshot(
            counterKey = counterKey,
            earliestTimestampMs = earliestAnyTs,
            baselineCount = anchorCount,
        )

        val projected = if (
            projectFirstAsIncrease &&
            firstValid != null &&
            (firstValid.previousCount == null || firstValid.previousCount < MonitorTarget.MIN_VALID_COUNT)
        ) {
            val firstCount = firstValid.currentCount ?: 0L
            val firstDelta = firstCount - anchorCount
            val firstDirection = when {
                firstDelta > 0L -> ChangeDirection.INCREASED
                firstDelta < 0L -> ChangeDirection.DECREASED
                else -> ChangeDirection.UNCHANGED
            }
            realSnapshots.map { snap ->
                if (snap.id == firstValid.id && snap.timestampMs == firstValid.timestampMs) {
                    snap.copy(
                        previousCount = anchorCount,
                        delta = firstDelta,
                        direction = firstDirection,
                    )
                } else {
                    snap
                }
            }
        } else {
            realSnapshots
        }

        return if (ascending) {
            listOf(anchor) + projected
        } else {
            projected + anchor
        }
    }

    fun injectZeroBaselineAnchorsDesc(
        allSnapshots: List<MonitorSnapshotEntity>,
        counterKeys: List<String>,
        projectFirstAsIncrease: Boolean = false,
    ): List<MonitorSnapshotEntity> {
        val realSnapshots = allSnapshots.filterNot { it.isZeroBaselineAnchor() }
        val byCounter = realSnapshots.groupBy { it.counterKey }
        val resolvedKeys = (counterKeys + byCounter.keys).distinct()
        val combined = buildList {
            for (key in resolvedKeys) {
                addAll(
                    injectZeroBaselineAnchorForCounter(
                        snapshots = byCounter[key].orEmpty(),
                        counterKey = key,
                        ascending = false,
                        projectFirstAsIncrease = projectFirstAsIncrease,
                    )
                )
            }
        }
        return combined.sortedWith(
            compareByDescending<MonitorSnapshotEntity> { if (it.isZeroBaselineAnchor() && it.timestampMs == 0L) Long.MIN_VALUE else it.timestampMs }
                .thenByDescending { !it.isZeroBaselineAnchor() }
                .thenByDescending { it.id }
        )
    }
}
