package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomCounterDao {

    @Query("SELECT * FROM custom_counters ORDER BY createdAtMs ASC, id ASC")
    fun observeAll(): Flow<List<CustomCounterEntity>>

    @Query("SELECT * FROM custom_counters ORDER BY createdAtMs ASC, id ASC")
    suspend fun getAllOnce(): List<CustomCounterEntity>

    @Query("SELECT * FROM custom_counters WHERE counterKey = :counterKey LIMIT 1")
    suspend fun getByKey(counterKey: String): CustomCounterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(counter: CustomCounterEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(counters: List<CustomCounterEntity>)

    @Update
    suspend fun update(counter: CustomCounterEntity)

    @Query("DELETE FROM custom_counters WHERE counterKey = :counterKey")
    suspend fun deleteByKey(counterKey: String)

    @Query("DELETE FROM custom_counters")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(counters: List<CustomCounterEntity>) {
        clearAll()
        if (counters.isNotEmpty()) {
            insertAll(counters)
        }
    }
}
