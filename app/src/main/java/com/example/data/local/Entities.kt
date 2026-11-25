package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

object FishingRegions {
  const val ALL = "All Regions"
  const val NORTHEAST = "Northeast & Mid-Atlantic"
  const val SOUTHEAST = "Southeast & Mid-South"
  const val GULF = "Gulf Coast & Texas"
  const val MIDWEST = "Midwest & Great Lakes"
  const val MOUNTAIN_WEST = "Mountain West & Plains"
  const val PACIFIC = "Pacific Coast & NW"
  const val OFFSHORE = "Offshore & Pelagic"

  val allOptions: List<String> =
    listOf(ALL, NORTHEAST, SOUTHEAST, GULF, MIDWEST, MOUNTAIN_WEST, PACIFIC, OFFSHORE)

  private val labelToCode =
    mapOf(
      NORTHEAST to "NE",
      SOUTHEAST to "SE",
      GULF to "GC",
      MIDWEST to "MW",
      MOUNTAIN_WEST to "MWEST",
      PACIFIC to "PAC",
      OFFSHORE to "OFF",
    )

  private val codeToShortLabel =
    mapOf(
      "NE" to "Northeast/Mid-Atl",
      "SE" to "Southeast/Mid-South",
      "GC" to "Gulf/Texas",
      "MW" to "Midwest/Great Lakes",
      "MWEST" to "Mountain West",
      "PAC" to "Pacific/NW",
      "OFF" to "Offshore",
    )

  fun matchesRegion(species: FishSpeciesEntity, selectedRegion: String): Boolean {
    if (selectedRegion == ALL || selectedRegion.isBlank()) return true
    val code = labelToCode[selectedRegion]
    if (code != null && species.regionTags.isNotBlank()) {
      val tokens = species.regionTags.split('|', ',', ';').map { it.trim().uppercase() }
      if (code in tokens || selectedRegion.uppercase() in tokens) return true
    }
    val text = "${species.regionTags} ${species.habitatRegions}".lowercase()
    return when (selectedRegion) {
      NORTHEAST ->
        listOf("northeast", "mid-atlantic", "atlantic", "pennsylvania", "delaware", "chesapeake", "new england", "contiguous us", "nationwide", "north america").any { it in text }
      SOUTHEAST ->
        listOf("southeast", "mid-south", "tennessee", "southern", "appalachian", "carolina", "georgia", "florida", "contiguous us", "nationwide", "north america").any { it in text }
      GULF ->
        listOf("gulf", "texas", "houston", "louisiana", "bayou", "florida", "contiguous us", "nationwide", "north america").any { it in text }
      MIDWEST ->
        listOf("midwest", "great lakes", "ohio", "mississippi", "central", "contiguous us", "nationwide", "north america").any { it in text }
      MOUNTAIN_WEST ->
        listOf("mountain", "rocky", "plains", "west", "colorado", "montana", "missouri", "contiguous us", "nationwide", "north america").any { it in text }
      PACIFIC ->
        listOf("pacific", "california", "oregon", "washington", "columbia", "alaska", "northwest", "contiguous us", "nationwide", "north america").any { it in text }
      OFFSHORE ->
        listOf("offshore", "pelagic", "canyon", "gulf stream", "deep", "ocean").any { it in text }
      else -> true
    }
  }

  fun displayRegionBadges(regionTags: String): List<String> {
    if (regionTags.isBlank()) return emptyList()
    return regionTags
      .split('|', ',', ';')
      .map { it.trim().uppercase() }
      .mapNotNull { codeToShortLabel[it] ?: it.takeIf { s -> s.length > 2 } }
      .distinct()
  }

  /**
   * Maps a focus label (e.g. "Philadelphia, PA", "Clarksville, TN", "Houston, TX")
   * or coordinates to the closest U.S. fishing region.
   */
  fun inferRegionFromLocation(locationLabel: String, lat: Double?, lon: Double?): String {
    val q = locationLabel.lowercase()
    when {
      listOf("philadelphia", "pennsylvania", ", pa", "new jersey", ", nj", "new york", ", ny", "delaware", ", de", "maryland", ", md", "chesapeake", "virginia", ", va", "massachusetts", "maine", "connecticut", "rhode island", "vermont", "new hampshire").any { it in q } ->
        return NORTHEAST
      listOf("houston", "galveston", "texas", ", tx", "louisiana", ", la", "mississippi", ", ms", "gulf", "corpus christi", "matagorda", "emerald coastal", "keys").any { it in q } ->
        return GULF
      listOf("clarksville", "tennessee", ", tn", "kentucky", ", ky", "north carolina", ", nc", "south carolina", ", sc", "georgia", ", ga", "alabama", ", al", "arkansas", ", ar", "florida", ", fl").any { it in q } ->
        return SOUTHEAST
      listOf("michigan", ", mi", "wisconsin", ", wi", "minnesota", ", mn", "ohio", ", oh", "illinois", ", il", "indiana", ", in", "iowa", ", ia", "missouri", ", mo", "great lakes").any { it in q } ->
        return MIDWEST
      listOf("california", ", ca", "oregon", ", or", "washington", ", wa", "alaska", ", ak", "seattle", "portland", "san diego", "san francisco", "driftwood", "clearwater").any { it in q } ->
        return PACIFIC
      listOf("colorado", ", co", "montana", ", mt", "wyoming", ", wy", "idaho", ", id", "utah", ", ut", "nevada", ", nv", "arizona", ", az", "new mexico", ", nm", "kansas", "nebraska", "dakota", "denver").any { it in q } ->
        return MOUNTAIN_WEST
    }
    if (lat != null && lon != null) {
      return when {
        lon <= -116.5 -> PACIFIC
        lon <= -99.5 -> MOUNTAIN_WEST
        lat <= 31.2 && lon in -99.5..-80.0 -> GULF
        lat >= 37.5 && lon >= -80.5 -> NORTHEAST
        lat >= 38.5 && lon in -99.5..-80.5 -> MIDWEST
        else -> SOUTHEAST
      }
    }
    return ALL
  }
}

@Entity(tableName = "fish_species")
data class FishSpeciesEntity(
  @PrimaryKey(autoGenerate = true) val id: Int = 0,
  val commonName: String,
  val scientificName: String,
  val family: String,
  val waterType: String, // "Freshwater", "Saltwater", "Brackish"
  val bodyShape: String, // "Torpedo", "Deep-Bodied", "Elongated", "Flat / Bottom", "Streamlined"
  val primaryColor: String, // "Olive / Green", "Silver / Chrome", "Bronze / Gold", "Red / Copper", "Blue / Steel", "Dark / Mottled"
  val pattern: String, // "Lateral Stripe", "Speckled / Spotted", "Vertical Bars", "Solid / Countershaded", "Mottled / Marbled"
  val avgWeightLbs: Double,
  val maxWeightLbs: Double,
  val avgLengthIn: Double,
  val optimalTempRangeF: String,
  val preferredDepthFt: String,
  val preferredStructure: String,
  val topLures: String,
  val identifyingTraits: String,
  val habitatRegions: String,
  val conservationNote: String,
  val regionTags: String = "", // Pipe-delimited region codes: "NE|SE|GC|MW|MWEST|PAC|OFF"
)
