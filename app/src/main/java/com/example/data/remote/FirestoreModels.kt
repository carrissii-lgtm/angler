package com.example.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class CatchRecord(
  @DocumentId val id: String = "",
  val userId: String = "",
  val speciesName: String = "",
  val weightLbs: Double? = null,
  val lengthIn: Double? = null,
  val locationName: String = "",
  val latitude: Double? = null,
  val longitude: Double? = null,
  val mapChartId: String = "clearwater_reservoir",
  val relX: Double = 0.5,
  val relY: Double = 0.5,
  val rod: String = "",
  val reel: String = "",
  val line: String = "",
  val lure: String = "",
  val deepWater: Boolean = false,
  val depthFt: Long? = null,
  val hasSeaweed: Boolean = false,
  val waterTempF: Double? = null,
  val waterClarity: String = "Clear",
  val structureType: String = "Open Water",
  val weatherCondition: String = "Partly Cloudy",
  val airTempF: Double? = null,
  val windSpeedMph: Double? = null,
  val windDirection: String = "SW",
  val pressureInHg: Double? = null,
  val pressureTrend: String = "Steady",
  val moonPhase: String = "Waxing Gibbous",
  val localPhotoPath: String? = null,
  val notes: String = "",
  val sharedToCommunity: Boolean = false,
  val caughtAtMillis: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

fun CatchRecord.isCatchAndRelease(): Boolean = !notes.trimStart().startsWith("[KEPT]")

fun CatchRecord.displayNotes(): String =
  notes
    .trimStart()
    .removePrefix("[C&R]")
    .removePrefix("[KEPT]")
    .trim()

fun CommunityCatchPost.isCatchAndRelease(): Boolean = !notes.trimStart().startsWith("[KEPT]")

fun CommunityCatchPost.displayNotes(): String =
  notes
    .trimStart()
    .removePrefix("[C&R]")
    .removePrefix("[KEPT]")
    .trim()

fun parseDailyBagLimitCount(dailyBagLimit: String): Int? =
  Regex("""(\d+)""").find(dailyBagLimit)?.groupValues?.getOrNull(1)?.toIntOrNull()

@Keep
@IgnoreExtraProperties
data class WaypointPin(
  @DocumentId val id: String = "",
  val userId: String = "",
  val mapChartId: String = "clearwater_reservoir",
  val name: String = "",
  val waypointKind: String = "STRUCTURE", // "STRUCTURE", "FISHED", "WANT_TO_FISH"
  val structureType: String = "Rocky Reef",
  val bottomComposition: String = "Rock & Gravel",
  val depthFt: Long = 12L,
  val deepWater: Boolean = false,
  val hasSeaweed: Boolean = false,
  val relX: Double = 0.5,
  val relY: Double = 0.5,
  val latitude: Double = 38.9354,
  val longitude: Double = -120.0295,
  val notes: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class TackleItem(
  @DocumentId val id: String = "",
  val userId: String = "",
  val name: String = "",
  val category: String = "Soft Plastic",
  val colorPattern: String = "Green Pumpkin",
  val weightOz: String = "3/8 oz",
  val targetDepth: String = "MID", // "SHALLOW", "MID", "DEEP"
  val weedless: Boolean = false,
  val clarityMatch: String = "ALL", // "CLEAR", "STAINED", "MURKY", "ALL"
  val quantity: Long = 1L,
  val notes: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GuideTrip(
  @DocumentId val id: String = "",
  val userId: String = "",
  val captainOrOutfitter: String = "",
  val region: String = "",
  val targetSpecies: String = "",
  val tripDateLabel: String = "",
  val rating: Long = 5L,
  val notes: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CommunityCatchPost(
  @DocumentId val id: String = "",
  val authorId: String = "",
  val anglerName: String = "",
  val visibility: String = "public",
  val speciesName: String = "",
  val weightLbs: Double? = null,
  val lengthIn: Double? = null,
  val regionLabel: String = "",
  val mapChartId: String = "clearwater_reservoir",
  val relX: Double = 0.5,
  val relY: Double = 0.5,
  val fuzzedLat: Double? = null,
  val fuzzedLon: Double? = null,
  val coordinateFuzzed: Boolean = true,
  val verifiedCatch: Boolean = true,
  val photoBase64: String? = null,
  val rod: String = "",
  val reel: String = "",
  val line: String = "",
  val lure: String = "",
  val deepWater: Boolean = false,
  val hasSeaweed: Boolean = false,
  val weatherSummary: String = "",
  val notes: String = "",
  val caughtAtMillis: Long = 0L,
  val likesCount: Long = 0L,
  val likedBy: List<String> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class BuiltInStructure(
  val id: String,
  val name: String,
  val structureType: String,
  val bottomComposition: String,
  val depthFt: Int,
  val deepWater: Boolean,
  val hasSeaweed: Boolean,
  val relX: Float,
  val relY: Float,
  val recommendedLures: String,
  val notes: String,
)

data class RegulatorySummary(
  val regionAgency: String,
  val seasonStatus: String,
  val slotLimitNote: String,
  val dailyBagLimit: String,
  val sanctuaryNote: String,
)

data class BoatRampAccess(
  val id: String,
  val name: String,
  val accessType: String, // "Public Boat Ramp", "Kayak Launch", "Shoreline Trail"
  val relX: Float,
  val relY: Float,
  val notes: String,
)

data class QuietWaterIntel(
  val id: String,
  val title: String,
  val intelType: String, // "STOCKING", "BIO_SURVEY", "HABITAT"
  val speciesOrTarget: String,
  val scheduleOrDate: String,
  val depthFt: Int,
  val relX: Float,
  val relY: Float,
  val summary: String,
)

data class SpeciesRegulationRule(
  val speciesName: String,
  val waterType: String, // "Freshwater" | "Saltwater"
  val minLengthIn: Double?,
  val maxLengthIn: Double?,
  val slotProtected: Boolean = false, // true = protected inside [min..max] (e.g. 14"-18" release)
  val seasonOpen: Boolean = true,
  val dailyBagLimit: String,
  val ruleSummary: String,
  val specialException: String = "",
) {
  fun evaluateLength(lengthIn: Double): Pair<String, String> {
    if (!seasonOpen) {
      return "CLOSED / C&R" to "Season closed — release immediately with wet hands."
    }
    if (slotProtected && minLengthIn != null && maxLengthIn != null) {
      return if (lengthIn in minLengthIn..maxLengthIn) {
        "PROTECTED SLOT" to "Inside ${minLengthIn.toInt()}\"–${maxLengthIn.toInt()}\" protected slot. Release required."
      } else if (lengthIn < minLengthIn) {
        "LEGAL (UNDER SLOT)" to "Harvestable under ${minLengthIn.toInt()}\" limit • Bag: $dailyBagLimit."
      } else {
        "LEGAL TROPHY" to "Above ${maxLengthIn.toInt()}\" slot • Verify 1-trophy-per-day cap."
      }
    }
    if (minLengthIn != null && lengthIn < minLengthIn) {
      return "UNDER SIZE" to "Minimum ${minLengthIn.toInt()}\" required (${String.format("%.1f", minLengthIn - lengthIn)}\" short)."
    }
    if (maxLengthIn != null && lengthIn > maxLengthIn) {
      return "OVER SLOT" to "Exceeds ${maxLengthIn.toInt()}\" max slot — release immediately."
    }
    return "LEGAL" to "Meets size rule • Bag limit: $dailyBagLimit."
  }
}

data class WaterBodyChart(
  val id: String,
  val name: String,
  val waterType: String,
  val centerLat: Double,
  val centerLon: Double,
  val maxDepthFt: Int,
  val tidalWater: Boolean,
  val regulations: RegulatorySummary,
  val builtInStructures: List<BuiltInStructure>,
  val boatRamps: List<BoatRampAccess> = emptyList(),
  val quietWaterIntel: List<QuietWaterIntel> = emptyList(),
  val speciesRules: List<SpeciesRegulationRule> = emptyList(),
)

object OfflineCharts {
  val charts: List<WaterBodyChart> = listOf(
    WaterBodyChart(
      id = "clearwater_reservoir",
      name = "Clearwater Reservoir",
      waterType = "Freshwater",
      centerLat = 38.9354,
      centerLon = -120.0295,
      maxDepthFt = 54,
      tidalWater = false,
      regulations = RegulatorySummary(
        regionAgency = "Mountain Basin Wildlife Dept.",
        seasonStatus = "Open Year-Round",
        slotLimitNote = "Bass 12\" min • Trout 14\"–18\" protected slot",
        dailyBagLimit = "5 Bass / 3 Trout combined",
        sanctuaryNote = "North Spawning Marsh: Catch & Release Only (Mar–Jun)",
      ),
      builtInStructures = listOf(
        BuiltInStructure(
          id = "cw_timber",
          name = "North Timber Cove",
          structureType = "Submerged Timber",
          bottomComposition = "Timber & Brush",
          depthFt = 14,
          deepWater = false,
          hasSeaweed = true,
          relX = 0.28f,
          relY = 0.30f,
          recommendedLures = "Texas-rigged Senko, Weedless Jig",
          notes = "Flooded standing pines on 14 ft shelf with scattered bottom weeds.",
        ),
        BuiltInStructure(
          id = "cw_reef",
          name = "Sunken Granite Reef",
          structureType = "Rocky Reef",
          bottomComposition = "Rock & Gravel",
          depthFt = 26,
          deepWater = true,
          hasSeaweed = false,
          relX = 0.54f,
          relY = 0.48f,
          recommendedLures = "Green Pumpkin Ned Rig, Deep Crankbait",
          notes = "Clean rock hump rising from 40 ft basin; prime smallmouth drop-off.",
        ),
        BuiltInStructure(
          id = "cw_grass",
          name = "South Grass Flat",
          structureType = "Weed Bed",
          bottomComposition = "Grass & Lily",
          depthFt = 6,
          deepWater = false,
          hasSeaweed = true,
          relX = 0.72f,
          relY = 0.68f,
          recommendedLures = "Hollow-Body Frog, Weedless Spoon",
          notes = "Dense submerged seaweed floor in shallow bay.",
        ),
        BuiltInStructure(
          id = "cw_channel",
          name = "Old Creek Channel Bend",
          structureType = "Creek Channel",
          bottomComposition = "Sand & Shell",
          depthFt = 42,
          deepWater = true,
          hasSeaweed = false,
          relX = 0.42f,
          relY = 0.74f,
          recommendedLures = "Dropshot Minnow, Blade Bait",
          notes = "Sharp deep channel bend holding suspended fish.",
        ),
      ),
      boatRamps = listOf(
        BoatRampAccess(
          id = "cw_ramp_north",
          name = "North Basin Public Ramp",
          accessType = "Concrete 2-Lane Ramp • Trailer Parking",
          relX = 0.18f,
          relY = 0.22f,
          notes = "Free public launch with fish cleaning station & NOAA weather kiosk.",
        ),
        BoatRampAccess(
          id = "cw_kayak_south",
          name = "South Cove Kayak Access",
          accessType = "Kayak / Shoreline Access",
          relX = 0.80f,
          relY = 0.78f,
          notes = "Protected launch sheltered from afternoon SW chop.",
        ),
      ),
      quietWaterIntel = listOf(
        QuietWaterIntel(
          id = "cw_qw_stock",
          title = "Catchable Rainbow Trout Stocking",
          intelType = "STOCKING",
          speciesOrTarget = "Rainbow Trout (2,400 @ 10–12\")",
          scheduleOrDate = "Bi-weekly Fridays • North Ramp",
          depthFt = 12,
          relX = 0.24f,
          relY = 0.26f,
          summary = "State hatchery truck plants 2,400 catchable trout along North Basin cove.",
        ),
        QuietWaterIntel(
          id = "cw_qw_bio",
          title = "Fall Electrofishing Survey",
          intelType = "BIO_SURVEY",
          speciesOrTarget = "Smallmouth & Walleye High Density",
          scheduleOrDate = "Biologist CPUE: 48 fish/hr",
          depthFt = 22,
          relX = 0.56f,
          relY = 0.44f,
          summary = "Biologists documented strong 15–19\" smallmouth & walleye holding on granite breaklines.",
        ),
        QuietWaterIntel(
          id = "cw_qw_hab",
          title = "Submerged Cedar Brush Cribs (x6)",
          intelType = "HABITAT",
          speciesOrTarget = "Crappie & Largemouth Cover",
          scheduleOrDate = "Installed State Habitat Program",
          depthFt = 16,
          relX = 0.36f,
          relY = 0.52f,
          summary = "GPS-marked brush piles holding baitfish & spring crappie schools.",
        ),
      ),
      speciesRules = listOf(
        SpeciesRegulationRule(
          speciesName = "Largemouth Bass",
          waterType = "Freshwater",
          minLengthIn = 12.0,
          maxLengthIn = null,
          dailyBagLimit = "5/day",
          ruleSummary = "12\" minimum length • 5 fish daily combined with Smallmouth",
          specialException = "North Spawning Marsh C&R only Mar 1–Jun 15",
        ),
        SpeciesRegulationRule(
          speciesName = "Smallmouth Bass",
          waterType = "Freshwater",
          minLengthIn = 12.0,
          maxLengthIn = null,
          dailyBagLimit = "5/day",
          ruleSummary = "12\" minimum length • 5 fish daily combined",
          specialException = "Barbless artificials recommended on deep granite reefs",
        ),
        SpeciesRegulationRule(
          speciesName = "Rainbow Trout",
          waterType = "Freshwater",
          minLengthIn = 14.0,
          maxLengthIn = 18.0,
          slotProtected = true,
          dailyBagLimit = "3/day",
          ruleSummary = "14\"–18\" protected slot release • Keep up to 3 outside slot",
          specialException = "Max 1 fish over 18\"",
        ),
        SpeciesRegulationRule(
          speciesName = "Walleye",
          waterType = "Freshwater",
          minLengthIn = 15.0,
          maxLengthIn = null,
          dailyBagLimit = "4/day",
          ruleSummary = "15\" minimum • 4 fish daily limit",
        ),
      ),
    ),
    WaterBodyChart(
      id = "driftwood_river",
      name = "Driftwood River Bend",
      waterType = "Freshwater",
      centerLat = 44.0582,
      centerLon = -121.3153,
      maxDepthFt = 32,
      tidalWater = false,
      regulations = RegulatorySummary(
        regionAgency = "Cascade River Commission",
        seasonStatus = "Open (Barbless Hooks in Upper Reach)",
        slotLimitNote = "Native Trout Catch & Release • Hatchery Keep 2",
        dailyBagLimit = "2 Hatchery Trout / 5 Warmwater",
        sanctuaryNote = "Cold Spring Feeder Creek: Closed All Year",
      ),
      builtInStructures = listOf(
        BuiltInStructure(
          id = "dr_bridge",
          name = "Bridge Piling Eddy",
          structureType = "Bridge / Dam",
          bottomComposition = "Rock & Gravel",
          depthFt = 19,
          deepWater = true,
          hasSeaweed = false,
          relX = 0.38f,
          relY = 0.42f,
          recommendedLures = "Hair Jig, Inline Spinner, Deep Jerkbait",
          notes = "Scour hole behind center piling with clean cobble bottom.",
        ),
        BuiltInStructure(
          id = "dr_weeds",
          name = "Willow Weed Eddy",
          structureType = "Weed Bed",
          bottomComposition = "Grass & Lily",
          depthFt = 5,
          deepWater = false,
          hasSeaweed = true,
          relX = 0.68f,
          relY = 0.56f,
          recommendedLures = "Weedless Swimbait, Dry Fly",
          notes = "Shallow slackwater with thick river grass on bottom.",
        ),
      ),
      boatRamps = listOf(
        BoatRampAccess(
          id = "dr_ramp_drift",
          name = "Upper Drift Boat Launch",
          accessType = "Public Drift & Carry-In Launch",
          relX = 0.22f,
          relY = 0.30f,
          notes = "USGS river gauge station 200 yds upstream; public shoreline trail.",
        ),
      ),
      quietWaterIntel = listOf(
        QuietWaterIntel(
          id = "dr_qw_stock",
          title = "Hatchery Summer Steelhead Plant",
          intelType = "STOCKING",
          speciesOrTarget = "Hatchery Rainbow / Steelhead (1,800 fish)",
          scheduleOrDate = "Monthly Thu drops • Drift Launch",
          depthFt = 10,
          relX = 0.28f,
          relY = 0.34f,
          summary = "Fin-clipped hatchery trout stack in tailouts just below Upper Launch.",
        ),
        QuietWaterIntel(
          id = "dr_qw_bio",
          title = "Cold-Water Riffle Snorkel Survey",
          intelType = "BIO_SURVEY",
          speciesOrTarget = "Native Redband Trout & Sculpin Forage",
          scheduleOrDate = "Temp refugia: 54°F spring seep",
          depthFt = 8,
          relX = 0.46f,
          relY = 0.48f,
          summary = "High trout concentration holding behind bridge scour boulders and current seams.",
        ),
        QuietWaterIntel(
          id = "dr_qw_hab",
          title = "Engineered Rootwad Lunker Structures",
          intelType = "HABITAT",
          speciesOrTarget = "Trout & Smallmouth Ambush Pocket",
          scheduleOrDate = "Installed River Watershed Trust",
          depthFt = 7,
          relX = 0.60f,
          relY = 0.62f,
          summary = "Anchored timber cribs creating slack eddies next to fast main current.",
        ),
      ),
      speciesRules = listOf(
        SpeciesRegulationRule(
          speciesName = "Rainbow Trout",
          waterType = "Freshwater",
          minLengthIn = 8.0,
          maxLengthIn = 16.0,
          dailyBagLimit = "2 Hatchery Only",
          ruleSummary = "Adipose fin-clipped hatchery only • Wild trout Catch & Release",
          specialException = "Single barbless hooks required in Upper Reach",
        ),
        SpeciesRegulationRule(
          speciesName = "Brown Trout",
          waterType = "Freshwater",
          minLengthIn = 12.0,
          maxLengthIn = 20.0,
          seasonOpen = true,
          dailyBagLimit = "1/day",
          ruleSummary = "12\"–20\" harvest window • Catch & release recommended",
        ),
        SpeciesRegulationRule(
          speciesName = "Smallmouth Bass",
          waterType = "Freshwater",
          minLengthIn = null,
          maxLengthIn = null,
          dailyBagLimit = "5/day",
          ruleSummary = "Open year-round • No minimum size on river warmwater stretch",
        ),
      ),
    ),
    WaterBodyChart(
      id = "emerald_shoals",
      name = "Emerald Coastal Shoals",
      waterType = "Saltwater",
      centerLat = 24.7145,
      centerLon = -81.0903,
      maxDepthFt = 58,
      tidalWater = true,
      regulations = RegulatorySummary(
        regionAgency = "Coastal Marine Fisheries",
        seasonStatus = "Redfish Open • Snook Seasonal Check",
        slotLimitNote = "Redfish 18\"–27\" slot • Seatrout 15\"–19\"",
        dailyBagLimit = "2 Redfish / 3 Seatrout",
        sanctuaryNote = "Coral Grass Sanctuary Zone (SE Corner): No Anchoring",
      ),
      builtInStructures = listOf(
        BuiltInStructure(
          id = "es_flat",
          name = "Turtle Grass Bar",
          structureType = "Weed Bed",
          bottomComposition = "Grass & Lily",
          depthFt = 4,
          deepWater = false,
          hasSeaweed = true,
          relX = 0.34f,
          relY = 0.38f,
          recommendedLures = "Gold Weedless Spoon, Popping Cork + Shrimp",
          notes = "Shallow turtle grass flat feeding redfish on incoming tide.",
        ),
        BuiltInStructure(
          id = "es_wreck",
          name = "Outer Shipwreck Ledge",
          structureType = "Artificial Wreck",
          bottomComposition = "Sand & Shell",
          depthFt = 48,
          deepWater = true,
          hasSeaweed = false,
          relX = 0.70f,
          relY = 0.65f,
          recommendedLures = "Bucktail Jig, Vertical Metal Jig",
          notes = "Deep 48 ft wreck on clean sand apron; snapper & cobia.",
        ),
      ),
      boatRamps = listOf(
        BoatRampAccess(
          id = "es_ramp_marina",
          name = "Emerald Channel Boat Basin",
          accessType = "Public Saltwater Ramp & Washdown",
          relX = 0.20f,
          relY = 0.25f,
          notes = "Deep-water concrete ramp accessible at low tide; NOAA tide staff on pier.",
        ),
        BoatRampAccess(
          id = "es_kayak_mangrove",
          name = "Mangrove Creek Launch",
          accessType = "Shoreline & Kayak Launch",
          relX = 0.44f,
          relY = 0.22f,
          notes = "Direct paddle access to Turtle Grass flat inside 10 minutes.",
        ),
      ),
      quietWaterIntel = listOf(
        QuietWaterIntel(
          id = "es_qw_bio",
          title = "Seagrass Juvenile Redfish Seine Survey",
          intelType = "BIO_SURVEY",
          speciesOrTarget = "Slot Redfish & Spotted Seatrout",
          scheduleOrDate = "Survey Peak: Incoming 2h Tide",
          depthFt = 4,
          relX = 0.36f,
          relY = 0.44f,
          summary = "Biologists logged dense shrimp/pinfish forage along Turtle Grass transition.",
        ),
        QuietWaterIntel(
          id = "es_qw_hab",
          title = "State Artificial Reef Ball Cluster #4",
          intelType = "HABITAT",
          speciesOrTarget = "Mangrove Snapper, Gag Grouper & Cobia",
          scheduleOrDate = "42 Concrete Reef Modules",
          depthFt = 38,
          relX = 0.64f,
          relY = 0.58f,
          summary = "Permitted reef array holding bait balls & migrating pelagic predators.",
        ),
      ),
      speciesRules = listOf(
        SpeciesRegulationRule(
          speciesName = "Red Drum (Redfish)",
          waterType = "Saltwater",
          minLengthIn = 18.0,
          maxLengthIn = 27.0,
          dailyBagLimit = "2/day",
          ruleSummary = "18\"–27\" strict slot • Zero harvest outside slot",
          specialException = "No anchoring over Coral Grass Sanctuary",
        ),
        SpeciesRegulationRule(
          speciesName = "Spotted Seatrout",
          waterType = "Saltwater",
          minLengthIn = 15.0,
          maxLengthIn = 19.0,
          dailyBagLimit = "3/day",
          ruleSummary = "15\"–19\" slot limit • 1 over 19\" per vessel",
        ),
        SpeciesRegulationRule(
          speciesName = "Snook",
          waterType = "Saltwater",
          minLengthIn = 28.0,
          maxLengthIn = 32.0,
          seasonOpen = false,
          dailyBagLimit = "0/day (Seasonal C&R)",
          ruleSummary = "28\"–32\" slot when open • Currently Catch & Release Only",
          specialException = "Support belly horizontally before release",
        ),
        SpeciesRegulationRule(
          speciesName = "Mangrove Snapper",
          waterType = "Saltwater",
          minLengthIn = 10.0,
          maxLengthIn = null,
          dailyBagLimit = "5/day",
          ruleSummary = "10\" minimum length • 5 fish aggregate snapper bag",
        ),
      ),
    ),
  )

  fun findChart(id: String): WaterBodyChart =
    charts.firstOrNull { it.id == id } ?: charts.first()

  fun allRegulationRulesForChart(chart: WaterBodyChart): List<SpeciesRegulationRule> {
    val others = charts.filter { it.id != chart.id }.flatMap { it.speciesRules }
    return (chart.speciesRules + others).distinctBy { "${it.speciesName}_${it.waterType}" }
  }
}
