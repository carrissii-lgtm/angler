package com.example.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Location
import android.location.LocationManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.util.Base64
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.data.local.CastlineDatabase
import com.example.data.local.FishSpeciesEntity
import com.example.data.local.toLocalEntity
import com.example.data.remote.CatchRecord
import com.example.data.remote.CommunityCatchPost
import com.example.data.remote.GuideTrip
import com.example.data.remote.LiveWeatherCache
import com.example.data.remote.NwsWeatherService
import com.example.data.remote.OpenMeteoClient
import com.example.data.remote.OperationType
import com.example.data.remote.SolunarCalculator
import com.example.data.remote.TackleItem
import com.example.data.remote.WaypointPin
import com.example.data.remote.WeatherConditions
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "AnglerRepo"
const val LOCAL_GUEST_UID = "local_guest"

class AnglerRepository(
  private val db: FirebaseFirestore,
  private val localDb: CastlineDatabase,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  private val fishSpeciesDao = localDb.fishSpeciesDao()
  private val localCatchDao = localDb.localCatchDao()
  private val localWaypointDao = localDb.localWaypointDao()
  private val localTackleDao = localDb.localTackleDao()
  private val localGuideTripDao = localDb.localGuideTripDao()

  private fun isLocalMode(userId: String): Boolean =
    userId == LOCAL_GUEST_UID || auth.currentUser == null || auth.currentUser?.uid != userId

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("Sign in with Google in the Community tab to use cloud sync.")

  // Offline 42-species Fish Database (Room)
  fun observeFishSpecies(): Flow<List<FishSpeciesEntity>> = fishSpeciesDao.observeAll()

  suspend fun getAllSpeciesOnce(): List<FishSpeciesEntity> = fishSpeciesDao.getAllOnce()

  // Personal Catch Logs (Local Room Vault when signed out, Firestore /users/{uid}/catches when signed in)
  fun observeCatches(userId: String): Flow<List<CatchRecord>> =
    if (isLocalMode(userId)) {
      localCatchDao.observeAll().map { list -> list.map { it.toCatchRecord(userId) } }
    } else {
      db.collection("users").document(userId).collection("catches")
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(CatchRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.caughtAtMillis }
        }
    }

  // Waypoints & Underwater Structure Pins (always includes on-device Zero-Leak Room pins)
  fun observeWaypoints(userId: String): Flow<List<WaypointPin>> =
    if (isLocalMode(userId)) {
      localWaypointDao.observeAll().map { list -> list.map { it.toWaypointPin(userId) } }
    } else {
      val localFlow = localWaypointDao.observeAll().map { list -> list.map { it.toWaypointPin(userId) } }
      val cloudFlow =
        db.collection("users").document(userId).collection("waypoints")
          .snapshots()
          .map { snapshot ->
            snapshot.toObjects(WaypointPin::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          }
      combine(localFlow, cloudFlow) { localPins, cloudPins ->
        (localPins + cloudPins).distinctBy { it.id }
      }
    }

  // Smart Tacklebox (Local Room Vault or Firestore /users/{uid}/tackle)
  fun observeTackle(userId: String): Flow<List<TackleItem>> =
    if (isLocalMode(userId)) {
      localTackleDao.observeAll().map { list -> list.map { it.toTackleItem(userId) } }
    } else {
      db.collection("users").document(userId).collection("tackle")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(TackleItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }

  // Charter & Guide Trips (Local Room Vault or Firestore /users/{uid}/guide_trips)
  fun observeGuideTrips(userId: String): Flow<List<GuideTrip>> =
    if (isLocalMode(userId)) {
      localGuideTripDao.observeAll().map { list -> list.map { it.toGuideTrip(userId) } }
    } else {
      db.collection("users").document(userId).collection("guide_trips")
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(GuideTrip::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    }

  // Community Poach-Proof Catch Reports (strictly gated behind Google Sign-In)
  fun observeCommunityCatches(userId: String): Flow<List<CommunityCatchPost>> =
    if (isLocalMode(userId)) {
      flowOf(emptyList())
    } else {
      db.collection("community_catches")
        .whereEqualTo("visibility", "public")
        .limit(50)
        .snapshots()
        .map { snapshot ->
          snapshot.documents
            .mapNotNull { doc ->
              runCatching {
                doc.toObject(
                  CommunityCatchPost::class.java,
                  DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                )
              }.getOrNull()
            }
            .sortedByDescending { it.caughtAtMillis }
        }
    }

  fun observeBlockedUserIds(userId: String): Flow<Set<String>> =
    if (isLocalMode(userId)) {
      flowOf(emptySet())
    } else {
      db.collection("users").document(userId).collection("blocked")
        .snapshots()
        .map { snapshot -> snapshot.documents.map { it.id }.toSet() }
    }

  suspend fun addCatch(
    userId: String,
    record: CatchRecord,
    anglerDisplayName: String,
    fuzzCommunityCoords: Boolean,
  ): Result<String> {
    if (isLocalMode(userId)) {
      return try {
        val entity = record.toLocalEntity()
        localCatchDao.upsert(entity)
        Result.success(entity.id)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Failed to save catch to local vault", e)
        Result.failure(e)
      }
    }
    var path = "users/$userId/catches"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "Signed-in user mismatch." }
      val docRef = db.collection("users").document(userId).collection("catches").document()
      path = docRef.path

      val payload =
        mapOf(
          "userId" to uid,
          "speciesName" to record.speciesName.trim().take(80),
          "weightLbs" to record.weightLbs?.coerceIn(0.0, 2000.0),
          "lengthIn" to record.lengthIn?.coerceIn(0.0, 240.0),
          "locationName" to record.locationName.trim().take(120),
          "latitude" to record.latitude?.coerceIn(-90.0, 90.0),
          "longitude" to record.longitude?.coerceIn(-180.0, 180.0),
          "mapChartId" to record.mapChartId.take(60),
          "relX" to record.relX.coerceIn(0.0, 1.0),
          "relY" to record.relY.coerceIn(0.0, 1.0),
          "rod" to record.rod.trim().take(80),
          "reel" to record.reel.trim().take(80),
          "line" to record.line.trim().take(80),
          "lure" to record.lure.trim().take(100),
          "deepWater" to record.deepWater,
          "depthFt" to record.depthFt?.coerceIn(0L, 2000L),
          "hasSeaweed" to record.hasSeaweed,
          "waterTempF" to record.waterTempF?.coerceIn(20.0, 120.0),
          "waterClarity" to record.waterClarity.trim().ifBlank { "Clear" }.take(40),
          "structureType" to record.structureType.trim().ifBlank { "Open Water" }.take(60),
          "weatherCondition" to record.weatherCondition.trim().ifBlank { "Partly Cloudy" }.take(60),
          "airTempF" to record.airTempF?.coerceIn(-60.0, 140.0),
          "windSpeedMph" to record.windSpeedMph?.coerceIn(0.0, 150.0),
          "windDirection" to record.windDirection.trim().ifBlank { "SW" }.take(8),
          "pressureInHg" to record.pressureInHg?.coerceIn(25.0, 33.0),
          "pressureTrend" to record.pressureTrend.trim().ifBlank { "Steady" }.take(20),
          "moonPhase" to record.moonPhase.trim().ifBlank { "Waxing Gibbous" }.take(40),
          "localPhotoPath" to record.localPhotoPath?.take(300),
          "notes" to record.notes.trim().take(600),
          "sharedToCommunity" to record.sharedToCommunity,
          "caughtAtMillis" to record.caughtAtMillis.coerceAtLeast(1L),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }

      docRef.set(payload).await()

      if (record.sharedToCommunity) {
        publishCommunityPostInternal(
          uid = uid,
          anglerDisplayName = anglerDisplayName,
          record = record,
          fuzzCoords = fuzzCommunityCoords,
        )
      }

      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  private suspend fun publishCommunityPostInternal(
    uid: String,
    anglerDisplayName: String,
    record: CatchRecord,
    fuzzCoords: Boolean,
  ) {
    val postRef = db.collection("community_catches").document()
    // Zero-Leak Guarantee: ALWAYS scramble community coordinates 3-to-5 miles (~0.045–0.075°) onto a coarse 0.02° grid
    val fuzzedLat =
      record.latitude?.let { lat ->
        val sign = if (Random.nextBoolean()) 1.0 else -1.0
        val delta = sign * Random.nextDouble(0.045, 0.075)
        val gridLat = (((lat + delta) / 0.02).roundToInt() * 0.02).coerceIn(-90.0, 90.0)
        (gridLat * 100.0).roundToInt() / 100.0
      }
    val fuzzedLon =
      record.longitude?.let { lon ->
        val sign = if (Random.nextBoolean()) 1.0 else -1.0
        val delta = sign * Random.nextDouble(0.045, 0.075)
        val gridLon = (((lon + delta) / 0.02).roundToInt() * 0.02).coerceIn(-180.0, 180.0)
        (gridLon * 100.0).roundToInt() / 100.0
      }
    val fuzzedRelX = (record.relX + Random.nextDouble(-0.14, 0.14)).coerceIn(0.08, 0.92)
    val fuzzedRelY = (record.relY + Random.nextDouble(-0.14, 0.14)).coerceIn(0.08, 0.92)

    val weatherSummary =
      buildString {
        record.airTempF?.let { append("${it.roundToInt()}°F • ") }
        append(record.weatherCondition.ifBlank { "Clear" })
        record.pressureInHg?.let { append(" • $it inHg (${record.pressureTrend})") }
      }.take(140)

    val generalRegion = record.locationName.substringAfterLast("•").trim().ifBlank { "Regional Waters" }
    val regionLabel = "${generalRegion.take(80)} (Zero-Leak Area)"
    val scrubbedPhotoBase64 =
      withContext(Dispatchers.IO) { encodeScrubbedThumbnailBase64(record.localPhotoPath) }

    val payload =
      mapOf(
        "authorId" to uid,
        "anglerName" to anglerDisplayName.trim().ifBlank { "Angler" }.take(60),
        "visibility" to "public",
        "speciesName" to record.speciesName.trim().take(80),
        "weightLbs" to record.weightLbs?.coerceIn(0.0, 2000.0),
        "lengthIn" to record.lengthIn?.coerceIn(0.0, 240.0),
        "regionLabel" to regionLabel,
        "mapChartId" to record.mapChartId.take(60),
        "relX" to fuzzedRelX,
        "relY" to fuzzedRelY,
        "fuzzedLat" to fuzzedLat,
        "fuzzedLon" to fuzzedLon,
        "coordinateFuzzed" to true,
        "verifiedCatch" to false,
        "photoBase64" to scrubbedPhotoBase64,
        "rod" to record.rod.trim().take(80),
        "reel" to record.reel.trim().take(80),
        "line" to record.line.trim().take(80),
        "lure" to record.lure.trim().take(100),
        "deepWater" to record.deepWater,
        "hasSeaweed" to record.hasSeaweed,
        "weatherSummary" to weatherSummary,
        "notes" to record.notes.trim().take(500),
        "caughtAtMillis" to record.caughtAtMillis.coerceAtLeast(1L),
        "likesCount" to 0L,
        "likedBy" to emptyList<String>(),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }

    postRef.set(payload).await()
  }

  suspend fun deleteCatch(userId: String, catchId: String): Result<Unit> {
    if (isLocalMode(userId)) {
      return try {
        require(catchId.isNotBlank())
        localCatchDao.deleteById(catchId)
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
    val path = "users/$userId/catches/$catchId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(catchId.isNotBlank())
      db.document(path).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun addWaypoint(
    userId: String,
    pin: WaypointPin,
    keepLocalOnly: Boolean = false,
  ): Result<String> {
    if (isLocalMode(userId) || keepLocalOnly) {
      return try {
        val entity = pin.toLocalEntity()
        localWaypointDao.upsert(entity)
        Result.success(entity.id)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
    var path = "users/$userId/waypoints"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val docRef = db.collection("users").document(userId).collection("waypoints").document()
      path = docRef.path
      val validKind =
        if (pin.waypointKind in listOf("STRUCTURE", "FISHED", "WANT_TO_FISH")) pin.waypointKind
        else "STRUCTURE"
      val payload =
        mapOf(
          "userId" to uid,
          "mapChartId" to pin.mapChartId.take(60),
          "name" to pin.name.trim().ifBlank { "Waypoint" }.take(80),
          "waypointKind" to validKind,
          "structureType" to pin.structureType.trim().ifBlank { "Rocky Reef" }.take(60),
          "bottomComposition" to pin.bottomComposition.trim().ifBlank { "Rock & Gravel" }.take(60),
          "depthFt" to pin.depthFt.coerceIn(0L, 2000L),
          "deepWater" to pin.deepWater,
          "hasSeaweed" to pin.hasSeaweed,
          "relX" to pin.relX.coerceIn(0.0, 1.0),
          "relY" to pin.relY.coerceIn(0.0, 1.0),
          "latitude" to pin.latitude.coerceIn(-90.0, 90.0),
          "longitude" to pin.longitude.coerceIn(-180.0, 180.0),
          "notes" to pin.notes.trim().take(500),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateWaypointStatus(
    userId: String,
    waypointId: String,
    newKind: String,
  ): Result<Unit> {
    require(waypointId.isNotBlank())
    require(newKind in listOf("STRUCTURE", "FISHED", "WANT_TO_FISH"))
    try {
      localWaypointDao.updateKind(waypointId, newKind)
    } catch (_: Exception) {}
    if (isLocalMode(userId)) {
      return Result.success(Unit)
    }
    val path = "users/$userId/waypoints/$waypointId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      db.document(path)
        .update(mapOf("waypointKind" to newKind, "updatedAt" to FieldValue.serverTimestamp()))
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      // Pin may live strictly in the on-device Zero-Leak Room vault
      Result.success(Unit)
    }
  }

  suspend fun deleteWaypoint(userId: String, waypointId: String): Result<Unit> {
    require(waypointId.isNotBlank())
    try {
      localWaypointDao.deleteById(waypointId)
    } catch (_: Exception) {}
    if (isLocalMode(userId)) {
      return Result.success(Unit)
    }
    val path = "users/$userId/waypoints/$waypointId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      db.document(path).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      // Pin may live strictly in the on-device Zero-Leak Room vault
      Result.success(Unit)
    }
  }

  suspend fun addTackle(userId: String, item: TackleItem): Result<String> {
    if (isLocalMode(userId)) {
      return try {
        val entity = item.toLocalEntity()
        localTackleDao.upsert(entity)
        Result.success(entity.id)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
    var path = "users/$userId/tackle"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val docRef = db.collection("users").document(userId).collection("tackle").document()
      path = docRef.path
      val depth = if (item.targetDepth in listOf("SHALLOW", "MID", "DEEP")) item.targetDepth else "MID"
      val clarity =
        if (item.clarityMatch in listOf("CLEAR", "STAINED", "MURKY", "ALL")) item.clarityMatch
        else "ALL"
      val payload =
        mapOf(
          "userId" to uid,
          "name" to item.name.trim().take(80),
          "category" to item.category.trim().ifBlank { "Soft Plastic" }.take(40),
          "colorPattern" to item.colorPattern.trim().ifBlank { "Natural" }.take(50),
          "weightOz" to item.weightOz.trim().take(20),
          "targetDepth" to depth,
          "weedless" to item.weedless,
          "clarityMatch" to clarity,
          "quantity" to item.quantity.coerceIn(1L, 999L),
          "notes" to item.notes.trim().take(300),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateTackleQuantity(
    userId: String,
    tackleId: String,
    newQty: Long,
  ): Result<Unit> {
    if (isLocalMode(userId)) {
      return try {
        require(tackleId.isNotBlank())
        localTackleDao.updateQuantity(tackleId, newQty.coerceIn(1L, 999L))
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
    val path = "users/$userId/tackle/$tackleId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      require(tackleId.isNotBlank())
      val clampedQty = newQty.coerceIn(1L, 999L)
      db.document(path)
        .update(mapOf("quantity" to clampedQty, "updatedAt" to FieldValue.serverTimestamp()))
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteTackle(userId: String, tackleId: String): Result<Unit> {
    if (isLocalMode(userId)) {
      return try {
        require(tackleId.isNotBlank())
        localTackleDao.deleteById(tackleId)
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
    val path = "users/$userId/tackle/$tackleId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      db.document(path).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun addGuideTrip(userId: String, trip: GuideTrip): Result<String> {
    if (isLocalMode(userId)) {
      return try {
        val entity = trip.toLocalEntity()
        localGuideTripDao.upsert(entity)
        Result.success(entity.id)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
    var path = "users/$userId/guide_trips"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val docRef = db.collection("users").document(userId).collection("guide_trips").document()
      path = docRef.path
      val payload =
        mapOf(
          "userId" to uid,
          "captainOrOutfitter" to trip.captainOrOutfitter.trim().take(100),
          "region" to trip.region.trim().take(100),
          "targetSpecies" to trip.targetSpecies.trim().take(80),
          "tripDateLabel" to trip.tripDateLabel.trim().take(40),
          "rating" to trip.rating.coerceIn(1L, 5L),
          "notes" to trip.notes.trim().take(500),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteGuideTrip(userId: String, tripId: String): Result<Unit> {
    if (isLocalMode(userId)) {
      return try {
        require(tripId.isNotBlank())
        localGuideTripDao.deleteById(tripId)
        Result.success(Unit)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Result.failure(e)
      }
    }
    val path = "users/$userId/guide_trips/$tripId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      db.document(path).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleCommunityLike(post: CommunityCatchPost): Result<Unit> {
    val path = "community_catches/${post.id}"
    return try {
      val uid = requireUserId()
      require(post.id.isNotBlank())
      val docRef = db.document(path)
      db.runTransaction { tx ->
        val snap = tx.get(docRef)
        @Suppress("UNCHECKED_CAST")
        val currentLikedBy = (snap.get("likedBy") as? List<*>)?.filterIsInstance<String>().orEmpty()
        val alreadyLiked = uid in currentLikedBy
        val updatedLikedBy =
          if (alreadyLiked) currentLikedBy.filterNot { it == uid }
          else (currentLikedBy + uid).distinct().take(500)
        tx.update(
          docRef,
          mapOf(
            "likesCount" to updatedLikedBy.size.toLong(),
            "likedBy" to updatedLikedBy,
            "updatedAt" to FieldValue.serverTimestamp(),
          ),
        )
      }.await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun blockUser(blockedUid: String): Result<Unit> {
    return try {
      val uid = requireUserId()
      require(blockedUid.isNotBlank() && blockedUid != uid)
      db.collection("users").document(uid).collection("blocked").document(blockedUid)
        .set(mapOf("blockedAt" to FieldValue.serverTimestamp()))
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, "users/blocked/$blockedUid")
      Result.failure(e)
    }
  }

  suspend fun reportContent(
    targetType: String,
    targetId: String,
    targetAuthorId: String? = null,
    reason: String,
  ): Result<Unit> {
    return try {
      val uid = requireUserId()
      require(targetId.isNotBlank())
      val payload =
        buildMap<String, Any> {
          put("reporterId", uid)
          put("targetType", targetType)
          put("targetId", targetId.take(128))
          if (!targetAuthorId.isNullOrBlank()) {
            put("targetAuthorId", targetAuthorId.take(128))
          }
          put("reason", reason.trim().ifBlank { "Objectionable content" }.take(300))
          put("createdAt", FieldValue.serverTimestamp())
        }
      db.collection("reports").document().set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, "reports")
      Result.failure(e)
    }
  }

  suspend fun deleteAccountAndCloudData(): Result<Unit> {
    return try {
      val user = Firebase.auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
      val uid = user.uid

      // 1. Delete user's private subcollections
      val subcollections = listOf("catches", "waypoints", "tackle", "guide_trips", "blocked")
      for (sub in subcollections) {
        val docs = db.collection("users").document(uid).collection(sub).get().await().documents
        for (chunk in docs.chunked(400)) {
          val batch = db.batch()
          chunk.forEach { batch.delete(it.reference) }
          batch.commit().await()
        }
      }

      // 2. Delete user's public community posts
      val posts =
        db.collection("community_catches")
          .whereEqualTo("visibility", "public")
          .whereEqualTo("authorId", uid)
          .get()
          .await()
          .documents
      for (chunk in posts.chunked(400)) {
        val batch = db.batch()
        chunk.forEach { batch.delete(it.reference) }
        batch.commit().await()
      }

      // 3. Delete Firebase Auth account (may throw FirebaseAuthRecentLoginRequiredException)
      user.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun deleteCommunityPost(postId: String): Result<Unit> {
    val path = "community_catches/$postId"
    return try {
      requireUserId()
      require(postId.isNotBlank())
      db.document(path).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun fetchLiveWeather(
    locationLabel: String,
    latitude: Double,
    longitude: Double,
    nowMillis: Long = System.currentTimeMillis(),
  ): WeatherConditions {
    LiveWeatherCache.get(latitude, longitude, nowMillis)?.let { cached ->
      return cached
    }
    return try {
      val live =
        NwsWeatherService.fetchUsWeatherOrNull(locationLabel, latitude, longitude)
          ?: run {
            val response = OpenMeteoClient.api.getForecast(latitude = latitude, longitude = longitude)
            SolunarCalculator.fromApiResponse(locationLabel, response)
          }
      if (live.isLive) {
        LiveWeatherCache.put(latitude, longitude, live, nowMillis)
      }
      live
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.w(TAG, "Weather fetch failed, using last good or offline solunar fallback: ${e.message}")
      LiveWeatherCache.peek(latitude, longitude)
        ?: SolunarCalculator.offlineFallback(locationLabel, latitude, longitude)
    }
  }

  /**
   * Re-encodes any captured/picked catch photo through [Bitmap.compress] so 100% of EXIF GPS,
   * camera serial, and timestamp metadata tags are stripped on save.
   */
  suspend fun copyPhotoToLocalStorage(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) { scrubAndSavePhotoToStorage(context, uri) }

  companion object {
    internal const val MAX_COMMUNITY_PHOTO_BASE64_CHARS = 180_000

    internal fun scrubAndSavePhotoToStorage(context: Context, uri: Uri): String? {
      return try {
        val dir = File(context.filesDir, "catch_photos").apply { mkdirs() }
        val outFile = File(dir, "catch_${UUID.randomUUID()}.jpg")
        val rotationDeg = readExifRotationDegrees(context, uri)
        val decoded = decodeScaledUriBitmap(context, uri, maxEdgePx = 1440, rotationDegrees = rotationDeg)
        if (decoded != null) {
          FileOutputStream(outFile).use { output ->
            decoded.compress(Bitmap.CompressFormat.JPEG, 86, output)
          }
          outFile.absolutePath
        } else {
          null
        }
      } catch (e: Exception) {
        Log.e(TAG, "Failed to save EXIF-scrubbed catch photo locally", e)
        null
      }
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float {
      return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
          val exif = ExifInterface(stream)
          when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
          }
        } ?: 0f
      } catch (_: Exception) {
        0f
      }
    }

    private fun decodeScaledUriBitmap(
      context: Context,
      uri: Uri,
      maxEdgePx: Int,
      rotationDegrees: Float,
    ): Bitmap? {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, bounds)
      }
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
      val longest = max(bounds.outWidth, bounds.outHeight)
      var sampleSize = 1
      while (longest / sampleSize > maxEdgePx * 2) {
        sampleSize *= 2
      }
      val raw =
        context.contentResolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, BitmapFactory.Options().apply { inSampleSize = sampleSize })
        } ?: return null

      val scale = (maxEdgePx.toFloat() / max(raw.width, raw.height).toFloat()).coerceAtMost(1f)
      if (scale >= 1f && rotationDegrees == 0f) return raw
      val matrix =
        Matrix().apply {
          if (scale < 1f) postScale(scale, scale)
          if (rotationDegrees != 0f) postRotate(rotationDegrees)
        }
      return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    }

    /**
     * Produces a compact EXIF-free JPEG Base64 thumbnail suitable for Anglers Club posts.
     * Re-encoding from decoded pixels guarantees zero EXIF GPS metadata.
     */
    internal fun encodeScrubbedThumbnailBase64(
      localPhotoPath: String?,
      maxEdgePx: Int = 460,
      initialQuality: Int = 72,
    ): String? {
      if (localPhotoPath.isNullOrBlank()) return null
      val file = File(localPhotoPath)
      if (!file.exists() || !file.isFile) return null
      return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val longest = max(bounds.outWidth, bounds.outHeight)
        var sampleSize = 1
        while (longest / sampleSize > maxEdgePx * 2) {
          sampleSize *= 2
        }
        val raw =
          BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sampleSize },
          ) ?: return null
        encodeBitmapToScrubbedBase64(raw, maxEdgePx = maxEdgePx, initialQuality = initialQuality)
      } catch (_: Exception) {
        null
      }
    }

    internal fun encodeBitmapToScrubbedBase64(
      source: Bitmap,
      maxEdgePx: Int = 460,
      initialQuality: Int = 72,
    ): String? {
      var edge = maxEdgePx
      var quality = initialQuality
      repeat(4) {
        val scale = (edge.toFloat() / max(source.width, source.height).toFloat()).coerceAtMost(1f)
        val scaled =
          if (scale < 1f) {
            Bitmap.createScaledBitmap(
              source,
              (source.width * scale).roundToInt().coerceAtLeast(1),
              (source.height * scale).roundToInt().coerceAtLeast(1),
              true,
            )
          } else {
            source
          }
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        if (b64.length <= MAX_COMMUNITY_PHOTO_BASE64_CHARS) {
          return b64
        }
        edge = (edge * 0.78f).roundToInt().coerceAtLeast(180)
        quality = (quality - 12).coerceAtLeast(45)
      }
      return null
    }
  }

  fun resolveCoarseLocation(context: Context): Pair<Double, Double>? {
    val fineGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarseGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (!fineGranted && !coarseGranted) return null
    return try {
      val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
      val providers = lm.getProviders(true)
      var best: Location? = null
      for (provider in providers) {
        @Suppress("MissingPermission")
        val loc = lm.getLastKnownLocation(provider) ?: continue
        if (best == null || loc.time > best.time || (loc.time == best.time && loc.accuracy < best.accuracy)) {
          best = loc
        }
      }
      best?.let { it.latitude to it.longitude }
    } catch (e: SecurityException) {
      Log.w(TAG, "Location permission missing", e)
      null
    }
  }

  suspend fun resolveFreshLocation(context: Context): Pair<Double, Double>? {
    val fineGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    val coarseGranted =
      ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED
    if (!fineGranted && !coarseGranted) return null

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
      if (lm != null) {
        val preferredProvider =
          when {
            lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
            fineGranted && lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> null
          }
        if (preferredProvider != null) {
          val fresh =
            withTimeoutOrNull(4_000L) {
              suspendCancellableCoroutine<Location?> { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                try {
                  @Suppress("MissingPermission")
                  lm.getCurrentLocation(
                    preferredProvider,
                    signal,
                    ContextCompat.getMainExecutor(context),
                  ) { loc ->
                    if (cont.isActive) cont.resume(loc)
                  }
                } catch (_: Exception) {
                  if (cont.isActive) cont.resume(null)
                }
              }
            }
          if (fresh != null) {
            return fresh.latitude to fresh.longitude
          }
        }
      }
    }
    return resolveCoarseLocation(context)
  }
}
