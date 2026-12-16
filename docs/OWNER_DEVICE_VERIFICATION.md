# Owner Device & External Verification Checklist

## AI Studio Container vs. Owner Device Verification Boundary

- **Verified in AI Studio Container (JVM / Robolectric / Gradle)**:
  - Gradle build (`:app:assembleDebug`, `:app:processReleaseGoogleServices`, `:app:minifyReleaseWithR8`, `:app:compileDebugAndroidTestKotlin`, `compile_applet`).
  - Android Lint (`:app:lintDebug` — 0 errors).
  - `57` automated unit, Room DB (including file-backed reopen persistence), network resilience, Firebase unavailable/App Check fail-closed, M8.5 privacy/safety/prompt-control, and Robolectric Compose UI CUJ tests (`:app:testDebugUnitTest`).
- **Blocked / Requires Owner Physical Device, Firebase Console, or GitHub Actions**:
  - The AI Studio container has no ADB device, release upload keystore, live GPU MapLibre OpenGL surface, hardware GPS receiver, or authenticated Firebase/Google Cloud Console access to verify project `gen-lang-client-0012315062` (`6Ld_ykQuAAAAAPTBf1CL5lPi-aOB-6wclA41p9GU`) or execute live Gemini / App Check attestation (`./gradlew :app:connectedDebugAndroidTest` runs on device/emulator).

---

## Physical Android Device Verification Steps (1–20)

1. **Fresh Installation**: Uninstall any prior debug build, install the freshly built APK for `com.aistudio.whataroundme.kmtwqa`, and confirm clean launch onto **Explore** without crash.
2. **Existing Local Data Preservation**: Upgrade-install over an existing version containing saved trips/notes/companions/bookings and verify `what_around_me.db` (Room schema v1) retains all rows with zero data loss.
3. **English and Arabic Navigation**: Switch language between English and `العربية` in **Profile** and navigate all five destinations (**Explore**, **Stay**, **Experiences**, **Trips**, **Profile**) plus **Travel Assistant**.
4. **Arabic RTL Layout Fidelity**: In Arabic mode, verify full `LayoutDirection.Rtl` mirroring across bottom navigation, chips, search fields, trip cards, itinerary controls, note/companion edit dialogs, proposal edit dialog, and Privacy Policy dialog.
5. **Offline Explore Behavior**: Enable Airplane Mode, search in **Explore**, confirm offline `cached_places` fallback renders cleanly without crashes, and confirm trips/itineraries remain editable.
6. **MapLibre Native OpenGL Rendering**: On a physical OpenGL ES device/emulator, verify `WhatAroundMeMapView` vector tiles (`OpenFreeMap` light/dark), GeoJSON clustering, selected marker rings, and OSRM route polylines render smoothly.
7. **Foreground GPS Permission & Denial Parity**: Grant foreground location permission and confirm GPS coordinates center **Explore**; deny/revoke permission and verify manual destination hubs, **Stay**, **Experiences**, and **Trips** remain 100% usable.
8. **Profile Location Toggle Enforcement (Explore + Assistant)**: Turn **Allow Foreground Location** OFF in **Profile**; verify neither **Explore** nor **Travel Assistant** triggers GPS queries, and prompts remain answered cleanly using manual destination/trip context.
9. **AI Itinerary Safety & Ambiguity Handling**: Inside an active multi-day trip with stops in **Travel Assistant**, test:
   - Deleting an ambiguous partial name (e.g., matching two museums) or non-existent stop -> confirm the assistant explains the ambiguity/missing stop and proposes **no** unsafe deletion.
   - Moving a stop earlier/later (`EARLIER` / `LATER`) -> verify confirmation card accuracy, tap **Confirm Action**, and confirm the exact stop shifted cleanly in **Trip Detail**.
