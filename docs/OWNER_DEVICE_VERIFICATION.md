# Owner Device & External Verification Checklist

The Google AI Studio container environment does not provide a physical Android device, ADB shell, Play Integrity attestation, or live network/partner credentials. Perform these checks after exporting/building on a physical Android device or local emulator:

1. **Firebase App Check & Live AI Travel Assistant**
   - Install debug APK on an Android device/emulator.
   - Check Logcat (`AppCheckInit`) for debug secret registration or register your device's Firebase App Check debug token in Firebase Console (`gen-lang-client-0012315062`).
   - Send both English and Arabic prompts in **Assistant** (e.g., *"Plan a 2-day trip to Luxor"*), verify streaming output, `[OpenStreetMap Data]` grounding, and tap **Confirm Action** to persist the proposed trip into Room.
   - Verify release build reCAPTCHA App Check initialization (`RecaptchaAppCheckProviderFactory`) on a Play-enabled device.

2. **MapLibre Native OpenGL & Live Location**
   - Open **Explore**, grant foreground location permission, verify live map tile rendering (`OpenFreeMap` light/dark), marker clustering, POI selection ring, and polyline route rendering.
   - Deny location permission and confirm manual Egyptian destination hubs, search, Stay, Experiences, and Trip Planner remain fully usable.

3. **Live Public Geographic APIs**
   - Test live searches in **Explore**, **Stay**, and **Experiences** against Photon, Nominatim, Overpass, and OSRM driving route geometry, then enable Airplane Mode to confirm Room cached places and Haversine route fallback display cleanly.

4. **Backup & Restore Sanity (`allowBackup="true"`)**
   - Create a trip and record a user-reported external booking (`TripDetailScreen`), run `adb shell bmgr backupnow com.aistudio.whataroundme.kmtwqa` (or device backup/restore test), and verify trips/DataStore restore without leaking App Check debug SharedPreferences.

5. **RTL, Accessibility & Theme Parity**
   - Switch language to Arabic (`العربية`) in **Profile**, confirm full RTL layout mirroring across all 5 tabs, and test Dark/Light/System theme switching.

6. **GitHub Push & CI Run**
   - Export/download project from AI Studio, review diff locally, commit and push to GitHub, and verify `.github/workflows/android-ci.yml` turns green on GitHub Actions.
