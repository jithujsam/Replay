package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.ListeningEvent

@Database(
    entities = [ListeningEvent::class],
    version = 1,
    exportSchema = false
)
abstract class ReplayDatabase : RoomDatabase() {
    abstract fun listeningEventDao(): ListeningEventDao

    companion object {
        @Volatile
        private var INSTANCE: ReplayDatabase? = null

        fun getInstance(context: Context): ReplayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ReplayDatabase::class.java,
                    "replay_listening_history.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
