# Angler review notes (2026-11-26)

Reviewed `main` at `281b265`. **These are notes only: nothing listed here is fixed yet.**
Findings were checked by a second reviewer reading the code, except a few build and policy
items marked below. Nothing was run on a device.

## Decisions made
- App ID: `com.angleriq.app`
- Weather: switch US data to the National Weather Service (Open-Meteo's free API is non-commercial only). NWS is US-only.

## 1. Blocks building and releasing
- [ ] Debug build needs `debug.keystore`, which is gitignored
- [ ] `google-services.json` is missing; the app would crash on launch (`MainActivity.kt` calls `Firebase.auth`) (read from code, not run)
- [ ] No `gradlew` script; release signing key setup undocumented
- [ ] Play Billing 7.1.1 is past Google's deadline; upgrade to 9.x (`BillingManager.kt` product-details callbacks change)
- [ ] App ID is still `com.example.castline`
- [ ] Privacy policy has no public URL and omits Gemini, weather and map services
- [ ] In-app account deletion is promised in `docs/delete-account.html` but missing
- [ ] Community feed: no report, block or terms acceptance
- [ ] AI answers have no report button
- [ ] Paywall lacks auto-renewal wording and a manage/cancel link
- [ ] Open-Meteo license

## 2. Safety and legal accuracy
- [ ] "Lightning detected ~6 mi" is derived from the forecast label (`HazardRadarSheet.kt`)
- [ ] Tide and solunar times come from a generic formula, unlabelled (`OpenMeteoService.kt`)
- [ ] Wind 14-18 mph is labelled calm; pressure trend is computed for midnight
- [ ] Offline fallback shows made-up weather and saves it into catches
- [ ] Return compass has no sensor and falls back to the map centre without GPS
- [ ] AI-generated regulations show a green "LEGAL" with no disclaimer
- [ ] Sample lakes have invented agencies and rules, and can be saved as real

## 3. Money
- [ ] Any user can switch the paywall off (`ProPaywallSheet.kt`)
- [ ] AI fish scan is free from the Log Catch sheet
- [ ] Purchases are not verified; acknowledgement and connection are never retried
- [ ] 10-day planner and hazard radar are sold as Pro but free

## 4. Privacy and security
- [ ] Catches upload exact GPS in private mode
- [ ] Community post location fuzz can be averaged away and is not enforced by rules
- [ ] "Zero-Knowledge Vault" is a screen cover; no PIN attempt limit; backups include its data
- [ ] Likes, verified badge and angler name can be forged (`firestore.rules`)
- [ ] Trip deep links import without confirmation and again on rotation
- [ ] Error logs include the user's email

## 5. Data loss and reliability
- [ ] Database upgrades wipe local data (`fallbackToDestructiveMigration`)
- [ ] Guest data is hidden after sign-in
- [ ] Save button spins forever offline or after errors; rotation loses the draft
- [ ] Comma-decimal locales save blank coordinates
- [ ] Geocoder timeout leaves spinners running
- [ ] Stale sonar readings get logged; USB sonar never connects
- [ ] Imported water temps of 32-41 F are converted as if Celsius
- [ ] GPS tracks appear as 12 ft depth contours
- [ ] Offline map packs are truncated silently; confirm Esri's offline terms (unconfirmed)
- [ ] Web planner QR code fails at about 8 spots; GPX text is not escaped

## 6. Minor
- [ ] Only template tests; outdated libraries; code shrinking off
- [ ] App is named both AnglerIQ and Castline
- [ ] CSV export formula injection; debug App Check provider ships in release

## Where work stopped (2026-11-26)
- First compile of `main` (281b265): **fails**. `AuthComponents.kt:113` and `:179`: unresolved `default_web_client_id`, which is generated from the missing `app/google-services.json`.
  Download it from the Firebase console, registered for the new app ID `com.angleriq.app` with your signing SHA-1.
- Added the Gradle 9.3.1 wrapper on this branch (`./gradlew`). No app code has been changed.
- `docs/index.html` (added in fbaf273) has not been reviewed.
- Build tools on the PC: Android platform 36.1, build-tools 36.0.0, JDK 25.

## Next steps, in order
1. Add `google-services.json`; make debug signing fall back when `debug.keystore` is missing.
2. Change `applicationId` to `com.angleriq.app`.
3. Upgrade `billing` to 9.x; use `result.productDetailsList`; enable auto service reconnection.
4. Paywall: remove the gate switch (`ProPaywallSheet.kt:434-510`); add auto-renew text and a manage link.
5. Account deletion (auth user, `users/{uid}/*`, community posts, likes).
6. Report, block and terms for the community feed; report button on AI answers.
7. Rewrite and host the privacy policy.
8. Replace Open-Meteo with NWS for US weather.

## Checked and found NOT to be problems
Approximate-only location breaking GPS; `gemini-3.8-flash` model name; billing thread safety; web planner link format.
