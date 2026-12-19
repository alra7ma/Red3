package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.model.ChangeDirection
import com.example.model.MonitorPreset

@Entity(
    tableName = "monitor_snapshots",
    indices = [
        Index(value = ["counterKey", "timestampMs"]),
        Index(value = ["timestampMs"]),
    ],
)
data class MonitorSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val monitorPreset: MonitorPreset = MonitorPreset.VODAFONE_RED,
    val counterKey: String = MonitorPreset.VODAFONE_RED.name,
    val timestampMs: Long,
    val previousCount: Long?,
    val currentCount: Long?,
    val delta: Long,
    val direction: ChangeDirection,
    val rawCounterText: String,
    val extractionSource: String,
    val errorMessage: String? = null,
)

class DirectionConverter {
    @TypeConverter
    fun fromDirection(direction: ChangeDirection): String = direction.name

    @TypeConverter
    fun toDirection(value: String): ChangeDirection =
        runCatching { ChangeDirection.valueOf(value) }.getOrDefault(ChangeDirection.UNCHANGED)

    @TypeConverter
    fun fromPreset(preset: MonitorPreset): String = preset.name

    @TypeConverter
    fun toPreset(value: String): MonitorPreset =
        runCatching { MonitorPreset.valueOf(value) }.getOrDefault(MonitorPreset.VODAFONE_RED)
}

const val ZERO_BASELINE_SOURCE = "ZERO_BASELINE_ANCHOR"
const val ZERO_BASELINE_RED_ID = -1001L
const val ZERO_BASELINE_FLEX_ID = -1002L

fun MonitorSnapshotEntity.isZeroBaselineAnchor(): Boolean =
    extractionSource == ZERO_BASELINE_SOURCE || id < 0L

fun zeroBaselineIdFor(counterKey: String): Long = when (counterKey) {
    com.example.model.MonitorTarget.KEY_FLEX -> ZERO_BASELINE_FLEX_ID
    else -> ZERO_BASELINE_RED_ID
}

fun buildZeroBaselineSnapshot(
    counterKey: String,
    earliestTimestampMs: Long?,
    baselineCount: Long = 0L,
): MonitorSnapshotEntity {
    val preset = if (counterKey == com.example.model.MonitorTarget.KEY_FLEX) {
        MonitorPreset.VODAFONE_FLEX
    } else {
        MonitorPreset.VODAFONE_RED
    }
    val ts = earliestTimestampMs?.let { (it - 1_000L).coerceAtLeast(0L) } ?: 0L
    val safeCount = baselineCount.coerceAtLeast(0L)
    return MonitorSnapshotEntity(
        id = zeroBaselineIdFor(counterKey),
        monitorPreset = preset,
        counterKey = counterKey,
        timestampMs = ts,
        previousCount = null,
        currentCount = safeCount,
        delta = 0L,
        direction = ChangeDirection.BASELINE,
        rawCounterText = safeCount.toString(),
        extractionSource = ZERO_BASELINE_SOURCE,
        errorMessage = null,
    )
}

