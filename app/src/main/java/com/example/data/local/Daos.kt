package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FishSpeciesDao {
  @Query("SELECT * FROM fish_species ORDER BY commonName ASC")
  fun observeAll(): Flow<List<FishSpeciesEntity>>

  @Query("SELECT COUNT(*) FROM fish_species")
  suspend fun count(): Int

  @Query("SELECT COUNT(*) FROM fish_species WHERE regionTags != ''")
  suspend fun countTagged(): Int

  @Query("SELECT * FROM fish_species")
  suspend fun getAllOnce(): List<FishSpeciesEntity>

  @Query("DELETE FROM fish_species")
  suspend fun deleteAll()

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(species: List<FishSpeciesEntity>)
}
