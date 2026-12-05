# Angler Command status & review notes (updated 2026-11-26)

Synced `main` to `v1.0.8` (`versionCode = 8`, `applicationId = "com.angleriq.app"`).

## Resolved since 281b265
- [x] `app/google-services.json` added and `applicationId` updated to `com.angleriq.app` (`51377fe`)
- [x] `./gradlew` wrapper added (`648c583`)
- [x] Billing upgraded to Play Billing 8.x (`51377fe`) with `angleriq_pro_monthly`, `angleriq_pro_annual`, and `angleriq_pro_lifetime`
- [x] Paywall gate switch, auto-renewal disclosures, and manage/cancel links updated (`51377fe`)
- [x] NWS weather integration + 15-minute live weather caching (`51377fe`, `280efb1`)
- [x] Community UGC report/block/moderation and in-app account deletion (`51377fe`)
- [x] Privacy Policy & Account Deletion docs rewritten from actual app behavior (`6fb4231`)
- [x] OpenStreetMap Overpass nearby-water pins, Hybrid default map, offline last-good cache (`bbcdb7d`)
- [x] Debug App Check seeding fix & unit tests for `LastGoodSpotCache`, `OverpassNearbyWaters`, `SpotIntelFallback` (`3b3e18d`, `bbcdb7d`)

## Remaining for Play Store & Launch
- [ ] Configure release signing keystore (debug build & unit tests are ready)
- [ ] Create the 3 SKUs (`angleriq_pro_monthly`, `angleriq_pro_annual`, `angleriq_pro_lifetime`) in Google Play Console with live pricing
- [ ] Host `docs/privacy-policy.html` and `docs/delete-account.html` at a public HTTPS URL and link them in Play Console
- [ ] Upload `play-store-icon-512x512.png` and store listing assets

## Planned Founders / Creator & Kickstarter Features
- **Creator Promo / Referral Codes:** Track creator signups (e.g., `MDLR`, `RXANGLER`, `TROUTESUPPORT`) and attribute revenue share or Kickstarter Founders redemptions.
- **Founders Badge & Redemption Flow:** Unlock `angleriq_pro_lifetime` + an in-app **Founders Badge** for Kickstarter backers ($59 Super Early Bird, $75 Founders Lifetime, $129 2-Pack).
- **Poach-Proof Creator / Guide Trip Packs:** Let creators share condition breakdowns and `OfflineTripPack`s with private Patreon/group members without exposing exact GPS pins publicly.

## UI & Feature Walkthrough Punch List (2026-11-26)
- [x] 1. **Front Map UI — "Wow Factor at a Glance" & Closer Initial Zoom (`StructureMapScreen.kt`, `RealWorldMapView.kt`, `AnglerViewModel.kt`):**
   - Surfaced **Front Bite HUD** strip showing **Peak Bite Window** (*when*) + **Condition-Driven Bite Pace** (*how*, e.g. `Cold • Slow Finesse Bite` vs. `Warming Pre-Front • Fast Aggressive Bite`) + 1-tap `+ Log` right on the front map screen.
   - Increased initial/GPS/search map camera zoom to `14.0–14.5` for immediate waterway detail.
- [x] 2. **Crisp Hybrid Map (`RealWorldMapView.kt`):**
   - Replaced sluggish 3-layer Hybrid stack and blurred DPI tile stretching with sharp `World_Imagery` (maxZoom 19) + single transparent `World_Boundaries_and_Places` overlay and calibrated `tilesScaleFactor`.
- [x] 3. **Instant Spot Intel Disk Cache (`AnglerViewModel.kt`):**
   - Checked `lastGoodOsmFallback` on disk immediately before launching network requests so reopening Spot Intel loads in **0s** with zero blocking spinner.
- [x] 4. **Real 7-Day NWS Weather & Bite Window Order (`NwsWeatherService.kt`, `WeatherTideSolunarSheet.kt`):**
   - Parsed NWS 14-period (7-day daytime+nighttime) `forecast` highs/lows, wind, precip, and nearest station barometric pressure/trend (smoothly extending days 8–10 from day 7).
   - Moved **Best Bite Windows** & **Solunar Feeding Windows** right below the Bite Score hero card.
- [x] 5. **Catches Layout & EXIF-Scrubbed Anglers Club Photos (`CatchLogScreen.kt`, `LogCatchSheet.kt`, `CommunityScreen.kt`, `AnglerRepository.kt`, `FirestoreModels.kt`, `firestore.rules`):**
   - Increased bottom list `contentPadding` (`128.dp + navigationBars`) so FABs never cover the bottom card.
   - Re-encoded saved catch photos via `Bitmap.compress` (stripping 100% of GPS/EXIF metadata) and added optional `photoBase64` thumbnails to Anglers Club feed & leaderboard.
- [x] 6. **Fish ID Prompt Cleanup & Gemini Quota Guard (`VoiceGuideSection.kt`, `StructureMapScreen.kt`, `FishingGuideAiRepository.kt`, `FishVisionRepository.kt`):**
   - Removed hardcoded `"McGregor Square"` prompt chips/placeholders in favor of local fish/water/condition quick chips and added per-session fair-use guard (`AiFairUseGuard`).
- [x] 7. **Smart Tackle Box — Snap-a-Lure Scanner & Real Studio Lure Photos (`TackleAndGuidesScreen.kt`, `FishingGuideAiRepository.kt`, `AnglerViewModel.kt`, `res/drawable-nodpi/lure_*.jpg`):**
   - Added **Snap / Upload Lure Photo to Auto-Identify** in `AddTackleDialog` using Gemini Vision.
   - Replaced cartoon vector lure icons (`v1.0.8`) with 8 photorealistic studio lure photographs (`lure_hollow_frog`, `lure_texas_worm`, `lure_chatterbait`, `lure_spinnerbait`, `lure_crankbait`, `lure_popping_cork`, `lure_spoon`, `lure_jig`) alongside explicit Color and Size badges on recommendation and tackle cards.
- [x] 8. **Startup Endpoint & Species Note Cleanup (`FishingGuideAiRepository.kt`, `FishVisionRepository.kt`, `OverpassNearbyWaters.kt`, `AnglerViewModel.kt`, `WaterBodyIntelSheet.kt`):**
   - Added automatic Gemini Flash model fallback (`gemini-2.5-flash` -> `gemini-2.0-flash` -> `gemini-3.8-flash`) so invalid model endpoints never drop Spot Intel or Fish ID.
   - Extended cold-start Overpass timeouts, populated regional freshwater/inshore fallback species when offline or unauthenticated, and suppressed raw `"Species notes unavailable"` / `"endpoint"` diagnostic banners on launch (`v1.0.8`).

