package com.skier.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SkiSessionEntity::class,
        TrackPointEntity::class,
        ActivitySegmentEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SkiDatabase : RoomDatabase() {
    abstract fun skiDao(): SkiDao

    companion object {
        @Volatile
        private var INSTANCE: SkiDatabase? = null

        fun getInstance(context: Context): SkiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SkiDatabase::class.java,
                    "skier_tracking.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
