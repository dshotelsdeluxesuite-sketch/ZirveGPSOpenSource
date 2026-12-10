package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TrackSessionEntity::class, WaypointEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ZirveDatabase : RoomDatabase() {
    abstract fun trackSessionDao(): TrackSessionDao
    abstract fun waypointDao(): WaypointDao

    companion object {
        @Volatile
        private var INSTANCE: ZirveDatabase? = null

        fun getInstance(context: Context): ZirveDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZirveDatabase::class.java,
                    "zirve_gps_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
