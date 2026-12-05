package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.model.MonitorPreset
import kotlinx.coroutines.flow.Flow

@Dao
interface MonitorSnapshotDao {

    @Query("SELECT * FROM monitor_snapshots ORDER BY timestampMs DESC LIMIT 500")
    fun observeAllSnapshots(): Flow<List<MonitorSnapshotEntity>>

    @Query(
        "SELECT * FROM monitor_snapshots WHERE monitorPreset = :preset ORDER BY timestampMs DESC LIMIT 200"
    )
    fun observeRecentSnapshots(preset: MonitorPreset): Flow<List<MonitorSnapshotEntity>>

    @Query(
        "SELECT * FROM monitor_snapshots WHERE monitorPreset = :preset ORDER BY timestampMs DESC LIMIT 3"
    )
    suspend fun getRecentSnapshotsOnce(preset: MonitorPreset): List<MonitorSnapshotEntity>

    @Query(
        "SELECT * FROM monitor_snapshots WHERE counterKey = :counterKey ORDER BY timestampMs DESC LIMIT 200"
    )
    fun observeRecentByCounterKey(counterKey: String): Flow<List<MonitorSnapshotEntity>>

    @Query(
        "SELECT * FROM monitor_snapshots WHERE counterKey = :counterKey ORDER BY timestampMs DESC LIMIT 3"
    )
    suspend fun getRecentByCounterKeyOnce(counterKey: String): List<MonitorSnapshotEntity>

    @Query(
        "SELECT * FROM monitor_snapshots WHERE counterKey = :counterKey ORDER BY timestampMs DESC LIMIT 500"
    )
    suspend fun getAllByCounterKeyOnce(counterKey: String): List<MonitorSnapshotEntity>

    @Query(
        "SELECT * FROM monitor_snapshots WHERE counterKey = :counterKey ORDER BY timestampMs ASC, id ASC"
    )
    suspend fun getAllByCounterKeyAscOnce(counterKey: String): List<MonitorSnapshotEntity>

    @Query("SELECT * FROM monitor_snapshots WHERE id = :snapshotId LIMIT 1")
    suspend fun getSnapshotById(snapshotId: Long): MonitorSnapshotEntity?

    @Query(
        "SELECT * FROM monitor_snapshots WHERE counterKey = :counterKey AND currentCount IS NOT NULL ORDER BY timestampMs DESC LIMIT 300"
    )
    fun observeChartSeriesByCounterKey(counterKey: String): Flow<List<MonitorSnapshotEntity>>

    @Query(
        "SELECT * FROM monitor_snapshots WHERE timestampMs >= :sinceMs ORDER BY timestampMs DESC LIMIT 300"
    )
    suspend fun getSnapshotsSinceOnce(sinceMs: Long): List<MonitorSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: MonitorSnapshotEntity): Long

    @Update
    suspend fun updateSnapshots(snapshots: List<MonitorSnapshotEntity>)

    @Query("DELETE FROM monitor_snapshots WHERE id = :snapshotId")
    suspend fun deleteSnapshotById(snapshotId: Long)

    @Query("DELETE FROM monitor_snapshots WHERE monitorPreset = :preset")
    suspend fun clearByPreset(preset: MonitorPreset)

    @Query("DELETE FROM monitor_snapshots WHERE counterKey = :counterKey")
    suspend fun clearByCounterKey(counterKey: String)

    @Query("DELETE FROM monitor_snapshots")
    suspend fun clearAll()
}
