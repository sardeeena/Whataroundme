# Owner Device & External Verification Checklist

## AI Studio Container vs. Owner Device Verification Boundary

- **Verified in AI Studio Container (JVM / Robolectric / Gradle)**:
  - Gradle build (`compile_applet`, `:app:assembleDebug`, `:app:processReleaseGoogleServices`, `:app:minifyReleaseWithR8`, `:app:compileDebugAndroidTestKotlin`).
  - Android Lint (`:app:lintDebug` — 0 errors).
  - `47` automated unit, Room DB, network resilience, Firebase unavailable/App Check fail-closed, and Robolectric Compose UI CUJ tests (`:app:testDebugUnitTest`).
- **Requires Owner Physical Device / Local Emulator & GitHub Repo**:
  - The AI Studio container has no ADB device, release upload keystore, live GPU MapLibre OpenGL surface, hardware GPS receiver, live Firebase App Check token exchange against project `gen-lang-client-0012315062`, or GitHub Actions execution (`./gradlew :app:connectedDebugAndroidTest` runs on device/emulator).

---

## Physical Android Device Verification Steps (1–14)

1. **Fresh Installation**: Uninstall any prior debug build, install the freshly built APK for `com.aistudio.whataroundme.kmtwqa`, and confirm clean launch onto Explore without crash.
2. **Existing Local Data Preservation**: Upgrade-install over an existing version containing saved trips/notes/bookings and verify `what_around_me.db` (Room schema v1) retains all rows with zero loss.
3. **English and Arabic Navigation**: Switch language between English and `العربية` in **Profile** and navigate all five pillars (**Explore**, **Stay**, **Experiences**, **Trips**, **Profile**) + **Travel Assistant**.
4. **RTL Layout**: In Arabic mode, verify full `LayoutDirection.Rtl` mirroring of navigation, search inputs, trip cards, and itinerary timeline controls.
5. **Offline Explore Behavior**: Enable Airplane Mode, search in **Explore**, confirm offline `cached_places` fallback renders without crashes, and confirm trips/itineraries remain editable.
6. **MapLibre Native Rendering**: On OpenGL ES device/emulator, verify `WhatAroundMeMapView` vector tiles (`OpenFreeMap` light/dark), GeoJSON clustering, selected marker rings, and itinerary route polylines render smoothly.
7. **Location Permission & Foreground GPS**: Grant foreground location permission and confirm current coordinates center Explore; revoke/deny permission and verify manual destination hubs, Stay, Experiences, and Trips remain 100% usable.
8. **Trip Creation and Duplication**: Create a multi-destination trip, tap **Duplicate** on the trip card, and verify the `(Copy)` trip preserves destinations, order, days, itinerary items, notes, and expenses while leaving original data untouched and **not** copying bookings.
9. **Destinations, Days, Itinerary, Notes & Expenses**: Open both original and duplicated trips in `TripDetailScreen`, verify all destinations, chronological days, reordered items, notes, and budget summaries (`linkedBookingId` cleared on copied expenses).
10. **External Booking Recording & Unverified Labels**: Record an external stay/experience booking (including `0`, positive amount, and invalid text checks) and confirm `"User-reported · Unverified by provider"` (`مُبلّغ عنه من المستخدم · غير موثق من المزود`) displays on `BookingRecordCard`.
11. **Gemini AI Request**: Launch **Assistant** (ensure debug token is registered in Firebase Console for `gen-lang-client-0012315062` or pass `FIREBASE_APPCHECK_DEBUG_TOKEN` intent extra), run English & Arabic prompts (e.g., *"Plan a 2-day trip to Luxor"*), verify streaming + `[OpenStreetMap Data]` grounding, and tap **Confirm Action**.
12. **App Check Release Behavior**: Build a signed release APK/AAB (`assembleRelease` with `recaptcha_site_key`), install on a Play-enabled device, check Logcat (`AppCheckInit`) for `RecaptchaAppCheckProviderFactory installed`, and confirm release does not accept debug token extras.
13. **Network Disconnection & Recovery**: Disconnect mid-search or mid-AI prompt, verify recoverable timeout/error banners appear cleanly without crashes, reconnect, and verify subsequent queries recover cleanly.
14. **Backup & Restore**: With saved trips and DataStore preferences, run `adb shell bmgr backupnow com.aistudio.whataroundme.kmtwqa` (or Android backup/restore), reinstall, and verify trips + preferences restore while App Check debug `sharedpref` and caches remain excluded.

---

## GitHub CI Status and Firebase Setup

- M8.2 is already pushed to GitHub `main`.
- Android CI run [48830410032](https://github.com/sardeeena/Whataroundme/actions/runs/48830410032) completed successfully: JVM/Robolectric tests, lint, debug APK assembly, and instrumentation-test compilation all passed.
- Instrumentation tests were compiled, not executed on an emulator. Run `./gradlew :app:connectedDebugAndroidTest` on a configured emulator/device.
- The public repository does not contain `app/google-services.json`. Add repository secret `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` containing the base64-encoded JSON file. The workflow writes it only into the runner workspace and validates JSON syntax. Do not commit App Check debug tokens or production signing keys.
- Release signing still requires the owner's genuine upload keystore and `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets.
