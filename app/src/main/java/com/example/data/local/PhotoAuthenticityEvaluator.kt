package com.example.data.local

import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val TAG_AUTH = "PhotoAuthenticity"

data class PhotoAuthenticityReport(
  val isVerified: Boolean,
  val sha256Hash: String,
  val isLiveCameraCapture: Boolean,
  val hasCameraExif: Boolean,
  val hasEditorSoftwareTag: Boolean,
  val exifGpsStripped: Boolean,
  val summary: String,
)

object PhotoAuthenticityEvaluator {
  private val SUSPECT_SOFTWARE_MARKERS =
    listOf(
      "photoshop",
      "lightroom",
      "gimp",
      "snapseed",
      "canva",
      "midjourney",
      "dall-e",
      "stable diffusion",
      "firefly",
      "screenshot",
    )

  private val GPS_TAGS_TO_STRIP =
    listOf(
      ExifInterface.TAG_GPS_LATITUDE,
      ExifInterface.TAG_GPS_LATITUDE_REF,
      ExifInterface.TAG_GPS_LONGITUDE,
      ExifInterface.TAG_GPS_LONGITUDE_REF,
      ExifInterface.TAG_GPS_ALTITUDE,
      ExifInterface.TAG_GPS_ALTITUDE_REF,
      ExifInterface.TAG_GPS_TIMESTAMP,
      ExifInterface.TAG_GPS_DATESTAMP,
      ExifInterface.TAG_GPS_PROCESSING_METHOD,
      ExifInterface.TAG_GPS_AREA_INFORMATION,
    )

  suspend fun evaluateAndSanitize(
    localFile: File,
    sourceUri: Uri?,
    isFishDetectedByVision: Boolean? = null,
  ): PhotoAuthenticityReport =
    withContext(Dispatchers.IO) {
      var hasCameraExif = false
      var hasEditorSoftwareTag = false
      var exifGpsStripped = false

      val uriText = sourceUri?.toString().orEmpty()
      val isLiveCameraCapture =
        uriText.contains("camerax", ignoreCase = true) ||
          uriText.contains("catch_photo", ignoreCase = true) ||
          uriText.contains(".fileprovider", ignoreCase = true)

      try {
        val exif = ExifInterface(localFile.absolutePath)
        val make = exif.getAttribute(ExifInterface.TAG_MAKE).orEmpty().trim()
        val model = exif.getAttribute(ExifInterface.TAG_MODEL).orEmpty().trim()
        val dateOriginal = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL).orEmpty().trim()
        val software = exif.getAttribute(ExifInterface.TAG_SOFTWARE).orEmpty().trim()

        hasCameraExif = (make.isNotEmpty() || model.isNotEmpty()) && dateOriginal.isNotEmpty()
        hasEditorSoftwareTag =
          software.isNotEmpty() &&
            SUSPECT_SOFTWARE_MARKERS.any { marker -> software.contains(marker, ignoreCase = true) }

        var modifiedGps = false
        for (tag in GPS_TAGS_TO_STRIP) {
          if (exif.getAttribute(tag) != null) {
            exif.setAttribute(tag, null)
            modifiedGps = true
          }
        }
        if (modifiedGps) {
          exif.saveAttributes()
        }
        exifGpsStripped = true
      } catch (e: Exception) {
        Log.w(TAG_AUTH, "EXIF inspection/sanitization skipped for ${localFile.name}", e)
      }

      val sha256 = computeSha256(localFile)
      val fishCheckPassed = isFishDetectedByVision != false
      val provenancePassed = isLiveCameraCapture || hasCameraExif
      val isVerified = provenancePassed && !hasEditorSoftwareTag && fishCheckPassed

      val summary =
        when {
          !fishCheckPassed -> "Unverified: FishVision did not detect a fish in this photo."
          hasEditorSoftwareTag -> "Unverified: Photo editing or AI software tag detected in EXIF."
          isLiveCameraCapture -> "Verified live camera capture (EXIF GPS stripped)."
          hasCameraExif -> "Verified camera EXIF metadata (EXIF GPS stripped)."
          else -> "Unverified gallery upload: missing original camera EXIF metadata."
        }

      PhotoAuthenticityReport(
        isVerified = isVerified,
        sha256Hash = sha256,
        isLiveCameraCapture = isLiveCameraCapture,
        hasCameraExif = hasCameraExif,
        hasEditorSoftwareTag = hasEditorSoftwareTag,
        exifGpsStripped = exifGpsStripped,
        summary = summary,
      )
    }

  private fun computeSha256(file: File): String {
    return try {
      val digest = MessageDigest.getInstance("SHA-256")
      file.inputStream().use { input ->
        val buffer = ByteArray(8192)
        var read = input.read(buffer)
        while (read > 0) {
          digest.update(buffer, 0, read)
          read = input.read(buffer)
        }
      }
      digest.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
      Log.w(TAG_AUTH, "SHA-256 hashing failed", e)
      ""
    }
  }
}
