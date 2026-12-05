package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.GameProfile

@Database(
    entities = [GameProfile::class],
    version = 1,
    exportSchema = false
)
abstract class ZayonDatabase : RoomDatabase() {
    abstract fun gameProfileDao(): GameProfileDao

    companion object {
        @Volatile
        private var instance: ZayonDatabase? = null

        fun getInstance(context: Context): ZayonDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZayonDatabase::class.java,
                    "zayon_space.db"
                ).build().also { instance = it }
            }
        }
    }
}