10. **AI Prompt Validation & Rate Limiting (EN & AR)**: Submit a blank prompt, a >1,000-character prompt, and two immediate back-to-back submissions (<2 seconds apart) in both English and Arabic; verify localized error banners appear and no duplicate AI requests fire.
11. **AI-Generated Trip Assumptions & Pre-Save Editing**: Ask **Travel Assistant** to create a trip without specifying dates, adults, or budget; verify the confirmation card highlights assumed defaults clearly, tap **Edit Details**, change trip name/budget/adults/dates, save the draft, tap **Confirm Action**, and verify the edited values saved to **Trips**.
12. **Trip Creation and Atomic Duplication**: Create a multi-destination trip, tap **Duplicate** on the trip card, and verify the `(Copy)` trip preserves destinations, order, days, itinerary items, companions, notes, and expenses while leaving the original untouched and **not** copying bookings.
13. **Destinations, Days, Itinerary, Notes, Companions & Expenses**: Open original and duplicated trips in `TripDetailScreen`, verify all destinations, chronological days, item reordering/cross-day moves, adding/editing/cancelling/deleting notes & companions, force-closing/reopening to verify persistence, and budget totals (`linkedBookingId` cleared on copied expenses).
14. **External Booking Recording & Unverified Provenance**: Record an external stay/experience booking (including `0`, positive amount, and invalid text validation) and confirm `"User-reported · Unverified by provider"` (`مُبلّغ عنه من المستخدم · غير موثق من المزود`) displays on `BookingRecordCard`.
15. **Live Gemini AI Streaming Request**: Launch **Assistant** (register the device's Logcat App Check debug token in Firebase Console for `gen-lang-client-0012315062` or supply `FIREBASE_APPCHECK_DEBUG_TOKEN` intent extra), run English & Arabic prompts, verify real streaming + `[OpenStreetMap Data]` grounding, and test **Confirm Action** & **Decline**.
16. **App Check Release Mode Verification**: Confirm in Google Cloud & Firebase Console that `6Ld_ykQuAAAAAPTBf1CL5lPi-aOB-6wclA41p9GU` is bound to `gen-lang-client-0012315062` for `com.aistudio.whataroundme.kmtwqa`, install a signed release build on a Play-enabled device, check Logcat (`AppCheckInit`) for `RecaptchaAppCheckProviderFactory installed`, and confirm release ignores debug token extras.
17. **Network Disconnection & Recovery**: Drop connectivity mid-search or mid-AI prompt, verify recoverable timeout/offline messages render cleanly without crashes, reconnect, and verify subsequent requests recover.
18. **Android Backup & Transfer Exclusion Check**: With saved trips and DataStore preferences, trigger Android backup/restore (`adb shell bmgr backupnow com.aistudio.whataroundme.kmtwqa`) or device transfer, reinstall, and verify trips + preferences restore while App Check debug `sharedpref` and caches remain excluded.
19. **In-App Privacy Policy Disclosure (EN & AR)**: Open **Profile → Location & Privacy → Privacy Policy & Data Handling** in both English LTR and Arabic RTL, verify the full disclosure reads cleanly and closes smoothly.
20. **Signed Release Build Signature Check**: After running `.github/workflows/android-release.yml` (or local signed release build with owner keystore), run `apksigner verify --print-certs <release.apk>` (and Play App Signing check for `.aab`) and install on device to verify R8-shrunk release launch parity across all 5 pillars.

---

## GitHub CI & Release Workflow Setup

- `.github/workflows/android-ci.yml`: Least-privilege (`permissions: contents: read`), full commit-SHA-pinned actions, decodes optional `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` via `env:`, strictly validates project ID/number/package/app ID without printing secrets, cleans up generated JSON, runs `:app:testDebugUnitTest`, `:app:lintDebug`, `:app:assembleDebug`, `:app:compileDebugAndroidTestKotlin`, OSV Maven CVE scan (`api.osv.dev/v1/querybatch`), and `:app:processReleaseGoogleServices :app:minifyReleaseWithR8` when Firebase config is present.
- `.github/workflows/android-release.yml`: Manual `workflow_dispatch` signed release workflow that fails closed unless `FIREBASE_GOOGLE_SERVICES_JSON_BASE64`, `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD` are all configured, decodes the owner's upload keystore outside the workspace (`$RUNNER_TEMP`), verifies `alias = "upload"` and `apksigner verify`, and cleans up all secret artifacts `if: always()`.
- Keep `app/google-services.json`, `.env`, App Check debug tokens, and release keystores untracked in the public GitHub repository.
