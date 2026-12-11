# Firebase Android Setup (`What around me?`)

## Provisioned Firebase Identity

| Property | Value | Source File |
|---|---|---|
| Firebase Project ID | `gen-lang-client-0012315062` | `app/google-services.json` |
| Firebase Project Number | `138743188778` | `app/google-services.json` |
| Storage Bucket | `gen-lang-client-0012315062.firebasestorage.app` | `app/google-services.json` |
| Android Mobile SDK App ID | `1:138743188778:android:3453c9641a96efc7c22253` | `app/google-services.json` |
| Android Package (`applicationId`) | `com.aistudio.whataroundme.kmtwqa` | `app/build.gradle.kts` & `app/google-services.json` |
| Android Code Namespace | `com.example` | `app/build.gradle.kts` |
| App Check reCAPTCHA Site Key | `6Ld_ykQuAAAAAPTBf1CL5lPi-aOB-6wclA41p9GU` | `app/src/main/res/values/firebase_applet_config.xml` |

---

## Gradle & Dependency Configuration

- **Google Services Plugin**: `com.google.gms.google-services` (`4.5.0`) applied in `app/build.gradle.kts` with `MissingGoogleServicesStrategy.WARN` and `gradle.properties` `googleServices.missing.passthrough=true`.
- **Firebase BoM**: `com.google.firebase:firebase-bom:35.1.0`.
- **Active Firebase Products**:
  - `com.google.firebase:firebase-ai` (Firebase AI Logic SDK for Gemini)
  - `com.google.firebase:firebase-appcheck-debug` (Debug token attestation)
  - `com.google.firebase:firebase-appcheck-recaptcha` (Release reCAPTCHA attestation)
- **Not Active in M8**: `firebase-firestore` and `firebase-auth` remain commented out in `app/build.gradle.kts` (`What around me?` uses local-first Room storage for MVP/M8; cloud sync is out of scope for M8).

---

## Security & Secret Hygiene

- **No `.env` or `BuildConfig` Gemini API Keys**: `.env.example` contains no `GEMINI_API_KEY`; Gemini access is authenticated exclusively via Firebase Project configuration + Firebase App Check (`Firebase.ai`).
- **Source Control Tracking**: `.gitignore` excludes `.env`, `local.properties`, `debug.keystore`, `.gradle`, and `/build`, while `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml` are tracked project configuration files (containing public Firebase project identifiers and reCAPTCHA site key—never private backend credentials or Gemini API keys).
- **CI Compatibility**: Even if `google-services.json` were omitted in a derivative fork, `MissingGoogleServicesStrategy.WARN` prevents Gradle config failure during unit test/lint runs.
