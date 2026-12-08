package com.example.hazmatloadboard

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "delivery_fills")
data class DeliveryFill(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val driverId: String,
    val truckId: String,
    val customerName: String,
    val tankCapacityLbs: Double,
    val deliveredLbs: Double,
    val notes: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val timestamp: Long = System.currentTimeMillis(),
    val isSynced: Boolean = false
)