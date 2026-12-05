package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.GameProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface GameProfileDao {
    @Query("SELECT * FROM game_profiles WHERE isPinned = 1 ORDER BY lastLaunchedAt DESC, appName ASC")
    fun observePinnedGames(): Flow<List<GameProfile>>

    @Query("SELECT * FROM game_profiles WHERE packageName = :packageName LIMIT 1")
    fun observeGame(packageName: String): Flow<GameProfile?>

    @Query("SELECT * FROM game_profiles")
    suspend fun getAllProfiles(): List<GameProfile>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: GameProfile)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(profile: GameProfile)

    @Update
    suspend fun updateProfile(profile: GameProfile)

    @Query("DELETE FROM game_profiles WHERE packageName = :packageName")
    suspend fun deleteByPackage(packageName: String)
}
