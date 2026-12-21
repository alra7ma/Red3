package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MonitorSnapshotDao {

    @Query("SELECT * FROM monitor_snapshots ORDER BY timestampMs DESC LIMIT 500")
    fun observeAllSnapshots(): Flow<List<MonitorSnapshotEntity>>

    @Query("SELECT * FROM monitor_snapshots ORDER BY timestampMs ASC, id ASC")
    suspend fun getAllSnapshotsAscOnce(): List<MonitorSnapshotEntity>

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

    @Query(
        "SELECT * FROM monitor_snapshots WHERE counterKey = :counterKey ORDER BY timestampMs ASC, id ASC"
    )
    fun observeAllByCounterKeyAsc(counterKey: String): Flow<List<MonitorSnapshotEntity>>

    @Query("SELECT * FROM monitor_snapshots WHERE id = :snapshotId LIMIT 1")
    suspend fun getSnapshotById(snapshotId: Long): MonitorSnapshotEntity?

    @Query(
        "SELECT * FROM monitor_snapshots WHERE counterKey = :counterKey AND currentCount IS NOT NULL AND currentCount > 0 ORDER BY timestampMs DESC LIMIT 300"
    )
    fun observeChartSeriesByCounterKey(counterKey: String): Flow<List<MonitorSnapshotEntity>>

    @Query(
        "SELECT * FROM monitor_snapshots WHERE timestampMs >= :sinceMs ORDER BY timestampMs DESC LIMIT 300"
    )
    suspend fun getSnapshotsSinceOnce(sinceMs: Long): List<MonitorSnapshotEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: MonitorSnapshotEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshots(snapshots: List<MonitorSnapshotEntity>)

    @Update
    suspend fun updateSnapshots(snapshots: List<MonitorSnapshotEntity>)

    @Query(
        "SELECT id FROM monitor_snapshots WHERE counterKey = :counterKey ORDER BY timestampMs DESC, id DESC LIMIT 1"
    )
    suspend fun getLatestSnapshotIdByCounterKey(counterKey: String): Long?

    @Query("DELETE FROM monitor_snapshots WHERE id = :snapshotId")
    suspend fun deleteSnapshotById(snapshotId: Long)

    @Query("DELETE FROM monitor_snapshots WHERE counterKey = :counterKey AND direction = 'UNCHANGED' AND id != :excludeId")
    suspend fun deleteUnchangedByCounterKey(counterKey: String, excludeId: Long): Int

    @Query("DELETE FROM monitor_snapshots WHERE counterKey = :counterKey AND direction = 'ERROR' AND id != :excludeId")
    suspend fun deleteErrorsByCounterKey(counterKey: String, excludeId: Long): Int

    @Query(
        "DELETE FROM monitor_snapshots WHERE counterKey = :counterKey AND id != :excludeId AND direction = 'INCREASED' AND delta >= 1 AND delta <= 9 AND (previousCount IS NULL OR currentCount IS NULL OR (currentCount - previousCount) <= 9)"
    )
    suspend fun deleteSmallIncreasesByCounterKey(counterKey: String, excludeId: Long): Int

    @Query(
        "DELETE FROM monitor_snapshots WHERE counterKey = :counterKey AND id != :excludeId AND (direction = 'UNCHANGED' OR direction = 'ERROR' OR (direction = 'INCREASED' AND delta >= 1 AND delta <= 9 AND (previousCount IS NULL OR currentCount IS NULL OR (currentCount - previousCount) <= 9)))"
    )
    suspend fun deleteAllCleanupByCounterKey(counterKey: String, excludeId: Long): Int

    @Query("DELETE FROM monitor_snapshots WHERE counterKey = :counterKey AND id != :excludeId")
    suspend fun clearByCounterKey(counterKey: String, excludeId: Long): Int

    @Query("DELETE FROM monitor_snapshots")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAllSnapshots(snapshots: List<MonitorSnapshotEntity>) {
        clearAll()
        if (snapshots.isNotEmpty()) {
            insertSnapshots(snapshots)
        }
    }
}
