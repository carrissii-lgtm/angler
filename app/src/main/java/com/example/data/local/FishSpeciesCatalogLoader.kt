package com.example.data.local

import android.content.Context
import android.net.Uri
import android.util.Log
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val CATALOG_TAG = "FishCatalogLoader"

object FishSpeciesCatalogLoader {

  suspend fun loadBundledCatalog(context: Context): List<FishSpeciesEntity> =
    withContext(Dispatchers.IO) {
      try {
        context.assets.open("us_fish_catalog.tsv").use { stream ->
          val lines = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readLines()
          val parsed = parseDelimitedLines(lines, delimiter = '\t')
          if (parsed.isNotEmpty()) parsed else FishSpeciesSeedData.allSpecies
        }
      } catch (e: Exception) {
        Log.w(CATALOG_TAG, "Falling back to built-in Kotlin seed list", e)
        FishSpeciesSeedData.allSpecies
      }
    }

  /**
   * Parses external CSV or TSV checklists (such as the full 989-species AFS/FishBase/USGS
   * contiguous U.S. freshwater checklist) using flexible header matching.
   */
  suspend fun parseExternalCatalogUri(
    context: Context,
    uri: Uri,
  ): Result<List<FishSpeciesEntity>> =
    withContext(Dispatchers.IO) {
      try {
        val stream =
          context.contentResolver.openInputStream(uri)
            ?: return@withContext Result.failure(IllegalStateException("Could not open selected catalog file."))
        stream.use { input ->
          val lines = BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readLines()
          val firstNonBlank = lines.firstOrNull { it.isNotBlank() } ?: ""
          val delimiter = if (firstNonBlank.count { it == '\t' } >= 2) '\t' else ','
          val parsed = parseDelimitedLines(lines, delimiter = delimiter)
          Result.success(parsed)
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private fun parseDelimitedLines(
    lines: List<String>,
    delimiter: Char,
  ): List<FishSpeciesEntity> {
    val nonBlank = lines.filter { it.isNotBlank() }
    if (nonBlank.size < 2) return emptyList()

    val headers =
      splitLine(nonBlank.first(), delimiter).map {
        it.trim().lowercase().replace(" ", "").replace("_", "").replace("-", "")
      }

    fun col(vararg aliases: String): Int =
      headers.indexOfFirst { h -> aliases.any { a -> h == a || h.contains(a) } }

    val idxCommon = col("commonname", "englishname", "speciesname", "name", "fbname").takeIf { it >= 0 } ?: 0
    val idxSci = col("scientificname", "species", "binomial", "latin").takeIf { it >= 0 } ?: 1
    val idxFamily = col("family").takeIf { it >= 0 } ?: 2
    val idxWater = col("watertype", "habitat", "salinity")
    val idxShape = col("bodyshape", "shape")
    val idxColor = col("primarycolor", "color")
    val idxPattern = col("pattern")
    val idxAvgWt = col("avgweightlbs", "avgweight")
    val idxMaxWt = col("maxweightlbs", "maxweight")
    val idxAvgLen = col("avglengthin", "length")
    val idxTemp = col("optimaltemprangef", "temp")
    val idxDepth = col("preferreddepthft", "depth")
    val idxStruct = col("preferredstructure", "structure")
    val idxLures = col("toplures", "lures", "bait")
    val idxTraits = col("identifyingtraits", "traits", "description")
    val idxHabitat = col("habitatregions", "region", "distribution", "states", "drainage")
    val idxRegionTags = col("regiontags", "regioncodes")
    val idxNotes = col("conservationnote", "notes", "status")

    val results = mutableListOf<FishSpeciesEntity>()
    val seenNames = HashSet<String>()

    for (lineIdx in 1 until nonBlank.size) {
      val cols = splitLine(nonBlank[lineIdx], delimiter)
      val common = cols.getOrNull(idxCommon)?.trim().orEmpty()
      val sci = cols.getOrNull(idxSci)?.trim().orEmpty()
      if (common.isBlank() && sci.isBlank()) continue
      val displayCommon = common.ifBlank { sci }
      val key = displayCommon.lowercase()
      if (!seenNames.add(key)) continue

      val family = cols.getOrNull(idxFamily)?.trim().orEmpty().ifBlank { "Freshwater Fishes" }
      val waterRaw = if (idxWater >= 0) cols.getOrNull(idxWater)?.trim().orEmpty() else ""
      val waterType =
        when {
          waterRaw.contains("salt", true) || waterRaw.contains("marine", true) -> "Saltwater"
          waterRaw.contains("brack", true) || waterRaw.contains("estuar", true) -> "Brackish"
          else -> "Freshwater"
        }
      val habitatText =
        if (idxHabitat >= 0) cols.getOrNull(idxHabitat)?.trim().orEmpty().ifBlank { "Contiguous United States" }
        else "Contiguous United States"
      val explicitTags = if (idxRegionTags >= 0) cols.getOrNull(idxRegionTags)?.trim().orEmpty() else ""
      val regionTags =
        explicitTags.ifBlank { inferRegionTagsFromText(habitatText, waterType) }

      results +=
        FishSpeciesEntity(
          commonName = displayCommon,
          scientificName = sci.ifBlank { displayCommon },
          family = family,
          waterType = waterType,
          bodyShape = (if (idxShape >= 0) cols.getOrNull(idxShape)?.trim() else null).orEmpty().ifBlank { "Torpedo" },
          primaryColor = (if (idxColor >= 0) cols.getOrNull(idxColor)?.trim() else null).orEmpty().ifBlank { "Olive / Green" },
          pattern = (if (idxPattern >= 0) cols.getOrNull(idxPattern)?.trim() else null).orEmpty().ifBlank { "Solid / Countershaded" },
          avgWeightLbs = (if (idxAvgWt >= 0) cols.getOrNull(idxAvgWt)?.trim()?.toDoubleOrNull() else null) ?: 0.5,
          maxWeightLbs = (if (idxMaxWt >= 0) cols.getOrNull(idxMaxWt)?.trim()?.toDoubleOrNull() else null) ?: 2.0,
          avgLengthIn = (if (idxAvgLen >= 0) cols.getOrNull(idxAvgLen)?.trim()?.toDoubleOrNull() else null) ?: 8.0,
          optimalTempRangeF = (if (idxTemp >= 0) cols.getOrNull(idxTemp)?.trim() else null).orEmpty().ifBlank { "58–74°F" },
          preferredDepthFt = (if (idxDepth >= 0) cols.getOrNull(idxDepth)?.trim() else null).orEmpty().ifBlank { "2–15 ft" },
          preferredStructure = (if (idxStruct >= 0) cols.getOrNull(idxStruct)?.trim() else null).orEmpty().ifBlank { "Streams, Runs & Lakes" },
          topLures = (if (idxLures >= 0) cols.getOrNull(idxLures)?.trim() else null).orEmpty().ifBlank { "Micro Jig, Small Spinner, Live Bait" },
          identifyingTraits =
            (if (idxTraits >= 0) cols.getOrNull(idxTraits)?.trim() else null)
              .orEmpty()
              .ifBlank { "Cataloged $waterType species in family $family ($sci)." },
          habitatRegions = habitatText,
          conservationNote =
            (if (idxNotes >= 0) cols.getOrNull(idxNotes)?.trim() else null)
              .orEmpty()
              .ifBlank { "Check local state wildlife regulations before harvesting." },
          regionTags = regionTags,
        )
    }
    return results
  }

  private fun inferRegionTagsFromText(habitatText: String, waterType: String): String {
    val q = habitatText.lowercase()
    val tags = mutableListOf<String>()
    if (listOf("northeast", "mid-atlantic", "atlantic", "pennsylvania", "new york", "new england", "delaware", "chesapeake", "virginia", "contiguous us", "nationwide").any { it in q }) {
      tags += "NE"
    }
    if (listOf("southeast", "mid-south", "tennessee", "southern", "appalachian", "carolina", "georgia", "alabama", "florida", "contiguous us", "nationwide").any { it in q }) {
      tags += "SE"
    }
    if (listOf("gulf", "texas", "louisiana", "mississippi", "bayou", "contiguous us", "nationwide").any { it in q }) {
      tags += "GC"
    }
    if (listOf("midwest", "great lakes", "ohio", "mississippi", "illinois", "michigan", "minnesota", "wisconsin", "missouri", "contiguous us", "nationwide").any { it in q }) {
      tags += "MW"
    }
    if (listOf("mountain", "rocky", "plains", "colorado", "montana", "utah", "idaho", "kansas", "nebraska", "west", "contiguous us", "nationwide").any { it in q }) {
      tags += "MWEST"
    }
    if (listOf("pacific", "california", "oregon", "washington", "columbia", "alaska", "northwest", "contiguous us", "nationwide").any { it in q }) {
      tags += "PAC"
    }
    if (waterType == "Saltwater" && listOf("offshore", "pelagic", "ocean", "canyon").any { it in q }) {
      tags += "OFF"
    }
    return tags.distinct().joinToString("|").ifBlank { "NE|SE|GC|MW|MWEST|PAC" }
  }

  private fun splitLine(line: String, delimiter: Char): List<String> {
    if (delimiter == '\t') return line.split('\t')
    val out = mutableListOf<String>()
    val cur = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val ch = line[i]
      when {
        ch == '"' -> {
          if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
            cur.append('"')
            i++
          } else {
            inQuotes = !inQuotes
          }
        }
        ch == delimiter && !inQuotes -> {
          out += cur.toString()
          cur.setLength(0)
        }
        else -> cur.append(ch)
      }
      i++
    }
    out += cur.toString()
    return out
  }
}
