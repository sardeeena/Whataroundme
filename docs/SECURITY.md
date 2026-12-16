# Security Architecture

## Controls Implemented

1. **Zero Committed Secrets & Zero APK AI Keys**:
   - Gemini requests flow exclusively through **Firebase AI Logic** + **Firebase App Check** (`app/google-services.json`, `firebase_applet_config.xml` reCAPTCHA site key).
   - `.env.example` contains no `GEMINI_API_KEY`; `BuildConfig` exposes no unrestricted API keys.
2. **App Check Initialization Order**:
   - `configureAppCheck(this, intent)` runs synchronously in `MainActivity.onCreate()` before Compose UI, ViewModels, or `Firebase.ai` calls, using `.commit()` in debug mode and failing closed in release builds if `recaptcha_site_key` is absent.
3. **HTTPS-Only Networking & Dependency Hygiene (`NetworkClients.kt`, `SecurityValidators.kt`, `libs.versions.toml`)**:
   - OkHttp `4.12.0` interceptor rejects non-HTTPS requests (`SecurityException`).
   - `SecurityValidators.validateHttpsUrl` validates/normalizes external links before launching browser intents.
   - CI runs automated dependency CVE checks via `https://api.osv.dev/v1/querybatch`.
4. **Input Validation, Prompt Controls & Log Hygiene**:
   - `SecurityValidators.sanitizeUserText` strips control characters and bounds input length.
   - `SecurityValidators.redactPhoneForLog` masks contact numbers before diagnostic logging.
   - `TravelAssistantViewModel` & `AiTravelAssistantRepository` reject blank prompts, enforce a `1,000`-character prompt ceiling, throttle duplicate rapid requests (`2,000 ms` cooldown), and bound AI stream buffers (`16,384` planner JSON chars; `32,768` synthesis chars).
5. **Location Privacy & Least-Privilege Manifest (`AndroidManifest.xml`, `PreferencesRepository`)**:
   - Declares only `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_COARSE_LOCATION`, and `ACCESS_FINE_LOCATION`. Zero background location, storage, SMS, contacts, or camera permissions.
   - Both **Explore** and **Travel Assistant** check `PreferencesRepository.allowForegroundLocation` before querying `ForegroundLocationProvider.hasLocationPermission()` or `getCurrentLocation()`.
   - `<queries>` explicitly scoped to `https`, `geo`, `tel`, and WhatsApp packages.
6. **GitHub Actions & Release Supply-Chain Hardening**:
   - Workflows enforce `permissions: contents: read`, full 40-char commit-SHA-pinned actions, secret-safe environment decoding with `always()` cleanup, and fail-closed owner release signing (`android-release.yml`).
