package com.example.hazmatloadboard

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "users")
data class User(
    @PrimaryKey val driverId: String,
    val truckId: String,
    val passwordHash: String,
    val isLoggedIn: Boolean = true,
    val lastUpdated: Long = System.currentTimeMillis()
)