# Firebase Android Setup (`What around me?`)

## Provisioned Firebase Identity (Existing Project)

| Property | Value | Source File |
|---|---|---|
| Firebase Project ID | `gen-lang-client-0012315062` | `app/google-services.json` |
| Firebase Project Number | `138743188778` | `app/google-services.json` |
| Storage Bucket | `gen-lang-client-0012315062.firebasestorage.app` | `app/google-services.json` |
| Android Mobile SDK App ID | `1:138743188778:android:3453c9641a96efc7c22253` | `app/google-services.json` |
| Android Package (`applicationId`) | `com.aistudio.whataroundme.kmtwqa` | `app/build.gradle.kts` & `app/google-services.json` |
| Android Code Namespace | `com.example` | `app/build.gradle.kts` |
| App Check reCAPTCHA Site Key | `6Ld_ykQuAAAAAPTBf1CL5lPi-aOB-6wclA41p9GU` | `app/src/main/res/values/firebase_applet_config.xml` |
| Debug Keystore SHA-1 | `F4:D2:97:73:E4:38:98:60:C7:13:0F:30:B3:78:78:55:D2:24:1D:ED` | `debug.keystore` (`androiddebugkey`) |
| Debug Keystore SHA-256 | `DC:34:8F:2B:41:4E:96:5E:C9:A4:E7:E3:B3:DF:18:EE:E7:AD:5E:B7:0A:6E:4C:E0:E4:83:9F:B1:AD:BE:75:60` | `debug.keystore` (`androiddebugkey`) |

---

## Configuration Location & Repository Policy

- **Local Development Setup**: Place the downloaded Firebase Android client file at `app/google-services.json` (present in the AI Studio workspace) alongside `app/src/main/res/values/firebase_applet_config.xml`.
- **Public GitHub Repository Policy**: Keep `app/google-services.json` untracked in the public GitHub repository. **Never** commit service-account keys, private signing keystores, `.env` files, or App Check debug tokens to version control.
- **GitHub Actions CI & Release Setup**:
  - Store the base64-encoded contents of `app/google-services.json` in the repository secret `FIREBASE_GOOGLE_SERVICES_JSON_BASE64`.
  - `.github/workflows/android-ci.yml` reads `FIREBASE_GOOGLE_SERVICES_JSON_BASE64` via an environment variable, validates JSON syntax, `project_id` (`gen-lang-client-0012315062`), `project_number` (`138743188778`), Android `package_name` (`com.aistudio.whataroundme.kmtwqa`), and `mobilesdk_app_id` (`1:138743188778:android:3453c9641a96efc7c22253`) without logging secrets or API keys, runs release Google Services & R8 verification, and removes the generated file at job end.
  - **When the secret is missing**: Ordinary debug CI (`testDebugUnitTest`, `lintDebug`, `assembleDebug`, `compileDebugAndroidTestKotlin`) continues using the supported debug-only configuration (`MissingGoogleServicesStrategy.WARN`), and Firebase-backed release verification (`:app:processReleaseGoogleServices`, `:app:minifyReleaseWithR8`) is explicitly reported as skipped/blocked.
  - **Manual Signed Release Workflow (`.github/workflows/android-release.yml`)**: Requires `FIREBASE_GOOGLE_SERVICES_JSON_BASE64`, `RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, and `KEY_PASSWORD`, and fails closed if any secret is absent.

---

## Gradle & Build Behavior (`app/build.gradle.kts`)

- **Google Services Plugin**: `com.google.gms.google-services` (`4.5.0`) + `Firebase BoM` (`35.1.0`: `firebase-ai`, `firebase-appcheck-debug`, `firebase-appcheck-recaptcha`).
- **Release vs. Debug Missing-Config Strategy**:
  - **Release / Bundle tasks (`processReleaseGoogleServices`, `assembleRelease`, `bundleRelease`)**: `missingGoogleServicesStrategy = MissingGoogleServicesStrategy.ERROR` — fails closed when `app/google-services.json` is missing.
  - **Debug / Test / Lint tasks**: `MissingGoogleServicesStrategy.WARN` — preserves offline/debug development of core non-Firebase pillars even when `app/google-services.json` is absent.
- **Enabled vs. Disabled Firebase Products**: Only Firebase AI Logic and Firebase App Check are enabled (`firebase-firestore` and `firebase-auth` remain commented out for this local-first Room architecture).

---

## Debug vs. Release App Check & Remaining Console Verification

- **Debug Builds (`BuildConfig.DEBUG == true`)**: Installs `DebugAppCheckProviderFactory`. Optional launch intent extra `FIREBASE_APPCHECK_DEBUG_TOKEN` is persisted synchronously via `.commit()`, or the Firebase SDK generates a device-local debug token logged in Logcat.
- **Release Builds (`BuildConfig.DEBUG == false`)**: Ignores `FIREBASE_APPCHECK_DEBUG_TOKEN` intent extras completely and installs `RecaptchaAppCheckProviderFactory` using `recaptcha_site_key` from `firebase_applet_config.xml`, failing closed (`INITIALIZATION_FAILED`) if the key is missing or blank.
- **Manual Firebase & Google Cloud Console Steps Required (Cannot Be Verified from Container)**:
  1. Confirm **Firebase AI Logic** (Gemini Developer API) is enabled on project `gen-lang-client-0012315062`.
  2. In **Firebase Console → Project settings → Your apps → `com.aistudio.whataroundme.kmtwqa`**, confirm both debug SHA-1 (`F4:D2:...`) and SHA-256 (`DC:34:...`) plus any release upload keystore SHA-1/SHA-256 are registered.
  3. In **Google Cloud Console → Security → reCAPTCHA Enterprise** (`gen-lang-client-0012315062`), verify site key `6Ld_ykQuAAAAAPTBf1CL5lPi-aOB-6wclA41p9GU` exists, is active for Android package `com.aistudio.whataroundme.kmtwqa`, and matches the key registered under **Firebase Console → App Check → Apps → `com.aistudio.whataroundme.kmtwqa` → reCAPTCHA Enterprise**.
  4. Register each test device/emulator's Logcat debug secret in **Firebase Console → App Check → Apps → Manage debug tokens** before testing debug AI requests.
  5. Test both debug and signed release builds on a Play-enabled device before enabling App Check enforcement for Firebase AI Logic.
