# Security Architecture

## Controls Implemented

1. **Zero Committed Secrets & Zero APK AI Keys**:
   - Gemini requests flow exclusively through **Firebase AI Logic** + **Firebase App Check** (`app/google-services.json`, `firebase_applet_config.xml` recaptcha site key).
   - `.env.example` contains no `GEMINI_API_KEY`; `BuildConfig` exposes no unrestricted API keys.
2. **App Check Initialization Order**:
   - `configureAppCheck(this, intent)` runs synchronously in `MainActivity.onCreate()` before Compose UI, ViewModels, or `Firebase.ai` calls, using `.commit()` in debug mode so App Check tokens are ready immediately.
3. **HTTPS-Only Networking (`NetworkClients.kt`, `SecurityValidators.kt`)**:
   - OkHttp interceptor rejects non-HTTPS requests (`SecurityException`).
   - `SecurityValidators.validateHttpsUrl` upgrades/validates external links before launching browser intents.
4. **Input Validation & Log Hygiene**:
   - `SecurityValidators.sanitizeUserText` strips control characters and bounds input length.
   - `SecurityValidators.redactPhoneForLog` masks contact numbers before diagnostic logging.
5. **Request Throttling & Quota Protection**:
   - Dedicated `RequestThrottler` enforces minimum delays (`900ms` Overpass, `1150ms` Nominatim).
   - Search debouncing (`450ms`) + coroutine `Job.cancel()` prevents burst API flooding.
6. **Least-Privilege Manifest (`AndroidManifest.xml`)**:
   - Declares only `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION`. No background location, storage, SMS, contacts, or camera permissions.
   - `<queries>` explicitly scoped to `https`, `geo`, `tel`, and WhatsApp packages.
