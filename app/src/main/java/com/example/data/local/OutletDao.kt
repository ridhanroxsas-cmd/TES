package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface OutletDao {
    @Query("SELECT * FROM outlets ORDER BY rowOrder ASC")
    fun observeAllOutlets(): Flow<List<OutletEntity>>

    @Query("SELECT COUNT(*) FROM outlets")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<OutletEntity>)

    @Query("DELETE FROM outlets")
    suspend fun clearAll()

    @Transaction
    suspend fun replaceAll(items: List<OutletEntity>) {
        clearAll()
        if (items.isNotEmpty()) {
            items.chunked(1000).forEach { batch ->
                insertAll(batch)
            }
        }
    }
}
