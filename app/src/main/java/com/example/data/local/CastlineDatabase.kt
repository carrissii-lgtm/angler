package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Database(
  entities = [
    FishSpeciesEntity::class,
    LocalCatchEntity::class,
    LocalWaypointEntity::class,
    LocalTackleEntity::class,
    LocalGuideTripEntity::class,
  ],
  version = 2,
  exportSchema = false,
)
abstract class CastlineDatabase : RoomDatabase() {
  abstract fun fishSpeciesDao(): FishSpeciesDao

  abstract fun localCatchDao(): LocalCatchDao

  abstract fun localWaypointDao(): LocalWaypointDao

  abstract fun localTackleDao(): LocalTackleDao

  abstract fun localGuideTripDao(): LocalGuideTripDao

  companion object {
    @Volatile private var instance: CastlineDatabase? = null

    fun getInstance(context: Context): CastlineDatabase {
      return instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(
                context.applicationContext,
                CastlineDatabase::class.java,
                "angleriq_species.db",
              )
              .fallbackToDestructiveMigration()
              .build()
              .also { instance = it }
        }
    }

    suspend fun ensureSeeded(db: CastlineDatabase) {
      withContext(Dispatchers.IO) {
        val fishDao = db.fishSpeciesDao()
        if (fishDao.count() == 0) {
          fishDao.insertAll(FishSpeciesSeedData.allSpecies)
        }
      }
    }
  }
}
