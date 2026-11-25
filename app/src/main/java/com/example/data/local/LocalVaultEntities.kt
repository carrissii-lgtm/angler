package com.example.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import com.example.data.remote.CatchRecord
import com.example.data.remote.GuideTrip
import com.example.data.remote.TackleItem
import com.example.data.remote.WaypointPin
import java.util.UUID
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_catches")
data class LocalCatchEntity(
  @PrimaryKey val id: String,
  val speciesName: String,
  val weightLbs: Double?,
  val lengthIn: Double?,
  val locationName: String,
  val latitude: Double?,
  val longitude: Double?,
  val mapChartId: String,
  val relX: Double,
  val relY: Double,
  val rod: String,
  val reel: String,
  val line: String,
  val lure: String,
  val deepWater: Boolean,
  val depthFt: Long?,
  val hasSeaweed: Boolean,
  val waterTempF: Double?,
  val waterClarity: String,
  val structureType: String,
  val weatherCondition: String,
  val airTempF: Double?,
  val windSpeedMph: Double?,
  val windDirection: String,
  val pressureInHg: Double?,
  val pressureTrend: String,
  val moonPhase: String,
  val localPhotoPath: String?,
  val notes: String,
  val caughtAtMillis: Long,
) {
  fun toCatchRecord(userId: String): CatchRecord =
    CatchRecord(
      id = id,
      userId = userId,
      speciesName = speciesName,
      weightLbs = weightLbs,
      lengthIn = lengthIn,
      locationName = locationName,
      latitude = latitude,
      longitude = longitude,
      mapChartId = mapChartId,
      relX = relX,
      relY = relY,
      rod = rod,
      reel = reel,
      line = line,
      lure = lure,
      deepWater = deepWater,
      depthFt = depthFt,
      hasSeaweed = hasSeaweed,
      waterTempF = waterTempF,
      waterClarity = waterClarity,
      structureType = structureType,
      weatherCondition = weatherCondition,
      airTempF = airTempF,
      windSpeedMph = windSpeedMph,
      windDirection = windDirection,
      pressureInHg = pressureInHg,
      pressureTrend = pressureTrend,
      moonPhase = moonPhase,
      localPhotoPath = localPhotoPath,
      notes = notes,
      sharedToCommunity = false,
      caughtAtMillis = caughtAtMillis,
    )
}

fun CatchRecord.toLocalEntity(generatedId: String = id.ifBlank { UUID.randomUUID().toString() }): LocalCatchEntity =
  LocalCatchEntity(
    id = generatedId,
    speciesName = speciesName.trim().take(80),
    weightLbs = weightLbs?.coerceIn(0.0, 2000.0),
    lengthIn = lengthIn?.coerceIn(0.0, 240.0),
    locationName = locationName.trim().take(120),
    latitude = latitude?.coerceIn(-90.0, 90.0),
    longitude = longitude?.coerceIn(-180.0, 180.0),
    mapChartId = mapChartId.take(60),
    relX = relX.coerceIn(0.0, 1.0),
    relY = relY.coerceIn(0.0, 1.0),
    rod = rod.trim().take(80),
    reel = reel.trim().take(80),
    line = line.trim().take(80),
    lure = lure.trim().take(100),
    deepWater = deepWater,
    depthFt = depthFt?.coerceIn(0L, 2000L),
    hasSeaweed = hasSeaweed,
    waterTempF = waterTempF?.coerceIn(20.0, 120.0),
    waterClarity = waterClarity.trim().ifBlank { "Clear" }.take(40),
    structureType = structureType.trim().ifBlank { "Open Water" }.take(60),
    weatherCondition = weatherCondition.trim().ifBlank { "Partly Cloudy" }.take(60),
    airTempF = airTempF?.coerceIn(-60.0, 140.0),
    windSpeedMph = windSpeedMph?.coerceIn(0.0, 150.0),
    windDirection = windDirection.trim().ifBlank { "SW" }.take(8),
    pressureInHg = pressureInHg?.coerceIn(25.0, 33.0),
    pressureTrend = pressureTrend.trim().ifBlank { "Steady" }.take(20),
    moonPhase = moonPhase.trim().ifBlank { "Waxing Gibbous" }.take(40),
    localPhotoPath = localPhotoPath?.take(300),
    notes = notes.trim().take(600),
    caughtAtMillis = caughtAtMillis.coerceAtLeast(1L),
  )

@Entity(tableName = "local_waypoints")
data class LocalWaypointEntity(
  @PrimaryKey val id: String,
  val mapChartId: String,
  val name: String,
  val waypointKind: String,
  val structureType: String,
  val bottomComposition: String,
  val depthFt: Long,
  val deepWater: Boolean,
  val hasSeaweed: Boolean,
  val relX: Double,
  val relY: Double,
  val latitude: Double,
  val longitude: Double,
  val notes: String,
  val updatedAtMillis: Long = System.currentTimeMillis(),
) {
  fun toWaypointPin(userId: String): WaypointPin =
    WaypointPin(
      id = id,
      userId = userId,
      mapChartId = mapChartId,
      name = name,
      waypointKind = waypointKind,
      structureType = structureType,
      bottomComposition = bottomComposition,
      depthFt = depthFt,
      deepWater = deepWater,
      hasSeaweed = hasSeaweed,
      relX = relX,
      relY = relY,
      latitude = latitude,
      longitude = longitude,
      notes = notes,
    )
}

