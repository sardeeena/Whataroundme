# Owner Device & External Verification Checklist

## AI Studio Container vs. Owner Device Verification Boundary

- **Verified in AI Studio Container (JVM / Robolectric / Gradle)**:
  - Gradle build (`:app:assembleDebug`, `:app:processReleaseGoogleServices`, `:app:minifyReleaseWithR8`, `:app:compileDebugAndroidTestKotlin`, `compile_applet`).
  - Android Lint (`:app:lintDebug` — 0 errors).
  - `51` automated unit, Room DB (including file-backed reopen persistence), network resilience, Firebase unavailable/App Check fail-closed, and Robolectric Compose UI CUJ tests (`:app:testDebugUnitTest`).
- **Blocked / Requires Owner Physical Device, Firebase Console, or GitHub Actions**:
  - The AI Studio container has no ADB device, release upload keystore, live GPU MapLibre OpenGL surface, hardware GPS receiver, or authenticated Firebase/Google Cloud Console access to verify project `gen-lang-client-0012315062` (`6Ld_ykQuAAAAAPTBf1CL5lPi-aOB-6wclA41p9GU`) or execute live Gemini / App Check attestation (`./gradlew :app:connectedDebugAndroidTest` runs on device/emulator).

---

## Physical Android Device Verification Steps (1–14)

1. **Fresh Installation**: Uninstall any prior debug build, install the freshly built APK for `com.aistudio.whataroundme.kmtwqa`, and confirm clean launch onto Explore without crash.
2. **Existing Local Data Preservation**: Upgrade-install over an existing version containing saved trips/notes/bookings and verify `what_around_me.db` (Room schema v1) retains all rows with zero loss.
3. **English and Arabic Navigation**: Switch language between English and `العربية` in **Profile** and navigate all five pillars (**Explore**, **Stay**, **Experiences**, **Trips**, **Profile**) + **Travel Assistant**.
4. **RTL Layout**: In Arabic mode, verify full `LayoutDirection.Rtl` mirroring of navigation, search inputs, trip cards, itinerary controls, and note/companion edit dialogs.
5. **Offline Explore Behavior**: Enable Airplane Mode, search in **Explore**, confirm offline `cached_places` fallback renders without crashes, and confirm trips/itineraries remain editable.
6. **MapLibre Native Rendering**: On OpenGL ES device/emulator, verify `WhatAroundMeMapView` vector tiles (`OpenFreeMap` light/dark), GeoJSON clustering, selected marker rings, and itinerary route polylines render smoothly.
7. **Location Permission & Foreground GPS**: Grant foreground location permission and confirm current coordinates center Explore; revoke/deny permission and verify manual destination hubs, Stay, Experiences, and Trips remain 100% usable.
8. **Trip Creation and Duplication**: Create a multi-destination trip, tap **Duplicate** on the trip card, and verify the `(Copy)` trip preserves destinations, order, days, itinerary items, companions, notes, and expenses while leaving original data untouched and **not** copying bookings.
9. **Destinations, Days, Itinerary, Notes, Companions & Expenses**: Open both original and duplicated trips in `TripDetailScreen`, verify all destinations, chronological days, reordered items, adding/editing/cancelling/deleting notes & companions, force-closing and reopening the app to verify edits persist, and budget summaries (`linkedBookingId` cleared on copied expenses).
10. **External Booking Recording & Unverified Labels**: Record an external stay/experience booking (including `0`, positive amount, and invalid text checks) and confirm `"User-reported · Unverified by provider"` (`مُبلّغ عنه من المستخدم · غير موثق من المزود`) displays on `BookingRecordCard`.
11. **Gemini AI Request**: Launch **Assistant** (ensure debug token is registered in Firebase Console for `gen-lang-client-0012315062` or pass `FIREBASE_APPCHECK_DEBUG_TOKEN` intent extra), run English & Arabic prompts (e.g., *"Plan a 2-day trip to Luxor"*), verify streaming + `[OpenStreetMap Data]` grounding, and tap **Confirm Action**.
12. **App Check Release Behavior**: Confirm in Google Cloud & Firebase Console that `6Ld_ykQuAAAAAPTBf1CL5lPi-aOB-6wclA41p9GU` is bound to `gen-lang-client-0012315062` for `com.aistudio.whataroundme.kmtwqa`, build a signed release APK/AAB (`assembleRelease`), install on a Play-enabled device, check Logcat (`AppCheckInit`) for `RecaptchaAppCheckProviderFactory installed`, and confirm release ignores debug token extras.
13. **Network Disconnection & Recovery**: Disconnect mid-search or mid-AI prompt, verify recoverable timeout/error banners appear cleanly without crashes, reconnect, and verify subsequent queries recover cleanly.
14. **Backup & Restore**: With saved trips and DataStore preferences, run `adb shell bmgr backupnow com.aistudio.whataroundme.kmtwqa` (or Android backup/restore), reinstall, and verify trips + preferences restore while App Check debug `sharedpref` and caches remain excluded.

---

## GitHub CI Status and Firebase Secret Setup

- `.github/workflows/android-ci.yml` decodes optional secret `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` via `env:`, strictly validates JSON syntax, `project_id` (`gen-lang-client-0012315062`), `project_number` (`138743188778`), `package_name` (`com.aistudio.whataroundme.kmtwqa`), and `mobilesdk_app_id` (`1:138743188778:android:3453c9641a96efc7c22253`), runs `:app:processReleaseGoogleServices` and `:app:minifyReleaseWithR8` when present, and cleans up the generated JSON at job end.
- Keep `app/google-services.json` untracked in the public GitHub repository; never commit App Check debug tokens, service-account keys, or production signing keys.
- When `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` is absent, debug CI continues cleanly (`MissingGoogleServicesStrategy.WARN`) while release Firebase verification is explicitly reported as skipped/blocked.
- Release APK/AAB signing still requires the owner's genuine upload keystore and `KEYSTORE_PATH`, `STORE_PASSWORD`, and `KEY_PASSWORD` secrets.
