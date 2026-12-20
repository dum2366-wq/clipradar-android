package com.clipradar.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProjectEntity::class,
        ClipEntity::class,
        DefaultStyleEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class ClipRadarDatabase : RoomDatabase() {
    abstract fun dao(): ClipRadarDao

    companion object {
        @Volatile
        private var INSTANCE: ClipRadarDatabase? = null

        fun getInstance(context: Context): ClipRadarDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClipRadarDatabase::class.java,
                    "clipradar.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