fun WaypointPin.toLocalEntity(generatedId: String = id.ifBlank { UUID.randomUUID().toString() }): LocalWaypointEntity =
  LocalWaypointEntity(
    id = generatedId,
    mapChartId = mapChartId.take(60),
    name = name.trim().ifBlank { "Waypoint" }.take(80),
    waypointKind =
      if (waypointKind in listOf("STRUCTURE", "FISHED", "WANT_TO_FISH")) waypointKind else "STRUCTURE",
    structureType = structureType.trim().ifBlank { "Rocky Reef" }.take(60),
    bottomComposition = bottomComposition.trim().ifBlank { "Rock & Gravel" }.take(60),
    depthFt = depthFt.coerceIn(0L, 2000L),
    deepWater = deepWater,
    hasSeaweed = hasSeaweed,
    relX = relX.coerceIn(0.0, 1.0),
    relY = relY.coerceIn(0.0, 1.0),
    latitude = latitude.coerceIn(-90.0, 90.0),
    longitude = longitude.coerceIn(-180.0, 180.0),
    notes = notes.trim().take(500),
  )

@Entity(tableName = "local_tackle")
data class LocalTackleEntity(
  @PrimaryKey val id: String,
  val name: String,
  val category: String,
  val colorPattern: String,
  val weightOz: String,
  val targetDepth: String,
  val weedless: Boolean,
  val clarityMatch: String,
  val quantity: Long,
  val notes: String,
  val updatedAtMillis: Long = System.currentTimeMillis(),
) {
  fun toTackleItem(userId: String): TackleItem =
    TackleItem(
      id = id,
      userId = userId,
      name = name,
      category = category,
      colorPattern = colorPattern,
      weightOz = weightOz,
      targetDepth = targetDepth,
      weedless = weedless,
      clarityMatch = clarityMatch,
      quantity = quantity,
      notes = notes,
    )
}

fun TackleItem.toLocalEntity(generatedId: String = id.ifBlank { UUID.randomUUID().toString() }): LocalTackleEntity =
  LocalTackleEntity(
    id = generatedId,
    name = name.trim().take(80),
    category = category.trim().ifBlank { "Soft Plastic" }.take(40),
    colorPattern = colorPattern.trim().ifBlank { "Natural" }.take(50),
    weightOz = weightOz.trim().take(20),
    targetDepth = if (targetDepth in listOf("SHALLOW", "MID", "DEEP")) targetDepth else "MID",
    weedless = weedless,
    clarityMatch = if (clarityMatch in listOf("CLEAR", "STAINED", "MURKY", "ALL")) clarityMatch else "ALL",
    quantity = quantity.coerceIn(1L, 999L),
    notes = notes.trim().take(300),
  )

@Entity(tableName = "local_guide_trips")
data class LocalGuideTripEntity(
  @PrimaryKey val id: String,
  val captainOrOutfitter: String,
  val region: String,
  val targetSpecies: String,
  val tripDateLabel: String,
  val rating: Long,
  val notes: String,
  val updatedAtMillis: Long = System.currentTimeMillis(),
) {
  fun toGuideTrip(userId: String): GuideTrip =
    GuideTrip(
      id = id,
      userId = userId,
      captainOrOutfitter = captainOrOutfitter,
      region = region,
      targetSpecies = targetSpecies,
      tripDateLabel = tripDateLabel,
      rating = rating,
      notes = notes,
    )
}

fun GuideTrip.toLocalEntity(generatedId: String = id.ifBlank { UUID.randomUUID().toString() }): LocalGuideTripEntity =
  LocalGuideTripEntity(
    id = generatedId,
    captainOrOutfitter = captainOrOutfitter.trim().take(100),
    region = region.trim().take(100),
    targetSpecies = targetSpecies.trim().take(80),
    tripDateLabel = tripDateLabel.trim().take(40),
    rating = rating.coerceIn(1L, 5L),
    notes = notes.trim().take(500),
  )

@Dao
interface LocalCatchDao {
  @Query("SELECT * FROM local_catches ORDER BY caughtAtMillis DESC")
  fun observeAll(): Flow<List<LocalCatchEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: LocalCatchEntity)

  @Query("DELETE FROM local_catches WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface LocalWaypointDao {
  @Query("SELECT * FROM local_waypoints ORDER BY updatedAtMillis DESC")
  fun observeAll(): Flow<List<LocalWaypointEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: LocalWaypointEntity)

  @Query("UPDATE local_waypoints SET waypointKind = :kind, updatedAtMillis = :now WHERE id = :id")
  suspend fun updateKind(id: String, kind: String, now: Long = System.currentTimeMillis())

  @Query("DELETE FROM local_waypoints WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface LocalTackleDao {
  @Query("SELECT * FROM local_tackle ORDER BY updatedAtMillis DESC")
  fun observeAll(): Flow<List<LocalTackleEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: LocalTackleEntity)

  @Query("UPDATE local_tackle SET quantity = :qty, updatedAtMillis = :now WHERE id = :id")
  suspend fun updateQuantity(id: String, qty: Long, now: Long = System.currentTimeMillis())

  @Query("DELETE FROM local_tackle WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface LocalGuideTripDao {
  @Query("SELECT * FROM local_guide_trips ORDER BY updatedAtMillis DESC")
  fun observeAll(): Flow<List<LocalGuideTripEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: LocalGuideTripEntity)

  @Query("DELETE FROM local_guide_trips WHERE id = :id")
  suspend fun deleteById(id: String)
}
