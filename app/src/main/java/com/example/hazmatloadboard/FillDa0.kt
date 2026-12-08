package com.example.hazmatloadboard

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface FillDao {
    @Insert
    suspend fun insertFill(fill: DeliveryFill)

    @Query("SELECT * FROM delivery_fills WHERE isSynced = 0")
    suspend fun getUnsyncedFills(): List<DeliveryFill>

    @Query("SELECT * FROM delivery_fills ORDER BY timestamp DESC")
    suspend fun getAllFills(): List<DeliveryFill>
}