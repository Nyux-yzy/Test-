package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.GameProfile

@Database(
    entities = [GameProfile::class],
    version = 2,
    exportSchema = false
)
abstract class ZayonDatabase : RoomDatabase() {
    abstract fun gameProfileDao(): GameProfileDao

    companion object {
        @Volatile
        private var instance: ZayonDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE game_profiles ADD COLUMN sensiX REAL NOT NULL DEFAULT 1.25")
                db.execSQL("ALTER TABLE game_profiles ADD COLUMN sensiY REAL NOT NULL DEFAULT 1.45")
            }
        }

        fun getInstance(context: Context): ZayonDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ZayonDatabase::class.java,
                    "zayon_space.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
