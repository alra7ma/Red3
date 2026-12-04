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
