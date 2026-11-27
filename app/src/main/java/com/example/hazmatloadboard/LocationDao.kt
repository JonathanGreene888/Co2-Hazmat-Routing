package com.example.hazmatloadboard

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LocationDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocation(location: LocationRecord)

    @Query("SELECT * FROM offline_locations WHERE isSynced = 0 ORDER BY timestamp ASC")
    suspend fun getUnsyncedLocations(): List<LocationRecord>

    @Query("UPDATE offline_locations SET isSynced = 1 WHERE id = :id")
    suspend fun markAsSynced(id: Long)

    @Query("SELECT * FROM offline_locations ORDER BY timestamp DESC LIMIT 1")
    fun getLatestLocation(): Flow<LocationRecord?>
}
