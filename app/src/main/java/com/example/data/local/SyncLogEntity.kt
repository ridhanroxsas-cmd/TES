package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.model.SyncLogItem

@Entity(tableName = "sync_logs")
data class SyncLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMillis: Long,
    val sourceLabel: String,
    val status: String,
    val rowCount: Int,
    val message: String
) {
    fun toDomain(): SyncLogItem = SyncLogItem(
        id = id,
        timestampMillis = timestampMillis,
        sourceLabel = sourceLabel,
        status = status,
        rowCount = rowCount,
        message = message
    )
}
